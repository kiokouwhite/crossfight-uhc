#!/usr/bin/env python3
"""Les images de la simulation d'Anna (la course, game/Runner.java), a partir de deux packs achetes ou offerts par leurs auteurs.

Usage :  python3 tools/build_runner.py

Lit, dans prive/runner/ (jamais versionne : ce sont les oeuvres de leurs auteurs) :
  castle/BG_Castle.png, castle/CastleTileset.png       le pack « 32x32 Castle Tileset » : le fond, les briques du sol, la cage
  coureur/Package/Animations/{Run,Jump,Death}.png      le pack « Pixel Art 2D - Endless Runner » : l'ourson qui court
  coureur/Package/Sprites/Game Objects/Obstacle_*.png  ses trois obstacles
Ecrit, dans resourcepack-prive/assets/crossfight/ : font/runner.json et textures/font/runner_*.png. Sans ces packs, rien
n'est ecrit et la course garde ses rectangles de couleur.

Les images (un point de police par pixel ; game/Runner.java a les memes numeros) :
  E700, E701   le fond, en deux moities de 160 x 164 (Minecraft refuse une image de plus de 256 pixels)
  E702, E703   le sol, en deux moities de 160 x 16
  E710..E712   la course (3 images de 32 x 32)     E713  le saut     E714..E722  la chute (9 images)
  E730..E732   les obstacles au sol (16 x 16)      E733  la cage qui pend (32 x 96)
  E740, E741   l'eclat a ramasser, dessine ici (12 x 12, deux images : il scintille)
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

SHARD = ["....1.......",
         "...121......",
         "..12321.....",
         "..123321....",
         ".12333321...",
         ".123343321..",
         "1233443321..",
         ".123343321..",
         "..1233321...",
         "...12321....",
         "....121.....",
         ".....1......"]
INK = {"1": (38, 62, 110, 255), "2": (74, 132, 190, 255), "3": (140, 214, 236, 255), "4": (240, 252, 255, 255)}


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

    bg = Image.open(need[0]).convert("RGBA").crop((0, 16, 320, 180))             # 320 x 164 : le ciel du haut en moins
    add(bg.crop((0, 0, 160, 164)), 0xE700, "fond_0")
    add(bg.crop((160, 0, 320, 164)), 0xE701, "fond_1")
    tiles = Image.open(need[1]).convert("RGBA")
    row = tiles.crop((353, 0, 448, 16))                                          # le haut d'un mur de briques, 95 pixels
    ground = Image.new("RGBA", (320, 16), (0, 0, 0, 0))
    for x in range(0, 320, row.width):
        ground.alpha_composite(row, (x, 0))
    add(ground.crop((0, 0, 160, 16)), 0xE702, "sol_0")
    add(ground.crop((160, 0, 320, 16)), 0xE703, "sol_1")
    anim = SRC / "coureur" / "Package" / "Animations"
    run = Image.open(anim / "Run.png").convert("RGBA")
    for k in range(run.width // 32):
        add(run.crop((k * 32, 0, k * 32 + 32, 32)), 0xE710 + k, f"course_{k}")
    add(Image.open(anim / "Jump.png").convert("RGBA").crop((0, 0, 32, 32)), 0xE713, "saut")
    death = Image.open(anim / "Death.png").convert("RGBA")
    for k in range(death.width // 32):
        add(death.crop((k * 32, 0, k * 32 + 32, 32)), 0xE714 + k, f"chute_{k}")
    for k in range(3):
        add(Image.open(SRC / "coureur" / "Package" / "Sprites" / "Game Objects" / f"Obstacle_{k + 1}.png"), 0xE730 + k, f"obstacle_{k}")
    add(tiles.crop((96, 544, 128, 640)), 0xE733, "cage")
    for k in range(2):
        im = Image.new("RGBA", (12, 12), (0, 0, 0, 0))
        for y, line in enumerate(SHARD):
            for x, c in enumerate(line):
                if c != ".":
                    im.putpixel((x, y), INK["4" if k == 1 and c == "3" and (x + y) % 3 == 0 else c])
        add(im, 0xE740 + k, f"eclat_{k}")
    (BASE / "font" / "runner.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1), encoding="utf-8")
    print(len(providers), "images de la course")
    return 0


if __name__ == "__main__":
    sys.exit(main())
