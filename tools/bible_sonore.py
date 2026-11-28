#!/usr/bin/env python3
"""Les sons d'exemple de la bible sonore de Crossfight (« Nef ») : la chaine commune, le sceau des quatre voies, la
palette des matieres, la hierarchie (passif, actif, ultime) et deux capacites refaites (avant, apres).

Usage : python3 -I tools/bible_sonore.py <dossier>
        python3 -I tools/bible_sonore.py <dossier> --signatures  (d'autres types de signature que le sceau : lame, cristal,
                                                                 choeur, orgue, tambour ; les quatre voies et une melee)
        python3 -I tools/bible_sonore.py <dossier> --orgue       (l'orgue continu : la signature choisie, qui monte doucement
                                                                 et tient au lieu d'attaquer ; les quatre voies et une melee)
        python3 -I tools/bible_sonore.py <dossier> --extrait     (un extrait de combat de 12 s en six versions selon la
                                                                 place du sceau : partout, actifs et ultimes, murmure sur
                                                                 les passifs, ultimes seulement, passifs rares, repos)
        python3 -I tools/bible_sonore.py <dossier> --sang        (Bleeding Snow, l'Absorption de sang d'Eirika, une frappe et
                                                                 un combat, chacun sans et avec du sang)
        python3 -I tools/bible_sonore.py <dossier> --nefs        (cinq doses de nef, de seche a cathedrale : le sceau de
                                                                 l'Harmonie, une frappe, Insaisissable, un ultime, un combat)
        python3 -I tools/bible_sonore.py <dossier> --grains      (deux sceaux, la frappe d'un actif et d'un ultime, et une
                                                                 melee, avec cinq grains, du plus propre au plus brule)
        python3 -I tools/bible_sonore.py <dossier> --tonalites   (les quatre sceaux et une melee en la, do, re, mi, fa
                                                                 et sol, et une melee desaccordee ; ajoutes a sons.json)

Ecrit dans <dossier> un .wav et un .mp3 par son, et sons.json (nom, duree, crete de 72 tranches pour dessiner l'onde).
Tout est fait de sons synthetises et des bruitages libres du pack (resourcepack/.../sounds/sfx, CC0).

La chaine commune (ogive) : passe-haut a 40 Hz, un leger creux a 320 Hz et un peu de brillance au-dessus de 6 kHz,
une saturation douce (GRAIN), la reverberation d'une nef de pierre (la meme pour tous, plus ou moins selon le rang), le volume
cible du rang (crete du volume percu sur 400 ms, en LUFS), puis un limiteur a -1 dBFS. Tout est accorde en la. La
signature (le sceau) est l'orgue continu, qui monte doucement et tient, 4 dB sous les autres sons ; le premier sceau, de
cloche et de lumiere (sceau_cloche), reste celui des essais de tonalite et de grain.
"""
import json
import subprocess
import sys
import tempfile
from pathlib import Path

import numpy as np
from scipy import signal

ROOT = Path(__file__).resolve().parent.parent
SFX = ROOT / "resourcepack" / "assets" / "crossfight" / "sounds" / "sfx"
SR = 44100
N1, N2, N3, N4 = 55.0, 110.0, 220.0, 440.0                 # la note commune, la, sur quatre octaves
RANGS = {  # volume percu vise (crete sur 400 ms, LUFS), part de la nef
    "interface": (-22, 0.0), "passif": (-19, 0.12), "actif": (-15, 0.2), "ultime": (-12, 0.34)}
ESPACE = {"destruction": 1.0, "chasse": 0.35, "harmonie": 1.6, "nihilite": 1.25}   # la nef, plus ou moins, selon la voie
GRAIN = (1.6, 0.0)       # la saturation de la chaine commune (le grain choisi : doux) : force, asymetrie (qui ajoute
                         # des harmoniques paires)
GRAINS = (("propre", 0.0, 0.0), ("doux", 1.6, 0.0), ("chaud", 3.0, 0.05), ("rugueux", 6.0, 0.12), ("brule", 14.0, 0.2))
rng = np.random.default_rng(11)


# --------------------------------------------------------------------------- outils

def n_(d): return int(d * SR)
def t_(n): return np.arange(n) / SR


def lire(cat, n):
    raw = subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", str(SFX / cat / f"{n}.ogg"),
                          "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
    return x / (np.abs(x).max() + 1e-9)


def vitesse(x, k):
    n = int(len(x) / k)
    return np.interp(np.arange(n) * k, np.arange(len(x)), x)


def env(n, a, d):
    t = t_(n)
    return np.minimum(1, t / max(a, 1e-4)) * np.exp(-t / d)


def piste(d): return np.zeros(n_(d))


def poser(p, x, t, g=1.0):
    """Pose x dans la piste p a t secondes ; sa fin s'eteint en 8 ms (une coupure nette claquerait)."""
    i = n_(t)
    x = x[:max(0, len(p) - i)].copy()
    f = min(len(x), n_(0.008))
    if f:
        x[-f:] *= np.linspace(1, 0, f)
    p[i:i + len(x)] += g * x
    return p


def norm(x): return x / (np.abs(x).max() + 1e-9)


def filtre(x, kind, f, ordre=2):
    sos = signal.butter(ordre, f, btype=kind, fs=SR, output="sos")
    return signal.sosfilt(sos, x)


def biquad_pic(x, f, gain_db, q):
    a = 10 ** (gain_db / 40)
    w = 2 * np.pi * f / SR
    al = np.sin(w) / (2 * q)
    b = [1 + al * a, -2 * np.cos(w), 1 - al * a]
    c = [1 + al / a, -2 * np.cos(w), 1 - al / a]
    return signal.lfilter(np.array(b) / c[0], np.array(c) / c[0], x)


