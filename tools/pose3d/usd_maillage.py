"""Sort le maillage d'un fichier USD (ou USDZ) dans un JSON neutre.

    python usd_maillage.py <modele.usdz | scene.usdc> <sortie.json> [texture de couleur a extraire]

Points dans le repere du monde (transformations appliquees), triangles, normales, UV et
chemin de la texture de couleur. Un seul maillage attendu. Demande usd-core
(pip install usd-core, dans un environnement virtuel).
"""
import json
import sys
import zipfile
from pxr import Usd, UsdGeom, UsdShade

st = Usd.Stage.Open(sys.argv[1])
maillages = [p for p in st.Traverse() if p.IsA(UsdGeom.Mesh)]
assert len(maillages) == 1, len(maillages)
p = maillages[0]
m = UsdGeom.Mesh(p)
mat = UsdGeom.Xformable(p).ComputeLocalToWorldTransform(Usd.TimeCode.Default())
pts = [tuple(mat.Transform(v)) for v in m.GetPointsAttr().Get()]
fc = list(m.GetFaceVertexCountsAttr().Get())
fi = list(m.GetFaceVertexIndicesAttr().Get())
assert set(fc) == {3}
tris = [fi[i:i + 3] for i in range(0, len(fi), 3)]
normales, interp_n = m.GetNormalsAttr().Get(), m.GetNormalsInterpolation()
pv = UsdGeom.PrimvarsAPI(p).GetPrimvar("st0")
uv, interp_uv, idx_uv = pv.Get(), pv.GetInterpolation(), pv.GetIndices()
texture = None
for q in st.Traverse():
    if q.IsA(UsdShade.Shader) and q.GetName() == "tex_base":
        texture = UsdShade.Shader(q).GetInput("file").Get().path
sortie = {
    "orientation": str(m.GetOrientationAttr().Get()),
    "points": [[float(c) for c in v] for v in pts],
    "triangles": tris,
    "normales": [[float(c) for c in mat.TransformDir(n)] for n in normales] if normales else None,
    "interp_normales": interp_n,
    "uv": [[float(c) for c in t] for t in uv] if uv else None,
    "interp_uv": interp_uv,
    "indices_uv": list(idx_uv) if idx_uv else None,
    "texture": texture,
}
json.dump(sortie, open(sys.argv[2], "w"))
if len(sys.argv) > 3 and texture and zipfile.is_zipfile(sys.argv[1]):
    membre = texture.split("[")[-1].rstrip("]")          # chemin a l'interieur de l'archive
    open(sys.argv[3], "wb").write(zipfile.ZipFile(sys.argv[1]).read(membre))
xs, ys, zs = zip(*sortie["points"])
print("points", len(pts), "triangles", len(tris), "| normales", len(normales) if normales else 0, interp_n, "| uv", len(uv) if uv else 0, interp_uv, "indices", len(idx_uv) if idx_uv else 0, "| texture", texture)
print("boite x %.3f..%.3f  y %.3f..%.3f  z %.3f..%.3f" % (min(xs), max(xs), min(ys), max(ys), min(zs), max(zs)), "| orientation", sortie["orientation"])
