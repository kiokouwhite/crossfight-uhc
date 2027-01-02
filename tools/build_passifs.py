#!/usr/bin/env python3
"""Les passifs en haut a gauche de l'ecran (hud/PassiveHud.java), avec le pack d'interface et les icones achetes.

Usage :  python3 tools/build_passifs.py                      ecrit les images dans le pack complet
         python3 tools/build_passifs.py --apercu image.png   planche de quelques personnages

Comme l'orbe de l'ultime, ce sont des images de 960 x 540 que le jeu etire en plein ecran (camera_overlay) :
vides sauf le coin haut gauche, ou chaque passif du personnage a sa case. Une image par personnage, par
combinaison de passifs allumes (bit i : le i-e passif agit en ce moment) et avec ou sans texte (/cf passif show) :
passif/<perso>_<allumes>_<0|1>.png dans resourcepack-prive/assets/crossfight/textures/. Les passifs d'un personnage
et leur ordre viennent de tools/guide_capacites.json (l'export du plugin) ; leurs icones, des recettes de
tools/build_icones.py, ou a defaut de l'objet du jeu (client.jar, jamais versionne).
"""
import io
import json
import os
import sys
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw, ImageEnhance, ImageFont

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_icones  # noqa: E402
from build_guide import accent  # noqa: E402
from build_menu_franuka import nine, sprite, SRC  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "tools" / "guide_capacites.json"
OUT = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "passif"
CLIENT = Path("/home/user/mcclient/client.jar")
# Ailleurs (le dossier de travail d'une session) : --jeu <client.jar> ou la variable CROSSFIGHT_CLIENT_JAR.
if "--jeu" in sys.argv:
    CLIENT = Path(sys.argv[sys.argv.index("--jeu") + 1])
elif os.environ.get("CROSSFIGHT_CLIENT_JAR"):
    CLIENT = Path(os.environ["CROSSFIGHT_CLIENT_JAR"])
# Les icones deja baties dans le pack prive (tools/build_icones.py) : reprises quand les packs achetes ne sont plus la.
BATIES = Path(__file__).resolve().parent.parent / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "item" / "icone"
W, H = 960, 540
MARGIN = 8
CELL = 40                         # la case de l'icone (32 x 32 au milieu)
TEXT_W = 250                      # largeur du texte a cote des icones
BADGE = 22                        # la fleche verte / la croix rouge d'activation
# L'animation de la fleche quand un passif s'allume (hud/PassiveHud : une image par etape, 2 ticks chacune) :
# (decalage vertical, opacite de la fleche, halo vert, eclat). L'etape 0 est la fleche au repos.
# Les passifs qui peuvent agir sur des allies en meme temps (PassiveHud.ALLY_PASSIVES) : une seconde fleche
# verte, a gauche de la premiere, quand c'est le cas (masque "a<bits>" dans le nom de l'image).
ALLY_PASSIVES = {"marth_charisme", "marth_leader", "byleth_embleme"}
FRAMES = [(9, 0.35, 0, False), (4, 0.8, 70, False), (-3, 1.0, 150, True), (-5, 1.0, 120, True), (-2, 1.0, 60, False), (0, 1.0, 0, False)]
# La croix quand un passif s'eteint (etapes "x1".."x6") : (taille, decalage horizontal, halo rouge).
CROSS = [(0.35, 0, 0), (0.75, 0, 70), (1.3, 0, 150), (1.15, -2, 110), (1.0, 2, 50), (1.0, 0, 0)]
# La police de texte du jeu (tools/build_police.py --ttf), a la place de celle du pack achete.
FONT = Path(__file__).resolve().parent / "police" / "crossfight_texte.ttf"
GOLD, WHITE, SHADOW = (255, 214, 120, 255), (245, 240, 230, 255), (30, 20, 25, 255)


def passives(character):
    # "hud": false dans l'export : un passif sans case en haut a gauche (Ability.hudPassive : les titans voles d'Eren).
    return [a for a in character["abilities"] if a["type"] == "Passif" and not a["weapon"] and a.get("hud", True)]


