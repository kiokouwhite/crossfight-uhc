#!/usr/bin/env python3
"""Le logo d'un lieu, qui apparaît à l'écran sous des tirs d'encre quand un joueur entre dans ce lieu : quatorze taches
frappent l'une après l'autre (chacune arrive en encre pure, s'étale en débordant, puis laisse voir le morceau de logo
dessous), les derniers trous se comblent, le logo entier reste affiché, puis s'efface en fondu.

Usage : python3 tools/build_logo_lieu.py <lieu> [--apercu dossier [--sans-ecrire]]      (exemple : chromapolis)
Puis :  python3 tools/build_pack.py   (le plugin apprend que le pack a ce logo : "font.logo_<lieu>")

Lit     prive/logos/<lieu>/logo.png   le logo, fond transparent (hors dépôt). Étape manuelle optionnelle, s'il vient
                                      d'un SVG : node tools/rendu_logo_svg.js logo.svg police.ttf logo.png largeur hauteur
Écrit   resourcepack-prive/assets/crossfight/textures/font/logo_<lieu>/fNN_RC.png   six tuiles par tick
        resourcepack-prive/assets/crossfight/font/logo_<lieu>.json               la police crossfight:logo_<lieu>
                                                                                 (un caractère par tuile, dès U+E000)
        src/main/resources/logos.txt   le calendrier de chaque logo, que le plugin lit (game/PlaceLogo.java) : des
                                       nombres, aucune image. Le plugin n'a donc aucune constante à garder égale.
Un logo peut reprendre des éléments du logo d'un jeu : TOUT reste dans resourcepack-prive/ (pack complet), rien dans
resourcepack/. Les taches, elles, sont un dessin fait ici (un corps, des lobes ronds, des gouttes).

Le déroulé (une image par tick, 20 par seconde) : le tir i frappe à l'image 2 + 2 i ; cinq images après le dernier,
le logo est entier : c'est la dernière image de la police (IMAGES - 1). Le plugin la TIENT par les durées du titre
(TENUE ticks, 3 s) au lieu de soixante caractères identiques, et le FONDU est celui du titre (10 ticks, linéaire comme
dans la maquette) : pas d'images de fondu, le client l'interpole lui-même et un serveur à la peine ne le saccade pas.

La taille à l'écran : presque tout l'écran. Un caractère n'accepte que 256 pixels de côté : le logo (576 x 384) est
découpé en 3 x 2 tuiles carrées de 192 pixels, un caractère chacune, de hauteur 28 dans la police. Un titre est dessiné
4 fois plus grand que le texte : une tuile fait 112 pixels d'interface, le logo 336 x 224. La ligne de base du titre
passe 12 pixels d'interface au-dessus du milieu de l'écran ; le rang du haut monte de 25 (100 pixels) et celui du bas
de -3 : le logo est centré sur le milieu de l'écran, viseur compris. Le plugin écrit le rang du haut, recule
(espace négatif de la même police), puis le rang du bas ; un recul de 1 après chaque tuile annule l'espace que le jeu
met entre deux caractères. L'écran fait au moins 320 x 240 pixels d'interface, 480 x 270 en 1080p à l'échelle
automatique : le logo y occupe 70 % de la largeur et 83 % de la hauteur, et tient entier partout où l'interface
fait au moins 336 pixels de large (en dessous, les bords gauche et droit sont coupés).

--apercu : une planche de toutes les images et une animation GIF (tenue et fondu compris), dans ce dossier.
--sans-ecrire : avec --apercu, ne touche ni au pack ni au calendrier (pour montrer une animation avant de la poser).

Chaque lieu a son style (STYLES) : l'encre pour Chromapolis (décrite ci-dessus), le feutre pour Garreg Mach,
l'érable pour Shiganshina, la pousse pour Forest of Hope, le carillon pour la Ville du château d'Hyrule, la
braise pour le Sanctuaire de Lige-Feu et la floraison pour Blossoming Arcadia. Ces six-là montent le logo pièce par pièce : il leur faut aussi prive/logos/<lieu>/couches/ (voir la section « les
logos montés pièce par pièce »). Un style choisit ses images, ses sons (le plugin connaît leur ordre) et sa tenue.
"""
import json
import math
import random
import re
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
PRIVE = ROOT / "resourcepack-prive" / "assets" / "crossfight"
SOURCES = ROOT / "prive" / "logos"
CALENDRIER = ROOT / "src" / "main" / "resources" / "logos.txt"

COLONNES, RANGS = 3, 2           # le logo est decoupe en tuiles carrees : un caractere n'accepte que 256 pixels de cote
TUILE = 192                      # le cote d'une tuile, en pixels
LARGEUR, HAUT_LOGO = COLONNES * TUILE, RANGS * TUILE     # 576 x 384 : la place du logo
MARGE = 0
HAUTEUR = 28                     # le cote d'une tuile dans la police (le titre est dessine 4 fois plus grand)
MONTEE = 25                      # la montee du rang du haut ; celui du bas est HAUTEUR plus bas : le logo est centre
SUR = 1                          # on travaille a la taille finale
RECUL_1, RECUL_RANG = 0xF000, 0xF001     # deux espaces negatifs de la police : -1, et le retour au debut du rang
PREMIER = 0xE000

# Le calendrier, en images. Le plugin le lit dans logos.txt.
N_TIRS = 14
TIRS = [2 + i * 2 for i in range(N_TIRS)]     # l'image où frappe chaque tir (le son d'encre se joue là)
FIN_TIRS = TIRS[-1] + 5          # 33 : le logo est entier
IMAGES = FIN_TIRS + 1            # 34 images dans la police ; la dernière est celle qui reste à l'écran
TENUE = 60                       # ticks où le plugin la garde (3 s)
FONDU = 10                       # ticks du fondu du titre

ENCRES = [(245, 138, 31), (88, 52, 190), (255, 196, 46), (60, 36, 150)]
# Où frappent les tirs (en fractions du logo) : des rafales qui le balaient, puis les trous.
POINTS = [(.22, .30), (.50, .22), (.78, .30), (.30, .62), (.62, .58), (.86, .66), (.14, .70), (.45, .86), (.72, .88),
          (.50, .50), (.10, .38), (.90, .40), (.30, .12), (.70, .12)]
ETALE = [0.45, 0.85, 1.08, 1.0]  # l'impact : la tache s'étale, déborde, se pose
FRAIS = [1.0, 0.75, 0.35, 0.0]   # d'abord de l'encre pure, puis le logo dessous


def tache(w, h, cx, cy, r, seed, k=1.0):
    """Une tache d'encre (dessin original) : un corps, des lobes ronds, des gouttes ; k = son étalement (0 à 1)."""
    g = random.Random(seed)
    s = 2
    m = Image.new("L", (w * s, h * s), 0)
    d = ImageDraw.Draw(m)

    def rond(x, y, q):
        d.ellipse([(x - q) * s, (y - q) * s, (x + q) * s, (y + q) * s], fill=255)

    rond(cx, cy, r * k)
    n = g.randint(7, 10)
    a0 = g.uniform(0, 6.28)
    for i in range(n):
        a = a0 + i * 6.28 / n + g.uniform(-.25, .25)
        far = r * g.uniform(1.15, 1.7) * k
        wd = r * g.uniform(.16, .26) * k
        x, y = cx + far * math.cos(a), cy + far * math.sin(a)
        d.line([(cx * s, cy * s), (x * s, y * s)], fill=255, width=int(2 * wd * s * .8))
        rond(x, y, wd * g.uniform(1.2, 1.7))
        if g.random() < .5 and k > .8:
            e = far + r * g.uniform(.3, .6)
            rond(cx + e * math.cos(a + .08), cy + e * math.sin(a + .08), r * g.uniform(.05, .1))
    m = m.filter(ImageFilter.GaussianBlur(r * .09 * s)).point(lambda v: 255 if v > 118 else 0)
    return np.asarray(m.resize((w, h), Image.LANCZOS)).astype(np.float64) / 255


