#!/usr/bin/env python3
"""Le custom HUD 2 tel que kiokou l'a dessiné (sa maquette « 434 », faite à partir de trois packs d'interface achetés),
découpé en couches pour tools/build_hud.py.

Sa maquette est un PNG de 300 x 112, un pixel par pixel d'interface, le milieu du bas de l'écran au milieu de son bas :
la vie part de la pointe sous la tête, fait le tour de l'anneau de gauche et file le long du haut jusqu'au milieu ; la
faim continue jusqu'à l'anneau de droite, où l'ultime se remplit autour de la boule dorée ; l'armure au-dessus, le tube
d'XP collé à la hotbar, et la hotbar elle-même (des cases rouge sombre, le sélecteur doré). Elle est dessinée pleine :
10 cœurs, la faim pleine, l'ultime prêt, 7 points d'armure, l'XP aux 6 dixièmes. Ce module en tire ce qui reste fixe
(le fond, les jauges vides) et ce qui bouge :

  - la vie : la couleur de chaque pixel (ses retouches gardées pixel pour pixel), et, pour chaque position entière le
    long de la jauge, la séparation qui s'y pose avec les bouts des deux crans qui l'entourent (le bout clair et le bout
    sombre, selon la lumière, comme dans sa maquette). Aux 9 places des séparations de 10 cœurs, ce sont ses pixels ;
    ailleurs (plus ou moins de cœurs, ou l'absorption qui fait rétrécir les crans), la même règle que sa maquette.
    L'absorption, ce sont des crans dorés après ceux de la vie (le même dessin, en or) ;
  - la faim et l'ultime : leurs crans ne bougent pas (10 et 4), seuls se remplissent ses pixels ;
  - l'armure : son cadre et ses dix plaques ; l'air, le même cadre aux plaques bleu glacé (pas dessiné par elle) ;
  - le tube d'XP ; la boule de l'ultime (21 états, de 0 à 100 %, en pixels comme la barre) ;
  - la hotbar : les deux images de Minecraft (hud/hotbar et hud/hotbar_selection) que le petit pack du HUD 2 fait
    pointer vers celles-ci.

Entrées (privées, jamais versionnées) : prive/hud2/434.png et prive/ui_packs/ (le sélecteur doré du pack gothique, le
tube du pack SteamPunk). Le code et les couleurs ajoutées ici sont versionnables ; les images qu'il fabrique ne vont que
dans le pack privé (resourcepack-prive/).
"""
import math
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
MAQUETTE = ROOT / "prive" / "hud2" / "434.png"
PACKS = ROOT / "prive" / "ui_packs"
SELECTEUR = PACKS / "gothic_pixel_ui" / "gothic_pixel_ui_free_v_1-0-2" / "split_assets" / "frames and bars" / "small_selector_01.png"
TUBE = PACKS / "steampunk" / "Ultimate SteamPunk Gui 1.1" / "Settings" / "Slider" / "horizontal"


def disponible():
    return MAQUETTE.is_file() and SELECTEUR.is_file() and (TUBE / "Slider.png").is_file()


W, H = 300, 112
X, Y = np.meshgrid(np.arange(W) + 0.5 - 150, 112 - (np.arange(H) + 0.5))
GX, GY = np.meshgrid(np.arange(W), np.arange(H))
DEMI, RA, RI = 4.5, 13.5, 9.0
YB = 22 + 6 + DEMI                        # l'axe de la vie et de la faim
CY = YB - RA                              # le centre des deux anneaux
CX = -101.0                               # celui de gauche (celui de droite en miroir)
YQ = CY - RA                              # l'axe des deux queues, sous les anneaux

# la vie : de la pointe de la queue (sous la tête), autour de l'anneau, puis le long du haut jusqu'au milieu
L_QC = -94.0 - CX
S_ARC = L_QC + math.pi * RA
LONG = S_ARC + (-4.0 - CX)
L_VIE = int(math.ceil(LONG))
# la faim se vide par son bout gauche ; l'ultime se remplit depuis la pointe de sa queue, autour de la boule
LONG_F = 93.0
S_ULT = L_QC + RA * (math.pi - math.asin(3.0 / RA))

