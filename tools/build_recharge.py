#!/usr/bin/env python3
"""Les capacites en recharge : l'icone grisee et le temps restant ecrit dessus (pack complet).

Usage :  python3 tools/build_recharge.py [--jeu <client.jar>] [--eclat <sparkle.png>]

Part des icones deja dans resourcepack-prive/ (tools/build_icones.py, qui appelle cet outil a la fin) et y ajoute :
  - textures/item/icone_gris/<id>.png et models/item/icone_gris/<id>.json : l'icone en gris froid, assombrie ;
  - textures/item/recharge/<a|b>_<n>.png et models/item/recharge/<a|b>_<n>.json : les nombres 1 a 99, ecrits avec les
    chiffres de la police du jeu (un pixel de police = un pixel d'interface), blanc eclat cerne du contour de la charte.
    "b" : en bas a droite, comme une quantite (le reglage de base) ; "a" : au milieu ;
  - items/icone/<id>.json : la definition d'objet de chaque icone, qui choisit selon custom_model_data.

Le plugin (hud/CooldownIcons) pose deux nombres dans custom_model_data sur l'objet d'une capacite en recharge :
  floats[0] = 1 : l'icone grise ;
  floats[1] = le temps : 1 a 99 en bas a droite, 101 a 199 au milieu (100 + secondes), 0 : pas de nombre.
Une capacite en cours (le clone de Netsu...) : floats[0] = 3, l'icone reste en couleurs et floats[1] est le temps qu'il
lui reste, ecrit en bleu clair (textures et modeles recharge/d<a|b>_<n>).
Une capacite a charges (les dashs de Netsu) : floats[2] = ses charges + 1, ecrites en or en haut a gauche (recharge/c_<n>,
0 a 9), que l'icone soit grise (plus de charge) ou en couleurs (floats[0] = 3, floats[1] = le temps avant la prochaine).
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

La case de nouveau prete (floats[0] = 2, floats[1] = 100 x taille choisie + image, une image par tick) : l'objet grossit
en gris (vite, puis de plus en plus lentement), un eclat d'etincelles part, il passe au blanc et reprend ses couleurs,
puis revient a sa taille, sur place (autour du centre de sa case : en x1,5, il touche la bande du HUD 2 en haut et
perd un pixel au bas de l'ecran). Deux tailles, au choix du joueur (/cf hud) : x1,25 (0 a 21) et x1,5 (100 a 121). Pas de
modele par taille : la definition d'objet grossit le modele elle-meme ("transformation", Minecraft 26), en compensant
les reglages "gui" du modele (l'arc de Fujin est tourne et reduit dans les cases).
  - textures/item/blanc<1-4>/<espace>/<chemin>.png et models/... : les copies blanchies (le blanc qui s'efface) ;
  - textures/item/eclat/etincelle_<0-7>.png : les etincelles de Julien (« Sparkles », OpenGameArt, CC-BY-SA 3.0), teintees
    or et blanc : --eclat <sparkle.png> les decoupe dans sa planche (une fois ; elles restent dans le pack prive) ;
  - models/item/eclat/derriere_<j>.json, devant_<taille>_<j>.json : la grande etincelle derriere l'objet, les petites
    devant (placees selon la taille : en x1,5, celles du haut descendent sur les cotes, la bande du HUD 2 cachant le
    dessus de la case).

tools/build_pack.py declare "recharge.icones" quand ces fichiers sont dans le pack, "recharge.arme.<objet>" pour
chaque objet couvert et "recharge.eclat" quand les etincelles y sont ; rien n'est versionne (icones achetees, textures
du jeu, etincelles).
"""
import io
import json
import math
import shutil
import sys
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "resourcepack-prive" / "assets"
NS = ASSETS / "crossfight"

