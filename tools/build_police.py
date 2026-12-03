#!/usr/bin/env python3
"""La police de texte de Crossfight pour le jeu entier : les lettres carrees des infographies, redessinees pour etre
lisibles a la taille du texte de Minecraft.

Usage :  python3 tools/build_police.py <dossier>|--pack|--ttf [--style originale|demi|trapue|carree] [--apercu image.png]

Le dessin retenu est « demi » (par defaut) : des lettres redessinees a la main, decrites plus bas. Avec --pack a la
place du dossier, l'outil l'installe dans le pack complet (les images, la police "crossfight:police_texte" par
laquelle le plugin sait que le texte du jeu a change, et assets/minecraft/font/default.json : celui du pack public,
tools/build_menu_lootbox.py, precede de ces lettres) ; puis tools/build_pack.py.

Avec --ttf, il ecrit ce meme dessin en police TrueType (tools/police/crossfight_texte.ttf, versionnee : c'est un
dessin fait ici) : c'est la police de texte des infographies et des images du HUD (tools/build_selection.py, UI_TEXT),
a la place de celle du pack achete. Il lui faut fontTools (pip install fonttools).

« originale » : la police des infographies elle-meme, deux fois plus grosse (un pixel de la police
vaut deux pixels d'interface), donc avec ses formes, sa largeur et ses espaces. Seules les lettres qui se confondaient
sont retouchees, sur une grille deux fois plus fine (RETOUCHES : le s, qui se lisait comme un r, le z, le 2 et les chiffres
0, 6, 8 et 9 dont le creux se bouchait). L'outil ecrit la police modifiee (assets/crossfight/font/police_texte.ttf) et
son fournisseur (police.json). Avec --pack a la place du dossier, il l'installe dans le pack complet : la police, la
police "crossfight:police_texte" (le plugin sait par elle que le texte du jeu a change : "font.police_texte") et
assets/minecraft/font/default.json, fait de celui du pack public (tools/build_menu_lootbox.py, a lancer avant) precede
de la nouvelle police ; puis tools/build_pack.py. Elle derive de la
police achetee : elle ne va que dans le pack complet, jamais dans le depot. Il lui faut fontTools (pip install fonttools).

Les dessins refaits a la main. « carree » : les formes de Minecraft aux coins carres, chaque lettre a la largeur exacte de celle du jeu.
« demi » : la trapue en un peu moins grasse (seul le fut de gauche fait deux pixels, les lettres perdent
un pixel de large). « trapue » : plus pres de la police des infographies, dont elle reprend ce qui fait le style :
  - des lettres trapues : les capitales et les hampes ne depassent les minuscules que d'une rangee (6 pour 5), comme
    dans l'originale (4 pour 3), ce qui donne au texte un air de petites capitales ;
  - une graisse forte : des futs de deux pixels, des traverses d'un seul, donc un texte sombre et compact ;
  - des coins coupes (des formes a huit pans : o, c, e, a, 0), jamais ronds ni tout a fait carres ;
  - ses formes propres : le s et le z en eclair, le g et le y fermes par une barre sous la ligne, le t en croix,
    le f et le r a crochet court, le e ferme comme un petit E.
Quelques lettres y sont plus larges ou plus etroites d'un pixel que celles de Minecraft (i, I, T, 1, la ponctuation).

La police des infographies (FantasyRPGtext) tient chaque minuscule dans 3 x 3 pixels : a la taille du chat, le s, le
e, le a et le c se confondent. Les lettres sont donc redessinees ici, a la main, sur la grille de Minecraft (5 pixels
de large, 7 de haut, une rangee sous la ligne pour les jambages), dans le meme esprit : des formes carrees, sans coin
arrondi, des traits d'un pixel. Chaque lettre garde exactement la largeur de celle de Minecraft (i : 1, l : 2, t : 3,
f et k : 4, I : 3, les autres : 5) : aucun affichage cale au pixel ne bouge. Les signes non redessines (ponctuation,
symboles) restent ceux du jeu.

Ecrit dans <dossier> : assets/crossfight/textures/font/police.png et police_haut.png (les capitales accentuees, plus
hautes), et police.json, les deux fournisseurs a mettre en tete de assets/minecraft/font/default.json.
"""
import json
import sys
from pathlib import Path
from PIL import Image

G = {}


def g(chars, rows):
    for c in chars:
        G[c] = rows.split()


