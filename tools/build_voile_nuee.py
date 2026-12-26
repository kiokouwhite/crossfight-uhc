#!/usr/bin/env python3
"""Le voile d'écran de la Nuée de Papillons de Netsu (hud/EffectHud.veil).

Tant que son clone est en jeu, Netsu regarde le monde depuis une autre dimension, comme à travers un écran : des
lignes de balayage, une teinte froide, des coins assombris, et des papillons bleu clair posés sur l'écran qui battent
des ailes et volent en rondes sur les côtés. Trente-six images de plein écran (camera_overlay) que le plugin fait
tourner : overlay_ult/nuee/voile_0..35.png, dans le pack complet (« overlay.nuee »).
L'écran s'allume et s'éteint : huit images d'apparition (entree_0..7) et huit de disparition (sortie_0..7), où le voile
s'ouvre en bande depuis le milieu entre deux traits de lumière pendant que les papillons arrivent du dehors.

Le papillon est le modèle low poly de LowPolyFigures (Printables, CC-BY), s'il est là : prive/modeles/
papillon_printables/papillon.stl, rendu ici en bleu (bord des ailes sombre, intérieur clair, corps sombre), les ailes
battant autour du corps sans que le papillon tourne. Sans ce fichier, un papillon dessiné ici le remplace (un
machaon : ailes sombres, bande lumineuse, queues aux ailes du bas).

    python3 tools/build_voile_nuee.py [--apercu dossier]
"""
import math
import random
import struct
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "overlay_ult" / "nuee"
W, H, IMAGES = 1920, 1080, 12
MODELE = ROOT / "prive" / "modeles" / "papillon_printables" / "papillon.stl"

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


