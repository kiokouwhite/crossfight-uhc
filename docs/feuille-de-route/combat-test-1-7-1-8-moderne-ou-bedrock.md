# Combat : test, 1.7, 1.8, moderne ou bedrock

Règle `combat` (`pvp.combat` dans `config.yml`) : `test` par défaut, `1.7`, `1.8`, `moderne` ou `bedrock`. Elle se change à tout moment, partie lancée comprise, avec `/cf regle combat <valeur>` ou avec l'épée en diamant du menu des règles (clic gauche : suivant, clic droit : précédent) ; le changement vaut tout de suite pour tous les joueurs.

| Valeur | Combat |
|---|---|
| `test` | Le Combat Test 8c de Mojang (août 2020), la dernière version de ses essais de combat (`listener/CombatTestListener.java`) |
| `1.7` | Le combat de la 1.7.10 (`listener/LegacyCombatListener.java`) |
| `1.8` | Le combat de la 1.8.9 : celui de la 1.7 côté serveur, à trois détails près (plus bas) |
| `moderne` | Le combat de Minecraft aujourd'hui, sans retouche (temps de recharge, balayage, boucliers d'aujourd'hui) |
| `bedrock` | Le combat de Minecraft Bedrock tel qu'on le joue sur The Hive (`listener/BedrockCombatListener.java`, plus ce qu'il partage avec la 1.7 et la 1.8) |

**Combat Test 8c** (`test`). Tout se fait côté serveur : le jeu des joueurs reste celui d'aujourd'hui, et sa jauge d'attaque montre la charge de l'arme en main. Les chiffres sont dans `game/CombatMath.java`, vérifiés par `CombatMathTest`.

- **Attaque chargée** : un coup ne part qu'à 100 % de charge. Un clic donné entre 80 et 100 % est gardé, et le coup part tout seul à 100 % si l'ennemi est toujours au bout du viseur ; avant 80 %, le clic ne fait rien. Changer d'objet en main ne remet pas la charge à zéro.
- **Charge jusqu'à 200 %** : dès 195 %, on frappe un bloc plus loin.
- **Chaque arme a ses dégâts, sa vitesse et sa portée** :

