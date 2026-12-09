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

Chaque lieu a son style (STYLES) : l'encre pour Chromapolis (décrite ci-dessus), la flèche pour Shiganshina.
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


# Le style de chaque lieu ; un lieu absent d'ici prend l'encre.
STYLES = {"shiganshina": ("fleche", images_fleche)}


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


def calendrier(lieu, style, n, sons):
    """Écrit la ligne de ce lieu dans logos.txt (les autres lieux gardent la leur)."""
    lignes = {}
    if CALENDRIER.exists():
        for line in CALENDRIER.read_text(encoding="utf-8").splitlines():
            if line.strip() and not line.startswith("#"):
                lignes[line.split()[0]] = line.strip()
    lignes[lieu] = " ".join(str(v) for v in [lieu, style, COLONNES, RANGS, n, TENUE, FONDU] + list(sons))
    CALENDRIER.write_text("# Genere par tools/build_logo_lieu.py : lieu, style, colonnes et rangs de tuiles, images, ticks de tenue de la\n"
                          "# derniere, ticks de fondu, puis les images ou un son se joue (game/PlaceLogo.java)\n"
                          + "".join(v + "\n" for _, v in sorted(lignes.items())), encoding="utf-8")


def apercu(lieu, frames, dossier: Path):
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
    durees[len(frames) - 1] = TENUE * 50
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
    style, rendu = STYLES.get(lieu, ("encre", images_encre))
    frames, sons = rendu(source)
    if "--sans-ecrire" in sys.argv:
        for p in apercu(lieu, frames, Path(sys.argv[sys.argv.index("--apercu") + 1])):
            print("apercu :", p)
        return 0
    dossier, police = ecrire(lieu, frames)
    calendrier(lieu, style, len(frames), sons)
    print(f"{len(frames)} images -> {dossier.relative_to(ROOT)}, police {police.relative_to(ROOT)}, calendrier {CALENDRIER.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        for p in apercu(lieu, frames, Path(sys.argv[sys.argv.index("--apercu") + 1])):
            print("apercu :", p)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
