# Scénarios

Des scénarios UHC de confort, à cocher avant la partie avec l'objet « Scénarios » de l'administrateur ou `/cf scenario <nom>` ; `/cf scenario` seul en donne la liste à tout le monde, et ceux qui sont cochés sont rappelés au lancement. Tous sont décochés par défaut et gardés dans `config.yml` (`scenarios`).

| Scénario | Ce qu'il fait |
|---|---|
| `cutclean` CutClean | Les minerais de fer, d'or et de cuivre donnent des lingots (avec leur expérience), les animaux de la viande cuite |
| `hastyboys` Hasty Boys | Les outils fabriqués (pioche, hache, pelle, houe) ont Efficacité III et Solidité I |
| `timber` Timber | Casser une bûche fait tomber tout l'arbre (accroupi : seulement la bûche ; une construction en bûches sans feuillage ne tombe pas) |
| `fastsmelting` Fast Smelting | Les fours cuisent 4 fois plus vite |
| `vanillaplus` Vanilla+ | Le gravier donne toujours du silex ; tous les feuillages donnent des pommes (3 %) |
| `cateyes` Cat Eyes | Vision nocturne permanente pendant la partie |
| `safeminers` Safe Miners | Sous la couche 32 de la map (les pieds plus bas que Y = 32), les dégâts qui ne viennent pas d'un joueur (monstres, lave, feu, chute, noyade, étouffement…) sont divisés par deux. Le combat ne change pas : le coup, le projectile, l'explosif ou l'animal d'un joueur comptent en entier, comme les dégâts d'une capacité, le poison et le wither ; et un joueur frappé par un autre n'est plus protégé pendant 10 secondes (une chute ou des flammes dues à un adversaire comptent en entier). Pas dans un lieu posé, dont les épreuves gardent leurs dégâts, ni pour la bordure de la partie (`game/SafeMiners.java`) |
| `coeurcorrompu` Cœur corrompu | **En chantier (WIP)** : affiché dans la liste, il ne peut pas encore être coché et ne fait rien. L'idée : à 20 minutes de jeu, 10 % de chance qu'un joueur d'une équipe de trois ait le cœur corrompu ; il doit alors gagner seul, et chaque vie qu'il retire à un de ses anciens alliés lui donne un avantage (lesquels : à définir) |

Safe Miners se vérifie avec deux bots en vraie partie (`node tools/testbot/safe_miners.js` : les dégâts de la commande `/damage` sous la couche 32, à la couche 32, au-dessus, scénario décoché, après le coup d'un joueur, et le menu des scénarios).
