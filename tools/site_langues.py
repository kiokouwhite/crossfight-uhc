#!/usr/bin/env python3
"""Le site en trois langues : le sélecteur FR / EN / ES de l'en-tête et les fichiers de traduction.

Usage :  python3 tools/site_langues.py            (à relancer après toute régénération du site)

Le site reste écrit en français. Le sélecteur (tools/site_langues/selecteur.html) relève les « unités » de texte de
la page (tools/site_langues/unites.js : un élément qui ne contient que du texte et des balises en ligne, ou un nœud
de texte isolé), calcule la clé de chacune (FNV-1a sur son HTML) et la remplace par la traduction de même clé ; une
unité sans traduction reste en français.
  tools/site_langues/traductions.json   {texte français: {"en": ..., "es": ...}} pour le site public
  prive/site_langues.json               de même pour ce que seul le site complet contient (jamais dans le dépôt)
  -> site/lang-en.json, site/lang-es.json   {clé: traduction}, chargés à la demande par le site public
  -> le sélecteur greffé avant </body> dans site/ et prive/site/ ; les pages du site complet portent en plus leurs
     traductions privées dans la page elle-même, qui n'est mise en ligne que chiffrée.
Les textes neufs à traduire : node tools/site_langues/manquants.js (il faut Playwright).
"""
import hashlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DIR = ROOT / "tools" / "site_langues"
PUBLIC = DIR / "traductions.json"
PRIVE = ROOT / "prive" / "site_langues.json"
BLOC = re.compile(r"<!--cf-lang-->.*?<!--/cf-lang-->\n?", re.S)
LANGUES = ("en", "es")


def cle(texte):
    """La clé d'une unité : FNV-1a 32 bits sur ses unités UTF-16, en base 36 (comme cfKey dans unites.js)."""
    h = 0x811C9DC5
    b = texte.encode("utf-16-le")
    for i in range(0, len(b), 2):
        h = ((h ^ (b[i] | b[i + 1] << 8)) * 0x01000193) & 0xFFFFFFFF
    chiffres, s = "0123456789abcdefghijklmnopqrstuvwxyz", ""
    while True:
        h, r = divmod(h, 36)
        s = chiffres[r] + s
        if not h:
            return s


def table(source, langue):
    return {cle(fr): t[langue] for fr, t in source.items() if t.get(langue) and t[langue] != fr}


def main():
    public = json.loads(PUBLIC.read_text(encoding="utf-8"))
    prive = json.loads(PRIVE.read_text(encoding="utf-8")) if PRIVE.exists() else {}
    version = hashlib.sha1()
    for langue in LANGUES:
        texte = json.dumps(table(public, langue), ensure_ascii=False, separators=(",", ":"), sort_keys=True)
        (ROOT / "site" / f"lang-{langue}.json").write_text(texte, encoding="utf-8")
        version.update(texte.encode("utf-8"))
        print(f"site/lang-{langue}.json : {len(table(public, langue))} textes, {len(texte) // 1024} Ko")
    bloc = (DIR / "selecteur.html").read_text(encoding="utf-8").strip()
    bloc = bloc.replace("/*UNITES*/", (DIR / "unites.js").read_text(encoding="utf-8").strip()).replace("/*VERSION*/", version.hexdigest()[:10])
    plus = json.dumps({langue: table(prive, langue) for langue in LANGUES}, ensure_ascii=False, separators=(",", ":"), sort_keys=True).replace("</", "<\\/")
    for dossier, prive_ici in (("site", False), ("prive/site", True)):
        for nom in ("index.html", "page.html"):
            f = ROOT / dossier / nom
            if not f.exists():
                continue
            page = BLOC.sub("", f.read_text(encoding="utf-8"))
            # page.html est la page seule, sans </body> : le bloc va à la fin
            assert page.count("</body>") == (1 if nom == "index.html" else 0), f
            ajout = bloc
            if prive_ici:
                ajout = ajout.replace("<!--cf-lang-->", f'<!--cf-lang--><script id="cf-lang-plus" type="application/json">{plus}</script>', 1)
            f.write_text(page.replace("</body>", ajout + "\n</body>") if nom == "index.html" else page.rstrip("\n") + "\n" + ajout + "\n", encoding="utf-8")
    print("sélecteur greffé ; relancer tools/site_chiffre.py pour le site complet")


if __name__ == "__main__":
    main()