# Minuscules : rangees 0 et 1 pour les hampes (et les accents), 2 a 6 le corps, 7 le jambage.
g("a", "..... ..... ####. ....# ##### #...# #####")
g("b", "#.... #.... ##### #...# #...# #...# #####")
g("c", "..... ..... ##### #.... #.... #.... #####")
g("d", "....# ....# ##### #...# #...# #...# #####")
g("e", "..... ..... ##### #...# ##### #.... #####")
g("f", ".### .#.. #### .#.. .#.. .#.. .#..")
g("g", "..... ..... ##### #...# #...# ##### ....# #####")
g("h", "#.... #.... ##### #...# #...# #...# #...#")
g("i", "# . # # # # #")
g("j", "....# ..... ....# ....# ....# #...# #####")
g("k", "#... #... #..# #.#. ##.. #.#. #..#")
g("l", "#. #. #. #. #. #. ##")
g("m", "..... ..... ##### #.#.# #.#.# #.#.# #.#.#")
g("n", "..... ..... ##### #...# #...# #...# #...#")
g("o", "..... ..... ##### #...# #...# #...# #####")
g("p", "..... ..... ##### #...# #...# ##### #.... #....")
g("q", "..... ..... ##### #...# #...# ##### ....# ....#")
g("r", "..... ..... #.### ##... #.... #.... #....")
g("s", "..... ..... ##### #.... ##### ....# #####")
g("t", ".#. .#. ### .#. .#. .#. .##")
g("u", "..... ..... #...# #...# #...# #...# #####")
g("v", "..... ..... #...# #...# #...# .#.#. ..#..")
g("w", "..... ..... #...# #...# #.#.# #.#.# #####")
g("x", "..... ..... #...# .#.#. ..#.. .#.#. #...#")
g("y", "..... ..... #...# #...# #...# ##### ....# #####")
g("z", "..... ..... ##### ...#. ..#.. .#... #####")
# Capitales.
g("A", "##### #...# #...# ##### #...# #...# #...#")
g("B", "####. #...# #...# ####. #...# #...# ####.")
g("C", "##### #.... #.... #.... #.... #.... #####")
g("D", "####. #...# #...# #...# #...# #...# ####.")
g("E", "##### #.... #.... ####. #.... #.... #####")
g("F", "##### #.... #.... ####. #.... #.... #....")
g("G", "##### #.... #.... #.### #...# #...# #####")
g("H", "#...# #...# #...# ##### #...# #...# #...#")
g("I", "### .#. .#. .#. .#. .#. ###")
g("J", "....# ....# ....# ....# ....# #...# #####")
g("K", "#...# #..#. #.#.. ##... #.#.. #..#. #...#")
g("L", "#.... #.... #.... #.... #.... #.... #####")
g("M", "#...# ##.## #.#.# #.#.# #...# #...# #...#")
g("N", "#...# ##..# #.#.# #.#.# #..## #...# #...#")
g("O", "##### #...# #...# #...# #...# #...# #####")
g("P", "##### #...# #...# ##### #.... #.... #....")
g("Q", "##### #...# #...# #...# #.#.# #..#. ###.#")
g("R", "##### #...# #...# ####. #.#.. #..#. #...#")
g("S", ".#### #.... #.... .###. ....# ....# ####.")
g("T", "##### ..#.. ..#.. ..#.. ..#.. ..#.. ..#..")
g("U", "#...# #...# #...# #...# #...# #...# #####")
g("V", "#...# #...# #...# #...# #...# .#.#. ..#..")
g("W", "#...# #...# #...# #.#.# #.#.# ##.## #...#")
g("X", "#...# #...# .#.#. ..#.. .#.#. #...# #...#")
g("Y", "#...# #...# .#.#. ..#.. ..#.. ..#.. ..#..")
g("Z", "##### ....# ...#. ..#.. .#... #.... #####")
# Chiffres.
g("0", "##### #...# #..## #.#.# ##..# #...# #####")
g("1", "..#.. .##.. ..#.. ..#.. ..#.. ..#.. #####")
g("2", "##### ....# ....# ##### #.... #.... #####")
g("3", "##### ....# ....# .#### ....# ....# #####")
g("4", "#...# #...# #...# ##### ....# ....# ....#")
g("5", "##### #.... #.... ##### ....# ....# #####")
g("6", "##### #.... #.... ##### #...# #...# #####")
g("7", "##### ....# ...#. ..#.. ..#.. ..#.. ..#..")
g("8", "##### #...# #...# ##### #...# #...# #####")
g("9", "##### #...# #...# ##### ....# ....# #####")

# ---------------------------------------------------------------- le dessin « trapue »
T = {}


def low(chars, body, under=None):
    """Une minuscule sans hampe : son corps de cinq rangees, et la rangee sous la ligne."""
    rows = body.split()
    w = len(rows[0])
    for c in chars:
        T[c] = ["." * w, "." * w] + rows + ([under] if under else [])


def tall(chars, body, under=None):
    """Une lettre de six rangees (capitale, chiffre, minuscule a hampe)."""
    rows = body.split()
    for c in chars:
        T[c] = ["." * len(rows[0])] + rows + ([under] if under else [])


