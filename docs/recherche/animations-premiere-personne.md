# Animations à la première personne pour Crossfight UHC

Recherche du 30 décembre 2026, pour les sessions d'animation (Marth, Yuki, les suivantes). Version annotable : https://claude.ai/artifact/65YbhGgaDzieDUjUCuBpW8

Les fichiers d'essai cités (`docs/recherche/essai-effet-ecran/`, `docs/recherche/apercu-*.html`) ne sont pas dans `main` : ils sont sur la branche `claude/recherche-premiere-personne`.

## Consignes pour les sessions d’animation

Toute session qui anime ce que voit la joueuse à la première personne (effets d’écran, mains, arme) suit ces consignes, décidées par la propriétaire du projet le 31 décembre 2026. Elles reprennent celles de `docs/recherche/animations-troisieme-personne.md`, adaptées à la vue subjective.

1. **Proposer un pack d’effets avant d’en fabriquer.** Quand une capacité a besoin d’un effet à l’écran (bords électriques, traits de vitesse, flammes, fumée, plumes, voile, éclat d’entrée), la session commence par proposer un ou plusieurs packs déjà faits qui le contiennent : nom, lien, prix, ce qu’il couvre, ce qu’il faut vérifier avant de payer. Elle part de la liste d’achat et des catalogues de la recherche troisième personne (sections 5.5 et 5.3), et cherche ailleurs si rien ne convient.
2. **Ne pas dessiner l’effet soi-même par défaut.** Ni image faite par un outil du projet, ni forme calculée par un shader (éclairs, traits), sauf demande de la propriétaire, ou si aucun pack ne convient et qu’elle a donné son accord. Le shader d’un effet d’écran sert à poser, faire défiler, teinter les images d’un pack et à déformer le monde, pas à dessiner.
3. **Les packs ne sont pas forcément faits pour Minecraft.** Un pack prévu pour un autre jeu ou moteur convient s’il livre ses images animées à part (planches ou suites d’images) ; la session dit le travail d’adaptation : découpe, taille, fond noir à rendre transparent, cadence.
4. **De vrais effets plutôt que les particules de Minecraft.** À l’écran, des images animées image par image ; les particules ne servent qu’en appoint discret.
5. **Dire clairement ce qu’il faut acheter ou installer**, et rappeler le point de licence : accord écrit de l’éditeur pour les packs Unity et Fab, parce qu’un pack de ressources est lisible par les joueurs.
6. **La session n’achète ni ne télécharge rien elle-même.** La propriétaire achète, puis dépose les fichiers.
7. **Ce qui est acheté va dans le pack privé** (`resourcepack-prive/`), jamais dans le dépôt public.
8. **En attendant les fichiers**, la session peut régler le rythme (entrée, boucle, sortie, paliers d’intensité) avec un effet provisoire très simple, signalé comme provisoire.
9. **Une fois les fichiers déposés**, la session les adapte (découpe, teinte, taille, cadence) et garde les règles de confort : effet sur les bords, centre dégagé, éclat fort réservé à l’entrée, pas plus de trois changements nets par seconde, intensité réglable par joueuse.

Ce qui, dans ce document, est provisoire au sens de la consigne 8 : l’effet de vitesse à éclairs et traits calculés (`essai:vitesse_*`), et la planche de flammes de l’essai `essai:planche_flamme_bleue`. Cette planche, libre de droits (CC0), a été téléchargée par la session de recherche avant que ces consignes existent.

## En bref

C’est faisable sans mod client, et la bonne voie est l’objet tenu lui-même : en 26.3, sa définition dans le pack peut montrer des bras et une arme en vue subjective seulement, et les faire passer par une suite de poses que le client joue seul après un unique ordre du serveur.

