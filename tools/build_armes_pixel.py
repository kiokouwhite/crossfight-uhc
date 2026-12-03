#!/usr/bin/env python3
"""Les armes en 3D, dessinees en pixel art de 16 x 16 pour la case de l'inventaire (pack complet).

Usage : python3 tools/build_armes_pixel.py [--apercu image.png]

Une arme en 3D (tools/build_falchion.py, tools/build_armes.py) garde son modele dans la main, au sol et sur un cadre ;
dans l'inventaire et la barre d'acces rapide, le jeu montre a sa place une image plate, posee comme celles de
Minecraft (la poignee en bas a gauche, la pointe en haut a droite). Les images sont dessinees ici, a la main :
  textures/item/arme_pixel/<nom>.png        falchion, falchion_sainte, epee_createur, yumi_fujin, yumi_fujin_tire_0 a 2
"""
import sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "item" / "arme_pixel"

FALCHION = """
.............ooo
............oLFo
...........oLFMo
..........oLFMo.
.........oLFMo..
........oLFMo...
..gg...oLFMo....
.gGGg.oLFMo.....
..gGGgLFMo......
...gGWGMo.......
....gGGGg.......
...gHgGGGg......
..gHhg.gGg......
.gHhg...gg......
gPGg............
gpg.............
"""
FALCHION_COLOURS = {
    "o": (70, 74, 82), "L": (214, 218, 222), "M": (150, 156, 164), "F": (196, 170, 104),
    "g": (84, 66, 30), "G": (214, 184, 110), "W": (250, 244, 220), "H": (150, 70, 52), "h": (104, 44, 34),
    "P": (226, 200, 130), "p": (160, 130, 70),
}
SAINTE_COLOURS = dict(FALCHION_COLOURS, **{
    "o": (62, 76, 96), "L": (206, 220, 234), "M": (140, 158, 182), "F": (96, 214, 226),
    "g": (86, 76, 52), "G": (222, 206, 160), "H": (40, 74, 170), "h": (22, 44, 112), "P": (236, 224, 184), "p": (170, 156, 112),
})

CREATEUR_COLOURS = {"o": (64, 58, 34), "B": (216, 210, 164), "b": (170, 162, 112), "d": (112, 104, 62), "E": (232, 120, 60)}

BOW_WOOD, BOW_SHADE, BOW_EDGE = (176, 182, 196), (120, 126, 142), (58, 62, 76)
GOLD, GOLD_DARK, NAVY, STRING, STRING_LIGHT = (212, 176, 104), (120, 92, 44), (40, 52, 110), (60, 204, 220), (190, 246, 250)


def grid(text, colours):
    rows = [r for r in text.strip("\n").split("\n")]
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                im.putpixel((x, y), colours[c] + (255,))
    return im


def createur():
    """L'Epee du Createur : tout sur la meme diagonale (pommeau, poignee, pierre, lame), la garde en travers."""
    c = CREATEUR_COLOURS
    px = {}
    for x in range(6, 15):                                     # la lame, dentelee d'un cote
        px[(x, 15 - x)] = c["B"]
        if x < 14:
            px[(x, 16 - x)] = c["d"] if x % 3 == 0 else c["b"]
    px[(5, 10)] = c["E"]                                       # la pierre, au milieu de la garde
    for x, y in ((4, 9), (3, 8), (6, 11), (7, 12)):            # la garde, et ses deux bouts evases
        px[(x, y)] = c["B"]
    for x, y in ((2, 7), (3, 7), (2, 8), (8, 12), (8, 13), (7, 13)):
        px[(x, y)] = c["b"]
    for x, y in ((4, 11), (3, 12), (2, 13)):                   # la poignee, droite
        px[(x, y)] = c["b"]
    px[(1, 14)] = c["d"]                                       # le pommeau
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for (x, y) in list(px):                                    # le cerne
        for dx, dy in ((-1, 0), (0, -1), (1, 0), (0, 1)):
            q = (x + dx, y + dy)
            if q not in px and 0 <= q[0] < 16 and 0 <= q[1] < 16:
                im.putpixel(q, c["o"] + (255,))
    for q, colour in px.items():
        im.putpixel(q, colour + (255,))
    return im


