"""Ecriture d'un glTF (un maillage, une texture, une peau facultative) avec numpy."""
import base64
import json
import struct

import numpy as np


def ecrire(sortie, points, normales, uv, triangles, texture=None, os=None, joints=None, poids=None, nom="modele", couleurs=None):
    """os : liste de (nom, parent ou None, position de repos dans le monde).
    joints, poids : tableaux (n, 4) d'indices d'os et de poids par sommet."""
    morceaux, vues, acces = [], [], []

    def ajoute(tab, comp, type_, cible=None, bornes=False):
        donnees = tab.tobytes()
        decal = sum(len(m) for m in morceaux)
        morceaux.append(donnees + b"\0" * (-len(donnees) % 4))
        v = {"buffer": 0, "byteOffset": decal, "byteLength": len(donnees)}
        if cible:
            v["target"] = cible
        vues.append(v)
        a = {"bufferView": len(vues) - 1, "componentType": comp, "count": int(tab.shape[0]), "type": type_}
        if bornes:
            a["min"], a["max"] = tab.min(0).tolist(), tab.max(0).tolist()
        acces.append(a)
        return len(acces) - 1

    attributs = {
        "POSITION": ajoute(np.asarray(points, "<f4"), 5126, "VEC3", 34962, True),
        "NORMAL": ajoute(np.asarray(normales, "<f4"), 5126, "VEC3", 34962),
    }
    if uv is not None:
        attributs["TEXCOORD_0"] = ajoute(np.asarray(uv, "<f4"), 5126, "VEC2", 34962)
    if couleurs is not None:
        attributs["COLOR_0"] = ajoute(np.asarray(couleurs, "<f4"), 5126, "VEC3", 34962)
    if os:
        attributs["JOINTS_0"] = ajoute(np.asarray(joints, "<u2"), 5123, "VEC4", 34962)
        attributs["WEIGHTS_0"] = ajoute(np.asarray(poids, "<f4"), 5126, "VEC4", 34962)
    tri = np.asarray(triangles).reshape(-1)
    a_idx = ajoute(tri.astype("<u4"), 5125, "SCALAR", 34963)

    matiere = {"name": "corps", "pbrMetallicRoughness": {"metallicFactor": 0, "roughnessFactor": 0.75}, "doubleSided": True}
    gltf = {"asset": {"version": "2.0", "generator": "gltf.py"}, "scene": 0}
    if texture:
        matiere["pbrMetallicRoughness"]["baseColorTexture"] = {"index": 0}
        gltf["images"] = [{"uri": texture}]
        gltf["samplers"] = [{"magFilter": 9729, "minFilter": 9987, "wrapS": 10497, "wrapT": 10497}]
        gltf["textures"] = [{"source": 0, "sampler": 0}]
    noeuds = []
    if os:
        noms = [o[0] for o in os]
        monde = {o[0]: np.asarray(o[2], float) for o in os}
        for n, parent, p in os:
            base = monde[parent] if parent else np.zeros(3)
            noeuds.append({"name": n, "translation": (np.asarray(p, float) - base).tolist()})
        for i, (n, parent, _) in enumerate(os):
            if parent:
                noeuds[noms.index(parent)].setdefault("children", []).append(i)
        inv = np.tile(np.eye(4, dtype="<f4"), (len(os), 1, 1))
        for i, n in enumerate(noms):
            inv[i, 3, :3] = -monde[n]          # colonnes d'abord : la translation est la derniere colonne
        a_inv = ajoute(inv.reshape(len(os), 16), 5126, "MAT4")
        racines = [i for i, o in enumerate(os) if o[1] is None]
        noeuds.append({"name": nom, "mesh": 0, "skin": 0})
        gltf["skins"] = [{"joints": list(range(len(os))), "inverseBindMatrices": a_inv, "skeleton": racines[0]}]
        gltf["scenes"] = [{"nodes": racines + [len(os)]}]
    else:
        noeuds.append({"name": nom, "mesh": 0})
        gltf["scenes"] = [{"nodes": [0]}]
    donnees = b"".join(morceaux)
    gltf.update({
        "nodes": noeuds,
        "meshes": [{"primitives": [{"attributes": attributs, "indices": a_idx, "material": 0}]}],
        "materials": [matiere],
        "accessors": acces,
        "bufferViews": vues,
        "buffers": [{"byteLength": len(donnees), "uri": "data:application/octet-stream;base64," + base64.b64encode(donnees).decode()}],
    })
    with open(sortie, "w") as f:
        json.dump(gltf, f)
