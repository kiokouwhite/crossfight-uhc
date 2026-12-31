# Essai d'effet d'écran (Minecraft 26.3)

Un mini-pack de ressources à part, qui ne touche ni au plugin ni au pack du projet.

**Essayé en jeu le 31 décembre 2026** dans un client 26.3 : le pack se charge sans erreur, l'effet passe sous la barre
d'objets et le viseur, il est fluide, et il marche encore avec Sodium et Iris. Restent à éprouver : les paliers enchaînés
tick par tick depuis le plugin, le coût sur une petite machine, et une version adoucie des éclairs (ils changent de tracé
14 fois par seconde, plus que ce que conseillent les règles de photosensibilité).

## Essayer

1. Zipper le contenu de ce dossier (`pack.mcmeta` et `assets/` à la racine du zip) et le mettre dans les packs de
   ressources du client 26.3, au-dessus des autres.
2. En jeu, avec les droits d'opérateur :
   - `/posteffect add @s essai:vitesse_rose` (ou `vitesse_cyan`, `vitesse_or`)
   - `/posteffect clear @s` pour l'éteindre
3. Entrée et sortie par paliers : `essai:vitesse_rose_25`, `_50`, `_75`, puis `essai:vitesse_rose`.

Depuis le plugin, l'équivalent est `player.postEffects().add(Key.key("essai", "vitesse_rose"))` puis `.remove(...)`
(API Paper 26.3, `io.papermc.paper.entity.PlayerPostEffects`).

L'aperçu dans le navigateur (`docs/recherche/apercu-effets-ecran.html`) joue la même recette.
