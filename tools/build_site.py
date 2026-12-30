#!/usr/bin/env python3
"""Fabrique le site du guide de Crossfight : une seule page HTML, à la manière d'un wiki de jeu de combat.

Usage :  python3 tools/build_site.py [--prive]

L'accueil tient en trois colonnes : les mécaniques (des boutons vers leurs pages), les personnages (une grille de
portraits rangée par licence) et les lieux (deux par rangée, chacun montré par son logo). Chaque personnage a sa
fiche (portrait, licence, voie, arme, puis ses capacités une à une : icône, type, temps de chargement, description),
chaque licence la sienne (particularité, personnages, ultimes en duo ou synergies). Les pages de mécaniques viennent
du README, comme le GitBook (tools/build_docs.py) : le README reste la source.

Sources : tools/guide_capacites.json (l'export du plugin, plugins/CrossfightUHC/capacites.json, à recopier ici quand
les capacités changent), tools/descriptions.txt (les descriptions accentuées), resourcepack/selection.txt (noms et
couleurs), resourcepack/selection_cartes.txt (cadrage des illustrations), README.md, et les règles du plugin
(src/main/java/com/kiokouwhite/crossfight/game/Rules.java) pour la minute de chaque événement ponctuel, montrée sur son bouton.

site/index.html se versionne et GitHub Pages le publie (.github/workflows/pages.yml). Il inclut les illustrations des
personnages (recadrées sur le visage, depuis resourcepack-prive/selection/art/ ; un personnage sans illustration est
une tuile à sa couleur) et les icônes des capacités (resourcepack-prive/, textures/item/icone/ ; une capacité sans
icône porte l'initiale de son type), ainsi que les logos des lieux (ceux du jeu, prive/logos/<lieu>/logo.png, réduits ;
un lieu sans logo est une tuile à sa couleur, avec son nom).
Deux versions : sans --prive, le site public, la 1.0 seule (tools/site_public.py retire de la page tout ce qui porte la
mention Coming soon) ; --prive écrit le site complet dans prive/site/, que git ignore : tout, Coming soon compris, et
les pages en plus de prive/site_complet.json (charger_complet).
Le site se navigue par l'ancre de l'adresse (#p-marth, #l-rwby, #m-force) : une seule page à héberger.
"""
import base64
import html
import io
import json
import re
import subprocess
import sys
import unicodedata

sys.path.insert(0, str(__import__("pathlib").Path(__file__).resolve().parent))
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PRIVATE = ROOT / "resourcepack-prive"
LOGOS = ROOT / "prive" / "logos"

# Les pages de mécaniques : (groupe, titre du bouton, titre de la partie du README).
PAGES = [
    ("Concept", "Le concept du jeu", "Concept"),
    ("Concept", "Le Lore", "Lore"),
    ("Voies", "Les voies des personnages", "Les voies des personnages"),
    ("Mécaniques", "Armes, capacités et ultimes", "Armes, capacités et ultimes"),
    ("Mécaniques", "Effets de potion", "Effets de potion"),
    ("Mécaniques", "À terre", "À terre"),
    ("Mécaniques", "Combat", "Combat : test, 1.7, 1.8, moderne ou bedrock"),
    ("Mécaniques", "Armures et armes", "Améliorations d'armure et armes en fer"),
    ("Mécaniques", "Niveaux d'armes", "Niveaux d'armes"),
    ("Mécaniques", "Sac à dos d'équipe", "Sac à dos d'équipe"),
    ("La partie", "Déroulement d'une partie", "Déroulement d'une partie"),
    ("La partie", "Choisir son équipe", "Choisir son équipe"),
    ("La partie", "Licences et formats", "Personnages, licences, formats, doublons"),
    ("La partie", "Règles", "Administrateurs de partie et règles"),
    ("La partie", "Scénarios", "Scénarios"),
    ("La partie", "Commandes", "Commandes"),
    ("Événements ponctuels", "Renforcement des lieux", "Renforcement des lieux"),
    ("Événements ponctuels", "Lootbox", "Événement Lootbox"),
    ("Événements ponctuels", "Regna Ferox", "Événement Regna Ferox"),
    ("Événements ponctuels", "La Forêt de la Mort", "La Forêt de la Mort"),
    ("Événements ponctuels", "Omori", "Événement Omori"),
    ("Événements ponctuels", "La Prison de Justice", "La Prison de Justice"),
    ("Événements ponctuels", "Match Found", "Événement Match Found"),
    ("Événements ponctuels", "Judgement", "Événement Judgement"),
    ("Événements aléatoires", "Le Vœu de Naga", "Le Vœu de Naga"),
    ("Événements aléatoires", "Le Grand Terrassement", "Le Grand Terrassement"),
    ("Événements aléatoires", "L'Ennui de Ryuk", "L'Ennui de Ryuk"),
    ("Événements aléatoires", "La Triforce", "La Triforce"),
    ("Événements aléatoires", "Grima", "Grima"),
    ("Événements aléatoires", "Les doigts de Sukuna", "Les doigts de Sukuna"),
    ("Événements aléatoires", "La Transmission du One for All", "La Transmission du One for All"),
    ("Événements aléatoires", "La Flèche", "La Flèche"),
    ("Événements aléatoires", "L'Anthem", "L'Anthem"),
]
# Les événements ponctuels et leur règle : leur bouton montre leur minute par défaut, lue dans game/Rules.java.
EVENT_RULES = {"Lootbox": "lootbox", "Regna Ferox": "regna-ferox", "Omori": "omori", "Match Found": "match-found", "Judgement": "judgement"}
# Les événements ponctuels dont la minute n'est pas une règle du plugin : le renforcement des lieux tourne dès le début.
MINUTES_FIXES = {"Renforcement des lieux": 0}
# Les événements ponctuels qui tombent à la minute d'un autre : leur bouton est sur la même ligne que le sien, côte à côte,
# sous la même minute.
MEME_MINUTE = {"La Prison de Justice": "Omori", "La Forêt de la Mort": "Regna Ferox"}
# Ce qui n'est pas fini : son bouton et sa page portent la mention WIP.
WIP = {"Niveaux d'armes", "Match Found", "Judgement", "Le Vœu de Naga", "Le Grand Terrassement", "Beacon Academy", "Forest of Hope", "L'Ennui de Ryuk", "La Triforce", "Grima", "Les doigts de Sukuna", "La Transmission du One for All", "La Flèche", "Quartier général", "Mondstadt", "Laputa", "Chromapolis",
       "Village Cocorico", "Pueblo", "Anor Londo", "Château de Bowser", "Ranch Lon Lon", "Hotland", "Stardew Craft", "Snowdin",
       "Hallownest", "Nation du Feu", "Kaer Morhen"}
# Ce qui n'est pas dans la 1.0 : le plugin le cache (game/ComingSoon.java, règle coming-soon) ou ne l'a pas encore. Son
# bouton, sa tuile et sa page portent la mention Coming soon, à la place de WIP. Les licences (et tous leurs
# personnages) sont nommées par leur id ; elles ne comptent pas dans le nombre de licences et de personnages du jeu.
COMING_SOON = {"Match Found", "Judgement", "La Prison de Justice", "Les doigts de Sukuna", "La Transmission du One for All", "La Flèche",
               "Forest of Hope", "Quartier général", "Anor Londo", "Château de Bowser", "Ranch Lon Lon", "Hotland",
               "Stardew Craft", "Snowdin", "Hallownest", "Nation du Feu", "Kaer Morhen"}
COMING_SOON_LICENCES = {"earth_delta", "gunvolt", "jujutsu_kaisen", "rpg_maker"}
# Ce qui n'est pas dans la 1.0 non plus, mais que le site complet montre avec la mention WIP au lieu de Coming soon. Le
# site public ne le montre pas (tools/site_public.py le reconnaît à la classe « apres »). Pour un personnage : "apres": True.
APRES = {"La Forêt de la Mort", "L'Anthem", "Maison d'Hadès", "Aperture Science", "Megaton", "Mercantîle"}
APRES_LICENCES = {"my_hero_academia", "arc_sys", "jojo", "naruto"}
# La mise à jour qui apporte chaque chose (feuille de route du README, « 6. Après la 1.0 » : le mois 4 est la 1.4), montrée
# à côté de sa mention Coming soon ou WIP. Par nom de page ou de lieu, et par id de licence (ses personnages la suivent).
MAJ = {"earth_delta": "Bonus", "Match Found": "1.1", "Judgement": "1.1", "jujutsu_kaisen": "1.2", "Les doigts de Sukuna": "1.2",
       "Forest of Hope": "1.3", "Quartier général": "1.3", "gunvolt": "1.4", "L'Anthem": "1.4",
       "Anor Londo": "1.5", "Château de Bowser": "1.5", "Ranch Lon Lon": "1.5", "Hotland": "1.5", "Stardew Craft": "1.5", "Snowdin": "1.5",
       "Hallownest": "1.5", "Nation du Feu": "1.5", "Kaer Morhen": "1.5", "rpg_maker": "1.6",
       "my_hero_academia": "1.7", "La Transmission du One for All": "1.7", "arc_sys": "1.8", "La Prison de Justice": "1.8",
       "jojo": "1.9", "La Flèche": "1.9", "naruto": "1.10", "La Forêt de la Mort": "1.10",
       "Maison d'Hadès": "1.11", "Aperture Science": "1.11", "Megaton": "1.11", "Mercantîle": "1.11"}
