#!/usr/bin/env python3
"""Le papillon low poly en trois dimensions (pack complet) : deux ailes plates qui battent, portées par des ItemDisplay.

Usage :  python3 tools/build_papillon_3d.py

Minecraft ne dessine pas de triangles libres : le papillon est fait de deux plans, un par aile, articulés sur l'axe du
corps. Leur image est le modèle low poly vu de dessus (prive/modeles/papillon_printables/papillon.stl, « Low poly
butterfly » de LowPolyFigures, CC-BY, voir resourcepack/CREDITS.md), ailes à plat, avec ses facettes ombrées, en bleu
comme sur l'écran de la Nuée. Le plugin fait battre les ailes en tournant chaque plan autour du corps
(character/bloodysnow/Netsu : la traînée des Ailes Éphémères).
  - textures/item/papillon/papillon.png : le papillon vu de dessus, 64 x 64, la tête vers le haut ;
  - models/item/papillon/aile_g.json, aile_d.json : la moitié gauche et la moitié droite, charnière au milieu ;
  - items/papillon_aile_g.json, papillon_aile_d.json : les objets qui les portent.
Rien n'est versionné (dérivé du modèle) ; tools/build_pack.py déclare « modele.papillon ».
"""
import json
import struct
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
MODELE = ROOT / "prive" / "modeles" / "papillon_printables" / "papillon.stl"
NS = ROOT / "resourcepack-prive" / "assets" / "crossfight"
COTE = 64


def dessus():
    b = MODELE.read_bytes(); n = struct.unpack("<I", b[80:84])[0]
    V = np.frombuffer(b, dtype=np.dtype([("n", "<f4", 3), ("v", "<f4", (3, 3)), ("a", "<u2")]), count=n, offset=84)["v"].astype(float)
    C = V.mean(1)
    corps = np.abs(V[:, :, 0]).max(1) < 0.05
    loin = np.clip(np.hypot(C[:, 0], C[:, 1]) / 0.6, 0, 1)[:, None]
    sombre, clair, moyen, vif = np.array([20, 26, 48.]), np.array([226, 246, 255.]), np.array([120, 200, 250.]), np.array([52, 140, 232.])
    teinte = np.where(loin < 0.5, clair + (moyen - clair) * (loin / 0.5), moyen + (vif - moyen) * ((loin - 0.5) / 0.5))
    teinte[corps] = sombre
    nr = np.cross(V[:, 1] - V[:, 0], V[:, 2] - V[:, 0]); nr /= np.linalg.norm(nr, axis=1)[:, None] + 1e-12
    sh = 0.62 + 0.38 * np.abs(nr @ np.array([0.3, 0.45, 0.84]))
    S = COTE * 8
    etendue = max(np.abs(V[:, :, 0]).max(), np.abs(V[:, :, 1]).max())
    k = S * 0.48 / etendue                              # le papillon remplit la texture, centré sur l'axe du corps
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    for j in np.argsort(V[:, :, 2].mean(1)):
        c = teinte[j] * sh[j]
        d.polygon([(S / 2 + V[j, q, 0] * k, S / 2 - V[j, q, 1] * k) for q in range(3)], fill=(int(c[0]), int(c[1]), int(c[2]), 255))
    alpha = im.getchannel("A"); dedans = alpha.filter(ImageFilter.MinFilter(13))
    im.paste(Image.new("RGBA", (S, S), (24, 34, 66, 255)), (0, 0), Image.composite(alpha, Image.new("L", (S, S), 0), dedans.point(lambda v: 255 - v)))
    im = im.resize((COTE, COTE), Image.BOX)
    r, g, bl, a = im.split()
    return Image.merge("RGBA", (r, g, bl, a.point(lambda v: 255 if v >= 128 else 0)))      # découpe nette, sans frange


def ecrire(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=1) + "\n", encoding="utf-8")


def main():
    if not MODELE.is_file():
        print("Pas de modèle (prive/modeles/papillon_printables/papillon.stl) : rien à faire.")
        return
    tex = NS / "textures" / "item" / "papillon" / "papillon.png"
    tex.parent.mkdir(parents=True, exist_ok=True)
    dessus().save(tex)
    # La charnière passe par le centre du modèle (8, 8, 8), le long de z : c'est l'origine de l'ItemDisplay.
    for nom, x0, x1, u0, u1 in (("aile_g", 0, 8, 0, 8), ("aile_d", 8, 16, 8, 16)):
        ecrire(NS / "models" / "item" / "papillon" / f"{nom}.json", {
            "textures": {"t": "crossfight:item/papillon/papillon", "particle": "crossfight:item/papillon/papillon"},
            "elements": [{"from": [x0, 8, 0], "to": [x1, 8, 16], "shade": False,
                          "faces": {"up": {"uv": [u0, 0, u1, 16], "texture": "#t"},
                                    "down": {"uv": [u0, 16, u1, 0], "texture": "#t"}}}],
        })
        ecrire(NS / "items" / f"papillon_{nom}.json", {"model": {"type": "minecraft:model", "model": f"crossfight:item/papillon/{nom}"}})
    print(f"papillon 3D -> {tex.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
