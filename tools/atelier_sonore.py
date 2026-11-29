#!/usr/bin/env python3
"""L'atelier sonore : les sons de Crossfight montes a partir de vrais enregistrements (la banque privee importee par
importer_banque.py), passes dans la chaine commune de la bible sonore (bible_sonore.py : ogive, nef, grain, volume par
rang, tout en la).

Usage : python3 -I tools/atelier_sonore.py <dossier> --sceaux
        Le sceau (la signature d'orgue continu des actifs et des ultimes) fait a partir d'enregistrements, en quatre
        versions : l'orgue seul, la nappe seule, l'orgue et la nappe, l'orgue et les cloches. Pour chacune : les quatre
        voies, une melee (un ultime et les quatre sceaux) et l'extrait de combat de la bible (le sceau sur les actifs et
        les ultimes). Plus la cadence entiere de l'orgue, en la, comme sceau possible d'un ultime.
        Le sceau choisi : la nappe en la mineur (SCEAU_CHOISI), pour les actifs comme pour les ultimes.

Ecrit dans <dossier> un .wav et un .mp3 par son, et les ajoute a sons.json (le meme format que bible_sonore.py, pour la
page de la bible).

Les sources (SOURCES) : un passage tenu de chaque enregistrement, sa note de base mesuree (pour l'accorder en la) et le
registre ou il sonne le plus naturellement. Chaque son en est tire par transposition (lecture plus lente ou plus rapide),
bouclage en fondu si le passage est trop court, puis la forme de l'orgue continu : une montee douce sans attaque et une
extinction progressive. Les enregistrements restent dans prive/banques (sons sous licence, jamais versionnes).
"""
import importlib.util
import subprocess
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
BANQUES = ROOT / "prive" / "banques"
_spec = importlib.util.spec_from_file_location("bible_sonore", ROOT / "tools" / "bible_sonore.py")
bible = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(bible)
SR, n_, t_, piste, poser, norm, filtre, vitesse = (bible.SR, bible.n_, bible.t_, bible.piste, bible.poser, bible.norm,
                                                    bible.filtre, bible.vitesse)

# nom : (fichier dans prive/banques, debut, fin du passage tenu en s, note de base mesuree en Hz, registre en Hz : la
# note ou la source sonne sans etre trop deformee ; la voie l'abaisse ou l'eleve d'une octave)
SOURCES = {
    # InspectorJ, RPG Orchestral Essentials : la fin d'une cadence d'orgue, un accord de do majeur tenu (do, sol, mi),
    # juste a 4 centiemes pres ; descendu de trois demi-tons, il donne la majeur.
    "orgue": ("sonniss_gdc2023/InspectorJ - RPG Orchestral Essentials (Music FX)/Discovery_01-03_Organ-A_WET.flac",
              3.7, 7.3, 131.1, 110.0),
    # CB Sound Design, Dreamcatcher : une nappe qui tient l'accord de la mineur (la, do, mi), juste a 7 centiemes pres.
    "nappe": ("sonniss_gdc2023/CB Sound Design - Dreamcatcher - The Sound of Dreams & Magic/Synth_Pad_12.flac",
              2.5, 11.0, 219.1, 220.0),
    # CB Sound Design, Dreamcatcher : des cloches enchantees sur la et mi, justes a quelques centiemes.
    "cloches": ("sonniss_gdc2023/CB Sound Design - Dreamcatcher - The Sound of Dreams & Magic/Enchanting_Bells_4.flac",
                7.0, 11.0, 220.4, 440.0),
}
# La cadence entiere de l'orgue (deux accords de passage puis le do majeur), pour le sceau possible d'un ultime.
CADENCE = (0.0, 8.6)

# voie : (octave par rapport au registre de la source, duree, montee) ; la meme forme que l'orgue continu synthetise.
VOIX = {"destruction": (-1, 2.0, 0.3), "chasse": (1, 0.7, 0.06), "harmonie": (0, 2.6, 0.4), "nihilite": (0, 2.4, 0.8)}
VERSIONS = {
    "orgue": (("orgue", 1.0),),
    "nappe": (("nappe", 1.0),),
    "orgue_nappe": (("orgue", 0.8), ("nappe", 0.6)),
    "orgue_cloches": (("orgue", 1.0), ("cloches", 0.35)),
}
SCEAU_CHOISI = "nappe"     # la matiere du sceau, choisie : la nappe en la mineur (les actifs comme les ultimes)
_cache = {}


def lire_banque(chemin, debut=0.0, fin=None):
    """Un passage d'un son de la banque, mono, a SR, en flottants."""
    cmd = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-ss", str(debut)]
    if fin is not None:
        cmd += ["-t", str(fin - debut)]
    cmd += ["-i", str(BANQUES / chemin), "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"]
    x = np.frombuffer(subprocess.run(cmd, capture_output=True, check=True).stdout, dtype=np.float32).astype(np.float64)
    return norm(x)


