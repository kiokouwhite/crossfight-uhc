#!/usr/bin/env python3
"""Les capacites en recharge : l'icone grisee et le temps restant ecrit dessus (pack complet).

Usage :  python3 tools/build_recharge.py [--jeu <client.jar>]

Part des icones deja dans resourcepack-prive/ (tools/build_icones.py, qui appelle cet outil a la fin) et y ajoute :
  - textures/item/icone_gris/<id>.png et models/item/icone_gris/<id>.json : l'icone en gris froid, assombrie ;
  - textures/item/recharge/<a|b>_<n>.png et models/item/recharge/<a|b>_<n>.json : les nombres 1 a 99, ecrits avec les
    chiffres de la police du jeu (un pixel de police = un pixel d'interface), blanc eclat cerne du contour de la charte.
    "b" : en bas a droite, comme une quantite (le reglage de base) ; "a" : au milieu ;
  - items/icone/<id>.json : la definition d'objet de chaque icone, qui choisit selon custom_model_data.

Le plugin (hud/CooldownIcons) pose deux nombres dans custom_model_data sur l'objet d'une capacite en recharge :
  floats[0] = 1 : l'icone grise ;
  floats[1] = le temps : 1 a 99 en bas a droite, 101 a 199 au milieu (100 + secondes), 0 : pas de nombre.
Sans custom_model_data, l'objet garde son icone en couleurs. "hand_animation_on_swap": false : l'objet tenu ne
s'abaisse pas a chaque seconde quand le nombre change. Le nombre deborde d'un pixel de la case en bas a droite (son
cerne), d'ou "oversized_in_gui" et un modele a part, un pixel plus large que la case de chaque cote.

Les armes liees a une capacite (l'epee de Marth, la hache de Kaze...) font de meme, avec les memes nombres : leur objet
de Minecraft (epees, haches, houes, lances, arcs, arbaletes, trident, masse) recoit une definition qui, dans une case
d'inventaire seulement, montre une copie grise de ce que l'objet montrerait (l'image de la Falchion, l'epee en fer...).
Tenue en main, l'arme ne change pas. Les copies grises viennent des textures du pack prive (armes dessinees) et de
celles du jeu, lues dans le jar du client : --jeu <client.jar>. Sans jar, les copies deja faites sont reprises.
  - textures/item/gris/<espace>/<chemin>.png et models/item/gris/<espace>/<chemin>.json : les copies grises ;
  - assets/minecraft/items/<objet>.json : la definition de l'objet, enveloppee (outil idempotent : l'enveloppe d'un
    passage precedent est retiree avant d'en remettre une ; tools/build_armes*.py la retirent aussi, puis rappellent
    cet outil) ;
  - assets/crossfight/recharge/armes.txt : les objets couverts, un par ligne (lu par build_pack.py et par le plugin,
    pour ne griser que les armes que le pack servi sait montrer grises).

tools/build_pack.py declare "recharge.icones" quand ces fichiers sont dans le pack, et "recharge.arme.<objet>" pour
chaque objet couvert ; rien n'est versionne (icones achetees, textures du jeu).
"""
import io
import json
import shutil
import sys
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resourcepack-prive" / "assets"
NS = ASSETS / "crossfight"

CONTOUR, ECLAT = (0x18, 0x16, 0x28, 255), (0xFA, 0xFA, 0xFF, 255)   # la charte : contour, blanc eclat
GRIS = (156, 158, 182)          # un gris froid ; la lumiere de l'icone le module
CASE = 16                       # une case d'objet, en pixels d'interface
BORD = 1                        # ce que le nombre peut depasser de la case, de chaque cote
FEUILLE = 32                    # la texture d'un nombre (une puissance de deux : sinon l'atlas perd ses niveaux de detail)
MAXI = 99
PUBLIC = ROOT / "resourcepack" / "assets"
# Les objets de Minecraft qui peuvent etre une arme de personnage. Leur definition passe dans le pack : ils perdent
# l'abaissement de la main quand on les prend (sinon l'arme tenue replongerait a chaque seconde de recharge).
METAUX = ("wooden", "stone", "copper", "iron", "golden", "diamond", "netherite")
OBJETS_ARMES = tuple(f"{m}_{f}" for f in ("sword", "axe", "hoe", "spear") for m in METAUX) + ("bow", "crossbow", "trident", "mace")
# Les reglages de item/generated (le parent des icones), pour que le nombre suive l'icone dans la main.
AFFICHAGE = {
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
    "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
}


def ecrire(path: Path, data):
    path.write_text(json.dumps(data, separators=(",", ":")), encoding="utf-8")


