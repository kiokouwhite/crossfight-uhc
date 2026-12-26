# Mode PvP

`/cf pvp` ouvre un mode à part pour essayer le combat entre joueurs, hors de toute partie : des matchs par manches, en 1v1, 2v2 ou 3v3, sur une map au choix, avec ses propres réglages (`game/PvpMode.java`, `game/PvpRules.java`). Le serveur passe dans un état de jeu à lui (`GameState.PVP`), compté comme « en cours » : capacités, dégâts, recharges et charge de l'ultime marchent comme en partie, mais sans vies, sans événements, sans sac à dos d'équipe et sans les libertés du mode test (recharges gratuites, ultime offert). Il s'ouvre depuis le lobby seulement, et `/cf start` comme `/cf test` sont refusés tant qu'il est ouvert ; `/cf stop` le ferme.

**Déroulement.** Un hôte ouvre le mode (`/cf pvp ouvrir`, ou le menu de `/cf pvp`). Chacun rejoint les rouges ou les bleus (`/cf pvp rejoindre [rouge|bleu]`) et choisit son personnage (`/cf pvp perso [id]`, ou le menu : les licences, puis leurs personnages) : n'importe lequel, sans licence d'équipe ni doublon interdit ; qui n'a rien choisi en reçoit un au hasard. `/cf pvp lancer` démarre le match. À chaque manche, les combattants sont remis à neuf (personnage, armure, pommes dorées, vie pleine) et posés à leur départ ; un compte à rebours les tient immobiles, puis le combat commence. Un coup fatal ne tue pas : le combattant est « à terre » et regarde la suite en spectateur (une vraie mort, par `/kill` ou dans le vide, compte de même). L'équipe qui n'a plus personne debout perd la manche ; au bout du temps, le réglage `egalite` décide. Le match va à l'équipe qui gagne le nombre de manches voulu ; tout le monde revient alors au lobby, toujours dans son équipe, prêt pour un autre match. Ceux qui ne sont dans aucune équipe restent au lobby, à l'abri, et peuvent suivre le match (`/cf pvp regarder`).

**L'hôte compose.** Un opérateur ou un administrateur de partie peut tout décider pour chaque joueur, par le menu (`/cf pvp joueurs`, ou « Joueurs » dans le menu de `/cf pvp` : un clic sur un joueur ouvre sa fiche) ou par commande : son équipe (`/cf pvp equipe <joueur> rouge|bleu|aucune`), sa licence (`/cf pvp licence <joueur> <licence>|libre`) et son personnage (`/cf pvp attribuer <joueur> <personnage>`). Un joueur à qui une licence est attribuée ne choisit plus que parmi ses personnages (son menu s'ouvre directement dessus, et le tirage au hasard reste dans la licence) ; un personnage déjà choisi hors d'elle est oublié. Attribuer un personnage passe outre et déplace la licence avec lui. Les équipes ne se composent pas pendant un match, les personnages pas pendant une manche ; la licence et le personnage d'un joueur sont oubliés quand il quitte le mode.

**Seul.** Une équipe sans joueur est jouée par des mannequins agressifs (autant que le format), qui tombent pour de bon : on peut donc essayer un match sans adversaire. Ce sont les zombies du mode test : ils frappent mais n'ont ni personnage ni capacités.

**Les maps** (`/cf pvp map [nom|hasard]`) : la fosse de Regna Ferox (`ferox`), une plateforme avec des murets (`plateforme`), la forêt d'épicéas du mode test (`foret`), et chaque lieu installé sur le serveur, joué dans son monde d'origine (`hades`, `firelink`, `hyrule`…), les départs de part et d'autre de son cœur. Dans un lieu rien n'est gardé : la sauvegarde de son monde est coupée le temps du mode, les blocs temporaires des capacités sont remis à chaque manche, et aucun joueur d'équipe ne casse ni ne pose de bloc. Un combattant qui sort des bornes de la map revient à son départ.

**Les réglages** (`/cf pvp regle [nom] [valeur]`, ou le menu, où un clic passe à la valeur suivante) sont gardés dans `config.yml` sous `pvp-mode.` et ne touchent pas aux règles de la partie :

| Réglage | Défaut | Rôle |
|---|---|---|
| `format` | 3v3 | 1v1, 2v2 ou 3v3 (aussi `/cf pvp format`) |
| `manches` | 3 | manches à gagner (1 à 10) |
| `duree` | 180 s | durée d'une manche (30 à 900) |
| `preparation` | 5 s | compte à rebours sans bouger (0 à 30) |
| `egalite` | vie | au bout du temps : `vie` donne la manche à l'équipe la plus en forme (combattants debout, puis vie totale), `nul` à personne |
| `map-tournante` | non | chaque manche se joue sur la map suivante |
| `armure` | mixte | aucune, cuir, fer, mixte (celle du mode test), diamant |
| `protection` | 2 | niveau de Protection de l'armure (0 à 4) |
| `pommes` | 3 | pommes dorées par manche (0 à 16) |
| `degats` | 100 % | dégâts reçus (25 à 300) |
| `recharge` | 100 % | durée des recharges (10 à 300) |
| `ultime-depart` | 0 % | charge de l'ultime au début du match |
| `ultime-garde` | oui | l'ultime garde sa charge d'une manche à l'autre |
| `regeneration` | non | la vie remonte quand on a bien mangé |
| `faim` | non | la faim baisse (et l'on reçoit de quoi manger) |
| `chute` | oui | dégâts de chute |
| `tir-allie` | non | les armes blessent les coéquipiers (les capacités, elles, ne visent jamais un allié) |
| `changer-perso` | oui | changer de personnage entre deux manches |
| `mannequins` | oui | une équipe vide est jouée par des mannequins |

Les autres commandes : `/cf pvp quitter`, `/cf pvp arreter` (arrêter le match), `/cf pvp fermer` (fermer le mode : retour au lobby, équipes dissoutes). Ouvrir, fermer, lancer, arrêter, la map et les réglages sont réservés aux opérateurs et aux administrateurs de partie. Le tableau de droite montre le format, la map, la manche, le score, le temps et les combattants debout.

Limites connues : une équipe n'a qu'une licence à la fois dans le plugin, donc avec des personnages de licences différentes dans la même équipe, c'est la licence du dernier équipé qui compte pour les mécaniques de licence ; les passifs qui empêchent de mourir (l'« Insatiable » de Yuki) retardent la mise à terre comme en partie. Le test par bots : `node tools/testbot/pvp.js` (un 1v1 de deux manches, un match contre un mannequin, un lieu comme map).
