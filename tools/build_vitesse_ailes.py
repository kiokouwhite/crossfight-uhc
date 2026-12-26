#!/usr/bin/env python3
"""L'écran des Ailes Éphémères (pack complet) : l'espace qui se tord et file pendant le dash de Netsu.

Usage :  python3 tools/build_vitesse_ailes.py [--apercu dossier]

Six images de plein écran (960 x 540, étirées par le client), deux ticks chacune, montrées par hud/EffectHud.rush à la place du voile :
des traits de vitesse qui fuient du centre vers les bords, et des anneaux déformés qui s'élargissent, comme si
l'espace se pliait autour d'elle. Le milieu de l'écran reste dégagé (la zone de tools/build_craque_netsu.py) : l'effet
ne tient que sur le pourtour, pour voir où l'on file. Une image posée sur l'écran ne peut pas déformer le monde
lui-même : la torsion est dessinée, pas réfractée.
  -> resourcepack-prive/assets/crossfight/textures/overlay_ult/ailes/vitesse_0..5.png (« overlay.ailes »).
Tout est tiré d'une graine fixe : deux passages donnent les mêmes images.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_craque_netsu as craque  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "overlay_ult" / "ailes"
W, H, IMAGES = 960, 540, 6        # demi-définition : l'image file en un dixième de seconde, et le pack complet frôle la limite du client
FORCE = (0.75, 1.0, 0.9, 0.7, 0.45, 0.2)        # l'effet éclate, puis s'efface
ROSE, CYAN, BLANC, NUIT = np.array([255, 150, 215.]), np.array([140, 225, 255.]), np.array([255, 250, 255.]), np.array([40, 16, 70.])


def images():
    rng = np.random.default_rng(11)
    yy, xx = np.mgrid[0:H, 0:W]
    dx, dy = (xx - W / 2) / (H / 2), (yy - H / 2) / (H / 2)
    r = np.hypot(dx, dy); th = np.arctan2(dy, dx)
    # Les traits : 260 secteurs, un sur trois allumé, chacun avec son départ, sa longueur, sa couleur.
    n = 260
    sect = ((th + np.pi) / (2 * np.pi) * n).astype(int) % n
    dans = ((th + np.pi) / (2 * np.pi) * n) % 1.0
    allume = rng.random(n) < 0.34
    depart, longueur = rng.uniform(0.35, 0.95, n), rng.uniform(0.25, 0.7, n)
    fin = rng.uniform(0.12, 0.5, n)                                     # la finesse du trait dans son secteur
    teinte = np.where(rng.random(n)[:, None] < 0.5, ROSE, np.where(rng.random(n)[:, None] < 0.6, CYAN, BLANC))
    # Le milieu reste dégagé, sur la même zone que l'écran craqué de la Nuée : l'effet ne tient que sur le pourtour.
    libre = np.clip((craque.zone(W, H) - 0.9) / 0.3, 0, 1) ** 1.3
    out = []
    for i in range(IMAGES):
        a0 = depart[sect] + 0.16 * i                                   # ils filent vers les bords
        le = longueur[sect] * (1 + 0.25 * i)
        u = (r - a0) / le
        trait = allume[sect] * (u > 0) * (u < 1) * np.sin(np.pi * np.clip(u, 0, 1)) ** 0.7
        trait = trait * np.clip(1 - np.abs(dans - 0.5) / fin[sect], 0, 1) ** 1.5
        # Les anneaux : l'espace qui se plie, des cercles tordus qui s'élargissent.
        tordu = r * (1 + 0.07 * np.sin(5 * th + 1.3 * i) + 0.04 * np.sin(9 * th - 0.9 * i))
        onde = np.abs(np.sin(11 * (tordu - 0.09 * i)))
        anneau = np.clip((onde - 0.93) / 0.07, 0, 1) * np.clip((r - 0.42) / 0.5, 0, 1) * 0.55
        bord = np.clip((r - 0.75) / 0.9, 0, 1) ** 1.6                   # les bords s'assombrissent : le tunnel
        f = FORCE[i]
        alpha = np.clip(trait * 0.85 + anneau + bord * 0.6, 0, 1) * f * libre
        poids = np.stack([trait, anneau, bord * 0.6], -1) + 1e-6
        rgb = (teinte[sect] * poids[..., :1] + ((ROSE + CYAN) / 2) * poids[..., 1:2] + NUIT * poids[..., 2:3]) / poids.sum(-1, keepdims=True)
        out.append(Image.fromarray(np.dstack([rgb, alpha * 255]).astype(np.uint8), "RGBA"))
    return out


def main():
    ims = images()
    OUT.mkdir(parents=True, exist_ok=True)
    for i, im in enumerate(ims):
        im.save(OUT / f"vitesse_{i}.png", optimize=True)
    print(f"{len(ims)} images -> {OUT.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        d = Path(sys.argv[sys.argv.index("--apercu") + 1]); d.mkdir(parents=True, exist_ok=True)
        for i, im in enumerate(ims):
            im.save(d / f"vitesse_{i}.png")


if __name__ == "__main__":
    main()
