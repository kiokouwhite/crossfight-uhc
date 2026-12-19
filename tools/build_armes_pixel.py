#!/usr/bin/env python3
"""Les armes en 3D, dessinees en pixel art de 16 x 16 (falchion(), createur() et bow32() gardent les essais en 32 x 32) pour la case de l'inventaire (pack complet).

Usage : python3 tools/build_armes_pixel.py [--apercu image.png]

Une arme en 3D (tools/build_falchion.py, tools/build_armes.py) garde son modele dans la main, au sol et sur un cadre ;
dans l'inventaire et la barre d'acces rapide, le jeu montre a sa place une image plate, posee comme celles de
Minecraft (la poignee en bas a gauche, la pointe en haut a droite). Les images sont dessinees ici, a la main :
  textures/item/arme_pixel/<nom>.png        falchion, falchion_sainte, epee_createur, yumi_fujin, yumi_fujin_tire_0 a 2

et, pour chacune, un modele plat (models/item/arme_pixel/<nom>.json). Les objets de Minecraft que ces armes remplacent
(assets/minecraft/items/*.json) sont retouches : la ou ils montrent le modele 3D d'une arme, ils montrent son image
quand l'objet est dans une case (display_context "gui"). A relancer apres build_falchion.py ou build_armes.py, qui
reecrivent ces objets ; le relancer deux fois ne change rien.
"""
import json
import sys
from pathlib import Path
from PIL import Image

import build_recharge
from build_recharge import sans_enveloppe

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resourcepack-prive" / "assets"
OUT = ASSETS / "crossfight" / "textures" / "item" / "arme_pixel"

# Les deux epees sont dessinees en 32 x 32, par une regle : pour chaque point, sa place le long de l'epee (t, de 0 au
# pommeau a 31 a la pointe, sur la diagonale) et son ecart a l'axe (d, en diagonales : negatif du cote eclaire).
N = 32
FALCHION_COLOURS = {
    "edge": (58, 60, 68), "light": (232, 234, 236), "mid": (178, 184, 190), "fuller": (206, 180, 110), "fuller_dark": (160, 134, 72),
    "gold": (214, 190, 122), "gold_light": (240, 222, 164), "gold_dark": (150, 122, 62), "grip": (156, 62, 44), "grip_dark": (112, 40, 30),
    "grip_light": (188, 92, 66),
}
SAINTE_COLOURS = dict(FALCHION_COLOURS, **{
    "edge": (50, 62, 86), "light": (226, 238, 248), "mid": (160, 182, 206), "fuller": (104, 222, 232), "fuller_dark": (52, 160, 184),
    "gold": (226, 212, 170), "gold_light": (248, 240, 212), "gold_dark": (160, 146, 104), "grip": (44, 78, 176), "grip_dark": (24, 46, 116),
    "grip_light": (86, 124, 214),
})
CREATEUR_COLOURS = {"edge": (52, 50, 40), "light": (226, 224, 200), "mid": (176, 172, 144), "dark": (116, 112, 88), "hole": (70, 68, 58),
                    "pommel": (60, 54, 44)}


def falchion(c, n=N):
    """La Falchion : pommeau dore, longue poignee, garde doree aux deux pointes relevees et percee d'une goutte, lame
    large a gorge doree (bleue pour la Sainte-Falchion)."""
    def at(t, d):
        a = abs(d)
        if t < 2.5:                                            # le pommeau
            return ("gold_dark" if d == 0 and t >= 1 else "gold_light" if d < 0 else "gold") if a <= 2 and t >= 0.5 else None
        if t < 3.5:                                            # la bague sous le pommeau
            return ("gold_light" if d < 0 else "gold") if a <= 1 else None
        if t < 10:                                             # la poignee
            return ("grip_light" if d < 0 else "grip" if d == 0 else "grip_dark") if a <= 1 else None
        guard = {10.5: 1, 11: 2, 11.5: 3, 12: 7, 12.5: 8, 13: 3, 13.5: 3, 14: 3, 14.5: 2, 15: 2, 15.5: 1}.get(t, -1)
        tip = (t == 13 and 6 <= a <= 8) or (t == 13.5 and 7 <= a <= 8)        # les pointes de la garde, relevees
        hole = (13 <= t <= 14 and a == 0) or (t == 13.5 and a <= 1)          # la goutte percee dans la garde
        if hole:
            return None
        if a <= guard or tip:
            return "gold_dark" if tip or a >= 7 else "gold_light" if d < 0 else "gold"
        if t >= 13.5:                                          # la lame
            w = min(3 if t < 18 else 2, int((31.5 - t) * 1.2))
            if a <= w:
                if d in (0, 1) and t < 28:
                    return "fuller"
                return "light" if d < 0 else "mid"
        return None
    return rule(at, c, n)


