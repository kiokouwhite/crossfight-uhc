#!/usr/bin/env python3
"""La Falchion de Marth en 3D, en pavés (style Blockbench), pour le pack privé.

Usage :  python3 tools/build_falchion.py [--apercu image.png] [--blockbench falchion.bbmodel] [--defaut]

--blockbench : écrit aussi un projet Blockbench (format Java Block/Item, textures incluses) pour retoucher
               le modèle du script à la main. L'épée y est DROITE (pommeau en bas, pointe en haut) : plus
               facile à modifier. Le projet retouché (le .bbmodel lui-même, pas besoin d'exporter) se dépose
               dans resourcepack-prive/modeles/falchion.bbmodel : il remplace alors le modèle de ce script, tel
               quel (ses pavés, ses rotations, ses textures peintes ; la Sainte-Falchion en est recolorée).
--defaut     : revient au modèle du script même si le pack contient un modèle retouché dont le projet
               Blockbench n'est plus là (sans cette option, un modèle retouché n'est jamais écrasé).

Le modèle reste droit dans le pack : c'est à l'affichage qu'il penche d'un huitième de tour (réglages
d'affichage en main, au sol, dans l'inventaire, et util/Puppet.java pour les animations), comme l'image
d'une épée de Minecraft. Ainsi toute rotation acceptée par Blockbench (entre -45 et 45 degrés, sur un axe)
reste valable.

Modélisée à la main d'après des captures d'écran (lame argentée et sa gouttière dorée, garde dorée en
couronne avec un oeil au centre, poignée rouge, pommeau doré) ; c'est un dessin de Nintendo : elle va dans
resourcepack-prive/, jamais sur GitHub. Deux versions : la Falchion et la Sainte-Falchion (plus claire,
gouttière lumineuse).

Une fois penchée, elle est posée comme l'image d'une épée de Minecraft (poignée en bas à gauche, pointe en
haut à droite, à plat, épaisseur centrée sur z = 8) : tenue en main, au sol, dans l'inventaire et par le
modèle articulé des animations, elle se place exactement comme l'épée qu'elle remplace.

Le plugin marque l'arme de Marth (custom_model_data "falchion" ou "falchion_sainte") ; le pack privé
redéfinit l'épée en fer et l'épée en diamant pour montrer ce modèle à cette arme-là seulement. Sans le pack
privé, on voit l'épée normale.
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

import build_recharge
from build_recharge import sans_enveloppe

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "resourcepack-prive" / "assets"

# Les teintes de chaque version : nom -> (couleur, ombre).
PALETTES = {
    "falchion": {
        "silver": ((205, 201, 223), (167, 163, 189)),
        "gold": ((226, 181, 58), (181, 136, 31)),
        "gold_dark": ((190, 142, 34), (150, 108, 22)),
        "red": ((176, 38, 29), (127, 25, 19)),
        "hole": ((42, 40, 51), (30, 28, 38)),
        "gem": ((210, 59, 90), (150, 30, 60)),
        "fuller": ((231, 186, 62), (190, 146, 40)),
    },
    "falchion_sainte": {
        "silver": ((232, 244, 255), (185, 212, 236)),
        "gold": ((243, 223, 138), (201, 169, 74)),
        "gold_dark": ((214, 188, 98), (170, 142, 60)),
        "red": ((40, 92, 190), (26, 62, 140)),
        "hole": ((120, 210, 255), (80, 170, 230)),
        "gem": ((140, 235, 255), (90, 200, 240)),
        "fuller": ((140, 235, 255), (100, 210, 250)),
    },
}
SWATCH = {"silver": (0, 0), "gold": (4, 0), "gold_dark": (8, 0), "red": (12, 0),
          "hole": (0, 4), "gem": (4, 4), "fuller": (8, 4)}

# Les pièces, le long de la diagonale de l'image (s : depuis le bout du pommeau, p : de côté), en pixels :
# nom, s du centre, p du centre, longueur (le long de la lame), largeur, épaisseur, teinte.
PARTS = [
    ("pommeau_bout", 0.45, 0.0, 0.3, 1.0, 1.0, "gold_dark"),
    ("pommeau", 1.05, 0.0, 0.9, 1.4, 1.4, "gold"),
    ("poignee", 3.0, 0.0, 3.0, 0.9, 0.9, "red"),
    ("bague", 4.6, 0.0, 0.3, 1.15, 1.15, "gold"),
    # La garde en couronne : le coeur, deux ailes, leurs pointes relevées vers la lame, deux ergots, l'oeil.
    ("garde", 5.4, 0.0, 1.2, 2.6, 1.8, "gold"),
    ("aile_g", 5.5, 1.95, 0.9, 1.3, 1.5, "gold"),
    ("aile_d", 5.5, -1.95, 0.9, 1.3, 1.5, "gold"),
    ("pointe_g", 6.05, 2.85, 1.7, 0.6, 1.2, "gold_dark"),
    ("pointe_d", 6.05, -2.85, 1.7, 0.6, 1.2, "gold_dark"),
    ("ergot_g", 4.75, 1.35, 0.5, 0.5, 1.2, "gold_dark"),
    ("ergot_d", 4.75, -1.35, 0.5, 0.5, 1.2, "gold_dark"),
    ("oeil", 6.75, 0.0, 1.5, 1.7, 1.4, "gold"),
    ("oeil_creux", 6.8, 0.0, 0.8, 0.7, 1.5, "hole"),
    ("joyau", 5.4, 0.0, 0.5, 0.5, 2.0, "gem"),
    # La lame : le talon plus large, la lame, la gouttière dorée sur les deux faces, la pointe en gradins.
    ("talon", 7.95, 0.0, 0.9, 2.2, 1.3, "silver"),
    ("lame", 14.3, 0.0, 11.8, 1.9, 1.0, "silver"),
    ("gouttiere", 13.6, 0.0, 10.0, 0.6, 1.12, "fuller"),
    ("pointe_1", 20.75, 0.0, 1.1, 1.4, 0.9, "silver"),
    ("pointe_2", 21.6, 0.0, 0.6, 0.9, 0.8, "silver"),
    ("pointe_3", 22.1, 0.0, 0.4, 0.4, 0.7, "silver"),
]
ORIGIN = 0.55  # le bout du pommeau, en bas à gauche de l'image (x = y)

# Comme une épée de Minecraft (item/handheld et item/generated).
DISPLAY = {
    "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
    "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
}


def r2(v):
    return round(v, 3)


def elements():
    out = []
    k = math.sqrt(0.5)
    for name, s, p, length, width, thick, tint in PARTS:
        cx = ORIGIN + s * k - p * k
        cy = ORIGIN + s * k + p * k
        u, v = SWATCH[tint]
        face = lambda shade: {"uv": [u + (2 if shade else 0.5), v + 0.5, u + (3.5 if shade else 2), v + 3.5], "texture": "#0"}
        out.append({
            "name": name,
            "from": [r2(cx - length / 2), r2(cy - width / 2), r2(8 - thick / 2)],
            "to": [r2(cx + length / 2), r2(cy + width / 2), r2(8 + thick / 2)],
            # Chaque pavé est couché le long de la diagonale : un quart de tour et demi autour de l'axe z.
            "rotation": {"angle": 45, "axis": "z", "origin": [r2(cx), r2(cy), 8]},
            "faces": {"north": face(False), "south": face(False), "east": face(True), "west": face(True),
                      "up": face(False), "down": face(True)},
        })
    return out


def texture(palette):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for key, (x, y) in SWATCH.items():
        base, shade = palette[key]
        d.rectangle((x, y, x + 1, y + 3), fill=base + (255,))
        d.rectangle((x + 2, y, x + 3, y + 3), fill=shade + (255,))
        d.point((x, y), fill=tuple(min(255, c + 30) for c in base) + (255,))
    return img


RETOUCHED = "Crossfight UHC - Falchion (retouchee dans Blockbench)"


def write():
    made = []
    tex_dir = OUT / "crossfight" / "textures" / "item" / "falchion"
    mod_dir = OUT / "crossfight" / "models" / "item"
    custom = ROOT / "resourcepack-prive" / "modeles" / "falchion.bbmodel"
    existing = mod_dir / "falchion.json"
    # Un modèle retouché dont le projet Blockbench n'est plus sur cette machine (pack privé recréé depuis le
    # zip) : on le garde tel quel plutôt que de l'écraser par celui du script. --defaut force le retour.
    if not custom.exists() and existing.exists() and "--defaut" not in sys.argv:
        try:
            if json.loads(existing.read_text(encoding="utf-8")).get("credit") == RETOUCHED:
                print("modele retouche garde tel quel : son projet Blockbench n'est pas dans resourcepack-prive/modeles/ "
                      "(--defaut pour revenir au modele du script)")
                return made
        except ValueError:
            pass
    tex_dir.mkdir(parents=True, exist_ok=True)
    mod_dir.mkdir(parents=True, exist_ok=True)
    for old in list(tex_dir.glob("*.png")) + list(tex_dir.glob("*.mcmeta")):
        old.unlink()
    if custom.exists():
        els, images = from_bbmodel(custom)
        print("modele retouche :", custom.relative_to(ROOT))
    else:
        els = straight_elements()
        for el in els:
            el["from"][1] = r2(el["from"][1] - STRAIGHT_SHIFT)
            el["to"][1] = r2(el["to"][1] - STRAIGHT_SHIFT)
        images = [texture(PALETTES["falchion"])]
    # Quelles pieces utilisent chaque texture (pour la recolorer en Sainte-Falchion).
    uses = {}
    for el in els:
        for f in el["faces"].values():
            uses.setdefault(int(f["texture"][1:]), set()).add(el["name"])
    if not custom.exists():
        uses = {0: set()}
    names, holy_names = {}, {}
    for i, img in enumerate(images):
        img.save(tex_dir / f"t{i}.png")
        h = texture(PALETTES["falchion_sainte"]) if not custom.exists() else holy(img, i, uses.get(i, set()))
        h.save(tex_dir / f"sainte_t{i}.png")
        names[str(i)] = f"crossfight:item/falchion/t{i}"
        holy_names[str(i)] = f"crossfight:item/falchion/sainte_t{i}"
        made += [tex_dir / f"t{i}.png", tex_dir / f"sainte_t{i}.png"]
    blade = next((i for i, u in uses.items() if "lame" in u), 0)
    names["particle"] = names[str(blade)]
    holy_names["particle"] = holy_names[str(blade)]
    model = {"credit": RETOUCHED if custom.exists() else "Crossfight UHC - Falchion low-poly", "gui_light": "front",
             "textures": names, "elements": els, "display": tilted(DISPLAY)}
    (mod_dir / "falchion.json").write_text(json.dumps(model, indent=1) + "\n", encoding="utf-8")
    holy_model = {"parent": "crossfight:item/falchion", "textures": holy_names}
    glow = lueur(els, uses, tex_dir)
    if glow:
        holy_model["elements"], extra, files = glow
        holy_model["textures"] = dict(holy_names, **extra)
        made += files
    (mod_dir / "falchion_sainte.json").write_text(json.dumps(holy_model, indent=1) + "\n", encoding="utf-8")
    made += [mod_dir / "falchion.json", mod_dir / "falchion_sainte.json"]
    for stale in ("falchion.png", "falchion_sainte.png"):
        f = OUT / "crossfight" / "textures" / "item" / stale
        if f.exists():
            f.unlink()
    # L'épée en fer (Falchion) et en diamant (Sainte-Falchion) : le modèle seulement pour l'arme de Marth.
    items = OUT / "minecraft" / "items"
    items.mkdir(parents=True, exist_ok=True)
    for vanilla, mark in (("iron_sword", "falchion"), ("diamond_sword", "falchion_sainte")):
        cases = [{"when": mark, "model": {"type": "minecraft:model", "model": f"crossfight:item/{mark}"}}]
        # Les autres armes sur le même objet (tools/build_armes.py : l'Épée du Créateur, épée en diamant) restent.
        path = items / f"{vanilla}.json"
        if path.exists():
            old = sans_enveloppe(json.loads(path.read_text(encoding="utf-8"))).get("model", {})
            if old.get("type") == "minecraft:select":
                cases = [c for c in old.get("cases", []) if c["when"] != mark] + cases
        definition = {"model": {
            "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
            "cases": cases,
            "fallback": {"type": "minecraft:model", "model": f"minecraft:item/{vanilla}"}}}
        (items / f"{vanilla}.json").write_text(json.dumps(definition, indent=1) + "\n", encoding="utf-8")
        made.append(items / f"{vanilla}.json")
    return made


# ---------------------------------------------------------------- la Sainte-Falchion brille

HALO_MARGE = 0.6      # le halo dépasse de la lame de tant de pixels, de chaque côté
HALO_IMAGES = 24      # images de l'animation du halo (2 ticks chacune : 2,4 s)


def coins_rot(el):
    """Les huit coins d'un pavé du modèle, sa rotation (un axe) appliquée."""
    a, b = el["from"], el["to"]
    pts = [[x, y, z] for x in (a[0], b[0]) for y in (a[1], b[1]) for z in (a[2], b[2])]
    rot = el.get("rotation")
    if not rot:
        return pts
    t = math.radians(rot["angle"])
    o = rot["origin"]
    i, j = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[rot["axis"]]
    out = []
    for p in pts:
        q = list(p)
        u, v = p[i] - o[i], p[j] - o[j]
        q[i] = o[i] + u * math.cos(t) - v * math.sin(t)
        q[j] = o[j] + u * math.sin(t) + v * math.cos(t)
        out.append(q)
    return out


