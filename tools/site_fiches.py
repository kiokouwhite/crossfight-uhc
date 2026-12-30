#!/usr/bin/env python3
"""Compléments greffés sur les fiches du site : emplacements de GIF et tableaux d'armes de Valorant.

Usage :  python3 tools/site_fiches.py     (à relancer après toute régénération du site, avant tools/site_langues.py)

- Chaque carte d'arme, de capacité et d'ultime reçoit, à gauche de son texte, deux emplacements : la capacité vue à
  la première personne et à la troisième. Ils restent vides tant que le GIF n'existe pas ; un GIF se pose en
  remplaçant le <span> de l'emplacement par une <img>.
- La page de Valorant reçoit le tableau des armes blanches (tools/site_fiches/valorant_melee.json, la table du README)
  et celui des armes à feu (lus dans character/valorant/Guns.java).
Le script ne touche que ce qu'il n'a pas déjà greffé : le relancer ne change rien.
"""
import html
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GUNS = ROOT / "src/main/java/com/kiokouwhite/crossfight/character/valorant/Guns.java"
MELEE = ROOT / "tools" / "site_fiches" / "valorant_melee.json"
STYLE = """<style id="cf-fiches">
.mrow{display:grid;grid-template-columns:190px minmax(0,1fr);gap:16px;margin-top:10px;align-items:start}
.mgifs{display:grid;gap:8px}
.mgif{display:grid;place-items:center;aspect-ratio:16/9;border:1px dashed var(--line);border-radius:6px;background:var(--bg);color:var(--dim);font:600 .8rem/1.2 var(--display);letter-spacing:.05em;text-transform:uppercase;text-align:center;overflow:hidden}
.mgif img{display:block;width:100%;height:100%;object-fit:cover}
.mtxt>p:first-child{margin-top:0}
.armes{margin-top:14px}
.armes .tblw{overflow-x:auto}
.armes table{border-collapse:collapse;min-width:100%}
.armes th,.armes td{border:1px solid var(--line);padding:6px 10px;text-align:left;vertical-align:top}
.armes th{color:var(--dim);font-weight:600;white-space:nowrap}
.armes h3{margin-top:18px}
@media(max-width:720px){.mrow{grid-template-columns:1fr}.mgifs{grid-template-columns:1fr 1fr}.move{display:flex;flex-wrap:wrap;justify-content:center;align-items:center;gap:0 10px;text-align:center}.move .aicon{flex:none;width:40px;height:40px;font-size:1.15rem}.move .mbody{display:contents}.move h4{min-width:0;max-width:calc(100% - 50px)}.move .mbody>:not(h4){flex:0 0 100%;min-width:0}.move .tags{justify-content:center}.move p{margin-left:auto;margin-right:auto}}
</style>"""
GIFS = ('<div class="mrow"><div class="mgifs"><div class="mgif"><span>1re personne</span></div>'
        '<div class="mgif"><span>3e personne</span></div></div><div class="mtxt">')
CARTE = re.compile(r'(<article class="move"[^>]*>.*?<div class="mbody"><h4>.*?</h4>(?:<div class="tags">.*?</div>)?(?:<p class="resume">.*?</p>)?)(.*?)(</div></article>)', re.S)
ANCRE = "achetees avec des credits.</p></div>"


def nombre(x):
    return str(x).replace(".", ",")


def table(titres, lignes):
    e = html.escape
    return ('<div class="tblw"><table><tr>' + "".join(f"<th>{e(t)}</th>" for t in titres) + "</tr>"
            + "".join("<tr>" + "".join(f"<td>{e(c)}</td>" for c in ligne) + "</tr>" for ligne in lignes) + "</table></div>")


def armes_a_feu():
    cadence = {0.5: "1 tir toutes les 2 s", 1.0: "1 tir par seconde", 2.0: "2 tirs par seconde"}
    mode = {"SINGLE": "", "BURST": "Tire 3 balles à la suite", "SHOTGUN": "5 balles en gerbe, portée 5 blocs",
            "MACHINE": "Rafale complète sans bouger, puis Lenteur II 5 s"}
    lignes = []
    motif = re.compile(r'new Gun\("\w+", "([^"]+)", "([^"]+)", (\d+), (\d+), (\d+), ([\d. /]+), (\d+), Mode\.(\w+), (true|false)')
    for nom, cat, prix, puissance, chargeur, tirs, recharge, m, tete in motif.findall(GUNS.read_text(encoding="utf-8")):
        tirs = round(eval(tirs, {}), 3)  # « 1.0 / 3.0 » dans le code
        particularite = [x for x in (mode[m], "Tir à la tête : dégâts doublés" if tete == "true" else "") if x]
        lignes.append([nom, cat, "Gratuit" if prix == "0" else f"{prix} crédits", puissance, chargeur,
                       cadence.get(tirs, "1 tir toutes les 3 s"), f"{recharge} s", " ; ".join(particularite)])
    assert len(lignes) >= 17, len(lignes)
    return table(["Arme", "Catégorie", "Prix", "Puissance", "Chargeur", "Cadence", "Rechargement", "Particularité"], lignes)


def armes_blanches():
    return table(["Catégorie", "Palier", "Arme", "Dégâts", "Effet"], json.loads(MELEE.read_text(encoding="utf-8")))


def greffer(page):
    if 'id="cf-fiches"' not in page:
        assert page.count("</style>") >= 1
        i = page.index("</style>") + len("</style>")
        page = page[:i] + STYLE + page[i:]
    page = CARTE.sub(lambda m: m.group(0) if 'class="mrow"' in m.group(2) else m.group(1) + GIFS + m.group(2) + "</div></div>" + m.group(3), page)
    if 'class="panel armes"' not in page and ANCRE in page:
        assert page.count(ANCRE) == 1
        bloc = ('<div class="panel armes"><h3>Armes blanches</h3><p>Une catégorie choisie en début de partie ; l\'arme monte d\'un palier tous les 2 niveaux d\'arme.</p>'
                + armes_blanches() + '<h3>Armes à feu</h3><p>Achetées à la Boutique avec des crédits : 500 au départ, +100 toutes les 10 minutes, +100 par élimination, +400 par équipe éliminée.</p>'
                + armes_a_feu() + "</div>")
        page = page.replace(ANCRE, ANCRE + bloc)
    return page


def main():
    for dossier in ("site", "prive/site"):
        for nom in ("index.html", "page.html"):
            f = ROOT / dossier / nom
            if f.exists():
                avant = f.read_text(encoding="utf-8")
                apres = greffer(avant)
                f.write_text(apres, encoding="utf-8")
                print(f"{dossier}/{nom} : {apres.count(chr(60) + 'div class=' + chr(34) + 'mrow')} cartes avec emplacements, tableaux de Valorant {'présents' if 'class=' + chr(34) + 'panel armes' in apres else 'absents'}")


if __name__ == "__main__":
    main()
