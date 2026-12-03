#!/usr/bin/env python3
"""Poste une annonce dans un salon Discord par un webhook : un titre, un texte, et au besoin des images ou des vidéos.

Usage (c'est .github/workflows/discord.yml qui l'appelle ; rien n'est annoncé tout seul) :
  DISCORD_WEBHOOK=...  TITRE=...  TEXTE=...  MEDIAS="annonces/runner.png annonces/runner.mp4"  python3 tools/annonce_discord.py

LIEN : une adresse (https://...) écrite au-dessus de l'annonce ; Discord en affiche l'aperçu (le lecteur d'une vidéo).
TEXTE : les « \\n » écrits tels quels deviennent des retours à la ligne. Une ligne « --- » coupe l'annonce en cadres : le
premier garde le titre, chacun des suivants prend sa première ligne pour titre. Les images vont alors aux cadres dans
l'ordre (la première au premier cadre, la deuxième au deuxième...) ; un « - » dans MEDIAS laisse un cadre sans image.
MEDIAS : des fichiers du dépôt, séparés par des espaces ou des virgules, pris dans le dossier annonces/. La première image
(png, jpg, gif, webp) s'affiche en grand dans le message ; les autres fichiers (autres images, vidéos mp4, mov, webm)
sont joints dessous, et Discord lit les vidéos sur place. Dix fichiers au plus, 10 Mo chacun (la limite de Discord pour
un serveur sans boost). Le dépôt est public : ce qu'on met dans annonces/ l'est aussi.
"""
import json
import os
import re
import sys
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
IMAGES = {".png": "image/png", ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".gif": "image/gif", ".webp": "image/webp"}
VIDEOS = {".mp4": "video/mp4", ".mov": "video/quicktime", ".webm": "video/webm"}
LIMIT = 10 * 1024 * 1024


def main() -> int:
    hook = os.environ.get("DISCORD_WEBHOOK", "").strip()
    if not hook:
        print("Pas de secret DISCORD_WEBHOOK : rien à envoyer.")
        return 1
    files = []
    names = os.environ.get("MEDIAS", "").replace(",", " ").split()
    for name in names:
        if name == "-":
            continue
        path = (ROOT / name).resolve()
        kind = {**IMAGES, **VIDEOS}.get(path.suffix.lower())
        if (ROOT / "annonces").resolve() not in path.parents or not path.is_file() or kind is None:
            print(f"{name} : il faut une image ou une vidéo du dossier annonces/.")
            return 1
        if path.stat().st_size > LIMIT:
            print(f"{name} : {path.stat().st_size // 1024 // 1024} Mo, plus que les 10 Mo que Discord accepte.")
            return 1
        files.append((path, kind))
    if len(files) > 10:
        print("Dix fichiers au plus par annonce.")
        return 1
    # Une ligne « --- » coupe le texte en cadres ; sans elle, un seul cadre, et la première image s'y affiche en grand.
    blocs = [b.strip() for b in re.split(r"(?m)^\s*---\s*$", os.environ.get("TEXTE", "").replace("\\n", "\n"))]
    embeds = [{"title": os.environ["TITRE"][:250], "description": blocs[0][:3500], "color": 0xEB5863}]
    for bloc in blocs[1:10]:
        titre, _, corps = bloc.partition("\n")
        embeds.append({"title": titre.strip()[:250], "description": corps.strip()[:3500], "color": 0xEB5863})
    if len(embeds) == 1:
        first = next((p for p, _ in files if p.suffix.lower() in IMAGES), None)
        if first is not None:
            embeds[0]["image"] = {"url": "attachment://" + first.name}
    else:
        for embed, name in zip(embeds, names):
            if name != "-" and Path(name).suffix.lower() in IMAGES:
                embed["image"] = {"url": "attachment://" + Path(name).name}
    payload = {"username": "Crossfight UHC", "embeds": embeds}
    # LIEN : une adresse écrite au-dessus de l'annonce, hors du cadre, pour que Discord en montre l'aperçu (une vidéo).
    lien = os.environ.get("LIEN", "").strip()
    if lien.startswith("https://"):
        payload["content"] = lien[:500]
    if not files:
        data, content = json.dumps(payload).encode(), "application/json"
    else:
        # Un envoi en plusieurs parties : le message (payload_json), puis chaque fichier.
        payload["attachments"] = [{"id": i, "filename": p.name} for i, (p, _) in enumerate(files)]
        edge = "----crossfight" + uuid.uuid4().hex
        parts = [f'--{edge}\r\nContent-Disposition: form-data; name="payload_json"\r\nContent-Type: application/json\r\n\r\n'.encode() + json.dumps(payload).encode() + b"\r\n"]
        for i, (p, kind) in enumerate(files):
            parts.append(f'--{edge}\r\nContent-Disposition: form-data; name="files[{i}]"; filename="{p.name}"\r\nContent-Type: {kind}\r\n\r\n'.encode() + p.read_bytes() + b"\r\n")
        data, content = b"".join(parts) + f"--{edge}--\r\n".encode(), "multipart/form-data; boundary=" + edge
    req = urllib.request.Request(hook, data=data, headers={"Content-Type": content, "User-Agent": "crossfight-annonces"})
    with urllib.request.urlopen(req, timeout=60) as r:
        print("annonce envoyée :", r.status, f"({len(files)} fichier(s) joint(s))")
    return 0


if __name__ == "__main__":
    sys.exit(main())
