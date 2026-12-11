"""Un pantin a peau et a os, ecrit a la main en glTF, pour essayer pose.js sans modele.

    python3 -I pantin.py <sortie.gltf>

Chaque membre est une boite de quatre etages attachee a deux os (haut et bas), toutes
dans un seul maillage a peau : c'est le cas le plus proche d'un personnage articule.
"""
import base64
import json
import struct
import sys

# os : nom, parent, position de repos (monde), puis les boites : (os, centre, demi-tailles)
OS = [
    ("bassin", None, (0, 1.0, 0)),
    ("torse", "bassin", (0, 1.3, 0)),
    ("tete", "torse", (0, 1.9, 0)),
    ("tige", "tete", (0, 2.4, 0)),
    ("feuille", "tige", (0, 2.9, 0)),
    ("bras_g", "torse", (0.3, 1.75, 0)),
    ("avant_bras_g", "bras_g", (0.75, 1.75, 0)),
    ("bras_d", "torse", (-0.3, 1.75, 0)),
    ("avant_bras_d", "bras_d", (-0.75, 1.75, 0)),
    ("cuisse_g", "bassin", (0.15, 1.0, 0)),
    ("jambe_g", "cuisse_g", (0.15, 0.5, 0)),
    ("cuisse_d", "bassin", (-0.15, 1.0, 0)),
    ("jambe_d", "cuisse_d", (-0.15, 0.5, 0)),
]
BOITES = [
    ("torse", (0, 1.45, 0), (0.28, 0.42, 0.2)),
    ("tete", (0, 2.15, 0), (0.33, 0.28, 0.3)),
    ("tige", (0, 2.65, 0), (0.04, 0.25, 0.04)),
    ("feuille", (0.12, 3.0, 0), (0.2, 0.1, 0.02)),
    ("bras_g", (0.52, 1.75, 0), (0.22, 0.07, 0.07)),
    ("avant_bras_g", (0.98, 1.75, 0), (0.24, 0.07, 0.07)),
    ("bras_d", (-0.52, 1.75, 0), (0.22, 0.07, 0.07)),
    ("avant_bras_d", (-0.98, 1.75, 0), (0.24, 0.07, 0.07)),
    ("cuisse_g", (0.15, 0.75, 0), (0.08, 0.25, 0.08)),
    ("jambe_g", (0.15, 0.25, 0.03), (0.08, 0.25, 0.11)),
    ("cuisse_d", (-0.15, 0.75, 0), (0.08, 0.25, 0.08)),
    ("jambe_d", (-0.15, 0.25, 0.03), (0.08, 0.25, 0.11)),
]
FACES = [  # normale, quatre coins (signes)
    ((1, 0, 0), [(1, -1, 1), (1, -1, -1), (1, 1, -1), (1, 1, 1)]),
    ((-1, 0, 0), [(-1, -1, -1), (-1, -1, 1), (-1, 1, 1), (-1, 1, -1)]),
    ((0, 1, 0), [(-1, 1, 1), (1, 1, 1), (1, 1, -1), (-1, 1, -1)]),
    ((0, -1, 0), [(-1, -1, -1), (1, -1, -1), (1, -1, 1), (-1, -1, 1)]),
    ((0, 0, 1), [(-1, -1, 1), (1, -1, 1), (1, 1, 1), (-1, 1, 1)]),
    ((0, 0, -1), [(1, -1, -1), (-1, -1, -1), (-1, 1, -1), (1, 1, -1)]),
]


def main(sortie):
    noms = [o[0] for o in OS]
    monde = {o[0]: o[2] for o in OS}
    pos, nor, joints, poids, idx = [], [], [], [], []
    for os_, c, d in BOITES:
        j = noms.index(os_)
        for n, coins in FACES:
            base = len(pos)
            for s in coins:
                pos.append(tuple(c[k] + s[k] * d[k] for k in range(3)))
                nor.append(n)
                joints.append((j, 0, 0, 0))
                poids.append((1.0, 0.0, 0.0, 0.0))
            idx += [base, base + 1, base + 2, base, base + 2, base + 3]
    inverses = []
    for nom in noms:
        x, y, z = monde[nom]
        inverses.append((1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, -x, -y, -z, 1))

    morceaux, vues, acces = [], [], []

    def ajoute(donnees, comp, type_, n, cible=None, bornes=None):
        decal = sum(len(m) for m in morceaux)
        morceaux.append(donnees + b"\0" * (-len(donnees) % 4))
        v = {"buffer": 0, "byteOffset": decal, "byteLength": len(donnees)}
        if cible:
            v["target"] = cible
        vues.append(v)
        a = {"bufferView": len(vues) - 1, "componentType": comp, "count": n, "type": type_}
        if bornes:
            a["min"], a["max"] = bornes
        acces.append(a)
        return len(acces) - 1

    plat = lambda l: [x for t in l for x in t]
    a_pos = ajoute(struct.pack("<%df" % (3 * len(pos)), *plat(pos)), 5126, "VEC3", len(pos), 34962,
                   ([min(p[k] for p in pos) for k in range(3)], [max(p[k] for p in pos) for k in range(3)]))
    a_nor = ajoute(struct.pack("<%df" % (3 * len(nor)), *plat(nor)), 5126, "VEC3", len(nor), 34962)
    a_joi = ajoute(struct.pack("<%dH" % (4 * len(joints)), *plat(joints)), 5123, "VEC4", len(joints), 34962)
    a_poi = ajoute(struct.pack("<%df" % (4 * len(poids)), *plat(poids)), 5126, "VEC4", len(poids), 34962)
    a_idx = ajoute(struct.pack("<%dH" % len(idx), *idx), 5123, "SCALAR", len(idx), 34963)
    a_inv = ajoute(struct.pack("<%df" % (16 * len(inverses)), *plat(inverses)), 5126, "MAT4", len(inverses))

    noeuds = []
    for nom, parent, p in OS:
        pp = monde[parent] if parent else (0, 0, 0)
        noeuds.append({"name": nom, "translation": [p[k] - pp[k] for k in range(3)]})
    for i, (nom, parent, _) in enumerate(OS):
        if parent:
            noeuds[noms.index(parent)].setdefault("children", []).append(i)
    noeuds.append({"name": "corps", "mesh": 0, "skin": 0})
    donnees = b"".join(morceaux)
    gltf = {
        "asset": {"version": "2.0", "generator": "pantin.py"},
        "scene": 0,
        "scenes": [{"nodes": [0, len(OS)]}],
        "nodes": noeuds,
        "meshes": [{"primitives": [{"attributes": {"POSITION": a_pos, "NORMAL": a_nor, "JOINTS_0": a_joi, "WEIGHTS_0": a_poi}, "indices": a_idx, "material": 0}]}],
        "materials": [{"name": "rouge", "pbrMetallicRoughness": {"baseColorFactor": [0.86, 0.16, 0.14, 1], "metallicFactor": 0, "roughnessFactor": 0.8}}],
        "skins": [{"joints": list(range(len(OS))), "inverseBindMatrices": a_inv, "skeleton": 0}],
        "accessors": acces,
        "bufferViews": vues,
        "buffers": [{"byteLength": len(donnees), "uri": "data:application/octet-stream;base64," + base64.b64encode(donnees).decode()}],
    }
    with open(sortie, "w") as f:
        json.dump(gltf, f)
    print("%d sommets, %d triangles, %d os" % (len(pos), len(idx) // 3, len(OS)))


if __name__ == "__main__":
    main(sys.argv[1])
