#!/usr/bin/env python3
"""Le pack allégé (prive/CrossfightPackAuto.zip) : celui que le serveur fait télécharger tout seul aux joueurs.

Usage :  python3 tools/build_pack_auto.py

Le client de Minecraft refuse de télécharger un pack de plus de 250 Mio. Le pack complet
(prive/CrossfightPackComplet.zip, fait par tools/build_pack.py) reste entier, pour une installation à la main dans
le dossier resourcepacks, qui n'a pas cette limite. Celui-ci en est la copie, avec un seul changement : les images
des logos de lieu animés (textures/font/logo_*/) passent à 256 couleurs chacune, transparence gardée. Rien d'autre
n'est touché, ni les noms ni les sons : le jar ne voit pas la différence.
Deux passages donnent le même fichier (dates fixes dans l'archive).
"""
import hashlib
import io
import sys
import zipfile
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "prive" / "CrossfightPackComplet.zip"
OUT = ROOT / "prive" / "CrossfightPackAuto.zip"
LIMITE = 250 * 1024 * 1024
ALLEGES = ("assets/crossfight/textures/font/logo_",)


def allege(data):
    """Une image en 256 couleurs, ou l'originale si elle n'y gagne rien."""
    im = Image.open(io.BytesIO(data))
    if getattr(im, "is_animated", False) or im.mode == "P":
        return data
    buf = io.BytesIO()
    im.convert("RGBA").quantize(256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).save(buf, "PNG", optimize=True)
    return buf.getvalue() if buf.tell() < len(data) else data


def main():
    if not SOURCE.is_file():
        sys.exit(f"{SOURCE.relative_to(ROOT)} manque : lancer d'abord tools/build_pack.py")
    with zipfile.ZipFile(SOURCE) as z:
        infos = z.infolist()
        donnees = {i.filename: z.read(i) for i in infos}
    cibles = [n for n in donnees if n.startswith(ALLEGES) and n.endswith(".png")]
    with ProcessPoolExecutor() as ex:
        for n, d in zip(cibles, ex.map(allege, [donnees[n] for n in cibles], chunksize=64)):
            donnees[n] = d
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for i in infos:
            zi = zipfile.ZipInfo(i.filename, (1980, 1, 1, 0, 0, 0))
            zi.external_attr = i.external_attr
            z.writestr(zi, donnees[i.filename], zipfile.ZIP_DEFLATED)
    taille, complet = OUT.stat().st_size, SOURCE.stat().st_size
    print(f"{OUT.relative_to(ROOT)} : {taille / 1048576:.1f} Mio (complet : {complet / 1048576:.1f} Mio), {len(cibles)} images de logo en 256 couleurs")
    print("sha1 :", hashlib.sha1(OUT.read_bytes()).hexdigest())
    if taille > LIMITE:
        print("ERREUR : le pack allégé dépasse encore les 250 Mio que le client accepte.")
    elif taille > LIMITE * 0.92:
        print("ATTENTION : le pack allégé approche des 250 Mio.")


if __name__ == "__main__":
    main()
