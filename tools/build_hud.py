#!/usr/bin/env python3
"""Les deux « custom HUD » au choix du joueur (/cf hud), dessinés par la barre d'action dans des polices d'images.

Usage :  python3 tools/build_hud.py            puis python3 tools/build_pack.py

Minecraft écrit la barre d'action au-dessus de la hotbar, centrée, après avoir dessiné tout son HUD. Un caractère d'une
police d'images y est posé à une hauteur fixe au-dessus du bas de l'écran (son « ascent ») : en écrivant des images et
des espaces de largeur choisie (même négative), le plugin (hud/CustomHud.java) compose donc un HUD entier, collé à la
hotbar quelle que soit la taille de la fenêtre. Ce script fabrique ces images, 4 fois plus fines qu'un pixel
d'interface (la taille réelle sur un écran 1080p), et la table qui dit au plugin où poser chacune.

La peinture du custom HUD 1 : du pixel art sur la grille des icônes de capacité (un pixel du dessin vaut un demi-pixel d'interface),
sans bord lissé ni pixel à moitié transparent, dans la direction gothique et tech voulue pour la charte (beaucoup de
noir, du rouge et du bleu, des couleurs vives). Un contour noir, un noir teinté pour chaque jauge vide : la vie en
rouge (chauffée à blanc quand elle est basse), la faim en orange, l'armure en bleu, l'air en bleu glacé, l'expérience
en cyan, l'absorption en or, l'ultime en violet. La vie, la faim et l'ultime coulent dans un cadre de métal doré qui
fait le tour des barres, des anneaux, de la tête et de la boule ; chacune y est un tube (un filet vif du côté de la
lumière, la couleur de base, une ombre du côté opposé) coupé en segments par des traits noirs droits, et chaque segment
plein finit par un éclat : son filet s'éclaircit, puis une colonne claire, blanche sur le filet. Le même éclat marque
le front du remplissage. L'armure, l'air et l'XP restent hors du cadre, en aplats à quatre tons (un liseré clair du côté de la
lumière, un ton vif, la couleur de base, une ombre), l'armure et l'air avec des séparations penchées. Autour de la
hotbar, des coins coupés et un filet de néon rouge et bleu ; un petit fantôme pour les personnages sans portrait.

Les règles de pixel art suivies : une seule lumière pour tout le HUD (LUM : d'en haut, un peu à gauche ; pas d'ombre qui
suit tout le contour d'une forme) ; au moins trois tons par couleur, dont la teinte tourne au lieu de seulement
s'éclaircir (ombre vers le violet ou le bleu, lumière vers l'orange ou le jaune) ; pas de « double » sur un trait d'un
pixel (voisin4, couches) ; des courbes aux paliers qui ne font que raccourcir (demi_largeurs, cercle_net) ; la même
épaisseur partout à l'œil : le cadre est pris rang par rang depuis le bord (rangs), et sur un anneau l'ombrage suit le
bord en arcs de cercle (eclaire) et les séparations gardent leur épaisseur au lieu de s'évaser (ecart_d_arc) ; au
pied de l'anneau du custom HUD 1, elles tournent en éventail autour du coin du canal, d'un bord du cadre à l'autre
(posées tout droit quand elles tombent presque à l'horizontale).

  custom HUD 1   la tête au milieu ; la vie monte à gauche jusqu'en haut de l'anneau qui l'entoure, la faim en miroir à
                 droite, l'armure au-dessus de la vie, l'air au-dessus de la faim, la barre d'XP à sa place de Minecraft.
                 L'ultime reste sur l'orbe au dragon du coin de l'écran (hud/EffectHud.java).
  custom HUD 2   la maquette de kiokou (prive/hud2/434.png, dessinée avec les trois packs d'interface qu'elle a
                 achetés), découpée en couches par tools/hud434.py : la tête dans le creux de l'anneau de vie à gauche,
                 la vie en crans de deux points de vie (l'absorption en crans dorés à leur suite, dans la même jauge),
                 la faim à la suite, l'armure au-dessus, le tube d'XP collé à la hotbar, le niveau au milieu, et à
                 droite l'ultime autour de la boule dorée. Sa hotbar et sa case choisie remplacent celles de Minecraft.

Une barre qui se remplit est découpée le long de son tracé en tronçons d'une quinzaine de pixels ; chaque tronçon a une
image par pixel de remplissage. Le plugin écrit les tronçons pleins, puis celui où s'arrête la valeur. Les séparations
entre les cœurs dépendent du nombre de cœurs du personnage : ce sont des images à part, une par position.

Écrit, dans le pack complet seulement (resourcepack-prive/, jamais versionné : les têtes viennent des cartes des
personnages, la boule de l'orbe et tout le custom HUD 2 des packs d'interface achetés) :
  assets/crossfight/font/custom_hud1.json, custom_hud2.json        les deux polices du HUD
  assets/crossfight/font/custom_hud_texte.json, custom_hud_icones.json   le texte et les icônes du jeu, 9 pixels plus haut
                                                                   (les messages de la barre d'action, au-dessus du HUD 1)
  assets/crossfight/textures/font/custom_hud/...                   leurs images
  assets/crossfight/textures/gui/hud2/hotbar.png, hotbar_selection.png   la hotbar du custom HUD 2 (182 x 22) et sa
                                                                   case choisie (24 x 23)
  assets/crossfight/custom_hud.txt                                 l'empreinte de hud.txt : le plugin vérifie que le pack
                                                                   qu'il distribue a bien les images de sa table
Écrit, versionné (des nombres et mes propres dessins) :
  src/main/resources/hud.txt            où poser chaque image (lu par hud/CustomHud.java)
  src/main/resources/hud_largeurs.txt   la largeur des caractères du jeu : le plugin centre lui-même les messages
  dist/CrossfightHud.zip, src/main/resources/hud_pack.zip, hud_pack.sha1
                                        le petit pack envoyé par-dessus l'autre à qui choisit le custom HUD 1 : il vide
                                        les cœurs, l'armure, la faim, l'air, la barre et le niveau d'XP de Minecraft, et
                                        redessine la hotbar. Rien de privé dedans.
  dist/CrossfightHud2.zip, src/main/resources/hud2_pack.zip, hud2_pack.sha1
                                        celui du custom HUD 2 : le même, sans hotbar, mais un renvoi de l'atlas de
                                        l'interface (assets/minecraft/atlases/gui.json) qui prend la hotbar et la case
                                        choisie de sa maquette dans le pack complet. Rien de privé dedans non plus.

tools/hud_vanille.txt (versionné) : les largeurs des caractères de la police par défaut de Minecraft 26.3.
"""
import hashlib
import io
import json
import math
import shutil
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
PRIVE = ROOT / "resourcepack-prive"
NS = "crossfight"
POLICE = str(ROOT / "tools" / "police" / "crossfight_texte.ttf")
TEXTURES = PRIVE / "assets" / NS / "textures"
CARTES = TEXTURES / "font" / "carte"
TETES = TEXTURES / "font" / "tete"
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