# les palettes de sa maquette : hi la rangée claire, fin le bout orangé, mi le milieu, mi_fin le bout sombre, sh l'ombre
# (tramée une colonne sur deux)
VIE = dict(hi=(255, 213, 65), fin=(250, 106, 10), mi=(180, 32, 42), mi_fin=(59, 23, 37), sh=((115, 23, 45), (59, 23, 37)))
OR = dict(hi=(255, 253, 184), fin=(255, 236, 112), mi=(255, 204, 68), mi_fin=(130, 58, 22), sh=((200, 96, 28), (130, 58, 22)))
FAIM = dict(hi=(255, 238, 120), fin=(250, 160, 30), mi=(222, 108, 26), mi_fin=(76, 40, 22), sh=((150, 70, 26), (76, 40, 22)))
ULT = dict(hi=(244, 176, 255), fin=(208, 112, 255), mi=(150, 70, 240), mi_fin=(40, 22, 84), sh=((84, 40, 160), (40, 22, 84)))
VIDE = ((30, 20, 28), (30, 20, 28), (20, 14, 20))        # le canal vide, par rang
NOIR = (0, 0, 0)
CREUX = (16, 14, 24)                                      # le creux de la tête
# l'or de l'absorption, ton pour ton : la vie dorée
VERS_OR = {VIE["hi"]: OR["hi"], VIE["fin"]: OR["fin"], VIE["mi"]: OR["mi"], VIE["sh"][0]: OR["sh"][0], VIE["mi_fin"]: OR["mi_fin"]}
REFLET = (255, 255, 236)                                  # le reflet qui passe sur les crans dorés
# la vie basse chauffée à blanc, à chaque coup du cœur : chaque ton de la vie vers un ton plus clair, la teinte qui tourne
# vers le rose
BLANC = dict(hi=(255, 252, 238), fin=(255, 224, 184), mi=(255, 150, 132), mi_fin=(132, 30, 58), sh=((226, 62, 96), (132, 30, 58)))
VERS_BLANC = {VIE["hi"]: BLANC["hi"], VIE["fin"]: BLANC["fin"], VIE["mi"]: BLANC["mi"], VIE["sh"][0]: BLANC["sh"][0],
              VIE["mi_fin"]: BLANC["mi_fin"]}
# les plaques de l'armure (sa maquette), et celles de l'air, en bleu glacé
ACIER = [(232, 240, 250), (190, 205, 225), (120, 140, 170), (52, 62, 86)]
ACIER_VIDE = ((24, 26, 40), (18, 18, 28))
GLACE = [(226, 252, 255), (156, 226, 248), (78, 172, 216), (26, 80, 122)]
GLACE_VIDE = ((16, 30, 46), (10, 20, 32))
JOINT = (12, 12, 20)                                      # entre deux plaques
# la boule de l'ultime : l'or, le verre vide, la surface de l'or, les chiffres
BOULE_OR = [(130, 58, 22), (176, 84, 24), (232, 150, 40), (255, 204, 68), (255, 236, 112), (255, 253, 200)]
BOULE_VERRE = [(30, 18, 30), (48, 28, 44), (72, 44, 60), (100, 66, 84)]
BOULE_SURFACE = (255, 244, 200)
BOULE_TEXTE, BOULE_CERNE = (255, 236, 150), (40, 22, 30)
METAL = {(199, 176, 139), (160, 134, 98), (121, 103, 85), (66, 57, 52), (50, 43, 40)}
METAL_CLAIR = (199, 176, 139)
NIVEAU = (150, 255, 240)                                  # le chiffre du niveau, et son cerne
CERNE_NIVEAU = (14, 22, 30)
CHIFFRES = {
    "0": ["111", "101", "101", "101", "111"], "1": ["111", "011", "011", "011", "011"], "2": ["111", "001", "111", "100", "111"],
    "3": ["111", "001", "111", "001", "111"], "4": ["101", "101", "111", "001", "001"], "5": ["111", "100", "111", "001", "111"],
    "6": ["111", "100", "111", "101", "111"], "7": ["111", "001", "001", "001", "001"], "8": ["111", "101", "111", "101", "111"],
    "9": ["111", "101", "111", "001", "111"], "%": ["101", "001", "010", "100", "101"]}
UN_ETROIT = ["01", "11", "01", "01", "01"]               # le 1 étroit, pour que « 100% » tienne dans la boule

# où sont les pièces dans la maquette (colonne, rangée du coin haut gauche)
HOTBAR = (59, 90)                         # la hotbar de Minecraft (182 x 22), au pixel près
CASE = (219, 90)                          # sa dernière case (22 x 22), que rien ne recouvre
SEL = (58, 89)                            # le sélecteur (Minecraft le pose 1 pixel en haut à gauche de la case)
ARMURE = (100, 62, 101, 13)               # la barre d'armure : colonne, rangée, largeur, hauteur visible
PLAQUES = (107, 68, 87)                   # ses plaques : première colonne, première rangée (4 de haut), longueur
XP = (59, 84, 182)                        # le tube d'XP (6 de haut ; sa dernière rangée est peinte en noir)
BOULE = (251, 93)                         # le centre de la boule (un coin de pixel)
NUMERO = (145, 154)                       # les colonnes du chiffre du niveau (flouté dans sa maquette)


