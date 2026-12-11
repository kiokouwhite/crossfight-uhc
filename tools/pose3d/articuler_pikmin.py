"""Donne des os et une peau au Red Pikmin de Theo Horla (CC BY 4.0), qui n'en a pas.

    python3 -I articuler_pikmin.py <maillage.json> <sortie.gltf> <uri de la texture> [temoin.gltf]

Le modele reste hors du depot (prive/logos/forest_of_hope/pikmin3d). Les seuils
ci-dessous ont ete mesures sur ce modele-la ; maillage.json vient de usd_maillage.py.

Chaque membre est repere par la distance le long de la surface depuis son bout (main,
pied, pointe de la feuille) : sur un membre fin, cette distance avance comme le long d'un
tube, et une articulation est un seuil sur cette distance, adouci sur une courte bande.
Le temoin colore chaque sommet selon l'os qui le tient le plus.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
import gltf
from maillage import Maillage


def lisse(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


m = Maillage(sys.argv[1])
P = m.ps
X, Y = P[:, 0], P[:, 1]

OS, PASSE = [], {}          # (nom, parent, position) ; nom -> part du sommet situee apres l'articulation


def articulation(nom, parent, passe, bande, position=None):
    """passe : 0..1 par sommet. La position par defaut est le centre de la bande de fondu."""
    if position is None:
        dans = (passe > 0.02) & (passe < 0.98) if bande is None else bande
        position = P[dans].mean(0)
    OS.append((nom, parent, np.asarray(position, float)))
    PASSE[nom] = passe


articulation("corps", None, np.ones(m.ns), None, (0, -1.0, 0))
articulation("tete", "corps", lisse(-0.15, 0.12, Y), None, (0, 0.0, 0))

d = m.geodesique(np.where(X > 1.9)[0])                    # depuis la pointe de la feuille
for nom, parent, a, b in (("tige_1", "tete", 3.12, 3.48), ("tige_2", "tige_1", 2.62, 2.94), ("tige_3", "tige_2", 2.02, 2.34),
                          ("feuille_1", "tige_3", 1.56, 1.86), ("feuille_2", "feuille_1", 0.6, 1.0)):
    articulation(nom, parent, 1 - lisse(a, b, d), (d > a) & (d < b))

for cote, signe in (("g", 1), ("d", -1)):                 # g = la gauche du Pikmin, a droite sur l'image de face
    d = m.geodesique(np.where((signe * X > 0.60) & (Y < -0.78))[0])
    articulation("bras_" + cote, "corps", 1 - lisse(0.44, 0.62, d), (d > 0.40) & (d < 0.60))
    articulation("avant_bras_" + cote, "bras_" + cote, 1 - lisse(0.20, 0.34, d), (d > 0.18) & (d < 0.36))
    d = m.geodesique(np.where((signe * X > 0) & (Y < -1.42))[0])
    articulation("cuisse_" + cote, "corps", 1 - lisse(0.27, 0.42, d), (d > 0.25) & (d < 0.42))

noms = [o[0] for o in OS]
enfants = {n: [o[0] for o in OS if o[1] == n] for n in noms}
W = np.zeros((m.ns, len(OS)))
for i, n in enumerate(noms):
    W[:, i] = PASSE[n] - sum(PASSE[e] for e in enfants[n])
W = np.clip(W, 0, None)
W /= W.sum(1, keepdims=True)

for (n, parent, pos), w in zip(OS, W.T):
    print("%-13s parent %-13s position %6.2f %6.2f %6.2f   sommets tenus %4d (dont entierement %4d)" % (n, parent, *pos, (w > 0.01).sum(), (w > 0.99).sum()))

ordre = np.argsort(-W, axis=1)[:, :4]
poids = np.take_along_axis(W, ordre, axis=1)
poids /= poids.sum(1, keepdims=True)
ordre[poids == 0] = 0
J, Wp = ordre[m.soude], poids[m.soude]
os_ = [(n, p, pos.tolist()) for n, p, pos in OS]
gltf.ecrire(sys.argv[2], m.points, m.normales, m.uv, m.tris, texture=sys.argv[3], os=os_, joints=J, poids=Wp, nom="pikmin")
if len(sys.argv) > 4:
    rng = np.random.default_rng(4)
    teintes = rng.uniform(0.15, 1.0, (len(OS), 3))
    teintes[0] = (0.75, 0.75, 0.75)
    gltf.ecrire(sys.argv[4], m.points, m.normales, None, m.tris, os=os_, joints=J, poids=Wp, nom="pikmin", couleurs=(W @ teintes)[m.soude])