# La charte graphique, gothique et tech, en pixel art : les noirs, le rouge et le bleu, puis une couleur vive par jauge.
# Chaque jauge a quatre tons à plat (sombre, base, vif, clair) et son noir teinté : le fond de la jauge vide et ses traits.
# D'un ton à l'autre la teinte tourne, elle ne fait pas que s'éclaircir : l'ombre part vers le violet ou le bleu, la
# lumière vers l'orange ou le jaune (le rouge : ombre violette, lumière orangée).
ABIME, NOIR, NUIT, BRUME, CENDRE, ACIER, ECLAT = (hexa(c) for c in ("06060a", "0c0c14", "242036", "3c3654", "8a86a6", "b4b2d0", "fafaff"))
LISERE, RAIL, GRIS = ABIME, NOIR, BRUME
VIE = [hexa(c) for c in ("6e1250", "d81e40", "ff5c3c", "ffb078")]           # rouge : du violet à l'orangé
VIE_BASSE = [hexa(c) for c in ("e63a5e", "ff9080", "ffd2b4", "fff8ec")]     # la vie basse : le rouge chauffé à blanc
FAIM = [hexa(c) for c in ("b42a2a", "ff8420", "ffb43c", "ffe680")]          # orange : du rouge au jaune
ARMURE = [hexa(c) for c in ("34209c", "2456ff", "3ca8ff", "a4ecff")]        # bleu : de l'indigo au cyan
AIR = [hexa(c) for c in ("5c84f4", "a8d8ff", "d0f6ff", "f6fffc")]           # glace : le bleu presque blanc
OR = [hexa(c) for c in ("c8601c", "ffcc44", "ffec70", "fffdb8")]            # or (l'absorption, le cadre) : de l'orange au citron
XP = [hexa(c) for c in ("0c64b8", "30e0ff", "68fae6", "bcfff0")]            # cyan : du bleu au vert d'eau
F_VIE, F_FAIM = (hexa("2a0a1e"), hexa("5a1030")), (hexa("2e0e0c"), hexa("6a2210"))        # noir rougi, noir orangé
F_ARMURE, F_AIR = (hexa("0e0a30"), hexa("1a2278")), (hexa("0c1438"), hexa("24447c"))      # noir bleuté
F_XP = hexa("04202e")
ROSE, ROUGE, BLEU, BRUN = hexa("ff48b4"), VIE, ARMURE, hexa("7e3420")
NIVEAU = (188, 255, 240)                                                    # le chiffre du niveau : le clair du cyan
LUM = (-0.5, 0.866)   # d'où vient la lumière, la même pour tout le HUD : d'en haut, un peu à gauche (comme les objets du jeu)
FILET = 0.6           # où court le filet vif d'un tube : aux 6 dixièmes, de son milieu vers la lumière
TRAIT, BOUT, ELAN = (-0.5, 0.5), (-1.5, -0.5), (-3.5, -1.5)    # autour d'une séparation : le trait, le bout clair d'avant, son élan
CRANS_ARMURE = 8      # la jauge d'armure compte la progression : par pièce, un cran pour le diamant, un pour Protection II
PENTE = 0.5           # les séparations de l'armure et de l'air penchent : un pixel du dessin de travers pour deux de haut
BORD = 2.0            # le cadre des grandes jauges, en pixels d'interface : un demi de contour, un d'or, un demi de noir

# Les braises de la vie (hud/HudEmbers.java) : la vie perdue brûle depuis son bout, la vie regagnée se rallume. Chaque
# tranche d'un pixel d'interface de la jauge passe par ces états, d'une seule couleur (sauf la cendre qui s'éteint,
# au tiers puis aux deux tiers du chemin vers le canal vide ; « retour », à mi-chemin du tube ; et « plein », le tube
# lui-même, pour une tranche pleine posée après une tranche qui ne l'est pas).
BRAISES = [("blanc", (255, 246, 205)), ("jaune", (255, 205, 85)), ("orange", (250, 106, 10)), ("braise", (150, 40, 20)),
           ("sombre", (80, 22, 22)), ("flamme", (200, 70, 20)), ("cendre", (48, 30, 32)), ("cendre1", (48, 30, 32)),
           ("cendre2", (48, 30, 32)), ("lueur", (70, 18, 20)), ("vive", (110, 28, 22)), ("retour", None),
           ("retour_bas", None), ("plein", None), ("plein_bas", None)]
RETOUR = np.array((250, 130, 30)) / 255
ETINCELLES = [(255, 246, 205), (255, 213, 65), (250, 106, 10)]     # dorée, jaune, orange
ETEINTES = [(255, 205, 85), (250, 106, 10), (150, 40, 20)]          # la même qui s'éteint : un ton plus bas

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


def biseau(x, y, x0, x1, yc, demi, coupe):
    """Un rectangle aux quatre coins coupés à 45° (coupe : le côté du coin enlevé)."""
    qx = np.abs(x - (x0 + x1) / 2) - (x1 - x0) / 2
    qy = np.abs(y - yc) - demi
    return np.maximum(np.maximum(qx, qy), (qx + qy + coupe) * math.sqrt(0.5))


def fin(m):
    """Un tableau de la feuille, un point par pixel du dessin."""
    return np.asarray(m)[::G, ::G]


def gros(m):
    """L'inverse : chaque pixel du dessin redevient un carré de G x G pixels d'image."""
    return np.repeat(np.repeat(m, G, axis=0), G, axis=1)


def voisin4(m, bord=False):
    """Les pixels qui touchent m par un côté (pas par un coin) ; bord : ce que vaut m hors de la feuille. Le bord d'une
    forme pris ainsi est un trait d'un pixel sans « double » : dans un escalier, deux pixels ne se tiennent que par
    le coin."""
    q = np.pad(m, 1, constant_values=bord)
    return q[:-2, 1:-1] | q[2:, 1:-1] | q[1:-1, :-2] | q[1:-1, 2:]


def voisin8(m):
    q = np.pad(m, 1)
    return voisin4(m) | q[:-2, :-2] | q[:-2, 2:] | q[2:, :-2] | q[2:, 2:]


def couches(forme, n):
    """Les n premiers rangs de pixels d'une forme, du bord vers le dedans : chacun est un trait sans double."""
    reste, rangs = forme.copy(), []
    for _ in range(n):
        rangs.append(reste & voisin4(~reste, True))
        reste = reste & ~rangs[-1]
    return rangs


def demi_largeurs(R):
    """Un disque de rayon R (en pixels du dessin, le centre sur un coin de la grille) dessiné comme à la main : la
    demi-largeur de chaque rangée, de celle du milieu à celle du haut. Du sommet jusqu'à 45°, les paliers du bord ne
    font que raccourcir (ceux du cercle calculé hésitent : 2, 1, 2, 1) ; plus bas, le disque est son propre miroir."""
    h = [int(math.floor(math.sqrt(R * R - (j + 0.5) ** 2) + 0.5)) for j in range(int(math.ceil(R - 0.5)))]
    jc = max(j for j in range(len(h)) if h[j] >= j + 1)             # la dernière rangée sous la diagonale
    haut = h[jc:][::-1]
    paliers = sorted([haut[0]] + [b - a for a, b in zip(haut, haut[1:])], reverse=True)
    return h[:jc] + [int(v) for v in np.cumsum(paliers)][::-1]


def disque_net(X, Y, cx, cy, R):
    """Vrai dans le disque dessiné à la main de rayon R (en pixels d'interface) autour de (cx, cy), un coin de la grille."""
    w = np.array(demi_largeurs(R * r / G) + [0])
    n = len(w) - 1
    a = np.minimum(np.floor(np.abs(X - cx) * r / G).astype(int), n)
    b = np.minimum(np.floor(np.abs(Y - cy) * r / G).astype(int), n)
    return np.where(b >= a, a < w[b], b < w[a])