def plateau_aigu(x, f, gain_db):
    a = 10 ** (gain_db / 40)
    w = 2 * np.pi * f / SR
    al = np.sin(w) / 2 * np.sqrt(2)
    cs = np.cos(w)
    b = [a * ((a + 1) + (a - 1) * cs + 2 * np.sqrt(a) * al), -2 * a * ((a - 1) + (a + 1) * cs),
         a * ((a + 1) + (a - 1) * cs - 2 * np.sqrt(a) * al)]
    c = [(a + 1) - (a - 1) * cs + 2 * np.sqrt(a) * al, 2 * ((a - 1) - (a + 1) * cs), (a + 1) - (a - 1) * cs - 2 * np.sqrt(a) * al]
    return signal.lfilter(np.array(b) / c[0], np.array(c) / c[0], x)


def balayage(n, f0, f1, q=4.0):
    """Un souffle : du bruit dans un filtre resonant qui glisse de f0 a f1 (Hz)."""
    x = rng.standard_normal(n)
    f = np.geomspace(f0, f1, n)
    y, b1, b2 = np.zeros(n), 0.0, 0.0
    for i in range(n):
        w = 2 * np.sin(np.pi * f[i] / SR)
        hp = x[i] - b2 - b1 / q
        b1 += w * hp
        b2 += w * b1
        y[i] = b1
    return norm(y)


# --------------------------------------------------------------------------- matieres

def cloche(f0, d=1.6, eclat=1.0):
    """Une cloche : les partiels d'une cloche d'eglise (bourdon, fondamentale, tierce mineure, quinte, nominale...)."""
    n = n_(d)
    t = t_(n)
    parts = ((0.5, 0.5, 1.0), (1.0, 1.0, 0.8), (1.183, 0.45, 0.6), (1.506, 0.35, 0.5), (2.0, 0.6, 0.4),
             (2.514, 0.25 * eclat, 0.25), (3.011, 0.2 * eclat, 0.18), (4.166, 0.15 * eclat, 0.12))
    x = sum(a * np.sin(2 * np.pi * f0 * r * t + r) * np.exp(-3.2 * t / (d * k)) for r, a, k in parts)
    return norm(x * np.minimum(1, t / 0.002))


def acier(d=0.9, f=1150):
    """Le metal qui sonne : des partiels inharmoniques aigus qui s'eteignent vite."""
    n = n_(d)
    t = t_(n)
    x = sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-t / k) for r, a, k in
            ((1.0, 1.0, 0.25), (2.76, 0.6, 0.14), (5.40, 0.4, 0.08), (8.93, 0.25, 0.05), (13.3, 0.15, 0.03)))
    return norm(x * np.minimum(1, t / 0.001))


def lumiere(f0, d=0.9, montee=False):
    """La lumiere : une modulation de frequence propre et des grains de scintillement."""
    n = n_(d)
    t = t_(n)
    indice = (t / d) * 3 if montee else 3 * np.exp(-t / (d / 3))
    x = np.sin(2 * np.pi * f0 * t + indice * np.sin(2 * np.pi * f0 * 3.5 * t))
    for _ in range(int(14 * d)):
        g = n_(0.06)
        i = rng.integers(0, max(1, n - g))
        x[i:i + g] += 0.35 * np.sin(2 * np.pi * rng.uniform(3000, 8000) * t_(g)) * np.hanning(g)
    e = np.linspace(0, 1, n) ** 2 if montee else env(n, 0.005, d / 5)
    return norm(x * e)


def grave(d=0.8, f_haut=62, f_bas=34):
    """Le grave : une note qui plonge, saturee pour s'entendre aussi sur un petit haut-parleur."""
    n = n_(d)
    t = t_(n)
    f = f_bas + (f_haut - f_bas) * np.exp(-t * 7)
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.004, d / 5)
    return norm(np.tanh(3.5 * x))


def souffle(d=0.5, f0=400, f1=2400, retombe=True):
    n = n_(d)
    x = balayage(n, f0, f1, 3)
    e = np.sin(np.linspace(0, np.pi, n)) ** (1.5 if retombe else 0.8)
    if not retombe:
        e = np.linspace(0, 1, n) ** 2
    return norm(x * e)


def dechirure(d=0.1):
    n = n_(d)
    x = balayage(n, 4500, 1200, 2.5) * env(n, 0.002, d / 3)
    return norm(x * (1 + 0.8 * np.sign(np.sin(t_(n) * 2 * np.pi * 70))))


# --------------------------------------------------------------------------- la chaine commune

def nef(rt60=2.4):
    """La reponse d'une nef de pierre : reflexions precoces puis une queue qui s'assombrit."""
    n = n_(rt60)
    t = t_(n)
    queue = rng.standard_normal(n) * np.exp(-6.91 * t / rt60)
    queue = filtre(queue, "lowpass", 2600) * (t > 0.03) + filtre(queue, "lowpass", 7000) * (t <= 0.03) * 0.5
    ir = np.zeros(n)
    for d, a in ((0.021, 0.7), (0.034, 0.5), (0.049, 0.42), (0.066, 0.33), (0.083, 0.25)):
        ir[n_(d)] += a
    ir[n_(0.02):] += 0.35 * queue[:n - n_(0.02)]
    return ir / np.sqrt(np.sum(ir ** 2))


NEF = nef()
NEF_DOSE = 0.5            # la dose de nef de toute la chaine, choisie : legere (1 : la dose de RANGS et ESPACE telle quelle)


def mesure(x):
    """La crete du volume percu sur 400 ms (LUFS), mesuree par ffmpeg (EBU R128)."""
    with tempfile.NamedTemporaryFile(suffix=".wav") as f:
        ecrire_wav(np.concatenate([x, np.zeros(n_(0.5))]), Path(f.name))
        out = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", f.name, "-af",
                              "ebur128=metadata=1,ametadata=print:key=lavfi.r128.M", "-f", "null", "-"],
                             capture_output=True, text=True).stderr
    vals = [float(l.split("=")[1]) for l in out.splitlines() if "lavfi.r128.M=" in l and "inf" not in l]
    return max(vals) if vals else -70.0


