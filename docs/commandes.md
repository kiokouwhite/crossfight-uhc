# Commandes

| Commande | Rôle |
|---|---|
| `/cf start` / `/cf stop` | Lancer ou arrêter la partie (admin) |
| `/cf lobby` | Téléporter tous les joueurs sur la plateforme du lobby (admin, hors partie ; les joueurs en mode test restent où ils sont) |
| `/cf regenere [graine]` | Créer une map toute neuve et y amener tout le monde (admin, hors partie) |
| `/cf scenario [nom] [oui\|non]` | Voir les scénarios (tout le monde), en cocher ou décocher un (admin) |
| `/cf ferox oui\|non` | Répondre à la proposition de Regna Ferox |
| `/cf ferox lancer` | Ouvrir Regna Ferox tout de suite (admin, en partie) |
| `/cf test omori` | Zone de test avec la porte d'Omori devant soi, pour essayer le boss (une seconde fois pour la retirer) |
| `/cf test enigme [lieu]` | Un pilier par énigme de la réserve des Échos (quatorze), en cercle autour de soi : un clic droit ouvre l'énigme, habillée comme dans le lieu donné ; résolue, le pilier se rallume (une seconde fois sans lieu pour les retirer) |
| `/cf minijeu [quitter]` | Salle des mini-jeux (admin, hors partie) : emmène dans une salle à part où dix-neuf postes en cercle portent chacun le nom d'un mini-jeu (les quatorze énigmes des Échos, le casse-briques, le jeu de tir d'Anna, le tir d'Hyrule, la simulation et la forge d'Anna) ; un clic droit sur un poste lance le sien. Rien n'y est gagné et aucune quête n'avance. Une seconde fois, ou `quitter`, ramène d'où l'on venait. Alias : `mini-jeu`, `minijeux`, `mini-jeux`, `arcade` |
| `/cf omori lancer\|fermer\|phase <1-5>\|coups <n>` | Essayer l'événement Omori : l'ouvrir, le refermer, changer de phase, compter des coups (test) |
| `/cf map` | La carte de la map, dans la main : le vrai terrain vu du ciel (forêts, eau, relief, lieux bâtis ; il se dessine en partant du centre la première fois), les lieux cernés à leur couleur avec leur nom (sans le pack, un point blanc au-dessus du nom), l'arène, la bordure, soi (pointeur blanc) et son équipe (marques bleues avec le nom). Avec le pack complet, le tour de la carte est le cadre du pack d'interface (`tools/build_selection.py`) et l'objet a une icône de parchemin dans l'inventaire (`tools/build_icones.py`). Pour un admin : clic droit avec la carte pour viser un endroit, clic pour s'y téléporter |
| `/cf structure liste\|monde\|fiche\|placer\|disperser` | Les lieux posés au hasard sur la map : les lister (et la part que la bordure laisse à chacun), visiter le monde d'origine d'un lieu, écrire sa fiche, en poser un, poser ceux qui manquent (admin) |
| `/cf lootbox [1-4\|vague]` | Poser une Lootbox devant soi (tier au choix), ou lancer l'événement entier (test) |
| `/cf loot <objet\|tous>` | Recevoir un objet de Lootbox (test) |
| `/cf outils` | Remettre dans sa barre les outils d'administrateur (admin, hors partie) |
| `/cf admin [pseudo]` | Nommer (ou retirer) un administrateur de partie ; sans pseudo, la liste (opérateur) |
| `/cf regle [nom] [valeur]` | Voir toutes les règles de la partie, ou en changer une (admin) |
| `/cf avantage [joueur] [pommes\|armure\|arme] [valeur]` | Avantage de départ d'un joueur moins expérimenté (admin) : sans argument, qui a quoi ; `<joueur> aucun` retire tout |
| `/cf setsize SOLO|DUO|TRIO` | Format des équipes tirées au sort (admin) |
| `/cf desactiver <nom>` / `/cf activer <nom>` | Désactiver ou réactiver un personnage, une licence ou un format (`solo`, `duo`, `trio`) ; sans nom : ce qui est désactivé (admin) |
| `/cf setborder <rayon>` | Taille de la map (admin) |
| `/cf setpvp <minute>` | Minute d'activation du PvP (admin) |
| `/cf team create [solo\|duo\|trio]\|join <id>\|leave\|list` | Choisir son équipe dans le lobby (comme la bannière « Choisir son équipe ») |
| `/cf team add <joueur> <id>` | Forcer un joueur dans une équipe (admin) |
| `/cf perso [id]` | Ouvrir le menu de choix ou choisir un personnage |
| `/cf give <joueur> <perso>` | Forcer un personnage (admin, pour tester) |
| `/cf licences` | Lister les licences et personnages |
| `/cf hud` | Le menu d'affichage, pour soi : son HUD (celui de Minecraft, le custom HUD 1 ou le custom HUD 2, voir « Custom HUD »), les passifs, l'actif en cours, les effets des autres et leurs textes, le tableau de droite. Chaque choix est gardé d'une partie à l'autre |
| `/cf scoreboard hide\|show` | Cacher ou remettre le tableau de droite, pour soi (`/cf tableau` marche aussi ; sans argument, bascule). Le choix est gardé d'une partie à l'autre (`HudPrefs`, ligne « Tableau de droite » du menu `/cf hud`) |
| `/vivre` | Réapparaître quand on attend la mort de son équipe |
| `/cf test` | Entrer ou sortir du mode test (dans l'arène de Regna Ferox, équipement fourni) |
| `/cf annonce` | Affiche tout de suite le bilan des vies dans le ciel (en mode test, avec des exemples s'il n'y a pas eu de mort) |
| `/cf test duo [perso]` | Zone duo : essayer les ultimes en duo seul, avec un mannequin duo (une seconde fois sans personnage pour revenir) |
| `/cf test selection [licence]` | Essayer l'écran de sélection en 3D d'une licence (une seconde fois sans licence pour revenir) ; choisir un personnage le fait incarner |
| `/cf test third-person [perso]` | Troisième personne : un mannequin incarne le personnage et lance ses capacités sur toi, avec tes objets (une seconde fois sans personnage pour revenir) |
| `/cf change [perso]` | Changer de personnage en mode test |
| `/cf clear` | Remettre le terrain de test à neuf (blocs, entités, mannequins) |
| `/cf mannequin adversaire <perso>` | Un mannequin qui incarne le personnage : ses capacités offensives sont données en items, et les activer les lance depuis le mannequin contre toi |
| `/cf mannequin [nb] [attaque\|allie]` | Mannequins d'entraînement (ennemis, agressifs ou alliés), `/cf mannequin clear` pour les retirer |
| `/cf maj [redemarrer]` | Met le plugin à jour d'un coup (admin, ou la console) : télécharge le dernier jar publié (`dist/CrossfightUHC.jar` du dépôt), le compare au jar en service (SHA-1) et, s'il diffère, le range dans `plugins/update/` sous le nom du jar en service : le serveur le met en place à son prochain démarrage. Avec `redemarrer`, le serveur redémarre 5 secondes après (commande `restart` : il se relance si un script de redémarrage est réglé dans `spigot.yml`, sinon il s'arrête et il faut le relancer). Le jar est pris au dernier commit précis (l'adresse de la branche passe par un cache de quelques minutes) et le résultat est aussi écrit dans la console. Le pack complet n'est pas en ligne : il se pose toujours à la main (`util/Updater`) |
| `/cf demo contre\|falchion\|charisme\|leader\|byleth\|ult\|bylethult2\|embleme\|tutorat` | Pour filmer (admin). `bylethult2` : l'ultime de Byleth vu par elle. On part aussitôt dans les Ténèbres, avec Force, Vitesse et Résistance, et trois adversaires (10 cœurs sous leur faux pseudo) viennent frapper : leurs coups ne retirent presque rien, et chacun meurt en trois coups. Le dernier tué, on revient là où on était ; la même commande arrête avant. `ult` : l'ultime de Byleth vu par un ennemi. Byleth (adverse, 10 cœurs sous son faux pseudo) se tient devant soi et lance « Les Ténèbres se consumeront elles-mêmes » deux secondes plus tard, avec la mise en scène de la vraie capacité : on est immobilisé par la vague puis emporté avec elle dans les Ténèbres. Là, chaque coup lui retire deux cœurs sans la faire reculer ; au cinquième elle meurt, et tous deux reviennent dans le monde normal, là où ils étaient. La frapper de nouveau relance l'ultime. `byleth` (ou `vol-de-vie`) : l'Emblème de Feu de Byleth vu par un allié. Byleth (son skin, son Épée du Créateur, un faux pseudo précédé de sa tête) se tient devant soi, un peu à droite, face à un adversaire immobile à 5 blocs ; on tombe à 3 cœurs, puis elle le frappe toutes les 12 ticks (8 de dégâts) et chaque coup rend 10 % des dégâts au joueur (0,8 point de vie, s'il est à 10 blocs d'elle ou moins), avec un cœur au-dessus de lui et la carte alliée de l'Emblème de Feu à droite de l'écran. Tous les cœurs revenus, elle s'arrête ; frapper l'adversaire fait retomber à 3 cœurs et tout recommence ; la même commande retire les deux. `leader` (ou `esprit`) : Marth marche à côté de soi comme pour `charisme`, ses cœurs sous son nom (rouges, puis gris quand il les perd) ; tant qu'il a plus de 5 cœurs, son Esprit du Leader donne Force et sa carte alliée à droite. Un adversaire (skin au hasard, épée en fer) attend devant : frappe-le et il s'en prend à Marth, va jusqu'à lui et le frappe (mêmes coups d'épée que l'adversaire de `falchion`), un cœur par coup, jusqu'à 4 cœurs ; dès que Marth n'a plus que 5 cœurs, la Force et la carte s'en vont. Le joueur ne peut pas blesser Marth. Refrapper l'adversaire rend ses 10 cœurs à Marth et tout recommence ; la même commande retire les deux. `charisme` : un allié, cette fois : Marth (son skin, sa Falchion, un faux pseudo précédé de sa tête) marche à côté de soi, à droite, à sa hauteur et à son allure (il reprend le pas du joueur et vise sa place 4 ticks à l'avance, pour que chez celui qui filme il marche à côté et non derrière ; il saute une marche, revient d'un coup s'il est trop loin) ; à 10 blocs de lui ou moins, on a Vitesse et la carte alliée du Charisme de Marth à droite de l'écran, comme en partie ; la même commande le retire. `embleme [tier]` : une Lootbox devant soi (du tier donné, sinon au hasard), l'Emblème de Feu dedans à coup sûr, quel que soit celui qui l'ouvre ; un Marth qui a déjà la Sainte-Falchion retrouve sa Falchion ordinaire (`Marth.downgrade`), pour rejouer la transformation à chaque fois. `contre` et `falchion` : un adversaire de démonstration (la même commande le retire) : un mannequin à l'allure de joueur, skin de personnage au hasard, épée en fer, devant soi ; au-dessus de lui, exactement comme un joueur : un faux pseudo tiré au hasard, précédé de la tête du personnage de son skin (choisi parmi ceux qui ont leur tête et leur modèle articulé dans le pack), rien d'autre. Chacun de ses coups d'épée se voit : son modèle articulé arme l'épée au-dessus de l'épaule puis tranche en grande diagonale (les poses du glyphe rouge de Weiss), avec l'arc blanc du coup de taille, des étincelles, le son d'un coup appuyé et un petit élan juste avant. `contre` (en Marth) : il frappe dès que le Contre est lancé, dans sa seconde, prend la riposte, puis revient se placer devant soi. `falchion` : immobile tant qu'on ne le frappe pas ; frappé, il poursuit et frappe (un cœur par coup, quelle que soit l'armure) jusqu'à 5 cœurs pile, puis s'arrête ; le frapper de nouveau le relance (`game/DemoAdversaire.java`) `tutorat` : recevoir le Tutorat de Byleth sans Byleth. Chaque clic droit (un objet en main, ou en visant un bloc : le jeu n'envoie rien pour un clic droit à main vide dans le vide) ouvre le menu « Quel élève ? » (deux cartes illustrées : son propre personnage s'il est de Fire Emblem, puis les autres de la licence), puis le choix du domaine. La leçon est vraie (bonus, carte d'EXP, barre du tableau de droite) et fait toujours passer un niveau ; un domaine au niveau 4 repart de zéro. La même commande l'arrête. |
| `/cf ult [joueur] <pourcent>` | Régler la jauge d'Ultime (test) |
| `/cf heal` | Se soigner (test) |
| `/cf ally <testeur>` | Rejoindre l'équipe d'un autre testeur en mode test |
| `/cf duo [pourcent]` | Remplir les jauges d'Ultime en Duo (RWBY) et de Synergie (groupes duo) (test) |
| `/cf credits [n]` | Régler ses crédits Valorant (test) |
| `/cf titan [nom\|tous]` | Donner à Eren les pouvoirs d'un titan primordial (test) |
| `/cf test duo-third-person [perso]` | Troisième personne en duo : le mannequin du centre, ses coéquipières en mannequins duo, et ses ultimes en duo lancés sur le testeur (une seconde fois pour revenir) |
| `/cf test <lieu>` | Essayer un lieu tout de suite : emmène devant Anna (ou sur le cœur du lieu s'il n'a pas de quête), en survie pour pouvoir y casser et poser (`/cf lobby` ramène à la plateforme). Déjà posé sur la map, c'est immédiat ; sinon lui seul est posé, devant les autres et plus vite, et l'on y est emmené dès qu'il est prêt (avancement dans la barre d'action). Le début du nom suffit s'il a trois lettres au moins et ne désigne que lui (`/cf test mond`). Refusé pendant une partie |
| `/cf test arbre` | Forêt de test : des épicéas de taïga pour essayer l'équipement tridimensionnel (une seconde fois pour revenir) |
| `/cf effet resurrection` | Aperçu d'un effet qu'on ne peut pas déclencher seul (test) |
| `/cf aura <type>` | Recevoir une épée d'Aura sans la crafter (test) |
| `/cf choose` | John : choisir ses pouvoirs absorbés |
| `/cf delta <effet\|aleatoire>` | Ajouter une mutation Earth Delta (test) |
| `/cf kills <n>` | Régler son nombre de kills (test) |
| `/cf tome <id\|tous\|aleatoire>` / `/cf tome arc <ench>` | Tomes et enchantement d'arc de Hano (test) |
| `/cf burst` | Rendre son Burst de solitaire prêt (test) |
| `/cf sante <0-100>` | Régler la santé du Cœur Mourant du Drifter (test) |
| `/cf shoja <liste\|id\|tous\|raz>` | Arbre de Shoja : lister, équiper une capacité, tout débloquer, tout retirer (test) |
| `/cf pack` | Redemander le pack de sons (ouvert à tous) |
| `/cf son [nom]` | Compter les sons du pack, ou en jouer un (test) |
| `/cf dialogue <perso> <perso> [joueur]` | Écouter l'échange de deux personnages après leur choix (test) |
| `/cf musique [piste\|stop]` | Lister les musiques du pack, en écouter une en boucle, l'arrêter (test) |