def tons(palette):
    return {palette["hi"], palette["fin"], palette["mi"], palette["mi_fin"], *palette["sh"]}


def cle(a):
    return a[..., 0] * 65536 + a[..., 1] * 256 + a[..., 2]


def parmi(a, couleurs):
    return np.isin(cle(a), [r * 65536 + g * 256 + b for r, g, b in couleurs]) & (a[..., 3] > 0)


def egal(a, c):
    return (a[..., 0] == c[0]) & (a[..., 1] == c[1]) & (a[..., 2] == c[2]) & (a[..., 3] > 0)


def decale(m, dx, dy):
    """out[y, x] = m[y + dy, x + dx] (faux hors de l'image)."""
    out = np.zeros_like(m)
    ys = slice(max(0, -dy), H - max(0, dy))
    xs = slice(max(0, -dx), W - max(0, dx))
    yd = slice(max(0, dy), H - max(0, -dy))
    xd = slice(max(0, dx), W - max(0, -dx))
    out[ys, xs] = m[yd, xd]
    return out


def separations(m, noir, ecart=1):
    """Les pixels noirs pris entre deux pixels de m qui se font face (à gauche et à droite, en haut et en bas, ou en
    diagonale), séparés par au plus `ecart` pixels noirs : les séparations noires d'une jauge."""
    out = np.zeros_like(m)
    for dx, dy in ((1, 0), (0, 1), (1, 1), (1, -1)):
        out |= decale(m, -dx, -dy) & decale(m, dx, dy)
        if ecart >= 2:
            out |= decale(m, -dx, -dy) & decale(noir, dx, dy) & decale(m, 2 * dx, 2 * dy)
            out |= decale(m, -2 * dx, -2 * dy) & decale(noir, -dx, -dy) & decale(m, dx, dy)
    return out & noir


def rang_droit(t):
    """En travers d'une barre droite (t de -1 en bas à 1 en haut) : 0 la rangée claire, 1 le milieu, 2 l'ombre."""
    return np.where(t > 1 / 3, 0, np.where(t < -1 / 3, 2, 1))


def tramee(p):
    """L'ombre de la palette, tramée une colonne sur deux."""
    return np.where((GX % 2 == 0)[..., None], np.array(p["sh"][0]), np.array(p["sh"][1]))


def rang_des_tons(a, p):
    """Le rang d'un pixel d'après sa couleur (sur les anneaux, qu'elle a redessinés à la main)."""
    return np.where(egal(a, p["hi"]), 0, np.where(parmi(a, {*p["sh"], p["mi_fin"]}), 2, 1))


def rgba(couleurs, masque):
    out = np.zeros((H, W, 4), np.uint8)
    out[masque, :3] = np.asarray(couleurs)[masque] if np.ndim(couleurs) == 3 else couleurs
    out[masque, 3] = 255
    return out