def cercle_net(corps, X, Y, cx, cy, R0, sens, seuils=(0.0,)):
    """Retouche la distance signée corps là où son bord est un cercle de centre (cx, cy) : à la place du cercle calculé,
    le disque dessiné à la main (demi_largeurs). R0 : le rayon de ce bord ; sens : +1 si le corps est dans le cercle
    (corps = rho - R0), -1 s'il est autour (corps = R0 - rho). seuils : les niveaux de corps retouchés (0 : le contour)."""
    rho = np.hypot(X - cx, Y - cy)
    regi = np.abs(corps - sens * (rho - R0)) < 1e-9
    for T in seuils:
        Rt = R0 + sens * T
        dedans = disque_net(X, Y, cx, cy, Rt)
        if sens < 0:
            dedans = ~dedans
        change = regi & (np.abs(rho - Rt) < 1.0) & ((corps < T) != dedans)
        corps = np.where(change, np.where(dedans, T - 1e-3, T + 1e-3), corps)
    return corps


def normale(d):
    """La direction dans laquelle une distance signée grandit (vers le dehors de la forme), prise sur la grille du
    dessin : (nx, ny), y vers le haut."""
    gy, gx = np.gradient(d[::G, ::G])
    n = np.maximum(np.hypot(gx, gy), 1e-9)
    return [np.repeat(np.repeat(a, G, axis=0), G, axis=1) for a in (gx / n, -gy / n)]


def rangs(corps):
    """Les rangs de pixels du cadre d'un corps de jauges (corps : sa distance signée), pris un par un du bord vers le
    dedans, sur la grille du dessin : le contour (un trait sans double), deux rangs d'or, le filet (un trait sans
    double), puis le canal où coule la jauge. Rend (forme, contour, or du dehors, or du dedans, filet, canal).
    Le premier rang d'or est pris avec les voisins de coin : sur une diagonale il fait deux pixels là où un trait n'en
    fait qu'un. Mesuré au compas (le canal à BORD du bord), le cadre a la même épaisseur partout, mais ses deux traits
    noirs maigrissent sur les diagonales et tout ce qu'ils perdent va à l'or : la bande dorée y faisait 4 pixels pour 2
    à l'horizontale, et un anneau avait l'air d'un octogone. Ici elle en fait 3 : à l'œil, la même épaisseur partout."""
    forme = fin(corps) < 0
    contour = forme & voisin4(~forme, True)
    reste = forme & ~contour
    or1 = reste & voisin8(~reste)
    reste = reste & ~or1
    or2 = reste & voisin4(~reste, True)
    reste = reste & ~or2
    filet = reste & voisin4(~reste, True)
    return forme, contour, or1, or2, filet, reste & ~filet


def cadre(t, corps, eclat, pente=None):
    """Le cadre de métal doré d'un corps de jauges, posé sur la toile t (voir rangs) : un contour noir d'un pixel du
    dessin, l'or (clair là où le cadre regarde la lumière, sombre là où il lui tourne le dos), puis un filet noir
    d'un pixel autour du canal où coule la jauge. eclat : là où le dessus du cadre porte son reflet blanc. pente : la
    distance dont on tire la direction du cadre, si corps a été retouché (cercle_net)."""
    forme, _, or1, or2, _, _ = rangs(corps)
    metal = or1 | or2
    dehors = gros(or1)                                       # le rang d'or du dehors, contre le contour
    nx, ny = normale(corps if pente is None else pente)
    e = LUM[0] * nx + LUM[1] * ny
    d3 = dehors[..., None]
    tons = np.where((e > 0.4)[..., None], np.where(d3, OR[2], OR[1]),
                    np.where((e < -0.4)[..., None], np.where(d3, OR[0], BRUN), np.where(d3, OR[1], OR[0])))
    t.pose(LISERE, gros(forme).astype(np.float64))
    t.pose(tons, gros(metal).astype(np.float64))
    t.pose(ECLAT, dehors * (ny > 0.9) * eclat)


def eclaire(t, haut, large):
    """Un tube vu en travers (t de -1 à +1) sous la lumière du HUD. haut : ce que la direction « vers t = +1 » a de
    commun avec celle de la lumière (0,87 pour une barre droite dont t monte ; sur un anneau, cela tourne avec lui).
    Rend t compté vers la lumière, là où court le filet vif (du côté de la lumière) et là où tombe l'ombre (du côté
    opposé : jamais sur tout le tour, ce serait un ombrage en coussin). Le filet et l'ombre restent à la même distance
    du bord tout le long de la jauge : sur un anneau ce sont des arcs de cercle, qui s'amincissent d'un pixel à la fois
    puis s'éteignent là où l'anneau ne regarde plus ni la lumière ni son opposé (et reprennent de l'autre côté du tube)."""
    u = np.clip(t, -1, 1)
    h = np.broadcast_to(np.asarray(haut, dtype=np.float64), u.shape)
    v, a = np.where(h >= 0, u, -u), np.abs(h)
    filet = ((np.abs(v - FILET) < large) & (a > 0.5)) | ((v > FILET) & (v < FILET + large) & (a > 0.2))
    e = 1e-6                                                 # (une rangée posée pile sur un seuil reste hors de l'ombre)
    ombre = ((v < -0.4 - e) & (a > 0.7)) | ((v < -0.6 - e) & (a > 0.4)) | ((v < -0.8 - e) & (a > 0.15))
    return v, a, filet, ombre


def tube(t, c, haut, large=0.2):
    """Les tons en travers d'une jauge encadrée (10 pixels du dessin). Sur une barre droite : un pixel de base, le filet
    vif sur deux, quatre de base, trois d'ombre en bas."""
    _, _, filet, ombre = eclaire(t, haut, large)
    return np.where(filet[..., None], c[2], np.where(ombre[..., None], c[0], c[1]))


def milieu(t, haut, large=0.2):
    """Là où court le filet vif d'une jauge encadrée."""
    return eclaire(t, haut, large)[2]


def bout(t, c, haut, large=0.2):
    """L'éclat au bout d'un segment plein, sur son dernier pixel d'interface : une colonne où chaque ton monte d'un
    cran, blanche sur le filet, claire autour."""
    v, _, filet, ombre = eclaire(t, haut, large)
    proche = np.abs(v - FILET) < 0.6
    return np.where(filet[..., None], ECLAT, np.where(proche[..., None], c[3], np.where(ombre[..., None], c[1], c[2])))


def creux(t, f, haut):
    """Le canal vide d'une jauge encadrée : le même tube, éteint."""
    _, _, filet, ombre = eclaire(t, haut, 0.2)
    return np.where(filet[..., None], f[1], np.where(ombre[..., None], f[0] * 0.6, f[0]))


def segments(t, c, trait, bouts, elans, haut):
    """La couleur d'une jauge pleine à segments fixes : le tube, son filet qui s'éclaircit sur l'élan (les deux pixels
    d'interface avant le bout), l'éclat du bout, puis le trait noir qui sépare du segment suivant."""
    plein = np.where(bouts[..., None] > 0, bout(t, c, haut),
                     np.where(((elans > 0) & milieu(t, haut))[..., None], c[3], tube(t, c, haut)))
    return avec_traits(plein, trait, LISERE)