low("a", ".###. ...## .#### ##.## .####")
tall("b", "##... ####. ##.## ##.## ##.## ####.")
low("c", ".#### ##... ##... ##... .####")
tall("d", "...## .#### ##.## ##.## ##.## .####")
low("e", ".###. ##.## ##### ##... .####")
tall("f", ".### ##.. ###. ##.. ##.. ##..")
low("g", ".#### ##.## ##.## .#### ...##", "####.")
tall("h", "##... ####. ##.## ##.## ##.## ##.##")
T["i"] = "## .. ## ## ## ## ##".split()
T["j"] = "..## .... ..## ..## ..## ..## ..## ###.".split()
tall("k", "##... ##.## ####. ###.. ####. ##.##")
tall("l", "## ## ## ## ## ##")
low("m", "##.#. ##### #.#.# #.#.# #.#.#")
low("n", "####. ##.## ##.## ##.## ##.##")
low("o", ".###. ##.## ##.## ##.## .###.")
low("p", "####. ##.## ##.## ####. ##...", "##...")
low("q", ".#### ##.## ##.## .#### ...##", "...##")
low("r", "##.## ##### ##... ##... ##...")
low("s", ".#### ##... .###. ...## ####.")
tall("t", ".##. #### .##. .##. .##. ..##")
low("u", "##.## ##.## ##.## ##.## .####")
low("v", "##.## ##.## ##.## .###. ..#..")
low("w", "#.#.# #.#.# #.#.# ##### .#.#.")
low("x", "##.## .###. ..#.. .###. ##.##")
low("y", "##.## ##.## ##.## .#### ...##", "####.")
low("z", "##### ...## .###. ##... #####")
tall("A", ".###. ##.## ##.## ##### ##.## ##.##")
tall("B", "####. ##.## ####. ##.## ##.## ####.")
tall("C", ".#### ##... ##... ##... ##... .####")
tall("D", "####. ##.## ##.## ##.## ##.## ####.")
tall("E", "##### ##... ####. ##... ##... #####")
tall("F", "##### ##... ####. ##... ##... ##...")
tall("G", ".#### ##... ##... ##.## ##.## .####")
tall("H", "##.## ##.## ##### ##.## ##.## ##.##")
tall("I", "#### .##. .##. .##. .##. ####")
tall("J", "...## ...## ...## ...## ##.## .###.")
tall("K", "##.## ####. ###.. ###.. ####. ##.##")
tall("L", "##... ##... ##... ##... ##... #####")
tall("M", "#...# ##.## ##### #.#.# #...# #...#")
tall("N", "#...# ##..# ###.# #.### #..## #...#")
tall("O", ".###. ##.## ##.## ##.## ##.## .###.")
tall("P", "####. ##.## ##.## ####. ##... ##...")
tall("Q", ".###. ##.## ##.## ##.## ##.#. .##.#")
tall("R", "####. ##.## ##.## ####. ##.## ##.##")
tall("S", ".#### ##... .###. ...## ...## ####.")
tall("T", "#### .##. .##. .##. .##. .##.")
tall("U", "##.## ##.## ##.## ##.## ##.## .###.")
tall("V", "##.## ##.## ##.## ##.## .###. ..#..")
tall("W", "#...# #...# #.#.# ##### ##.## #...#")
tall("X", "##.## ##.## .###. .###. ##.## ##.##")
tall("Y", "##.## ##.## .###. ..#.. ..#.. ..#..")
tall("Z", "##### ...## ..##. .##.. ##... #####")
tall("0", ".###. ##..# ##.## ##.## #..## .###.")
tall("1", ".##. ###. .##. .##. .##. ####")
tall("2", "####. ...## ...## .###. ##... #####")
tall("3", "####. ...## .###. ...## ...## ####.")
tall("4", "##.## ##.## ##.## ##### ...## ...##")
tall("5", "##### ##... ####. ...## ...## ####.")
tall("6", ".###. ##... ####. ##.## ##.## .###.")
tall("7", "##### ...## ..##. .##.. .##.. .##..")
tall("8", ".###. ##.## .###. ##.## ##.## .###.")
tall("9", ".###. ##.## ##.## .#### ...## .###.")
# La ponctuation courante, a la meme graisse.
T["."] = ".. .. .. .. .. ## ##".split()
T[","] = ".. .. .. .. .. ## ## #.".split()
T[":"] = ".. .. ## ## .. ## ##".split()
T["!"] = ".. ## ## ## ## .. ##".split()
T["?"] = "..... ####. ...## ..##. .##.. ..... .##..".split()
T["'"] = ".. ## ## .. .. .. ..".split()
T["-"] = ".... .... .... .... #### .... ....".split()
T_ACCENTS = {"aigu": "...## ..##.", "grave": "##... .##..", "circonflexe": ".###. ##.##", "trema": "##.## ....."}
for base, marks in {"e": "é:aigu è:grave ê:circonflexe ë:trema", "a": "à:grave â:circonflexe", "u": "ù:grave û:circonflexe",
                    "o": "ô:circonflexe"}.items():
    for m in marks.split():
        T[m[0]] = T_ACCENTS[m[2:]].split() + T[base][2:]
T["î"] = ".##. #..# .##. .##. .##. .##. .##.".split()
T["ï"] = "#..# .... .##. .##. .##. .##. .##.".split()
T["ç"] = T["c"] + ["..##."]
# Les capitales accentuees : l'accent au-dessus des six rangees de la capitale.
T_HIGH = {}
for base, marks in {"E": "É:aigu È:grave Ê:circonflexe", "A": "À:grave"}.items():
    for m in marks.split():
        T_HIGH[m[0]] = T_ACCENTS[m[2:]].split() + T[base][1:]
T_HIGH["Ç"] = [".....", "....."] + T["C"][1:] + ["..##."]

# ---------------------------------------------------------------- le dessin « demi » : la trapue, moins grasse
# Les memes lettres, le fut de gauche seul garde ses deux pixels : celui de droite n'en fait plus qu'un (la quatrieme
# colonne des lettres larges de cinq est retiree). Les lettres a diagonales, que ce retrait deformerait, sont
# redessinees ; m, w, M, W et N, deja fins, restent tels quels.
KEEP = set("mwMWN")
REDRAWN = {
    "k": "##.. ##.# ###. ##.. ###. ##.#", "v": "##.# ##.# ##.# .##. .#..", "x": "##.# ##.# .##. ##.# ##.#",
    "z": "#### ..## .##. ##.. ####", "K": "##.# ###. ##.. ##.. ###. ##.#", "V": "##.# ##.# ##.# ##.# .##. .#..",
    "X": "##.# ##.# .##. .##. ##.# ##.#", "Y": "##.# ##.# .##. .#.. .#.. .#..", "Z": "#### ..## .##. .#.. ##.. ####",
    "7": "#### ..## ..#. .##. .#.. .#..", "Q": ".##. ##.# ##.# ##.# ###. .#.#", "?": "###. ..## .##. .#.. .... .#..",
    "r": "##.# #### ##.. ##.. ##..", "s": ".### ##.. .##. ..## ###.", "S": ".### ##.. .##. ..## ..## ###.",
    "2": "###. ..## ..## .##. ##.. ####", "0": ".##. #..# #.## ##.# #..# .##.",
}


def thin(rows):
    return [r[:3] + r[4:] if len(r) == 5 else r for r in rows]


D = {}
for c, rows in T.items():
    if c in REDRAWN:
        body = REDRAWN[c].split()
        D[c] = ["." * 4] * (7 - len(body)) + body
    else:
        D[c] = rows if c in KEEP else thin(rows)
