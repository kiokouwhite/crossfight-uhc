#!/usr/bin/env python3
"""Les ailes de Yuki d'apres un modele 3D d'aile d'ange (FBX binaire fourni, jamais versionne).

Usage :  python3 -I tools/build_ailes_fbx.py [--apercu image.png]

Lit prive/modeles/ailes_ange/angel_wing3.fbx (le maillage « 1_Feathers » : une aile de plumes, sans texture), la
dessine de face avec un tampon de profondeur (rendu logiciel, sans dependance), la racine a gauche au meme
point que l'aile peinte de tools/ailes_yuki.py (6, 58 sur 128), et la colore comme elle : plumes blanches,
le bout des plumes (tout le bord de fuite et la pointe) rouge, puis rouge fonce comme du sang seche ; le sang
remonte jusqu'a la racine pour Monstre (son Burst).
Ecrit dans resourcepack-prive/assets/crossfight/textures/item/ : yuki_aile.png et yuki_aile_sang.png
(256 x 256), qui remplacent celles du pack public dans le pack complet. Le plugin ne change pas
(util/AngelWings.java). Ensuite : python3 tools/build_pack.py
"""
import array
import struct
import sys
import zlib
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "prive" / "modeles" / "ailes_ange" / "angel_wing3.fbx"
SORTIE = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "item"
N, FIN = 256, 4                       # taille de l'image, sur-echantillonnage du rendu
RACINE = (6 / 128, 58 / 128)          # ou l'aile s'attache, en fraction de l'image (comme tools/ailes_yuki.py)
BASE = 2                              # le materiau de l'attache de l'aile (« 1_WingBase »)


def lire_fbx(chemin):
    """L'arbre d'un FBX binaire : (nom, proprietes, enfants)."""
    d = Path(chemin).read_bytes()
    if d[:20] != b"Kaydara FBX Binary  ": raise SystemExit("ce n'est pas un FBX binaire")
    grand = struct.unpack_from("<I", d, 23)[0] >= 7500

    def noeud(pos):
        if grand: fin, nprop, _ = struct.unpack_from("<QQQ", d, pos); pos += 24
        else: fin, nprop, _ = struct.unpack_from("<III", d, pos); pos += 12
        ln = d[pos]; pos += 1
        nom = d[pos:pos + ln].decode("latin1"); pos += ln
        if fin == 0: return None, pos
        props = []
        for _ in range(nprop):
            t = chr(d[pos]); pos += 1
            if t in "YCIFDL":
                f, n = {"Y": ("<h", 2), "C": ("<?", 1), "I": ("<i", 4), "F": ("<f", 4), "D": ("<d", 8), "L": ("<q", 8)}[t]
                props.append(struct.unpack_from(f, d, pos)[0]); pos += n
            elif t in "fdlib":
                n, enc, lc = struct.unpack_from("<III", d, pos); pos += 12
                brut = d[pos:pos + lc]; pos += lc
                if enc: brut = zlib.decompress(brut)
                a = array.array({"f": "f", "d": "d", "l": "q", "i": "i", "b": "b"}[t]); a.frombytes(brut[:n * a.itemsize]); props.append(a)
            elif t in "SR":
                n = struct.unpack_from("<I", d, pos)[0]; pos += 4
                props.append(d[pos:pos + n] if t == "R" else d[pos:pos + n].decode("latin1")); pos += n
            else: raise SystemExit(f"FBX : type de propriete inconnu {t!r}")
        enfants = []
        while pos < fin:
            e, pos = noeud(pos)
            if e is not None: enfants.append(e)
        return (nom, props, enfants), fin

    pos, racine = 27, []
    while pos < len(d) - 200:
        e, pos = noeud(pos)
        if e is None: break
        racine.append(e)
    return racine


def aile_du_fbx():
    """Sommets, faces a quatre cotes et materiau de chaque face du maillage « 1_Feathers »."""
    objets = [n for n in lire_fbx(SOURCE) if n[0] == "Objects"][0][2]
    g = [n for n in objets if n[0] == "Geometry" and n[1][1].startswith("1_Feathers\x00")][0]
    champ = lambda nom, ou=g[2]: [e for e in ou if e[0] == nom][0]
    V = np.array(champ("Vertices")[1][0]).reshape(-1, 3)
    I = np.array(champ("PolygonVertexIndex")[1][0]).reshape(-1, 4).copy()
    I[:, 3] = -I[:, 3] - 1                                    # la fin d'une face est notee en negatif
    M = np.array(champ("Materials", champ("LayerElementMaterial")[2])[1][0])
    return V, I, M


