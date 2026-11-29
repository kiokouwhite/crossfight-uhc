#!/usr/bin/env python3
"""Peint les ailes d'ange de Yuki (pack public) : une aile de plumes vue de dos, la racine a gauche.

Usage :  python3 tools/ailes_yuki.py

Ecrit, sous resourcepack/assets/crossfight/ :
  textures/item/yuki_aile.png        plumes blanches, rosees puis rougies vers la pointe (128 x 128)
  textures/item/yuki_aile_sang.png   Monstre (son Burst) : le rouge remonte jusqu'a la racine
  models/item/<nom>.json, items/<nom>.json
Le plugin les montre dans son dos en objets affiches (util/AngelWings.java) : une aile par cote, l'aile gauche
retournee en miroir. Ensuite : python3 tools/build_pack.py
"""
import json
import math
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resourcepack" / "assets" / "crossfight"
N = 128
RACINE = (6, 58)   # ou l'aile s'attache, en pixels (le plugin cale ce point sur le dos)


def hx(s): return tuple(int(s[i:i + 2], 16) for i in (1, 3, 5))
def mix(a, b, k): return tuple(round(a[i] + (b[i] - a[i]) * k) for i in range(3))


BLANC, BLANC_O, CONTOUR, TIGE = hx("#f8f7fa"), hx("#e6e4ee"), hx("#a7a5b8"), hx("#d6d4e0")
ROSE, ROUGE, ROUGE_S = hx("#efc3cc"), hx("#cf3a53"), hx("#9e1f35")


def degrade(t, palier):
    """La couleur d'une plume a la fraction t de sa longueur. palier : (debut du rose, debut du rouge), en fraction."""
    rose, rouge = palier
    if t < rose: return mix(BLANC, BLANC_O, t / max(rose, 1e-6) * 0.5)
    if t < rouge: return mix(BLANC_O, ROSE, (t - rose) / max(rouge - rose, 1e-6))
    return mix(ROUGE, ROUGE_S, min(1.0, (t - rouge) / max(1 - rouge, 1e-6)))


def plume(img, base, angle, longueur, largeur, palier):
    """Une plume : de base, vers angle (degres, 0 = vers le bas, positif = vers l'exterieur), arrondie au bout."""
    a = math.radians(angle)
    d = (math.sin(a), math.cos(a))            # le long de la plume (y vers le bas)
    n = (d[1], -d[0])
    px = img.load()
    x0, y0 = base
    r = longueur + largeur
    for y in range(max(0, int(y0 - r)), min(N, int(y0 + r) + 1)):
        for x in range(max(0, int(x0 - r)), min(N, int(x0 + r) + 1)):
            vx, vy = x + 0.5 - x0, y + 0.5 - y0
            s, u = vx * d[0] + vy * d[1], vx * n[0] + vy * n[1]
            if s < 0 or s > longueur: continue
            t = s / longueur
            demi = largeur / 2 * (1.0 if t < 0.72 else math.sqrt(max(0.0, 1 - ((t - 0.72) / 0.28) ** 2)))
            if abs(u) > demi: continue
            bord = demi - abs(u) < 1.0 or longueur - s < 1.0
            if bord: c = CONTOUR if t < 0.6 else mix(CONTOUR, ROUGE_S, 0.5) if palier[1] < 1 else CONTOUR
            elif abs(u) < 0.5 and t < 0.85: c = mix(TIGE, degrade(t, palier), 0.4)
            else: c = degrade(t, palier)
            px[x, y] = c + (255,)


def bord_attaque(t):
    """Le bord superieur de l'aile (de la racine a la pointe), t de 0 a 1."""
    pts = [(6, 58), (22, 36), (42, 20), (64, 9), (86, 6), (106, 10), (122, 18)]
    k = t * (len(pts) - 1)
    i = min(len(pts) - 2, int(k)); f = k - i
    return (pts[i][0] + (pts[i + 1][0] - pts[i][0]) * f, pts[i][1] + (pts[i + 1][1] - pts[i][1]) * f)


def aile(sang=False):
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    p_rose = 0.12 if sang else None
    # Les longues pennes du bout de l'aile (au fond), de l'exterieur vers l'interieur : elles descendent jusqu'en bas.
    for k in range(7):
        t = 0.97 - k * 0.07
        bx, by = bord_attaque(t)
        palier = (0.0, 0.15) if sang else (0.45, 0.72)
        plume(img, (bx - 4, by + 2), 6 + k * 1.4, 100 - k * 6, 11, palier)
    # Les secondaires, pendues le long du bras, de plus en plus courtes vers la racine.
    for k in range(8):
        t = 0.5 - k * 0.06
        bx, by = bord_attaque(t)
        palier = (0.0, 0.2) if sang else ((0.5, 0.8) if k % 2 == 0 else (0.58, 1.01))
        plume(img, (bx, by + 3), -2 - k * 1.5, 66 - k * 4, 11, palier)
    # Les couvertures, courtes, en deux rangs (le second par-dessus).
    for rang, (lg, larg, dy) in enumerate(((30, 10, 4), (17, 9, 2))):
        for k in range(14):
            t = 0.04 + k * 0.07
            bx, by = bord_attaque(t)
            palier = (0.0, 0.5) if sang else (0.75, 1.01)
            plume(img, (bx, by + dy), 18 - t * 22, lg - rang * 2, larg, palier)
    # Le bord de l'aile : une bande de duvet blanc (rouge pour le Monstre).
    px = img.load()
    for i in range(400):
        x, y = bord_attaque(i / 399)
        for dy in range(-2, 3):
            xx, yy = int(x), int(y + dy)
            if 0 <= xx < N and 0 <= yy < N:
                c = (mix(ROSE, ROUGE, 0.6) if sang else BLANC) if abs(dy) < 2 else CONTOUR
                px[xx, yy] = c + (255,)
    return img


def main():
    tex = ASSETS / "textures" / "item"
    tex.mkdir(parents=True, exist_ok=True)
    for nom, sang in (("yuki_aile", False), ("yuki_aile_sang", True)):
        aile(sang).save(tex / f"{nom}.png")
        (ASSETS / "models" / "item" / f"{nom}.json").write_text(json.dumps(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"crossfight:item/{nom}"}}, indent=1) + "\n")
        (ASSETS / "items" / f"{nom}.json").write_text(json.dumps(
            {"model": {"type": "minecraft:model", "model": f"crossfight:item/{nom}"}}, indent=1) + "\n")
        print("ecrit", nom)


if __name__ == "__main__":
    main()
