#!/usr/bin/env python3
"""Les têtes du custom HUD 2 faites d'après un exemple de kiokou : son dessin du personnage, posé sur le SVG du HUD 2
(prive/hud2/hud2_tetes.svg) dans Affinity, comme elle veut le voir en jeu.

Importer un exemple :

    python3 -I tools/tetes_hud2.py <exemple.svg> <personnage>

L'outil cache les calques du modèle (« Fond… », « HUD 2… », « Repère… », « Tête actuelle… ») et rend tout le reste
avec Chromium (Playwright) à la résolution du jeu (4 pixels d'image par pixel d'interface) : le dessin tel qu'elle l'a
posé, coupé, tourné ou masqué, quelle que soit la façon dont elle l'a fait. Les dessins des autres têtes déjà importées
(un fichier qui en empile plusieurs, ou copié depuis celui d'un autre personnage) sont mis de côté : leurs images sont
reconnues à leur empreinte.

Il écrit prive/hud2/tetes/<personnage>.png (ce rendu, de la taille de la maquette) et <personnage>.json (la source, les
empreintes de ses images). Tout cela est privé (ses dessins), jamais versionné ; tools/build_hud.py le lit s'il est là :
dans le creux, la tête (« tete.<perso> ») ; hors du creux, ce qui en sort (« tete_haut.<perso> »), posé par-dessus tout
le reste du HUD par HudCompose.
"""
import base64
import hashlib
import io
import json
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
DOSSIER = ROOT / "prive" / "hud2" / "tetes"
LARGEUR_HUD, HAUTEUR_HUD = 300, 112          # la maquette 434, en pixels d'interface
R = 4                                        # pixels d'image par pixel d'interface (celui de tools/build_hud.py)
SVG_NS = "http://www.w3.org/2000/svg"
SERIF = "{http://www.serif.com/}id"
XLINK = "{http://www.w3.org/1999/xlink}href"
MODELE = re.compile(r"^(Fond|HUD 2|Repère|Tête actuelle)")

RENDU_JS = r"""
const { chromium } = require('playwright');
(async () => {
  const [svg, png, w, h] = process.argv.slice(1);
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: +w, height: +h }, deviceScaleFactor: 1 });
  await p.goto('file://' + svg);
  await p.screenshot({ path: png, omitBackground: true });
  await b.close();
})();
"""


def _empreinte(href):
    m = re.match(r"data:image/\w+;base64,(.*)", href or "", re.S)
    return hashlib.sha1(base64.b64decode(re.sub(r"\s", "", m.group(1)))).hexdigest() if m else None


def _deja_pris(perso):
    """Les empreintes des images des autres têtes déjà importées."""
    out = {}
    for f in DOSSIER.glob("*.json"):
        if f.stem != perso:
            for e in json.loads(f.read_text(encoding="utf-8")).get("images", []):
                out[e] = f.stem
    return out


def importer(svg, perso):
    for prefixe, uri in (("", SVG_NS), ("xlink", "http://www.w3.org/1999/xlink"), ("serif", "http://www.serif.com/")):
        ET.register_namespace(prefixe, uri)
    arbre = ET.parse(svg)
    racine = arbre.getroot()
    vb = [float(x) for x in racine.get("viewBox").split()]
    largeur, hauteur = LARGEUR_HUD * R, HAUTEUR_HUD * R
    assert abs(vb[2] / vb[3] - largeur / hauteur) < 1e-3, f"le document n'a pas les proportions du HUD 2 : {vb}"
    racine.set("width", str(largeur))
    racine.set("height", str(hauteur))

    caches = []
    for el in racine.iter():      # à n'importe quelle profondeur : un export rogné range les calques dans un groupe
        nom = el.get(SERIF) or ""
        if MODELE.match(nom):
            el.set("style", "display:none")
            caches.append(nom)
    pris = _deja_pris(perso)
    images, ecartees = {}, []
    for im in racine.iter(f"{{{SVG_NS}}}image"):
        e = _empreinte(im.get(XLINK) or im.get("href"))
        if e and im.get("id"):
            images[im.get("id")] = e
    gardees = set()
    for el in racine.iter():
        if el.tag in (f"{{{SVG_NS}}}use", f"{{{SVG_NS}}}image"):
            cle = (el.get(XLINK) or el.get("href") or "").lstrip("#") if el.tag.endswith("use") else el.get("id")
            e = images.get(cle) if el.tag.endswith("use") else _empreinte(el.get(XLINK) or el.get("href"))
            if e in pris:
                el.set("style", "display:none")
                if f"{cle} (le dessin de {pris[e]})" not in ecartees:
                    ecartees.append(f"{cle} (le dessin de {pris[e]})")
            elif e and el.tag.endswith("use"):
                gardees.add(e)

    with tempfile.TemporaryDirectory() as tmp:
        propre, png = Path(tmp) / "tete.svg", Path(tmp) / "tete.png"
        arbre.write(propre, encoding="utf-8", xml_declaration=True)
        subprocess.run(["node", "-e", RENDU_JS, str(propre), str(png), str(largeur), str(hauteur)], check=True)
        rendu = Image.open(png).convert("RGBA")
        rendu.load()
    assert rendu.size == (largeur, hauteur), rendu.size
    a = np.asarray(rendu)
    ys, xs = np.nonzero(a[..., 3])
    assert len(xs), "rien à rendre : la tête est vide"
    DOSSIER.mkdir(parents=True, exist_ok=True)
    rendu.save(DOSSIER / f"{perso}.png", optimize=True)
    infos = {"source": Path(svg).name, "images": sorted(gardees), "calques_caches": caches, "ecartees": ecartees,
             "boite_hud": [round(float(v) / R, 2) for v in (xs.min(), ys.min(), xs.max() + 1, ys.max() + 1)]}
    (DOSSIER / f"{perso}.json").write_text(json.dumps(infos, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{perso} : calques du modèle cachés {caches} ; mis de côté {ecartees or 'rien'} ; "
          f"la tête va de {infos['boite_hud'][:2]} à {infos['boite_hud'][2:]} (pixels d'interface)")
    return infos


def disponible(perso):
    return (DOSSIER / f"{perso}.png").is_file()


def rendu(perso, largeur, hauteur):
    """Le rendu de son exemple sur une feuille de largeur x hauteur pixels (le coin haut gauche de la maquette en (0, 0)) :
    RGBA de 0 à 1, couleurs non prémultipliées."""
    im = Image.open(DOSSIER / f"{perso}.png").convert("RGBA")
    if im.size != (largeur, hauteur):
        im = im.convert("RGBa").resize((largeur, hauteur), Image.LANCZOS).convert("RGBA")
    return np.asarray(im).astype(np.float64) / 255


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(1)
    importer(sys.argv[1], sys.argv[2])
