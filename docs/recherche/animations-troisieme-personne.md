# Recherche : animations à la troisième personne pour Crossfight UHC

Recherche du 31 déc. 2026. Version annotable : document Claude « Recherche : animations à la troisième personne pour Crossfight UHC ».

## Consignes pour les sessions d’animation

Toute session qui anime un personnage de Crossfight suit ces consignes, décidées par la propriétaire du projet le 31 décembre 2026.

1. **Proposer un pack d’effets avant d’en fabriquer.** Quand une animation a besoin d’un effet visuel (coup d’épée, impact, onde de choc, explosion, aura, rayon, éclair, cercle au sol, élément), la session commence par lui proposer un ou plusieurs packs déjà faits qui le contiennent : nom, lien, prix, ce qu’il couvre, ce qu’il faut vérifier avant de payer. Elle part de la liste de la section 5.5 et des catalogues de la section 5.3, et cherche ailleurs si rien ne convient.
2. **Ne pas dessiner l’effet soi-même par défaut.** La session ne fabrique un effet (image dessinée par un outil du projet, forme faite à la main) que si la propriétaire le demande, ou si aucun pack ne convient et qu’elle a donné son accord.
3. **Les packs ne sont pas forcément faits pour Minecraft.** Un pack prévu pour un autre jeu ou moteur convient s’il livre ses images animées ou ses modèles à part ; la session dit le travail d’adaptation que cela représente (section 5.5).
4. **De vrais effets plutôt que les particules de Minecraft.** Les effets sont des images et des formes affichées ; les particules ne servent qu’en appoint discret (section 5.2).
5. **Dire clairement ce qu’il faut acheter ou installer**, et rappeler le point de licence : accord écrit de l’éditeur pour les packs Unity et Fab (section 5.5).
6. **La session n’achète ni ne télécharge rien elle-même.** La propriétaire achète, puis dépose les fichiers.
7. **Ce qui est acheté va dans le pack privé** (`resourcepack-prive/`), jamais dans le dépôt public.
8. **En attendant les fichiers**, la session peut régler les poses et le rythme (sections 4.2 et 4.3) et poser un effet provisoire très simple, signalé comme provisoire.
9. **Une fois les fichiers déposés**, la session les adapte (découpe, teinte, taille, rythme) en suivant les règles de la section 5.4.

## Résumé

Les animations de Crossfight ont déjà de bonnes poses ; ce qui leur manque est le rythme : accélération, coup en un tick, pose de contact tenue, arrêt sur l’impact, retour lent.

- **Le métier** : un coup se lit en quatre poses (armement, contact, suivi, retour). Le coup lui-même est très bref, c’est la tenue avant et après qui donne le poids. Les jeux de combat figent le jeu de 8 à 15 images à l’impact, soit 3 à 5 ticks.
- **Minecraft 26.3** : le pantin en objets affichés reste la bonne technique. Les shaders cassent à chaque version, le mannequin n’a que cinq poses. D’autres plugins prouvent qu’on peut ajouter coudes et genoux sans shader.
- **Le pantin actuel** passe d’une pose à l’autre à vitesse constante et en ligne droite, et son rythme est dispersé dans le code de chaque capacité.
- **Recommandation** : garder le pantin, lui ajouter une ligne de temps (une pose calculée par tick, courbes, repères pour dégâts et sons, arrêt sur l’impact), puis coudes et genoux si besoin. Premier essai : le Contre de Marth.
- **Effets visuels** (section 5) : de vraies images et formes affichées plutôt que les particules de Minecraft, peu de grandes formes nettes, pic immédiat, dissipation courte. Choix du projet : acheter ou reprendre des effets déjà faits et les adapter ; liste d’achat d’environ 69 $ en section 5.5, avec un point de licence à régler avant de payer.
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

## 5. Effets visuels

Un bon effet est fait de peu de grandes formes nettes, qui atteignent leur pic tout de suite puis s’effacent vite, et dont la partie la plus claire montre exactement où et quand le coup touche. Choix du projet : de vraies images et formes affichées, les particules de Minecraft ne servant plus que d’appoint.

### 5.1 Comment les artistes d’effets construisent un effet

