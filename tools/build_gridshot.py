#!/usr/bin/env python3
"""Les images du tir d'Hyrule (Gridshot) : la police "gridshot" du pack public.

Usage :  python3 tools/build_gridshot.py   (puis tools/build_pack.py)

Ecrit    resourcepack/assets/crossfight/textures/font/gridshot_boule.png   une boule cyan en pixel art (dessinee ici,
                                                                         16 x 16, montree en 64)
         resourcepack/assets/crossfight/font/gridshot.json               la police :
             U+E900          la boule
             U+E910..E919    les fissures de la pierre, du premier au dixieme stade : celles du jeu
                             (minecraft:block/destroy_stage_N), seulement nommees, rien n'est copie

Le plugin (game/Gridshot.java) pose ces images sur son tableau ; sans le pack, les boules sont des coeurs de la mer
et la pierre n'a pas de fissures (sa jauge suffit).
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
PACK = ROOT / "resourcepack" / "assets" / "crossfight"
SIZE, N = 64, 16                      # la taille a l'ecran, et celle du dessin : 16 x 16, agrandi sans lissage
# du contour au reflet : le pixel art du reste de l'interface, en aplats
PAL = [(14, 60, 78), (22, 120, 146), (38, 178, 204), (92, 226, 232), (190, 250, 250), (255, 255, 255)]


def ball():
    im = np.zeros((N, N, 4), np.uint8)
    c, r = (N - 1) / 2, 7.9
    light = np.array([-0.5, -0.6, 0.62])
    light /= np.linalg.norm(light)

    def inside(x, y):
        return 0 <= x < N and 0 <= y < N and (x - c) ** 2 + (y - c) ** 2 <= r * r

    for y in range(N):
        for x in range(N):
            if not inside(x, y):
                continue
            edge = any(not inside(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            u, v = (x - c) / r, (y - c) / r
            lit = u * light[0] + v * light[1] + max(0.0, 1 - u * u - v * v) ** 0.5 * light[2]
            k = 0 if edge else 1 if lit < 0.25 else 2 if lit < 0.62 else 3 if lit < 0.9 else 4
            im[y, x] = (*PAL[k], 255)
    for x, y in ((5, 4), (4, 5)):         # le reflet
        im[y, x] = (*PAL[5], 255)
    return Image.fromarray(im, "RGBA")


def main():
    (PACK / "textures" / "font").mkdir(parents=True, exist_ok=True)
    ball().save(PACK / "textures" / "font" / "gridshot_boule.png")
    providers = [{"type": "bitmap", "file": "crossfight:font/gridshot_boule.png", "height": SIZE, "ascent": SIZE, "chars": [""]}]
    for k in range(10):
        providers.append({"type": "bitmap", "file": f"minecraft:block/destroy_stage_{k}.png", "height": 16, "ascent": 16, "chars": [chr(0xE910 + k)]})
    (PACK / "font" / "gridshot.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1) + "\n", encoding="utf-8")
    print("gridshot : la boule et les dix fissures")


if __name__ == "__main__":
    main()
