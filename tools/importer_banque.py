#!/usr/bin/env python3
"""Importe des packs de bruitages (zips) dans une banque privee, pour les monter selon la bible sonore.

Usage : python3 -I tools/importer_banque.py [--bundle] <banque> <pack.zip | b2:<nom dans le bucket>> [...]
        python3 -I tools/importer_banque.py --depot [--suivre]
        python3 -I tools/importer_banque.py --reparer-enveloppes <banque> [...]

--depot importe chaque zip du bucket range dans depot/<annee>/ (les bundles GDC de Sonniss, deposes par annee) dans
la banque sonniss_gdc<annee>, en mode bundle, et note les zips faits dans banques/zips_importes.json (dans le bucket
aussi) pour ne pas les refaire. Avec --suivre, il recommence toutes les 5 minutes et prend les zips a mesure qu'ils
arrivent.

Un zip est un pack (son dossier racine, s'il n'y en a qu'un, ne compte pas). Avec --bundle, chaque dossier a la
racine du zip est un pack : c'est la forme des bundles GDC de Sonniss (un zip, des dizaines de packs). Les bundles
de 2017 a 2019 enveloppent tout dans un dossier au nom du zip : on y descend. --reparer-enveloppes range sous leur
vrai pack les sons d'une banque importee avant ce correctif (l'inventaire change, pas le bucket).

Un zip trop gros pour l'envoi peut arriver en morceaux (« <pack> - morceau 1 sur 3.zip », ...) : on donne tous ses
morceaux, ils sont recolles dans l'ordre et le zip obtenu est verifie avant l'import.

Un zip deja depose dans le bucket se donne par b2:<son nom> : il est telecharge, importe, puis efface d'ici, un zip
a la fois.

Pour chaque zip : il est extrait dans un dossier temporaire (un chemin qui en sortirait est refuse), chaque son
(wav, aif, aiff, flac, ogg, mp3) et chaque licence ou notice (pdf, txt, md, rtf) part tel quel, octet pour octet, dans
le bucket Backblaze (banques/<banque>/<pack>/<chemin d'origine>, voir tools/banque_cloud.py), et
prive/banques/<banque>/inventaire.json recoit une ligne par son : ou il est (objet), sa duree, son format d'origine, sa
crete, et le nombre de sons distincts qu'il contient (des passages separes par au moins 0,3 s de silence a -50 dB : un
fichier en contient souvent plusieurs). L'inventaire part aussi dans le bucket apres chaque pack. Rien n'est converti :
les montages lisent l'original (tools/atelier_sonore.py le passe en mono a la lecture). La banque est privee, jamais
versionnee : ce sont des sons sous licence.

Un son garde son chemin court d'avant, <pack>/<nom>.flac, quelle que soit son extension d'origine : les montages
deja ecrits le retrouvent. Quand un pack a le meme son en plusieurs formats ou dossiers, le chemin court va a la
version sans perte (wav, aiff, flac avant ogg, puis mp3) ; les autres prennent <pack>/<dossier>/<nom>.flac.
"""
import json
import re
import shutil
import subprocess
import sys
import tempfile
import time
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import banque_cloud  # noqa: E402
SONS = {".wav", ".aif", ".aiff", ".flac", ".ogg", ".mp3"}
QUALITE = {".wav": 0, ".aif": 0, ".aiff": 0, ".flac": 0, ".ogg": 1, ".mp3": 2}     # sans perte d'abord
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


# Les bundles GDC de 2017 a 2019 mettent tous leurs packs dans un dossier au nom du zip
# (« Sonniss.com - GDC 2019 - Game Audio Bundle Part 1of8/<pack>/... ») : ce dossier n'est pas un pack.
ENVELOPPE = re.compile(r"gdc|game\s*audio\s*bundle", re.I)