def teinte(t, c):
    """Les quatre tons à plat en travers d'une barre (t de -1, côté ombre, à +1, côté lumière) : sur une barre de
    7 pixels d'interface, un pixel de liseré clair, deux de vif, deux de base, deux d'ombre."""
    t = np.clip(t, -1, 1)[..., None]
    return np.where(t > 0.70, c[3], np.where(t > 0.14, c[2], np.where(t < -0.42, c[0], c[1])))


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

    def barre(self, nom, longueur, s, series, ecart=None):
        """Une barre qui se remplit le long de s (la position de chaque pixel sur son tracé, en pixels d'interface).
        ecart(f) : la distance de chaque pixel à la position f, pour y couper le remplissage, son front et les traits
        (s - f par défaut ; sur un anneau, voir ecart_d_arc).
        series : des dictionnaires {nom, genre ("plein", "front" ou "trait"), masque, couleur, jusqua (facultatif),
        bout (facultatif, pour un trait : la couleur du bout clair du segment qu'il ferme), elan (facultatif, pour un
        front ou un trait : la couleur et le masque de ce qui s'éclaircit sur les deux pixels d'avant le bout)}.
        Dans la table : « b nom longueur_entière longueur », puis pour chaque tronçon et chaque série
        « z barre série s0 s1 x avance code » : l'image du remplissage arrêté à s0 + i (i de 1 à s1 - s0) est le caractère
        code + i - 1, et de même celle de son front (le dernier pixel d'interface avant s0 + i, et son élan) ; celle du
        trait de séparation posé en s0 + j est code + j (avec, s'il en porte, le bout clair du pixel d'avant et son
        élan)."""
        L = int(math.ceil(longueur - 1e-6))
        self.lignes.append(f"b {nom} {L} {longueur:.4f}")
        bornes = list(range(0, L, PAS)) + [L]
        if len(bornes) > 2 and bornes[-1] - bornes[-2] < 5:              # pas de tronçon minuscule au bout
            del bornes[-2]
        for s0, s1 in zip(bornes, bornes[1:]):
            dedans = (s > s0 - 0.75) if s0 > 0 else np.ones(s.shape, bool)
            large = (s > s0 - 4.75) if s0 > 0 else np.ones(s.shape, bool)   # un bout clair et son élan débordent en arrière
            if s1 < L:
                dedans &= s < s1 + 0.75
                large &= s < s1 + 0.75
            actives = [se for se in series if se.get("jusqua", L) > s0]
            masque = np.zeros(s.shape, bool)
            for se in actives:
                masque |= (se["masque"] > 1 / 510) & (large if ("bout" in se or "elan" in se) else dedans)
            if not masque.any():
                continue
            x0, x1, y0, y1 = self.boite(masque)
            assert x1 - x0 <= 64 and y1 - y0 <= 64, (nom, s0, x0, x1, y0, y1)
            dz, lz = self.coupe(dedans, x0, x1, y0, y1), self.coupe(large, x0, x1, y0, y1)
            ecarts = {}

            def ez(f):
                if f not in ecarts:
                    ecarts[f] = self.coupe((s - f) if ecart is None else ecart(f), x0, x1, y0, y1)
                return ecarts[f]

            def tranche(f, de, a):
                e = ez(f)
                return (e >= de) & (e < a)

            grille = []
            for se in actives:
                m, c0 = self.coupe(se["masque"], x0, x1, y0, y1), self.coupe(se["couleur"], x0, x1, y0, y1)
                cb = self.coupe(se["bout"], x0, x1, y0, y1) if "bout" in se else None
                ce, me = [self.coupe(v, x0, x1, y0, y1) for v in se["elan"]] if "elan" in se else (None, None)
                rangee = []
                for j in range(s1 - s0):
                    c = c0
                    if se["genre"] in ("plein", "front"):
                        f = s0 + j + 1
                        if f > se.get("jusqua", L):
                            rangee.append(None)
                            continue
                        a = m * dz * (1.0 if f >= L else (ez(f) < 0))
                        if se["genre"] == "front":
                            a = a * (ez(f) >= -1)
                            if ce is not None:
                                e = m * lz * me * tranche(f, -3, -1)
                                c = np.where(e[..., None] > 0, ce, c)
                                a = np.maximum(a, e)
                    else:
                        f = s0 + j
                        if f == 0 or f >= se.get("jusqua", L):
                            rangee.append(None)
                            continue
                        a = m * dz * tranche(f, *TRAIT)
                        if cb is not None:
                            b = m * lz * tranche(f, *BOUT)
                            c = np.where(b[..., None] > 0, cb, c)
                            a = np.maximum(a, b)
                        if ce is not None:
                            e = m * lz * me * tranche(f, *ELAN)
                            c = np.where(e[..., None] > 0, ce, c)
                            a = np.maximum(a, e)
                    rangee.append(octets(np.dstack([c, a])))
                grille.append(rangee)
            premiers = self.fournisseur(f"{nom}_{s0:03d}", grille, (y0, y1))
            for se, premier in zip(actives, premiers):
                self.lignes.append(f"z {nom} {se['nom']} {s0} {s1} {x0} {x1 - x0 + 1} {premier:04x}")

    def braises(self, nom, longueur, s, ecart, masque, tubes):
        """Les braises d'une barre : la tranche k est faite des pixels qui se remplissent entre k et k + 1 (le premier
        f où ecart(f) < 0 vaut k + 1). Pour chaque tranche, une image par état de BRAISES ; tubes : les couleurs du
        tube plein (vie, vie basse). Les tranches de même taille et à la même hauteur partagent une image de police.
        Dans la table : « T barre état… », puis « t barre k x avance code ax ay bx by » : la tranche k dans l'état i
        est le caractère code + i ; (ax, ay) et (bx, by) les deux bouts de la tranche, en travers de la jauge (les
        étincelles partent d'entre les deux). tubes : le tube plein, le même en vie basse, et le canal vide."""
        P = self.plan
        L = int(math.ceil(longueur - 1e-6))
        m = masque > 1 / 510
        rang = np.full(s.shape, L - 1)
        for f in range(L - 1, 0, -1):                                    # à rebours : le plus petit f l'emporte
            rang[m & (((s - f) if ecart is None else ecart(f)) < 0)] = f - 1
        groupes = {}
        for k in range(L):
            mk = m & (rang == k)
            if not mk.any():
                continue
            x0, x1, y0, y1 = self.boite(mk)
            cellules = []
            for etat, couleur in BRAISES:
                a = mk
                if etat in ("plein", "plein_bas"):
                    c = tubes[etat == "plein_bas"]
                elif etat in ("cendre1", "cendre2"):
                    eteinte = 1 / 3 if etat == "cendre1" else 2 / 3
                    c = np.array(couleur) / 255 * (1 - eteinte) + tubes[2] * eteinte
                elif etat in ("retour", "retour_bas"):
                    c = (tubes[etat == "retour_bas"] + RETOUR) / 2
                else:
                    c = np.broadcast_to(np.array(couleur) / 255, s.shape + (3,))
                cellules.append(octets(np.dstack([self.coupe(c, x0, x1, y0, y1), self.coupe(a.astype(np.float64), x0, x1, y0, y1)])))
            pts = np.stack([P.X[mk], P.Y[mk]], axis=1)
            c = pts.mean(axis=0)
            v = np.linalg.eigh(np.cov((pts - c).T) + 1e-9 * np.eye(2))[1][:, -1]      # l'axe le plus long de la tranche
            u = (pts - c) @ v
            groupes.setdefault((x1 - x0, y0, y1), []).append((k, x0, cellules, c + v * u.min(), c + v * u.max()))
        self.lignes.append(f"T {nom} " + " ".join(e for e, _ in BRAISES))
        for i, ((w, y0, y1), tranches) in enumerate(sorted(groupes.items(), key=lambda g: g[1][0][0])):
            premiers = self.fournisseur(f"{nom}_braises_{i:02d}", [t[2] for t in tranches], (y0, y1))
            for (k, x0, _, a, b), premier in zip(tranches, premiers):
                self.lignes.append(f"t {nom} {k} {x0} {w + 1} {premier:04x} {a[0]:.2f} {a[1]:.2f} {b[0]:.2f} {b[1]:.2f}")
        return L

    def etincelles(self, ymin, ymax):
        """Les étincelles des braises : un carré d'un pixel d'interface, posé au demi-pixel près. Par bande de 8 pixels
        de haut (depuis ymin), une image : 3 couleurs x 2 éclats (vive, puis qui s'éteint), chacune en 16 hauteurs (q,
        par demi-pixel depuis le bas de la bande) et 2 décalages (o, d'un demi-pixel vers la droite). Dans la table :
        « p y0 avance code » : le carré dont le coin bas gauche est en (x + o / 2, y0 + q / 2) est le caractère
        code + 32 (2 couleur + éclat) + 2 q + o, posé en x."""
        y0 = max(0, math.floor(ymin))
        while y0 < ymax:
            y1 = y0 + 9
            yb = min(y0, LIGNE)                                          # l'ascent ne peut pas dépasser la hauteur
            grille = []
            for vive, eteinte in zip(ETINCELLES, ETEINTES):
                for couleur in (vive, eteinte):
                    rangee = []
                    for q in range(16):
                        for o in range(2):
                            c = np.zeros(((y1 - yb) * r, 2 * r, 4), np.uint8)
                            haut = (y1 - y0) * r - 2 * q - r
                            c[haut:haut + r, o * 2:o * 2 + r] = couleur + (255,)
                            rangee.append(c)
                    grille.append(rangee)
            premiers = self.fournisseur(f"etincelles_{y0:03d}", grille, (yb, y1))
            assert all(premiers[k] == premiers[0] + 32 * k for k in range(6))
            self.lignes.append(f"p {y0} 3 {premiers[0]:04x}")
            y0 += 8

    def poses(self, nom, L, images, grand):
        """Des images posées à une position entière p de la barre nom, de 0 à L compris (des séparations qui glissent
        avec le nombre de crans, les bouts des crans, un reflet) : images(p) rend {série: image rgba de 0 à 255} sur
        une grille plus grossière que la feuille, que grand y porte. Dans la table, comme pour les traits :
        « z nom série s0 s1 x avance code » ; l'image en p est code + p - s0."""
        bornes = list(range(0, L + 1, PAS)) + [L + 1]
        for s0, s1 in zip(bornes, bornes[1:]):
            par_serie = {}
            for p in range(s0, s1):
                for se, im in images(p).items():
                    par_serie.setdefault(se, [None] * (s1 - s0))[p - s0] = im
            series = {se: ims for se, ims in par_serie.items() if any(im is not None and im[..., 3].any() for im in ims)}
            if not series:
                continue
            union = np.zeros(next(iter(series.values()))[0].shape[:2], bool)
            for ims in series.values():
                for im in ims:
                    if im is not None:
                        union |= im[..., 3] > 0
            x0, x1, y0, y1 = self.boite(grand(union.astype(np.float64)) > 0)
            assert x1 - x0 <= 64 and y1 - y0 <= 64, (nom, s0, x0, x1, y0, y1)
            grille = []
            for ims in series.values():
                vide = np.zeros(((y1 - y0) * r, (x1 - x0) * r, 4), np.uint8)
                grille.append([vide if im is None else octets(self.coupe(grand(im), x0, x1, y0, y1)) for im in ims])
            premiers = self.fournisseur(f"{nom}_poses_{s0:03d}", grille, (y0, y1))
            for se, premier in zip(series, premiers):
                self.lignes.append(f"z {nom} {se} {s0} {s1} {x0} {x1 - x0 + 1} {premier:04x}")

    def chiffres(self, taille, y_base, couleur, cerne=LISERE):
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
                cerne_, plein = Image.new("L", taille_im, 0), Image.new("L", taille_im, 0)
                ImageDraw.Draw(cerne_).text(ou, str(c), font=police, fill=255, anchor="ls", stroke_width=r, stroke_fill=255)
                ImageDraw.Draw(plein).text(ou, str(c), font=police, fill=255, anchor="ls")
                im = np.zeros((taille_im[1], taille_im[0], 4), np.uint8)
                im[np.asarray(cerne_) >= 128] = tuple(int(v * 255 + 0.5) for v in cerne) + (255,)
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

