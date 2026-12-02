#!/usr/bin/env python3
"""Habille les menus de choix (ChoiceMenu : Abnegation, Strategie, Sus a la Cible, la voie de la Yato...) avec le
pack d'interface achete a Franuka (pack prive seulement).

Usage : python3 tools/build_menu_choix.py [--apercu image.png]

Comme les menus d'Anna (tools/build_menu_franuka.py, dont ce script reprend les outils) : une image de police qui
recouvre le coffre, posee par le titre du menu. La fenetre lavande deborde de dix pixels autour du coffre ; en haut,
la place du titre (le plugin l'ecrit par-dessus, dans la couleur du pack) ; dessous, les cases des choix ; en bas,
l'inventaire du joueur.

Une image par forme de menu, dans la police font/choix.json :
  - un menu d'une rangee de un a cinq choix (U+E010 a U+E014) : seules leurs cases sont dessinees, centrees,
    une case sur deux, la ou ChoiceMenu pose ses objets ;
  - un menu de une a six rangees pleines (U+E020 a U+E025) ;
  - la roue de trois choix (U+E030) ;
  - dans la police font/choix_cartes.json, un menu a une ou deux cartes de personnage (U+E032, U+E031).
U+E100 recule de 18 pixels (l'image part du bord de la fenetre) ; U+E101 revient au debut du titre apres l'image.
Sans les fichiers du pack d'interface, ce script ne fait rien : les menus gardent le coffre de Minecraft.
"""
import json
import sys
from pathlib import Path
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_menu_franuka as mf

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resourcepack-prive" / "assets" / "crossfight"
W, M = 176, mf.MARGIN


def height(rows):
    """La hauteur d'un coffre de tant de rangees, comme Minecraft le dessine."""
    return 114 + 18 * rows


def menu(rows, choices=None, bare=False):
    """Un menu : choices cases centrees sur une rangee (une case sur deux), ou toutes les cases de rows rangees.
    bare : sans les cases des choix (les icones posees a meme la fenetre : police choix_nu)."""
    slot, mine = mf.sprite("Item slots", "Slot_01_Empty"), mf.sprite("Item slots", "Slot_02_Empty")
    h = height(rows)
    im = Image.new("RGBA", (W, h), (0, 0, 0, 0))
    # Les cases des choix, sous la place du titre.
    if choices:
        start = (9 - (choices * 2 - 1)) // 2
        cols = [(start + 2 * k, 0) for k in range(choices)]
    else:
        cols = [(c, r) for r in range(rows) for c in range(9)]
    for c, r in ([] if bare else cols):
        im.alpha_composite(slot, (8 + 18 * c, 18 + 18 * r))
    # L'inventaire du joueur : trois rangees, puis sa barre.
    top = 32 + 18 * rows
    for c in range(9):
        for y in (top, top + 18, top + 36, top + 58):
            im.alpha_composite(mine, (8 + 18 * c, y))
    out = mf.nine(mf.sprite("Background boxes", "BGbox_01B"), W + 2 * M, h + 2 * M)
    out.alpha_composite(im, (M, M))
    return out


# La roue des menus a trois choix (ChoiceMenu.openWheel) : son centre est celui de la case du milieu d'un coffre
# de cinq rangees, ses trois parts sont celles de ChoiceMenu.wheelSector (en haut, en bas a gauche, en bas a droite).
WHEEL_ROWS, RADIUS = 5, 44
NAVY, CREAM = (62, 66, 110, 255), (255, 240, 220, 255)


