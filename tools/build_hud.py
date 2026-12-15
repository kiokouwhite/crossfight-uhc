#!/usr/bin/env python3
"""Les deux « custom HUD » au choix du joueur (/cf hud), dessinés par la barre d'action dans des polices d'images.

Usage :  python3 tools/build_hud.py            puis python3 tools/build_pack.py

Minecraft écrit la barre d'action au-dessus de la hotbar, centrée, après avoir dessiné tout son HUD. Un caractère d'une
police d'images y est posé à une hauteur fixe au-dessus du bas de l'écran (son « ascent ») : en écrivant des images et
des espaces de largeur choisie (même négative), le plugin (hud/CustomHud.java) compose donc un HUD entier, collé à la
hotbar quelle que soit la taille de la fenêtre. Ce script fabrique ces images, 4 fois plus fines qu'un pixel
d'interface (la taille réelle sur un écran 1080p), et la table qui dit au plugin où poser chacune.

La peinture suit la charte graphique : du pixel art sur la grille des icônes de capacité (un pixel du dessin vaut un
demi-pixel d'interface), sans bord lissé ni pixel à moitié transparent, un contour sombre (#181628, jamais du noir),
des aplats à trois tons (un liseré clair du côté de la lumière, la couleur de base, une ombre) et les seules couleurs
de la palette (maquettes/icones/palette_crossfight.hex) : la vie en vert (en rouge quand elle est basse), la faim en
feu, l'armure en acier, l'expérience en foudre, l'air en bleu, l'absorption en or, l'ultime en violet. L'ultime prêt
porte l'étoile blanche à quatre branches des icônes d'ultime.

  custom HUD 1   la tête au milieu ; la vie monte à gauche jusqu'en haut de l'anneau qui l'entoure, la faim en miroir à
                 droite, l'armure au-dessus de la vie, l'air au-dessus de la faim, la barre d'XP à sa place de Minecraft.
                 L'ultime reste sur l'orbe au dragon du coin de l'écran (hud/EffectHud.java).
  custom HUD 2   la tête à gauche dans l'anneau de vie (le haut de la tête dépasse), la vie puis la faim le long du
                 haut, l'armure au milieu, la barre d'XP collée à la hotbar, et à droite l'anneau d'ultime avec la
                 boule dorée de l'orbe au milieu.

Une barre qui se remplit est découpée le long de son tracé en tronçons d'une quinzaine de pixels ; chaque tronçon a une
image par pixel de remplissage. Le plugin écrit les tronçons pleins, puis celui où s'arrête la valeur. Les séparations
entre les cœurs dépendent du nombre de cœurs du personnage : ce sont des images à part, une par position.

Écrit, dans le pack complet seulement (resourcepack-prive/, jamais versionné : les têtes viennent des cartes des
personnages et la boule de l'orbe du pack d'interface acheté) :
  assets/crossfight/font/custom_hud1.json, custom_hud2.json        les deux polices du HUD
  assets/crossfight/font/custom_hud_texte.json, custom_hud_icones.json   le texte et les icônes du jeu, 9 pixels plus haut
                                                                   (les messages de la barre d'action, au-dessus du HUD 1)
  assets/crossfight/textures/font/custom_hud/...                   leurs images
  assets/crossfight/custom_hud.txt                                 l'empreinte de hud.txt : le plugin vérifie que le pack
                                                                   qu'il distribue a bien les images de sa table
Écrit, versionné (des nombres et mes propres dessins) :
  src/main/resources/hud.txt            où poser chaque image (lu par hud/CustomHud.java)
  src/main/resources/hud_largeurs.txt   la largeur des caractères du jeu : le plugin centre lui-même les messages
  dist/CrossfightHud.zip, src/main/resources/hud_pack.zip, hud_pack.sha1
                                        le petit pack envoyé par-dessus l'autre à qui choisit un custom HUD : il vide
                                        les cœurs, l'armure, la faim, l'air, la barre et le niveau d'XP de Minecraft, et
                                        redessine la hotbar. Rien de privé dedans.

tools/hud_vanille.txt (versionné) : les largeurs des caractères de la police par défaut de Minecraft 26.3.
"""
import hashlib
import io
import json
import math
import shutil
import sys
import zipfile
from collections import Counter, deque
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
PRIVE = ROOT / "resourcepack-prive"
NS = "crossfight"
POLICE = str(ROOT / "tools" / "police" / "crossfight_texte.ttf")
TEXTURES = PRIVE / "assets" / NS / "textures"
CARTES = TEXTURES / "font" / "carte"
TETES = TEXTURES / "font" / "tete"
ORBES = TEXTURES / "overlay_ult"
IMAGES = TEXTURES / "font" / "custom_hud"
RES = ROOT / "src" / "main" / "resources"

r = 4                 # pixels d'image par pixel d'interface
G = 2                 # un pixel du dessin : G pixels d'image, soit un demi-pixel d'interface (la finesse des icônes de capacité)
LIGNE = 65            # un caractère d'« ascent » a a son haut à LIGNE + a pixels d'interface au-dessus du bas de l'écran
TUILE = 60            # largeur et hauteur maximales d'une image, en pixels d'interface (une image de police : 256 pixels au plus)
PAS = 16              # longueur d'un tronçon de barre
ESPACE0, ESPACES = 0xE200, 512          # les espaces : le caractère ESPACE0 + d avance de d pixels (de -512 à 512)
HAUSSE = 9            # les messages de la barre d'action montent de 9 pixels au-dessus du HUD 1



def hexa(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)]) / 255


# La charte graphique. Du socle : le contour, le bleu nuit (le fond des jauges), l'encre (les traits des jauges vides)
# et le blanc éclat. De la palette du pixel art : une matière par jauge, en trois tons (sombre, base, clair).
LISERE, RAIL, GRIS, ECLAT = hexa("181628"), hexa("14161f"), hexa("3e426e"), hexa("fafaff")
VIE = [hexa(c) for c in ("2a7030", "58b83c", "b4f078")]             # vert
VIE_BASSE = [hexa(c) for c in ("961e34", "e23e46", "ff9696")]       # rouge
FAIM = [hexa(c) for c in ("c04410", "ff8a1e", "ffd070")]            # feu
ARMURE = [hexa(c) for c in ("5c688a", "92a0bc", "ced8e8")]          # acier
ULTIME = [hexa(c) for c in ("54288c", "9a50e0", "d8a0ff")]          # violet : la couleur de l'ultime
AIR = [hexa(c) for c in ("223c8c", "4070dc", "78b0ff")]             # bleu
OR = [hexa(c) for c in ("d69426", "ffd04a", "fff096")]              # or : l'absorption
XP = [hexa(c) for c in ("2088b0", "58d8f0", "c8f8ff")]              # foudre
NIVEAU = (200, 248, 255)                                            # le chiffre du niveau : le clair de la foudre
SILHOUETTE = (hexa("3c3c50"), hexa("686878"))                       # la tête sans portrait : les deux gris d'ombre

# Sur la carte de chaque personnage (216 x 200) : le milieu du visage et la demi-largeur montrée dans le disque du HUD 2.
# Le HUD 1, dont le disque est plus grand, montre un peu plus large et plus haut.
VISAGES = {
    "arlo": (100, 108, 56), "blake": (118, 112, 52), "byleth": (100, 98, 52), "corrin": (123, 100, 52),
    "eirika": (112, 78, 50), "john": (98, 112, 54), "marth": (98, 95, 52), "remi": (92, 108, 54),
    "ruby": (106, 100, 50), "seraphina": (100, 118, 52), "takumi": (105, 108, 52), "weiss": (105, 108, 52),
    "yang": (95, 100, 52),
}


def couv(d):
    """1 dans une forme dont la distance signée au bord est d (négatif dedans), 0 dehors : pas de bord lissé."""
    return (np.asarray(d) < 0).astype(np.float64)


def capsule(x, y, x0, x1, yc, rayon):
    return np.hypot(x - np.clip(x, x0, x1), y - yc) - rayon


def boite(x, y, x0, x1, yc, demi, rr):
    """Un rectangle aux coins à peine arrondis (rayon rr)."""
    qx = np.abs(x - (x0 + x1) / 2) - ((x1 - x0) / 2 - rr)
    qy = np.abs(y - yc) - (demi - rr)
    return np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - rr


