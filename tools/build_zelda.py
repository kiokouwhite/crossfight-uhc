#!/usr/bin/env python3
"""Le rubis et les pots de la ville du chateau d'Hyrule, d'apres deux modeles 3D (pack prive).

Usage :  python3 -I tools/build_zelda.py [--bandes N] [--apercu]

Lit    prive/zelda/rubis/scene.gltf (+ scene.bin)                 "Rubis_Zelda", Elhiot, CC-BY-4.0
       prive/zelda/pot/scene.gltf (+ scene.bin, textures/)        "Legend of Zelda Ocarina of Time - Pot",
                                                                  marvelmaster, CC-BY-4.0
Ecrit  resourcepack-prive/assets/crossfight/items/zelda_rubis.json, zelda_pot.json      (modeles composites)
       resourcepack-prive/assets/crossfight/models/item/zelda/{rubis,pot}/*.json         (un calque chacun)
       resourcepack-prive/assets/crossfight/textures/item/zelda/rubis.png, pot.png
       build/zelda/apercu.png                                     (--apercu : les deux modeles redessines)

Les deux modeles derivent de Zelda : ils restent dans le pack prive, jamais sur le depot.

Un modele Minecraft n'a que des boites alignees sur les axes, chacune tournee d'au plus 45 degres autour d'un seul
axe. Mais chaque calque d'un modele composite (items/*.json, "minecraft:composite") garde sa propre transformation
d'affichage, qui tourne dans tous les sens : le plugin montre ces objets avec un ItemDisplay en contexte FIXED.
  - Le rubis : une face plate par facette du modele, chacune dans son calque, tournee et placee par l'affichage.
    La forme de la facette est decoupee dans la texture (transparence).
  - Le pot est un tour : son profil (le contour vu de cote) tourne autour de l'axe. Il est coupe en N bandes
    verticales ; chaque bande est un calque tourne autour de l'axe du pot, et ses faces suivent le profil, chacune
    inclinee autour d'un seul axe. La texture est reportee depuis le modele d'origine : chaque texel lance un rayon
    le long de la normale de sa face et prend la couleur du point touche. Le dedans du col s'assombrit, et un disque
    sombre ferme le pot sous le col.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy.spatial import cKDTree

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "prive" / "zelda"
ASSETS = ROOT / "resourcepack-prive" / "assets" / "crossfight"
NS = "crossfight"
PREVIEW = ROOT / "build" / "zelda"

RUPEE_PX = 12.0       # hauteur du rubis dans le modele (16 = un bloc)
RUPEE_DENSITY = 6     # texels par pixel de modele (des bords de facettes nets)
RUPEE_COLOR = (99, 250, 62)   # la couleur du modele d'origine (sRGB 88, 224, 55), un peu eclaircie :
                              # Minecraft eclaire une face de cote a 74 % au plus
POT_PX = 16.0         # hauteur du pot : un bloc
POT_DENSITY = 4       # texels par pixel de modele : 64 par bloc (les festons blancs restent nets)
POT_STRIPS = 24
HOLE = (22, 15, 11)   # le fond sombre sous le col


# ---------------------------------------------------------------------------------------------------- glTF

def load_gltf(folder: Path):
    """Les triangles du premier maillage, dans le repere de la scene : positions, indices, UV, texture."""
    g = json.loads((folder / "scene.gltf").read_text(encoding="utf-8"))
    buf = (folder / Path(g["buffers"][0]["uri"]).name).read_bytes()

    def accessor(i):
        a = g["accessors"][i]
        bv = g["bufferViews"][a["bufferView"]]
        comp = {5126: np.float32, 5125: np.uint32, 5123: np.uint16, 5121: np.uint8}[a["componentType"]]
        n = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[a["type"]]
        size = np.dtype(comp).itemsize
        off = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
        stride = bv.get("byteStride", 0) or n * size
        raw = np.frombuffer(buf, dtype=np.uint8, count=stride * (a["count"] - 1) + n * size, offset=off)
        rows = np.lib.stride_tricks.as_strided(raw, shape=(a["count"], n * size), strides=(stride, 1))
        return rows.copy().view(comp).reshape(a["count"], n)

    nodes = g["nodes"]
    parent = {c: i for i, nd in enumerate(nodes) for c in nd.get("children", [])}

    def local(nd):
        if "matrix" in nd:
            return np.array(nd["matrix"], float).reshape(4, 4).T
        m = np.eye(4)
        if "scale" in nd:
            m = np.diag(list(nd["scale"]) + [1.0]) @ m
        if "rotation" in nd:
            x, y, z, w = nd["rotation"]
            r = np.eye(4)
            r[:3, :3] = [[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                         [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                         [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]]
            m = r @ m
        if "translation" in nd:
            t = np.eye(4)
            t[:3, 3] = nd["translation"]
            m = t @ m
        return m

    mi = next(i for i, nd in enumerate(nodes) if "mesh" in nd)
    world, i = np.eye(4), mi
    while True:
        world = local(nodes[i]) @ world
        if i not in parent:
            break
        i = parent[i]
    prim = g["meshes"][nodes[mi]["mesh"]]["primitives"][0]
    pos = accessor(prim["attributes"]["POSITION"]).astype(float)
    pos = (world @ np.c_[pos, np.ones(len(pos))].T).T[:, :3]
    idx = accessor(prim["indices"]).astype(int).reshape(-1, 3)
    uv = accessor(prim["attributes"]["TEXCOORD_0"]).astype(float) if "TEXCOORD_0" in prim["attributes"] else None
    tex = None
    mat = g["materials"][prim["material"]] if "material" in prim else {}
    pbr = mat.get("pbrMetallicRoughness", {})
    if "baseColorTexture" in pbr:
        image = g["images"][g["textures"][pbr["baseColorTexture"]["index"]]["source"]]
        tex = folder / "textures" / Path(image["uri"]).name
        if not tex.is_file():
            tex = folder / Path(image["uri"]).name
    return pos, idx, uv, tex


# ------------------------------------------------------------------------------------------------- outils

def euler_xyz(m):
    """Angles (degres) de la rotation d'affichage de Minecraft : Rx(a) . Ry(b) . Rz(c) = m."""
    b = math.asin(max(-1.0, min(1.0, m[0, 2])))
    if abs(math.cos(b)) > 1e-6:
        a = math.atan2(-m[1, 2], m[2, 2])
        c = math.atan2(-m[0, 1], m[0, 0])
    else:
        a, c = math.atan2(m[2, 1], m[1, 1]), 0.0
    if not np.allclose(rot_x(a) @ rot_y(b) @ rot_z(c), m, atol=1e-6):
        raise ValueError("rotation non decomposee")
    return [round(math.degrees(v), 4) for v in (a, b, c)]