# Le site complet (--prive) a des pages en plus, que le site public ne montre pas : prive/site_complet.json, que git
# ignore. Chacune y a son groupe, son nom, la page après laquelle elle vient (« apres »), son texte en Markdown et, si
# c'est un événement ponctuel qui tombe à la minute d'un autre, cet autre (« meme_minute »). Elles sont Coming soon.
COMPLET = ROOT / "prive" / "site_complet.json"
# Les pages écrites ici (celles que le README ne décrit pas pour un joueur) : le titre de la partie, puis son texte en Markdown.
# Les quatre voies : (clé, nom, archétype, ce que fait un personnage de cette voie).
VOIES = [
    ("harmonie", "Voie de l'Harmonie", "Soutien", "Il renforce son équipe : des bonus pour ses alliés (Force, Vitesse, Résistance, soins)."),
    ("nihilite", "Voie de la Nihilité", "Affaiblissement", "Il affaiblit l'adversaire : malus, immobilisations, effets qui gênent ou diminuent l'ennemi."),
    ("chasse", "Voie de la Chasse", "Dégâts", "Il fait le plus de dégâts : c'est lui qui élimine les cibles."),
    ("destruction", "Voie de la Destruction", "Combattant", "Il tient la mêlée : solide, il encaisse et frappe au corps à corps."),
]
VOIE_DETAIL = {
    "harmonie": "Dans une équipe, c'est celui autour duquel on se regroupe : ses bonus profitent surtout aux alliés qui restent près de lui, et il vaut d'autant plus que l'équipe est nombreuse.",
    "nihilite": "Il prépare le terrain : une cible ralentie, immobilisée ou affaiblie est une cible que ses alliés achèvent. Il brille quand il ouvre le combat.",
    "chasse": "Il compte sur ses coéquipiers pour être protégé et renforcé, et en échange c'est lui qui fait tomber les adversaires. Il est souvent plus fragile ou plus exigeant à jouer.",
    "destruction": "Il va au contact et y reste : il tient la ligne, occupe l'adversaire et encaisse à la place des autres, tout en frappant fort de près.",
}
EXTRA = {
    "L'Anthem": """Dans 10 % des parties, une équipe est tirée au sort, en secret.

- **Le retour.** Quand le dernier joueur en vie de cette équipe perd sa dernière vie, il revient en mode Anthem, avec Force I et Résistance I.
- **Tant qu'il tient.** Il garde ce mode tant qu'il est en vie ; s'il retombe, il est éliminé.
- **Plus tard.** Chaque personnage aura son propre Anthem.

Cet événement n'est pas encore dans le jeu. Reste à décider si le serveur annonce l'Anthem quand il se déclenche.""",
    "La Forêt de la Mort": """À la 20e minute de la partie, en même temps que Regna Ferox, chaque équipe reçoit un rouleau : Ciel ou Terre. L'événement vient de la deuxième épreuve de l'examen chûnin de Naruto, où chaque équipe de trois reçoit un rouleau, doit prendre le rouleau opposé à une autre équipe, puis rejoindre au complet la tour au centre de la forêt.

- **Les rouleaux.** Chaque équipe reçoit un rouleau du Ciel ou un rouleau de la Terre. Un rouleau tombe quand son porteur meurt.
- **L'objectif.** L'équipe qui réunit les deux rouleaux et les apporte au quartier général, au centre de la map, avec tous ses membres en vie, gagne une récompense.

Cet événement n'est pas encore dans le jeu : sa récompense reste à choisir.""",
    "La Triforce": """Au début de chaque partie, il y a 10 % de chances (règle `triforce`) que le Temple du Temps se dresse à l'est de la ville du château d'Hyrule, avec la Triforce dedans. Les autres parties, le temple n'est pas là : il ne reste que son terre-plein.

- **Personne n'est prévenu.** Rien n'est annoncé au début de la partie. C'est Anna qui le dit, à l'équipe qui termine sa quête dans la ville.
- **La Triforce.** Elle flotte dans la dernière salle du temple, au-dessus du piédestal.
- **Elle se brise.** Dès qu'un joueur la touche, elle se brise en trois fragments : la **Force**, la **Sagesse** et le **Courage**. Chacun part dans un lieu différent de la map, et le serveur annonce à tous qui l'a touchée et où sont les trois fragments.
- **Les fragments.** Chaque fragment flotte dans son lieu. Le premier joueur qui s'en approche le prend, ce qui est annoncé aussi. Son bienfait est pour lui seul, tant qu'il le porte :

| Fragment | Bienfait |
|---|---|
| La Force | Force I, et son arme gagne un niveau |
| La Sagesse | Temps de chargement des capacités réduits de 25 %, et les ennemis à moins de 30 blocs brillent |
| Le Courage | 2 cœurs de vie maximale en plus ; une fois par partie, il survit à un coup mortel et garde 3 cœurs |

- **À la mort.** Si le porteur meurt, son fragment tombe là où il est mort et y flotte : le premier qui s'en approche le prend. Un fragment ne se jette pas.
- **Après.** Si une autre équipe finit la quête de la ville plus tard, Anna lui dit qui a touché la Triforce et quels fragments restent à prendre.""",
    "Les doigts de Sukuna": """À la 25e minute de chaque partie (règle `doigts-de-sukuna-minute`), il y a 10 % de chances (règle `doigts-de-sukuna`) que 5 doigts de Sukuna (règle `doigts-de-sukuna-nombre`) tombent sur la map, chacun dans un lieu tiré au sort. Le serveur annonce les lieux. Un doigt est un objet posé au sol, qui brille.

- **Manger un doigt.** Le joueur qui en ramasse un fait un clic droit avec lui pour le manger.
- **L'effet.** Chaque doigt mangé donne 1 cœur de vie maximale et 5 % de dégâts en plus. Les doigts se cumulent, jusqu'à 20 par joueur.
- **Le poison.** Manger un doigt donne l'effet Wither II pendant 6 secondes.
- **À la mort.** Quand le joueur perd une vie, ses doigts mangés retombent là où il est tombé, ce qui est annoncé à tous. Il perd leurs bienfaits, et le premier qui les ramasse peut les manger.""",
    "La Transmission du One for All": """À la 10e minute de chaque partie (règle `one-for-all-minute`), il y a 10 % de chances (règle `one-for-all`) qu'un joueur en vie tiré au sort reçoive le One for All. Le serveur annonce qu'un joueur en a hérité, sans dire qui.

- **Le pouvoir.** Le porteur fait 10 % de dégâts en plus, puis 5 % de plus toutes les 5 minutes (règle `one-for-all-palier`), jusqu'à 50 %.
- **La transmission.** Le porteur peut donner le pouvoir à un allié en vie : accroupi, main vide, deux clics droits sur lui en 5 secondes. L'allié reçoit le pouvoir avec toute sa réserve, qui continue de grandir.
- **Les braises.** Celui qui a donné le pouvoir garde le bonus qu'il avait au moment du don pendant 5 minutes (règle `one-for-all-braises`), puis le perd.
- **À la mort.** Si le porteur perd une vie sans avoir transmis le pouvoir, le One for All est perdu jusqu'à la fin de la partie, ce qui est annoncé à tous.""",
    "La Flèche": """À la 35e minute de chaque partie (règle `la-fleche-minute`), il y a 10 % de chances (règle `la-fleche`) que le serveur annonce : « La Flèche est tombée dans » un lieu de la map. Elle apparaît à un endroit tiré au sort dans ce lieu : un objet posé au sol, qui brille.

- **Se piquer.** Le joueur qui la tient fait un clic droit avec elle. Il perd 3 cœurs sur le coup, sans jamais en mourir.
- **Digne.** Il a 70 % de chances d'être digne : son Stand s'éveille, ce qui est annoncé à tous. Il reçoit un bienfait tiré au sort, gardé jusqu'à la fin de la partie : Force I, Vitesse I, Résistance I ou 3 cœurs de vie maximale.
- **Indigne.** Sinon, il a l'effet Wither II pendant 10 secondes et ne reçoit rien.
- **Trois usages.** La Flèche sert trois fois, une seule par joueur, qu'il ait été digne ou non. Elle peut donc passer à des alliés, ou être prise par un ennemi.""",
    "L'Ennui de Ryuk": """À la 30e minute de chaque partie (règle `ennui-de-ryuk-minute`), il y a 10 % de chances (règle `ennui-de-ryuk`) que le serveur annonce : « Un carnet est tombé dans » un lieu de la map. Le Death Note apparaît alors à un endroit tiré au sort dans ce lieu : un carnet posé au sol, qui brille.

- **Écrire un nom.** Le joueur qui ramasse le carnet fait un clic droit avec lui : un menu lui propose les joueurs adverses en vie à moins de 100 blocs. Il en choisit un.
- **L'effet.** Ce joueur perd 5 cœurs de vie maximale.
- **Le retour.** Il retrouve un cœur toutes les 20 minutes (règle `ennui-de-ryuk-retour`), et les retrouve tous d'un coup dès qu'il perd une vie.
- **Une seule fois.** Le carnet disparaît une fois le nom écrit. Un joueur déjà maudit ne peut pas être choisi une seconde fois.""",
    "Le Grand Terrassement": """Quand un joueur élimine Eren pour de bon (sa dernière vie), il y a 10 % de chances que le Grand Terrassement se déclenche (règle `grand-terrassement`). Le serveur l'annonce à tous.

- **Les Titans.** Des Titans colossaux se dressent aux quatre coins de la map.
- **Les lieux tombent un par un.** Toutes les 10 minutes (règle `terrassement-intervalle`), un lieu de la map tiré au sort est détruit : un Titan s'y dresse, et l'avantage du lieu est perdu pour tout le monde jusqu'à la fin de la partie. Une barre en haut de l'écran donne le temps avant le prochain lieu.
- **Le boss.** Quand tous les lieux sont détruits, Eren arrive au centre de la map sous sa forme du Grand Terrassement. Il tombe en 300 coups (un coup par joueur toutes les demi-secondes).
- **La récompense.** Le joueur qui lui porte le dernier coup a, jusqu'à la fin de la partie, l'avantage de tous les lieux de la map, y compris ceux qui ont été détruits.

Les attaques du boss ne sont pas encore définies : pour l'instant, il ne fait qu'encaisser les coups.""",
    "Le Vœu de Naga": """Quand Marth obtient l'Emblème de Feu dans une Lootbox, il y a 10 % de chances que le Vœu de Naga s'éveille (règle `voeu-de-naga`). Le serveur l'annonce à tous, et l'événement dure jusqu'à la fin de la partie.

Tant qu'il est éveillé, chaque Lootbox ouverte a 25 % de chances (règle `pierre-de-naga`) de contenir en plus une des cinq pierres de l'Emblème : **Azur**, **Argent**, **Gueules**, **Sable** et **Sinople**. La pierre est de préférence une de celles que le joueur qui ouvre la Lootbox n'a pas encore.

Le joueur qui réunit les cinq pierres fait un clic droit avec l'une d'elles pour faire son vœu, annoncé à tous.

Les bienfaits du vœu ne sont pas encore définis : pour l'instant, le vœu ne donne rien et le joueur garde ses pierres.""",
    "Niveaux d'armes": """L'arme de chaque personnage gagne de l'expérience pendant la partie et monte du **niveau 1** au **niveau 5** (règle `niveaux-armes`). Il faut 100 points pour passer un niveau.

- **Les coups.** L'arme gagne 10 points tous les 10 cœurs qu'elle inflige à un joueur.
- **Les capacités.** Chaque capacité active lancée donne 10 points, mais seulement pendant un combat contre un joueur (un coup donné ou reçu dans les 15 dernières secondes).
- **Les dégâts.** Toutes les armes font 6 dégâts au niveau 1. Chacune a sa propre valeur au niveau 5, et y monte par quatre gains égaux. Les arcs gagnent un niveau de Puissance par niveau.
- **Le niveau reste.** L'arme garde son niveau quand son porteur perd une vie. Le niveau est écrit sur l'arme.

| Licence | Personnage | Niveau 5 |
|---|---|---|
| Fire Emblem | Marth (Falchion) | 11 (Sainte Falchion : 12) |
| Fire Emblem | Corrin (Yato) | 10 |
| Fire Emblem | Takumi (Yumi Fujin) | Puissance I à V (lame de secours : 10) |
| Fire Emblem | Byleth (Épée du Créateur) | 11,5 |
| RWBY | Ruby (Crescent Rose) | 13,25 |
| RWBY | Yang (Ember Celica) | 14 |
| RWBY | Weiss (Myrtenaster) | 12 |
| RWBY | Blake (Gambol Shroud) | 11,75 (couperet : 13) |
| Shingeki no Kyojin | Eren (Lames) | 12 |
| Shingeki no Kyojin | Mikasa (Lames) | 13,5 |
| Shingeki no Kyojin | Livaï (Lames) | 13,5 |
| Shingeki no Kyojin | Armin (Lames) | 10 |
| unOrdinary | Tous : Épée d'Aura de soin | 11 |
| unOrdinary | Tous : Épée d'Aura d'immunité | 11,5 |
| unOrdinary | Tous : Épée d'Aura laser | 13,5 |
| unOrdinary | Tous : Épée d'Aura de chaleur | 13 |
| unOrdinary | Tous : Épée d'Aura de glue | 12,5 |
| Earth Delta | Kishi (Illumilame) | 13,25, plus 0,5 par cône (15,75 au plus) |
| Earth Delta | Kura (Mourning Knife) | Pas de niveaux : 0,5 par kill, jusqu'à 16 |
| Earth Delta | Taka | 12 |
| Earth Delta | Hano (Arc) | Arc nu, puis Puissance I à IV |
| Shoja's Memories | Hiro | 13 |
| Shoja's Memories | Pinkou | 10,5 |
| Shoja's Memories | Aida | 11,5 |
| Shoja's Memories | Crystal | 13 |
| Bloody Snow | Netsu | 12,75 |
| Bloody Snow | Kaze | 13,75 |
| Bloody Snow | Hannah | 13,5 |
| Bloody Snow | Eirika | 13,25 |
| Solitaires | Yuki | 15,5 |
| Solitaires | Drifter (Épée) | 14,25 |
| Solitaires | Shoja | 13,75 |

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

**unOrdinary.** Chaque joueur commence avec un **Couteau** (6 dégâts, sans niveaux). Il ne peut fabriquer qu'**une seule épée d'Aura** par partie : quand il la fabrique, son Couteau disparaît, et c'est cette épée qui a les niveaux. S'il perd une vie, il retrouve son épée d'Aura à la place du Couteau.

**La simulation d'Anna.** Au Sanctuaire de Lige-Feu, une fois la quête faite, Anna plonge le joueur dans sa simulation : il est emmené dans une salle à part, devant une course vue de côté où la coureuse avance toute seule dans un château. Un clic le fait sauter ; il n'y a qu'un saut, il faut retoucher le sol pour ressauter. Il faut sauter par-dessus les flammes et les trous du sol, et passer sans sauter sous les pièges du plafond (une cage ou un pilier de briques, des piques dessous). Chaque pièce ramassée donne 1 point d'expérience à l'arme. Un obstacle touché arrête la course ; il faut attendre 5 secondes avant de la relancer d'un clic, autant de fois qu'on veut. La simulation donne au plus **100 points d'expérience toutes les 20 minutes** (de quoi gagner un niveau) : le tableau affiche « Exp 30/100 », puis le temps à attendre une fois les 100 points atteints.

Ce qui n'est pas encore en jeu : les points gagnés quand un passif se déclenche, et ce qu'un adversaire laisse à sa mort. Les armes d'Armed Blue Gunvolt et les armes à feu de Valorant n'ont pas de niveaux.""",
    "Sac à dos d'équipe": """Pendant la partie, chaque joueur a un sac à dos en haut à droite de son inventaire. Un clic dessus ouvre un coffre de 27 cases **commun à toute son équipe** : ce qu'un joueur y dépose, ses coéquipiers peuvent le prendre, où qu'ils soient sur la map.

- Le sac ne se déplace pas, ne se jette pas et ne tombe pas à la mort de son porteur.
- Les objets de capacité et les armes des personnages n'y entrent pas.
- Les sacs sont vidés à chaque nouvelle partie.
- En mode test, chaque testeur a son propre sac.""",
    "Les voies des personnages": """Chaque personnage suit une des quatre voies. La voie ne change rien en jeu par elle-même : c'est un indicateur de son archétype, c'est-à-dire du rôle qu'il tient dans une équipe. Elle est écrite sur sa fiche et son signe figure sur sa carte.""",
    "Événement Match Found": """À la 40e minute de la partie (règle `match-found`), l'événement Match Found se tient dans un lieu de la map.

Cet événement n'est pas encore conçu : pour l'instant, le jeu se contente de l'annoncer.""",
    "Événement Judgement": """À la 50e minute de la partie (règle `judgement`), l'antre de Judgement s'ouvre au centre de la map.

Cet événement n'est pas encore conçu : pour l'instant, le jeu se contente de l'annoncer.""",
    "La Prison de Justice": """À la 30e minute de la partie, en même temps qu'Omori, une porte s'ouvre vers la prison de Justice. Dans le premier Guilty Gear, Justice, à la tête des Gears, est enfermée dans une prison dimensionnelle. En jeu, la prison est un monde à part, comme l'Espace Blanc d'Omori, où Justice attend enchaînée, en boss.

- **Devenir un Gear.** Tout joueur qui entre dans la prison devient un Gear le temps du combat : Force I et régénération.
- **L'ordre de Justice.** Justice commande les Gears : toutes les 30 secondes, un ordre les retourne contre leurs alliés. Un joueur qui joue Sol y échappe, comme dans l'histoire, où Justice n'a aucun pouvoir sur lui.
- **Le choix.** Quand Justice tombe, le joueur qui lui a porté le dernier coup, et lui seul, choisit. S'il accepte, il reste un Gear jusqu'à la fin de la partie, avec Force I, Résistance I et Vitesse I ; en échange, tous les 1000 % de dégâts subis (100 cœurs), il perd le contrôle pendant 10 secondes et attaque ses alliés, avec Force II, Vitesse II et Résistance II. S'il refuse, chaque membre de son équipe reçoit 64 pommes d'or.
- **Avec Omori.** Selon le nombre de joueurs, la Prison de Justice et Omori ont lieu tous les deux, ou un seul des deux, tiré au sort.

Cet événement n'est pas encore dans le jeu : son boss reste à concevoir.""",
    "Grima": """Cet événement aléatoire n'est pas encore conçu.""",
    "Armes, capacités et ultimes": """Chaque personnage a une arme, des capacités et un ultime. Ils sont dans sa barre d'objets dès le début de la partie, et on ne peut pas les jeter.

**L'arme.** Elle reste dans la première case de la barre. Personne ne fabrique d'épée : l'arme vient du personnage. Quand une capacité est liée à l'arme (étiquette « Sur l'arme » sur la fiche du personnage), elle se lance par un clic droit, l'arme en main.

**Les capacités.** Chaque capacité est un objet de la barre : un clic droit avec cet objet en main la lance. Ces objets ne ressemblent jamais à une arme ni à un outil, pour que personne ne frappe avec.

| Type | Comment elle marche |
|---|---|
| Actif | Elle se lance d'un clic droit, puis elle a un temps de chargement. La relancer trop tôt affiche le temps qu'il reste. |
| Passif | Il est toujours actif : il n'y a rien à lancer. |
| À bascule | Un clic l'allume, un autre l'éteint. Elle ne s'allume que si sa barre est assez remplie. |
| À modes | Chaque clic passe au mode suivant ; accroupi, il revient au précédent. |

Devant un coffre, une porte ou un autre bloc qui s'ouvre, le clic droit ouvre le bloc : il faut s'accroupir pour lancer la capacité. Un joueur à terre, ou dont les capacités sont annulées, ne lance rien ; ses passifs restent.

**L'ultime.** Il se charge avec les dégâts échangés entre joueurs. Une barre de vie pleine (10 cœurs) vaut 100 % de dégâts, et chaque 1 % infligé **ou** reçu charge l'ultime de 0,25 % : il faut donc 400 % de dégâts en tout, soit 40 cœurs infligés ou reçus. À 100 %, le joueur est prévenu ; un clic droit lance l'ultime, les joueurs proches en sont avertis, et la charge repart de zéro.

**Selon le format.** RWBY a un ultime en duo différent pour chaque paire de personnages. Les licences en duo ont des Synergies entre leurs deux personnages. Les solitaires ont un second ultime, le **Burst** : il se charge à 1000 % de dégâts infligés et sa charge est gardée après une mort.""",
    "Effets de potion": """Force, Vitesse et Résistance ne valent pas ce qu'elles valent dans Minecraft, et les capacités des personnages peuvent en donner une fraction de niveau.

| Effet | Par niveau | Dans Minecraft |
|---|---|---|
| Force | +1 point d'attaque (un demi-cœur) | +3 points d'attaque |
| Vitesse | +20 % de vitesse | +20 % de vitesse |
| Résistance | -20 % de dégâts reçus, 80 % au plus | -20 % de dégâts reçus |

**La Force est réduite.** Force I donne +1 point d'attaque, Force II +2, et ainsi de suite. Cela vaut pour la potion comme pour la Force que donnent les capacités. La règle `force` remet une autre valeur (3 : celle de Minecraft) ; elle s'applique tout de suite, même à ceux qui ont déjà l'effet.

**Les bonus fractionnaires.** Certaines capacités donnent moins d'un niveau : « Force 0.5 » ou « +0.2 Vitesse ». Une potion ne sait pas le faire, donc le bonus est ajouté directement au personnage : Force 0.5 donne +0,5 point d'attaque, +0.2 Vitesse donne un cinquième de niveau, soit +4 % de vitesse. Ces bonus s'ajoutent aux potions que le joueur porte déjà.

**Les potions d'Anna.** À Pearl, la quête finie, un clic droit sur Anna ouvre sa boutique, gratuite : on y choisit une potion parmi cinq (Force et Vitesse à boire ; Poison, Faiblesse et Lenteur à lancer), une toutes les 10 minutes par joueur.

**Ce qu'on voit en jeu.** Au-dessus de chaque joueur, après son nom, une icône montre chaque effet qu'il porte ; les potions et les bonus des capacités y sont additionnés.""",
    "Renforcement des lieux": """Dès le début de la partie, puis toutes les 20 minutes, deux lieux de la map sont tirés au sort : l'un est **renforcé**, l'autre **affaibli**, jusqu'au tirage suivant. Le premier tirage a lieu à la minute 0, et un même lieu n'est pas renforcé deux fois de suite quand un autre est possible. Le serveur annonce chaque tirage.

| Lieu | Renforcé | Affaibli |
|---|---|---|
| Garreg Mach | Enchantements gratuits | Enchantements deux fois plus chers |
| Shiganshina | Matériaux doublés à la forge, et de la netherite pour un A en difficile | Matériaux divisés par deux |
| Pearl | Toutes les potions d'Anna : une de chaque | Une seule potion toutes les 20 minutes |
| Central Town | Le marchand vend à moitié prix | Le marchand vend au double |
| Blossoming Arcadia | La roulette donne de 6 à 10 pommes dorées | La roulette ne donne que 3 à 6 pommes dorées |
| Sun-Speckled Terrace | Expérience doublée | Expérience divisée par deux |
| Forest of Hope | 5 Pikmin par dépouille donnée à l'Oignon | 2 Pikmin seulement par dépouille donnée à l'Oignon |
| Ville du château d'Hyrule | Le tir d'Hyrule se rejoue au bout de 10 minutes | Le tir d'Hyrule ne se rejoue qu'au bout de 40 minutes |
| Sanctuaire de Lige-Feu | 100 points d'arme toutes les 10 minutes dans la simulation | 100 points d'arme toutes les 40 minutes seulement |""",
}
# La quête des Échos en préparation (leurs tableaux ne sont pas encore dessinés).
ECHO_QUETE = "Les trois énigmes : trois piliers se dressent autour d'Anna, chacun garde une énigme tirée au hasard pour toi parmi quatorze."
# Les lieux de la map : (identifiant, nom, couleur, ce qu'on y gagne en un mot, la quête d'Anna, ce que le lieu rapporte).
LIEUX = [
    ("garreg-mach", "Garreg Mach", "#3f6fb5", "Enchantement", "La partie de pêche : prendre dix poissons à l'étang du monastère, au jeu des cercles.",
     "Anna enchante un objet : niveau I pour 1 niveau d'expérience, II pour 2, III pour 5. Protection pour l'armure, Puissance pour l'arc, Efficacité pour les outils."),
    ("shiganshina", "Shiganshina", "#8a5a3c", "Minerais", "La chasse au Titan : abattre un Titan de douze blocs de haut en cent coups, en esquivant ses cinq attaques.",
     "La forge d'Anna : un jeu de rythme à quatre touches qui donne du fer, de l'or et des diamants selon la note (C, B, A) et la difficulté."),
    ("pearl", "Pearl", "#4aa7b8", "Potions", "Les trois énigmes : trois piliers se dressent autour d'Anna, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs de Pearl : ardoise bleu nuit, rouge vif et turquoise.",
     "Une potion gratuite au choix toutes les 10 minutes : Force ou Vitesse à boire, Poison, Faiblesse ou Lenteur à lancer."),
    ("central-town", "Central Town", "#7a6cc4", "Marchand", "Les trois énigmes : trois piliers se dressent autour d'Anna, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs de Central Town : nuit indigo, magenta et cyan au néon.",
     "L'étalage d'Anna : quatre objets de Lootbox à acheter en diamants (2 à 8 selon le tier), changés toutes les 10 minutes."),
    ("arcadia", "Blossoming Arcadia", "#c9699a", "Pommes dorées", "La récolte : un casse-briques, où il faut rattraper quinze pommes.",
     "La roulette d'Anna : de 3 à 10 pommes dorées, une fois toutes les 10 minutes."),
    ("terrace", "Sun-Speckled Terrace", "#c9a23a", "Expérience", "L'ascension : passer dans l'ordre par cinq drapeaux numérotés, du premier à côté d'Anna jusqu'à celui du sommet.",
     "Anna ouvre son jeu de tir, dans le goût des jeux MS-DOS : le vaisseau suit le viseur et tire tout seul, chaque vaisseau ennemi abattu donne 1, 2 ou 5 points d'expérience. Enchaîner les vaisseaux fait monter un combo qui multiplie l\'expérience, jusqu\'à x5. Trois vies par partie, et on rejoue autant qu'on veut."),
    ("beacon", "Beacon Academy", "#b84a4a", "Lance", "Les trois énigmes : trois piliers se dressent autour d'Anna, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs de Beacon : noir, rouge, blanc et or.",
     "Anna te donne une lance en fer, rien qu'à toi : personne d'autre ne peut la ramasser, et elle ne tombe pas à ta mort. Si tu n'en as plus, elle t'en redonne une. Si quelqu'un te prend ta place, elle disparaît. Sans cette quête, la lance ne se fabrique pas (sauf pour Shoja)."),
    ("forest-of-hope", "Forest of Hope", "#4f9a55", "Pikmin et sifflet", "Les trois énigmes, en équipe : trois piliers se dressent autour d'Anna, chacun garde une énigme tirée au hasard parmi quatorze. Les tableaux sont aux couleurs de Forest of Hope : crème, vert feuille et fleurs.",
     "L'Oignon du lieu sert tout le monde, sans quête : donne-lui la dépouille d'un adversaire (la tête que laisse un joueur qui perd une vie, dans son hologramme ou au sol), il te rend de 2 à 5 Pikmin rouges, jaunes ou bleus. Lancés d'un clic droit, ils s'accrochent à l'ennemi 5 secondes et le mordent chaque seconde. Ils grandissent en mordant : après 10 cœurs infligés, une feuille devient un bourgeon, puis une fleur après 20 de plus, et sa morsure double à chaque fois. La quête finie, Anna donne son sifflet à chacun de ton équipe : un clic droit rappelle tes Pikmin à 32 blocs à la ronde, et rien ne les touche en chemin."),
    ("hyrule", "Ville du château d'Hyrule", "#3f9a7a", "Améliorations d'armure", "Les pots du marché : des pots sont posés dans les rues de la ville. On les casse d'un coup : certains sont vides, d'autres cachent un rubis. Il en faut dix. Anna attend sur la place du marché, devant la fontaine.",
     "Le tir d'Anna : une jauge à remplir en touchant des boules (quarante boules à toucher). Chaque tir gagné te donne le droit de fabriquer une Amélioration d'armure de plus (8 diamants autour d'un bloc d'or), en plus de celle que chacun peut fabriquer par partie. Après un tir gagné, tu attends 20 minutes avant de rejouer."),
    ("firelink", "Sanctuaire de Lige-Feu", "#c07a3a", "XP d'armes", "Les éclats de titanite : abattre les cinq carcasses qui rôdent autour d'Anna, chacune porte un éclat, puis allumer le feu de camp.",
     "Anna plonge le joueur dans sa simulation : une course vue de côté, où l'arme gagne 1 point d'expérience par pièce ramassée. 100 points au plus toutes les 20 minutes."),
    ("mondstadt", "Mondstadt", "#3e6a8a", "Arc", "Les trois énigmes : trois piliers se dressent autour d'Anna, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs de Mondstadt : murs blancs, toits bleu ardoise, or et tourbillons de vent.",
     "Anna te donne un arc, rien qu'à toi : personne d'autre ne peut le ramasser, et il ne tombe pas à ta mort. Sa Puissance suit le niveau de ton arme : rien au niveau 1, puis un niveau de Puissance de plus par niveau (Puissance IV au niveau 5). Si tu n'en as plus, elle t'en redonne un. Si quelqu'un te prend ta place, il disparaît. Sans cette quête, l'arc ne se fabrique pas (sauf pour Shoja)."),
    ("chromapolis", "Chromapolis", "#e8651a", "Trident", "Les trois énigmes : trois piliers se dressent autour d'Anna, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs de Chromapolis : asphalte de nuit, encre orange fluo, violette et vert citron.",
     "Anna te donne un trident, rien qu'à toi, déjà en Loyauté III : lancé, il revient dans ta main. Il fait 7 dégâts au corps à corps (9 hors Combat Test) et 8 lancé au niveau 1 de ton arme, un de plus par niveau (11 et 12 au niveau 5) ; son texte donne toujours ses dégâts du moment. Personne d'autre ne peut le ramasser, et il ne tombe pas à ta mort ; si tu n'en as plus, elle t'en redonne un. Si quelqu'un te prend ta place, il disparaît. Sans cette quête, le trident ne se fabrique pas (sauf pour Shoja, avec la recette du plugin)."),
    ("laputa", "Laputa", "#7fb6cf", "Élytres", "Les trois énigmes : l'île flotte au-dessus d'un gouffre, et Anna attend à son pied, au bord du gouffre (sur un ponton de bois si l'île est en mer). Trois piliers se dressent autour d'elle, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs de Laputa : ciel pâle, pierre usée, mousse et cristal bleu.",
     "Anna te donne une paire d'élytres, rien qu'à toi : personne d'autre ne peut s'en servir, et elles ne tombent pas à ta mort. Elles volent 10 secondes au niveau 1 de ton arme, 2 de plus par niveau (18 au niveau 5) ; posé, une seconde revient toutes les 5 secondes. À bout, tu redescends en chute lente. Si tu n'en as plus, elle t'en redonne. Si quelqu'un te prend ta place, elles s'envolent ; en vol ou sur l'île, tu redescends en chute lente."),
    ("cocorico", "Village Cocorico", "#d4694a", "Bouclier", "Les trois énigmes : trois piliers se dressent autour d'Anna, sur la place du village, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs du village : charpente de bois brun, crépi crème, tuiles rouge brique et lanternes.",
     "Anna te donne un bouclier, rien qu'à toi : il encaisse 10 coups au niveau 1 de ton arme, 2 de plus par niveau (18 au niveau 5), et un coup revient toutes les 5 secondes sans en encaisser. À bout, il se baisse jusqu'à ce qu'un coup revienne, 5 secondes plus tard. Personne d'autre ne peut le ramasser, et il ne tombe pas à ta mort ; si tu n'en as plus, elle t'en redonne un. Si quelqu'un te prend ta place, il disparaît. Sans cette quête, personne ne fabrique de bouclier."),
    ("pueblo", "Pueblo", "#5a4632", "Arbalète", "Les trois énigmes : trois piliers se dressent autour d'Anna, sur la place du village, chacun garde une énigme tirée au hasard pour toi parmi quatorze. Les tableaux sont aux couleurs du Pueblo : vieilles planches clouées, bois sombre et flamme de lanterne.",
     "Anna te donne une arbalète, rien qu'à toi : sa Perforation suit le niveau de ton arme, rien au niveau 1, puis un niveau de plus par niveau (Perforation IV au niveau 5). Personne d'autre ne peut la ramasser, et elle ne tombe pas à ta mort ; si tu n'en as plus, elle t'en redonne une. Si quelqu'un te prend ta place, elle disparaît. Sans cette quête, l'arbalète ne se fabrique pas (sauf pour Shoja)."),
    # Les Échos en préparation (deuxième et troisième séries) : la récompense est décidée, le lieu n'est pas encore en jeu (WIP).
    ("anor-londo", "Anor Londo", "#b89a5a", "Masse", ECHO_QUETE,
     "Anna te donne une masse, rien qu'à toi. Son coup écrasant (en chute) se recharge en 60 secondes au niveau 1 de ton arme, 10 de moins par niveau (20 secondes au niveau 5) ; pendant la recharge, elle frappe comme une arme normale. Un coup de masse ne fait jamais plus de 5 cœurs. Personne d'autre ne peut la ramasser, et elle ne tombe pas à ta mort ; si tu n'en as plus, elle t'en redonne une. Si quelqu'un te prend ta place, elle disparaît. Sans cette quête, personne ne fabrique de masse, pas même Shoja."),
    ("bowser", "Château de Bowser", "#8c2f22", "Seau de lave", ECHO_QUETE + " Le château est entouré de douves de lave.",
     "Anna te donne un seau de lave, rien qu'à toi : une fois vidé, il se remplit à nouveau 60 secondes plus tard au niveau 1 de ton arme, 10 de moins par niveau (20 secondes au niveau 5). Personne d'autre ne peut le ramasser, et il ne tombe pas à ta mort ; si tu n'en as plus, elle t'en redonne un. Si quelqu'un te prend ta place, il disparaît. Sans cette quête, personne ne remplit de seau de lave."),
    ("lonlon", "Ranch Lon Lon", "#c98a3a", "Cheval", ECHO_QUETE,
     "Anna te donne de quoi appeler ton cheval : un clic droit, et il apparaît sellé à côté de toi. Il a 15 cœurs au niveau 1 de ton arme, 2,5 de plus par niveau (25 au niveau 5). S'il meurt, il revient 2 minutes plus tard, 20 secondes de moins par niveau (40 secondes au niveau 5), et l'objet montre le temps qui reste. Si quelqu'un te prend ta place, ton cheval s'en va. Sans cette quête, personne n'apprivoise de cheval."),
    ("hotland", "Hotland", "#d0532a", "Briquet", ECHO_QUETE,
     "Anna te donne un briquet, rien qu'à toi : 5 charges au niveau 1 de ton arme, et une charge revient toutes les 30 secondes. Chaque niveau ajoute une charge et recharge 10 % plus vite (9 charges, une toutes les 18 secondes au niveau 5). Personne d'autre ne peut le ramasser, et il ne tombe pas à ta mort ; si tu n'en as plus, elle t'en redonne un. Si quelqu'un te prend ta place, il disparaît. Sans cette quête, personne ne fabrique de briquet."),
    ("stardew", "Stardew Craft", "#6aa84f", "Canne à pêche", ECHO_QUETE,
     "Anna te donne une canne à pêche, rien qu'à toi : un adversaire accroché est ramené vers toi. 5 charges au niveau 1 de ton arme, et une charge revient toutes les 20 secondes ; chaque niveau ajoute une charge et recharge 10 % plus vite (9 charges, une toutes les 12 secondes au niveau 5). Personne d'autre ne peut la ramasser, et elle ne tombe pas à ta mort ; si tu n'en as plus, elle t'en redonne une. Si quelqu'un te prend ta place, elle disparaît. Sans cette quête, personne ne fabrique de canne à pêche."),
    ("snowdin", "Snowdin", "#8fb8d8", "Boules de neige", ECHO_QUETE,
     "Anna te donne 5 boules de neige au niveau 1 de ton arme, et une revient toutes les 30 secondes ; chaque niveau en ajoute une et recharge 10 % plus vite (9 boules, une toutes les 18 secondes au niveau 5). Un joueur touché recule net. Si quelqu'un te prend ta place, elles disparaissent. Sans cette quête, personne ne ramasse de boules de neige."),
    ("hallownest", "Hallownest", "#5b6b8a", "Épines", ECHO_QUETE + " Anna attend à Dirtmouth, le village au-dessus du royaume.",
     "L'armure que tu portes a Épines : Épines I aux niveaux 1 et 2 de ton arme, Épines II aux niveaux 3 et 4, Épines III au niveau 5. Si quelqu'un te prend ta place, Épines s'en va. Personne d'autre ne peut avoir Épines : ni par la table d'enchantement, ni par l'enclume, ni par un livre ou un butin."),
    ("nation-feu", "Nation du Feu", "#b3262e", "Aura de feu et Flamme", ECHO_QUETE,
     "Tes épées ont Aura de feu et tes arcs Flamme, mais le feu ne prend qu'au 10e coup porté au niveau 1 de ton arme, deux coups de moins par niveau (au 2e coup au niveau 5). Chaque arme a son compteur, affiché dans la barre d'action, qui repart de zéro quand le feu prend. Si quelqu'un te prend ta place, le feu s'éteint. Personne d'autre ne peut avoir Aura de feu ni Flamme : ni par la table d'enchantement, ni par l'enclume, ni par un livre ou un butin."),
    ("kaermorhen", "Kaer Morhen", "#6f7b5a", "Loups", ECHO_QUETE,
     "Anna te donne de quoi appeler tes loups : 1 loup au niveau 1 de ton arme, avec une armure de loup dès le niveau 2, 2 loups au niveau 3 et 3 au niveau 5. Un loup mort revient 2 minutes plus tard, 20 secondes de moins par niveau (40 secondes au niveau 5). Si quelqu'un te prend ta place, tes loups s'en vont. Personne d'autre n'apprivoise de loup."),
    # Les lieux du mois 11 : l'objet est décidé, le reste est à concevoir.
    ("aperture", "Aperture Science", "#4aa3df", "Perles de l'Ender", ECHO_QUETE,
     "Anna te donne des perles de l'Ender, rien qu'à toi. Leur nombre reste à décider."),
    ("megaton", "Megaton", "#9a8a5a", "TNT", ECHO_QUETE,
     "Anna te donne de la TNT, rien qu'à toi. Sa quantité reste à décider."),
    ("mercantile", "Mercantîle", "#3fa7a0", "Charges de vent", ECHO_QUETE,
     "Anna te donne des charges de vent, rien qu'à toi. Leur nombre reste à décider."),
    ("hades", "Maison d'Hadès", "#8c1c2c", "Totem d'immortalité", "La quête se fait en équipe ; elle reste à décider.",
     "L'équipe reçoit des totems d'immortalité, un objet trop fort pour un Écho. Leur nombre reste à décider."),
    ("quartier-general", "Quartier général", "#6b7280", "Carte et traque", "Pas de quête : Anna le loue à une équipe pour 5 diamants, 10 pommes dorées ou 20 niveaux. Une seule équipe le tient à la fois.",
     "Au centre de la map. Tant qu'un membre de l'équipe y est, sa carte montre tous les ennemis en vie ; on ouvre leur fiche et on les traque à la boussole."),
    ("regna-ferox", "Arène de Regna Ferox", "#9a4f2c", "Duel d'équipes", "Pas de quête : à la 20e minute, deux équipes volontaires s'y affrontent.",
     "L'équipe gagnante reçoit le contenu d'une Lootbox de tier IV ; chaque joueur de l'équipe battue perd une vie."),
]
# Les trois sortes de lieux : les Ancrages (toujours là), les Échos (tirés au sort à chaque map) et les lieux
# d'événement (toujours là, pour un événement de la partie, sans quête ni privilège).
SORTES = {
    "ancrage": "Un Ancrage est sur toutes les maps. Sa quête se fait en équipe, et son privilège se tient par équipes : une équipe sur six et demie peut le tenir en même temps (2 équipes pour 30 joueurs en trios).",
    "echo": "Un Écho n'est pas sur toutes les maps : quelques-uns sont tirés au sort à la création de chaque map (2 pour une bordure de 850 blocs). Sa quête est individuelle, et son privilège n'est qu'au joueur qui l'a faite : trois joueurs sur dix peuvent le tenir en même temps (9 pour 30 joueurs).",
    "evenement": "Un lieu d'événement est sur toutes les maps et ne sert qu'à un événement de la partie : pas de quête ni de privilège, c'est l'événement qui rapporte.",
}
SORTE_NOMS = {"ancrage": ("Ancrage", "Ancrages"), "echo": ("Écho", "Échos"), "evenement": ("Lieu d'événement", "Lieux d'événement")}
# Les lieux d'événement.
LIEUX_EVENEMENT = {"regna-ferox"}
ECHOS = {"pearl", "central-town", "beacon", "mondstadt", "chromapolis", "laputa", "cocorico", "pueblo",
         "anor-londo", "bowser", "lonlon", "hotland", "stardew", "snowdin", "hallownest", "nation-feu", "kaermorhen", "aperture", "megaton", "mercantile"}
