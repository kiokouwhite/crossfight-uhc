#!/usr/bin/env python3
"""La police de texte de Crossfight pour le jeu entier : les lettres carrees des infographies, redessinees pour etre
lisibles a la taille du texte de Minecraft.

Usage :  python3 tools/build_police.py <dossier> [--apercu image.png]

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
    out = Path(sys.argv[1])
    tex = out / "assets" / "crossfight" / "textures" / "font"
    tex.mkdir(parents=True, exist_ok=True)
    low, low_chars = sheet(G, 8)
    high, high_chars = sheet(HIGH, 10)
    low.save(tex / "police.png")
    high.save(tex / "police_haut.png")
    providers = [
        {"type": "bitmap", "file": "crossfight:font/police.png", "height": 8, "ascent": 7, "chars": low_chars},
        {"type": "bitmap", "file": "crossfight:font/police_haut.png", "height": 10, "ascent": 9, "chars": high_chars},
    ]
    (out / "police.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True), encoding="utf-8")
    if "--apercu" in sys.argv:
        text = ["Crossfight test : les sons et voix charges.", "Tu incarnes Byleth (FIRE EMBLEM) 0123456789",
                "Élève, déjà, être, où, garçon, naïf, forêt", "abcdefghijklmnopqrstuvwxyz", "ABCDEFGHIJKLMNOPQRSTUVWXYZ"]
        allg = dict(G)
        im = Image.new("RGB", (300, len(text) * 12 + 6), (30, 30, 40))
        for i, line in enumerate(text):
            x = 4
            for c in line:
                rows, top = (HIGH[c], -2) if c in HIGH else (allg.get(c), 0)
                if rows is None:
                    x += 4 if c == " " else 3
                    continue
                for r, row in enumerate(rows):
                    for k, px in enumerate(row):
                        if px == "#":
                            im.putpixel((x + k, 5 + i * 12 + r + top), (255, 255, 255))
                x += len(rows[2]) + 1
        im.resize((im.width * 4, im.height * 4), Image.NEAREST).save(sys.argv[sys.argv.index("--apercu") + 1])
    print(len(G) + len(HIGH), "lettres redessinees")
    return 0


if __name__ == "__main__":
    sys.exit(main())