def rot_x(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def rnd(v):
    return [round(float(x), 4) for x in v]


def face_points(frm, to, face, s, t):
    """Point du modele (avant la rotation de l'element) sous la coordonnee de texture (s, t) d'une face, s vers la
    droite et t vers le bas de la texture, comme Minecraft les pose (FaceInfo)."""
    fx, fy, fz = frm
    tx, ty, tz = to
    s, t = np.asarray(s, float), np.asarray(t, float)
    if face == "south":
        return np.stack([fx + s * (tx - fx), ty - t * (ty - fy), np.full_like(s, tz)], -1)
    if face == "north":
        return np.stack([tx - s * (tx - fx), ty - t * (ty - fy), np.full_like(s, fz)], -1)
    if face == "up":
        return np.stack([fx + s * (tx - fx), np.full_like(s, ty), fz + t * (tz - fz)], -1)
    if face == "down":
        return np.stack([fx + s * (tx - fx), np.full_like(s, fy), tz - t * (tz - fz)], -1)
    raise ValueError(face)


FACE_NORMAL = {"south": (0, 0, 1), "north": (0, 0, -1), "up": (0, 1, 0), "down": (0, -1, 0)}


def element_rotation(rotation):
    if not rotation:
        return np.eye(3), np.zeros(3)
    a = math.radians(rotation["angle"])
    m = {"x": rot_x, "y": rot_y, "z": rot_z}[rotation["axis"]](a)
    return m, np.array(rotation["origin"], float)


class Atlas:
    """Range des rectangles de texels sur des etageres ; la largeur est une puissance de deux."""

    def __init__(self, width):
        self.width, self.x, self.y, self.row, self.boxes = width, 0, 0, 0, []

    def place(self, w, h):
        if self.x + w > self.width:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        box = (self.x, self.y, w, h)
        self.x += w
        self.row = max(self.row, h)
        self.boxes.append(box)
        return box

    def height(self):
        h = 1
        while h < self.y + self.row:
            h *= 2
        return h


def write_json(path: Path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8")


def composite(name, layers):
    write_json(ASSETS / "items" / f"{name}.json", {"model": {"type": "minecraft:composite", "models": [
        {"type": "minecraft:model", "model": f"{NS}:{layer}"} for layer in layers]}})


def clear(folder: Path):
    if folder.is_dir():
        for f in folder.glob("*.json"):
            f.unlink()


# --------------------------------------------------------------------------------------------------- rubis

def planar_facets(pos, idx, cos_tol=0.998, dist_tol=0.2):
    a, b, c = pos[idx[:, 0]], pos[idx[:, 1]], pos[idx[:, 2]]
    n = np.cross(b - a, c - a)
    area = np.linalg.norm(n, axis=1) / 2
    nn = n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-12)
    groups = []
    for t in np.argsort(-area):
        if area[t] < 1e-9:
            continue
        for g in groups:
            if g["n"] @ nn[t] > cos_tol and abs(g["n"] @ a[t] - g["d"]) < dist_tol:
                g["tris"].append(t)
                w = area[g["tris"]]
                m = (nn[g["tris"]] * w[:, None]).sum(0)
                g["n"] = m / np.linalg.norm(m)
                g["d"] = float(np.mean([g["n"] @ a[k] for k in g["tris"]]))
                break
        else:
            groups.append({"n": nn[t].copy(), "d": float(nn[t] @ a[t]), "tris": [t]})
    for g in groups:
        g["area"] = float(area[g["tris"]].sum())
    return groups


def inside_triangles(px, py, tris2d, grow):
    """Les points (px, py) dans l'un des triangles 2D, elargis de `grow` (meme unite)."""
    hit = np.zeros(px.shape, bool)
    for (x0, y0), (x1, y1), (x2, y2) in tris2d:
        d = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if abs(d) < 1e-12:
            continue
        sign = 1.0 if d > 0 else -1.0
        ok = np.ones(px.shape, bool)
        for (ax, ay), (bx, by) in (((x0, y0), (x1, y1)), ((x1, y1), (x2, y2)), ((x2, y2), (x0, y0))):
            ex, ey = bx - ax, by - ay
            length = math.hypot(ex, ey)
            # distance signee au bord, positive a l'interieur
            dist = sign * (ex * (py - ay) - ey * (px - ax)) / length
            ok &= dist >= -grow
        hit |= ok
    return hit


def build_rupee():
    pos, idx, _, _ = load_gltf(SRC / "rubis")
    lo, hi = pos.min(0), pos.max(0)
    centre = (lo + hi) / 2
    scale = RUPEE_PX / (hi[1] - lo[1])          # pixels de modele par unite du modele d'origine
    facets = planar_facets(pos, idx)
    facets.sort(key=lambda f: -f["area"])
    up = np.array([0.0, 1.0, 0.0])
    atlas = Atlas(128)
    plans = []
    for f in facets:
        n = f["n"]
        cen = pos[idx[f["tris"]]].reshape(-1, 3).mean(0)
        if n @ (cen - centre) < 0:
            n = -n
        v = up - (up @ n) * n
        if np.linalg.norm(v) < 0.3:
            v = np.array([0.0, 0.0, 1.0]) - n[2] * n
        v /= np.linalg.norm(v)
        u = np.cross(v, n)
        origin = n * (n @ cen)
        tris2d = [[((p - origin) @ u, (p - origin) @ v) for p in pos[idx[t]]] for t in f["tris"]]
        pts = np.array([q for tri in tris2d for q in tri])
        (u0, v0), (u1, v1) = pts.min(0), pts.max(0)
        margin = 1.0 / RUPEE_DENSITY / scale        # un texel de marge autour de la facette
        u0, v0, u1, v1 = u0 - margin, v0 - margin, u1 + margin, v1 + margin
        tw = max(1, math.ceil((u1 - u0) * scale * RUPEE_DENSITY))
        th = max(1, math.ceil((v1 - v0) * scale * RUPEE_DENSITY))
        w, h = tw / RUPEE_DENSITY, th / RUPEE_DENSITY     # taille de l'element, en pixels de modele
        uc, vc = (u0 + u1) / 2, (v0 + v1) / 2
        box = atlas.place(tw, th)
        plans.append(dict(u=u, v=v, n=n, origin=origin, uc=uc, vc=vc, w=w, h=h, tw=tw, th=th, box=box,
                          tris2d=tris2d, area=f["area"]))
    W, H = atlas.width, atlas.height()
    img = np.zeros((H, W, 4), np.uint8)
    out = ASSETS / "models" / "item" / "zelda" / "rubis"
    clear(out)
    layers = []
    grow = 0.6 / RUPEE_DENSITY / scale               # bords elargis : pas de jour entre deux facettes
    for k, p in enumerate(plans):
        x, y, tw, th = p["box"]
        s, t = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
        a = (s - 0.5) * p["w"] / scale + p["uc"]        # coordonnees dans le plan de la facette (unites d'origine)
        b = (0.5 - t) * p["h"] / scale + p["vc"]
        mask = inside_triangles(a, b, p["tris2d"], grow)
        region = img[y:y + th, x:x + tw]
        region[mask] = RUPEE_COLOR + (255,)
        rot = np.column_stack([p["u"], p["v"], p["n"]])
        centre3 = p["origin"] + p["uc"] * p["u"] + p["vc"] * p["v"]
        model = {
            "textures": {"t": f"{NS}:item/zelda/rubis", "particle": f"{NS}:item/zelda/rubis"},
            "elements": [{
                "from": rnd([8 - p["w"] / 2, 8 - p["h"] / 2, 8]), "to": rnd([8 + p["w"] / 2, 8 + p["h"] / 2, 8]),
                "faces": {"south": {"uv": rnd([x * 16 / W, y * 16 / H, (x + tw) * 16 / W, (y + th) * 16 / H]),
                                    "texture": "#t"}}}],
            "display": {"fixed": {"rotation": euler_xyz(rot), "translation": rnd((centre3 - centre) * scale),
                                  "scale": [1, 1, 1]}},
        }
        write_json(out / f"f{k:02d}.json", model)
        layers.append(f"item/zelda/rubis/f{k:02d}")
    tex = ASSETS / "textures" / "item" / "zelda" / "rubis.png"
    tex.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(img, "RGBA").save(tex)
    composite("zelda_rubis", layers)
    print(f"rubis : {len(plans)} facettes, texture {W}x{H}")
    return layers


# ----------------------------------------------------------------------------------------------------- pot

def lathe_profile(pos):
    """Le profil du tour, dans l'ordre : du centre du fond, par l'exterieur, jusqu'au haut du col puis le dedans."""
    r = np.hypot(pos[:, 0], pos[:, 2])
    key = np.round(np.c_[r, pos[:, 1]], 1)
    rings, inv = np.unique(key, axis=0, return_inverse=True)
    return rings, inv.ravel()


def ring_order(rings, inv, idx):
    links = {}
    for tri in idx:
        for a, b in ((tri[0], tri[1]), (tri[1], tri[2]), (tri[2], tri[0])):
            ka, kb = inv[a], inv[b]
            if ka != kb:
                links.setdefault(ka, {}).setdefault(kb, 0)
                links.setdefault(kb, {}).setdefault(ka, 0)
                links[ka][kb] += 1
                links[kb][ka] += 1
    start = int(np.argmin(rings[:, 0] + 100 * (rings[:, 1] > rings[:, 1].min() + 2)))
    order, seen = [start], {start}
    while True:
        cand = [(c, n) for c, n in links.get(order[-1], {}).items() if c not in seen]
        if not cand:
            break
        if len(order) == 1:
            # depuis le centre du fond, on part par le dessous (le fond exterieur est le plus bas)
            nxt = min(cand, key=lambda cn: rings[cn[0], 1])[0]
        else:
            nxt = max(cand, key=lambda cn: cn[1])[0]
        order.append(nxt)
        seen.add(nxt)
    return rings[order]


def simplify(pts, tol):
    """Douglas-Peucker sur une ligne brisee 2D."""
    if len(pts) < 3:
        return pts
    a, b = pts[0], pts[-1]
    ab = b - a
    length = np.linalg.norm(ab)
    if length < 1e-12:
        d = np.linalg.norm(pts - a, axis=1)
    else:
        d = np.abs(ab[0] * (pts[:, 1] - a[1]) - ab[1] * (pts[:, 0] - a[0])) / length
    k = int(np.argmax(d))
    if d[k] <= tol:
        return np.array([a, b])
    left = simplify(pts[:k + 1], tol)
    right = simplify(pts[k:], tol)
    return np.vstack([left[:-1], right])


def pot_profile(pos, idx):
    rings, inv = lathe_profile(pos)
    prof = ring_order(rings, inv, idx)
    top = int(np.argmax(prof[:, 1]))
    inner = prof[top:]
    # le col, au plus etroit, vu de l'interieur : on s'arrete au plus bas du passage le plus etroit
    rmin = inner[:, 0].min()
    narrow = np.where(inner[:, 0] <= rmin + 0.05)[0]
    stop = top + int(narrow.max())
    outer = simplify(prof[:top + 1], 0.25)
    neck = simplify(prof[top:stop + 1], 0.2)
    path = np.vstack([outer, neck[1:], [[0.0, prof[stop, 1]]]])
    kinds = ["out"] * (len(outer) - 1) + ["in"] * (len(neck) - 1) + ["hole"]
    return path, kinds, prof[top, 1], prof[stop, 1]


def plate(seg_mid, length, half, alpha):
    """L'element d'une bande pour un segment du profil : une plaque inclinee autour de X d'au plus 45 degres,
    dont la face exterieure a pour normale (0, -sin a, cos a)."""
    my, mz = seg_mid
    if abs(alpha) <= 45:
        face, angle, vertical = "south", alpha, True
    elif abs(alpha) >= 135:
        face, angle, vertical = "north", alpha - 180 if alpha > 0 else alpha + 180, True
    elif alpha > 0:
        face, angle, vertical = "down", alpha - 90, False
    else:
        face, angle, vertical = "up", alpha + 90, False
    if vertical:
        frm, to = [8 - half, my - length / 2, 8 + mz], [8 + half, my + length / 2, 8 + mz]
    else:
        frm, to = [8 - half, my, 8 + mz - length / 2], [8 + half, my, 8 + mz + length / 2]
    rotation = {"origin": [8, my, 8 + mz], "axis": "x", "angle": angle} if abs(angle) > 1e-6 else None
    return frm, to, face, rotation


def sample_bilinear(img, u, v):
    h, w = img.shape[:2]
    x = np.clip(u * w - 0.5, 0, w - 1.001)
    y = np.clip(v * h - 0.5, 0, h - 1.001)
    x0, y0 = np.floor(x).astype(int), np.floor(y).astype(int)
    fx, fy = (x - x0)[..., None], (y - y0)[..., None]
    a = img[y0, x0] * (1 - fx) + img[y0, x0 + 1] * fx
    b = img[y0 + 1, x0] * (1 - fx) + img[y0 + 1, x0 + 1] * fx
    return a * (1 - fy) + b * fy


class Surface:
    """Le modele d'origine, pour y lire la couleur sous un point : rayon le long d'une normale, triangle le plus proche."""

    def __init__(self, pos, idx, uv, texture):
        self.a, self.b, self.c = pos[idx[:, 0]], pos[idx[:, 1]], pos[idx[:, 2]]
        n = np.cross(self.b - self.a, self.c - self.a)
        self.n = n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-12)
        self.uv = uv[idx]
        self.tree = cKDTree((self.a + self.b + self.c) / 3)
        tex = Image.open(texture).convert("RGB")
        # filtre avant : un texel du pot couvre plusieurs texels d'origine
        self.tex = np.asarray(tex.reduce(2), float)

    def colour(self, q, normal, k=24, reach=2.5):
        _, near = self.tree.query(q, k=k)
        a, b, c, n = self.a[near], self.b[near], self.c[near], self.n[near]
        nd = normal[:, None, :]
        facing = (n * nd).sum(-1)
        denom = np.where(np.abs(facing) < 1e-9, 1e-9, facing)
        tau = ((a - q[:, None, :]) * n).sum(-1) / denom
        hit = q[:, None, :] + tau[..., None] * nd
        v0, v1, v2 = b - a, c - a, hit - a
        d00, d01, d11 = (v0 * v0).sum(-1), (v0 * v1).sum(-1), (v1 * v1).sum(-1)
        d20, d21 = (v2 * v0).sum(-1), (v2 * v1).sum(-1)
        den = np.where(np.abs(d00 * d11 - d01 * d01) < 1e-12, 1e-12, d00 * d11 - d01 * d01)
        wb = (d11 * d20 - d01 * d21) / den
        wc = (d00 * d21 - d01 * d20) / den
        wa = 1 - wb - wc
        ok = (wa >= -1e-3) & (wb >= -1e-3) & (wc >= -1e-3) & (facing > 0.2) & (np.abs(tau) < reach)
        score = np.where(ok, np.abs(tau), np.inf)
        best = np.argmin(score, axis=1)
        rows = np.arange(len(q))
        found = np.isfinite(score[rows, best])
        # sans touche (bord d'un trou), le triangle le plus proche, en son centre
        best = np.where(found, best, 0)
        wa, wb, wc = wa[rows, best], wb[rows, best], wc[rows, best]
        wa, wb, wc = (np.where(found, w, 1 / 3) for w in (wa, wb, wc))
        uvs = self.uv[near[rows, best]]
        u = wa * uvs[:, 0, 0] + wb * uvs[:, 1, 0] + wc * uvs[:, 2, 0]
        v = wa * uvs[:, 0, 1] + wb * uvs[:, 1, 1] + wc * uvs[:, 2, 1]
        return sample_bilinear(self.tex, u, v), found


