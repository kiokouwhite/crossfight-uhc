# Recherche : animations à la troisième personne pour Crossfight UHC

Recherche du 31 déc. 2026. Version annotable : document Claude « Recherche : animations à la troisième personne pour Crossfight UHC ».

## Résumé

Les animations de Crossfight ont déjà de bonnes poses ; ce qui leur manque est le rythme : accélération, coup en un tick, pose de contact tenue, arrêt sur l’impact, retour lent.

- **Le métier** : un coup se lit en quatre poses (armement, contact, suivi, retour). Le coup lui-même est très bref, c’est la tenue avant et après qui donne le poids. Les jeux de combat figent le jeu de 8 à 15 images à l’impact, soit 3 à 5 ticks.
- **Minecraft 26.3** : le pantin en objets affichés reste la bonne technique. Les shaders cassent à chaque version, le mannequin n’a que cinq poses. D’autres plugins prouvent qu’on peut ajouter coudes et genoux sans shader.
- **Le pantin actuel** passe d’une pose à l’autre à vitesse constante et en ligne droite, et son rythme est dispersé dans le code de chaque capacité.
- **Recommandation** : garder le pantin, lui ajouter une ligne de temps (une pose calculée par tick, courbes, repères pour dégâts et sons, arrêt sur l’impact), puis coudes et genoux si besoin. Premier essai : le Contre de Marth.
- **Décision attendue** : faire ou non le prototype de comparaison (section 4.5) avant de toucher au plugin.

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

## 2. Ce que Minecraft 26.3 permet sans mod client

Le pantin en objets affichés reste la seule technique qui donne des poses libres avec le skin du personnage ; tout le reste (mannequin, poses du joueur, shaders) sert d’appoint. Les faits viennent du wiki Minecraft, de la Javadoc Paper 26.3 (build 278) et du code des plugins cités. Paper 26.3 est stable depuis le 23 décembre 2026 ; les versions 26.4 et 26.4.1 existent déjà.

### 2.1 Les techniques, une par une

