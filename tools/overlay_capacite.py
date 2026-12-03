#!/usr/bin/env python3
"""L'overlay d'une capacite, pour presenter une video de jeu : une fenetre 16:9 transparente ou poser la video, dans le
style du HUD de Crossfight.

Usage : python3 tools/overlay_capacite.py <personnage> <capacite> <dossier> [--description "..."] [--apercu image]
        python3 tools/overlay_capacite.py <personnage>          (la liste de ses capacites)

<capacite> : l'identifiant du guide (marth_contre), sans le prefixe du personnage (contre), ou son numero dans la liste.

Ecrit <dossier>/<personnage>_<capacite>.png (1920x1080, la fenetre FENETRE transparente : poser la video dessous, a
cette place) et <dossier>/<personnage>_<capacite>_apercu.png (la meme, une image de jeu dans la fenetre).

  - Le fond : le mur a losanges de l'ecran de selection, le portail des cartes a la couleur du personnage par-dessus.
  - Le cadre du pack d'interface (celui des cartes) autour de la fenetre.
  - En haut, deux cartouches du HUD : le type de la capacite (Actif, Passif, Ultime) a la couleur du personnage, puis
    son nom.
  - A gauche, le logo, puis le signe de la voie du personnage et son nom a la verticale, centres en hauteur ; a droite,
    son illustration, cadree de pres sur son visage.
  - En bas, l'icone de la capacite et sa description, dans des boites du pack (police de texte du HUD). Le
    guide (tools/guide_capacites.json) est ecrit sans accents : la description vient de tools/descriptions.txt quand la
    capacite y est (accentuee), sinon du guide ; --description donne un autre texte.

Nom et couleur : resourcepack/selection.txt ; voie et cadrage : resourcepack/selection_cartes.txt ; capacites :
tools/guide_capacites.json ; illustration, signe de la voie, icones, cadres et polices : prives (jamais versionnes).
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

W, H = 1920, 1080
FENETRE = (252, 120, 1344, 756)    # la video : x, y, largeur, hauteur (16:9)
K_CADRE, K_UI, K_BOITE, K_NOM = 4, 4, 3, 8   # un pixel du pack = 4 (cadre, cartouches), 3 (boites du bas) ou 8 (nom)
TEXTE = 1.2                         # la description, 20 % plus grande que les pixels des boites (un pixel = 3,6)
ESTOMPE = 260                       # la largeur (pixels) sur laquelle ce qui depasse du cadre s'efface
FOND_BOITE, FOND_CARTOUCHE = (163, 167, 194), (76, 104, 133)   # le fond clair des boites et des cartouches du pack


def option(argv, name, default):
    return argv[argv.index(name) + 1] if name in argv else default


def capacites(cid):
    """Le personnage du guide et ses capacites, plus ses variantes (tools/variantes.txt : "<id>\t<capacite de base>\t<nom>"
    par ligne ; une variante reprend le type, l'icone et l'arme de sa capacite de base, avec son nom a elle)."""
    for lic in json.loads((ROOT / "tools" / "guide_capacites.json").read_text(encoding="utf-8")):
        for ch in lic.get("characters", []):
            if ch["id"] == cid:
                ch = dict(ch, abilities=list(ch["abilities"]))
                f = ROOT / "tools" / "variantes.txt"
                for line in (f.read_text(encoding="utf-8").splitlines() if f.exists() else []):
                    t = line.split("\t")
                    if len(t) == 3 and not line.startswith("#") and t[0].startswith(cid + "_"):
                        base = next((a for a in ch["abilities"] if a["id"] == t[1]), None)
                        if base:
                            ch["abilities"].append(dict(base, id=t[0], name=t[2], description=""))
                # Les ultimes en duo (RWBY) et les Synergies de sa licence ou il figure : une capacite de plus chacun, avec
                # son icone (icone/<id>.png) et le type "Ultime en duo" ou "Synergie".
                for duo in lic.get("duos", []):
                    if cid in (duo["a"], duo["b"]):
                        ch["abilities"].append(dict(id=duo["id"], name=duo["name"], description=duo["description"],
                                                    type="Synergie" if duo["id"].startswith("syn_") else "Ultime en duo",
                                                    weapon=False, item=True, cooldown=0, icon=""))
                return ch
    sys.exit("Personnage inconnu du guide : " + cid)


def descriptions():
    """Les descriptions accentuees (tools/descriptions.txt : "<id>\t<texte>" par ligne ; \\n dans le texte : un retour
    a la ligne)."""
    f = ROOT / "tools" / "descriptions.txt"
    out = {}
    if f.exists():
        for line in f.read_text(encoding="utf-8").splitlines():
            if "\t" in line and not line.startswith("#"):
                k, v = line.split("\t", 1)
                out[k.strip()] = v.strip().replace("\\n", "\n")
    return out


def gros(img, k):
    """L'image agrandie k fois en gros pixels. Pour un k fractionnaire (3,6), chaque pixel fait k pixels, ses bords
    adoucis (agrandie dix fois plus, puis reduite)."""
    if float(k).is_integer():
        k = int(k)
        return img.resize((img.width * k, img.height * k), Image.NEAREST)
    fin = img.resize((round(img.width * k * 10), round(img.height * k * 10)), Image.NEAREST)
    return fin.resize((round(img.width * k), round(img.height * k)), Image.BOX)


def texte_pixel(text, police, taille, couleur, ombre, k):
    """Un texte d'une ligne dans une police en pixels du HUD, son ombre un pixel plus bas, agrandi k fois."""
    font = ImageFont.truetype(str(police), taille)
    im = Image.new("RGBA", (int(font.getlength(text)) + 8, taille * 2), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    d.text((2, 3), text, font=font, fill=ombre + (255,))
    d.text((2, 2), text, font=font, fill=couleur + (255,))
    return gros(im.crop(im.getbbox()), k)


def paragraphe(text, police, taille, largeur, interligne, couleur, ombre, k, justifie=False):
    """Un paragraphe coupe en lignes de largeur pixels d'image au plus, centrees, agrandi k fois. Un retour a la ligne
    du texte force une nouvelle ligne. justifie : les lignes vont d'un bord a l'autre (les mots ecartes), sauf la derniere
    de chaque paragraphe, calee a gauche."""
    font = ImageFont.truetype(str(police), taille)
    lignes, pleines = [], set()
    for morceau in text.split("\n"):
        # Pas de coupure avant « : », « % », « », « ! », « ? », « ; », ni apres « : ces signes restent avec leur mot.
        mots = []
        for mot in morceau.split():
            if mots and (mot[0] in ":%»!?;" or mots[-1].endswith("«")):
                mots[-1] += " " + mot
            else:
                mots.append(mot)
        ligne = ""
        for mot in mots:
            essai = (ligne + " " + mot).strip()
            if font.getlength(essai) * k <= largeur or not ligne:
                ligne = essai
            else:
                lignes.append(ligne)
                pleines.add(len(lignes) - 1)
                ligne = mot
        lignes.append(ligne)
    lw = max(int(font.getlength(l)) for l in lignes) + 4
    if justifie:
        lw = max(lw, int(largeur / k))
    im = Image.new("RGBA", (lw, interligne * len(lignes) + 4), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.fontmode = "1"
    for i, l in enumerate(lignes):
        if justifie:
            # Les mots repartis sur toute la largeur (au pixel), sauf sur la derniere ligne d'un paragraphe.
            mots = l.split(" ")
            libre = lw - 2 - sum(font.getlength(m) for m in mots)
            pas = libre / (len(mots) - 1) if i in pleines and len(mots) > 1 else font.getlength(" ")
            x = 1.0
            for m in mots:
                d.text((round(x), i * interligne + 1), m, font=font, fill=ombre + (255,))
                d.text((round(x), i * interligne), m, font=font, fill=couleur + (255,))
                x += font.getlength(m) + pas
            continue
        x = (lw - font.getlength(l)) / 2
        d.text((x, i * interligne + 1), l, font=font, fill=ombre + (255,))
        d.text((x, i * interligne), l, font=font, fill=couleur + (255,))
    if justifie:
        box = im.getbbox()
        return gros(im.crop((0, box[1], lw, box[3])), k)
    return gros(im.crop(im.getbbox()), k)


def recolore(img, de, vers):
    """Les pixels de la couleur de (le fond d'un cartouche) passent a la couleur vers."""
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            if px[x, y][:3] == de and px[x, y][3]:
                px[x, y] = vers + (px[x, y][3],)
    return out


def lueur(img, couleur, rayon):
    """Une lueur floutee de la couleur donnee, de la forme de l'image (a poser dessous)."""
    halo = Image.new("RGBA", (img.width + 4 * rayon, img.height + 4 * rayon), couleur + (0,))
    masque = Image.new("L", halo.size, 0)
    masque.paste(img.getchannel("A"), (2 * rayon, 2 * rayon))
    halo.putalpha(masque.filter(ImageFilter.GaussianBlur(rayon)))
    return halo


def capacite(ch, cid, cle):
    """La capacite designee par son identifiant (marth_contre), sans le prefixe (contre) ou son numero."""
    return next((a for n, a in enumerate(ch["abilities"]) if cle in (a["id"], a["id"].removeprefix(cid + "_"), str(n))), None)


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 1
    cid = sys.argv[1]
    ch = capacites(cid)
    if len(sys.argv) < 4:
        for n, a in enumerate(ch["abilities"]):
            print(f"{n}  {a['id']:28} {a['type']:8} {a['name']}")
        return 0
    cle, out = sys.argv[2], Path(sys.argv[3]).resolve()
    a = capacite(ch, cid, cle)
    if a is None:
        sys.exit(f"Capacite inconnue : {cle} (python3 tools/overlay_capacite.py {cid} pour la liste)")
    description = option(sys.argv, "--description", descriptions().get(a["id"], a["description"]))
    out.mkdir(parents=True, exist_ok=True)
    img, elements = composer(cid, a, description)
    for nom, el, x, y in elements:
        img.alpha_composite(el, (x, y))
    fx0, fy0, fw, fh = FENETRE
    base = f"{cid}_{a['id'].removeprefix(cid + '_')}"
    img.save(out / f"{base}.png", optimize=True)
    apercu(img, option(sys.argv, "--apercu", str(ROOT / "prive" / "skins" / f"{cid}_en_jeu.png"))).save(out / f"{base}_apercu.png", optimize=True)
    print(out / f"{base}.png")
    print(f"fenetre de la video : x={fx0} y={fy0}, {fw}x{fh}")


def apercu(img, source):
    """L'overlay avec une image de jeu dans la fenetre (RGB)."""
    fx0, fy0, fw, fh = FENETRE
    fond = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    if Path(source).exists():
        fond.alpha_composite(dans_fenetre(Image.open(source)), (fx0, fy0))
    fond.alpha_composite(img)
    return fond.convert("RGB")


def dans_fenetre(jeu):
    """Une image de jeu recadree a la taille de la fenetre (en la remplissant)."""
    fx0, fy0, fw, fh = FENETRE
    jeu = jeu.convert("RGBA")
    k = max(fw / jeu.width, fh / jeu.height)
    jeu = jeu.resize((math.ceil(jeu.width * k), math.ceil(jeu.height * k)), Image.LANCZOS)
    return jeu.crop(((jeu.width - fw) // 2, (jeu.height - fh) // 2, (jeu.width - fw) // 2 + fw, (jeu.height - fh) // 2 + fh))


def composer(cid, a, description):
    """L'overlay d'une capacite en deux parts : la base (tout ce qui ne change pas d'une capacite a l'autre du meme
    personnage : le fond, l'illustration, le cadre, le nom vertical, le logo, les boites vides ; la fenetre transparente)
    et les elements propres a la capacite, [(nom, image, x, y)] dans l'ordre ou les poser : le type, le nom, l'icone
    (ou, sans icone, le signe de la voie), la description."""
    import build_selection as bs
    import presentation_perso as pp
    from build_menu_franuka import nine, wide
    name, color = {i: (n, c) for i, n, c in bs.roster()}[cid]
    rgb = bs.hexrgb(color)
    fx0, fy0, fw, fh = FENETRE

    # Le fond : le mur a losanges, le portail des cartes a la couleur du personnage par-dessus, son coeur a droite.
    img = bs.backdrop((W, H)).convert("RGBA")
    sheet, _ = bs.portal(W // 8, H // 8, (W / 8 * 0.86, H / 8 * 0.42), card=False)
    portail = ImageChops.multiply(sheet.crop((0, 0, W // 8, H // 8)), Image.new("RGBA", (W // 8, H // 8), rgb + (255,)))
    portail = portail.resize((W, H), Image.NEAREST)
    portail.putalpha(110)
    img.alpha_composite(portail)

    # L'illustration, a droite : le visage dans la marge, le buste devant le bord du cadre.
    art_src = next(iter(sorted((ROOT / "resourcepack-prive" / "selection" / "art").glob(cid + ".*"))), None)
    voie, cadrage = bs.framings().get(cid, (None, None))
    art_layer = None
    if art_src:
        art = bs.load(art_src)
        vx, vy, zoom = cadrage or bs.auto_framing(art)
        s = zoom * 1.5 * H / art.height
        a_img = art.resize((round(art.width * s), round(art.height * s)), Image.LANCZOS)
        art_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        art_layer.alpha_composite(a_img, (round(1795 - vx * a_img.width), round(205 - vy * a_img.height)))

    # Le cadre du pack autour de la fenetre (son interieur, a l'echelle, tombe pile sur la fenetre).
    lw, lh = fw // K_CADRE, fh // K_CADRE
    essai = bs.ui_frame(lw, lh)
    rangee = [essai.getpixel((x, lh // 2))[3] for x in range(lw)]
    marge = next(x for x, al in enumerate(rangee) if al)
    dedans = next(x for x in range(marge, lw) if not rangee[x])
    cadre = gros(bs.ui_frame(lw + 2 * dedans, lh + 2 * dedans), K_CADRE)
    cx0, cy0 = fx0 - dedans * K_CADRE, fy0 - dedans * K_CADRE
    bord = (dedans - marge) * K_CADRE                     # l'epaisseur visible du cadre
    img.alpha_composite(lueur(cadre, rgb, 18), (cx0 - 36, cy0 - 36))
    if art_layer:
        # L'illustration reste entiere dans la marge de droite ; seul ce qui depasse a gauche du cadre (le flanc, sous le
        # cadre et sous les boites) s'efface petit a petit.
        bord_droit = fx0 + fw + bord
        degrade = Image.linear_gradient("L").rotate(90).resize((ESTOMPE, H))      # 0 a gauche, 255 a droite
        masque = Image.new("L", (W, H), 255)
        masque.paste(Image.new("L", (bord_droit - ESTOMPE, H), 0), (0, 0))
        masque.paste(degrade, (bord_droit - ESTOMPE, 0))
        art_layer.putalpha(ImageChops.multiply(art_layer.getchannel("A"), masque))
        img.alpha_composite(art_layer)
    img.alpha_composite(cadre, (cx0, cy0))

    # A gauche : le signe de la voie au-dessus du nom a la verticale, le tout centre en hauteur.
    signe = None
    if voie:
        src = next(iter(sorted((ROOT / "resourcepack-prive" / "selection" / "voie").glob(voie + ".*"))), None)
        if src:
            signe = pp.signe_voie(src).resize((256, 256), Image.LANCZOS)
    nom = texte_pixel(name.upper(), bs.UI_TITLE, 17, bs.CREAM, rgb, K_NOM).rotate(90, expand=True)
    ecart = 44
    haut_groupe = nom.height + ((132 + ecart) if signe else 0)
    gy, colonne = round(H / 2 - haut_groupe / 2), 126
    if signe:
        petit = signe.resize((132, 132), Image.LANCZOS)
        img.alpha_composite(lueur(petit, rgb, 14), (colonne - petit.width // 2 - 28, gy - 28))
        img.alpha_composite(petit, (colonne - petit.width // 2, gy))
        gy += petit.height + ecart
    img.alpha_composite(lueur(nom, bs.NAVY_DARK, 10), (colonne - nom.width // 2 - 20, gy - 20))
    img.alpha_composite(nom, (colonne - nom.width // 2, gy))

    # En haut, au-dessus du cadre : le type (a la couleur du personnage), puis le nom.
    banniere = bs.ui_sprite("Title banners", "BannerMedium_01B")
    # Le nom : accentue s'il est dans tools/descriptions.txt (<id>.nom), sinon celui du guide (sans accents).
    nom_cap = descriptions().get(a["id"] + ".nom", a["name"]).upper()
    # Les deux cartouches, centres sur la fenetre, ne doivent pas atteindre le logo (a gauche) : un nom trop long les
    # fait passer en plus petits pixels (x3, puis x2).
    for k in (K_UI, 3, 2):
        milieu = pp.interieur(bs, "BannerMedium_01B", k)
        # Le type : ARME pour la capacite de l'arme, sinon celui du guide (Actif, Passif, Ultime).
        typ, typ_m = ligne_hud("ARME" if a.get("weapon") else a["type"].upper(), k, bs, pp)
        cap, cap_m = ligne_hud(nom_cap, k, bs, pp)
        t1 = gros(recolore(wide(banniere, max(48, math.ceil((typ.width / k + 36) / 16) * 16)), FOND_CARTOUCHE, rgb), k)
        t2 = gros(wide(banniere, max(48, math.ceil((cap.width / k + 36) / 16) * 16)), k)
        chevauche = 6 * k
        total = t1.width + t2.width - chevauche
        x = round(fx0 + fw / 2 - total / 2)
        if x >= 236:
            break
    # Le bas visible des cartouches (rangee 24 de la banniere) mord un peu sur le cadre, sans toucher la fenetre.
    ty = fy0 - bord + 14 - 24 * k
    centre_y = ty + milieu
    elements = []
    for cle, plaque, texte, tm, px in (("type", t1, typ, typ_m, x), ("nom", t2, cap, cap_m, x + t1.width - chevauche)):
        el = lueur(plaque, bs.NAVY_DARK, 8)
        el.alpha_composite(plaque, (16, 16))
        el.alpha_composite(texte, (round(16 + plaque.width / 2 - texte.width / 2), round(16 + milieu - tm)))
        elements.append((cle, el, px - 16, ty - 16))

    # En bas, sous le cadre : l'icone de la capacite, puis sa description, dans des boites du pack au fond bleu nuit.
    boite_px = bs.ui_sprite("Background boxes", "BGbox_01B")
    bm = next(y for y in range(boite_px.height) if boite_px.getpixel((24, y))[3])   # la marge transparente des boites
    haut_vis = fy0 + fh + bord + 14                                               # le haut visible des boites
    bh = (H - 10 - haut_vis) // K_BOITE + 2 * bm
    by = haut_vis - bm * K_BOITE
    cy_b = by + bh * K_BOITE / 2
    icone_src = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "item" / "icone" / (a["id"] + ".png")
    # Une boite carree (toujours la, pour que la base serve a toutes les capacites), l'icone en gros pixels au milieu
    # (la plus grande taille entiere qui y tient) ; sans icone, le signe de la voie.
    boite_i = gros(recolore(nine(boite_px, bh, bh), FOND_BOITE, bs.NAVY), K_BOITE)
    img.alpha_composite(lueur(boite_i, bs.NAVY_DARK, 8), (fx0 - bm * K_BOITE - 16, by - 16))
    img.alpha_composite(boite_i, (fx0 - bm * K_BOITE, by))
    place = (bh - 2 * bm - 10) * K_BOITE
    if icone_src.exists():
        ic = Image.open(icone_src).convert("RGBA")
        ic = gros(ic, max(1, place // ic.height))
    else:
        ic = signe.resize((round(place * 0.9), round(place * 0.9)), Image.LANCZOS) if signe else None
    if ic:
        el = lueur(ic, rgb, 10)
        el.alpha_composite(ic, (20, 20))
        elements.append(("icone", el, round(fx0 - bm * K_BOITE + boite_i.width / 2 - ic.width / 2) - 20, round(cy_b - ic.height / 2) - 20))
    dx = fx0 + boite_i.width - 2 * bm * K_BOITE + 16
    boite_d = gros(recolore(nine(boite_px, (fx0 + fw - dx) // K_BOITE + 2 * bm, bh), FOND_BOITE, bs.NAVY), K_BOITE)
    img.alpha_composite(lueur(boite_d, bs.NAVY_DARK, 8), (dx - bm * K_BOITE - 16, by - 16))
    img.alpha_composite(boite_d, (dx - bm * K_BOITE, by))
    # La description : TEXTE fois plus grande que les pixels des boites (x3,6) si elle tient, sinon x3, puis plus petite.
    # (une vraie marge autour du texte : 16 pixels du pack de chaque cote, 10 en haut et en bas)
    interieur_l = boite_d.width - 2 * (bm + 16) * K_BOITE
    interieur_h = boite_d.height - 2 * (bm + 10) * K_BOITE
    for k in (K_BOITE * TEXTE, K_BOITE, 2 * TEXTE, 2):
        desc = paragraphe(description, bs.UI_TEXT, 12, interieur_l, 11, bs.CREAM, bs.NAVY_DARK, k)
        if desc.height <= interieur_h:
            break
    elements.append(("description", desc, round(dx - bm * K_BOITE + boite_d.width / 2 - desc.width / 2), round(cy_b - desc.height / 2)))

    # Le logo (un SVG), rendu par Chromium, en haut a gauche.
    logo = logo_png(200)
    if logo:
        img.alpha_composite(logo, (24, 18))

    # La fenetre de la video : transparente, dans la base comme dans les elements (les lueurs des cartouches y debordent).
    img.paste(Image.new("RGBA", (fw, fh), (0, 0, 0, 0)), (fx0, fy0))
    for i, (cle, el, x, y) in enumerate(elements):
        el = el.copy()
        el.paste(Image.new("RGBA", (fw, fh), (0, 0, 0, 0)), (fx0 - x, fy0 - y))
        elements[i] = (cle, el, x, y)
    return img, elements


def ligne_hud(text, k, bs, pp):
    """Une ligne dans la police de titre du HUD (creme, son ombre dessous), et le milieu du corps des capitales."""
    morceaux, w, h, m = pp.lettres(text, bs.UI_TITLE, 17, k, bs)
    im = Image.new("RGBA", (w + 2 * k, h), (0, 0, 0, 0))
    for x, piece in morceaux:
        im.alpha_composite(piece, (x, 0))
    return im, m


def logo_png(largeur):
    """Le logo Crossfight UHC (tools/logo/crossfight_uhc.svg) en PNG transparent, rendu par Chromium."""
    import subprocess
    import tempfile
    svg = ROOT / "tools" / "logo" / "crossfight_uhc.svg"
    with tempfile.TemporaryDirectory() as tmp:
        png, page = Path(tmp) / "logo.png", Path(tmp) / "logo.html"
        page.write_text(f'<style>html,body{{margin:0;background:transparent}}</style><img id="l" src="file://{svg}" style="width:{largeur}px">')
        script = f"""
const {{ chromium }} = require('playwright');
(async () => {{
  const b = await chromium.launch();
  const p = await b.newPage({{ viewport: {{ width: {largeur + 20}, height: {largeur + 20} }} }});
  await p.goto('file://{page}');
  await p.waitForTimeout(200);
  await (await p.$('#l')).screenshot({{ path: '{png}', omitBackground: true }});
  await b.close();
}})();"""
        r = subprocess.run(["node", "-e", script], cwd="/tmp", capture_output=True, text=True)
        if r.returncode or not png.exists():
            print("logo non rendu :", r.stderr[-300:])
            return None
        return Image.open(png).convert("RGBA")


if __name__ == "__main__":
    sys.exit(main())
