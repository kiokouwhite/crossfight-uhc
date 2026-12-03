# Niveaux d'armes

Règle `niveaux-armes`, active par défaut (`game/WeaponLevels.java` ; les valeurs voulues, arme par arme, sont dans `tools/armes_niveaux.txt`). L'arme de chaque personnage va du niveau 1 au niveau 5, 100 points d'expérience par niveau. Elle gagne 10 points tous les 10 cœurs infligés à un joueur (un demi-point par point de dégâts reçu par la cible, armure déduite ; un mannequin compte en mode test), et 10 points à chaque capacité active lancée pendant un combat contre un joueur (un coup donné ou reçu depuis moins de 15 secondes ; ni les passifs ni l'ultime ne comptent). Toutes les armes font 6 dégâts au niveau 1 et montent par quatre gains égaux jusqu'à leur valeur du niveau 5 ; les arcs gagnent un niveau de Puissance par niveau (Takumi de I à V, Hano de l'arc nu à IV). Le niveau est par joueur, pas par objet : il survit à la perte d'une vie, la Sainte Falchion, le couperet de Blake et la lame de secours de Takumi suivent le niveau de l'arme principale, et une tâche remet toutes les demi-secondes les armes du joueur à leur niveau (dégâts, Puissance, ligne « Niveau 2/5 (30/100) » de la fiche, avec les points du niveau en cours ; pendant un combat, ces points ne sont réécrits que trois secondes après le dernier coup, pour que l'arme ne saute pas dans la main). À part : le Mourning Knife de Kura n'a pas de niveaux (0,5 par kill, jusqu'à 16), les cônes de Kishi s'ajoutent au niveau (15,75 au plus), les armes passagères des capacités (`Weapons.special`) gardent leur valeur. Essai : `/cf arme`, `/cf arme niveau <n>`, `/cf arme xp <points>`.

**Armes blanches de Valorant.** Elles ne suivent pas cette courbe. Au début de la partie, un menu s'ouvre tout seul pour choisir une **catégorie**, pour toute la partie : le joueur commence avec le palier 1 de l'arme qu'il choisit. S'il ferme le menu sans choisir, il garde un Tactical Knife (7 dégâts) et rouvre le choix par un clic droit avec lui. L'arme monte ensuite d'un **palier tous les 2 niveaux d'arme** (niveaux 1-2 : palier 1, 3-4 : palier 2, 5-6 : palier 3, 7-8 : palier 4), et chaque arme a ses dégâts fixes. Quand un palier propose plusieurs armes, un clic droit avec l'arme ouvre le choix, et ce choix décide des armes suivantes. Sinon, le clic droit lance l'effet de l'arme.

| Catégorie | Palier | Arme | Dégâts | Effet |
|---|---|---|---|---|
| Couteau | 1 | Tactical Knife | 7 | |
| Couteau | 2 | Luxe Knife | 10 | |
| Couteau | 2 | Smite Knife | 8,5 | Clic droit : Force II 5 s (recharge 30 s) |
| Couteau | 3, après Luxe | Karambit Knife | 13,5 | |
| Couteau | 3, après Luxe | Xenohunter Knife | 12,5 | Clic droit : choisir un ennemi ; Force II contre lui seul, cible changeable à volonté |
| Couteau | 3, après Smite | Magepunk Knife | 12,5 | Clic droit : Force II 15 s (recharge 30 s) |
| Couteau | 3, après Smite | Glitchpop Knife | 11 | Clic droit : 15 s, les ennemis à 50 blocs brillent et Force II (recharge 30 s) |
| Balisong | 1 | Recon Balisong | 6 | Vitesse I |
| Balisong | 2 | Yoru's Stylish Butterfly Comb | 8 | Vitesse I ; clic droit : Vitesse II 10 s (recharge 20 s) |
| Balisong | 3 | RGX 11Z Pro Firefly | 10 | Vitesse II |
| Balisong | 4 | Champions 2022 Butterfly Knife | 12 | Vitesse II, et 0,2 niveau de Vitesse de plus à chaque kill |
| Éventail | 1 | Ignite Fan | 10 | Clic droit : Aura de feu 10 s (recharge 20 s) |
| Éventail | 1 | Celestial Fan | 10 | Clic droit : ruée de 5 blocs, un adversaire touché est éjecté de 10 blocs en l'air (recharge 15 s) |
| Éventail | 1 | Equilibrium Fan | 10 | Tous les 5 coups, Lenteur 5 s |
| Marteau et hache | 1 | .Sys Axe | 6 | Tous les 8 coups, Poison 3 s |
| Marteau et hache | 1 | Crimson Beast Hammer | 6 | Clic droit : le prochain coup donne Lenteur et Faiblesse 4 s (recharge 10 s) |
| Marteau et hache | 2, après .Sys Axe | Prime Axe | 8 | Tous les 10 coups, Poison 5 s |
| Marteau et hache | 2, après Crimson | Cryostasis Impact Drill | 8 | Clic droit : le prochain coup donne Lenteur et Faiblesse 7 s (recharge 10 s) |
| Marteau et hache | 3 | Glitchpop Axe | 11,5 | Clic droit : le prochain coup donne Lenteur et Faiblesse 7 s et Poison 3 s (recharge 10 s) |
| Marteau et hache | 4 | Doombringer Battleaxe | 12,5 | Clic droit : le prochain coup donne Lenteur et Faiblesse 8 s et Poison 5 s (recharge 10 s) |

L'Éventail n'a qu'un palier : ses trois armes se choisissent dès le début, et les niveaux ne lui apportent rien.

