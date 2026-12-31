#!/usr/bin/env python3
"""L'atelier des animations : une page qui montre chaque animation de chaque capacité, arme et ultime, et permet de
retoucher les poses.

Usage :  python3 tools/atelier_animations.py [--films <dossier>]

--films : le dossier des films tournés par tools/testbot/filmer_capacites.js (<perso>/<capacité>.mp4, chaque capacité
filmée dans le vrai client avec ses effets). Ils sont copiés à côté de la page (films/) et montrés dans sa première vue.
--scenes : le dossier des scènes enregistrées par tools/testbot/enregistrer_capacites.js (<perso>/<capacité>.json : ce que
le serveur envoie pendant la capacité). Elles sont copiées à côté de la page (scenes/), avec modeles.json : les modèles
d'objets du pack complet (prive/CrossfightPackComplet.zip) dont elles se servent, pour que la page les rejoue en 3D.

Lit src/main/resources/poses.txt (les poses du modèle articulé, util/Puppet.java), le code des personnages (quelle
capacité prend quelle pose, dans quel ordre, en combien de ticks : Puppet.show, pose(nom, ticks), endAfter) et les skins
des modèles articulés (resourcepack-prive/.../textures/item/pose/<perso>.png), et écrit une page autonome :
  -> prive/artefacts/animations/index.html   (privé : la page embarque les skins)
La page rejoue chaque animation en 3D avec les mêmes calculs que le jeu, règle chaque articulation par des curseurs,
et rend le texte des poses modifiées, à recopier dans poses.txt.

Limites : l'ordre et les ticks de fondu viennent du code quand ils y sont écrits en clair ; le temps passé dans chaque
pose (la « tenue ») n'y est pas, il est estimé. Les objets tenus et les effets (particules, affichages) ne sont pas
dessinés.
"""
import base64
import json
import io
import re
import shutil
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import build_passifs as bp  # noqa: E402

SKINS = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "item" / "pose"
OUT = ROOT / "prive" / "artefacts" / "animations" / "index.html"
PAGE = ROOT / "tools" / "atelier_animations" / "page.html"
PARTS = ("root", "head", "body", "arm_r", "arm_l", "leg_r", "leg_l")
HOLD = 8        # ticks passés dans une pose quand le code ne le dit pas


def poses():
    out, cur = {}, None
    for line in (ROOT / "src" / "main" / "resources" / "poses.txt").read_text(encoding="utf-8").splitlines():
        t = line.split("#")[0].split()
        if len(t) < 2:
            continue
        if t[0] == "pose":
            cur = out.setdefault(t[1], {"x": []})
        elif cur is not None and t[0] in PARTS:
            v = [float(x) for x in t[1:7]]
            cur[t[0]] = v + [0.0] * (6 - len(v))
        elif cur is not None:
            cur["x"].append(" ".join(t))
    return out


def animations(names):
    """Par capacité (son id), les poses prises dans l'ordre du code : [{pose, blend, hold, sure}], et la fin."""
    anims = {}
    lit = re.compile(r'"([a-z0-9_]+)"')
    for f in sorted((ROOT / "src" / "main" / "java").rglob("*.java")):
        cur = None
        for line in f.read_text(encoding="utf-8").splitlines():
            m = re.search(r'super\("([a-z0-9_]+)",\s*"', line)
            if m:
                cur = m.group(1)
            if cur is None or "ose" not in line and "endAfter" not in line and "Puppet" not in line:
                continue
            a = anims.setdefault(cur, {"steps": [], "end": None})
            for m in lit.finditer(line):
                s, apres = m.group(1), line[m.end():]
                found = [s] if s in names and s != "debout" else []
                if not found and s.endswith("_") and apres.lstrip().startswith("+"):
                    found = sorted(n for n in names if n.startswith(s))          # un nom composé : "netsu_ailes_" + ...
                t = re.match(r'\s*,\s*(\d+)\s*\)', apres) if f'.pose("{s}"' in line or f'pose("{s}"' in line else None
                for n in found:
                    if a["steps"] and a["steps"][-1]["pose"] == n:
                        continue
                    a["steps"].append({"pose": n, "blend": int(t.group(1)) if t else (0 if "show(" in line else 4),
                                       "hold": HOLD, "sure": bool(t), "choix": len(found) > 1})
            m = re.search(r'endAfter\((\d+),\s*(\d+)\)', line)
            if m and a["steps"]:
                a["end"] = [int(m.group(1)), int(m.group(2))]
                a["steps"][-1]["hold"] = max(1, int(m.group(1)) - a["steps"][-1]["blend"])
                a["steps"][-1]["tenue_sure"] = True
    return {k: v for k, v in anims.items() if v["steps"]}


