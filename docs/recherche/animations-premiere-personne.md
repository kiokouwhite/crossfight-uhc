# Animations à la première personne pour Crossfight UHC

Recherche du 30 décembre 2026, pour les sessions d'animation (Marth, Yuki, les suivantes). Version annotable : https://claude.ai/artifact/65YbhGgaDzieDUjUCuBpW8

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
