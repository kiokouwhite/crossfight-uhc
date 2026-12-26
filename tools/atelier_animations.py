#!/usr/bin/env python3
"""L'atelier des animations : une page qui montre chaque animation de chaque capacité, arme et ultime, et permet de
retoucher les poses.

Usage :  python3 tools/atelier_animations.py [--films <dossier>]

--films : le dossier des films tournés par tools/testbot/filmer_capacites.js (<perso>/<capacité>.mp4, chaque capacité
filmée dans le vrai client avec ses effets). Ils sont copiés à côté de la page (films/) et montrés dans sa première vue.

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
import re
import shutil
import sys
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
                caps.append({"nom": bp.accent(a["name"]), "type": a["type"] + (" · arme" if a.get("weapon") else ""),
                             "texte": bp.accent(a["description"]), "film": rel})
            films.append({"id": c["id"], "nom": bp.accent(c["name"]), "licence": lic["name"], "caps": caps})
    data = json.dumps({"poses": ps, "persos": chars, "films": films, "tenue": HOLD}, ensure_ascii=False, separators=(",", ":"))
    page = PAGE.read_text(encoding="utf-8")
    assert page.count("/*DONNEES*/") == 1
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(page.replace("/*DONNEES*/", data.replace("</", "<\\/")), encoding="utf-8")
    n = sum(len(c["anims"]) for c in chars)
    print(f"{nf} films")
    print(f"{len(ps)} poses, {n} animations, {len(chars)} personnages -> {OUT.relative_to(ROOT)} ({OUT.stat().st_size // 1024} Kio)")


if __name__ == "__main__":
    main()