def packs_du_zip(zip_path, tmp, bundle):
    """Les packs d'un zip extrait dans tmp : [(nom, dossier de base, fichiers)]."""
    def garde(p, base):
        return p.is_file() and not p.name.startswith("._") and "__MACOSX" not in p.relative_to(base).parts
    def contenu(dossier):
        return [p for p in dossier.iterdir() if p.name != "__MACOSX" and not p.name.startswith("._")]
    racines = contenu(tmp)
    dossiers = sorted(p for p in racines if p.is_dir())
    if not bundle:
        base = dossiers[0] if len(dossiers) == 1 and len(racines) == 1 else tmp
        return [(nom_pack(zip_path), base, [p for p in base.rglob("*") if garde(p, base)])]
    racine = tmp
    while len(racines) == 1 and racines[0].is_dir() and ENVELOPPE.search(racines[0].name) \
            and any(p.is_dir() for p in contenu(racines[0])):
        racine = racines[0]              # le dossier qui enveloppe tout le bundle n'est pas un pack : on y descend
        racines = contenu(racine)
        dossiers = sorted(p for p in racines if p.is_dir())
    packs = [(re.sub(r"\s+", " ", d.name).strip(), d, [p for p in d.rglob("*") if garde(p, d)]) for d in dossiers]
    seuls = [p for p in racines if garde(p, racine)]
    if seuls:
        packs.append((sans_prefixe(Path(zip_path).stem).replace("_", " "), racine, seuls))
    return packs


# B2 refuse les noms qui contiennent un caractere de controle (code < 32, ou 127) : il devient « _ » dans le bucket,
# le nom d'origine reste dans l'inventaire (« origine »).
CONTROLE = re.compile(r"[\x00-\x1f\x7f]")


def traiter(c, banque, pack, base, f, distants):
    """Envoie un fichier tel quel (s'il n'est pas deja dans le bucket) et, pour un son, le mesure.
    Un envoi refuse ne bloque pas le reste : le fichier est rendu avec « echec » et laisse hors de l'inventaire."""
    rel = f.relative_to(base).as_posix().replace("\\", "/")
    objet = CONTROLE.sub("_", f"banques/{banque}/{pack}/{rel}")
    sha1 = banque_cloud.sha1_fichier(f)
    envoye = distants.get(objet) != sha1
    if envoye:
        try:
            c.envoyer_fichier(f, objet, sha1)
        except banque_cloud.Erreur as e:
            print(f"  ECHEC : {pack}/{rel!r} : {e}", flush=True)
            return dict(pack=pack, rel=rel, objet=objet, sha1=sha1, octets=f.stat().st_size, envoye=False,
                        mesure=None, echec=str(e))
    mesure = None
    if f.suffix.lower() in SONS:
        info = sonde(f)
        if info:
            mesure = info + segments(f)
        else:
            print(f"  illisible : {pack}/{rel} (envoye quand meme)")
    return dict(pack=pack, rel=rel, objet=objet, sha1=sha1, octets=f.stat().st_size, envoye=envoye, mesure=mesure)


