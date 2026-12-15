# Outils de test automatisés

Ces scripts permettent de vérifier les capacités sans joueur humain, avec un serveur Paper
local en mode hors ligne et un bot `mineflayer` qui se connecte, entre en mode test, prend un
personnage, invoque un mannequin et déclenche les capacités en traçant positions et messages.

## Serveur de test

1. Télécharger le jar Paper 1.21.10 (`paper.jar`) dans `tools/testserver/`.
2. Créer `eula.txt` avec `eula=true`, copier le plugin dans `plugins/`.
3. Lancer `./start.sh` : la console est accessible par le tube `console.in`
   (`echo "op Tester" > console.in`).

## Serveur en 26.3

Les bots parlent au mieux le protocole 1.21.10 / 26.1 : sur un serveur Paper 26.3, poser ViaVersion et ViaBackwards
(Hangar) dans `plugins/`. Mettre `max-players` assez haut et `allow-flight=true` dans `server.properties` (les bots
ne simulent pas la physique). A travers ViaBackwards, le serveur expulse un bot qui envoie deux fois la meme position
seule : `partie_lib.js` contourne cela, les anciens scripts non.

## Une partie entiere

`node partie.js` joue une partie avec sept bots (un trio, un duo, un solitaire, un spectateur) et ecrit tout dans
`sim.log` : les lignes `## JOURNAL SERVEUR` sont les erreurs du serveur, `-PV` les pertes de vie avec ce qu'il y a
autour. Pour que les evenements arrivent en dix minutes, raccourcir d'abord `game.events.*`, `border-shrink-minute`
et les minutes des evenements aleatoires dans le `config.yml` du serveur de test. Les bots ne bougent pas : la nuit,
les monstres les tuent, et la bordure aussi.

## Bots

```bash
cd tools/testbot
npm install
node epine.js            # Déchaînement d'Épine de Byleth sur un mannequin
node ultime-byleth.js    # Ultime de Byleth : dimension, mort, libération
node combat.js           # Combat 1.8 : clic maintenu et spam clic
node sol-tenebres.js     # Vérifie le sol noir de la dimension
```

Le bot s'appelle `Tester` et doit être opérateur (`op Tester` dans la console).

## Les custom HUD

`node custom_hud.js [fichier]` vérifie les custom HUD (`hud/CustomHud.java`) avec un bot qui accepte les packs : la demande
du petit pack, son adresse et son empreinte, le texte de la barre d'action selon la vie, le message d'une capacité écrit
avec le dessin, le choix gardé à la reconnexion, l'orbe du coin, le retrait et le refus du pack. Il faut le pack complet
déposé dans `plugins/CrossfightUHC/` du serveur de test, lancé sans `-Dcrossfight.pack`. Les textes reçus sont écrits
dans le fichier : `python3 ../hud_apercu.py <fichier> <dossier> --fond` les dessine comme le client.

## Vérifier les particules

Dans cette version de Paper, certaines particules exigent un paramètre (`FLASH` une couleur,
`DRAGON_BREATH` un nombre). En oublier un lève une exception à chaque tick et peut figer une
animation. Avant d'utiliser une nouvelle particule, vérifier `Particle.X.getDataType()`.
