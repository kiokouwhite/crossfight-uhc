# Essai d'effet d'écran (Minecraft 26.3)

Un mini-pack de ressources à part, qui ne touche ni au plugin ni au pack du projet : l'effet de vitesse qu'une joueuse
voit sur son propre écran pendant une capacité (éclairs sur les bords, traits qui filent, monde étiré).

## État

- **Première version, essayée en jeu le 31 décembre 2026** (client 26.3) : le pack se charge sans erreur, l'effet passe
  sous la barre d'objets et le viseur, il est fluide, et il marche encore avec Sodium et Iris.
- **Version de jeu (celle de ce dossier), pas encore essayée** : mêmes fichiers et même format, avec
  - des éclairs adoucis : leur ligne ondule en continu et leurs tronçons changent 3 fois par seconde au plus, en fondu
    (la première version en changeait 14 fois par seconde, trop pour le confort et la photosensibilité) ;
  - des traits de vitesse moins contrastés ;
  - huit paliers d'intensité par couleur, et un éclat d'entrée.
- Restent à éprouver : les paliers enchaînés tick par tick depuis le plugin, le coût sur une petite machine, la main et
  l'objet tenu (pris dans l'effet ou non).

## Les effets

Écrits par `python3 docs/recherche/essai-effet-ecran/generer.py` (une couleur de plus = une ligne dans `COULEURS`) :

| Effet | Rôle |
| --- | --- |
| `essai:vitesse_<couleur>_entree` | Pleine intensité plus l'éclat d'entrée sur les bords. À tenir 2 ticks |
| `essai:vitesse_<couleur>_8` (ou `essai:vitesse_<couleur>`) | La boucle, tant que la capacité dure |
| `essai:vitesse_<couleur>_7` … `_1` | La sortie : un palier par tick, puis plus rien |

Couleurs : `rose`, `cyan`, `or`. Un réglage d'intensité par joueuse revient à plafonner le palier (50 % : ne pas
dépasser `_4`).

## L'effet fait d'une planche d'images toute faite (pas encore essayé en jeu)

Préférence du projet : des effets tout faits, achetés ou libres, adaptés, plutôt que dessinés par le code. Le shader
`assets/essai/shaders/post/planche.fsh` ne dessine rien : il pose six images d'une planche (une grille d'images
animées) sur les bords de l'écran, les fait défiler, peut les recolorer, et étire le monde.

| Effet | Rôle |
| --- | --- |
| `essai:planche_flamme_bleue` | La planche dans ses couleurs |
| `essai:planche_flamme_bleue_rose`, `_cyan`, `_or` | La planche recolorée |
| `essai:planche_flamme_bleue_moitie` | À demi-intensité |

Une planche de plus : son image dans `assets/essai/textures/effect/`, une ligne dans `PLANCHES` de `generer.py`
(colonnes, lignes, nombre d'images, cadence), puis relancer le script.

À regarder à l'essai : la planche se charge-t-elle ; les flammes sont-elles à l'endroit (sinon inverser la ligne marquée
`SENS` dans `planche.fsh`) ; défilent-elles sans à-coup.

**Crédit de la planche** : `flamme_bleue.png` est `3_bluefire_spritesheet.png` du « Free Pixel Effects Pack » de CodeManu
(https://opengameart.org/content/free-pixel-effects-pack), licence CC0 (domaine public, crédit non obligatoire). Images de
100 × 100, grille 8 × 8, 61 images. Une planche achetée, elle, n'irait que dans le pack privé, jamais dans ce dépôt.

## Essayer à la main

1. Zipper `pack.mcmeta` et `assets/` (à la racine du zip), mettre le zip dans les packs de ressources du client 26.3.
2. `/posteffect add @s essai:vitesse_rose_entree`, puis `/posteffect clear @s` et `/posteffect add @s essai:vitesse_rose`.
3. `/posteffect clear @s` pour éteindre.

À la main, on ne peut pas juger l'entrée ni la sortie : elles se jouent en quelques ticks.

## Depuis le plugin (pour les sessions d'animation)

API Paper 26.3 : `player.postEffects()` (`io.papermc.paper.entity.PlayerPostEffects`), avec `add`, `remove`, `set`,
`clear`. Esquisse, non compilée :

```java
// Entrée : l'éclat pendant 2 ticks, puis la boucle. Sortie : un palier par tick. "c" = la couleur du personnage.
Key k(String suffixe) { return Key.key("essai", "vitesse_" + c + suffixe); }

p.postEffects().set(List.of(k("_entree")));
later(2, () -> p.postEffects().set(List.of(k("_8"))));
// ... à la fin de la capacité :
for (int n = 7; n >= 1; n--) { int palier = n; later(8 - n, () -> p.postEffects().set(List.of(k("_" + palier)))); }
later(8, () -> p.postEffects().remove(k("_1")));
```

`set` remplace tous les effets de la joueuse : si un autre effet d'écran peut être actif en même temps, enchaîner
`remove` de l'ancien palier et `add` du nouveau. Prévoir un réglage dans `config.yml` pour couper ou plafonner l'effet.

## Règles de dessin retenues

- Tout se passe sur les bords ; le centre et le viseur restent intacts.
- L'éclat fort est réservé à l'entrée (2 ticks) ; la boucle est discrète.
- Pas plus de trois changements nets par seconde ; pas de blanc pur plein écran.
- Une recette, une couleur par personnage. Une autre matière (plumes, fumée, feu) = un autre shader sur le même modèle.

L'aperçu dans le navigateur (`docs/recherche/apercu-effets-ecran.html`) joue la même recette.