# Les lieux tires pour le renforcement (ceux du tableau de "Renforcement des lieux") : la note n'est que sur leur page.
RENFORCES = {"garreg-mach", "shiganshina", "pearl", "central-town", "arcadia", "terrace", "forest-of-hope", "hyrule", "firelink"}
WIP_TAG = ' <span class="tag wip">WIP</span>'
# Ce qui n'est pas dans la 1.0 porte la mention WIP, suivie de sa mise à jour (maj_tag) : la classe « apres » le distingue
# du WIP de la 1.0, et tools/site_public.py le retire du site public. (Le site a d'abord dit « Coming soon ».)
APRES_TAG = ' <span class="tag wip apres">WIP</span>'
SOON_TAG = APRES_TAG


def maj_tag(version):
    """La mise à jour qui apporte une chose, à côté de sa mention."""
    return f' <span class="tag maj">{esc(version)}</span>' if version else ""


def badge(name):
    """La mention d'un bouton ou d'une page : WIP « après » ou Coming soon (pas dans la 1.0), sinon WIP (pas fini), sinon rien."""
    plus_tard = APRES_TAG if name in APRES else SOON_TAG if name in COMING_SOON else ""
    return plus_tard + maj_tag(MAJ.get(name)) if plus_tard else WIP_TAG if name in WIP else ""


