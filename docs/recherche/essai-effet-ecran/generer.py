#!/usr/bin/env python3
"""Écrit les effets d'écran de vitesse du mini-pack d'essai (assets/essai/post_effect/*.json).

Usage :  python3 docs/recherche/essai-effet-ecran/generer.py

Un seul shader (assets/essai/shaders/post/vitesse.fsh), et un petit fichier par réglage : Minecraft ne sait pas changer
une valeur d'un effet déjà allumé, donc chaque intensité est un effet à part, que le serveur échange tick par tick.
  essai:vitesse_<couleur>_<1..8>   l'intensité, par huitièmes (8 = pleine)
  essai:vitesse_<couleur>_entree   pleine intensité, plus l'éclat d'entrée sur les bords (à tenir 2 ticks)
  essai:vitesse_<couleur>          la même chose que _8
Une couleur de plus = une ligne dans COULEURS.
"""
import json
from pathlib import Path

ICI = Path(__file__).resolve().parent / "assets" / "essai" / "post_effect"
PALIERS = 8
# nom : (teinte du voile et des éclairs, teinte des traits de vitesse)
COULEURS = {
    "rose": ([1.0, 0.36, 0.68], [1.0, 0.82, 0.92]),
    "cyan": ([0.25, 0.80, 1.0], [0.80, 0.97, 1.0]),
    "or": ([1.0, 0.72, 0.20], [1.0, 0.93, 0.70]),
}


def effet(a, b, intensite, eclat=0.0):
    return {"targets": {"swap": {}}, "passes": [
        {"vertex_shader": "minecraft:core/screenquad", "fragment_shader": "essai:post/vitesse",
         "inputs": [{"sampler_name": "In", "target": "minecraft:main", "bilinear": True}], "output": "swap",
         "uniforms": {"VitesseConfig": [
             {"name": "ColorA", "type": "vec4", "value": a + [1.0]},
             {"name": "ColorB", "type": "vec4", "value": b + [1.0]},
             {"name": "Intensity", "type": "float", "value": round(intensite, 4)},
             {"name": "Distort", "type": "float", "value": 1.0},
             {"name": "Burst", "type": "float", "value": eclat}]}},
        {"vertex_shader": "minecraft:core/screenquad", "fragment_shader": "minecraft:post/blit",
         "inputs": [{"sampler_name": "In", "target": "swap"}],
         "uniforms": {"BlitConfig": [{"name": "ColorModulate", "type": "vec4", "value": [1.0, 1.0, 1.0, 1.0]}]},
         "output": "minecraft:main"}]}


def ecrire(nom, contenu):
    (ICI / f"{nom}.json").write_text(json.dumps(contenu, indent=2) + "\n", encoding="utf-8")


ICI.mkdir(parents=True, exist_ok=True)
for couleur, (a, b) in COULEURS.items():
    for n in range(1, PALIERS + 1):
        ecrire(f"vitesse_{couleur}_{n}", effet(a, b, n / PALIERS))
    ecrire(f"vitesse_{couleur}_entree", effet(a, b, 1.0, 1.0))
    ecrire(f"vitesse_{couleur}", effet(a, b, 1.0))
print(len(list(ICI.glob("*.json"))), "effets écrits dans", ICI)