class Maquette:
    def __init__(self, chemin=MAQUETTE):
        a = np.array(Image.open(chemin).convert("RGBA")).astype(int)
        assert a.shape == (H, W, 4), a.shape
        self.brute = a.copy()
        # le bout de la vie, contre le chiffre du niveau : elle l'avait flouté avec le chiffre ; on lui rend le bout
        # sombre de sa maquette (le même que la colonne d'avant)
        for y in (78, 79, 80):
            a[y, NUMERO[0], :3] = a[y, NUMERO[0] - 1, :3]
        self.a = a
        noir = egal(a, NOIR)
        self.hotbar = (GX >= HOTBAR[0]) & (GX < HOTBAR[0] + 182) & (GY >= HOTBAR[1])

        # ---- la vie
        vie = parmi(a, tons(VIE)) & (X < -3) & ~self.hotbar
        self.sep10 = separations(vie, noir, 2)          # ses séparations de 10 cœurs (jusqu'à 2 pixels de noir)
        self.vie = vie | self.sep10
        rl = np.hypot(X - CX, Y - CY)
        queue = (X > CX) & (Y < CY)
        droit = (X > CX) & (Y >= CY)
        arc = X <= CX
        ang = np.arctan2(np.maximum(-(X - CX), 0), -(Y - CY))
        self.s = np.where(queue, np.clip(-94.0 - X, 0, L_QC), np.where(arc, L_QC + RA * ang, S_ARC + (X - CX)))
        self.e = np.where(arc, rl / RA, 1.0)
        self.arc, self.rl, self.ang = arc, rl, ang
        # le sens de la lumière le long de la jauge (sa maquette : la lumière est-elle du côté où la jauge avance ?)
        self.accent = np.where(queue, 1.0, np.where(droit, -1.0, np.sin(ang + math.pi / 6)))
        self.s10 = [k * LONG / 10 for k in range(1, 10)]
        self.p10 = [round(v) for v in self.s10]
        self.fenetre = {p: self.vie & (np.abs(self.s - sk) * self.e < 2.0) for p, sk in zip(self.p10, self.s10)}
        cache = self.vie & ((self.s * self.e < 1.5) | (self.s >= LONG - 1.5))     # les deux bouts de la jauge
        for f in self.fenetre.values():
            cache |= f
        self.base = self._base_vie(cache, queue)
        tv = np.where(queue, (Y - YQ) / 1.5, (Y - YB) / 1.5)
        self.rang = np.where(arc, rang_des_tons(np.dstack([self.base, np.full((H, W), 255)]), VIE), rang_droit(tv))
        self.base_or = np.zeros_like(self.base)
        self.base_blanc = np.zeros_like(self.base)
        for y, x in zip(*np.nonzero(self.vie)):
            self.base_or[y, x] = VERS_OR[tuple(self.base[y, x])]
            self.base_blanc[y, x] = VERS_BLANC[tuple(self.base[y, x])]

        # ---- la faim : se vide par son bout gauche ; ses 9 séparations ne bougent pas
        self.faim = parmi(a, tons(FAIM)) & (X > 0) & ~self.hotbar
        self.faim_sep = separations(self.faim, noir)
        self.sf = np.clip(97.0 - X, 0, LONG_F)
        self.rang_f = rang_droit((Y - YB) / 1.5)

        # ---- l'ultime : autour de la boule, en 4 quarts
        self.ult = parmi(a, tons(ULT)) & (X > 0) & ~self.hotbar
        self.ult_sep = separations(self.ult, noir)
        queue_u = (X < -CX) & (Y < CY)
        au = np.arctan2(np.maximum(X + CX, 0), -(Y - CY))
        self.su = np.where(queue_u, np.clip(X - 94.0, 0, L_QC), L_QC + RA * au)
        self.rang_u = np.where(queue_u, rang_droit((Y - YQ) / 1.5), rang_des_tons(a, ULT))

        # ---- le creux de la tête
        self.trou = egal(a, CREUX) & (rl < RI + 1.5)

    def _base_vie(self, cache, queue):
        """La couleur de chaque pixel de la vie hors des séparations : la sienne ; là où, à 10 cœurs, une séparation
        ou le bout d'un cran la cache, celle de sa rangée (sur les barres droites), ou celle du pixel le plus proche à
        la même hauteur dans l'anneau, de part ou d'autre de la séparation."""
        a = self.a[..., :3]
        base = np.where(self.vie[..., None], a, 0)
        tv = np.where(queue, (Y - YQ) / 1.5, (Y - YB) / 1.5)
        r = rang_droit(tv)
        droite = np.where((r == 0)[..., None], np.array(VIE["hi"]), np.where((r == 1)[..., None], np.array(VIE["mi"]), tramee(VIE)))
        m = cache & ~self.arc
        base[m] = droite[m]
        ys2, xs2 = np.nonzero(self.vie & ~cache & ~egal(self.a, NOIR))
        for y, x in zip(*np.nonzero(cache & self.arc)):
            ds = np.abs(self.s[ys2, xs2] - self.s[y, x])
            cout = ds * self.e[y, x] + 3 * np.abs(self.rl[ys2, xs2] - self.rl[y, x])
            j = int(np.argmin(np.where(ds < 6, cout, 1e9)))
            base[y, x] = a[ys2[j], xs2[j]]
        reste = {tuple(int(v) for v in c) for c in base[self.vie]} - {VIE["hi"], VIE["mi"], *VIE["sh"]}
        assert not reste, f"des bouts de crans restent dans le fond de la vie : {reste}"
        return base

    # ---- les couches de la vie

    def vide_vie(self):
        return np.array(VIDE)[self.rang]

    def _bout(self, y, x, clair, palette, base):
        """La couleur d'un pixel au bout d'un cran : rang 0 (la rangée claire), son bout sombre vire à l'orangé ; rang
        1, son bout clair est orangé, son bout sombre presque noir ; rang 2 (l'ombre), son bout sombre aussi."""
        r = self.rang[y, x]
        if r == 0:
            return tuple(base[y, x]) if clair else palette["fin"]
        if r == 1:
            return palette["fin"] if clair else palette["mi_fin"]
        return tuple(base[y, x]) if clair else palette["mi_fin"]

    def _trait(self, p):
        """Les pixels d'une séparation en p : tout droit sur la queue et le haut, en rayon sur l'anneau."""
        if p <= L_QC or p >= S_ARC:
            d = self.s - p
            return self.vie & ~self.arc & (d >= -0.5) & (d < 0.5)
        ak = (p - L_QC) / RA
        norme = max(abs(math.cos(ak)), abs(math.sin(ak)))
        return self.vie & self.arc & (np.abs(self.rl * np.sin(self.ang - ak)) < 0.5 * norme) & (np.abs(self.ang - ak) < 0.4)

    def poses(self, p):
        """Ce qui se pose à la position p (entière, de 0 à L_VIE) de la vie : « a_* », la séparation avec le bout du
        cran qui finit là (de vie, d'or, ou rien qu'un trait noir quand ce cran est vide) ; « b_* », le bout du cran qui
        commence là. Les crans de vie ont aussi leur version chauffée à blanc (« a_blanc », « b_blanc ») pour la vie
        basse. En 0, le début de la jauge ; en L_VIE, sa fin (pas de trait). Des tableaux rgba de la maquette."""
        out = {k: np.zeros((H, W, 4), np.uint8) for k in ("a_vie", "a_or", "a_vide", "b_vie", "b_or", "a_blanc", "b_blanc")}
        if p in self.fenetre and 0 < p < L_VIE:
            # ses pixels
            sk = self.s10[self.p10.index(p)]
            for y, x in zip(*np.nonzero(self.fenetre[p])):
                c = tuple(int(v) for v in self.a[y, x, :3])
                if c == NOIR:
                    for k in ("a_vie", "a_or", "a_vide", "a_blanc"):
                        out[k][y, x] = (0, 0, 0, 255)
                    continue
                cote = "a" if self.s[y, x] < sk else "b"
                out[cote + "_vie"][y, x] = (*c, 255)
                out[cote + "_or"][y, x] = (*VERS_OR[c], 255)
                out[cote + "_blanc"][y, x] = (*VERS_BLANC[c], 255)
            return out
        rien = np.zeros((H, W), bool)
        if p <= 0:
            fin, debut, trait = rien, self.vie & (self.s * self.e < 1.5), rien
        elif p >= L_VIE:
            fin, debut, trait = self.vie & (self.s - LONG >= -1.5), rien, rien
        else:
            trait = self._trait(p)
            d = (self.s - p) * self.e
            fin = self.vie & ~trait & (d >= -1.5) & (d < -0.5)
            debut = self.vie & ~trait & (d >= 0.5) & (d < 1.5)
        for palette, base, suffixe in ((VIE, self.base, "_vie"), (OR, self.base_or, "_or"), (BLANC, self.base_blanc, "_blanc")):
            for y, x in zip(*np.nonzero(fin)):
                out["a" + suffixe][y, x] = (*self._bout(y, x, self.accent[y, x] > 0, palette, base), 255)
            for y, x in zip(*np.nonzero(debut)):
                out["b" + suffixe][y, x] = (*self._bout(y, x, self.accent[y, x] <= 0, palette, base), 255)
            out["a" + suffixe][trait] = (0, 0, 0, 255)
        out["a_vide"][trait] = (0, 0, 0, 255)
        return out

    def reflet(self, q):
        """Le reflet qui passe sur les crans dorés, en q : une bande d'un pixel et demi le long de la jauge."""
        d = self.s - q
        return rgba(REFLET, self.vie & (d >= 0) & (d < 1.6))


