#!/usr/bin/env python3
"""Importe des packs de bruitages (zips) dans une banque privee, pour les monter selon la bible sonore.

Usage : python3 -I tools/importer_banque.py <banque> <pack.zip> [<pack.zip> ...]

Un zip trop gros pour l'envoi peut arriver en morceaux (« <pack> - morceau 1 sur 3.zip », ...) : on donne tous ses
morceaux, ils sont recolles dans l'ordre et le zip obtenu est verifie avant l'import.

Pour chaque zip : il est extrait dans un dossier temporaire (un chemin qui en sortirait est refuse), chaque son
(wav, aif, aiff, flac, ogg, mp3) est converti en mono FLAC 48 kHz 24 bits dans prive/banques/<banque>/<pack>/, les
licences et notices (pdf, txt, md, rtf) y sont copiees, et prive/banques/<banque>/inventaire.json recoit une ligne par
son : sa duree, son format d'origine, sa crete, et le nombre de sons distincts qu'il contient (des passages separes
par au moins 0,3 s de silence a -50 dB : un fichier en contient souvent plusieurs). La banque est privee, jamais
versionnee : ce sont des sons sous licence.
"""
import json
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SONS = {".wav", ".aif", ".aiff", ".flac", ".ogg", ".mp3"}
NOTICES = {".pdf", ".txt", ".md", ".rtf"}


def sans_prefixe(nom):
    """Le nom d'un fichier envoye, sans le prefixe ajoute a l'envoi (8 chiffres hexadecimaux et un tiret)."""
    return re.sub(r"^[0-9a-f]{8}-", "", nom)


def nom_pack(zip_path):
    """Le nom du pack : le dossier unique a la racine du zip s'il y en a un (il garde les & que l'envoi remplace),
    sinon le nom du zip sans le prefixe d'envoi."""
    with zipfile.ZipFile(zip_path) as z:
        chemins = [i.filename.replace("\\", "/") for i in z.infolist()]
    racines = {c.split("/")[0] for c in chemins}
    if len(racines) == 1 and all("/" in c for c in chemins):
        nom = racines.pop()
    else:
        nom = sans_prefixe(Path(zip_path).stem).replace("_", " ")
    return re.sub(r"\s+", " ", nom).strip()


MORCEAU = re.compile(r"(.+?)[ _]-[ _]morceau[ _](\d+)[ _]sur[ _](\d+)\.zip$", re.I)


def recoller(chemins, tmp):
    """Les zips trop gros pour l'envoi arrivent en morceaux (<pack> - morceau 1 sur 3.zip, ...) : ils sont recolles
    dans l'ordre et le zip obtenu est verifie (CRC de chaque fichier). Un morceau manquant arrete tout."""
    zips, morceaux = [], {}
    for c in chemins:
        m = MORCEAU.match(sans_prefixe(Path(c).name))
        if m:
            morceaux.setdefault((m.group(1), int(m.group(3))), {})[int(m.group(2))] = c
        else:
            zips.append(c)
    for (base, total), parts in sorted(morceaux.items()):
        manquants = sorted(set(range(1, total + 1)) - set(parts))
        if manquants:
            raise SystemExit(f"{base} : il manque le(s) morceau(x) {', '.join(map(str, manquants))} sur {total}")
        entier = tmp / f"{base}.zip"
        with open(entier, "wb") as sortie:
            for k in range(1, total + 1):
                with open(parts[k], "rb") as morceau:
                    shutil.copyfileobj(morceau, sortie)
        try:
            with zipfile.ZipFile(entier) as z:
                abime = z.testzip()
        except zipfile.BadZipFile as e:
            raise SystemExit(f"{base} : les {total} morceaux ne forment pas un zip valide ({e})")
        if abime:
            raise SystemExit(f"{base} : fichier abime apres recollage ({abime})")
        print(f"{base} : {total} morceaux recolles")
        zips.append(entier)
    return zips


