#!/usr/bin/env python3
"""Les images de la simulation d'Anna (la course, game/Runner.java), a partir de deux packs achetes ou offerts par leurs auteurs.

Usage :  python3 tools/build_runner.py

Lit, dans prive/runner/ (jamais versionne : ce sont les oeuvres de leurs auteurs) :
  castle/BG_Castle.png, castle/CastleTileset.png,
  castle/CastleAnimationSheet.png                      le pack « 32x32 Castle Tileset » : la salle du chateau (le fond), les briques du sol, la cage
  coureur/Package/Animations/{Run,Jump,Death}.png      le pack « Pixel Art 2D - Endless Runner » : l'ourson qui court, refait en Anna
  coureur/Package/Sprites/Game Objects/Obstacle_3.png  ses piques, pour les pieges du plafond
Ecrit, dans resourcepack-prive/assets/crossfight/ : font/runner.json et textures/font/runner_*.png. Sans ces packs, rien
n'est ecrit et la course garde ses rectangles de couleur.

Les images (un point de police par pixel ; game/Runner.java a les memes numeros) :
  E750..E779   la salle du chateau (le fond et le sol), 672 x 164, en 42 tranches de 16 pixels de large : la course les
               fait defiler en boucle, a la vitesse des obstacles
  E710..E712   la course d'Anna (3 images de 32 x 32)     E713  le saut     E714..E722  la chute (9 images)
  E7A0..E7A6   la flamme au sol (7 images de 64 x 50)
  E7B0, E7B1   les pieges du plafond : la cage et le pilier de briques, des piques dessous (32 x 91, 32 x 79)
  E7B2         le trou dans le sol (32 x 16)
  E7C0         un carre du noir de la salle (16 x 16) : le fond derriere les tranches, les caches des bords
  E740..E745   la piece a ramasser, qui tourne (6 images de 16 x 16)
Un pixel presque invisible dans le coin en bas a droite fixe la largeur de chaque image : sans lui, le jeu la mesure a
son dernier pixel plein, et l'ourson tremblerait d'une image a l'autre.
"""
import json
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "prive" / "runner"
BASE = ROOT / "resourcepack-prive" / "assets" / "crossfight"
OUT = BASE / "textures" / "font"

# L'ourson du pack, par couleur : son contour, son pelage (clair, ombre, ombre forte), l'interieur des oreilles et le
# museau, les joues et le col, les yeux, le nez.
BEAR = {(79, 69, 104): "b", (175, 127, 194): "a", (144, 133, 208): "c", (140, 118, 190): "d", (244, 196, 212): "e",
        (234, 146, 171): "f", (97, 86, 125): "g", (117, 95, 156): "h"}
OUTLINE, HAIR, HAIR_DARK = (58, 22, 34, 255), (168, 44, 58, 255), (122, 28, 44, 255)
SKIN, BLUSH, MOUTH, EYE = (250, 224, 204, 255), (240, 164, 160, 255), (206, 132, 120, 255), (96, 30, 42, 255)
CLOTH, CLOTH_DARK, GOLD = (160, 40, 58, 255), (116, 28, 46, 255), (236, 200, 96, 255)
# La queue de cheval, a l'arriere de la tete (o : contour, h : cheveux, s : ombre).
PONY = ["..oo...",
        ".ohho..",
        "ohhhho.",
        "ohhsho.",
        "ohhso..",
        "ohso...",
        "ohso...",
        ".oho...",
        ".oho...",
        "..o...."]