# ---------------------------------------------------------------------------------------------------------------------
# Les pièces des packs (lues à la construction ; elles ne vont que dans le pack privé)
# ---------------------------------------------------------------------------------------------------------------------

def tube_xp(part):
    """Le tube d'XP du pack SteamPunk, étiré à 182 de large (les 3 colonnes de chaque bout gardées), rempli à part."""
    largeur = XP[2]

    def etire(nom):
        im = Image.open(TUBE / nom).convert("RGBA")
        out = Image.new("RGBA", (largeur, im.height))
        out.paste(im.crop((0, 0, 3, im.height)), (0, 0))
        out.paste(im.crop((3, 0, 26, im.height)).resize((largeur - 6, im.height), Image.NEAREST), (3, 0))
        out.paste(im.crop((26, 0, 29, im.height)), (largeur - 3, 0))
        return out

    t, f = etire("Slider.png"), etire("Slider_bar.png")
    coupe = int(2 + (largeur - 4) * part)
    t.alpha_composite(f.crop((0, 0, coupe, f.height)), (0, 0))
    return np.array(t).astype(int)


def selecteur():
    return np.array(Image.open(SELECTEUR).convert("RGBA")).astype(int)


def plaques(couleurs, vides, n, nombre=10):
    """Les plaques de l'armure (huit : les crans de la progression) ou de l'air (dix) : n pleines, les autres vides ;
    le joint entre deux."""
    x0, y0, longueur = PLAQUES
    out = np.zeros((H, W, 4), np.uint8)
    pas = longueur / nombre
    out[y0:y0 + 4, x0:x0 + longueur] = (*JOINT, 255)
    for k in range(nombre):
        xa, xb = x0 + round(k * pas), x0 + round((k + 1) * pas) - 1
        for dy in range(4):
            for x in range(xa, xb):
                if k < n:
                    c = couleurs[dy] if x < xb - 1 else couleurs[min(3, dy + 1)]
                else:
                    c = vides[0] if dy < 3 else vides[1]
                out[y0 + dy, x] = (*c, 255)
    return out