def ogive(x, rang, voie="destruction"):
    """La chaine commune : le meme traitement pour tous les sons, a la dose de leur rang (et de leur voie pour la nef)."""
    cible, envoi = RANGS[rang]
    envoi *= ESPACE[voie] * NEF_DOSE
    x = filtre(norm(x), "highpass", 40)
    x = biquad_pic(x, 320, -2.5, 1.0)
    x = plateau_aigu(x, 6000, 2.0)
    force, asym = GRAIN
    if force:
        x = np.tanh(force * (norm(x) + asym)) - np.tanh(force * asym)
        x = x / (np.abs(x).max() + 1e-9)
    if envoi:
        mouille = signal.fftconvolve(x, NEF)
        sec = np.concatenate([x, np.zeros(len(mouille) - len(x))])
        x = sec + envoi * mouille * (np.sqrt(np.mean(sec ** 2)) / (np.sqrt(np.mean(mouille ** 2)) + 1e-9)) * 1.6
    seuil = 10 ** (-42 / 20) * np.abs(x).max()
    fin = len(x) - np.argmax(np.abs(x[::-1]) > seuil)
    x = x[:min(len(x), fin + n_(0.05))]
    f = min(len(x) // 3, n_(0.4))
    x[-f:] *= np.linspace(1, 0, f) ** 1.5
    x *= 10 ** ((cible - mesure(x)) / 20)
    x = np.where(np.abs(x) > 0.75, np.sign(x) * (0.75 + 0.14 * np.tanh((np.abs(x) - 0.75) / 0.14)), x)
    f = n_(0.03)
    x[-f:] *= np.linspace(1, 0, f)
    return x


# --------------------------------------------------------------------------- le sceau des quatre voies

def sceau_cloche(voie):
    """La signature : un eclat de cloche et de lumiere, accorde en la, de la couleur de la voie."""
    if voie == "destruction":                 # grave et quinte, sature, un coup sourd dessous
        p = piste(1.0)
        poser(p, cloche(N2, 0.9, 0.6), 0, 0.8)
        poser(p, cloche(N2 * 1.5, 0.7, 0.6), 0, 0.45)
        poser(p, grave(0.5), 0, 0.7)
        poser(p, lumiere(N4, 0.3), 0, 0.25)
        return np.tanh(2.2 * norm(p))
    if voie == "chasse":                      # aigu, tres bref, une pointe de souffle
        p = piste(0.45)
        poser(p, cloche(N4, 0.35, 1.4), 0.03, 0.8)
        poser(p, souffle(0.08, 2500, 6000), 0, 0.4)
        poser(p, lumiere(N4 * 2, 0.2), 0.03, 0.3)
        return p
    if voie == "harmonie":                    # accord majeur qui sonne longtemps
        p = piste(1.6)
        for r, g in ((1.0, 0.7), (1.25, 0.5), (1.5, 0.5), (2.0, 0.3)):
            poser(p, cloche(N3 * r, 1.5, 0.8), 0, g)
        poser(p, lumiere(N4, 1.0), 0, 0.3)
        return p
    if voie == "nihilite":                    # un triton, aspire a l'envers, qui retombe
        p = piste(1.5)
        envers = (cloche(N3, 0.5, 1.3) + cloche(N3 * 1.414, 0.5, 1.3))[::-1]
        poser(p, norm(envers), 0, 0.9)
        coup = cloche(N3, 1.0, 1.2) + 0.8 * cloche(N3 * 1.414, 1.0, 1.2)
        coup = vitesse(coup, 1.0)
        n = len(coup)
        coup = np.interp(np.arange(n) * np.linspace(1, 0.94, n), np.arange(n), coup)   # la hauteur qui descend
        poser(p, norm(coup), 0.5, 0.8)
        poser(p, grave(0.6, 50, 30), 0.5, 0.35)
        return p
    raise ValueError(voie)


# --------------------------------------------------------------------------- les exemples

def matieres():
    m = {}
    p = piste(1.0); poser(p, vitesse(lire("slash", 2), 0.9), 0, 0.7); poser(p, acier(0.8), 0.01, 0.8); m["acier"] = p
    p = piste(1.0); poser(p, filtre(lire("earth", 1), "lowpass", 2500), 0, 0.8); poser(p, grave(0.4, 80, 40), 0, 0.6); m["pierre"] = p
    p = piste(1.6); poser(p, cloche(N3, 1.5), 0, 0.8); poser(p, lire("crystal", 1), 0.02, 0.5); m["cloche_verre"] = p
    p = piste(0.8); poser(p, souffle(0.6, 300, 2600), 0, 0.9); poser(p, lire("whoosh", 1), 0.25, 0.4); m["souffle"] = p
    m["lumiere"] = lumiere(N4, 1.0)
    m["grave"] = grave(1.0)
    p = piste(0.7); poser(p, vitesse(lire("water", 1), 0.75), 0, 0.7); poser(p, dechirure(0.12), 0.005, 0.6); m["sang"] = p
    return m


def sceau(voie):
    """Le sceau choisi : l'orgue continu (signature_orgue), joue ORGUE_GAIN dB sous les autres sons."""
    return signature_orgue(voie)


# Le sang, choisi : seulement sur les capacites dont il est le theme (Bleeding Snow, Eirika, Corrin...) ; les coups
# ordinaires n'en ont pas.
def giclee(d=0.3, k=0.7, n=1):
    """Du sang qui gicle : un bruitage humide (eau, plus grave), bref."""
    g = vitesse(lire("water", n), k)[: n_(d)]
    return g * env(len(g), 0.002, d / 2.5)


def frappe(rang, avec_sceau=True, sang=False):
    """La meme frappe de la Voie de la Destruction, a trois tailles (sans le sceau si avec_sceau est faux ; avec du
    sang a l'impact si sang est vrai)."""
    s = 1.0 if avec_sceau else 0.0
    if rang == "passif":                         # un passif n'a pas le sceau : un petit son de pierre et de grave
        p = piste(0.8)
        poser(p, filtre(lire("earth", 3), "lowpass", 2500)[: n_(0.5)], 0, 0.6)
        poser(p, grave(0.35, 75, 45), 0, 0.7)
        return p
    if rang == "actif":
        p = piste(2.4)
        poser(p, souffle(0.18, 600, 2400, False), 0, 0.6)
        poser(p, acier(0.7), 0.18, 0.7)
        poser(p, filtre(lire("earth", 2), "lowpass", 3000), 0.18, 0.6)
        poser(p, sceau("destruction"), 0.18, s * 0.7 * 10 ** (ORGUE_GAIN / 20))
        if sang:
            poser(p, giclee(0.35, 0.7, 2), 0.19, 0.6)
            poser(p, dechirure(0.08), 0.18, 0.45)
        return p
    p = piste(3.2)                               # ultime : une montee d'une seconde, puis l'impact
    poser(p, souffle(1.0, 200, 3000, False), 0, 0.6)
    poser(p, lumiere(N3, 1.0, montee=True), 0, 0.4)
    poser(p, np.linspace(0, 1, n_(1.0)) ** 2 * np.sin(2 * np.pi * N1 * t_(n_(1.0))), 0, 0.5)
    poser(p, acier(1.0, 900), 1.0, 0.8)
    poser(p, filtre(lire("big_explosion", 1), "lowpass", 4000), 1.0, 0.9)
    poser(p, grave(1.2, 70, 30), 1.0, 1.0)
    for r, g in ((1.0, 0.5), (1.5, 0.4), (2.0, 0.3)):
        poser(p, cloche(N2 * r, 2.0, 0.7), 1.0, g)
    poser(p, sceau("destruction"), 1.0, s * 0.8 * 10 ** (ORGUE_GAIN / 20))
    if sang:
        poser(p, giclee(0.5, 0.6, 3), 1.01, 0.7)
        poser(p, dechirure(0.14), 1.0, 0.55)
    return p


def avant_apres(avec_sceau=True):
    s = 1.0 if avec_sceau else 0.0
    a = {}
    a["insaisissable_avant"] = lire("whoosh", 1)
    p = piste(0.8)                                # Yuki (Chasse) : un dash bref, la lame fine, elle disparait
    poser(p, souffle(0.22, 900, 4000), 0, 0.8)
    poser(p, vitesse(lire("slash", 1), 1.3), 0.04, 0.4)
    poser(p, sceau("chasse"), 0.02, s * 0.7 * 10 ** (ORGUE_GAIN / 20))
    disparait = lumiere(N4, 0.5)[::-1]
    poser(p, disparait, 0.15, 0.3)
    a["insaisissable_apres"] = p
    a["sage_soin_avant"] = lire("heal", 1)
    p = piste(3.3)                                # Sage (Harmonie) : une lumiere qui monte, l'accord qui s'ouvre
    poser(p, lumiere(N3, 0.6, montee=True), 0, 0.5)
    poser(p, souffle(0.6, 300, 1500, False), 0, 0.25)
    poser(p, sceau("harmonie"), 0.55, s * 0.9 * 10 ** (ORGUE_GAIN / 20))
    poser(p, lire("heal", 2), 0.6, 0.25)
    a["sage_soin_apres"] = p
    return a


def ecrire_wav(x, chemin):
    pcm = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1",
                    "-i", "-", str(chemin)], input=pcm, check=True)


