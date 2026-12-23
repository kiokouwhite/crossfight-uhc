#!/usr/bin/env python3
"""Le voile d'écran de la Nuée de Papillons de Netsu (hud/EffectHud.veil).

Tant que son clone est en jeu, Netsu regarde le monde depuis une autre dimension, comme à travers un écran : des
lignes de balayage, une teinte froide, des coins assombris, et des papillons bleu clair posés sur l'écran qui battent
des ailes. Huit images de plein écran (camera_overlay) que le plugin fait tourner : overlay_ult/nuee/voile_0..7.png,
dans le pack complet (« overlay.nuee »).

Le papillon est dessiné ici (un machaon : ailes sombres, bande lumineuse, queues aux ailes du bas).

    python3 tools/build_voile_nuee.py [--apercu dossier]
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "overlay_ult" / "nuee"
W, H, IMAGES = 960, 540, 8

SOMBRE, BORD = (14, 22, 46, 255), (40, 70, 120, 255)
BANDE, COEUR, TACHE = (120, 200, 255, 255), (214, 240, 255, 255), (170, 225, 255, 255)


def aile():
    """Une aile droite (le corps est à gauche), 16 x 24."""
    im = Image.new("RGBA", (16, 24), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    d.polygon([(0, 9), (3, 2), (10, 0), (15, 2), (13, 8), (8, 11), (0, 11)], fill=SOMBRE, outline=BORD)
    d.polygon([(0, 11), (8, 11), (12, 13), (11, 17), (8, 18), (9, 22), (7, 23), (6, 19), (3, 17), (0, 13)], fill=SOMBRE, outline=BORD)
    d.polygon([(2, 8), (5, 4), (11, 3), (12, 5), (8, 8), (3, 10)], fill=BANDE)
    d.polygon([(4, 7), (6, 5), (10, 4), (8, 7)], fill=COEUR)
    d.polygon([(1, 12), (7, 12), (9, 14), (6, 15), (2, 14)], fill=BANDE)
    d.line([(2, 13), (6, 13)], fill=COEUR)
    for x, y in ((10, 15), (9, 17), (5, 17), (7, 20)):
        d.point((x, y), fill=TACHE)
    return im


AILE = aile()


def papillon(ouverture):
    """Le papillon vu de dessus, les ailes ouvertes à `ouverture` (1 : à plat, 0,25 : presque fermées)."""
    w = max(2, round(AILE.width * ouverture)); a = AILE.resize((w, AILE.height), Image.NEAREST)
    im = Image.new("RGBA", (w * 2 + 2, AILE.height + 3), (0, 0, 0, 0))
    im.alpha_composite(a, (w + 2, 3)); im.alpha_composite(a.transpose(Image.FLIP_LEFT_RIGHT), (0, 3))
    d = ImageDraw.Draw(im)
    d.rectangle([w, 6, w + 1, 19], fill=(8, 12, 28, 255)); d.rectangle([w, 5, w + 1, 6], fill=BORD)
    d.line([(w, 5), (w - 2, 1)], fill=BORD); d.line([(w + 1, 5), (w + 3, 1)], fill=BORD)       # les antennes
    return im


def voile():
    """Le fond commun : la teinte froide, le balayage, les coins sombres."""
    im = Image.new("RGBA", (W, H)); px = im.load()
    for y in range(H):
        ligne = 0.30 if y % 2 == 0 else 0.10
        for x in range(W):
            d = math.hypot((x - W / 2) / (W / 2), (y - H / 2) / (H / 2))
            coin = min(1.0, max(0.0, (d - 0.55) / 0.75)) ** 1.5
            a = 1 - (1 - ligne) * (1 - 0.92 * coin)
            px[x, y] = (22 + int(20 * (1 - coin)), 10, 52 + int(30 * (1 - coin)), int(255 * a))
    return im


def places(graine=7, n=10):
    """Où les papillons se posent : sur les bords, loin du viseur, du HUD du bas et des cartes des coins du haut."""
    r = random.Random(graine); out = []
    zones = [(340, 50, 800, 110), (30, 120, 140, 400), (840, 40, 930, 105), (50, 380, 280, 480), (680, 400, 900, 480)]
    essais = 0
    while len(out) < n:
        x0, y0, x1, y1 = zones[len(out) % len(zones)]
        x, y = r.uniform(x0, x1), r.uniform(y0, y1)
        essais += 1          # l'ecart demande se relache si une zone est trop petite pour deux papillons
        if all(math.hypot(x - o[0], y - o[1]) > max(40, 90 - essais // 20) for o in out):
            out.append((x, y, r.choice([2, 2, 2, 3, 3]), r.uniform(-40, 40), r.randrange(IMAGES), r.uniform(2, 5)))
    return out


def images():
    fond, pl, out = voile(), places(), []
    for i in range(IMAGES):
        im = fond.copy()
        for x, y, taille, angle, phase, vol in pl:
            t = (i + phase) % IMAGES / IMAGES
            p = papillon(0.3 + 0.7 * abs(math.cos(2 * math.pi * t)))        # deux battements par boucle
            p = p.resize((p.width * taille, p.height * taille), Image.NEAREST).rotate(angle, expand=True, resample=Image.NEAREST)
            yy = y + vol * math.sin(2 * math.pi * t)
            im.alpha_composite(p, (int(x - p.width / 2), int(yy - p.height / 2)))
        out.append(im)
    return out


def main():
    ims = images()
    OUT.mkdir(parents=True, exist_ok=True)
    for i, im in enumerate(ims):
        im.save(OUT / f"voile_{i}.png", optimize=True)
    print(f"{len(ims)} images -> {OUT.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        d = Path(sys.argv[sys.argv.index("--apercu") + 1]); d.mkdir(parents=True, exist_ok=True)
        ims[0].save(d / "voile_0.png")
        g = [papillon(0.3 + 0.7 * abs(math.cos(2 * math.pi * i / IMAGES))) for i in range(IMAGES)]
        w = max(x.width for x in g) * 12
        fr = []
        for x in g:
            c = Image.new("RGBA", (w, x.height * 12), (30, 16, 60, 255)); x = x.resize((x.width * 12, x.height * 12), Image.NEAREST)
            c.alpha_composite(x, ((w - x.width) // 2, 0)); fr.append(c.convert("P", palette=Image.ADAPTIVE))
        fr[0].save(d / "papillon.gif", save_all=True, append_images=fr[1:], duration=150, loop=0)


if __name__ == "__main__":
    main()
