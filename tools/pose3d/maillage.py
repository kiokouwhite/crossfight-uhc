"""Lecture du maillage neutre, soudure des points et distances le long de la surface."""
import heapq
import json

import numpy as np


class Maillage:
    def __init__(self, chemin):
        m = json.load(open(chemin))
        self.points = np.array(m["points"], float)
        self.normales = np.array(m["normales"], float)
        self.uv = np.array(m["uv"], float)
        self.uv[:, 1] = 1 - self.uv[:, 1]
        self.tris = np.array(m["triangles"], int)
        # Les points doubles des coutures d'UV : memes positions, un seul sommet soude.
        cle = np.round(self.points, 5)
        uniques, self.soude = np.unique(cle, axis=0, return_inverse=True)
        self.soude = self.soude.reshape(-1)
        self.ns = len(uniques)
        self.ps = np.zeros((self.ns, 3))
        self.ps[self.soude] = self.points
        self.voisins = [dict() for _ in range(self.ns)]
        for t in self.soude[self.tris]:
            for a, b in ((t[0], t[1]), (t[1], t[2]), (t[2], t[0])):
                if a != b:
                    d = float(np.linalg.norm(self.ps[a] - self.ps[b]))
                    self.voisins[a][b] = d
                    self.voisins[b][a] = d
        # Les morceaux detaches (les yeux, par exemple).
        self.ile = -np.ones(self.ns, int)
        n = 0
        for s in range(self.ns):
            if self.ile[s] >= 0:
                continue
            pile = [s]
            self.ile[s] = n
            while pile:
                a = pile.pop()
                for b in self.voisins[a]:
                    if self.ile[b] < 0:
                        self.ile[b] = n
                        pile.append(b)
            n += 1
        self.n_iles = n

    def geodesique(self, graines, dans=None):
        """Distance le long des aretes depuis un ou plusieurs sommets soudes."""
        d = np.full(self.ns, np.inf)
        tas = []
        for g in np.atleast_1d(graines):
            d[g] = 0.0
            tas.append((0.0, int(g)))
        heapq.heapify(tas)
        while tas:
            da, a = heapq.heappop(tas)
            if da > d[a]:
                continue
            for b, l in self.voisins[a].items():
                if dans is not None and not dans[b]:
                    continue
                if da + l < d[b]:
                    d[b] = da + l
                    heapq.heappush(tas, (da + l, b))
        return d