def event_minutes():
    """La minute par défaut de chaque événement ponctuel (« Lootbox » : 10), d'après les règles du plugin (game/Rules.java)."""
    src = (ROOT / "src" / "main" / "java" / "com" / "kiokouwhite" / "crossfight" / "game" / "Rules.java").read_text(encoding="utf-8")
    found = dict(re.findall(r'add\("([a-z-]+)", "game\.events\.[a-z-]+", (\d+),', src))
    minutes = {label: int(found[rule]) for label, rule in EVENT_RULES.items() if rule in found}
    minutes.update(MINUTES_FIXES)
    minutes.update({label: minutes[other] for label, other in MEME_MINUTE.items() if other in minutes})
    return minutes


def minute_tag(label, minutes):
    """La minute d'un événement ponctuel, à gauche de son bouton."""
    return f'<span class="min">{minutes[label]} min</span>' if label in minutes else ""


def buttons(items, minutes):
    """Les boutons d'un groupe de l'accueil. Deux événements à la même minute (MEME_MINUTE) partagent une ligne :
    la minute à gauche (au-dessus quand la colonne est étroite), puis les deux, côte à côte. Le second a la plus grande
    part de la ligne, sauf si le premier porte aussi une mention : ils ont alors la même (« egal »)."""
    pids = dict(items)
    pairs = {other: label for label, other in MEME_MINUTE.items() if label in pids and other in pids}
    out = []
    for label, pid in items:
        if label in pairs.values():
            continue
        if label in pairs:
            out.append(f'<div class="duo{" timed" if label in minutes else ""}{" egal" if badge(label) else ""}">{minute_tag(label, minutes)}'
                       + "".join(f'<a href="#{pids[l]}">{esc(l)}{badge(l)}</a>' for l in (label, pairs[label])) + "</div>")
        else:
            out.append(f'<a class="btn{" timed" if label in minutes else ""}" href="#{pid}">{minute_tag(label, minutes)}{esc(label)}{badge(label)}</a>')
    return "".join(out)


# Les kits en discussion (refontes pas encore codées) : prive/kits_prevus.json, hors dépôt comme site_complet.json. Le
# site complet seul leur donne un onglet « Refonte » sur la fiche du personnage ; l'export du plugin
# (tools/guide_capacites.json) et le site public n'en savent rien. Par personnage : "intro" (des paragraphes),
# "groupes" (chacun un "titre", une "note" et des "capacites" : nom, type, recharge en secondes, etat, "texte" et
# "a_valider", deux listes de paragraphes) et "ouvert" (ce qui n'est pas décidé).
KITS_PREVUS = ROOT / "prive" / "kits_prevus.json"


def kits_prevus():
    return json.loads(KITS_PREVUS.read_text(encoding="utf-8")) if KITS_PREVUS.exists() else {}


def refonte_html(kit):
    """L'onglet « Refonte » d'un personnage : son kit en discussion, groupe par groupe, ce qui reste à valider marqué."""
    out = ['<p class="note">Refonte en discussion : rien de cet onglet n\'est encore en jeu. '
           'L\'onglet « Vue d\'ensemble » décrit le kit jouable.</p>']
    out += [f'<p class="note">{esc(t)}</p>' for t in kit.get("intro", [])]
    for g in kit.get("groupes", []):
        out.append(f'<h3>{esc(g["titre"])}</h3>' + (f'<p class="note">{esc(g["note"])}</p>' if g.get("note") else ""))
        for a in g.get("capacites", []):
            kind = a.get("type", "Passif")
            tags = [f'<span class="tag t-{slug(kind)}">{esc(kind)}</span>']
            if a.get("recharge"):
                tags.append(f'<span class="tag">Temps de chargement : {a["recharge"]} s</span>')
            if a.get("etat"):
                tags.append(f'<span class="tag">{esc(a["etat"])}</span>')
            body = "".join(f"<p>{esc(t)}</p>" for t in a.get("texte", []))
            body += "".join(f'<p class="avalider"><b>À valider :</b> {esc(t)}</p>' for t in a.get("a_valider", []))
            # (« move prevu » : tools/site_fiches.py ne pose ses emplacements de GIF que sur les cartes du kit jouable)
            out.append(f'<article class="move prevu"><span class="aicon t-{slug(kind)}">{esc(kind[0])}</span><div class="mbody">'
                       f'<h4>{esc(a["nom"])}</h4><div class="tags">{"".join(tags)}</div>{body}</div></article>')
    if kit.get("ouvert"):
        out.append("<h3>Encore ouvert</h3><ul>" + "".join(f"<li>{esc(t)}</li>" for t in kit["ouvert"]) + "</ul>")
    return "".join(out)


def charger_complet():
    """Ajoute les pages du site complet (prive/site_complet.json, s'il existe) : chacune dans PAGES après la sienne, avec
    son texte, Coming soon, et côte à côte avec l'événement de sa minute s'il y en a un. Rend les pages ajoutées."""
    if not COMPLET.exists():
        return []
    ajouts = json.loads(COMPLET.read_text(encoding="utf-8"))["pages"]
    for p in ajouts:
        i = next(i for i, (group, label, section) in enumerate(PAGES) if label == p["apres"])
        PAGES.insert(i + 1, (p["groupe"], p["nom"], p["nom"]))
        EXTRA[p["nom"]] = p["texte"]
        COMING_SOON.add(p["nom"])
        if p.get("maj"):
            MAJ[p["nom"]] = p["maj"]
        if p.get("meme_minute"):
            MEME_MINUTE[p["nom"]] = p["meme_minute"]
    return ajouts


def mark_soon(licences):
    """Marque les licences coming soon et leurs personnages (« soon »), pour leurs tuiles et leurs pages."""
    for lic in licences:
        if lic["id"] in COMING_SOON_LICENCES:
            lic["soon"] = True
            for c in lic["characters"]:
                c["soon"] = True
        if lic["id"] in APRES_LICENCES:
            lic["apres"] = True
            for c in lic["characters"]:
                c["apres"] = True
        if lic["id"] in MAJ:
            lic["maj"] = MAJ[lic["id"]]
            for c in lic["characters"]:
                c["maj"] = MAJ[lic["id"]]
# Les lieux dont Anna donne l'objet (game/EchoItems.java) : la même note sur chacun, les règles communes à ces objets.
OBJETS_ANNA = {"beacon", "mondstadt", "chromapolis", "laputa", "cocorico", "pueblo"}
NOTE_OBJETS_ANNA = ("Les objets d'Anna ne s'usent pas et n'entrent dans aucune recette (établi, crafter, enclume, meule, table de forgeron, "
                    "table d'enchantement). Ils ne vont ni au four, ni dans un sac, ni dans une boîte de Shulker ; une trémie les laisse où ils sont. "
                    "À ta mort, ils ne tombent pas, même sous ta souris, dans la grille de ton inventaire ou dans un sac : reparle à Anna pour en "
                    "avoir un autre. Avec keep_inventory, tu les gardes.")
TEAM = {"TRIO": "Trio", "DUO": "Duo", "SOLO": "Solitaire"}
# Les licences en préparation : leurs personnages sont sur le site, sans capacités pour l'instant (WIP, ou Coming soon
# quand elles sont dans COMING_SOON_LICENCES).
# Elles ne comptent pas dans le nombre de licences et de personnages du jeu.
LICENCES_WIP = [
    {"team": "DUO", "id": "rpg_maker", "name": "RPG MAKER", "titre": "RPG Maker", "wip": True,
     "particularite": "Groupe en préparation : les capacités de ses quatre personnages et leurs six Synergies ne sont pas encore écrites.",
     "characters": [
         {"id": "mary", "name": "Mary", "origine": "Ib", "voie": "Voie de la Nihilite", "abilities": [], "wip": True},
         {"id": "g", "name": "G.", "origine": "Pocket Mirror", "voie": "Voie de l'Harmonie", "abilities": [], "wip": True},
         {"id": "madotsuki", "name": "Madotsuki", "origine": "Yume Nikki", "voie": "Voie de la Chasse", "abilities": [], "wip": True},
         {"id": "the_batter", "name": "The Batter", "court": "Batter", "origine": "OFF", "voie": "Voie de la Destruction", "abilities": [], "wip": True},
     ]},
    {"team": "TRIO", "id": "jujutsu_kaisen", "name": "JUJUTSU KAISEN", "titre": "Jujutsu Kaisen", "wip": True,
     "particularite": "Licence en préparation : les capacités de ses quatre personnages ne sont pas encore écrites.",
     "characters": [
         {"id": "yuji", "name": "Yuji Itadori", "court": "Yuji", "abilities": [], "wip": True},
         {"id": "gojo", "name": "Satoru Gojo", "court": "Gojo", "abilities": [], "wip": True},
         {"id": "sukuna", "name": "Ryomen Sukuna", "court": "Sukuna", "abilities": [], "wip": True},
         {"id": "toji", "name": "Toji Fushiguro", "court": "Toji", "abilities": [], "wip": True},
     ]},
    {"team": "TRIO", "id": "my_hero_academia", "name": "MY HERO ACADEMIA", "titre": "My Hero Academia", "wip": True,
     "particularite": "Licence en préparation : ses personnages ne sont pas encore choisis.", "characters": []},
    {"team": "DUO", "id": "arc_sys", "name": "ARC SYS", "titre": "Arc Sys", "wip": True,
     "particularite": "Groupe en préparation, tiré des jeux de combat d'Arc System Works : les capacités de ses quatre personnages ne sont pas encore écrites.",
     "characters": [
         {"id": "ragna", "name": "Ragna", "origine": "BlazBlue", "abilities": [], "wip": True},
         {"id": "arakune", "name": "Arakune", "origine": "BlazBlue", "abilities": [], "wip": True},
         {"id": "sol", "name": "Sol", "origine": "Guilty Gear", "abilities": [], "wip": True},
         {"id": "bridget", "name": "Bridget", "origine": "Guilty Gear", "abilities": [], "wip": True},
     ]},
    {"team": "TRIO", "id": "jojo", "name": "JOJO'S BIZARRE ADVENTURE", "titre": "JoJo's Bizarre Adventure", "wip": True,
     "particularite": "Licence en préparation : ses personnages ne sont pas encore choisis.", "characters": []},
    {"team": "TRIO", "id": "naruto", "name": "NARUTO", "titre": "Naruto", "wip": True,
     "particularite": "Licence en préparation : les capacités de ses quatre personnages ne sont pas encore écrites.",
     "characters": [
         {"id": "naruto_uzumaki", "name": "Naruto Uzumaki", "court": "Naruto", "abilities": [], "wip": True},
         {"id": "sakura", "name": "Sakura Haruno", "court": "Sakura", "abilities": [], "wip": True},
         {"id": "sasuke", "name": "Sasuke Uchiha", "court": "Sasuke", "abilities": [], "wip": True},
         {"id": "gaara", "name": "Gaara", "abilities": [], "wip": True},
     ]},
]
# Les personnages en préparation d'une licence déjà en jeu (par id de licence) : sur le site à la suite des autres, marqués
# Coming soon, ou WIP pour ceux qui portent "apres" (absents du site public eux aussi). Ils ne comptent pas dans le nombre
# de personnages du jeu. Un rôle déjà écrit se met ici, dans "abilities" (mêmes champs que l'export du plugin), avec
# "intro" pour les paragraphes en tête de fiche.
PERSOS_SOON = {"solitaire": [
    {"id": "sieun", "name": "Sieun", "origine": "Héros Fragile (le webtoon)", "voie": "Voie de la Nihilité", "weapon": "Objets du quotidien",
     "wip": True, "soon": True, "maj": "1.6",
     "intro": [
         "En entrant dans la Terre de Crossfight UHC, Sieun a été contaminé par le Flux, qui lui donne des capacités particulières. Ses armes sont des objets du quotidien qu'il charge de Flux.",
         "Ses effets négatifs : Weakness (−1 point d'attaque par stade), Slowness, Blindness (la vision baisse à chaque stade) et Brittleness (+20 % de dégâts reçus par stade). Chacun dure 30 secondes. Reposé alors qu'il est en cours, un effet gagne un stade, sans maximum, et sa durée devient (secondes restantes + 30) ÷ 2.",
     ],
     "weaponNote": "Sieun porte une seule arme à la fois, tirée au hasard. Elle change tous les 5 cœurs infligés, si son actif a déjà servi.",
     "abilities": [
         {"id": "sieun_stylo", "name": "Stylo", "type": "Actif", "weapon": True, "cooldown": 0,
          "description": "Sieun plante le stylo dans le torse de l'adversaire : Brittleness."},
         {"id": "sieun_livre", "name": "Livre", "type": "Actif", "weapon": True, "cooldown": 0,
          "description": "Sieun fait tomber l'adversaire, puis frappe sa jambe jusqu'à la casser : Slowness."},
         {"id": "sieun_sac", "name": "Sac d'école", "type": "Actif", "weapon": True, "cooldown": 0,
          "description": "Sieun attrape le bras de l'adversaire avec le sac, puis le casse : Weakness."},
         {"id": "sieun_brosse", "name": "Brosse à tableau", "type": "Actif", "weapon": True, "cooldown": 0,
          "description": "Sieun jette la brosse au sol : Blindness pour l'adversaire."},
         {"id": "sieun_brique", "name": "Brique", "type": "Passif", "weapon": True, "cooldown": 0,
          "description": "Pas d'actif : Sieun a Force II tant qu'il tient la brique."},
         {"id": "sieun_loi", "name": "Loi du Plus Faible", "type": "Passif", "cooldown": 0,
          "description": "Sieun a Faiblesse II de base (−2 points d'attaque). Face à chaque adversaire, elle change selon les stades d'effets négatifs qu'il lui a posés : 1 stade, Faiblesse I ; 2, plus de Faiblesse ; 3, Force I ; 4, Force II ; 5 et plus, Force III."},
         {"id": "sieun_morsure", "name": "Morsure de la Vipère Blanche", "type": "Passif", "cooldown": 0,
          "description": "Tous les 5 coups, l'adversaire reçoit un des quatre effets négatifs de Sieun, au hasard."},
         {"id": "sieun_equation", "name": "Équation Résolue", "type": "Activable", "cooldown": 20,
          "description": "Sieun cible un adversaire et esquive ses 20 prochains coups en combat 1.7, 1.8 et bedrock, 29 en combat test, 16 en combat moderne."},
         {"id": "sieun_yeux", "name": "Yeux Éteints", "type": "Actif", "cooldown": 60,
          "description": "L'adversaire le plus proche, à 30 blocs, ne peut plus rien faire pendant 20 secondes. Si Sieun le frappe, l'effet se brise. Il sert à écarter un adversaire pour en affronter un autre."},
         {"id": "sieun_ult", "name": "Heure de Colle", "type": "Ultime", "cooldown": 0,
          "description": "Une zone de 50 blocs de diamètre pendant 30 secondes : les autres adversaires en sont rejetés, et Sieun s'y bat avec l'adversaire le plus proche, qui ne peut pas en sortir."},
         {"id": "solo_burst", "name": "Burst : Agonie Calculée", "type": "Actif", "cooldown": 0,
          "description": "Les quatre effets négatifs de Sieun passent au stade III sur l'adversaire le plus proche. Se charge à 1000 % de dégâts infligés, compteur conservé entre les morts."},
     ]},
    {"id": "kim_dokja", "name": "Kim Dokja", "court": "Dokja", "origine": "Omniscient Reader's Viewpoint (le roman web)", "abilities": [], "wip": True, "apres": True, "maj": "1.12"},
]}


def lic_title(lic):
    return lic.get("titre") or lic["name"].title()
VOIE_COLOR = {"destruction": "#e0564f", "chasse": "#4fb86a", "harmonie": "#45b5c9", "nihilite": "#9a6fd8"}
TYPE_ORDER = ["Actif", "Passif", "Ultime"]


def slug(text):
    t = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "-", t).strip("-") or "page"


def esc(text):
    return html.escape(text or "", quote=True)


# ---------------------------------------------------------------- le README en HTML

def inline(text):
    """Le gras, le code et les liens d'une ligne de Markdown."""
    out, parts = [], re.split(r"(`[^`]+`)", text)
    for part in parts:
        if part.startswith("`") and part.endswith("`") and len(part) > 1:
            out.append("<code>" + esc(part[1:-1]) + "</code>")
            continue
        s = esc(part)
        s = re.sub(r"\[([^\]]+)\]\((https?://[^)\s]+)\)", r'<a href="\2" rel="noopener">\1</a>', s)
        s = re.sub(r"\*\*([^*]+)\*\*", r"<strong>\1</strong>", s)
        s = re.sub(r"(?<![\w*])\*([^*\s][^*]*)\*(?![\w*])", r"<em>\1</em>", s)
        out.append(s)
    return "".join(out).replace("\\|", "|")