# la charte : contour, blanc eclat (l'interieur des chiffres ; ECLAT, plus bas, est le nombre d'images de l'eclat)
CONTOUR, ENCRE = (0x18, 0x16, 0x28, 255), (0xFA, 0xFA, 0xFF, 255)
ENCRE_CHARGES = (0xFF, 0xC8, 0x57, 255)    # le nombre de charges, en haut a gauche : or
CHARGES = 9
ENCRE_DUREE = (0x8C, 0xE0, 0xFF, 255)      # le temps qu'il reste a une capacite en cours : bleu clair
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
# La case de nouveau prete : l'objet grossit en gris, un eclat d'etincelles part et il reprend ses couleurs.
TAILLES = (1.25, 1.5)               # au choix du joueur (/cf hud) : floats[1] = 100 x choix + image
REGLAGE = 1.22                      # la taille ou l'eclat a ete regle (apercu) : les etincelles grandissent avec l'objet
BLANCS = (1.0, 0.65, 0.35, 0.12)    # le blanc qui s'efface, une image chacun, au depart de l'eclat
BLANC, OR = (250, 250, 255), (255, 200, 87)
MONTEE, ECLAT, DESCENTE = 5, 13, 4  # images (ticks) : l'objet grossit, l'eclat, l'objet revient a sa taille
IMAGES = MONTEE + ECLAT + DESCENTE
VIDE = {"type": "minecraft:empty"}
# Les etincelles (pixels d'interface, a la taille de reglage) : la grande derriere l'objet (8 images), les petites
# devant, chacune avec son retard.
GRANDE, PETITE = 24, 10
# (dx, dy vers le bas, retard) pour chaque taille de TAILLES. Il ne reste que 4 pixels au-dessus d'une case avant la
# bande du HUD 2 (dessinee par-dessus les objets) : en x1,5, les deux du haut descendent sur les cotes.
PETITES = (((-9, -7.5, 2), (9.5, -6.5, 3), (-8, 9, 4), (9, 8.5, 5)),
           ((-10.5, -4, 2), (11, -3, 3), (-8, 9, 4), (9, 8.5, 5)))
assert len(PETITES) == len(TAILLES)
ETINCELLES = 8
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


def blanchir(im: Image.Image, b: float) -> Image.Image:
    """L'image melangee de blanc (b : 1 tout blanc, 0 l'image), sa transparence ne change pas."""
    im = im.convert("RGBA")
    out = Image.new("RGBA", im.size)
    src, dst = im.load(), out.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, bl, a = src[x, y]
            dst[x, y] = (round(r + (BLANC[0] - r) * b), round(g + (BLANC[1] - g) * b), round(bl + (BLANC[2] - bl) * b), a)
    return out


def montee(k: int) -> float:
    """La part de l'agrandissement atteinte apres k images sur MONTEE : vite au debut, puis de plus en plus lentement."""
    return (1 - math.exp(-4 * k / MONTEE)) / (1 - math.exp(-4))


def deroule(taille: float):
    """(taille, teinte, image d'eclat ou None) de chaque image : teinte "gris", 0 a 3 (le blanc qui s'efface) ou "couleur"."""
    out = [(1 + (taille - 1) * montee(k), "gris", None) for k in range(1, MONTEE + 1)]
    out += [(taille, j if j < len(BLANCS) else "couleur", j) for j in range(ECLAT)]
    out += [(1 + (taille - 1) * k / (DESCENTE + 1), "couleur", None) for k in range(DESCENTE, 0, -1)]
    assert len(out) == IMAGES
    return out


def transformation(affichage: dict, s: float):
    """La "transformation" qui grossit de s ce qu'un modele montre dans une case, autour du centre de la case.
    Minecraft l'applique au modele brut (de 0 a 1), avant ses reglages "gui"
    (affichage : translation, rotation, scale) : elle les compense. None si le modele est ecrase (scale 0)."""
    t = [v / 16 for v in affichage.get("translation", [0, 0, 0])]
    k = affichage.get("scale", [1, 1, 1])
    if any(abs(x) < 1e-6 for x in k):
        return None

    def rot(axe, a):
        c, sn = math.cos(math.radians(a)), math.sin(math.radians(a))
        return ([[1, 0, 0], [0, c, -sn], [0, sn, c]], [[c, 0, sn], [0, 1, 0], [-sn, 0, c]], [[c, -sn, 0], [sn, c, 0], [0, 0, 1]])[axe]

    def mul(a, b):
        return [[sum(a[i][m] * b[m][j] for m in range(3)) for j in range(3)] for i in range(3)]

    rx, ry, rz = affichage.get("rotation", [0, 0, 0])
    r = mul(mul(rot(0, rx), rot(1, ry)), rot(2, rz))                   # rotationXYZ de JOML : Rx . Ry . Rz
    v = [(s - 1) * t[i] for i in range(3)]
    a = [sum(r[m][i] * v[m] for m in range(3)) / k[i] + 0.5 * (1 - s) for i in range(3)]   # (R K)^-1 v, puis le centre
    return {"translation": [round(x, 5) for x in a], "left_rotation": [0, 0, 0, 1],
            "scale": [round(s, 5)] * 3, "right_rotation": [0, 0, 0, 1]}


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