def lueur(els, uses, tex_dir):
    """La Sainte-Falchion brille, en main comme dans l'inventaire : sa gouttière éclaire d'elle-même (même de nuit)
    et respire (sa texture passe doucement à plus clair et revient) ; un halo bleu translucide entoure la lame, un
    reflet le remonte de la garde à la pointe. Les pavés de la Falchion, plus le halo ; rien sans lame."""
    lames = [e for e in els if e["name"].startswith("lame")]
    if not lames:
        return None
    lame = max(lames, key=lambda e: e["to"][1] - e["from"][1])
    haut = max(p[1] for e in els if e["name"].startswith(("lame", "pointe")) for p in coins_rot(e))
    gout = next((i for i, u in uses.items() if "gouttiere" in u), None)
    out = json.loads(json.dumps(els))
    # La gouttière éclaire pleinement, la lame à moitié : elle reste claire la nuit.
    lame_tex = next((i for i, u in uses.items() if "lame" in u), None)
    for e in out:
        textures = {f["texture"] for f in e["faces"].values()}
        if gout is not None and f"#{gout}" in textures:
            e["light_emission"] = 15
        elif lame_tex is not None and f"#{lame_tex}" in textures:
            e["light_emission"] = 8
    m = HALO_MARGE
    a, b = lame["from"], lame["to"]
    out.append({"name": "halo", "from": [r2(a[0] - m), r2(a[1]), r2(a[2] - m)], "to": [r2(b[0] + m), r2(haut + 0.2), r2(b[2] + m)],
                "shade": False, "light_emission": 15,
                "faces": {k: {"uv": [0, 0, 16, 16], "texture": "#halo"} for k in ("north", "south", "east", "west")}})
    files = []
    # Le halo : bleu, plus dense le long de la lame, fondu vers ses bords et ses bouts ; un reflet blanc le remonte.
    import numpy as np
    n = 64
    largeur = (b[0] - a[0]) + 2 * m
    bord = m / largeur                                    # la part de chaque côté qui dépasse de la lame
    u = (np.arange(n) + 0.5) / n
    v = (np.arange(n) + 0.5) / n                          # 0 en haut (la pointe), 1 en bas (la garde)
    # En travers : un voile sur la lame, plus dense juste au bord de la lame, qui s'éteint vers le bord du halo.
    dehors = np.clip((np.abs(u - 0.5) - (0.5 - bord)) / bord, 0, 1)
    travers = np.where(dehors <= 0, 0.34, 0.78 * (1 - dehors) ** 1.4)
    long_ = np.clip(v / 0.14, 0, 1) * np.clip((1 - v) / 0.05, 0, 1)
    frames = []
    for k in range(HALO_IMAGES):
        pouls = 0.8 + 0.2 * math.sin(k / HALO_IMAGES * 2 * math.pi)
        alpha = np.outer(long_, travers) * pouls
        rgb = np.zeros((n, n, 3))
        # Clair : un voile translucide fonce ce qui est derrière lui s'il est sombre ; très clair, il se lit comme
        # de la lumière, même sur le ciel de nuit.
        rgb[...] = (165, 235, 255)
        # Le reflet : pendant les deux tiers de la boucle, une bande claire monte de la garde vers la pointe.
        t = k / (HALO_IMAGES * 2 / 3)
        if t <= 1:
            centre = 1.05 - 1.15 * t
            bande = np.clip(1 - np.abs(v - centre) / 0.1, 0, 1) ** 1.5
            bande = np.outer(bande, np.ones(n)) * np.outer(np.ones(n), np.clip(travers / 0.4, 0, 1))
            alpha = alpha + 0.6 * bande * long_[:, None]
            rgb = rgb + (np.array([255, 255, 255]) - rgb) * (bande[..., None] * 0.8)
        img = np.dstack([rgb, np.clip(alpha, 0, 1) * 255]).astype(np.uint8)
        frames.append(Image.fromarray(img, "RGBA"))
    anim = Image.new("RGBA", (n, n * HALO_IMAGES))
    for k, f in enumerate(frames):
        anim.paste(f, (0, k * n))
    anim.save(tex_dir / "sainte_halo.png")
    (tex_dir / "sainte_halo.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 2}}) + "\n", encoding="utf-8")
    files += [tex_dir / "sainte_halo.png", tex_dir / "sainte_halo.png.mcmeta"]
    # La gouttière respire : deux images, la seconde plus claire, et le jeu passe de l'une à l'autre en douceur.
    if gout is not None:
        path = tex_dir / f"sainte_t{gout}.png"
        base = Image.open(path).convert("RGBA")
        px = np.asarray(base).astype(np.float32)
        clair = px.copy()
        clair[..., :3] = px[..., :3] + (np.array([235, 250, 255]) - px[..., :3]) * 0.45
        both = Image.new("RGBA", (base.width, base.height * 2))
        both.paste(base, (0, 0))
        both.paste(Image.fromarray(clair.astype(np.uint8), "RGBA"), (0, base.height))
        both.save(path)
        (tex_dir / f"sainte_t{gout}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 16, "interpolate": True}}) + "\n", encoding="utf-8")
        files.append(tex_dir / f"sainte_t{gout}.png.mcmeta")
    return out, {"halo": "crossfight:item/falchion/sainte_halo"}, files


# ---------------------------------------------------------------- version droite (Blockbench)

K = math.sqrt(0.5)
# La version droite se déduit de la diagonale par un huitième de tour autour du centre de l'image (8, 8) ;
# décalée vers le haut pour que le bout du pommeau soit à y = 0.
STRAIGHT_SHIFT = -((ORIGIN - 8) / K + 8) - 0.3


def straight_elements():
    """Les mêmes pavés, l'épée droite : la lame le long de y, les pavés alignés sur les axes."""
    out = []
    for name, s, p, length, width, thick, tint in PARTS:
        vx, vy = 8 - p, 8 + (ORIGIN - 8) / K + s + STRAIGHT_SHIFT
        u, v = SWATCH[tint]
        face = lambda shade: {"uv": [u + (2 if shade else 0.5), v + 0.5, u + (3.5 if shade else 2), v + 3.5], "texture": "#0"}
        out.append({
            "name": name,
            "from": [r2(vx - width / 2), r2(vy - length / 2), r2(8 - thick / 2)],
            "to": [r2(vx + width / 2), r2(vy + length / 2), r2(8 + thick / 2)],
            "faces": {"north": face(False), "south": face(False), "east": face(True), "west": face(True),
                      "up": face(False), "down": face(True)},
        })
    return out


def tilted(display):
    """Les réglages d'affichage d'une épée de Minecraft, pour un modèle droit : un huitième de tour de plus
    autour de z, appliqué au modèle avant le reste (Minecraft tourne dans l'ordre x, y, z : il suffit
    d'ajouter à z). En main gauche, le jeu inverse les rotations y et z : on ajoute alors au lieu de retrancher."""
    out = {}
    for ctx, t in display.items():
        t = json.loads(json.dumps(t))
        rx, ry, rz = t.get("rotation", [0, 0, 0])
        t["rotation"] = [rx, ry, rz + 45 if ctx.endswith("lefthand") else rz - 45]
        out[ctx] = t
    out.setdefault("gui", {"rotation": [0, 0, -45], "translation": [0, 0, 0], "scale": [1, 1, 1]})
    # En main, l'épée est HELD fois plus grande qu'une épée de Minecraft. Elle grandit autour de sa poignée :
    # le réglage grossit le modèle autour de son milieu, on le redécale pour que la poignée ne bouge pas.
    for side in ("thirdperson", "firstperson"):
        t = out[f"{side}_righthand"]
        rx, ry, rz = (math.radians(a) for a in t["rotation"])
        x, y, z = 0.0, -GRIP_BELOW, 0.0
        x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
        x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
        y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
        k = t["scale"][0] * (1 - HELD)
        move = [r2(a + k * b) for a, b in zip(t["translation"], (x, y, z))]
        for hand in ("righthand", "lefthand"):
            h = out[f"{side}_{hand}"]
            h["translation"] = move
            h["scale"] = [r2(v * HELD) for v in h["scale"]]
    return out


HELD = 1.5          # taille de l'épée en main, par rapport à une épée de Minecraft
GRIP_BELOW = 7.78   # la poignée, en pixels sous le milieu du modèle droit


def from_bbmodel(path: Path):
    """Les pavés et les textures d'un projet Blockbench (format Java Block/Item), descendus du décalage de la
    version droite pour tourner autour du même centre que le modèle d'origine."""
    import base64
    import io
    d = json.loads(path.read_text(encoding="utf-8"))
    textures, scales = [], []
    for t in d.get("textures", []):
        textures.append(Image.open(io.BytesIO(base64.b64decode(t["source"].split(",", 1)[1]))).convert("RGBA"))
        scales.append((16 / t.get("uv_width", 16), 16 / t.get("uv_height", 16)))
    out = []
    shift = lambda v: [r2(v[0]), r2(v[1] - STRAIGHT_SHIFT), r2(v[2])]
    for el in d.get("elements", []):
        if el.get("type", "cube") != "cube" or not el.get("export", True) or not el.get("visibility", True):
            continue
        e = {"name": el.get("name", "cube"), "from": shift(el["from"]), "to": shift(el["to"]), "faces": {}}
        rot = el.get("rotation", [0, 0, 0])
        axes = [i for i in range(3) if abs(rot[i]) > 1e-6]
        if axes:
            if len(axes) > 1:
                print(f"attention : '{e['name']}' tourne autour de plusieurs axes : seul le premier est garde")
            angle = max(-45.0, min(45.0, float(rot[axes[0]])))
            e["rotation"] = {"angle": angle, "axis": "xyz"[axes[0]], "origin": shift(el.get("origin", [8, 8, 8]))}
            if el.get("rescale"):
                e["rotation"]["rescale"] = True
        if el.get("shade") is False:
            e["shade"] = False
        for name, f in el.get("faces", {}).items():
            ti = f.get("texture")
            if ti is None or ti is False:
                continue
            ku, kv = scales[ti]
            face = {"uv": [r2(f["uv"][0] * ku), r2(f["uv"][1] * kv), r2(f["uv"][2] * ku), r2(f["uv"][3] * kv)], "texture": f"#{ti}"}
            if f.get("rotation"):
                face["rotation"] = f["rotation"]
            if f.get("cullface"):
                face["cullface"] = f["cullface"]
            if isinstance(f.get("tint"), int) and f["tint"] >= 0:
                face["tintindex"] = f["tint"]
            e["faces"][name] = face
        out.append(e)
    return out, textures


def holy(img: Image.Image, index: int, uses: set) -> Image.Image:
    """La Sainte-Falchion d'après la Falchion : le doré pâlit, la gouttière devient bleu lumineux, la lame
    bleuit, la poignée passe au bleu nuit."""
    import colorsys
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            if "gouttiere" in uses:
                h, s, v = 0.52, min(1, s * 0.9 + 0.15), min(1, v * 1.05 + 0.05)
            elif "poignee" in uses:
                h, s, v = 0.61, min(1, s + 0.25), min(1, v * 0.9 + 0.05)
            elif "lame" in uses:
                h, s, v = 0.58, min(1, s * 0.5 + 0.12), min(1, v * 1.02 + 0.03)
            else:
                s, v = s * 0.55, min(1, v * 1.04 + 0.05)
            rr, gg, bb = colorsys.hsv_to_rgb(h, s, v)
            px[x, y] = (round(rr * 255), round(gg * 255), round(bb * 255), a)
    return out


# ---------------------------------------------------------------- Blockbench

GROUPS = {"poignee": ("pommeau_bout", "pommeau", "poignee", "bague"),
          "garde": ("garde", "aile_g", "aile_d", "pointe_g", "pointe_d", "ergot_g", "ergot_d", "oeil", "oeil_creux", "joyau"),
          "lame": ("talon", "lame", "gouttiere", "pointe_1", "pointe_2", "pointe_3")}


def blockbench(out: Path):
    """Un projet Blockbench (format Java Block/Item) : les pavés rangés en poignée / garde / lame, les deux
    textures incluses (0 : Falchion, 1 : Sainte-Falchion), les réglages d'affichage en main."""
    import base64
    import io
    import uuid
    els, ids = [], {}
    for el in straight_elements():
        u = str(uuid.uuid4())
        ids[el["name"]] = u
        center = [r2((a + b) / 2) for a, b in zip(el["from"], el["to"])]
        els.append({
            "name": el["name"], "box_uv": False, "rescale": False, "locked": False, "light_emission": 0,
            "render_order": "default", "allow_mirror_modeling": True,
            "from": el["from"], "to": el["to"], "autouv": 0, "color": 0,
            "rotation": [0, 0, 0], "origin": center,
            "faces": {k: {"uv": f["uv"], "texture": 0} for k, f in el["faces"].items()},
            "type": "cube", "uuid": u,
        })
    outliner = [{"name": g, "origin": [8, 11, 8], "color": 0, "uuid": str(uuid.uuid4()), "export": True,
                 "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
                 "children": [ids[n] for n in names]} for g, names in GROUPS.items()]
    textures = []
    for i, (name, palette) in enumerate(PALETTES.items()):
        buf = io.BytesIO()
        texture(palette).save(buf, "PNG")
        textures.append({
            "path": "", "name": f"{name}.png", "folder": "item", "namespace": "crossfight", "id": str(i),
            "width": 16, "height": 16, "uv_width": 16, "uv_height": 16, "particle": i == 0,
            "render_mode": "default", "render_sides": "auto", "visible": True, "internal": True, "saved": False,
            "uuid": str(uuid.uuid4()), "source": "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode(),
        })
    project = {
        "meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False},
        "name": "falchion", "parent": "", "ambientocclusion": True, "front_gui_light": True,
        "visible_box": [1, 1, 0], "resolution": {"width": 16, "height": 16},
        # Pas de reglages d'affichage : ceux de la version droite ne seraient pas ceux du jeu (le script remet
        # ses propres reglages, ceux d'une epee de Minecraft, en remettant le modele en diagonale).
        "elements": els, "outliner": outliner, "textures": textures,
    }
    out.write_text(json.dumps(project, indent=1) + "\n", encoding="utf-8")


# ---------------------------------------------------------------- apercu

def preview(out: Path):
    """Trois vues (face, trois quarts, profil) de la Falchion et de la Sainte-Falchion, penchées comme en
    main, sans lancer le jeu."""
    import numpy as np
    sys.path.insert(0, str(ROOT / "tools"))
    import pose_preview as pp
    model = json.loads((OUT / "crossfight" / "models" / "item" / "falchion.json").read_text())
    tdir = OUT / "crossfight" / "textures" / "item" / "falchion"
    tilt = pp.rot(0, 0, -45)
    c = np.array([8, 8, 8], dtype=float)
    panels = []
    for prefix in ("t", "sainte_t"):
        texs = {k: np.array(Image.open(tdir / f"{prefix}{k}.png").convert("RGBA")) for k in model["textures"] if k != "particle"}
        quads = []
        for el in model["elements"]:
            a, b = el["from"], el["to"]
            rot = el.get("rotation")
            if rot:
                ang = {"x": (rot["angle"], 0, 0), "y": (0, rot["angle"], 0), "z": (0, 0, rot["angle"])}[rot["axis"]]
                R, o = pp.rot(*ang), np.array(rot["origin"], dtype=float)
            for face, f in el["faces"].items():
                tex = texs[f["texture"][1:]]
                k = tex.shape[1] / 16
                pts = []
                for pt in pp.FACES[face](a, b):
                    q = np.array(pt, dtype=float)
                    if rot:
                        q = o + R @ (q - o)
                    q = c + tilt @ (q - c)
                    pts.append(np.array([-(q[0] - 8), q[1] - 8, q[2] - 8]) / 16 * 2.2 + np.array([0, 1.15, 0]))
                u1, v1, u2, v2 = (x * k for x in f["uv"])
                quads.append((pts, [(u1, v1), (u2, v1), (u1, v2), (u2, v2)], tex))
        for yaw in (0, 35, 90):
            panels.append(Image.fromarray(pp.render(quads, yaw, size=(360, 360), scale=120)))
    w, h = panels[0].size
    sheet = Image.new("RGB", (w * 3, h * 2), (40, 40, 48))
    for i, im in enumerate(panels):
        sheet.paste(im.convert("RGB"), ((i % 3) * w, (i // 3) * h))
    sheet.save(out)


def main() -> int:
    for f in write():
        print(f.relative_to(ROOT))
    build_recharge.rearmer()          # les armes grises en recharge, sur les definitions reecrites
    if "--apercu" in sys.argv:
        out = Path(sys.argv[sys.argv.index("--apercu") + 1])
        preview(out)
        print("apercu :", out)
    if "--blockbench" in sys.argv:
        out = Path(sys.argv[sys.argv.index("--blockbench") + 1])
        blockbench(out)
        print("projet Blockbench :", out)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