def grise(im: Image.Image) -> Image.Image:
    """L'icone en gris froid : sa lumiere garde le dessin lisible, sa transparence ne change pas."""
    im = im.convert("RGBA")
    out = Image.new("RGBA", im.size)
    src, dst = im.load(), out.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = src[x, y]
            k = 0.24 + 0.70 * (r * 0.299 + g * 0.587 + b * 0.114) / 255
            dst[x, y] = (round(GRIS[0] * k), round(GRIS[1] * k), round(GRIS[2] * k), a)
    return out


def chiffres():
    """Les dix chiffres de la police du jeu : pour chacun, ses lignes de pixels (vrai = encre), rognees a sa largeur."""
    providers = json.loads((ASSETS / "minecraft" / "font" / "default.json").read_text(encoding="utf-8"))["providers"]
    prov = next(p for p in providers if p["type"] == "bitmap" and p["file"].endswith("font/police.png"))
    sheet = Image.open(NS / "textures" / "font" / "police.png").convert("RGBA")
    cols = len(prov["chars"][0])
    cw, ch = sheet.width // cols, sheet.height // len(prov["chars"])
    out = {}
    for c in "0123456789":
        j = next(n for n, line in enumerate(prov["chars"]) if c in line)
        i = list(prov["chars"][j]).index(c)
        cell = [[sheet.getpixel((i * cw + x, j * ch + y))[3] > 0 for x in range(cw)] for y in range(ch)]
        width = max(x for row in cell for x, on in enumerate(row) if on) + 1
        out[c] = [row[:width] for row in cell]
    return out


def masque(text: str, glyphs):
    """Le masque d'un nombre : les chiffres cote a cote, un pixel entre eux, rogne en hauteur."""
    rows = len(glyphs["0"])
    lines = [[] for _ in range(rows)]
    for n, c in enumerate(text):
        for y in range(rows):
            if n: lines[y].append(False)
            lines[y].extend(glyphs[c][y])
    used = [y for y in range(rows) if any(lines[y])]
    return lines[used[0]:used[-1] + 1]


def nombre(text: str, place: str, glyphs) -> Image.Image:
    """La texture d'un nombre : la case commence a (BORD, BORD), le reste est transparent."""
    m = masque(text, glyphs)
    h, w = len(m), len(m[0])
    if place == "a":                                   # au milieu
        gx, gy = (CASE - w) // 2, (CASE - h) // 2
    else:                                              # en bas a droite, comme une quantite
        gx, gy = CASE - w, CASE - h
    im = Image.new("RGBA", (FEUILLE, FEUILLE), (0, 0, 0, 0))
    px = im.load()
    ink = [(BORD + gx + x, BORD + gy + y) for y in range(h) for x in range(w) if m[y][x]]
    for x, y in ink:                                   # le cerne : un pixel d'interface tout autour
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                assert 0 <= x + dx < CASE + 2 * BORD and 0 <= y + dy < CASE + 2 * BORD, (text, place)
                px[x + dx, y + dy] = CONTOUR
    for x, y in ink:
        px[x, y] = ECLAT
    return im


class Sources:
    """Les fichiers du pack prive, du pack public, puis du jeu (le jar du client), dans cet ordre."""

    def __init__(self, jeu):
        self.jar = zipfile.ZipFile(jeu) if jeu else None

    def lire(self, ns: str, rel: str):
        for base in (ASSETS, PUBLIC):
            f = base / ns / rel
            if f.is_file():
                return f.read_bytes()
        if self.jar is not None:
            try:
                return self.jar.read(f"assets/{ns}/{rel}")
            except KeyError:
                return None
        return None


def ident(ref: str):
    ns, _, path = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
    return ns, path


def enveloppee(model) -> bool:
    """Vrai si ce modele d'objet est l'enveloppe de cet outil (la case grise devant le modele d'origine)."""
    if not isinstance(model, dict) or model.get("type") != "minecraft:select" or model.get("property") != "minecraft:display_context":
        return False
    cases = model.get("cases", [])
    if len(cases) != 1 or cases[0].get("when") != "gui":
        return False
    inner = cases[0].get("model", {})
    return (inner.get("type") == "minecraft:range_dispatch" and inner.get("property") == "minecraft:custom_model_data"
            and inner.get("fallback") == model.get("fallback"))


def sans_enveloppe(item: dict) -> dict:
    """La definition d'objet telle qu'avant cet outil."""
    if not enveloppee(item.get("model")):
        return item
    out = {k: v for k, v in item.items() if k not in ("model", "hand_animation_on_swap", "oversized_in_gui")}
    out["model"] = item["model"]["fallback"]
    return out