def barre_droite(P, x0, x1, yc, demi, n, couleurs, fonds, depuis_droite=False, penche=-1):
    """Une petite barre droite (armure, air) à n segments penchés, aux coins coupés : rend son fond (liseré, noir teinté,
    traits), puis de quoi la remplir : la position le long de la barre (penchée comme ses traits : le remplissage
    avance en biais), le masque de l'intérieur et la couleur du remplissage, traits compris.
    penche : -1, les traits montent dans le sens du remplissage ; 1, ils montent à rebours."""
    X, Y = P.X, P.Y
    d = biseau(X, Y, x0, x1, yc, demi, 1.5)
    long = x1 - x0
    s = np.clip((x1 - X) if depuis_droite else (X - x0), 0, long) + penche * PENTE * (Y - yc)
    trait = traits(lambda f: s - f, long / n, n)
    dedans = couv(d + 1)
    t = P.toile()
    t.pose(LISERE, couv(d))
    t.pose(fonds[0], dedans)
    t.pose(fonds[1], dedans * trait)
    couleur = avec_traits(teinte((Y - yc) / (demi - 1), couleurs), trait, LISERE)
    return t.rgba(), s, dedans, couleur, long


def traits(ecart, pas, n, tranche=TRAIT):
    """Les traits de séparation fixes d'une barre à n segments de longueur pas, un pixel d'interface de large.
    ecart(f) : la distance de chaque pixel à la position f (voir Sortie.barre) ; tranche : ce qu'on prend autour de
    chaque séparation (TRAIT, ou BOUT et ELAN pour le bout clair d'avant le trait et son élan)."""
    m = np.zeros(ecart(0.0).shape, bool)
    for k in range(1, n):
        e = ecart(k * pas)
        m |= (e >= tranche[0]) & (e < tranche[1])
    return m.astype(np.float64)


def ecart_d_arc(s, zone, px, py, s0, phi0, rayon):
    """ecart(f) pour une barre dont une partie (zone) tourne autour d'un centre : (px, py), chaque pixel vu de ce centre ;
    sur l'arc, s = s0 + rayon x (phi - phi0), phi compté depuis le bas en montant par px < 0. Près du rayon où tombe f,
    la distance est celle à ce rayon, comptée le long des rangées ou des colonnes (selon sa pente) : un trait de
    séparation, le bout clair et le front du remplissage y gardent partout la même épaisseur, comme une ligne tracée
    à la main, au lieu de s'évaser en coin. Ailleurs : s - f."""
    def ecart(f):
        phi = phi0 + (f - s0) / rayon
        ux, uy, nx, ny = -math.sin(phi), -math.cos(phi), -math.cos(phi), math.sin(phi)
        pres = zone & (px * ux + py * uy > 0) & (np.abs(s - f) < 6)
        return np.where(pres, (px * nx + py * ny) / max(abs(nx), abs(ny)), s - f)
    return ecart


def avec_traits(couleur, trait, sombre):
    return couleur * (1 - trait[..., None]) + sombre * trait[..., None]


def jauge_de_vie(t, masque, uni, bas, haut):
    """Les séries de la jauge de vie (t : sa coordonnée en travers ; bas : jusqu'où va la vie basse ; haut : voir
    eclaire). Le plugin pose le remplissage (vie, ou bas sous un quart), son front, les traits des cœurs (t_vie ou
    t_bas sur les cœurs pleins, avec l'éclat du cœur qu'ils ferment ; t_vide au-delà), puis l'absorption (or, sur la
    moitié extérieure) et ses traits (t_or)."""
    w = (t - 0.5) * 2
    dessus = masque * (t > 0)
    series = [dict(nom="or", genre="plein", masque=dessus, couleur=tube(w, OR, haut, 0.4)),
              dict(nom="t_or", genre="trait", masque=dessus, couleur=uni(LISERE), bout=bout(w, OR, haut, 0.4)),
              dict(nom="t_vide", genre="trait", masque=masque, couleur=uni(LISERE))]
    for nom, c, jusqua in (("vie", VIE, {}), ("bas", VIE_BASSE, dict(jusqua=bas))):
        elan = (uni(c[3]), milieu(t, haut))
        series += [dict(nom=nom, genre="plein", masque=masque, couleur=tube(t, c, haut), **jusqua),
                   dict(nom="f_" + nom, genre="front", masque=masque, couleur=bout(t, c, haut), elan=elan, **jusqua),
                   dict(nom="t_" + nom, genre="trait", masque=masque, couleur=uni(LISERE), bout=bout(t, c, haut), elan=elan, **jusqua)]
    return series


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


