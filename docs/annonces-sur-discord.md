# Annonces sur Discord

Chaque mise à jour poussée sur `main` est annoncée dans un salon Discord (`.github/workflows/discord.yml`) : un message par envoi, avec son titre, son texte (sans les lignes de signature) et un lien vers le changement. L'adresse du webhook du salon est le secret `DISCORD_WEBHOOK` du dépôt (Settings, Secrets and variables, Actions) ; sans lui, rien n'est envoyé. Un envoi dont le message contient `[silence]` n'est pas annoncé.