def createur(n=N):
    """L'Epee du Createur : pommeau sombre en pointe, poignee baguee, garde ronde et creuse entre deux croissants, lame
    etroite dentelee d'un cote."""
    def at(t, d):
        a = abs(d)
        if t < 1.5:
            return "pommel" if a <= (0 if t < 0.5 else 1) else None
        if t < 8:                                              # la poignee et ses bagues
            ring = t in (2, 2.5, 5, 5.5)
            return ("dark" if ring else "light" if d < 0 else "mid") if a <= (2 if ring else 1) else None
        if t < 12.5:                                           # la garde : un anneau creux, deux bras en T
            r = (t - 10) ** 2 + (d / 2.0) ** 2
            if r <= 0.6:
                return "hole"
            if r <= 2.6:
                return "light" if d < 0 else "mid"
            if t in (9.5, 10) and a <= 5:
                return "mid"
            if a in (6, 7) and 8.5 <= t <= 11.5:
                return "light" if a == 6 else "mid"
            if a == 8 and t in (8.5, 9, 11, 11.5):
                return "dark"
            return None
        w = min(2, int((31.5 - t) * 1.5))                      # la lame
        if a <= w:
            return "dark" if d == 0 and t < 27 else "light" if d < 0 else "mid"
        if d == w + 1 and 14 <= t <= 28 and int(t * 2) % 5 < 2:    # les dents
            return "mid"
        if d == w + 2 and 14 <= t <= 28 and int(t * 2) % 5 == 0:
            return "dark"
        return None
    return rule(at, CREATEUR_COLOURS, n)


def rule(at, colours, N=N):
    k = 32 // N                                               # en 16 x 16, un point sur deux de la regle
    im = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    px = {}
    for y in range(N):
        for x in range(N):
            key = at((x - y + N - 1) / 2 * k, (x + y - (N - 1)) * k)
            if key:
                px[(x, y)] = colours[key]
    for (x, y) in list(px):                                    # le cerne
        for dx, dy in ((-1, 0), (0, -1), (1, 0), (0, 1)):
            q = (x + dx, y + dy)
            if q not in px and 0 <= q[0] < N and 0 <= q[1] < N:
                im.putpixel(q, colours["edge"] + (255,))
    for q, colour in px.items():
        im.putpixel(q, colour + (255,))
    return im


BOW_WOOD, BOW_SHADE, BOW_EDGE = (176, 182, 196), (120, 126, 142), (58, 62, 76)
GOLD, GOLD_DARK, NAVY, STRING, STRING_LIGHT = (212, 176, 104), (120, 92, 44), (40, 52, 110), (60, 204, 220), (190, 246, 250)