| Arme | Dégâts (bois, or, pierre ou cuivre / fer / diamant / netherite) | Coups par seconde | Portée |
|---|---|---|---|
| Épée | 4 / 5 / 6 / 7 | 3 | 3 blocs |
| Hache | 5 / 6 / 7 / 8 | 2 | 2,5 blocs |
| Pioche | 3 / 4 / 5 / 6 | 2,5 | 2,5 blocs |
| Pelle | 2 / 3 / 4 / 5 | 2 | 2,5 blocs |
| Houe | 2 / 3 / 3 / 4 | 2 en bois, 2,5 en pierre ou cuivre, 3 en fer, 3,5 en or, diamant et netherite | 3,5 blocs |
| Trident | 7 | 2 | 3,5 blocs |
| Lance (coup d'estoc) | 1 en bois ou en or, 2 en pierre ou cuivre / 3 / 4 / 5 | 1,54 en bois, 1,33 en pierre, 1,18 en cuivre, 1,05 en fer et en or, 0,95 en diamant, 0,87 en netherite | de 2 à 4,5 blocs |
| Main nue, et tout objet qui n'est ni arme ni outil | 2 | 2,5 | 2,5 blocs |

- **Armes des personnages** : elles gardent leurs dégâts et prennent la vitesse et la portée d'une épée (3 coups par seconde, 3 blocs), ou d'une hache (2 coups par seconde, 2,5 blocs) quand ce sont des haches ; en forme de houe ou de trident, elles portent à 3,5 blocs. La masse garde ses chiffres d'aujourd'hui.
- **Lance** : absente du Combat Test, elle garde ses chiffres d'aujourd'hui (le tableau). Son coup d'estoc touche toutes les cibles sur sa ligne pour une seule charge, et passe à travers l'herbe. Sa charge (clic droit tenu) n'est pas un coup : elle n'attend pas la charge d'attaque et ses dégâts suivent la vitesse, comme aujourd'hui.
- **Invulnérabilité selon l'arme** : la victime d'un coup reste invulnérable de 0,3 à 0,5 seconde selon la vitesse de l'arme, pour que tous les coups d'une arme rapide portent (0,35 seconde après un coup d'épée).
- **Coups critiques** : en tombant, même en courant, 1,5 fois les dégâts, enchantements compris.
- **Recul** : en l'air, on est repoussé vers le haut aussi, comme au sol.
- **Balayage** : seulement avec Affilage, à partir de 185 % de charge (190 % à la hache). Les ennemis autour de la cible prennent 1 plus 25, 33 ou 37,5 % des dégâts de l'arme (Affilage I, II ou III), et un peu de recul.
- **Bouclier** : il se lève sans délai et protège sur 148 degrés devant soi. Il n'arrête que 5 dégâts d'un coup de mêlée (10 avec une bannière), mais tous ceux d'un projectile, et d'une explosion qu'aucun joueur n'a causée. Derrière son bouclier, on ne prend que la moitié du recul, et le bouclier ne repousse plus l'attaquant. Accroupi au sol, le bouclier en main gauche protège de la même façon sans clic droit, et on peut frapper (jamais à plus de 100 % de charge). Un coup de hache bloque le bouclier 1,6 seconde.
- **Haches** : elles ne s'usent que d'un point par coup (deux aujourd'hui).
- **Arc** : la flèche part dans le regard (imprécision 0,25 au lieu de 1) tant que l'arc est bandé moins de 3 secondes ; au-delà, la précision se perd peu à peu et la flèche perd son critique. L'arbalète aussi tire sa flèche droit devant avec une imprécision de 0,25. L'élan vertical du tireur ne dévie plus ses flèches.
- **Projectiles** : ils ne rendent pas invulnérable (un coup d'épée juste après une flèche porte). Les boules de neige et les œufs se lancent toutes les 4 ticks et repoussent les joueurs.
- **Potions, lait, miel et soupes** : 1 seconde pour les boire (1,6 aujourd'hui). **Soin instantané** : 6 au niveau I, 12 au niveau II (4 et 8 aujourd'hui).
- **Repas** : un coup reçu (d'un joueur ou d'une créature, de près ou de loin) interrompt le repas ou la boisson.
- **À travers l'herbe** : on frappe à travers l'herbe, les fleurs et tout ce qui ne bloque pas le passage.
- **Clic maintenu** (règle `clic-maintenu`, non par défaut ; `pvp.hold-to-attack`) : sur « oui », pendant une partie, après un clic sur un ennemi, le coup suivant part seul un tick après 100 % de charge tant qu'il reste dans le viseur.

Pas repris du Combat Test : ce que seul son jeu savait faire (la jauge jusqu'à 200 %, le délai plus court après un coup dans le vide, les coups qui frôlent la cible), les piles de 64 boules de neige et de 16 potions, les changements de la faim et de la régénération, l'enchantement Cleaving, Empalement sous la pluie, et la Force et la Faiblesse à 20 % par niveau (la Force suit la règle `force`). Le jeu d'aujourd'hui montre encore l'effet de balayage d'une épée sans Affilage, sans dégâts.

**1.7 et 1.8.** Les deux se battaient pareil côté serveur :

- **Pas de délai d'attaque**, pas d'attaque balayante.
- **6 coups par seconde au plus** : au-delà, le coup ne part pas (une réserve qui se remplit de 0,3 coup par tick).
- **Clic maintenu** (règle `clic-maintenu`) : sur « oui », pendant une partie, après un clic sur un ennemi, les coups s'enchaînent seuls à 6 par seconde tant qu'il reste dans le viseur, sans mur entre eux. Repoussé hors de portée, l'ennemi reste visé (jusqu'à 14 blocs) : les coups reprennent dès qu'il revient à portée. Le jeu ne dit pas au serveur quand le bouton est relâché : l'enchaînement s'arrête quand le viseur a quitté l'ennemi depuis plus d'une demi-seconde, et un nouveau clic le relance.
- **Recul d'époque** : la vitesse de la victime est divisée par deux, puis 0,4 à l'horizontale (à l'opposé de l'attaquant) et 0,4 à la verticale (0,4 au plus). Un coup porté en courant, ou avec Recul, ajoute 0,5 par niveau dans le regard de l'attaquant et 0,1 vers le haut. C'est le calcul de la 1.7, envoyé à la place du recul du jeu.
- **Coups critiques d'époque** : en tombant, même en courant, les dégâts de l'arme (Force comprise) font 1,5 fois plus, puis Tranchant s'ajoute.
- **Tranchant** : +1,25 par niveau (au lieu de +0,5 par niveau, +0,5).
- **Armure** : 4 % de dégâts en moins par point d'armure (80 % au plus), quelle que soit la force du coup ; Résistance, Protection et absorption suivent. Les dégâts des capacités, qui ignorent l'armure, ne changent pas.
- **Parade à l'épée** (règle `blocage-epee`, non par défaut ; `pvp.sword-blocking`) : clic droit maintenu, la moitié des dégâts, de tous les côtés, sans délai. Une épée dont le clic droit lance une capacité ne pare pas (ce clic est pris).
- **Canne à pêche, boules de neige, œufs** : ils repoussent les joueurs (un coup sans dégâts).
- **Perles** : pas de délai entre deux lancers. **Pomme dorée enchantée** : Régénération V 30 s, Absorption 2 min, Résistance et Résistance au feu 5 min.
- **Les joueurs ne se poussent pas** (côté serveur).

En 1.7 seulement : on ne monte d'un pas que 0,5 bloc (0,6 depuis la 1.8), les perles ne font jamais naître d'endermite (une chance sur vingt depuis la 1.8), et la carotte et la pomme de terre cuite nourrissent d'un point de plus (4 et 6 ; 3 et 5 depuis la 1.8). Le délai après un coup dans le vide, arrivé avec la 1.8, tient au jeu du joueur : le jeu d'aujourd'hui l'a, dans tous les modes.

Ce qui reste d'aujourd'hui en 1.7 et en 1.8, parce que c'est le jeu du joueur qui le décide : la portée et la détection des coups, les animations, les sons d'attaque.

Dans les trois combats sans délai d'attaque (1.7, 1.8, bedrock), un coup entièrement arrêté par un bouclier ne repousse pas celui qui se protège.

**Bedrock** (`bedrock`). Le combat de Minecraft Bedrock tel qu'on le joue sur The Hive, côté serveur : le jeu des joueurs reste celui de Java. Il partage avec la 1.7 et la 1.8 l'absence de délai d'attaque et d'attaque balayante, les 6 coups par seconde au plus et le clic maintenu (règle `clic-maintenu`). Les chiffres sont dans `game/CombatMath.java`, vérifiés par `CombatMathTest`.

- **Dégâts des armes de Bedrock**, Force comprise :

| Arme | Bois ou or | Pierre ou cuivre | Fer | Diamant | Netherite |
|---|---|---|---|---|---|
| Épée | 5 | 6 | 7 | 8 | 9 |
| Hache | 4 | 5 | 6 | 7 | 8 |
| Pioche ou houe | 3 | 4 | 5 | 6 | 7 |
| Pelle | 2 | 3 | 4 | 5 | 6 |
| Lance (coup d'estoc) | 1 | 2 | 3 | 4 | 5 |

- La lance garde ses dégâts d'aujourd'hui ; sa charge (clic droit tenu) aussi : ils suivent la vitesse. Le trident fait 9 ; la main nue et tout objet qui n'est ni arme ni outil, 1. La masse garde ses dégâts d'aujourd'hui, les armes des personnages et de la Lootbox les leurs. Une hache fabriquée ne blesse toujours ni joueur ni mannequin : ses dégâts de Bedrock ne valent que contre les créatures.
- **Enchantements** : Tranchant +1,25 par niveau ; Châtiment et Fléau des arthropodes +2,5 par niveau contre leurs cibles ; Empalement +2,5 par niveau contre une cible dans l'eau ou sous la pluie (le trident lancé aussi). La somme est arrondie vers le bas : Tranchant V ajoute 6.
- **Pas de coup critique** (The Hive les retire) : en tombant, un coup fait ses dégâts ordinaires.
- **Recul** : le calcul de la 1.7 (0,4 à l'horizontale et 0,4 en hauteur, en l'air aussi), mais un coup porté en courant ne repousse pas plus. L'enchantement Recul ajoute 0,5 par niveau, à l'opposé de l'attaquant.
- **Projectiles** : ils ne prennent pas l'élan du tireur. Une flèche d'arbalète fait toujours 9. Ses propres flèches ne touchent pas le tireur, donc pas d'envol à l'arc (The Hive le retire). Les boules de neige, les œufs, la canne à pêche et les perles repoussent les joueurs.
- **Bouclier accroupi** : accroupi, un bouclier tenu dans une main ou l'autre se lève au bout de 5 ticks, sans clic droit. Il arrête tout ce qui vient de devant (180 degrés), sans dégâts ni recul : les coups de mêlée, les projectiles (sauf une flèche à Perforation), les explosions de creeper et de TNT allumée par un joueur. Il repousse l'attaquant au corps à corps (0,5). Un coup de hache le bloque 5 secondes. Il s'use des dégâts arrêtés, arrondis au-dessus, à partir de 3. Il se baisse le temps de frapper : il revient 5 ticks après chaque coup porté.
- **Bouclier levé au clic droit** : celui d'aujourd'hui, mais il repousse lui aussi l'attaquant au corps à corps.
- **Pomme dorée enchantée** : Régénération II pendant 30 secondes (20 aujourd'hui) ; le reste comme aujourd'hui.
- **Régénération naturelle** (règle `regeneration`, non par défaut) : 1 PV toutes les 4 secondes au plus ; la saturation ne l'accélère pas (aujourd'hui, jusqu'à 1 PV toutes les demi-secondes, faim pleine et saturée).
- Les coups critiques et l'élan des projectiles se coupent dans les réglages de Paper de chaque monde (`entities.behavior.disable-player-crits`, `misc.disable-relative-projectile-velocity`), sans toucher au fichier ; ils reviennent quand on quitte le combat bedrock.

Pas repris de Bedrock : la boîte de collision d'un joueur accroupi, que The Hive garde à sa hauteur debout (sur Java, elle baisse à 1,5 bloc, et c'est le jeu de l'attaquant qui vise) ; l'absorption de plusieurs pommes dorées mangées à la suite, qui s'additionne sur Bedrock jusqu'à 8 cœurs (un bogue, MCPE-160490) ; l'usure du bouclier levé au clic droit, les durées des potions, la portée des perles et les sons. Les chiffres exacts du recul de The Hive ne sont pas publics : c'est le recul de base de Bedrock.
