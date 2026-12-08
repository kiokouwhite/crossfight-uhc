#!/usr/bin/env python3
"""Le logo d'un lieu, qui apparaît à l'écran sous des tirs d'encre quand un joueur entre dans ce lieu : quatorze taches
frappent l'une après l'autre (chacune arrive en encre pure, s'étale en débordant, puis laisse voir le morceau de logo
dessous), les derniers trous se comblent, le logo entier reste affiché, puis s'efface en fondu.

Usage : python3 tools/build_logo_lieu.py <lieu> [--apercu dossier]      (exemple : chromapolis)
Puis :  python3 tools/build_pack.py   (le plugin apprend que le pack a ce logo : "font.logo_<lieu>")

Lit     prive/logos/<lieu>/logo.png   le logo, fond transparent (hors dépôt). Étape manuelle optionnelle, s'il vient
                                      d'un SVG : node tools/rendu_logo_svg.js logo.svg police.ttf logo.png largeur hauteur
Écrit   resourcepack-prive/assets/crossfight/textures/font/logo_<lieu>/fNN.png   une image par tick
        resourcepack-prive/assets/crossfight/font/logo_<lieu>.json               la police crossfight:logo_<lieu>
                                                                                 (un caractère par image, dès U+E000)
        src/main/resources/logos.txt   le calendrier de chaque logo, que le plugin lit (game/PlaceLogo.java) : des
                                       nombres, aucune image. Le plugin n'a donc aucune constante à garder égale.
Un logo peut reprendre des éléments du logo d'un jeu : TOUT reste dans resourcepack-prive/ (pack complet), rien dans
resourcepack/. Les taches, elles, sont un dessin fait ici (un corps, des lobes ronds, des gouttes).

Le déroulé (une image par tick, 20 par seconde) : le tir i frappe à l'image 2 + 2 i ; cinq images après le dernier,
le logo est entier : c'est la dernière image de la police (IMAGES - 1). Le plugin la TIENT par les durées du titre
(TENUE ticks, 3 s) au lieu de soixante caractères identiques, et le FONDU est celui du titre (10 ticks, linéaire comme
dans la maquette) : pas d'images de fondu, le client l'interpole lui-même et un serveur à la peine ne le saccade pas.

La taille à l'écran. Un titre est dessiné 4 fois plus grand que le texte, et sa ligne de base passe 12 pixels
d'interface au-dessus du milieu de l'écran (le viseur fait 15 pixels, 8 de chaque côté du milieu). Le jeu refuse une
montée plus grande que la hauteur : pour remonter le logo, l'image a donc MARGE lignes vides sous lui. Le logo tient
dans 256 x 177 pixels, l'image en fait 256 x 192, pour HAUTEUR = MONTEE = 28 : un pixel de l'image vaut
28 / 192 x 4 = 0,58 pixel d'interface. Le logo fait donc 149 x 103 pixels d'interface ; son bas est à
12 + 15 x 0,58 = 21 pixels au-dessus du milieu (13 au-dessus du viseur), son haut à (3 + 28) x 4 = 124. La demi-hauteur
de l'écran est de 135 pixels d'interface en 1080p à l'échelle automatique (4), 128 en 1366 x 768 (3), 270 à
l'échelle 2 : il tient entier ; seul un écran de 720 lignes à l'échelle 3 (demi-hauteur 120) en perd 4 pixels en haut.
En 1080p, il occupe environ 31 % de la largeur à l'échelle 4, 16 % à l'échelle 2.

--apercu : une planche de toutes les images et une animation GIF (tenue et fondu compris), dans ce dossier.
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

LARGEUR, HAUT_LOGO = 256, 177    # la place du logo dans l'image (256 : le plus large qu'un caractère accepte)
MARGE = 15                       # lignes vides sous le logo : elles le remontent au-dessus du viseur
HAUTEUR = 28                     # la hauteur du caractère dans la police (le titre est dessiné 4 fois plus grand)
MONTEE = 28                      # au-dessus de la ligne de base (le jeu la refuse plus grande que la hauteur)
SUR = 2                          # rendu deux fois plus grand (la taille de la maquette), puis réduit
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


def images(source: Path):
    """Les IMAGES images de l'animation, à la taille du caractère (LARGEUR x (HAUT_LOGO + MARGE)), le logo centré."""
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
        im.paste(petit, ((LARGEUR - petit.width) // 2, HAUT_LOGO - petit.height))
        out.append(im)
    return out


def ecrire(lieu, frames):
    nom = f"logo_{lieu}"
    dossier = PRIVE / "textures" / "font" / nom
    dossier.mkdir(parents=True, exist_ok=True)
    for old in dossier.glob("*.png"):
        old.unlink()
    providers = []
    for i, im in enumerate(frames):
        # Minecraft prend pour largeur d'un caractère sa dernière colonne non transparente, et centre le titre sur
        # cette largeur : un point presque invisible dans le coin haut droit donne à toutes les images la même
        # largeur, et l'animation reste au milieu de l'écran (comme tools/build_embleme_anim.py).
        im = im.copy()
        if im.getpixel((LARGEUR - 1, 0))[3] == 0:
            im.putpixel((LARGEUR - 1, 0), (255, 255, 255, 1))
        im.save(dossier / f"f{i:02d}.png", optimize=True)
        providers.append({"type": "bitmap", "file": f"crossfight:font/{nom}/f{i:02d}.png",
                          "height": HAUTEUR, "ascent": MONTEE, "chars": [chr(PREMIER + i)]})
    police = PRIVE / "font" / f"{nom}.json"
    police.parent.mkdir(parents=True, exist_ok=True)
    police.write_text(json.dumps({"providers": providers}, indent=1, ensure_ascii=True) + "\n", encoding="utf-8")
    return dossier, police


def calendrier(lieu):
    """Écrit la ligne de ce lieu dans logos.txt (les autres lieux gardent la leur)."""
    lignes = {}
    if CALENDRIER.exists():
        for line in CALENDRIER.read_text(encoding="utf-8").splitlines():
            if line.strip() and not line.startswith("#"):
                lignes[line.split()[0]] = line.strip()
    lignes[lieu] = " ".join(str(v) for v in [lieu, IMAGES, TENUE, FONDU] + TIRS)
    CALENDRIER.write_text("# Genere par tools/build_logo_lieu.py : lieu, images de la police, ticks de tenue de la derniere, ticks de fondu,\n"
                          "# puis l'image ou frappe chaque tir d'encre (game/PlaceLogo.java)\n"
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
    frames = images(source)
    dossier, police = ecrire(lieu, frames)
    calendrier(lieu)
    print(f"{len(frames)} images -> {dossier.relative_to(ROOT)}, police {police.relative_to(ROOT)}, calendrier {CALENDRIER.relative_to(ROOT)}")
    if "--apercu" in sys.argv:
        for p in apercu(lieu, frames, Path(sys.argv[sys.argv.index("--apercu") + 1])):
            print("apercu :", p)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