def cells(row):
    return [c.strip() for c in re.split(r"(?<!\\)\|", row.strip().strip("|"))]


def markdown(lines):
    """Ce qu'il faut de Markdown pour le README : paragraphes, listes imbriquées, tableaux, blocs de code, intertitres."""
    out, i, n = [], 0, len(lines)

    def bullets(start, indent):
        items, k = [], start
        while k < n:
            m = re.match(r"^(\s*)[-*] (.*)$", lines[k])
            if not m or len(m.group(1)) < indent:
                break
            if len(m.group(1)) > indent:
                sub, k = bullets(k, len(m.group(1)))
                if items:
                    items[-1] += sub
                continue
            items.append(inline(m.group(2)))
            k += 1
            # un tableau glissé sous un point de liste
            while k < n and lines[k].strip().startswith("|"):
                rows = []
                while k < n and lines[k].strip().startswith("|"):
                    rows.append(lines[k])
                    k += 1
                items[-1] += table(rows)
            while k < n and not lines[k].strip() and k + 1 < n and (re.match(r"^\s*[-*] ", lines[k + 1]) or lines[k + 1].strip().startswith("|")):
                k += 1
        return "<ul>" + "".join(f"<li>{it}</li>" for it in items) + "</ul>", k

    def table(rows):
        head, body = cells(rows[0]), [cells(r) for r in rows[2:]]
        t = "<div class=\"scroll\"><table><thead><tr>" + "".join(f"<th>{inline(c)}</th>" for c in head) + "</tr></thead><tbody>"
        for r in body:
            t += "<tr>" + "".join(f"<td>{inline(c)}</td>" for c in r) + "</tr>"
        return t + "</tbody></table></div>"

    while i < n:
        line = lines[i]
        if not line.strip():
            i += 1
        elif line.startswith("```"):
            j = i + 1
            while j < n and not lines[j].startswith("```"):
                j += 1
            out.append("<pre><code>" + esc("\n".join(lines[i + 1:j])) + "</code></pre>")
            i = j + 1
        elif re.match(r"^#{3,6} ", line):
            out.append("<h3>" + inline(line.lstrip("#").strip()) + "</h3>")
            i += 1
        elif line.strip().startswith("|"):
            rows = []
            while i < n and lines[i].strip().startswith("|"):
                rows.append(lines[i])
                i += 1
            out.append(table(rows))
        elif re.match(r"^\s*[-*] ", line):
            block, i = bullets(i, len(line) - len(line.lstrip()))
            out.append(block)
        else:
            para = []
            while i < n and lines[i].strip() and not lines[i].startswith(("```", "#", "|")) and not re.match(r"^\s*[-*] ", lines[i]):
                para.append(lines[i].strip())
                i += 1
            out.append("<p>" + inline(" ".join(para)) + "</p>")
    return "\n".join(out)


def readme_sections():
    """Chaque partie du README (## ou ###), son titre et ses lignes ; une partie ## s'arrête à sa première sous-partie."""
    sections, current, fence = {}, None, False
    for line in (ROOT / "README.md").read_text(encoding="utf-8").splitlines():
        if line.startswith("```"):
            fence = not fence
        m = None if fence else re.match(r"^(#{2,3}) (.+)$", line)
        if m:
            current = m.group(2).strip()
            sections[current] = []
        elif current:
            sections[current].append(line)
    return sections


# ---------------------------------------------------------------- les données

def descriptions():
    out, f = {}, ROOT / "tools" / "descriptions.txt"
    for line in f.read_text(encoding="utf-8").splitlines() if f.exists() else []:
        if "\t" in line and not line.startswith("#"):
            key, text = line.split("\t", 1)
            out[key.strip()] = text.replace("\\n", "\n" if key.strip().endswith(".site") else " ").strip()
    return out


def strategies():
    out, f = {}, ROOT / "tools" / "strategies.txt"
    for line in f.read_text(encoding="utf-8").splitlines() if f.exists() else []:
        if "\t" in line and not line.startswith("#"):
            key, text = line.split("\t", 1)
            out[key.strip()] = text.replace("\\n", "\n").strip()
    return out


def apercus():
    """Onglet « Vue d'ensemble » : tools/apercus.txt, <id><TAB>étiquettes<TAB>accroche<TAB>paragraphes<TAB>forces<TAB>faiblesses<TAB>à jouer si<TAB>à éviter si."""
    out, f = {}, ROOT / "tools" / "apercus.txt"
    for line in f.read_text(encoding="utf-8").splitlines() if f.exists() else []:
        if "\t" in line and not line.startswith("#"):
            key, *parts = line.split("\t")
            out[key.strip()] = [t.replace("\\n", "\n").strip() for t in parts]
    return out


def apercu_html(parts):
    etiquettes, accroche, paragraphes, forces, faiblesses, joue, evite = (parts + [""] * 7)[:7]
    paires = lambda texte: [(a.strip(), b.strip()) for a, b in (t.split(" : ", 1) for t in texte.split("\n") if " : " in t)]

    def bloc(titre, classe, items):
        return f'<div class="{classe}"><h4>{titre}</h4><ul>{items}</ul></div>' if items else ""
    points = lambda texte: "".join(f"<li><b>{esc(a)}</b> : {esc(b)}</li>" for a, b in paires(texte))
    phrases = lambda texte: "".join(f"<li>{esc(t)}</li>" for t in texte.split("\n") if t)
    return ((f'<div class="etiq">{"".join(f"<span><small>{esc(a)}</small><b>{esc(b)}</b></span>" for a, b in paires(etiquettes))}</div>' if etiquettes else "")
            + f'<p class="accroche">{esc(accroche)}</p>' + "".join(f"<p>{esc(t)}</p>" for t in paragraphes.split("\n") if t)
            + f'<div class="pc">{bloc("Forces", "pour", points(forces))}{bloc("Faiblesses", "contre", points(faiblesses))}</div>'
            + (f'<div class="pc qui">{bloc("À jouer si", "pour", phrases(joue))}{bloc("À éviter si", "contre", phrases(evite))}</div>' if joue or evite else ""))


def histoires():
    """Onglet « Histoire » : tools/histoires.txt, <id><TAB>histoire<TAB>personnalité<TAB>dans Crossfight UHC."""
    out, f = {}, ROOT / "tools" / "histoires.txt"
    for line in f.read_text(encoding="utf-8").splitlines() if f.exists() else []:
        if "\t" in line and not line.startswith("#"):
            key, *parts = line.split("\t")
            out[key.strip()] = [t.replace("\\n", "\n").strip() for t in parts]
    return out


def lore_html(cid):
    parts = histoires().get(cid)
    if not parts:
        return '<p class="none">Histoire à venir.</p>'
    return "".join(f"<h4>{titre}</h4>" + "".join(f"<p>{esc(t)}</p>" for t in texte.split("\n"))
                   for titre, texte in zip(("Histoire", "Personnalité", "Dans Crossfight UHC"), parts) if texte)


def roster_colors():
    out = {}
    for line in (ROOT / "resourcepack" / "selection.txt").read_text(encoding="utf-8").splitlines():
        m = re.match(r"^(\w+)\s+(.+?)\s+(#[0-9a-fA-F]{6})\s*$", line)
        if m:
            out[m.group(1)] = m.group(3)
    return out


def framings():
    out, f = {}, ROOT / "resourcepack" / "selection_cartes.txt"
    for line in f.read_text(encoding="utf-8").splitlines():
        p = line.split()
        if len(p) >= 5 and not line.startswith("#"):
            out[p[0]] = (p[1], float(p[2]), float(p[3]), float(p[4]))
    return out


def data_uri(img, fmt, **kw):
    buf = io.BytesIO()
    img.save(buf, fmt, **kw)
    return f"data:image/{fmt.lower()};base64," + base64.b64encode(buf.getvalue()).decode()


# La fenêtre d'illustration dans la carte du jeu (400 × 752) : c'est elle que montre la vignette d'un personnage.
VIGNETTE = (24, 28, 376, 535)


def portraits(cid, frames):
    """L'illustration d'un personnage (pack privé), recadrée sur son visage : une vignette en hauteur et la carte du jeu."""
    src = PRIVATE / "selection" / "art" / f"{cid}.webp"
    if not src.exists() or cid not in frames:
        return None, None
    from PIL import Image
    art = Image.open(src).convert("RGBA")
    _, fx, fy, zoom = frames[cid]
    # La vignette est la fenêtre d'illustration de la carte du jeu, entière (plus haute que large) : la tête y est
    # cadrée comme à l'écran de sélection, sans être coupée.
    card = game_card(cid, art, frames[cid])
    thumb = card.crop(VIGNETTE).resize((176, 254), Image.LANCZOS)
    return data_uri(thumb, "WEBP", quality=82), data_uri(card, "WEBP", quality=86)


_CARDS = {}


