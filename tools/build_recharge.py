#!/usr/bin/env python3
"""Les capacites en recharge : l'icone grisee et le temps restant ecrit dessus (pack complet).

Usage :  python3 tools/build_recharge.py

Part des icones deja dans resourcepack-prive/ (tools/build_icones.py, qui appelle cet outil a la fin) et y ajoute :
  - textures/item/icone_gris/<id>.png et models/item/icone_gris/<id>.json : l'icone en gris froid, assombrie ;
  - textures/item/recharge/<a|b>_<n>.png et models/item/recharge/<a|b>_<n>.json : les nombres 1 a 99, ecrits avec les
    chiffres de la police du jeu (un pixel de police = un pixel d'interface), blanc eclat cerne du contour de la charte.
    "b" : en bas a droite, comme une quantite (le reglage de base) ; "a" : au milieu ;
  - items/icone/<id>.json : la definition d'objet de chaque icone, qui choisit selon custom_model_data.

Le plugin (hud/CooldownIcons) pose deux nombres dans custom_model_data sur l'objet d'une capacite en recharge :
  floats[0] = 1 : l'icone grise ;
  floats[1] = le temps : 1 a 99 en bas a droite, 101 a 199 au milieu (100 + secondes), 0 : pas de nombre.
Sans custom_model_data, l'objet garde son icone en couleurs. "hand_animation_on_swap": false : l'objet tenu ne
s'abaisse pas a chaque seconde quand le nombre change. Le nombre deborde d'un pixel de la case en bas a droite (son
cerne), d'ou "oversized_in_gui" et un modele a part, un pixel plus large que la case de chaque cote.

tools/build_pack.py declare "recharge.icones" quand ces fichiers sont dans le pack ; rien n'est versionne (icones achetees).
"""
import json
import shutil
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resourcepack-prive" / "assets"
NS = ASSETS / "crossfight"

CONTOUR, ECLAT = (0x18, 0x16, 0x28, 255), (0xFA, 0xFA, 0xFF, 255)   # la charte : contour, blanc eclat
GRIS = (156, 158, 182)          # un gris froid ; la lumiere de l'icone le module
CASE = 16                       # une case d'objet, en pixels d'interface
BORD = 1                        # ce que le nombre peut depasser de la case, de chaque cote
FEUILLE = 32                    # la texture d'un nombre (une puissance de deux : sinon l'atlas perd ses niveaux de detail)
MAXI = 99
# Les reglages de item/generated (le parent des icones), pour que le nombre suive l'icone dans la main.
AFFICHAGE = {
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
}


def ecrire(path: Path, data):
    path.write_text(json.dumps(data, separators=(",", ":")), encoding="utf-8")


def grise(im: Image.Image) -> Image.Image:
    """L'icone en gris froid : sa lumiere garde le dessin lisible, sa transparence ne change pas."""
    im = im.convert("RGBA")
    out = Image.new("RGBA", im.size)
    src, dst = im.load(), out.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = src[x, y]
            k = 0.24 + 0.70 * (r * 0.299 + g * 0.587 + b * 0.114) / 255
            dst[x, y] = (round(GRIS[0] * k), round(GRIS[1] * k), round(GRIS[2] * k), a)
    return out


def chiffres():
    """Les dix chiffres de la police du jeu : pour chacun, ses lignes de pixels (vrai = encre), rognees a sa largeur."""
    providers = json.loads((ASSETS / "minecraft" / "font" / "default.json").read_text(encoding="utf-8"))["providers"]
    prov = next(p for p in providers if p["type"] == "bitmap" and p["file"].endswith("font/police.png"))
    sheet = Image.open(NS / "textures" / "font" / "police.png").convert("RGBA")
    cols = len(prov["chars"][0])
    cw, ch = sheet.width // cols, sheet.height // len(prov["chars"])
    out = {}
    for c in "0123456789":
        j = next(n for n, line in enumerate(prov["chars"]) if c in line)
        i = list(prov["chars"][j]).index(c)
        cell = [[sheet.getpixel((i * cw + x, j * ch + y))[3] > 0 for x in range(cw)] for y in range(ch)]
        width = max(x for row in cell for x, on in enumerate(row) if on) + 1
        out[c] = [row[:width] for row in cell]
    return out


