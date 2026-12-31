# Recherche : animations à la troisième personne pour Crossfight UHC

Recherche du 31 déc. 2026. Version annotable : document Claude « Recherche : animations à la troisième personne pour Crossfight UHC ».

## 3. Ce que Crossfight a déjà

Le pantin actuel sait prendre n’importe quelle pose, mais il passe de l’une à l’autre à vitesse constante et en ligne droite : il a les poses, pas encore le rythme. Tout ce qui suit est lu dans le code de `main` au 31 décembre 2026.

### Comment ça marche aujourd’hui

- `util/Puppet.java` : le joueur devient invisible, six pièces rigides (tête, torse, deux bras, deux jambes) et un ou deux objets tenus le remplacent. Chaque pièce est un objet affiché, centré sur son articulation.
- `poses.txt` : 167 poses, chacune une liste d’angles par pièce, plus un décalage du corps entier (`root`).
- Une animation est une suite d’appels `pose(nom, ticks)` puis `endAfter(attente, fondu)`, écrits dans le code de chaque personnage (29 fichiers, 76 changements de pose), le plus souvent dans des tâches répétées qui comptent les ticks.
- Le pantin suit le joueur par un déplacement à chaque tick, lissé sur 1 tick.
- `tools/atelier_animations.py` rejoue les animations en 3D et permet de régler les angles ; `tools/pose_preview.py` dessine une pose ; `/cf test third-person` fait jouer un mannequin face au testeur.
- `util/AngelWings.java` : deux objets affichés qui suivent le dos, avec des états (repliées, battement, déployées) interpolés sur 2 ticks.

### Ce qui marche bien

- Le skin exact du personnage, des poses totalement libres, l’arme en 3D tenue par sa poignée.
- Des outils déjà riches : teinte, contour lumineux, changement d’apparence par pièce, vrille du corps entier, pantin fixé sur place, direction figée, taille double pour un Titan.
- Les sons sont déjà calés sur les animations, et le pantin reste 3 ticks à la fin pour éviter un trou à l’écran.
- Sans le pack, la capacité garde ses effets : rien ne casse.

### Ce qui limite

| Limite | Où dans le code | Effet à l’écran |
| --- | --- | --- |
| Vitesse constante entre deux poses | `Puppet.set` : une seule durée d’interpolation | Pas d’accélération ni de freinage : le geste paraît mou ou mécanique |
| Chaque pièce glisse en ligne droite pendant que sa rotation tourne | `Puppet.apply` : position et rotation calculées seulement pour la pose d’arrivée | Sur un grand geste, l’épée coupe la courbe et peut quitter la main en cours de route (déduction du code, à confirmer en jeu) |
| Pas de coude ni de genou | `Part` : six pièces | Bras toujours tendus : les poses « armées » et les fentes manquent de ligne |
| Le rythme est dispersé dans le code | compteurs de ticks dans chaque capacité | Difficile de voir et de régler anticipation, impact, retour ; l’atelier doit estimer les tenues |
| Deux ticks perdus au départ | `Puppet.pose` quand `age < 2` | 0,1 s avant que l’anticipation ne commence |
| Retour toujours identique | `endAfter` : fondu linéaire vers `debout` | Pas de dépassement ni de stabilisation, la fin manque de poids |
| Le joueur ne voit pas son propre pantin | `hiddenFromOwner`, réglage `animations.voir-son-pantin` | En vue extérieure il voit son corps disparaître, sauf réglage |
| Suivi avec un tick de retard | `tick()` : déplacement lissé sur 1 tick | Le pantin traîne un peu derrière un joueur rapide |

### Ce qui manque par rapport au métier

- Aucune notion d’impact : pas d’arrêt sur le coup, pas d’étirement ni de pose « écrasée », pas de traînée d’arme accrochée à la main (`Puppet.hand()` existe mais les traînées sont refaites à la main dans chaque capacité).
- Pas de phases nommées. Exemple, l’ultime de Marth : lever en 4 ticks, élan en 2, charge en 1, estoc en 2. C’est un bon découpage, mais il est caché dans une tâche et rien ne garantit que l’estoc coïncide avec le tick où les dégâts tombent.
- Pas de réaction de la victime (recul du corps, pose de douleur) jouée par un pantin.