def build_pot(strips):
    pos, idx, uv, texture = load_gltf(SRC / "pot")
    pos = pos - np.array([0.0, pos[:, 1].min(), 0.0])
    path, kinds, y_top, y_hole = pot_profile(pos, idx)
    scale = POT_PX / pos[:, 1].max()
    surf = Surface(pos, idx, uv, texture)
    cs, sn = math.cos(math.pi / strips), math.sin(math.pi / strips)
    segs = []
    for j in range(len(path) - 1):
        (r0, y0), (r1, y1) = path[j] * scale, path[j + 1] * scale
        dy, dr = y1 - y0, (r1 - r0) * cs
        length = math.hypot(dy, dr)
        if length < 1e-6:
            continue
        alpha = math.degrees(math.atan2(dr, dy))
        half = max(r0, r1) * sn
        frm, to, face, rotation = plate(((y0 + y1) / 2, (r0 + r1) * cs / 2), length, half, alpha)
        tw = max(1, math.ceil(2 * half * POT_DENSITY))
        th = max(1, math.ceil(length * POT_DENSITY))
        segs.append(dict(r0=r0, r1=r1, y0=y0, y1=y1, frm=frm, to=to, face=face, rotation=rotation, tw=tw, th=th,
                         kind=kinds[j], taper=min(r0, r1) < 0.7 * max(r0, r1)))
    col_w = max(s["tw"] for s in segs)
    rows, y = [], 0
    for s in segs:
        rows.append(y)
        y += s["th"]
    W = 1
    while W < col_w * strips:
        W *= 2
    H = 1
    while H < y:
        H *= 2
    img = np.zeros((H, W, 4), np.uint8)
    out = ASSETS / "models" / "item" / "zelda" / "pot"
    clear(out)
    layers = []
    sub = 3
    misses = 0
    for i in range(strips):
        theta = 2 * math.pi * i / strips
        ry = rot_y(theta)
        elements = []
        for s, row in zip(segs, rows):
            x0 = i * col_w
            tw, th = s["tw"], s["th"]
            # points de la face sous chaque sous-echantillon de texel
            ss, tt = np.meshgrid((np.arange(tw * sub) + 0.5) / (tw * sub), (np.arange(th * sub) + 0.5) / (th * sub))
            pts = face_points(s["frm"], s["to"], s["face"], ss, tt)
            m, origin = element_rotation(s["rotation"])
            pts = (pts - origin) @ m.T + origin
            normal = m @ np.array(FACE_NORMAL[s["face"]], float)
            local = pts - np.array([8.0, 0.0, 8.0])             # axe du pot a l'origine, fond a y = 0
            world = local @ ry.T / scale
            nworld = np.broadcast_to(ry @ normal, world.shape)
            if s["kind"] == "hole":
                rgb = np.broadcast_to(np.array(HOLE, float), world.shape[:2] + (3,))
            else:
                flat = world.reshape(-1, 3)
                rgb, found = surf.colour(flat, nworld.reshape(-1, 3))
                misses += int((~found).sum())
                rgb = rgb.reshape(world.shape[:2] + (3,))
                if s["kind"] == "in":
                    # le dedans du col s'assombrit en descendant
                    depth = np.clip((y_top - world[..., 1]) / max(1e-6, y_top - y_hole), 0, 1)
                    rgb = rgb * (0.8 - 0.5 * depth[..., None] ** 0.8)
            rgb = rgb.reshape(th, sub, tw, sub, 3).mean((1, 3))
            alpha = np.full((th, tw), 255, np.uint8)
            if s["taper"]:
                # face qui se resserre jusqu'a l'axe : decoupee en triangle, elargie d'un demi-texel
                cs_, ts = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
                p = face_points(s["frm"], s["to"], s["face"], cs_, ts)
                p = (p - origin) @ m.T + origin
                # sur la face, le rayon du profil se lit sur z (la face est a r.cos de l'axe) ; demi-largeur r.sin
                r_here = np.clip((p[..., 2] - 8) / cs, min(s["r0"], s["r1"]), max(s["r0"], s["r1"]))
                alpha = np.where(np.abs(p[..., 0] - 8) <= r_here * sn + 0.5 / POT_DENSITY, 255, 0).astype(np.uint8)
            img[row:row + th, x0:x0 + tw, :3] = np.clip(rgb, 0, 255).astype(np.uint8)
            img[row:row + th, x0:x0 + tw, 3] = alpha
            el = {"from": rnd(s["frm"]), "to": rnd(s["to"]),
                  "faces": {s["face"]: {"uv": rnd([x0 * 16 / W, row * 16 / H, (x0 + tw) * 16 / W, (row + th) * 16 / H]),
                                        "texture": "#t"}}}
            if s["rotation"]:
                el["rotation"] = {"origin": rnd(s["rotation"]["origin"]), "axis": "x",
                                  "angle": round(s["rotation"]["angle"], 4)}
            elements.append(el)
        model = {"textures": {"t": f"{NS}:item/zelda/pot", "particle": f"{NS}:item/zelda/pot"},
                 "elements": elements,
                 "display": {"fixed": {"rotation": [0, round(math.degrees(theta), 4), 0],
                                       "translation": [0, 0, 0], "scale": [1, 1, 1]}}}
        write_json(out / f"b{i:02d}.json", model)
        layers.append(f"item/zelda/pot/b{i:02d}")
    tex = ASSETS / "textures" / "item" / "zelda" / "pot.png"
    tex.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(img, "RGBA").save(tex)
    composite("zelda_pot", layers)
    print(f"pot : {strips} bandes de {len(segs)} faces, texture {W}x{H}, {misses} texels sans touche")
    return layers