**Trois temps.** Sourcé : anticipation, pic, dissipation ; le pic porte le plus de contraste et de saturation, la dissipation est brève et discrète ([Jevremović, 80.lv](https://80.lv/articles/vfx-staples-shape-color-and-motion/)). Le pic est atteint dans le premier quart de la durée, jamais par une montée régulière ([résumé du guide de League of Legends](https://www.vfxapprentice.com/blog/10-league-of-legends-vfx-design-tips)). L’image d’impact dure idéalement 0,1 s ; la lueur s’éteint d’abord, puis les étincelles, les petits points en dernier ([80.lv](https://80.lv/articles/constructing-vfx-worthy-of-league-of-legends/)). L’effet apparaît exactement au moment des dégâts ([VFX Apprentice](https://www.vfxapprentice.com/blog/the-soul-of-effects-what-is-timing-in-vfx)).

**Des couches, chacune avec un rôle.** Sourcé : un élément principal net, clair et opaque porte l’information de jeu ; les éléments secondaires sont plus sombres, plus flous, moins opaques ; trop de formes empilées rendent l’effet illisible en combat d’équipe (guide de League of Legends). Les secondaires arrivent après l’explosion initiale, pas en même temps ([forum RealTimeVFX](https://realtimevfx.com/t/are-there-any-experienced-vfx-artists-here-who-excel-at-timing/28575)).

**Formes.** Sourcé : la forme est le premier moyen de parler au joueur ([VFX Apprentice](https://www.vfxapprentice.com/blog/five-artistic-principles-gaming-vfx)). La pointe d’un projectile est la partie la plus claire, la queue floue donne la direction ; un projectile doit montrer sa direction même figé ([Clarity in League](https://www.leagueoflegends.com/en-us/news/dev/clarity-in-league/)). Un coup d’épée se fait avec une forme courbe à texture qui défile, ou trois formes de largeurs différentes, au bord net et à l’intérieur dégradé ([Jacob Wynn, 80.lv](https://80.lv/articles/vfx-artist-reveals-an-elden-ring-inspired-combo-attack-created-in-ue5/)).

**Couleur.** Sourcé : ni noir pur ni blanc pur dans le corps de l’effet, le blanc est réservé au flash d’impact ; une teinte dominante et de petits accents (guide de League of Legends). Peindre les images en gris et les teinter ensuite (Jevremović). Chaque effet doit rester lisible sur tous les décors ([Gil Herrera](https://gamedeveloper.com/design/vfx-as-game-design-tools-the-ludology-of-vfx-in-god-of-war-ragnarok-and-halo-infinite)).

**Lisibilité.** Sourcé : « la lisibilité l’emporte toujours sur le thème » ; un indicateur de zone inexact est le premier défaut à corriger ([Riot, mises à jour d’effets](https://leagueoflegends.com/en-au/news/dev/dev-behind-the-scenes-of-vfx-updates)). Valorant distingue alliés et ennemis par la couleur du contour, et préfère un fin contour opaque à un volume translucide ([Riot](https://www.riotgames.com/en/news/valorant-shaders-and-gameplay-clarity)). Ne jamais passer une information par la couleur seule ([Game Accessibility Guidelines](https://gameaccessibilityguidelines.com/ensure-no-essential-information-is-conveyed-by-a-fixed-colour-alone/)). Pas plus de 3 flashs par seconde, surtout pas en rouge saturé sur une grande part de l’écran ([W3C](https://www.w3.org/WAI/WCAG22/Understanding/three-flashes-or-below-threshold.html)).

**Identité.** Sourcé : on doit reconnaître les projectiles d’un héros avant de le voir ; les textures sont peintes à la main ([Blizzard](https://overwatch.blizzard.com/en-us/news/23899162)). Final Fantasy XIV donne une couleur de base unique à chaque classe et fait reposer l’identité sur la traînée des coups ([Square Enix](https://na.finalfantasyxiv.com/blog/003308.html)).

**Faire beaucoup avec peu.** Sourcé : des formes animées remplacent beaucoup de particules pour les ondes de choc et les rayons, et « la moitié du travail consiste à réutiliser » (80.lv, League of Legends). Erreur de débutant : multiplier les particules pour compenser des particules trop petites ; toujours commencer avec moins ([Lens Studio](https://docs.lensstudio.com/develop/foundation/graphics-materials-and-particles/vfx-editor/vfx-graph-optimization)). Autre erreur : laisser traîner les effets.

**Son et caméra.** Sourcé : l’oreille perçoit plus vite que l’œil, le son aide à caler le rythme (forum RealTimeVFX). Tremblement de caméra léger, et désactivable ([Microsoft](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/117)).

### 5.2 Ce que Minecraft 26.3 permet pour les effets

L’outil principal est l’image ou la forme portée par un objet affiché : teintée, en pleine lumière, agrandie et tournée en douceur par le client. Faits vérifiés dans le wiki et la Javadoc Paper 26.3, sauf mention contraire.

| Technique | Ce qu’elle donne | Limites |
| --- | --- | --- |
| Image plate ou forme 3D sur objet affiché ([wiki](https://minecraft.wiki/w/Display), [modèles](https://minecraft.wiki/w/Items_model_definition)) | Croissant de coup, anneau d’onde de choc, rayon, cône, sphère ; teinte par `custom_model_data` ; pleine lumière ; taille et rotation lissées ; toujours face au joueur si voulu | Aucun réglage d’opacité : pas de fondu, il faut rétrécir, changer d’image ou éroder le dessin |
| Image animée jouée une fois | Le serveur change d’image à chaque tick par un nombre de `custom_model_data` (`range_dispatch`) : apparition, pic, dissipation dessinés image par image | Une mise à jour par tick et par effet |
| Image animée en boucle (fichier `.mcmeta`) | Aucune mise à jour réseau | Horloge commune à tout le client : impossible de caler le début (comportement connu, non sourcé). Pour les auras et boucles seulement |
| Transparence | Les images translucides marchent ; les pixels presque transparents (moins de 10 %) sont supprimés | Le tri entre couches translucides peut être faux ; la 26.3 l’améliore mais seulement pour les joueurs qui activent l’option « Improved Transparency ». Préférer des bords nets |
| Lumière propre d’un modèle (`light_emission`) | Une partie du modèle brille d’elle-même | Déjà utilisé sur la Sainte-Falchion |
| Texte affiché ([wiki](https://minecraft.wiki/w/Display), [Javadoc](https://jd.papermc.io/paper/26.3/org/bukkit/entity/TextDisplay.html)) | Le seul affichage dont l’opacité se règle et se lisse : une image mise dans une police peut s’estomper | Visible d’un seul côté ; image de 256 pixels au plus ; opacité à arrêter vers 27 sur 255 avant de retirer l’entité |
| Contour lumineux | `setGlowColorOverride` : contour coloré visible à travers les murs | À réserver aux annonces importantes |
| Effet d’écran ([commande](https://minecraft.wiki/w/Commands/posteffect), [API Paper](https://jd.papermc.io/paper/26.3/io/papermc/paper/entity/PlayerPostEffects.html)) | Nouveau en 26.3 : `Player#postEffects()` applique un effet plein écran du pack à un joueur | Demande un shader d’écran dans le pack ; le serveur ne sait pas s’il s’affiche ; relève surtout de la vue subjective (autre session) |
| Caméra | Distance de caméra (`camera_distance`), animation de coup reçu, petites rotations | Les joueurs peuvent couper plusieurs de ces effets dans leurs options : ne jamais y accrocher une information de jeu |
| Son ([wiki](https://minecraft.wiki/w/Sounds.json)) | Sons du pack, variante fixée par graine, son attaché à une entité, arrêt d’un son | Un fichier mono est spatialisé, un stéréo non |
| Particules ([guide Paper](https://docs.papermc.io/paper/dev/particles/)) | Appoint : étincelles, débris, poussière | Visibles à 32 blocs ; un joueur en réglage « minimal » n’en voit presque aucune, alors que les objets affichés restent toujours visibles |
| Particules redessinées par shader ([Charcoal](https://github.com/ps-dps/mc-Charcoal)) | Jusqu’à 99 particules sur mesure | Repose sur un shader que la 26.3 a modifié ; compatibilité non vérifiée. À éviter |

Le dernier point du tableau des particules est un argument de plus pour le choix du projet : un effet en images affichées est vu par tous les joueurs de la même façon, quels que soient leurs réglages.

Outils existants :

- [BDEngine](https://block-display.com) : éditeur en ligne de modèles et d’animations en objets affichés, annoncé compatible jusqu’à 26.3, avec un catalogue à parcourir. Pas de plugin officiel pour rejouer ses scènes : il faudrait écrire le lecteur.
- [MoParticles](https://modrinth.com/plugin/moparticles) : plugin très récent qui rejoue des effets de l’édition Bedrock en objets affichés. Peu diffusé ; intéressant comme exemple d’architecture.
- [Expériences de TheCymaera](https://github.com/TheCymaera/minecraft-text-display-experiments) : flammes, eau et voile d’écran faits en textes affichés.
- [MythicMobs](https://wiki.mythiccraft.io/mythicmobs/Skills/Mechanics) : formes de particules et transformations d’objets affichés prêtes à l’emploi, mais c’est un autre plugin à faire cohabiter.

Non vérifié : le rendu des deux faces d’une image, la qualité du tri translucide sans l’option, la taille maximale d’un affichage. Deux lectures du wiki se contredisent sur les rotations libres des éléments de modèle d’objet (libres depuis 1.21.11, ou encore limitées à 45°) : à tester en jeu.

### 5.3 Catalogues d’effets : faut-il installer ou acheter ?

Rien n’est obligatoire à acheter. Des catalogues gratuits et libres de droits (licence CC0) suffisent pour démarrer, et ils peuvent aller dans le dépôt public. Les catalogues payants faits pour Minecraft sont utilisables dans le pack du serveur mais jamais dans le dépôt, et imposent d’autres plugins payants. Relevé du 31 décembre 2026 ; aucun fichier n’a été téléchargé ni acheté.

| Source | Contenu | Prix | Licence | Dans le pack | Dans le dépôt public |
| --- | --- | --- | --- | --- | --- |
| [Slash Effect Collection](https://opengameart.org/content/slash-effect-collection), [Weapon Slash Effect](https://opengameart.org/content/weapon-slash-effect), [Pixel Art Sword Slash](https://opengameart.org/content/pixel-art-sword-slash-effect) (OpenGameArt) | Coups d’épée animés : plus de 30 petits, 5 grands, 3 fentes | Gratuit | CC0 | Oui | Oui |
| [Free Pixel Effects Pack](https://opengameart.org/content/free-pixel-effects-pack), [Free VFX Asset Pack](https://opengameart.org/content/free-vfx-asset-pack), [Pixel FX Pack](https://opengameart.org/content/pixel-fx-pack) (CodeManu, OpenGameArt) | 20 et 22 effets animés image par image | Gratuit | CC0 | Oui | Oui |
| [Kenney Particle Pack](https://opengameart.org/content/particle-pack-80-sprites) | 80 images fixes : feu, fumée, magie, étincelles, électricité | Gratuit | CC0 | Oui | Oui |
| [Explosion Effects and More](https://opengameart.org/content/explosion-effects-and-more) | Explosions animées | Gratuit | CC0 au choix | Oui | Oui |
| [Exemples d’Effekseer](https://effekseer.github.io/en/contribute.html) | Effets 3D à rendre en images | Gratuit | CC0 pour presque tous ; pas les « anciens exemples » | Oui | Oui |
| [BDEngine](https://block-display.com/bdl-licenses) | Modèles et animations en objets affichés | Gratuit | Selon la création : avec crédit, parfois non commercial | Oui si la licence le permet | Oui avec crédit |
| [MCModels, catégorie VFX](https://mcmodels.net/categories/30-vfx) | Packs d’effets pour serveurs : feu (plus de 20 modèles, 30 animations), effets de joueur | 7,60 à 29,99 $ | [Usage en jeu seulement, redistribution interdite](https://mcmodels.net/information/terms) | Oui | Non |
| [Unity Asset Store](https://unity.com/legal/as-terms), [Fab](https://www.fab.com/eula) | Très grands catalogues ; utilisables hors de leur moteur | Variable | Fichiers « incorporés » seulement ; Fab : dépôt privé uniquement | Incertain | Non |
| Packs itch.io (XYEzawr, Pimen, BDragon1727, untiedgames) | Effets en pixel art | 0 à 10 $ | Souvent redistribution interdite, parfois non commercial | Incertain | Non |

Pourquoi « incertain » : un pack de ressources est une archive d’images que chaque joueur peut ouvrir. Les licences qui autorisent l’image « incorporée dans un jeu » mais interdisent de redistribuer les fichiers ne tranchent pas ce cas.

**Recommandation.**

1. Choix du projet : partir d’effets déjà faits, achetés ou libres, et les adapter (découpe, teinte, rythme). Ne dessiner nous-mêmes que ce qui manque. La liste d’achat est en section 5.5.
2. Tout ce qui est acheté va dans le pack privé, jamais dans le dépôt public.
3. Les packs faits pour un moteur (Unity, Unreal) ne conviennent que s’ils livrent leurs images animées à part ; ceux qui reposent sur les particules et shaders du moteur ne se transposent pas.

Non vérifié : toutes les pages d’itch.io, kenney.nl, CraftPix, GameDev Market et BuiltByBit ont refusé l’accès ; leurs prix et licences viennent d’extraits de recherche. Le contenu exact des archives (formats, tailles) n’est pas confirmé. Avant d’utiliser un fichier, relire sa licence sur sa page.

### 5.4 Méthode pour Crossfight

**Où en est le projet.** Les effets sont presque tous écrits à la main en particules, capacité par capacité : 867 appels de particules dans le code, dont 276 de poussière colorée. `util/Fx.java` sait déjà afficher une image du pack teintée et en pleine lumière, la faire grandir et tourner, et tracer un anneau qui s’ouvre, mais il n’est appelé qu’une trentaine de fois. `tools/build_glyphs.py` dessine les images d’effet et sait les animer ; le pack public n’en a que sept (flaque, orbe, vent, couteau, griffes, rouage, porte), aucune de coup d’épée, d’impact ni d’onde de choc.

**Ce qu’il faut ajouter** (proposition) :

1. Un catalogue commun d’une quinzaine de formes en gris, teintées en jeu, tirées en priorité des packs achetés ou libres (section 5.5) et dessinées seulement si rien ne convient : croissant de coup (fin, plein, érodé), étoile d’impact, anneau d’onde de choc, rayon, éclair, cercle au sol, trait de vitesse, éclat, fumée stylisée, lueur ronde.
2. Dans `Fx`, un lecteur d’images animées jouées une fois (une image par tick ou tous les deux ticks), et des effets tout faits : `coup`, `impact`, `onde`, `rayon`, `annonce au sol`.
3. Une identité par personnage : une teinte dominante, un accent, une forme signature répétée dans toutes ses capacités.
4. Les effets accrochés à la même ligne de temps que les poses (section 4.2), pour que l’impact tombe sur le tick des dégâts.

**Règles pratiques des effets** (durées déduites pour 20 ticks par seconde) :

1. Trois à cinq couches par effet, pas plus : cœur clair, forme principale, anneau ou onde, quelques débris, résidu. Supprimer toute couche dont l’absence ne se remarque pas.
2. Peu de grandes formes plutôt que beaucoup de petites : 1 à 10 affichages par effet.
3. Le pic au premier ou au deuxième tick : la forme atteint 70 % de sa taille en 1 tick, puis ralentit.
4. Impact : 2 ticks. Flash clair : 1 tick, un seul par impact, jamais en boucle, jamais rouge vif en grand.
5. Dissipation de 4 à 10 ticks, par rétrécissement ou images érodées ; les couches partent dans l’ordre : lueur, forme, débris.
6. Coup d’épée : croissant à pointes effilées, bord d’attaque net et clair, 3 images, 3 à 5 ticks en tout.
7. La partie la plus claire de l’effet est exactement là où le coup touche, et l’effet a la taille réelle de la zone de dégâts.
8. Ce qui s’esquive s’annonce : contour net au sol à la taille exacte, qui se remplit jusqu’au tick des dégâts.
9. Deux teintes et un cœur presque blanc par effet ; le blanc pur seulement à l’impact.
10. Vérifier chaque effet sur quatre fonds : plein jour, nuit, neige, lave. Sur fond clair, ajouter un lisieré sombre.
11. Allié ou ennemi ne se distingue pas par la couleur seule : ajouter une forme ou un contour.
12. Un coup de base ne ressemble jamais à un ultime : la taille et la durée de l’effet suivent l’importance de la capacité.
13. Bords nets plutôt que grands voiles translucides, à cause du tri de la transparence.
14. Les particules de Minecraft seulement en appoint (quelques étincelles ou débris), jamais pour porter l’information.
15. Un son par temps fort, sur le même tick que l’image.
16. Prévoir un réglage par joueur pour couper flashs et secousses.

### 5.5 Liste d’achat proposée

Environ 69 $ hors taxes couvrent six des huit besoins ; aucun pack ne les couvre tous. Prix affichés le 31 décembre 2026. Rien n’a été acheté ni téléchargé, et la qualité n’a été jugée que sur les fiches.

| Ordre | Pack | Prix | Ce qu’il apporte | Format | À vérifier avant de payer |
| --- | --- | --- | --- | --- | --- |
| 1 | Gratuits pour tester la chaîne : [échantillon Taproot](https://www.fab.com/listings/6a42f65b-2c0a-45c4-bae3-1f6da3849fad) (cercle magique, rayon, éclair), [Vefects Lite](https://assetstore.unity.com/packages/vfx/free-flipbook-vfx-bundle-lite-395530), [slashs CraftPix](https://craftpix.net/freebies/free-slash-effects-sprite-pack/), collections CC0 de la section 5.3 | 0 $ | De quoi vérifier la découpe et le rendu en jeu avant tout achat | Images PNG | Rien |
| 2 | [VFX Effects Arsenal](https://www.fab.com/listings/3e44f9bd-146f-4e69-a1e9-3cb13ebe2003) (Fabled Foundry, Fab) | 2,99 $ | 135 effets : feu, glace, foudre, eau, vent, arcane, sacré, ombre, combat, armes | 1 164 images PNG en suites numérotées, 512 pixels | La qualité sur les aperçus animés |
| 3 | [Game VFX – Flipbook Slash and Hit](https://assetstore.unity.com/packages/vfx/particles/game-vfx-flipbook-slash-and-hit-357254) (Eric VFX Studio, Unity) | 6,99 $ | 11 coups d’épée, 10 impacts, 2 lueurs de lame | Planches PNG 2048, annoncées utilisables dans tout moteur | Nombre d’images par effet ; fond transparent ou noir |
| 4 | [Slash sprite effects](https://assetstore.unity.com/packages/2d/textures-materials/slash-sprite-effects-214986) (bestgamekits, Unity) | 19 $ | 23 coups d’épée, avec une version en gris faite pour être teintée | Planches PNG | Taille des images |
| 5 | unTied Games : [Super Pixel Effects Pack 1](https://assetstore.unity.com/packages/2d/textures-materials/super-pixel-effects-pack-1-257822) et [Fantasy FX Pack 2](https://assetstore.unity.com/packages/2d/textures-materials/super-pixel-fantasy-fx-pack-2-299068) | 9,99 $ + 14,99 $ | Pixel art, donc proche du style de Minecraft : aura, zap, bouclier, explosion, impacts ; sorts de feu, glace, vent, foudre | Une image PNG par étape, deux tailles, plusieurs couleurs | Les mêmes packs existent sur itch.io avec une licence plus simple (crédit de l’auteur) : comparer |
| 6 | [Fire VFX Pack](https://mcmodels.net/products/11494/fire-vfx-pack) (TugkanDeMan, MCModels) | 15 $ | Effets de feu en 3D faits pour Minecraft : coup enflammé, explosion, impact, tornade, météore | Modèles prévus pour ModelEngine et MythicMobs | Demander au vendeur si l’archive contient les fichiers Blockbench et les images, et s’il accepte l’usage sans ces plugins |

Besoins encore mal couverts : les rayons et les cercles au sol. Pistes : les volumes payants de Taproot (2,99 $ chacun, certains marqués comme générés par IA) et la bibliothèque gratuite [CGHeven](https://cgheven.com/category/vfx), dont la licence est à relire fiche par fiche.

Option haut de gamme non retenue pour l’instant : le [Flipbook VFX Bundle de Vefects](https://assetstore.unity.com/packages/vfx/flipbook-vfx-bundle-322664) (plus de 500 effets, 79,99 $, affiché 39,99 $). Sa version gratuite du premier rang de la liste permet de juger si ses images se lisent sans son shader.

**Le point juridique à régler avant d’acheter chez Unity ou Fab.** Leurs licences autorisent l’usage hors de leur moteur et la modification, mais exigent que les joueurs ne puissent pas extraire les fichiers bruts ([aide Unity](https://support.unity.com/hc/en-us/articles/34387186019988-Can-I-use-assets-from-the-Asset-Store-with-other-engines), [licence Fab](https://www.fab.com/eula)). Or un pack de ressources est une archive d’images lisibles. Aucune page officielle ne parle de Minecraft. Seul l’accord écrit de l’éditeur de chaque pack lève le doute : lui écrire avant de payer. Les conditions de [MCModels](https://mcmodels.net/information/terms) sont les seules à citer explicitement le pack de ressources comme usage permis.

**Travail d’adaptation, par format.**

- Suite d’images ou planche PNG : découper, réduire, passer en gris si l’on veut teinter, ranger dans le pack privé ; le plugin joue une image par tick. C’est le cas simple.
- Fond noir au lieu de transparent : convertir la luminosité en transparence, avec une perte possible sur les bords.
- Modèle Blockbench animé par os : le plugin devrait lire lui-même les images clés. Travail nettement plus lourd, à décider après avoir vu un fichier.

Non vérifié : toutes les fiches itch.io, GameDev Market et BuiltByBit (accès refusé) ; le texte intégral de la licence Fab ; le contenu réel des archives.

## 6. Sources et points non vérifiés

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