def anna(frame: Image.Image) -> Image.Image:
    """Une image de l'ourson, refaite en Anna : plus d'oreilles, des cheveux rouges et leur queue de cheval, un visage,
    une tenue cramoisie au col et au devant dores. Le geste (la course, le saut, la chute) reste celui de l'ourson."""
    px = [[BEAR.get(frame.getpixel((x, y))[:3]) if frame.getpixel((x, y))[3] else None for x in range(32)] for y in range(32)]
    rows = [y for y in range(32) if any(px[y])]
    if not rows:
        return frame
    collar = next((y for y in rows if "".join(c or "." for c in px[y]).count("fffffff")), None)
    if collar is None:
        return frame
    top = rows[0] + 3                                            # le haut de la tete, sous les oreilles
    left = min(x for x in range(32) if px[top + 5][x])
    right = max(x for x in range(32) if px[top + 5][x])
    out = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    for y in range(32):
        for x in range(32):
            c = px[y][x]
            if not c or y < top:
                continue                                         # les oreilles s'en vont
            if c == "b":
                col = OUTLINE
            elif y < collar:                                     # la tete
                hair = y <= top + 4 or x <= left + 2 or (y == top + 5 and (x <= left + 4 or x >= right - 2))
                if y == top:
                    col = OUTLINE
                elif hair:
                    col = HAIR_DARK if c in "cd" else HAIR
                else:
                    col = {"g": EYE, "h": MOUTH, "f": BLUSH}.get(c, SKIN)
            elif y == collar:
                col = GOLD
            else:                                                # le corps
                col = CLOTH_DARK if c in "cd" else CLOTH
            out.putpixel((x, y), col)
    for x in (left - 1, right + 1):                              # les coins du haut de la tete, arrondis
        if 0 <= x < 32:
            out.putpixel((x, top), (0, 0, 0, 0))
    centre = (left + right) // 2 + 1
    for y in range(collar + 1, min(32, collar + 6)):             # le devant dore de la tenue
        for x in (centre - 1, centre):
            if out.getpixel((x, y))[3] and out.getpixel((x, y)) != OUTLINE:
                out.putpixel((x, y), GOLD)
    for dy, line in enumerate(PONY):                             # la queue de cheval, derriere la tete
        for dx, c in enumerate(line):
            x, y = left - 5 + dx, top - 2 + dy
            if c != "." and 0 <= x < 32 and 0 <= y < 32 and (y <= top or not out.getpixel((x, y))[3]):
                out.putpixel((x, y), {"o": OUTLINE, "h": HAIR, "s": HAIR_DARK}[c])
    return out


STRIP = 672                                                      # la salle : 7 fois le motif des briques (96), 42 tranches de 16


def castle(sky: Image.Image, tiles: Image.Image, anims: Image.Image) -> Image.Image:
    """Le fond : une longue salle de chateau, 672 x 164, qui se raccorde a elle-meme (elle defile en boucle). Un mur
    sombre, un plafond et un sol de briques, des fenetres gothiques par lesquelles on voit le ciel du pack, des pans de
    mur aux yeux rouges, des torches, des herses."""
    bg = Image.new("RGBA", (STRIP, 164), (9, 10, 20, 255))
    brick = Image.new("RGBA", (96, 16), (9, 10, 20, 255))
    brick.alpha_composite(tiles.crop((352, 0, 448, 16)))
    for x in range(0, STRIP, 96):                                # le plafond et le sol
        bg.alpha_composite(brick, (x, 0))
        bg.alpha_composite(brick, (x, 148))
    window = tiles.crop((352, 384, 416, 512))
    # Les carreaux sont les trous de la fenetre qui ne touchent pas son bord : on y voit le ciel du pack.
    outside, todo = set(), [(x, y) for x in range(64) for y in range(128) if x in (0, 63) or y in (0, 127)]
    while todo:
        x, y = todo.pop()
        if (x, y) in outside or not (0 <= x < 64 and 0 <= y < 128) or window.getpixel((x, y))[3]:
            continue
        outside.add((x, y))
        todo += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]

    def glazed(at: int) -> Image.Image:
        pane, view = window.copy(), sky.crop((at, 30, at + 64, 158))
        for y in range(128):
            for x in range(64):
                if not pane.getpixel((x, y))[3] and (x, y) not in outside:
                    pane.putpixel((x, y), view.getpixel((x, y)))
        return pane

    wall, torch, gate = tiles.crop((0, 256, 160, 384)), tiles.crop((672, 544, 704, 576)), anims.crop((0, 0, 32, 64))
    bg.alpha_composite(glazed(120), (6, 18))
    bg.alpha_composite(wall, (76, 20))
    bg.alpha_composite(torch, (244, 72))
    bg.alpha_composite(gate, (284, 84))
    bg.alpha_composite(torch, (326, 72))
    bg.alpha_composite(glazed(20), (366, 18))
    bg.alpha_composite(wall.transpose(Image.FLIP_LEFT_RIGHT), (438, 20))
    bg.alpha_composite(glazed(230), (602, 18))
    return bg


