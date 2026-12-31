# Essai d'effet d'écran (Minecraft 26.3)

Un mini-pack de ressources à part, qui ne touche ni au plugin ni au pack du projet. **Non essayé en jeu** : les fichiers
suivent le format lu dans le client 26.3 officiel (effets `invert` et `blur`), mais aucun client n'a encore chargé ce pack.

## Essayer

1. Zipper le contenu de ce dossier (`pack.mcmeta` et `assets/` à la racine du zip) et le mettre dans les packs de
   ressources du client 26.3, au-dessus des autres.
2. En jeu, avec les droits d'opérateur :
   - `/posteffect add @s essai:vitesse_rose` (ou `vitesse_cyan`, `vitesse_or`)
   - `/posteffect clear @s` pour l'éteindre
3. Entrée et sortie par paliers : `essai:vitesse_rose_25`, `_50`, `_75`, puis `essai:vitesse_rose`.

Depuis le plugin, l'équivalent est `player.postEffects().add(Key.key("essai", "vitesse_rose"))` puis `.remove(...)`
(API Paper 26.3, `io.papermc.paper.entity.PlayerPostEffects`).

## Ce que l'essai doit dire

- Le pack se charge-t-il sans erreur (journal du client, touche F3 + T pour recharger) ?
- L'effet est-il dessiné sous la barre d'objets et le viseur, ou par-dessus ?
- Est-il fluide, et tient-il avec Sodium, puis avec Iris et un shader actif ?
- Le changement de palier (un par tick) se voit-il comme une montée, ou comme un clignotement ?
- Si le pack refuse de se charger : essayer `"min_format": [97, 1]` dans `pack.mcmeta`.

L'aperçu dans le navigateur (`docs/recherche/apercu-effets-ecran.html`) joue la même recette.