def recipes():
    out = {}
    for people in build_icones.RECIPES.values():
        for abilities in people.values():
            for _, ident, recipe in abilities:
                out[ident] = recipe
    return out


def item_texture(name):
    """L'objet du jeu (16 x 16, agrandi deux fois) quand le passif n'a pas encore d'icone a lui."""
    try:
        with zipfile.ZipFile(CLIENT) as z:
            raw = z.read(f"assets/minecraft/textures/item/{name}.png")
        return Image.open(io.BytesIO(raw)).convert("RGBA").crop((0, 0, 16, 16)).resize((32, 32), Image.NEAREST)
    except Exception:
        return Image.new("RGBA", (32, 32), (0, 0, 0, 0))


def icon_for(a, rec):
    if a["id"] in rec:
        try:
            return build_icones.icon(rec[a["id"]])
        except FileNotFoundError:
            batie = BATIES / f"{a['id']}.png"
            if not batie.is_file(): raise
            return Image.open(batie).convert("RGBA").resize((32, 32), Image.NEAREST)
    return item_texture(a.get("icon") or "paper")


def wrap(text, font, width):
    words, lines, line = text.split(), [], ""
    d = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    for w in words:
        test = (line + " " + w).strip()
        if d.textlength(test, font=font) > width and line:
            lines.append(line)
            line = w
        else:
            line = test
    lines.append(line)
    return lines


# Le titre et le texte du dessous ont chacun leur police, redessinee a sa taille (tools/build_police.py --ttf) : le
# titre 10 % plus petit que la police classique, le texte 25 % plus petit. A la taille 24, un pixel de ces polices vaut
# un pixel de l'image : les lettres restent nettes, sans etirement.
STEP, TITLE_STEP = 14, 15
GAP, PAD = 8, 8                   # entre l'icone et le texte ; entre le texte et le bord de la carte
TITLE_FONT = ImageFont.truetype(str(FONT.with_name("crossfight_texte_75.ttf")), 24)
BODY_FONT = ImageFont.truetype(str(FONT.with_name("crossfight_texte_75_moyen.ttf")), 24)


def body_wrap(text, font=None, width=None):
    """Coupe le texte du dessous a la largeur de la carte, dans sa police."""
    return wrap(text, BODY_FONT, TEXT_W if width is None else width)


def body_text(im, x, y, line, fill=WHITE, title=False, justify=0):
    """Ecrit une ligne du texte du dessous (ou du titre) dans sa police, sans lissage.
    justify : la largeur a remplir. Les mots sont alors ecartes pour que la ligne aille d'un bord a l'autre (sauf si
    elle n'a qu'un mot, ou s'il faudrait des espaces demesures)."""
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    font = TITLE_FONT if title else BODY_FONT
    words = line.split()
    if justify and len(words) > 1:
        widths = [d.textlength(w, font=font) for w in words]
        gap = (justify - sum(widths)) / (len(words) - 1)
        if gap <= 3 * d.textlength(" ", font=font):
            pos = float(x)
            for w, width in zip(words, widths):
                d.text((round(pos), y), w, font=font, fill=tuple(fill))
                pos += width + gap
            return
    d.text((x, y), line, font=font, fill=tuple(fill))


def body_block(im, x, y, lines, width=None):
    """Ecrit le texte du dessous, justifie : toutes ses lignes vont d'un bord a l'autre, sauf la derniere."""
    for k, line in enumerate(lines):
        body_text(im, x, y + k * STEP, line, justify=0 if k == len(lines) - 1 else (TEXT_W if width is None else width))


def text_width(names, lines, font):
    """La largeur du texte d'une carte : sa ligne la plus longue (titre a sa taille, dessous reduit)."""
    d = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    return int(max([d.textlength(n, font=TITLE_FONT) for n in names] + [d.textlength(l, font=BODY_FONT) for l in lines] + [0])) + 1


def card_right(names, lines, font):
    """Le bord droit d'une carte de gauche : le meme pour toutes, quelle que soit la longueur du texte."""
    return MARGIN + CELL + GAP + TEXT_W + PAD