def masque(text: str, glyphs):
    """Le masque d'un nombre : les chiffres cote a cote, un pixel entre eux, rogne en hauteur."""
    rows = len(glyphs["0"])
    lines = [[] for _ in range(rows)]
    for n, c in enumerate(text):
        for y in range(rows):
            if n: lines[y].append(False)
            lines[y].extend(glyphs[c][y])
    used = [y for y in range(rows) if any(lines[y])]
    return lines[used[0]:used[-1] + 1]


def nombre(text: str, place: str, glyphs) -> Image.Image:
    """La texture d'un nombre : la case commence a (BORD, BORD), le reste est transparent."""
    m = masque(text, glyphs)
    h, w = len(m), len(m[0])
    if place == "a":                                   # au milieu
        gx, gy = (CASE - w) // 2, (CASE - h) // 2
    else:                                              # en bas a droite, comme une quantite
        gx, gy = CASE - w, CASE - h
    im = Image.new("RGBA", (FEUILLE, FEUILLE), (0, 0, 0, 0))
    px = im.load()
    ink = [(BORD + gx + x, BORD + gy + y) for y in range(h) for x in range(w) if m[y][x]]
    for x, y in ink:                                   # le cerne : un pixel d'interface tout autour
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                assert 0 <= x + dx < CASE + 2 * BORD and 0 <= y + dy < CASE + 2 * BORD, (text, place)
                px[x + dx, y + dy] = CONTOUR
    for x, y in ink:
        px[x, y] = ECLAT
    return im


def definition(ident: str, numbers):
    """La definition d'objet d'une icone : en couleurs, ou grise avec son nombre, selon custom_model_data."""
    return {
        "hand_animation_on_swap": False,
        "oversized_in_gui": True,
        "model": {
            "type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
            "entries": [{"threshold": 1, "model": {"type": "minecraft:composite", "models": [
                {"type": "minecraft:model", "model": f"crossfight:item/icone_gris/{ident}"},
                {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 1,
                 "entries": numbers, "fallback": {"type": "minecraft:empty"}},
            ]}}],
            "fallback": {"type": "minecraft:model", "model": f"crossfight:item/icone/{ident}"},
        },
    }


def build():
    icons = sorted((NS / "textures" / "item" / "icone").glob("*.png"))
    if not icons:
        print("Pas d'icones dans resourcepack-prive/ : rien a faire (tools/build_icones.py d'abord).")
        return
    tex_gris, mod_gris = NS / "textures" / "item" / "icone_gris", NS / "models" / "item" / "icone_gris"
    tex_nb, mod_nb = NS / "textures" / "item" / "recharge", NS / "models" / "item" / "recharge"
    for f in (tex_gris, mod_gris, tex_nb, mod_nb):
        if f.is_dir(): shutil.rmtree(f)
        f.mkdir(parents=True)

    # Les nombres : un modele plat, un pixel plus large que la case de chaque cote, juste devant et derriere l'icone
    # (epaisse d'un pixel, de 7.5 a 8.5), lisible des deux cotes.
    side = (CASE + 2 * BORD) * 16 / FEUILLE
    ecrire(mod_nb / "base.json", {
        "gui_light": "front",
        "textures": {"particle": "#nombre"},
        "display": AFFICHAGE,
        "elements": [{
            "from": [-BORD, -BORD, 7.45], "to": [CASE + BORD, CASE + BORD, 8.55],
            "faces": {"south": {"uv": [0, 0, side, side], "texture": "#nombre"},
                      "north": {"uv": [0, 0, side, side], "texture": "#nombre"}},
        }],
    })
    glyphs = chiffres()
    numbers = []
    for place, offset in (("b", 0), ("a", 100)):
        for n in range(1, MAXI + 1):
            name = f"{place}_{n}"
            nombre(str(n), place, glyphs).save(tex_nb / f"{name}.png")
            ecrire(mod_nb / f"{name}.json", {"parent": "crossfight:item/recharge/base", "textures": {"nombre": f"crossfight:item/recharge/{name}"}})
            numbers.append({"threshold": offset + n, "model": {"type": "minecraft:model", "model": f"crossfight:item/recharge/{name}"}})

    items = NS / "items" / "icone"
    for png in icons:
        ident = png.stem
        grise(Image.open(png)).save(tex_gris / png.name)
        ecrire(mod_gris / f"{ident}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"crossfight:item/icone_gris/{ident}"}})
        ecrire(items / f"{ident}.json", definition(ident, numbers))
    print(f"{len(icons)} icones grises et {len(numbers)} nombres de recharge dans resourcepack-prive/")


if __name__ == "__main__":
    build()
