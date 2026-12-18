#!/usr/bin/env python3
"""Dessine ce que le client afficherait pour une barre d'action écrite par le plugin : un contrôle des custom HUD
(tools/build_hud.py) sans lancer le jeu.

Usage :  python3 tools/hud_apercu.py <fichier de lignes> <dossier de sortie> [--fond]

Chaque ligne du fichier : un nom, puis des couples « police » « texte en points de code hexa séparés par des virgules »,
le tout séparé par des tabulations (c'est ce qu'écrit hud/HudCompose.java lancé à la main, voir son main, et le bot de
tools/testbot/custom_hud.js avec ce que le serveur envoie ; « +gras » après une police : un morceau en gras). L'outil
applique les règles du client de Minecraft 26.3 (net.minecraft.client.gui.Hud et BitmapProvider) :
  - le texte est centré : il commence à -(largeur totale) / 2 du milieu de l'écran, la largeur étant la somme des avances ;
  - l'avance d'un caractère d'image est sa dernière colonne non vide + 1, mise à l'échelle (hauteur / hauteur de la
    cellule), + 1 ; celle d'une espace est donnée par la police ;
  - le haut d'un caractère d'image est à 65 + ascent pixels d'interface au-dessus du bas de l'écran.
Il écrit une image par ligne, 4 pixels par pixel d'interface, le bas de l'écran en bas de l'image.
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RACINES = [ROOT / "resourcepack-prive", ROOT / "resourcepack"]
r = 4
POLICES = {}


def police(nom):
    """Les caractères d'une police : code -> ("espace", avance) ou ("image", avance, pixels, échelle, ascent)."""
    if nom in POLICES:
        return POLICES[nom]
    ns, chemin = nom.split(":", 1)
    out = POLICES[nom] = {}
    f = next((b / "assets" / ns / "font" / f"{chemin}.json" for b in RACINES if (b / "assets" / ns / "font" / f"{chemin}.json").is_file()), None)
    if f is None:
        return out
    for prov in json.loads(f.read_text(encoding="utf-8"))["providers"]:
        if prov["type"] == "space":
            for c, a in prov["advances"].items():
                out.setdefault(ord(c), ("espace", a))
        elif prov["type"] == "reference":
            for code, g in police(prov["id"]).items():
                out.setdefault(code, g)
        elif prov["type"] == "bitmap":
            pns, pch = prov["file"].split(":", 1)
            g = next((b / "assets" / pns / "textures" / pch for b in RACINES if (b / "assets" / pns / "textures" / pch).is_file()), None)
            if g is None:
                continue
            im = np.asarray(Image.open(g).convert("RGBA"))
            lignes = prov["chars"]
            ch, cw = im.shape[0] // len(lignes), im.shape[1] // len(lignes[0])
            assert cw <= 256 and ch <= 256, (g, cw, ch)
            assert prov["ascent"] <= prov["height"], g
            echelle = np.float32(prov["height"]) / np.float32(ch)
            for j, ligne in enumerate(lignes):
                assert len(ligne) == len(lignes[0]), g
                for i, c in enumerate(ligne):
                    if c == "\u0000" or ord(c) in out:
                        continue
                    cellule = im[j * ch:(j + 1) * ch, i * cw:(i + 1) * cw]
                    colonnes = np.nonzero(cellule[..., 3].any(axis=0))[0]
                    largeur = int(colonnes.max()) + 1 if len(colonnes) else 0
                    out[ord(c)] = ("image", int(0.5 + float(np.float32(largeur) * echelle)) + 1, cellule, float(echelle), prov["ascent"])
    # Les caractères de Minecraft lui-même (que ce dépôt ne contient pas) : leur avance seule, rien n'est dessiné.
    for ligne in (ROOT / "src/main/resources/hud_largeurs.txt").read_text(encoding="utf-8").splitlines():
        champs = ligne.split()
        if len(champs) == 3 and champs[0] == nom:
            out.setdefault(int(champs[1], 16), ("espace", int(champs[2])))
    return out