def card_height(names, lines):
    """La hauteur d'une carte selon ses nombres de lignes de titre et de texte."""
    return max(CELL, 3 + names * TITLE_STEP + lines * STEP + 4)


def text_drop(names, lines):
    """De combien descendre le texte d'une carte plus courte que son icone (un titre et une seule ligne) : il est centre en hauteur."""
    return max(0, (CELL - (3 + names * TITLE_STEP + lines * STEP + 4) + 1) // 2)


def fit(name, font, width=None):
    """Le nom d'une capacite sur une ligne : s'il depasse la largeur du texte de la carte, il est coupe au dernier mot
    qui tient et finit par des points de suspension."""
    width, font = TEXT_W if width is None else width, TITLE_FONT
    d = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    if d.textlength(name, font=font) <= width:
        return name
    words = name.split()
    while len(words) > 1 and d.textlength(" ".join(words[:-1]) + "\u2026", font=font) > width:
        words.pop()
    return " ".join(words[:-1]) + "\u2026"


def spark(im, x, y):
    """Le petit eclat d'activation : une etoile doree a quatre branches."""
    d = ImageDraw.Draw(im)
    for dx, dy in ((0, -3), (0, -2), (0, -1), (0, 1), (0, 2), (0, 3), (-3, 0), (-2, 0), (-1, 0), (1, 0), (2, 0), (3, 0)):
        d.point((x + dx, y + dy), fill=(255, 236, 150, 255))
    d.point((x, y), fill=(255, 255, 255, 255))
    for dx, dy in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        d.point((x + dx, y + dy), fill=(255, 200, 80, 200))


# Les passifs a compteur : ni fleche ni croix. A leur place, en bas a droite de la case, une fenetre transparente
# ou se voit un badge porte par l'image de l'orbe (tools/build_ultime_franuka.py). Plus aucun passif n'en a depuis la
# refonte d'Eren (son Elimination Morale a disparu).
COUNTERS = set()
# Les passifs qui ne font que se declencher (le vol de vie de l'Embleme de Feu de Byleth, a chaque coup) : pas de croix
# au repos ni quand ils s'eteignent, la fleche seulement quand ils agissent (hud/PassiveHud.SANS_CROIX, sans son).
SANS_CROIX = {"byleth_embleme"}
COUNTER_W = 36      # la largeur de la fenetre du badge, en partant du bord droit de la case (+2)


def counter_box(y):
    """La fenetre du badge d'un passif a compteur dont la case commence en y."""
    return (MARGIN + CELL + 2 - COUNTER_W, y + CELL - 15, MARGIN + CELL + 2, y + CELL)


# Bordure verte pour un passif (vive quand il agit), jaune pour un actif dont l'effet dure.
PANEL, EDGE, DIM_EDGE = (22, 18, 28, 190), (110, 225, 120, 255), (85, 145, 95, 230)
ACTIVE_EDGE = (255, 210, 70, 255)


def actives(character):
    """Les capacites non passives, dans l'ordre du plugin (hud/PassiveHud.actives)."""
    return [a for a in character["abilities"] if a["type"] != "Passif"]


TEXTS = json.loads((ROOT / "tools" / "textes_hud.json").read_text(encoding="utf-8"))


# Les six Dusts de Weiss, dans l'ordre du plugin (Myrtenaster) : une capacite dont le texte les enumere
# ("Rouge : ... Bleu : ...") a une variante par Dust, qui ne montre que la sienne ("d0" a "d5", le suffixe du code
# de l'image). Le plugin choisit la Dust en cours (Character.hudTextVariant).
DUSTS = ["Rouge", "Bleu", "Jaune", "Cyan", "Blanche", "Violette"]
TEXT_VARIANTS = {"weiss": [f"d{i}" for i in range(len(DUSTS))]}


def text_variants(character):
    """Les variantes de texte d'un personnage (vide le plus souvent)."""
    return TEXT_VARIANTS.get(character["id"], [])


def dust_parts(a):
    """Le texte d'une capacite decoupe par Dust (six morceaux, "Rouge : ..." d'abord), ou None s'il ne les enumere pas."""
    full = TEXTS.get(a["id"], {}).get("vous") or accent(a["description"])
    cuts = [full.find(name + " :") for name in DUSTS]
    if any(c < 0 for c in cuts) or cuts != sorted(cuts):
        return None
    return [full[c:(cuts[i + 1] if i + 1 < len(cuts) else len(full))].strip() for i, c in enumerate(cuts)]


def text_of(a, text, tv=""):
    """Le texte d'une capacite selon le mode : 1 = dit au joueur ("vous"), 2 = court (tools/textes_hud.json).
    tv : la variante de texte ("d3" : la seule Dust cyan), quand la capacite en a."""
    if tv.startswith("d"):
        parts = dust_parts(a)
        if parts:
            return parts[int(tv[1:])]
    t = TEXTS.get(a["id"], {})
    if text == 2:
        return t.get("court") or t.get("vous") or accent(a["description"])
    return t.get("vous") or accent(a["description"])


def weapon_abilities(character):
    """Les passifs portes par l'arme : une seule carte, celle de l'arme. (Un actif d'arme, comme la Falchion,
    n'apparait que quand il sert : la carte d'actif, sous les passifs.)"""
    own = [a for a in character["abilities"] if a["weapon"] and a["type"] == "Passif"]
    # Une arme dont l'effet n'est porte par aucune capacite liee a l'arme (le style de l'equipement de SNK,
    # "weaponNote" dans l'export) : sa carte porte cet effet, sous l'id <perso>_style dans tools/textes_hud.json.
    if not own and character.get("weaponNote"):
        own = [{"id": character["id"] + "_style", "name": character.get("weapon") or "Arme", "description": character["weaponNote"],
                "type": "Passif", "weapon": True, "icon": character.get("weaponIcon") or "iron_sword"}]
    return own


# Les armes dont la carte change selon un choix du joueur : variante -> textes (le suffixe du code de l'image).
WEAPON_VARIANTS = {
    "corrin": {
        "l": {"vous": "Voie de la Lumière : la Yato devient Éclatante à 2 kills d'équipe (Vitesse, Résistance), puis Alpha à 5 (Vitesse II, Résistance, 15 cœurs).",
              "court": "Lumière : Éclatante à 2 kills équipe, Alpha à 5"},
        "t": {"vous": "Voie des Ténèbres : la Yato devient Yato de l'Ombre (9,5) à 1 kill de Corrin, puis Oméga (10,5) à 5.",
              "court": "Ténèbres : Ombre à 1 kill, Oméga à 5"},
    },
}


def variants(character):
    return [""] + list(WEAPON_VARIANTS.get(character["id"], {}))


def codes(character):
    """Les couples (code, variante) des images de gauche d'un personnage. code = texte (0 aucun, 1 long, 2 court)
    + 3 x carte de l'arme ; la variante est celle de l'arme quand sa carte est montree (Yato : l, t), sinon celle
    du texte quand il est montre (Weiss : d0 a d5), sinon rien."""
    out = []
    for k in range(6 if weapon_abilities(character) else 3):
        if k >= 3:
            out += [(k, v) for v in variants(character)]
        elif k % 3 and text_variants(character):
            out += [(k, v) for v in text_variants(character)]
        else:
            out.append((k, ""))
    return out


def weapon_lines(character, text, font, variant=""):
    """Le texte de la carte de l'arme : chaque capacite de l'arme, son nom puis son texte (ou celui de la variante)."""
    lines = []
    v = WEAPON_VARIANTS.get(character["id"], {}).get(variant)
    if v:
        return body_wrap(v["court" if text == 2 else "vous"], font)
    for a in weapon_abilities(character):
        # La capacite qui porte le nom de l'arme (Falchion, Yato...) : son texte seul, le titre suffit.
        same = accent(a["name"]) == accent(character.get("weapon") or "")
        lines += body_wrap(("" if same else accent(a["name"]) + " : ") + text_of(a, text), font)
    return lines


def weapon_height(character, text, font, variant=""):
    if not weapon_abilities(character):
        return 0
    return (CELL if not text else card_height(1, len(weapon_lines(character, text, font, variant)))) + 4


def weapon_edge(character):
    """La bordure de l'arme : verte, comme les passifs (sa carte ne porte que des passifs)."""
    return EDGE


def weapon_icon(character):
    """L'image de l'arme : l'objet du jeu (l'export donne sa matiere), a defaut l'objet de sa premiere capacite."""
    return item_texture(character.get("weaponIcon") or weapon_abilities(character)[0].get("icon") or "iron_sword")


def draw_weapon(im, d, character, text, font, variant=""):
    """La carte de l'arme, en tete de la colonne de gauche : bordure verte, sans fleche ni croix."""
    y = MARGIN
    edge = weapon_edge(character)
    lines = weapon_lines(character, text, font, variant) if text else []
    h = weapon_height(character, text, font, variant) - 4
    title = accent(character.get("weapon") or "Arme")
    if text:
        d.rectangle([MARGIN, y, card_right([title], lines, font), y + h - 1], fill=PANEL, outline=edge)
    d.rectangle([MARGIN, y, MARGIN + CELL - 1, y + CELL - 1], fill=PANEL, outline=edge)
    d.rectangle([MARGIN + 1, y + 1, MARGIN + CELL - 2, y + CELL - 2], outline=edge[:3] + (120,))
    if variant:
        # L'icone un peu plus petite, en haut de la case, et sous elle une fenetre transparente centree : le badge
        # d'avancement, porte par l'image de l'orbe (tools/build_ultime_franuka.py), se dessine dessous et s'y voit.
        im.alpha_composite(weapon_icon(character).resize((24, 24), Image.NEAREST), (MARGIN + 8, y + 3))
        im.paste((0, 0, 0, 0), (MARGIN + 2, y + 26, MARGIN + CELL - 2, y + CELL - 1))
    else:
        im.alpha_composite(weapon_icon(character), (MARGIN + 4, y + 4))
    if text:
        tx = MARGIN + CELL + GAP
        drop = text_drop(1, len(lines))
        body_text(im, tx, y + 2 + drop, title, (230, 232, 245, 255), True)
        body_block(im, tx, y + 3 + drop + TITLE_STEP, lines)


def row_height(a, text, font):
    """La hauteur d'une case (avec son texte, selon la description). Un texte qui change avec la Dust garde la
    hauteur de sa plus longue variante : la carte d'actif, dessous, ne bouge pas quand Weiss change de Dust."""
    if not text:
        return CELL
    parts = dust_parts(a)
    longest = max(len(body_wrap(t, font)) for t in parts) if parts else len(body_wrap(text_of(a, text), font))
    # Un nom trop long pour une ligne en prend deux : la carte grandit d'autant.
    return card_height(len(title_lines(a, font)), longest)


def title_lines(a, font, width=None):
    """Le nom de la capacite, sur une ligne ou sur deux s'il depasse la largeur du texte."""
    return wrap(accent(a["name"]), TITLE_FONT, TEXT_W if width is None else width)


def block_height(character, text, font, weapon=False, variant=""):
    """La hauteur du bloc de gauche (l'arme si montree, puis les passifs) : la ou commence la carte d'un actif."""
    return (weapon_height(character, text, font, variant) if weapon else 0) + sum(row_height(a, text, font) + 4 for a in passives(character))


def render(character, mask, text, rec, font, frame=0, cross=0, only=None, weapon=False, no_passives=False, allies=0, variant="", tv=""):
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    y = MARGIN
    if weapon and weapon_abilities(character):
        draw_weapon(im, d, character, text, font, variant)
        y += weapon_height(character, text, font, variant)
    for i, a in enumerate([] if no_passives else passives(character)):
        lit = bool(mask & (1 << i))
        lines = body_wrap(text_of(a, text, tv), font) if text else []
        h = row_height(a, text, font)
        if text:
            # Le panneau du texte, sombre et translucide, borde d'un filet.
            d.rectangle([MARGIN, y, card_right(title_lines(a, font), lines, font), y + h - 1], fill=PANEL, outline=EDGE if lit else DIM_EDGE)
        d.rectangle([MARGIN, y, MARGIN + CELL - 1, y + CELL - 1], fill=PANEL, outline=EDGE if lit else DIM_EDGE)
        icon = icon_for(a, rec)
        if not lit:
            icon = ImageEnhance.Color(icon).enhance(0.25)
            icon = ImageEnhance.Brightness(icon).enhance(0.55)
        im.alpha_composite(icon, (MARGIN + 4, y + 4))
        if lit:
            d.rectangle([MARGIN + 1, y + 1, MARGIN + CELL - 2, y + CELL - 2], outline=(170, 255, 170, 120))
        # Un passif a compteur n'a ni fleche ni croix : la fenetre du badge prend leur place (en fin de case).
        counter = a["id"] in COUNTERS
        # La fleche du pack d'icones, en bas a droite de la case : verte vers le haut quand le passif agit,
        # une croix rouge quand il est au repos.
        # Version 32 x 32 (plus detaillee), rognee puis ramenee a 22 px : elle deborde un peu de la case.
        arrow = build_icones.icon_of("Objets 3217" if lit else "Objets 136", 32)
        arrow = arrow.crop(arrow.getbbox()).resize((BADGE, BADGE), Image.NEAREST)
        ax, ay = MARGIN + CELL - BADGE + 3, y + CELL - BADGE
        if lit and allies & (1 << i) and not counter:
            # La seconde fleche : des allies en profitent aussi.
            second = build_icones.icon_of("Objets 3217", 32)
            second = second.crop(second.getbbox()).resize((BADGE, BADGE), Image.NEAREST)
            im.alpha_composite(second, (ax - BADGE + 4, ay))
        if counter:
            im.paste((0, 0, 0, 0), counter_box(y))
        elif lit and frame and i == only:
            dy, alpha, glow, sparkle = FRAMES[frame - 1]
            if glow:      # un halo vert qui pulse derriere la fleche
                halo = Image.new("RGBA", im.size, (0, 0, 0, 0))
                hd = ImageDraw.Draw(halo)
                for r, op in ((15, glow // 3), (12, glow // 2), (9, glow)):
                    hd.ellipse([ax + BADGE // 2 - r, ay + dy + BADGE // 2 - r, ax + BADGE // 2 + r, ay + dy + BADGE // 2 + r], fill=(90, 255, 120, op))
                im.alpha_composite(halo)
            if alpha < 1:
                arrow.putalpha(arrow.getchannel("A").point(lambda v: int(v * alpha)))
            im.alpha_composite(arrow, (ax, ay + dy))
            if sparkle:
                spark(im, ax + BADGE - 1, ay + dy + 2)
                spark(im, ax + 2, ay + dy + 6)
        elif not lit and cross and i == only and a["id"] not in SANS_CROIX:
            size, dx, glow = CROSS[cross - 1]
            cx, cy = ax + BADGE // 2 + dx, ay + BADGE // 2
            if glow:      # un halo rouge qui claque derriere la croix
                halo = Image.new("RGBA", im.size, (0, 0, 0, 0))
                hd = ImageDraw.Draw(halo)
                for r, op in ((15, glow // 3), (12, glow // 2), (9, glow)):
                    hd.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(255, 70, 60, op))
                im.alpha_composite(halo)
            n = max(4, round(BADGE * size))
            big = build_icones.icon_of("Objets 136", 32)
            big = big.crop(big.getbbox()).resize((n, n), Image.NEAREST)
            im.alpha_composite(big, (cx - n // 2, cy - n // 2))
        elif lit or a["id"] not in SANS_CROIX:
            im.alpha_composite(arrow, (ax, ay))
        if text:
            tx = MARGIN + CELL + GAP
            names = title_lines(a, font)
            drop = text_drop(len(names), len(lines))
            for k, line in enumerate(names):
                body_text(im, tx, y + 2 + drop + k * TITLE_STEP, line, GOLD if lit else (215, 195, 150, 255), True)
            body_block(im, tx, y + 3 + drop + len(names) * TITLE_STEP, lines)
        y += h + 4
    return im


# Le glissement d'une carte qui arrive (de dehors de l'ecran) ou qui s'en va : part de sa largeur, etape par etape.
SLIDE_IN = [0.75, 0.45, 0.15]
SLIDE_OUT = [0.3, 0.7]


def slide_in(base, layer, dx):
    """Pose le calque sur l'image, decale de dx pixels (negatif : vers la gauche)."""
    if dx < 0:
        base.alpha_composite(layer, (0, 0), (-dx, 0))
    else:
        base.alpha_composite(layer, (dx, 0))


def save(im, path):
    """En palette (256 couleurs, transparence comprise) : des images bien plus legeres, identiques a l'oeil."""
    im.quantize(colors=256, method=Image.Quantize.FASTOCTREE).save(path, optimize=True)


# Les images se rendent en parallele (un processus par coeur) : chaque tache est (fonction, arguments, chemin).
# Generation incrementale : chaque image garde dans .manifest.json l'empreinte de ses ingredients (le code des
# outils, le personnage, ses textes et ses icones, les parametres du rendu) ; une image dont l'empreinte n'a pas
# change n'est pas redessinee, et les images qui ne correspondent plus a aucune tache sont supprimees.
def tools_hash():
    import hashlib
    h = hashlib.sha1()
    for name in ("build_passifs.py", "build_actifs.py", "build_influences.py", "build_icones.py", "build_guide.py"):
        h.update((ROOT / "tools" / name).read_bytes())
    return h.hexdigest()


TOOLS_HASH = None


def job_key(*parts):
    """L'empreinte d'une image : les outils, et ce que la tache utilise (serialisable en JSON)."""
    import hashlib
    global TOOLS_HASH
    if TOOLS_HASH is None:
        TOOLS_HASH = tools_hash()
    return hashlib.sha1(json.dumps([TOOLS_HASH, parts], sort_keys=True, default=str, ensure_ascii=False).encode()).hexdigest()


def ingredients(character, rec):
    """Ce qui entre dans les images d'un personnage : sa fiche, ses textes, ses recettes d'icones."""
    ids = [a["id"] for a in character["abilities"]]
    return [character, {i: TEXTS.get(i) for i in ids}, {i: rec.get(i) for i in ids}, WEAPON_VARIANTS.get(character["id"])]


def run_jobs(jobs, out, keep_others=False):
    """jobs : (fonction, args, kwargs, chemin, empreinte). Rend ce qui a change, supprime ce qui n'a plus lieu d'etre."""
    import multiprocessing, os
    manifest_path = out / ".manifest.json"
    try:
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    except Exception:
        manifest = {}
    wanted = {Path(j[3]).name: j[4] for j in jobs}
    todo = [j for j in jobs if manifest.get(Path(j[3]).name) != j[4] or not Path(j[3]).exists()]
    if not keep_others:
        for f in out.glob("*.png"):
            if f.name not in wanted:
                f.unlink()
                manifest.pop(f.name, None)
    if todo:
        with multiprocessing.Pool(max(1, os.cpu_count() or 1)) as pool:
            pool.map(_job, [j[:4] for j in todo], chunksize=8)
    for j in todo:
        manifest[Path(j[3]).name] = j[4]
    if not keep_others:
        manifest = {k: v for k, v in manifest.items() if k in wanted}
    manifest_path.write_text(json.dumps(manifest, sort_keys=True), encoding="utf-8")
    print(f"  {len(todo)} image(s) redessinee(s), {len(jobs) - len(todo)} inchangee(s)")
    return len(jobs)


def _job(job):
    fn, args, kwargs, path = job
    save(fn(*args, **kwargs), path)


def main():
    data = json.loads(DATA.read_text(encoding="utf-8"))
    rec = recipes()
    font = ImageFont.truetype(str(FONT), 24)      # la police du pack, doublee : lisible a l'ecran
    chars = [c for l in data for c in l["characters"] if passives(c) or weapon_abilities(c)]
    if len(sys.argv) >= 3 and sys.argv[1] == "--apercu":
        picks = [c for c in chars if c["id"] in ("corrin", "marth", "kaze", "eirika")]
        sheet = Image.new("RGBA", (W * 2, H * 2), (70, 110, 60, 255))
        for k, c in enumerate(picks[:4]):
            n = len(passives(c))
            sheet.alpha_composite(render(c, (1 << n) - 2 if n > 1 else 1, k % 2 == 1, rec, font), ((k % 2) * W, (k // 2) * H))
        sheet.save(sys.argv[2])
        print(sys.argv[2])
        return
    # --perso <id> [<id>...] : seulement ces personnages, sans toucher aux images des autres.
    only = set(sys.argv[sys.argv.index("--perso") + 1:]) if "--perso" in sys.argv else None
    if only:
        chars = [c for c in chars if c["id"] in only]
    OUT.mkdir(parents=True, exist_ok=True)
    jobs = []
    for c in chars:
        ing = ingredients(c, rec)
        # Les passifs masques (/cf hud), la carte de l'arme seule : <perso>_arme_<texte>.
        for text in (0, 1, 2) if weapon_abilities(c) else ():
            for v in variants(c):
                jobs.append((render, (c, 0, text, rec, font), dict(weapon=True, no_passives=True, variant=v), OUT / f"{c['id']}_arme_{text}{v}.png", job_key(ing, 0, text, "arme", v)))
        ally_bits = sum(1 << i for i, a in enumerate(passives(c)) if a["id"] in ALLY_PASSIVES)
        # Les sous-ensembles des passifs allumes qui peuvent agir sur des allies : "a<bits>" dans le nom.
        n_pass = len(passives(c))
        for mask, allies in [(m, am) for m in range(1 << n_pass) for am in range(1 << n_pass) if am & ~(m & ally_bits) == 0]:
            tag = f"{mask}a{allies}" if allies else str(mask)
            # Le troisieme champ du nom : texte (0 aucun, 1 long, 2 court) + 3 x carte de l'arme (si le personnage en a une).
            # Avec la carte de l'arme, ses variantes (Yato : l, t, en minuscules : une cle de ressource) s'ajoutent au code.
            # Sans carte d'arme et avec le texte, ce sont les variantes de texte (Weiss : la Dust en cours, d0 a d5).
            for code, v in codes(c):
                text, weapon = code % 3, code >= 3
                tv = v if v in text_variants(c) else ""
                v = "" if tv else v
                jobs.append((render, (c, mask, text, rec, font), dict(weapon=weapon, allies=allies, variant=v, tv=tv), OUT / f"{c['id']}_{tag}_{code}{v}{tv}.png", job_key(ing, mask, text, weapon, allies, v, tv)))
                # Les etapes de l'animation, pour le seul passif i qui vient de changer : sa fleche s'il est
                # allume (<perso>_<allumes>_<texte>_<i>_<etape>), sa croix s'il est eteint (..._x<i>_<etape>).
                for i in range(len(passives(c))):
                    lit = mask & (1 << i)
                    if not lit and passives(c)[i]["id"] in SANS_CROIX:
                        continue          # pas de croix qui claque : rien a animer quand il s'eteint
                    for frame in range(1, len(FRAMES if lit else CROSS) + 1):
                        kw = dict(frame=frame, only=i, weapon=weapon, allies=allies, variant=v, tv=tv) if lit else dict(cross=frame, only=i, weapon=weapon, allies=allies, variant=v, tv=tv)
                        jobs.append((render, (c, mask, text, rec, font), kw, OUT / f"{c['id']}_{tag}_{code}{v}{tv}_{'' if lit else 'x'}{i}_{frame}.png", job_key(ing, mask, text, weapon, allies, v, tv, i, frame, bool(lit))))
    count = run_jobs(jobs, OUT, keep_others=bool(only))
    print(f"{count} images de passifs ({len(chars)} personnages) dans resourcepack-prive/")


if __name__ == "__main__":
    main()