# ---------------------------------------------------------------------------------------------------------------------
# La boule de l'ultime
# ---------------------------------------------------------------------------------------------------------------------

def logement(a):
    """Le creux de la boule dans l'anneau de droite : l'anneau de métal (rayon 9 à 11,5, symétrisé), puis 1 pixel de
    noir contre le métal, le reste pour la boule. Rend (pixels de la boule, pixels noirs)."""
    cx, cy = BOULE
    metal = set()
    for y in range(cy - 15, cy + 16):
        for x in range(cx, cx + 19):
            if tuple(int(v) for v in a[y, x, :3]) in METAL and a[y, x, 3] > 0 and 9 < math.hypot(x + 0.5 - cx, y + 0.5 - cy) < 11.5:
                metal.add((x, y))
    metal |= {(2 * cx - 1 - x, y) for x, y in metal}
    metal |= {(x, 2 * cy - 1 - y) for x, y in metal}
    vu, pile = set(), [(cx, cy)]
    while pile:
        p = pile.pop()
        if p in vu or p in metal:
            continue
        assert math.hypot(p[0] + 0.5 - cx, p[1] + 0.5 - cy) <= 11.5, "le creux de la boule fuit hors de l'anneau"
        vu.add(p)
        x, y = p
        pile += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]
    noirs = {p for p in vu if any(q in metal for q in ((p[0] + 1, p[1]), (p[0] - 1, p[1]), (p[0], p[1] + 1), (p[0], p[1] - 1)))}
    return vu - noirs, noirs


def boule(charge, dedans, noirs):
    """La boule à charge % (0 à 100) : l'or monte depuis le bas (sa surface d'un pixel clair), le verre vide au-dessus,
    la lumière en haut à gauche, et le pourcentage en chiffres de 3 x 5 au milieu."""
    cx, cy = BOULE
    out = np.zeros((H, W, 4), np.uint8)
    for x, y in noirs:
        out[y, x] = (*NOIR, 255)
    lum = np.array([-0.55, -0.6, 0.58])
    lum /= np.linalg.norm(lum)
    y0, y1 = min(y for _, y in dedans), max(y for _, y in dedans)
    n = y1 - y0 + 1
    niveau = y0 + n - 1 - (n - 2) * min(charge, 100) / 100.0
    rs = 9.2
    for x, y in dedans:
        dx, dy = x + 0.5 - cx, y + 0.5 - cy
        nz = math.sqrt(max(0.0, 1 - (math.hypot(dx, dy) / rs) ** 2))
        v = float(np.dot([dx / rs, dy / rs, nz], lum))
        if charge >= 100 or y + 0.5 > niveau:
            k = int(np.clip(round(1 + v * 4.2), 0, 4))
            if (x - (cx - 5)) ** 2 + (y - (cy - 5)) ** 2 <= 2 and charge > 0:
                k = 5
            c = BOULE_OR[k]
        else:
            c = BOULE_VERRE[int(np.clip(round(1 + v * 2.2), 0, 3))]
        out[y, x] = (*c, 255)
    if 0 < charge < 100:
        yy = int(math.floor(niveau))
        for x, y in dedans:
            if y == yy:
                out[y, x] = (*BOULE_SURFACE, 255)
    texte = f"{int(charge)}%"
    glyphes = [UN_ETROIT if (c == "1" and len(texte) == 4) else CHIFFRES[c] for c in texte]
    espaces = [1] * (len(glyphes) - 1)
    espaces[-1] = 1 if len(texte) == 4 else 2
    largeur = sum(len(g[0]) for g in glyphes) + sum(espaces)
    assert largeur % 2 == 0, largeur
    x = cx - largeur // 2
    masque = set()
    for i, g in enumerate(glyphes):
        for j, ligne in enumerate(g):
            for k, b in enumerate(ligne):
                if b == "1":
                    masque.add((x + k, cy - 3 + j))
        x += len(g[0]) + (espaces[i] if i < len(espaces) else 0)
    for px, py in masque:
        for ddy in (-1, 0, 1):
            for ddx in (-1, 0, 1):
                q = (px + ddx, py + ddy)
                if q in dedans and q not in masque:
                    out[q[1], q[0]] = (*BOULE_CERNE, 255)
    for px, py in masque:
        assert (px, py) in dedans
        out[py, px] = (*BOULE_TEXTE, 255)
    return out


