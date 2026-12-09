#!/usr/bin/env python3
"""Les skins bleus des hologrammes (game/Holograms.java) : un par personnage, dans le pack complet.

Usage :  python3 tools/build_holo_skins.py [dossier] [--apercu dossier]

Sans dossier, l'outil lit les skins que le pack prive a deja : ceux des modeles articules,
resourcepack-prive/assets/crossfight/textures/item/pose/<personnage>.png (tools/add_skin.py --prive), sans leurs
variantes (_gris, _negatif). Un dossier de <personnage>.png (64x64) en ajoute ou en remplace.

L'hologramme d'un mort est un mannequin a son image. Le jeu ne sait ni teinter ni rendre transparent un skin signe
par Mojang ; mais un mannequin peut porter, a la place, une texture du pack (le "skin patch" de son profil), et
celle-la garde sa transparence. Pour chaque skin, l'outil en fait donc une version hologramme :

  - en bleu : la luminosite de chaque pixel, etiree sur tout le skin, choisit une teinte, du bleu franc au bleu
    tres clair (un hologramme eclaire, meme pour un skin sombre) ;
  - translucide ;
  - rayee : l'image est agrandie 4 fois (256x256) et une ligne sur quatre est plus sombre et plus transparente,
    comme les lignes d'une projection.

Il ecrit resourcepack-prive/assets/crossfight/textures/entity/holo/<personnage>.png (hors depot : ce sont des skins
fournis). tools/build_pack.py les declare au plugin ("holo.<personnage>" dans sounds.txt) : pour un skin sans
version hologramme, le mannequin garde le skin d'origine, en transparence. Ensuite : tools/build_pack.py, puis
recompiler. Tous les joueurs doivent avoir le pack complet : sans lui, la texture manque (damier noir et violet).

--apercu : ecrit dans ce dossier, pour chaque skin, l'image hologramme posee sur un fond sombre (agrandie).
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
TEXTURES = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures"
SOURCE = TEXTURES / "item" / "pose"
SORTIE = TEXTURES / "entity" / "holo"
VARIANTES = ("_gris", "_negatif")
FOIS = 4                                   # agrandissement : les rayures sont plus fines qu'un pixel de skin
SOMBRE, CLAIR = (14, 70, 200), (140, 225, 255)
ALPHA, ALPHA_RAIE = 205, 105               # opacite d'une ligne normale, et d'une raie (une ligne sur quatre)


def hologramme(skin: Image.Image) -> Image.Image:
    skin = skin.convert("RGBA")
    if skin.size != (64, 64):
        raise ValueError(f"skin de {skin.size[0]}x{skin.size[1]} : il faut 64x64")
    out = Image.new("RGBA", (64 * FOIS, 64 * FOIS))
    src, dst = skin.load(), out.load()
    # Un skin sombre donnerait un hologramme terne : la luminosite est etiree entre le plus sombre et le plus clair de
    # ses pixels (en laissant de cote les 2 % extremes), pour que chaque skin aille du bleu franc au bleu tres clair.
    lums = sorted(0.299 * r + 0.587 * g + 0.114 * b for r, g, b, a in (src[x, y] for y in range(64) for x in range(64)) if a)
    bas, haut = (lums[len(lums) // 50], lums[-1 - len(lums) // 50]) if lums else (0, 255)
    haut = max(haut, bas + 1)
    for y in range(64 * FOIS):
        raie = y % 4 == 3
        for x in range(64 * FOIS):
            r, g, b, a = src[x // FOIS, y // FOIS]
            if a == 0:
                continue
            lum = min(1.0, max(0.0, (0.299 * r + 0.587 * g + 0.114 * b - bas) / (haut - bas)))
            lum = lum ** 0.75 * (0.65 if raie else 1.0)
            dst[x, y] = tuple(round(SOMBRE[i] + (CLAIR[i] - SOMBRE[i]) * lum) for i in range(3)) + (
                (ALPHA_RAIE if raie else ALPHA) * a // 255,)
    return out


def main() -> int:
    args = [a for i, a in enumerate(sys.argv[1:], 1) if not a.startswith("--") and sys.argv[i - 1] != "--apercu"]
    dossier = Path(args[0]) if args else SOURCE
    if not dossier.is_dir():
        print(f"{dossier} : dossier introuvable\n{__doc__}")
        return 1
    apercu = Path(sys.argv[sys.argv.index("--apercu") + 1]) if "--apercu" in sys.argv else None
    SORTIE.mkdir(parents=True, exist_ok=True)
    if apercu:
        apercu.mkdir(parents=True, exist_ok=True)
    faits = []
    for png in sorted(dossier.glob("*.png")):
        nom = png.stem.lower()
        if nom.endswith(VARIANTES):
            continue
        try:
            image = hologramme(Image.open(png))
        except ValueError as e:
            print(f"{png.name} : {e}, laisse de cote")
            continue
        image.save(SORTIE / f"{nom}.png", optimize=True)
        faits.append(nom)
        if apercu:
            fond = Image.new("RGBA", image.size, (30, 26, 34, 255))
            fond.alpha_composite(image)
            fond.resize((512, 512), Image.NEAREST).save(apercu / f"{nom}.png")
    print(f"{len(faits)} skins d'hologramme -> {SORTIE.relative_to(ROOT)} : {' '.join(faits)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