TONALITES = (("la", 0), ("do", 3), ("re", 5), ("mi", 7), ("fa", 8), ("sol", 10))   # demi-tons depuis la
BASE = (N1, N2, N3, N4)
VOIES = ("destruction", "chasse", "harmonie", "nihilite")


def accorder(demi):
    """Transpose toute la palette (cloches, accords, lumiere, sceau) de demi demi-tons depuis la."""
    global N1, N2, N3, N4
    N1, N2, N3, N4 = (f * 2 ** (demi / 12) for f in BASE)


def melee(demis=None, signature=None, gain_sceau=None):
    """Plusieurs capacites a la fois : un ultime, puis les quatre sceaux qui partent pendant son impact. demis : la
    transposition de chacun (sinon tous dans la tonalite en cours)."""
    demis = demis or {}
    if gain_sceau is None:                         # le sceau choisi (l'orgue) joue plus bas que les autres signatures
        gain_sceau = ORGUE_GAIN if signature is None else 0.0
    elements = []
    base = [f / BASE[0] for f in (N1,)][0]
    demi0 = 12 * np.log2(base)
    accorder(demi0 + demis.get("ultime", 0))
    elements.append((ogive(frappe("ultime"), "ultime"), 0.0))
    for k, voie in enumerate(VOIES):
        accorder(demi0 + demis.get(voie, 0))
        elements.append((ogive((signature or sceau)(voie), "passif", voie) * 10 ** (gain_sceau / 20), 1.0 + 0.18 * k))
    accorder(demi0)
    p = np.zeros(max(n_(t) + len(x) for x, t in elements))
    for x, t in elements:
        poser(p, x, t)
    p *= 10 ** ((-12 - mesure(p)) / 20)
    return np.where(np.abs(p) > 0.75, np.sign(p) * (0.75 + 0.14 * np.tanh((np.abs(p) - 0.75) / 0.14)), p)


