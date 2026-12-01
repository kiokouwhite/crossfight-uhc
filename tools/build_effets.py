#!/usr/bin/env python3
"""Les icones des effets (Force, Vitesse...) a ecrire a droite du nom des joueurs, avec leur niveau en chiffres romains.

Usage :  python3 tools/build_effets.py [--apercu image.png]

Les dessins viennent des packs d'icones achetes (prive/icones/, jamais versionnes), par les memes recettes que
tools/build_icones.py. Pour chaque effet, cinq images : le dessin seul (niveau I), puis le dessin avec II, III, IV ou V
en bas a droite. Ecrit, dans resourcepack-prive/assets/crossfight/ : font/effets.json et textures/font/effet/*.png. Le
glyphe d'un effet est 0xE300 + 8 x (son rang ci-dessous) + (son niveau - 1) : util/EffectTags.java a la meme liste.
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_icones  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / "resourcepack-prive" / "assets" / "crossfight"
# Dans cet ordre : EffectTags.ORDER.
EFFECTS = [("force", "Warrior 31 feu"), ("vitesse", "Rogue 3 bleu"), ("resistance", "Warrior 27 acier"), ("regeneration", "Acolyte 3 cramoisi"),
           ("absorption", "Acolyte 1 or"), ("poison", "Rogue 2 vert"), ("lenteur", "Wizard 13 gris"), ("faiblesse", "Rogue 11 gris"),
           ("wither", "Wizard 11 gris"), ("surbrillance", "Acolyte 25 or")]
ROMAN = ["", "II", "III", "IV", "V"]
# Les chiffres, en points de 3 x 5 (I et V).
SHAPES = {"I": ["#", "#", "#", "#", "#"], "V": ["#.#", "#.#", "#.#", "#.#", ".#."]}


def numeral(text: str, scale: int) -> Image.Image:
    """Un chiffre romain en gros points blancs, cerne de noir."""
    width = sum(len(SHAPES[c][0]) + 1 for c in text) - 1
    im = Image.new("RGBA", ((width + 2) * scale, 7 * scale), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for colour, grow in (((0, 0, 0, 255), 1), ((255, 255, 255, 255), 0)):
        x = 1
        for c in text:
            for y, row in enumerate(SHAPES[c]):
                for dx, cell in enumerate(row):
                    if cell == "#":
                        d.rectangle([(x + dx) * scale - grow * scale, (y + 1) * scale - grow * scale, (x + dx + 1) * scale - 1 + grow * scale, (y + 2) * scale - 1 + grow * scale], fill=colour)
            x += len(SHAPES[c][0]) + 1
    return im


def main() -> int:
    if not build_icones.PACKS.is_dir():
        print("packs d'icones absents (prive/icones/) : rien a faire")
        return 0
    out = BASE / "textures" / "font" / "effet"
    out.mkdir(parents=True, exist_ok=True)
    for old in out.glob("*.png"):
        old.unlink()
    providers, sheet = [], []
    for rank, (name, recipe) in enumerate(EFFECTS):
        base = build_icones.icon(recipe).convert("RGBA").resize((64, 64), Image.NEAREST)
        for level, text in enumerate(ROMAN):
            im = base.copy()
            if text:
                mark = numeral(text, 4)
                im.alpha_composite(mark, (64 - mark.width, 64 - mark.height))
            im.save(out / f"{name}_{level + 1}.png")
            sheet.append(im)
            providers.append({"type": "bitmap", "file": f"crossfight:font/effet/{name}_{level + 1}.png", "height": 9, "ascent": 8, "chars": [chr(0xE300 + 8 * rank + level)]})
    (BASE / "font").mkdir(parents=True, exist_ok=True)
    (BASE / "font" / "effets.json").write_text(json.dumps({"providers": providers}, ensure_ascii=True), encoding="utf-8")
    if "--apercu" in sys.argv:
        big = Image.new("RGBA", (5 * 70, len(EFFECTS) * 70), (40, 40, 50, 255))
        for k, im in enumerate(sheet):
            big.alpha_composite(im, ((k % 5) * 70 + 3, (k // 5) * 70 + 3))
        big.save(sys.argv[sys.argv.index("--apercu") + 1])
    print(len(providers), "icones d'effet")
    return 0


if __name__ == "__main__":
    sys.exit(main())