| Technique | Ce qu’elle permet | Limites | État en 26.3 |
| --- | --- | --- | --- |
| Objets affichés ([wiki](https://minecraft.wiki/w/Display), [Javadoc](https://jd.papermc.io/paper/26.3/org/bukkit/entity/Display.html)) | Position, rotation, taille libres par pièce ; le client lisse entre deux états ; déplacement lissé de 0 à 59 ticks ; contour lumineux, luminosité forcée | Lissage toujours à vitesse constante ; pas de collision ; invisibles 1 tick après leur apparition ; depuis 1.21.5 lissage de pose et de déplacement peuvent se décaler (le wiki conseille 1 tick pour les deux) | Inchangé ; c’est ce que fait `Puppet` |
| Objet affiché monté sur le joueur ([docs Paper](https://docs.papermc.io/paper/dev/display-entities/)) | Suit la position du joueur sans retard côté client | N’hérite pas de l’orientation : il faut réécrire la rotation à chaque tick ; l’orientation d’entité n’a que 256 pas ([MC-272913](https://mojira.dev/MC-272913)), mieux vaut tourner par la transformation ; tremblement signalé avec le déplacement lissé (MC-267415, non résolu) | Hauteur d’attache et vue du porteur : non documentées, à tester en jeu |
| Visibilité par joueur | `hideEntity`, ou `setVisibleByDefault(false)` puis `showEntity` : pas besoin de bibliothèque de paquets |  | Vérifié dans la Javadoc |
| Modèles du pack ([définitions](https://minecraft.wiki/w/Items_model_definition), [modèles](https://minecraft.wiki/w/Model)) | Choix du modèle par `custom_model_data` (nombres, drapeaux, textes, couleurs) ; teintes ; depuis 26.1 une transformation dans la définition ; rotations d’éléments libres sur plusieurs axes depuis 1.21.11 | Éléments bornés de -16 à 32 | En 26.3 `shade` est remplacé par `shade_direction_override` : rupture pour les packs existants, à vérifier dans `tools/` |
| Composants d’objet | `attack_animation` et `interact_animation` (frapper, piquer, aucun ; durée) remplacent `swing_animation` en 26.3 ; `consumable.animation` impose une pose d’utilisation (arc, lance, trident, bouclier, longue-vue) | Seulement les poses de bras du jeu de base | Vérifié sur la page des composants (état 26.4) |
| Invisibilité ([wiki](https://minecraft.wiki/w/Invisibility)) | Cache le corps et le nom | Armure, objets tenus, flèches plantées et particules restent : il faut masquer l’équipement à part, ce que `Puppet` fait déjà | Ce que le joueur voit de lui-même : non documenté |
| Mannequin ([wiki](https://minecraft.wiki/w/Mannequin), [Javadoc](https://jd.papermc.io/paper/26.3/org/bukkit/entity/Mannequin.html)) | Un vrai corps de joueur avec skin (y compris un skin du pack), armure, objets, coup de bras | Cinq poses seulement (debout, accroupi, nage, vol, couché) ; aucun membre libre | Déjà utilisé par le mode d’essai |
| Poses du vrai joueur ([Javadoc](https://jd.papermc.io/paper/26.3/org/bukkit/entity/LivingEntity.html)) | `swingHand(main, animation)` impose frapper ou piquer ; `setPose(pose, fixe)` ; `setRiptiding` (vrille du trident) ; `playHurtAnimation` | Le joueur peut voir chez lui une autre pose que les autres ; `startUsingItem` peu fiable sur un joueur | Vérifié |
| Support d’armure ([wiki](https://minecraft.wiki/w/Armor_Stand)) | Six parties orientables | Aucun lissage des poses | Dépassé par les objets affichés |
| Particules ([format](https://minecraft.wiki/w/Particle_format)) | Poussière colorée, traînée vers une cible, éclair coloré, objet | Visibles à moins de 32 blocs en mode normal (512 en mode forcé) ; peuvent être réduites par le réglage du client | Vérifié jusqu’à 26.4 |
| Textures animées | Un seul objet affiché joue une image animée sans aucun paquet | L’horloge n’est pas déclenchée par le serveur : on change de modèle pour « démarrer » | Déjà utilisé (Falchion) |
| Shaders du pack ([wiki](https://minecraft.wiki/w/Shader)) | Déformer le rendu, effets d’écran ; 26.3 ajoute la commande `/posteffect` pour un effet plein écran déclenché par le serveur | Non supportés officiellement ; cassés par 1.21.5, 1.21.6, 1.21.9, 26.1, 26.2 et 26.3 ; un shader en échec désactive tout le pack | À éviter pour le corps ; `/posteffect` relève de la vue subjective (autre session) |

### 2.2 Ce que font les autres

| Outil | Comment il anime un joueur | Ce qu’on en retient |
| --- | --- | --- |
| [BetterModel](https://github.com/toxicity188/BetterModel) (libre, liste 26.3 comme supportée) | Objets affichés pilotés par paquets ; modèle de joueur à 12 membres (avant-bras, tibias, taille) ; animations faites dans Blockbench ; le skin est passé pixel par pixel dans les couleurs de `custom_model_data`, sans shader ([player-model](https://github.com/toxicity188/player-model)) | La preuve que coudes et genoux sont faisables sans shader. Référence la plus proche de notre besoin |
| [Animated Java](https://animated-java.dev/docs/core-concepts/rigs) | Extension Blockbench : un objet affiché par os, une transformation par tick, le client lisse ; export en un seul fichier pour plugin | La méthode « une pose calculée par tick » est le standard |
| [stable\_player\_display](https://github.com/bradleyq/stable_player_display) | Têtes de joueur dont un shader redécoupe le skin | Dernier commit en juillet 2025 : compatibilité 26.x improbable. Confirme le risque des shaders |
| [ModelEngine](https://wiki.mythiccraft.io/modelengine/Modeling/Bone-Behaviors) (payant) | 12 membres de joueur, shader requis | Compatibilité 26.x non vérifiée |
| [ItemsAdder](https://wiki.itemsadder.com/adding-content/player-emotes) (payant) | Emotes de joueur ; méthode récente sans shader | Compatibilité 26.3 non vérifiée |
| [GSit](https://github.com/Gecolay/GSit) | Faux joueur par paquets pour s’asseoir, se coucher, ramper | Poses du jeu de base uniquement |
| [FreeMinecraftModels](https://wiki.nightbreak.io/FreeMinecraftModels/model_authoring_notes) | Objets affichés ; gère déjà le changement `shade` de 26.3 | Os limités à 7,5 blocs par axe |
| [BDEngine](https://block-display.com) | Éditeur en ligne de modèles et d’animations en objets affichés | Utile pour voir des effets en 3D ; fonctionnement interne non vérifié |

### 2.3 Réseau et fluidité

- Tout est cadencé à 20 ticks par seconde ; la fluidité vient du lissage fait par le client entre deux états.
- Une pose envoyée à chaque tick coûte un paquet par pièce et par spectateur : 8 pièces, 20 fois par seconde. C’est ce que font BetterModel et Animated Java pour des modèles bien plus gros ; aucun chiffre officiel de plafond n’existe.
- Pour que le joueur se voie en vue extérieure, il faut lui montrer son pantin et le rendre invisible à ses propres yeux ; le serveur ne sait pas s’il est en vue extérieure.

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

## 4. Une méthode pour Crossfight

Recommandation : garder le pantin et lui donner une ligne de temps (approche A), puis ajouter coudes et genoux (approche B) si l’essai montre que les silhouettes en ont besoin. Cette section est une proposition déduite des trois précédentes ; rien n’est encore testé en jeu.

### 4.1 Trois approches comparées

|  | A. Ligne de temps sur le pantin actuel | B. A + coudes, genoux, taille | C. Passer à BetterModel et Blockbench |
| --- | --- | --- | --- |
| Principe | Chaque capacité décrit ses phases (armement, contact, tenue, retour) dans un fichier ; `Puppet` calcule une pose par tick avec accélération, freinage, dépassement ; sons, dégâts et effets s’accrochent aux mêmes ticks | Le pantin passe de 6 à 10 ou 11 pièces : avant-bras, tibias, éventuellement bassin | Animations dessinées dans Blockbench avec courbes, jouées par un plugin externe |
| À l’écran | Gestes en arc (l’épée reste dans la main), coups qui claquent, poses tenues, arrêt sur l’impact, retour qui pèse | En plus : bras armés pliés, fentes, gardes, genou à terre crédibles | Le plus riche en théorie : 12 membres, courbes libres |
| Travail | Moyen : `Puppet`, un format de séquence, l’atelier ; les 167 poses et les 76 appels existants continuent de marcher | Plus lourd : `tools/add_skin.py`, `Puppet`, `pose_preview.py`, l’atelier ; les poses actuelles restent valables (nouvelles articulations au repos) mais il faut les retoucher pour en profiter | Très lourd : refaire les animations une à une dans Blockbench, abandonner `poses.txt` et l’atelier |
| Risques | Faible : plus de paquets (une pose par tick pendant l’animation), à mesurer avec plusieurs pantins | Moyen : plus d’entités par pantin, plus d’angles à régler par pose | Fort : dépendance à un plugin tiers et à son suivi des versions, skins sous droits à faire passer par son système, outils maison perdus |

L’approche A corrige les quatre premières limites du tableau de la section 3 et apporte tout ce qui manque côté métier, sans rien jeter. L’approche C n’apporte que les membres pliés en plus, que B donne aussi.

### 4.2 Ce que contient l’approche A

1. **Une pose calculée par tick.** Au lieu de donner la pose d’arrivée et une durée, le serveur mélange les angles des deux poses à chaque tick et envoie le résultat avec un lissage d’un tick. Les pièces suivent alors de vrais arcs, et la vitesse peut varier.
2. **Des courbes nommées** : `lineaire`, `depart-lent`, `arrivee-lente`, `claque` (presque tout le trajet au premier tick), `depasse` (va 10 % trop loin puis revient).
3. **Des séquences écrites à part**, par exemple dans `animations.txt` : une ligne par phase, avec la pose, la durée, la courbe, et des repères nommés (`contact`, `son`, `fin-controle`). Le code de la capacité lance la séquence et s’abonne aux repères pour infliger les dégâts au tick exact du contact.
4. **L’arrêt sur l’impact** : si le coup touche, la séquence se fige quelques ticks sur la pose de contact, la victime joue son animation de douleur et reste sur place le même temps.
5. **L’étirement** : l’arme grossit de 15 à 30 % dans son axe pendant le tick du coup, puis revient.
6. **Une traînée standard** accrochée à la main ou à la pointe de l’arme, active seulement pendant le coup.
7. **Un départ sans les deux ticks perdus** : pantin créé directement dans la première pose d’armement quand c’est possible.

### 4.3 Règles pratiques pour les sessions d’animation

Durées de départ, en ticks (déduites des chiffres de la section 1.5, à ajuster après essai) :

| Type | Armement | Coup | Tenue du contact | Arrêt si touché | Retour |
| --- | --- | --- | --- | --- | --- |
| Coup léger | 1 à 2 | 1 | 2 | 2 | 3 à 5 |
| Coup moyen ou capacité | 3 à 4 | 1 | 3 | 3 | 6 à 8 |
| Coup lourd | 5 à 8 | 1 à 2 | 4 | 4 | 9 à 12 |
| Ultime | 10 à 25 | selon le coup | 5 à 6 | 5 | 10 à 15 |

1. **Quatre poses au minimum** : armement, contact, suivi (la pose de contact poussée un peu plus loin), retour. Cinq pour un coup lourd : ajouter un contre-mouvement avant l’armement.
2. **Chaque pose se lit en noir uni**, de profil et de trois quarts. L’arme sort du contour du corps. À vérifier avec `tools/pose_preview.py` avant de régler le rythme.
3. **L’armement est à l’opposé du coup** : tout le corps part d’abord dans l’autre sens. Plus le coup est fort, plus l’armement est ample et long.
4. **Le coup lui-même dure 1 tick**, 2 au plus, sans pose intermédiaire. C’est l’étirement et la traînée qui montrent le trajet.
5. **La pose de contact tombe sur le tick des dégâts**, jamais avant ni après, et elle est tenue.
6. **Ce qui doit pouvoir s’esquiver s’annonce au moins 7 ticks** (340 ms), avec une pose d’armement tenue et un son distinct.
7. **Le retour est la phase la plus longue** et part vite pour finir lentement. Le joueur retrouve le contrôle avant la fin ; le retour est coupé s’il agit.
8. **Les pièces n’arrivent pas toutes ensemble** : la tête et le bras libre arrivent 1 tick après le torse.
9. **Les effets suivent la hiérarchie** : le blanc pur seulement sur l’impact ; l’effet montre la zone réelle de dégâts ; un coup de base ne doit jamais ressembler à un ultime.
10. **Le son porte le poids** : un son à l’armement, un au coup, un à l’impact, chacun sur son tick.
11. **Pas de fondu long en entrée** : 1 à 2 ticks pour quitter la pose debout, sinon l’anticipation disparaît.

### 4.4 Première capacité d’essai : le Contre de Marth

Le Contre a déjà ses deux poses (`marth_contre`, `marth_contre_coup`), un instant de contact connu du serveur (le coup reçu), une victime, un flash et des sons. Il est court, donc rapide à comparer avant et après. Aujourd’hui : garde en 3 ticks, riposte en 2, retour en 3.

Version proposée pour l’essai :

1. Garde : 2 ticks, courbe `depasse`, puis tenue avec une très légère respiration.
2. Coup reçu : arrêt de 2 ticks sur la garde (la lame bloque), flash.
3. Riposte : nouvelle pose d’armement de 2 ticks (l’épée part en arrière), puis coup en 1 tick avec étirement de la lame et traînée.
4. Contact : dégâts sur ce tick, arrêt de 4 ticks, la victime figée puis projetée.
5. Suivi de 3 ticks (la fente se prolonge), retour en 8 ticks, arrivée lente.

Cet essai demande deux poses nouvelles (armement de la riposte, suivi) et l’approche A dans `Puppet`. Il revient à la session d’animation de Marth, pas à cette recherche.

### 4.5 Prototype proposé

Une page privée montrant le même coup joué deux fois côte à côte sur un pantin simplifié : à gauche comme aujourd’hui (linéaire, en ligne droite), à droite avec l’approche A (arcs, courbes, tenue, arrêt sur l’impact), avec des curseurs pour les durées. Elle permettrait de trancher sur le rythme sans toucher au plugin. À faire seulement sur accord.

### 4.6 Point à vérifier hors animations

Six outils du pack écrivent encore la propriété `shade` dans leurs modèles (`tools/build_falchion.py`, `build_armes.py`, `build_glyphs.py`, `build_selection.py`, `build_recharge.py`, `build_papillon_3d.py`). D’après le [wiki de la 26.3](https://minecraft.wiki/w/Java_Edition_26.3), elle est remplacée par `shade_direction_override`. À vérifier en jeu : l’éclairage de ces modèles a peut-être changé.

## 5. Sources et points non vérifiés

Les sources sont liées dans le texte, à l’endroit où elles servent. Les pages ont été lues par un outil d’extraction automatique : les citations sont à recontrôler avant toute publication.

### Non vérifié côté métier

- La conférence de Junya Motomura sur Guilty Gear Xrd : ni la vidéo ni le document officiel n’ont pu être ouverts ; seuls des comptes rendus de presse japonais ont été lus.
- Le guide d’effets de Riot : seul un résumé tiers a été lu.
- Les durées exactes de Street Fighter et de Guilty Gear : les sites de référence ont refusé l’accès. Le chiffre 8, 12, 15 images vient d’un fil d’un concepteur de combat, pas de l’éditeur.
- Hades, Monster Hunter, Dota 2 : aucune source primaire trouvée.
- La « ligne d’action » et l’opposition entre animation qui pilote le jeu et jeu qui pilote l’animation : aucune source ouverte n’en traite directement.

### Non vérifié côté Minecraft 26.3

- Objets affichés montés sur un joueur : hauteur d’attache, retard éventuel, ce que voit le porteur. À tester en jeu.
- Ce que le joueur invisible voit de lui-même en vue extérieure.
- Les pages du wiki sur les objets affichés et le mannequin décrivent l’état courant (26.4) ; on suppose qu’il est identique en 26.3.
- Compatibilité 26.3 de PacketEvents, ProtocolLib, ModelEngine, ItemsAdder, Animated Java.
- Le plafond de particules du client.
- Le journal officiel de la 26.3 sur minecraft.net n’a pas été ouvert (wiki seulement).

### Non vérifié côté projet

- L’épée qui quitte la main pendant un grand geste est déduite du code de `Puppet.apply`, pas observée en jeu.
- Le coût réseau d’une pose par tick avec plusieurs pantins n’est pas mesuré.

### Où voir des effets en 3D

- [BDEngine](https://block-display.com) : modèles et animations en objets affichés de Minecraft, dans le navigateur (lien vu dans les résultats de recherche seulement).
- Sketchfab, Effekseer, Shadertoy, le forum RealTimeVFX : cités de mémoire, liens non vérifiés dans cette recherche.