D_ACCENTS = {"aigu": "..## .##.", "grave": "##.. .##.", "circonflexe": ".##. #..#", "trema": "#..# ...."}
for base, marks in {"e": "é:aigu è:grave ê:circonflexe ë:trema", "a": "à:grave â:circonflexe", "u": "ù:grave û:circonflexe",
                    "o": "ô:circonflexe"}.items():
    for m in marks.split():
        D[m[0]] = D_ACCENTS[m[2:]].split() + D[base][2:]
D["ç"] = D["c"] + [".##."]
# Les signes dont les textes des infographies ont besoin (sept rangees, la huitieme sous la ligne).
for c, rows in {
    "(": ".. .# #. #. #. #. .#", ")": ".. #. .# .# .# .# #.", "[": ".. ## #. #. #. #. ##", "]": ".. ## .# .# .# .# ##",
    "%": ".... #..# ...# ..#. .#.. #... #..#", "/": ".... ...# ...# ..#. .#.. #... #...",
    "+": "... ... .#. ### .#. ... ...", "=": ".... .... #### .... #### .... ....", "*": "... #.# .#. #.# ... ... ...",
    ";": ".. .. ## ## .. ## ## #.", '"': "#.# #.# ... ... ... ... ...", "\u2019": ".. ## ## .. .. .. ..",
    "\u00ab": ".... .... .#.# #.#. .#.# .... ....", "\u00bb": ".... .... #.#. .#.# #.#. .... ....",
    "\u2026": "........ ........ ........ ........ ........ ##.##.## ##.##.##",
    "\u2013": ".... .... .... #### .... .... ....", "\u2014": "...... ...... ...... ###### ...... ...... ......",
    "\u00d7": "... ... #.# .#. #.# ... ...", "<": "... ..# .#. #.. .#. ..# ...", ">": "... #.. .#. ..# .#. #.. ...",
    "#": ".... .#.# #### .#.# #### .#.# ....", "_": ".... .... .... .... .... .... ####", "|": ". # # # # # #",
    "\u00b0": "### #.# ### ... ... ... ...",
    "\u00b7": ".. .. .. ## ## .. ..", "\u2022": ".. .. .. ## ## .. ..", "\u2764": "....... .##.##. ####### ####### .#####. ..###.. ...#...",
    "\u2714": "....... ......# .....## #...##. ##.##.. .###... ..#....", "\u2715": "..... #...# .#.#. ..#.. .#.#. #...# .....",
    "\u0153": "....... ....... .##.##. ##.#.## ##.#### ##.#... .##.###",
}.items():
    D[c] = rows.split()
for base, marks in {"i": "", "o": "", "u": "ü:trema", "a": "ä:trema", "e": ""}.items():
    for m in marks.split():
        D[m[0]] = D_ACCENTS[m[2:]].split() + D[base][2:]
D_HIGH = {}
for base, marks in {"E": "É:aigu È:grave Ê:circonflexe Ë:trema", "A": "À:grave Â:circonflexe", "O": "Ô:circonflexe",
                    "U": "Ù:grave Û:circonflexe"}.items():
    for m in marks.split():
        D_HIGH[m[0]] = D_ACCENTS[m[2:]].split() + D[base][1:]
D_HIGH["Î"] = D_ACCENTS["circonflexe"].split() + D["I"][1:]
D_HIGH["Ï"] = D_ACCENTS["trema"].split() + D["I"][1:]
D_HIGH["Ç"] = ["....", "...."] + D["C"][1:] + [".##."]


def ttf(path):
    """Le dessin « demi » en police TrueType, pour les outils qui ecrivent des images (overlays, cartes du HUD...).
    Memes mesures que la police des infographies : a la taille 12, un pixel de la police vaut un pixel de l'image."""
    from fontTools.fontBuilder import FontBuilder
    from fontTools.pens.ttGlyphPen import TTGlyphPen
    unit = 3                                         # 36 unites par cadratin : 12 pixels
    def outline(rows, above):
        pen = TTGlyphPen(None)
        for r, row in enumerate(rows):
            y = (above - 1 - r) * unit
            x = 0
            while x < len(row):
                if row[x] != "#":
                    x += 1
                    continue
                end = x
                while end < len(row) and row[end] == "#":
                    end += 1
                pen.moveTo((x * unit, y)); pen.lineTo((x * unit, y + unit)); pen.lineTo((end * unit, y + unit)); pen.lineTo((end * unit, y)); pen.closePath()
                x = end
        return pen.glyph()
    glyphs, advances, cmap = {".notdef": TTGlyphPen(None).glyph(), "space": TTGlyphPen(None).glyph()}, {".notdef": 4 * unit, "space": 4 * unit}, {32: "space", 160: "space"}
    for table, above in ((D, 7), (D_HIGH, 8)):
        for c, rows in table.items():
            name = "u%04X" % ord(c)
            glyphs[name] = outline(rows, above)
            advances[name] = (max(len(r.rstrip(".")) for r in rows) + 1) * unit
            cmap[ord(c)] = name
    fb = FontBuilder(12 * unit, isTTF=True)
    fb.setupGlyphOrder(list(glyphs))
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics({n: (advances[n], 0) for n in glyphs})
    fb.setupHorizontalHeader(ascent=8 * unit, descent=-2 * unit)
    fb.setupNameTable({"familyName": "Crossfight Texte", "styleName": "Regular"})
    fb.setupOS2(sTypoAscender=8 * unit, sTypoDescender=-2 * unit, usWinAscent=8 * unit, usWinDescent=2 * unit)
    fb.setupPost()
    path.parent.mkdir(parents=True, exist_ok=True)
    fb.save(path)