class Pack:
    """Les modèles d'objets du pack complet, mis à plat pour la page : éléments, textures, réglages d'affichage."""

    def __init__(self, chemin):
        self.z = zipfile.ZipFile(chemin)
        self.noms = set(self.z.namelist())
        self.tex, self.ou = [], {}

    def lire(self, genre, ref, ext):
        ns, _, chemin = ref.rpartition(":")
        nom = f"assets/{ns or 'minecraft'}/{genre}/{chemin}.{ext}"
        return self.z.read(nom) if nom in self.noms else None

    def texture(self, ref):
        if ref in self.ou:
            return self.ou[ref]
        brut, i = self.lire("textures", ref, "png"), None
        if brut is not None:
            from PIL import Image
            im = Image.open(io.BytesIO(brut)).convert("RGBA")
            if self.lire("textures", ref, "png.mcmeta") is not None and im.height > im.width:      # animée : la première image
                im = im.crop((0, 0, im.width, im.width))
            b = io.BytesIO()
            im.save(b, "PNG")
            self.tex.append("data:image/png;base64," + base64.b64encode(b.getvalue()).decode())
            i = len(self.tex) - 1
        self.ou[ref] = i
        return i

    def refs(self, d, marque=None):
        """Les modèles qu'une définition d'objet montre (le cas par défaut des choix). Avec une marque (le premier texte du
        custom_model_data de l'objet, « falchion »), les choix sont suivis comme le jeu le fait pour un objet affiché sans
        contexte : le cas de la marque, sinon le cas par défaut."""
        t = (d.get("type") or "").split(":")[-1]
        if t == "model":
            return [d["model"]]
        if t == "composite":
            return [r for m in d.get("models", []) for r in self.refs(m, marque)]
        if marque is not None and t == "select" and d.get("property", "").endswith("custom_model_data") and not d.get("index"):
            for c in d.get("cases", []):
                if marque in (c["when"] if isinstance(c["when"], list) else [c["when"]]):
                    return self.refs(c["model"], marque)
        for cle in ("fallback", "on_false", "on_true"):
            if isinstance(d.get(cle), dict):
                return self.refs(d[cle], marque)
        if marque is not None:
            return []
        for cle in ("cases", "entries"):
            if d.get(cle):
                return self.refs(d[cle][0]["model"])
        return []

    def modele(self, ref):
        textures, elements, disp, plat = {}, None, {}, False
        vu = 0
        while ref and vu < 12:
            vu += 1
            brut = self.lire("models", ref, "json")
            if brut is None:
                plat = plat or ref.split(":")[-1] in ("item/generated", "item/handheld", "builtin/generated")
                break
            m = json.loads(brut)
            for k, v in m.get("textures", {}).items():
                textures.setdefault(k, v)
            if elements is None and "elements" in m:
                elements = m["elements"]
            for k, v in m.get("display", {}).items():
                disp.setdefault(k, v)
            ref = m.get("parent")

        def tex(r):
            n = 0
            while isinstance(r, str) and r.startswith("#") and n < 8:
                r, n = textures.get(r[1:]), n + 1
            return self.texture(r) if isinstance(r, str) else None

        out = {"disp": {k: v for k, v in disp.items() if k in ("fixed", "head", "ground", "gui", "thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand", "firstperson_lefthand")}}
        if elements:
            out["el"] = []
            for e in elements:
                faces = {}
                for cote, f in e.get("faces", {}).items():
                    i = tex(f.get("texture"))
                    if i is not None:
                        faces[cote] = {"t": i, **({"uv": f["uv"]} if "uv" in f else {}), **({"r": f["rotation"]} if f.get("rotation") else {})}
                if faces:
                    out["el"].append({"f": e["from"], "t": e["to"], "faces": faces, **({"rot": e["rotation"]} if e.get("rotation") else {})})
        elif plat or "layer0" in textures:
            out["plat"] = [i for i in (tex(textures.get(f"layer{k}")) for k in range(4) if f"layer{k}" in textures) if i is not None]
        return out if out.get("el") or out.get("plat") else None

    def objet(self, nom):
        nom, _, marque = nom.partition("#")
        brut = self.lire("items", nom, "json")
        if brut is None:
            return None
        ms = [m for m in (self.modele(r) for r in self.refs(json.loads(brut).get("model", {}), marque or None)) if m]
        return ms or None


