#!/usr/bin/env python3
"""Les bandes son des intros selon la bible sonore (« Nef ») : l'animation du logo Crossfight UHC et la video de
presentation d'un personnage, montees avec les vrais enregistrements des banques (prive/banques/, jamais versionnees)
comme les bruitages des capacites (tools/atelier_sonore.py).

Ce module n'a pas de commande : tools/logo_son.py et tools/presentation_son.py l'appellent (leur mode par defaut quand
les banques sont la ; sans elles, ils gardent les sons libres d'OpenGameArt).

Les regles de la bible, tenues ici comme en jeu : tout est accorde en la (les impacts, le braam, la harpe, les cloches,
la nappe en la mineur) ; la signature est le sceau de la voie (la nappe tenue, ORGUE_GAIN sous le reste) ; le mixage
entier passe dans la chaine commune (ogive : passe-haut, creux a 320 Hz, brillance, grain doux, la nef de pierre a la
dose de la voie, volume du rang « ultime », limiteur), ici en stereo, les deux canaux traites ensemble.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np
from scipy import signal

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))


def _atelier():
    spec = importlib.util.spec_from_file_location("atelier_sonore", ROOT / "tools" / "atelier_sonore.py")
    m = importlib.util.module_from_spec(spec)
    sys.modules["atelier_sonore"] = m
    spec.loader.exec_module(m)
    return m


def disponible():
    """Vrai quand les banques de sons sont la (prive/banques/)."""
    return (ROOT / "prive" / "banques").is_dir() and any((ROOT / "prive" / "banques").iterdir())


at = None
bible = None
SR = 44100
LA_MINEUR = (0, 3, 5, 7, 10, 12, 15, 17, 19, 22, 24, 27)     # la pentatonique mineure, en demi-tons depuis la


def charger():
    global at, bible
    if at is None:
        at = _atelier()
        bible = at.bible
    return at


class Scene:
    """Une piste stereo a 44,1 kHz ou l'on pose des sons mono a leur place (de -1, gauche, a 1, droite)."""

    def __init__(self, duree):
        self.p = np.zeros((2, int(duree * SR)))

    def poser(self, x, t, gain=1.0, pan=0.0, pan_fin=None, crete=True):
        """Pose x, sa crete a l'instant t (ou son debut, crete=False) ; avec pan_fin, il glisse de pan a pan_fin."""
        i = int(round(t * SR)) - (at.crete(x) if crete else 0)
        if i < 0:
            x, i = x[-i:], 0
        x = x[:max(0, self.p.shape[1] - i)] * gain
        f = min(len(x), int(0.008 * SR))
        if f:
            x = x.copy()
            x[-f:] *= np.linspace(1, 0, f)
        pos = np.full(len(x), pan) if pan_fin is None else np.linspace(pan, pan_fin, len(x))
        a = (pos + 1) * np.pi / 4
        self.p[0, i:i + len(x)] += x * np.cos(a) * np.sqrt(2)
        self.p[1, i:i + len(x)] += x * np.sin(a) * np.sqrt(2)

    def baisser(self, debut, fin, niveau):
        """Baisse la piste a niveau entre debut et fin (s), avec des rampes de 80 ms : la voix passe devant."""
        g = np.ones(self.p.shape[1])
        g[max(0, int(debut * SR)):int(fin * SR)] = niveau
        r = int(0.08 * SR)
        self.p *= np.convolve(g, np.ones(r) / r, mode="same")

    def ogive(self, voie, rang="ultime"):
        """La chaine commune de la bible (bible_sonore.ogive), en stereo : les deux canaux recoivent les memes gains."""
        cible, envoi = bible.RANGS[rang]
        envoi *= bible.ESPACE[voie] * bible.NEF_DOSE
        x = self.p / (np.abs(self.p).max() + 1e-9)
        x = np.stack([bible.plateau_aigu(bible.biquad_pic(bible.filtre(c, "highpass", 40), 320, -2.5, 1.0), 6000, 2.0) for c in x])
        force, asym = bible.GRAIN
        if force:
            x = x / (np.abs(x).max() + 1e-9)
            x = np.tanh(force * (x + asym)) - np.tanh(force * asym)
            x = x / (np.abs(x).max() + 1e-9)
        if envoi:
            n = x.shape[1]
            mouille = np.stack([signal.fftconvolve(c, bible.NEF)[:n] for c in x])
            rms = lambda y: np.sqrt(np.mean(y ** 2)) + 1e-9
            x = x + envoi * mouille * (rms(x) / rms(mouille)) * 1.6
        x *= 10 ** ((cible - bible.mesure(x.mean(axis=0))) / 20)
        x = np.where(np.abs(x) > 0.75, np.sign(x) * (0.75 + 0.14 * np.tanh((np.abs(x) - 0.75) / 0.14)), x)
        self.p = x
        return self

    def wav(self, chemin, sr=48000, fondu=0.15):
        """Ecrit la piste en WAV stereo 16 bits a sr Hz, la fin eteinte sur fondu secondes."""
        from scipy.io import wavfile
        x = signal.resample_poly(self.p, sr, SR, axis=1) if sr != SR else self.p
        f = int(fondu * sr)
        x[:, -f:] *= np.linspace(1, 0, f)
        wavfile.write(chemin, sr, (np.clip(x, -1, 1).T * 32767).astype(np.int16))