# ------------------------------------------------------------------------------------------------- apercu

def model_triangles(layers):
    """Les triangles d'un modele composite tel que Minecraft le pose (contexte fixed), en blocs, avec leurs UV."""
    tris, uvs, texs, normals = [], [], [], []
    for layer in layers:
        model = json.loads((ASSETS / "models" / (layer.split(":")[-1] + ".json")).read_text(encoding="utf-8"))
        disp = model["display"]["fixed"]
        rx, ry_, rz = (math.radians(a) for a in disp["rotation"])
        rd = rot_x(rx) @ rot_y(ry_) @ rot_z(rz)
        t = np.array(disp["translation"], float) / 16
        sc = np.array(disp["scale"], float)
        tex_name = model["textures"]["t"].split(":")[-1]
        for el in model["elements"]:
            m, origin = element_rotation(el.get("rotation"))
            for face, f in el["faces"].items():
                corners = face_points(el["from"], el["to"], face, np.array([0, 1, 1, 0.0]), np.array([0, 0, 1, 1.0]))
                corners = (corners - origin) @ m.T + origin
                q = corners / 16 - 0.5
                p = t + (q * sc) @ rd.T
                u0, v0, u1, v1 = (x / 16 for x in f["uv"])
                uv = np.array([[u0, v0], [u1, v0], [u1, v1], [u0, v1]])
                normal = rd @ (m @ np.array(FACE_NORMAL[face], float))
                for a, b, c in ((0, 1, 2), (0, 2, 3)):
                    tris.append(p[[a, b, c]])
                    uvs.append(uv[[a, b, c]])
                    texs.append(tex_name)
                    normals.append(normal)
    return np.array(tris), np.array(uvs), texs, np.array(normals)