def main() -> int:
    need = [SRC / "castle" / "BG_Castle.png", SRC / "castle" / "CastleTileset.png", SRC / "coureur" / "Package" / "Animations" / "Run.png"]
    if not all(p.is_file() for p in need):
        print("packs absents (prive/runner/) : rien a faire")
        return 0
    OUT.mkdir(parents=True, exist_ok=True)
    (BASE / "font").mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("runner_*.png"):
        old.unlink()
    providers = []

    def add(im: Image.Image, code: int, name: str):
        im = im.convert("RGBA")
        if im.getpixel((im.width - 1, im.height - 1))[3] == 0:
            im.putpixel((im.width - 1, im.height - 1), (255, 255, 255, 2))      # largeur fixe : voir plus haut
        im.save(OUT / f"runner_{name}.png")
        providers.append({"type": "bitmap", "file": f"crossfight:font/runner_{name}.png", "height": im.height, "ascent": im.height, "chars": [chr(code)]})

    tiles = Image.open(need[1]).convert("RGBA")
    bg = castle(Image.open(need[0]).convert("RGBA"), tiles, Image.open(SRC / "castle" / "CastleAnimationSheet.png").convert("RGBA"))
    for k in range(STRIP // 16):                                 # la salle, en tranches de 16 pixels : elle defile
        add(bg.crop((k * 16, 0, k * 16 + 16, 164)), 0xE750 + k, f"salle_{k:02d}")
    anim = SRC / "coureur" / "Package" / "Animations"
    run = Image.open(anim / "Run.png").convert("RGBA")
    for k in range(run.width // 32):
        add(anna(run.crop((k * 32, 0, k * 32 + 32, 32))), 0xE710 + k, f"course_{k}")
    add(anna(Image.open(anim / "Jump.png").convert("RGBA").crop((0, 0, 32, 32))), 0xE713, "saut")
    death = Image.open(anim / "Death.png").convert("RGBA")
    for k in range(death.width // 32):
        add(anna(death.crop((k * 32, 0, k * 32 + 32, 32))), 0xE714 + k, f"chute_{k}")
    anims = Image.open(SRC / "castle" / "CastleAnimationSheet.png").convert("RGBA")
    for k in range(7):                                           # la flamme au sol : sept images de 64 x 50, le pied en bas
        add(anims.crop((k * 64, 80, k * 64 + 64, 130)), 0xE7A0 + k, f"flamme_{k}")
    # Les pieges du plafond : des piques (celles du pack du coureur, retournees) sous la cage et sous un pilier de briques.
    spike = Image.open(SRC / "coureur" / "Package" / "Sprites" / "Game Objects" / "Obstacle_3.png").convert("RGBA").transpose(Image.FLIP_TOP_BOTTOM).crop((0, 1, 16, 16))
    for code, name, body in ((0xE7B0, "cage", tiles.crop((96, 564, 128, 640))), (0xE7B1, "pilier", tiles.crop((353, 96, 385, 160)))):
        trap = Image.new("RGBA", (32, body.height + 15), (0, 0, 0, 0))
        trap.alpha_composite(body, (0, 0))
        trap.alpha_composite(spike, (0, body.height))
        trap.alpha_composite(spike, (16, body.height))
        add(trap, code, name)
    hole = Image.new("RGBA", (32, 16), (9, 10, 20, 255))         # le trou dans le sol : le noir de la salle, deux bords de brique
    for y in range(16):
        hole.putpixel((0, y), (38, 50, 78, 255))
        hole.putpixel((31, y), (38, 50, 78, 255))
    add(hole, 0xE7B2, "trou")
    # Un carre du noir de la salle : etire, il fait le fond derriere les tranches et les caches des bords. (Une image, et
    # non le fond de couleur d'un affichage de texte : sur certains clients, ce fond-la ne cache pas ce qui est derriere.)
    add(Image.new("RGBA", (16, 16), (9, 10, 20, 255)), 0xE7C0, "noir")
    for k in range(6):                                           # la piece qui tourne : six images de 16 x 16
        add(anims.crop((k * 16, 144, k * 16 + 16, 160)), 0xE740 + k, f"piece_{k}")
    (BASE / "font" / "runner.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1), encoding="utf-8")
    print(len(providers), "images de la course")
    return 0


if __name__ == "__main__":
    sys.exit(main())
