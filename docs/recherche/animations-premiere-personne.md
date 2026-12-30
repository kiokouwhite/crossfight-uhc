# Animations à la première personne pour Crossfight UHC

Recherche du 30 décembre 2026. Document de travail, lu par les sessions d'animation (Marth, Yuki, les suivantes).
Version annotable : https://claude.ai/artifact/65YbhGgaDzieDUjUCuBpW8

> État : en cours de rédaction. Sections 1, 2, 3, 5, 6, 7 à venir.

## 4. Ce que Crossfight a déjà

Toutes les animations actuelles sont pensées pour être vues de l'extérieur : la joueuse qui lance une capacité ne voit, elle, presque rien de son propre geste. Lu dans le dépôt (branche `main`, API Paper `26.3.build.273`, pack au format 97).

| Brique | Fichier | Ce qu'elle fait | Intérêt pour la vue subjective |
| --- | --- | --- | --- |
| Pantin articulé | `src/main/java/com/kiokouwhite/crossfight/util/Puppet.java` | Sept objets affichés (tête, torse, bras, jambes, objet tenu) téléportés chaque tick sur le joueur invisible ; poses interpolées en quelques ticks | Caché à sa propre joueuse (`animations.voir-son-pantin: false`) : « à la première personne les pièces seraient dans sa caméra ». Mais les modèles de bras au skin du personnage (`pose/<perso>_arm_r`, `_arm_l`) existent déjà et peuvent resservir |
| Poses | `src/main/resources/poses.txt` (1 547 lignes) | Angles par partie, repère du personnage, pensés pour la silhouette entière | Donne les temps forts de chaque capacité (armé, frappe, tenue) et leurs durées en ticks dans le code : la vue subjective doit tomber sur les mêmes instants |
| Masquage des objets | `Puppet.hideOwnItems`, `util/ClientSlots.java` | Envoie à la joueuse seule un objet invisible (`items/hidden.json`, modèle `minecraft:empty`) dans sa main, sans toucher son inventaire | Exactement le mécanisme qu'il faut pour remplacer, pour elle seule, ce qu'elle tient par un objet animé |
| États de modèle | `util/Models.java` (`look`) | Change `custom_model_data.strings[0]` de l'arme ; la définition d'objet du pack choisit le modèle (arc bandé en 3 temps) | Déjà une animation par changement de modèle visible en vue subjective ; c'est la base de l'approche « séquence de modèles » |
| Armes 3D | `tools/build_falchion.py`, `tools/build_armes.py`, `tools/weapon_kit.py` | Modèles en pavés depuis Blockbench, avec réglages `display` copiés de l'épée et de l'arc de Minecraft (`firstperson_righthand` : rotation 0, -90, 25 ; échelle 0,68) | La pose de repos en vue subjective est celle de Minecraft : rien n'a encore été composé pour l'écran |
| Icônes et recharge | `tools/build_icones.py`, `tools/build_recharge.py`, `hud/CooldownIcons` | Définition d'objet qui choisit l'icône grise et le nombre selon `custom_model_data.floats` | Preuve que le pack sait déjà sélectionner un modèle par valeur numérique |
| Effets d'écran | `hud/EffectHud.java` (`rush`, `cold`), `tools/build_vitesse_ailes.py` | Images plein écran en séquence (6 images, 2 ticks chacune) posées sur l'écran de la joueuse | Seul effet déjà pensé pour celle qui joue ; couche « écran » réutilisable pour les ultimes |
| Ailes de Yuki | `util/AngelWings.java` | Deux objets affichés suivant le dos, battement calculé chaque tick, interpolation de 2 ticks | Montre le coût réel du suivi par téléportation : 1 tick de retard, acceptable dans le dos, gênant devant la caméra |
| Atelier | `tools/atelier_animations.py`, `tools/pose_preview.py` | Page qui rejoue les poses en 3D et permet de les régler | À étendre d'une vue « caméra du joueur » pour régler les poses de mains sans lancer le jeu |

Ce qui manque : une pose de repos composée pour l'écran, des mains visibles, une animation de sortie d'arme, un geste visible par la joueuse à chaque capacité, et le recul ou la secousse de caméra associés.