def note(x, f_mesure, demi):
    """x transpose pour sonner demi demi-tons au-dessus du la (f_mesure : sa note d'origine, ramenee a un la)."""
    la = 55.0 * 2 ** round(np.log2(f_mesure / 55.0))
    return at.accorde(x, f_mesure, la * 2 ** (demi / 12))


def logo(la, total):
    """L'animation du logo (tools/logo_anime.py : la = ce module, pour ses instants). La piste, prete a ecrire.

    - chaque lettre de CROSSFIGHT : un verrou d'acier et une note de harpe, qui montent la gamme de la mineur, de
      gauche a droite ;
    - chaque barre : l'air aspire, puis le coup en la (son poids, l'acier sur la pierre), un braam en la ; la barre
      horizontale frappe plus fort, avec un coup de tonnerre, et lance le sceau de la Destruction ;
    - UHC qui tombe : un souffle, un coup sourd et la pierre ;
    - le reflet : une lame qu'on degaine, de gauche a droite, et les cloches en la ;
    - la disparition : l'air aspire a l'envers jusqu'a l'implosion (le coup en la, la roche), le fouet des barres qui se
      retirent, un souffle par lettre qui s'envole, et les cloches pour la derniere etincelle.
    """
    charger()
    piece, fondu, coupe, filtre, montee, accorde = at.piece, at.fondu, at.coupe, at.filtre, at.montee, at.accorde
    s = Scene(total)
    V, H, U, F = la.V, la.H, la.U, la.FIN
    harpe = piece(at.MARTH["harpe"], depuis_crete=True)
    verrou = piece(at.EPEE["verrou"], depuis_crete=True)
    for i in range(10):
        t0 = la.LETTRE0 + i * la.LETTRE_PAS + 0.08
        pan = -0.6 + 1.2 * i / 9
        s.poser(coupe(at.vitesse(verrou, 1.0 + 0.05 * i), 0.12), t0, 0.36, pan)
        s.poser(fondu(note(harpe, 440.0, LA_MINEUR[i] - 12), 0.5), t0, 0.32, pan, crete=False)
    coup = accorde(piece(at.SIGNAL["impact_la"], depuis_crete=True), 56.0, 55.0)
    braam = filtre(accorde(piece(at.SIGNAL["braam"], 0.0, 3.2), 130.0, 110.0), "lowpass", 4000)
    aspiration = piece(at.SIGNAL["aspiration"], 0.0, 0.42)[::-1]
    for t, force, pan in ((V, 0.8, 0.0), (H, 1.0, 0.0)):
        s.poser(montee(aspiration, 0.3), t - len(aspiration) / SR, 0.3 * force, crete=False)
        s.poser(fondu(piece(at.EPINE["ruee"]), 0.6), t - 0.03, 0.4 * force, -0.5 if t == H else 0.0, 0.5 if t == H else 0.0)
        s.poser(fondu(coup, 2.4), t, 1.0 * force)
        s.poser(fondu(piece(at.MARTH["coup_sourd"], depuis_crete=True), 1.4), t, 0.6 * force)
        s.poser(fondu(piece(at.MARTH["acier_pierre"], depuis_crete=True), 1.2), t, 0.55 * force)
        s.poser(fondu(montee(braam, 0.03), 2.4), t, 0.4 * force, crete=False)
    s.poser(fondu(filtre(piece(at.SIGNAL["tonnerre"], 1.0, 4.0), "highpass", 200), 2.2), H + 0.02, 0.4)
    s.poser(at.sceau("destruction"), H, 0.8 * 10 ** (bible.ORGUE_GAIN / 20), crete=False)
    # UHC tombe de la barre.
    s.poser(fondu(piece(at.EPEE["corde"]), 0.4), U - 0.06, 0.25)
    s.poser(fondu(piece(at.MARTH["coup_sourd"], depuis_crete=True), 1.0), U, 0.5)
    s.poser(fondu(piece(at.MARTH["roche_a"], depuis_crete=True), 0.8), U, 0.45)
    # Le reflet.
    r0, r1 = la.REFLET
    s.poser(fondu(piece(at.EPEE["degaine"], 4.1, 4.8), 0.7), (r0 + r1) / 2, 0.4, -0.7, 0.7)
    s.poser(fondu(piece(at.BYLETH["cloches"], 7.6, 9.2), 1.6), r0 + 0.2, 0.3, crete=False)
    # La disparition.
    s.poser(montee(piece(at.SIGNAL["aspiration"], 0.0, 0.9)[::-1], 0.6), F + 0.14 - 0.9, 0.5, crete=False)
    s.poser(fondu(accorde(piece(at.SIGNAL["impact_si"], 0.3, 4.0), 61.0, 55.0), 1.6), F + 0.14, 0.9)
    s.poser(fondu(piece(at.MARTH["roche_b"], depuis_crete=True), 0.8), F + 0.14, 0.5)
    s.poser(fondu(piece(at.EPINE["fouette"], 3.4, 4.9), 0.8), F + 0.24, 0.4)
    corde = piece(at.EPEE["corde"])
    for i in range(10):
        s.poser(fondu(at.vitesse(corde, 1.15 + 0.04 * i), 0.3), F + 0.2 + i * 0.026, 0.14, -0.6 + 1.2 * i / 9)
    s.poser(fondu(note(piece(at.BYLETH["cloches"], 7.6, 9.6), 440.0, 12), 1.0), F + 0.7, 0.4, crete=False)
    return s.ogive("destruction")