def nombre(text: str, place: str, glyphs, encre=ENCRE) -> Image.Image:
    """La texture d'un nombre : la case commence a (BORD, BORD), le reste est transparent."""
    m = masque(text, glyphs)
    h, w = len(m), len(m[0])
    if place == "a":                                   # au milieu
        gx, gy = (CASE - w) // 2, (CASE - h) // 2
    elif place == "c":                                 # en haut a gauche : les charges
        gx, gy = 0, 0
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
        px[x, y] = encre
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


def affichage(sources, ref: str) -> dict:
    """Les reglages "gui" d'un modele (parents compris), {} s'il n'en a pas. Un modele de Minecraft illisible (sans le
    jar du jeu) compte pour sans reglage : les modeles d'objets du jeu dont les armes heritent (item/generated,
    item/handheld...) n'en ont pas dans les cases."""
    seen = set()
    while ref and not ref.startswith("builtin/") and ref not in seen:
        seen.add(ref)
        ns, path = ident(ref)
        data = sources.lire(ns, f"models/{path}.json")
        if data is None:
            return {}
        model = json.loads(data)
        if "gui" in model.get("display", {}):
            return model["display"]["gui"]
        ref = model.get("parent")
    return {}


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


def elague(node, modele, transfo=None):
    """Ce qu'un objet montre dans une case : les autres affichages sont elagues, chaque modele remplace par modele(ref)
    et, avec transfo, grossi par transfo(ref). None si un modele ou une transformation manque."""
    if not isinstance(node, dict):
        return node
    t = node.get("type", "").removeprefix("minecraft:")
    if t == "select" and node.get("property", "").removeprefix("minecraft:") == "display_context":
        for case in node.get("cases", []):
            when = case.get("when")
            if "gui" in (when if isinstance(when, list) else [when]):
                return elague(case["model"], modele, transfo)
        return elague(node["fallback"], modele, transfo) if "fallback" in node else dict(VIDE)
    if t == "model":
        g = modele(node["model"])
        if g is None:
            return None
        out = dict(node, model=g)
        if transfo is not None:
            tr = None if "transformation" in node else transfo(node["model"])
            if tr is None:
                return None
            out["transformation"] = tr
        return out
    out = dict(node)
    for key in ("on_true", "on_false", "fallback"):
        if key in node:
            out[key] = elague(node[key], modele, transfo)
            if out[key] is None:
                return None
    for key in ("cases", "entries"):
        if key in node:
            out[key] = []
            for e in node[key]:
                m = elague(e["model"], modele, transfo)
                if m is None:
                    return None
                out[key].append(dict(e, model=m))
    if "models" in node:
        out["models"] = [elague(m, modele, transfo) for m in node["models"]]
        if any(m is None for m in out["models"]):
            return None
    return out


class Copie:
    """Les copies des modeles et de leurs textures, passees par une fonction (pack prive) : grises, blanchies."""

    def __init__(self, sources: Sources, dossier: str, fonction):
        self.src, self.dossier, self.fonction = sources, dossier, fonction
        self.tex = NS / "textures" / "item" / dossier
        self.mod = NS / "models" / "item" / dossier
        self.faits = {}

    def texture(self, ref: str):
        ns, path = ident(ref)
        out = self.tex / ns / f"{path}.png"
        data = self.src.lire(ns, f"textures/{path}.png")
        if data is not None:
            out.parent.mkdir(parents=True, exist_ok=True)
            self.fonction(Image.open(io.BytesIO(data))).save(out)
            meta = self.src.lire(ns, f"textures/{path}.png.mcmeta")
            if meta is not None:
                (out.parent / f"{out.name}.mcmeta").write_bytes(meta)
        elif not out.is_file():
            return None
        return f"crossfight:item/{self.dossier}/{ns}/{path}"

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
        """L'identifiant de la copie de ce modele, ou None si elle ne peut pas etre faite."""
        if ref in self.faits:
            return self.faits[ref]
        ns, path = ident(ref)
        out = self.mod / ns / f"{path}.json"
        textures = self.textures(ref)
        new = None
        if textures is not None:
            copies = {}
            for k, v in textures.items():
                if v.startswith("#"):
                    continue
                g = self.texture(v)
                if g is None:
                    textures = None
                    break
                copies[k] = g
            if textures is not None and copies:
                out.parent.mkdir(parents=True, exist_ok=True)
                ecrire(out, {"parent": f"{ns}:{path}", "textures": copies})
                new = f"crossfight:item/{self.dossier}/{ns}/{path}"
        if new is None and out.is_file():
            new = f"crossfight:item/{self.dossier}/{ns}/{path}"
        self.faits[ref] = new
        return new

    def arbre(self, node, transfo=None):
        """Ce que l'objet montre dans une case, chaque modele remplace par sa copie ; None si une copie manque."""
        return elague(node, self.modele, transfo)