def render_model(layers, size=360, yaw=30.0, pitch=25.0, bg=(52, 56, 66)):
    tris, uvs, texs, normals = model_triangles(layers)
    images = {}
    for name in set(texs):
        images[name] = np.asarray(Image.open(ASSETS / "textures" / (name + ".png")).convert("RGBA"), float) / 255
    r = rot_x(math.radians(pitch)) @ rot_y(math.radians(yaw))
    p = tris @ r.T
    lo, hi = p.reshape(-1, 3).min(0), p.reshape(-1, 3).max(0)
    span = max(hi[0] - lo[0], hi[1] - lo[1]) * 1.15
    k = size / span
    c = (lo + hi) / 2
    img = np.zeros((size, size, 3)) + np.array(bg) / 255
    zb = np.full((size, size), -1e9)
    # lumiere des objets dans le monde (Minecraft) : deux directions fixes
    l0 = np.array([0.2, 1.0, -0.7]); l0 /= np.linalg.norm(l0)
    l1 = np.array([-0.2, 1.0, 0.7]); l1 /= np.linalg.norm(l1)
    for tri, uv, name, n in zip(tris, uvs, texs, normals):
        if (r @ n)[2] <= 0:      # face de dos : Minecraft ne la dessine pas
            continue
        light = min(1.0, (max(0, n @ l0) + max(0, n @ l1)) * 0.6 + 0.4)
        q = tri @ r.T
        xs = (q[:, 0] - c[0]) * k + size / 2
        ys = size / 2 - (q[:, 1] - c[1]) * k
        x0, x1 = max(0, int(xs.min())), min(size - 1, int(xs.max()) + 1)
        y0, y1 = max(0, int(ys.min())), min(size - 1, int(ys.max()) + 1)
        if x0 > x1 or y0 > y1:
            continue
        X, Y = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        d = (ys[1] - ys[2]) * (xs[0] - xs[2]) + (xs[2] - xs[1]) * (ys[0] - ys[2])
        if abs(d) < 1e-12:
            continue
        w0 = ((ys[1] - ys[2]) * (X - xs[2]) + (xs[2] - xs[1]) * (Y - ys[2])) / d
        w1 = ((ys[2] - ys[0]) * (X - xs[2]) + (xs[0] - xs[2]) * (Y - ys[2])) / d
        w2 = 1 - w0 - w1
        m = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
        z = w0 * q[0, 2] + w1 * q[1, 2] + w2 * q[2, 2]
        sub = zb[y0:y1 + 1, x0:x1 + 1]
        m &= z > sub
        if not m.any():
            continue
        tex = images[name]
        u = w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]
        v = w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]
        tx = np.clip((u * tex.shape[1]).astype(int), 0, tex.shape[1] - 1)
        ty = np.clip((v * tex.shape[0]).astype(int), 0, tex.shape[0] - 1)
        col = tex[ty, tx]
        m &= col[..., 3] > 0.1
        reg = img[y0:y1 + 1, x0:x1 + 1]
        reg[m] = col[..., :3][m] * light
        sub[m] = z[m]
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))


def main() -> int:
    strips = POT_STRIPS
    if "--bandes" in sys.argv:
        strips = int(sys.argv[sys.argv.index("--bandes") + 1])
    for need in (SRC / "rubis" / "scene.gltf", SRC / "pot" / "scene.gltf"):
        if not need.is_file():
            print(f"Manque {need.relative_to(ROOT)} (modeles prives, a deposer a la main).")
            return 1
    rupee = build_rupee()
    pot = build_pot(strips)
    if "--apercu" in sys.argv:
        PREVIEW.mkdir(parents=True, exist_ok=True)
        views = [render_model(rupee, yaw=y, pitch=p) for y, p in ((0, 0), (40, 15), (90, 0))]
        views += [render_model(pot, yaw=y, pitch=p) for y, p in ((0, 10), (120, 35))]
        sheet = Image.new("RGB", (360 * len(views), 360))
        for i, v in enumerate(views):
            sheet.paste(v, (360 * i, 0))
        sheet.save(PREVIEW / "apercu.png")
        print(f"apercu : {(PREVIEW / 'apercu.png').relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
