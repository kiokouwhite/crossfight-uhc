#!/usr/bin/env python3
"""L'écran craqué de la Nuée de Papillons (pack complet) : quand le clone de Netsu meurt, son écran se fend.

Usage :  python3 tools/build_craque_netsu.py [--apercu image.png]

Des fêlures de plein écran (960 x 540, étiré par le client) qui partent d'un point d'impact, avec les éclats de verre
entre elles à peine teintés, et, en haut à gauche sous les cartes des capacités, la consigne « Faites un clic droit
pour retourner dans le monde réel » et les secondes qui restent. Montré par hud/EffectHud.crack pendant le vol en
papillons : les fêlures gagnent l'écran en quatre images (entree_0..3), puis une image par seconde restante
(s_10 … s_0), et l'écran se referme en trois images (sortie_0..2) quand elle réapparaît.
  -> resourcepack-prive/assets/crossfight/textures/overlay_ult/craque/*.png (« overlay.craque »).
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "overlay_ult" / "craque"
FONT = Path(__file__).resolve().parent / "police" / "crossfight_texte.ttf"
W, H = 960, 540
S = 2                                   # dessiné deux fois plus grand, puis réduit : des traits fins et lisses
IMPACT = (0.57 * W, 0.43 * H)
SECONDES = 10
TEXTE = ("Faites un clic droit pour retourner", "dans le monde réel")
TEXTE_X, TEXTE_Y = 10, 136              # sous les cartes des capacités (elles vont jusqu'à 315 x 128)
VERRE, OMBRE = (232, 244, 255), (6, 8, 20)
ROSE = (255, 120, 190)


def felures(graine=11):
    """Les fêlures : [(points, largeur)], du point d'impact vers les bords, avec leurs branches et leurs anneaux."""
    r = random.Random(graine)
    n = 13
    angles = sorted((k + r.uniform(-0.32, 0.32)) * 2 * math.pi / n for k in range(n))
    rayons, traits = [], []
    for a in angles:
        pts, x, y, d = [IMPACT], IMPACT[0], IMPACT[1], a
        while -40 < x < W + 40 and -40 < y < H + 40:
            pas = r.uniform(18, 46)
            d += r.uniform(-0.22, 0.22)
            x, y = x + math.cos(d) * pas, y + math.sin(d) * pas
            pts.append((x, y))
            if len(pts) > 3 and r.random() < 0.3:                      # une branche qui s'écarte et meurt vite
                b, bx, by, bd = [(x, y)], x, y, d + r.choice((-1, 1)) * r.uniform(0.4, 0.9)
                for _ in range(r.randint(2, 5)):
                    bp = r.uniform(14, 34)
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


def couche(rayons, traits, part):
    """Les fêlures poussées jusqu'à {part} (0 à 1) de leur longueur, sur une image transparente."""
    im = Image.new("RGBA", (W * S, H * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im, "RGBA")
    r = random.Random(5)
    plus_long = max(len(p) for p in rayons)
    vus = max(2, int(round(plus_long * part)))
    if part >= 1:
        # Les éclats entre deux fêlures voisines : à peine teintés, chacun à sa façon, comme du verre qui dévie la lumière.
        for k in range(len(rayons)):
            a, b = rayons[k], rayons[(k + 1) % len(rayons)]
            poly = a + b[::-1]
            d.polygon([(x * S, y * S) for x, y in poly], fill=(*VERRE, r.choice((0, 7, 12, 18, 26))))
    for pts, largeur, depart in traits:
        fin = vus - depart if depart else vus
        p = pts[:max(0, fin)] if depart == 0 or len(pts) > 2 else (pts if vus > depart else [])
        if len(p) < 2:
            continue
        xy = [(x * S, y * S) for x, y in p]
        d.line([(x + 1.5 * S, y + 1.5 * S) for x, y in xy], fill=(*OMBRE, 150), width=max(1, int(largeur * S)))
        d.line(xy, fill=(*VERRE, 235), width=max(1, int(largeur * S)), joint="curve")
    if part >= 0.3:                                                    # le point d'impact, broyé
        cx, cy = IMPACT
        for _ in range(26):
            a, l = r.uniform(0, 2 * math.pi), r.uniform(4, 15)
            d.line([(cx * S, cy * S), ((cx + math.cos(a) * l) * S, (cy + math.sin(a) * l) * S)], fill=(*VERRE, 200), width=S)
    return im.resize((W, H), Image.LANCZOS)


def consigne(im, secondes):
    d = ImageDraw.Draw(im, "RGBA")
    petit, grand = ImageFont.truetype(str(FONT), 24), ImageFont.truetype(str(FONT), 48)

    def ecrire(x, y, texte, police, couleur):
        for dx, dy in ((-2, 0), (2, 0), (0, -2), (0, 2), (2, 2), (-2, 2), (2, -2), (-2, -2)):
            d.text((x + dx, y + dy), texte, font=police, fill=(*OMBRE, 235))
        d.text((x, y), texte, font=police, fill=(*couleur, 255))

    y = TEXTE_Y
    for ligne in TEXTE:
        ecrire(TEXTE_X, y, ligne, petit, VERRE)
        y += 28
    ecrire(TEXTE_X, y + 2, f"{secondes} s", grand, ROSE)
    return im


def images():
    rayons, traits = felures()
    pleine = couche(rayons, traits, 1.0)
    out = {}
    for i, part in enumerate((0.22, 0.5, 0.8, 1.0)):
        im = couche(rayons, traits, part)
        if i == 0:                                                     # le choc : un éclair blanc bref
            im = Image.alpha_composite(Image.new("RGBA", (W, H), (255, 255, 255, 70)), im)
        out[f"entree_{i}"] = consigne(im, SECONDES)
    for s in range(SECONDES + 1):
        out[f"s_{s}"] = consigne(pleine.copy(), s)
    for i, force in enumerate((0.7, 0.4, 0.15)):
        im = pleine.copy()
        im.putalpha(im.getchannel("A").point(lambda v: int(v * force)))
        out[f"sortie_{i}"] = im
    return out


def main():
    ims = images()
    OUT.mkdir(parents=True, exist_ok=True)
    for nom, im in ims.items():
        im.save(OUT / f"{nom}.png", optimize=True)
    print(f"{len(ims)} images dans {OUT.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        fond = Image.new("RGBA", (W, H), (58, 84, 70, 255))
        planche = Image.new("RGBA", (W * 2 + 10, H * 2 + 10), (20, 20, 24, 255))
        for k, nom in enumerate(("entree_0", "entree_2", "s_10", "s_3")):
            planche.paste(Image.alpha_composite(fond, ims[nom]), ((W + 10) * (k % 2), (H + 10) * (k // 2)))
        planche.save(sys.argv[sys.argv.index("--apercu") + 1])


if __name__ == "__main__":
    main()