- **Priorité : les effets visuels à l’écran.** C’est la couche qui compte le plus (cadrage du 31 décembre 2026), et c’est aussi celle qui marche le mieux : un effet d’écran du pack, allumé par le serveur, a été essayé en jeu en 26.3. Il se charge, reste fluide, passe sous l’interface et tient avec Sodium et Iris.
- **Des éléments tout faits, pas dessinés par le code.** Les effets viennent de planches d’images achetées ou libres, adaptées ; le shader se borne à les poser sur l’écran, les faire défiler et étirer le monde. Pas de particules de Minecraft pour porter l’effet.
- **Ce que font les studios.** Des bras et une arme à part, trichés pour la caméra ; pour les effets, la lisibilité d’abord, le centre de l’écran dégagé, une entrée brève, une boucle discrète, une sortie qui se dissipe.
- **Les gestes de main viennent ensuite.** L’objet tenu peut montrer des bras et une arme en vue subjective et passer par une suite de poses jouée par le client, mais à 20 poses par seconde, sans fondu (vérifié dans le client 26.3, pas essayé en jeu).
- **Ce que Crossfight a déjà.** Le pantin pour les autres, les bras au skin de chaque personnage, la Falchion 3D, le masquage des objets pour la joueuse seule, les images plein écran du dash de Netsu.
- **Recommandation.** Effets d’écran du pack, nourris de planches toutes faites, pour chaque capacité qui dure ; geste de main par l’objet tenu ensuite ; pas de remplacement des shaders de base.
- **Ce qui manque.** Le détail écran par écran de ce que font Valorant et Overwatch n’a pas de source écrite ; l’effet à planche d’images n’est pas encore essayé en jeu ; aucun pack payant n’est choisi.

## Le métier : comment les studios animent la vue subjective

Les jeux de tir à héros n’animent pas le corps du personnage pour la joueuse : ils animent des bras et une arme faits exprès pour sa caméra, trichés pour l’écran, et seuls les temps forts coïncident avec ce que voient les autres. Chaque fait ci-dessous est suivi de la page lue ; les déductions sont regroupées à la fin de chaque partie. Aucune conférence n’a été visionnée : seulement des comptes rendus écrits.

### Des bras à part, faux vus de l’extérieur

