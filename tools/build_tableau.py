#!/usr/bin/env python3
"""La barre de Soutien du tableau de droite, ses petits chiffres, et de quoi centrer les lignes du tableau (pack complet).

Usage : python3 tools/build_tableau.py [--apercu image.png]      (apres tools/build_police.py --pack et tools/build_tetes.py)

Ecrit dans resourcepack-prive/assets/crossfight/ :
- font/tableau.json et textures/font/tableau_barres.png, tableau_chiffres.png : la police "crossfight:tableau".
  Une barre par rang de Soutien (-, C, B, A, S), par niveau du Tutorat de Byleth (1 a 4 : les rangs 5 a 8) et par
  remplissage (0 a 46 pas) : le caractere 0xE400 + 64 x rang + pas,
  la lettre du rang ecrite au milieu, cernee de sombre (aucune avant le rang C). Les chiffres et la barre oblique du nombre ecrit dessous
  (« 40/100 ») : 0xE700 a 0xE70A, dans le dessin reduit de 25 % de la police du jeu (tools/build_police.py). Les
  images sont dessinees au double de leur taille a l'ecran : un demi-pixel du jeu par point.
- src/main/resources/tableau_largeurs.txt : la largeur de ces memes caracteres (« tableau code avance »), et celle du
  logo du titre (« logo 0 avance ») : le plugin y mesure ses lignes pour donner au tableau la largeur de son texte.
- font/tableau_demi.json et font/tableau_demi2.json : les caracteres du tableau (la police du jeu, les tetes, la barre
  et ses chiffres), sans image, qui reculent chacun de la moitie de leur largeur. Le plugin, qui ne connait pas la largeur des lettres, ecrit une ligne entre ses deux copies dans ces
  polices : elle se retrouve centree sur son point de depart (game/ScoreboardManager.java).
"""
import json
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_police as police  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resourcepack-prive" / "assets" / "crossfight"
RES = ROOT / "src" / "main" / "resources"
FONTS = ROOT / "tools" / "police"
RANKS = "-CBAS1234"          # les rangs de Soutien, puis les niveaux du Tutorat de Byleth
STEPS = 46                       # pas de remplissage : deux points d'image chacun
BAR_W, BAR_H = 96, 14            # la barre, en points d'image (48 x 7 pixels du jeu)
CELL_H, BAR_Y = 20, 3            # la case d'une barre : la lettre et son cerne depassent la barre
DIGITS = "0123456789/"
DIGIT_W, DIGIT_H = 16, 18
BAR_AT, DIGIT_AT = 0xE400, 0xE700