def rendu(V, I, M, n):
    """L'aile vue de face, en n x n : (ombre, couverture, fraction du chemin racine -> pointe, attache)."""
    # L'aile est a peu pres plane, inclinee a 45 degres entre x et z : on la regarde perpendiculairement.
    droite, haut = np.array([1, 0, 1]) / np.sqrt(2), np.array([0.0, 1, 0])
    vers = np.cross(droite, haut)
    P = np.stack([V @ droite, V @ haut, V @ vers], 1)
    racine = P[np.unique(I[M == BASE])].mean(0)
    # Quelques plumes pendent un peu en deca de l'attache : le point d'accroche est le bord de l'aile, a sa hauteur.
    racine[0] = P[:, 0].min()
    # La racine au point RACINE, l'aile tenant tout entiere dans l'image.
    rel = P[:, :2] - racine[:2]
    place = [(1 - RACINE[0]) * n - 3, RACINE[0] * n - 3, RACINE[1] * n - 3, (1 - RACINE[1]) * n - 3]      # droite, gauche, haut, bas
    k = min(place[0] / max(rel[:, 0].max(), 1e-9), place[1] / max(-rel[:, 0].min(), 1e-9),
            place[2] / max(rel[:, 1].max(), 1e-9), place[3] / max(-rel[:, 1].min(), 1e-9))
    X, Y, Z = RACINE[0] * n + rel[:, 0] * k, RACINE[1] * n - rel[:, 1] * k, P[:, 2]
    loin = np.linalg.norm(rel, axis=1); loin = loin / loin.max()
    tris = np.concatenate([I[:, [0, 1, 2]], I[:, [0, 2, 3]]]); mats = np.concatenate([M, M])
    A, B, C = V[tris[:, 0]], V[tris[:, 1]], V[tris[:, 2]]
    Nn = np.cross(B - A, C - A); Nn /= np.maximum(np.linalg.norm(Nn, axis=1, keepdims=True), 1e-12)
    Nv = np.stack([Nn @ droite, Nn @ haut, Nn @ vers], 1); Nv[Nv[:, 2] < 0] *= -1      # les plumes ont deux faces
    L = np.array([-0.35, 0.6, 0.72]); L /= np.linalg.norm(L)
    ombre_t = 0.36 + 0.64 * np.clip(Nv @ L, 0, 1)
    ombre, couv, frac, att = np.zeros((n, n)), np.zeros((n, n)), np.zeros((n, n)), np.zeros((n, n))
    zb = np.full((n, n), -1e9)
    for t in range(len(tris)):
        i0, i1, i2 = tris[t]
        x0, y0, x1, y1, x2, y2 = X[i0], Y[i0], X[i1], Y[i1], X[i2], Y[i2]
        xa, xb = int(max(0, np.floor(min(x0, x1, x2)))), int(min(n - 1, np.ceil(max(x0, x1, x2))))
        ya, yb = int(max(0, np.floor(min(y0, y1, y2)))), int(min(n - 1, np.ceil(max(y0, y1, y2))))
        d = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
        if xa > xb or ya > yb or abs(d) < 1e-12: continue
        gx, gy = np.meshgrid(np.arange(xa, xb + 1) + 0.5, np.arange(ya, yb + 1) + 0.5)
        w0 = ((y1 - y2) * (gx - x2) + (x2 - x1) * (gy - y2)) / d
        w1 = ((y2 - y0) * (gx - x2) + (x0 - x2) * (gy - y2)) / d
        w2 = 1 - w0 - w1
        z = w0 * Z[i0] + w1 * Z[i1] + w2 * Z[i2]
        zone = (slice(ya, yb + 1), slice(xa, xb + 1))
        ok = (w0 >= -1e-3) & (w1 >= -1e-3) & (w2 >= -1e-3) & (z > zb[zone])
        if not ok.any(): continue
        zb[zone][ok] = z[ok]; couv[zone][ok] = 1; ombre[zone][ok] = ombre_t[t]
        frac[zone][ok] = (w0 * loin[i0] + w1 * loin[i1] + w2 * loin[i2])[ok]; att[zone][ok] = mats[t] == BASE
    return ombre, couv, frac, att


def hx(s): return np.array([int(s[i:i + 2], 16) for i in (1, 3, 5)], float)