def main():
    ps = poses()
    an = animations(set(ps))
    guide = json.loads((ROOT / "tools" / "guide_capacites.json").read_text(encoding="utf-8"))
    chars, pris = [], set()
    for lic in guide:
        for c in lic["characters"]:
            skin = SKINS / f"{c['id']}.png"
            liste = []
            for a in c["abilities"]:
                if a["id"] in an:
                    liste.append({"id": a["id"], "nom": bp.accent(a["name"]), "type": a["type"] + (" · arme" if a.get("weapon") else ""), **an[a["id"]]})
                    pris.update(s["pose"] for s in an[a["id"]]["steps"])
            reste = sorted(n for n in ps if n.startswith(c["id"] + "_") and n not in {s["pose"] for x in liste for s in x["steps"]})
            pris.update(reste)
            if not liste and not reste:
                continue
            chars.append({"id": c["id"], "nom": bp.accent(c["name"]), "licence": lic["name"],
                          "skin": "data:image/png;base64," + base64.b64encode(skin.read_bytes()).decode() if skin.exists() else None,
                          "anims": liste, "autres": reste})
    # Les animations d'une capacité qui n'est pas dans le guide (duo, événements) et les poses sans personnage.
    connus = {a["id"] for c in chars for a in c["anims"]}
    divers = [{"id": k, "nom": k, "type": "hors guide", **v} for k, v in sorted(an.items()) if k not in connus]
    pris.update(s["pose"] for x in divers for s in x["steps"])
    chars.append({"id": "_commun", "nom": "Commun et divers", "licence": "", "skin": None, "anims": divers,
                  "autres": sorted(n for n in ps if n not in pris)})
    # Les films : chaque capacité du guide, avec son film quand il a été tourné.
    src = Path(sys.argv[sys.argv.index("--films") + 1]) if "--films" in sys.argv else None
    scn = Path(sys.argv[sys.argv.index("--scenes") + 1]) if "--scenes" in sys.argv else None
    objets, ecrans, ns = set(), set(), 0
    films, nf = [], 0
    for lic in guide:
        for c in lic["characters"]:
            caps = []
            for a in c["abilities"]:
                f = src / c["id"] / f"{a['id']}.mp4" if src else None
                rel = None
                if f is not None and f.exists():
                    rel = f"films/{c['id']}/{a['id']}.mp4"
                    (OUT.parent / rel).parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(f, OUT.parent / rel)
                    nf += 1
                sc = scn / c["id"] / f"{a['id']}.json" if scn else None
                rsc = None
                if sc is not None and sc.exists():
                    rsc = f"scenes/{c['id']}/{a['id']}.json"
                    (OUT.parent / rsc).parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(sc, OUT.parent / rsc)
                    evs = json.loads(sc.read_text())["ev"]
                    objets.update(e[3]["it"] for e in evs if e[0] == "m" and e[3].get("it"))
                    ecrans.update(e[3] for e in evs if e[0] == "o" and e[3])
                    ns += 1
                caps.append({"nom": bp.accent(a["name"]), "type": a["type"] + (" · arme" if a.get("weapon") else ""),
                             "texte": bp.accent(a["description"]), "film": rel, "scene": rsc})
            films.append({"id": c["id"], "nom": bp.accent(c["name"]), "licence": lic["name"], "caps": caps})
    if scn:
        pack = Pack(ROOT / "prive" / "CrossfightPackComplet.zip")
        modeles = {n: m for n in sorted(objets) for m in [pack.objet(n)] if m}
        (OUT.parent / "modeles.json").write_text(json.dumps({"tex": pack.tex, "m": modeles}, separators=(",", ":")), encoding="utf-8")
        print(f"{ns} scènes, {len(modeles)} modèles d'objets sur {len(objets)}, {len(pack.tex)} textures"
              f" ({(OUT.parent / 'modeles.json').stat().st_size // 1024} Kio) ; sans modèle : {sorted(objets - set(modeles))[:12]}")
    if scn and ecrans:
        # Les écrans plein cadre (voiles, cartes) : l'image du pack, réduite et rangée à côté de la page (ecrans/…webp).
        import io, zipfile
        from PIL import Image
        z, fait = zipfile.ZipFile(ROOT / "prive" / "CrossfightPackComplet.zip"), 0
        for nom in sorted(ecrans):
            esp, _, chemin = nom.partition(":")
            try: im = Image.open(io.BytesIO(z.read(f"assets/{esp}/textures/{chemin}.png"))).convert("RGBA")
            except KeyError: continue
            if im.width > 1280: im = im.resize((1280, round(im.height * 1280 / im.width)), Image.LANCZOS)
            cible = OUT.parent / "ecrans" / esp / (chemin + ".webp"); cible.parent.mkdir(parents=True, exist_ok=True)
            im.save(cible, "WEBP", quality=82); fait += 1
        print(f"{fait} écrans sur {len(ecrans)}")
    peaux = {f.stem: "data:image/png;base64," + base64.b64encode(f.read_bytes()).decode() for f in sorted(SKINS.glob("*.png"))
             if any(c["id"] == f.stem for c in films)}
    data = json.dumps({"poses": ps, "persos": chars, "films": films, "peaux": peaux, "tenue": HOLD}, ensure_ascii=False, separators=(",", ":"))
    page = PAGE.read_text(encoding="utf-8")
    assert page.count("/*DONNEES*/") == 1
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(page.replace("/*DONNEES*/", data.replace("</", "<\\/")), encoding="utf-8")
    n = sum(len(c["anims"]) for c in chars)
    print(f"{nf} films")
    print(f"{len(ps)} poses, {n} animations, {len(chars)} personnages -> {OUT.relative_to(ROOT)} ({OUT.stat().st_size // 1024} Kio)")


if __name__ == "__main__":
    main()
