#!/usr/bin/env python3
"""Tire le site public du site complet : la même page, sans ce qui n'est pas dans la 1.0.

Usage :  python3 tools/site_public.py [page complète]      (par défaut : prive/site/page.html)

Le site complet (python3 tools/build_site.py --prive, dans prive/site/, que git ignore) montre tout ce qui est prévu,
avec la mention Coming soon sur ce qui viendra après la 1.0. Le site public (site/, que GitHub Pages publie) ne montre
que la 1.0 : ce script retire de la page complète chaque page dont le titre porte la mention Coming soon (événement,
lieu, licence, personnage), puis tout ce qui y mène (boutons, tuiles, logos de lieux, titre de licence et sa grille),
et vérifie qu'il n'en reste rien. Sans --prive, tools/build_site.py s'en sert pour écrire le site public.
"""
import html
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOON = 'class="tag soon"'
# pas dans la 1.0 non plus, mais marqué WIP sur le site complet (APRES et "apres" dans tools/build_site.py)
APRES = 'class="tag wip apres"'
# annoncé sur le site public avec la mention Coming soon, au lieu d'être retiré (demande du 24 décembre : le quartier général)
ANNONCES = {"lieu-quartier-general"}
SECTION = re.compile(r'<section class="view[^"]*" id="([^"]+)"[^>]*>.*?</section>\n?', re.S)
# le titre d'une licence et la grille de ses personnages, sur l'accueil
LICENCE = re.compile(r'<div class="lic"><a href="#([^"]+)">(?:(?!</div>).)*</div><div class="grid mid">(?:(?!<div|</div>).)*</div>', re.S)
# deux événements à la même minute, côte à côte
DUO = re.compile(r'<div class="duo([^"]*)">(<span class="min">[^<]*</span>)?<a href="#([^"]+)">(.*?)</a><a href="#([^"]+)">(.*?)</a></div>', re.S)
# un bouton, une tuile de personnage, un logo de lieu
LIEN = re.compile(r'<a class="(?:btn|tile|place-link)[^"]*" href="#([^"]+)"[^>]*>.*?</a>', re.S)
# un titre qui annonce un nombre, et la grille de personnages qu'il compte (« Personnages de cette voie (7) »)
COMPTE = re.compile(r'(<h3>[^<(]*\()(\d+)(\)</h3><div class="grid[^"]*">)((?:(?!</div>).)*)(?=</div>)', re.S)


def annonce(morceau):
    """Une page ou une tuile annoncée : sa mention WIP devient Coming soon, sa mise à jour reste à côté."""
    return morceau.replace('class="tag wip apres">WIP<', 'class="tag soon">Coming soon<').replace('class="wip apres">WIP<', 'class="soon">Coming soon<')


def sans_annonces(page):
    """La page sans ses pages et tuiles annoncées, pour vérifier le reste."""
    page = SECTION.sub(lambda m: "" if m.group(1) in ANNONCES else m.group(0), page)
    return LIEN.sub(lambda m: "" if m.group(1) in ANNONCES else m.group(0), page)


def public(page):
    """La page du site public : la page complète sans ce qui n'est pas dans la 1.0."""
    retirees = set()

    def section(m):
        assert "<section" not in m.group(0)[1:], m.group(1)
        if m.group(1) in ANNONCES:
            return annonce(m.group(0))
        h2 = re.search(r"<h2>.*?</h2>", m.group(0), re.S)
        if h2 and (SOON in h2.group(0) or APRES in h2.group(0)):
            retirees.add(m.group(1))
            return ""
        return m.group(0)

    def duo(m):
        cls, minute = m.group(1), m.group(2) or ""
        moities = [(m.group(3), m.group(4)), (m.group(5), m.group(6))]
        restent = [(i, texte) for i, texte in moities if i not in retirees]
        if len(restent) == 2:
            return m.group(0)
        # une seule : un bouton comme les autres, avec sa minute
        return "".join(f'<a class="btn{" timed" if "timed" in cls else ""}" href="#{i}">{minute}{texte}</a>' for i, texte in restent)

    page = SECTION.sub(section, page)
    assert retirees, "aucune page Coming soon : est-ce bien la page complète ?"
    page = LICENCE.sub(lambda m: "" if m.group(1) in retirees else m.group(0), page)
    page = DUO.sub(duo, page)
    page = LIEN.sub(lambda m: "" if m.group(1) in retirees else annonce(m.group(0)) if m.group(1) in ANNONCES else m.group(0), page)
    # le nombre annoncé au-dessus d'une grille suit les tuiles qu'il y reste
    page = COMPTE.sub(lambda m: f'{m.group(1)}{m.group(4).count("<a class=")}{m.group(3)}{m.group(4)}', page)
    # les titres restés sans rien dessous (« Même licence » d'un personnage dont les autres étaient tous à venir)
    page = re.sub(r'<h3>[^<]*</h3><div class="(?:grid|btns)[^"]*"></div>', "", page)
    verifier(page, retirees)
    return page


def verifier(page, retirees):
    """Rien de ce qui n'est pas dans la 1.0 ne reste : ni lien vers une page retirée, ni mention Coming soon, ni rien
    des pages du site complet (prive/site_complet.json)."""
    for i in sorted(retirees):
        k = page.find(f'href="#{i}"')
        assert k < 0, f"un lien vers #{i} reste : {page[max(0, k - 200):k + 100]}"
    reste = sans_annonces(page)
    for marque in (SOON, 'class="soon"', 'soon"', 'apres"', 'class="tag maj"', 'class="maj"'):
        k = reste.find(marque)
        assert k < 0, f"une mention Coming soon reste : {reste[max(0, k - 200):k + 100]}"
    for m in COMPTE.finditer(page):
        assert int(m.group(2)) == m.group(4).count("<a class="), f"un nombre ne suit pas sa grille : {m.group(0)[:120]}"
    vides = re.findall(r'<div class="(?:grid|btns|places)[^"]*"></div>|<div class="fmt">[^<]*</div>(?=<div class="fmt">|</div>)', page)
    assert not vides, f"des cases vides restent : {vides}"
    complet = ROOT / "prive" / "site_complet.json"
    if complet.exists():
        for p in json.loads(complet.read_text(encoding="utf-8"))["pages"]:
            for nom in {p["nom"], html.escape(p["nom"])}:
                # (un mot entier : un nom n'est pas cherché au milieu d'un mot plus long)
                assert not re.search(rf"(?<!\w){re.escape(nom)}(?!\w)", page), f"« {nom} », du site complet, est dans le site public"


def main():
    src = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "prive" / "site" / "page.html"
    page = public(src.read_text(encoding="utf-8"))
    sys.path.insert(0, str(ROOT / "tools"))
    import build_site
    build_site.ecrire(ROOT / "site", page)
    print(f"site/index.html : {len(page) // 1024} Ko, d'après {src}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
