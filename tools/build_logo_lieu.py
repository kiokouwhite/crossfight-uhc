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

Chaque lieu a son style (STYLES) : l'encre pour Chromapolis (décrite ci-dessus), la flèche pour Shiganshina, le
feutre pour Garreg Mach (le logo se monte pièce par pièce : il lui faut aussi prive/logos/<lieu>/couches/, voir la
section « style feutre »). Un style choisit ses images, ses sons (le plugin connaît leur ordre) et sa tenue.
"""
import json
import math
import random
import re
import sys
from pathlib import Path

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


# ---------------------------------------------------------------------------------------------------- style « fleche »
# Shiganshina : une flèche traverse l'écran de gauche à droite et le logo apparaît dans son sillage, derrière un fil de
# lumière penché ; des feuilles d'érable (un dessin fait ici) s'envolent du sillage et retombent en s'effaçant ; puis
# un reflet passe sur le logo entier.
F_VOL = 16                       # images que met la flèche à traverser
F_REFLET = (20, 30)              # le reflet passe entre ces images
F_IMAGES = 34                    # la dernière image est le logo seul
F_SONS = [0, F_VOL - 1, F_REFLET[0]]     # le tir, l'arrivée, le reflet
FEUILLES = [(226, 92, 28), (244, 142, 40), (200, 58, 30), (250, 178, 70)]


def feuille(taille, angle, couleur):
    """Une feuille d'érable stylisée (dessin original) : cinq lobes pointus et une tige, tournée de cet angle."""
    s = 4
    n = int(taille * 3 * s)
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = n / 2
    pts = []
    lobes = [(-90, 1.0), (-38, .78), (38, .78), (-140, .6), (140, .6)]
    ordre = sorted(lobes, key=lambda l: l[0])
    for i, (a, r) in enumerate(ordre):
        pts.append((c + taille * s * r * math.cos(math.radians(a)), c + taille * s * r * math.sin(math.radians(a))))
        b = (a + ordre[(i + 1) % len(ordre)][0] + (360 if i == len(ordre) - 1 else 0)) / 2
        pts.append((c + taille * s * .32 * math.cos(math.radians(b)), c + taille * s * .32 * math.sin(math.radians(b))))
    d.polygon(pts, fill=couleur + (255,))
    d.line([(c, c), (c, c + taille * s * .75)], fill=tuple(int(v * .7) for v in couleur) + (255,), width=max(1, int(s * taille * .09)))
    return im.rotate(angle, resample=Image.BICUBIC).resize((n // s, n // s), Image.LANCZOS)


def images_fleche(source: Path):
    logo = Image.open(source).convert("RGBA")
    e = min(LARGEUR / logo.width, HAUT_LOGO / logo.height)
    w, h = max(1, round(logo.width * e)) * SUR, max(1, round(logo.height * e)) * SUR
    L = np.asarray(logo.resize((w, h), Image.LANCZOS)).astype(np.float64) / 255
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float64)
    pente = 0.45                                   # le fil de lumière est penché comme un « / »
    biais = xx + pente * (yy - h / 2)
    y_fleche = 0.80 * h                            # la hauteur où vole la flèche (celle de la flèche du logo)
    g = random.Random(11)
    feuilles = [dict(t=g.randint(1, F_VOL - 1), y=g.uniform(.05, .95) * h, dx=g.uniform(-3, 5), dy=g.uniform(3, 7),
                     taille=g.uniform(13, 21), a=g.uniform(0, 360), da=g.uniform(-28, 28), couleur=FEUILLES[i % 4],
                     vie=g.randint(12, 16)) for i in range(26)]
    out = []
    for t in range(F_IMAGES):
        k = min(1.0, t / (F_VOL - 1))
        k = 1 - (1 - k) ** 1.5                     # elle part vite et ralentit
        front = -0.25 * w + k * 1.6 * w
        d = front - biais
        vis = np.clip(d / 34 + .5, 0, 1)
        vis = vis * vis * (3 - 2 * vis)
        a = L[..., 3] * vis
        rgb = L[..., :3].copy()
        ajout = np.zeros((h, w, 3))
        aa = np.zeros((h, w))
        if t < F_VOL + 2:
            force = 1.0 if t < F_VOL else (F_VOL + 2 - t) / 3
            fil = np.exp(-(d / 7) ** 2) * force                                   # le fil de lumière du sillage
            ajout += fil[..., None] * np.array([1.0, .93, .72])
            aa = np.maximum(aa, fil * .9)
            xt = front - pente * (y_fleche - h / 2)                                # la pointe de la flèche
            trait = np.exp(-((yy - y_fleche) / 3.2) ** 2) * np.clip((xt - xx) / (.55 * w), 0, 1) ** .0 \
                * np.where(xx <= xt, np.exp(-(xt - xx) / (.30 * w)), 0) * force
            halo = np.exp(-(((xx - xt) / 13) ** 2 + ((yy - y_fleche) / 9) ** 2)) * force
            ajout += trait[..., None] * np.array([1.0, .80, .45]) + halo[..., None] * np.array([1.0, .97, .85])
            aa = np.maximum(aa, np.maximum(trait * .85, halo))
        r0, r1 = F_REFLET
        if r0 <= t <= r1:                                                          # le reflet sur le logo entier
            pos = -0.2 * w + (t - r0) / (r1 - r0) * 1.5 * w
            bande = np.exp(-((biais - pos) / 26) ** 2) * .6 * L[..., 3]
            ajout += bande[..., None]
        rgb = np.clip(rgb * (1 - np.clip(ajout.max(axis=2), 0, 1)[..., None] * .0) + ajout, 0, 1)
        a = np.maximum(a, aa)
        grand = Image.fromarray((np.dstack([rgb, a]) * 255).clip(0, 255).astype(np.uint8), "RGBA")
        for f in feuilles:
            age = t - f["t"]
            if age < 0 or age >= f["vie"]:
                continue
            kf = min(1.0, f["t"] / (F_VOL - 1))
            x0 = -0.25 * w + (1 - (1 - kf) ** 1.5) * 1.6 * w - pente * (f["y"] - h / 2) - 8
            im = feuille(f["taille"], f["a"] + f["da"] * age, f["couleur"])
            op = 1 - (age / f["vie"]) ** 2
            im.putalpha(im.getchannel("A").point(lambda v, q=op: int(v * q)))
            x = x0 + f["dx"] * age + 6 * math.sin(age * .7 + f["a"])
            y = f["y"] + f["dy"] * age - 10 * math.exp(-age * .5)
            grand.alpha_composite(im, (int(x - im.width / 2), int(y - im.height / 2))) if -im.width < x - im.width / 2 < w and -im.height < y - im.height / 2 < h else None
        petit = grand.resize((w // SUR, h // SUR), Image.LANCZOS)
        im = Image.new("RGBA", (LARGEUR, HAUT_LOGO + MARGE), (0, 0, 0, 0))
        im.paste(petit, ((LARGEUR - petit.width) // 2, (HAUT_LOGO - petit.height) // 2))
        out.append(im)
    return out, F_SONS


# ---------------------------------------------------------------------------------------------------- style « feutre »
# Garreg Mach : le logo est un tableau de feutre, monté pièce par pièce. La plaque du titre surgit, le château monte
# derrière elle, les lettres tombent une à une et s'écrasent un peu en se posant, le parchemin se déroule, les
# breloques (anneau et boussole) tombent au bout de leurs ficelles et se balancent, la bulle éclot et son mot s'écrit
# lettre par lettre sous des étincelles, les confettis jaillissent, et l'oiseau arrive en battant des ailes avant de
# se poser au bout de sa ficelle.
# Ce style anime les pièces du logo : il lui faut, à côté de logo.png, un dossier couches/ (hors dépôt comme le logo)
# avec un PNG par pièce, rogné, et couches.json = {"largeur", "hauteur", "calques": {nom: [x, y, largeur, hauteur]}},
# les calques rangés de bas en haut, dessinés deux fois plus grands que le logo en jeu. Les noms attendus :
# confettis_g_1..4, confettis_d_1..4, chateau, socle, parchemin, breloques, oiseau_ficelle, oiseau_aile_g,
# oiseau_corps, oiseau_aile_d, plaque, lettre_0..9 (dans l'ordre de lecture), bulle, mot_1..7. Un calque d'un autre
# nom est posé tel quel dès la première image.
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


def etincelle(taille, angle):
    """Une étincelle à quatre branches (dessin original) : un cœur blanc, des pointes dorées, une lueur."""
    s = 4
    n = int(taille * 3.2) * s
    c = n / 2
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for rayon, fin, couleur in ((taille * 1.45, .16, (255, 226, 130, 255)), (taille * .95, .2, (255, 250, 228, 255))):
        pts = []
        for i in range(8):
            r = rayon * s if i % 2 == 0 else rayon * s * fin
            ang = math.radians(angle + i * 45)
            pts.append((c + r * math.cos(ang), c + r * math.sin(ang)))
        d.polygon(pts, fill=couleur)
    lueur = im.filter(ImageFilter.GaussianBlur(taille * s * .28))
    lueur.putalpha(lueur.getchannel("A").point(lambda v: int(v * .55)))
    lueur.alpha_composite(im)
    return lueur.resize((n // s, n // s), Image.LANCZOS)


def images_feutre(source: Path):
    dossier = source.parent / "couches"
    plan = json.loads((dossier / "couches.json").read_text(encoding="utf-8"))
    larg, haut = plan["largeur"], plan["hauteur"]
    e = larg / LARGEUR                               # les calques sont dessinés e fois plus grands que le logo en jeu (2)
    tw, th = larg, int(round((HAUT_LOGO + MARGE) * e))
    oy = (th - haut + 1) // 2                        # le logo est centré en hauteur sur la toile
    place = {n: (x, y + oy, w, h) for n, (x, y, w, h) in plan["calques"].items()}
    pieces = {n: Image.open(dossier / f"{n}.png").convert("RGBA") for n in place}
    entier = Image.new("RGBA", (tw, th), (0, 0, 0, 0))
    entier.alpha_composite(Image.open(source).convert("RGBA").resize((larg, haut), Image.LANCZOS), (0, oy))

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
            k = int(n.split("_")[1])
            t0 = P_LETTRES + 2 * k
            if t < t0:
                return None
            px, py = centre(n, .5, 1.0)                       # elle s'écrase sur son pied
            if t < t0 + P_CHUTE:
                u = (t - t0) / P_CHUTE
                return _t(0, -70 * e / 2 * (1 - u * u)) @ _s(*(1.18 - .18 * u,) * 2, px, py), min(1.0, (t - t0 + 1) / 2), None
            v = (t - t0 - P_CHUTE) / 5
            onde = math.exp(-4 * v) * math.cos(2 * math.pi * 1.1 * v) if v < 1.6 else 0
            return _s(1 + .11 * onde, 1 - .17 * onde, px, py), 1.0, None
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

    out = []
    for t in range(P_IMAGES):
        if t == P_IMAGES - 1:
            toile = entier
        else:
            toile = Image.new("RGBA", (tw, th), (0, 0, 0, 0))
            for n in place:
                mvt = mouvement(n, t)
                if mvt is None:
                    continue
                m, opacite, masque = mvt
                _pose(toile, pieces[n], m @ _t(place[n][0], place[n][1]), opacite, masque)
            for et in etincelles:
                age = t - et["t"]
                if 0 <= age < et["vie"]:
                    k = math.sin(math.pi * (age + .5) / et["vie"])
                    im = etincelle(max(2.0, et["taille"] * k), et["a"] + 9 * age)
                    xx, yy = int(et["x"] - im.width / 2), int(et["y"] - im.height / 2)
                    if xx >= 0 and yy >= 0:
                        toile.alpha_composite(im, (xx, yy))
        out.append(toile.resize((LARGEUR, HAUT_LOGO + MARGE), Image.LANCZOS))
    return out, P_SONS


# Le style de chaque lieu et les ticks où son logo entier reste à l'écran ; un lieu absent d'ici prend l'encre.
STYLES = {"shiganshina": ("fleche", images_fleche, TENUE), "garreg_mach": ("feutre", images_feutre, P_TENUE)}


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