def presentation(X, lettres, duree, voie):
    """La video de presentation d'un personnage (tools/presentation_perso.py). X : l'explosion (s) ; lettres : les
    instants ou chaque lettre du nom se pose et sa place ; voie : la voie du personnage (son sceau, sa dose de nef).

    - tout du long, la nappe en la mineur du sceau, qui enfle jusqu'a l'explosion ;
    - il surgit du bas de l'ecran : une harpe qui monte avec lui et un souffle, un coup sourd quand il se pose ;
    - il reste blanc : l'air aspire jusqu'a l'explosion ;
    - l'explosion lui rend ses couleurs : le coup en la, un braam leger, les cloches, puis le sceau de sa voie ;
    - les signes de sa voie : des cloches de part et d'autre ; le cartouche : une lame qu'on degaine ; chaque lettre : un
      verrou d'acier et une note de harpe qui monte la gamme ; le surnom : les cloches ; le halo : la harpe, tres douce.
    """
    charger()
    piece, fondu, coupe, filtre, montee, accorde = at.piece, at.fondu, at.coupe, at.filtre, at.montee, at.accorde
    s = Scene(duree)
    nappe = piece(at.SOURCES["nappe"][0], 2.5, 2.5 + duree)
    t = np.arange(len(nappe)) / SR
    enfle = 0.45 + 0.55 * np.minimum(1, t / X) ** 2
    s.poser(nappe * enfle * np.minimum(1, t / 0.6) * np.minimum(1, (duree - t) / 1.2), 0.0, 0.22, crete=False)
    harpe = piece(at.MARTH["harpe"], depuis_crete=True)
    cloches = piece(at.BYLETH["cloches"], 7.6, 9.6)
    # Il surgit (0,3 a 1,2 s) et se pose.
    s.poser(fondu(harpe, 1.1), 0.25, 0.3, crete=False)
    s.poser(fondu(piece(at.SIGNAL["souffle"], 2.4, 5.6), 1.6), 1.2, 0.25)
    s.poser(fondu(piece(at.MARTH["coup_sourd"], depuis_crete=True), 1.0), 1.2, 0.4)
    s.poser(fondu(cloches, 1.0), 1.2, 0.2, crete=False)
    # Il reste blanc : l'air aspire jusqu'a l'explosion.
    aspiration = piece(at.SIGNAL["aspiration"], 0.0, min(0.9, X - 1.2))[::-1]
    s.poser(montee(aspiration, 0.3), X - len(aspiration) / SR, 0.4, crete=False)
    # L'explosion.
    s.poser(fondu(accorde(piece(at.SIGNAL["impact_la"], depuis_crete=True), 56.0, 55.0), 2.6), X, 1.0)
    s.poser(fondu(piece(at.MARTH["coup_sourd"], depuis_crete=True), 1.4), X, 0.5)
    s.poser(fondu(montee(filtre(accorde(piece(at.SIGNAL["braam"], 0.0, 3.2), 130.0, 110.0), "lowpass", 4000), 0.03), 2.4), X, 0.3, crete=False)
    s.poser(fondu(cloches, 1.8), X + 0.02, 0.45, crete=False)
    s.poser(at.sceau(voie), X, 10 ** (bible.ORGUE_GAIN / 20), crete=False)
    s.poser(fondu(note(harpe, 440.0, 0), 1.6), X + 0.35, 0.35, crete=False)
    # Les signes, le cartouche, les lettres, le surnom, le halo.
    for k, (dt, pan) in enumerate(((0.15, -0.5), (0.28, 0.5))):
        s.poser(fondu(note(cloches, 440.0, 7 + 5 * k), 0.8), X + dt, 0.22, pan, crete=False)
    s.poser(fondu(piece(at.EPEE["degaine"], 4.1, 4.8), 0.6), X + 0.2, 0.22, -0.4, 0.4)
    verrou = piece(at.EPEE["verrou"], depuis_crete=True)
    for n, (tl, pan) in enumerate(lettres):
        s.poser(coupe(at.vitesse(verrou, 1.0 + 0.05 * n), 0.1), tl, 0.12, pan)
        s.poser(fondu(note(harpe, 440.0, LA_MINEUR[n % len(LA_MINEUR)] - 12), 0.45), tl, 0.13, pan, crete=False)
    s.poser(fondu(note(cloches, 440.0, 12), 1.2), X + 1.05, 0.3, crete=False)
    s.poser(fondu(note(harpe, 440.0, 12), 1.8), X + 1.45, 0.16, crete=False)
    return s