def source(nom):
    if nom not in _cache:
        chemin, debut, fin, base, _ = SOURCES[nom]
        _cache[nom] = (lire_banque(chemin, debut, fin), base)
    return _cache[nom]


def boucle(x, n, fondu=0.35):
    """Allonge x jusqu'a n echantillons en le recollant a lui-meme avec un fondu a puissance constante."""
    f = min(n_(fondu), len(x) // 3)
    a = np.sin(np.linspace(0, np.pi / 2, f))
    y = x.copy()
    while len(y) < n:
        y = np.concatenate([y[:-f], y[-f:] * a[::-1] + x[:f] * a, x[f:]])
    return y[:n]


def tenue(nom, f, d, montee):
    """Le passage tenu de la source, transpose pour que sa note de base tombe sur f, long de d secondes, avec la forme de
    l'orgue continu : une montee en cosinus (sans attaque) et une extinction progressive."""
    x, base = source(nom)
    x = vitesse(x, f / base)
    n = n_(d)
    x = boucle(x, n) if len(x) < n else x[:n]
    t = t_(n)
    forme = (0.5 - 0.5 * np.cos(np.pi * np.minimum(1, t / montee))) * np.clip((d - t) / (0.45 * d), 0, 1) ** 1.6
    return norm(x * forme)


def affaisser(x):
    """La Nihilite : la hauteur descend de 4 % sur la fin (comme l'orgue continu synthetise)."""
    m = len(x)
    chute = np.concatenate([np.ones(int(m * 0.55)), np.linspace(1, 0.96, m - int(m * 0.55))])
    return np.interp(np.cumsum(chute) - 1, np.arange(m), x)


def sceau_enregistre(couches, voie):
    """Le sceau d'une voie a partir de couches de sources [(nom, gain)] : la meme forme par voie que l'orgue continu
    (grave et lourd, aigu et bref, long et ouvert, triton qui s'affaisse), d'autres matieres."""
    octave, d, montee = VOIX[voie]
    p = piste(d)
    for k, (nom, g) in enumerate(couches):
        f = SOURCES[nom][4] * 2 ** octave
        x = tenue(nom, f, d, montee)
        if voie == "destruction" and k == 0:          # le jeu grave de l'orgue : la meme couche une octave dessous
            x = norm(x + 0.5 * tenue(nom, f / 2, d, montee))
        if voie == "nihilite":                        # le triton (la et re diese), qui s'affaisse vers le grave
            x = affaisser(norm(x + 0.8 * tenue(nom, f * 2 ** 0.5, d, montee)))
        poser(p, x, 0, g)
    if voie == "destruction":
        p = filtre(p, "lowpass", 1800)
    if voie == "chasse":
        p = filtre(p, "highpass", 300)
    return norm(p)


def sceau(voie):
    """Le sceau choisi d'une voie (la nappe en la mineur), avant la chaine commune ; il se joue ORGUE_GAIN dB sous les
    autres sons, sur les actifs et les ultimes."""
    return sceau_enregistre(VERSIONS[SCEAU_CHOISI], voie)


def cadence():
    """La cadence entiere de l'orgue, descendue de trois demi-tons (en la : fa, re, puis la majeur)."""
    chemin = SOURCES["orgue"][0]
    x = vitesse(lire_banque(chemin, *CADENCE), SOURCES["orgue"][4] / SOURCES["orgue"][3])
    t = t_(len(x))
    return norm(x * (0.5 - 0.5 * np.cos(np.pi * np.minimum(1, t / 0.25))))


def sceaux():
    """Chaque version du sceau enregistre : les quatre voies, une melee, l'extrait de combat ; et la cadence."""
    sons = {}
    gain = 10 ** (bible.ORGUE_GAIN / 20)
    synthetique = bible.sceau
    for version, couches in VERSIONS.items():
        sig = lambda voie, couches=couches: sceau_enregistre(couches, voie)
        for voie in bible.VOIES:
            sons[f"atelier_{version}_{voie}"] = bible.ogive(sig(voie), "passif", voie) * gain
        sons[f"atelier_{version}_melee"] = bible.melee(signature=sig, gain_sceau=bible.ORGUE_GAIN)
        bible.sceau = sig                              # l'extrait de la bible joue le sceau de cette version
        sons[f"atelier_{version}_combat"] = bible.extrait(seulement=("actifs",))["extrait_actifs"]
        bible.sceau = synthetique
    sons["atelier_cadence_ultime"] = bible.ogive(cadence(), "ultime", "harmonie") * gain
    return sons


def main():
    if len(sys.argv) < 3 or sys.argv[2] not in ("--sceaux",):
        print(__doc__)
        return 1
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    infos = {}
    if (out / "sons.json").exists():
        import json
        infos = json.loads((out / "sons.json").read_text(encoding="utf-8"))
    return bible.ecrire(out, sceaux(), infos)


if __name__ == "__main__":
    sys.exit(main())
