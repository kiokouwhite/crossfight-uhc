# Annonces sur Discord

Une annonce se poste dans un salon Discord à la demande, jamais toute seule (`.github/workflows/discord.yml`) : onglet Actions du dépôt, « Annonces Discord », Run workflow, avec un titre et un texte. L'adresse du webhook du salon est le secret `DISCORD_WEBHOOK` du dépôt (Settings, Secrets and variables, Actions).

Une annonce peut porter des images et des vidéos (`tools/annonce_discord.py`) : on dépose les fichiers dans `annonces/` et on donne leurs chemins dans le champ `medias`, séparés par des espaces. La première image (png, jpg, gif, webp) s'affiche en grand dans le message ; les autres fichiers sont joints dessous, et Discord lit les vidéos (mp4, mov, webm) sur place. Dix fichiers au plus, 10 Mo chacun. Le dépôt étant public, ce qui est dans `annonces/` l'est aussi.