def images_encre(source: Path):
    """Style « encre » (Chromapolis). Les IMAGES images de l'animation, à la taille du caractère (LARGEUR x (HAUT_LOGO + MARGE)), le logo centré."""
    logo = Image.open(source).convert("RGBA")
    # Le logo tient dans LARGEUR x HAUT_LOGO ; on travaille à la taille de la maquette (deux fois plus grand).
    e = min(LARGEUR / logo.width, HAUT_LOGO / logo.height)
    w, h = max(1, round(logo.width * e)) * SUR, max(1, round(logo.height * e)) * SUR
    L = np.asarray(logo.resize((w, h), Image.LANCZOS)).astype(np.float64) / 255
    rnd = random.Random(7)
    tirs = [dict(x=u * w, y=v * h, r=rnd.uniform(52, 70), t=TIRS[i], seed=100 + i, encre=ENCRES[i % 4])
            for i, (u, v) in enumerate(POINTS)]
    masques = {}

    def masque(i, age):
        k = ETALE[min(age, 3)]
        if (i, k) not in masques:
            s = tirs[i]
            masques[i, k] = tache(w, h, s["x"], s["y"], s["r"], s["seed"], k)
        return masques[i, k]

    out = []
    for t in range(IMAGES):
        vis = np.zeros((h, w))
        col = np.zeros((h, w, 3))
        frais = np.zeros((h, w))
        for i, s in enumerate(tirs):
            age = t - s["t"]
            if age < 0:
                continue
            m = masque(i, age)
            vis = np.maximum(vis, m)
            f = FRAIS[min(age, 3)]
            take = m * f > frais
            col[take] = np.array(s["encre"]) / 255
            frais = np.maximum(frais, m * f)
        if t >= FIN_TIRS - 2:
            vis = np.maximum(vis, (t - FIN_TIRS + 3) / 3)       # les derniers trous se comblent
        a = L[..., 3] * vis
        rgb = L[..., :3] * (1 - frais[..., None]) + col * frais[..., None]
        a = np.maximum(a, frais * vis * 0.95)                   # l'encre fraîche se voit même hors du logo, un instant
        grand = Image.fromarray((np.dstack([rgb, a]) * 255).clip(0, 255).astype(np.uint8), "RGBA")
        petit = grand.resize((w // SUR, h // SUR), Image.LANCZOS)
        im = Image.new("RGBA", (LARGEUR, HAUT_LOGO + MARGE), (0, 0, 0, 0))
        im.paste(petit, ((LARGEUR - petit.width) // 2, (HAUT_LOGO - petit.height) // 2))
        out.append(im)
    return out, TIRS


# ------------------------------------------------------------------------------- les logos montés pièce par pièce
# Un style peut animer les pièces du logo une à une : il lui faut, à côté de logo.png, un dossier couches/ (hors dépôt
# comme le logo) avec un PNG par pièce, rogné, et couches.json = {"largeur", "hauteur", "calques": {nom: [x, y,
# largeur, hauteur]}}, les calques rangés de bas en haut, dessinés deux fois plus grands que le logo en jeu. Chaque
# style attend ses noms de calques ; un calque d'un autre nom est posé tel quel dès la première image.
def _t(dx, dy):
    return np.array([[1, 0, dx], [0, 1, dy], [0, 0, 1.0]])


def _s(sx, sy, px, py):
    return _t(px, py) @ np.diag([sx, sy, 1.0]) @ _t(-px, -py)


def _r(degres, px, py):
    c, q = math.cos(math.radians(degres)), math.sin(math.radians(degres))
    return _t(px, py) @ np.array([[c, -q, 0], [q, c, 0], [0, 0, 1.0]]) @ _t(-px, -py)


def _rebond(u):
    """De 0 à 1 en dépassant un peu avant de revenir (une pièce qui surgit)."""
    u = min(1.0, max(0.0, u))
    return 1 + 2.70158 * (u - 1) ** 3 + 1.70158 * (u - 1) ** 2


def _doux(u):
    """De 0 à 1 en ralentissant."""
    u = min(1.0, max(0.0, u))
    return 1 - (1 - u) ** 3


def _pose(toile, im, m, opacite=1.0, masque=None):
    """Pose une pièce sur la toile, transformée par la matrice m (de ses pixels vers ceux de la toile)."""
    if opacite <= 0:
        return
    coins = m @ np.array([[0, im.width, 0, im.width], [0, 0, im.height, im.height], [1, 1, 1, 1.0]])
    x0, y0 = max(0, int(math.floor(coins[0].min())) - 1), max(0, int(math.floor(coins[1].min())) - 1)
    x1, y1 = min(toile.width, int(math.ceil(coins[0].max())) + 1), min(toile.height, int(math.ceil(coins[1].max())) + 1)
    if x1 <= x0 or y1 <= y0:
        return
    if opacite >= 1 and masque is None and np.allclose(m[:2, :2], np.eye(2)) and np.allclose(m[:2, 2], np.round(m[:2, 2])):
        toile.alpha_composite(im, (int(round(m[0, 2])), int(round(m[1, 2])))) if m[0, 2] >= 0 and m[1, 2] >= 0 else \
            toile.alpha_composite(im.crop((max(0, -int(round(m[0, 2]))), max(0, -int(round(m[1, 2]))), im.width, im.height)),
                                  (max(0, int(round(m[0, 2]))), max(0, int(round(m[1, 2])))))
        return
    inv = np.linalg.inv(m)
    morceau = im.transform((x1 - x0, y1 - y0), Image.AFFINE,
                           (inv[0, 0], inv[0, 1], inv[0, 0] * x0 + inv[0, 1] * y0 + inv[0, 2],
                            inv[1, 0], inv[1, 1], inv[1, 0] * x0 + inv[1, 1] * y0 + inv[1, 2]), resample=Image.BICUBIC)
    if opacite < 1 or masque is not None:
        al = np.asarray(morceau.getchannel("A")).astype(np.float64) * min(1.0, opacite)
        if masque is not None:
            al = al * masque[y0:y1, x0:x1]
        morceau.putalpha(Image.fromarray(al.clip(0, 255).astype(np.uint8), "L"))
    toile.alpha_composite(morceau, (x0, y0))


def etincelle(taille, angle, pointe=(255, 226, 130, 255), coeur=(255, 250, 228, 255), branches=4):
    """Une étincelle à quatre branches (dessin original) : un cœur blanc, des pointes dorées, une lueur. D'autres
    couleurs et six branches en font un flocon."""
    s = 4
    n = int(taille * 3.2) * s
    c = n / 2
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for rayon, fin, couleur in ((taille * 1.45, .16, pointe), (taille * .95, .2, coeur)):
        pts = []
        for i in range(2 * branches):
            r = rayon * s if i % 2 == 0 else rayon * s * fin
            ang = math.radians(angle + i * 180 / branches)
            pts.append((c + r * math.cos(ang), c + r * math.sin(ang)))
        d.polygon(pts, fill=couleur)
    lueur = im.filter(ImageFilter.GaussianBlur(taille * s * .28))
    lueur.putalpha(lueur.getchannel("A").point(lambda v: int(v * .55)))
    lueur.alpha_composite(im)
    return lueur.resize((n // s, n // s), Image.LANCZOS)


def braise(taille, angle=0, coeur=(255, 244, 196, 255), milieu=(255, 150, 44, 255), lueur=(214, 36, 22, 255)):
    """Une braise (dessin original) : un point blanc chaud, un orangé autour, une lueur rouge. L'angle ne compte pas
    (elle est ronde) ; il est là pour qu'une braise se tire comme une étincelle."""
    s = 4
    n = max(4, int(taille * 3.2)) * s
    c = n / 2
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse([c - taille * .95 * s, c - taille * .95 * s, c + taille * .95 * s, c + taille * .95 * s], fill=lueur)
    im = im.filter(ImageFilter.GaussianBlur(taille * s * .4))
    im.putalpha(im.getchannel("A").point(lambda v: int(v * .7)))
    d = ImageDraw.Draw(im)
    for r, couleur in ((.55, milieu), (.28, coeur)):
        d.ellipse([c - taille * r * s, c - taille * r * s, c + taille * r * s, c + taille * r * s], fill=couleur)
    return im.resize((n // s, n // s), Image.LANCZOS)


def petale(taille, angle, couleur=(255, 170, 196, 255), bord=(255, 226, 234, 255)):
    """Un pétale de cerisier (dessin original) : un ovale rose au bord pâle, fendu au bout, qui tourne avec l'angle."""
    s = 4
    n = max(4, int(taille * 2.6)) * s
    c = n / 2
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    lg, la = taille * 1.1 * s, taille * .62 * s
    d.ellipse([c - lg, c - la, c + lg, c + la], fill=bord)
    d.ellipse([c - lg * .9, c - la * .72, c + lg * .7, c + la * .72], fill=couleur)
    d.polygon([(c + lg + s, c - la * .38), (c + lg * .62, c), (c + lg + s, c + la * .38)], fill=(0, 0, 0, 0))
    im = im.rotate(-angle, resample=Image.BICUBIC, center=(c, c))
    return im.resize((n // s, n // s), Image.LANCZOS)


def _couches(source: Path):
    """Les pièces d'un logo découpé (couches/, à côté de logo.png) : la place de chacune sur la toile, leurs images, le
    logo entier, la taille de la toile (tw, th), le haut du logo sur elle (oy), sa hauteur, et l'échelle des calques.
    Le plan (couches.json) peut nommer dans « ajouts » des pièces que logo.png ne porte pas (un panneau sous le
    titre, par exemple) : le logo entier les reçoit à leur rang, sous les calques qui les suivent."""
    dossier = source.parent / "couches"
    plan = json.loads((dossier / "couches.json").read_text(encoding="utf-8"))
    larg, haut = plan["largeur"], plan["hauteur"]
    e = larg / LARGEUR                               # les calques sont dessinés e fois plus grands que le logo en jeu (2)
    tw, th = larg, int(round((HAUT_LOGO + MARGE) * e))
    assert haut <= th, f"le plan des calques ({haut} px de haut) dépasse la toile ({th} px)"
    oy = (th - haut + 1) // 2                        # le logo est centré en hauteur sur la toile
    place = {n: (x, y + oy, w, h) for n, (x, y, w, h) in plan["calques"].items()}
    pieces = {n: Image.open(dossier / f"{n}.png").convert("RGBA") for n in place}
    entier = Image.new("RGBA", (tw, th), (0, 0, 0, 0))
    entier.alpha_composite(Image.open(source).convert("RGBA").resize((larg, haut), Image.LANCZOS), (0, oy))
    noms = list(place)
    for n in plan.get("ajouts", []):
        # Là où la pièce ajoutée est opaque, le logo devient : elle, puis les calques du dessus ; ailleurs il ne
        # change pas ; entre les deux (ses bords, son ombre), on passe de l'un à l'autre selon son opacité.
        x, y, w, h = place[n]
        dessus = pieces[n].copy()
        dessus.putalpha(pieces[n].getchannel("A").point(lambda v: 255 if v else 0))
        for m in noms[noms.index(n) + 1:]:
            mx, my, _, _ = place[m]
            calque = Image.new("RGBA", (w, h), (0, 0, 0, 0))
            calque.paste(pieces[m], (mx - x, my - y))
            dessus.alpha_composite(calque)
        part = np.asarray(pieces[n].getchannel("A")).astype(np.float64)[:, :, None] / 255
        def premult(im):
            a = np.asarray(im).astype(np.float64)
            a[:, :, :3] *= a[:, :, 3:] / 255
            return a
        melange = premult(dessus) * part + premult(entier.crop((x, y, x + w, y + h))) * (1 - part)
        al = melange[:, :, 3:]
        melange[:, :, :3] = np.where(al > 0, melange[:, :, :3] * 255 / np.maximum(al, 1e-9), 0)
        entier.paste(Image.fromarray(melange.round().clip(0, 255).astype(np.uint8), "RGBA"), (x, y))
    return SimpleNamespace(place=place, pieces=pieces, entier=entier, tw=tw, th=th, oy=oy, haut=haut, e=e)


def _chute(t, t0, duree, px, py, e):
    """Une lettre qui tombe : elle part à l'image t0, met `duree` images à se poser et s'écrase un peu sur son pied
    (px, py). Rend (matrice, opacité, masque), ou None tant qu'elle n'est pas partie."""
    if t < t0:
        return None
    if t < t0 + duree:
        u = (t - t0) / duree
        return _t(0, -70 * e / 2 * (1 - u * u)) @ _s(*(1.18 - .18 * u,) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
    v = (t - t0 - duree) / 5
    onde = math.exp(-4 * v) * math.cos(2 * math.pi * 1.1 * v) if v < 1.6 else 0
    return _s(1 + .11 * onde, 1 - .17 * onde, px, py), 1.0, None


def _monte(c, n_images, mouvement, etincelles):
    """Les images d'un logo monté pièce par pièce. À chaque image, chaque pièce est posée là où `mouvement(nom, t)` la
    met : (matrice, opacité, masque), une liste de telles poses (la pièce et ses traînées), ou None tant qu'elle
    n'est pas là. Puis les étincelles (où, quand, combien de temps, quelle taille, et leur « style » : les couleurs ou
    les branches qui changent de celles d'etincelle ; une étincelle peut aussi filer : vx, vy, en pixels par image, et
    g, la pesanteur). La dernière image est le logo entier."""
    out = []
    for t in range(n_images):
        if t == n_images - 1:
            toile = c.entier
        else:
            toile = Image.new("RGBA", (c.tw, c.th), (0, 0, 0, 0))
            for n in c.place:
                mvt = mouvement(n, t)
                if mvt is None:
                    continue
                for m, opacite, masque in (mvt if isinstance(mvt, list) else [mvt]):
                    _pose(toile, c.pieces[n], m @ _t(c.place[n][0], c.place[n][1]), opacite, masque)
            for et in etincelles:
                age = t - et["t"]
                if 0 <= age < et["vie"]:
                    k = math.sin(math.pi * (age + .5) / et["vie"])
                    style = dict(et.get("style", {}))
                    dessin = {"braise": braise, "petale": petale}.get(style.pop("forme", None), etincelle)
                    im = dessin(max(2.0, et["taille"] * k), et["a"] + 9 * age, **style)
                    x = et["x"] + et.get("vx", 0) * age
                    y = et["y"] + et.get("vy", 0) * age + et.get("g", 0) * age * age / 2
                    xx, yy = int(x - im.width / 2), int(y - im.height / 2)
                    if xx >= 0 and yy >= 0:
                        toile.alpha_composite(im, (xx, yy))
        out.append(toile.resize((LARGEUR, HAUT_LOGO + MARGE), Image.LANCZOS))
    return out


# ---------------------------------------------------------------------------------------------------- style « feutre »
# Garreg Mach : le logo est un tableau de feutre, monté pièce par pièce. La plaque du titre surgit, le château monte
# derrière elle, les lettres tombent une à une et s'écrasent un peu en se posant, le parchemin se déroule, les
# breloques (anneau et boussole) tombent au bout de leurs ficelles et se balancent, la bulle éclot et son mot s'écrit
# lettre par lettre sous des étincelles, les confettis jaillissent, et l'oiseau arrive en battant des ailes avant de
# se poser au bout de sa ficelle.
# Les calques attendus dans couches/ : confettis_g_1..4, confettis_d_1..4, chateau, socle, parchemin, breloques,
# oiseau_ficelle, oiseau_aile_g, oiseau_corps, oiseau_aile_d, plaque, lettre_0..9 (dans l'ordre de lecture), bulle,
# mot_1..7.
P_PLAQUE, P_SOCLE, P_CHATEAU = 0, 2, 5       # l'image où chaque pièce commence
P_LETTRES, P_CHUTE = 6, 4                    # une lettre toutes les 2 images ; elle met 4 images à tomber
P_PARCHEMIN, P_BRELOQUES, P_BULLE, P_MOT = 25, 27, 31, 37
P_OISEAU, P_POSE, P_CONFETTIS = 39, 52, 41   # l'oiseau s'envole, se pose ; les confettis jaillissent
P_IMAGES = 60                                # la dernière image est le logo seul
P_TENUE = 40                                 # il reste 2 s : l'animation a déjà duré 3 s
# Les sons, dans l'ordre que connaît le plugin (game/PlaceLogo.java) : la plaque, le château, les dix lettres qui se
# posent, le parchemin, les breloques, la bulle, le mot, l'envol de l'oiseau, les confettis, l'oiseau posé.
P_SONS = [P_PLAQUE, P_CHATEAU] + [P_LETTRES + 2 * k + P_CHUTE for k in range(10)] \
    + [P_PARCHEMIN, P_BRELOQUES, P_BULLE, P_MOT, P_OISEAU, P_CONFETTIS, P_POSE]


def images_feutre(source: Path):
    c = _couches(source)
    place, pieces, tw, th, oy, haut, e = c.place, c.pieces, c.tw, c.th, c.oy, c.haut, c.e

    def au_repos(n):
        """La transparence d'une pièce à sa place, sur toute la toile (0 à 1)."""
        x, y, w, h = place[n]
        a = np.zeros((th, tw))
        a[y:y + h, x:x + w] = np.asarray(pieces[n].getchannel("A")).astype(np.float64) / 255
        return a

    def centre(n, fx=.5, fy=.5):
        x, y, w, h = place[n]
        return x + fx * w, y + fy * h

    # Le château ne se montre jamais plus bas que là où on le verrait dans le logo fini sans la bulle : il sort de
    # derrière le socle et la plaque, même tant que ceux-ci ne sont pas là, et ses tours du bord ne dépassent pas sur
    # les côtés. La bulle et son mot ne comptent pas : ils arrivent bien après lui, et tout ce qu'ils cacheront (la
    # tour et le mur de gauche) monte avec le reste, sinon le château paraît coupé ; la bulle éclot ensuite devant.
    masque_chateau = None
    if "chateau" in place:
        ordre = list(place)
        dessus = np.zeros((th, tw))
        for n in ordre[ordre.index("chateau") + 1:]:
            if n != "bulle" and not n.startswith("mot_"):
                dessus = np.maximum(dessus, au_repos(n))
        vu = au_repos("chateau") * (1 - dessus) > .5
        cols = np.nonzero(vu.any(axis=0))[0]
        bas = np.array([np.nonzero(vu[:, x])[0].max() for x in cols], dtype=np.float64)
        bas = np.interp(np.arange(tw), cols, bas, left=-9, right=-9)
        bas[:max(0, cols.min() - 2)] = -9
        bas[cols.max() + 3:] = -9
        masque_chateau = np.clip((bas[None, :] + 2 - np.arange(th)[:, None]) / 2, 0, 1)

    g = random.Random(23)
    cx_logo, cy_logo = tw / 2, oy + haut * .56
    # Les étincelles de l'enchantement, autour de la bulle : où, quand, combien de temps, quelle taille.
    etincelles = []
    if "bulle" in place:
        bx, by, bw, bh = place["bulle"]
        for i, (fx, fy) in enumerate([(.12, .30), (.80, .06), (.46, -.04), (.97, .50), (.05, .72), (.62, .86), (.30, .08), (.90, .26)]):
            etincelles.append(dict(x=bx + fx * bw, y=by + fy * bh, t=P_MOT + 1 + 2 * i, vie=7, taille=g.uniform(14, 22) * e / 2,
                                   a=g.uniform(0, 45)))
    # Un reflet sur l'anneau puis sur la boussole, une fois qu'ils ne se balancent presque plus.
    if "breloques" in place:
        bx, by, bw, bh = place["breloques"]
        for (fx, fy), quand in (((.10, .47), P_BRELOQUES + 11), ((.36, .74), P_BRELOQUES + 15)):
            etincelles.append(dict(x=bx + fx * bw, y=by + fy * bh, t=quand, vie=6, taille=17 * e / 2, a=12))

    def mouvement(n, t):
        """(matrice, opacité, masque) d'une pièce à l'image t, ou None tant qu'elle n'est pas là."""
        x, y, w, h = place[n]
        ident = np.eye(3)
        if n == "plaque":
            u = (t - P_PLAQUE) / 8
            px, py = centre(n)
            return _s(*(.3 + .7 * _rebond(u),) * 2, px, py), min(1.0, (t - P_PLAQUE + 1) / 3), None
        if n == "socle":
            if t < P_SOCLE:
                return None
            u = (t - P_SOCLE) / 5
            px, py = centre(n)
            return _s(.25 + .75 * _doux(u), 1, px, py), min(1.0, (t - P_SOCLE + 1) / 2), None
        if n == "chateau":
            if t < P_CHATEAU:
                return None
            u = (t - P_CHATEAU) / 10
            return _t(0, (1 - _rebond(u)) * h * .8), 1.0, masque_chateau
        if n.startswith("lettre_"):
            return _chute(t, P_LETTRES + 2 * int(n.split("_")[1]), P_CHUTE, *centre(n, .5, 1.0), e)
        if n == "parchemin":
            if t < P_PARCHEMIN:
                return None
            u = _doux((t - P_PARCHEMIN) / 8)
            px, py = centre(n)
            demi = (w / 2 + 14) * u
            masque = np.clip((demi - np.abs(np.arange(tw) - px)) / 12, 0, 1)[None, :] * np.ones((th, 1))
            return _s(.86 + .14 * u, 1, px, py), 1.0, (None if u >= 1 else masque)
        if n == "breloques":
            if t < P_BRELOQUES:
                return None
            u = (t - P_BRELOQUES) / 16
            px, py = x + .62 * w, y + .04 * h                 # là où les ficelles passent derrière la plaque
            angle = 30 * math.exp(-3.2 * u) * math.cos(2 * math.pi * 1.6 * u) if u < 1.5 else 0
            return _t(0, -46 * e / 2 * (1 - _doux(u * 3))) @ _r(angle, px, py), min(1.0, (t - P_BRELOQUES + 1) / 2), None
        if n == "bulle":
            if t < P_BULLE:
                return None
            u = (t - P_BULLE) / 8
            px, py = x + .93 * w, y + .97 * h                 # la pointe de la bulle
            return _r(-10 * (1 - _doux(u)), px, py) @ _s(*(_rebond(u),) * 2, px, py), min(1.0, (t - P_BULLE + 1) / 2), None
        if n.startswith("mot_"):
            t0 = P_MOT + int(n.split("_")[1]) - 1
            if t < t0:
                return None
            u = (t - t0) / 4
            px, py = centre(n)
            return _s(*(1.7 - .7 * _rebond(u),) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
        if n.startswith("confettis_"):
            t0 = P_CONFETTIS + (int(n[-1]) % 2)
            if t < t0:
                return None
            u = (t - t0) / 8
            px, py = centre(n)
            dx, dy = px - cx_logo, py - cy_logo
            d = math.hypot(dx, dy) or 1
            k = 1 - _rebond(u)                                # 1 au départ, 0 à l'arrivée, un peu au-delà entre les deux
            tour = (50 if n[-1] in "13" else -50) * (1 - _doux(u))
            return _t(-dx / d * 130 * e / 2 * k, -dy / d * 130 * e / 2 * k) @ _r(tour, px, py) @ _s(*(1 - .7 * max(0, k),) * 2, px, py), \
                min(1.0, (t - t0 + 1) / 2), None
        if n.startswith("oiseau_"):
            if n == "oiseau_ficelle":                         # elle se tend quand l'oiseau arrive, du parchemin vers lui
                t0 = P_POSE - 3
                if t < t0:
                    return None
                u = (t - t0) / 6
                masque = np.clip((x + (w + 14) * _doux(u) - np.arange(tw)) / 12, 0, 1)[None, :] * np.ones((th, 1))
                return ident, 1.0, (None if u >= 1 else masque)
            if t < P_OISEAU:
                return None
            cxo, cyo = centre("oiseau_corps", .5, .42)
            vol = P_POSE - P_OISEAU
            u = _doux((t - P_OISEAU) / vol)
            # Il arrive du haut à droite par une courbe, penché en avant, et se redresse en se posant.
            a0, a1 = np.array([330.0, -350.0]) * e / 2, np.array([40.0, -300.0]) * e / 2
            dx, dy = (1 - u) ** 2 * a0 + 2 * u * (1 - u) * a1
            m = _t(dx, dy) @ _r(-16 * (1 - u), cxo, cyo)
            if t >= P_POSE:                                   # un petit rebond en se posant
                v = t - P_POSE
                m = _t(0, 7 * e / 2 * math.exp(-.8 * v) * math.sin(1.5 * v)) @ m
            force = 1.0 if t < P_POSE else max(0.0, 1 - (t - P_POSE) / 5)
            battement = 30 * force * math.sin(2 * math.pi * (t - P_OISEAU) / 4 + .6)
            if n == "oiseau_aile_d":
                m = m @ _r(battement, x + .14 * w, y + .78 * h)
            elif n == "oiseau_aile_g":
                m = m @ _r(-battement * .8, x + .80 * w, y + .86 * h)
            return m, min(1.0, (t - P_OISEAU + 1) / 2), None
        return ident, 1.0, None

    return _monte(c, P_IMAGES, mouvement, etincelles), P_SONS


# ---------------------------------------------------------------------------------------------------- style « érable »
# Shiganshina : le logo se monte pièce par pièce, comme le tableau de feutre. La cible arrive en tournant sur
# elle-même, la plaque du titre surgit, les fleurs éclosent derrière elle, les lettres tombent une à une et s'écrasent
# un peu en se posant ; la flèche arrive de la droite, se plante et vibre ; sa bourrasque file devant elle, et les
# feuilles d'érable arrivent dans ce vent l'une après l'autre, en tournoyant, tout autour du logo (du bas à droite,
# d'où vient la flèche, vers la gauche, le haut, puis la droite) ; le panneau du lieu (ce qu'on y trouve) tombe de
# derrière la plaque et se pose sur la flèche, qui ploie un peu sous lui ; les fleurs frissonnent au passage du vent,
# et un éclat passe sur la cible puis sur la flèche.
# Les calques attendus dans couches/, de bas en haut : bourrasque, fleurs, fleche, cible, feuille_1.., panneau,
# plaque, lettre_0.. (dans l'ordre de lecture). Le panneau n'est pas dans logo.png : couches.json le nomme dans
# « ajouts ».
E_CIBLE, E_PLAQUE, E_FLEURS = 0, 4, 8        # l'image où chaque pièce commence
E_LETTRES, E_CHUTE = 10, 4                   # une lettre toutes les 2 images ; elle met 4 images à tomber
E_FLECHE, E_VOL = 36, 4                      # la flèche part ; elle se plante 4 images plus tard
E_IMPACT = E_FLECHE + E_VOL
E_FEUILLES, E_PAS, E_ENVOL = 38, .7, 7       # la première feuille, l'écart entre deux, le temps qu'une feuille met
E_PANNEAU, E_TOMBE = 44, 4                   # le panneau se décroche ; il met 4 images à tomber sur la flèche
E_FRISSON, E_ECLAT = 47, 54                  # le vent atteint les fleurs ; l'éclat sur la cible
E_IMAGES = 60                                # la dernière image est le logo seul
E_TENUE = 40                                 # il reste 2 s : l'animation a déjà duré 3 s


def images_erable(source: Path):
    c = _couches(source)
    place, tw, th, oy, haut, e = c.place, c.tw, c.th, c.oy, c.haut, c.e
    cx_logo, cy_logo = tw / 2, oy + haut / 2
    ident = np.eye(3)

    def centre(n, fx=.5, fy=.5):
        x, y, w, h = place[n]
        return x + fx * w, y + fy * h

    # Les feuilles, dans le sens du vent : il part de l'empennage de la flèche (en bas à droite) et fait le tour du
    # logo. Chacune tournoie dans un sens et d'un angle à elle.
    depart = 0.0
    if "fleche" in place:
        fx, fy, fw, fh = place["fleche"]
        depart = math.degrees(math.atan2(fy + fh / 2 - cy_logo, fx + fw - cx_logo)) - 12

    def tour_du_logo(n):
        px, py = centre(n)
        return (math.degrees(math.atan2(py - cy_logo, px - cx_logo)) - depart) % 360

    g = random.Random(31)
    vols = {n: dict(rang=i, tour=g.choice((-1, 1)) * g.uniform(130, 210))
            for i, n in enumerate(sorted((n for n in place if n.startswith("feuille_")), key=tour_du_logo))}
    lettres = sorted((n for n in place if n.startswith("lettre_")), key=lambda n: int(n.split("_")[1]))
    # Les sons, dans l'ordre que connaît le plugin (game/PlaceLogo.java) : la cible, la plaque, les fleurs, chaque
    # lettre qui se pose, le tir de la flèche, son arrivée (et la bourrasque), deux bruissements de feuilles, le
    # panneau qui se pose sur la flèche, un troisième bruissement, l'éclat.
    sons = [E_CIBLE, E_PLAQUE, E_FLEURS] + [E_LETTRES + 2 * k + E_CHUTE for k in range(len(lettres))] \
        + [E_FLECHE, E_IMPACT, E_FEUILLES + 3, E_FEUILLES + 8, E_PANNEAU + E_TOMBE, E_FEUILLES + 13, E_ECLAT]
    assert len(set(sons)) == len(sons), "deux sons sur la même image : le plugin n'en jouerait qu'un"

    etincelles = []
    if "cible" in place:
        etincelles.append(dict(x=centre("cible", .20, .52)[0], y=centre("cible", .20, .52)[1], t=E_ECLAT, vie=6,
                               taille=20 * e / 2, a=10))
    if "fleche" in place:                                     # puis sur le renflement de la flèche, derrière sa pointe
        etincelles.append(dict(x=centre("fleche", .17, .5)[0], y=centre("fleche", .17, .5)[1], t=E_ECLAT + 2, vie=5,
                               taille=14 * e / 2, a=30))

    def _ploie(v, creux):
        """De combien (px du logo en jeu × 2) on s'enfonce, v images après que le panneau s'est posé sur la flèche."""
        return creux * e / 2 * math.exp(-.6 * v) * math.cos(1.6 * v)

    def mouvement(n, t):
        """(matrice, opacité, masque) d'une pièce à l'image t, ou None tant qu'elle n'est pas là."""
        x, y, w, h = place[n]
        if n == "cible":                                      # elle grandit en finissant un quart de tour
            u = (t - E_CIBLE) / 9
            px, py = centre(n)
            return _r(-90 * (1 - _doux(u)), px, py) @ _s(*(.3 + .7 * _rebond(u),) * 2, px, py), min(1.0, (t - E_CIBLE + 1) / 3), None
        if n == "plaque":
            if t < E_PLAQUE:
                return None
            u = (t - E_PLAQUE) / 8
            px, py = centre(n)
            return _s(*(.3 + .7 * _rebond(u),) * 2, px, py), min(1.0, (t - E_PLAQUE + 1) / 3), None
        if n == "fleurs":                                     # elles éclosent de derrière la plaque, en se redressant
            if t < E_FLEURS:
                return None
            u = (t - E_FLEURS) / 9
            px, py = x + .30 * w, y + .62 * h                 # leur pied, caché par la plaque
            angle = -22 * (1 - _doux(u))
            if t >= E_FRISSON:                                # le vent passe
                v = t - E_FRISSON
                angle += 3.5 * math.exp(-.3 * v) * math.sin(1.3 * v)
            return _r(angle, px, py) @ _s(*(.15 + .85 * _rebond(u),) * 2, px, py), min(1.0, (t - E_FLEURS + 1) / 2), None
        if n.startswith("lettre_"):
            return _chute(t, E_LETTRES + 2 * lettres.index(n), E_CHUTE, *centre(n, .5, 1.0), e)
        if n == "fleche":
            if t < E_FLECHE:
                return None
            if t < E_IMPACT:                                  # elle vole, pointe en avant, floue de vitesse derrière elle
                u = (t - E_FLECHE) / E_VOL
                loin = 700 * e / 2
                entree = min(1.0, (t - E_FLECHE + 1) / 2)
                return [(_t(loin * (1 - u) + 24 * e / 2 * k, 0), op * entree, None)
                        for k, op in ((6, .05), (5, .08), (4, .11), (3, .15), (2, .2), (1, .27), (0, 1.0))]
            v = t - E_IMPACT                                  # plantée : elle recule d'un rien et sa queue vibre
            px, py = x + .03 * w, y + .5 * h
            recul = -8 * e / 2 * math.exp(-.9 * v) * math.cos(1.9 * v)
            pose = t - E_PANNEAU - E_TOMBE                    # le panneau se pose sur elle : elle ploie un peu
            ploie = _ploie(pose, 4) if "panneau" in place and pose >= 0 else 0
            return _t(recul, ploie) @ _r(2.2 * math.exp(-.45 * v) * math.sin(2.4 * v), px, py), 1.0, None
        if n == "panneau":                                    # il tombe de derrière la plaque et se pose sur la flèche
            if t < E_PANNEAU:
                return None
            cache = -h                                        # sa place de départ : caché derrière le bas de la plaque
            if "plaque" in place:                             # (son corps seul : son halo et son ombre n'y comptent pas)
                corps = c.pieces[n].getchannel("A").point(lambda v: 255 if v > 128 else 0).getbbox() or (0, 0, w, h)
                cache = min(0.0, place["plaque"][1] + place["plaque"][3] - 4 * e / 2 - (y + corps[3]))
            if t < E_PANNEAU + E_TOMBE:
                u = (t - E_PANNEAU) / E_TOMBE
                return _t(0, cache * (1 - u * u)), 1.0, None
            v = t - E_PANNEAU - E_TOMBE                       # posé : il s'enfonce un peu, remonte, et tangue
            px, py = centre(n)
            return _t(0, _ploie(v, 7)) @ _r(2.5 * math.exp(-.35 * v) * math.sin(1.3 * v), px, py), 1.0, None
        if n == "bourrasque":                                 # elle file devant la flèche, de sa pointe vers la gauche
            t0 = E_IMPACT - 1
            if t < t0:
                return None
            u = _doux((t - t0) / 8)
            # Son bord avance en biais, flou : le bas (près de la flèche) d'abord, le haut du ruban en dernier.
            biais = np.arange(tw)[None, :] + .6 * (np.arange(th)[:, None] - (y + h / 2))
            flou = 90 * e / 2
            front = x + w + .3 * h + 10 - (w + .6 * h + flou + 20) * u
            return ident, 1.0, (None if u >= 1 else np.clip((biais - front) / flou, 0, 1))
        if n in vols:
            f = vols[n]
            t0 = E_FEUILLES + f["rang"] * E_PAS
            if t < t0:
                return None
            u = (t - t0) / E_ENVOL
            k = 1 - _doux(u)                                  # 1 au départ, 0 à sa place
            px, py = centre(n)
            rx, ry = px - cx_logo, py - cy_logo
            d = math.hypot(rx, ry) or 1
            # Le vent tourne autour du logo : elle arrive de derrière, d'un peu plus loin que sa place.
            dx = (ry / d * 120 + rx / d * 30) * e / 2 * k
            dy = (-rx / d * 120 + ry / d * 30) * e / 2 * k
            tour = f["tour"] * k
            if u >= 1:                                        # posée, elle se balance encore un peu
                v = t - t0 - E_ENVOL
                tour = math.copysign(7, f["tour"]) * math.exp(-.22 * v) * math.sin(.9 * v)
            return _t(dx, dy) @ _r(tour, px, py) @ _s(*(.2 + .8 * _rebond(u),) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
        return ident, 1.0, None

    return _monte(c, E_IMAGES, mouvement, etincelles), sons


# ---------------------------------------------------------------------------------------------------- style « pousse »
# Forest of Hope : le logo pousse comme un jardin de Pikmin. Le sol s'étend depuis son milieu, la plaque du titre
# surgit, l'Oignon descend du ciel en tanguant et se pose derrière elle, les arbres poussent de leur pied, les touffes
# d'herbe sortent de terre, les lettres tombent une à une et s'écrasent un peu en se posant ; chaque Pikmin est
# cueilli : il jaillit tout petit de là où il se tient, fait un saut périlleux en grandissant, retombe à sa place et
# se tasse. La bulle éclot ensuite de sa pointe (tournée vers le Pikmin bleu), son mot s'écrit lettre par lettre sous
# des flocons, et un éclat passe sur la lumière de l'Oignon, puis sur la fleur du Pikmin jaune.
# Les calques attendus dans couches/, de bas en haut : sol, herbe_1, herbe_2, arbres_g, arbres_d, herbe_3, oignon,
# bulle, mot_1.. (dans l'ordre de lecture), bleu, rouge, jaune, plaque, lettre_0.. (dans l'ordre de lecture).
F_SOL, F_ETALE = 0, 7                        # le sol s'étend depuis son milieu, en 7 images
F_PLAQUE = 2                                 # l'image où la plaque commence
F_DESCENTE = 10                              # l'Oignon descend dès la première image ; il se pose à la dixième
F_ARBRES = {"arbres_g": 4, "arbres_d": 6}    # l'image où chaque pièce commence
F_HERBES = {"herbe_2": 8, "herbe_1": 9, "herbe_3": 10}
F_LETTRES, F_CHUTE = 11, 4                   # une lettre toutes les 2 images ; elle met 4 images à tomber
F_CUEILLE, F_SAUT = {"bleu": 20, "jaune": 26, "rouge": 32}, 7   # un Pikmin est cueilli ; il retombe 7 images plus tard
F_BULLE, F_MOT, F_ECLAT = 39, 43, 51         # la bulle éclot ; son mot s'écrit, une lettre par image ; l'éclat
F_IMAGES = 60                                # la dernière image est le logo seul
F_TENUE = 40                                 # il reste 2 s : l'animation a déjà duré 3 s
GLACE = dict(pointe=(176, 226, 255, 255), coeur=(244, 251, 255, 255), branches=6)   # un flocon qui étincelle


def _cueille(t, t0, duree, pied, haut, sens):
    """Un Pikmin cueilli : il jaillit tout petit de là où il se tient (son pied, sous le milieu de la pièce) à l'image
    t0, saute (haut : la hauteur du saut) en grandissant et en faisant une pirouette (de face, de dos, de face), penché
    du côté `sens` (1 : à droite, -1 : à gauche), retombe à sa place `duree` images plus tard et se tasse un peu. Une
    pirouette plutôt qu'un saut périlleux : il ne sort ni de sa place ni de la toile. Rend (matrice, opacité, masque),
    ou None tant qu'il n'est pas sorti."""
    if t < t0:
        return None
    px, py = pied
    if t < t0 + duree:
        u = (t - t0) / duree
        s = .3 + .7 * u
        tour = math.cos(2 * math.pi * (1 - (1 - u) ** 2))
        tour = tour if abs(tour) > .02 else math.copysign(.02, tour)      # jamais tout à fait de profil
        return _t(0, -haut * 4 * u * (1 - u)) @ _r(sens * 10 * math.sin(math.pi * u), px, py) @ _s(s * tour, s, px, py), \
            min(1.0, (t - t0 + 1) / 2), None
    v = (t - t0 - duree) / 5
    onde = math.exp(-4 * v) * math.cos(2 * math.pi * 1.1 * v) if v < 1.6 else 0
    return _s(1 + .11 * onde, 1 - .17 * onde, px, py), 1.0, None


def images_pousse(source: Path):
    c = _couches(source)
    place, tw, th, e = c.place, c.tw, c.th, c.e
    ident = np.eye(3)

    def centre(n, fx=.5, fy=.5):
        x, y, w, h = place[n]
        return x + fx * w, y + fy * h

    lettres = sorted((n for n in place if n.startswith("lettre_")), key=lambda n: int(n.split("_")[1]))
    mot = sorted((n for n in place if n.startswith("mot_")), key=lambda n: int(n.split("_")[1]))
    # Les sons, dans l'ordre que connaît le plugin (game/PlaceLogo.java) : la plaque, l'arbre de gauche, ceux de
    # droite, l'Oignon qui se pose, chaque lettre qui se pose, les Pikmin cueillis (bleu, jaune, rouge), la bulle, le
    # mot, l'éclat.
    sons = [F_PLAQUE, F_ARBRES["arbres_g"], F_ARBRES["arbres_d"], F_DESCENTE] \
        + [F_LETTRES + 2 * k + F_CHUTE for k in range(len(lettres))] \
        + [F_CUEILLE["bleu"], F_CUEILLE["jaune"], F_CUEILLE["rouge"], F_BULLE, F_MOT, F_ECLAT]
    assert len(set(sons)) == len(sons), "deux sons sur la même image : le plugin n'en jouerait qu'un"

    g = random.Random(41)
    etincelles = []
    if "bulle" in place:      # des flocons au-dessus de la bulle pendant que son mot s'écrit (loin du bord gauche)
        bx, by, bw, bh = place["bulle"]
        for i, (fx, fy) in enumerate([(.30, .05), (.62, -.04), (.86, .10), (.97, .40), (.45, -.08), (.75, .02), (.18, .12)]):
            etincelles.append(dict(x=bx + fx * bw, y=by + fy * bh, t=F_MOT + 1 + 3 * i // 2, vie=6,
                                   taille=g.uniform(12, 18) * e / 2, a=g.uniform(0, 30), style=GLACE))
    if "oignon" in place:     # un éclat sur la lumière de l'Oignon, puis sur la fleur du Pikmin jaune
        x, y = centre("oignon", .51, .08)
        etincelles.append(dict(x=x, y=y, t=F_ECLAT, vie=6, taille=20 * e / 2, a=10))
    if "jaune" in place:
        x, y = centre("jaune", .73, .19)
        etincelles.append(dict(x=x, y=y, t=F_ECLAT + 2, vie=5, taille=15 * e / 2, a=30))

    def mouvement(n, t):
        """(matrice, opacité, masque) d'une pièce à l'image t, ou None tant qu'elle n'est pas là."""
        x, y, w, h = place[n]
        if n == "sol":                                        # il s'étend depuis son milieu
            u = _doux((t - F_SOL + 1) / F_ETALE)
            demi = (w / 2 + 14) * u
            masque = np.clip((demi - np.abs(np.arange(tw) - (x + w / 2))) / 12, 0, 1)[None, :] * np.ones((th, 1))
            return ident, 1.0, (None if u >= 1 else masque)
        if n == "plaque":
            if t < F_PLAQUE:
                return None
            u = (t - F_PLAQUE) / 8
            px, py = centre(n)
            return _s(*(.3 + .7 * _rebond(u),) * 2, px, py), min(1.0, (t - F_PLAQUE + 1) / 3), None
        if n == "oignon":                                     # il descend du ciel en tanguant, et se tasse en se posant
            px, py = centre(n, .5, 1.0)
            if t < F_DESCENTE:
                k = 1 - _doux(t / F_DESCENTE)                 # 1 au départ (tout au-dessus de la toile), 0 posé
                angle = 7 * k * math.sin(2 * math.pi * 1.3 * t / F_DESCENTE)
                return _t(0, -(y + h + 10) * k) @ _r(angle, *centre(n, .5, .35)), 1.0, None
            v = (t - F_DESCENTE) / 5
            onde = math.exp(-4 * v) * math.cos(2 * math.pi * 1.1 * v) if v < 1.6 else 0
            return _s(1 + .05 * onde, 1 - .09 * onde, px, py), 1.0, None
        if n in F_ARBRES:                                     # ils poussent de leur pied
            t0 = F_ARBRES[n]
            if t < t0:
                return None
            u = (t - t0) / 8
            px, py = centre(n, .35 if n == "arbres_g" else .6, 1.0)
            return _s(.55 + .45 * _rebond(u), _rebond(u), px, py), min(1.0, (t - t0 + 1) / 2), None
        if n in F_HERBES:                                     # elles sortent de terre
            t0 = F_HERBES[n]
            if t < t0:
                return None
            u = (t - t0) / 6
            px, py = centre(n, .5, 1.0)
            return _s(.6 + .4 * _rebond(u), _rebond(u), px, py), min(1.0, (t - t0 + 1) / 2), None
        if n.startswith("lettre_"):
            return _chute(t, F_LETTRES + 2 * lettres.index(n), F_CHUTE, *centre(n, .5, 1.0), e)
        if n in F_CUEILLE:                                    # penché vers le dehors du logo
            return _cueille(t, F_CUEILLE[n], F_SAUT, centre(n, .5, 1.0), 110 * e / 2, -1 if n == "bleu" else 1)
        if n == "bulle":                                      # elle éclot de sa pointe, tournée vers le Pikmin bleu
            if t < F_BULLE:
                return None
            u = (t - F_BULLE) / 6
            px, py = centre(n, .23, .91)
            return _r(-10 * (1 - _doux(u)), px, py) @ _s(*(_rebond(u),) * 2, px, py), min(1.0, (t - F_BULLE + 1) / 2), None
        if n in mot:                                          # une lettre par image, qui grandit puis se pose
            t0 = F_MOT + mot.index(n)
            if t < t0:
                return None
            u = (t - t0) / 4
            px, py = centre(n)
            return _s(*(1.7 - .7 * _rebond(u),) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
        return ident, 1.0, None

    return _monte(c, F_IMAGES, mouvement, etincelles), sons


# -------------------------------------------------------------------------------------------------- style « carillon »
# La Ville du château d'Hyrule : le moule blanc du titre surgit, la vague sort de derrière lui, les lettres d'or
# tombent une à une dans leur moule et s'écrasent un peu en se posant, dans des étincelles de forge ; pendant ce temps
# les deux clochers montent de derrière le titre l'un après l'autre, puis le dôme entre eux, et le petit bloc
# apparaît. Les mots « VILLE DU CHÂTEAU DE » se posent ensuite un à un comme des tampons, au son d'un carillon ; le
# sous-titre se déroule depuis son milieu, le drapeau est hissé et claque au vent, un reflet passe sur l'or, puis un
# éclat brille sur la croix de chaque clocher.
# Les calques attendus dans couches/, de bas en haut : vague, dome, drapeau, petit_bloc, tour_g, tour_d, ville_0..
# (dans l'ordre de lecture), plaque (le moule), trait_0.. puis or_0.. (chaque lettre : son trait, et son or au-dessus
# de tous les traits ; les deux tombent ensemble), reflet (pas dans logo.png : on ne le voit que pendant son passage),
# sous_titre.
C_PLAQUE, C_VAGUE, C_ETALE = 0, 2, 8         # l'image où chaque pièce commence ; la vague met 8 images à sortir
C_LETTRES, C_CHUTE = 4, 4                    # une lettre toutes les 2 images ; elle met 4 images à tomber
C_TOURS = {"tour_g": 5, "tour_d": 7}         # chaque clocher met 10 images à monter
C_DOME, C_BLOC = 11, 15
C_MOTS = 19                                  # un mot toutes les 2 images
C_SOUS_TITRE, C_DRAPEAU, C_REFLET, C_ECLAT = 29, 35, 42, 50
C_IMAGES = 60                                # la dernière image est le logo seul
C_TENUE = 40                                 # il reste 2 s : l'animation a déjà duré 3 s
FORGE = dict(pointe=(255, 168, 64, 255), coeur=(255, 244, 210, 255))    # une étincelle de forge, orangée


def _vu_jusqua(c, n, sauf=()):
    """Le masque d'une pièce qui monte de derrière celles qui la couvriront : colonne par colonne, elle ne se montre
    jamais plus bas que là où on la voit dans le logo fini (les pièces de `sauf` n'y comptent pas)."""
    def au_repos(m):
        x, y, w, h = c.place[m]
        a = np.zeros((c.th, c.tw))
        a[y:y + h, x:x + w] = np.asarray(c.pieces[m].getchannel("A")).astype(np.float64) / 255
        return a
    ordre = list(c.place)
    dessus = np.zeros((c.th, c.tw))
    for m in ordre[ordre.index(n) + 1:]:
        if m not in sauf:
            dessus = np.maximum(dessus, au_repos(m))
    vu = au_repos(n) * (1 - dessus) > .5
    cols = np.nonzero(vu.any(axis=0))[0]
    bas = np.array([np.nonzero(vu[:, x])[0].max() for x in cols], dtype=np.float64)
    bas = np.interp(np.arange(c.tw), cols, bas, left=-9, right=-9)
    bas[:max(0, cols.min() - 2)] = -9
    bas[cols.max() + 3:] = -9
    return np.clip((bas[None, :] + 2 - np.arange(c.th)[:, None]) / 2, 0, 1)


def images_carillon(source: Path):
    c = _couches(source)
    place, tw, th, e = c.place, c.tw, c.th, c.e
    ident = np.eye(3)
    X = np.arange(tw, dtype=np.float64)[None, :]
    Y = np.arange(th, dtype=np.float64)[:, None]

    def centre(n, fx=.5, fy=.5):
        x, y, w, h = place[n]
        return x + fx * w, y + fy * h

    mots = sorted((n for n in place if n.startswith("ville_")), key=lambda n: int(n.split("_")[1]))
    lettres = sorted((n for n in place if n.startswith("trait_")), key=lambda n: int(n.split("_")[1]))
    # Les sons, dans l'ordre que connaît le plugin (game/PlaceLogo.java) : le moule, la vague, chaque lettre d'or qui
    # tombe dans son moule, les deux clochers, le dôme, chaque mot qui se pose, le sous-titre, le drapeau, le reflet,
    # l'éclat.
    sons = [C_PLAQUE, C_VAGUE] + [C_LETTRES + 2 * k + C_CHUTE for k in range(len(lettres))] \
        + [C_TOURS["tour_g"], C_TOURS["tour_d"], C_DOME] + [C_MOTS + 2 * k for k in range(len(mots))] \
        + [C_SOUS_TITRE, C_DRAPEAU, C_REFLET, C_ECLAT]
    assert len(set(sons)) == len(sons), "deux sons sur la même image : le plugin n'en jouerait qu'un"
    assert len(mots) == 4, "le plugin attend quatre mots (game/PlaceLogo.java, CHIME_WORDS)"
    # Les clochers et le dôme sortent de derrière le titre ; le drapeau, hissé plus tard, n'y compte pas.
    masques = {n: _vu_jusqua(c, n, sauf=("reflet", "drapeau")) for n in ("tour_g", "tour_d", "dome") if n in place}

    g = random.Random(53)
    etincelles = []
    for k, n in enumerate(lettres):              # des étincelles de forge jaillissent des pieds de la lettre qui se pose
        x, y, w, h = place[n]
        for fx, vx, vy in ((.12, -11, -9), (.5, g.uniform(-3, 3), -13), (.88, 11, -9)):
            etincelles.append(dict(x=x + fx * w, y=y + .9 * h, t=C_LETTRES + 2 * k + C_CHUTE, vie=6,
                                   taille=g.uniform(16, 21) * e / 2, a=g.uniform(0, 45), style=FORGE,
                                   vx=vx * e / 2, vy=vy * e / 2, g=3.2 * e / 2))
    for i, n in enumerate(("tour_g", "tour_d")):     # un éclat sur la croix de chaque clocher
        if n in place:
            x, y = centre(n, .49, 0)
            etincelles.append(dict(x=x, y=y + 7 * e / 2, t=C_ECLAT + 2 * i, vie=6, taille=18 * e / 2, a=10))

    def mouvement(n, t):
        """(matrice, opacité, masque) d'une pièce à l'image t, ou None tant qu'elle n'est pas là."""
        x, y, w, h = place[n]
        if n == "plaque":                             # il occupe toute la largeur : il ne rebondit qu'en hauteur
            u = (t - C_PLAQUE) / 8
            px, py = centre(n)
            return _s(.3 + .7 * _doux(u), .3 + .7 * _rebond(u), px, py), min(1.0, (t - C_PLAQUE + 1) / 3), None
        if n == "vague":                              # elle sort de derrière le moule, de droite à gauche, la crête en tête
            if t < C_VAGUE:
                return None
            u = _doux((t - C_VAGUE + 1) / C_ETALE)
            flou, pente = 60 * e / 2, .35
            biais = X - pente * (Y - (y + h / 2))
            front = x + w + flou + pente * h / 2 - (w + 2 * flou + pente * h) * u
            return ident, 1.0, (None if u >= 1 else np.clip((biais - front) / flou, 0, 1))
        if n in C_TOURS or n == "dome":               # ils montent de derrière le titre
            t0 = C_TOURS.get(n, C_DOME)
            if t < t0:
                return None
            u = (t - t0) / 10
            return _t(0, (1 - _rebond(u)) * h * .8), 1.0, masques[n]
        if n == "drapeau":                            # hissé le long de la hampe, il se déroule puis claque au vent
            if t < C_DRAPEAU:
                return None
            px, py = x, y + h / 2                     # contre la hampe
            u = _doux((t - C_DRAPEAU) / 6)
            sx = .25 + .75 * u
            if t >= C_DRAPEAU + 6:
                v = t - C_DRAPEAU - 6
                sx = 1 + .14 * math.exp(-.22 * v) * math.sin(1.9 * v)
            return _t(0, 24 * e / 2 * (1 - u)) @ _s(sx, 1, px, py), min(1.0, (t - C_DRAPEAU + 1) / 2), None
        if n == "petit_bloc":
            if t < C_BLOC:
                return None
            u = (t - C_BLOC) / 6
            px, py = centre(n)
            return _s(*(.3 + .7 * _rebond(u),) * 2, px, py), min(1.0, (t - C_BLOC + 1) / 2), None
        if n in mots:                                 # un tampon : il arrive grand et se pose (sans sortir de la toile)
            t0 = C_MOTS + 2 * mots.index(n)
            if t < t0:
                return None
            u = (t - t0) / 4
            px, py = centre(n)
            k, bord = 1.35, 10 * e / 2                # son plus grand ; ce qu'il garde de marge au bord de la toile
            px = min(max(px, (k * (x + w) - (tw - bord)) / (k - 1)), (k * x - bord) / (k - 1))
            return _s(*(k - (k - 1) * _rebond(u),) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
        if n.startswith(("trait_", "or_")):           # le trait et l'or d'une lettre tombent ensemble
            k = int(n.split("_")[1])
            return _chute(t, C_LETTRES + 2 * k, C_CHUTE, *centre("trait_%d" % k, .5, 1.0), e)
        if n == "reflet":                             # une bande de lumière passe en biais sur l'or, puis une plus fine
            if not C_REFLET <= t < C_REFLET + 10:
                return None
            u = (t - C_REFLET) / 9
            demi, pente = 46 * e / 2, .45
            biais = X - pente * (Y - (y + h / 2))
            xc = x - 4 * demi - pente * h / 2 + (w + 5 * demi + pente * h) * u
            bande = np.clip(1 - np.abs(biais - xc) / demi, 0, 1) ** 1.6 * .85
            fine = np.clip(1 - np.abs(biais - xc + 2.6 * demi) / (.35 * demi), 0, 1) ** 1.6 * .6
            return ident, 1.0, np.maximum(bande, fine)
        if n == "sous_titre":                         # il se déroule depuis son milieu
            if t < C_SOUS_TITRE:
                return None
            u = _doux((t - C_SOUS_TITRE) / 8)
            px, py = centre(n)
            demi = (w / 2 + 14) * u
            masque = np.clip((demi - np.abs(X - px)) / 12, 0, 1) * np.ones((th, 1))
            return _s(.86 + .14 * u, 1, px, py), 1.0, (None if u >= 1 else masque)
        return ident, 1.0, None

    return _monte(c, C_IMAGES, mouvement, etincelles), sons


# ----------------------------------------------------------------------------------------------------- style « braise »
# Le Sanctuaire de Lige-Feu : un sanctuaire gothique qu'on rallume. Le titre surgit éteint, couleur de cendre, le
# château monte de derrière lui, les ailes se déplient, puis chaque ligne du titre se rallume de gauche à droite : un
# front de flammes passe sur la cendre, laisse les lettres brûlantes (orangé blanc) puis à leurs couleurs en
# refroidissant, et jette des braises qui montent ; le halo rouge s'allume derrière lui. Les chaînes de devant sont tirées en place, les
# guirlandes de dessous tombent et se balancent, les roses éclosent en tournant, les chauves-souris sortent de derrière
# le château et vont se poser en battant des ailes, la toile se déroule sous l'aile, le cercle se trace des
# deux côtés jusqu'en bas, où son mot (« XP D'ARMES », en blanc, à la place des runes) se pose, et un éclat rouge brille au bout de la plus haute flèche du château.
# Les calques attendus dans couches/ : cercle, mot_cercle (tout en haut de la pile), cs_0..3 (les chauves-souris), toile, aile_g, aile_d, guirlande_0..2,
# chateau, halo_1, halo_2 et halo_rose_0..4 (le halo, partagé entre les lignes du titre et les roses), contour_1,
# contour_2 et contour_rose_0..4 (le contour blanc, partagé de même), rose_0..4, chaine_0, chaine_1, fond_1, fond_2,
# blanc_1, blanc_2, degrade_1, degrade_2, rouge_1, rouge_2 (chaque ligne : 1 « SANCTUAIRE DE », 2 « LIGE-FEU »), et,
# absents du logo, cendre_1, cendre_2 (chaque ligne éteinte, en gris charbon) et feu_1, feu_2 (chaque ligne d'un
# orangé brûlant : le feu qui passe).
B_PLAQUE, B_CHATEAU, B_AILES = 0, 3, 7       # l'image où chaque pièce commence
B_LIGNES, B_BRULE = {1: 12, 2: 19}, 10       # chaque ligne s'embrase en 10 images
B_CHAINES, B_TIRE = {"chaine_1": 25, "chaine_0": 27}, 6  # chaque chaîne est tirée en 6 images
B_CHUTE = 4                                  # une guirlande met 4 images à tomber
B_GUIRLANDES = 30                            # une guirlande toutes les 2 images
B_ROSES, B_ECLOT = 34, 6                     # une rose toutes les 2 images ; elle met 6 images à éclore
B_ORDRE_ROSES = (0, 1, 4, 2, 3)              # en bas à gauche, en bas à droite, puis en haut à droite
B_CHAUVES, B_VOL = 40, 9                     # une chauve-souris toutes les 2 images ; 9 images de vol
B_TOILE, B_CERCLE, B_ECLAT = 47, 48, 54
B_IMAGES = 60                                # la dernière image est le logo seul
B_TENUE = 40                                 # il reste 2 s : l'animation a déjà duré 3 s
BRAISE = dict(forme="braise")
SANG = dict(pointe=(255, 92, 84, 255), coeur=(255, 238, 232, 255))     # un éclat rouge


def images_braise(source: Path):
    c = _couches(source)
    place, tw, th, e = c.place, c.tw, c.th, c.e
    ident = np.eye(3)
    X = np.arange(tw, dtype=np.float64)[None, :]
    Y = np.arange(th, dtype=np.float64)[:, None]
    k2 = e / 2                                     # les distances sont pensées pour des calques deux fois plus grands

    def centre(n, fx=.5, fy=.5):
        x, y, w, h = place[n]
        return x + fx * w, y + fy * h

    def boite(*noms):
        x0 = min(place[n][0] for n in noms)
        y0 = min(place[n][1] for n in noms)
        x1 = max(place[n][0] + place[n][2] for n in noms)
        y1 = max(place[n][1] + place[n][3] for n in noms)
        return x0, y0, x1, y1

    # Le front des flammes de chaque ligne : il part avant le bord gauche et finit après le bord droit ; il ondule.
    lignes = {i: boite("degrade_%d" % i, "rouge_%d" % i) for i in (1, 2)}
    FLOU, CHALEUR, LANGUE = 10 * k2, 130 * k2, 14 * k2

    def front(i, t):
        x0, y0, x1, y1 = lignes[i]
        u = (t - B_LIGNES[i] + 1) / B_BRULE
        xf = x0 - 2 * LANGUE + (x1 - x0 + 4 * LANGUE) * u
        return xf + LANGUE * (np.sin(Y * .09 / k2 + t * 1.7) + .6 * np.sin(Y * .23 / k2 - t * 2.3)) / 1.6

    def allume(i, t, flou=FLOU, avance=0.0):
        if t < B_LIGNES[i]:
            return None
        if t >= B_LIGNES[i] + B_BRULE + 2:
            return 1.0
        return np.clip((front(i, t) + avance - X) / flou, 0, 1)

    # Les sons, dans l'ordre que connaît le plugin (game/PlaceLogo.java) : le titre en cendre, le château, les ailes,
    # chaque ligne qui se rallume, les deux chaînes tirées, les guirlandes, les cinq roses, les chauves-souris, la toile,
    # le cercle de runes, l'éclat.
    sons = [B_PLAQUE, B_CHATEAU, B_AILES, B_LIGNES[1], B_LIGNES[2]] \
        + [B_CHAINES[n] + B_TIRE for n in ("chaine_1", "chaine_0")] + [B_GUIRLANDES + B_CHUTE] \
        + [B_ROSES + 2 * k + 2 for k in range(5)] + [B_CHAUVES + 1, B_TOILE, B_CERCLE, B_ECLAT]
    assert len(set(sons)) == len(sons), "deux sons sur la même image : le plugin n'en jouerait qu'un"
    # Le château sort de derrière le titre ; ce qui arrive après lui (roses, chaînes, halo, feu) n'y compte pas.
    masque_chateau = _vu_jusqua(c, "chateau", sauf=tuple(n for n in place if n.startswith(("halo_", "feu_", "rose_",
                                                                                           "contour_rose_", "chaine_"))))

    # L'axe de chaque chaîne de devant (sa plus grande longueur), orienté vers la droite, et son bout de départ.
    axes = {}
    for n in B_CHAINES:
        x, y, w, h = place[n]
        ys, xs = np.nonzero(np.asarray(c.pieces[n].getchannel("A")) > 128)
        pts = np.stack([xs + x, ys + y]).astype(np.float64)
        moy = pts.mean(axis=1, keepdims=True)
        vp = np.linalg.eigh(np.cov(pts - moy))[1][:, -1]
        d = vp if vp[0] > 0 else -vp
        proj = ((pts - moy) * d[:, None]).sum(axis=0)
        axes[n] = (d, moy[:, 0] + proj.min() * d, proj.max() - proj.min())

    g = random.Random(117)
    etincelles = []
    for i in (1, 2):                               # des braises jaillissent du front et montent
        x0, y0, x1, y1 = lignes[i]
        for t in range(B_LIGNES[i], B_LIGNES[i] + B_BRULE):
            u = (t - B_LIGNES[i] + 1) / B_BRULE
            xf = x0 - 2 * LANGUE + (x1 - x0 + 4 * LANGUE) * u
            for _ in range(3):
                etincelles.append(dict(x=xf + g.uniform(-20, 10) * k2, y=g.uniform(y0 + .15 * (y1 - y0), y1 - .1 * (y1 - y0)),
                                       t=t, vie=g.randint(6, 9), taille=g.uniform(6, 10) * k2, a=0, style=BRAISE,
                                       vx=g.uniform(-2, 3) * k2, vy=g.uniform(-13, -7) * k2, g=.6 * k2))
    for t in range(B_ECLAT - 4, B_IMAGES - 9):     # à la fin, quelques braises montent encore du titre
        x0, y0, x1, y1 = boite("degrade_1", "degrade_2")
        etincelles.append(dict(x=g.uniform(x0, x1), y=g.uniform(y0, y0 + .5 * (y1 - y0)), t=t, vie=g.randint(5, 7),
                               taille=g.uniform(4.5, 7) * k2, a=0, style=BRAISE, vx=g.uniform(-1.5, 1.5) * k2,
                               vy=g.uniform(-9, -5) * k2))
    # L'éclat : au bout de la plus haute flèche du château.
    xc, yc, wc, hc = place["chateau"]
    al = np.asarray(c.pieces["chateau"].getchannel("A"))
    haut = np.nonzero((al > 128).any(axis=1))[0][0]
    pointe = xc + np.nonzero(al[haut] > 128)[0].mean(), yc + haut
    etincelles.append(dict(x=pointe[0], y=pointe[1] + 4 * k2, t=B_ECLAT, vie=7, taille=20 * k2, a=10, style=SANG))
    # Le cercle de runes se trace depuis le haut (caché derrière le titre), des deux côtés, jusqu'aux runes en bas.
    x, y, w, h = place["cercle"]
    ccx, ccy, rx, ry = x + w / 2, y + .415 * h, w / 2 - 3 * k2, .40 * h
    if "mot_cercle" in place:                 # le calque ne porte plus de runes sous l'ellipse : elle l'occupe en entier
        ccy, ry = y + h / 2, h / 2 - 3 * k2
    angle_cercle = np.abs(np.arctan2(X - ccx, -(Y - ccy) * rx / ry))      # 0 en haut, pi en bas
    for t in range(B_CERCLE, B_CERCLE + 8):
        a = math.pi * min(1.0, (t - B_CERCLE + 1) / 7)
        for sens in (-1, 1):
            etincelles.append(dict(x=ccx + sens * rx * math.sin(a), y=ccy - ry * math.cos(a), t=t, vie=4,
                                   taille=6.5 * k2, a=0, style=BRAISE))

    def mouvement(n, t):
        """(matrice, opacité, masque) d'une pièce à l'image t, ou None tant qu'elle n'est pas là."""
        x, y, w, h = place[n]
        if n in ("cendre_1", "cendre_2"):          # le titre éteint surgit (il ne rebondit qu'en hauteur), puis brûle
            x0, y0, x1, y1 = boite("cendre_1", "cendre_2")
            u = (t - B_PLAQUE) / 8
            a = allume(int(n[-1]), t)
            if isinstance(a, float):
                return None
            return _s(.3 + .7 * _doux(u), .3 + .7 * _rebond(u), (x0 + x1) / 2, (y0 + y1) / 2), \
                min(1.0, (t - B_PLAQUE + 1) / 3), (None if a is None else 1 - a)
        if n == "chateau":                          # il monte de derrière le titre
            if t < B_CHATEAU:
                return None
            u = (t - B_CHATEAU) / 10
            return _t(0, (1 - _rebond(u)) * h * .7), 1.0, masque_chateau
        if n in ("aile_g", "aile_d"):              # repliées vers le haut derrière le titre, elles se déplient
            t0 = B_AILES + (n == "aile_d")
            if t < t0:
                return None
            u = (t - t0) / 9
            sens = 1 if n == "aile_g" else -1
            px, py = centre(n, .93 if sens > 0 else .07, .45)
            k = .5 + .5 * _doux(u)
            return _r(sens * 68 * (1 - _rebond(u)), px, py) @ _s(k, k, px, py), min(1.0, (t - t0 + 1) / 2), None
        for i in (1, 2):                           # chaque ligne s'embrase
            if n in ("contour_%d" % i, "fond_%d" % i, "blanc_%d" % i, "degrade_%d" % i, "rouge_%d" % i):
                m = allume(i, t)
                return None if m is None else (ident, 1.0, None if isinstance(m, float) else m)
            if n == "halo_%d" % i:
                m = allume(i, t - 1, flou=60 * k2, avance=-20 * k2)
                return None if m is None else (ident, 1.0, None if isinstance(m, float) else m)
            if n == "feu_%d" % i:
                if not B_LIGNES[i] <= t < B_LIGNES[i] + B_BRULE + 8:
                    return None
                f = front(i, t)
                chaud = np.clip((f - X) / FLOU, 0, 1) * np.clip(1 - (f - X) / CHALEUR, 0, 1) ** 1.3
                return ident, .95, chaud
        if n in B_CHAINES:                         # tirée à travers le titre le long de son axe, puis un à-coup
            t0 = B_CHAINES[n]
            if t < t0:
                return None
            (dx, dy), (sx, sy), longueur = axes[n]
            if t < t0 + B_TIRE:
                recul = (1 - _doux((t - t0 + 1) / B_TIRE)) * longueur
                cache = np.clip(((X - sx) * dx + (Y - sy) * dy) / (6 * k2), 0, 1)
                return _t(-recul * dx, -recul * dy), 1.0, cache
            v = t - t0 - B_TIRE
            a_coup = 5 * k2 * math.exp(-.5 * v) * math.sin(2.1 * v + 2.2)
            return _t(a_coup * dx, a_coup * dy), 1.0, None
        if n.startswith("guirlande_"):              # elles tombent de derrière le titre et se balancent
            t0 = B_GUIRLANDES + 2 * int(n[-1])
            if t < t0:
                return None
            px, py = centre(n, .5, 0)
            if t < t0 + B_CHUTE:
                u = (t - t0) / B_CHUTE
                return _t(0, -60 * k2 * (1 - u * u)), min(1.0, (t - t0 + 1) / 2), None
            v = t - t0 - B_CHUTE
            return _r(7 * math.exp(-.3 * v) * math.sin(1.5 * v + 1.0), px, py), 1.0, None
        for k in range(5):                         # chaque rose éclot en tournant, avec son contour et son halo
            if n in ("rose_%d" % k, "contour_rose_%d" % k, "halo_rose_%d" % k):
                t0 = B_ROSES + 2 * B_ORDRE_ROSES.index(k)
                if t < t0:
                    return None
                u = (t - t0) / B_ECLOT
                px, py = centre("rose_%d" % k)
                s = .15 + .85 * _rebond(u)
                return _r(-80 * (1 - _doux(u)), px, py) @ _s(s, s, px, py), min(1.0, (t - t0 + 1) / 2), None
        if n.startswith("cs_"):                    # chacune sort de derrière le château et va se poser
            k = int(n[-1])
            t0 = B_CHAUVES + 2 * k
            if t < t0:
                return None
            u = min(1.0, (t - t0) / B_VOL)
            ex, ey = centre(n)
            sx, sy = xc + .5 * wc, yc + .45 * hc
            cx_, cy_ = (sx + ex) / 2, min(sy, ey) - 120 * k2
            d = _doux(u)
            bx = (1 - d) ** 2 * sx + 2 * (1 - d) * d * cx_ + d * d * ex
            by = (1 - d) ** 2 * sy + 2 * (1 - d) * d * cy_ + d * d * ey
            ampl = .55 if u < 1 else .55 * math.exp(-.6 * (t - t0 - B_VOL))
            battement = 1 - ampl * abs(math.sin(math.pi * (t - t0) / 2.5))
            taille = .2 + .8 * d
            return _t(bx - ex, by - ey) @ _s(taille, taille * battement, ex, ey), min(1.0, (t - t0 + 1) / 2), None
        if n == "toile":                            # elle se déroule sous l'aile, depuis son haut
            if t < B_TOILE:
                return None
            u = (t - B_TOILE) / 6
            px, py = centre(n, .5, 0)
            return _s(.6 + .4 * _doux(u), .05 + .95 * _rebond(u), px, py), min(1.0, (t - B_TOILE + 1) / 2), None
        if n == "cercle":
            if t < B_CERCLE:
                return None
            a = math.pi * min(1.0, (t - B_CERCLE + 1) / 7) * 1.04
            return ident, 1.0, (None if t >= B_CERCLE + 8 else np.clip((a - angle_cercle) / .08, 0, 1))
        if n == "mot_cercle":                       # le mot sous le cercle se pose quand le tracé arrive en bas
            t0 = B_CERCLE + 5
            if t < t0:
                return None
            u = (t - t0) / 4
            px, py = centre(n, .5, 0)
            return _s(*(1.35 - .35 * _rebond(u),) * 2, px, py), min(1.0, (t - t0 + 1) / 3), None
        return ident, 1.0, None

    return _monte(c, B_IMAGES, mouvement, etincelles), sons


# ------------------------------------------------------------------------------------------------- style « floraison »
# Blossoming Arcadia : un autocollant de jardin qui fleurit. Le contour brun surgit, les lettres de « Blossoming »
# tombent une à une et s'écrasent un peu en se posant, pendant que des pétales de cerisier volent ; celles de
# « arcadia » bondissent ensuite de leur pied, à plat d'abord, comme sur un trampoline, et retombent en se tassant.
# Puis les Pikmin tombent du ciel l'un après l'autre : chacun atterrit sur une lettre (ou sur un Pikmin déjà là), qui
# s'écrase un peu sous le choc, rebondit, roule jusqu'à sa place en faisant un tour sur lui-même et s'y balance avant
# de s'arrêter ; le Pikmin de roche tombe tout droit en dernier, au sommet de la pile. La bulle éclot de sa pointe,
# tournée vers « arcadia », son mot « Pommes Dorées » s'écrit lettre par lettre sous des étincelles d'or, et un éclat
# passe sur le Pikmin de roche, puis sur l'or du mot.
# Les calques attendus dans couches/, de bas en haut : fond, bulle, contour_mot_1.., mot_1.. (dans l'ordre de
# lecture ; chaque lettre arrive avec son contour), bas_0..6 (« arcadia »), pikmin_<couleur>, lettre_0..9
# (« Blossoming »). Le découpage : prive/logos/arcadia/couches.py.
FL_FOND = 0                                  # l'image où le contour surgit
FL_LETTRES, FL_CHUTE = 3, 4                  # une lettre toutes les 2 images ; elle met 4 images à tomber
FL_BAS, FL_BOND = 20, 5                      # une lettre de « arcadia » toutes les 2 images ; son bond dure 5 images
# Les Pikmin, dans l'ordre où ils tombent, et où chacun atterrit : tant de pixels (du logo en jeu, 576 de large) à
# droite de sa place (à gauche si c'est négatif), d'où il roule jusqu'à elle. 0 : il tombe tout droit.
FL_PIKMIN = {"rouge": -32, "jaune": 38, "bleu": 38, "bleu_bas": 30, "blanc": -32, "violet": -20, "glace": 40,
             "rose_g": -22, "rose_d": 22, "roche": 0}
FL_PLUIE, FL_TOMBE, FL_ROULE = 27, 6, 8      # un Pikmin toutes les 2 images ; 6 images de chute, 8 pour rouler
FL_BULLE, FL_MOT, FL_ECLAT = 44, 48, 64      # la bulle éclot ; son mot s'écrit, une lettre par image ; l'éclat
FL_IMAGES = 68                               # la dernière image est le logo seul
FL_TENUE = 40                                # il reste 2 s : l'animation a déjà duré 3,4 s
PETALE = dict(forme="petale")
PETALE_PALE = dict(forme="petale", couleur=(255, 206, 220, 255), bord=(255, 244, 247, 255))


def _bondit(t, t0, duree, px, py, e):
    """Une lettre qui bondit de son pied (px, py) : elle sort à plat à l'image t0, s'étire en sautant, retombe
    `duree` images plus tard et se tasse un peu. Rend (matrice, opacité, masque), ou None tant qu'elle n'est pas sortie."""
    if t < t0:
        return None
    if t < t0 + duree:
        u = (t - t0) / duree
        r = _rebond(u)
        return _t(0, -36 * e / 2 * math.sin(math.pi * u)) @ _s(1.2 - .2 * r, .15 + .85 * r, px, py), \
            min(1.0, (t - t0 + 1) / 2), None
    v = (t - t0 - duree) / 5
    onde = math.exp(-4 * v) * math.cos(2 * math.pi * 1.1 * v) if v < 1.6 else 0
    return _s(1 + .11 * onde, 1 - .17 * onde, px, py), 1.0, None


def _roule(t, t0, pied, corps, dx, dy, e):
    """Un Pikmin qui tombe du ciel à l'image t0, atterrit FL_TOMBE images plus tard à (dx, dy) de sa place (sur ce
    qui est dessous), s'y écrase, rebondit un peu et roule jusqu'à sa place en FL_ROULE images en faisant un tour sur
    lui-même (autour du milieu de son corps), puis s'y balance avant de s'arrêter. Rend (matrice, opacité, masque),
    ou None tant qu'il n'est pas parti."""
    if t < t0:
        return None
    px, py = pied
    sens = (dx < 0) - (dx > 0)                    # 1 : il roule vers la droite
    if t < t0 + FL_TOMBE:                         # il tombe de plus en plus vite, d'au-dessus de la toile
        u = (t - t0) / FL_TOMBE
        return _t(dx, dy - (py + dy + 10) * (1 - u * u)) @ _r(-25 * sens * (1 - u), *corps), 1.0, None
    if t < t0 + FL_TOMBE + FL_ROULE:
        v = (t - t0 - FL_TOMBE) / FL_ROULE
        q = _doux(v)
        choc = max(0.0, 1 - (t - t0 - FL_TOMBE) / 2)  # écrasé à l'atterrissage, puis il reprend sa forme
        saut = -18 * e / 2 * math.sin(math.pi * min(1.0, v * 2.2)) if v < 1 / 2.2 else 0.0
        if dx == 0:                               # tombé tout droit : il rebondit un peu plus haut, sans rouler
            saut *= 1.4
        return _t(dx * (1 - q), dy * (1 - q) + saut) @ _r(360 * sens * q, *corps) \
            @ _s(1 + .22 * choc, 1 - .28 * choc, px, py), 1.0, None
    w = (t - t0 - FL_TOMBE - FL_ROULE) / 5
    penche = 8 * (sens or 1) * math.exp(-3 * w) * math.sin(2 * math.pi * 1.2 * w) if w < 2 else 0
    return _r(penche, px, py), 1.0, None


def _choc(t, th, px, py):
    """Ce qui reçoit un Pikmin à l'image th s'écrase un peu sous le choc, autour de son pied (px, py)."""
    v = (t - th) / 4
    if v < 0 or v >= 1.6:
        return None
    onde = math.exp(-4 * v) * math.cos(2 * math.pi * 1.1 * v)
    return _s(1 + .08 * onde, 1 - .12 * onde, px, py)


def images_floraison(source: Path):
    c = _couches(source)
    place, tw, th, e = c.place, c.tw, c.th, c.e
    ident = np.eye(3)

    def centre(n, fx=.5, fy=.5):
        x, y, w, h = place[n]
        return x + fx * w, y + fy * h

    lettres = sorted((n for n in place if n.startswith("lettre_")), key=lambda n: int(n.split("_")[1]))
    bas = sorted((n for n in place if n.startswith("bas_")), key=lambda n: int(n.split("_")[1]))
    mot = sorted((n for n in place if n.startswith("mot_")), key=lambda n: int(n.split("_")[1]))
    pikmin = ["pikmin_" + n for n in FL_PIKMIN if "pikmin_" + n in place]
    # Le plugin (game/PlaceLogo.java) connaît la note de chaque lettre : dix en haut, sept en bas.
    assert len(lettres) == 10 and len(bas) == 7, "PlaceLogo.java attend 10 lettres en haut et 7 en bas"
    tombe = {n: FL_PLUIE + 2 * k for k, n in enumerate(pikmin)}
    # Les sons, dans l'ordre que connaît le plugin : le contour, chaque lettre de « Blossoming » qui se pose, chaque
    # lettre de « arcadia » qui bondit, chaque Pikmin qui atterrit (dans l'ordre de FL_PIKMIN), la bulle, le mot,
    # l'éclat.
    sons = [FL_FOND] + [FL_LETTRES + 2 * k + FL_CHUTE for k in range(len(lettres))] \
        + [FL_BAS + 2 * k for k in range(len(bas))] + [tombe[n] + FL_TOMBE for n in pikmin] \
        + [FL_BULLE, FL_MOT, FL_ECLAT]
    assert len(set(sons)) == len(sons), "deux sons sur la même image : le plugin n'en jouerait qu'un"
    assert max(sons) < FL_IMAGES - 1

    # Où chaque Pikmin atterrit : sur la lettre ou le Pikmin déjà posé dont le haut est le plus près de son pied, à
    # l'endroit où il tombe (s'il n'y a rien, à sa hauteur). Ce qui le reçoit s'écrase sous le choc.
    arrivee, chocs = {}, {}
    for n in pikmin:
        dx = FL_PIKMIN[n[len("pikmin_"):]] * e
        px, py = centre(n, .5, 1.0)
        x = px + dx
        dessous = [m for m in lettres + [q for q in pikmin if tombe[q] < tombe[n]]
                   if place[m][0] <= x <= place[m][0] + place[m][2] and abs(place[m][1] - py) < .35 * place[m][3]]
        dy = 0.0
        if dessous:
            m = min(dessous, key=lambda m: abs(place[m][1] - py))
            dy = place[m][1] - py
            chocs.setdefault(m, []).append(tombe[n] + FL_TOMBE)
        arrivee[n] = (dx, dy)

    g = random.Random(52)
    x0, y0, w0, h0 = place["fond"]
    etincelles = []
    for i in range(22):                       # des pétales qui volent au-dessus du logo, poussés vers la droite
        etincelles.append(dict(x=x0 + g.uniform(.04, .9) * w0, y=y0 + g.uniform(-.05, .75) * h0, t=6 + i * 3 // 2,
                               vie=g.randint(12, 16), taille=g.uniform(15, 21) * e / 2, a=g.uniform(0, 360),
                               vx=g.uniform(2.5, 5) * e / 2, vy=g.uniform(2, 4) * e / 2,
                               style=PETALE if i % 3 else PETALE_PALE))
    if "bulle" in place:                      # des étincelles d'or autour de la bulle pendant que son mot s'écrit
        bx, by, bw, bh = place["bulle"]
        for i, (fx, fy) in enumerate([(.35, .08), (.66, .02), (.9, .2), (.98, .55), (.5, .0), (.8, .1), (.2, .2)]):
            etincelles.append(dict(x=bx + fx * bw, y=by + fy * bh, t=FL_MOT + 1 + 3 * i // 2, vie=6,
                                   taille=g.uniform(12, 17) * e / 2, a=g.uniform(0, 30)))
    if "pikmin_roche" in place:               # un éclat sur le cristal du Pikmin de roche, puis sur l'or du mot
        x, y = centre("pikmin_roche", .62, .42)
        etincelles.append(dict(x=x, y=y, t=FL_ECLAT, vie=6, taille=19 * e / 2, a=10))
    if "mot_1" in place:
        x, y = centre("mot_1", .55, .15)
        etincelles.append(dict(x=x, y=y, t=FL_ECLAT + 2, vie=5, taille=15 * e / 2, a=30))

    def pose(n, t):
        """(matrice, opacité, masque) d'une pièce à l'image t, ou None tant qu'elle n'est pas là."""
        if n == "fond":                                       # l'autocollant surgit de son milieu
            if t < FL_FOND:
                return None
            u = (t - FL_FOND) / 8
            px, py = centre(n)
            return _s(*(.3 + .7 * _rebond(u),) * 2, px, py), min(1.0, (t - FL_FOND + 1) / 3), None
        if n.startswith("lettre_"):
            return _chute(t, FL_LETTRES + 2 * lettres.index(n), FL_CHUTE, *centre(n, .5, 1.0), e)
        if n in bas:
            return _bondit(t, FL_BAS + 2 * bas.index(n), FL_BOND, *centre(n, .5, 1.0), e)
        if n in pikmin:
            return _roule(t, tombe[n], centre(n, .5, 1.0), centre(n, .5, .64), *arrivee[n], e)
        if n == "bulle":                                      # elle éclot de sa pointe, tournée vers « arcadia »
            if t < FL_BULLE:
                return None
            u = (t - FL_BULLE) / 6
            px, py = centre(n, .03, .03)
            return _r(-10 * (1 - _doux(u)), px, py) @ _s(*(_rebond(u),) * 2, px, py), min(1.0, (t - FL_BULLE + 1) / 2), None
        k = n[len("contour_"):] if n.startswith("contour_mot_") else n
        if k in mot:                                          # une lettre par image (et son contour), qui grandit puis se pose
            t0 = FL_MOT + mot.index(k)
            if t < t0:
                return None
            u = (t - t0) / 4
            px, py = centre(k)
            return _s(*(1.7 - .7 * _rebond(u),) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
        return ident, 1.0, None

    def mouvement(n, t):
        p = pose(n, t)
        if p is None or n not in chocs:
            return p
        m, opacite, masque = p
        for th in chocs[n]:
            s = _choc(t, th, *centre(n, .5, 1.0))
            if s is not None:
                m = m @ s
        return m, opacite, masque

    return _monte(c, FL_IMAGES, mouvement, etincelles), sons


# ---------------------------------------------------------------------------------------------------- style « soleil »
# Sun-Speckled Terrace : une terrasse d'automne tachetée de soleil. Le contour et le décor surgissent, les quatre
# arbres poussent de leur pied, le bandeau orange se déroule de gauche à droite et la plaque du titre surgit ; les
# douze signes de « SUN-SPECKLED » éclosent un à un sur le bandeau (chacun avec son halo), puis les sept lettres de
# « TERRACE » tombent une à une et s'écrasent un peu en se posant. Les trois pommes de pin tombent alors du ciel,
# rebondissent et roulent jusqu'à leur place ; chaque Pikmin (le bleu, le jaune, puis le rouge) est cueilli : il
# jaillit tout petit, saute en faisant une pirouette et retombe ; la feuille descend en se balançant et se pose sur
# le R. La bulle éclot de sa pointe (en bas à gauche, tournée vers le bandeau) et son mot, « xp », s'écrit lettre
# par lettre sous des étincelles. Pendant tout ce temps des taches de soleil dorées s'allument et s'éteignent sur le
# logo, les étoiles du décor scintillent, et un éclat passe à la fin sur le bandeau puis sur le titre.
# Les calques attendus dans couches/, de bas en haut : contour, fond, etoile_0..5, arbre_0..3, bandeau, halo_0..11,
# haut_0..11 (« SUN-SPECKLED »), sous_<pièce> (le liseré crème d'une pièce, qui la suit), pikmin_<couleur>,
# pomme_0..2, plaque, lettre_0..6 (« TERRACE »), feuille, bulle, mot_1.. (dans l'ordre de lecture). Le découpage : prive/logos/terrace/couches.py.
S_FOND, S_ARBRES, S_BANDEAU, S_PLAQUE = 0, 2, 6, 9
S_HAUT = 11                                  # un signe de « SUN-SPECKLED » par image
S_LETTRES, S_CHUTE = 22, 4                   # une lettre de « TERRACE » toutes les 2 images ; elle met 4 images à tomber
# Les pommes de pin, dans l'ordre où elles tombent, et où chacune atterrit : tant de pixels (du logo en jeu) à droite
# de sa place (à gauche si c'est négatif), d'où elle roule jusqu'à elle.
S_POMMES = {"pomme_1": -30, "pomme_2": 34, "pomme_0": 40}
S_PLUIE = 36                                 # une pomme de pin toutes les 2 images (elle atterrit FL_TOMBE images après)
S_PIKMIN = {"pikmin_bleu": 1, "pikmin_jaune": -1, "pikmin_rouge": 1}    # dans l'ordre où ils sont cueillis ; le sens où ils penchent
S_CUEILLE, S_SAUT = 45, 6                    # un Pikmin toutes les 3 images ; son saut dure 6 images
S_FEUILLE, S_VOL = 55, 7                     # la feuille part ; elle met 7 images à se poser
S_BULLE, S_MOT, S_ECLAT = 63, 67, 71         # la bulle éclot ; son mot s'écrit, une lettre par image ; l'éclat
S_IMAGES = 76                                # la dernière image est le logo seul
S_TENUE = 40                                 # il reste 2 s : l'animation a déjà duré 3,8 s
SOLEIL = dict(pointe=(255, 214, 92, 255), coeur=(255, 250, 226, 255))


def images_soleil(source: Path):
    c = _couches(source)
    place, tw, th, e = c.place, c.tw, c.th, c.e
    ident = np.eye(3)

    def centre(n, fx=.5, fy=.5):
        x, y, w, h = place[n]
        return x + fx * w, y + fy * h

    def rang(prefixe):
        return sorted((n for n in place if n.startswith(prefixe)), key=lambda n: int(n.split("_")[1]))

    haut, lettres, arbres, etoiles = rang("haut_"), rang("lettre_"), rang("arbre_"), rang("etoile_")
    pommes = [n for n in S_POMMES if n in place]
    pikmin = [n for n in S_PIKMIN if n in place]
    # Le plugin (game/PlaceLogo.java) connaît la note de chaque signe : douze en haut, sept en bas.
    assert len(haut) == 12 and len(lettres) == 7 and len(pommes) == 3 and len(pikmin) == 3, \
        "PlaceLogo.java attend 12 signes, 7 lettres, 3 pommes de pin et 3 Pikmin"
    tombe = {n: S_PLUIE + 2 * k for k, n in enumerate(pommes)}
    cueilli = {n: S_CUEILLE + 3 * k for k, n in enumerate(pikmin)}
    mot = rang("mot_")
    # Les sons, dans l'ordre que connaît le plugin : le décor, les arbres, le bandeau, la plaque, chaque signe du
    # bandeau, chaque lettre de « TERRACE » qui se pose, chaque pomme de pin qui atterrit, chaque Pikmin cueilli, la
    # feuille qui se pose, la bulle, le mot, l'éclat.
    sons = [S_FOND, S_ARBRES, S_BANDEAU, S_PLAQUE] + [S_HAUT + k for k in range(len(haut))] \
        + [S_LETTRES + 2 * k + S_CHUTE for k in range(len(lettres))] + [tombe[n] + FL_TOMBE for n in pommes] \
        + [cueilli[n] for n in pikmin] + [S_FEUILLE + S_VOL, S_BULLE, S_MOT, S_ECLAT]
    assert len(set(sons)) == len(sons), "deux sons sur la même image : le plugin n'en jouerait qu'un"
    assert max(sons) < S_IMAGES - 1

    # Le front du bandeau qui se déroule : une rampe de gauche à droite sur toute la toile.
    bx, by, bw, bh = place["bandeau"]
    xs = np.arange(tw, dtype=np.float64)[None, :].repeat(th, axis=0)

    g = random.Random(63)
    x0, y0, w0, h0 = place["fond"]
    etincelles = []
    for i in range(26):                       # les taches de soleil : elles s'allument et s'éteignent sur place
        etincelles.append(dict(x=x0 + g.uniform(.05, .95) * w0, y=y0 + g.uniform(.0, .95) * h0, t=3 + i * 2 + g.randint(0, 1),
                               vie=g.randint(6, 9), taille=g.uniform(9, 17) * e / 2, a=g.uniform(0, 90), style=SOLEIL))
    if "bulle" in place:                      # des étincelles d'or autour de la bulle pendant que son mot s'écrit
        ux, uy, uw, uh = place["bulle"]
        for i, (fx, fy) in enumerate([(.2, .05), (.62, -.04), (.97, .3), (.85, .9)]):
            etincelles.append(dict(x=ux + fx * uw, y=uy + fy * uh, t=S_MOT + i, vie=5,
                                   taille=g.uniform(9, 13) * e / 2, a=g.uniform(0, 30)))
    x, y = centre("bandeau", .5, .5)          # l'éclat final : sur le bandeau, puis sur le titre
    etincelles.append(dict(x=bx + .18 * bw, y=by + .3 * bh, t=S_ECLAT, vie=5, taille=20 * e / 2, a=10))
    etincelles.append(dict(x=bx + .8 * bw, y=by + .35 * bh, t=S_ECLAT + 1, vie=5, taille=17 * e / 2, a=30))
    x, y = centre(lettres[4], .5, .1)
    etincelles.append(dict(x=x, y=y, t=S_ECLAT + 2, vie=5, taille=18 * e / 2, a=20))

    def pose(n, t):
        """(matrice, opacité, masque) d'une pièce à l'image t, ou None tant qu'elle n'est pas là."""
        if n in ("contour", "fond"):                          # le décor surgit de son milieu, le contour un rien avant
            if t < S_FOND:
                return None
            u = (t - S_FOND + (1 if n == "contour" else 0)) / 8
            px, py = centre("contour")
            return _s(*(.3 + .7 * _rebond(u),) * 2, px, py), min(1.0, (t - S_FOND + 1) / 3), None
        if n in arbres:                                       # un arbre pousse de son pied, l'un après l'autre
            t0 = S_ARBRES + arbres.index(n)
            if t < t0:
                return None
            u = (t - t0) / 6
            px, py = centre(n, .5, 1.0)
            return _s(.6 + .4 * _rebond(u), _rebond(u), px, py), min(1.0, (t - t0 + 1) / 2), None
        if n in etoiles:                                      # une étoile du décor éclot, puis scintille
            t0 = 8 + 3 * etoiles.index(n)
            if t < t0:
                return None
            k = _rebond((t - t0) / 5) * (1 + .18 * math.sin((t - t0) * 1.3 + etoiles.index(n)))
            return _s(k, k, *centre(n)), 1.0, None
        if n == "bandeau":                                    # il se déroule de gauche à droite
            if t < S_BANDEAU:
                return None
            if t >= S_BANDEAU + 6:
                return ident, 1.0, None
            front = bx + bw * 1.15 * (t - S_BANDEAU + 1) / 6
            return ident, 1.0, np.clip((front - xs) / (.15 * bw), 0, 1)
        if n == "plaque":
            if t < S_PLAQUE:
                return None
            u = (t - S_PLAQUE) / 6
            px, py = centre(n)
            return _s(.5 + .5 * _rebond(u), .2 + .8 * _rebond(u), px, py), min(1.0, (t - S_PLAQUE + 1) / 2), None
        if n in haut:                                         # un signe éclot sur sa bulle, avec son halo
            t0 = S_HAUT + haut.index(n)
            if t < t0:
                return None
            k = .2 + .8 * _rebond((t - t0) / 5)
            return _s(k, k, *centre(n)), min(1.0, (t - t0 + 1) / 2), None
        if n in lettres:
            return _chute(t, S_LETTRES + 2 * lettres.index(n), S_CHUTE, *centre(n, .5, 1.0), e)
        if n in pommes:
            return _roule(t, tombe[n], centre(n, .5, 1.0), centre(n, .5, .5), S_POMMES[n] * e, 0.0, e)
        if n in pikmin:
            return _cueille(t, cueilli[n], S_SAUT, centre(n, .5, 1.0), 26 * e / 2, S_PIKMIN[n])
        if n == "feuille":                                    # elle descend en se balançant et se pose
            if t < S_FEUILLE:
                return None
            px, py = centre(n, .5, 1.0)
            if t < S_FEUILLE + S_VOL:
                u = (t - S_FEUILLE) / S_VOL
                return _t(26 * e / 2 * math.sin(3 * math.pi * u) * (1 - u), -60 * e / 2 * (1 - u)) \
                    @ _r(28 * math.cos(3 * math.pi * u) * (1 - u), px, py), min(1.0, (t - S_FEUILLE + 1) / 2), None
            v = (t - S_FEUILLE - S_VOL) / 5
            return _r(9 * math.exp(-3 * v) * math.sin(2 * math.pi * 1.2 * v) if v < 2 else 0, px, py), 1.0, None
        if n == "bulle":                                      # elle éclot de sa pointe, tournée vers le bandeau
            if t < S_BULLE:
                return None
            u = (t - S_BULLE) / 6
            px, py = centre(n, .03, .97)
            return _r(10 * (1 - _doux(u)), px, py) @ _s(*(_rebond(u),) * 2, px, py), min(1.0, (t - S_BULLE + 1) / 2), None
        if n in mot:                                          # une lettre par image, qui grandit puis se pose
            t0 = S_MOT + mot.index(n)
            if t < t0:
                return None
            u = (t - t0) / 4
            px, py = centre(n)
            return _s(*(1.7 - .7 * _rebond(u),) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
        return ident, 1.0, None

    def mouvement(n, t):
        if n.startswith("sous_"):                             # le liseré d'une pièce la suit
            m = n[len("sous_"):]
            p = pose(m, t)
            if p is None:
                return None
            # la matrice est écrite pour la pièce : elle vaut pour son liseré, posé sur la même toile
            return p
        if n.startswith("halo_"):
            return pose("haut_" + n.split("_")[1], t)
        return pose(n, t)

    return _monte(c, S_IMAGES, mouvement, etincelles), sons


# Le style de chaque lieu et les ticks où son logo entier reste à l'écran ; un lieu absent d'ici prend l'encre.
STYLES = {"shiganshina": ("erable", images_erable, E_TENUE), "garreg_mach": ("feutre", images_feutre, P_TENUE),
          "forest_of_hope": ("pousse", images_pousse, F_TENUE), "hyrule": ("carillon", images_carillon, C_TENUE),
          "firelink": ("braise", images_braise, B_TENUE), "arcadia": ("floraison", images_floraison, FL_TENUE),
          "terrace": ("soleil", images_soleil, S_TENUE)}


def ecrire(lieu, frames):
    nom = f"logo_{lieu}"
    dossier = PRIVE / "textures" / "font" / nom
    dossier.mkdir(parents=True, exist_ok=True)
    for old in dossier.glob("*.png"):
        old.unlink()
    # Les deux espaces negatifs : un caractere avance de sa largeur plus 1, et le rang du bas repart du debut.
    providers = [{"type": "space", "advances": {chr(RECUL_1): -1, chr(RECUL_RANG): -COLONNES * HAUTEUR}}]
    code = PREMIER
    for i, im in enumerate(frames):
        for r in range(RANGS):
            for c in range(COLONNES):
                t = im.crop((c * TUILE, r * TUILE, (c + 1) * TUILE, (r + 1) * TUILE))
                # Minecraft prend pour largeur d'un caractere sa derniere colonne non transparente : un point presque
                # invisible dans le coin haut droit donne a toutes les tuiles la meme largeur, et le logo reste
                # d'un seul tenant, au milieu de l'ecran.
                if t.getpixel((TUILE - 1, 0))[3] == 0:
                    t.putpixel((TUILE - 1, 0), (255, 255, 255, 1))
                nomf = f"f{i:02d}_{r}{c}.png"
                t.save(dossier / nomf, optimize=True)
                providers.append({"type": "bitmap", "file": f"crossfight:font/{nom}/{nomf}",
                                  "height": HAUTEUR, "ascent": MONTEE - r * HAUTEUR, "chars": [chr(code)]})
                code += 1
    police = PRIVE / "font" / f"{nom}.json"
    police.parent.mkdir(parents=True, exist_ok=True)
    police.write_text(json.dumps({"providers": providers}, indent=1, ensure_ascii=True) + "\n", encoding="utf-8")
    return dossier, police


def calendrier(lieu, style, n, sons, tenue):
    """Écrit la ligne de ce lieu dans logos.txt (les autres lieux gardent la leur)."""
    lignes = {}
    if CALENDRIER.exists():
        for line in CALENDRIER.read_text(encoding="utf-8").splitlines():
            if line.strip() and not line.startswith("#"):
                lignes[line.split()[0]] = line.strip()
    lignes[lieu] = " ".join(str(v) for v in [lieu, style, COLONNES, RANGS, n, tenue, FONDU] + list(sons))
    CALENDRIER.write_text("# Genere par tools/build_logo_lieu.py : lieu, style, colonnes et rangs de tuiles, images, ticks de tenue de la\n"
                          "# derniere, ticks de fondu, puis les images ou un son se joue (game/PlaceLogo.java)\n"
                          + "".join(v + "\n" for _, v in sorted(lignes.items())), encoding="utf-8")


def apercu(lieu, frames, dossier: Path, tenue):
    dossier.mkdir(parents=True, exist_ok=True)
    fond = (58, 60, 78, 255)
    w, h = frames[0].size
    cols = 9
    rangs = (len(frames) + cols - 1) // cols
    planche = Image.new("RGBA", (cols * w, rangs * h), fond)
    d = ImageDraw.Draw(planche)
    for i, im in enumerate(frames):
        planche.alpha_composite(im, ((i % cols) * w, (i // cols) * h))
        d.text(((i % cols) * w + 3, (i // cols) * h + 2), str(i), fill=(200, 200, 200))
    planche = planche.resize((planche.width // 3, planche.height // 3), Image.LANCZOS)
    planche.convert("RGB").save(dossier / f"logo_{lieu}_planche.png")
    # L'animation comme en jeu : la dernière image tenue, puis le fondu du titre (linéaire).
    suite = list(frames)
    for k in range(FONDU):
        im = frames[-1].copy()
        im.putalpha(im.getchannel("A").point(lambda v, q=1 - (k + 1) / FONDU: int(v * q)))
        suite.append(im)
    gif = []
    for im in suite:
        c = Image.new("RGBA", (w, h), fond)
        c.alpha_composite(im)
        gif.append(c.convert("P", palette=Image.ADAPTIVE))
    durees = [50] * len(gif)
    durees[len(frames) - 1] = tenue * 50
    gif[0].save(dossier / f"logo_{lieu}_animation.gif", save_all=True, append_images=gif[1:], duration=durees, loop=0)
    return dossier / f"logo_{lieu}_planche.png", dossier / f"logo_{lieu}_animation.gif"


def main() -> int:
    args = [a for i, a in enumerate(sys.argv[1:], 1) if not a.startswith("--") and sys.argv[i - 1] != "--apercu"]
    if len(args) != 1 or not re.fullmatch(r"[a-z0-9_]+", args[0]):
        print(__doc__.split("\n\n")[1])
        return 2
    lieu = args[0]
    source = SOURCES / lieu / "logo.png"
    if not source.exists():
        print(f"pas de {source.relative_to(ROOT)} (fichier privé, hors dépôt) : rien à faire")
        return 0
    style, rendu, tenue = STYLES.get(lieu, ("encre", images_encre, TENUE))
    frames, sons = rendu(source)
    if "--sans-ecrire" in sys.argv:
        for p in apercu(lieu, frames, Path(sys.argv[sys.argv.index("--apercu") + 1]), tenue):
            print("apercu :", p)
        return 0
    dossier, police = ecrire(lieu, frames)
    calendrier(lieu, style, len(frames), sons, tenue)
    print(f"{len(frames)} images -> {dossier.relative_to(ROOT)}, police {police.relative_to(ROOT)}, calendrier {CALENDRIER.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        for p in apercu(lieu, frames, Path(sys.argv[sys.argv.index("--apercu") + 1]), tenue):
            print("apercu :", p)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