class Gris:
    """Les copies grises des modeles et de leurs textures (pack prive)."""

    def __init__(self, sources: Sources):
        self.src = sources
        self.tex = NS / "textures" / "item" / "gris"
        self.mod = NS / "models" / "item" / "gris"
        self.faits = {}

    def texture(self, ref: str):
        ns, path = ident(ref)
        out = self.tex / ns / f"{path}.png"
        data = self.src.lire(ns, f"textures/{path}.png")
        if data is not None:
            out.parent.mkdir(parents=True, exist_ok=True)
            grise(Image.open(io.BytesIO(data))).save(out)
            meta = self.src.lire(ns, f"textures/{path}.png.mcmeta")
            if meta is not None:
                (out.parent / f"{out.name}.mcmeta").write_bytes(meta)
        elif not out.is_file():
            return None
        return f"crossfight:item/gris/{ns}/{path}"

    def textures(self, ref: str):
        """Les textures d'un modele, parents compris (l'enfant l'emporte) ; None si le modele est introuvable."""
        found, seen = {}, set()
        while ref and not ref.startswith("builtin/") and ref not in seen:
            seen.add(ref)
            ns, path = ident(ref)
            data = self.src.lire(ns, f"models/{path}.json")
            if data is None:
                return None if not seen - {ref} else found
            model = json.loads(data)
            for k, v in model.get("textures", {}).items():
                found.setdefault(k, v)
            ref = model.get("parent")
        return found

    def modele(self, ref: str):
        """L'identifiant de la copie grise de ce modele, ou None s'il ne peut pas etre fait."""
        if ref in self.faits:
            return self.faits[ref]
        ns, path = ident(ref)
        out = self.mod / ns / f"{path}.json"
        textures = self.textures(ref)
        new = None
        if textures is not None:
            greys = {}
            for k, v in textures.items():
                if v.startswith("#"):
                    continue
                g = self.texture(v)
                if g is None:
                    textures = None
                    break
                greys[k] = g
            if textures is not None and greys:
                out.parent.mkdir(parents=True, exist_ok=True)
                ecrire(out, {"parent": f"{ns}:{path}", "textures": greys})
                new = f"crossfight:item/gris/{ns}/{path}"
        if new is None and out.is_file():
            new = f"crossfight:item/gris/{ns}/{path}"
        self.faits[ref] = new
        return new

    def arbre(self, node):
        """Ce que l'objet montre dans une case, en gris : les autres affichages sont elagues, chaque modele remplace par
        sa copie grise. None si une copie manque."""
        if not isinstance(node, dict):
            return node
        t = node.get("type", "").removeprefix("minecraft:")
        if t == "select" and node.get("property", "").removeprefix("minecraft:") == "display_context":
            for case in node.get("cases", []):
                when = case.get("when")
                if "gui" in (when if isinstance(when, list) else [when]):
                    return self.arbre(case["model"])
            return self.arbre(node["fallback"]) if "fallback" in node else {"type": "minecraft:empty"}
        if t == "model":
            g = self.modele(node["model"])
            return None if g is None else dict(node, model=g)
        out = dict(node)
        for key in ("on_true", "on_false", "fallback"):
            if key in node:
                out[key] = self.arbre(node[key])
                if out[key] is None:
                    return None
        for key in ("cases", "entries"):
            if key in node:
                out[key] = []
                for e in node[key]:
                    m = self.arbre(e["model"])
                    if m is None:
                        return None
                    out[key].append(dict(e, model=m))
        if "models" in node:
            out["models"] = [self.arbre(m) for m in node["models"]]
            if any(m is None for m in out["models"]):
                return None
        return out


def nombres_dispatch(numbers):
    return {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 1,
            "entries": numbers, "fallback": {"type": "minecraft:empty"}}


def entrees_nombres():
    """Les nombres, tels que les definitions d'objets les choisissent (les modeles sont faits par build())."""
    return [{"threshold": offset + n, "model": {"type": "minecraft:model", "model": f"crossfight:item/recharge/{place}_{n}"}}
            for place, offset in (("b", 0), ("a", 100)) for n in range(1, MAXI + 1)]


def rearmer():
    """Remet l'enveloppe grise sur les armes apres qu'un autre outil a reecrit leur definition (copies grises reprises
    ou refaites depuis le pack prive, sans le jar du jeu)."""
    if (NS / "models" / "item" / "recharge" / "base.json").is_file():
        armes(entrees_nombres())


