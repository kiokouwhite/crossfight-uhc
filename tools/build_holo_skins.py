#!/usr/bin/env python3
"""Les skins bleus des hologrammes (game/Holograms.java) : un par personnage, dans le pack complet.

Usage :  python3 tools/build_holo_skins.py <dossier> [--apercu image.png]
         le dossier contient <personnage>.png (64x64), les memes images que pour tools/sign_skins.py

L'hologramme d'un mort est un mannequin a son image. Le jeu ne sait ni teinter ni rendre transparent un skin signe
par Mojang ; mais un mannequin peut porter, a la place, une texture du pack (le "skin patch" de son profil), et
celle-la garde sa transparence. Pour chaque skin, l'outil en fait donc une version hologramme :

  - en bleu : la luminosite de chaque pixel choisit une teinte, du bleu nuit au bleu tres clair ;
  - translucide ;
  - rayee : l'image est agrandie 4 fois (256x256) et une ligne sur quatre est plus sombre et plus transparente,
    comme les lignes d'une projection.

Il ecrit resourcepack-prive/assets/crossfight/textures/entity/holo/<personnage>.png (hors depot : ce sont des skins
fournis) et la liste des personnages servis dans src/main/resources/holo_skins.txt, que le plugin lit : pour un
personnage absent de la liste, l'hologramme garde le skin d'origine, en transparence. Puis tools/build_pack.py et
recompiler. Tous les joueurs doivent avoir le pack complet : sans lui, la texture manque (damier noir et violet).
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SORTIE = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "textures" / "entity" / "holo"
LISTE = ROOT / "src" / "main" / "resources" / "holo_skins.txt"
FOIS = 4                                   # agrandissement : les rayures sont plus fines qu'un pixel de skin
SOMBRE, CLAIR = (8, 46, 120), (190, 240, 255)
ALPHA, ALPHA_RAIE = 205, 105               # opacite d'une ligne normale, et d'une raie (une ligne sur quatre)


def hologramme(skin: Image.Image) -> Image.Image:
    skin = skin.convert("RGBA")
    if skin.size != (64, 64):
        raise ValueError(f"skin de {skin.size[0]}x{skin.size[1]} : il faut 64x64")
    out = Image.new("RGBA", (64 * FOIS, 64 * FOIS))
    src, dst = skin.load(), out.load()
    for y in range(64 * FOIS):
        raie = y % 4 == 3
        for x in range(64 * FOIS):
            r, g, b, a = src[x // FOIS, y // FOIS]
            if a == 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255
            lum = lum ** 0.8 * (0.7 if raie else 1.0)
            dst[x, y] = tuple(round(SOMBRE[i] + (CLAIR[i] - SOMBRE[i]) * lum) for i in range(3)) + (
                (ALPHA_RAIE if raie else ALPHA) * a // 255,)
    return out


def main() -> int:
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    if len(args) < 1 or not Path(args[0]).is_dir():
        print(__doc__)
        return 1
    apercu = sys.argv[sys.argv.index("--apercu") + 1] if "--apercu" in sys.argv else None
    SORTIE.mkdir(parents=True, exist_ok=True)
    faits = []
    for png in sorted(Path(args[0]).glob("*.png")):
        try:
            image = hologramme(Image.open(png))
        except ValueError as e:
            print(f"{png.name} : {e}, laisse de cote")
            continue
        image.save(SORTIE / f"{png.stem.lower()}.png", optimize=True)
        faits.append(png.stem.lower())
        if apercu and len(faits) == 1:
            fond = Image.new("RGBA", image.size, (30, 26, 34, 255))
            fond.alpha_composite(image)
            fond.resize((512, 512), Image.NEAREST).save(apercu)
    tous = sorted(set(faits) | {p.stem for p in SORTIE.glob("*.png")})
    LISTE.write_text("# Les personnages qui ont un skin d'hologramme dans le pack complet (tools/build_holo_skins.py)\n"
                     + "".join(t + "\n" for t in tous), encoding="utf-8")
    print(f"{len(faits)} skins -> {SORTIE.relative_to(ROOT)}, liste dans {LISTE.relative_to(ROOT)} ({len(tous)} personnages)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
