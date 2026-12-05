#!/usr/bin/env python3
"""Le son de chaque capacite d'un personnage, pour le montage : son bruitage et sa replique, mixes comme le jeu les
joue (les deux en meme temps, au meme niveau).

Usage : python3 -I tools/son_capacites.py <personnage> <dossier>

Lit les sons dans le pack complet (prive/CrossfightPackComplet.zip, apres tools/build_pack.py) et ecrit, pour chaque
capacite qui a un bruitage ou une replique, <dossier>/<personnage>_<n>_<capacite>.wav (48 kHz, stereo, 24 bits) :
  - le bruitage : "ability.<capacite>" (le premier des sons tires au hasard) ; un ultime y ajoute le signal commun
    "ability.ultime" ; le Burst joue "ability.<personnage>_burst" s'il existe et le signal commun ("sfx.ultimate" si
    le pack n'a pas "ability.ultime") ;
  - la replique : "voice.<capacite>", "voice.<personnage>_burst" pour le Burst (toutes ses variantes : _1, _2...).
Les autres moments d'une capacite ("ability.<capacite>_<moment>" : les dashs suivants, la fin...) sortent a part,
bruitage seul : <dossier>/<personnage>_<n>_<capacite>_<moment>.wav.
Un limiteur garde le mix sous -1 dBFS. Les sons de Minecraft que le plugin ajoute (neige, totem...) n'y sont pas.
"""
import json
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PACK = ROOT / "prive" / "CrossfightPackComplet.zip"


def capacites(cid):
    for lic in json.loads((ROOT / "tools" / "guide_capacites.json").read_text(encoding="utf-8")):
        for ch in lic.get("characters", []):
            if ch["id"] == cid:
                return ch["abilities"]
    sys.exit(f"personnage inconnu : {cid}")


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 1
    cid, out = sys.argv[1], Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    pack = zipfile.ZipFile(PACK)
    events = json.loads(pack.read("assets/crossfight/sounds.json"))

    def fichier(nom, tmp):
        """Un son du pack ("crossfight:sfx/dark/1"), extrait dans tmp."""
        ns, chemin = nom.split(":", 1) if ":" in nom else ("minecraft", nom)
        dest = Path(tmp) / (chemin.replace("/", "_") + ".ogg")
        dest.write_bytes(pack.read(f"assets/{ns}/sounds/{chemin}.ogg"))
        return dest

    def sons(event):
        return [s if isinstance(s, str) else s["name"] for s in events.get(event, {}).get("sounds", [])]

    abilities = capacites(cid)
    # Le signal commun que le jeu joue a chaque ultime et a chaque Burst (Sounds.ultimate).
    signal = sons("ability.ultime")[:1]

    with tempfile.TemporaryDirectory() as tmp:
        def mixer(nom, bruitage, v):
            entrees = [fichier(s, tmp) for s in bruitage + ([v] if v else [])]
            cmd = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-y"]
            for e in entrees:
                cmd += ["-i", str(e)]
            mix = "".join(f"[{k}:a]aresample=48000,aformat=channel_layouts=stereo[a{k}];" for k in range(len(entrees)))
            mix += "".join(f"[a{k}]" for k in range(len(entrees)))
            mix += f"amix=inputs={len(entrees)}:duration=longest:normalize=0,alimiter=limit=0.89:level=false[m]"
            subprocess.run(cmd + ["-filter_complex", mix, "-map", "[m]", "-c:a", "pcm_s24le", str(nom)], check=True)
            duree = float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(nom)],
                                         capture_output=True, text=True).stdout)
            print(f"{nom.name:40} {duree:5.2f} s  bruitage : {' + '.join(bruitage) or '-'}  replique : {v or '-'}")

        for n, a in enumerate(abilities, 1):
            burst = a["id"] == "solo_burst"
            base = f"{cid}_burst" if burst else a["id"]
            bruitage = sons("ability." + base)[:1]
            if burst:
                bruitage += signal or sons("sfx.ultimate")[:1]
            elif a.get("type") == "Ultime":
                bruitage += signal
            voix = sons(f"voice.{cid}_burst" if burst else "voice." + a["id"])
            cle = "burst" if burst else a["id"].removeprefix(cid + "_")
            # Les autres moments : "ability.<capacite>_<moment>", sauf ceux d'une autre capacite dont l'id prolonge celui-ci.
            autres = [o["id"] for o in abilities if o["id"] != a["id"] and o["id"].startswith(base + "_")]
            moments = sorted(e for e in events if e.startswith(f"ability.{base}_")
                             and not any(e == f"ability.{o}" or e.startswith(f"ability.{o}_") for o in autres))
            if not bruitage and not voix and not moments:
                print(f"{a['name']} : ni bruitage ni replique, rien")
                continue
            if bruitage or voix:
                for i, v in enumerate(voix or [None], 1):
                    mixer(out / f"{cid}_{n}_{cle}{f'_{i}' if len(voix) > 1 else ''}.wav", bruitage, v)
            for e in moments:
                mixer(out / f"{cid}_{n}_{cle}_{e.removeprefix(f'ability.{base}_')}.wav", sons(e)[:1], None)
    return 0


if __name__ == "__main__":
    sys.exit(main())