# ---------------------------------------------------------------------------------------------------------------------
# Toutes les couches
# ---------------------------------------------------------------------------------------------------------------------

class Couches:
    """Les couches du HUD 2, sur la grille de la maquette (rgba de 0 à 255, H x W), et leurs tracés."""

    def __init__(self, chemin=MAQUETTE):
        self.m = m = Maquette(chemin)
        a = m.a
        noir = egal(a, NOIR)
        fond = a.copy()

        # la hotbar : celle de Minecraft (le petit pack du HUD 2 la fait pointer vers ces deux images)
        case = a[CASE[1]:CASE[1] + 22, CASE[0]:CASE[0] + 22].astype(np.uint8)
        self.hotbar_png = np.zeros((22, 182, 4), np.uint8)
        for i in range(9):
            self.hotbar_png[:, 20 * i:20 * i + 22] = case
        sel = selecteur()
        self.selection_png = np.zeros((23, 24, 4), np.uint8)
        self.selection_png[:, :23] = sel
        fond[m.hotbar] = 0
        # ce que cache le sélecteur hors de la hotbar (sa rangée du haut et sa colonne de gauche) : le noir du cadre
        for y in range(23):
            for x in range(23):
                gx, gy = SEL[0] + x, SEL[1] + y
                if not m.hotbar[gy, gx] and sel[y, x, 3] > 0:
                    fond[gy, gx] = (*NOIR, 255)

        # la vie, la faim et l'ultime : leurs canaux vides ; les séparations fixes de la faim et de l'ultime restent
        fond[m.vie, :3] = m.vide_vie()[m.vie]
        fond[m.faim, :3] = np.array(VIDE)[m.rang_f][m.faim]
        fond[m.ult, :3] = np.array(VIDE)[m.rang_u][m.ult]

        # l'armure : son cadre (sans la rangée que recouvre le haut du cadre de la vie, sauf sa bosse du milieu)
        cx, cy, w, h = ARMURE
        boite = np.zeros((H, W), bool)
        boite[cy:cy + h, cx:cx + w] = True
        bosse = np.zeros((H, W), bool)
        bosse[cy + h, cx:cx + w] = True
        bosse &= (a[..., 3] > 0) & ~noir
        armure = boite & (a[..., 3] > 0) | bosse
        self.armure = np.where(armure[..., None], a, 0).astype(np.uint8)
        plq = plaques(ACIER, ACIER_VIDE, 0, 8)
        pm = plq[..., 3] > 0
        self.armure[pm] = plq[pm]
        fond[boite] = 0
        fond[bosse] = (*NOIR, 255)
        x0, y0, longueur = PLAQUES
        self.armure_s = np.where(pm, GX - x0 + 0.5, -1.0)
        pleines = plaques(ACIER, ACIER_VIDE, 8, 8)
        self.armure_plein = np.where((pm & ~egal(pleines.astype(int), JOINT))[..., None], pleines, 0).astype(np.uint8)
        self.armure_long = float(longueur)
        # l'air : le même cadre, ses plaques en glace ; il se vide vers la droite
        air = self.armure.copy()
        pv = plaques(GLACE, GLACE_VIDE, 0)
        air[pm] = pv[pm]
        self.air = air
        pg = plaques(GLACE, GLACE_VIDE, 10)
        self.air_plein = np.where((pm & ~egal(pg.astype(int), JOINT))[..., None], pg, 0).astype(np.uint8)
        self.air_s = np.where(pm, x0 + longueur - GX - 0.5, -1.0)
        lignes = np.nonzero(armure.any(axis=1))[0]
        self.armure_lignes = (int(lignes.min()), int(lignes.max()))

        # le tube d'XP : vide dans le fond (sa dernière rangée peinte en noir) ; le remplissage, colonne par colonne
        xx, xy, xl = XP
        vide, plein = tube_xp(0.0), tube_xp(1.0)
        th = vide.shape[0]
        zone = np.zeros((H, W), bool)
        zone[xy:xy + th, xx:xx + xl] = True
        tv, tp = np.zeros((H, W, 4), int), np.zeros((H, W, 4), int)
        tv[xy:xy + th, xx:xx + xl] = vide
        tp[xy:xy + th, xx:xx + xl] = plein
        rempli = zone & (tv != tp).any(axis=2) & ~noir & (GY < xy + th - 1)
        fond[rempli] = tv[rempli]
        self.xp_plein = np.where(rempli[..., None], tp, 0).astype(np.uint8)
        self.xp_s = np.where(rempli, GX - xx - 2 + 0.5, -1.0)
        self.xp_long = float(xl - 4)

        # la boule de l'ultime, en 21 états (de 0 à 100 % par pas de 5 ; le dernier, prêt)
        dedans, noirs = logement(a)
        self.boules = [boule(5 * k, dedans, noirs) for k in range(21)]
        for x, y in dedans | noirs:
            fond[y, x] = 0

        # le chiffre du niveau : son cadre refait dessous (le métal en haut et en bas, du noir autour du chiffre)
        n0, n1 = NUMERO
        for x in range(n0, n1):
            for y in range(75, 84):
                if m.vie[y, x]:
                    continue
                fond[y, x] = (*(METAL_CLAIR if y in (76, 82) else NOIR), 255)
        self.fond = fond.astype(np.uint8)

    # ---- les jauges

    def vie_plein(self):
        return rgba(self.m.base, self.m.vie)

    def or_plein(self):
        return rgba(self.m.base_or, self.m.vie)

    def vie_blanche(self):
        return rgba(self.m.base_blanc, self.m.vie)

    def faim_plein(self):
        m = self.m
        return rgba(m.a[..., :3], m.faim)

    def ult_plein(self):
        m = self.m
        return rgba(m.a[..., :3], m.ult)