def bar(rank, step):
    im = Image.new("RGBA", (BAR_W, CELL_H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    y = BAR_Y
    d.rectangle([0, y, BAR_W - 1, y + BAR_H - 1], fill=(22, 18, 28, 255), outline=(230, 232, 245, 255))
    if step:
        d.rectangle([2, y + 2, 1 + 2 * step, y + BAR_H - 3], fill=(255, 200, 70, 255))
        d.rectangle([2, y + 2, 1 + 2 * step, y + 4], fill=(255, 236, 150, 255))
    font = ImageFont.truetype(str(FONTS / "crossfight_texte.ttf"), 24)
    letter = RANKS[rank]
    if letter == "-":                                      # pas encore de rang : la barre seule
        return im
    box = d.textbbox((0, 0), letter, font=font)
    lx = (BAR_W - (box[2] - box[0])) // 2 - box[0]
    ly = y + (BAR_H - (box[3] - box[1])) // 2 - box[1]
    for dx in (-2, 0, 2):
        for dy in (-2, 0, 2):
            if dx or dy:
                d.text((lx + dx, ly + dy), letter, font=font, fill=(30, 20, 25, 255))
    d.text((lx, ly), letter, font=font, fill=(255, 255, 255, 255))
    return im


def digit(c):
    im = Image.new("RGBA", (DIGIT_W, DIGIT_H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    d.text((0, 0), c, font=ImageFont.truetype(str(FONTS / "crossfight_texte_75_moyen.ttf"), 24), fill=(255, 255, 255, 255))
    return im


def advance(im, height):
    """L'avance que le jeu donne a une image de police : sa largeur d'encre a l'echelle, plus un pixel."""
    box = im.getbbox()
    return int(0.5 + (box[2] if box else 0) * height / im.height) + 1


def main():
    if not (ASSETS / "font" / "police_texte.json").is_file():
        print("police du jeu absente du pack complet (tools/build_police.py --pack) : rien a faire")
        return 0
    tex = ASSETS / "textures" / "font"
    tex.mkdir(parents=True, exist_ok=True)
    widths = {" ": 4}
    # la police du jeu : chaque lettre avance de sa largeur d'encre, plus un pixel
    for table in (police.D, police.D_HIGH):
        for c, rows in table.items():
            widths[c] = max(len(r.rstrip(".")) for r in rows) + 1
    # les tetes des personnages (tools/build_tetes.py)
    heads = ASSETS / "font" / "tetes.json"
    if heads.is_file():
        for prov in json.loads(heads.read_text(encoding="utf-8"))["providers"]:
            im = Image.open(ASSETS / "textures" / prov["file"].split(":", 1)[1])
            widths[prov["chars"][0]] = advance(im, prov["height"])
    # les barres
    sheet = Image.new("RGBA", ((STEPS + 1) * BAR_W, len(RANKS) * CELL_H), (0, 0, 0, 0))
    rows = []
    for r in range(len(RANKS)):
        for s in range(STEPS + 1):
            sheet.alpha_composite(bar(r, s), (s * BAR_W, r * CELL_H))
            widths[chr(BAR_AT + 64 * r + s)] = BAR_W // 2 + 1
        rows.append("".join(chr(BAR_AT + 64 * r + s) for s in range(STEPS + 1)))
    sheet.save(tex / "tableau_barres.png")
    # les chiffres
    digits = Image.new("RGBA", (len(DIGITS) * DIGIT_W, DIGIT_H), (0, 0, 0, 0))
    for i, c in enumerate(DIGITS):
        im = digit(c)
        digits.alpha_composite(im, (i * DIGIT_W, 0))
        widths[chr(DIGIT_AT + i)] = advance(im, DIGIT_H // 2)
    digits.save(tex / "tableau_chiffres.png")
    font = {"providers": [
        {"type": "bitmap", "file": "crossfight:font/tableau_barres.png", "height": CELL_H // 2, "ascent": 9, "chars": rows},
        {"type": "bitmap", "file": "crossfight:font/tableau_chiffres.png", "height": DIGIT_H // 2, "ascent": 8,
         "chars": ["".join(chr(DIGIT_AT + i) for i in range(len(DIGITS)))]},
    ]}
    (ASSETS / "font" / "tableau.json").write_text(json.dumps(font, ensure_ascii=True), encoding="utf-8")
    for name in ("tableau_demi", "tableau_demi2"):
        (ASSETS / "font" / (name + ".json")).write_text(
            json.dumps({"providers": [{"type": "space", "advances": {c: -w / 2 for c, w in widths.items()}}]}, ensure_ascii=True), encoding="utf-8")
    # La meme table pour le plugin (game/ScoreboardManager.java), avec la largeur du logo du titre (ses deux moities,
    # recollees d'un pixel : font/logo.json du pack public).
    lines = ["# Genere par tools/build_tableau.py : l'avance des caracteres du tableau de droite (police, point de code, avance)."]
    logo = ROOT / "resourcepack" / "assets" / "crossfight" / "font" / "logo.json"
    if logo.is_file():
        total = 0
        for prov in json.loads(logo.read_text(encoding="utf-8"))["providers"]:
            if prov["type"] == "space":
                total += sum(prov["advances"].values())
            elif prov["type"] == "bitmap":
                im = Image.open(ROOT / "resourcepack" / "assets" / "crossfight" / "textures" / prov["file"].split(":", 1)[1])
                cols = len(prov["chars"][0])
                for k in range(cols):
                    total += advance(im.crop((k * im.width // cols, 0, (k + 1) * im.width // cols, im.height)), prov["height"])
        lines.append(f"logo 0 {total:g}")
    for c in sorted(widths):
        lines.append(f"tableau {ord(c):04x} {widths[c]:g}")
    (RES / "tableau_largeurs.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
    if "--apercu" in sys.argv:
        out = Image.new("RGBA", (BAR_W * 3 + 16, len(RANKS) * (CELL_H + 4) + DIGIT_H + 8), (48, 52, 66, 255))
        for r in range(len(RANKS)):
            for k, s in enumerate((0, 18, STEPS)):
                out.alpha_composite(bar(r, s), (4 + k * (BAR_W + 4), 4 + r * (CELL_H + 4)))
        out.alpha_composite(digits, (4, len(RANKS) * (CELL_H + 4) + 4))
        out.resize((out.width * 2, out.height * 2), Image.NEAREST).save(sys.argv[sys.argv.index("--apercu") + 1])
    print("tableau :", len(RANKS) * (STEPS + 1), "barres,", len(DIGITS), "chiffres,", len(widths), "largeurs")
    return 0


if __name__ == "__main__":
    sys.exit(main())
