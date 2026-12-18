#!/usr/bin/env python3
"""Les têtes du custom HUD 2 faites d'après un exemple de kiokou : son dessin détouré du personnage, posé sur le HUD 2.

Dans le creux de l'anneau de vie, le dessin est coupé au rond du creux, sur du noir. Autour de la tête, un cadre (de
l'intérieur de l'anneau jusqu'à la case choisie de la hotbar) laisse le même dessin sortir du creux, coupé seulement par
son détourage : les mèches, une main levée… Cette partie passe par-dessus tout le reste du HUD (« tete_haut.<perso> »
dans tools/build_hud.py, posée en dernier par HudCompose).

Importer un exemple (son SVG fait sur hud2_tetes.svg, exporté d'Affinity) :

    python3 -I tools/tetes_hud2.py <exemple.svg> <personnage>

Le SVG doit contenir le dessin (la plus grande image) et, sur le même placement, l'image recadrée qui sort du creux :
son rectangle donne le cadre. L'outil écrit prive/hud2/tetes/<personnage>.png (le dessin, tel quel) et
prive/hud2/tetes/<personnage>.json (son placement en pixels d'interface : échelle, coin haut gauche ; le cadre).
Tout cela est privé (ses dessins), jamais versionné ; build_hud.py le lit s'il est là.
"""
import base64
import io
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
DOSSIER = ROOT / "prive" / "hud2" / "tetes"
LARGEUR_HUD = 300                       # la maquette 434 : 300 x 112 pixels d'interface
SVG = "{http://www.w3.org/2000/svg}"
XLINK = "{http://www.w3.org/1999/xlink}href"


def _matrice(t):
    """Le transform SVG d'un élément en matrice 3 x 3 (matrix, translate, scale)."""
    m = np.eye(3)
    for nom, args in re.findall(r"(\w+)\s*\(([^)]*)\)", t or ""):
        v = [float(x) for x in re.split(r"[\s,]+", args.strip()) if x]
        if nom == "matrix":
            a, b, c, d, e, f = v
            k = np.array([[a, c, e], [b, d, f], [0, 0, 1]])
        elif nom == "translate":
            k = np.array([[1, 0, v[0]], [0, 1, v[1] if len(v) > 1 else 0], [0, 0, 1]])
        elif nom == "scale":
            k = np.array([[v[0], 0, 0], [0, v[1] if len(v) > 1 else v[0], 0], [0, 0, 1]])
        else:
            raise ValueError(f"transform non pris en charge : {nom}")
        m = m @ k
    return m


def _longueur(s):
    return float(re.sub(r"px$", "", s or "0"))


def importer(svg, perso):
    racine = ET.parse(svg).getroot()
    vb = [float(x) for x in racine.get("viewBox").split()]
    doc_vers_hud = LARGEUR_HUD / vb[2]
    images = {}
    for im in racine.iter(SVG + "image"):
        href = im.get(XLINK) or im.get("href") or ""
        m = re.match(r"data:image/\w+;base64,(.*)", href, re.S)
        if m and im.get("id"):
            images[im.get("id")] = Image.open(io.BytesIO(base64.b64decode(re.sub(r"\s", "", m.group(1))))).convert("RGBA")

    poses = []                                                  # (image, matrice image -> document)

    def parcourir(el, m):
        m = m @ _matrice(el.get("transform"))
        if el.tag == SVG + "use":
            cle = (el.get(XLINK) or el.get("href") or "").lstrip("#")
            if cle in images:
                im = images[cle]
                w, h = _longueur(el.get("width")) or im.width, _longueur(el.get("height")) or im.height
                k = np.array([[w / im.width, 0, _longueur(el.get("x"))], [0, h / im.height, _longueur(el.get("y"))], [0, 0, 1]])
                poses.append((cle, m @ k))
        if el.tag == SVG + "defs":
            return
        for enfant in el:
            parcourir(enfant, m)

    parcourir(racine, np.eye(3))
    assert poses, "aucune image placée dans le SVG"
    dessin_cle, dessin_m = max(poses, key=lambda p: images[p[0]].width * images[p[0]].height)
    assert abs(dessin_m[0, 1]) < 1e-6 and abs(dessin_m[1, 0]) < 1e-6, "le dessin est tourné : non pris en charge"
    dessin = images[dessin_cle]
    infos = {"echelle": dessin_m[0, 0] * doc_vers_hud, "x": dessin_m[0, 2] * doc_vers_hud, "y": dessin_m[1, 2] * doc_vers_hud,
             "source": Path(svg).name}
    autres = [(c, m) for c, m in poses if c != dessin_cle]
    if autres:
        cle, m = autres[0]
        im = images[cle]
        coins = m @ np.array([[0, im.width], [0, im.height], [1, 1]], float)
        x0, x1 = sorted(coins[0] * doc_vers_hud)
        y0, y1 = sorted(coins[1] * doc_vers_hud)
        infos["cadre"] = [x0, y0, x1, y1]
    DOSSIER.mkdir(parents=True, exist_ok=True)
    dessin.save(DOSSIER / f"{perso}.png", optimize=True)
    (DOSSIER / f"{perso}.json").write_text(json.dumps(infos, indent=2) + "\n", encoding="utf-8")
    print(f"{perso} : dessin {dessin.width} x {dessin.height}, échelle {infos['echelle']:.6f} px d'interface par pixel, "
          f"coin ({infos['x']:.2f}, {infos['y']:.2f}), cadre {[round(v, 2) for v in infos.get('cadre', [])]}")
    return infos


def disponible(perso):
    return (DOSSIER / f"{perso}.png").is_file() and (DOSSIER / f"{perso}.json").is_file()


def infos(perso):
    return json.loads((DOSSIER / f"{perso}.json").read_text(encoding="utf-8"))


def dessin(perso, largeur, hauteur, r):
    """Le dessin posé sur une feuille de largeur x hauteur pixels d'image (r par pixel d'interface, le coin haut gauche
    de la maquette en (0, 0)) : RGBA de 0 à 1, couleurs non prémultipliées."""
    d = infos(perso)
    im = Image.open(DOSSIER / f"{perso}.png").convert("RGBA").convert("RGBa")
    k = d["echelle"] * r
    # d'abord réduit au plus près (filtre de Lanczos, l'alpha prémultiplié), puis posé à sa place exacte au demi-pixel près
    w, h = max(1, round(im.width * k)), max(1, round(im.height * k))
    petit = im.resize((w, h), Image.LANCZOS)
    sx, sy = im.width * k / w, im.height * k / h
    tx, ty = d["x"] * r, d["y"] * r
    pose = petit.transform((largeur, hauteur), Image.AFFINE, (1 / sx, 0, -tx / sx, 0, 1 / sy, -ty / sy), Image.BICUBIC)
    a = np.asarray(pose.convert("RGBA")).astype(np.float64) / 255
    return a


def cadre(perso, largeur, hauteur, r):
    """La part de chaque pixel de la feuille qui tombe dans le cadre (de 0 à 1), ou None sans cadre."""
    d = infos(perso)
    if "cadre" not in d:
        return None
    x0, y0, x1, y1 = (v * r for v in d["cadre"])
    cx = np.clip(np.minimum(np.arange(largeur) + 1, x1) - np.maximum(np.arange(largeur), x0), 0, 1)
    cy = np.clip(np.minimum(np.arange(hauteur) + 1, y1) - np.maximum(np.arange(hauteur), y0), 0, 1)
    return cy[:, None] * cx[None, :]


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(1)
    importer(sys.argv[1], sys.argv[2])
