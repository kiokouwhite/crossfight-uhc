# Animations de Crossfight UHC : troisième et première personne

Recherche réunie le 1er janvier 2027 à partir de deux recherches des 30 et 31 décembre 2026 : ce que voient les autres joueurs (le pantin, à la troisième personne) et ce que voit la joueuse elle-même (effets à l'écran, mains et arme, à la première personne). Document de référence des sessions d'animation (Marth, Yuki, les suivantes). Version annotable : https://claude.ai/artifact/MrhZ2RyiZrDdkU8LfMMAG1

Les fichiers d'essai de la vue subjective (`docs/recherche/essai-effet-ecran/`, `docs/recherche/apercu-*.html`) ne sont pas dans `main` : ils sont sur la branche `claude/recherche-premiere-personne`.

## Consignes pour les sessions d'animation

Toute session qui anime un personnage de Crossfight, vu de l'extérieur ou par la joueuse elle-même, suit ces consignes, décidées par la propriétaire du projet le 31 décembre 2026.

1. **Proposer un pack d'effets avant d'en fabriquer.** Quand une animation a besoin d'un effet visuel, dans le monde (coup d'épée, impact, onde de choc, explosion, aura, rayon, éclair, cercle au sol) ou à l'écran (bords électriques, traits de vitesse, flammes, fumée, plumes, voile, éclat d'entrée), la session commence par proposer un ou plusieurs packs déjà faits qui le contiennent : nom, lien, prix, ce qu'il couvre, ce qu'il faut vérifier avant de payer. Elle part de la liste de la section 5.5 et des catalogues de la section 5.3, et cherche ailleurs si rien ne convient.
2. **Ne pas dessiner l'effet soi-même par défaut.** Ni image faite par un outil du projet, ni forme faite à la main, ni forme calculée par un shader (éclairs, traits), sauf demande de la propriétaire, ou si aucun pack ne convient et qu'elle a donné son accord. Le shader d'un effet d'écran sert à poser, faire défiler et teinter les images d'un pack et à déformer le monde, pas à dessiner.
3. **Les packs ne sont pas forcément faits pour Minecraft.** Un pack prévu pour un autre jeu ou moteur convient s'il livre ses images animées ou ses modèles à part ; la session dit le travail d'adaptation que cela représente (section 5.5).
4. **De vrais effets plutôt que les particules de Minecraft.** Les effets sont des images et des formes affichées, animées image par image ; les particules ne servent qu'en appoint discret (section 5.2).
5. **Dire clairement ce qu'il faut acheter ou installer**, et rappeler le point de licence : accord écrit de l'éditeur pour les packs Unity et Fab, parce qu'un pack de ressources est lisible par les joueurs (section 5.5).
6. **La session n'achète ni ne télécharge rien elle-même.** La propriétaire achète, puis dépose les fichiers.
7. **Ce qui est acheté va dans le pack privé** (`resourcepack-prive/`), jamais dans le dépôt public.
8. **En attendant les fichiers**, la session peut régler les poses et le rythme (sections 4.2 et 4.3 ; pour l'écran : entrée, boucle, sortie, paliers d'intensité, section 5.6) et poser un effet provisoire très simple, signalé comme provisoire.
9. **Une fois les fichiers déposés**, la session les adapte (découpe, teinte, taille, cadence) en suivant les règles de la section 5.4 ; à l'écran, elle garde les règles de confort : effet sur les bords, centre dégagé, éclat fort réservé à l'entrée, pas plus de trois changements nets par seconde, intensité réglable par joueuse.

Ce qui, dans ce document, est provisoire au sens de la consigne 8 : l'effet de vitesse à éclairs et traits calculés (`essai:vitesse_*`) et la planche de flammes de l'essai `essai:planche_flamme_bleue`. Cette planche, libre de droits (CC0), a été téléchargée par la session de recherche avant que ces consignes existent.

**Consigne 10 : une thématique visuelle par personnage.** Toutes les animations d'un personnage, dans le monde comme à l'écran, puisent dans les mêmes motifs, qui lui sont propres : les papillons et les formules mathématiques pour Netsu, les flocons de neige et le sang pour Yuki. Avant d'animer un personnage, la session lit sa ligne dans le tableau de la section 5.7 ; si elle manque, demander ses motifs à la propriétaire est une de ses toutes premières questions, avant de proposer un pack ou de régler une pose. Elle ne les invente pas : la propriétaire les donne au fur et à mesure, personnage par personnage. Les packs proposés (consigne 1) sont choisis pour contenir ces motifs.

## En bref

Une animation de Crossfight a deux publics, et chacun a sa technique. Les autres joueurs voient le pantin articulé, dont les poses sont bonnes mais le rythme à refaire. La joueuse, elle, ne voit aujourd'hui presque rien de son propre geste : ce qui compte le plus pour elle est l'effet à l'écran, puis ses mains et son arme.

- **Vue extérieure, le métier.** Un coup se lit en quatre poses (armement, contact, suivi, retour). Le coup lui-même est très bref ; c'est la tenue avant et après qui donne le poids. Les jeux de combat figent le jeu de 8 à 15 images à l'impact, soit 3 à 5 ticks (section 1).
- **Vue extérieure, la méthode.** Garder le pantin en objets affichés et lui ajouter une ligne de temps : une pose calculée par tick, des courbes, des repères pour dégâts et sons, un arrêt sur l'impact, puis coudes et genoux si besoin. Premier essai : le Contre de Marth (section 4).
- **Vue subjective, les effets à l'écran d'abord.** Un effet d'écran du pack, allumé par le serveur, a été essayé en jeu en 26.3 : il se charge, reste fluide, passe sous l'interface et tient avec Sodium et Iris (section 5.6).
- **Vue subjective, les mains ensuite.** L'objet tenu peut montrer des bras et une arme et passer par une suite de poses jouée par le client, à 20 poses par seconde, sans fondu. Vérifié dans le client 26.3, pas essayé en jeu (sections 2.4 et 6).
- **Effets visuels, pour les deux vues.** De vraies images animées plutôt que les particules de Minecraft, achetées ou reprises de packs tout faits et adaptées ; peu de grandes formes nettes, pic immédiat, dissipation courte. Liste d'achat d'environ 69 $ en section 5.5, avec un point de licence à régler avant de payer.
- **Ce que les deux vues partagent.** Les temps forts tombent sur le même tick dans les deux vues : la ligne de temps du pantin sert de partition à l'effet d'écran et au geste de main.
- **Ce qui manque.** Le détail, écran par écran, de ce que font Valorant et Overwatch n'a pas de source écrite. L'effet à planche d'images, les paliers d'entrée et de sortie et tous les gestes de main ne sont pas essayés en jeu. La liste d'achat couvre mal les effets d'écran (traits de vitesse, bords animés). Le prototype de comparaison de la vue extérieure (section 4.5) attend une décision.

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

### 2.4 Pour la vue subjective (première personne)

