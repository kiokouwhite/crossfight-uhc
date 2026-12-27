#!/usr/bin/env python3
"""Les ailes de papillon de Netsu (Ailes Ephemeres) d'apres un modele fourni, jamais versionne.

Usage :  python3 -I tools/build_ailes_papillon.py [--apercu image.png]

Le modele (prive/modeles/ailes_papillon/t.glb) n'est qu'un rectangle portant une image, gltf_embedded_0.png :
une paire d'ailes vue de dos. L'outil en garde l'aile droite, la cadre dans un carre de 256, la racine (le point
ou elle touchait le corps) a gauche, a mi-hauteur (6, 64 sur 128), et ecrit dans
resourcepack-prive/assets/crossfight/ : textures/item/netsu_aile.png, models/item/netsu_aile.json,
items/netsu_aile.json. Le plugin montre une aile par cote, la gauche en miroir (Netsu.wings).
Ensuite : python3 tools/build_pack.py
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "prive" / "modeles" / "ailes_papillon" / "gltf_embedded_0.png"
ASSETS = ROOT / "resourcepack-prive" / "assets" / "crossfight"
N = 256
RACINE = (6 / 128, 64 / 128)          # ou l'aile s'attache, en fraction de l'image (Netsu.WING_U, WING_V)


def aile():
    if not SOURCE.exists(): raise SystemExit(f"introuvable : {SOURCE}")
    src = Image.open(SOURCE).convert("RGBA")
    a = np.array(src)
    moitie = a[:, a.shape[1] // 2:]                                  # l'aile droite
    plein = moitie[..., 3] > 40
    ys, xs = np.nonzero(plein)
    x0 = xs.min()
    # La racine : le milieu des points les plus proches du corps.
    pres = ys[xs <= x0 + 6]; ry = int(round((pres.min() + pres.max()) / 2))
    haut, bas, large = ry - ys.min(), ys.max() - ry, xs.max() - x0
    k = min((1 - RACINE[0]) * N - 2, 1e9) / large
    k = min(k, (RACINE[1] * N - 2) / haut, ((1 - RACINE[1]) * N - 2) / bas)
    decoupe = Image.fromarray(moitie).crop((x0, ys.min(), xs.max() + 1, ys.max() + 1))
    petit = decoupe.resize((max(1, round(decoupe.width * k)), max(1, round(decoupe.height * k))), Image.LANCZOS)
    out = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    out.paste(petit, (round(RACINE[0] * N), round(RACINE[1] * N - haut * k)))
    b = np.array(out); b[b[..., 3] < 24] = 0                          # pas de voile presque invisible autour
    return Image.fromarray(b, "RGBA")


def main():
    im = aile()
    if "--apercu" in sys.argv:
        vue = Image.new("RGB", (N * 4 + 40, N * 2 + 40), (38, 36, 52))
        g = im.resize((N * 2, N * 2), Image.LANCZOS)
        vue.paste(g.transpose(Image.FLIP_LEFT_RIGHT), (20, 20), g.transpose(Image.FLIP_LEFT_RIGHT)); vue.paste(g, (20 + N * 2, 20), g)
        vue.save(sys.argv[sys.argv.index("--apercu") + 1]); return
    for d in ("textures/item", "models/item", "items"): (ASSETS / d).mkdir(parents=True, exist_ok=True)
    im.save(ASSETS / "textures" / "item" / "netsu_aile.png")
    (ASSETS / "models" / "item" / "netsu_aile.json").write_text(json.dumps(
        {"parent": "minecraft:item/generated", "textures": {"layer0": "crossfight:item/netsu_aile"}}, indent=1) + "\n")
    (ASSETS / "items" / "netsu_aile.json").write_text(json.dumps(
        {"model": {"type": "minecraft:model", "model": "crossfight:item/netsu_aile"}}, indent=1) + "\n")
    print("aile ecrite dans", ASSETS)


if __name__ == "__main__":
    main()