# ---------------------------------------------------------------- les tailles reduites du dessin « demi »
# Une police en pixels ne se reduit pas de 10 % en l'etirant : ses traits deviendraient inegaux. Chaque taille est donc
# redessinee, sur une grille deux fois plus fine que le dessin classique (un pixel classique = 2 x 2 pixels fins) : on
# retire des rangees (les memes pour toutes les lettres, pour garder la ligne de base et la hauteur d'x) et des colonnes
# (choisies lettre par lettre) la ou cela resserre un creux ou raccourcit un trait long, jamais la ou cela amincirait un
# trait. Les traits gardent ainsi leurs deux pixels d'epaisseur.
ABOVE, BELOW = 8, 2                                  # la grille commune : 8 rangees au-dessus de la ligne, 2 dessous
SIZES = {"90": (1, 0, 0, 0.9), "75": (3, 1, 1, 0.75)}  # rangees fines retirees (lettre, accent, sous la ligne), largeur


def _fine(*tables):
    """Toutes les lettres sur la grille fine commune : caractere -> rangees de 0/1 (20 rangees)."""
    out = {}
    for table, above in tables or ((D, 7), (D_HIGH, 8)):
        for c, rows in table.items():
            w = max(len(r) for r in rows)
            rows = ["." * w] * (ABOVE - above) + [r.ljust(w, ".") for r in rows]
            rows += ["." * w] * (ABOVE + BELOW - len(rows))
            w = max(max(len(r.rstrip(".")) for r in rows), 1)
            out[c] = [[1 if ch == "#" else 0 for ch in r[:w] for _ in (0, 1)] for r in rows for _ in (0, 1)]
    return out


def _slim(rows):
    """Une lettre en graisse fine : la ou deux colonnes voisines forment un trait double (pleines toutes deux sur
    trois rangees de suite), la colonne interieure est retiree. Les traits verticaux font alors un pixel classique,
    comme les traits horizontaux."""
    w = max(len(r) for r in rows)
    rows = [r.ljust(w, ".") for r in rows]
    c = 0
    while c < len(rows[0]) - 1:
        both = "".join("1" if r[c] == "#" and r[c + 1] == "#" else "0" for r in rows)
        if "111" in both:                            # trois rangees de suite : un vrai trait, pas un coin de z ou de 2
            cut = c + 1 if c + 1 <= (len(rows[0]) - 1) / 2 else c
            rows = [r[:cut] + r[cut + 1:] for r in rows]
        c += 1
    return rows


LIGHT_ACCENTS = {"aigu": "..# .#.", "grave": "#.. .#.", "circonflexe": ".#. #.#", "trema": "#.# ..."}
LIGHT_MARKS = {c: name for name, chars in {"aigu": "éÉ", "grave": "èàùÈÀÙ", "circonflexe": "êâûôÊÂÛÔ", "trema": "ëüäË"}.items() for c in chars}


def _light():
    """Toutes les lettres en graisse fine, sur la grille fine commune : traits d'un seul pixel fin. Chaque pixel
    classique de la lettre amincie devient un point, relie a ses voisins (a droite, dessous, et en diagonale quand
    rien d'autre ne les relie, par un coin arrondi)."""
    out = {}
    for c, rows in _fine(({c: _slim(r) for c, r in D.items()}, 7), ({c: _slim(r) for c, r in D_HIGH.items()}, 8)).items():
        src = [r[::2] for r in rows[::2]]
        h, w = len(src), len(src[0])
        top = next((y for y, r in enumerate(src) if any(r)), 0)
        if c in LIGHT_MARKS and w == 3:              # l'accent redessine pour un trait fin
            for k, row in enumerate(LIGHT_ACCENTS[LIGHT_MARKS[c]].split()):
                src[top + k] = [1 if ch == "#" else 0 for ch in row]
        ink = lambda y, x: 0 <= y < h and 0 <= x < w and src[y][x]
        g = [[0] * (2 * w - 1) for _ in range(2 * h)]
        for y in range(h):
            for x in range(w):
                if not src[y][x]:
                    continue
                g[2 * y][2 * x] = 1
                if ink(y, x + 1):
                    g[2 * y][2 * x + 1] = 1
                if ink(y + 1, x) and not (y == top + 1 and c in LIGHT_MARKS):   # l'accent ne touche pas sa lettre
                    g[2 * y + 1][2 * x] = 1
                # en diagonale : un coin arrondi. Sous un trait vertical (le bas d'un u), le trait descend d'un pixel
                # et celui du bas vient a sa rencontre ; sinon le trait du haut avance et celui du bas monte.
                for side in (1, -1):
                    if ink(y + 1, x + side) and not ink(y, x + side) and not ink(y + 1, x):
                        # (la pointe d'un v, d'un w ou d'un y reste une pointe)
                        if ink(y - 1, x) and (ink(y + 1, x + 2 * side) or c not in "vVwWyYxX") and not (y == top + 2 and c in LIGHT_MARKS):
                            g[2 * y + 1][2 * x] = g[2 * y + 2][2 * x + side] = 1
                        else:
                            g[2 * y][2 * x + side] = g[2 * y + 1][2 * x + 2 * side] = 1
        out[c] = g
    return out


def _cost(line_of, n, j, stroke=2):
    """Ce que coute le retrait de la ligne fine j (une colonne ; ou une rangee, la lettre etant transposee) : lourd si
    elle amincit un trait, leger si elle resserre un creux ferme, nul dans un trait long ou dans le vide."""
    total = 0.0
    for line in line_of:
        v = line[j]
        a = j
        while a > 0 and line[a - 1] == v:
            a -= 1
        b = j
        while b < n - 1 and line[b + 1] == v:
            b += 1
        run = b - a + 1
        if v:
            # amincir un trait coute cher ; raccourcir un trait court (la queue d'une virgule) coute un peu
            total += (3.0 if stroke == 2 else 60.0) if run <= stroke else 0.05 * max(0, 8 - run)
        elif a > 0 and b < n - 1:
            total += 60.0 if run <= 1 else 1.5 if run <= 2 else 0.2
    return total