def cells(px, edge):
    """Une image de 16 x 16 a partir de ses points, cernee de sombre."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for (x, y) in list(px):
        for dx, dy in ((-1, 0), (0, -1), (1, 0), (0, 1)):
            q = (x + dx, y + dy)
            if q not in px and 0 <= q[0] < 16 and 0 <= q[1] < 16:
                im.putpixel(q, edge + (255,))
    for q, colour in px.items():
        if 0 <= q[0] < 16 and 0 <= q[1] < 16:
            im.putpixel(q, colour + (255,))
    return im


def mirror(q):
    """Le point symetrique par rapport a l'axe de l'epee (la diagonale du pommeau a la pointe)."""
    return (15 - q[1], 15 - q[0])


def falchion16(c):
    """La Falchion en 16 x 16 : pommeau dore, longue poignee, garde aux deux pointes relevees et percee, lame a gorge doree."""
    px = {(0, 15): c["gold"], (0, 14): c["gold_light"], (1, 15): c["gold_dark"], (1, 14): c["gold"]}
    for x in range(2, 5):                                      # la poignee
        px[(x, 15 - x)] = c["grip"] if x % 2 else c["grip_dark"]
    px[(5, 10)] = c["gold"]
    px[(6, 9)] = c["gold_dark"]                                # la goutte percee
    for q in ((5, 9), (4, 9), (4, 8), (3, 8), (3, 7), (3, 6)):                 # la garde et ses pointes, relevees vers la lame
        px[q] = c["gold_light"]
        px[mirror(q)] = c["gold"]
    for x in range(7, 15):                                     # la lame et sa gorge
        px[(x, 15 - x)] = c["fuller"] if x < 13 else c["light"]
        if x < 14:
            px[(x, 14 - x)] = c["light"]
            px[mirror((x, 14 - x))] = c["mid"]
    return cells(px, c["edge"])


def createur16():
    """L'Epee du Createur en 16 x 16 : pommeau sombre, poignee baguee, garde ronde et creuse a deux bras, lame dentelee."""
    c = CREATEUR_COLOURS
    px = {(0, 15): c["pommel"], (1, 14): c["mid"], (2, 13): c["dark"], (3, 12): c["mid"], (4, 11): c["hole"]}
    for q in ((3, 11), (3, 10), (4, 10)):                      # l'anneau
        px[q] = c["light"]
        px[mirror(q)] = c["mid"]
    for q in ((2, 9), (1, 9), (2, 8)):                         # les bras et leurs bouts
        px[q] = c["light"]
        px[mirror(q)] = c["mid"]
    for x in range(5, 15):                                     # la lame, dentelee d'un cote
        px[(x, 15 - x)] = c["light"]
        if x < 13:
            px[(x + 1, 15 - x)] = c["mid"]
        if x in (7, 9, 11):
            px[(x + 1, 16 - x)] = c["dark"]
    return cells(px, c["edge"])


def line(im, a, b, colour):
    (x0, y0), (x1, y1) = a, b
    n = max(abs(x1 - x0), abs(y1 - y0), 1)
    for i in range(n + 1):
        x, y = round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)
        if 0 <= x < 16 and 0 <= y < 16:
            im.putpixel((x, y), colour + (255,))


# L'arc, comme celui de Minecraft : les deux pointes en haut a droite et en bas a gauche, le bois bombe vers le haut a gauche.
LIMB = [(13, 1), (12, 1), (11, 1), (10, 2), (9, 2), (8, 2), (7, 3), (6, 3), (5, 4), (4, 5), (3, 6), (3, 7), (2, 8), (2, 9), (2, 10), (1, 11), (1, 12), (1, 13)]