def silhouette(P, cx, cy, rayon, disque):
    """La tête des personnages sans portrait : un petit fantôme, rond, deux grands yeux et les joues roses."""
    X, Y = P.X, P.Y
    u = rayon / 9.0
    t = P.toile()
    t.pose(NUIT, disque)
    tete = np.hypot(X - cx, Y - (cy + 0.5 * u)) - 5.0 * u
    corps = np.maximum(np.abs(X - cx) - 5.0 * u, np.abs(Y - (cy - 5.0 * u)) - 5.5 * u)
    forme = couv(np.minimum(tete, corps)) * disque
    t.pose(CENDRE, forme)
    t.pose(ACIER, forme * couv(np.hypot(X - (cx - 1.0 * u), Y - (cy + 1.5 * u)) - 3.5 * u))
    for cote in (-1, 1):
        ox, oy = cx + cote * 2.0 * u, cy + 0.5 * u
        t.pose(ABIME, couv(np.maximum(np.abs(X - ox) - 0.75 * u, np.abs(Y - oy) - 1.25 * u)))
        t.pose(ECLAT, couv(np.maximum(np.abs(X - (ox - 0.5 * u)), np.abs(Y - (oy + 0.75 * u))) - 0.25 * u))
        t.pose(ROSE, forme * couv(np.maximum(np.abs(X - (cx + cote * 3.5 * u)) - 0.75 * u, np.abs(Y - (cy - 1.5 * u)) - 0.5 * u)))
    return t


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
    YA, X_FIN = 45.5, -22.5                         # l'armure (et l'air en face) au-dessus des barres, avant l'anneau
    RI = RA - DEMI
    DEMI_C = DEMI - BORD                            # la demi-épaisseur du canal où coule la jauge, dans son cadre

    rho = np.hypot(X, Y - CY)
    phi = np.arctan2(np.abs(X), CY - Y)             # 0 en bas de l'anneau, pi en haut
    xm = -np.abs(X)                                 # les deux côtés se dessinent en miroir
    d_pied = np.minimum(capsule(xm, Y, X_BOUT + DEMI, X_JONC - 0.5, YB, DEMI), boite(xm, Y, X_BOUT, X_JONC - 0.5, YB, DEMI, 2.0))
    d_coupe = np.where(phi < PHI0, rho * np.sin(PHI0 - phi), -rho * np.sin(np.minimum(phi - PHI0, math.pi / 2)))
    d_anneau = np.maximum(np.abs(rho - RA) - DEMI, d_coupe)
    d = np.minimum(np.minimum(d_pied, d_anneau), rho - (RI + 1))
    brut = np.maximum(d, RI - rho)                  # les jauges et leur cadre : tout sauf le disque de la tête
    corps = cercle_net(cercle_net(brut, X, Y, 0.0, CY, RA + DEMI, 1), X, Y, 0.0, CY, RI, -1)   # l'anneau, dessiné à la main
    trou = disque_net(X, Y, 0.0, CY, RI).astype(np.float64)
    vide = rangs(corps)[5]
    canal = gros(vide).astype(np.float64)
    dans_pied = capsule(xm, Y, X_BOUT + DEMI, X_JONC - 0.5, YB, DEMI_C) <= 0
    sur_anneau = (~dans_pied) & (rho >= RI + 0.5) & (phi >= PHI0) & (rho <= RA + DEMI + 1)   # (pas la frange du bout de la barre)
    sur_anneau &= Y >= YB + DEMI_C                  # sous le pied, la barre file tout droit jusqu'au portrait
    travers = np.where(sur_anneau, (rho - RA) / DEMI_C, (Y - YB) / DEMI_C)
    haut = np.where(sur_anneau, (LUM[0] * X + LUM[1] * (Y - CY)) / np.maximum(rho, 1e-6), LUM[1])
    # Le tracé de la jauge, en trois morceaux. Le pied de l'anneau se pose sur la barre, et leurs canaux se rejoignent :
    # Q est le coin rentrant du canal, là où le bord du pied rencontre le dessus de la barre. À gauche de Q, la barre
    # (des séparations droites) ; au-delà du rayon de l'anneau qui passe par Q, l'anneau (des séparations qui
    # rayonnent) ; entre les deux, la jonction, où les séparations et le front du remplissage tournent en éventail
    # autour de Q, de la verticale jusqu'à ce rayon. Chacun de ces traits va d'un bord du cadre à l'autre : aucun ne
    # s'arrête au milieu du canal (avant, un trait de l'anneau y était coupé net par la barre).
    QY = YB + DEMI_C
    QX = fin(X)[(np.abs(fin(Y) - (QY + G / r / 2)) < 1e-6) & vide & (fin(X) < 0)].min() - G / r / 2
    PHI_Q = math.atan2(-QX, CY - QY)                # le rayon de l'anneau qui passe par Q
    TH_Q = math.pi - PHI_Q                          # l'éventail : de la verticale (0) jusqu'à ce rayon
    A_PLAT = math.radians(14)                       # un trait de l'éventail à moins de 14° de l'horizontale est posé à plat
                                                    # (la vie pose ses traits au pixel entier : le sien tombe vers 103°)
    S_Q = QX - (X_BOUT + BORD)                      # la jauge commence après le cadre
    S_A = S_Q + DEMI_C * TH_Q                       # (l'éventail compté sur le milieu du canal)
    LONG = S_A + RA * (math.pi - PHI_Q)             # la barre, la jonction, puis l'anneau jusqu'en haut
    qx, qy = xm - QX, Y - QY
    en_anneau = (phi >= PHI_Q) & (rho <= RA + DEMI + 1)
    en_jonc = (~en_anneau) & (qx >= 0)
    s = np.where(en_anneau, S_A + RA * (phi - PHI_Q),
                 np.where(en_jonc, S_Q + DEMI_C * np.clip(np.arctan2(qx, -qy), 0, TH_Q), np.clip(xm - X_BOUT - BORD, 0, S_Q)))
    gauche, droite = canal * (X < 0), canal * (X >= 0)
    sur_arc = ecart_d_arc(s, en_anneau | en_jonc, xm, Y - CY, S_A, PHI_Q, RA)

    def ecart(f):
        """La distance de chaque pixel au trait posé en f (voir ecart_d_arc) : droit sur la barre, en éventail autour
        de Q dans la jonction, en rayon sur l'anneau."""
        if f < S_Q:
            return s - f
        if f >= S_A:
            return sur_arc(f)
        th = (f - S_Q) / DEMI_C
        if abs(th - math.pi / 2) < A_PLAT:          # presque à plat : posé tout droit, sans marche d'escalier
            th = math.pi / 2
        ux, uy, nx, ny = math.sin(th), -math.cos(th), math.cos(th), math.sin(th)
        pres = (qx * ux + qy * uy > 0) & (np.abs(s - f) < 6)
        return np.where(pres, (qx * nx + qy * ny) / max(abs(nx), abs(ny)), s - f)
    faim_traits, faim_bouts, faim_elans = (traits(ecart, LONG / 10, 10, tranche) for tranche in (TRAIT, BOUT, ELAN))
    dxp = biseau(X, Y, -91, 91, 26.5, 2.5, 1.5)

    def uni(couleur):
        return np.broadcast_to(couleur, X.shape + (3,))

    # le fond : le cadre doré des deux barres et de l'anneau, leurs canaux vides, les traits de la faim, la barre d'XP
    t = P.toile()
    t.pose(RAIL, trou)
    cadre(t, corps, ((xm > -40) & (xm < -31)) | ((xm > -29.5) & (xm < -28)), brut)
    t.pose(creux(travers, F_VIE, haut), gauche)
    t.pose(creux(travers, F_FAIM, haut), droite)
    t.pose(LISERE, droite * faim_traits)
    t.pose(LISERE, couv(dxp))
    t.pose(F_XP, couv(dxp + 1))
    S.image("fond", t.rgba())

    # la vie à gauche (chauffée à blanc sous un quart, l'absorption en doré sur sa moitié extérieure). Chaque cœur plein
    # finit par un éclat : celui que porte le trait qui le ferme, et le front du remplissage là où il s'arrête
    bas = math.ceil(0.25 * LONG) + 1
    S.barre("vie", LONG, s, jauge_de_vie(travers, gauche, uni, bas, haut), ecart)
    S.braises("vie", LONG, s, ecart, gauche, (tube(travers, VIE, haut), tube(travers, VIE_BASSE, haut), creux(travers, F_VIE, haut)))
    S.etincelles(Y[gauche > 0].min() - 1, Y[gauche > 0].max() + 16)
    # la faim à droite, en miroir : 10 segments, toujours, chacun avec son éclat
    S.barre("faim", LONG, s, [
        dict(nom="faim", genre="plein", masque=droite, couleur=segments(travers, FAIM, faim_traits, faim_bouts, faim_elans, haut)),
        dict(nom="f_faim", genre="front", masque=droite, couleur=avec_traits(bout(travers, FAIM, haut), faim_traits, LISERE),
             elan=(avec_traits(uni(FAIM[3]), faim_traits, LISERE), milieu(travers, haut)))], ecart)
    # la séparation en haut de l'anneau, entre la vie et la faim : par-dessus les remplissages
    t = P.toile()
    t.pose(LISERE, canal * couv(np.abs(X) - 0.5) * (Y > CY))
    S.image("dessus", t.rgba())

    # les têtes
    cote = int(round(RI * 2 * r))
    ombre = 0.35 * np.clip((rho - (RI - 2.2)) / 2.2, 0, 1) * trou
    for perso in personnages() + ["defaut"]:
        if perso == "defaut":
            t = silhouette(P, 0.0, CY, RI, trou)
        else:
            fx, fy, demi = VISAGES.get(perso, (0, 0, 0))
            pc = P.calque(visage(perso, fx - 2, fy - 16, demi + 6, cote), -RI, CY + RI)
            t = P.toile()
            t.pose(pc[..., :3], pc[..., 3] * trou)
        t.pose(LISERE, ombre)
        S.image(f"tete.{perso}", t.rgba())

    # l'armure au-dessus de la vie ; l'air au-dessus de la faim, en miroir, qui se vide vers le dehors
    fond, sa, masque, couleur, long = barre_droite(P, X_BOUT, X_FIN, YA, 2.5, CRANS_ARMURE, ARMURE, F_ARMURE)
    S.image("armure", fond)
    S.barre("armure", long, sa, [dict(nom="armure", genre="plein", masque=masque, couleur=couleur)])
    fond, sa, masque, couleur, long = barre_droite(P, -X_FIN, -X_BOUT, YA, 2.5, 10, AIR, F_AIR, depuis_droite=True)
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
    """Le custom HUD 2, tel que kiokou l'a dessiné : sa maquette (prive/hud2/434.png), découpée en couches par
    tools/hud434.py. Un pixel de sa maquette est un pixel d'interface ; la feuille la couvre exactement (le milieu de
    son bas au milieu du bas de l'écran)."""
    import hud434 as M
    c = M.Couches()
    m = c.m
    P = Plan(-M.W // 2, M.W // 2, 0, M.H)
    X, Y = P.X, P.Y
    S = Sortie(2, P)

    def grand(a):
        """Une couche de la maquette sur la feuille (r x r pixels d'image par pixel) ; les couleurs de 0 à 1."""
        g = np.repeat(np.repeat(np.asarray(a), r, 0), r, 1)
        return g.astype(np.float64) / 255 if g.dtype == np.uint8 else g.astype(np.float64)

    def couleurs(a):
        return grand(np.asarray(a).astype(np.uint8))[..., :3]

    def masque(m_):
        return grand(np.asarray(m_).astype(np.float64))

    def plein(nom, im):
        return dict(nom=nom, genre="plein", masque=masque(im[..., 3] > 0), couleur=couleurs(im[..., :3]))

    def monte(a, dy, vide=0):
        """Une couche montée de dy pixels."""
        out = np.full_like(a, vide)
        out[:-dy] = a[dy:]
        return out

    S.image("fond", grand(c.fond))

    # la vie : ses crans ; à chaque position, la séparation et les bouts des crans qui l'entourent, et le reflet de l'or ;
    # l'absorption en or, depuis le bout de la jauge ; les braises. La vie basse blanchit à chaque coup du cœur : la
    # même jauge et les mêmes bouts de crans chauffés à blanc (« blanc », « a_blanc », « b_blanc »), et les tranches des
    # braises pleines ou qui se rallument dans leur état « bas »
    s = grand(m.s)
    vie = masque(m.vie)
    base = couleurs(m.base)
    blanc = couleurs(m.base_blanc)
    S.barre("vie", M.LONG, s, [dict(nom="vie", genre="plein", masque=vie, couleur=base),
                               dict(nom="blanc", genre="plein", masque=vie, couleur=blanc)])

    def poses(p):
        d = m.poses(p)
        d["reflet"] = m.reflet(p)
        return d

    S.poses("vie", M.L_VIE, poses, grand)
    S.barre("or", float(M.L_VIE), M.L_VIE - s, [dict(nom="or", genre="plein", masque=vie, couleur=couleurs(m.base_or))])
    S.braises("vie", M.LONG, s, None, vie, (base, blanc, couleurs(m.vide_vie())))
    S.etincelles(Y[vie > 0].min() - 1, Y[vie > 0].max() + 16)
    # la faim, à la suite : elle se vide par son bout gauche, comme dans Minecraft ; l'ultime, autour de la boule
    S.barre("faim", M.LONG_F, grand(m.sf), [plein("faim", c.faim_plein())])
    S.barre("ult", M.S_ULT, grand(m.su), [plein("ult", c.ult_plein())])

    # les têtes, dans le creux de l'anneau ; sans portrait, le creux reste sombre. Un personnage dont kiokou a fait
    # l'exemple (tools/tetes_hud2.py) a le rendu de son fichier : dans le creux, sur du noir ; hors du creux, ce qui en
    # sort (« tete_haut », posé par-dessus tout le reste du HUD)
    import tetes_hud2
    trou = masque(m.trou)
    ys, xs = np.nonzero(m.trou)
    cote = int(max(xs.max() - xs.min(), ys.max() - ys.min()) + 1)
    rho = np.hypot(X - M.CX, Y - M.CY)
    for perso in personnages():
        if tetes_hud2.disponible(perso):
            d = tetes_hud2.rendu(perso, P.W, P.H)
            t = P.toile()
            t.pose((0.0, 0.0, 0.0), trou)
            t.pose(d[..., :3], d[..., 3] * trou)
            S.image(f"tete.{perso}", t.rgba())
            if (d[..., 3] * (1 - trou)).max() > 0:
                h = P.toile()
                h.pose(d[..., :3], d[..., 3] * (1 - trou))
                S.image(f"tete_haut.{perso}", h.rgba())
            continue
        fx, fy, demi = VISAGES.get(perso, (0, 0, 0))
        pc = P.calque(visage(perso, fx, fy, demi, cote * r), xs.min() - M.W // 2, M.H - ys.min())
        t = P.toile()
        t.pose(pc[..., :3], pc[..., 3] * trou)
        t.pose(LISERE, 0.35 * np.clip((rho - (M.RI - 2.2)) / 2.2, 0, 1) * trou)
        S.image(f"tete.{perso}", t.rgba())

    # l'armure au-dessus de la vie et de la faim ; l'air, le même cadre en glace, à sa place sans armure ou au-dessus
    S.image("armure", grand(c.armure))
    S.barre("armure", c.armure_long, grand(c.armure_s), [plein("armure", c.armure_plein)])
    haut = c.armure_lignes[1] - c.armure_lignes[0] + 1
    for nom, dy in (("air0", 0), ("air4", haut)):
        a, sa, pa = (c.air, c.air_s, c.air_plein) if dy == 0 else (monte(c.air, dy), monte(c.air_s, dy, -1.0), monte(c.air_plein, dy))
        S.image(nom, grand(a))
        S.barre(nom, c.armure_long, grand(sa), [plein(nom, pa)])

    # la boule de l'ultime : 21 états, de 0 à 100 % par pas de 5 (le dernier : prêt)
    S.image("orbe", [grand(b) for b in c.boules])

    # le tube d'XP, collé à la hotbar, et le niveau au milieu, entre la vie et la faim
    S.barre("xp", c.xp_long, grand(c.xp_s), [plein("xp", c.xp_plein)])
    S.chiffres(36, M.H - 82, M.NIVEAU, np.array(M.CERNE_NIVEAU) / 255)

    # la hotbar et la case choisie de sa maquette : dans le pack complet ; le petit pack du HUD 2 y fait pointer celles
    # de Minecraft
    dossier = TEXTURES / "gui" / "hud2"
    dossier.mkdir(parents=True, exist_ok=True)
    Image.fromarray(c.hotbar_png, "RGBA").save(dossier / "hotbar.png", optimize=True)
    Image.fromarray(c.selection_png, "RGBA").save(dossier / "hotbar_selection.png", optimize=True)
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
    """Les petits packs envoyés par-dessus le pack complet à qui choisit un custom HUD : dist/CrossfightHud.zip pour le
    HUD 1, dist/CrossfightHud2.zip pour le HUD 2 (le même, sans la hotbar redessinée : il fait pointer celle de
    Minecraft vers la hotbar de la maquette de kiokou, qui est dans le pack complet). Leurs copies dans le plugin (qui
    peut les distribuer lui-même) et leurs empreintes."""
    meta = json.loads((ROOT / "resourcepack" / "pack.mcmeta").read_text(encoding="utf-8"))
    meta["pack"]["description"] = "Crossfight UHC - custom HUD"
    membres = {"pack.mcmeta": json.dumps(meta, indent=2).encode("utf-8")}
    vide = png(np.zeros((1, 1, 4), np.uint8))
    for nom in VIDES:
        membres[f"assets/minecraft/textures/gui/sprites/hud/{nom}.png"] = vide
    for langue in LANGUES:                                    # le niveau d'XP de Minecraft : le HUD écrit le sien
        membres[f"assets/minecraft/lang/{langue}.json"] = b'{"gui.experience.level":""}'
    # la hotbar (182 x 22) : un socle noir aux coins coupés, cerné d'un filet de néon (rouge sur sa moitié gauche, bleu
    # sur la droite : le vif au dehors, le sombre au dedans), et neuf cases noires aux coins coupés, bordées de brume
    P = Plan(-91, 91, 0, 22)
    X, Y = P.X, P.Y
    t = P.toile()
    socle = biseau(X, Y, -91, 91, 11, 11, 3.0)
    t.pose(LISERE, couv(socle))
    rangs = couches(fin(socle) < 0, 4)                        # deux rangs de contour, puis le filet : des traits sans double
    for ton, rang in ((2, rangs[2]), (0, rangs[3])):
        t.pose(np.where((X < 0)[..., None], ROUGE[ton], BLEU[ton]), gros(rang).astype(np.float64))
    for i in range(9):
        dc = biseau(X, Y, -89.0 + 20 * i, -71.0 + 20 * i, 11, 9, 2.0)
        t.pose(GRIS, couv(dc))
        t.pose(RAIL, couv(dc + 1))
    membres["assets/minecraft/textures/gui/sprites/hud/hotbar.png"] = png(t.rgba())
    # la case choisie (24 x 23, posée un pixel à gauche et au-dessus de sa case) : un cadre blanc éclat aux coins coupés,
    # cerné du contour ; les quatre coins sont rouges
    P = Plan(-12, 12, 0, 23)
    X, Y = P.X, P.Y
    t = P.toile()
    ds = biseau(X, Y, -11.5, 11.5, 11, 11.5, 3.5)
    coin = (np.abs(X) - 11.5 + np.abs(Y - 11) - 11.5 + 3.5) * math.sqrt(0.5) > np.maximum(np.abs(X), np.abs(Y - 11)) - 11.5
    t.pose(LISERE, couv(ds) * couv(-(ds + 2.5)))
    t.pose(np.where(coin[..., None], ROUGE[2], ECLAT), couv(ds + 0.5) * couv(-(ds + 2.0)))
    membres["assets/minecraft/textures/gui/sprites/hud/hotbar_selection.png"] = png(t.rgba())
    ecrit(membres, "CrossfightHud.zip", "hud_pack")
    # le HUD 2 : la hotbar et la case choisie de Minecraft prennent les images de sa maquette (tools/hud434.py les met
    # dans le pack complet, sous assets/crossfight/textures/gui/hud2/) ; une source « single » d'un atlas remplace
    # l'image qu'une source plus ancienne donnait au même nom
    membres2 = {k: v for k, v in membres.items() if not k.startswith("assets/minecraft/textures/gui/sprites/hud/hotbar")}
    meta["pack"]["description"] = "Crossfight UHC - custom HUD 2"
    membres2["pack.mcmeta"] = json.dumps(meta, indent=2).encode("utf-8")
    membres2["assets/minecraft/atlases/gui.json"] = json.dumps({"sources": [
        {"type": "minecraft:single", "resource": f"{NS}:gui/hud2/{nom}", "sprite": f"minecraft:hud/{nom}"}
        for nom in ("hotbar", "hotbar_selection")]}, indent=2).encode("utf-8")
    ecrit(membres2, "CrossfightHud2.zip", "hud2_pack")


def ecrit(membres, nom, ressource):
    sys.path.insert(0, str(ROOT / "tools"))
    from build_pack import write_zip
    empreinte = write_zip(ROOT / "dist" / nom, membres)
    shutil.copyfile(ROOT / "dist" / nom, RES / f"{ressource}.zip")
    (RES / f"{ressource}.sha1").write_text(empreinte + "\n", encoding="utf-8")
    print(f"{nom} :", len(membres), "fichiers,", (ROOT / "dist" / nom).stat().st_size, "octets, empreinte", empreinte)


def main() -> int:
    import hud434
    if not CARTES.is_dir() or not hud434.disponible():
        print("Sans le pack privé (resourcepack-prive/, les cartes des personnages) et la maquette du HUD 2 "
              "(prive/hud2/434.png, prive/ui_packs/), rien à faire.")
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