def teinte(t, c):
    """Les trois tons à plat en travers d'une barre (t de -1, côté ombre, à +1, côté lumière) : sur une barre de
    7 pixels d'interface, un pixel de liseré clair, quatre de base, deux d'ombre."""
    t = np.clip(t, -1, 1)[..., None]
    return np.where(t > 0.70, c[2], np.where(t < -0.42, c[0], c[1]))


def etoile(P, cx, cy, rayon):
    """L'étoile à quatre branches des icônes d'ultime (maquettes/icones/bible.html) : son cerne, puis sa forme."""
    dx, dy = np.abs(P.X - cx), np.abs(P.Y - cy)
    forme = (dx <= rayon) & (dy <= rayon) & (np.sqrt(dx) + np.sqrt(dy) <= math.sqrt(rayon))
    cerne = np.asarray(Image.fromarray(forme.astype(np.uint8) * 255, "L").filter(ImageFilter.MaxFilter(2 * G + 1))) > 0
    return cerne.astype(np.float64), forme.astype(np.float64)


class Plan:
    """Une feuille de dessin en pixels d'interface : l'origine au milieu du bas de l'écran, y vers le haut. Tout s'y
    calcule au milieu de chaque pixel du dessin (un carré de G x G pixels d'image) : c'est ce qui fait le pixel art."""

    def __init__(self, xmin, xmax, ymin, ymax):
        self.xmin, self.xmax, self.ymin, self.ymax = xmin, xmax, ymin, ymax
        self.W, self.H = int((xmax - xmin) * r), int((ymax - ymin) * r)
        jj, ii = np.mgrid[0:self.H, 0:self.W]
        self.X = xmin + ((ii // G) * G + G / 2) / r
        self.Y = ymax - ((jj // G) * G + G / 2) / r

    def px(self, x, y):
        return (x - self.xmin) * r, (self.ymax - y) * r

    def toile(self):
        return Toile(self)

    def calque(self, im, x, y):
        """Une image posée son coin haut gauche en (x, y), en tableau de la taille de la feuille (valeurs de 0 à 1)."""
        c = Image.new("RGBA", (self.W, self.H), (0, 0, 0, 0))
        x0, y0 = self.px(x, y)
        c.paste(im, (int(round(x0)), int(round(y0))))
        return np.asarray(c).astype(np.float64) / 255


class Toile:
    def __init__(self, plan):
        self.c = np.zeros((plan.H, plan.W, 3))      # couleur prémultipliée
        self.a = np.zeros((plan.H, plan.W))

    def pose(self, rgb, a):
        a = np.clip(a, 0, 1)
        self.c = self.c * (1 - a[..., None]) + np.asarray(rgb) * a[..., None]
        self.a = self.a * (1 - a) + a

    def colle(self, p):
        self.pose(p[..., :3], p[..., 3])

    def rgba(self):
        a = np.maximum(self.a, 1e-6)
        return np.dstack([np.clip(self.c / a[..., None], 0, 1), self.a])


def octets(rgba):
    """Un tableau de 0 à 1 en image : les pixels vides sont mis à zéro (le fichier se compresse mieux)."""
    out = (np.clip(rgba, 0, 1) * 255 + 0.5).astype(np.uint8)
    out[out[..., 3] == 0] = 0
    return out


def repere(cellule):
    """La largeur que Minecraft donne à un caractère d'image va jusqu'à sa dernière colonne non vide : un pixel
    presque transparent dans le coin bas droit de chaque image fixe donc son avance à sa largeur + 1."""
    if cellule[-1, -1, 3] == 0:
        cellule[-1, -1] = (0, 0, 0, 1)
    return cellule


class Sortie:
    """Les images, la police et la table d'un des deux HUD."""

    def __init__(self, numero, plan):
        self.n, self.plan = numero, plan
        self.dossier = IMAGES / str(numero)
        if self.dossier.exists():
            shutil.rmtree(self.dossier)
        self.dossier.mkdir(parents=True)
        self.fournisseurs = [{"type": "space", "advances": {chr(ESPACE0 + d): d for d in range(-ESPACES, ESPACES + 1)}}]
        self.lignes = [f"h {numero}"]
        self.plages = [(0xE500, 0xF8FF), (0x3400, 0x4DBF), (0x4E00, 0x9FFF)]
        self.suivant, self.caracteres, self.fichiers = self.plages[0][0], 0, 0

    def codes(self, k):
        """k points de code qui se suivent."""
        while self.suivant + k - 1 > self.plages[0][1]:
            self.plages.pop(0)
            self.suivant = self.plages[0][0]
        premier = self.suivant
        self.suivant += k
        self.caracteres += k
        return premier

    def boite(self, masque):
        """Le rectangle, en pixels d'interface entiers, qui contient les pixels du masque : (x0, x1, y0, y1)."""
        P = self.plan
        lignes, colonnes = np.nonzero(masque.any(axis=1))[0], np.nonzero(masque.any(axis=0))[0]
        x0 = math.floor(P.xmin + colonnes.min() / r)
        x1 = math.ceil(P.xmin + (colonnes.max() + 1) / r)
        y1 = math.ceil(P.ymax - lignes.min() / r)
        y0 = max(0, math.floor(P.ymax - (lignes.max() + 1) / r))          # sous le bas de l'écran, rien ne se voit
        return x0, x1, y0, y1

    def coupe(self, tableau, x0, x1, y0, y1):
        P = self.plan
        return tableau[int((P.ymax - y1) * r):int((P.ymax - y0) * r), int((x0 - P.xmin) * r):int((x1 - P.xmin) * r)]

    def fournisseur(self, nom, grille, y0_y1):
        """Écrit une image faite de cellules égales (grille : liste de rangées de cellules, None pour une case vide),
        et déclare ses caractères. Rend le premier point de code de chaque rangée."""
        h, w = next(c for rangee in grille for c in rangee if c is not None).shape[:2]
        image = np.zeros((h * len(grille), w * len(grille[0]), 4), np.uint8)
        chars, premiers = [], []
        for j, rangee in enumerate(grille):
            premier = self.codes(len(rangee))
            premiers.append(premier)
            ligne = ""
            for i, cellule in enumerate(rangee):
                if cellule is None:
                    ligne += "\u0000"
                    continue
                image[j * h:(j + 1) * h, i * w:(i + 1) * w] = repere(cellule.copy())
                ligne += chr(premier + i)
            chars.append(ligne)
        assert w <= 256 and h <= 256, (nom, w, h)
        Image.fromarray(image, "RGBA").save(self.dossier / f"{nom}.png", optimize=True)
        self.fichiers += 1
        y0, y1 = y0_y1
        assert y1 - LIGNE <= y1 - y0, nom                                # l'ascent ne dépasse pas la hauteur
        self.fournisseurs.append({"type": "bitmap", "file": f"{NS}:font/custom_hud/{self.n}/{nom}.png",
                                  "height": y1 - y0, "ascent": y1 - LIGNE, "chars": chars})
        return premiers

    def image(self, nom, variantes, fichier=None):
        """Une image fixe, ou plusieurs variantes de la même (une liste) : rognée, coupée en tuiles si elle est grande.
        Dans la table : « i nom x avance code nombre », une ligne par tuile."""
        if not isinstance(variantes, list):
            variantes = [variantes]
        masque = np.zeros(variantes[0].shape[:2], bool)
        for v in variantes:
            masque |= v[..., 3] > 1 / 510
        x0, x1, y0, y1 = self.boite(masque)
        nx, ny = math.ceil((x1 - x0) / TUILE), math.ceil((y1 - y0) / TUILE)
        lx, ly = math.ceil((x1 - x0) / nx), math.ceil((y1 - y0) / ny)
        k = 0
        for j in range(ny):
            for i in range(nx):
                a, b = x0 + i * lx, y1 - (j + 1) * ly
                cellules = [octets(self.coupe(v, a, a + lx, b, b + ly)) for v in variantes]
                assert cellules[0].shape[:2] == (ly * r, lx * r), (nom, a, b, cellules[0].shape)   # la tuile sort de la feuille
                if not any(c[..., 3].any() for c in cellules):
                    continue
                premier = self.fournisseur(f"{fichier or nom.replace('.', '_')}_{k}", [cellules], (b, b + ly))[0]
                self.lignes.append(f"i {nom} {a} {lx + 1} {premier:04x} {len(variantes)}")
                k += 1

    def barre(self, nom, longueur, s, series):
        """Une barre qui se remplit le long de s (la position de chaque pixel sur son tracé, en pixels d'interface).
        series : des dictionnaires {nom, genre ("plein" ou "trait"), masque, couleur, jusqua (facultatif)}.
        Dans la table : « b nom longueur_entière longueur », puis pour chaque tronçon et chaque série
        « z barre série s0 s1 x avance code » : l'image du remplissage arrêté à s0 + i (i de 1 à s1 - s0) est le caractère
        code + i - 1 ; celle du trait de séparation posé en s0 + j est code + j."""
        L = int(math.ceil(longueur - 1e-6))
        self.lignes.append(f"b {nom} {L} {longueur:.4f}")
        bornes = list(range(0, L, PAS)) + [L]
        if len(bornes) > 2 and bornes[-1] - bornes[-2] < 5:              # pas de tronçon minuscule au bout
            del bornes[-2]
        for s0, s1 in zip(bornes, bornes[1:]):
            dedans = (s > s0 - 0.75) if s0 > 0 else np.ones(s.shape, bool)
            if s1 < L:
                dedans &= s < s1 + 0.75
            actives = [se for se in series if se.get("jusqua", L) > s0]
            masque = np.zeros(s.shape, bool)
            for se in actives:
                masque |= (se["masque"] > 1 / 510) & dedans
            if not masque.any():
                continue
            x0, x1, y0, y1 = self.boite(masque)
            assert x1 - x0 <= 64 and y1 - y0 <= 64, (nom, s0, x0, x1, y0, y1)
            sz, dz = self.coupe(s, x0, x1, y0, y1), self.coupe(dedans, x0, x1, y0, y1)
            grille = []
            for se in actives:
                m, c = self.coupe(se["masque"], x0, x1, y0, y1), self.coupe(se["couleur"], x0, x1, y0, y1)
                rangee = []
                for j in range(s1 - s0):
                    if se["genre"] == "plein":
                        f = s0 + j + 1
                        if f > se.get("jusqua", L):
                            rangee.append(None)
                            continue
                        a = m * dz * (1.0 if f >= L else (sz < f))
                    else:
                        f = s0 + j
                        if f == 0 or f >= se.get("jusqua", L):
                            rangee.append(None)
                            continue
                        a = m * dz * couv(np.abs(sz - f) - 0.5)
                    rangee.append(octets(np.dstack([c, a])))
                grille.append(rangee)
            premiers = self.fournisseur(f"{nom}_{s0:03d}", grille, (y0, y1))
            for se, premier in zip(actives, premiers):
                self.lignes.append(f"z {nom} {se['nom']} {s0} {s1} {x0} {x1 - x0 + 1} {premier:04x}")

    def chiffres(self, taille, y_base, couleur):
        """Les chiffres du niveau d'XP, dans la police du jeu, cernés du contour. Un chiffre avance d'un nombre de
        pixels d'image qui n'est pas toujours un multiple de 4 : chaque chiffre existe donc en 4 versions, décalées
        de 0 à 3 pixels d'image. Dans la table : « n marge avance code a0 ... a9 » : le chiffre c décalé de k quarts de
        pixel est le caractère code + 10 k + c, à poser marge pixels à gauche de sa position ; a0 à a9 sont les
        avances des chiffres, en quarts de pixel."""
        police = ImageFont.truetype(POLICE, int(taille * r / 4))
        avances = [int(round(police.getlength(str(c)))) for c in range(10)]
        haut = max(-police.getbbox(str(c), anchor="ls")[1] for c in range(10))
        marge = 2
        largeur = math.ceil((max(avances) + 3) / r) + 2 * marge
        y1, y0 = y_base + math.ceil(haut / r) + 2, y_base - 2
        grille = []
        for k in range(4):
            rangee = []
            for c in range(10):
                # sans lissage : le cerne puis le chiffre, chacun dessiné en masque et coupé à mi-couverture
                ou, taille_im = (marge * r + k, (y1 - y_base) * r), (largeur * r, (y1 - y0) * r)
                cerne, plein = Image.new("L", taille_im, 0), Image.new("L", taille_im, 0)
                ImageDraw.Draw(cerne).text(ou, str(c), font=police, fill=255, anchor="ls", stroke_width=r, stroke_fill=255)
                ImageDraw.Draw(plein).text(ou, str(c), font=police, fill=255, anchor="ls")
                im = np.zeros((taille_im[1], taille_im[0], 4), np.uint8)
                im[np.asarray(cerne) >= 128] = tuple(int(v * 255 + 0.5) for v in LISERE) + (255,)
                im[np.asarray(plein) >= 128] = tuple(couleur) + (255,)
                rangee.append(im)
            grille.append(rangee)
        premiers = self.fournisseur("chiffres", grille, (y0, y1))
        assert all(premiers[k] == premiers[0] + 10 * k for k in range(4))
        self.lignes.append(f"n {marge} {largeur + 1} {premiers[0]:04x} " + " ".join(str(a) for a in avances))

    def ecrit(self):
        police = PRIVE / "assets" / NS / "font" / f"custom_hud{self.n}.json"
        police.write_text(json.dumps({"providers": self.fournisseurs}, ensure_ascii=True), encoding="utf-8")
        print(f"custom HUD {self.n} : {self.fichiers} images, {self.caracteres} caractères")
        return self.lignes


# ---------------------------------------------------------------------------------------------------------------------
# Les pièces communes aux deux HUD
# ---------------------------------------------------------------------------------------------------------------------

def barre_droite(P, x0, x1, yc, demi, n, couleurs, depuis_droite=False, carre=False):
    """Une petite barre droite (armure, air) à n segments : rend son fond (liseré, rail, traits gris), puis de quoi la
    remplir : la position le long de la barre, le masque de l'intérieur et la couleur du remplissage, traits compris."""
    X, Y = P.X, P.Y
    d = capsule(X, Y, x0 + demi, x1 - demi, yc, demi)
    if carre:                                                 # les deux bouts presque carrés
        d = np.minimum(d, np.minimum(boite(X, Y, x0 + demi, x1, yc, demi, 1.2), boite(X, Y, x0, x1 - demi, yc, demi, 1.2)))
    long = x1 - x0
    s = np.clip((x1 - X) if depuis_droite else (X - x0), 0, long)
    u = s / (long / n)
    k = np.round(u)
    trait = couv(np.abs(u - k) * (long / n) - 0.5) * ((k >= 1) & (k <= n - 1))
    dedans = couv(d + 1)
    t = P.toile()
    t.pose(LISERE, couv(d))
    t.pose(RAIL, dedans)
    t.pose(GRIS, dedans * trait)
    couleur = avec_traits(teinte((Y - yc) / (demi - 1), couleurs), trait, LISERE)
    return t.rgba(), s, dedans, couleur, long


def traits(s, pas, n):
    """Les traits de séparation fixes d'une barre à n segments de longueur pas : un pixel d'interface de large."""
    u = s / pas
    k = np.round(u)
    return couv(np.abs(u - k) * pas - 0.5) * ((k >= 1) & (k <= n - 1))


def avec_traits(couleur, trait, sombre):
    return couleur * (1 - trait[..., None]) + sombre * trait[..., None]


def carte(perso):
    f = CARTES / f"{perso}_haut.png"
    return Image.open(f).convert("RGBA") if f.is_file() else None


def personnages():
    """Les personnages qui ont une tête : une carte (le visage y est repéré dans VISAGES), sinon leur petite tête."""
    noms = set(VISAGES) & {f.stem[:-5] for f in CARTES.glob("*_haut.png")} if CARTES.is_dir() else set()
    petites = {f.stem for f in TETES.glob("*.png")} if TETES.is_dir() else set()
    return sorted(noms | petites)


def visage(perso, cx, cy, demi, cote):
    """Le visage d'un personnage, en carré de cote pixels."""
    im = carte(perso)
    if im is not None and perso in VISAGES:
        return im.crop((cx - demi, cy - demi, cx + demi, cy + demi)).resize((cote, cote), Image.LANCZOS)
    return Image.open(TETES / f"{perso}.png").convert("RGBA").resize((cote, cote), Image.LANCZOS)


def silhouette(P, cx, cy, rayon):
    """La tête des personnages sans portrait : une silhouette."""
    X, Y = P.X, P.Y
    rho = np.hypot(X - cx, Y - cy)
    t = P.toile()
    t.pose(SILHOUETTE[0], couv(rho - rayon))
    corps = np.hypot((X - cx) / 0.72, (Y - (cy - rayon * 1.05)) / 0.62) - rayon
    tete = np.hypot(X - cx, Y - (cy + rayon * 0.22)) - rayon * 0.40
    t.pose(SILHOUETTE[1], couv(np.minimum(corps, tete)) * couv(rho - rayon))
    return t


def detoure(perso):
    """Le personnage d'une carte, détouré : le fond est rempli de proche en proche depuis le haut de la carte et
    s'arrête sur les traits sombres du dessin. Réglé sur le fond rouge de la carte de Ruby ; pour une autre carte, rend
    None (sa tête ne dépasse alors pas de l'anneau)."""
    if perso != "ruby" or carte(perso) is None:
        return None
    im = carte(perso)
    a = np.asarray(im).astype(int)
    R, G, B = a[..., 0], a[..., 1], a[..., 2]
    h, w = R.shape
    fond = ((R > 70) & (G < 60) & (B < 75) & (R > 2.2 * np.maximum(G, 1))) | ((R > 40) & (G < 16) & (B < 40))
    vu = np.zeros((h, w), bool)
    file = deque()
    for x in range(w):
        for y in (16, 18, 20):
            if fond[y, x] and not vu[y, x]:
                vu[y, x] = True
                file.append((x, y))
    while file:
        x, y = file.popleft()
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            u, v = x + dx, y + dy
            if 0 <= u < w and 0 <= v < h and not vu[v, u] and fond[v, u]:
                vu[v, u] = True
                file.append((u, v))
    ys, xs = np.nonzero(vu)
    x0, x1, y0 = xs.min(), xs.max(), ys.min()
    perso_ = ~vu
    perso_[:, :x0] = False
    perso_[:, x1 + 1:] = False
    perso_[:y0, :] = False
    etiq, tailles = np.zeros((h, w), int), {}
    for yy in range(h):
        for xx in range(w):
            if perso_[yy, xx] and not etiq[yy, xx]:
                n = len(tailles) + 1
                etiq[yy, xx] = n
                file.append((xx, yy))
                c = 0
                while file:
                    x, y = file.popleft()
                    c += 1
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        u, v = x + dx, y + dy
                        if 0 <= u < w and 0 <= v < h and perso_[v, u] and not etiq[v, u]:
                            etiq[v, u] = n
                            file.append((u, v))
                tailles[n] = c
    sortie = im.copy()
    sortie.putalpha(Image.fromarray(((etiq == max(tailles, key=tailles.get)) * 255).astype(np.uint8), "L"))
    return sortie


def orbe_plein():
    """La boule dorée de l'orbe de l'ultime, seule (sans son cadre au dragon ni le pourcentage), retrouvée dans les 21
    images de charge du pack privé (tools/build_ultime_franuka.py) : 80 x 80, un disque de 38 points centré en
    (24, 40). Ce que le cadre cachait est rebouché par symétrie."""
    SOMBRE, TEXTE, TRAIT = (72, 44, 60), {(40, 22, 30), (255, 225, 120)}, (255, 244, 200)
    CX, CY, RAYON = 24.0, 40.0, 19.0
    im = [np.array(Image.open(ORBES / f"ult_{k:02d}.png").convert("RGBA").crop((872, 459, 952, 539))).astype(int) for k in range(21)]
    yy, xx = np.mgrid[0:80, 0:80]
    disque = np.hypot(xx + 0.5 - CX, yy + 0.5 - CY) <= RAYON + 0.01
    pile = np.stack([i[..., :3] for i in im])
    constant = (pile == pile[0]).all(axis=(0, 3)) & (im[0][..., 3] > 0)
    vide = (im[0][..., :3] == SOMBRE).all(axis=2)
    cadre = constant & ~vide
    for _ in range(2):
        voisin = np.zeros_like(cadre)
        voisin[1:, :] |= cadre[:-1, :]
        voisin[:-1, :] |= cadre[1:, :]
        voisin[:, 1:] |= cadre[:, :-1]
        voisin[:, :-1] |= cadre[:, 1:]
        cadre |= voisin & constant & (np.hypot(xx + 0.5 - CX, yy + 0.5 - CY) > 8)

    def est(a, couleurs):
        return np.any([(a[..., :3] == c).all(axis=2) for c in couleurs], axis=0)

    plein, connu = np.zeros((80, 80, 3), int), np.zeros((80, 80), bool)
    votes = [[Counter() for _ in range(80)] for _ in range(80)]
    for k in range(1, 21):
        a = im[k]
        liquide = disque & ~cadre & ~est(a, {SOMBRE} | TEXTE)
        haut = np.where(liquide.sum(axis=1) >= 3)[0].min()
        for y in range(haut + (1 if k < 20 else 0), 80):
            for x in np.where(liquide[y])[0]:
                c = tuple(a[y, x, :3])
                if not (k < 20 and c == TRAIT and y == haut):
                    votes[y][x][c] += 1
    for y in range(80):
        for x in range(80):
            if votes[y][x]:
                plein[y, x] = votes[y][x].most_common(1)[0][0]
                connu[y, x] = True
    for y, x in zip(*np.where(disque & ~connu)):
        mx, my = int(CX + (y + 0.5 - CY)), int(CY + (x + 0.5 - CX))
        if 0 <= mx < 80 and 0 <= my < 80 and connu[my, mx]:
            plein[y, x] = plein[my, mx]
        else:
            ky, kx = np.where(connu & disque)
            j = np.argmin((ky - y) ** 2 + (kx - x) ** 2)
            plein[y, x] = plein[ky[j], kx[j]]
    sortie = np.zeros((80, 80, 4), np.uint8)
    sortie[..., :3] = plein
    sortie[..., 3] = disque * 255
    return Image.fromarray(sortie, "RGBA")


def orbe(plein, charge):
    """La boule composée comme en jeu : le fond sombre, le liquide doré jusqu'à la charge, le trait clair de sa
    surface, plus claire quand l'ultime est prêt, et le pourcentage dessus."""
    sys.path.insert(0, str(ROOT / "tools"))
    import build_ultime_franuka as bu
    forme = plein.getchannel("A")
    im = Image.new("RGBA", (80, 80), (0, 0, 0, 0))
    im.paste(Image.new("RGBA", (80, 80), (72, 44, 60, 255)), (0, 0), forme)
    c = min(charge, 100)
    haut = 59 - int(round(38 * c / 100))                       # le disque va des lignes 21 à 58
    if haut < 59:
        im.alpha_composite(plein.crop((0, haut, 80, 80)), (0, haut))
        if 0 < c < 100:
            for x in range(80):
                if forme.getpixel((x, haut)):
                    im.putpixel((x, haut), (255, 244, 200, 255))
    if c >= 100:
        a = np.array(im).astype(int)
        a[..., :3] = np.minimum(255, a[..., :3] + 40) * (a[..., 3:] > 0)
        im = Image.fromarray(a.astype(np.uint8), "RGBA")
    return bu.percent(im, int(c))


# ---------------------------------------------------------------------------------------------------------------------
# Le custom HUD 1 : la tête au milieu
# ---------------------------------------------------------------------------------------------------------------------

def hud1():
    P = Plan(-100, 100, -3, 75)
    X, Y = P.X, P.Y
    S = Sortie(1, P)
    YB, CY, RA, DEMI = 37.0, 48.0, 15.5, 4.5        # axe des barres droites, centre et rayon de l'anneau, demi-épaisseur
    PHI0 = math.radians(45)                         # l'anneau s'ouvre en bas : le niveau d'XP s'y loge
    X_BOUT, X_JONC = -91.0, -11.0
    S_PIED = X_JONC - X_BOUT
    LONG = S_PIED + RA * (math.pi - PHI0)           # la barre droite, puis l'arc jusqu'en haut : 116,5 pixels
    YA, X_FIN = 45.5, -22.5                         # l'armure (et l'air en face) au-dessus des barres, avant l'anneau
    RI = RA - DEMI

    rho = np.hypot(X, Y - CY)
    phi = np.arctan2(np.abs(X), CY - Y)             # 0 en bas de l'anneau, pi en haut
    xm = -np.abs(X)                                 # les deux côtés se dessinent en miroir
    d_pied = capsule(xm, Y, X_BOUT + DEMI, X_JONC - 0.5, YB, DEMI)
    d_coupe = np.where(phi < PHI0, rho * np.sin(PHI0 - phi), -rho * np.sin(np.minimum(phi - PHI0, math.pi / 2)))
    d_anneau = np.maximum(np.abs(rho - RA) - DEMI, d_coupe)
    d = np.minimum(np.minimum(d_pied, d_anneau), rho - (RI + 1))
    dedans = couv(d + 1)
    dans_pied = capsule(xm, Y, X_BOUT + DEMI, X_JONC - 0.5, YB, DEMI - 1) <= 0
    sur_anneau = (~dans_pied) & (rho >= RI + 0.5) & (phi >= PHI0) & (rho <= RA + DEMI + 1)   # (pas la frange du bout de la barre)
    s = np.where(sur_anneau, S_PIED + RA * np.maximum(phi - PHI0, 0), np.clip(xm - X_BOUT, 0, S_PIED))
    travers = np.where(sur_anneau, (rho - RA) / (DEMI - 1), (Y - YB) / (DEMI - 1))
    barre = dedans * (rho > RI)                     # tout sauf le disque de la tête
    gauche, droite = barre * (X < 0), barre * (X >= 0)
    faim_traits = traits(s, LONG / 10, 10)
    dxp = np.maximum(np.abs(X) - 91, np.abs(Y - 26.5) - 2.5)

    # le fond : les deux barres, l'anneau, le disque de la tête, les traits de la faim, la barre d'XP à sa place
    t = P.toile()
    t.pose(LISERE, couv(d))
    t.pose(RAIL, dedans)
    t.pose(GRIS, droite * faim_traits)
    t.pose(LISERE, couv(dxp))
    t.pose(RAIL, couv(dxp + 1))
    S.image("fond", t.rgba())

    # la vie à gauche (rouge sous un quart, l'absorption en doré sur sa moitié extérieure) et ses traits entre les cœurs
    bas = math.ceil(0.25 * LONG) + 1
    S.barre("vie", LONG, s, [
        dict(nom="vie", genre="plein", masque=gauche, couleur=teinte(travers, VIE)),
        dict(nom="bas", genre="plein", masque=gauche, couleur=teinte(travers, VIE_BASSE), jusqua=bas),
        dict(nom="or", genre="plein", masque=gauche * (travers > 0), couleur=teinte((travers - 0.5) * 2, OR)),
        dict(nom="t_vie", genre="trait", masque=gauche, couleur=np.broadcast_to(LISERE, X.shape + (3,))),
        dict(nom="t_bas", genre="trait", masque=gauche, couleur=np.broadcast_to(LISERE, X.shape + (3,)), jusqua=bas),
        dict(nom="t_vide", genre="trait", masque=gauche, couleur=np.broadcast_to(GRIS, X.shape + (3,))),
    ])
    # la faim à droite, en miroir : 10 segments, toujours
    S.barre("faim", LONG, s, [dict(nom="faim", genre="plein", masque=droite, couleur=avec_traits(teinte(travers, FAIM), faim_traits, LISERE))])
    # la séparation en haut de l'anneau, entre la vie et la faim : par-dessus les remplissages
    t = P.toile()
    t.pose(LISERE, barre * couv(np.abs(X) - 0.5) * (Y > CY))
    S.image("dessus", t.rgba())

    # les têtes
    cote = int(round(RI * 2 * r))
    ombre = 0.35 * np.clip((rho - (RI - 2.2)) / 2.2, 0, 1) * (rho < RI)
    for perso in personnages() + ["defaut"]:
        if perso == "defaut":
            t = silhouette(P, 0.0, CY, RI)
        else:
            fx, fy, demi = VISAGES.get(perso, (0, 0, 0))
            pc = P.calque(visage(perso, fx - 2, fy - 16, demi + 6, cote), -RI, CY + RI)
            t = P.toile()
            t.pose(pc[..., :3], pc[..., 3] * couv(rho - RI))
        t.pose(LISERE, ombre)
        S.image(f"tete.{perso}", t.rgba())

    # l'armure au-dessus de la vie ; l'air au-dessus de la faim, en miroir, qui se vide vers le dehors
    fond, sa, masque, couleur, long = barre_droite(P, X_BOUT, X_FIN, YA, 2.5, 10, ARMURE)
    S.image("armure", fond)
    S.barre("armure", long, sa, [dict(nom="armure", genre="plein", masque=masque, couleur=couleur)])
    fond, sa, masque, couleur, long = barre_droite(P, -X_FIN, -X_BOUT, YA, 2.5, 10, AIR, depuis_droite=True)
    S.image("air", fond)
    S.barre("air", long, sa, [dict(nom="air", genre="plein", masque=masque, couleur=couleur)])

    # la barre d'XP et le niveau
    S.barre("xp", 180.0, X + 90, [dict(nom="xp", genre="plein", masque=couv(dxp + 1), couleur=teinte((Y - 26.5) / 1.5, XP))])
    S.chiffres(44, 27, NIVEAU)
    return S.ecrit()


# ---------------------------------------------------------------------------------------------------------------------
# Le custom HUD 2 : la tête à gauche, l'anneau d'ultime à droite
# ---------------------------------------------------------------------------------------------------------------------

def hud2():
    P = Plan(-140, 140, -3, 61)
    X, Y = P.X, P.Y
    S = Sortie(2, P)
    DEMI = 4.5
    Y_XP = 22.0                             # bas de la barre d'XP : collée sur la hotbar (Minecraft la met à 24)
    RA = 13.5                               # rayon de l'axe de l'anneau
    RI = RA - DEMI                          # rayon de la tête : 9
    YB = Y_XP + 5.0 + DEMI                  # axe de la vie puis de la faim
    CY = YB - RA
    CX = -91.0 - (RI + 1)                   # la tête est collée au bord gauche de la hotbar
    X_H = -91.0
    L_Q = X_H - CX                          # la queue : sous la tête, la barre file tout droit jusqu'à la hotbar
    Y_Q = CY - RA
    X_VIE = -1.0                            # la vie s'arrête au milieu ; 2 pixels la séparent de la faim
    CXD = -CX                               # l'anneau d'ultime, en miroir
    X_FAIM0, X_FAIM1 = 1.0, CXD - 1.0
    R_BOUT = 1.5
    S_ARC = L_Q + math.pi * RA
    LONG = S_ARC + (X_VIE - CX)             # la vie : de la pointe de l'anneau au bout de la barre
    LONG_F = X_FAIM1 - X_FAIM0
    YA = YB + 6.0                           # l'armure (et l'air), au milieu, au-dessus de la vie
    X_ARM0, X_ARM1 = -50.0, 50.0
    S_ULT = L_Q + RA * (math.pi - math.asin(1.0 / RA))
    FX, FY = 106, 100

    def anneau(xm, x_haut):
        """La barre qui entoure un disque centré en (CX, CY), dans le repère (xm, Y) : xm = X à gauche, -X à droite."""
        dx, dy = xm - CX, Y - CY
        rho = np.maximum(np.hypot(dx, dy), 1e-6)
        d_zone = np.minimum(xm - x_haut, np.maximum(Y - CY, xm - (CX + 2.0)))
        d_demi = np.maximum(np.abs(rho - RA) - DEMI, d_zone)
        d_queue = np.maximum(np.abs(Y - Y_Q) - DEMI, np.maximum(xm - X_H, (CX - 2.0) - xm))
        queue = (xm > CX) & (Y < CY)
        s = np.where(queue, np.clip(X_H - xm, 0, L_Q), L_Q + RA * np.arctan2(np.maximum(-dx, 0), -dy))
        tr = np.where(queue, (Y_Q - Y) / (DEMI - 1), (rho - RA) / (DEMI - 1))
        haut = np.where(queue, (Y - Y_Q) / (DEMI - 1), tr * dy / rho)
        return np.minimum(d_demi, d_queue), rho, s, tr, haut

    d_anneau, rho, s_a, tr_a, haut_a = anneau(X, CX)
    d_ult, rho_u, s_u, tr_u, haut_u = anneau(-X, CX - 1.0)
    d_droit = np.minimum(capsule(X, Y, CX, X_VIE - DEMI, YB, DEMI), boite(X, Y, CX, X_VIE, YB, DEMI, R_BOUT))
    d_faim = boite(X, Y, X_FAIM0, X_FAIM1, YB, DEMI, R_BOUT)
    d = np.minimum(np.minimum(d_anneau, d_droit), np.minimum(rho - (RI + 1), d_faim))
    d = np.minimum(d, np.minimum(d_ult, rho_u - (RI + 1)))
    dedans = couv(d + 1)
    barre = dedans * couv(RI + 1 - rho)                       # tout sauf le disque de la tête et son liseré
    sur_droit = (X >= CX) & (Y > YB - DEMI - 0.5) & (X < 0)
    s = np.where(sur_droit, S_ARC + np.clip(X - CX, 0, X_VIE - CX), s_a)
    tr = np.where(sur_droit, (Y - YB) / (DEMI - 1), tr_a)
    haut = np.where(sur_droit, (Y - YB) / (DEMI - 1), haut_a)
    gauche = barre * (X < 0)
    sf = np.clip(X_FAIM1 - X, 0, LONG_F)
    cote_f = barre * couv(d_faim + 1)
    faim_traits = traits(sf, LONG_F / 10, 10)
    zone_u = couv(d_ult + 1)
    ult_traits = traits(s_u, S_ULT / 4, 4)
    dxp = np.maximum(np.abs(X) - 91, np.abs(Y - (Y_XP + 2.5)) - 2.5)

    # l'ultime prêt : un liseré clair d'un pixel d'interface autour de l'anneau de droite (posé sous tout le reste)
    t = P.toile()
    t.pose(ULTIME[2], couv(d_ult - 1.0) * (d_ult > -0.5))
    S.image("lueur", t.rgba())
    # le fond
    t = P.toile()
    t.pose(LISERE, couv(d))
    t.pose(RAIL, dedans)
    t.pose(GRIS, cote_f * faim_traits)
    t.pose(GRIS, zone_u * ult_traits)
    t.pose(LISERE, couv(dxp))
    t.pose(RAIL, couv(dxp + 1))
    S.image("fond", t.rgba())

    bas = math.ceil(0.25 * LONG) + 1
    S.barre("vie", LONG, s, [
        dict(nom="vie", genre="plein", masque=gauche, couleur=teinte(haut, VIE)),
        dict(nom="bas", genre="plein", masque=gauche, couleur=teinte(haut, VIE_BASSE), jusqua=bas),
        dict(nom="or", genre="plein", masque=gauche * (tr > 0), couleur=teinte((tr - 0.5) * 2, OR)),
        dict(nom="t_vie", genre="trait", masque=gauche, couleur=np.broadcast_to(LISERE, X.shape + (3,))),
        dict(nom="t_bas", genre="trait", masque=gauche, couleur=np.broadcast_to(LISERE, X.shape + (3,)), jusqua=bas),
        dict(nom="t_vide", genre="trait", masque=gauche, couleur=np.broadcast_to(GRIS, X.shape + (3,))),
    ])
    # la faim, à la suite : elle se vide par son bout gauche, comme dans Minecraft
    tf = (Y - YB) / (DEMI - 1)
    S.barre("faim", LONG_F, sf, [dict(nom="faim", genre="plein", masque=cote_f, couleur=avec_traits(teinte(tf, FAIM), faim_traits, LISERE))])
    # l'ultime : l'anneau de droite se remplit depuis sa pointe, en 4 quarts
    S.barre("ult", S_ULT, s_u, [dict(nom="ult", genre="plein", masque=zone_u, couleur=avec_traits(teinte(haut_u, ULTIME), ult_traits, LISERE))])

    # les têtes : le visage dans le disque, et le haut de la tête détourée qui dépasse de l'anneau (posé en dernier)
    cote = int(round(RI * 2 * r))
    for perso in personnages() + ["defaut"]:
        ombre = 0.35 * np.clip((rho - (RI - 2.2)) / 2.2, 0, 1) * (rho < RI)
        if perso == "defaut":
            t = silhouette(P, CX, CY, RI)
            t.pose(LISERE, ombre)
            S.image(f"tete.{perso}", t.rgba())
            continue
        fx, fy, demi = VISAGES.get(perso, (0, 0, 0))
        pc = P.calque(visage(perso, fx, fy, demi, cote), CX - RI, CY + RI)
        t = P.toile()
        t.pose(pc[..., :3], pc[..., 3] * couv(rho - RI))
        det = detoure(perso)
        if det is None:
            t.pose(LISERE, ombre)
            S.image(f"tete.{perso}", t.rgba())
            continue
        k = cote / (2 * demi)                                  # pixels d'image par pixel de carte
        det = det.convert("RGBa").resize((int(round(det.width * k)), int(round(det.height * k))), Image.LANCZOS).convert("RGBA")
        calque = Image.new("RGBA", (P.W, P.H), (0, 0, 0, 0))
        xc, yc = P.px(CX, CY)
        calque.paste(det, (int(round(xc - fx * k)), int(round(yc - fy * k))))
        tete = np.asarray(calque).astype(np.float64) / 255
        v = np.clip((Y - (CY - 1.0)) / 4.0, 0, 1)
        monte = v * v * (3 - 2 * v)                            # 0 sous le milieu de la tête, 1 au-dessus
        contour = np.asarray(calque.getchannel("A").filter(ImageFilter.MaxFilter(5))).astype(np.float64) / 255 * monte * couv(RI - rho)
        t.pose(LISERE, ombre * (1 - tete[..., 3] * monte))
        S.image(f"tete.{perso}", t.rgba())
        t = P.toile()
        t.pose(LISERE, contour * 0.9)
        t.pose(tete[..., :3], tete[..., 3] * monte * couv(RI - rho))
        S.image(f"tete_haut.{perso}", t.rgba())

    # l'armure au milieu, collée sur la vie et la faim ; l'air posé dessus (ou à sa place sans armure), qui se vide vers la droite
    fond, sa, masque, couleur, long = barre_droite(P, X_ARM0, X_ARM1, YA, 2.5, 10, ARMURE, carre=True)
    S.image("armure", fond)
    S.barre("armure", long, sa, [dict(nom="armure", genre="plein", masque=masque, couleur=couleur)])
    for nom, dy in (("air0", 0.0), ("air4", 4.0)):
        fond, sa, masque, couleur, long = barre_droite(P, X_ARM0, X_ARM1, YA + dy, 2.5, 10, AIR, depuis_droite=True, carre=True)
        S.image(nom, fond)
        S.barre(nom, long, sa, [dict(nom=nom, genre="plein", masque=masque, couleur=couleur)])

    # la boule de l'orbe au milieu de l'anneau d'ultime : 21 états, de 0 à 100 % par pas de 5 (le dernier : prêt)
    if ORBES.is_dir() and (ORBES / "ult_20.png").is_file():
        plein = orbe_plein()
        etats = []
        for k in range(21):
            ic = orbe(plein, 5 * k).resize((40 * r, 40 * r), Image.NEAREST)
            etats.append(P.calque(ic, CXD - 12, CY + 20))      # le centre du disque est en (24, 40) dans son carré de 80
        # l'ultime prêt (la dernière image) porte l'étoile blanche des icônes d'ultime, en haut à droite de l'anneau
        t = P.toile()
        t.colle(etats[20])
        cerne, forme = etoile(P, CXD + 10.0, CY + 10.0, 5.5)
        t.pose(LISERE, cerne)
        t.pose(ECLAT, forme)
        etats[20] = t.rgba()
        S.image("orbe", etats)

    # la barre d'XP, collée sur la hotbar, et le niveau à sa place de Minecraft
    S.barre("xp", 180.0, X + 90, [dict(nom="xp", genre="plein", masque=couv(dxp + 1), couleur=teinte((Y - (Y_XP + 2.5)) / 1.5, XP))])
    S.chiffres(56, 28, NIVEAU)
    return S.ecrit()


# ---------------------------------------------------------------------------------------------------------------------
# Les messages de la barre d'action : leur largeur, et leur copie 9 pixels plus haut
# ---------------------------------------------------------------------------------------------------------------------

# Les signes que la police du jeu ne redessine pas et que le plugin écrit dans la barre d'action : les charges « ●●● » des
# capacités, la jauge de relève, les couteaux, le radar d'une quête… Minecraft les prend dans sa propre police, que rien
# ne permet de monter. Ils sont donc redessinés ici pour le texte haussé, chacun avec exactement l'avance que lui donne
# Minecraft (tools/hud_vanille.txt) : sans cela le message, et le HUD avec lui, se décentrerait.
SIGNES_PLEINS = {      # un caractère par pixel d'interface
    "\u25cf": """
        ........
        ........
        .##.....
        ####....
        ####....
        .##.....
        ........
        ........""",
    "\u2665": """
        ........
        ........
        .#.#....
        #####...
        #####...
        .###....
        ..#.....
        ........""",
    "\u221e": """
        ........
        ........
        ........
        .##.##..
        #..#..#.
        #..#..#.
        .##.##..
        ........""",
    "\u258c": """
        ####....
        ####....
        ####....
        ####....
        ####....
        ####....
        ####....
        ####....""",
    "\U0001f5e1": """
        ......##
        .....##.
        ....##..
        .#.##...
        ..##....
        .###....
        ##..#...
        #.......""",
}
SIGNES_FINS = {        # un caractère par demi-pixel d'interface : les signes que Minecraft dessine à cette finesse
    "\u25c9": """
        ................
        ................
        ................
        ................
        ................
        ................
        .####...........
        #....#..........
        #.##.#..........
        #.##.#..........
        #....#..........
        .####...........
        ................
        ................
        ................
        ................""",
    "\u276e": """
        ................
        ................
        ................
        ...###..........
        ..###...........
        ..###...........
        .###............
        .###............
        ###.............
        ###.............
        .###............
        .###............
        ..###...........
        ..###...........
        ...###..........
        ................""",
    "\u276f": """
        ................
        ................
        ................
        ###.............
        .###............
        .###............
        ..###...........
        ..###...........
        ...###..........
        ...###..........
        ..###...........
        ..###...........
        .###............
        .###............
        ###.............
        ................""",
    "\u27b6": """
        ................
        ................
        ................
        ....######......
        ......####......
        .......###......
        ......#.##......
        .....#...#......
        .####...........
        #####...........
        ..###...........
        ..##............
        ..#.............
        ................
        ................
        ................""",
}


def vanille():
    """tools/hud_vanille.txt : l'avance des caractères de la police par défaut de Minecraft."""
    table = {}
    for ligne in (ROOT / "tools" / "hud_vanille.txt").read_text(encoding="utf-8").splitlines():
        if ligne and not ligne.startswith("#"):
            code, avance = ligne.split()
            table[int(code, 16)] = int(avance)
    return table


def avances(fournisseurs, racines):
    """L'avance de chaque caractère d'une police, calculée comme le fait Minecraft (BitmapProvider) : la dernière colonne
    non vide + 1, à l'échelle de l'image, + 1. Le premier fournisseur qui connaît un caractère l'emporte."""
    out = {}
    for prov in fournisseurs:
        if prov["type"] == "space":
            for c, a in prov["advances"].items():
                out.setdefault(ord(c), a)
        elif prov["type"] == "bitmap":
            ns, chemin = prov["file"].split(":", 1)
            f = next((b / "assets" / ns / "textures" / chemin for b in racines if (b / "assets" / ns / "textures" / chemin).is_file()), None)
            if f is None:
                continue
            a = np.asarray(Image.open(f).convert("RGBA"))[..., 3]
            lignes = prov["chars"]
            ch, cw = a.shape[0] // len(lignes), a.shape[1] // len(lignes[0])
            echelle = np.float32(prov.get("height", 8)) / np.float32(ch)
            for j, ligne in enumerate(lignes):
                for i, c in enumerate(ligne):
                    if c == "\u0000" or ord(c) in out:
                        continue
                    colonnes = np.nonzero(a[j * ch:(j + 1) * ch, i * cw:(i + 1) * cw].any(axis=0))[0]
                    largeur = int(colonnes.max()) + 1 if len(colonnes) else 0
                    out[ord(c)] = int(0.5 + float(np.float32(largeur) * echelle)) + 1
    return out


def largeurs():
    """src/main/resources/hud_largeurs.txt : « police code avance », pour le texte du jeu, ses icônes et le panneau d'Omori."""
    racines = [PRIVE, ROOT / "resourcepack"]
    lignes = ["# Genere par tools/build_hud.py : l'avance des caracteres que le plugin ecrit dans la barre d'action (police, point de code, avance)."]
    defaut = json.loads((PRIVE / "assets" / "minecraft" / "font" / "default.json").read_text(encoding="utf-8"))["providers"]
    table = avances(defaut, racines)
    table.setdefault(0x20, 4)
    for code, avance in vanille().items():
        table.setdefault(code, avance)
    for code in sorted(table):
        lignes.append(f"minecraft:default {code:04x} {table[code]:g}")
    for nom in ("icones", "panneau_omori"):
        f = next((b / "assets" / NS / "font" / f"{nom}.json" for b in racines if (b / "assets" / NS / "font" / f"{nom}.json").is_file()), None)
        if f is None:
            continue
        table = avances(json.loads(f.read_text(encoding="utf-8"))["providers"], racines)
        for code in sorted(table):
            lignes.append(f"{NS}:{nom} {code:04x} {table[code]:g}")
    (RES / "hud_largeurs.txt").write_text("\n".join(lignes) + "\n", encoding="utf-8")
    print("largeurs :", len(lignes) - 1, "caractères")


def hausse():
    """Le texte du jeu et les icônes des capacités, HAUSSE pixels plus haut : chaque image reçoit des rangées vides
    sous elle (l'« ascent » d'une police d'images ne peut pas dépasser sa hauteur). Les signes que la police du jeu ne
    redessine pas et que le plugin écrit dans la barre d'action (SIGNES_PLEINS, SIGNES_FINS) sont dessinés ici, déjà
    haussés ; tout autre signe viendrait de la police par défaut, à sa hauteur normale."""
    dossier = IMAGES / "texte"
    if dossier.exists():
        shutil.rmtree(dossier)
    dossier.mkdir(parents=True)

    def monte(prov, k):
        ns, chemin = prov["file"].split(":", 1)
        f = next(b / "assets" / ns / "textures" / chemin for b in (PRIVE, ROOT / "resourcepack") if (b / "assets" / ns / "textures" / chemin).is_file())
        im = np.asarray(Image.open(f).convert("RGBA"))
        n = len(prov["chars"])
        ch = im.shape[0] // n
        plus = HAUSSE * ch // prov["height"]
        assert plus * prov["height"] == HAUSSE * ch, f
        out = np.zeros(((ch + plus) * n, im.shape[1], 4), np.uint8)
        for j in range(n):
            out[j * (ch + plus):j * (ch + plus) + ch] = im[j * ch:(j + 1) * ch]
        nom = f"{k:03d}_{Path(chemin).stem}.png"
        Image.fromarray(out, "RGBA").save(dossier / nom, optimize=True)
        return {"type": "bitmap", "file": f"{NS}:font/custom_hud/texte/{nom}", "height": prov["height"] + HAUSSE,
                "ascent": prov["ascent"] + HAUSSE, "chars": prov["chars"]}

    def signes(dessins, fin, k):
        """Une rangée de signes dessinés ici ; fin : le nombre de pixels d'image par pixel d'interface."""
        cote = 8 * fin
        out = np.zeros((cote + HAUSSE * fin, cote * len(dessins), 4), np.uint8)
        for i, dessin in enumerate(dessins.values()):
            rangees = dessin.split()
            assert len(rangees) == cote and all(len(l) == cote for l in rangees), list(dessins)[i]
            for y, rangee in enumerate(rangees):
                for x, c in enumerate(rangee):
                    if c == "#":
                        out[y, i * cote + x] = 255
        nom = f"{k:03d}_signes.png"
        Image.fromarray(out, "RGBA").save(dossier / nom, optimize=True)
        return {"type": "bitmap", "file": f"{NS}:font/custom_hud/texte/{nom}", "height": 8 + HAUSSE, "ascent": 7 + HAUSSE,
                "chars": ["".join(dessins)]}

    defaut = json.loads((PRIVE / "assets" / "minecraft" / "font" / "default.json").read_text(encoding="utf-8"))["providers"]
    texte = [monte(p, k) for k, p in enumerate(defaut) if p["type"] == "bitmap" and "police" in p["file"]]
    siens = {ord(c) for p in texte for ligne in p["chars"] for c in ligne}
    dessines = [signes(SIGNES_PLEINS, 1, 50), signes(SIGNES_FINS, 2, 51)]
    attendu, obtenu = vanille(), avances(dessines, [PRIVE])
    for code in obtenu:
        assert code not in siens, f"U+{code:04X} est déjà dans la police du jeu"
        assert obtenu[code] == attendu.get(code), f"U+{code:04X} : avance {obtenu[code]}, Minecraft {attendu.get(code)}"
    texte += dessines
    texte.append({"type": "reference", "id": "minecraft:default"})
    (PRIVE / "assets" / NS / "font" / "custom_hud_texte.json").write_text(json.dumps({"providers": texte}, ensure_ascii=True), encoding="utf-8")
    icones = PRIVE / "assets" / NS / "font" / "icones.json"
    if icones.is_file():
        hautes = [monte(p, 100 + k) if p["type"] == "bitmap" else p for k, p in enumerate(json.loads(icones.read_text(encoding="utf-8"))["providers"])]
        (PRIVE / "assets" / NS / "font" / "custom_hud_icones.json").write_text(json.dumps({"providers": hautes}, ensure_ascii=True), encoding="utf-8")
    print("texte haussé :", len(list(dossier.glob("*.png"))), "images,", len(obtenu), "signes redessinés")


# ---------------------------------------------------------------------------------------------------------------------
# Le petit pack qui vide le HUD de Minecraft et redessine la hotbar (public : rien que des dessins faits ici)
# ---------------------------------------------------------------------------------------------------------------------

LANGUES = """af_za ar_sa ast_es az_az ba_ru bar be_by be_latn bg_bg br_fr brb bs_ba ca_es cbk_zam cs_cz cv_cu cy_gb da_dk de_at
de_ch de_de el_gr en_au en_ca en_gb en_nz en_pt en_ud en_us enp enws eo_uy es_ar es_cl es_ec es_es es_mx es_uy es_ve esan et_ee
eu_es fa_ir fi_fi fil_ph fo_fo fr_ca fr_ch fr_fr fra_de fur_it fy_nl ga_ie gd_gb gl_es go_fr got_de hal_ua haw_us he_il hi_in
hn_no hr_hr hu_hu hy_am id_id ig_ng io_en is_is isv it_it ja_jp jbo_en jv_id ka_ge kk_kz kn_in ko_kr ksh kw_gb ky_kg la_la lb_lu
li_li lmo lo_la lol_us lt_lt lv_lv lzh mk_mk mn_mn ms_my mt_mt nah nds_de nl_be nl_nl nn_no no_no oc_fr ovd pl_pl pls pt_br pt_pt
qcb_es qid qya_aa ro_ro rpr ru_ru ry_ua sah_sah se_no sk_sk sl_si so_so sq_al sr_cs sr_sp sv_se sxu szl ta_in th_th tl_ph tlh_aa
tok tr_tr tt_ru tzo_mx uk_ua uz_uz val_es vec_it vi_vn vp_vl vro yi_de yo_ng zh_cn zh_hk zh_tw zlm_arab""".split()

# Les images du HUD de Minecraft 26.3 à vider (textures/gui/sprites/hud/).
COEURS = ["container", "container_blinking", "container_hardcore", "container_hardcore_blinking", "vehicle_container", "vehicle_full", "vehicle_half"] + [
    f"{genre}{dur}{part}{clin}" for genre in ("", "absorbing_", "frozen_", "poisoned_", "withered_") for dur in ("", "hardcore_")
    for part in ("full", "half") for clin in ("", "_blinking")]
VIDES = [f"heart/{c}" for c in COEURS] + ["armor_empty", "armor_half", "armor_full", "food_empty", "food_half", "food_full",
                                           "food_empty_hunger", "food_half_hunger", "food_full_hunger", "air", "air_bursting", "air_empty",
                                           "experience_bar_background", "experience_bar_progress"]


def png(rgba):
    b = io.BytesIO()
    Image.fromarray(octets(rgba) if rgba.dtype != np.uint8 else rgba, "RGBA").save(b, "PNG", optimize=True)
    return b.getvalue()


def pack_hud():
    """dist/CrossfightHud.zip (et sa copie dans le plugin, qui peut le distribuer lui-même) et son empreinte."""
    sys.path.insert(0, str(ROOT / "tools"))
    from build_pack import write_zip
    meta = json.loads((ROOT / "resourcepack" / "pack.mcmeta").read_text(encoding="utf-8"))
    meta["pack"]["description"] = "Crossfight UHC - custom HUD"
    membres = {"pack.mcmeta": json.dumps(meta, indent=2).encode("utf-8")}
    vide = png(np.zeros((1, 1, 4), np.uint8))
    for nom in VIDES:
        membres[f"assets/minecraft/textures/gui/sprites/hud/{nom}.png"] = vide
    for langue in LANGUES:                                    # le niveau d'XP de Minecraft : le HUD écrit le sien
        membres[f"assets/minecraft/lang/{langue}.json"] = b'{"gui.experience.level":""}'
    # la hotbar (182 x 22) : un cadre cerné du contour sur le bleu nuit, neuf cases bordées d'encre
    P = Plan(-91, 91, 0, 22)
    X, Y = P.X, P.Y
    t = P.toile()
    coin = np.maximum(np.maximum(np.abs(X) - 91, np.abs(Y - 11) - 11), np.hypot(np.maximum(np.abs(X) - 88.5, 0), np.maximum(np.abs(Y - 11) - 8.5, 0)) - 2.5)
    t.pose(LISERE, couv(coin))
    t.pose(RAIL, couv(coin + 1))
    for i in range(9):
        cx = -80.0 + 20 * i
        dc = np.maximum(np.abs(X - cx) - 9, np.abs(Y - 11) - 9)
        dc = np.maximum(dc, np.hypot(np.maximum(np.abs(X - cx) - 7.5, 0), np.maximum(np.abs(Y - 11) - 7.5, 0)) - 1.5)
        t.pose(GRIS, couv(dc))
        t.pose(LISERE, couv(dc + 1))
    membres["assets/minecraft/textures/gui/sprites/hud/hotbar.png"] = png(t.rgba())
    # la case choisie (24 x 23, posée un pixel à gauche et au-dessus de sa case) : un cadre blanc éclat cerné du contour
    P = Plan(-12, 12, 0, 23)
    X, Y = P.X, P.Y
    t = P.toile()
    ds = np.maximum(np.abs(X) - 11.5, np.abs(Y - 11) - 11.5)
    ds = np.maximum(ds, np.hypot(np.maximum(np.abs(X) - 9, 0), np.maximum(np.abs(Y - 11) - 9, 0)) - 2.5)
    t.pose(LISERE, couv(ds) * couv(-(ds + 2.5)))
    t.pose(ECLAT, couv(ds + 0.5) * couv(-(ds + 2.0)))
    membres["assets/minecraft/textures/gui/sprites/hud/hotbar_selection.png"] = png(t.rgba())
    empreinte = write_zip(ROOT / "dist" / "CrossfightHud.zip", membres)
    shutil.copyfile(ROOT / "dist" / "CrossfightHud.zip", RES / "hud_pack.zip")
    (RES / "hud_pack.sha1").write_text(empreinte + "\n", encoding="utf-8")
    print("pack du HUD :", len(membres), "fichiers,", (ROOT / "dist" / "CrossfightHud.zip").stat().st_size, "octets, empreinte", empreinte)


def main() -> int:
    if not CARTES.is_dir():
        print("Sans le pack privé (resourcepack-prive/, les cartes des personnages), rien à faire.")
        return 0
    lignes = ["# Genere par tools/build_hud.py : ou poser les images des deux custom HUD (lu par hud/CustomHud.java).",
              f"e {ESPACE0:04x} {ESPACES}"]
    lignes += hud1()
    lignes += hud2()
    (RES / "hud.txt").write_text("\n".join(lignes) + "\n", encoding="utf-8")
    # L'empreinte de la table, dans le pack complet : le plugin ne montre un custom HUD que si le pack qu'il distribue
    # porte celle de son propre hud.txt (un jar mis à jour avant le pack poserait les images de travers).
    (PRIVE / "assets" / NS / "custom_hud.txt").write_text(hashlib.sha1((RES / "hud.txt").read_bytes()).hexdigest() + "\n", encoding="utf-8")
    hausse()
    largeurs()
    pack_hud()
    return 0


if __name__ == "__main__":
    sys.exit(main())