def copies(sources: Sources):
    """La copie grise, puis les quatre copies blanchies (le blanc qui s'efface, du plus blanc au moins blanc)."""
    return Copie(sources, "gris", grise), [Copie(sources, f"blanc{n + 1}", lambda im, b=b: blanchir(im, b)) for n, b in enumerate(BLANCS)]


def avec_eclat() -> bool:
    """Vrai quand les modeles des etincelles sont dans le pack prive (eclat())."""
    return (NS / "models" / "item" / "eclat" / "derriere_0.json").is_file()


def etincelles(cote: str, j, c: int):
    """L'etincelle (derriere ou devant l'objet) de l'image j de l'eclat, pour la taille TAILLES[c], ou rien."""
    nom = f"{cote}_{j}" if cote == "derriere" else f"{cote}_{c}_{j}"
    if j is None or not (NS / "models" / "item" / "eclat" / f"{nom}.json").is_file():
        return dict(VIDE)
    return {"type": "minecraft:model", "model": f"crossfight:item/eclat/{nom}",
            "transformation": transformation({}, TAILLES[c] / REGLAGE)}


def pret(variante):
    """Les images de la case de nouveau prete (le modele du seuil 2 de floats[0]), ou None. variante(teinte, taille) :
    ce que l'objet montre (teinte "gris", 0 a 3 ou "couleur"), grossi ; None si elle manque."""
    if not avec_eclat():
        return None
    derriere, objet, devant = [], [], []
    for c, taille in enumerate(TAILLES):
        for n, (s, teinte, j) in enumerate(deroule(taille)):
            seuil = 100 * c + n
            m = variante(teinte, s)
            if m is None:
                return None
            objet.append({"threshold": seuil, "model": m})
            derriere.append({"threshold": seuil, "model": etincelles("derriere", j, c)})
            devant.append({"threshold": seuil, "model": etincelles("devant", j, c)})

    def dispatch(entries):
        # range_dispatch prend le plus grand seuil atteint : une image pareille a la precedente n'a pas besoin d'entree.
        out = []
        for e in entries:
            if not out or out[-1]["model"] != e["model"]:
                out.append(e)
        return {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 1,
                "entries": out, "fallback": dict(VIDE)}
    # Dans cet ordre : la grande etincelle derriere l'objet, l'objet, les petites devant.
    return {"type": "minecraft:composite", "models": [dispatch(derriere), dispatch(objet), dispatch(devant)]}