def wheel(icons, tints):
    """Un rond coupe en trois parts, chacune a sa teinte et avec son icone ; dessous, l'inventaire du joueur."""
    import math
    mine = mf.sprite("Item slots", "Slot_02_Empty")
    h = height(WHEEL_ROWS)
    im = Image.new("RGBA", (W, h), (0, 0, 0, 0))
    cx, cy = 8 + 4 * 18 + 9, 18 + 2 * 18 + 9
    px = im.load()
    for y in range(cy - RADIUS - 2, cy + RADIUS + 3):
        for x in range(cx - RADIUS - 2, cx + RADIUS + 3):
            d = math.hypot(x - cx + 0.5, y - cy + 0.5)
            if d > RADIUS + 2:
                continue
            a = math.degrees(math.atan2(-(y - cy + 0.5), x - cx + 0.5)) % 360
            k = 0 if 30 < a < 150 else 1 if 150 <= a < 270 else 2
            # Le bord du rond et les trois rayons qui separent les parts, dans le bleu nuit du pack.
            edge = d > RADIUS or min(abs((a - b + 180) % 360 - 180) for b in (30, 150, 270)) * math.pi / 180 * d < 1.1
            shade = tints[k] if d < RADIUS - 3 else tuple(max(0, c - 28) for c in tints[k][:3]) + (255,)
            px[x, y] = NAVY if edge else shade
    # Le moyeu, au centre.
    for y in range(cy - 6, cy + 6):
        for x in range(cx - 6, cx + 6):
            d = math.hypot(x - cx + 0.5, y - cy + 0.5)
            if d <= 5.5:
                px[x, y] = NAVY if d > 3.6 else CREAM
    # L'icone de chaque part, a mi-rayon sur sa bissectrice.
    for k, a in enumerate((90, 210, 330)):
        ic = icons[k]
        x = cx + 25 * math.cos(math.radians(a)) - ic.width / 2
        y = cy - 25 * math.sin(math.radians(a)) - ic.height / 2
        im.alpha_composite(ic, (round(x), round(y)))
    top = 32 + 18 * WHEEL_ROWS
    for c in range(9):
        for y in (top, top + 18, top + 36, top + 58):
            im.alpha_composite(mine, (8 + 18 * c, y))
    out = mf.nine(mf.sprite("Background boxes", "BGbox_01B"), W + 2 * M, h + 2 * M)
    out.alpha_composite(im, (M, M))
    return out


