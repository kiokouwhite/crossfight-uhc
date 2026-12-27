#!/usr/bin/env python3
"""Le flocon de neige de Yuki d'apres un modele fourni, jamais versionne (prive/modeles/flocons/).

Usage :  python3 -I tools/build_flocons.py [--apercu image.png]

snowflake.fbx : un grand flocon en relief (le materiau « Mat_Snowflake » ; le reste, des particules, est
ignore). Dessine vu de face, eclaire, en 128 x 128 : yuki_flocon. (L'autre modele, flake.png et son .blend, n'est
qu'un fragment de feuille de particules : il n'est pas repris.)
Ecrit dans resourcepack-prive/assets/crossfight/ l'image (textures/item/), le modele et l'objet ;
le plugin en fait tourbillonner quand Yuki disparait (Insaisissable). Ensuite : python3 tools/build_pack.py
"""
import importlib.util
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "prive" / "modeles" / "flocons"
ASSETS = ROOT / "resourcepack-prive" / "assets" / "crossfight"
N, FIN = 128, 6

# Le lecteur de FBX binaire est celui de tools/build_ailes_fbx.py.
_spec = importlib.util.spec_from_file_location("ailes_fbx", Path(__file__).with_name("build_ailes_fbx.py"))
_ailes = importlib.util.module_from_spec(_spec); _spec.loader.exec_module(_ailes)


def grand():
    objets = [n for n in _ailes.lire_fbx(SOURCE / "snowflake.fbx") if n[0] == "Objects"][0][2]
    g = [n for n in objets if n[0] == "Geometry"][0]
    champ = lambda nom, ou=g[2]: [e for e in ou if e[0] == nom][0]
    V = np.array(champ("Vertices")[1][0]).reshape(-1, 3)
    I = np.array(champ("PolygonVertexIndex")[1][0])
    M = np.array(champ("Materials", champ("LayerElementMaterial")[2])[1][0])
    fin = np.nonzero(I < 0)[0]; deb = np.concatenate([[0], fin[:-1] + 1])
    garde = np.nonzero(M == 1)[0]                                   # le flocon ; 0 : les particules autour
    faces = []
    for k in garde:
        idx = I[deb[k]:fin[k] + 1].copy(); idx[-1] = -idx[-1] - 1
        faces.append(idx)
    pts = V[np.unique(np.concatenate(faces))]
    c, demi = (pts.min(0) + pts.max(0)) / 2, (pts.max(0) - pts.min(0))[:2].max() / 2
    n = N * FIN; k = (n / 2 - FIN * 2) / demi
    L = np.array([-0.4, 0.55, 0.73]); L /= np.linalg.norm(L)
    faces.sort(key=lambda f: V[f][:, 2].mean())                     # le dessus en dernier
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    haut, bas = np.array([250, 253, 255.0]), np.array([118, 168, 222.0])
    for f in faces:
        P = V[f]
        nrm = np.cross(P[1] - P[0], P[2] - P[0]); ln = np.linalg.norm(nrm)
        if ln < 1e-9: continue
        nrm /= ln
        if nrm[2] < 0: nrm = -nrm
        col = bas + (haut - bas) * (0.25 + 0.75 * max(0.0, float(nrm @ L)))
        d.polygon([((p[0] - c[0]) * k + n / 2, n / 2 - (p[1] - c[1]) * k) for p in P], fill=tuple(int(x) for x in col) + (255,))
    petit = im.resize((N, N), Image.LANCZOS)
    a = np.array(petit); a[..., 3] = np.where(a[..., 3] >= 96, 255, 0)
    return Image.fromarray(a, "RGBA")


def main():
    images = {"yuki_flocon": grand()}
    if "--apercu" in sys.argv:
        vue = Image.new("RGB", (560, 300), (38, 36, 52))
        for k, im in enumerate(images.values()):
            g = im.resize((256, 256), Image.NEAREST); vue.paste(g, (16 + k * 272, 22), g)
        vue.save(sys.argv[sys.argv.index("--apercu") + 1]); return
    for d in ("textures/item", "models/item", "items"): (ASSETS / d).mkdir(parents=True, exist_ok=True)
    for nom, im in images.items():
        im.save(ASSETS / "textures" / "item" / f"{nom}.png")
        (ASSETS / "models" / "item" / f"{nom}.json").write_text(json.dumps(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"crossfight:item/{nom}"}}, indent=1) + "\n")
        (ASSETS / "items" / f"{nom}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"crossfight:item/{nom}"}}, indent=1) + "\n")
    print("flocons ecrits dans", ASSETS)


if __name__ == "__main__":
    main()
