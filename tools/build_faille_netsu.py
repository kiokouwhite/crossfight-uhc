#!/usr/bin/env python3
"""L'écran de la faille (pack complet) : ce que Netsu voit quand elle rouvre le monde à la fin de la Nuée de Papillons.

Usage :  python3 tools/build_faille_netsu.py [--apercu image.png]

À la réapparition, elle sort d'une faille qu'elle ouvre de ses mains (Netsu.NueeDePapillons.land). Les autres voient
la déchirure dans l'air ; elle, à la première personne, la voit s'ouvrir sur tout son écran : la nuit de l'autre
dimension, une fente de lumière en zigzag au milieu (elle la saisit), qui s'écarte sur le monde entre trois lueurs
(le bleu, le violet et le rouge des failles), puis la déchirure passe les bords de l'écran quand elle la franchit.
Quatorze images de plein écran en demi-définition, montrées par hud/EffectHud.rift, deux ticks chacune.
  -> resourcepack-prive/assets/crossfight/textures/overlay_ult/faille/ouvre_0..13.png (« overlay.faille »).
"""
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "overlay_ult" / "faille"
W, H = 960, 540
NUIT = np.array([8, 6, 28.])
BLANC, BLEU, VIOLET, ROUGE = (np.array(c, float) for c in ((225, 240, 255), (70, 120, 255), (150, 70, 230), (225, 50, 80)))
# Pour chaque image : la demi-largeur de l'ouverture (part de l'écran), sa hauteur (part de l'écran), la force de la nuit.
# Cinq images la fente fermée (elle la saisit), quatre où elle l'écarte, puis elle la franchit.
IMAGES = [(0.002, 0.45, 0.60), (0.002, 0.58, 0.85), (0.003, 0.68, 1.0), (0.003, 0.74, 1.0), (0.004, 0.78, 1.0),
          (0.03, 0.86, 1.0), (0.09, 0.95, 1.0), (0.17, 1.05, 1.0), (0.26, 1.2, 1.0),
          (0.38, 1.5, 0.95), (0.55, 2.0, 0.85), (0.80, 2.8, 0.65), (1.15, 3.8, 0.4), (1.6, 5.0, 0.18)]


def profil(graine=4, n=14):
    """Le zigzag de la déchirure : pour chaque ligne de l'écran, l'écart de son milieu et de sa largeur."""
    r = random.Random(graine)
    pts = np.linspace(-2.5, 3.5, n * 6)                     # bien au-delà de l'écran : la faille finit plus haute que lui
    ecart = np.cumsum([r.uniform(-1, 1) for _ in pts]); ecart -= np.interp(0.5, pts, ecart)
    large = np.array([r.uniform(0.72, 1.25) for _ in pts])
    return pts, ecart * 0.012, large


def image(demi, haut, nuit, prof):
    pts, ecart, large = prof
    yy, xx = np.mgrid[0:H, 0:W]
    v = yy / H
    u = (v - 0.5) / haut                                    # -0.5 en haut de la faille, 0.5 en bas
    forme = np.clip(np.cos(np.pi * np.clip(u, -0.5, 0.5)), 0, 1) ** 0.8
    cx = 0.5 + np.interp(v, pts, ecart) * (1 + demi * 6)
    hw = demi * forme * np.interp(v, pts, large)
    d = (np.abs(xx / W - cx) - hw) * W                      # en pixels : négatif dans l'ouverture
    dedans = (np.abs(u) < 0.5)
    k = 1 + demi * 9                                        # les lueurs s'épaississent quand la faille s'ouvre
    px = np.zeros((H, W, 4))
    px[..., :3] = NUIT; px[..., 3] = 240 * nuit
    for couleur, debut, fin, force in ((ROUGE, 9 * k, 16 * k, 0.75), (VIOLET, 4 * k, 9 * k, 0.9), (BLEU, 1.2 * k, 4 * k, 1.0), (BLANC, -1.0, 1.2 * k, 1.0)):
        m = (np.clip((d - debut) / 1.5 + 1, 0, 1) * np.clip((fin - d) / (2.5 * k) + 1, 0, 1) * force * dedans)[..., None]
        px[..., :3] = px[..., :3] * (1 - m) + couleur * m
        px[..., 3:] = np.maximum(px[..., 3:], 255 * m * min(1, nuit + 0.35))
    ouvert = np.clip(-d / 1.5, 0, 1) * dedans               # le monde, de l'autre côté
    px[..., 3] *= 1 - ouvert
    return Image.fromarray(np.clip(px, 0, 255).astype(np.uint8), "RGBA")


def main():
    prof = profil()
    ims = [image(*p, prof) for p in IMAGES]
    OUT.mkdir(parents=True, exist_ok=True)
    for i, im in enumerate(ims):
        im.save(OUT / f"ouvre_{i}.png", optimize=True)
    print(f"{len(ims)} images dans {OUT.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        fond = Image.new("RGBA", (W, H), (88, 124, 96, 255))
        planche = Image.new("RGBA", (W * 4 // 2 + 30, H * 3 // 2 + 20), (20, 20, 24, 255))
        for k, im in enumerate(ims):
            planche.paste(Image.alpha_composite(fond, im).resize((W // 2, H // 2)), ((W // 2 + 10) * (k % 4), (H // 2 + 10) * (k // 4)))
        planche.save(sys.argv[sys.argv.index("--apercu") + 1])
        fr = [Image.alpha_composite(fond, im).resize((W * 2 // 3, H * 2 // 3)).convert("P", palette=Image.ADAPTIVE) for im in ims]
        fr[0].save(Path(sys.argv[sys.argv.index("--apercu") + 1]).with_suffix(".gif"), save_all=True, append_images=fr[1:], duration=100, loop=0)


if __name__ == "__main__":
    main()
