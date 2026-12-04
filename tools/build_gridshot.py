#!/usr/bin/env python3
"""Les images du tir d'Hyrule (Gridshot) : la police "gridshot" du pack public.

Usage :  python3 tools/build_gridshot.py   (puis tools/build_pack.py)

Ecrit    resourcepack/assets/crossfight/textures/font/gridshot_boule.png   une boule cyan ombree, comme une cible de
                                                                         jeu de visee (dessinee ici, 64 x 64)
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
SIZE, SS = 64, 4                      # la boule, et le sur-echantillonnage qui adoucit son bord


def ball():
    n = SIZE * SS
    y, x = np.mgrid[0:n, 0:n].astype(np.float64)
    r = n / 2 - SS * 1.5                 # un pixel et demi de marge
    u, v = (x + 0.5 - n / 2) / r, (y + 0.5 - n / 2) / r
    d2 = u * u + v * v
    inside = d2 <= 1
    z = np.sqrt(np.clip(1 - d2, 0, 1))
    normal = np.stack([u, -v, z], -1)
    light = np.array([-0.45, 0.55, 0.70])
    light /= np.linalg.norm(light)
    lambert = np.clip(normal @ light, 0, 1)
    half = light + np.array([0, 0, 1.0])
    half /= np.linalg.norm(half)
    spec = np.clip(normal @ half, 0, 1) ** 36
    rim = (1 - z) ** 2.5                  # le bord s'assombrit un peu : la boule se detache du fond
    base = np.array([36, 196, 232], dtype=np.float64)
    col = base * (0.42 + 0.68 * lambert)[..., None] * (1 - 0.35 * rim)[..., None] + 255 * 0.55 * spec[..., None]
    col = np.clip(col, 0, 255)
    alpha = inside.astype(np.float64) * 255
    big = np.dstack([col, alpha]).astype(np.uint8)
    # moyenne par blocs (sur-echantillonnage), couleur ponderee par l'alpha
    big = big.reshape(SIZE, SS, SIZE, SS, 4).astype(np.float64)
    a = big[..., 3].mean(axis=(1, 3))
    rgb = (big[..., :3] * big[..., 3:4]).sum(axis=(1, 3)) / np.maximum(big[..., 3:4].sum(axis=(1, 3)), 1e-6)
    out = np.dstack([rgb, a])
    # le texte du jeu jette les points presque transparents : on arrondit le bord plutot que de le perdre
    out[..., 3] = np.where(out[..., 3] < 40, 0, np.maximum(out[..., 3], 90))
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA")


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
