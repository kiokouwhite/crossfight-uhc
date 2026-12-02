#!/usr/bin/env python3
"""La carte d'EXP du Tutorat de Byleth : la police "crossfight:tutorat" (dessins faits ici, rien d'achete).

Usage :  python3 tools/build_tutorat_exp.py

Quand Byleth forme un eleve, une carte passe au bas de l'ecran (un sous-titre) : la tete de l'eleve, "EXP", une barre
qui se remplit, le nombre qui monte et le niveau du domaine (character/fireemblem/Byleth.java, Tutorat.card). La police contient :
  E800          le fond de la carte (154 x 18)
  E801          la barre vide (60 x 6)
  E802          la barre pleine, doree (le passage de niveau)
  E810 + k      le remplissage de k pixels (k = 1 a 60)
  E900 + n      un recul de n pixels (n = 1 a 200) ; EA00 + n : une avance de n pixels
"""
import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / "resourcepack-prive" / "assets" / "crossfight"
LARGEUR, HAUTEUR, BARRE = 154, 18, 60


def fond():
    im = Image.new("RGBA", (LARGEUR, HAUTEUR), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle((1, 0, LARGEUR - 2, HAUTEUR - 1), fill=(22, 24, 44, 215))
    d.rectangle((0, 1, LARGEUR - 1, HAUTEUR - 2), fill=(22, 24, 44, 215))
    d.line((2, 1, LARGEUR - 3, 1), fill=(126, 134, 190, 255))            # le lisere du haut
    d.line((2, HAUTEUR - 2, LARGEUR - 3, HAUTEUR - 2), fill=(70, 76, 124, 255))
    for x in (2, LARGEUR - 3):                                             # les rivets des coins
        for y in (1, HAUTEUR - 2):
            im.putpixel((x, y), (232, 196, 110, 255))
    return im


def barre(k, couleur, clair):
    """La barre remplie sur k pixels (k = 0 : le fond de la barre, vide)."""
    im = Image.new("RGBA", (BARRE, 6), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if k == 0:
        d.rectangle((0, 0, BARRE - 1, 5), fill=(8, 9, 20, 255))
        d.rectangle((1, 1, BARRE - 2, 4), fill=(44, 48, 82, 255))
        return im
    d.rectangle((0, 0, k - 1, 5), fill=(8, 9, 20, 255))
    d.rectangle((0 if k < BARRE else 1, 1, max(0, k - (1 if k == BARRE else 0) - 1), 4), fill=couleur)
    d.line((0 if k < BARRE else 1, 1, max(0, k - (1 if k == BARRE else 0) - 1), 1), fill=clair)
    return im


def main() -> int:
    out = BASE / "textures" / "font" / "tutorat"
    out.mkdir(parents=True, exist_ok=True)
    for old in out.glob("*.png"):
        old.unlink()
    providers = []

    def glyph(name, im, char, ascent):
        im.save(out / f"{name}.png")
        providers.append({"type": "bitmap", "file": f"crossfight:font/tutorat/{name}.png", "height": im.height, "ascent": ascent, "chars": [chr(char)]})

    glyph("fond", fond(), 0xE800, 12)
    glyph("barre", barre(0, None, None), 0xE801, 6)
    glyph("pleine", barre(BARRE, (255, 206, 92, 255), (255, 244, 190, 255)), 0xE802, 6)
    for k in range(1, BARRE + 1):
        glyph(f"exp_{k:02d}", barre(k, (232, 234, 244, 255), (255, 255, 255, 255)), 0xE810 + k, 6)
    advances = {chr(0xE900 + n): -n for n in range(1, 201)}
    advances.update({chr(0xEA00 + n): n for n in range(1, 201)})
    providers.append({"type": "space", "advances": advances})
    (BASE / "font").mkdir(parents=True, exist_ok=True)
    (BASE / "font" / "tutorat.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True), encoding="utf-8")
    print("carte d'EXP du Tutorat :", len(providers), "fournisseurs")
    return 0


if __name__ == "__main__":
    sys.exit(main())