def bow(pull):
    """pull : de combien de pixels la corde est tiree (0 : au repos), vers le bas a droite ; la fleche de lumiere suit."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    top, bottom = (14, 2), (2, 14)
    if pull:
        nock = (8 + pull, 8 + pull)
        line(im, top, nock, STRING)
        line(im, bottom, nock, STRING)
        line(im, (5, 5), nock, STRING_LIGHT)                  # la fleche de lumiere, encochee
    else:
        line(im, top, bottom, STRING)
    for x, y in LIMB:                                          # le cerne, puis le bois
        for dx, dy in ((-1, 0), (0, -1), (1, 0), (0, 1)):
            if 0 <= x + dx < 16 and 0 <= y + dy < 16 and im.getpixel((x + dx, y + dy))[3] == 0:
                im.putpixel((x + dx, y + dy), BOW_EDGE + (255,))
    c = BOW32
    for i, (x, y) in enumerate(LIMB):
        end = min(i, len(LIMB) - 1 - i)
        colour = (c["gold"] if end < 2 else c["grip"] if i in (11, 12) else c["gold_light"] if i in (9, 10)
                  else c["steel"] if i % 2 else c["steel_dark"])
        im.putpixel((x, y), colour + (255,))
    im.putpixel((14, 1), c["gold"] + (255,))                   # la tete d'oiseau, en haut
    im.putpixel((14, 0), c["gold_dark"] + (255,))
    im.putpixel((1, 14), c["gold"] + (255,))                   # la volute, en bas
    im.putpixel((2, 14), c["gold_dark"] + (255,))
    for q in ((3, 4), (2, 4), (2, 3)):                         # l'aile, au-dessus de la poignee
        im.putpixel(q, c["gold"] + (255,))
    if pull:
        im.putpixel((5, 5), STRING_LIGHT + (255,))
    return im


BOW32 = {"edge": (44, 52, 66), "steel": (214, 224, 232), "steel_dark": (150, 166, 184), "gold": (226, 196, 110), "gold_light": (248, 232, 170),
         "gold_dark": (150, 116, 52), "grip": (60, 104, 200), "grip_dark": (34, 62, 140), "string": (70, 208, 214), "arrow": (200, 250, 250)}


def bow32(pull):
    """Le Yumi Fujin en 32 x 32 : branches d'acier, tete d'oiseau doree en haut, volute doree en bas, une aile doree
    au-dessus de la poignee bleue (placee bas, comme sur un yumi), corde turquoise. pull : la corde tiree, en pixels."""
    c = BOW32
    top, bottom, bend = (27, 5), (5, 27), (8, 8)
    limb = []
    for i in range(121):                                       # la courbe des branches, bombee vers le haut a gauche
        u = i / 120
        x = (1 - u) ** 2 * top[0] + 2 * u * (1 - u) * bend[0] + u * u * bottom[0]
        y = (1 - u) ** 2 * top[1] + 2 * u * (1 - u) * bend[1] + u * u * bottom[1]
        limb.append((u, round(x), round(y)))
    px = {}
    for u, x, y in limb:
        if u < 0.08 or u > 0.93:
            key = ("gold_light", "gold")
        elif 0.60 <= u <= 0.72:
            key = ("grip", "grip_dark")
        elif 0.50 <= u < 0.60:
            key = ("gold_light", "gold")
        else:
            key = ("steel", "steel_dark")
        px.setdefault((x, y), c[key[0]])                       # deux points d'epaisseur : le clair dehors, le sombre dedans
        px.setdefault((x + 1, y + 1), c[key[1]])
    for q in ((28, 4), (29, 4), (29, 3), (30, 3), (28, 3)):    # la tete d'oiseau, bec vers le haut a droite
        px[q] = c["gold"]
    px[(31, 2)] = c["gold_dark"]
    px[(29, 5)] = c["gold_dark"]
    for q in ((4, 28), (4, 29), (5, 30), (6, 30), (7, 29), (6, 28)):   # la volute du bas
        px[q] = c["gold"]
    px[(5, 29)] = c["gold_dark"]
    wx, wy = next((x, y) for u, x, y in limb if u >= 0.54)     # l'aile, au-dessus de la poignee, deployee vers le haut
    for k, q in enumerate(((-1, -1), (-2, -2), (-3, -3), (-1, -2), (-2, -3), (-3, -4), (0, -2), (-1, -3))):
        px[(wx + q[0], wy + q[1])] = c["gold_light"] if k < 3 else c["gold"]
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))

    def stroke(a, b, colour):
        n = max(abs(b[0] - a[0]), abs(b[1] - a[1]), 1)
        for i in range(n + 1):
            q = (round(a[0] + (b[0] - a[0]) * i / n), round(a[1] + (b[1] - a[1]) * i / n))
            if 0 <= q[0] < 32 and 0 <= q[1] < 32:
                im.putpixel(q, colour + (255,))

    a, b = (28, 6), (6, 28)
    if pull:
        nock = (17 + pull, 17 + pull)
        stroke(a, nock, c["string"])
        stroke(b, nock, c["string"])
        stroke((12, 12), nock, c["arrow"])                     # la fleche de lumiere
        for q in ((11, 11), (10, 10)):
            im.putpixel(q, c["arrow"] + (255,))
    else:
        stroke(a, b, c["string"])
    for (x, y) in list(px):                                    # le cerne du bois
        for dx, dy in ((-1, 0), (0, -1), (1, 0), (0, 1)):
            q = (x + dx, y + dy)
            if q not in px and 0 <= q[0] < 32 and 0 <= q[1] < 32 and im.getpixel(q)[3] == 0:
                im.putpixel(q, c["edge"] + (255,))
    for q, colour in px.items():
        if 0 <= q[0] < 32 and 0 <= q[1] < 32:
            im.putpixel(q, colour + (255,))
    return im


def images():
    out = {"falchion": falchion16(FALCHION_COLOURS), "falchion_sainte": falchion16(SAINTE_COLOURS),
           "epee_createur": createur16(), "yumi_fujin": bow(0)}
    for i, pull in enumerate((1, 3, 5)):
        out[f"yumi_fujin_tire_{i}"] = bow(pull)
    return out


def main():
    ims = images()
    if "--apercu" in sys.argv:
        k = 8
        sheet = Image.new("RGBA", (len(ims) * (20 * k) + 2 * k, 24 * k), (198, 198, 198, 255))
        for i, im in enumerate(ims.values()):
            slot = Image.new("RGBA", (18, 18), (139, 139, 139, 255))
            slot = slot.resize((18 * k, 18 * k), Image.NEAREST)
            slot.alpha_composite(im.resize((16 * k, 16 * k), Image.NEAREST), (k, k))
            sheet.alpha_composite(slot, (2 * k + i * 20 * k, 3 * k))
        sheet.save(sys.argv[sys.argv.index("--apercu") + 1])
        return 0
    OUT.mkdir(parents=True, exist_ok=True)
    for name, im in ims.items():
        im.save(OUT / f"{name}.png")
    models = ASSETS / "crossfight" / "models" / "item" / "arme_pixel"
    models.mkdir(parents=True, exist_ok=True)
    for name in ims:
        (models / f"{name}.json").write_text(json.dumps(
            {"parent": "minecraft:item/generated", "textures": {"layer0": f"crossfight:item/arme_pixel/{name}"}}, indent=1) + "\n", encoding="utf-8")

    def flat(node):
        """Le meme arbre, ou chaque modele 3D d'une arme dessinee cede la place a son image dans une case."""
        if not isinstance(node, dict):
            return node
        if node.get("type") == "minecraft:select" and node.get("property") == "minecraft:display_context":
            return node                                        # deja fait
        if node.get("type") == "minecraft:model":
            name = node.get("model", "").rsplit("/", 1)[-1]
            if node.get("model", "").startswith("crossfight:") and name in ims:
                return {"type": "minecraft:select", "property": "minecraft:display_context",
                        "cases": [{"when": "gui", "model": {"type": "minecraft:model", "model": f"crossfight:item/arme_pixel/{name}"}}],
                        "fallback": node}
            return node
        return {k: ([flat(e) if not isinstance(e, dict) or "model" not in e or "type" in e else dict(e, model=flat(e["model"])) for e in v]
                    if isinstance(v, list) else flat(v)) for k, v in node.items()}

    for path in sorted((ASSETS / "minecraft" / "items").glob("*.json")):
        item = sans_enveloppe(json.loads(path.read_text(encoding="utf-8")))
        model = item.get("model", {})
        if model.get("type") != "minecraft:select" or model.get("property") != "minecraft:custom_model_data":
            continue
        changed = False
        for case in model.get("cases", []):
            if case.get("when") in ims and "_tire_" not in str(case.get("when")):      # pas l'arc bande d'un pantin
                new = flat(case["model"])
                changed |= new != case["model"]
                case["model"] = new
        if changed:
            path.write_text(json.dumps(item, indent=1) + "\n", encoding="utf-8")
            print("retouche :", path.relative_to(ROOT))
    print("armes en pixel art :", ", ".join(ims))
    build_recharge.rearmer()          # les armes grises en recharge, sur les definitions retouchees
    return 0


if __name__ == "__main__":
    sys.exit(main())