def importer(banque, zips, bundle=False):
    racine = ROOT / "prive" / "banques" / banque
    racine.mkdir(parents=True, exist_ok=True)
    inv_path = racine / "inventaire.json"
    try:
        inventaire = banque_cloud.inventaire(banque)
    except banque_cloud.Erreur:
        inventaire = {}                  # banque nouvelle : pas encore d'inventaire dans le bucket
    c = banque_cloud.b2()
    distants = {f["fileName"]: banque_cloud.sha1_distant(f) for f in c.liste(f"banques/{banque}/")}
    echecs = []
    for z in zips:
        with tempfile.TemporaryDirectory() as tmp:
            tmp = Path(tmp)
            extraire(z, tmp)
            travaux = [(pack, base, f) for pack, base, fichiers in packs_du_zip(z, tmp, bundle) for f in fichiers
                       if f.suffix.lower() in SONS or f.suffix.lower() in NOTICES]
            travaux.sort(key=lambda t: (t[0], QUALITE.get(t[2].suffix.lower(), 3), str(t[2])))
            with ThreadPoolExecutor(8) as ex:
                resultats = list(ex.map(lambda t: traiter(c, banque, *t, distants), travaux))
            bilan = {}
            echecs += [f"{r['pack']}/{r['rel']}" for r in resultats if r.get("echec")]
            for r in resultats:
                b = bilan.setdefault(r["pack"], [0, 0.0, 0, 0, 0])      # sons, duree, passages, octets, envoyes
                b[3] += r["octets"]
                b[4] += r["envoye"]
                if not r["mesure"]:
                    continue
                duree, sr, canaux, bits, n, crete = r["mesure"]
                cle = f"{r['pack']}/{Path(r['rel']).stem}.flac"
                if cle in inventaire and inventaire[cle].get("objet") not in (None, r["objet"]):
                    cle = f"{r['pack']}/{Path(r['rel']).with_suffix('.flac').as_posix()}"
                inventaire[cle] = {"pack": r["pack"], "fichier": cle.split("/", 1)[1], "origine": r["rel"],
                                   "objet": r["objet"], "octets": r["octets"], "sha1": r["sha1"],
                                   "duree": round(duree, 2), "format": f"{sr} Hz, {bits or '?'} bits, {canaux} canal(aux)",
                                   "passages": n, "crete_dbfs": crete}
                b[0] += 1
                b[1] += duree
                b[2] += n
        for pack, (nb, duree, passages, octets, envoyes) in sorted(bilan.items()):
            print(f"{pack} : {nb} son(s), {duree / 60:.1f} min, {passages} passage(s) distincts, {octets / 1e6:.0f} Mo, "
                  f"{envoyes} fichier(s) envoye(s)")
        inv_path.write_text(json.dumps(inventaire, ensure_ascii=False, indent=1), encoding="utf-8")
        c.envoyer_fichier(inv_path, f"banques/{banque}/inventaire.json")
        print(f"{Path(z).name} : {len(bilan)} pack(s) ; inventaire : {len(inventaire)} sons (ici et dans le bucket)")
    if echecs:
        print(f"{len(echecs)} fichier(s) non envoye(s) : " + " ; ".join(repr(e) for e in echecs), flush=True)
    return echecs


def reparer_enveloppes(banque):
    """Range sous leur vrai pack les sons d'un bundle importe avant que le dossier d'enveloppe soit reconnu
    (2017 a 2019) : seules les cles de l'inventaire changent, les objets restent ou ils sont dans le bucket.
    L'inventaire d'avant est garde a cote (inventaire_avant_enveloppes.json)."""
    inv_path = ROOT / "prive" / "banques" / banque / "inventaire.json"
    ancien = json.loads(inv_path.read_text(encoding="utf-8"))
    entrees = []
    for e in ancien.values():
        pack, origine = e["pack"], e["origine"]
        if ENVELOPPE.search(pack) and "/" in origine:
            dossier, origine = origine.split("/", 1)
            pack = re.sub(r"\s+", " ", dossier).strip()
        entrees.append(dict(e, pack=pack, origine=origine))
    entrees.sort(key=lambda e: (e["pack"], QUALITE.get(Path(e["origine"]).suffix.lower(), 3), e["origine"]))
    nouveau = {}
    for e in entrees:
        cle = f"{e['pack']}/{Path(e['origine']).stem}.flac"
        if cle in nouveau and nouveau[cle]["objet"] != e["objet"]:
            cle = f"{e['pack']}/{Path(e['origine']).with_suffix('.flac').as_posix()}"
        if cle in nouveau and nouveau[cle]["objet"] != e["objet"]:
            raise SystemExit(f"{banque} : deux sons pour la cle {cle!r}, rien n'est change")
        nouveau[cle] = dict(e, fichier=cle.split("/", 1)[1])
    if {e["objet"] for e in nouveau.values()} != {e["objet"] for e in ancien.values()}:
        raise SystemExit(f"{banque} : des sons se perdraient, rien n'est change")
    sauve = inv_path.with_name("inventaire_avant_enveloppes.json")
    if not sauve.exists():
        shutil.copy2(inv_path, sauve)
    inv_path.write_text(json.dumps(nouveau, ensure_ascii=False, indent=1), encoding="utf-8")
    banque_cloud.b2().envoyer_fichier(inv_path, f"banques/{banque}/inventaire.json")
    packs = {e["pack"] for e in nouveau.values()}
    print(f"{banque} : {len(nouveau)} sons ranges dans {len(packs)} packs (avant : "
          f"{len({e['pack'] for e in ancien.values()})}) ; inventaire ici et dans le bucket")