def eclat(planche=None) -> bool:
    """Les etincelles : avec planche (la planche de Julien, « Sparkles »), ses 8 images decoupees et teintees or et
    blanc ; puis les modeles des 13 images de l'eclat. False sans les textures."""
    tex, mod = NS / "textures" / "item" / "eclat", NS / "models" / "item" / "eclat"
    if planche:
        sheet = Image.open(planche).convert("RGBA")
        moitie = sheet.crop((sheet.width // 2, 0, sheet.width, sheet.height))     # la version grise, a droite
        cell = moitie.width // 4
        if tex.is_dir():
            shutil.rmtree(tex)
        tex.mkdir(parents=True)
        for k in range(ETINCELLES):
            n = 2 * k                                                             # une image sur deux : 20 par seconde
            im = moitie.crop(((n % 4) * cell, (n // 4) * cell, (n % 4 + 1) * cell, (n // 4 + 1) * cell))
            px = im.load()
            for y in range(im.height):
                for x in range(im.width):
                    r, g, b, a = px[x, y]
                    t = min(1.0, max(0.0, ((r + g + b) / 3 - 200) / 55))          # le clair devient blanc, le reste or
                    px[x, y] = tuple(round(o * (1 - t) + w * t) for o, w in zip(OR, BLANC)) + (a,)
            im.save(tex / f"etincelle_{k}.png")
    if not all((tex / f"etincelle_{k}.png").is_file() for k in range(ETINCELLES)):
        if mod.is_dir():
            shutil.rmtree(mod)
        return False
    if mod.is_dir():
        shutil.rmtree(mod)
    mod.mkdir(parents=True)

    def plan(cx, cy, taille, k, z):
        # Un carre plat face a l'ecran ; y monte dans le modele, dy descend a l'ecran.
        x0, y0 = 8 + cx - taille / 2, 8 - cy - taille / 2
        return {"from": [x0, y0, z], "to": [x0 + taille, y0 + taille, z], "shade": False,
                "faces": {"south": {"uv": [0, 0, 16, 16], "texture": f"#e{k}"}}}

    for j in range(ECLAT):
        for nom, plans in ((f"derriere_{j}", [(0, 0, GRANDE, j, 5)] if j < ETINCELLES else []),
                           *((f"devant_{c}_{j}", [(dx, dy, PETITE, j - r, 11) for dx, dy, r in places if 0 <= j - r < ETINCELLES])
                             for c, places in enumerate(PETITES))):
            if not plans:
                continue
            ecrire(mod / f"{nom}.json", {
                "gui_light": "front",
                "textures": {"particle": "crossfight:item/eclat/etincelle_0",
                             **{f"e{k}": f"crossfight:item/eclat/etincelle_{k}" for *_, k, _ in plans}},
                "elements": [plan(*p) for p in plans],
            })
    return True


def nombres_dispatch(numbers):
    return {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 1,
            "entries": numbers, "fallback": {"type": "minecraft:empty"}}


def entrees_nombres(prefixe=""):
    """Les nombres, tels que les definitions d'objets les choisissent (les modeles sont faits par build()). Prefixe "d" :
    ceux du temps qu'il reste a une capacite en cours."""
    return [{"threshold": offset + n, "model": {"type": "minecraft:model", "model": f"crossfight:item/recharge/{prefixe}{place}_{n}"}}
            for place, offset in (("b", 0), ("a", 100)) for n in range(1, MAXI + 1)]


def rearmer():
    """Remet l'enveloppe grise sur les armes apres qu'un autre outil a reecrit leur definition (copies grises reprises
    ou refaites depuis le pack prive, sans le jar du jeu)."""
    if (NS / "models" / "item" / "recharge" / "base.json").is_file():
        armes(entrees_nombres())


def armes(numbers, jeu=None):
    """Les armes : la definition de chaque objet de OBJETS_ARMES, enveloppee pour montrer sa copie grise et le temps,
    et la case de nouveau prete."""
    sources = Sources(jeu)
    gris, blancs = copies(sources)
    items = ASSETS / "minecraft" / "items"
    covered, missing, sans_anim = [], [], []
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

        def variante(teinte, s, original=original):
            tr = lambda ref: transformation(affichage(sources, ref), s)
            if teinte == "gris":
                return gris.arbre(original, tr)
            if teinte == "couleur":
                return elague(original, lambda ref: ref, tr)
            return blancs[teinte].arbre(original, tr)

        anim = pret(variante)
        if anim is None and avec_eclat():
            sans_anim.append(objet)
        entries = [{"threshold": 1, "model": {"type": "minecraft:composite", "models": [grey, nombres_dispatch(numbers)]}}]
        if anim is not None:
            entries.append({"threshold": 2, "model": anim})
        wrapped = {k: v for k, v in item.items() if k != "model"}
        wrapped["hand_animation_on_swap"] = False
        wrapped["oversized_in_gui"] = True
        wrapped["model"] = {
            "type": "minecraft:select", "property": "minecraft:display_context",
            "cases": [{"when": "gui", "model": {
                "type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
                "entries": entries, "fallback": original}}],
            "fallback": original,
        }
        items.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(wrapped, indent=1) + "\n", encoding="utf-8")
        covered.append(objet)
    liste = NS / "recharge" / "armes.txt"
    liste.parent.mkdir(parents=True, exist_ok=True)
    liste.write_text("".join(f"{o}\n" for o in covered), encoding="utf-8")
    print(f"{len(covered)} armes grises en recharge" + (f" ; sans copie grise (--jeu <client.jar>) : {', '.join(missing)}" if missing else "")
          + (f" ; sans case prete : {', '.join(sans_anim)}" if sans_anim else ""))


def charges_dispatch():
    """Le nombre de charges (floats[2] = charges + 1), en haut a gauche ; rien quand l'objet n'en porte pas."""
    return {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 2,
            "entries": [{"threshold": n + 1, "model": {"type": "minecraft:model", "model": f"crossfight:item/recharge/c_{n}"}} for n in range(CHARGES + 1)],
            "fallback": {"type": "minecraft:empty"}}


def definition(ident: str, numbers, anim=None):
    """La definition d'objet d'une icone : en couleurs, ou grise avec son nombre, ou la case de nouveau prete, selon
    custom_model_data."""
    entries = [{"threshold": 1, "model": {"type": "minecraft:composite", "models": [
        {"type": "minecraft:model", "model": f"crossfight:item/icone_gris/{ident}"},
        nombres_dispatch(numbers),
        charges_dispatch(),
    ]}}]
    if anim is not None:
        entries.append({"threshold": 2, "model": anim})
    # Une capacite en cours : l'icone en couleurs, et le temps qu'il lui reste.
    entries.append({"threshold": 3, "model": {"type": "minecraft:composite", "models": [
        {"type": "minecraft:model", "model": f"crossfight:item/icone/{ident}"},
        nombres_dispatch(entrees_nombres("d")),
        charges_dispatch(),
    ]}})
    return {
        "hand_animation_on_swap": False,
        "oversized_in_gui": True,
        "model": {
            "type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data", "index": 0,
            "entries": entries,
            "fallback": {"type": "minecraft:model", "model": f"crossfight:item/icone/{ident}"},
        },
    }


def build(jeu=None, planche=None):
    if not (ASSETS / "minecraft" / "font" / "default.json").is_file():
        print("Pas de pack prive (resourcepack-prive/) : rien a faire.")
        return
    icons = sorted((NS / "textures" / "item" / "icone").glob("*.png"))
    tex_gris, mod_gris = NS / "textures" / "item" / "icone_gris", NS / "models" / "item" / "icone_gris"
    tex_nb, mod_nb = NS / "textures" / "item" / "recharge", NS / "models" / "item" / "recharge"
    for f in (tex_gris, mod_gris, tex_nb, mod_nb):
        if f.is_dir(): shutil.rmtree(f)
        f.mkdir(parents=True)
    # Les copies des armes (grises, blanchies) sont refaites avec le jar du jeu ; sans lui, celles du jeu sont reprises.
    # Celles des icones le sont a chaque fois.
    for n in range(len(BLANCS) + 1):
        dossier = "gris" if n == 0 else f"blanc{n}"
        for base in (NS / "textures" / "item" / dossier, NS / "models" / "item" / dossier):
            cible = base if jeu else base / "crossfight" / "item" / "icone"
            if cible.is_dir(): shutil.rmtree(cible)
    print("Etincelles de l'eclat : " + ("oui" if eclat(planche) else "non (--eclat <sparkle.png>, la planche de Julien)"))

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
            nombre(str(n), place, glyphs, ENCRE_DUREE).save(tex_nb / f"d{name}.png")
            ecrire(mod_nb / f"d{name}.json", {"parent": "crossfight:item/recharge/base", "textures": {"nombre": f"crossfight:item/recharge/d{name}"}})
    for n in range(CHARGES + 1):
        nombre(str(n), "c", glyphs, ENCRE_CHARGES).save(tex_nb / f"c_{n}.png")
        ecrire(mod_nb / f"c_{n}.json", {"parent": "crossfight:item/recharge/base", "textures": {"nombre": f"crossfight:item/recharge/c_{n}"}})
    numbers = entrees_nombres()

    items = NS / "items" / "icone"
    sources = Sources(jeu)
    _, blancs = copies(sources)
    if not icons:
        print("Pas d'icones dans resourcepack-prive/ (tools/build_icones.py) : les armes seules.")
    for png in icons:
        ident = png.stem
        grise(Image.open(png)).save(tex_gris / png.name)
        ecrire(mod_gris / f"{ident}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"crossfight:item/icone_gris/{ident}"}})
        couleur, gris_ = f"crossfight:item/icone/{ident}", f"crossfight:item/icone_gris/{ident}"

        def variante(teinte, s, couleur=couleur, gris_=gris_):
            ref = gris_ if teinte == "gris" else couleur if teinte == "couleur" else blancs[teinte].modele(couleur)
            return None if ref is None else {"type": "minecraft:model", "model": ref, "transformation": transformation({}, s)}

        ecrire(items / f"{ident}.json", definition(ident, numbers, pret(variante)))
    print(f"{len(icons)} icones grises et {len(numbers)} nombres de recharge dans resourcepack-prive/")
    armes(numbers, jeu)


if __name__ == "__main__":
    args = sys.argv[1:]
    build(args[args.index("--jeu") + 1] if "--jeu" in args else None, args[args.index("--eclat") + 1] if "--eclat" in args else None)