def line(im, a, b, colour):
    (x0, y0), (x1, y1) = a, b
    n = max(abs(x1 - x0), abs(y1 - y0), 1)
    for i in range(n + 1):
        x, y = round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)
        if 0 <= x < 16 and 0 <= y < 16:
            im.putpixel((x, y), colour + (255,))


# L'arc, comme celui de Minecraft : les deux pointes en haut a droite et en bas a gauche, le bois bombe vers le haut a gauche.
LIMB = [(13, 1), (12, 1), (11, 1), (10, 2), (9, 2), (8, 2), (7, 3), (6, 3), (5, 4), (4, 5), (3, 6), (3, 7), (2, 8), (2, 9), (2, 10), (1, 11), (1, 12), (1, 13)]


def bow(pull):
    """pull : de combien de pixels la corde est tiree (0 : au repos), vers le bas a droite ; la fleche de lumiere suit."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    top, bottom = (14, 2), (2, 14)
    if pull:
        nock = (8 + pull, 8 + pull)
        line(im, top, nock, STRING)
        line(im, bottom, nock, STRING)
        line(im, (4, 4), nock, STRING_LIGHT)                  # la fleche de lumiere, encochee
    else:
        line(im, top, bottom, STRING)
    for x, y in LIMB:                                          # le cerne, puis le bois
        for dx, dy in ((-1, 0), (0, -1), (1, 0), (0, 1)):
            if 0 <= x + dx < 16 and 0 <= y + dy < 16 and im.getpixel((x + dx, y + dy))[3] == 0:
                im.putpixel((x + dx, y + dy), BOW_EDGE + (255,))
    for i, (x, y) in enumerate(LIMB):
        end = min(i, len(LIMB) - 1 - i)
        colour = GOLD if end < 2 else NAVY if abs(i - (len(LIMB) - 1) / 2) < 1.6 else BOW_WOOD if end % 3 else BOW_SHADE
        im.putpixel((x, y), colour + (255,))
    for x, y in ((14, 1), (1, 14)):                            # les deux crosses dorees
        im.putpixel((x, y), GOLD_DARK + (255,))
    if pull:
        im.putpixel((3, 3), STRING_LIGHT + (255,))
        im.putpixel((4, 4), STRING_LIGHT + (255,))
    return im


def images():
    out = {"falchion": grid(FALCHION, FALCHION_COLOURS), "falchion_sainte": grid(FALCHION, SAINTE_COLOURS),
           "epee_createur": createur(), "yumi_fujin": bow(0)}
    for i, pull in enumerate((1, 3, 5)):
        out[f"yumi_fujin_tire_{i}"] = bow(pull)
    return out


def main():
    ims = images()
    if "--apercu" in sys.argv:
        k = 8
        sheet = Image.new("RGBA", (len(ims) * (20 * k) + 2 * k, 24 * k), (198, 198, 198, 255))
        for i, im in enumerate(ims.values()):
            slot = Image.new("RGBA", (18, 18), (139, 139, 139, 255))
            slot.alpha_composite(im, (1, 1))
            sheet.alpha_composite(slot.resize((18 * k, 18 * k), Image.NEAREST), (2 * k + i * 20 * k, 3 * k))
        sheet.save(sys.argv[sys.argv.index("--apercu") + 1])
        return 0
    OUT.mkdir(parents=True, exist_ok=True)
    for name, im in ims.items():
        im.save(OUT / f"{name}.png")
    print("armes en pixel art :", ", ".join(ims))
    return 0


if __name__ == "__main__":
    sys.exit(main())