def modele():
    """Les douze poses du papillon low poly (un battement d'ailes complet), en 480 px, ou None sans le modèle."""
    if not MODELE.exists():
        return None
    b = MODELE.read_bytes(); n = struct.unpack("<I", b[80:84])[0]
    V = np.frombuffer(b, dtype=np.dtype([("n", "<f4", 3), ("v", "<f4", (3, 3)), ("a", "<u2")]), count=n, offset=84)["v"].astype(float)
    C = V.mean(1)
    corps = np.abs(V[:, :, 0]).max(1) < 0.05
    loin = np.clip(np.hypot(C[:, 0], C[:, 1]) / 0.6, 0, 1)
    sombre, clair, moyen, vif = np.array([20, 26, 48.]), np.array([226, 246, 255.]), np.array([120, 200, 250.]), np.array([52, 140, 232.])
    t = loin[:, None]
    teinte = np.where(t < 0.5, clair + (moyen - clair) * (t / 0.5), moyen + (vif - moyen) * ((t - 0.5) / 0.5))
    teinte[corps] = sombre
    S, out = 960, []
    for i in range(IMAGES):
        flap = 0.12 + 1.0 * (0.5 - 0.5 * math.cos(2 * math.pi * i / IMAGES))
        Wv = V.copy()
        x, z = Wv[:, :, 0], Wv[:, :, 2]; r = np.maximum(0, np.abs(x) - 0.03)
        Wv[:, :, 0] = np.sign(x) * (np.minimum(np.abs(x), 0.03) + r * math.cos(flap)); Wv[:, :, 2] = z + r * math.sin(flap)
        ci, si = math.cos(-0.3), math.sin(-0.3)
        T = Wv @ np.array([[1, 0, 0], [0, ci, -si], [0, si, ci]]).T
        nr = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]); nr /= np.linalg.norm(nr, axis=1)[:, None] + 1e-12
        sh = 0.62 + 0.38 * np.abs(nr @ np.array([0.3, 0.45, 0.84]))
        im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im); k = S * 0.92
        for j in np.argsort(T[:, :, 2].mean(1)):
            c = teinte[j] * sh[j]
            d.polygon([(S / 2 + T[j, q, 0] * k, S / 2 - T[j, q, 1] * k) for q in range(3)], fill=(int(c[0]), int(c[1]), int(c[2]), 255))
        # Le bord sombre des ailes : une bande reguliere le long de la silhouette.
        alpha = im.getchannel("A"); dedans = alpha.filter(ImageFilter.MinFilter(25))
        bord = Image.new("RGBA", (S, S), (24, 34, 66, 255))
        im.paste(bord, (0, 0), Image.composite(alpha, Image.new("L", (S, S), 0), dedans.point(lambda v: 255 - v)))
        out.append(im.resize((S // 2, S // 2), Image.LANCZOS))
    return out


def voile(W=W, H=H):
    """Le fond commun : la teinte froide, le balayage, les coins sombres."""
    yy, xx = np.mgrid[0:H, 0:W]
    d = np.hypot((xx - W / 2) / (W / 2), (yy - H / 2) / (H / 2))
    coin = np.clip((d - 0.55) / 0.75, 0, 1) ** 1.5
    ligne = np.where(yy % 4 < 2, 0.30, 0.10)
    a = 1 - (1 - ligne) * (1 - 0.92 * coin)
    px = np.stack([22 + 20 * (1 - coin), np.full(d.shape, 10.0), 52 + 30 * (1 - coin), 255 * a], axis=-1)
    return Image.fromarray(px.astype(np.uint8), "RGBA")


TOUR = 36           # images du voile qui tourne : trois battements d'ailes, le temps qu'un papillon rejoigne le suivant

# Les rondes : (centre x, centre y, rayon x, rayon y, papillons, taille, sens). Des boucles fermées sur les bords, loin du
# viseur, du HUD du bas et des cartes des coins du haut.
RONDES = [(190, 580, 120, 245, 3, 2, 1), (1735, 530, 130, 390, 4, 3, -1), (1140, 150, 470, 75, 4, 2, 1),
          (335, 865, 235, 85, 2, 3, -1), (1580, 885, 225, 75, 2, 2, 1)]


def places(i):
    """Où sont les papillons à l'image `i` : (x, y, taille, angle, pose). Chacun vole le long de sa ronde et prend, en
    un tour d'images, la place du suivant : la boucle se referme sans saut. L'écart à la ronde et le battement ne
    dépendent que de l'endroit de la ronde, pour la même raison."""
    out = []
    for r, (cx, cy, rx, ry, n, taille, sens) in enumerate(RONDES):
        def point(s):
            a = 2 * math.pi * s * sens + r
            e = 1 + 0.22 * math.sin(2 * math.pi * 3 * s + r) + 0.10 * math.sin(2 * math.pi * 5 * s + 2 * r)
            return cx + rx * e * math.cos(a), cy + ry * e * math.sin(a)
        for k in range(n):
            s = (k + i / TOUR) / n
            (x, y), (x2, y2) = point(s), point(s + 0.002)
            angle = math.degrees(math.atan2(-(x2 - x), -(y2 - y)))          # la tête dans le sens du vol
            out.append((x, y, taille, angle, (i + 5 * k + 3 * r) % IMAGES))
    return out


TRANSITION = 8      # images de l'apparition, et autant pour la disparition (2 ticks chacune)


def compose(fond, poses, i, t=1.0):
    """Une image du voile. `t` < 1 : l'ecran s'allume (ou s'eteint) : le voile s'ouvre en bande depuis le milieu, entre
    deux traits de lumiere, et les papillons arrivent du dehors."""
    im = fond.copy()
    if t < 1:
        demi = int(H / 2 * t ** 1.6)
        a = np.array(im); haut, bas = H // 2 - demi, H // 2 + demi
        a[:haut, :, 3] = 0; a[bas:, :, 3] = 0
        for y0 in (haut, bas):                      # les deux traits de lumiere qui ouvrent l'ecran
            for dy in range(-10, 11):
                y = y0 + dy
                if 0 <= y < H:
                    f = (1 - abs(dy) / 11) ** 2 * (1 - t) ** 0.5
                    a[y, :, :3] = (a[y, :, :3] * (1 - f) + np.array([170, 230, 255]) * f).astype(np.uint8)
                    a[y, :, 3] = np.maximum(a[y, :, 3], int(230 * f))
        im = Image.fromarray(a, "RGBA")
    for x, y, taille, angle, k in places(i):
        u = k / IMAGES
        if poses:       # le modele low poly : 150 ou 215 px de cote, net a l'ecran
            cote = 150 if taille == 2 else 215
            p = poses[k].resize((cote, cote), Image.LANCZOS).rotate(angle, expand=True, resample=Image.BICUBIC)
        else:
            p = papillon(0.3 + 0.7 * abs(math.cos(math.pi * u)))
            p = p.resize((p.width * taille * 2, p.height * taille * 2), Image.NEAREST).rotate(angle, expand=True, resample=Image.NEAREST)
        yy = y
        if t < 1:       # il arrive du dehors de l'ecran, dans l'axe du centre, et se dessine peu a peu
            dx, dy = x - W / 2, yy - H / 2; n = math.hypot(dx, dy) or 1; loin = (1 - t) ** 1.5 * 900
            x, yy = x + dx / n * loin, yy + dy / n * loin
            p.putalpha(p.getchannel("A").point(lambda v: int(v * min(1, t * 1.6))))
        im.alpha_composite(p, (int(x - p.width / 2), int(yy - p.height / 2))) if -p.width < x - p.width / 2 < W and -p.height < yy - p.height / 2 < H else None
    return im


def images():
    """Les images qui tournent (voile_i), celles de l'apparition (entree_i) et de la disparition (sortie_i)."""
    fond, poses = voile(), modele()
    # Le voile qui tourne compte trente-six images : aux trois quarts de la définition, pour le poids du pack complet (le
    # client refuse un pack de plus de 250 Mio). Le fond est tracé à cette taille (ses lignes, réduites, pèseraient lourd).
    vide, petit = Image.new("RGBA", (W, H), (0, 0, 0, 0)), voile(W * 3 // 4, H * 3 // 4)
    out = {}
    for i in range(TOUR):
        im = petit.copy(); im.alpha_composite(compose(vide, poses, i).resize(petit.size, Image.LANCZOS)); out[f"voile_{i}"] = im
    for k in range(TRANSITION):
        t = (k + 1) / (TRANSITION + 1)
        out[f"entree_{k}"] = compose(fond, poses, k, t)
        out[f"sortie_{k}"] = compose(fond, poses, k, 1 - t)
    return out


def main():
    ims = images()
    OUT.mkdir(parents=True, exist_ok=True)
    for nom, im in ims.items():
        # L'apparition et la disparition passent en un dixième de seconde par image : demi-définition, pour le poids du
        # pack complet (le client refuse un pack de plus de 250 Mio).
        if not nom.startswith("voile_"): im = im.resize((W // 2, H // 2), Image.LANCZOS)
        im.save(OUT / f"{nom}.png", optimize=True)
    print(f"{len(ims)} images -> {OUT.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        d = Path(sys.argv[sys.argv.index("--apercu") + 1]); d.mkdir(parents=True, exist_ok=True)
        ims["voile_0"].save(d / "voile_0.png")
        for k in range(TRANSITION): ims[f"entree_{k}"].save(d / f"entree_{k}.png")
        tour = [ims[f"voile_{i}"].resize((640, 360), Image.LANCZOS) for i in range(TOUR)]
        fr = []
        for x in tour:
            c = Image.new("RGBA", x.size, (70, 90, 70, 255)); c.alpha_composite(x); fr.append(c.convert("P", palette=Image.ADAPTIVE))
        fr[0].save(d / "voile.gif", save_all=True, append_images=fr[1:], duration=100, loop=0)
        g = modele() or [papillon(0.3 + 0.7 * abs(math.cos(math.pi * i / IMAGES))).resize((36 * 8, 27 * 8), Image.NEAREST) for i in range(IMAGES)]
        fr = []
        for x in g:
            c = Image.new("RGBA", x.size, (30, 16, 60, 255)); c.alpha_composite(x); fr.append(c.convert("P", palette=Image.ADAPTIVE))
        fr[0].save(d / "papillon.gif", save_all=True, append_images=fr[1:], duration=100, loop=0)


if __name__ == "__main__":
    main()