Le meilleur levier en 26.3 est l’objet tenu lui-même : sa définition dans le pack peut le déplacer, le tourner et le remplacer selon des valeurs que le client calcule seul à chaque image, donc sans latence ni saccade. Minecraft Java 26.3 est sortie le 15 septembre 2026 (pack de ressources au format 97.1) ; 26.4 existe depuis le 8 décembre. [Java Edition 26.3](https://minecraft.wiki/w/Java_Edition_26.3), [Java Edition 26.4](https://minecraft.wiki/w/Java_Edition_26.4)

Deux niveaux de preuve ci-dessous : « doc » = lu dans la page citée ; « jar » = lu dans le jar `paper-api:26.3.build.273-stable` que le projet compile. Rien n’a été essayé en jeu.

#### Les techniques, une par une

| Technique | Ce qu’elle permet | Limites | Preuve |
| --- | --- | --- | --- |
| Réglages `display` du modèle (`firstperson_righthand`, `firstperson_lefthand`) | Composer la pose de repos à l’écran : translation jusqu’à ±80, échelle jusqu’à 4, rotation libre | Fixe : une pose par modèle | doc : [Model](https://minecraft.wiki/w/Model) |
| Champ `transformation` des définitions d’objet (depuis 26.1) | Déplacer, tourner, agrandir n’importe quel modèle depuis `assets/<ns>/items/*.json`, sur les types `model`, `composite`, `select`, `condition`, `range_dispatch`. Les transformations parent et enfant se composent | Statique : pas de liaison à une valeur continue, pas de fondu entre deux paliers | doc : [Items model definition](https://minecraft.wiki/w/Items_model_definition), [Java Edition 26.1](https://minecraft.wiki/w/Java_Edition_26.1) |
| `range_dispatch` sur `cooldown`, `use_duration`, `use_cycle`, `custom_model_data` | Choisir un palier (modèle + transformation) selon une valeur. `cooldown` va de 1 à 0 pendant une recharge ; `use_duration` compte les ticks d’usage (clic droit tenu) | Paliers discrets. L’évaluation à chaque image par le client, sans paquet, n’est pas écrite noir sur blanc dans la doc : à confirmer en jeu | doc : [Items model definition](https://minecraft.wiki/w/Items_model_definition) |
| `Player#setCooldown(Key, int)` + composant `use_cooldown` (`cooldown_group`) | Un seul appel serveur lance une recharge sur un groupe ; tous les objets du groupe voient leur valeur `cooldown` défiler côté client | Dessine aussi le voile de recharge sur l’icône dans la barre ; une animation = une durée fixée au lancement | jar (signature) ; doc : [Data component format](https://minecraft.wiki/w/Data_component_format) |
| `condition` et `select` : `display_context`, `view_entity`, `main_hand`, `using_item`, `keybind_down`, `selected` | Montrer un modèle différent en vue subjective et en vue extérieure, ou seulement à celle qui tient l’objet ; réagir à une touche sans le serveur | `keybind_down` lit la touche du client : aucun contrôle serveur | doc : [Items model definition](https://minecraft.wiki/w/Items_model_definition) |
| `hand_animation_on_swap: false`, `swap_animation_scale` | Empêcher l’objet de descendre et remonter quand le serveur change ses composants ; ou au contraire régler la vitesse de cette descente | Sans ce champ, tout changement de composant (même `custom_model_data`) rejoue la descente. Seule la définition du nouvel objet compte | doc : [Java Edition 1.21.4](https://minecraft.wiki/w/Java_Edition_1.21.4), [Items model definition](https://minecraft.wiki/w/Items_model_definition) |
| Composants `attack_animation` et `interact_animation` (nouveaux en 26.3, remplacent `swing_animation`) | Choisir le geste du bras au clic gauche et au clic droit : `whack`, `stab` ou `none`, et sa durée en ticks. `none` laisse la place à une animation maison | Trois gestes seulement | doc : [Java Edition 26.3](https://minecraft.wiki/w/Java_Edition_26.3) ; jar (`ATTACK_ANIMATION`, `INTERACT_ANIMATION`) |
| Composant `consumable` (`animation`, `consume_seconds`) | Une pose d’usage tenue au clic droit : `block`, `bow`, `spear`, `trident`, `crossbow`, `spyglass`, `brush`, `toot_horn`, `eat`, `drink`, `bundle`, `none` | Ralentit la marche pendant l’usage (réglable par `use_effects.speed_multiplier`) | doc : [Data component format](https://minecraft.wiki/w/Data_component_format) ; jar |
| Objet invisible envoyé à la joueuse seule (type `empty`) | Cacher ou remplacer ce qu’elle tient, pour elle seule, sans toucher l’inventaire | Déjà fait par `ClientSlots` ; l’inventaire renvoyé par le serveur l’écrase, il faut re-masquer | doc pour `empty` ; code du projet |
| Objets affichés (`item_display`) près de la caméra | Modèles libres, interpolés (`interpolation_duration`, `teleport_duration` de 0 à 59), visibles par joueur (`hideEntity` / `showEntity`) | Suivi par téléportation : au moins 1 tick de retard plus le ping, donc saccades quand on tourne la tête. Un passager n’hériterait pas du regard (lu en extrait seulement). `billboard: center` comme ancrage caméra : non vérifié | doc : [Display](https://minecraft.wiki/w/Display), [Docs Paper](https://docs.papermc.io/paper/dev/display-entities/) |
| Rotation relative de la caméra (`Player#setRotation(Angle, Angle)`, `TeleportFlag.Relative.YAW/PITCH`) | Recul et secousse : le client ajoute l’angle à son regard, sans le figer | Chaque à-coup est un paquet : 1 tick de résolution. À doser (nausée) | jar (signatures) ; comportement relatif : [javadoc Player 26.4.1](https://jd.papermc.io/paper/org/bukkit/entity/Player.html) |
| `Player#sendHurtAnimation(float)` | Bascule de caméra dans une direction | Le curseur « Damage Tilt » du client peut l’annuler | jar ; [Options](https://minecraft.wiki/w/Options) |
| Effets d’écran du pack (`/posteffect`, nouveau en 26.3) | Le serveur applique à une joueuse un effet de `assets/<ns>/post_effect` : flou, inversion, ou un effet écrit pour le projet (flash, vignette, aberration) | Shaders à écrire au format 26.3 ; non testé avec Sodium ou Iris | doc : [Commands/posteffect](https://minecraft.wiki/w/Commands/posteffect) ; jar (`Player#postEffects()`) |
| Champ de vision | Pas d’attribut dédié. La vitesse de déplacement l’élargit (non vérifié dans la doc) | Le curseur « FOV Effects » du client l’atténue ou l’annule | doc : [Attribute](https://minecraft.wiki/w/Attribute), [Options](https://minecraft.wiki/w/Options) |
| Vue spectateur sur une entité (`setSpectatorTarget`) | Cinématique : la caméra suit une entité | Mode spectateur obligatoire : plus de contrôle, plus de HUD, plus de main | doc : [Spectator](https://minecraft.wiki/w/Spectator) |
| Shaders de base du pack (`core/item`) | Tout, en théorie : déformer l’objet tenu, y dessiner des bras | Non supporté par Mojang. Refondus en 1.21.5, 1.21.6, 26.1, 26.2 et encore en 26.3 (`#include`, `location` obligatoire) : tout pack antérieur est cassé | doc : [Shader](https://minecraft.wiki/w/Shader), [Java Edition 26.3](https://minecraft.wiki/w/Java_Edition_26.3) |
| Textures animées (`.png.mcmeta`) | Lueur, respiration, éclat qui court sur une lame | Horloge globale : on ne peut pas la lancer à un instant choisi (non vérifié dans la doc) | doc : [Resource pack](https://minecraft.wiki/w/Resource_pack) |
| Bras au skin du personnage | Aucun modèle spécial « bras de joueur » : seul `player_head` lit un skin. Les bras doivent être des modèles du pack | Le projet les a déjà (`pose/<perso>_arm_r`) | doc : [Items model definition](https://minecraft.wiki/w/Items_model_definition) |

#### Ce que les autres font déjà

Aucun plugin serveur trouvé ne documente un vrai mode « première personne » : tout passe par l’objet tenu, ou par un shader.

| Projet | Ce qu’il fait | Limite pour nous |
| --- | --- | --- |
| [WeaponMechanics, skins](https://cjcrafter.gitbook.io/weaponmechanics/weapon-modules/skin) | Un modèle par état de l’arme (repos, visée, rechargement, course), changé par le serveur | Des poses, pas une animation ; pas de mains |
| [WeaponMechanics, recul](https://cjcrafter.gitbook.io/weaponmechanics/weapon-modules/shoot/recoil) et [secousse](https://cjcrafter.gitbook.io/mechanics/mechanics/camera-shake) | Recul lissé sur plusieurs ticks ; secousse en sinus amorti (1,2° d’amplitude, environ 30 ticks) | Bon modèle de réglages à reprendre |
| [MythicMobs](https://wiki.mythiccraft.io/mythicmobs/skills/mechanics) | Mécaniques `Recoil` (pitch de -10 à 10), `CinematicCamera`, écran noir, totem | La caméra cinématique retire le contrôle au joueur |
| [Colourful Calibers Legacy](https://modrinth.com/project/Y8QPWAgn) | 16 armes animées (sortie, tir, rechargement) avec bras au skin, sans mod | Figé en 1.20.4 ; technique non décrite |
| [objmc](https://github.com/Godlander/objmc) et [Vanilla Viewmodels](https://modrinth.com/datapack/viewmodels) | Bras et arme animés sommet par sommet dans un shader du pack, lecture pilotée par la couleur de l’objet. Le rendu le plus proche d’un jeu de tir | Shader non supporté par Mojang, ne marche pas avec un shader Iris actif, à refaire à chaque refonte du rendu |
| [JNNGL, vanilla-shaders](https://github.com/JNNGL/vanilla-shaders) | Mains au skin ajoutées aux modèles d’objet, par shader | Fait pour 1.21.4, non porté |
| [BetterModel](https://modrinth.com/plugin/bettermodel), [ModelEngine](https://wiki.mythiccraft.io/modelengine/Skills/Mechanics), [Animated Java](https://github.com/Animated-Java/animated-java) | Modèles Blockbench animés en objets affichés, vus de l’extérieur | Rien pour la vue subjective : même famille que le pantin du projet |
| [NexoAddon, totem](https://nexoaddon.gitbook.io/docs/commands/totemcommand) | Rejoue l’animation plein écran du totem avec un modèle au choix | Une seule animation, toujours la même trajectoire |
| [ScreenEffects](https://modrinth.com/datapack/screeneffects) | Séquences d’images plein écran par police | Même principe que `EffectHud.rush`, déjà dans le projet |

La séquence de modèles jouée par le client (ci-dessous) n’est documentée par aucun projet trouvé : c’est une déduction à prototyper.

#### La combinaison qui compte

Déduction, à prouver par un prototype : une définition d’objet dont la racine est un `range_dispatch` sur `cooldown`, avec une vingtaine de paliers portant chacun sa `transformation` (et au besoin un autre modèle), donne une animation image par image jouée par le client. Le serveur n’envoie qu’un ordre : « recharge de 12 ticks sur le groupe `crossfight:anim_marth_contre` ». L’objet garde `hand_animation_on_swap: false` et `attack_animation: none` pour que rien de Minecraft ne se superpose.

Ce que cela règle : la latence (un seul paquet au départ), les saccades en tournant la tête (l’objet tenu est collé à la caméra par le client), la visibilité (un `select` sur `display_context` réserve l’animation à la vue subjective). Ce que cela ne règle pas : pas de fondu entre paliers, et 20 paliers par seconde au plus (un par tick) : le geste a un rendu « image par image », à adoucir par les mouvements lissés de Minecraft joués en même temps ; et une animation lancée ne s’interrompt qu’en relançant une recharge.

#### Ce qui n’a pas pu être vérifié

- Vérifié depuis, dans le client 26.3 officiel (classe `Cooldown` du jar) : la valeur `cooldown` est lue sans fraction de tick, et `use_duration` compte des ticks entiers. Une séquence avance donc de 20 paliers par seconde au plus, sans fondu. Les mouvements que Minecraft joue lui-même (geste du bras, descente à la sortie d’arme, pose d’arc ou de lance) sont, eux, lissés à chaque image.
- Le nombre de paliers qu’un `range_dispatch` supporte sans coût visible, et le rendu exact de `transformation` en `firstperson_righthand`.
- La borne de rotation des pavés d’un modèle d’objet : le wiki se contredit (libre depuis 1.21.11, ou encore -45 à 45).
- Le comportement d’un objet affiché passager du joueur en vue subjective.
- Les signatures Paper lues en ligne sont celles de 26.4.1 ; celles marquées « jar » sont bien de 26.3.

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

### Pour la vue subjective

Toutes les animations actuelles sont pensées pour être vues de l’extérieur : la joueuse qui lance une capacité ne voit, elle, presque rien de son propre geste. Lu dans le dépôt (branche `main`, API Paper `26.3.build.273`, pack au format 97).

| Brique | Fichier | Ce qu’elle fait | Intérêt pour la vue subjective |
| --- | --- | --- | --- |
| Pantin articulé | `src/main/java/com/kiokouwhite/crossfight/util/Puppet.java` | Sept objets affichés (tête, torse, bras, jambes, objet tenu) téléportés chaque tick sur le joueur invisible ; poses interpolées en quelques ticks | Caché à sa propre joueuse (`animations.voir-son-pantin: false`) : « à la première personne les pièces seraient dans sa caméra ». Mais les modèles de bras au skin du personnage (`pose/<perso>_arm_r`, `_arm_l`) existent déjà et peuvent resservir |
| Poses | `src/main/resources/poses.txt` (1 547 lignes) | Angles par partie, repère du personnage, pensés pour la silhouette entière | Donne les temps forts de chaque capacité (armé, frappe, tenue) et leurs durées en ticks dans le code : la vue subjective doit tomber sur les mêmes instants |
| Masquage des objets | `Puppet.hideOwnItems`, `util/ClientSlots.java` | Envoie à la joueuse seule un objet invisible (`items/hidden.json`, modèle `minecraft:empty`) dans sa main, sans toucher son inventaire | Exactement le mécanisme qu’il faut pour remplacer, pour elle seule, ce qu’elle tient par un objet animé |
| États de modèle | `util/Models.java` (`look`) | Change `custom_model_data.strings[0]` de l’arme ; la définition d’objet du pack choisit le modèle (arc bandé en 3 temps) | Déjà une animation par changement de modèle visible en vue subjective ; c’est la base de l’approche « séquence de modèles » |
| Armes 3D | `tools/build_falchion.py`, `tools/build_armes.py`, `tools/weapon_kit.py` | Modèles en pavés depuis Blockbench, avec réglages `display` copiés de l’épée et de l’arc de Minecraft (`firstperson_righthand` : rotation 0, -90, 25 ; échelle 0,68) | La pose de repos en vue subjective est celle de Minecraft : rien n’a encore été composé pour l’écran |
| Icônes et recharge | `tools/build_icones.py`, `tools/build_recharge.py`, `hud/CooldownIcons` | Définition d’objet qui choisit l’icône grise et le nombre selon `custom_model_data.floats` | Preuve que le pack sait déjà sélectionner un modèle par valeur numérique |
| Effets d’écran | `hud/EffectHud.java` (`rush`, `cold`), `tools/build_vitesse_ailes.py` | Images plein écran en séquence (6 images, 2 ticks chacune) posées sur l’écran de la joueuse | Seul effet déjà pensé pour celle qui joue ; couche « écran » réutilisable pour les ultimes |
| Ailes de Yuki | `util/AngelWings.java` | Deux objets affichés suivant le dos, battement calculé chaque tick, interpolation de 2 ticks | Montre le coût réel du suivi par téléportation : 1 tick de retard, acceptable dans le dos, gênant devant la caméra |
| Atelier | `tools/atelier_animations.py`, `tools/pose_preview.py` | Page qui rejoue les poses en 3D et permet de les régler | À étendre d’une vue « caméra du joueur » pour régler les poses de mains sans lancer le jeu |

Ce qui manque : une pose de repos composée pour l’écran, des mains visibles, une animation de sortie d’arme, un geste visible par la joueuse à chaque capacité, et le recul ou la secousse de caméra associés.

## 4. Une méthode pour la vue extérieure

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

### 5.6 Effets à l’écran pendant une capacité (première personne)

Pour l’effet d’état qu’on voit sur son propre écran (bords électriques, traits de vitesse, monde étiré pendant une course), Minecraft 26.3 a un outil fait pour ça : les effets d’écran du pack, que le serveur allume et éteint joueuse par joueuse, et que le client redessine à chaque image. Contrairement aux gestes de main, cette couche n’est pas limitée à 20 poses par seconde. Cadrage du 31 décembre 2026 : c’est cette couche qui compte le plus, avant le geste des mains.

#### Ce que font les jeux

Limite de cette partie : aucune page lue ne décrit en détail ce que voit la joueuse pendant la course de Neon, ni pour Jett, Reyna, Tracer ou Sombra, et aucun article d’artiste de Riot ou Blizzard sur les effets d’écran n’a été trouvé. Les principes ci-dessous sont sourcés ; leur application aux bords d’écran est une déduction.

- **Un effet par spectateur.** Overwatch distingue pour chaque état une version « première personne », une version vue par les alliés et une version vue par les ennemis ; la Forme spectrale de Reaper a une version propre à celui qui la joue, le sprint de Soldier: 76 n’en a pas. [Workshop, effets d’état](https://workshop.codes/wiki/articles/workshop+extensions+-+buff+status+effects+reference+sheet)
- **La lisibilité avant le spectacle.** Riot privilégie la lisibilité à qualité égale ; l’ultime de Viper utilisait un effet de plein écran. [Riot, shaders et clarté de jeu](https://www.riotgames.com/en/news/valorant-shaders-and-gameplay-clarity) La clarté, c’est « comprendre ce qui se passe et y répondre », avec une hiérarchie et un bruit minimal. [Riot, Clarity in League](https://www.leagueoflegends.com/en-us/news/dev/clarity-in-league/) « Si tout est important, rien ne l’est. » [RealTimeVFX](https://realtimevfx.com/t/anatomy-of-a-league-of-legends-missile-part-2-what-are-we-communicating-with-our-vfx/13062)
- **Trois temps.** Anticipation, impact, dissipation ; l’impact tombe dans le premier quart de la durée, et une lueur qui décroît annonce la fin. Éviter le blanc pur, sauf pour un éclat instantané. [VFX Apprentice, d’après le guide de style de Riot](https://www.vfxapprentice.com/blog/10-league-of-legends-vfx-design-tips)
- **La vitesse est surtout un effet.** Une démonstration passe le champ de vision de 90° à 140° avec un flou radial et quelques particules : la vitesse réelle ne change pas, la sensation si. [80.lv](https://80.lv/articles/see-how-you-can-fake-extreme-speeds-in-unreal-engine-5)
- **Exemples chiffrés (Apex).** Wraith : 0,8 s d’activation, 4 s d’état, écran en niveaux de gris, les autres ne voient qu’une traînée bleue. Bloodhound : le champ de vision s’élargit à l’activation puis revient peu à peu. [wiki Wraith](https://apexlegends.wiki.gg/wiki/Wraith), [wiki Bloodhound](https://apexlegends.wiki.gg/wiki/Bloodhound)
- **Neon.** Sa course n’a pas de durée fixe mais une jauge qui se vide, affichée en bas de l’écran ; elle baisse son arme pour courir. [TechRadar](https://techradar.com/how-to/valorant-neon-guide-everything-you-need-to-know-from-abilities-story-and-tips), [Kotaku](https://kotaku.com/new-agent-neon-brings-sprinting-and-sliding-to-valorant-1848310530) L’électricité a été choisie parce qu’elle « se prêtait à l’idée de vitesse », pour un caractère « piquant » et sur ses gardes. [Riot, Neon et Zeri](https://playvalorant.com/en-us/news/dev/co-developing-neon-zeri/) Non sourcé, de mémoire : des arcs bleus à pointes jaunes sur les bords gauche et droit, les mains chargées, un léger élargissement du champ de vision, le centre dégagé.
- **La forme porte l’intention.** Les sorts forts sont « plus grands, plus brillants, aux formes plus aiguës » ; un soin ne doit pas paraître menaçant. [RealTimeVFX](https://realtimevfx.com/t/anatomy-of-a-league-of-legends-missile-part-2-what-are-we-communicating-with-our-vfx/13062)
- **Confort et photosensibilité.** Pas plus de trois éclats par seconde sur 20 à 25 % de l’écran ; les bandes contrastées en mouvement, radiales comprises, sont à risque ; secousses, flou et traits de vitesse doivent être réglables (Halo Infinite : de 0 à 100 %). [Xbox XAG 117](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/117), [XAG 118](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/118), [Game Accessibility Guidelines](https://gameaccessibilityguidelines.com/avoid-flickering-images-and-repetitive-patterns/)

Déductions pour Crossfight :

- Un effet d’état a cinq couches : mains et arme, écran, caméra (champ de vision, secousse), particules dans le monde, son. Les trois premières sont pour la joueuse seule ; les autres joueurs voient une version sobre (le pantin et ses particules).
- L’effet d’écran est un élément secondaire : en périphérie, peu opaque, valeurs moyennes, centre intact. L’éclat fort est réservé à l’entrée.
- Structure : entrée brève avec un coup de champ de vision, boucle discrète tant que l’état dure, sortie par dissipation ; le temps restant se lit sur l’interface et dans une boucle qui faiblit.
- La forme et le rythme disent le personnage : arcs anguleux et nerveux pour une sprinteuse, volutes lentes pour une ombre, plumes pour Yuki.
- À corriger dans la recette d’essai : ses éclairs changent de tracé 14 fois par seconde et ses traits sont des bandes radiales mobiles, soit le motif que les règles de photosensibilité déconseillent. Version de jeu : tracé changé 3 fois par seconde au plus, contraste baissé, surface limitée, et un réglage d’intensité par joueuse.

#### Ce que 26.3 permet (lu dans le client officiel et le jar Paper)

| Point | Ce qui est établi | Preuve |
| --- | --- | --- |
| Déclenchement | `player.postEffects().add(clé)` et `.remove(clé)`, ou la commande `/posteffect add <joueurs> <effet>`. Un paquet dédié existe (`ClientboundPostEffectsPacket`). Plusieurs effets peuvent être actifs ensemble | jar Paper 26.3 ; client 26.3 ; [Commands/posteffect](https://minecraft.wiki/w/Commands/posteffect) |
| Où vit l’effet | `assets/<espace>/post_effect/<nom>.json` : une suite de passes, chacune avec un shader de fragment du pack (`assets/<espace>/shaders/post/<nom>.fsh`) | client 26.3 (effets `invert`, `blur`) |
| Animation fluide | Un shader d’écran peut inclure `globals.glsl` et lire `GameTime` : l’effet bouge à chaque image, pas à chaque tick. L’effet `blur` de Minecraft le fait déjà | client 26.3 (`post/box_blur.fsh`) |
| Monde déformé | La passe lit l’image du jeu (`minecraft:main`) : étirement, irisation, flou, teinte, désaturation sont possibles | client 26.3 (`post/invert.fsh`) |
| Réglages par effet | Chaque passe reçoit des valeurs fixes écrites dans le JSON (`float`, `vec2`, `vec3`, `vec4`, entiers, matrice) : une couleur par personnage = un petit fichier JSON, le même shader | client 26.3 (`UniformValue`) |
| Images du pack | Une passe peut lire une texture du pack (`location`, `width`, `height`, `bilinear`) : un dessin d’éclair ou de plumes peint à la main plutôt que calculé | client 26.3 (`PostChainConfig$TextureInput`) |
| Mémoire d’une image à l’autre | Une cible interne peut être `persistent` : traînées, rémanence, et sans doute montée progressive | client 26.3 (`PostChainConfig$InternalTarget`) ; usage non essayé |
| Profondeur | Une entrée peut demander le tampon de profondeur (`use_depth_buffer`) : effet plus fort au loin qu’au près | client 26.3 ; usage non essayé |

#### Limites connues

- **Pas d’horloge par déclenchement.** Le shader connaît l’heure du jeu, pas l’instant où l’effet a été allumé. L’entrée et la sortie se font donc par paliers : le serveur passe d’un effet à 25 % à un autre à 50 %, puis 75 %, puis 100 %, un par tick. La boucle, elle, reste fluide.
- **Format récent et mouvant.** Les shaders ont changé de format en 26.3 (`#include`, `location` obligatoire) et encore en 26.4. Un effet d’écran est cependant un fichier court et isolé, bien moins fragile qu’un remplacement des shaders de base.
- **Essai en jeu.** C’était à vérifier à la rédaction ; l’essai du 31 décembre 2026 (plus bas) a levé le chargement, l’ordre de dessin, la fluidité et la tenue avec Sodium et Iris. Reste le coût sur une petite machine.
- **Confort.** Effet confiné aux bords, centre intact, intensité réglable et désactivable dans `config.yml`.

#### Les autres moyens, pour comparer

| Moyen | Pour | Contre |
| --- | --- | --- |
| Effet d’écran du pack (ci-dessus) | Fluide, déforme le monde, une recette teintée par personnage | Nouveau, non essayé, dépend du format des shaders |
| Images plein écran en séquence (`EffectHud.rush`, déjà dans le projet) | Marche déjà, indépendant des shaders | Une image toutes les deux ticks, ne déforme pas le monde, beaucoup d’images à produire |
| Textures animées sur l’objet tenu et les bras | Lueur et éclairs sur les mains, fondus entre images par le client | Limité à la surface du modèle ; horloge globale |
| Particules envoyées à la joueuse seule | Étincelles, plumes ou traits dans le monde, près de la caméra | Dans le monde, pas collées à l’écran |
| Champ de vision | La vitesse de déplacement l’élargit toute seule | Le curseur « FOV Effects » du client peut l’annuler |

#### Deux essais prêts

- [Aperçu des effets d’écran de capacité](https://claude.ai/artifact/Qv3otzVxV74zs3pXk8Djp8) : le même effet de vitesse en effet d’écran fluide et en images posées, avec intensité, couleur et déformation réglables. Maquette de navigateur, pas Minecraft. Source : `docs/recherche/apercu-effets-ecran.html`.
- Mini-pack `docs/recherche/essai-effet-ecran/` : la même recette au format 26.3 (`essai:vitesse_rose`, `_cyan`, `_or`, et les paliers 25, 50, 75 %), à lancer par `/posteffect`. Écrit d’après les effets d’origine du client, mais ni compilé ni chargé par un client : à essayer.

#### Résultat de l’essai en jeu (31 décembre 2026)

Le mini-pack `essai-effet-ecran` a été essayé dans un client 26.3 avec `/posteffect`. L’approche « effet d’écran du pack » est donc validée pour la couche écran.

| Question | Résultat |
| --- | --- |
| Le pack se charge-t-il ? | Oui, sans erreur, du premier coup (`pack.mcmeta` au format 97, shader écrit d’après les effets d’origine) |
| Ordre de dessin | L’effet passe sous la barre d’objets et le viseur : l’interface reste nette |
| Fluidité | Fluide |
| Sodium et Iris | L’effet marche encore |

Reste à éprouver : les paliers d’entrée et de sortie enchaînés tick par tick depuis le plugin, le coût sur une petite machine, la main et l’objet tenu (pris dans l’effet ou non), et la version adoucie des éclairs.

#### Version de jeu de l’effet (31 décembre 2026, pas encore essayée)

Effet provisoire : ses éclairs et ses traits sont calculés par le shader, ce que les consignes écartent par défaut. Il sert à régler le rythme (entrée, boucle, paliers de sortie) en attendant des planches toutes faites ; sa structure et ses paliers se reprennent tels quels avec le shader `planche.fsh`.

Le dossier `docs/recherche/essai-effet-ecran/` contient maintenant la version à brancher sur une capacité ; l’aperçu joue la même.

- **Éclairs adoucis.** Leur ligne ondule en continu et leurs tronçons changent 3 fois par seconde au plus, en fondu (14 fois par seconde dans la première version). Traits de vitesse moins contrastés.
- **Entrée.** `essai:vitesse_<couleur>_entree` : pleine intensité et un éclat sur les bords, à tenir 2 ticks.
- **Boucle.** `essai:vitesse_<couleur>_8`, tant que la capacité dure.
- **Sortie.** `_7` à `_1`, un palier par tick, puis plus rien.
- **Intensité par joueuse.** Plafonner le palier (50 % : ne pas dépasser `_4`).
- **Une couleur de plus** : une ligne dans `generer.py`, qui réécrit les 30 fichiers d’effet. Une autre matière (plumes, fumée, feu) : un autre shader sur le même modèle.

La notice `LISEZMOI.md` du dossier donne l’esquisse du code côté plugin (`player.postEffects()`), non compilée : c’est le travail des sessions d’animation.

#### Des effets tout faits plutôt que dessinés par le code

Préférence fixée le 31 décembre 2026, valable pour la première comme pour la troisième personne : acheter ou reprendre des éléments déjà faits et les adapter, même prévus pour d’autres jeux ou moteurs ; de vraies images animées image par image plutôt que les particules de Minecraft ; et une liste claire de ce qu’il faut installer ou acheter.

**Comment ça se branche.** Les effets vendus pour les jeux sont presque toujours des planches : une grille d’images qui, lues l’une après l’autre, font l’animation. Un effet d’écran de 26.3 peut lire une image du pack (`assets/<espace>/textures/effect/<nom>.png`, déclarée dans la passe par `location`, `width`, `height`). Le shader `planche.fsh` du mini-pack ne dessine rien : il pose six images de la planche sur les bords, les fait défiler à 20 images par seconde, peut les recolorer, et étire le monde. Changer d’effet, c’est changer de planche et quatre nombres (colonnes, lignes, nombre d’images, cadence).

**Essai prêt, pas encore lancé en jeu.** `essai:planche_flamme_bleue` (et `_rose`, `_cyan`, `_or` recolorées, `_moitie` à demi-intensité). La planche vient du [Free Pixel Effects Pack](https://opengameart.org/content/free-pixel-effects-pack) de CodeManu, licence CC0 : gratuite, sans crédit obligatoire, et autorisée dans le dépôt public. C’est un petit effet en pixel art, choisi pour prouver la technique, pas pour son rendu. L’aperçu le montre (réglage « Matière »).

**Ce qu’il faut installer ou acheter.**

| Besoin | Quoi | Coût |
| --- | --- | --- |
| Faire marcher la technique | Rien : Minecraft 26.3 et le pack du serveur suffisent. Aucun plugin, aucun mod | 0 |
| Planches pour démarrer | Packs CC0 d’OpenGameArt (CodeManu : 20 et 22 effets ; Kenney : 80 images fixes). Peuvent aller dans le dépôt public | 0 |
| Planches de qualité « jeu de tir » (éclairs, fumée, feu, traits de vitesse en haute définition) | À acheter : packs de planches d’effets sur itch.io, Unity Asset Store ou Fab. Aucun n’est encore choisi | Variable, non relevé |
| Fabriquer ses propres planches à partir d’effets existants | [Effekseer](https://effekseer.github.io/en/) (gratuit, exemples CC0) ; TimelineFX (payant, images libres d’usage commercial d’après le relevé de la section 5.3) | 0 à 40 $ environ |

**Règles pour tout achat** (relevé détaillé des catalogues, prix et licences : sections 5.3 et 5.5) :

- Ce qui est acheté va dans le pack privé (`resourcepack-prive/`), jamais dans le dépôt.
- La licence doit permettre d’envoyer les images aux joueurs dans le pack de ressources. Beaucoup autorisent l’image « incorporée dans un jeu » mais interdisent de redistribuer les fichiers : un pack de ressources est une archive que chaque joueur peut ouvrir, donc ce cas est incertain et se vérifie licence par licence avant d’acheter.
- Préférer les planches sur fond transparent ou noir, en grille régulière, avec le nombre d’images indiqué.
- La section 5.3 déconseille les packs d’effets vendus pour Minecraft (MCModels) : ils demandent des plugins payants et n’annoncent pas la 26.3.

La liste d’achat de la section 5.5 vaut pour les deux vues, puisque les mêmes planches servent à l’écran et dans le monde.

### 5.7 Une thématique visuelle par personnage

Décision de la propriétaire du projet, le 2 janvier 2027 : chaque personnage a sa thématique visuelle, c'est-à-dire un petit nombre de motifs qui reviennent dans toutes ses animations et n'appartiennent qu'à lui. On doit reconnaître qui lance une capacité à ses effets, sans voir le personnage ni lire son nom.

| Personnage | Motifs | Déjà dans le projet |
| --- | --- | --- |
| Netsu | Papillons ; formules mathématiques | Traînée et Nuée de papillons, espace calculé de la Vision Trigonométrique |
| Yuki | Flocons de neige ; sang | Ailes blanches qui rougissent (`util/AngelWings.java`) |
| Les autres | Donnés par la propriétaire au fur et à mesure, au moment où on anime le personnage | |

**Ce que la thématique commande.**

- **Tous les effets d'un personnage, dans les deux vues.** Le coup, l'impact, l'aura et la traînée que voient les autres (sections 5.1 à 5.4), et l'effet à l'écran, les mains et l'arme que voit la joueuse (sections 5.6 et 6). Un effet d'écran de Netsu est fait de papillons et de formules, pas d'éclairs génériques ; celui de Yuki, de flocons et de sang.
- **La matière avant la couleur.** La règle d'identité de la section 5.4 (une teinte dominante, un accent, une forme signature) reste, mais la thématique passe d'abord : ce sont les motifs qui donnent la forme signature, la teinte vient ensuite.
- **Deux motifs, deux rôles.** Quand un personnage en a deux, ils ne font pas le même travail : l'un peut porter l'état qui dure et l'autre le temps fort (entrée, impact, ultime). La répartition se décide par personnage, avec la propriétaire.
- **Le choix des packs.** Les packs proposés avant toute fabrication (consigne 1) sont cherchés pour ces motifs : planches de papillons, de flocons, d'éclaboussures, de symboles. La liste d'achat de la section 5.5, faite par type d'effet (coup, impact, feu, foudre), est à compléter par thématique.
- **La lisibilité ne cède pas.** Un motif ne couvre pas le centre de l'écran, ne masque pas la zone réelle d'un coup, et respecte les règles de confort (section 5.6). Le sang de Yuki, en grand et en rouge vif, tombe sous la règle qui écarte les grands aplats rouges clignotants : il s'emploie en formes nettes et brèves.

**Pour la session qui anime un personnage.** Elle lit sa ligne du tableau. Si elle est vide, sa première question à la propriétaire porte sur les motifs du personnage ; elle les inscrit ici dès la réponse, pour les sessions suivantes. Elle n'emprunte pas les motifs d'un autre personnage, même pour un effet provisoire.

Non fixé à ce jour : les motifs des personnages autres que Netsu et Yuki, et la répartition des deux motifs de chacune entre l'état qui dure et le temps fort.

## 6. La vue subjective : mains et arme

Ce que la joueuse voit de ses propres mains et de son arme. Les effets à l’écran, prioritaires, sont en section 5.6 ; ce que Minecraft permet est en section 2.4.

### 6.1 Le métier : comment les studios animent la vue subjective

Les jeux de tir à héros n’animent pas le corps du personnage pour la joueuse : ils animent des bras et une arme faits exprès pour sa caméra, trichés pour l’écran, et seuls les temps forts coïncident avec ce que voient les autres. Chaque fait ci-dessous est suivi de la page lue ; les déductions sont regroupées à la fin de chaque partie. Aucune conférence n’a été visionnée : seulement des comptes rendus écrits.

#### Des bras à part, faux vus de l’extérieur

- Chez Blizzard, poser la caméra à hauteur de tête sur l’animation extérieure donnait un résultat faible. Chaque héros a donc un jeu d’animations subjectives dédié, fait de morceaux du modèle (bras, buste, jambe pour les coups de pied). [4Gamer, compte rendu GDC 2017](https://www.4gamer.net/games/280/G028066/20170228101/)
- Vues de l’extérieur, ces animations sont fausses : la main droite de Reinhardt traverse sa main gauche, le bras de Winston ne touche jamais le sol. Ce qui est hors champ n’est pas animé. [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- Dans Valorant, les animations, effets et sons d’un skin n’existent que pour celle qui le tient ; les autres ne voient que le modèle. [Riot, skins d’armes](https://playvalorant.com/en-us/news/dev/the-craft-and-fantasy-of-valorant-weapon-skins)
- Dans Halo 2, le tir en vue subjective « partage son minutage » avec l’animation extérieure. [Microsoft Learn, Halo 2](https://learn.microsoft.com/en-us/halo-master-chief-collection/h2/art/animation/animationsfpanims)
- Dans Source, les bras sont un modèle distinct de l’arme, pour changer de mains sans refaire l’arme. [GMod Wiki](https://wiki.facepunch.com/gmod/Using_Viewmodel_Hands)
- Unreal prévoit une représentation « monde », invisible pour la joueuse, qui porte les ombres et les reflets à la place des bras subjectifs. [Epic, First Person Rendering](https://dev.epicgames.com/documentation/unreal-engine/first-person-rendering)

Déduction : la norme est « bras dédiés pour soi, corps complet pour les autres ». C’est exactement la séparation que Crossfight a déjà à moitié : le pantin pour les autres, rien pour soi.

#### Un champ de vision propre à l’arme

- Dans Unreal, les objets marqués « première personne » ont leur propre champ de vision et une échelle qui les rétrécit vers la caméra pour ne pas traverser les murs. [Epic](https://dev.epicgames.com/documentation/unreal-engine/first-person-rendering)
- Dans Team Fortress 2, le champ de vision de l’arme vaut 54 par défaut (réglable jusqu’à 70), celui du monde 75 à 90. Une option abaisse les armes pour dégager l’écran. [TF2 Wiki, Viewmodel](https://wiki.teamfortress.com/wiki/Viewmodel)
- L’exemple officiel d’Unity rend les objets tenus sur un calque à part, avec son champ de vision. [UniversalRenderingExamples](https://gitee.com/Unity-Technologies/UniversalRenderingExamples)

Déduction : un champ plus étroit pour l’arme évite que les mains se déforment quand la joueuse élargit le sien. Minecraft fait la même chose : l’objet tenu est dessiné avec un champ de vision fixe, pas celui des options.

#### Les principes d’animation, appliqués à l’écran

- **Composition.** Dans Overwatch, la pointe de l’arme vise le réticule, et la part d’écran occupée dit le poids de l’arme. Le fusil de Widowmaker masquait la droite de l’écran : il a été déplacé. Soldier: 76 recharge de la main gauche parce que la droite bouchait la vue. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/), [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- **Recul.** L’arme vient d’abord vers la joueuse, puis remonte. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/)
- **Exagération.** La lame de Genji s’étire « comme du caoutchouc », la jambe de Zenyatta s’allonge. [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- **Retard de l’arme.** Halo 2 mélange dix poses (bras en avant, en arrière, arme penchée de chaque côté) pour que l’arme traîne derrière le mouvement ; la documentation prévient que « le moindre mouvement fait ou défait » une animation subjective. [Microsoft Learn](https://learn.microsoft.com/en-us/halo-master-chief-collection/h2/art/animation/animationsfpanims)
- **La tête mène.** Dans Modern Warfare 2019, la tête part, l’arme suit. [Activision](https://blog.activision.com/call-of-duty/2019-07/Modern-Warfare-Initial-Intel-Detailing-Advancements-in-Animation-and-Authenticity) Chez Bungie, une caméra immobile fait « flotter » le coup : comme un boxeur, la tête mène la frappe puis sur-corrige. [GameRant](https://gamerant.com/destiny-smooth-fps-boxing/)
- **Référence.** Pour Apex, les animateurs se filment téléphone dans la bouche, parce qu’un geste se lit autrement vu de ses propres yeux, puis amplifient les nuances. [Game Developer](https://www.gamedeveloper.com/art/the-secret-to-apex-legends-gorgeous-first-person-animation-mouth-cameras)
- **Marche.** Le balancement change par héros : foulée longue et lente pour Bastion, petit rebond rapide pour Genji. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/)

Déduction : l’architecture type est une pose de repos fixe, des couches ajoutées par-dessus (tir, marche, retard quand on tourne) et une caméra très peu animée.

#### Durées

Les chiffres officiels sont rares. Seule contrainte publiée par Blizzard : « recharger un revolver en 45 images ». [GDC Vault](https://www.gdcvault.com/play/1024319/) Le tableau vient d’une analyse de presse image par image, cadence non précisée : à lire comme des proportions. [Kotaku](https://kotaku.com/what-destiny-2-and-overwatch-animations-tell-us-about-t-1819716453)

| Coup de mêlée | Extension | Tenue | Retour |
| --- | --- | --- | --- |
| Hunter (Destiny 2) | 6 | \~4 | \~8 à 10 |
| Warlock (Destiny 2) | 5 | \~10 | 8 |
| Titan (Destiny 2) | 3 | 9 | \~10 |
| Tracer (Overwatch) | \~8 | \~8 | \~20 |
| Cooper (Titanfall 2) | 7 | 4 | non indiqué |

- Halo 2 découpe la mêlée en deux clips : la frappe jusqu’à la pose tenue, puis un retour séparé, joué seulement si rien ne l’interrompt. [Microsoft Learn](https://learn.microsoft.com/en-us/halo-master-chief-collection/h2/art/animation/animationsfpanims)
- Dans Valorant, un skin peut paraître plus rapide mais ne doit jamais l’être ; chaque arme a ses « temps » visuels et sonores qui disent quand elle est prête. [Riot, skins](https://playvalorant.com/en-us/news/dev/the-craft-and-fantasy-of-valorant-weapon-skins), [Riot, arsenal](https://playvalorant.com/en-gb/news/dev/how-the-valorant-arsenal-was-built/)
- Un fondu trop long entre deux animations efface l’anticipation de la seconde. [Game Developer](https://www.gamedeveloper.com/programming/common-mistakes-in-game-animation)

Déduction : frappe très courte (3 à 8 images), tenue lisible, retour long mais interruptible. La personnalité se loge dans le retour. Ramené aux 20 ticks par seconde de Minecraft, une frappe tient en 1 à 3 ticks : elle doit donc être jouée par le client, pas pilotée tick par tick par le serveur. Aucun chiffre vérifié n’a été trouvé pour la sortie d’arme, le lancement de capacité ou l’ultime.

#### Lisibilité et confort

- Un animateur de Bungie estime qu’environ 10 % des joueurs ont la nausée si la caméra bouge trop. [GameRant](https://gamerant.com/destiny-smooth-fps-boxing/)
- La règle d’accessibilité 117 de Xbox demande de rendre désactivables les secousses de caméra, le balancement et tout mouvement répétitif de l’arme. [Microsoft, XAG 117](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/117)
- Un rechargement ne doit pas couvrir le réticule, mais doit montrer qu’on ne peut pas tirer. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/)
- Dans Valorant, un skin n’occupe ni plus ni moins d’écran que l’arme de base. [Riot, skins](https://playvalorant.com/en-us/news/dev/the-craft-and-fantasy-of-valorant-weapon-skins)

#### La personnalité par les mains

- La joueuse voit surtout ses mains : Blizzard donne à chaque héros un jeu unique, très contrasté. D.Va fait tournoyer son pistolet, Roadhog bourre de la ferraille dans son arme. [Game Developer](https://www.gamedeveloper.com/design/how-i-overwatch-i-communicates-character-from-a-first-person-perspective), [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- Les gestes courants (repos, attaque, course) sont finis avant l’ultime, et un ultime existant sert de gabarit au suivant. [Blizzard, Animation Station](https://overwatch.blizzard.com/en-us/news/24239492/weekly-recall-animation-station/)
- Dans Valorant, le maniement doit montrer « intention et précision ». [Riot, arsenal](https://playvalorant.com/en-gb/news/dev/how-the-valorant-arsenal-was-built/)

Déduction : le moment où le coup part reste standard pour l’équité ; la sortie d’arme, le retour et l’inspection portent le caractère.

### 6.2 Méthode pour Crossfight

Recommandation : d’abord les effets d’écran du pack, faits de planches d’images toutes faites (section 5.6). Pour le geste des mains, traité ici : animer l’objet tenu par sa définition dans le pack (approche A), réserver les objets affichés devant la caméra aux ultimes où la joueuse est figée (approche B), et écarter le remplacement des shaders de base (approche C).

Point de départ propre au projet : une capacité est un objet tenu en main, qui montre aujourd’hui son icône (`Ability.createItem`, modèle `icone/<id>`). En vue subjective, la joueuse a donc une icône plate dans la main. La définition de cet objet peut garder l’icône dans la barre et l’inventaire, et montrer autre chose dans la main.

#### Les trois approches

|  | A. Objet tenu animé par le pack | B. Bras en objets affichés devant la caméra | C. Bras et arme dans un shader |
| --- | --- | --- | --- |
| Principe | La définition de l’objet montre, en `firstperson_*` seulement, un modèle « bras + arme » et le fait passer par une suite de paliers (`range_dispatch` sur `cooldown`, une `transformation` par palier). Le serveur lance la séquence par `setCooldown` sur un groupe | Les bras du pantin (`pose/<perso>_arm_r`, `_arm_l`) et l’arme, montrés à la joueuse seule, placés devant ses yeux et interpolés comme aujourd’hui | Un modèle riche déformé sommet par sommet par un shader du pack, à la manière d’objmc |
| À l’écran | Collé à la caméra, aucune saccade en tournant la tête. Geste en 20 paliers par seconde, sans fondu : un rendu « image par image » net, adouci par le geste de bras et la descente d’arme de Minecraft, qui sont lissés | Mouvement parfaitement lissé, poses libres. Mais les bras traînent d’un tick et plus derrière la caméra dès qu’on tourne la tête ou qu’on marche | Le plus proche d’un jeu de tir : fluide, bras souples |
| Latence | Un seul paquet au départ ; le reste est joué par le client | Un paquet par tick, visible au-delà de 50 ms de ping | Aucune une fois lancé |
| Vu par les autres | Rien : ils voient le pantin, comme aujourd’hui | Rien (masqué par `hideEntity`) | Rien |
| Travail | Un outil qui écrit les définitions depuis des poses clés (sur le modèle de `tools/build_recharge.py`), une vue « caméra » dans l’atelier, une petite classe côté plugin pour lancer une séquence. Modèles de bras : à dériver de ceux du pantin | Faible côté code : `Puppet` sait déjà presque tout faire (`only("arm_r", "arm_l")`). Poses à régler pour la caméra | Élevé : chaîne d’outils nouvelle, shaders à réécrire au format 26.3 |
| Risques | Rendu en paliers jugé trop sec ; voile de recharge de Minecraft visible sur la case pendant la séquence ; nombre de paliers à éprouver | Saccades : inutilisable en mouvement. Pièces qui traversent la caméra | Non supporté par Mojang, cassé à chaque refonte du rendu (cinq depuis 1.21.5), ne marche pas avec Iris |
| Verdict | Base de toutes les capacités | Ultimes et moments où la joueuse ne bouge pas (levée d’épée de Marth : 0,8 s immobile ; ultime de Corrin : 1,5 s) | Écarté |

#### Les couches d’une animation, dans l’approche A

Comme dans les studios (pose de repos, puis couches ajoutées), chaque capacité empile jusqu’à cinq choses, toutes déjà possibles en 26.3 :

1. **Pose de repos** composée pour l’écran : arme en bas à droite, pointe vers le réticule, centre dégagé (`display.firstperson_righthand` du modèle).
2. **Séquence de paliers** pour le geste : anticipation, frappe, tenue, retour. Deux ou trois paliers « étirés » sur la frappe (modèle allongé, comme la lame de Genji) remplacent le fondu manquant.
3. **Mouvement lissé de Minecraft** par-dessus : geste `stab` ou `whack` à durée choisie (`attack_animation`, `interact_animation`), descente et remontée à la sortie d’arme (`swap_animation_scale`), pose tenue d’arc ou de lance (`consumable.animation`).
4. **Caméra** : un recul de 1 à 3° en rotation relative au moment de la frappe, rendu en deux ou trois ticks. Désactivable dans `config.yml`, pour le confort.
5. **Écran** : un effet d’écran du pack fait de planches toutes faites (`Player#postEffects()`) ou la séquence d’images plein écran existante (`EffectHud`).

Règle de minutage reprise des studios : l’effet de jeu part au même tick qu’avant, et la frappe visuelle tombe sur ce tick ; ce qui dépasse est du retour, interruptible. Les durées en ticks du pantin (dans le code de chaque capacité) servent de partition commune aux deux vues.

#### Questions ouvertes

- [ ] Le rendu à 20 paliers par seconde te convient-il, ou faut-il viser plus lissé quitte à prendre plus de risques ?
- [ ] Mains visibles (bras au skin du personnage) dès le premier essai, ou arme seule d’abord ?
- [ ] Le voile de recharge de Minecraft sur la case pendant une séquence : acceptable, ou à éviter (le serveur pousserait alors chaque palier lui-même, un paquet par tick) ?

### 6.3 Première capacité d’essai

Le Contre de Marth, précédé de la sortie de la Falchion : c’est l’essai qui met à l’épreuve le plus de couches avec le moins de matière nouvelle.

- La Falchion 3D existe (`tools/build_falchion.py`), ainsi que les bras de Marth pour le pantin.
- Le geste a les quatre temps du métier, déjà posés pour la vue extérieure (`marth_contre`, `marth_contre_coup` dans `poses.txt`) : garde levée lame vers le bas (anticipation tenue), riposte en fente (frappe), bras tendu (tenue), retour.
- La garde est une pose tenue : elle teste la pose de repos et la lisibilité (l’épée ne doit pas masquer l’adversaire qu’on attend). La riposte teste la frappe en 2 ou 3 paliers, le geste `stab` lissé et le recul de caméra.
- Une session Marth est déjà ouverte : elle pourra reprendre l’essai tel quel.

Ce que l’essai doit trancher : si 20 paliers par seconde suffisent, combien de paliers une définition supporte, si le voile de recharge gêne, et si les bras du pantin sont réutilisables à l’écran.

#### Prototype proposé (pas encore fait)

Un prototype sans toucher au plugin, en deux morceaux :

1. **Un aperçu interactif** dans un artefact privé : la vue caméra, une épée en pavés, le même geste joué en fondu continu et en 20 paliers par seconde, avec et sans le geste lissé par-dessus. Il répond à la première question ouverte sans lancer le jeu.
2. **Un mini-pack d’essai** (`dist/` n’est pas touché ; fichiers sous `docs/recherche/essai-premiere-personne/`) : un objet de test dont la définition enchaîne une vingtaine de paliers sur `cooldown`, et la commande `/give` qui le donne avec `use_cooldown`, `attack_animation` et `interact_animation`. Un clic droit lance la séquence. À essayer sur le serveur de test en 26.3.

La suite, si l’essai est concluant, revient aux sessions d’animation : l’outil qui écrit les définitions depuis des poses clés, et la classe qui lance une séquence depuis une capacité.

#### Aperçu interactif (fait le 31 décembre 2026)

[Aperçu des animations à la première personne](https://claude.ai/artifact/CbZ6n2sbGUCGZ7HbWoV8Ys) joue le même geste sur trois écrans : continu, 20 poses par seconde brut, et 20 poses avec lissage et étirement. On y règle le geste, la vitesse, les mains visibles, le voile de recharge et le recul de caméra. L’épée et les bras sont des formes d’essai dessinées dans le navigateur ; ce n’est pas un rendu de Minecraft. Le mini-pack d’essai en jeu reste à faire.

Cadrage donné le 31 décembre : la vue subjective vise tous les personnages, et les références aimées sont Valorant et Overwatch.

## 7. Sources et points non vérifiés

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

### Pour la vue subjective

Les liens sont placés à côté de chaque fait. Toutes les pages citées ont été ouvertes le 30 décembre 2026 ; aucune image, vidéo ni modèle n’a été copié.

#### Vérifications faites hors du web

- Jar `io.papermc.paper:paper-api:26.3.build.273-stable` (dépôt Maven de Paper) : composants `ATTACK_ANIMATION`, `INTERACT_ANIMATION` (types `NONE`, `WHACK`, `STAB`, durée), `USE_COOLDOWN`, `CONSUMABLE` ; `Player#postEffects()`, `setRotation(Angle, Angle)`, `sendHurtAnimation`, `hideEntity`, `getCurrentInput` ; `HumanEntity#setCooldown(Key, int)` ; `TeleportFlag.Relative`.
- Client officiel 26.3 (téléchargé chez Mojang, lu sans être exécuté ni conservé dans le dépôt) : la propriété `cooldown` appelle `getCooldownPercent` avec une fraction de tick nulle ; `use_duration` lit des ticks entiers ; l’état de la main est recalculé à chaque image.

#### Sources refusées ou illisibles (rien n’a été contourné)

- Wiki de Valve (pages Viewmodel), autodesk.com (Riot et Maya), cgcookie.com, twinfinite.net, overwatch.fandom.com : accès refusé. Le « 60 images par seconde » des animations de Valorant et les temps de sortie d’arme n’ont donc pas de source lue.
- minecraft.net (article du snapshot 26.3), feedback.minecraft.net, bugs.mojang.com : refus ou page vide ; remplacés par minecraft.wiki et mojira.dev.
- La javadoc Paper en ligne est celle de 26.4.1, pas de 26.3 : seules les signatures relues dans le jar valent pour 26.3.
- Aucune page technique trouvée pour les grands serveurs (MCC Island, Hypixel, Wynncraft, Origin Realms) ni pour les serveurs « façon Valorant ».

#### Reste à éprouver en jeu

- Le rendu réel d’une `transformation` par palier en `firstperson_righthand`, et le nombre de paliers supporté.
- La superposition du geste lissé de Minecraft et d’une séquence de paliers.
- Les effets d’écran du pack déclenchés par `postEffects()`, avec et sans Sodium ou Iris.
- Le comportement d’un objet affiché passager de la joueuse en vue subjective (approche B).