- Chez Blizzard, poser la caméra à hauteur de tête sur l’animation extérieure donnait un résultat faible. Chaque héros a donc un jeu d’animations subjectives dédié, fait de morceaux du modèle (bras, buste, jambe pour les coups de pied). [4Gamer, compte rendu GDC 2017](https://www.4gamer.net/games/280/G028066/20170228101/)
- Vues de l’extérieur, ces animations sont fausses : la main droite de Reinhardt traverse sa main gauche, le bras de Winston ne touche jamais le sol. Ce qui est hors champ n’est pas animé. [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- Dans Valorant, les animations, effets et sons d’un skin n’existent que pour celle qui le tient ; les autres ne voient que le modèle. [Riot, skins d’armes](https://playvalorant.com/en-us/news/dev/the-craft-and-fantasy-of-valorant-weapon-skins)
- Dans Halo 2, le tir en vue subjective « partage son minutage » avec l’animation extérieure. [Microsoft Learn, Halo 2](https://learn.microsoft.com/en-us/halo-master-chief-collection/h2/art/animation/animationsfpanims)
- Dans Source, les bras sont un modèle distinct de l’arme, pour changer de mains sans refaire l’arme. [GMod Wiki](https://wiki.facepunch.com/gmod/Using_Viewmodel_Hands)
- Unreal prévoit une représentation « monde », invisible pour la joueuse, qui porte les ombres et les reflets à la place des bras subjectifs. [Epic, First Person Rendering](https://dev.epicgames.com/documentation/unreal-engine/first-person-rendering)

Déduction : la norme est « bras dédiés pour soi, corps complet pour les autres ». C’est exactement la séparation que Crossfight a déjà à moitié : le pantin pour les autres, rien pour soi.

### Un champ de vision propre à l’arme

- Dans Unreal, les objets marqués « première personne » ont leur propre champ de vision et une échelle qui les rétrécit vers la caméra pour ne pas traverser les murs. [Epic](https://dev.epicgames.com/documentation/unreal-engine/first-person-rendering)
- Dans Team Fortress 2, le champ de vision de l’arme vaut 54 par défaut (réglable jusqu’à 70), celui du monde 75 à 90. Une option abaisse les armes pour dégager l’écran. [TF2 Wiki, Viewmodel](https://wiki.teamfortress.com/wiki/Viewmodel)
- L’exemple officiel d’Unity rend les objets tenus sur un calque à part, avec son champ de vision. [UniversalRenderingExamples](https://gitee.com/Unity-Technologies/UniversalRenderingExamples)

Déduction : un champ plus étroit pour l’arme évite que les mains se déforment quand la joueuse élargit le sien. Minecraft fait la même chose : l’objet tenu est dessiné avec un champ de vision fixe, pas celui des options.

### Les principes d’animation, appliqués à l’écran

- **Composition.** Dans Overwatch, la pointe de l’arme vise le réticule, et la part d’écran occupée dit le poids de l’arme. Le fusil de Widowmaker masquait la droite de l’écran : il a été déplacé. Soldier: 76 recharge de la main gauche parce que la droite bouchait la vue. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/), [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- **Recul.** L’arme vient d’abord vers la joueuse, puis remonte. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/)
- **Exagération.** La lame de Genji s’étire « comme du caoutchouc », la jambe de Zenyatta s’allonge. [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- **Retard de l’arme.** Halo 2 mélange dix poses (bras en avant, en arrière, arme penchée de chaque côté) pour que l’arme traîne derrière le mouvement ; la documentation prévient que « le moindre mouvement fait ou défait » une animation subjective. [Microsoft Learn](https://learn.microsoft.com/en-us/halo-master-chief-collection/h2/art/animation/animationsfpanims)
- **La tête mène.** Dans Modern Warfare 2019, la tête part, l’arme suit. [Activision](https://blog.activision.com/call-of-duty/2019-07/Modern-Warfare-Initial-Intel-Detailing-Advancements-in-Animation-and-Authenticity) Chez Bungie, une caméra immobile fait « flotter » le coup : comme un boxeur, la tête mène la frappe puis sur-corrige. [GameRant](https://gamerant.com/destiny-smooth-fps-boxing/)
- **Référence.** Pour Apex, les animateurs se filment téléphone dans la bouche, parce qu’un geste se lit autrement vu de ses propres yeux, puis amplifient les nuances. [Game Developer](https://www.gamedeveloper.com/art/the-secret-to-apex-legends-gorgeous-first-person-animation-mouth-cameras)
- **Marche.** Le balancement change par héros : foulée longue et lente pour Bastion, petit rebond rapide pour Genji. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/)

Déduction : l’architecture type est une pose de repos fixe, des couches ajoutées par-dessus (tir, marche, retard quand on tourne) et une caméra très peu animée.

### Durées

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

### Lisibilité et confort

- Un animateur de Bungie estime qu’environ 10 % des joueurs ont la nausée si la caméra bouge trop. [GameRant](https://gamerant.com/destiny-smooth-fps-boxing/)
- La règle d’accessibilité 117 de Xbox demande de rendre désactivables les secousses de caméra, le balancement et tout mouvement répétitif de l’arme. [Microsoft, XAG 117](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/117)
- Un rechargement ne doit pas couvrir le réticule, mais doit montrer qu’on ne peut pas tirer. [4Gamer](https://www.4gamer.net/games/280/G028066/20170228101/)
- Dans Valorant, un skin n’occupe ni plus ni moins d’écran que l’arme de base. [Riot, skins](https://playvalorant.com/en-us/news/dev/the-craft-and-fantasy-of-valorant-weapon-skins)

### La personnalité par les mains

- La joueuse voit surtout ses mains : Blizzard donne à chaque héros un jeu unique, très contrasté. D.Va fait tournoyer son pistolet, Roadhog bourre de la ferraille dans son arme. [Game Developer](https://www.gamedeveloper.com/design/how-i-overwatch-i-communicates-character-from-a-first-person-perspective), [InvenGlobal](https://www.invenglobal.com/articles/1187/how-overwatchs-first-person-animation-breathed-life-into-heroes)
- Les gestes courants (repos, attaque, course) sont finis avant l’ultime, et un ultime existant sert de gabarit au suivant. [Blizzard, Animation Station](https://overwatch.blizzard.com/en-us/news/24239492/weekly-recall-animation-station/)
- Dans Valorant, le maniement doit montrer « intention et précision ». [Riot, arsenal](https://playvalorant.com/en-gb/news/dev/how-the-valorant-arsenal-was-built/)

Déduction : le moment où le coup part reste standard pour l’équité ; la sortie d’arme, le retour et l’inspection portent le caractère.

## Ce que Minecraft 26.3 permet sans mod client

Le meilleur levier en 26.3 est l’objet tenu lui-même : sa définition dans le pack peut le déplacer, le tourner et le remplacer selon des valeurs que le client calcule seul à chaque image, donc sans latence ni saccade. Minecraft Java 26.3 est sortie le 15 septembre 2026 (pack de ressources au format 97.1) ; 26.4 existe depuis le 8 décembre. [Java Edition 26.3](https://minecraft.wiki/w/Java_Edition_26.3), [Java Edition 26.4](https://minecraft.wiki/w/Java_Edition_26.4)

Deux niveaux de preuve ci-dessous : « doc » = lu dans la page citée ; « jar » = lu dans le jar `paper-api:26.3.build.273-stable` que le projet compile. Rien n’a été essayé en jeu.

### Les techniques, une par une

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

### Ce que les autres font déjà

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

### La combinaison qui compte

Déduction, à prouver par un prototype : une définition d’objet dont la racine est un `range_dispatch` sur `cooldown`, avec une vingtaine de paliers portant chacun sa `transformation` (et au besoin un autre modèle), donne une animation image par image jouée par le client. Le serveur n’envoie qu’un ordre : « recharge de 12 ticks sur le groupe `crossfight:anim_marth_contre` ». L’objet garde `hand_animation_on_swap: false` et `attack_animation: none` pour que rien de Minecraft ne se superpose.

Ce que cela règle : la latence (un seul paquet au départ), les saccades en tournant la tête (l’objet tenu est collé à la caméra par le client), la visibilité (un `select` sur `display_context` réserve l’animation à la vue subjective). Ce que cela ne règle pas : pas de fondu entre paliers, et 20 paliers par seconde au plus (un par tick) : le geste a un rendu « image par image », à adoucir par les mouvements lissés de Minecraft joués en même temps ; et une animation lancée ne s’interrompt qu’en relançant une recharge.

### Ce qui n’a pas pu être vérifié

- Vérifié depuis, dans le client 26.3 officiel (classe `Cooldown` du jar) : la valeur `cooldown` est lue sans fraction de tick, et `use_duration` compte des ticks entiers. Une séquence avance donc de 20 paliers par seconde au plus, sans fondu. Les mouvements que Minecraft joue lui-même (geste du bras, descente à la sortie d’arme, pose d’arc ou de lance) sont, eux, lissés à chaque image.
- Le nombre de paliers qu’un `range_dispatch` supporte sans coût visible, et le rendu exact de `transformation` en `firstperson_righthand`.
- La borne de rotation des pavés d’un modèle d’objet : le wiki se contredit (libre depuis 1.21.11, ou encore -45 à 45).
- Le comportement d’un objet affiché passager du joueur en vue subjective.
- Les signatures Paper lues en ligne sont celles de 26.4.1 ; celles marquées « jar » sont bien de 26.3.

## Ce que Crossfight a déjà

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

## Effets visuels à l’écran pendant une capacité

Pour l’effet d’état qu’on voit sur son propre écran (bords électriques, traits de vitesse, monde étiré pendant une course), Minecraft 26.3 a un outil fait pour ça : les effets d’écran du pack, que le serveur allume et éteint joueuse par joueuse, et que le client redessine à chaque image. Contrairement aux gestes de main, cette couche n’est pas limitée à 20 poses par seconde. Cadrage du 31 décembre 2026 : c’est cette couche qui compte le plus, avant le geste des mains.

### Ce que font les jeux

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

### Ce que 26.3 permet (lu dans le client officiel et le jar Paper)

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

### Limites connues

- **Pas d’horloge par déclenchement.** Le shader connaît l’heure du jeu, pas l’instant où l’effet a été allumé. L’entrée et la sortie se font donc par paliers : le serveur passe d’un effet à 25 % à un autre à 50 %, puis 75 %, puis 100 %, un par tick. La boucle, elle, reste fluide.
- **Format récent et mouvant.** Les shaders ont changé de format en 26.3 (`#include`, `location` obligatoire) et encore en 26.4. Un effet d’écran est cependant un fichier court et isolé, bien moins fragile qu’un remplacement des shaders de base.
- **Essai en jeu.** C’était à vérifier à la rédaction ; l’essai du 31 décembre 2026 (plus bas) a levé le chargement, l’ordre de dessin, la fluidité et la tenue avec Sodium et Iris. Reste le coût sur une petite machine.
- **Confort.** Effet confiné aux bords, centre intact, intensité réglable et désactivable dans `config.yml`.

### Les autres moyens, pour comparer

| Moyen | Pour | Contre |
| --- | --- | --- |
| Effet d’écran du pack (ci-dessus) | Fluide, déforme le monde, une recette teintée par personnage | Nouveau, non essayé, dépend du format des shaders |
| Images plein écran en séquence (`EffectHud.rush`, déjà dans le projet) | Marche déjà, indépendant des shaders | Une image toutes les deux ticks, ne déforme pas le monde, beaucoup d’images à produire |
| Textures animées sur l’objet tenu et les bras | Lueur et éclairs sur les mains, fondus entre images par le client | Limité à la surface du modèle ; horloge globale |
| Particules envoyées à la joueuse seule | Étincelles, plumes ou traits dans le monde, près de la caméra | Dans le monde, pas collées à l’écran |
| Champ de vision | La vitesse de déplacement l’élargit toute seule | Le curseur « FOV Effects » du client peut l’annuler |

### Deux essais prêts

- [Aperçu des effets d’écran de capacité](https://claude.ai/artifact/Qv3otzVxV74zs3pXk8Djp8) : le même effet de vitesse en effet d’écran fluide et en images posées, avec intensité, couleur et déformation réglables. Maquette de navigateur, pas Minecraft. Source : `docs/recherche/apercu-effets-ecran.html`.
- Mini-pack `docs/recherche/essai-effet-ecran/` : la même recette au format 26.3 (`essai:vitesse_rose`, `_cyan`, `_or`, et les paliers 25, 50, 75 %), à lancer par `/posteffect`. Écrit d’après les effets d’origine du client, mais ni compilé ni chargé par un client : à essayer.

### Résultat de l’essai en jeu (31 décembre 2026)

Le mini-pack `essai-effet-ecran` a été essayé dans un client 26.3 avec `/posteffect`. L’approche « effet d’écran du pack » est donc validée pour la couche écran.

| Question | Résultat |
| --- | --- |
| Le pack se charge-t-il ? | Oui, sans erreur, du premier coup (`pack.mcmeta` au format 97, shader écrit d’après les effets d’origine) |
| Ordre de dessin | L’effet passe sous la barre d’objets et le viseur : l’interface reste nette |
| Fluidité | Fluide |
| Sodium et Iris | L’effet marche encore |

Reste à éprouver : les paliers d’entrée et de sortie enchaînés tick par tick depuis le plugin, le coût sur une petite machine, la main et l’objet tenu (pris dans l’effet ou non), et la version adoucie des éclairs.

### Version de jeu de l’effet (31 décembre 2026, pas encore essayée)

Effet provisoire : ses éclairs et ses traits sont calculés par le shader, ce que les consignes écartent par défaut. Il sert à régler le rythme (entrée, boucle, paliers de sortie) en attendant des planches toutes faites ; sa structure et ses paliers se reprennent tels quels avec le shader `planche.fsh`.

Le dossier `docs/recherche/essai-effet-ecran/` contient maintenant la version à brancher sur une capacité ; l’aperçu joue la même.

- **Éclairs adoucis.** Leur ligne ondule en continu et leurs tronçons changent 3 fois par seconde au plus, en fondu (14 fois par seconde dans la première version). Traits de vitesse moins contrastés.
- **Entrée.** `essai:vitesse_<couleur>_entree` : pleine intensité et un éclat sur les bords, à tenir 2 ticks.
- **Boucle.** `essai:vitesse_<couleur>_8`, tant que la capacité dure.
- **Sortie.** `_7` à `_1`, un palier par tick, puis plus rien.
- **Intensité par joueuse.** Plafonner le palier (50 % : ne pas dépasser `_4`).
- **Une couleur de plus** : une ligne dans `generer.py`, qui réécrit les 30 fichiers d’effet. Une autre matière (plumes, fumée, feu) : un autre shader sur le même modèle.

La notice `LISEZMOI.md` du dossier donne l’esquisse du code côté plugin (`player.postEffects()`), non compilée : c’est le travail des sessions d’animation.

### Des effets tout faits plutôt que dessinés par le code

Préférence fixée le 31 décembre 2026, valable pour la première comme pour la troisième personne : acheter ou reprendre des éléments déjà faits et les adapter, même prévus pour d’autres jeux ou moteurs ; de vraies images animées image par image plutôt que les particules de Minecraft ; et une liste claire de ce qu’il faut installer ou acheter.

**Comment ça se branche.** Les effets vendus pour les jeux sont presque toujours des planches : une grille d’images qui, lues l’une après l’autre, font l’animation. Un effet d’écran de 26.3 peut lire une image du pack (`assets/<espace>/textures/effect/<nom>.png`, déclarée dans la passe par `location`, `width`, `height`). Le shader `planche.fsh` du mini-pack ne dessine rien : il pose six images de la planche sur les bords, les fait défiler à 20 images par seconde, peut les recolorer, et étire le monde. Changer d’effet, c’est changer de planche et quatre nombres (colonnes, lignes, nombre d’images, cadence).

**Essai prêt, pas encore lancé en jeu.** `essai:planche_flamme_bleue` (et `_rose`, `_cyan`, `_or` recolorées, `_moitie` à demi-intensité). La planche vient du [Free Pixel Effects Pack](https://opengameart.org/content/free-pixel-effects-pack) de CodeManu, licence CC0 : gratuite, sans crédit obligatoire, et autorisée dans le dépôt public. C’est un petit effet en pixel art, choisi pour prouver la technique, pas pour son rendu. L’aperçu le montre (réglage « Matière »).

**Ce qu’il faut installer ou acheter.**

| Besoin | Quoi | Coût |
| --- | --- | --- |
| Faire marcher la technique | Rien : Minecraft 26.3 et le pack du serveur suffisent. Aucun plugin, aucun mod | 0 |
| Planches pour démarrer | Packs CC0 d’OpenGameArt (CodeManu : 20 et 22 effets ; Kenney : 80 images fixes). Peuvent aller dans le dépôt public | 0 |
| Planches de qualité « jeu de tir » (éclairs, fumée, feu, traits de vitesse en haute définition) | À acheter : packs de planches d’effets sur itch.io, Unity Asset Store ou Fab. Aucun n’est encore choisi | Variable, non relevé |
| Fabriquer ses propres planches à partir d’effets existants | [Effekseer](https://effekseer.github.io/en/) (gratuit, exemples CC0) ; TimelineFX (payant, images libres d’usage commercial d’après le relevé de l’autre recherche) | 0 à 40 $ environ |

**Règles pour tout achat** (relevé détaillé des catalogues, prix et licences : section 5.3 de `docs/recherche/animations-troisieme-personne.md`, branche `claude/recherche-troisieme-personne`) :

- Ce qui est acheté va dans le pack privé (`resourcepack-prive/`), jamais dans le dépôt.
- La licence doit permettre d’envoyer les images aux joueurs dans le pack de ressources. Beaucoup autorisent l’image « incorporée dans un jeu » mais interdisent de redistribuer les fichiers : un pack de ressources est une archive que chaque joueur peut ouvrir, donc ce cas est incertain et se vérifie licence par licence avant d’acheter.
- Préférer les planches sur fond transparent ou noir, en grille régulière, avec le nombre d’images indiqué.
- L’autre recherche déconseille les packs d’effets vendus pour Minecraft (MCModels) : ils demandent des plugins payants et n’annoncent pas la 26.3.

La liste d’achat précise est en cours dans la recherche troisième personne ; elle vaudra pour les deux vues, puisque les mêmes planches servent à l’écran et dans le monde.

## Méthode pour Crossfight

Recommandation : d’abord les effets d’écran du pack, faits de planches d’images toutes faites (section précédente). Pour le geste des mains, traité ici : animer l’objet tenu par sa définition dans le pack (approche A), réserver les objets affichés devant la caméra aux ultimes où la joueuse est figée (approche B), et écarter le remplacement des shaders de base (approche C).

Point de départ propre au projet : une capacité est un objet tenu en main, qui montre aujourd’hui son icône (`Ability.createItem`, modèle `icone/<id>`). En vue subjective, la joueuse a donc une icône plate dans la main. La définition de cet objet peut garder l’icône dans la barre et l’inventaire, et montrer autre chose dans la main.

### Les trois approches

|  | A. Objet tenu animé par le pack | B. Bras en objets affichés devant la caméra | C. Bras et arme dans un shader |
| --- | --- | --- | --- |
| Principe | La définition de l’objet montre, en `firstperson_*` seulement, un modèle « bras + arme » et le fait passer par une suite de paliers (`range_dispatch` sur `cooldown`, une `transformation` par palier). Le serveur lance la séquence par `setCooldown` sur un groupe | Les bras du pantin (`pose/<perso>_arm_r`, `_arm_l`) et l’arme, montrés à la joueuse seule, placés devant ses yeux et interpolés comme aujourd’hui | Un modèle riche déformé sommet par sommet par un shader du pack, à la manière d’objmc |
| À l’écran | Collé à la caméra, aucune saccade en tournant la tête. Geste en 20 paliers par seconde, sans fondu : un rendu « image par image » net, adouci par le geste de bras et la descente d’arme de Minecraft, qui sont lissés | Mouvement parfaitement lissé, poses libres. Mais les bras traînent d’un tick et plus derrière la caméra dès qu’on tourne la tête ou qu’on marche | Le plus proche d’un jeu de tir : fluide, bras souples |
| Latence | Un seul paquet au départ ; le reste est joué par le client | Un paquet par tick, visible au-delà de 50 ms de ping | Aucune une fois lancé |
| Vu par les autres | Rien : ils voient le pantin, comme aujourd’hui | Rien (masqué par `hideEntity`) | Rien |
| Travail | Un outil qui écrit les définitions depuis des poses clés (sur le modèle de `tools/build_recharge.py`), une vue « caméra » dans l’atelier, une petite classe côté plugin pour lancer une séquence. Modèles de bras : à dériver de ceux du pantin | Faible côté code : `Puppet` sait déjà presque tout faire (`only("arm_r", "arm_l")`). Poses à régler pour la caméra | Élevé : chaîne d’outils nouvelle, shaders à réécrire au format 26.3 |
| Risques | Rendu en paliers jugé trop sec ; voile de recharge de Minecraft visible sur la case pendant la séquence ; nombre de paliers à éprouver | Saccades : inutilisable en mouvement. Pièces qui traversent la caméra | Non supporté par Mojang, cassé à chaque refonte du rendu (cinq depuis 1.21.5), ne marche pas avec Iris |
| Verdict | Base de toutes les capacités | Ultimes et moments où la joueuse ne bouge pas (levée d’épée de Marth : 0,8 s immobile ; ultime de Corrin : 1,5 s) | Écarté |

### Les couches d’une animation, dans l’approche A

Comme dans les studios (pose de repos, puis couches ajoutées), chaque capacité empile jusqu’à cinq choses, toutes déjà possibles en 26.3 :

1. **Pose de repos** composée pour l’écran : arme en bas à droite, pointe vers le réticule, centre dégagé (`display.firstperson_righthand` du modèle).
2. **Séquence de paliers** pour le geste : anticipation, frappe, tenue, retour. Deux ou trois paliers « étirés » sur la frappe (modèle allongé, comme la lame de Genji) remplacent le fondu manquant.
3. **Mouvement lissé de Minecraft** par-dessus : geste `stab` ou `whack` à durée choisie (`attack_animation`, `interact_animation`), descente et remontée à la sortie d’arme (`swap_animation_scale`), pose tenue d’arc ou de lance (`consumable.animation`).
4. **Caméra** : un recul de 1 à 3° en rotation relative au moment de la frappe, rendu en deux ou trois ticks. Désactivable dans `config.yml`, pour le confort.
5. **Écran** : un effet d’écran du pack fait de planches toutes faites (`Player#postEffects()`) ou la séquence d’images plein écran existante (`EffectHud`).

Règle de minutage reprise des studios : l’effet de jeu part au même tick qu’avant, et la frappe visuelle tombe sur ce tick ; ce qui dépasse est du retour, interruptible. Les durées en ticks du pantin (dans le code de chaque capacité) servent de partition commune aux deux vues.

### Questions ouvertes

- [ ] Le rendu à 20 paliers par seconde te convient-il, ou faut-il viser plus lissé quitte à prendre plus de risques ?
- [ ] Mains visibles (bras au skin du personnage) dès le premier essai, ou arme seule d’abord ?
- [ ] Le voile de recharge de Minecraft sur la case pendant une séquence : acceptable, ou à éviter (le serveur pousserait alors chaque palier lui-même, un paquet par tick) ?

## Première capacité d’essai

Le Contre de Marth, précédé de la sortie de la Falchion : c’est l’essai qui met à l’épreuve le plus de couches avec le moins de matière nouvelle.

- La Falchion 3D existe (`tools/build_falchion.py`), ainsi que les bras de Marth pour le pantin.
- Le geste a les quatre temps du métier, déjà posés pour la vue extérieure (`marth_contre`, `marth_contre_coup` dans `poses.txt`) : garde levée lame vers le bas (anticipation tenue), riposte en fente (frappe), bras tendu (tenue), retour.
- La garde est une pose tenue : elle teste la pose de repos et la lisibilité (l’épée ne doit pas masquer l’adversaire qu’on attend). La riposte teste la frappe en 2 ou 3 paliers, le geste `stab` lissé et le recul de caméra.
- Une session Marth est déjà ouverte : elle pourra reprendre l’essai tel quel.

Ce que l’essai doit trancher : si 20 paliers par seconde suffisent, combien de paliers une définition supporte, si le voile de recharge gêne, et si les bras du pantin sont réutilisables à l’écran.

### Prototype proposé (pas encore fait)

Un prototype sans toucher au plugin, en deux morceaux :

1. **Un aperçu interactif** dans un artefact privé : la vue caméra, une épée en pavés, le même geste joué en fondu continu et en 20 paliers par seconde, avec et sans le geste lissé par-dessus. Il répond à la première question ouverte sans lancer le jeu.
2. **Un mini-pack d’essai** (`dist/` n’est pas touché ; fichiers sous `docs/recherche/essai-premiere-personne/`) : un objet de test dont la définition enchaîne une vingtaine de paliers sur `cooldown`, et la commande `/give` qui le donne avec `use_cooldown`, `attack_animation` et `interact_animation`. Un clic droit lance la séquence. À essayer sur le serveur de test en 26.3.

La suite, si l’essai est concluant, revient aux sessions d’animation : l’outil qui écrit les définitions depuis des poses clés, et la classe qui lance une séquence depuis une capacité.

### Aperçu interactif (fait le 31 décembre 2026)

[Aperçu des animations à la première personne](https://claude.ai/artifact/CbZ6n2sbGUCGZ7HbWoV8Ys) joue le même geste sur trois écrans : continu, 20 poses par seconde brut, et 20 poses avec lissage et étirement. On y règle le geste, la vitesse, les mains visibles, le voile de recharge et le recul de caméra. L’épée et les bras sont des formes d’essai dessinées dans le navigateur ; ce n’est pas un rendu de Minecraft. Le mini-pack d’essai en jeu reste à faire.

Cadrage donné le 31 décembre : la vue subjective vise tous les personnages, et les références aimées sont Valorant et Overwatch.

## Sources et limites

Les liens sont placés à côté de chaque fait. Toutes les pages citées ont été ouvertes le 30 décembre 2026 ; aucune image, vidéo ni modèle n’a été copié.

### Vérifications faites hors du web

- Jar `io.papermc.paper:paper-api:26.3.build.273-stable` (dépôt Maven de Paper) : composants `ATTACK_ANIMATION`, `INTERACT_ANIMATION` (types `NONE`, `WHACK`, `STAB`, durée), `USE_COOLDOWN`, `CONSUMABLE` ; `Player#postEffects()`, `setRotation(Angle, Angle)`, `sendHurtAnimation`, `hideEntity`, `getCurrentInput` ; `HumanEntity#setCooldown(Key, int)` ; `TeleportFlag.Relative`.
- Client officiel 26.3 (téléchargé chez Mojang, lu sans être exécuté ni conservé dans le dépôt) : la propriété `cooldown` appelle `getCooldownPercent` avec une fraction de tick nulle ; `use_duration` lit des ticks entiers ; l’état de la main est recalculé à chaque image.

### Sources refusées ou illisibles (rien n’a été contourné)

- Wiki de Valve (pages Viewmodel), autodesk.com (Riot et Maya), cgcookie.com, twinfinite.net, overwatch.fandom.com : accès refusé. Le « 60 images par seconde » des animations de Valorant et les temps de sortie d’arme n’ont donc pas de source lue.
- minecraft.net (article du snapshot 26.3), feedback.minecraft.net, bugs.mojang.com : refus ou page vide ; remplacés par minecraft.wiki et mojira.dev.
- La javadoc Paper en ligne est celle de 26.4.1, pas de 26.3 : seules les signatures relues dans le jar valent pour 26.3.
- Aucune page technique trouvée pour les grands serveurs (MCC Island, Hypixel, Wynncraft, Origin Realms) ni pour les serveurs « façon Valorant ».

### Reste à éprouver en jeu

- Le rendu réel d’une `transformation` par palier en `firstperson_righthand`, et le nombre de paliers supporté.
- La superposition du geste lissé de Minecraft et d’une séquence de paliers.
- Les effets d’écran du pack déclenchés par `postEffects()`, avec et sans Sodium ou Iris.
- Le comportement d’un objet affiché passager de la joueuse en vue subjective (approche B).