def rendu(morceaux, demi=150, haut=96):
    """morceaux : [(police, [codes])]. Rend l'image (demi pixels d'interface de chaque côté du milieu) et la largeur."""
    largeur = 0.0
    for nom, codes in morceaux:
        nom, gras = nom.removesuffix("+gras"), nom.endswith("+gras")     # en gras, chaque caractère avance d'un pixel de plus
        p = police(nom)
        for c in codes:
            largeur += (p[c][1] if c in p else 6) + gras
    x = float(-(int(np.ceil(largeur)) // 2))
    toile = np.zeros((haut * r, 2 * demi * r, 4))
    inconnus = 0
    for nom, codes in morceaux:
        nom, gras = nom.removesuffix("+gras"), nom.endswith("+gras")
        p = police(nom)
        for c in codes:
            g = p.get(c)
            if g is None:
                inconnus += 1
                x += 6 + gras
                continue
            if g[0] == "image":
                _, avance, cellule, echelle, ascent = g
                k = echelle * r                                   # pixels de sortie par pixel d'image
                im = Image.fromarray(cellule, "RGBA")
                if abs(k - 1) > 1e-6:
                    im = im.resize((max(1, int(round(cellule.shape[1] * k))), max(1, int(round(cellule.shape[0] * k)))), Image.NEAREST)
                a = np.asarray(im).astype(np.float64) / 255
                x0, y0 = int(round((x + demi) * r)), int(round((haut - (65 + ascent)) * r))
                h, w = a.shape[:2]
                ya, yb, xa, xb = max(0, y0), min(toile.shape[0], y0 + h), max(0, x0), min(toile.shape[1], x0 + w)
                if ya < yb and xa < xb:
                    src = a[ya - y0:yb - y0, xa - x0:xb - x0]
                    dst = toile[ya:yb, xa:xb]
                    al = src[..., 3:4]
                    sortie = src[..., :3] * al + dst[..., :3] * dst[..., 3:4] * (1 - al)
                    alpha = al + dst[..., 3:4] * (1 - al)
                    dst[..., :3] = np.where(alpha > 0, sortie / np.maximum(alpha, 1e-9), 0)
                    dst[..., 3:4] = alpha
            x += g[1] + gras
    return Image.fromarray((np.clip(toile, 0, 1) * 255 + 0.5).astype(np.uint8), "RGBA"), largeur, inconnus


def numero(morceaux):
    """Le custom HUD d'une ligne (1 ou 2), d'après la police de son dessin."""
    return 2 if any(nom.startswith("crossfight:custom_hud2") for nom, _ in morceaux) else 1


def hauteur(n):
    """La hauteur de l'aperçu, en pixels d'interface : le HUD 2 (la maquette de kiokou) monte plus haut."""
    return 120 if n == 2 else 96


def hotbar(n=1):
    """La barre d'objets du custom HUD n avec sa case choisie, à l'échelle de la sortie ; None sans elle. Celle du HUD 1
    est dans son petit pack (dist/CrossfightHud.zip) ; celle du HUD 2, dans le pack privé (gui/hud2), où son petit pack
    fait pointer celle de Minecraft."""
    import io
    import zipfile
    if n == 2:
        dossier = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "gui" / "hud2"
        if not (dossier / "hotbar.png").is_file():
            return None
        barre = Image.open(dossier / "hotbar.png").convert("RGBA")
        choix = Image.open(dossier / "hotbar_selection.png").convert("RGBA")
    else:
        f = ROOT / "dist" / "CrossfightHud.zip"
        if not f.is_file():
            return None
        with zipfile.ZipFile(f) as z:
            sprites = "assets/minecraft/textures/gui/sprites/hud/"
            barre = Image.open(io.BytesIO(z.read(sprites + "hotbar.png"))).convert("RGBA")
            choix = Image.open(io.BytesIO(z.read(sprites + "hotbar_selection.png"))).convert("RGBA")
    barre = barre.resize((182 * r, 22 * r), Image.NEAREST)
    choix = choix.resize((24 * r, 23 * r), Image.NEAREST)
    out = Image.new("RGBA", (184 * r, 23 * r), (0, 0, 0, 0))
    out.alpha_composite(barre, (r, r))
    out.alpha_composite(choix, (0, 0))                              # la première case : un pixel à gauche et au-dessus de la barre
    return out


def main() -> int:
    lignes = Path(sys.argv[1]).read_text(encoding="utf-8").splitlines()
    sortie = Path(sys.argv[2])
    sortie.mkdir(parents=True, exist_ok=True)
    for ligne in lignes:
        if not ligne.strip():
            continue
        champs = ligne.split("\t")
        morceaux = [(champs[i], [int(c, 16) for c in champs[i + 1].split(",") if c]) for i in range(1, len(champs) - 1, 2)]
        n = numero(morceaux)
        im, largeur, inconnus = rendu(morceaux, haut=hauteur(n))
        if "--fond" in sys.argv:
            fond = Image.new("RGBA", im.size, (74, 110, 70, 255))
            barre = hotbar(n)
            if barre is not None:                                 # la barre d'objets est dessinée avant la barre d'action
                fond.alpha_composite(barre, ((fond.width - barre.width) // 2, fond.height - barre.height))
            fond.alpha_composite(im)
            im = fond
        im.save(sortie / f"{champs[0]}.png")
        print(f"{champs[0]} : {sum(len(c) for _, c in morceaux)} caractères, largeur totale {largeur:g}, inconnus {inconnus}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