BLANC, BLANC_O, ROSE, ROUGE, ROUGE_S = hx("#f8f7fa"), hx("#e6e4ee"), hx("#e3a3a8"), hx("#b01f2c"), hx("#450b10")


def le_long_des_plumes(couv, frac):
    """De 0 (le bord d'attaque, ou les plumes s'attachent) a 1 (leur bout : le bord de fuite et la pointe de l'aile)."""
    n = 128
    petit = np.array(Image.fromarray((couv * 255).astype("uint8")).resize((n, n), Image.BOX)) > 100
    # Le bord d'attaque : le premier point plein de chaque colonne.
    cols = np.nonzero(petit.any(0))[0]
    bord = np.array([[np.argmax(petit[:, x]), x] for x in cols], float)
    yy, xx = np.mgrid[0:n, 0:n]
    A = np.sqrt(((yy[..., None] - bord[:, 0]) ** 2 + (xx[..., None] - bord[:, 1]) ** 2).min(-1))
    # La distance au vide (deux passes en chanfrein).
    B = np.where(petit, 1e9, 0.0)
    for sens in (1, -1):
        rng = range(n) if sens == 1 else range(n - 1, -1, -1)
        for y in rng:
            for x in rng:
                if B[y, x] == 0: continue
                m = B[y, x]
                for dy, dx, c in ((-sens, 0, 1), (0, -sens, 1), (-sens, -sens, 1.414), (-sens, sens, 1.414)):
                    v, u = y + dy, x + dx
                    m = min(m, (B[v, u] if 0 <= v < n and 0 <= u < n else 0) + c)
                B[y, x] = m
    t = A / np.maximum(A + B, 1e-6)
    grand = np.array(Image.fromarray((t * 255).clip(0, 255).astype("uint8")).resize(couv.shape[::-1], Image.BICUBIC)) / 255
    # La pointe de l'aile : ses plumes partent vers le haut, le bord d'attaque n'y dit plus rien.
    return np.maximum(grand, np.clip((frac - 0.80) / 0.17, 0, 1))


def couleurs(t, sang):
    """La teinte des plumes le long d'elles : blanches, un lisere rose, rouges, puis rouge fonce (du sang seche)."""
    rose, rouge = (0.02, 0.14) if sang else (0.68, 0.80)
    if sang: t = np.maximum(t, 0.2)                    # Monstre : plus une plume blanche, meme au bord d'attaque
    points = [(0, BLANC), (max(rose, 1e-3), BLANC_O), (rouge, ROSE), (rouge + 0.06, ROUGE), (1.001, ROUGE_S)]
    out = np.zeros(t.shape + (3,))
    for (a, ca), (b, cb) in zip(points, points[1:]):
        m = (t >= a) & (t <= b); u = ((t - a) / max(b - a, 1e-6))[..., None]
        out[m] = (ca + (cb - ca) * u)[m]
    return out


def image(couches, sang=False):
    ombre, couv, frac, att = couches
    rgb = couleurs(le_long_des_plumes(couv, frac), sang) * (0.25 + 0.75 * ombre[..., None])
    grand = Image.fromarray(np.dstack([rgb, couv * 255]).clip(0, 255).astype("uint8"), "RGBA")
    petit = grand.resize((N, N), Image.LANCZOS)
    a = np.array(petit); a[..., 3] = np.where(a[..., 3] >= 110, 255, 0)      # un bord net : pas de frange a demi transparente
    return Image.fromarray(a, "RGBA")


def main():
    if not SOURCE.exists(): raise SystemExit(f"introuvable : {SOURCE}")
    couches = rendu(*aile_du_fbx(), N * FIN)
    normale, sang = image(couches), image(couches, True)
    if "--apercu" in sys.argv:
        vue = Image.new("RGB", (N * 4 + 60, N * 2 + 40), (38, 36, 52))
        for k, im in enumerate((normale, sang)):
            g = im.resize((N * 2, N * 2), Image.NEAREST); vue.paste(g, (20 + k * (N * 2 + 20), 20), g)
        vue.save(sys.argv[sys.argv.index("--apercu") + 1]); return
    SORTIE.mkdir(parents=True, exist_ok=True)
    normale.save(SORTIE / "yuki_aile.png"); sang.save(SORTIE / "yuki_aile_sang.png")
    print("ailes ecrites dans", SORTIE)


if __name__ == "__main__":
    main()
