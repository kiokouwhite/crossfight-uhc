#!/usr/bin/env python3
"""Dessine l'habillage des tableaux d'énigmes des Échos : une police d'images par lieu (dessins originaux, pack public).

Usage : python3 tools/build_enigmes_themes.py

La quête d'un Écho tire partout ses trois énigmes dans la même réserve ; seul l'habillage change d'un lieu à l'autre.
Chaque lieu dessine ses tableaux à l'allure du jeu dont il vient (ses couleurs, ses formes, ses motifs), sans en
reprendre ni logo, ni interface, ni personnage. Les couleurs sont celles de game/PuzzleTheme.java.

Écrit, dans resourcepack/assets/crossfight/ : font/enigme_<lieu>.json et textures/font/enigme_<lieu>_*.png :
  - une fenêtre par taille de tableau (game/Panel.java : THEMED_WINDOWS, même ordre), à 32 points par bloc ;
  - une case presque blanche (le plugin la teinte à la couleur voulue) ;
  - un panneau au fond du lieu (PuzzleTheme : plate), carré, et à leurs proportions ceux qui ne le sont pas
    (Panel.THEMED_PLATES, même ordre) : un panneau étiré aurait des bords épais d'un côté ;
  - un curseur (sa pointe au point (6, 1)), trois orbes (la source du circuit, une lampe éteinte, une lampe
    allumée), et des bandeaux de titre à six largeurs (Panel.THEMED_BANNERS, même ordre).
Toutes les images sont opaques (ou vides) : le jeu ne trie pas les affichages, une image transparente trouerait
celles qui sont derrière elle.
"""
import json
import math
import random
import sys
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
PACK = ROOT / "resourcepack" / "assets" / "crossfight"
# les tailles des tableaux, en blocs (les memes, dans le meme ordre, que Panel.THEMED_WINDOWS)
SIZES = [(5.0, 3.2), (3.6, 3.6), (4.4, 3.5), (5.0, 3.7), (5.2, 3.6)]
# les panneaux qui ne sont pas carres (Panel.THEMED_PLATES) : les jouets, l'encre, les poupees, les cloches, Qui est-ce ?
PLATES = [(3.32, 2.24), (3.02, 2.18), (3.14, 2.26), (4.6, 1.02), (4.9, 0.7)]
DENSITY = 32
BANNERS = [64, 96, 128, 160, 192, 224]
CLEAR = (0, 0, 0, 0)


def rgb(v):
    return ((v >> 16) & 255, (v >> 8) & 255, v & 255, 255)


def grey(v):
    return (v, v, v, 255)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


# ---------------------------------------------------------------- les formes : des ensembles de points

def area(w, h, inside):
    return {(x, y) for y in range(h) for x in range(w) if inside(x, y)}


def erode(s):
    return {(x, y) for x, y in s if (x - 1, y) in s and (x + 1, y) in s and (x, y - 1) in s and (x, y + 1) in s}


def grow(s, n=1):
    for _ in range(n):
        s = s | {(x + dx, y + dy) for x, y in s for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))}
    return s


def layers(shape, n):
    """Les n anneaux d'une forme, du bord vers l'intérieur (chacun avec la forme dont il est le bord), et ce qui reste."""
    rings, shapes = [], []
    for _ in range(n):
        inner = erode(shape)
        rings.append(shape - inner)
        shapes.append(shape)
        shape = inner
    return rings, shapes, shape


def bevel(ring, shape, hi, lo, mid=None):
    """Un anneau en relief : clair là où il regarde en haut ou à gauche, sombre en bas ou à droite."""
    out = {}
    for x, y in ring:
        up = (x, y - 1) not in shape or (x - 1, y) not in shape
        down = (x, y + 1) not in shape or (x + 1, y) not in shape
        out[(x, y)] = (mid or hi) if up and down else hi if up else lo
    return out


def chamfered(x0, y0, x1, y1, tl=0, tr=0, br=0, bl=0):
    """Un rectangle aux coins coupés en biais (de tant de points chacun)."""
    return lambda x, y: (x0 <= x <= x1 and y0 <= y <= y1 and x - x0 + y - y0 >= tl and x1 - x + y - y0 >= tr
                         and x1 - x + y1 - y >= br and x - x0 + y1 - y >= bl)