def game_card(cid, art, framing):
    """La carte du personnage telle qu'on la voit à l'écran de sélection du jeu (tools/build_selection.py) : son
    illustration dans le cadre, son nom, le signe de sa voie, sur le portail teinté à sa couleur."""
    import build_selection as bs
    from PIL import Image
    if not _CARDS:
        sheet, meta = bs.portal()
        _CARDS["portal"] = sheet.crop((0, 0, meta["animation"]["width"], meta["animation"]["height"]))
        _CARDS["voies"] = {f.stem: bs.icon(bs.load(f)) for f in bs.sources("voie")}
        _CARDS["names"] = {i: (name, bs.hexrgb(color)) for i, name, color in bs.roster()}
    name, color = _CARDS["names"].get(cid, (cid.capitalize(), (200, 200, 200)))
    voie, fx, fy, zoom = framing
    front = bs.card(bs.load(PRIVATE / "selection" / "art" / f"{cid}.webp"), name, color, _CARDS["voies"].get(voie), (fx, fy, zoom))
    r, g, b, a = _CARDS["portal"].convert("RGBA").split()
    back = Image.merge("RGBA", [ch.point(lambda v, k=k: v * k // 255) for ch, k in zip((r, g, b), color)] + [a]).resize(front.size, Image.NEAREST)
    back.alpha_composite(front)
    return back.crop(back.getchannel("A").getbbox())


def weapon_icons():
    """Les armes dessinées en pixel art de 32 x 32 (tools/build_armes_pixel.py), par l'identifiant de leur capacité."""
    if "armes" not in _CARDS:
        import build_armes_pixel as ap
        _CARDS["armes"] = {"marth_falchion": ap.falchion(ap.FALCHION_COLOURS), "byleth_sword": ap.createur(), "takumi_yumi": ap.bow32(0)}
    return _CARDS["armes"]


def icon(aid):
    f = PRIVATE / "assets" / "crossfight" / "textures" / "item" / "icone" / f"{aid}.png"
    if f.exists():
        return "data:image/png;base64," + base64.b64encode(f.read_bytes()).decode()
    arme = weapon_icons().get(aid)
    if arme is None:
        return None
    buf = io.BytesIO()
    arme.save(buf, "PNG")
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()


def videos():
    """L'adresse de la vidéo de chaque personnage (tools/videos.txt : « <id> <adresse du post X> » par ligne)."""
    out = {}
    f = ROOT / "tools" / "videos.txt"
    for line in f.read_text(encoding="utf-8").splitlines() if f.exists() else []:
        m = re.match(r"(\w+)\s+(https://(?:x|twitter)\.com/\w+/status/(\d+))\s*$", line)
        if m:
            out[m.group(1)] = (m.group(2), m.group(3))
    return out


def updates():
    """Les dernières mises à jour : les titres des derniers envois sur le dépôt."""
    try:
        log = subprocess.run(["git", "-C", str(ROOT), "log", "-8", "--pretty=%ad\t%s", "--date=format:%Y-%m-%d"],
                             capture_output=True, text=True, check=True).stdout
        return [tuple(l.split("\t", 1)) for l in log.splitlines() if "\t" in l]
    except (OSError, subprocess.CalledProcessError):
        return []


# ---------------------------------------------------------------- les pages

def tile(c, colors, thumbs, big=False):
    color = colors.get(c["id"], "#6b7280")
    img = thumbs.get(c["id"])
    face = f'<img src="{img}" alt="" loading="lazy">' if img else f'<span class="initial">{esc((c.get("court") or c["name"].removeprefix("Le "))[0])}</span>'
    short = c.get("court") or c["name"].removeprefix("Le ").split()[0]
    maj = f' {esc(c["maj"])}' if c.get("maj") else ""
    wip = f'<span class="wip">WIP{maj}</span>' if c.get("soon") or c.get("wip") else ""
    return (f'<a class="tile{" big" if big else ""}{" apres" if c.get("soon") or c.get("apres") else ""}" href="#p-{c["id"]}" style="--c:{color}" data-find="{esc(c["name"].lower())}">'
            f'{face}{wip}<span class="tname">{esc(short)}</span></a>')


# Une capacité dont le texte commence par « Stance <nom>. » (Mikasa) n'existe que dans cette stance.
STANCE = re.compile(r"^(Stance [^.]{1,20})\.\s*")


def stance(a, desc):
    m = STANCE.match(desc.get(a["id"], a["description"]))
    return m.group(1) if m else None


def riche(t):
    """Le texte d'une carte : « **x** » met x en gras."""
    return re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", esc(t))


def corps(texte):
    """Les lignes d'une carte au nouveau format : « - » en tête fait une puce, le reste un paragraphe."""
    out, puces = [], []
    for l in texte.split("\n") + [""]:
        if l.startswith("- "):
            puces.append(f"<li>{riche(l[2:])}</li>")
            continue
        if puces:
            out.append("<ul>" + "".join(puces) + "</ul>")
            puces = []
        if l:
            out.append(f"<p>{riche(l)}</p>")
    return "".join(out)


def fiche2(desc, cle):
    """Une carte au nouveau format (tools/descriptions.txt) : « <clé>.resume » (une phrase), « <clé>.etiquettes »
    (séparées par « ; ») et « <clé>.site » (ses lignes). La clé est l'identifiant de la capacité, « <personnage>:<id> »
    quand le texte ne vaut que pour ce personnage, ou « <personnage>.arme » pour la carte de son arme."""
    if cle + ".resume" not in desc:
        return None
    return desc[cle + ".resume"], [t.strip() for t in desc.get(cle + ".etiquettes", "").split(" ; ") if t.strip()], desc.get(cle + ".site", "")


def sommaire(rubriques):
    return ('<nav class="kit" aria-label="Sommaire">' + "".join(
        f'<p class="kit-g">{titre}</p><div class="kit-l">' + "".join(
            f'<button type="button" data-vers="{cid}"><i class="t-{slug(kind)}"></i><span>{esc(nom)}</span><small>{esc(kind)}</small></button>'
            for cid, nom, kind in items) + "</div>" for titre, items in rubriques) + "</nav>")


def ability(a, desc, private, perso=""):
    # (le temps de chargement a son étiquette : la phrase qui le redit en fin de description est retirée)
    text = re.sub(r"\s*Temps de chargement\s*:[^.]*\.?\s*$", "", desc.get(a["id"], a["description"]))
    # (une capacité de stance est rangée sous le titre de sa stance, voir character_page : le texte ne la redit pas)
    text = STANCE.sub("", text)
    # Une capacité peut avoir un texte plus détaillé pour le site seul (« <id>.site » dans tools/descriptions.txt,
    # un paragraphe par ligne) : les overlays et les récapitulatifs gardent le texte court.
    paragraphs = desc.get(a["id"] + ".site", text).split("\n")
    name = desc.get(a["id"] + ".nom", a["name"])
    ic = icon(a["id"])
    kind = a["type"]
    tags = [f'<span class="tag t-{slug(kind)}">{esc(kind)}</span>']
    if a.get("cooldown"):
        tags.append(f'<span class="tag">Temps de chargement : {a["cooldown"]} s</span>')
    if a.get("weapon"):
        tags.append('<span class="tag">Sur l\'arme</span>')
    pic = f'<img class="aicon" src="{ic}" alt="">' if ic else f'<span class="aicon t-{slug(kind)}">{esc(kind[0])}</span>'
    v2 = fiche2(desc, f'{perso}:{a["id"]}') or fiche2(desc, a["id"])
    if v2:
        tags += [f'<span class="tag">{esc(t)}</span>' for t in v2[1]]
        card = (f'<article class="move" data-v2 data-c="{a["id"]}" data-find="{esc(name.lower())}">{pic}<div class="mbody"><h4>{esc(name)}</h4>'
                f'<div class="tags">{"".join(tags)}</div><p class="resume">{esc(v2[0])}</p>{corps(v2[2])}</div></article>')
    else:
        card = (f'<article class="move" data-find="{esc(name.lower())}">{pic}<div class="mbody"><h4>{esc(name)}</h4>'
                f'<div class="tags">{"".join(tags)}</div>{"".join(f"<p>{esc(t)}</p>" for t in paragraphs)}</div></article>')
    # Les formes d'une arme qui évolue (« <id>.forme.<n> » : nom | étiquettes séparées par « ; » | texte) : une carte chacune.
    n = 1
    while f'{a["id"]}.forme.{n}' in desc:
        fname, ftags, ftext = (x.strip() for x in desc[f'{a["id"]}.forme.{n}'].split("|", 2))
        ftags = "".join(f"""<span class="tag">{esc(t.strip())}</span>""" for t in ftags.split(";") if t.strip())
        f2 = fiche2(desc, f'{perso}:{a["id"]}.forme.{n}') or fiche2(desc, f'{a["id"]}.forme.{n}')
        if f2:
            card += (f'<article class="move" data-v2 data-c="{a["id"]}.forme.{n}" data-find="{esc(fname.lower())}">{pic}<div class="mbody"><h4>{esc(fname)}</h4>'
                     f'<div class="tags">{ftags}{"".join(f"""<span class="tag">{esc(t)}</span>""" for t in f2[1])}</div><p class="resume">{esc(f2[0])}</p>{corps(f2[2])}</div></article>')
        else:
            card += (f'<article class="move" data-find="{esc(fname.lower())}">{pic}<div class="mbody"><h4>{esc(fname)}</h4>'
                     f'<div class="tags">{ftags}</div><p>{esc(ftext)}</p></div></article>')
        n += 1
    return card


def character_page(c, lic, colors, thumbs, talls, desc, frames, private):
    color = colors.get(c["id"], "#6b7280")
    voie = c.get("voie", "")
    vkey = next((k for k in VOIE_COLOR if k in slug(voie)), "")
    tall = talls.get(c["id"])
    picture = f'<img src="{tall}" alt="Illustration de {esc(c["name"])}">' if tall else f'<span class="initial">{esc((c.get("court") or c["name"])[0])}</span>'
    rows = [("Licence", f'<a href="#l-{lic["id"]}">{esc(lic_title(lic))}</a>'), ("Format", TEAM.get(lic["team"], lic["team"])),
            ("Voie", f'<a class="voie" href="#v-{vkey}" style="--v:{VOIE_COLOR.get(vkey, "#888")}">{esc(voie)}</a>' if vkey else esc(voie)), ("Jeu d'origine", esc(c.get("origine", "")))]
    box = "".join(f"<tr><th>{k}</th><td>{v}</td></tr>" for k, v in rows if v)
    # Quatre catégories : l'arme (ce qui se lance avec elle, ou à défaut son nom), les capacités, l'ultime, puis le
    # Burst des solitaires (leur second ultime, « solo_burst » dans l'export).
    groups, rubriques = [], []
    nom_de = lambda a: desc.get(a["id"] + ".nom", a["name"])
    armed = [a for a in c["abilities"] if a.get("weapon")]
    arme2 = fiche2(desc, c["id"] + ".arme")
    if armed:
        groups.append("<h3>Arme</h3>" + "".join(ability(a, desc, private, c["id"]) for a in armed))
        rubriques.append(("Arme", [(a["id"], nom_de(a), a["type"]) for a in armed]))
    elif c.get("weapon") and arme2:
        groups.append(f'<h3>Arme</h3><article class="move" data-v2 data-c="arme"><span class="aicon t-arme">⚔</span><div class="mbody"><h4>{esc(c["weapon"])}</h4>'
                      f'<div class="tags">{"".join(f"""<span class="tag">{esc(t)}</span>""" for t in arme2[1])}</div><p class="resume">{esc(arme2[0])}</p>{corps(arme2[2])}</div></article>')
        rubriques.append(("Arme", [("arme", c["weapon"], "Arme")]))
    elif c.get("weapon"):
        groups.append(f'<h3>Arme</h3><article class="move"><span class="aicon t-arme">⚔</span><div class="mbody"><h4>{esc(c["weapon"])}</h4>'
                      + "".join(f"<p>{esc(t)}</p>" for t in desc.get(c["id"] + ".arme.site", c.get("weaponNote") or "L'arme du personnage, sans capacité propre.").split("\n"))
                      + '</div></article>')
    loose = [a for a in c["abilities"] if not a.get("weapon")]
    ults = [a for a in loose if a["type"] == "Ultime"]
    bursts = [a for a in loose if a["id"] == "solo_burst"]
    others = sorted((a for a in loose if a not in ults and a not in bursts), key=lambda a: TYPE_ORDER.index(a["type"]) if a["type"] in TYPE_ORDER else 9)
    # Les capacités propres à une stance ont leur catégorie, après les capacités communes.
    par_stance = {}
    for a in others:
        if stance(a, desc):
            par_stance.setdefault(stance(a, desc), []).append(a)
    communes = [a for a in others if not stance(a, desc)]
    for title, group in (("Capacités", communes), *par_stance.items(), ("Ultime", ults), ("Burst", bursts)):
        if group:
            groups.append(f"<h3>{title}</h3>" + "".join(ability(a, desc, private, c["id"]) for a in group))
            rubriques.append((title, [(a["id"], nom_de(a), a["type"]) for a in group]))
    # Une fiche qui a des cartes au nouveau format ouvre l'onglet Capacités sur leur sommaire, et y ramène par un bouton.
    kit, kit_haut = (sommaire(rubriques), '<button type="button" class="kit-haut">Sommaire</button>') if "data-v2" in "".join(groups) else ("", "")
    note = "".join(f'<p class="note">{esc(t)}</p>' for t in c.get("intro", []))
    note += f'<p class="note">{esc(c["weaponNote"])}</p>' if c.get("weaponNote") and armed else ""
    if c.get("wip") and c["abilities"]:
        note = '<p class="note">Personnage en préparation : son rôle est écrit, il n\'est pas encore en jeu.</p>' + note
    elif c.get("wip"):
        groups.append('<p class="none">Personnage en préparation : ses capacités ne sont pas encore écrites.</p>')
    mates = "".join(tile(o, colors, thumbs) for o in lic["characters"] if o["id"] != c["id"])
    # Quatre onglets : Vue d'ensemble (tous les coups), Stratégie (tools/strategies.txt, un paragraphe par « \n »),
    # Histoire (tools/histoires.txt : histoire, personnalité, lien avec le jeu),
    # Video (site/videos/<id>.mp4 quand le fichier existe).
    strat = strategies().get(c["id"])
    strategy = "".join(f"<p>{esc(t)}</p>" for t in strat.split("\n")) if strat else '<p class="none">Stratégie à venir.</p>'
    clip = ROOT / "site" / "videos" / (c["id"] + ".mp4")
    post = videos().get(c["id"])
    if clip.exists():
        video = f'<video controls preload="none" playsinline src="videos/{c["id"]}.mp4"></video>'
    elif post:
        # Le post X, dans son lecteur (chargé à l'ouverture de l'onglet : data-src), avec le lien dessous.
        video = (f'<iframe class="xpost" data-src="https://platform.twitter.com/embed/Tweet.html?id={post[1]}&amp;theme=dark&amp;dnt=true" '
                 f'title="Vidéo de {esc(c["name"])}" allowfullscreen></iframe>'
                 f'<p class="none"><a href="{post[0]}" target="_blank" rel="noopener">Voir la vidéo sur X</a></p>')
    else:
        video = '<p class="none">Vidéo à venir.</p>'
    # Le site complet a un cinquième onglet pour un kit en discussion (prive/kits_prevus.json).
    prevu = kits_prevus().get(c["id"]) if private else None
    # La fiche s'ouvre sur le texte de présentation (clé « strategy », tools/strategies.txt) ; les coups (clé « overview ») sont l'onglet Capacités.
    # Un personnage qui a sa ligne dans tools/apercus.txt ouvre sur elle, et son texte de stratégie retrouve son onglet.
    ap = apercus().get(c["id"])
    onglets = ([("apercu", "Vue d'ensemble"), ("overview", "Capacités"), ("strategy", "Stratégie")] if ap
               else [("strategy", "Vue d'ensemble"), ("overview", "Capacités")]) + [("lore", "Histoire"), ("video", "Video")]
    tabs = ('<div class="tabs" role="tablist">' + "".join(
        f'<button type="button" role="tab" data-tab="{k}" aria-selected="{"true" if k == onglets[0][0] else "false"}">{label}</button>'
        for k, label in onglets
        + ([("refonte", "Refonte" + WIP_TAG)] if prevu else [])) + "</div>")
    return (f'<section class="view" id="p-{c["id"]}" data-title="{esc(c["name"])}" hidden style="--c:{color}">'
            f'<nav class="crumbs"><a href="#accueil">Accueil</a> › <a href="#l-{lic["id"]}">{esc(lic_title(lic))}</a> › {esc(c["name"])}</nav>'
            f'<div class="char"><aside class="infobox"><div class="portrait">{picture}</div><h2>{esc(c["name"])}{(SOON_TAG if c.get("soon") else APRES_TAG) + maj_tag(c.get("maj")) if c.get("soon") or c.get("apres") else WIP_TAG if c.get("wip") else ""}</h2><table>{box}</table></aside>'
            f'<div class="moves">{tabs}<div class="tabpane" data-pane="overview" hidden>{note}{kit}{"".join(groups)}{kit_haut}</div>'
            + (f'<div class="tabpane panel strat apercu" data-pane="apercu">{apercu_html(ap)}</div>' if ap else "") +
            f'<div class="tabpane panel strat" data-pane="strategy"{" hidden" if ap else ""}>{strategy}</div>'
            f'<div class="tabpane panel strat lore" data-pane="lore" hidden>{lore_html(c["id"])}</div>'
            f'<div class="tabpane" data-pane="video" hidden>{video}</div>'
            + (f'<div class="tabpane" data-pane="refonte" hidden>{refonte_html(prevu)}</div>' if prevu else "") +
            f'<h3>Même licence</h3><div class="grid">{mates}</div></div></div></section>')


def place_logo(pid):
    """Le logo d'un lieu, celui du jeu (prive/logos/<lieu>/logo.png, hors dépôt), rogné et réduit pour sa tuile à l'accueil.
    Si son plan de calques ajoute des pièces que logo.png ne porte pas (le bandeau « ～ minerais ～ » de Shiganshina),
    la tuile montre le logo entier, tel que le jeu le finit (tools/build_logo_lieu.py)."""
    src = LOGOS / pid.replace("-", "_") / "logo.png"
    if not src.exists():
        return None
    from PIL import Image
    plan = src.parent / "couches" / "couches.json"
    if plan.exists() and json.loads(plan.read_text(encoding="utf-8")).get("ajouts"):
        from build_logo_lieu import _couches
        logo = _couches(src).entier
    else:
        logo = Image.open(src).convert("RGBA")
    logo = logo.crop(logo.getchannel("A").getbbox())
    logo.thumbnail((480, 300), Image.LANCZOS)
    return data_uri(logo, "WEBP", quality=88)


def place_tile(pid, name, color, label, logo):
    """Une tuile de lieu à l'accueil : le logo, ou le nom sur la couleur du lieu, et ce qu'on y gagne en dessous."""
    art = f'<img src="{logo}" alt="">' if logo else ""          # le nom reste dans la tuile, caché sous un logo
    # sous l'image, pour ne pas couvrir le logo
    wip = (' <span class="wip apres">WIP</span>' if name in APRES or name in COMING_SOON else ' <span class="wip">WIP</span>' if name in WIP else "")
    if name in MAJ and (name in APRES or name in COMING_SOON):
        wip += f' <span class="maj">{esc(MAJ[name])}</span>'
    return (f'<a class="place-link{" a-logo" if logo else ""}" href="#lieu-{pid}" style="--c:{color}" data-find="{esc(name.lower())}">'
            f'<span class="art">{art}<span class="tname">{esc(name)}</span></span><small>{esc(label)}{wip}</small></a>')


def sorte(pid):
    """La sorte d'un lieu : « ancrage », « echo » ou « evenement »."""
    return "evenement" if pid in LIEUX_EVENEMENT else "echo" if pid in ECHOS else "ancrage"


def places_html():
    """Les lieux de l'accueil, deux par rangée : les Ancrages, les Échos, puis les lieux d'événement."""
    def tiles(kind):
        return "".join(place_tile(pid, name, color, label, place_logo(pid)) for pid, name, color, label, _, _ in LIEUX if sorte(pid) == kind)
    return (f'<p class="sorte"><b>Ancrages</b> : toujours sur la map, quête et privilège par équipe.</p>{tiles("ancrage")}'
            f'<p class="sorte"><b>Échos</b> : quelques-uns tirés au sort à chaque map, quête et privilège par joueur.</p>{tiles("echo")}'
            f'<p class="sorte"><b>Lieux d’événement</b> : toujours sur la map, pour un événement de la partie, sans quête ni privilège.</p>{tiles("evenement")}')


def place_page(pid, name, color, label, quest, gain):
    return (f'<section class="view" id="lieu-{pid}" data-title="{esc(name)}" hidden style="--c:{color}">'
            f'<nav class="crumbs"><a href="#accueil">Accueil</a> › Lieux › {esc(SORTE_NOMS[sorte(pid)][1])} › {esc(name)}</nav>'
            f'<h2>{esc(name)} <span class="tag">{esc(label)}</span>{badge(name)}</h2>'
            f'<div class="panel place"><h3>{esc(SORTE_NOMS[sorte(pid)][0])}</h3><p>{esc(SORTES[sorte(pid)])}</p><h3>La quête</h3><p>{esc(quest)}</p><h3>Ce que le lieu rapporte</h3><p>{esc(gain)}</p></div>'
            + (f'<p class="note">{esc(NOTE_OBJETS_ANNA)}</p>' if pid in OBJETS_ANNA else '')
            + (f'<p class="note">{"" if pid in ECHOS else "Deux équipes au plus gardent l&#39;avantage d&#39;un lieu. "}Toutes les 20 minutes, un lieu est renforcé et un autre affaibli : '
               f'voir <a href="#m-renforcement-des-lieux">Renforcement des lieux</a>.</p>' if pid in RENFORCES else '') + '</section>')


def police_jeu():
    """Les polices du jeu (tools/police/, des dessins faits ici), incluses dans la page. Les titres prennent la police
    de texte du jeu telle quelle (« Crossfight Texte »). Le texte courant prend sa version pour le web (« Crossfight
    Web ») : le dessin réduit en graisse moyenne, aux traits plus fins, agrandi de moitié (size-adjust) pour qu'un
    pixel de la police tombe sur un pixel d'écran à la taille du texte ; le gras prend le même dessin en graisse normale."""
    def face(family, fichier, extra=""):
        ttf = (ROOT / "tools" / "police" / fichier).read_bytes()
        return ('@font-face{font-family:"' + family + '";font-display:swap;' + extra
                + 'src:url(data:font/ttf;base64,' + base64.b64encode(ttf).decode() + ') format("truetype")}\n')
    return (face("Crossfight Texte", "crossfight_texte.ttf")
            + face("Crossfight Web", "crossfight_texte_75_moyen.ttf", "font-weight:400;size-adjust:150%;")
            + face("Crossfight Web", "crossfight_texte_75.ttf", "font-weight:700;size-adjust:150%;"))


def logo_entete():
    """Le logo Crossfight UHC (tools/logo/crossfight_uhc.svg), en image incluse dans la page, pour l'en-tête."""
    svg = (ROOT / "tools" / "logo" / "crossfight_uhc.svg").read_bytes()
    return "data:image/svg+xml;base64," + base64.b64encode(svg).decode()


def voies_html(guide, colors, thumbs):
    """Les quatre voies, chacune avec son archétype et les personnages qui la suivent."""
    out = ""
    for key, name, role, text in VOIES:
        chars = [c for lic in guide for c in lic["characters"] if key in slug(c.get("voie") or "")]
        out += (f'<div class="panel voie-box" style="--v:{VOIE_COLOR[key]}"><h3><a class="voie" href="#v-{key}">{esc(name)}</a> <span class="tag">{esc(role)}</span></h3>'
                f'<p>{esc(text)}</p><div class="grid">{"".join(tile(c, colors, thumbs) for c in chars)}</div></div>')
    return out


def voie_pages(guide, colors, thumbs):
    """Une page par voie : son archétype, ce qu'on attend d'un personnage de cette voie, et ceux qui la suivent."""
    out = []
    for key, name, role, text in VOIES:
        chars = [c for lic in guide for c in lic["characters"] if key in slug(c.get("voie") or "")]
        others = " · ".join(f'<a class="voie" href="#v-{k}" style="--v:{VOIE_COLOR[k]}">{esc(n)}</a>' for k, n, _, _ in VOIES if k != key)
        out.append(f'<section class="view" id="v-{key}" data-title="{esc(name)}" hidden style="--v:{VOIE_COLOR[key]}">'
                   f'<nav class="crumbs"><a href="#accueil">Accueil</a> › <a href="#m-les-voies-des-personnages">Voies</a> › {esc(name)}</nav>'
                   f'<h2><span class="voie">{esc(name)}</span> <span class="tag">{esc(role)}</span></h2>'
                   f'<div class="panel voie-box"><p>{esc(text)}</p><p>{esc(VOIE_DETAIL[key])}</p>'
                   f'<p class="note">La voie ne change rien en jeu par elle-même : c\'est un indicateur de l\'archétype du personnage.</p></div>'
                   f'<h3>Personnages de cette voie ({len(chars)})</h3><div class="grid">{"".join(tile(c, colors, thumbs, big=True) for c in chars)}</div>'
                   f'<h3>Les autres voies</h3><p>{others}</p></section>')
    return out


def licence_page(lic, colors, thumbs, desc):
    names = {c["id"]: c["name"] for c in lic["characters"]}
    duos = ""
    if lic.get("duos"):
        title = "Ultimes en duo" if lic["id"] == "rwby" else "Synergies"
        items = "".join(
            f'<article class="move"><span class="aicon t-ultime">2</span><div class="mbody"><h4>{esc(desc.get(d["id"] + ".nom", d["name"]))}</h4>'
            f'<div class="tags"><span class="tag">{esc(names.get(d["a"], d["a"]))} + {esc(names.get(d["b"], d["b"]))}</span></div>'
            f'<p>{esc(desc.get(d["id"], d["description"]))}</p></div></article>' for d in lic["duos"])
        duos = f"<h3>{title}</h3>{items}"
    tiles = "".join(tile(c, colors, thumbs, big=True) for c in lic["characters"])
    return (f'<section class="view" id="l-{lic["id"]}" data-title="{esc(lic_title(lic))}" hidden>'
            f'<nav class="crumbs"><a href="#accueil">Accueil</a> › {esc(lic_title(lic))}</nav>'
            f'<h2>{esc(lic_title(lic))} <span class="tag">{TEAM.get(lic["team"], lic["team"])}</span>{(SOON_TAG if lic.get("soon") else APRES_TAG) + maj_tag(lic.get("maj")) if lic.get("soon") or lic.get("apres") else WIP_TAG if lic.get("wip") else ""}</h2>'
            f'<div class="panel"><h3>Particularité</h3><p>{esc(lic.get("particularite", ""))}</p></div>'
            f'<h3>Personnages</h3><div class="grid">{tiles}</div>{duos}</section>')


CSS = """
/* Trois colonnes à l'accueil (mécaniques, personnages, lieux), des fiches à deux colonnes ensuite. Un seul habillage, sombre. */
:root{--bg:#0e1118;--panel:#161b26;--panel2:#1d2433;--line:#2a3345;--fg:#e8ecf3;--dim:#9aa6ba;--accent:#f0b03c;--link:#6fb1ff;--soon:#6d5bd0;
 --actif:#4f8fe6;--passif:#4fb86a;--ultime:#e0a02c;--display:"Crossfight Texte","Barlow Condensed","Arial Narrow",sans-serif;--body:"Crossfight Web","Barlow",system-ui,sans-serif;color-scheme:dark}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--fg);font:16px/1.55 var(--body)}
a{color:var(--link);text-decoration:none}a:hover{text-decoration:underline}
:focus-visible{outline:2px solid var(--accent);outline-offset:2px}
.top{position:sticky;top:env(safe-area-inset-top,0px);z-index:5;background:var(--panel);border-bottom:1px solid var(--line)}
body::before{content:"";position:fixed;inset:0 0 auto;height:env(safe-area-inset-top,0px);z-index:10;background:var(--panel)}
.top .in,.wrap{max-width:1500px;margin:0 auto;padding-left:max(16px,env(safe-area-inset-left,0px));padding-right:max(16px,env(safe-area-inset-right,0px))}
.top .in{display:flex;flex-wrap:wrap;align-items:center;gap:10px 20px;padding-block:10px}
.brand{font:700 1.5rem/1 var(--display);letter-spacing:.04em;text-transform:uppercase;color:var(--fg)}
.brand img{display:block;height:52px;width:auto}
.top nav{display:flex;flex-wrap:wrap;gap:4px 16px;font-weight:600}
#find{margin-left:auto;min-width:0;width:230px;max-width:100%;padding:7px 10px;border:1px solid var(--line);border-radius:6px;background:var(--bg);color:var(--fg);font:inherit}
.wrap{padding-block:22px 60px}
h1,h2,h3,h4{font-family:var(--display);letter-spacing:.02em;text-wrap:balance;margin:0}
h2{font-size:2.1rem;line-height:1.1;margin-bottom:14px}
h3{font-size:1.35rem;color:var(--dim);font-weight:600;margin:22px 0 10px;text-transform:uppercase;letter-spacing:.06em}
.hero{border-radius:10px;padding:26px 24px;margin-bottom:18px;background:linear-gradient(110deg,var(--panel2),var(--panel) 60%);border:1px solid var(--line)}
.hero h1{font-size:clamp(2.2rem,5vw,3.4rem);line-height:1;text-transform:uppercase}
.hero h1 b{color:var(--accent)}
.hero p{margin:8px 0 0;color:var(--dim);max-width:65ch}
.home{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1.5fr) minmax(0,1fr);gap:18px;align-items:start}
.panel{background:var(--panel);border:1px solid var(--line);border-radius:10px;padding:16px 18px;min-width:0}
.panel>h3:first-child{margin-top:0}
.btns{display:grid;gap:8px;container-type:inline-size}
.btn{display:block;text-align:center;padding:9px 12px;border:1px solid var(--line);border-radius:6px;background:var(--panel2);color:var(--fg);font-weight:600}
.btn:hover{border-color:var(--accent);text-decoration:none}
.btn.timed{position:relative;padding-inline:68px}
.duo{position:relative;display:grid;grid-template-columns:minmax(0,2fr) minmax(0,3fr);border:1px solid var(--line);border-radius:6px;background:var(--panel2)}
.duo.egal{grid-template-columns:minmax(0,1fr) minmax(0,1fr)}
.duo.timed{padding-left:66px}
.duo a{display:flex;flex-wrap:wrap;align-items:center;justify-content:center;gap:4px 6px;min-width:0;padding:9px 10px;color:var(--fg);font-weight:600;text-align:center;border-left:1px solid var(--line)}
.duo a:last-child{border-radius:0 5px 5px 0}
.duo a:hover{box-shadow:inset 0 0 0 1px var(--accent);text-decoration:none}
.duo .tag{margin-left:0;white-space:nowrap}
.btn .min,.duo .min{position:absolute;left:8px;top:50%;transform:translateY(-50%);min-width:50px;padding:3px 7px;border-radius:5px;background:var(--bg);border:1px solid var(--line);color:var(--accent);font:700 .9rem/1 var(--display);letter-spacing:.04em;text-transform:uppercase;text-align:center}
@container (max-width:310px){.duo.timed{padding:38px 0 0}.duo.timed .min{top:8px;left:50%;transform:translateX(-50%)}.duo.timed a{border-top:1px solid var(--line)}.duo.timed a:first-of-type{border-left:0;border-radius:0 0 0 5px}.duo.timed a:last-child{border-radius:0 0 5px 0}}
.lic{display:flex;align-items:baseline;justify-content:center;gap:10px;margin:16px 0 8px;font:600 1.15rem var(--display);letter-spacing:.05em;text-transform:uppercase}
.lic:first-of-type{margin-top:0}
.lic small{font:500 .8rem var(--body);color:var(--dim);text-transform:none;letter-spacing:0}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(84px,1fr));gap:8px}
.grid.mid{display:flex;flex-wrap:wrap;justify-content:center}
.grid.mid>*{width:84px}
.fmt{margin:22px 0 4px;padding-bottom:4px;border-bottom:1px solid var(--line,#2a3040);text-align:center;font:700 1.3rem var(--display);letter-spacing:.06em;text-transform:uppercase;color:var(--dim)}
.fmt:first-of-type{margin-top:0}
.fmt+.grid{margin-top:12px}
.tile{position:relative;display:block;aspect-ratio:176/254;overflow:hidden;background:color-mix(in srgb,var(--c) 55%,#10131a);border:2px solid color-mix(in srgb,var(--c) 70%,#000)}
.tile img{width:100%;height:100%;object-fit:cover;display:block}
.tile .initial{position:absolute;inset:0;display:grid;place-items:center;font:700 2.6rem var(--display);color:#fff;opacity:.9}
.tile .wip{position:absolute;top:5px;right:5px;padding:1px 7px;border-radius:999px;font:700 .66rem/1.35 var(--display);letter-spacing:.04em;color:#10131a;background:var(--accent)}
.tile .soon{position:absolute;inset:0 0 auto;padding:2px;text-align:center;font:700 .6rem/1.3 var(--display);letter-spacing:.06em;text-transform:uppercase;color:#fff;background:color-mix(in srgb,var(--soon) 92%,transparent)}
.tile .tname{position:absolute;inset:auto 0 0;padding:14px 4px 3px;font:600 .82rem/1.1 var(--display);letter-spacing:.04em;text-align:center;text-transform:uppercase;color:#fff;background:linear-gradient(transparent,rgba(0,0,0,.82))}
.tile:hover{border-color:var(--accent);transform:translateY(-1px)}
.info{margin-top:18px;display:grid;grid-template-columns:repeat(auto-fit,minmax(240px,1fr));gap:6px 28px;align-items:start}
.info>div{min-width:0}.info h3{margin-top:0}
.places{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}
.places .sorte{grid-column:1/-1;margin:6px 0 0;font-size:.85em;color:var(--dim)}
.place-link{display:flex;flex-direction:column;min-width:0;border:1px solid var(--line);border-radius:8px;overflow:hidden;background:var(--panel2);color:var(--fg)}
.place-link:hover{border-color:var(--accent);text-decoration:none;transform:translateY(-1px)}
.place-link .art{position:relative;display:grid;place-items:center;aspect-ratio:16/10;padding:8px;background:linear-gradient(160deg,color-mix(in srgb,var(--c) 55%,#10131a),color-mix(in srgb,var(--c) 25%,#10131a))}
.place-link.a-logo .art{background:radial-gradient(circle at 50% 45%,color-mix(in srgb,var(--c) 30%,#1d2433),#12161f 80%)}
.place-link .art img{position:absolute;inset:5px;width:calc(100% - 10px);height:calc(100% - 10px);object-fit:contain;display:block}
.place-link .tname{font:700 1.15rem/1.05 var(--display);letter-spacing:.04em;text-align:center;text-transform:uppercase;text-wrap:balance;color:#fff;text-shadow:0 1px 2px rgba(0,0,0,.6)}
.place-link.a-logo .tname{position:absolute;width:1px;height:1px;overflow:hidden;clip-path:inset(50%);white-space:nowrap}
.place-link .wip{display:inline-block;margin-left:4px;padding:0 6px;border-radius:999px;font:700 .66rem/1.5 var(--display);letter-spacing:.04em;vertical-align:1px;color:#10131a;background:var(--accent)}
.place-link .soon{display:inline-block;margin-left:4px;padding:0 6px;border-radius:999px;font:700 .66rem/1.5 var(--display);letter-spacing:.04em;vertical-align:1px;color:#fff;background:var(--soon)}
.place-link .maj{display:inline-block;margin-left:4px;padding:0 6px;border-radius:999px;font:700 .66rem/1.5 var(--display);letter-spacing:.04em;vertical-align:1px;color:var(--dim);border:1px solid var(--line)}
.place-link small{padding:4px 8px 5px;border-top:1px solid var(--line);color:var(--dim);font-size:.82rem;line-height:1.3;text-align:center}
.place{max-width:820px;border-top:4px solid var(--c)}
.info dl{display:grid;grid-template-columns:auto 1fr;gap:6px 14px;margin:0}
.info dt{color:var(--dim)}.info dd{margin:0;text-align:right;font-weight:600}
.log{list-style:none;margin:0;padding:0;display:grid;gap:10px}
.log time{display:block;font:600 .95rem var(--display);color:var(--accent);letter-spacing:.04em;font-variant-numeric:tabular-nums}
.logo{display:block;max-width:240px;margin:0 auto 14px}.logo svg{width:100%;height:auto;display:block}
.view{scroll-margin-top:110px}
.crumbs{color:var(--dim);margin-bottom:12px;font-size:.92rem}
.char{display:grid;grid-template-columns:minmax(0,300px) minmax(0,1fr);gap:22px;align-items:start}
.infobox{background:var(--panel);border:1px solid var(--line);border-top:4px solid var(--c);border-radius:10px;overflow:hidden}
.infobox h2{padding:12px 16px 0;margin:0}
.portrait{aspect-ratio:412/764;background:color-mix(in srgb,var(--c) 45%,#10131a);display:grid;place-items:center}
.portrait img{width:100%;height:100%;object-fit:contain;display:block;image-rendering:auto}
.portrait .initial{font:700 7rem var(--display);color:#fff;opacity:.85}
.infobox table{width:100%;border-collapse:collapse;margin:8px 0 6px}
.infobox th,.infobox td{padding:7px 16px;text-align:left;border-top:1px solid var(--line);vertical-align:top}
.infobox th{color:var(--dim);font-weight:500;width:38%}
.voie{font-weight:600;color:var(--v)}
a.voie:hover{text-decoration:underline}
h2 .voie{font:inherit}
.voie-box{margin:14px 0;border-left:5px solid var(--v);max-width:none}.voie-box h3{margin-top:0}.voie-box .voie{font:700 1.35rem var(--display)}
.moves{min-width:0}.tabpane>h3:first-child{margin-top:0}
.tabs{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:10px;margin-bottom:16px}
@media(max-width:620px){.tabs{grid-template-columns:repeat(2,minmax(0,1fr))}}
.tabs button{padding:13px 10px;border:1px solid var(--line);border-radius:12px;background:var(--panel);color:var(--dim);font:700 1.05rem var(--body);cursor:pointer}
.tabs button:hover{color:var(--fg)}
.tabs button[aria-selected=true]{background:var(--panel2);color:var(--fg);border-color:var(--c)}
.strat p{margin:0 0 10px;max-width:75ch}.strat p:last-child{margin-bottom:0}
.resume{margin:8px 0 0;font-weight:700}.move[data-v2],.kit{scroll-margin-top:150px}.move[data-v2] .mtxt ul{margin:8px 0 0;padding-left:18px}.move[data-v2] .mtxt li{margin:5px 0}.move[data-v2] .mtxt ul+p{margin-top:10px}.vues{display:none}.kit{margin-bottom:18px;padding:12px 14px;border:1px solid var(--line);border-radius:10px;background:var(--panel)}.kit-g{margin:10px 0 6px;color:var(--dim);font:600 .9rem var(--display);letter-spacing:.06em;text-transform:uppercase}.kit-g:first-child{margin-top:0}.kit-l{display:grid;grid-template-columns:repeat(auto-fill,minmax(230px,1fr));gap:6px}.kit-l button{display:flex;align-items:center;gap:10px;min-height:44px;padding:4px 12px;border:1px solid var(--line);border-radius:8px;background:var(--panel2);color:var(--fg);font:inherit;text-align:left;cursor:pointer}.kit-l button:hover{border-color:var(--c)}.kit-l small{margin-left:auto;color:var(--dim)}.kit-l i{flex:none;width:10px;height:10px;border-radius:50%;background:#6b7280}.kit-l i.t-actif{background:var(--actif)}.kit-l i.t-passif{background:var(--passif)}.kit-l i.t-ultime{background:var(--ultime)}.kit-haut{position:sticky;bottom:14px;display:block;margin:0 0 0 auto;padding:9px 14px;border:1px solid var(--line);border-radius:999px;background:var(--panel2);color:var(--fg);font:600 .9rem var(--body);cursor:pointer;box-shadow:0 6px 18px rgba(0,0,0,.5)}
.etiq{display:flex;flex-wrap:wrap;gap:8px;margin:0 0 14px}.etiq span{display:grid;padding:6px 12px;border:1px solid var(--line);border-radius:8px;background:var(--bg);text-align:left}.etiq small{color:var(--dim);font-size:.75em;letter-spacing:.06em;text-transform:uppercase}.pc.qui li{list-style:none}.pc.qui ul{padding-left:0}.accroche{font-size:1.12em;font-weight:700}.pc{display:grid;grid-template-columns:1fr 1fr;gap:14px;margin-top:16px}.pc>div{border:1px solid var(--line);border-top:3px solid var(--passif);border-radius:8px;padding:12px 14px;background:var(--bg)}.pc .contre{border-top-color:#e0564f}.pc h4{margin:0 0 6px;font-size:1.05em;letter-spacing:.06em;text-transform:uppercase;color:var(--passif)}.pc .contre h4{color:#e0564f}.pc ul{margin:0;padding-left:18px;text-align:left}.pc li{margin:6px 0}
.lore h4{margin:18px 0 6px;font-size:1.05em;letter-spacing:.06em;text-transform:uppercase;color:var(--c);filter:brightness(1.6)}.lore h4:first-child{margin-top:0}
.tabpane iframe.xpost{width:100%;max-width:560px;height:640px;border:0;border-radius:10px;display:block;margin:0 auto}
.tabpane video{width:100%;border-radius:10px;border:1px solid var(--line);background:#000;display:block}
.move{display:grid;grid-template-columns:56px minmax(0,1fr);gap:14px;padding:14px 16px;margin-bottom:10px;background:var(--panel);border:1px solid var(--line);border-radius:8px}
.aicon{width:56px;height:56px;border-radius:6px;image-rendering:pixelated;background:var(--panel2);display:grid;place-items:center;font:700 1.6rem var(--display);color:#fff}
span.aicon.t-arme{background:#6b7280}span.aicon.t-actif{background:var(--actif)}span.aicon.t-passif{background:var(--passif)}span.aicon.t-ultime{background:var(--ultime)}
.move h4{font-size:1.4rem;line-height:1.15}
.move p{margin:8px 0 0;max-width:75ch}
.tags{display:flex;flex-wrap:wrap;gap:6px;margin-top:6px}
.tag{display:inline-block;padding:1px 9px;border-radius:999px;border:1px solid var(--line);background:var(--panel2);font:600 .8rem/1.6 var(--body);color:var(--dim);letter-spacing:.02em;vertical-align:middle}
.tag.wip{color:#10131a;background:var(--accent);border-color:var(--accent);margin-left:6px}
.tag.soon{color:#fff;background:var(--soon);border-color:var(--soon);margin-left:6px}
.tag.maj{margin-left:6px;font-weight:700}
.tag.t-actif{color:#fff;background:var(--actif);border-color:var(--actif)}.tag.t-passif{color:#fff;background:var(--passif);border-color:var(--passif)}.tag.t-ultime{color:#fff;background:var(--ultime);border-color:var(--ultime)}
.note{color:var(--dim);margin:0 0 12px}
.move .avalider{color:var(--dim);border-left:3px solid var(--accent);padding-left:10px}
.doc{max-width:980px}
.doc p,.doc li{max-width:78ch}.doc li{margin:6px 0}.doc ul{padding-left:22px}
.doc code,.move code{font:.88em ui-monospace,Menlo,Consolas,monospace;background:var(--panel2);border:1px solid var(--line);border-radius:4px;padding:0 4px;overflow-wrap:anywhere}
.doc pre{background:var(--panel);border:1px solid var(--line);border-radius:8px;padding:12px;overflow-x:auto}.doc pre code{border:0;background:none;padding:0}
.scroll{overflow-x:auto;margin:12px 0}
.doc table{border-collapse:collapse;min-width:100%}
.doc th,.doc td{border:1px solid var(--line);padding:7px 10px;text-align:left;vertical-align:top}
.doc th{background:var(--panel2);font:600 1rem var(--display);letter-spacing:.04em;text-transform:uppercase}
.none{color:var(--dim);padding:20px 0}
.home h3.centre{text-align:center}.home h3.droite,.home .places .sorte{text-align:right}
.mnav{display:none;position:relative;justify-self:start}.mnav>button{display:grid;place-items:center;width:42px;height:42px;padding:0;border:1px solid var(--line);border-radius:10px;background:var(--bg);color:var(--fg);cursor:pointer}.mnav-l{position:absolute;top:calc(100% + 8px);left:0;z-index:6;display:grid;gap:4px;min-width:200px;padding:6px;border:1px solid var(--line);border-radius:12px;background:var(--panel);box-shadow:0 10px 30px rgba(0,0,0,.5)}.mnav-l[hidden]{display:none}.mnav-l button{padding:11px 14px;border:0;border-radius:8px;background:none;color:var(--fg);font:600 1.1rem var(--display);letter-spacing:.06em;text-transform:uppercase;text-align:left;cursor:pointer}.mnav-l button[aria-current=true]{background:var(--panel2);color:var(--accent)}
@media (max-width:1050px){.home{grid-template-columns:minmax(0,1fr) minmax(0,1.4fr)}.home>.panel:nth-child(3){grid-column:1/-1}.places{grid-template-columns:repeat(4,minmax(0,1fr))}}
@media (max-width:720px){.home,.char{grid-template-columns:minmax(0,1fr)}.infobox{display:grid;grid-template-columns:104px minmax(0,1fr);grid-template-rows:auto 1fr}.infobox .portrait{grid-row:1/3}.portrait img{object-fit:cover}.portrait .initial{font-size:3rem}.infobox h2{font-size:1.5rem;padding:10px 12px 0}.infobox table{margin:6px 0 0;align-self:start}.infobox th,.infobox td{padding:6px 12px}#find{width:100%;margin-left:0}.places{grid-template-columns:repeat(2,minmax(0,1fr))}.grid.mid>*{width:calc((100% - 24px)/4);max-width:84px}.top .in{display:grid;grid-template-columns:minmax(0,1fr) auto minmax(0,1fr);gap:10px}.mnav{display:block}.brand{justify-self:center}.top .lang{justify-self:end}.top .lang button{min-width:32px;padding:4px 6px}#find{grid-column:1/-1}.home[data-col="1"]>.panel:not(:nth-child(1)),.home[data-col="2"]>.panel:not(:nth-child(2)),.home[data-col="3"]>.panel:not(:nth-child(3)){display:none}.home h3,.home h3.droite,.home .places .sorte,.moves h3,.view[id^="l-"]>h3,.strat{text-align:center}.strat p{margin-left:auto;margin-right:auto}.pc{grid-template-columns:1fr}.etiq{justify-content:center}.move[data-v2] .mtxt{text-align:left}.move[data-v2] .mtxt p{margin-left:0}.move[data-v2] .vues{display:flex;justify-content:center;gap:6px}.vues button{padding:5px 12px;border:1px solid var(--line);border-radius:999px;background:none;color:var(--dim);font:600 .8rem var(--body);cursor:pointer}.vues button[aria-pressed=true]{background:var(--panel2);color:var(--fg);border-color:var(--c)}.move[data-v2] .mgifs{grid-template-columns:1fr}.move[data-v2] .mgifs[data-vue="0"] .mgif:nth-child(2),.move[data-v2] .mgifs[data-vue="1"] .mgif:nth-child(1){display:none}}
@media (prefers-reduced-motion:reduce){.tile:hover,.place-link:hover{transform:none}}
"""

JS = """
const views=[...document.querySelectorAll('.view')],find=document.getElementById('find');
let coup='';
function show(){const id=(location.hash||'#accueil').slice(1);const v=document.getElementById(id)||document.getElementById('accueil');
 views.forEach(x=>x.hidden=x!==v);document.title=(v.dataset.title?v.dataset.title+' · ':'')+'Crossfight UHC';
 // Un coup trouvé par la recherche : la fiche s'ouvre sur l'onglet Capacités, à sa carte.
 const art=coup&&[...v.querySelectorAll('article[data-find]')].find(x=>x.dataset.find===coup);coup='';
 if(art){const t=art.closest('.tabpane')&&v.querySelector('.tabs button[data-tab="overview"]');if(t)t.click();requestAnimationFrame(()=>art.scrollIntoView({block:'center'}));}
 else requestAnimationFrame(()=>window.scrollTo(0,0));}
addEventListener('hashchange',show);show();
document.addEventListener('click',e=>{const a=e.target.closest('#resultats a[data-coup]');if(a)coup=a.dataset.coup;});
// Cartes au nouveau format : une seule zone d'image sur téléphone (bascule 1re / 3e personne), et le sommaire des capacités.
document.querySelectorAll('.move[data-v2] .mgifs').forEach(g=>{g.dataset.vue='0';const t=document.createElement('div');t.className='vues';
 t.innerHTML='<button type="button" aria-pressed="true">1re personne</button><button type="button" aria-pressed="false">3e personne</button>';g.before(t);});
document.addEventListener('click',e=>{const b=e.target.closest('.vues button');
 if(b){const t=b.parentNode;t.nextElementSibling.dataset.vue=[...t.children].indexOf(b);[...t.children].forEach(x=>x.setAttribute('aria-pressed',x===b));return;}
 const k=e.target.closest('.kit [data-vers]');if(k){const a=k.closest('.tabpane').querySelector('article[data-c="'+k.dataset.vers+'"]');if(a)a.scrollIntoView({block:'start'});return;}
 const h=e.target.closest('.kit-haut');if(h)h.closest('.tabpane').querySelector('.kit').scrollIntoView({block:'start'});});
const mn=document.querySelector('.mnav'),mb=mn.querySelector('button'),ml=mn.querySelector('.mnav-l'),home=document.querySelector('.home');
function col(c){home.dataset.col=c;ml.querySelectorAll('button').forEach(x=>x.setAttribute('aria-current',x.dataset.col===c));}
function menu(o){ml.hidden=!o;mb.setAttribute('aria-expanded',o);}
try{col(sessionStorage.getItem('cf-col')||'2')}catch(e){col('2')}
mb.addEventListener('click',()=>menu(ml.hidden));
ml.addEventListener('click',e=>{const b=e.target.closest('button');if(!b)return;col(b.dataset.col);try{sessionStorage.setItem('cf-col',b.dataset.col)}catch(x){}menu(false);
 if((location.hash||'#accueil')!=='#accueil')location.hash='#accueil';else window.scrollTo(0,0);});
document.addEventListener('click',e=>{if(!e.target.closest('.mnav'))menu(false)});
document.addEventListener('keydown',e=>{if(e.key==='Escape')menu(false)});
document.addEventListener('click',e=>{const b=e.target.closest('.tabs button');if(!b)return;const m=b.closest('.moves');
 m.querySelectorAll('.tabs button').forEach(x=>x.setAttribute('aria-selected',x===b));
 m.querySelectorAll('.tabpane').forEach(x=>{x.hidden=x.dataset.pane!==b.dataset.tab;if(x.hidden)x.querySelectorAll('video').forEach(v=>v.pause());else x.querySelectorAll('iframe[data-src]').forEach(f=>{if(!f.src)f.src=f.dataset.src;});});});
find.addEventListener('input',()=>{const q=find.value.trim().toLowerCase();const res=document.getElementById('resultats');
 if(!q){if(location.hash==='#recherche')location.hash='#accueil';return;}
 const hits=[];document.querySelectorAll('[data-find]').forEach(el=>{if(el.dataset.find.includes(q)){const v=el.closest('.view');
  const direct=el.matches('.tile,.place-link');const label=direct?el.querySelector('.tname').textContent:el.querySelector('h4').textContent+' ('+v.dataset.title+')';
  const href=direct?el.getAttribute('href'):'#'+v.id;if(!hits.some(h=>h[0]===label))hits.push([label,href,direct?'':el.dataset.find]);}});
 res.innerHTML=hits.length?hits.slice(0,60).map(h=>'<a class="btn" href="'+h[1]+'"'+(h[2]?' data-coup="'+h[2].replace(/"/g,'&quot;')+'"':'')+'>'+h[0].replace(/</g,'&lt;')+'</a>').join(''):'<p class="none">Rien ne correspond.</p>';
 if(location.hash!=='#recherche')location.hash='#recherche';});
"""


def build(private):
    guide = json.loads((ROOT / "tools" / "guide_capacites.json").read_text(encoding="utf-8"))
    for lic in guide:
        lic["characters"] += PERSOS_SOON.get(lic["id"], [])
    desc, colors, frames, sections = descriptions(), roster_colors(), framings(), readme_sections()
    sections.update({title: text.splitlines() for title, text in EXTRA.items()})
    thumbs, talls = {}, {}
    if True:      # les illustrations sont dans les deux versions ; les icônes, dans la version privée seulement
        for lic in guide:
            for c in lic["characters"]:
                t, b = portraits(c["id"], frames)
                if t:
                    thumbs[c["id"]], talls[c["id"]] = t, b
    shown = guide + LICENCES_WIP
    mark_soon(shown)
    # le jeu, c'est la 1.0 : les licences et les personnages coming soon n'y comptent pas
    in_game = [l for l in guide if not l.get("soon")]
    count = sum(1 for l in in_game for c in l["characters"] if not c.get("soon") and not c.get("apres"))
    # l'accueil
    groups = {}
    for group, label, section in PAGES:
        if section in sections:
            groups.setdefault(group, []).append((label, "m-" + slug(label)))
    left, minutes = "", event_minutes()
    for group, items in groups.items():
        left += f"<h3>{esc(group)}</h3><div class=\"btns\">" + buttons(items, minutes) + "</div>"
    middle = ""
    # les personnages ranges par format, chaque licence et ses cartes au milieu
    for team, heading in (("TRIO", "Équipes de trois"), ("DUO", "Groupes duo"), ("SOLO", "Personnages solitaires")):
        lics = [l for l in shown if l["team"] == team]
        if not lics:
            continue
        middle += f'<div class="fmt">{heading}</div>'
        for lic in lics:
            # (les solitaires n'ont pas de licence : le titre du format suffit)
            middle += (("" if team == "SOLO" else f'<div class="lic"><a href="#l-{lic["id"]}">{esc(lic_title(lic))}</a>{(SOON_TAG if lic.get("soon") else APRES_TAG) + maj_tag(lic.get("maj")) if lic.get("soon") or lic.get("apres") else WIP_TAG if lic.get("wip") else ""}</div>') +
                       f'<div class="grid mid">' + "".join(tile(c, colors, thumbs) for c in lic["characters"]) + "</div>")
    logo = ROOT / "tools" / "logo" / "crossfight_uhc.svg"
    logo_html = f'<div class="logo">{re.sub(r"<\\?xml[^>]*\\?>", "", logo.read_text(encoding="utf-8"))}</div>' if logo.exists() else ""
    log = "".join(f"<li><time>{esc(d)}</time>{esc(s)}</li>" for d, s in updates())
    right = (f'<div>{logo_html}</div><div><h3>Le jeu</h3><dl><dt>Genre</dt><dd>UHC par équipes</dd><dt>Serveur</dt><dd>Paper 26.3</dd>'
             f'<dt>Licences</dt><dd>{len(in_game)}</dd><dt>Personnages</dt><dd>{count}</dd><dt>Formats</dt><dd>Trio, duo, solitaire</dd></dl></div>'
             f'<div><h3>Liens</h3><div class="btns"><a class="btn" href="https://github.com/kiokouwhite/crossfight-uhc" rel="noopener">Dépôt GitHub</a>'
             f'<a class="btn" href="https://github.com/kiokouwhite/crossfight-uhc/raw/main/dist/CrossfightUHC.jar" rel="noopener">Télécharger le plugin</a></div></div>'
             + (f'<div><h3>Dernières mises à jour</h3><ul class="log">{log}</ul></div>' if log else ""))
    places = places_html()
    home = (f'<section class="view" id="accueil" data-title="">'
            f'<div class="home" data-col="2"><div class="panel">{left}</div><div class="panel"><h3 class="centre">Personnages</h3>{middle}</div>'
            f'<div class="panel"><h3 class="droite">Lieux</h3><div class="places">{places}</div></div></div>'
            f'</section>')
    pages = [home, '<section class="view" id="recherche" data-title="Recherche" hidden><h2>Recherche</h2><div class="btns doc" id="resultats"></div></section>']
    for group, label, section in PAGES:
        if section in sections:
            pages.append(f'<section class="view doc" id="m-{slug(label)}" data-title="{esc(label)}" hidden>'
                         f'<nav class="crumbs"><a href="#accueil">Accueil</a> › {esc(group)} › {esc(label)}</nav><h2>{esc(section)}{badge(label)}</h2>'
                         f'{markdown(sections[section])}{voies_html(shown, colors, thumbs) if section == "Les voies des personnages" else ""}</section>')
    pages += voie_pages(shown, colors, thumbs)
    for place in LIEUX:
        pages.append(place_page(*place))
    for lic in shown:
        pages.append(licence_page(lic, colors, thumbs, desc))
        for c in lic["characters"]:
            pages.append(character_page(c, lic, colors, thumbs, talls, desc, frames, private))
    first = (groups.get("Mécaniques") or next(iter(groups.values()), [("", "accueil")]))[0][1]
    page = (f'<title>Crossfight UHC</title>\n<meta name="claude:viewport-fit-sides" content="cover">\n'
            f'<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Barlow:wght@400;500;600&family=Barlow+Condensed:wght@600;700&display=swap">\n'
            f'<style>{police_jeu()}{CSS}</style>\n'
            f'<header class="top"><div class="in"><div class="mnav"><button type="button" aria-label="Menu" aria-expanded="false"><svg viewBox="0 0 20 20" width="20" height="20" aria-hidden="true"><path d="M3 5h14M3 10h14M3 15h14" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg></button><div class="mnav-l" hidden><button type="button" data-col="1">Mécaniques</button><button type="button" data-col="2">Personnages</button><button type="button" data-col="3">Lieux</button></div></div><a class="brand" href="#accueil"><img src="{logo_entete()}" alt="Crossfight UHC"></a>'
            f'<input id="find" type="search" placeholder="Chercher un personnage, une capacité" aria-label="Chercher"></div></header>\n'
            f'<main class="wrap">\n' + "\n".join(pages) + f'\n</main>\n<script>{JS}</script>\n')
    return page, count


def ecrire(out, page):
    """Écrit la page seule (page.html, pour un hébergeur de pages) et la même dans un document complet (index.html)."""
    out.mkdir(parents=True, exist_ok=True)
    (out / "page.html").write_text(page, encoding="utf-8")
    (out / "index.html").write_text('<!doctype html>\n<html lang="fr">\n<head>\n<meta charset="utf-8">\n'
                                    '<meta name="viewport" content="width=device-width,initial-scale=1">\n</head>\n<body>\n' + page + "</body>\n</html>\n", encoding="utf-8")


def main():
    private = "--prive" in sys.argv
    if private:
        charger_complet()
    page, count = build(private)
    if not private:
        # le site public : la 1.0 seule
        import site_public
        page = site_public.public(page)
    out = ROOT / ("prive" if private else "") / "site"
    ecrire(out, page)
    print(f"{out.relative_to(ROOT)}/index.html : {count} personnages, {len(page) // 1024} Ko" + "")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