def recompose(c, vie=20, maxi=20, faim=20, ult=100, armure=5, xp=0.6):
    """La maquette refaite à partir des couches (sans tête ni chiffre), pour la comparer à la sienne : elle doit
    revenir pixel pour pixel à 10 cœurs pleins, la faim pleine, l'ultime prêt, 7 plaques d'armure et l'XP à 0,6."""
    m = c.m
    out = c.fond.astype(int)

    def pose(im, masque=None):
        im = im.astype(int)
        p = im[..., 3] > 0 if masque is None else masque & (im[..., 3] > 0)
        out[p] = im[p]

    f = round(vie / maxi * LONG) if vie < maxi else L_VIE
    pose(c.vie_plein(), m.s < f)
    heart = LONG * 2 / maxi
    k = 1
    while k * 2 < maxi:
        at = round(k * heart)
        k += 1
        if at <= 0 or at >= L_VIE:
            continue
        p = m.poses(at)
        pose(p["a_vie"] if at <= f else p["a_vide"])
        if f >= at + 2:
            pose(p["b_vie"])
    if f >= 2:
        pose(m.poses(0)["b_vie"])
    if f >= L_VIE:
        pose(m.poses(L_VIE)["a_vie"])
    pose(c.faim_plein(), m.sf < round(faim / 20 * LONG_F) if faim < 20 else m.faim)
    pose(c.ult_plein(), m.su < round(ult / 100 * S_ULT) if ult < 100 else m.ult)
    if armure > 0:
        pose(c.armure)
        pose(c.armure_plein, c.armure_s < round(armure / 8 * c.armure_long))
    pose(c.boules[20 if ult >= 100 else min(19, int(ult / 5))])
    pose(c.xp_plein, c.xp_s < int((XP[2] - 4) * xp))
    hb = np.zeros((H, W, 4), int)
    hb[HOTBAR[1]:HOTBAR[1] + 22, HOTBAR[0]:HOTBAR[0] + 182] = c.hotbar_png
    sel = np.zeros((H, W, 4), int)
    sel[SEL[1]:SEL[1] + 23, SEL[0]:SEL[0] + 24] = c.selection_png
    dessous = np.zeros((H, W, 4), int)
    for im in (hb, sel):
        p = im[..., 3] > 0
        dessous[p] = im[p]
    p = out[..., 3] > 0
    dessous[p] = out[p]
    return dessous.astype(np.uint8)