FAITS = ROOT / "prive" / "banques" / "zips_importes.json"


def importer_b2(banque, nom, bundle):
    with tempfile.TemporaryDirectory() as venus:       # un zip a la fois : la place disque reste petite
        dest = Path(venus) / Path(nom).name
        banque_cloud.b2().recuperer_fichier(nom, dest)
        print(f"{nom} : telecharge ({dest.stat().st_size / 1e9:.2f} Go)", flush=True)
        return importer(banque, [dest], bundle)


ILLISIBLES = set()      # zips du depot qui n'ont pas pu etre lus (ex. envoi coupe) : pas retentes tant qu'ils n'ont pas change


def depot():
    """Importe les zips de depot/<annee>/ qui ne l'ont pas encore ete. Rend le nombre de zips importes.
    Un zip illisible est signale (ECHEC) et laisse de cote ; il est retente s'il est renvoye (autre sha1) ou au
    prochain lancement."""
    c = banque_cloud.b2()
    if not FAITS.exists():
        try:
            c.recuperer_fichier("banques/zips_importes.json", FAITS)
        except banque_cloud.Erreur:
            FAITS.parent.mkdir(parents=True, exist_ok=True)
            FAITS.write_text("{}")
    faits = json.loads(FAITS.read_text(encoding="utf-8"))
    zips = {f["fileName"]: banque_cloud.sha1_distant(f) for f in c.liste("depot/")
             if f["fileName"].lower().endswith(".zip")}          # une seule liste par tour
    n = 0
    for nom, sha1 in sorted(zips.items()):
        parties = nom.split("/")
        if len(parties) != 3 or not re.fullmatch(r"\d{4}", parties[1]):
            if f"{nom} {sha1}" not in faits:
                print(f"{nom} : pas dans un dossier d'annee, laisse de cote", flush=True)
            continue
        cle = f"{nom} {sha1}"
        if cle in faits or cle in ILLISIBLES:
            continue
        debut = time.time()
        try:
            echecs = importer_b2(f"sonniss_gdc{parties[1]}", nom, True)
        except banque_cloud.Erreur:
            raise
        except (zipfile.BadZipFile, EOFError, OSError) as e:
            ILLISIBLES.add(cle)
            print(f"ECHEC {nom} : zip illisible ({type(e).__name__}: {e}) ; laisse de cote jusqu'a un nouvel envoi",
                  flush=True)
            continue
        faits[cle] = {"banque": f"sonniss_gdc{parties[1]}", "duree_s": round(time.time() - debut)}
        if echecs:
            faits[cle]["echecs"] = echecs
        FAITS.write_text(json.dumps(faits, ensure_ascii=False, indent=1), encoding="utf-8")
        c.envoyer_fichier(FAITS, "banques/zips_importes.json")
        n += 1
    return n


if __name__ == "__main__":
    args = sys.argv[1:]
    if args[:1] == ["--reparer-enveloppes"]:
        for banque in args[1:]:
            reparer_enveloppes(banque)
        sys.exit(0)
    if "--depot" in args:
        try:
            while True:
                n = depot()
                print(f"depot : {n} zip(s) importe(s)", flush=True)
                if "--suivre" not in args:
                    break
                time.sleep(300)
        except banque_cloud.Erreur as e:
            sys.exit(f"erreur : {e}")
        sys.exit(0)
    bundle = "--bundle" in args
    args = [a for a in args if a != "--bundle"]
    if len(args) < 2:
        print(__doc__)
        sys.exit(1)
    banque, sources = args[0], args[1:]
    try:
        locaux = [s for s in sources if not s.startswith("b2:")]
        if locaux:
            with tempfile.TemporaryDirectory() as recolles:
                importer(banque, recoller(locaux, Path(recolles)), bundle)
        for s in (s for s in sources if s.startswith("b2:")):
            importer_b2(banque, s[3:], bundle)
    except banque_cloud.Erreur as e:
        sys.exit(f"erreur : {e}")