def armes(numbers, jeu=None):
    """Les armes : la definition de chaque objet de OBJETS_ARMES, enveloppee pour montrer sa copie grise et le temps."""
    sources = Sources(jeu)
    gris = Gris(sources)
    if jeu and gris.tex.is_dir(): shutil.rmtree(gris.tex)
    if jeu and gris.mod.is_dir(): shutil.rmtree(gris.mod)
    items = ASSETS / "minecraft" / "items"
    covered, missing = [], []
    for objet in OBJETS_ARMES:
        path = items / f"{objet}.json"
        if path.is_file():
            item = sans_enveloppe(json.loads(path.read_text(encoding="utf-8")))
        elif sources.jar is not None:
            try:
                item = json.loads(sources.jar.read(f"assets/minecraft/items/{objet}.json"))
            except KeyError:
                missing.append(objet)
                continue
        else:
            missing.append(objet)
            continue
        grey = gris.arbre(item["model"])
        if grey is None:
            missing.append(objet)
            if path.is_file():
                path.write_text(json.dumps(item, indent=1) + "\n", encoding="utf-8")
            continue
        original = item["model"]
        wrapped = {k: v for k, v in item.items() if k != "model"}
        wrapped["hand_animation_on_swap"] = False
        wrapped["oversized_in_gui"] = True
        wrapped["model"] = {
            "type": "minecraft:select", "property": "minecraft:display_context",
            "cases": [{"when": "gui", "model": {
                "type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                "entries": [{"threshold": 1, "model": {"type": "minecraft:composite", "models": [grey, nombres_dispatch(numbers)]}}],
                "fallback": original}}],
            "fallback": original,
        }
        items.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(wrapped, indent=1) + "\n", encoding="utf-8")
        covered.append(objet)
    liste = NS / "recharge" / "armes.txt"
    liste.parent.mkdir(parents=True, exist_ok=True)
    liste.write_text("".join(f"{o}\n" for o in covered), encoding="utf-8")
    print(f"{len(covered)} armes grises en recharge" + (f" ; sans copie grise (--jeu <client.jar>) : {', '.join(missing)}" if missing else ""))


def definition(ident: str, numbers):
    """La definition d'objet d'une icone : en couleurs, ou grise avec son nombre, selon custom_model_data."""
    return {
        "hand_animation_on_swap": False,
        "oversized_in_gui": True,
        "model": {
            "type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
            "entries": [{"threshold": 1, "model": {"type": "minecraft:composite", "models": [
                {"type": "minecraft:model", "model": f"crossfight:item/icone_gris/{ident}"},
                nombres_dispatch(numbers),
            ]}}],
            "fallback": {"type": "minecraft:model", "model": f"crossfight:item/icone/{ident}"},
        },
    }


def build(jeu=None):
    if not (ASSETS / "minecraft" / "font" / "default.json").is_file():
        print("Pas de pack prive (resourcepack-prive/) : rien a faire.")
        return
    icons = sorted((NS / "textures" / "item" / "icone").glob("*.png"))
    tex_gris, mod_gris = NS / "textures" / "item" / "icone_gris", NS / "models" / "item" / "icone_gris"
    tex_nb, mod_nb = NS / "textures" / "item" / "recharge", NS / "models" / "item" / "recharge"
    for f in (tex_gris, mod_gris, tex_nb, mod_nb):
        if f.is_dir(): shutil.rmtree(f)
        f.mkdir(parents=True)

    # Les nombres : un modele plat, un pixel plus large que la case de chaque cote, juste devant et derriere l'icone
    # (epaisse d'un pixel, de 7.5 a 8.5), lisible des deux cotes.
    side = (CASE + 2 * BORD) * 16 / FEUILLE
    ecrire(mod_nb / "base.json", {
        "gui_light": "front",
        "textures": {"particle": "#nombre"},
        "display": AFFICHAGE,
        "elements": [{
            "from": [-BORD, -BORD, 7.45], "to": [CASE + BORD, CASE + BORD, 8.55],
            "faces": {"south": {"uv": [0, 0, side, side], "texture": "#nombre"},
                      "north": {"uv": [0, 0, side, side], "texture": "#nombre"}},
        }],
    })
    glyphs = chiffres()
    for place in ("b", "a"):
        for n in range(1, MAXI + 1):
            name = f"{place}_{n}"
            nombre(str(n), place, glyphs).save(tex_nb / f"{name}.png")
            ecrire(mod_nb / f"{name}.json", {"parent": "crossfight:item/recharge/base", "textures": {"nombre": f"crossfight:item/recharge/{name}"}})
    numbers = entrees_nombres()

    items = NS / "items" / "icone"
    if not icons:
        print("Pas d'icones dans resourcepack-prive/ (tools/build_icones.py) : les armes seules.")
    for png in icons:
        ident = png.stem
        grise(Image.open(png)).save(tex_gris / png.name)
        ecrire(mod_gris / f"{ident}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"crossfight:item/icone_gris/{ident}"}})
        ecrire(items / f"{ident}.json", definition(ident, numbers))
    print(f"{len(icons)} icones grises et {len(numbers)} nombres de recharge dans resourcepack-prive/")
    armes(numbers, jeu)


if __name__ == "__main__":
    args = sys.argv[1:]
    build(args[args.index("--jeu") + 1] if "--jeu" in args else None)