Côté code (`character/valorant/Melee.java`) : la catégorie et l'arme sont gardées par joueur pour toute la partie (elles survivent à la perte d'une vie) ; le niveau le plus haut d'un joueur de Valorant vaut deux fois le nombre de paliers de sa catégorie (6 ou 8 ; 1 pour l'Éventail). Force II et les Vitesses passent par `Boosts` (Force II : +2 points d'attaque avec la règle `force` à 1). Toutes ces armes sont pour l'instant des épées en fer renommées, sans modèle. Essai : `/cf arme categorie` fait rechoisir la catégorie.

**unOrdinary.** Chaque joueur commence avec un **Couteau** (6 dégâts, sans niveaux). Il ne peut fabriquer qu'**une seule épée d'Aura** par partie : quand il la fabrique, son Couteau disparaît, et c'est cette épée qui a les niveaux. S'il perd une vie, il retrouve son épée d'Aura à la place du Couteau.

Côté code (`character/unordinary/Unordinary.java`) : le Couteau est l'arme que rendent Arlo, John, Remi et Seraphina ; la fabrication d'une épée d'Aura est refusée à qui en a déjà fabriqué une (sauf en mode test), ne se prend que d'un clic simple, et retire le Couteau ; à la réapparition, le joueur qui a déjà fabriqué la sienne la retrouve à la place du Couteau s'il ne l'a plus. `/cf aura <type>` compte comme une fabrication.

**Le jeu de tir d'Anna.** À Sun-Speckled Terrace, une fois la quête faite, un clic sur Anna ouvre devant elle un jeu de tir vu de dessus, dans le goût des jeux MS-DOS (`game/Shooter.java`) : écran noir, les couleurs de l'EGA, des vaisseaux faits de gros carrés, des bips. Le vaisseau du joueur, en bas, suit le viseur et tire tout seul ; les vaisseaux ennemis descendent du haut de l'écran, de plus en plus serrés. Trois sortes : le chasseur vert (1 coup, 1 point d'expérience), le zigzag magenta (2 coups, 2 points) et le croiseur brun (5 coups, 5 points), qui tire droit devant lui. Chaque vaisseau abattu donne son expérience tout de suite (doublée ou divisée par deux par l'évènement des lieux), seulement pendant la partie. Trois vies : un vaisseau ou un tir ennemi qui touche en retire une ; à zéro, « GAME OVER », et un clic relance une partie. Pas de délai ni de plafond : on y joue autant qu'on veut. S'accroupir ferme le jeu. Le joueur reste dans le monde pendant qu'il joue, à la merci des autres. Ce jeu remplace l'expérience gagnée en restant dans le lieu. Pour l'essayer sans la quête : `/cf enigme tir`.

**La simulation d'Anna.** Au Sanctuaire de Lige-Feu, une fois la quête faite, Anna plonge le joueur dans sa simulation : une course vue de côté, où le coureur avance tout seul. Un clic le fait sauter ; il n'y a qu'un saut, il faut retoucher le sol pour ressauter. Il faut sauter par-dessus les flammes et les trous du sol, et passer sans sauter sous les pièges du plafond (une cage ou un pilier de briques, des piques dessous). Chaque pièce ramassée donne 1 point d'expérience à l'arme. Un obstacle touché arrête la course ; il faut attendre 5 secondes avant de la relancer d'un clic, autant de fois qu'on veut. La simulation donne au plus **100 points d'expérience toutes les 20 minutes** (de quoi gagner un niveau) : le tableau affiche « Exp 30/100 », puis le temps à attendre une fois les 100 points atteints.

Tant qu'un tableau est ouvert (une énigme, le casse-briques, la simulation), rien ne passe devant lui pour ce joueur : les entités qui brillent autour de lui disparaissent (sauf les joueurs), les feux de camp proches s'éteignent (leur fumée) et les bulles de dialogue se cachent ; tout revient à la fermeture (`Puzzles.calm`).

Avec le pack privé, la course est dessinée en pixel art (`tools/build_runner.py`, la police `runner`) : le fond (une longue salle de château composée par l'outil : plafond et sol de briques, fenêtres gothiques où l'on voit le ciel, murs aux yeux rouges, torches, herse) vient du pack « 32x32 Castle Tileset » ; il est découpé en 42 tranches de 16 pixels qui défilent en boucle à la vitesse des obstacles, et deux caches sombres couvrent ce qui dépasse du cadre à gauche et à droite, la coureuse (l'ourson du pack « Pixel Art 2D - Endless Runner », que l'outil refait en Anna : cheveux rouges et queue de cheval, tenue cramoisie au devant doré) ; les flammes animées du sol, la cage, le pilier de briques et les pièces qui tournent viennent du premier pack, les piques sous les pièges du plafond du second ; le trou dans le sol est dessiné par l'outil, ainsi que le son du saut et celui de la chute (`ability.runner_saut`, `ability.runner_chute`, ajoutés au pack privé par `tools/add_audio.py`). Ces packs sont à déposer dans `prive/runner/` (`castle/`, `coureur/`) et ne sont pas versionnés. Sans eux, la course garde ses rectangles de couleur.

Comme à la forge, le joueur est emmené dans une salle noire à part (le monde `crossfight_forge`, loin des enclumes), seul devant le tableau, et revient d'où il venait quand il le ferme.

Côté code : `game/Runner.java` (un tableau `PanelGame`, comme le casse-briques), `WeaponLevels.simulated` (100 points au plus par période de 20 minutes, qui commence au premier point gagné ; 10 minutes quand le lieu est renforcé, 40 affaibli ; en mode test, le compte repart de zéro dès qu'il est plein). Essai sans le lieu : `/cf arme simulation`.

Pas encore fait : l'expérience des passifs (à définir par personnage), ce qu'un adversaire laisse à sa mort. Armed Blue Gunvolt et les armes à feu de Valorant restent sans niveaux.
