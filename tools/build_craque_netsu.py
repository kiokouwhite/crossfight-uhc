#!/usr/bin/env python3
"""L'écran craqué de la Nuée de Papillons (pack complet) : quand le clone de Netsu meurt, son écran se fend.

Usage :  python3 tools/build_craque_netsu.py [--apercu image.png]

Tant que le clone vit, Netsu regarde le monde à travers un écran (le voile, tools/build_voile_nuee.py). À sa mort,
c'est cet écran-là qui se brise : le même fond (teinte froide, lignes de balayage, coins sombres), fendu par des
fêlures de lumière bleue, les éclats entre elles plus sombres ou plus clairs, quelques-uns éteints. Le milieu de
l'écran est tombé : une grande zone y reste dégagée (ZONE) pour voir où l'on va, les fêlures ne tiennent que sur le
pourtour et la bordent (aucun trait ne souligne la cassure). Montré par hud/EffectHud.crack pendant le vol en papillons : les fêlures gagnent l'écran
en quatre images (entree_0..3), l'écran reste brisé (plein), puis s'efface en trois images (sortie_0..2) quand elle
réapparaît. La consigne du clic droit et les secondes sont sur la carte de la capacité, en haut à gauche
(tools/build_actifs.py, variante « v » de netsu_papillons).
  -> resourcepack-prive/assets/crossfight/textures/overlay_ult/craque/*.png (« overlay.craque »).
"""
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_voile_nuee as voile_nuee  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "overlay_ult" / "craque"
W, H = voile_nuee.W, voile_nuee.H       # 1920 x 1080, comme le voile
# La zone du milieu qui reste dégagée, pour voir où l'on va : un rectangle arrondi, en parts de l'écran (centre, demi-
# largeur, demi-hauteur). Les fêlures ne tiennent que sur le pourtour ; l'écran des Ailes Éphémères
# (tools/build_vitesse_ailes.py) laisse la même zone libre.
ZONE = (0.525, 0.505, 0.385, 0.375)
IMPACT = (ZONE[0] * W, ZONE[1] * H)


def zone(w, h, dents=0, graine=3):
    """Pour chaque pixel d'une image w x h, sa place par rapport à la zone dégagée : moins de 1 dedans, 1 sur son bord,
    plus au-delà. Avec `dents`, le bord est brisé en autant de pans irréguliers (du verre cassé, pas un hublot)."""
    yy, xx = np.mgrid[0:h, 0:w]
    dx, dy = (xx / w - ZONE[0]) / ZONE[2], (yy / h - ZONE[1]) / ZONE[3]
    s = (np.abs(dx) ** 4 + np.abs(dy) ** 4) ** 0.25
    if dents:
        r = random.Random(graine)
        ecarts = np.array([r.uniform(-0.09, 0.07) for _ in range(dents)])
        u = (np.arctan2(dy, dx) + np.pi) / (2 * np.pi) * dents
        k = u.astype(int) % dents
        f = u - np.floor(u)
        s = s / (1 + ecarts[k] * (1 - f) + ecarts[(k + 1) % dents] * f)
    return s
# Les couleurs du voile : la lumière de ses papillons pour les fêlures, sa nuit pour les éclats.
LUEUR, COEUR, NUIT = voile_nuee.BANDE[:3], voile_nuee.COEUR[:3], (10, 8, 34)


def felures(graine=11):
    """Les fêlures : [(points, largeur)], du point d'impact vers les bords, avec leurs branches et leurs anneaux."""
    r = random.Random(graine)
    n = 13
    angles = sorted((k + r.uniform(-0.32, 0.32)) * 2 * math.pi / n for k in range(n))
    rayons, traits = [], []
    for a in angles:
        pts, x, y, d = [IMPACT], IMPACT[0], IMPACT[1], a
        while -80 < x < W + 80 and -80 < y < H + 80:
            pas = r.uniform(36, 92)
            d += r.uniform(-0.22, 0.22)
            x, y = x + math.cos(d) * pas, y + math.sin(d) * pas
            pts.append((x, y))
            if len(pts) > 3 and r.random() < 0.3:                      # une branche qui s'écarte et meurt vite
                b, bx, by, bd = [(x, y)], x, y, d + r.choice((-1, 1)) * r.uniform(0.4, 0.9)
                for _ in range(r.randint(2, 5)):
                    bp = r.uniform(28, 68)
                    bd += r.uniform(-0.3, 0.3)
                    bx, by = bx + math.cos(bd) * bp, by + math.sin(bd) * bp
                    b.append((bx, by))
                traits.append((b, 1.0, len(pts)))
        rayons.append(pts)
        traits.append((pts, 1.7, 0))
    # Des anneaux brisés autour de l'impact : des cordes d'une fêlure à sa voisine.
    for rang in (2, 4, 7):
        for k in range(n):
            a, b = rayons[k], rayons[(k + 1) % n]
            if rang < len(a) and rang < len(b) and r.random() < 0.72:
                traits.append(([a[rang], b[rang]], 1.0, rang))
    return rayons, traits