def grains():
    """Les memes sons avec chaque grain : les sceaux de la Destruction et de l'Harmonie, la frappe d'un actif et d'un
    ultime, et une melee."""
    global GRAIN
    sons = {}
    for nom, force, asym in GRAINS:
        GRAIN = (force, asym)
        sons[f"grain_{nom}_destruction"] = ogive(sceau_cloche("destruction"), "passif", "destruction")
        sons[f"grain_{nom}_harmonie"] = ogive(sceau_cloche("harmonie"), "passif", "harmonie")
        sons[f"grain_{nom}_actif"] = ogive(frappe("actif"), "actif")
        sons[f"grain_{nom}_ultime"] = ogive(frappe("ultime"), "ultime")
        sons[f"grain_{nom}_melee"] = melee(signature=sceau_cloche, gain_sceau=0.0)
    GRAIN = (1.6, 0.0)
    return sons


# --------------------------------------------------------------------------- d'autres types de signature

def lame(f, d):
    """Une lame qui chante : un frottement d'acier, puis le metal qui resonne sur la note."""
    n = n_(d)
    t = t_(n)
    x = sum(a * np.sin(2 * np.pi * f * r * t) * np.exp(-3.2 * t / (d * k)) for r, a, k in
            ((1.0, 1.0, 1.0), (2.02, 0.6, 0.7), (3.06, 0.45, 0.5), (4.25, 0.3, 0.35), (5.6, 0.2, 0.25), (7.1, 0.12, 0.18)))
    frottement = filtre(rng.standard_normal(n_(0.12)), "bandpass", (3500, 8000)) * env(n_(0.12), 0.01, 0.04)
    x[:len(frottement)] += 0.5 * frottement / (np.abs(frottement).max() + 1e-9)
    return norm(x)