def _pick(costs, k, zone):
    """Les k lignes fines les moins couteuses a retirer dans la zone, jamais deux du meme pixel classique, et les plus
    espacees possible a cout egal."""
    from itertools import combinations
    best = None
    for combo in combinations(zone, k):
        if len({j // 2 for j in combo}) < k:
            continue
        gaps = [b - a for a, b in zip(combo, combo[1:])]
        score = (round(sum(costs[j] for j in combo), 3), -min(gaps) if gaps else 0, combo)
        if best is None or score < best:
            best = score
    return list(best[2]) if best else []


def reduced(size, light=False):
    """Les lettres d'une taille reduite ("90" ou "75") : caractere -> rangees de 0/1, sur la grille fine reduite.
    Rend aussi le nombre de rangees au-dessus de la ligne de base."""
    letter, accent, under, width = SIZES[size]
    n = 2 * (ABOVE + BELOW)
    # Les bandes de la grille fine et ce que chacune perd : l'accent des capitales, les hampes (avec les accents et les
    # points des minuscules), la hauteur d'x, le dessous de la ligne. Chaque bande perd autant de rangees pour toutes
    # les lettres (la ligne de base et la hauteur d'x ne bougent pas), mais chaque lettre choisit lesquelles.
    bands = [(range(0, 2), accent), (range(2, 6), 1), (range(6, 2 * ABOVE), letter - 1), (range(2 * ABOVE, n), under)]
    above = 2 * ABOVE - sum(k for band, k in bands[:3])
    out = {}
    stroke = 1 if light else 2
    full = _fine()
    for c, rows in (_light() if light else full).items():
        if light == "moyen":
            # La graisse moyenne : les traits fins, epaissis d'un pixel vers la droite (traits verticaux de deux
            # pixels, horizontaux d'un seul), dans la largeur de la lettre normale.
            rows = [[1 if v or (j and r[j - 1]) else 0 for j, v in enumerate(list(r) + [0])] for r in rows]
            n_cols = len(rows[0])
        # Du bas vers le haut, en recomptant apres chaque bande : ce qu'une bande a retire change ce que coute la suivante.
        for band, k in reversed(bands):
            cols = list(zip(*rows))
            drop = set(_pick([_cost(cols, len(rows), j, stroke) for j in range(len(rows))], k, band))
            rows = [r for j, r in enumerate(rows) if j not in drop]
        w = len(rows[0])
        k = w - max(1, int(w * width + 0.5))
        if light == "moyen":
            k = max(0, w - int(len(full[c][0]) * width + 0.5))
        cut = set(_pick([_cost(rows, w, j, 2 if light == "moyen" else stroke) for j in range(w)], k, range(w)))
        out[c] = [[v for j, v in enumerate(r) if j not in cut] for r in rows]
    if not light:
        # Le point du i et du j : reduit, il n'est plus separe de sa lettre que d'un pixel et se lit comme une barre.
        # Il perd une colonne, pour redevenir un point.
        for c in "ij":
            rows = out[c]
            first = next(y for y, r in enumerate(rows) if any(r))
            gap = next(y for y in range(first, len(rows)) if not any(rows[y]))
            right = max(j for y in range(first, gap) for j, v in enumerate(rows[y]) if v)
            left = min(j for y in range(first, gap) for j, v in enumerate(rows[y]) if v)
            for y in range(first, gap):
                rows[y][right] = 0
                if right - left >= 3:                # un point encore large de trois pixels : centre sur deux
                    rows[y][left] = 0
    return out, above


def ttf_reduced(path, size, light=False):
    """Une taille reduite en police TrueType : a la taille 24, un pixel de sa grille fine vaut un pixel de l'image
    (comme la police classique a la taille 24, dont chaque pixel en vaut deux)."""
    from fontTools.fontBuilder import FontBuilder
    from fontTools.pens.ttGlyphPen import TTGlyphPen
    unit = 3                                         # 72 unites par cadratin : 24 pixels fins
    letters, above = reduced(size, light)
    glyphs = {".notdef": TTGlyphPen(None).glyph(), "space": TTGlyphPen(None).glyph()}
    space = round(8 * SIZES[size][3]) * unit
    advances, cmap = {".notdef": space, "space": space}, {32: "space", 160: "space"}
    for c, rows in letters.items():
        pen = TTGlyphPen(None)
        for r, row in enumerate(rows):
            y = (above - 1 - r) * unit
            x = 0
            while x < len(row):
                if not row[x]:
                    x += 1
                    continue
                end = x
                while end < len(row) and row[end]:
                    end += 1
                pen.moveTo((x * unit, y)); pen.lineTo((x * unit, y + unit)); pen.lineTo((end * unit, y + unit)); pen.lineTo((end * unit, y)); pen.closePath()
                x = end
        name = "u%04X" % ord(c)
        glyphs[name] = pen.glyph()
        advances[name] = (len(rows[0]) + 2) * unit
        cmap[ord(c)] = name
    fb = FontBuilder(24 * unit, isTTF=True)
    fb.setupGlyphOrder(list(glyphs))
    fb.setupCharacterMap(cmap)
    fb.setupGlyf(glyphs)
    fb.setupHorizontalMetrics({n: (advances[n], 0) for n in glyphs})
    below = len(next(iter(letters.values()))) - above
    fb.setupHorizontalHeader(ascent=above * unit, descent=-below * unit)
    fb.setupNameTable({"familyName": "Crossfight Texte " + size, "styleName": {"moyen": "Medium", True: "Light"}.get(light, "Regular")})
    fb.setupOS2(sTypoAscender=above * unit, sTypoDescender=-below * unit, usWinAscent=above * unit, usWinDescent=below * unit)
    fb.setupPost()
    fb.save(path)

# ---------------------------------------------------------------- le dessin « carree » : ses accents
# Les accents, poses dans les deux rangees du haut (une lettre large de 5 ; de 3 pour le i).
ACCENTS = {"aigu": "...#. ..#..", "grave": ".#... ..#..", "circonflexe": "..#.. .#.#.", "trema": ".#.#. ....."}
ACCENTS_I = {"circonflexe": ".#. #.#", "trema": "#.# ..."}


def accent(base, name, narrow=False):
    """La minuscule base sous l'accent : ses deux rangees du haut (vides) le recoivent."""
    rows = list(G[base])
    top = (ACCENTS_I if narrow else ACCENTS)[name].split()
    if narrow:                                   # le i s'elargit a trois pixels, son fut au milieu
        rows = ["." + r + "." for r in rows]
        rows[0] = "..."
    return top + rows[2:]


for base, marks in {"e": "é:aigu è:grave ê:circonflexe ë:trema", "a": "à:grave â:circonflexe", "u": "ù:grave û:circonflexe",
                    "o": "ô:circonflexe"}.items():
    for m in marks.split():
        G[m[0]] = accent(base, m[2:])
G["î"] = accent("i", "circonflexe", True)
G["ï"] = accent("i", "trema", True)
G["ç"] = G["c"] + ["..#.."]

# Les capitales accentuees : deux rangees de plus au-dessus (leur image est plus haute).
HIGH = {}
for base, marks in {"E": "É:aigu È:grave Ê:circonflexe", "A": "À:grave"}.items():
    for m in marks.split():
        HIGH[m[0]] = ACCENTS[m[2:]].split() + G[base]
HIGH["Ç"] = [".....", "....."] + G["C"] + ["..#.."]


# ---------------------------------------------------------------- le dessin « originale »
SOURCE = Path(__file__).resolve().parent.parent / "resourcepack-prive" / "assets" / "crossfight" / "font" / "hud_texte.ttf"
# Les lettres retouchees : des demi-pixels de la police (six colonnes pour une lettre de trois pixels), de haut en bas,
# la derniere rangee posee sur la ligne de base.
RETOUCHES = {
    "s": ".##### ##.... .####. ....## ....## #####.",
    "z": "###### ...##. ..##.. .##... ##.... ######",
    # Les chiffres fermes, dont le creux d'un pixel se bouchait : deux creux bien ouverts.
    "0": ".####. ##..## ##..## ##..## ##..## ##..## ##..## .####.",
    # Le 2, qui se lisait comme un z.
    "2": ".####. ##..## ....## ...##. ..##.. .##... ##.... ######",
    "6": ".####. ##.... ##.... #####. ##..## ##..## ##..## .####.",
    "8": ".####. ##..## ##..## .####. ##..## ##..## ##..## .####.",
    "9": ".####. ##..## ##..## ##..## .##### ....## ....## .####.",
}


ROOT = Path(__file__).resolve().parent.parent


def originale(out, pack=False):
    """La police des infographies avec ses lettres retouchees, et le fournisseur qui la pose a deux pixels d'interface
    par pixel de police."""
    from fontTools.ttLib import TTFont
    from fontTools.ttLib.scaleUpem import scale_upem
    from fontTools.pens.ttGlyphPen import TTGlyphPen
    font = TTFont(SOURCE)
    pixel = font["head"].unitsPerEm // 12          # un pixel de la police, en unites (12 pixels dans le cadratin)
    scale_upem(font, font["head"].unitsPerEm * 2)  # deux fois plus d'unites : un demi-pixel tombe sur une unite entiere
    cmap = font.getBestCmap()
    for char, rows in RETOUCHES.items():
        rows = rows.split()
        pen = TTGlyphPen(None)
        for r, row in enumerate(rows):
            y = (len(rows) - 1 - r) * pixel
            x = 0
            while x < len(row):
                if row[x] != "#":
                    x += 1
                    continue
                end = x
                while end < len(row) and row[end] == "#":
                    end += 1
                # Un rectangle par suite de demi-pixels allumes, dans le sens des contours de la police.
                pen.moveTo((x * pixel, y)); pen.lineTo((x * pixel, y + pixel)); pen.lineTo((end * pixel, y + pixel)); pen.lineTo((end * pixel, y)); pen.closePath()
                x = end
        name = cmap[ord(char)]
        font["glyf"][name] = pen.glyph()
    folder = out / "assets" / "crossfight" / "font"
    folder.mkdir(parents=True, exist_ok=True)
    font.save(folder / "police_texte.ttf")
    provider = {"type": "ttf", "file": "crossfight:police_texte.ttf", "size": 24.0, "oversample": 4.0, "shift": [0.0, 0.0], "skip": ""}
    if pack:
        (folder / "police_texte.json").write_text(json.dumps({"providers": [provider]}, ensure_ascii=True), encoding="utf-8")
        public = json.loads((ROOT / "resourcepack" / "assets" / "minecraft" / "font" / "default.json").read_text(encoding="utf-8"))
        target = out / "assets" / "minecraft" / "font"
        target.mkdir(parents=True, exist_ok=True)
        (target / "default.json").write_text(json.dumps({"providers": [provider] + public["providers"]}, ensure_ascii=True), encoding="utf-8")
    else:
        (out / "police.json").write_text(json.dumps({"providers": [provider]}, ensure_ascii=True), encoding="utf-8")
    print("police originale :", len(RETOUCHES), "lettres retouchees")


def sheet(glyphs, rows_per_cell, cols=16):
    """Une planche : une case de 8 pixels de large par caractere, cols par rangee. Rend l'image et ses rangees de caracteres."""
    chars = list(glyphs)
    lines = [chars[i:i + cols] for i in range(0, len(chars), cols)]
    im = Image.new("RGBA", (cols * 8, len(lines) * rows_per_cell), (0, 0, 0, 0))
    for y, line in enumerate(lines):
        for x, c in enumerate(line):
            for r, row in enumerate(glyphs[c]):
                for k, px in enumerate(row):
                    if px == "#":
                        im.putpixel((x * 8 + k, y * rows_per_cell + r), (255, 255, 255, 255))
    return im, ["".join(line).ljust(cols, "\u0000") for line in lines]


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 1
    if sys.argv[1] == "--ttf":
        # La police « demi » en TrueType, dans le depot (un dessin fait ici) : tools/police/crossfight_texte.ttf.
        ttf(ROOT / "tools" / "police" / "crossfight_texte.ttf")
        print("tools/police/crossfight_texte.ttf :", len(D) + len(D_HIGH), "lettres")
        # Ses deux tailles reduites (10 % et 25 %), redessinees : crossfight_texte_90.ttf et crossfight_texte_75.ttf.
        for size in SIZES:
            ttf_reduced(ROOT / "tools" / "police" / f"crossfight_texte_{size}.ttf", size)
            print(f"tools/police/crossfight_texte_{size}.ttf")
        # La -25 % en graisse fine (traits d'un seul pixel) : crossfight_texte_75_fin.ttf.
        ttf_reduced(ROOT / "tools" / "police" / "crossfight_texte_75_fin.ttf", "75", light=True)
        print("tools/police/crossfight_texte_75_fin.ttf")
        # Et en graisse moyenne, entre la fine et la normale : crossfight_texte_75_moyen.ttf.
        ttf_reduced(ROOT / "tools" / "police" / "crossfight_texte_75_moyen.ttf", "75", light="moyen")
        print("tools/police/crossfight_texte_75_moyen.ttf")
        return 0
    pack = sys.argv[1] == "--pack"
    out = ROOT / "resourcepack-prive" if pack else Path(sys.argv[1])
    style = sys.argv[sys.argv.index("--style") + 1] if "--style" in sys.argv else "demi"
    if style == "originale":
        if not SOURCE.is_file():
            print("police des infographies absente (resourcepack-prive/) : rien a faire")
            return 0
        originale(out, pack)
        return 0
    # « trapue » et « demi » : les capitales accentuees font huit rangees au-dessus de la ligne (deux d'accent, six de lettre).
    glyphs, high, high_ascent = {"trapue": (T, T_HIGH, 8), "demi": (D, D_HIGH, 8)}.get(style, (G, HIGH, 9))
    tex = out / "assets" / "crossfight" / "textures" / "font"
    tex.mkdir(parents=True, exist_ok=True)
    low_im, low_chars = sheet(glyphs, 8)
    high_im, high_chars = sheet(high, 10)
    low_im.save(tex / "police.png")
    high_im.save(tex / "police_haut.png")
    providers = [
        {"type": "bitmap", "file": "crossfight:font/police.png", "height": 8, "ascent": 7, "chars": low_chars},
        {"type": "bitmap", "file": "crossfight:font/police_haut.png", "height": 10, "ascent": high_ascent, "chars": high_chars},
    ]
    if pack:
        # Dans le pack complet : la police "crossfight:police_texte" (le plugin sait par elle que le texte du jeu a
        # change) et la police par defaut du jeu, celle du pack public precedee de ces lettres.
        folder = out / "assets" / "crossfight" / "font"
        folder.mkdir(parents=True, exist_ok=True)
        (folder / "police_texte.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True), encoding="utf-8")
        (folder / "police_texte.ttf").unlink(missing_ok=True)          # la police agrandie d'un autre style
        public = json.loads((ROOT / "resourcepack" / "assets" / "minecraft" / "font" / "default.json").read_text(encoding="utf-8"))
        target = out / "assets" / "minecraft" / "font"
        target.mkdir(parents=True, exist_ok=True)
        (target / "default.json").write_text(json.dumps({"providers": providers + public["providers"]}, ensure_ascii=True), encoding="utf-8")
    else:
        (out / "police.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True), encoding="utf-8")
    if "--apercu" in sys.argv:
        text = ["Crossfight test : les sons et voix charges.", "Tu incarnes Byleth (FIRE EMBLEM) 0123456789",
                "Élève, déjà, être, où, garçon, naïf, forêt", "abcdefghijklmnopqrstuvwxyz", "ABCDEFGHIJKLMNOPQRSTUVWXYZ"]
        allg = dict(glyphs)
        im = Image.new("RGB", (300, len(text) * 12 + 6), (30, 30, 40))
        for i, line in enumerate(text):
            x = 4
            for c in line:
                rows, top = (high[c], 7 - high_ascent) if c in high else (allg.get(c), 0)
                if rows is None:
                    x += 4 if c == " " else 3
                    continue
                for r, row in enumerate(rows):
                    for k, px in enumerate(row):
                        if px == "#":
                            im.putpixel((x + k, 5 + i * 12 + r + top), (255, 255, 255))
                x += max(len(r.rstrip(".")) for r in rows) + 1
        im.resize((im.width * 4, im.height * 4), Image.NEAREST).save(sys.argv[sys.argv.index("--apercu") + 1])
    print(len(glyphs) + len(high), "lettres redessinees, style", style)
    return 0


if __name__ == "__main__":
    sys.exit(main())