def extraire(zip_path, dest):
    with zipfile.ZipFile(zip_path) as z:
        for info in z.infolist():
            cible = (dest / info.filename).resolve()
            if not str(cible).startswith(str(dest.resolve()) + "/") and cible != dest.resolve():
                raise SystemExit(f"{zip_path} : chemin refuse dans l'archive ({info.filename})")
        z.extractall(dest)


def sonde(chemin):
    out = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries",
                          "stream=sample_rate,channels,bits_per_raw_sample,bits_per_sample:format=duration", "-of", "json",
                          str(chemin)], capture_output=True, text=True, errors="replace")      # metadonnees parfois en latin-1
    try:
        d = json.loads(out.stdout)
        s = d["streams"][0]
        bits = int(s.get("bits_per_raw_sample") or s.get("bits_per_sample") or 0)
        return float(d["format"]["duration"]), int(s["sample_rate"]), int(s["channels"]), bits
    except (KeyError, IndexError, ValueError, json.JSONDecodeError):
        return None


def segments(chemin):
    """Le nombre de passages sonores et la crete (dBFS) : silencedetect a -50 dB, 0,3 s."""
    out = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(chemin), "-af",
                          "silencedetect=n=-50dB:d=0.3,astats=metadata=0", "-f", "null", "-"],
                         capture_output=True, text=True, errors="replace").stderr
    debuts = out.count("silence_end")
    commence_par_silence = bool(re.search(r"silence_start: 0(\.0+)?\b", out))
    n = max(1, debuts + (0 if commence_par_silence else 1) - (1 if out.rstrip().count("silence_start") > debuts else 0))
    pics = re.findall(r"Peak level dB: (-?[\d.]+|-inf)", out)
    crete = float(pics[-1]) if pics and pics[-1] != "-inf" else None
    return n, crete


def importer(banque, zips):
    racine = ROOT / "prive" / "banques" / banque
    racine.mkdir(parents=True, exist_ok=True)
    inv_path = racine / "inventaire.json"
    inventaire = json.loads(inv_path.read_text(encoding="utf-8")) if inv_path.exists() else {}
    for z in zips:
        pack = nom_pack(z)
        dossier = racine / pack
        dossier.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory() as tmp:
            tmp = Path(tmp)
            extraire(z, tmp)
            fichiers = sorted(p for p in tmp.rglob("*") if p.is_file() and not p.name.startswith("._") and "__MACOSX" not in p.parts)
            nb, duree_totale, passages = 0, 0.0, 0
            for f in fichiers:
                ext = f.suffix.lower()
                base = f.name.replace("\\", "/").split("/")[-1]        # un zip fait sous Windows garde ses chemins dans le nom
                if ext in NOTICES:
                    shutil.copy(f, dossier / base)
                    continue
                if ext not in SONS:
                    continue
                info = sonde(f)
                if not info:
                    print(f"  illisible : {f.name}")
                    continue
                duree, sr, canaux, bits = info
                sortie = dossier / (Path(base).stem + ".flac")
                subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(f), "-ac", "1", "-ar", "48000",
                                "-c:a", "flac", "-sample_fmt", "s32", "-bits_per_raw_sample", "24", str(sortie)], check=True)
                n, crete = segments(sortie)
                cle = f"{pack}/{sortie.name}"
                inventaire[cle] = {"pack": pack, "fichier": sortie.name, "origine": base, "duree": round(duree, 2),
                                   "format": f"{sr} Hz, {bits or '?'} bits, {canaux} canal(aux)", "passages": n,
                                   "crete_dbfs": crete}
                nb += 1
                duree_totale += duree
                passages += n
        taille = sum(p.stat().st_size for p in dossier.rglob("*") if p.is_file()) / 1e6
        print(f"{pack} : {nb} fichier(s) son, {duree_totale / 60:.1f} min, {passages} passage(s) distincts, {taille:.0f} Mo")
    inv_path.write_text(json.dumps(inventaire, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"inventaire : {len(inventaire)} sons dans {inv_path.relative_to(ROOT)}")


if __name__ == "__main__":
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(1)
    with tempfile.TemporaryDirectory() as recolles:
        importer(sys.argv[1], recoller(sys.argv[2:], Path(recolles)))
