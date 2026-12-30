#!/usr/bin/env python3
"""La silhouette pleine : celle du pack public (pose/silhouette), sans le point d'interrogation de son visage.

Usage :  python3 tools/build_silhouette_pleine.py
Le plugin en recouvre Yuki, teinte en rouge, pendant Bleeding Snow (Puppet.look(partie, "plein")).
Ecrit dans resourcepack-prive/assets/crossfight/ (les pantins n'existent que dans le pack complet) :
textures/item/pose/plein.png, models/item/pose/plein_<partie>.json, items/pose/plein_<partie>.json.
Ensuite : python3 tools/build_pack.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "resourcepack" / "assets" / "crossfight"
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight"
MARQUE = (120, 120, 120)          # la couleur du point d'interrogation


def main():
    im = Image.open(SRC / "textures" / "item" / "pose" / "silhouette.png").convert("RGBA")
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            if px[x, y][:3] == MARQUE:
                # La teinte de la ligne, prise sur un voisin qui n'est pas la marque.
                voisin = next(px[u, y] for u in list(range(x - 1, -1, -1)) + list(range(x + 1, im.width)) if px[u, y][3] and px[u, y][:3] != MARQUE)
                px[x, y] = voisin
    (OUT / "textures" / "item" / "pose").mkdir(parents=True, exist_ok=True)
    im.save(OUT / "textures" / "item" / "pose" / "plein.png")
    n = 0
    for dossier in ("models/item/pose", "items/pose"):
        (OUT / dossier).mkdir(parents=True, exist_ok=True)
        for f in sorted((SRC / dossier).glob("silhouette_*.json")):
            (OUT / dossier / f.name.replace("silhouette_", "plein_")).write_text(f.read_text(encoding="utf-8").replace("pose/silhouette", "pose/plein"), encoding="utf-8")
            n += 1
    print(f"silhouette pleine : 1 image, {n} fichiers dans {OUT}")


if __name__ == "__main__":
    main()
