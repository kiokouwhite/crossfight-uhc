# Recherche : animations à la troisième personne pour Crossfight UHC

Recherche du 31 déc. 2026. Version annotable : document Claude « Recherche : animations à la troisième personne pour Crossfight UHC ».

## 1. Le métier : comment les studios font

Une attaque réussie tient en quatre temps (armement, contact, suivi, retour), chacun porté par une pose lisible en silhouette, et c’est le rythme entre ces poses qui donne le poids. Chaque point sépare ce qui est sourcé (lien vers la page lue) de ce qui est déduit pour notre cas.

### 1.1 Poses clés et silhouettes

Sourcé :

- Riot : la silhouette est « la chose la plus importante » pour reconnaître un personnage ; elle doit montrer sa source de pouvoir et son orientation ([Clarity in League](https://www.leagueoflegends.com/en-us/news/dev/clarity-in-league/)).
- Blizzard : une pose où l’arme pointe dans l’axe du corps « ne se lisait pas » de face ; l’arme a été déportée sur le côté ([Animation Station](https://overwatch.blizzard.com/en-us/news/24239492/weekly-recall-animation-station/)).
- David Gibson (Overwatch) cherche ses poses sur des modèles en noir uni ([80.lv](https://80.lv/articles/david-gibson-animating-mei-in-overwatch)).
- Jonathan Cooper : « la vraie vie n’a jamais l’air assez vraie », il faut exagérer, et la méthode pose à pose est la norme en jeu ([12 principes](https://www.gamedeveloper.com/production/the-12-principles-of-animation-in-video-games)).

Déduction : concevoir chaque coup comme 3 ou 4 poses qui se lisent en noir uni, l’arme sortant du contour du corps. `tools/pose_preview.py` peut servir de test de silhouette.

### 1.2 Anticipation

Sourcé :

- L’ampleur de l’armement doit correspondre à la puissance du coup ([Jungbluth](https://gamedeveloper.com/design/adding-weight-to-your-game-design-part-2-anticipation)).
- Trop d’anticipation rend le coup mou pour celui qui le lance ; pas assez le rend illisible pour l’adversaire (Cooper, même article).
- Dark Souls 3 : signal + attaque durent au moins 340 ms, le temps de percevoir, décider et agir ([analyse](https://www.gamedeveloper.com/game-platforms/anatomy-of-an-enemy-attack-in-dark-souls-3)).
- League of Legends : la plupart des lancers durent 0,25 s, de 0,1 à 1,25 s aux extrêmes ([wiki](https://wiki.leagueoflegends.com/en-us/Cast_bar)).
- Un fondu trop long depuis l’animation précédente efface l’anticipation ([Delannoy](https://www.gamedeveloper.com/programming/common-mistakes-in-game-animation)).

### 1.3 Impact

Sourcé :

- Arrêt sur le coup : Smash Ultimate fige les deux combattants, environ 15 images pour un coup à 15 %, plafond 30 ([SSBWiki](https://ssbwiki.com/Hitlag)). Street Fighter V : 8, 12 et 15 images pour léger, moyen, lourd ([fil de Jason de Heras](https://threadreaderapp.com/scrolly/1385104062157254660), source secondaire).
- God of War 2018 : au contact, la cible saute directement à sa pose de coup reçu et les deux se figent ; peu de tremblement de caméra pour garder la lisibilité, compensé par des sons « énormes » ([PlayStation Blog](https://blog.playstation.com/2022/10/04/game-developers-explain-what-makes-god-of-war-2018s-combat-tick/)).
- Sakurai : secouer surtout le personnage touché, garder l’attaquant très légèrement en mouvement, atténuer progressivement ([résumé Nintendo Wire](https://nintendowire.com/news/2022/12/12/this-week-in-sakurai-12-5-12-11-fine-tuning-hit-stop-and-cheating-the-system/)).
- Étirements : Overwatch étire brièvement lames et membres pour remplacer le flou de mouvement ([Kotaku](https://kotaku.com/this-is-not-an-overwatch-glitch-1777612546), [Inven Global](https://www.invenglobal.com/articles/1187)).
- La réaction de la victime démarre sans fondu, très vite, et finit lentement ([Massoudi](https://www.gamedeveloper.com/programming/the-role-of-animations-in-hit-effects)).

### 1.4 Suivi, retour, annulations

Sourcé :

- Le poids se lit dans le suivi ; on rend le contrôle au joueur avant la fin de l’animation, le reste ne se joue que s’il ne fait rien (Cooper).
- God of War : animation de 60 images, frappe de 15 à 20, annulable dès 21 ([Eric Williams](https://www.gamedeveloper.com/game-platforms/combat-canceled-i-god-of-war-i-action-game-design)).
- Dark Souls 3 : la pose finale est tenue au moins 170 ms, puis le retour est la phase la plus longue.
- Aztez : dans une chaîne de 5 coups, les écarts s’allongent (22, 24, 28, 34 images) vers un gros final ([Ben Ruiz](https://aztez.com/blog/2014/09/08/frame-by-frame-the-swords-basics/)).

### 1.5 Durées, converties en ticks

Les images viennent des sources ; la conversion (1 tick = 3 images à 60 i/s) est une déduction.

| Coup | Touche à l’image | Contrôle rendu | En ticks (avant le coup / total) |
| --- | --- | --- | --- |
| Coup rapide ([jab de Mario](<https://www.ssbwiki.com/Mario_(SSBU)/Neutral_attack/Hit_1>)) | 2 | 20 | 1 / 7 |
| Coup fort ([forward smash](<https://www.ssbwiki.com/Mario_(SSBU)/Forward_smash>)) | 15 | 48 | 5 / 16 |
| Coup de God of War (Williams) | 15 | 21 à 60 | 5 / 7 à 20 |
| Coup très lent ([Warlock Punch](<https://www.ssbwiki.com/Ganondorf_(SSBU)/Neutral_special>)) | 70 | 118 | 23 / 39 |
| Attaque à esquiver (Dark Souls 3) | 340 ms au moins | pose finale 170 ms au moins | 7 au moins / +4 |
| Lancer de sort (LoL) | 0,25 s |  | 5 |

### 1.6 Lisibilité à distance et en mêlée

Sourcé :

- Riot : l’attention qu’attire une capacité doit correspondre à son importance ; ce qui s’esquive doit attirer plus l’œil ; un effet qui ne correspond pas à la zone réelle de dégâts est une grande source de frustration (Clarity in League).
- Guide d’effets de Riot, via un [résumé de VFX Apprentice](https://www.vfxapprentice.com/blog/10-league-of-legends-vfx-design-tips) : la zone qui touche est nette et claire, le reste atténué ; le blanc pur est réservé au flash d’impact ; l’effet atteint son pic dans le premier quart de sa durée ; effets courts.
- Overwatch : le champ de bataille est déjà chargé, ne pas en rajouter (Inven Global) ; le jeu doit se lire aussi au son ([Game Developer](https://gamedeveloper.com/audio/video-how-i-overwatch-i-was-designed-so-people-could-play-by-sound-)).

### 1.7 Lien entre l’animation et le moment où le coup touche

Sourcé :

- Les images actives correspondent à la partie de l’animation qui a l’air de toucher ; Smash étend la zone de frappe entre deux images pour qu’un coup rapide ne traverse pas sa cible ([SSBWiki, Hitbox](https://www.ssbwiki.com/Hitbox)).
- Unreal accroche sons, particules et traînées d’arme à des repères posés sur la ligne de temps de l’animation ([documentation](https://dev.epicgames.com/documentation/unreal-engine/animation-notifies-in-unreal-engine?lang=en-US)).

Déduction : le jeu fixe le tick où le coup touche, et la pose de contact doit être une pose clé posée exactement sur ce tick. Sons, particules et dégâts s’accrochent à la même ligne de temps que les poses.

### 1.8 Effets et caméra

Sourcé : les ultimes des jeux de combat figent l’écran au lancement et utilisent coupes et zooms, réservés aux coups rares ; le tremblement est proportionnel à la force (fil de Jason de Heras). Le zoom est à éviter quand il y a plusieurs ennemis (Massoudi).

Déduction : en multijoueur, on ne peut ni figer le monde ni couper la caméra de tous. L’équivalent est local : figer le lanceur et sa cible, flash, son.

### 1.9 Animer avec peu de poses

Sourcé :

- Guilty Gear Xrd est posé image par image, sans interpolation, comme du dessin animé, pour la clarté des poses ; les bras s’étirent sur les coups ([Game Watch](https://game.watch.impress.co.jp/docs/news/20150307_691725.html), [Famitsu](https://www.famitsu.com/news/201508/27087024.html), comptes rendus en japonais ; [fiche de la conférence](https://gdcvault.com/play/1022031/GuiltyGearXrd-s-Art-Style-The)).
- Des animations à 20 images par seconde dans un jeu à 60 rendent chaque action plus percutante ([80.lv](https://80.lv/articles/20-fps-animations-in-a-60-fps-game-look-marvelous)).
- Un objet qui atteint sa pleine vitesse d’un coup paraît sans poids (Cooper). Les courbes usuelles : départ lent, arrivée lente, dépassement puis retour ([Godot, Tween](https://docs.godotengine.org/en/stable/classes/class_tween.html)).

Déduction : nos 20 ticks par seconde sont déjà de l’animation limitée, ce qui est un style assumé par ces jeux et non un handicap. Le passage armement vers contact se fait en 1 tick sans intermédiaire ; le freinage et le dépassement se font en ajoutant des poses intermédiaires calculées, pas en allongeant une interpolation.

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
