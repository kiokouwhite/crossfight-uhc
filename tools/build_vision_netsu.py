#!/usr/bin/env python3
"""L'écran de la Vision Trigonométrique (pack complet) : le monde noir et froid de l'espace que Netsu calcule.

Usage :  python3 tools/build_vision_netsu.py

Un voile bleu nuit de plein écran (480 x 270, étiré par le client), plus sombre vers les bords, montré par
hud/EffectHud.cold à tous ceux qui se trouvent dans l'espace de l'ultime ; il s'installe (entree_0..3) et s'efface
(sortie_0..3) en quatre images. La grille et les formules, elles, sont de vrais objets posés dans le monde par le
plugin (Netsu.VisionTrigonometrique.Grid) : le voile ne fait que refroidir et assombrir ce qu'on voit derrière.
  -> resourcepack-prive/assets/crossfight/textures/overlay_ult/vision/*.png (« overlay.vision »).
Pendant les deux secondes où l'espace s'étire, l'écran est blanc (vision_blanc/, « overlay.vision_blanc »), puis il
bascule au noir.
"""
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "overlay_ult" / "vision"
W, H = 480, 270
NUIT = (5, 9, 34)
FONDU = (0.25, 0.5, 0.75, 0.9)


BLANC = (236, 242, 255)


def voile_blanc(force):
    """Le voile blanc du deploiement : le centre reste lisible, les bords se ferment en blanc."""
    yy, xx = np.mgrid[0:H, 0:W]
    r = np.hypot((xx - W / 2) / (W / 2), (yy - H / 2) / (H / 2))
    alpha = (95 + 115 * np.clip(r, 0, 1.2) ** 1.6) * force
    img = np.zeros((H, W, 4), np.uint8)
    img[..., :3] = BLANC
    img[..., 3] = np.clip(alpha, 0, 235).astype(np.uint8)
    return Image.fromarray(img, "RGBA")


def voile(force):
    yy, xx = np.mgrid[0:H, 0:W]
    r = np.hypot((xx - W / 2) / (W / 2), (yy - H / 2) / (H / 2))
    alpha = (105 + 95 * np.clip(r, 0, 1.2) ** 1.6) * force        # le centre reste lisible, les bords se ferment
    img = np.zeros((H, W, 4), np.uint8)
    img[..., :3] = NUIT
    img[..., 3] = np.clip(alpha, 0, 235).astype(np.uint8)
    return Image.fromarray(img, "RGBA")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    voile(1.0).save(OUT / "froid.png", optimize=True)
    for i, f in enumerate(FONDU):
        voile(f).save(OUT / f"entree_{i}.png", optimize=True)
        voile(FONDU[-1 - i]).save(OUT / f"sortie_{i}.png", optimize=True)
    # Le deploiement : blanc tant que l'espace s'etire (« overlay.vision_blanc »), puis bascule au noir en quatre images.
    out_b = OUT.parent / "vision_blanc"
    out_b.mkdir(parents=True, exist_ok=True)
    voile_blanc(1.0).save(out_b / "blanc.png", optimize=True)
    a, b = np.asarray(voile_blanc(1.0)).astype(float), np.asarray(voile(1.0)).astype(float)
    for i, f in enumerate(FONDU):
        voile_blanc(f).save(out_b / f"entree_{i}.png", optimize=True)
        Image.fromarray((a * (1 - f) + b * f).round().astype(np.uint8), "RGBA").save(out_b / f"bascule_{i}.png", optimize=True)
    print(f"{len(list(OUT.glob('*.png')))} images dans {OUT.relative_to(ROOT)}, {len(list(out_b.glob('*.png')))} dans {out_b.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