def couche(fond, rayons, traits, part):
    """L'écran du voile, fendu jusqu'à {part} (0 à 1) de la longueur des fêlures."""
    r = random.Random(5)
    plus_long = max(len(p) for p in rayons)
    vus = max(2, int(round(plus_long * part)))
    im = fond.copy()
    if part >= 1:
        # Les éclats entre deux fêlures voisines : chacun dévie la lumière à sa façon. Certains s'assombrissent
        # (la nuit du voile), d'autres s'éclairent, un sur cinq s'éteint presque.
        eclats = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        d = ImageDraw.Draw(eclats, "RGBA")
        for k in range(len(rayons)):
            a, b = rayons[k], rayons[(k + 1) % len(rayons)]
            sort = r.random()
            teinte = (*NUIT, 150) if sort < 0.2 else (*NUIT, r.choice((40, 70))) if sort < 0.6 else (*LUEUR, r.choice((14, 24, 34)))
            d.polygon(a + b[::-1], fill=teinte)
        im = Image.alpha_composite(im, eclats)
    lignes = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(lignes, "RGBA")
    for pts, largeur, depart in traits:
        fin = vus - depart if depart else vus
        p = pts[:max(0, fin)] if depart == 0 or len(pts) > 2 else (pts if vus > depart else [])
        if len(p) >= 2:
            d.line(p, fill=(*LUEUR, 255), width=max(2, int(largeur * 2.4)), joint="curve")
    if part >= 0.3:                                                    # le point d'impact, broyé
        for _ in range(30):
            a, l = r.uniform(0, 2 * math.pi), r.uniform(8, 34)
            d.line([IMPACT, (IMPACT[0] + math.cos(a) * l, IMPACT[1] + math.sin(a) * l)], fill=(*LUEUR, 255), width=2)
    # Une lueur bleue autour de chaque fêlure, un trait sombre juste dessous (le verre a une épaisseur), le coeur clair.
    halo = lignes.filter(ImageFilter.GaussianBlur(7))
    halo.putalpha(halo.getchannel("A").point(lambda v: min(255, int(v * 1.5))))
    ombre = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ombre.paste((*NUIT, 200), (3, 3), lignes.getchannel("A"))
    coeur = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    coeur.paste((*COEUR, 255), (0, 0), lignes.filter(ImageFilter.MinFilter(3)).getchannel("A"))
    dessus = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    for c in (halo, ombre, lignes, coeur):
        dessus = Image.alpha_composite(dessus, c)
    return im, dessus


def ouvre(brise, s, portee=None):
    """Ne garde de l'écran brisé que le pourtour : le milieu est tombé. Pas de trait le long de la cassure : le fond
    s'efface en douceur vers la zone dégagée, et ce sont les fêlures qui la bordent, en s'y avançant un peu avant de
    s'éteindre. `portee` : jusqu'où les fêlures ont gagné depuis ce bord (None : tout l'écran)."""
    fond, dessus = (np.array(c).astype(float) for c in brise)
    fond[..., 3] *= np.clip((s - 0.96) / 0.14, 0, 1)
    dessus[..., 3] *= np.clip((s - 0.74) / 0.22, 0, 1)
    if portee is not None:
        for c in (fond, dessus):
            c[..., 3] *= np.clip((1 + portee - s) / 0.06, 0, 1)
    return Image.alpha_composite(Image.fromarray(fond.astype(np.uint8), "RGBA"), Image.fromarray(dessus.astype(np.uint8), "RGBA"))


def images():
    fond = voile_nuee.voile()
    rayons, traits = felures()
    brise = couche(fond, rayons, traits, 1.0)
    s = zone(W, H, dents=46)
    pleine = ouvre(brise, s)
    out = {"plein": pleine}
    for i, portee in enumerate((0.10, 0.24, 0.45, None)):             # les fêlures gagnent les bords depuis la cassure
        im = ouvre(brise, s, portee)
        if i == 0:                                                     # le choc : un éclair bleu pâle, bref
            im = Image.alpha_composite(im, Image.new("RGBA", (W, H), (*COEUR, 80)))
        out[f"entree_{i}"] = im
    for i, force in enumerate((0.7, 0.4, 0.15)):
        im = pleine.copy()
        im.putalpha(im.getchannel("A").point(lambda v: int(v * force)))
        out[f"sortie_{i}"] = im
    return out


def main():
    ims = images()
    OUT.mkdir(parents=True, exist_ok=True)
    for vieux in OUT.glob("s_*.png"):          # les images « une par seconde » de la première version
        vieux.unlink()
    for nom, im in ims.items():
        im.save(OUT / f"{nom}.png", optimize=True)
    print(f"{len(ims)} images dans {OUT.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        fond = Image.new("RGBA", (W, H), (88, 124, 96, 255))
        planche = Image.new("RGBA", (W * 2 + 20, H * 2 + 20), (20, 20, 24, 255))
        for k, nom in enumerate(("entree_0", "entree_1", "entree_2", "plein")):
            planche.paste(Image.alpha_composite(fond, ims[nom]), ((W + 20) * (k % 2), (H + 20) * (k // 2)))
        planche.resize((planche.width // 2, planche.height // 2), Image.LANCZOS).save(sys.argv[sys.argv.index("--apercu") + 1])


if __name__ == "__main__":
    main()