# Les menus a cartes (ChoiceMenu, le Tutorat de Byleth) : un coffre de six rangees, une ou deux cartes de personnage
# (tools/build_selection.py, menu_card : 54 x 100 pixels, le haut a 26 pixels du haut du coffre) posees par le titre
# du menu, chacune sur son ombre ; dessous, l'inventaire du joueur. Deux cartes : chacune au milieu de sa moitie du
# coffre (les quatre colonnes que ChoiceMenu lui donne a cliquer) ; une carte : au milieu.
CARDS_ROWS, CARD_W, CARD_H, CARD_TOP = 6, 54, 100, 26
CARD_X = {1: [(W - CARD_W) // 2], 2: [8 + (72 - CARD_W) // 2, 98 + (72 - CARD_W) // 2]}


def cards_menu(n):
    from PIL import ImageDraw
    mine = mf.sprite("Item slots", "Slot_02_Empty")
    h = height(CARDS_ROWS)
    im = Image.new("RGBA", (W, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for x in CARD_X[n]:
        d.rounded_rectangle((x - 2, CARD_TOP - 2, x + CARD_W + 1, CARD_TOP + CARD_H + 1), radius=3, fill=NAVY)
        d.rounded_rectangle((x - 1, CARD_TOP - 1, x + CARD_W, CARD_TOP + CARD_H), radius=2, outline=(108, 116, 172, 255))
    top = 32 + 18 * CARDS_ROWS
    for c in range(9):
        for y in (top, top + 18, top + 36, top + 58):
            im.alpha_composite(mine, (8 + 18 * c, y))
    out = mf.nine(mf.sprite("Background boxes", "BGbox_01B"), W + 2 * M, h + 2 * M)
    out.alpha_composite(im, (M, M))
    return out


def advance(im):
    """L'avance d'une image de police dans Minecraft : jusqu'a sa derniere colonne non transparente, plus un pixel
    (la fenetre a une marge vide a droite : compter sa largeur entiere decalerait le titre vers la gauche)."""
    return im.getchannel("A").getbbox()[2] + 1


def cards_font(tex):
    """La police "choix_cartes" : les deux fenetres (U+E031 : deux cartes, U+E032 : une), les espaces qui menent
    le titre du menu d'une place de carte a l'autre (une carte avance de sa largeur et d'un pixel), et ceux qui
    centrent le titre."""
    full = advance(cards_menu(2))
    x2, x1 = CARD_X[2], CARD_X[1]
    advances = {"\ue100": -18, "\ue101": -full + 18,
                "\ue102": x2[0] - 8, "\ue103": x2[1] - (x2[0] + CARD_W + 1), "\ue104": 8 - (x2[1] + CARD_W + 1),
                "\ue105": x1[0] - 8, "\ue106": 8 - (x1[0] + CARD_W + 1)}
    # Le titre est centre : U+E110 a U+E117 avancent de 1, 2, 4... 128 pixels (ChoiceMenu compose le decalage).
    advances.update({chr(0xE110 + k): 1 << k for k in range(8)})
    providers = [{"type": "space", "advances": advances}]
    for n, code in ((2, 0xE031), (1, 0xE032)):
        im = cards_menu(n)
        im.save(tex / f"menu_cartes_{n}.png")
        providers.append({"type": "bitmap", "file": f"crossfight:font/menu_cartes_{n}.png", "height": im.height,
                          "ascent": 13 + M, "chars": [chr(code)]})
    return providers


def main():
    if not mf.ONE.is_dir():
        print("pack de Franuka absent (resourcepack-prive/ui-franuka/) : rien a faire, les menus gardent le coffre de Minecraft")
        return 0
    tex = ASSETS / "textures" / "font"
    tex.mkdir(parents=True, exist_ok=True)
    shapes = [(f"menu_choix_{n}", 0xE010 + n - 1, menu(1, n)) for n in range(1, 6)]
    shapes += [(f"menu_choix_r{r}", 0xE020 + r - 1, menu(r)) for r in range(1, 7)]
    # La roue des trois bonus d'Armin (Abnegation) : la botte en haut, le bouclier en bas a gauche, le poing en bas a droite.
    icones = ASSETS / "textures" / "item" / "icone"
    bonus = [icones / f"bonus_{n}.png" for n in ("speed", "resistance", "force")]
    if all(f.is_file() for f in bonus):
        shapes.append(("menu_choix_roue", 0xE030, wheel([Image.open(f).convert("RGBA") for f in bonus],
                                                         [(160, 196, 236, 255), (196, 198, 214, 255), (238, 176, 170, 255)])))
    else:
        print("  icones bonus_* absentes (python3 tools/build_icones.py d'abord) : pas de roue")
    providers = [{"type": "space", "advances": {"": -18, "": -advance(shapes[0][2]) + 18}}]
    for name, code, im in shapes:
        im.save(tex / f"{name}.png")
        providers.append({"type": "bitmap", "file": f"crossfight:font/{name}.png", "height": im.height, "ascent": 13 + M, "chars": [chr(code)]})
    font = ASSETS / "font"
    font.mkdir(parents=True, exist_ok=True)
    (font / "choix.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True, indent=1), encoding="utf-8")
    # Les memes menus d'une rangee, sans les cases des choix (ChoiceMenu.openCentered) : police choix_nu, memes caracteres.
    nus = [providers[0]]
    for n in range(1, 6):
        im = menu(1, n, bare=True)
        im.save(tex / f"menu_choix_nu_{n}.png")
        nus.append({"type": "bitmap", "file": f"crossfight:font/menu_choix_nu_{n}.png", "height": im.height, "ascent": 13 + M, "chars": [chr(0xE010 + n - 1)]})
    (font / "choix_nu.json").write_text(json.dumps({"providers": nus}, ensure_ascii=True, indent=1), encoding="utf-8")
    (font / "choix_cartes.json").write_text(json.dumps({"providers": cards_font(tex)}, ensure_ascii=True, indent=1), encoding="utf-8")
    print(f"{len(shapes)} habillages de menus de choix dans resourcepack-prive/ (police choix)")
    if "--apercu" in sys.argv:
        shapes[-1][2].save(sys.argv[sys.argv.index("--apercu") + 1])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
