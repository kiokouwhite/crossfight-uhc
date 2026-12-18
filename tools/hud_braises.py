#!/usr/bin/env python3
"""Les braises de la vie des custom HUD en GIF, dessinées comme le client (tools/hud_apercu.py) : une image par tick.

Usage :  python3 tools/hud_braises.py <dossier de sortie> [--zoom 3]

Lance hud/HudCompose en mode « braises » (le plugin doit être compilé : ./gradlew build), dessine chaque image sur le
fond vert de l'aperçu et la barre d'objets du pack du HUD, ne garde que le coin de la vie, et écrit un GIF par HUD et
par scène (hudN_braise.gif, hudN_melange.gif, et pour le HUD 2 hud2_absorption.gif et hud2_vie_basse.gif), 20 images par seconde comme les ticks du
serveur.
"""
import subprocess
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import hud_apercu as A  # noqa: E402

ROOT = A.ROOT
# Le coin de la vie, en pixels d'interface depuis le milieu du bas de l'écran : x0, x1, y0, y1.
CADRES = {1: (-95, 25, 22, 92), 2: (-126, 16, 0, 64)}


def main() -> int:
    sortie = Path(sys.argv[1])
    sortie.mkdir(parents=True, exist_ok=True)
    zoom = int(sys.argv[sys.argv.index("--zoom") + 1]) if "--zoom" in sys.argv else 3
    texte = subprocess.run(["java", "-cp", str(ROOT / "build/classes/java/main"), "com.kiokouwhite.crossfight.hud.HudCompose",
                            str(ROOT / "src/main/resources/hud.txt"), str(ROOT / "src/main/resources/hud_largeurs.txt"), "braises"],
                           check=True, capture_output=True, text=True).stdout
    barres = {n: A.hotbar(n) for n in (1, 2)}
    gifs = {}
    for ligne in texte.splitlines():
        if not ligne.strip():
            continue
        champs = ligne.split("\t")
        morceaux = [(champs[i], [int(c, 16) for c in champs[i + 1].split(",") if c]) for i in range(1, len(champs) - 1, 2)]
        n = A.numero(morceaux)
        im, _, inconnus = A.rendu(morceaux, haut=A.hauteur(n))
        assert inconnus == 0, champs[0]
        fond = Image.new("RGBA", im.size, (74, 110, 70, 255))
        barre = barres[n]
        if barre is not None:
            fond.alpha_composite(barre, ((fond.width - barre.width) // 2, fond.height - barre.height))
        fond.alpha_composite(im)
        x0, x1, y0, y1 = CADRES[n]
        demi, haut = fond.width // (2 * A.r), fond.height // A.r
        coin = fond.crop(((x0 + demi) * A.r, (haut - y1) * A.r, (x1 + demi) * A.r, (haut - y0) * A.r))
        coin = coin.resize((coin.width * zoom // A.r, coin.height * zoom // A.r), Image.NEAREST)        # zoom pixels par pixel d'interface
        gifs.setdefault(champs[0].rsplit("_", 1)[0], []).append(coin.convert("RGB"))
    for nom, images in gifs.items():
        images[0].save(sortie / f"{nom}.gif", save_all=True, append_images=images[1:], duration=50, loop=0)
        print(f"{nom}.gif : {len(images)} images, {images[0].width} x {images[0].height}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