def cristal(f, d):
    """Du verre et de la glace : une modulation de frequence claire, une octave au-dessus, et des eclats."""
    n = n_(d)
    t = t_(n)
    fc = 2 * f
    x = np.sin(2 * np.pi * fc * t + 4 * np.exp(-t / (d / 4)) * np.sin(2 * np.pi * fc * 3.5 * t)) * np.exp(-3 * t / d)
    for _ in range(int(10 * d)):
        g = n_(0.04)
        i = rng.integers(0, max(1, n // 2))
        x[i:i + g] += 0.3 * np.sin(2 * np.pi * rng.uniform(4000, 9000) * t_(g)) * np.hanning(g)
    return norm(x * np.minimum(1, t / 0.001))


def choeur(f, d):
    """Un choeur sur « a » : trois voix un peu desaccordees, filtrees par les formants de la voyelle."""
    n = n_(d)
    t = t_(n)
    vib = 1 + 0.004 * np.sin(2 * np.pi * 5.2 * t) * np.minimum(1, t / 0.25)
    x = np.zeros(n)
    for det in (-0.006, 0.0, 0.007):
        ph = 2 * np.pi * np.cumsum(f * (1 + det) * vib) / SR
        for k in range(1, int(4500 / f) + 1):
            x += np.sin(k * ph) / k
    voix = sum(g * filtre(x, "bandpass", (fo * 0.85, fo * 1.15)) for fo, g in ((700, 1.0), (1200, 0.6), (2600, 0.25)))
    e = np.minimum(1, t / 0.08) * np.minimum(1, (d - t) / (0.4 * d))
    return norm(voix * e)


def orgue(f, d):
    """Un orgue de nef : quelques jeux de tuyaux, un souffle a l'attaque, un leger tremblant."""
    n = n_(d)
    t = t_(n)
    trem = 1 + 0.02 * np.sin(2 * np.pi * 6 * t)
    x = sum(a * np.sin(2 * np.pi * f * r * t) for r, a in ((0.5, 0.6), (1.0, 1.0), (2.0, 0.5), (3.0, 0.3), (4.0, 0.2)))
    souffle_tuyau = filtre(rng.standard_normal(n_(0.05)), "bandpass", (f * 3, f * 5)) * env(n_(0.05), 0.003, 0.02)
    x = x * trem * np.minimum(1, t / 0.02) * np.minimum(1, (d - t) / 0.15)
    x[:len(souffle_tuyau)] += 0.4 * souffle_tuyau / (np.abs(souffle_tuyau).max() + 1e-9)
    return norm(x)


def tambour(f, d):
    """Un tambour accorde : une peau qui sonne une octave sous la note, une claque a l'attaque."""
    n = n_(max(d, 0.3))
    t = t_(n)
    f0 = f / 2
    ph = 2 * np.pi * np.cumsum(f0 * (1 + 0.6 * np.exp(-t * 30))) / SR
    tau = 0.25 * min(1.0, d)
    x = (np.sin(ph) + 0.35 * np.sin(1.59 * ph)) * np.exp(-t / tau)
    claque = filtre(rng.standard_normal(n_(0.03)), "lowpass", 3000) * env(n_(0.03), 0.001, 0.008)
    x[:len(claque)] += 0.5 * claque / (np.abs(claque).max() + 1e-9)
    return norm(np.tanh(1.5 * x))


def orgue_continu(f, d, attaque):
    """Un orgue doux qui tient : des jeux de flute (peu d'harmoniques aigues), une montee lente, un leger tremblant,
    une extinction progressive. Aucune attaque marquee."""
    n = n_(d)
    t = t_(n)
    trem = 1 + 0.015 * np.sin(2 * np.pi * 5 * t)
    x = sum(a * np.sin(2 * np.pi * f * r * t + r) for r, a in ((0.5, 0.5), (1.0, 1.0), (2.0, 0.35), (3.0, 0.15), (4.0, 0.08)))
    montee = 0.5 - 0.5 * np.cos(np.pi * np.minimum(1, t / attaque))
    fin = np.clip((d - t) / (0.45 * d), 0, 1) ** 1.6
    return norm(x * trem * montee * fin)


ORGUE_GAIN = -4.0          # la signature d'orgue joue 4 dB sous les autres : faible, elle accompagne la capacite


def signature_orgue(voie):
    """La signature d'orgue continue, par voie : un accord tenu qui monte doucement, sans coup au debut."""
    if voie == "destruction":                     # grave, la et sa quinte, avec le jeu de seize pieds
        p = piste(2.0)
        poser(p, orgue_continu(N2, 2.0, 0.3), 0, 0.8)
        poser(p, orgue_continu(N2 * 1.5, 2.0, 0.3), 0, 0.5)
        return p
    if voie == "chasse":                          # aigu et court, la montee la plus rapide (mais sans attaque)
        p = piste(0.7)
        poser(p, orgue_continu(N4, 0.7, 0.06), 0, 0.8)
        poser(p, orgue_continu(N4 * 2, 0.7, 0.06), 0, 0.25)
        return p
    if voie == "harmonie":                        # l'accord de la majeur, long
        p = piste(2.6)
        for r, g in ((1.0, 0.7), (1.25, 0.5), (1.5, 0.5), (2.0, 0.3)):
            poser(p, orgue_continu(N3 * r, 2.6, 0.4), 0, g)
        return p
    p = piste(2.4)                                # nihilite : le triton qui enfle lentement puis s'affaisse
    x = orgue_continu(N3, 2.4, 0.8) + 0.8 * orgue_continu(N3 * 1.414, 2.4, 0.8)
    m = len(x)
    chute = np.concatenate([np.ones(int(m * 0.55)), np.linspace(1, 0.96, m - int(m * 0.55))])
    x = np.interp(np.cumsum(chute) - 1, np.arange(m), x)
    poser(p, norm(x), 0, 0.9)
    return p


def orgues():
    """L'orgue continu dans les quatre voies, et une melee avec lui."""
    sons = {f"sig_orguec_{voie}": ogive(signature_orgue(voie), "passif", voie) * 10 ** (ORGUE_GAIN / 20) for voie in VOIES}
    sons["sig_orguec_melee"] = melee(signature=signature_orgue, gain_sceau=ORGUE_GAIN)
    return sons


TIMBRES = {"lame": lame, "cristal": cristal, "choeur": choeur, "orgue": orgue, "tambour": tambour}


def signature(timbre, voie):
    """La signature d'un autre type que le sceau, construite comme lui : la meme forme par voie, un autre timbre."""
    if voie == "destruction":
        p = piste(1.0)
        poser(p, timbre(N2, 0.9), 0, 0.8)
        poser(p, timbre(N2 * 1.5, 0.7), 0, 0.45)
        poser(p, grave(0.5), 0, 0.7)
        return np.tanh(2.2 * norm(p))
    if voie == "chasse":
        p = piste(0.5)
        poser(p, timbre(N4, 0.35), 0.03, 0.8)
        poser(p, souffle(0.08, 2500, 6000), 0, 0.4)
        return p
    if voie == "harmonie":
        p = piste(1.6)
        for r, g in ((1.0, 0.7), (1.25, 0.5), (1.5, 0.5), (2.0, 0.3)):
            poser(p, timbre(N3 * r, 1.5), 0, g)
        return p
    p = piste(1.5)                                   # nihilite
    poser(p, norm((timbre(N3, 0.5) + timbre(N3 * 1.414, 0.5))[::-1]), 0, 0.9)
    coup = timbre(N3, 1.0) + 0.8 * timbre(N3 * 1.414, 1.0)
    m = len(coup)
    coup = np.interp(np.arange(m) * np.linspace(1, 0.94, m), np.arange(m), coup)
    poser(p, norm(coup), 0.5, 0.8)
    poser(p, grave(0.6, 50, 30), 0.5, 0.35)
    return p


def signatures():
    """Chaque autre type de signature dans les quatre voies, et une melee avec lui."""
    sons = {}
    for nom, timbre in TIMBRES.items():
        sig = lambda voie, timbre=timbre: signature(timbre, voie)
        for voie in VOIES:
            sons[f"sig_{nom}_{voie}"] = ogive(sig(voie), "passif", voie)
        sons[f"sig_{nom}_melee"] = melee(signature=sig, gain_sceau=0.0)
    return sons


def sceau_murmure(voie):
    """Le sceau d'un passif, en version murmuree : plus sourd et 8 dB plus bas."""
    x = filtre(sceau(voie), "lowpass", 1500)
    return ogive(x, "passif", voie) * 10 ** ((ORGUE_GAIN - 8) / 20)


# La place du sceau choisie : sur les actifs et les ultimes seulement ; les passifs gardent leur petit son, sans sceau.
REPOS = 4.0               # version « repos » : un meme combattant ne refait pas sonner le sceau d'un passif avant 4 s


def extrait(seulement=None, sang=False):
    """Douze secondes de combat, en six versions qui ne different que par la place du sceau. Trois combattants : A
    (Harmonie) frappe, son vol de vie se declenche a chacun de ses coups, il lance le Soin ; B (Chasse) frappe, lance
    Insaisissable, et son passif Souffrante se declenche deux fois ; C (Destruction) lance une frappe puis un ultime.
    Versions : partout ; actifs et ultimes ; murmure sur les passifs ; ultimes seulement ; actifs, ultimes et passifs
    rares (pas le vol de vie) ; partout avec un temps de repos (un combattant ne refait pas sonner le sceau d'un passif
    moins de REPOS s apres son dernier sceau ; les actifs et l'ultime passent toujours)."""
    coups = [0.3 + 0.55 * i + (0.06 if i % 3 == 1 else 0) for i in range(21)]
    elements = []                                  # (son, instant) communs a toutes les versions
    for i, t in enumerate(coups):
        c = piste(0.5)
        poser(c, vitesse(lire("slash", 1 + i % 3), 1.0 + 0.08 * (i % 4)), 0, 0.6)
        poser(c, acier(0.3, 1150 + 90 * (i % 3)), 0.02, 0.5)
        if sang:                                   # chaque coup qui touche la chair
            poser(c, giclee(0.2, 0.8 + 0.05 * (i % 3), 1 + i % 4), 0.02, 0.4)
        elements.append((ogive(c, "passif") * 10 ** (-3 / 20), t))
    actifs = avant_apres(avec_sceau=False)
    elements.append((ogive(actifs["insaisissable_apres"], "actif", "chasse"), 2.0))
    elements.append((ogive(frappe("actif", avec_sceau=False, sang=sang), "actif"), 4.6))
    elements.append((ogive(actifs["sage_soin_apres"], "actif", "harmonie"), 6.6))
    elements.append((ogive(frappe("ultime", avec_sceau=False, sang=sang), "ultime"), 9.0))
    # Les evenements qui peuvent porter un sceau : (instant du sceau, combattant, voie, genre).
    evenements = [(2.02, "B", "chasse", "actif"), (4.78, "C", "destruction", "actif"), (7.15, "A", "harmonie", "actif"),
                  (10.0, "C", "destruction", "ultime")]
    for t in coups[::2]:                           # le vol de vie de A, a chacun de ses coups
        v = piste(0.4)
        poser(v, lumiere(N3, 0.3)[::-1], 0, 0.6)
        poser(v, souffle(0.16, 1500, 600), 0.1, 0.4)
        elements.append((ogive(v, "passif", "harmonie"), t + 0.05))
        evenements.append((t + 0.05, "A", "harmonie", "frequent"))
    for t in (3.1, 8.3):                           # Souffrante, le passif de B
        s = piste(0.5)
        poser(s, grave(0.35, 70, 40), 0, 0.8)
        poser(s, souffle(0.2, 600, 1800), 0, 0.4)
        elements.append((ogive(s, "passif", "chasse"), t))
        evenements.append((t, "B", "chasse", "rare"))
    evenements.sort()
    plein = {v: ogive(sceau(v), "passif", v) * 10 ** (ORGUE_GAIN / 20) for v in VOIES}
    murmure = {v: sceau_murmure(v) for v in ("harmonie", "chasse")}

    def choix(version):
        """Les sceaux joues dans une version : [(son, instant)]."""
        joues, dernier = [], {}
        for t, qui, voie, genre in evenements:
            passif = genre in ("frequent", "rare")
            son = plein[voie]
            if version == "actifs" and passif:
                continue
            if version == "murmure" and passif:
                son = murmure[voie]
            if version == "ultimes" and genre != "ultime":
                continue
            if version == "rares" and genre == "frequent":
                continue
            if version == "repos" and passif and t - dernier.get(qui, -99) < REPOS:
                continue
            joues.append((son, t))
            dernier[qui] = t
        return joues

    longueur = n_(12.5)
    pistes = {}
    for version in seulement or ("partout", "actifs", "murmure", "ultimes", "rares", "repos"):
        p = np.zeros(longueur)
        for x, t in elements + choix(version):
            poser(p, x, t)
        pistes[version] = p
    gain = 10 ** ((-12 - mesure(pistes["actifs"])) / 20)      # le meme gain pour toutes : on compare a volume egal
    sons = {}
    for nom, p in pistes.items():
        p = p * gain
        sons[f"extrait_{nom}"] = np.where(np.abs(p) > 0.75, np.sign(p) * (0.75 + 0.14 * np.tanh((np.abs(p) - 0.75) / 0.14)), p)
        print(f"{nom:8} {len(choix(nom)):2} sceaux", file=sys.stderr)
    return sons


def bleeding_snow(sang):
    """Bleeding Snow (Yuki, Chasse) selon la bible : l'epee aspire sa vie en quatre pulsations (a 0 ; 0,25 ; 0,5 et
    0,75 s), puis la lame eclate en neige (a 1 s). Avec du sang : une giclee et une dechirure a chaque pulsation."""
    p = piste(2.0)
    poser(p, souffle(1.0, 250, 2600, False), 0, 0.35)
    poser(p, lumiere(N4, 1.0, montee=True), 0, 0.2)
    poser(p, sceau("chasse"), 0.0, 0.7 * 10 ** (ORGUE_GAIN / 20))
    for k, t in enumerate((0.0, 0.25, 0.5, 0.75)):
        poser(p, grave(0.25, 85, 45), t, 0.6 + 0.08 * k)
        poser(p, grave(0.2, 70, 40), t + 0.11, 0.45)
        poser(p, vitesse(lire("slash", 1 + k % 3), 0.75 + 0.08 * k), t + 0.02, 0.35)
        if sang:
            poser(p, giclee(0.3, 0.75, 1 + k % 4), t + 0.01, 0.55)
            poser(p, dechirure(0.09), t + 0.005, 0.35 + 0.08 * k)
    poser(p, vitesse(lire("crystal", 4), 0.8), 1.0, 0.9)
    poser(p, lire("crystal", 1), 1.03, 0.6)
    poser(p, grave(0.6, 70, 35), 1.0, 0.8)
    if sang:
        poser(p, giclee(0.45, 0.65, 3), 1.0, 0.5)
    return p


def absorption(sang):
    """L'Absorption de sang d'Eirika (Nihilite) : elle aspire la vie des ennemis proches. Une aspiration a l'envers,
    une lumiere qui revient vers elle, un grave qui enfle ; avec du sang : des gorgees humides."""
    p = piste(1.8)
    poser(p, souffle(0.9, 2400, 300, False)[::-1], 0, 0.5)
    poser(p, lumiere(N3 * 1.414, 0.9)[::-1], 0, 0.3)
    poser(p, np.linspace(0, 1, n_(1.0)) ** 1.5 * grave(1.0, 55, 50), 0.1, 0.6)
    poser(p, sceau("nihilite"), 0.0, 0.7 * 10 ** (ORGUE_GAIN / 20))
    if sang:
        for k, t in enumerate((0.2, 0.45, 0.7)):
            poser(p, filtre(giclee(0.35, 0.55 + 0.05 * k, 1 + k), "lowpass", 2500), t, 0.6)
        poser(p, dechirure(0.1), 0.18, 0.3)
    return p


def sangs():
    """Quatre sons, sans et avec du sang : Bleeding Snow, l'Absorption de sang, une frappe, le combat."""
    sons = {}
    for avec, suffixe in ((False, "sans"), (True, "avec")):
        sons[f"sang_bleeding_{suffixe}"] = ogive(bleeding_snow(avec), "actif", "chasse")
        sons[f"sang_absorption_{suffixe}"] = ogive(absorption(avec), "actif", "nihilite")
        sons[f"sang_frappe_{suffixe}"] = ogive(frappe("actif", sang=avec), "actif")
        sons[f"sang_combat_{suffixe}"] = extrait(seulement=("actifs",), sang=avec)["extrait_actifs"]
    return sons


NEFS = (("seche", 0.0, 2.4), ("legere", 0.5, 2.4), ("moyenne", 1.0, 2.4), ("ample", 1.7, 2.4), ("cathedrale", 2.4, 3.8))


def nefs():
    """Les memes sons a chaque dose de nef (et, pour la cathedrale, une nef plus grande) : le sceau de l'Harmonie, une
    frappe d'actif, Insaisissable, un ultime, et le combat avec le sceau sur les actifs et les ultimes."""
    global NEF, NEF_DOSE
    sons = {}
    for nom, dose, rt60 in NEFS:
        NEF, NEF_DOSE = nef(rt60), dose
        sons[f"nef_{nom}_harmonie"] = ogive(sceau("harmonie"), "passif", "harmonie") * 10 ** (ORGUE_GAIN / 20)
        sons[f"nef_{nom}_actif"] = ogive(frappe("actif"), "actif")
        sons[f"nef_{nom}_chasse"] = ogive(avant_apres()["insaisissable_apres"], "actif", "chasse")
        sons[f"nef_{nom}_ultime"] = ogive(frappe("ultime"), "ultime")
        sons[f"nef_{nom}_combat"] = extrait(seulement=("actifs",))["extrait_actifs"]
    NEF, NEF_DOSE = nef(), 0.5
    return sons


def tonalites():
    """Les quatre sceaux et une melee dans chaque tonalite, et une melee ou chacun joue dans une tonalite differente."""
    sons = {}
    for nom, demi in TONALITES:
        accorder(demi)
        for voie in VOIES:
            sons[f"ton_{nom}_{voie}"] = ogive(sceau_cloche(voie), "passif", voie)
        sons[f"ton_{nom}_melee"] = melee(signature=sceau_cloche, gain_sceau=0.0)
    accorder(0)
    sons["ton_desaccord_melee"] = melee({"destruction": 1, "chasse": 6, "harmonie": -3, "nihilite": 8}, sceau_cloche, 0.0)
    return sons


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 1
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    sons = {}
    options = {"--tonalites": tonalites, "--grains": grains, "--extrait": extrait, "--signatures": signatures, "--orgue": orgues,
               "--nefs": nefs, "--sang": sangs}
    choisies = [f for o, f in options.items() if o in sys.argv]
    if choisies:
        sons = choisies[0]()
        infos = json.loads((out / "sons.json").read_text(encoding="utf-8")) if (out / "sons.json").exists() else {}
        return ecrire(out, sons, infos)
    for voie in ("destruction", "chasse", "harmonie", "nihilite"):
        sons[f"sceau_{voie}"] = ogive(sceau(voie), "passif", voie) * 10 ** (ORGUE_GAIN / 20)
    for nom, x in matieres().items():
        sons[f"matiere_{nom}"] = ogive(x, "actif")
    for rang in ("passif", "actif", "ultime"):
        sons[f"frappe_{rang}"] = ogive(frappe(rang), rang)
    voies = {"insaisissable": "chasse", "sage_soin": "harmonie"}
    for nom, x in avant_apres().items():
        if nom.endswith("avant"):                 # le son actuel, au meme volume, sans autre traitement
            sons[nom] = x * min(10 ** ((-15 - mesure(x)) / 20), 0.89 / (np.abs(x).max() + 1e-9))
        else:
            sons[nom] = ogive(x, "actif", voies[nom.rsplit("_", 1)[0]])
    infos = json.loads((out / "sons.json").read_text(encoding="utf-8")) if (out / "sons.json").exists() else {}
    return ecrire(out, sons, infos)


def ecrire(out, sons, infos):
    """Ecrit chaque son en .wav et .mp3, et ajoute ses informations a sons.json."""
    for nom, x in sons.items():
        ecrire_wav(x, out / f"{nom}.wav")
        subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", str(out / f"{nom}.wav"),
                        "-c:a", "libmp3lame", "-b:a", "128k", str(out / f"{nom}.mp3")], check=True)
        k = max(1, len(x) // 72)
        cretes = [round(float(np.abs(x[i:i + k]).max()), 3) for i in range(0, k * 72, k)]
        infos[nom] = {"duree": round(len(x) / SR, 2), "cretes": cretes, "lufs": round(mesure(x), 1)}
        print(f"{nom:26} {len(x) / SR:5.2f} s  {infos[nom]['lufs']:6.1f} LUFS")
    (out / "sons.json").write_text(json.dumps(infos, ensure_ascii=False), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