def rounded(x0, y0, x1, y1, r):
    """Un rectangle aux coins arrondis (rayon r, en points)."""
    def inside(x, y):
        if not (x0 <= x <= x1 and y0 <= y <= y1):
            return False
        cx = min(max(x + 0.5, x0 + r), x1 + 1 - r)
        cy = min(max(y + 0.5, y0 + r), y1 + 1 - r)
        return (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= (r - 0.3) ** 2
    return inside


def disc(cx, cy, r):
    return lambda x, y: (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r


def diamond(cx, cy, r):
    return lambda x, y: abs(x + 0.5 - cx) + abs(y + 0.5 - cy) <= r


def hexagon(cx, cy, r):
    """Un hexagone a plat (rayon r jusqu'aux pointes de gauche et de droite)."""
    return lambda x, y: abs(y + 0.5 - cy) <= 0.866 * r and 1.732 * abs(x + 0.5 - cx) + abs(y + 0.5 - cy) <= 1.732 * r


def poly(w, h, pts):
    m = Image.new("1", (w, h), 0)
    ImageDraw.Draw(m).polygon(pts, fill=1)
    return {(x, y) for y in range(h) for x in range(w) if m.getpixel((x, y))}


def leaf(cx, cy, angle, length, width):
    """Une feuille (une ellipse) centrée en (cx, cy), couchée selon angle (degrés) : chaque point, et de quel côté de sa nervure."""
    t = math.radians(angle)
    c, s = math.cos(t), math.sin(t)
    out, r = {}, int(length) + 2
    for y in range(int(cy) - r, int(cy) + r + 1):
        for x in range(int(cx) - r, int(cx) + r + 1):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            u, v = dx * c + dy * s, -dx * s + dy * c
            if (u / (length / 2)) ** 2 + (v / (width / 2)) ** 2 <= 1:
                out[(x, y)] = v
    return out


def flower(cx, cy, petal, dist, core, n=5, turn=-90):
    """Une fleur vue de face : ses pétales (n disques autour du cœur) et son cœur."""
    petals, centre, r = set(), set(), int(dist + petal) + 2
    for y in range(int(cy) - r, int(cy) + r + 1):
        for x in range(int(cx) - r, int(cx) + r + 1):
            px, py = x + 0.5, y + 0.5
            if (px - cx) ** 2 + (py - cy) ** 2 <= core * core:
                centre.add((x, y))
            elif any((px - cx - dist * math.cos(math.radians(turn + 360 * k / n))) ** 2
                     + (py - cy - dist * math.sin(math.radians(turn + 360 * k / n))) ** 2 <= petal * petal for k in range(n)):
                petals.add((x, y))
    return petals, centre


def noise(seed, cell):
    """Un bruit doux (des valeurs au hasard tous les `cell` points, lissées entre elles), le même à chaque fois."""
    def g(i, j):
        return random.Random(f"{seed}:{i}:{j}").random()

    def at(x, y):
        fx, fy = x / cell, y / cell
        i, j = math.floor(fx), math.floor(fy)
        tx, ty = fx - i, fy - j
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        a = g(i, j) * (1 - tx) + g(i + 1, j) * tx
        b = g(i, j + 1) * (1 - tx) + g(i + 1, j + 1) * tx
        return a * (1 - ty) + b * ty
    return at


class Art:
    """Une image qu'on peint point par point."""

    def __init__(self, w, h):
        self.im = Image.new("RGBA", (w, h), CLEAR)
        self.w, self.h = w, h
        self.px = self.im.load()

    def put(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[x, y] = c

    def at(self, x, y):
        return self.px[x, y] if 0 <= x < self.w and 0 <= y < self.h else CLEAR

    def paint(self, pts, c=None):
        """Des points d'une couleur, ou d'une couleur chacun (un dict), ou de celle que donne c(x, y)."""
        if isinstance(pts, dict):
            for (x, y), col in pts.items():
                self.put(x, y, col)
        elif callable(c):
            for x, y in pts:
                self.put(x, y, c(x, y))
        else:
            for x, y in pts:
                self.put(x, y, c)

    def sprite(self, x0, y0, rows, palette, fx=False, fy=False):
        h, w = len(rows), len(rows[0])
        for j in range(h):
            for i in range(w):
                ch = rows[h - 1 - j if fy else j][w - 1 - i if fx else i]
                if ch in palette:
                    self.put(x0 + i, y0 + j, palette[ch])


def checker(a, b):
    return lambda x, y: a if (x + y) % 2 == 0 else b


def facets(cx, cy, light, base, dark):
    """Une pierre taillée vue de face : sa face en haut à gauche claire, en bas à droite sombre."""
    def col(x, y):
        left, top = x + 0.5 < cx, y + 0.5 < cy
        return light if left and top else dark if not left and not top else base
    return col


# ---------------------------------------------------------------- les lieux

class CentralTown:
    """Central Town (Hyper Light Drifter) : nuit indigo, liseré cyan aux coins coupés, éclats magenta, pixels nets."""
    id = "central_town"
    INK, WIN, CYAN, MAG = rgb(0x0B0716), rgb(0x1B1430), rgb(0x27E0D8), rgb(0xFF4F8B)
    PINK, DEEP, PLATE, DARK = rgb(0xFF9AD0), rgb(0x150F27), rgb(0x2A2148), rgb(0x241C40)
    MINT, BAD, LINE = rgb(0x7DFFB0), rgb(0x8A2A55), rgb(0x241B42)
    GEM = ["...o...", "..oMo..", ".oMPMo.", "oMPWPMo", ".oMPMo.", "..oMo..", "...o..."]

    def gem(self):
        return {"o": self.INK, "M": self.MAG, "P": self.PINK, "W": grey(255)}

    def window(self, w, h):
        a = Art(w, h)
        shape = area(w, h, chamfered(0, 0, w - 1, h - 1, 6, 6, 6, 6))
        ring, _, core = layers(shape, 6)
        for k, c in enumerate((self.INK, self.CYAN, rgb(0x100B20), self.PLATE, self.DEEP)):
            a.paint(ring[k], c)
        a.paint(ring[5], checker(self.DEEP, self.WIN))
        a.paint(core, self.WIN)
        # les coins coupes en magenta, et au milieu du haut et du bas un ergot : le liseré double, borne de magenta
        for x, y in ring[1]:
            if (x < 9 or x > w - 10) and (y < 9 or y > h - 10):
                a.put(x, y, self.MAG)
        for x, y in ring[2] | ring[3]:
            if abs(x + 0.5 - w / 2) <= 16 and (y < 5 or y > h - 6):
                a.put(x, y, self.CYAN if (x, y) in ring[2] else self.INK)
        for y in (1, 2, h - 3, h - 2):
            for x in (w // 2 - 17, w // 2 + 16):
                a.put(x, y, self.MAG)
        # un eclat a mi-hauteur de chaque cote
        a.sprite(-2, h // 2 - 3, self.GEM, self.gem())
        a.sprite(w - 5, h // 2 - 3, self.GEM, self.gem())
        # des traits fins en biais dans deux coins, a peine plus clairs que le fond
        for k in range(3):
            for i in range(5 + 2 * k):
                a.put(8 + i, 12 + 2 * k - i, self.LINE)
                a.put(w - 9 - i, h - 13 - 2 * k + i, self.LINE)
        return a.im

    def tile(self):
        a = Art(16, 16)
        shape = area(16, 16, chamfered(0, 0, 15, 15, 3, 0, 3, 0))
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], grey(100))
        a.paint(bevel(ring[1], shapes[1], grey(255), grey(186), grey(228)))
        a.paint(core, grey(228))
        return a.im

    def plate(self, w, h):
        a = Art(w, h)
        shape = area(w, h, chamfered(0, 0, w - 1, h - 1, 3, 3, 3, 3))
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], self.INK)
        a.paint(bevel(ring[1], shapes[1], rgb(0x3B2F66), rgb(0x211A3B)))
        a.paint(core, self.PLATE)
        for x, y in ring[0]:
            if (x < 4 or x > w - 5) and (y < 4 or y > h - 5):
                a.put(x, y, rgb(0x1F9C96))
        return a.im

    def pointer(self):
        a = Art(16, 16)
        body = poly(16, 16, [(6, 1), (10, 8), (6, 13), (2, 8)])
        a.paint(grow(body) - body, self.INK)
        a.paint(body, lambda x, y: rgb(0xB4FFFA) if x < 6 else grey(255) if x == 6 and y < 8 else self.CYAN if x == 6 else rgb(0x169C97))
        for p in ((6, 11), (6, 12), (5, 12), (7, 12), (6, 13)):
            a.put(*p, self.MAG)
        return a.im

    def orb(self, kind):
        a = Art(48, 48)
        d = lambda r: area(48, 48, diamond(24, 24, r))
        if kind == 2:
            a.paint(d(23) - d(21), self.CYAN)
        a.paint(d(21) - d(19), self.INK)
        body = d(19)
        if kind == 0:
            a.paint(body, facets(24, 24, rgb(0xFF8DB6), self.MAG, rgb(0xC23468)))
            a.paint(d(11) - d(9), self.INK)
            a.paint(d(9), facets(24, 24, rgb(0xA8FFFA), self.CYAN, rgb(0x169C97)))
            a.paint(d(3), grey(255))
        elif kind == 1:
            a.paint(body, self.DARK)
            a.paint(d(16) - d(14), self.BAD)
            a.paint(d(6), rgb(0x3A2F5C))
            a.paint(d(2), self.BAD)
        else:
            a.paint(body, facets(24, 24, rgb(0xC8FFE0), self.MINT, rgb(0x3FCB84)))
            a.paint(d(10), rgb(0xE8FFF2))
            a.paint(d(4), grey(255))
            for x, y in ((5, 5), (42, 5), (5, 42), (42, 42)):
                a.paint({(x, y), (x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)}, self.CYAN)
        return a.im

    def banner(self, w):
        a = Art(w, 16)
        shape = area(w, 16, chamfered(0, 0, w - 1, 15, 6, 6, 6, 6))
        ring, _, core = layers(shape, 2)
        a.paint(ring[0], self.INK)
        a.paint(ring[1], self.CYAN)
        a.paint(core, self.DARK)
        a.sprite(3, 4, self.GEM, self.gem())
        a.sprite(w - 10, 4, self.GEM, self.gem())
        return a.im


class Pearl:
    """Pearl (Valorant) : ardoise bleu nuit, traits fins blanc cassé, coins taillés en biais, touches de rouge vif."""
    id = "pearl"
    INK, WIN, WHITE, RED = rgb(0x0A121A), rgb(0x0F1923), rgb(0xECE8E1), rgb(0xFF4655)
    STEEL, PLATE, SLATE, DARK = rgb(0x5D6F80), rgb(0x1B2733), rgb(0x3D5163), rgb(0x17222C)
    TEAL, MINT, BAD, HATCH = rgb(0x49D8C8), rgb(0x4DE3B0), rgb(0x7A2A33), rgb(0x17232F)

    def window(self, w, h):
        a = Art(w, h)
        shape = area(w, h, chamfered(0, 0, w - 1, h - 1, 10, 0, 10, 0))
        ring, _, core = layers(shape, 3)
        a.paint(ring[0], self.STEEL)
        a.paint(ring[1], self.INK)
        a.paint(ring[2], rgb(0x0C151E))
        a.paint(core, self.WIN)
        # les coupes en biais en blanc casse, des equerres blanches aux deux autres coins, deux traits rouges
        for x, y in ring[0]:
            if x + y < 12 or (w - 1 - x) + (h - 1 - y) < 12:
                a.put(x, y, self.WHITE)
        for i in range(14):
            for t in range(2):
                a.put(w - 1 - i, t, self.WHITE)
                a.put(w - 1 - t, i, self.WHITE)
                a.put(i, h - 1 - t, self.WHITE)
                a.put(t, h - 1 - i, self.WHITE)
        for x in range(14, 30):
            for t in range(2):
                a.put(x, t, self.RED)
                a.put(w - 1 - x, h - 1 - t, self.RED)
        # des hachures dans deux coins, a peine plus claires que le fond
        for k in range(4):
            for i in range(7):
                a.put(6 + 3 * k + i, h - 7 - i, self.HATCH)
                a.put(w - 7 - 3 * k - i, 6 + i, self.HATCH)
        return a.im

    def tile(self):
        a = Art(16, 16)
        shape = area(16, 16, chamfered(0, 0, 15, 15, 0, 4, 0, 0))
        ring, _, core = layers(shape, 1)
        a.paint(ring[0], grey(255))
        a.paint(core, grey(212))
        for x in (2, 3, 4):
            a.put(x, 13, grey(255))
        return a.im

    def plate(self, w, h):
        a = Art(w, h)
        shape = area(w, h, chamfered(0, 0, w - 1, h - 1, 4, 0, 4, 0))
        ring, _, core = layers(shape, 1)
        a.paint(ring[0], self.SLATE)
        a.paint(core, self.PLATE)
        for i in range(5):
            a.put(w - 1 - i, 0, self.WHITE)
            a.put(w - 1, i, self.WHITE)
            a.put(i, h - 1, self.WHITE)
            a.put(0, h - 1 - i, self.WHITE)
        return a.im

    def pointer(self):
        a = Art(16, 16)
        body = poly(16, 16, [(6, 1), (11, 12), (6, 9), (1, 12)])
        a.paint(grow(body) - body, self.INK)
        a.paint(body, lambda x, y: self.WHITE if x <= 6 else self.RED)
        return a.im

    def orb(self, kind):
        a = Art(48, 48)
        hx = lambda r: area(48, 48, hexagon(24, 24, r))
        if kind == 2:
            a.paint(hx(24) - hx(22.5), self.WHITE)
        a.paint(hx(22) - hx(19.5), self.INK)
        body = hx(19.5)
        if kind == 0:
            a.paint(body, lambda x, y: rgb(0x8FEDE3) if y < 24 else rgb(0x2E9C91) if x >= 24 else self.TEAL)
            a.paint(hx(9.5) - hx(7.5), self.INK)
            a.paint(hx(7.5), self.WHITE)
            a.paint(hx(3.5), self.TEAL)
        elif kind == 1:
            a.paint(body, self.DARK)
            a.paint(hx(17) - hx(15), self.BAD)
            a.paint(hx(6), self.SLATE)
        else:
            a.paint(body, lambda x, y: rgb(0xA6F5D8) if y < 24 else rgb(0x2FB587) if x >= 24 else self.MINT)
            a.paint(hx(9), rgb(0xD6FFF0))
            a.paint(hx(4), grey(255))
        return a.im

    def banner(self, w):
        a = Art(w, 16)
        shape = area(w, 16, lambda x, y: (15 - y) // 2 <= x <= w - 1 - y // 2)
        a.paint(shape, lambda x, y: rgb(0xB9B4AA) if y >= 14 else self.RED if x < (15 - y) // 2 + 4 else self.WHITE)
        return a.im


class Beacon:
    """Beacon (RWBY) : noir, cadre cramoisi à filet d'or, ornements dorés aux coins, éclats de cristal."""
    id = "beacon"
    INK, WIN, CRIMSON, WINE = rgb(0x060506), rgb(0x121012), rgb(0xB3122E), rgb(0x7E0D22)
    GOLD, GOLD_D, GOLD_L, RED = rgb(0xE8C547), rgb(0xA8862A), rgb(0xFFF1A8), rgb(0xE0263F)
    WHITE, PLATE, DARK, BAD, DEEP = rgb(0xF2F2F2), rgb(0x1E1A1D), rgb(0x1A1518), rgb(0x5C1622), rgb(0x0C0A0C)
    CORNER = ["....o....", "...oGo...", "..oGgGo..", ".oGgRgGo.", "oGgRRRgGo", ".oGgRgGo.", "..oGgGo..", "...oGo...", "....o...."]
    STUD = [".ooo.", "oGGGo", "oGRgo", "oGggo", ".ooo."]

    def gold(self):
        return {"o": self.INK, "G": self.GOLD, "g": self.GOLD_D, "R": self.RED}

    def window(self, w, h):
        a = Art(w, h)
        shape = area(w, h, lambda x, y: True)
        ring, _, core = layers(shape, 6)
        for k, c in enumerate((self.INK, self.CRIMSON, self.WINE, self.INK, self.WIN)):
            a.paint(ring[k], c)
        a.paint(ring[5], checker(self.DEEP, self.WIN))
        a.paint(core, self.WIN)
        # un filet d'or le long des coins, un ornement d'or a chaque coin, et au milieu du haut et du bas
        for x, y in ring[4]:
            if (x < 20 or x > w - 21) and (y < 20 or y > h - 21):
                a.put(x, y, self.GOLD_D)
        for x, y in ((0, 0), (w - 9, 0), (0, h - 9), (w - 9, h - 9)):
            a.sprite(x, y, self.CORNER, self.gold())
        for x in range(w // 2 - 10, w // 2 + 10):
            a.put(x, 2, self.GOLD_D)
            a.put(x, h - 3, self.GOLD_D)
        a.sprite(w // 2 - 2, 0, self.STUD, self.gold())
        a.sprite(w // 2 - 2, h - 5, self.STUD, self.gold())
        return a.im

    def tile(self):
        a = Art(16, 16)
        shape = area(16, 16, chamfered(0, 0, 15, 15, 1, 1, 1, 1))
        ring, _, core = layers(shape, 3)
        a.paint(ring[0], grey(92))
        a.paint(ring[1], grey(255))
        a.paint(ring[2], grey(198))
        a.paint(core, grey(230))
        return a.im

    def plate(self, w, h):
        a = Art(w, h)
        ring, _, core = layers(area(w, h, lambda x, y: True), 2)
        a.paint(ring[0], self.INK)
        a.paint(ring[1], self.WINE)
        a.paint(core, self.PLATE)
        for x, y in ((0, 0), (w - 2, 0), (0, h - 2), (w - 2, h - 2)):
            a.paint({(x, y), (x + 1, y), (x, y + 1), (x + 1, y + 1)}, self.GOLD)
        return a.im

    def pointer(self):
        a = Art(16, 16)
        blade = {(6, 1)} | {(x, y) for y in range(2, 10) for x in (5, 6, 7)}
        guard = {(x, 10) for x in range(2, 11)}
        grip = {(6, 11), (6, 12)}
        pommel = {(5, 13), (6, 13), (7, 13)}
        whole = blade | guard | grip | pommel
        a.paint(grow(whole) - whole, self.INK)
        a.paint(blade, lambda x, y: grey(255) if x <= 5 or y == 1 else rgb(0xD9D9E2) if x == 6 else rgb(0x9C9CAD))
        a.paint(guard, lambda x, y: self.GOLD_D if x in (2, 10) else self.GOLD)
        a.paint(grip, self.CRIMSON)
        a.paint(pommel, self.GOLD)
        return a.im

    def orb(self, kind):
        a = Art(48, 48)
        body = poly(48, 48, [(24, 3), (36, 14), (36, 33), (24, 44), (12, 33), (12, 14)])
        light, base, dark, top = {
            0: (grey(255), rgb(0xE4E4EC), rgb(0xA9A9BA), grey(255)),
            1: (rgb(0x7A2030), self.BAD, rgb(0x3A0D16), rgb(0x8E2A3C)),
            2: (self.GOLD_L, self.GOLD, rgb(0xB08E2A), rgb(0xFFF8D6)),
        }[kind]
        a.paint(grow(body, 2) - body, self.INK)
        a.paint(body, lambda x, y: top if y < 15 and 19 <= x <= 28 else light if x < 19 else dark if x > 28 else base)
        # les aretes du cristal
        for y in range(15, 33):
            a.put(18, y, mix(light, base, 0.5))
            a.put(29, y, mix(dark, base, 0.5))
        if kind == 1:
            a.paint({(24, y) for y in range(17, 31)}, rgb(0x3A0D16))
        if kind == 2:
            for x, y in ((6, 8), (41, 12), (6, 38), (42, 40)):
                a.paint({(x, y), (x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)}, self.GOLD)
        return a.im

    def banner(self, w):
        a = Art(w, 16)
        # les queues du ruban, de chaque cote, entaillees en V
        tails = area(w, 16, lambda x, y: 3 <= y <= 12 and (x < 10 or x > w - 11) and min(x, w - 1 - x) >= 4 - abs(y + 0.5 - 8))
        a.paint(grow(tails) - tails, self.INK)
        a.paint(tails, lambda x, y: self.CRIMSON if y < 8 else self.WINE)
        band = area(w, 16, lambda x, y: 1 <= y <= 14 and 6 <= x <= w - 7)
        ring, _, core = layers(band, 2)
        a.paint(ring[0], self.INK)
        a.paint(ring[1], self.GOLD)
        a.paint(core, self.DARK)
        return a.im


class Forest:
    """Forest of Hope (Pikmin) : crème, bordure de feuilles, fleurs rouges, jaunes et bleues, formes rondes."""
    id = "forest_of_hope"
    INK, WIN, LEAF, LEAF_L, LEAF_D = rgb(0x2E5A1C), rgb(0xF4EFD8), rgb(0x4F8A32), rgb(0x7DBA52), rgb(0x3D6E26)
    CREAM_D, PLATE, RED, BLUE, YELLOW = rgb(0xE9E2C6), rgb(0xE3DCB8), rgb(0xE8452C), rgb(0x2F7FD8), rgb(0xF2C84B)
    ORANGE, BROWN, BROWN_D, WOOD, VEIN = rgb(0xFF8A3D), rgb(0x8C6A45), rgb(0x5A4128), rgb(0xE8CF9A), rgb(0xB5DE8A)

    def leaves(self, a, pts):
        """Une feuille (leaf()), cernée de vert sombre sauf sur les feuilles déjà posées."""
        body = set(pts)
        a.paint({p for p in grow(body) - body if a.at(*p) not in (self.LEAF, self.LEAF_L, self.LEAF_D, self.VEIN)}, self.INK)
        a.paint(body, lambda x, y: self.LEAF_L if pts[(x, y)] < -0.6 else self.LEAF_D if pts[(x, y)] > 0.6 else self.VEIN)

    def bloom(self, a, cx, cy, petal, heart):
        petals, centre = flower(cx, cy, 1.5, 2.1, 1.0)
        whole = petals | centre
        a.paint(grow(whole) - whole, self.INK)
        a.paint(petals, petal)
        a.paint(centre, heart)

    def corner(self, a, x, y, sx, sy, petal, heart):
        """Un bouquet a un coin : deux feuilles le long des bords, une fleur sur le coin (sx, sy : vers l'interieur)."""
        self.leaves(a, leaf(x + sx * 12, y + sy * 3.5, 8 * sx * sy, 11, 4.4))
        self.leaves(a, leaf(x + sx * 3.5, y + sy * 12, 90 - 8 * sx * sy, 11, 4.4))
        self.bloom(a, x + sx * 5.5, y + sy * 5.5, petal, heart)

    def window(self, w, h):
        a = Art(w, h)
        shape = area(w, h, rounded(0, 0, w - 1, h - 1, 7))
        ring, _, core = layers(shape, 6)
        for k, c in enumerate((self.INK, self.LEAF_L, self.LEAF, self.LEAF_D, self.CREAM_D)):
            a.paint(ring[k], c)
        a.paint(ring[5], checker(self.CREAM_D, self.WIN))
        a.paint(core, self.WIN)
        # la bordure feuillue : des touches plus claires et plus sombres
        n = noise("foret-bord", 3)
        for x, y in ring[1] | ring[2]:
            v = n(x, y)
            if v > 0.68:
                a.put(x, y, self.LEAF_L)
            elif v < 0.3:
                a.put(x, y, self.LEAF_D)
        self.corner(a, 0, 0, 1, 1, self.RED, self.YELLOW)
        self.corner(a, w, 0, -1, 1, self.BLUE, self.YELLOW)
        self.corner(a, 0, h, 1, -1, self.YELLOW, self.ORANGE)
        self.corner(a, w, h, -1, -1, self.RED, self.YELLOW)
        return a.im

    def tile(self):
        a = Art(16, 16)
        shape = area(16, 16, rounded(0, 0, 15, 15, 4))
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], grey(150))
        a.paint(bevel(ring[1], shapes[1], grey(255), grey(206), grey(240)))
        a.paint(core, grey(238))
        for p in ((3, 3), (4, 3), (3, 4)):
            a.put(*p, grey(255))
        return a.im

    def plate(self, w, h):
        a = Art(w, h)
        shape = area(w, h, rounded(0, 0, w - 1, h - 1, 4))
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], rgb(0xB3A77C))
        a.paint(bevel(ring[1], shapes[1], rgb(0xF0EAD0), rgb(0xD1C9A0), self.PLATE))
        a.paint(core, self.PLATE)
        return a.im

    def pointer(self):
        a = Art(16, 16)
        rows = {1: (6, 6), 2: (5, 7), 3: (5, 7), 4: (4, 8), 5: (4, 8), 6: (3, 9), 7: (3, 9), 8: (3, 9), 9: (4, 8), 10: (4, 8), 11: (5, 7), 12: (6, 6)}
        body = {(x, y) for y, (x0, x1) in rows.items() for x in range(x0, x1 + 1)}
        stem = {(6, 13), (7, 14)}
        a.paint(grow(body | stem) - body - stem, self.INK)
        a.paint(body, lambda x, y: self.VEIN if x == 6 else rgb(0x8ED061) if x < 6 else self.LEAF)
        a.paint(stem, rgb(0x6B4A2B))
        return a.im

    def orb(self, kind):
        a = Art(48, 48)
        if kind == 0:
            # une baie bleue, une feuille sur le dessus
            berry = area(48, 48, disc(24, 27, 16))
            a.paint(grow(berry, 2) - berry, rgb(0x173F6B))
            a.paint(berry, lambda x, y: rgb(0x225FA6) if (x + 0.5 - 20) ** 2 + (y + 0.5 - 23) ** 2 > 15.5 ** 2 else self.BLUE)
            a.paint(area(48, 48, disc(19, 21, 4.5)), rgb(0x8CC2F5))
            a.paint(area(48, 48, disc(18, 20, 1.8)), grey(255))
            self.leaves(a, leaf(30, 9, -30, 14, 6))
            a.paint({(24, 9), (24, 10), (25, 8)}, rgb(0x6B4A2B))
        elif kind == 1:
            # un bouton ferme, brun, dans son calice vert
            bud = area(48, 48, disc(24, 27, 11)) | poly(48, 48, [(24, 6), (33, 24), (15, 24)])
            a.paint(grow(bud, 2) - bud, rgb(0x3F2D1A))
            a.paint(bud, lambda x, y: rgb(0xA88560) if x < 22 else rgb(0x6E5233) if x > 27 else self.BROWN)
            for ang, cx in ((-60, 18), (-90, 24), (-120, 30)):
                self.leaves(a, leaf(cx, 37, ang, 13, 6))
            a.paint({(x, y) for x in (23, 24) for y in range(42, 47)}, self.LEAF_D)
        else:
            # une fleur jaune ouverte
            petals, centre = flower(24, 24, 8.5, 12, 7)
            a.paint(grow(petals | centre, 2) - petals - centre, rgb(0x7A5A0A))
            a.paint(petals, lambda x, y: rgb(0xFFE58A) if (x + 0.5 - 24) ** 2 + (y + 0.5 - 24) ** 2 < 13 ** 2 else self.YELLOW)
            a.paint(centre, lambda x, y: rgb(0xD9662A) if (x + 0.5 - 24) ** 2 + (y + 0.5 - 24) ** 2 > 5 ** 2 else self.ORANGE)
            for p in ((22, 22), (26, 23), (24, 26)):
                a.put(*p, rgb(0xFFC27A))
        return a.im

    def banner(self, w):
        a = Art(w, 16)
        shape = area(w, 16, rounded(0, 1, w - 1, 14, 4))
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], self.BROWN_D)
        a.paint(bevel(ring[1], shapes[1], rgb(0xF6E6BE), rgb(0xCDAF77), self.WOOD))
        a.paint(core, self.WOOD)
        rnd = random.Random(f"foret-bandeau-{w}")
        for y in (5, 9, 11):
            x = rnd.randrange(4, 12)
            while x < w - 6:
                n = rnd.randrange(6, 18)
                for i in range(x, min(x + n, w - 5)):
                    a.put(i, y, rgb(0xDEC28A))
                x += n + rnd.randrange(8, 20)
        for sx, x in ((1, 2), (-1, w - 3)):
            self.leaves(a, leaf(x + sx * 1.5, 3.5, -35 * sx, 7, 3.2))
        return a.im


class Laputa:
    """Laputa (Le Château dans le ciel) : ciel pâle et nuages, pierre usée gagnée par la mousse, runes de cristal bleu."""
    id = "laputa"
    INK, SKY, CLOUD, CLOUD_L, CLOUD_D = rgb(0x4A4740), rgb(0xCFE6F2), rgb(0xE2F0F7), rgb(0xF0F8FC), rgb(0xD6EAF4)
    STONES = [rgb(0x8E897A), rgb(0x969181), rgb(0x878273), rgb(0x9C9786)]
    MORTAR, STONE_D = rgb(0x6C685B), rgb(0x76715F)
    MOSS, MOSS_L, MOSS_D = rgb(0x5D7D3A), rgb(0x7E9E4E), rgb(0x45602B)
    CRYSTAL, CRYSTAL_L, CRYSTAL_D, GLOW, DEEP = rgb(0x4FD7FF), rgb(0xC8F4FF), rgb(0x2EA0D0), rgb(0x2EC5FF), rgb(0x1A4C66)
    PLATE = rgb(0xB9D6E6)
    RUNE = [".X.", "X.X", ".X.", ".X.", "XXX", ".X."]
    CHIPS = ((0, 0), (1, 0), (0, 1))

    def chipped(self, w, h, big=False):
        cut = set()
        for x, y in self.CHIPS + (((2, 0), (0, 2)) if big else ()):
            cut |= {(x, y), (w - 1 - x, y), (x, h - 1 - y), (w - 1 - x, h - 1 - y)}
        return area(w, h, lambda x, y: (x, y) not in cut)

    def cloud(self, a, x0, y0, flip=False):
        blobs = [(5, 7, 4), (11, 5, 5.2), (18, 5.5, 4.6), (24, 7.5, 3.4)]
        pts = {(x, y) for x in range(30) for y in range(11)
               if y <= 9 and any((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r for cx, cy, r in blobs)}
        for x, y in pts:
            c = self.CLOUD_L if (x, y - 1) not in pts else self.CLOUD_D if y == 9 else self.CLOUD
            a.put(x0 + (29 - x if flip else x), y0 + y, c)

    def window(self, w, h):
        a = Art(w, h)
        ring, _, core = layers(self.chipped(w, h, True), 4)
        a.paint(ring[0], self.INK)
        a.paint(core, self.SKY)
        # la pierre, par blocs : un joint tous les 12 points le long de chaque bord, un coin d'un seul bloc
        for x, y in ring[1] | ring[2] | ring[3]:
            edges = {"haut": y, "bas": h - 1 - y, "gauche": x, "droite": w - 1 - x}
            if (x < 5 or x > w - 6) and (y < 5 or y > h - 6):
                edge, t = "coin" + str(x < 5) + str(y < 5), 1
            else:
                edge = min(edges, key=edges.get)
                t = (x if edge in ("haut", "bas") else y) + {"haut": 0, "bas": 6, "gauche": 3, "droite": 9}[edge]
            block = self.STONES[int(random.Random(f"laputa:{edge}:{t // 12}").random() * 4)]
            if (x, y) in ring[3]:
                c = self.STONE_D
            elif t % 12 == 0:
                c = self.MORTAR
            elif (x, y) in ring[1] and edge in ("haut", "gauche"):
                c = mix(block, grey(255), 0.18)
            else:
                c = block
            a.put(x, y, c)
        # la mousse : sur le bord du bas, le bas des cotes et les coins du haut, debordant un peu sur le ciel
        n = noise("laputa-mousse", 5)
        frame = ring[1] | ring[2] | ring[3]
        for x, y in frame | {p for p in core if p[1] >= h - 6}:
            low = y > h - 6 or ((x < 4 or x > w - 5) and y > h * 0.55)
            top = y < 5 and (x < 22 or x > w - 23)
            if not (low or top):
                continue
            v = n(x, y) + (0.12 if low else 0)
            if (x, y) in core and v < 0.86:
                continue
            if v > 0.78:
                a.put(x, y, self.MOSS_L)
            elif v > 0.64:
                a.put(x, y, self.MOSS)
            elif v > 0.58:
                a.put(x, y, self.MOSS_D)
        # une rune de cristal a mi-hauteur de chaque cote, une clef de voute au milieu du haut
        for x0 in (0, w - 3):
            for j, row in enumerate(self.RUNE):
                for i, ch in enumerate(row):
                    if ch == "X":
                        a.put(x0 + i, h // 2 - 3 + j, self.GLOW if j % 2 else self.CRYSTAL_L)
        for x in range(w // 2 - 7, w // 2 + 7):
            for y in (1, 2, 3):
                a.put(x, y, self.MORTAR if x in (w // 2 - 7, w // 2 + 6) else mix(self.STONES[3], grey(255), 0.25 if y == 1 else 0.1))
        a.paint({(w // 2 - 1, 2), (w // 2, 2)}, self.CRYSTAL)
        a.paint({(w // 2 - 1, 1), (w // 2, 1)}, self.CRYSTAL_L)
        self.cloud(a, 8, 8)
        self.cloud(a, w - 38, 10, True)
        return a.im

    def tile(self):
        a = Art(16, 16)
        shape = self.chipped(16, 16)
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], grey(132))
        a.paint(bevel(ring[1], shapes[1], grey(250), grey(198), grey(226)))
        a.paint(core, grey(226))
        rnd = random.Random("laputa-case")
        inner = sorted(core)
        for k in range(14):
            a.put(*rnd.choice(inner), grey(210) if k < 8 else grey(242))
        return a.im

    def plate(self, w, h):
        a = Art(w, h)
        shape = self.chipped(w, h)
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], rgb(0x7F8C93))
        a.paint(bevel(ring[1], shapes[1], rgb(0xD0E5F0), rgb(0xA3C1D1), self.PLATE))
        a.paint(core, self.PLATE)
        return a.im

    def pointer(self):
        a = Art(16, 16)
        rows = {1: (6, 6), 2: (5, 7), 3: (5, 7), 4: (4, 8), 5: (4, 8), 6: (4, 8), 7: (4, 8), 8: (4, 8), 9: (4, 8), 10: (4, 8), 11: (5, 7), 12: (6, 6)}
        body = {(x, y) for y, (x0, x1) in rows.items() for x in range(x0, x1 + 1)}
        a.paint(grow(body) - body, self.DEEP)
        a.paint(body, lambda x, y: self.CRYSTAL_L if x < 6 else self.CRYSTAL if x == 6 else self.CRYSTAL_D)
        return a.im

    def orb(self, kind):
        a = Art(48, 48)
        ball = area(48, 48, disc(24, 24, 18))
        if kind == 0:
            # une pierre moussue, un cristal bleu en son coeur
            a.paint(grow(ball, 2) - ball, rgb(0x3E4A2A))
            n = noise("laputa-orbe", 4)
            a.paint(ball, lambda x, y: (self.MOSS_L if n(x, y) > 0.6 else self.MOSS) if y < 24 - 6 * n(x, y + 7)
                    else rgb(0x8A9178) if (x + 0.5 - 20) ** 2 + (y + 0.5 - 20) ** 2 < 15 ** 2 else rgb(0x6E7660))
            gem = area(48, 48, diamond(24, 25, 8))
            a.paint(grow(gem) - gem, self.DEEP)
            a.paint(gem, facets(24, 25, self.CRYSTAL_L, self.CRYSTAL, self.CRYSTAL_D))
        elif kind == 1:
            # une pierre grise, une rune eteinte
            a.paint(grow(ball, 2) - ball, rgb(0x3F3A32))
            a.paint(ball, lambda x, y: rgb(0x93887A) if (x + 0.5 - 19) ** 2 + (y + 0.5 - 19) ** 2 < 11 ** 2
                    else rgb(0x645A4C) if (x + 0.5 - 20) ** 2 + (y + 0.5 - 20) ** 2 > 16.5 ** 2 else rgb(0x7A6F60))
            rune = area(48, 48, diamond(24, 24, 6)) - area(48, 48, diamond(24, 24, 4))
            a.paint(rune, rgb(0x52493D))
            a.paint({(30 + i, 12 + i // 2) for i in range(6)} | {(13 + i // 2, 32 + i) for i in range(5)}, rgb(0x52493D))
        else:
            # un cristal qui brille
            a.paint(area(48, 48, disc(24, 24, 23)) - area(48, 48, disc(24, 24, 20.5)), rgb(0xBFF0FF))
            a.paint(area(48, 48, disc(24, 24, 20.5)) - ball, self.DEEP)
            a.paint(ball, lambda x, y: self.CRYSTAL_L if (x + 0.5 - 18) ** 2 + (y + 0.5 - 18) ** 2 < 8 ** 2
                    else self.CRYSTAL_D if (x + 0.5 - 22) ** 2 + (y + 0.5 - 22) ** 2 > 16 ** 2 else self.CRYSTAL)
            a.paint(area(48, 48, diamond(24, 24, 5)), grey(255))
        return a.im

    def banner(self, w):
        a = Art(w, 16)
        shape = self.chipped(w, 16)
        ring, shapes, core = layers(shape, 2)
        a.paint(ring[0], rgb(0x6E6A5D))
        a.paint(bevel(ring[1], shapes[1], rgb(0xEDE9DC), rgb(0xC4BFAE), rgb(0xDCD7C6)))
        a.paint(core, rgb(0xDCD7C6))
        for x in (4, w - 5):
            a.paint({(x, 7), (x, 8)}, self.GLOW)
            a.paint({(x, 6), (x, 9)}, self.CRYSTAL_L)
        a.paint({(1, 13), (2, 13), (3, 13), (1, 12), (2, 14), (3, 14), (4, 14)}, self.MOSS)
        a.paint({(2, 12), (1, 11), (4, 13)}, self.MOSS_L)
        a.paint({(w - 2, 2), (w - 3, 1), (w - 4, 1), (w - 2, 3)}, self.MOSS)
        return a.im

class Mondstadt:
    """Mondstadt (Genshin Impact) : murs blancs, toits bleu ardoise, filets d'or, et le vent : tourbillons vert d'eau, aigrettes de pissenlit."""
    id = "mondstadt"
    INK, PAPER = rgb(0x2B3548), rgb(0xF4F0E4)
    ROOF, ROOF_L, ROOF_D = rgb(0x3E6A8A), rgb(0x5A89A8), rgb(0x2D4F69)
    GOLD, GOLD_L, GOLD_D = rgb(0xD9B45A), rgb(0xF2D88A), rgb(0xA8862F)
    WIND, WIND_L, WIND_D = rgb(0x4FC9A8), rgb(0xA8F0DA), rgb(0x2E8F78)
    PLATE = rgb(0xE6DFC9)

    def shape(self, w, h, r=4):
        return area(w, h, rounded(0, 0, w - 1, h - 1, r))

    def swirl(self, a, cx, cy, r, turns=1.6, flip=False, c=None):
        """Un tourbillon de vent : une spirale qui s'ouvre, de son coeur vers son bout."""
        n = int(60 * turns)
        for k in range(n):
            t = k / n
            ang = (1 if not flip else -1) * t * turns * 2 * math.pi
            rr = 1 + (r - 1) * t
            x, y = cx + rr * math.cos(ang), cy + rr * math.sin(ang)
            a.put(int(x), int(y), c or (self.WIND_L if t < 0.35 else self.WIND if t < 0.75 else self.WIND_D))

    def seed(self, a, cx, cy, s=1):
        """Une aigrette de pissenlit : une tige, et un bouquet de fils au bout."""
        for k in range(4 * s):
            a.put(cx, cy + 1 + k, self.GOLD_D)
        for ang in range(-150, -20, 26):
            for d in range(1, 3 * s + 1):
                a.put(round(cx + d * math.cos(math.radians(ang))), round(cy + d * math.sin(math.radians(ang))), self.WIND_L if d < 3 * s else grey(255))

    def window(self, w, h):
        a = Art(w, h)
        ring, shapes, core = layers(self.shape(w, h, 6), 6)
        a.paint(ring[0], self.INK)
        a.paint(bevel(ring[1], shapes[1], self.GOLD_L, self.GOLD_D, self.GOLD))
        # les tuiles du toit, en ecailles : une rangee tous les 2 points, decalee d'une demi-tuile
        for x, y in ring[2] | ring[3] | ring[4]:
            row = y // 2 if y < h // 2 else (h - 1 - y) // 2
            u = (x + 3 * (row % 2)) % 6
            a.put(x, y, self.ROOF_L if u == 0 else self.ROOF_D if u == 5 else self.ROOF)
        a.paint(ring[5], self.GOLD_D)
        a.paint(core, self.PAPER)
        # un tourbillon de vent dans chaque coin, des aigrettes qui s'envolent
        for fx, fy in ((0, 0), (1, 0), (0, 1), (1, 1)):
            cx, cy = (w - 15 if fx else 14), (h - 15 if fy else 14)
            self.swirl(a, cx, cy, 6, flip=bool(fx) != bool(fy))
        for x, y in ((w // 2 - 30, h - 13), (w // 2 - 18, h - 15), (w // 2 + 24, h - 13)):
            self.seed(a, x, y)
        # la clef du haut : un medaillon d'or, une aigrette au milieu
        for x in range(w // 2 - 9, w // 2 + 9):
            for y in range(0, 7):
                if abs(x + 0.5 - w // 2) + y * 0.6 < 10:
                    a.put(x, y, self.INK if y == 0 or abs(x + 0.5 - w // 2) + y * 0.6 > 8.8 else self.GOLD if y > 1 else self.GOLD_L)
        a.paint(area(w, 9, disc(w // 2, 4, 2.2)), self.WIND)
        a.put(w // 2 - 1, 3, self.WIND_L)
        return a.im

    def tile(self):
        a = Art(16, 16)
        ring, shapes, core = layers(self.shape(16, 16, 3), 2)
        a.paint(ring[0], grey(120))
        a.paint(bevel(ring[1], shapes[1], grey(252), grey(200), grey(228)))
        a.paint(core, grey(232))
        return a.im

    def plate(self, w, h):
        a = Art(w, h)
        ring, shapes, core = layers(self.shape(w, h, 3), 3)
        a.paint(ring[0], self.ROOF_D)
        a.paint(bevel(ring[1], shapes[1], self.GOLD_L, self.GOLD_D, self.GOLD))
        a.paint(ring[2], rgb(0xD3CAB0))
        a.paint(core, self.PLATE)
        return a.im

    def pointer(self):
        # une plume, la pointe en (6, 1)
        a = Art(16, 16)
        vane = {(x, y) for y in range(1, 13) for x in range(16) if abs(x - 6 - (y - 1) * 0.25) <= min(y - 0.5, 13 - y, 3.2) * 0.75}
        a.paint(grow(vane) - vane, self.INK)
        a.paint(vane, lambda x, y: self.WIND_L if x < 6 + (y - 1) * 0.25 else self.WIND)
        a.paint({(round(6 + (y - 1) * 0.25), y) for y in range(2, 15)}, self.GOLD_L)
        return a.im

    def orb(self, kind):
        a = Art(48, 48)
        ball = area(48, 48, disc(24, 24, 18))
        if kind == 0:
            # la source : une bille de vent, un tourbillon blanc dedans
            a.paint(grow(ball, 2) - ball, self.ROOF_D)
            a.paint(ball, lambda x, y: self.WIND_L if (x + 0.5 - 18) ** 2 + (y + 0.5 - 18) ** 2 < 9 ** 2
                    else self.WIND_D if (x + 0.5 - 22) ** 2 + (y + 0.5 - 22) ** 2 > 16 ** 2 else self.WIND)
            for k in range(160):
                t = k / 160
                ang, rr = t * 3.2 * math.pi, 1.5 + 12 * t
                for d in (0, 0.6):
                    a.put(int(24 + (rr + d) * math.cos(ang)), int(24 + (rr + d) * math.sin(ang)), grey(255))
        elif kind == 1:
            # une lampe eteinte : un pissenlit ferme, gris
            a.paint(grow(ball, 2) - ball, rgb(0x3A3F48))
            a.paint(ball, lambda x, y: rgb(0x9AA0A6) if (x + 0.5 - 19) ** 2 + (y + 0.5 - 19) ** 2 < 11 ** 2
                    else rgb(0x5E646C) if (x + 0.5 - 20) ** 2 + (y + 0.5 - 20) ** 2 > 16.5 ** 2 else rgb(0x7A8088))
            for ang in range(0, 360, 30):
                for d in range(4, 10):
                    a.put(round(24 + d * math.cos(math.radians(ang))), round(24 + d * math.sin(math.radians(ang))), rgb(0x5A6068))
        else:
            # une lampe allumee : une aigrette de pissenlit qui brille dans le vent
            a.paint(area(48, 48, disc(24, 24, 23)) - area(48, 48, disc(24, 24, 20.5)), self.WIND_L)
            a.paint(area(48, 48, disc(24, 24, 20.5)) - ball, self.WIND_D)
            a.paint(ball, lambda x, y: self.WIND if (x + 0.5 - 24) ** 2 + (y + 0.5 - 24) ** 2 > 12 ** 2 else rgb(0x7FDCC2))
            for ang in range(0, 360, 20):
                for d in range(3, 15):
                    a.put(round(24 + d * math.cos(math.radians(ang))), round(24 + d * math.sin(math.radians(ang))), grey(255) if d > 11 else rgb(0xE8FFF8))
            a.paint(area(48, 48, disc(24, 24, 3)), self.GOLD_L)
        return a.im

    def banner(self, w):
        a = Art(w, 16)
        ring, shapes, core = layers(self.shape(w, 16, 3), 3)
        a.paint(ring[0], self.INK)
        a.paint(bevel(ring[1], shapes[1], self.GOLD_L, self.GOLD_D, self.GOLD))
        a.paint(ring[2], rgb(0xE0D4B0))
        a.paint(core, rgb(0xF4EDDA))
        for x in (5, w - 6):
            a.paint(area(w, 16, diamond(x + 0.5, 8, 2.6)), self.ROOF)
            a.put(x, 8, self.WIND_L)
        return a.im


class Chromapolis:
    """Chromapolis : asphalte de nuit, liseré orange fluo, éclaboussures d'encre orange, violette et vert citron, gouttes qui coulent."""
    id = "chromapolis"
    INK, ASPHALT, ASPHALT_L = rgb(0x120F1A), rgb(0x1E1A2A), rgb(0x231F31)
    ORANGE, ORANGE_L, ORANGE_D = rgb(0xFF7A1A), rgb(0xFFB066), rgb(0xC2520A)
    PURPLE, PURPLE_L, PURPLE_D = rgb(0x8A3CF0), rgb(0xB88AFF), rgb(0x5A1FB0)
    LIME, LIME_L, LIME_D = rgb(0xC6F23A), rgb(0xE6FF9A), rgb(0x8AB51A)
    PLATE = rgb(0x2A2438)

    def shape(self, w, h, r=4):
        return area(w, h, rounded(0, 0, w - 1, h - 1, r))

    def splat(self, w, h, cx, cy, r, seed):
        """Une éclaboussure d'encre : une tache aux bords bosselés, et quelques gouttes projetées autour."""
        rnd = random.Random(f"chromapolis:{seed}")
        bumps = [(rnd.uniform(0, 2 * math.pi), rnd.uniform(0.25, 0.55) * r) for _ in range(7)]
        pts = set()
        for y in range(int(cy - 2 * r) - 2, int(cy + 2 * r) + 3):
            for x in range(int(cx - 2 * r) - 2, int(cx + 2 * r) + 3):
                if not (0 <= x < w and 0 <= y < h):
                    continue
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                ang, d = math.atan2(dy, dx), math.hypot(dx, dy)
                edge = r * (1 + 0.12 * math.sin(5 * ang + seed))
                for a0, s in bumps:
                    edge += s * max(0.0, math.cos(ang - a0)) ** 8
                if d <= edge:
                    pts.add((x, y))
        for _ in range(5):
            a0, d0, s = rnd.uniform(0, 2 * math.pi), rnd.uniform(1.5, 2.1) * r, rnd.uniform(0.9, 1.9)
            pts |= area(w, h, disc(cx + d0 * math.cos(a0), cy + d0 * math.sin(a0), s))
        return pts

    def blot(self, a, pts, light, base, dark):
        """Une tache d'encre luisante : un bord sombre en bas à droite, un reflet en haut à gauche."""
        inner = erode(pts)
        a.paint(pts - inner, lambda x, y: dark if (x + 1, y + 1) not in pts else base)
        a.paint(inner, base)
        xs = [x for x, _ in pts]
        ys = [y for _, y in pts]
        hx, hy = min(xs) + (max(xs) - min(xs)) * 0.32, min(ys) + (max(ys) - min(ys)) * 0.3
        a.paint({p for p in inner if (p[0] + 0.5 - hx) ** 2 + (p[1] + 0.5 - hy) ** 2 < 2.2 ** 2}, light)

    def drip(self, a, x, y0, n, c, light, dark):
        """Une coulure qui descend du haut : un filet de deux points, et une goutte ronde au bout."""
        drop = area(a.w, a.h, disc(x + 1, y0 + n + 1.5, 2.3))
        a.paint(grow(drop) - drop, self.INK)
        for y in range(y0, y0 + n):
            a.put(x, y, c)
            a.put(x + 1, y, dark)
        a.paint(drop, lambda p, q: light if p <= x and q <= y0 + n + 1 else dark if p > x + 1 and q > y0 + n + 1 else c)

    def window(self, w, h):
        a = Art(w, h)
        ring, shapes, core = layers(self.shape(w, h, 5), 5)
        a.paint(ring[0], self.INK)
        a.paint(bevel(ring[1], shapes[1], self.ORANGE_L, self.ORANGE_D, self.ORANGE))
        a.paint(ring[2], self.INK)
        # le bitume : un grain a peine visible, et des bandes de passage pieton en biais le long du bas
        grain = noise("chromapolis", 5)
        a.paint(ring[3] | ring[4] | core, lambda x, y: self.ASPHALT_L if grain(x, y) > 0.66 else self.ASPHALT)
        for x, y in ring[3] | ring[4]:
            if y > h // 2 and ((x + y) // 4) % 2 == 0:
                a.put(x, y, rgb(0x3A3448))
        # deux grandes eclaboussures dans les coins opposes, une petite verte, et l'encre qui coule du haut
        self.blot(a, self.splat(w, h, 10, 10, 9, 1) & shapes[1], self.ORANGE_L, self.ORANGE, self.ORANGE_D)
        self.blot(a, self.splat(w, h, w - 11, h - 11, 9, 2) & shapes[1], self.PURPLE_L, self.PURPLE, self.PURPLE_D)
        self.blot(a, self.splat(w, h, w - 13, 11, 4.5, 3) & shapes[1], self.LIME_L, self.LIME, self.LIME_D)
        for x, n in ((w // 2 - 24, 6), (w // 2 - 15, 11), (w // 2 + 10, 7), (w // 2 + 25, 4)):
            self.drip(a, x, 1, n, self.ORANGE, self.ORANGE_L, self.ORANGE_D)
        return a.im

    def tile(self):
        a = Art(16, 16)
        ring, shapes, core = layers(self.shape(16, 16, 4), 2)
        a.paint(ring[0], grey(96))
        a.paint(bevel(ring[1], shapes[1], grey(255), grey(186), grey(226)))
        a.paint(core, grey(230))
        return a.im

    def plate(self, w, h):
        a = Art(w, h)
        ring, shapes, core = layers(self.shape(w, h, 3), 3)
        a.paint(ring[0], self.INK)
        a.paint(bevel(ring[1], shapes[1], self.PURPLE_L, self.PURPLE_D, self.PURPLE))
        a.paint(ring[2], rgb(0x1A1624))
        a.paint(core, self.PLATE)
        # une goutte de vert citron dans le coin du haut a gauche
        a.paint({(3, 3), (4, 3), (3, 4)}, self.LIME)
        return a.im

    def pointer(self):
        # une goutte d'encre, la pointe en (6, 1)
        a = Art(16, 16)
        body = {(x, y) for y in range(1, 15) for x in range(16)
                if (y < 9 and abs(x + 0.5 - 6.5) <= (y - 0.5) * 0.55) or (x + 0.5 - 6.5) ** 2 + (y + 0.5 - 10) ** 2 <= 4.2 ** 2}
        a.paint(grow(body) - body, self.INK)
        a.paint(body, lambda x, y: self.ORANGE_L if x < 6 and y < 11 else self.ORANGE_D if x > 7 and y > 9 else self.ORANGE)
        a.paint({(5, 9), (5, 10), (4, 10)}, grey(255))
        return a.im

    def orb(self, kind):
        a = Art(48, 48)
        ball = area(48, 48, disc(24, 24, 18))
        if kind == 0:
            # la source : une bille d'encre orange, luisante
            a.paint(grow(ball, 2) - ball, self.INK)
            a.paint(ball, lambda x, y: self.ORANGE_L if (x + 0.5 - 18) ** 2 + (y + 0.5 - 18) ** 2 < 8 ** 2
                    else self.ORANGE_D if (x + 0.5 - 22) ** 2 + (y + 0.5 - 22) ** 2 > 16 ** 2 else self.ORANGE)
            a.paint(area(48, 48, disc(16, 16, 3)), grey(255))
            a.paint(area(48, 48, disc(31, 30, 4.5)), self.PURPLE)
        elif kind == 1:
            # une lampe eteinte : une bille grise et terne, son reflet eteint
            a.paint(grow(ball, 2) - ball, rgb(0x2E2A38))
            a.paint(ball, lambda x, y: rgb(0x8A8496) if (x + 0.5 - 19) ** 2 + (y + 0.5 - 19) ** 2 < 11 ** 2
                    else rgb(0x4E4858) if (x + 0.5 - 20) ** 2 + (y + 0.5 - 20) ** 2 > 16.5 ** 2 else rgb(0x6A6476))
            a.paint(area(48, 48, disc(17, 17, 2.5)), rgb(0xA6A0B0))
        else:
            # une lampe allumee : une bille de vert citron, un halo, et des gouttes qui en jaillissent
            a.paint(area(48, 48, disc(24, 24, 22.5)) - area(48, 48, disc(24, 24, 20.5)), self.LIME_L)
            a.paint(area(48, 48, disc(24, 24, 20.5)) - ball, self.LIME_D)
            a.paint(ball, lambda x, y: self.LIME_L if (x + 0.5 - 19) ** 2 + (y + 0.5 - 19) ** 2 < 9 ** 2
                    else self.LIME_D if (x + 0.5 - 22) ** 2 + (y + 0.5 - 22) ** 2 > 16 ** 2 else self.LIME)
            a.paint(area(48, 48, disc(17, 17, 3)), grey(255))
            for x, y in ((4, 9), (43, 7), (5, 40), (42, 41), (24, 2)):
                a.paint(area(48, 48, disc(x, y, 1.6)), self.LIME)
        return a.im

    def banner(self, w):
        a = Art(w, 16)
        ring, shapes, core = layers(self.shape(w, 16, 3), 2)
        a.paint(ring[0], self.INK)
        a.paint(bevel(ring[1], shapes[1], self.ORANGE_L, self.ORANGE_D, self.ORANGE))
        a.paint(core, self.ASPHALT)
        self.blot(a, self.splat(w, 16, 6, 8, 3, 21) & core, self.ORANGE_L, self.ORANGE, self.ORANGE_D)
        self.blot(a, self.splat(w, 16, w - 7, 8, 3, 22) & core, self.PURPLE_L, self.PURPLE, self.PURPLE_D)
        return a.im


STYLES = [CentralTown(), Pearl(), Beacon(), Forest(), Laputa(), Mondstadt(), Chromapolis()]


def build(style):
    out = PACK / "textures" / "font"
    out.mkdir(parents=True, exist_ok=True)
    providers = []

    def add(name, im, height, cp):
        assert set(im.getchannel("A").tobytes()) <= {0, 255}, f"{style.id} {name} : des points a demi transparents"
        im.save(out / f"enigme_{style.id}_{name}.png", optimize=True)
        providers.append({"type": "bitmap", "file": f"crossfight:font/enigme_{style.id}_{name}.png", "height": height, "ascent": height, "chars": [chr(cp)]})

    for k, (w, h) in enumerate(SIZES):
        pw, ph = round(w * DENSITY), round(h * DENSITY)
        add(f"fenetre_{k}", style.window(pw, ph), ph, 0xE600 + k)
    add("case", style.tile(), 16, 0xE610)
    add("panneau", style.plate(64, 64), 64, 0xE611)
    add("curseur", style.pointer(), 16, 0xE612)
    for k in range(3):
        add(f"orbe_{k}", style.orb(k), 48, 0xE613 + k)
    for k, w in enumerate(BANNERS):
        add(f"bandeau_{k}", style.banner(w), 16, 0xE620 + k)
    for k, (w, h) in enumerate(PLATES):
        pw, ph = round(w * DENSITY), round(h * DENSITY)
        add(f"cadre_{k}", style.plate(pw, ph), ph, 0xE630 + k)
    fonts = PACK / "font"
    fonts.mkdir(parents=True, exist_ok=True)
    (fonts / f"enigme_{style.id}.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1), encoding="utf-8")
    return len(providers)


def main():
    for style in STYLES:
        print(f"enigme_{style.id}.json :", build(style), "images")
    return 0


if __name__ == "__main__":
    sys.exit(main())
