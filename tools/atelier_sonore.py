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
        python3 -I tools/atelier_sonore.py <dossier> --marth [--pack]
        Les sons de Marth : la Falchion refaite selon la bible (trois variantes : l'epee plantee dans la pierre, le soin
        de 3 s, le sceau de l'Harmonie). Avec --pack : ecrites dans le pack prive (ability/marth_falchion_<n>.ogg), et les
        exceptions (le Contre, le Coup Critique : les bruitages d'origine de Smash Bros) mises au volume de leur rang,
        rien d'autre ; leurs originaux sont gardes dans prive/sons/originaux.
        python3 -I tools/atelier_sonore.py <dossier> --corrin [--pack]
        Corrin : l'evolution de la Yato (passif, sans sceau), selon la voie choisie, Lumiere ou Tenebres (deux variantes
        chacune : ability/corrin_yato_<voie>_<n>.ogg), et l'envol de Sang Draconique (les ailes de dragon qui poussent,
        la bourrasque, les embruns, sur le sceau de la Destruction : ability/corrin_sang_<n>.ogg, qui remplace le
        bruitage de Smash), puis la fin du vol : les ailes qui se brisent en eau (ability/corrin_sang_brise_<n>.ogg),
        l'eau qui tombe avec Corrin (ability/corrin_sang_chute_<n>.ogg, joue tant qu'elle tombe) et l'atterrissage
        (ability/corrin_sang_eau_<n>.ogg, qui remplace celui de Smash). Les Vagues Bleues sont des exceptions : leur
        volume seulement.

        python3 -I tools/atelier_sonore.py <dossier> --ultime [--pack]
        Le signal commun a tous les ultimes (ability/ultime_<n>.ogg) : l'air aspire, un enorme impact en la, un braam
        et le sceau.
        python3 -I tools/atelier_sonore.py --voix-ultimes
        Les repliques des ultimes (et des ultimes en duo, Synergies, Bursts) avec une reverberation legere, dans le pack
        prive ; les originaux restent dans prive/sons/originaux/voice.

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


# --------------------------------------------------------------------------- les capacites

def piece(chemin, debut=0.0, fin=None, depuis_crete=False):
    """Un son de la banque (ou un passage) ; depuis_crete : coupe le silence avant son attaque."""
    x = lire_banque(chemin, debut, fin)
    if depuis_crete:
        e = np.abs(x)
        x = x[max(0, int(np.argmax(e > 0.05 * e.max())) - n_(0.004)):]
    return x


def accorde(x, f_mesure, f_cible):
    """Transpose x (lecture plus lente ou plus rapide) pour que sa note mesuree tombe sur f_cible."""
    return vitesse(x, f_cible / f_mesure)


def fondu(x, d):
    """Garde les d premieres secondes de x, avec une fin qui s'eteint sur le dernier tiers."""
    x = x[:n_(d)].copy()
    f = len(x) // 3
    x[-f:] *= np.linspace(1, 0, f) ** 1.5
    return x


S17, S18, S19, S20, S23, S24 = (f"sonniss_gdc{a}" for a in (2017, 2018, 2019, 2020, 2023, 2024))
MARTH = {
    "acier_pierre": f"{S24}/BluezoneCorp - Stone Impact/Bluezone_BC0297_stone_impact_steel_bar_01_010.flac",
    "marteau_pierre": f"{S24}/BluezoneCorp - Stone Impact/Bluezone_BC0297_stone_impact_hammer_015.flac",
    "roche_a": f"{S20}/PMSFX - Rocky Impacts/PM_RI_Source_53 Rocks Impact Hit Single Stone.flac",
    "roche_b": f"{S20}/PMSFX - Rocky Impacts/PM_RI_Source_92 Rocks Impact Hit Single Stone.flac",
    "coup_sourd": f"{S19}/Baxter Audio - IMPACT/10 Hit Deep Thud.flac",
    "anneau": f"{S19}/PMSFX - Industrial Terror/Metal_Ringout_DPA4060_10.flac",       # sonne vers 1610 Hz
    "harpe": f"{S18}/Sounds Visual - 50 Flat Design Sound Effects/33 FX3184 Ascending Harp Glissando.flac",  # en la
    "cloches": SOURCES["cloches"][0],
}


def falchion(variante):
    """La Falchion de Marth (actif, Harmonie) : il plante l'epee dans le sol (acier sur la pierre, la lame qui vibre)
    et se soigne 3 s immobile (une harpe qui monte, une cloche a chacun des six soins), sur le sceau de l'Harmonie."""
    roche, anneau_cible, depart_cloches = (("roche_a", 1760.0, 7.4), ("roche_b", 1318.5, 8.1),
                                           ("marteau_pierre", 1760.0, 9.0))[variante]
    p = piste(3.8)
    poser(p, piece(MARTH["acier_pierre"], depuis_crete=True), 0.0, 0.9)               # la lame entre dans la pierre
    poser(p, filtre(piece(MARTH[roche], depuis_crete=True), "lowpass", 3500), 0.004, 0.5)
    poser(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.9), 0.0, 0.45)      # le poids
    anneau = accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, anneau_cible)     # la lame qui vibre, en la (ou mi)
    poser(p, fondu(filtre(anneau, "highpass", 600), 1.6), 0.012, 0.3)
    poser(p, sceau("harmonie"), 0.1, 0.7 * 10 ** (bible.ORGUE_GAIN / 20))
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 2.2), 0.25, 0.4)            # le soin qui monte
    for k in range(6):                                                                   # les six soins (tous les 10 ticks)
        c = piece(MARTH["cloches"], depart_cloches + 0.37 * k, depart_cloches + 0.37 * k + 0.7)
        poser(p, fondu(c, 0.7), 0.5 + 0.5 * k, 0.26 - 0.01 * k)
    return p


def marth():
    """Les sons de Marth : la Falchion refaite selon la bible (trois variantes) ; le Contre et le Coup Critique sont
    des exceptions (les bruitages d'origine de Smash Bros), qui gardent leur son."""
    return {f"marth_falchion_{v + 1}": bible.ogive(falchion(v), "actif", "harmonie") for v in range(3)}


CORRIN = {
    "enclume": f"{S20}/Bluezone - Cinematic Metal Impacts/Bluezone_BC0258_cinematic_metal_anvil_impact_005.flac",
    "forge": f"{S17}/Mononeshot - MEDIEVAL, Smithy/MEDIEVAL, Smithy - 08 - Anvil hits - Tree hits.flac",
    "anneau": MARTH["anneau"],
    "harpe": MARTH["harpe"],
    "gliss": f"{S19}/The Chris Alan - Gliss Bliss/Bell Guitar Gliss Up 01.flac",                 # en la diese : -1 demi-ton
    "cloches": SOURCES["cloches"][0],
    "necromancien": f"{S19}/Rock The Speakerbox - Sorcery/SORCERY - DESIGNED - MAGIC BLACK Summon Necromancer.flac",
    "stinger": f"{S18}/Sir Bedlam Productions \u2013 Bedlam Stingers - Cinematic Horror Sound FX/Stinger-Low13.flac",
    "la1": f"{S19}/344 Audio - Low Frequency Elements/Analogue Synthesizer Filter Resonance Wave Unison A1.flac",  # 54,3 Hz
}


def yato(voie, variante):
    """L'evolution de la Yato de Corrin (passif, Destruction : pas de sceau) : un coup d'enclume, la lame qui sonne,
    puis la couleur de la voie choisie (Lumiere : une harpe et des cloches qui montent, en la ; Tenebres : la lame au
    triton, une invocation sombre et un grave)."""
    p = piste(2.6)
    poser(p, piece(CORRIN["enclume"], depuis_crete=True)[:n_(2.2)], 0.0, 0.8)
    forge = piece(CORRIN["forge"], depuis_crete=True)
    poser(p, fondu(forge[n_(0.6 * variante):], 0.9), 0.005, 0.45)
    cible = 1760.0 if voie == "lumiere" else 1244.5                     # la6, ou re diese6 (le triton)
    anneau = accorde(piece(CORRIN["anneau"], depuis_crete=True), 1610.0, cible * (1, 0.5)[variante])
    poser(p, fondu(filtre(anneau, "highpass", 400), 1.8), 0.01, 0.32)
    grave = fondu(accorde(piece(CORRIN["la1"], 3.0, 5.5), 54.3, 55.0), 1.6)
    poser(p, grave * (0.5 - 0.5 * np.cos(np.pi * np.minimum(1, t_(len(grave)) / 0.15))), 0.02, 0.35)
    if voie == "lumiere":
        poser(p, fondu(piece(CORRIN["harpe"], depuis_crete=True), 1.8), 0.08, 0.45)
        poser(p, fondu(accorde(piece(CORRIN["gliss"], depuis_crete=True), 466.2, 440.0), 1.4), 0.3, 0.3)
        poser(p, fondu(piece(CORRIN["cloches"], 7.6 + 0.4 * variante, 9.6 + 0.4 * variante), 1.8), 0.45, 0.22)
    else:
        poser(p, fondu(filtre(piece(CORRIN["necromancien"], 1.0, 2.8), "lowpass", 5000), 1.7), 0.05, 0.5)
        poser(p, fondu(piece(CORRIN["stinger"], 0.35 + 0.25 * variante, 2.4), 1.9), 0.0, 0.35)
    return p


S16, S26 = "sonniss_gdc2016", "sonniss_gdc2026"
AILES = {
    "battement": f"{S20}/David Dumais Audio - Weapon Sounds - Weapon Swings/MeleeSwingsPack_96khz_Stereo_LowSwings31.flac",
    "cuir": f"{S16}/SoundBits - Just Whoosh 3 _ Whoosh Essentials/Whoosh_Cloth_Leather_Fight_174.flac",
    "toile": f"{S26}/Epic Stock Media - Fantasy Game 2 - Sound Kit for Enchanted Realms/"
             "CLOTHFlp_Action Inventory Open Flip Cloth Canvas Bag Slide Light 02_ESM_FG2.flac",
    "coup_sourd": MARTH["coup_sourd"],
    "bourrasque": f"{S24}/Rescopic Sound - Distinct Whooshes/WHSH_Airy-Whoosh Wind Gust 11_RSCPC_DW.flac",
    "eau": f"{S20}/David Dumais Audio - Water Magic 1/Magic_Spells_CastLong_Water_General05.flac",
    # la pousse des ailes : la matiere qui grossit, la chair qui se tend, la peau percee, les os qui se construisent
    "matiere": f"{S18}/Gamemaster Audio - Magic and Spell Sounds/casting_charge_matter_grow_04.flac",
    "houle": f"{S18}/3maze - Rise & Swell/swell_mixed_002.flac",
    "chair": f"{S18}/Articulated Sounds - Bones & Blood - Gore Elements/GORE Squeeze flesh with squealing air pressure.flac",
    "dechirure": f"{S19}/Sound Spark LLC \u2013 Gore/Attack_Gore_Flesh_Rip_01.flac",
    "os_tension": f"{S18}/Articulated Sounds - Bones & Blood - Gore Elements/GORE Crack bones crush and break with tension.flac",
    "os_pointe": f"{S18}/Jeffrey Mengyan \u2013 Vegetable Carnage/Vegetable Carnage, Apple, Rip, Snap, Dry, Medium Long.flac",
    "os_croissance": f"{S24}/Justsoundeffects - Gore Mini Pack/GOREBone_Bone Breaks Celery 01_JSE_GMP.flac",
    "membrane": f"{S17}/Double Trouble Audio - Medieval Armor and Impacts/LeatherArmor_Rustle_03.flac",
}


def crete(x):
    """L'instant (en echantillons) ou l'enveloppe de x est la plus forte (lissee sur 20 ms)."""
    e = np.convolve(np.abs(x), np.ones(n_(0.02)) / n_(0.02), mode="same")
    return int(np.argmax(e))


def poser_crete(p, x, t, g):
    """Pose x de facon que sa crete tombe a l'instant t (s)."""
    debut = t - crete(x) / SR
    if debut < 0:
        x, debut = x[n_(-debut):], 0.0
    poser(p, x, debut, g)


def coupe(x, apres):
    """Garde x jusqu'a apres secondes passe sa crete, avec une chute rapide : un battement net, qui ne traine pas sur
    le suivant."""
    c = crete(x)
    x = x[:c + n_(apres)].copy()
    f = len(x) - c - n_(0.04)
    if f > 0:
        x[-f:] *= np.linspace(1, 0, f) ** 2
    return x


def battement(p, t, force, lent, premier=False):
    """Un battement d'ailes de dragon dont la crete tombe a t : la grande aile qui fend l'air (un elan grave, ralenti
    d'autant que lent < 1), le cuir de la membrane, la toile qui claque quand l'aile prend l'air, et le poids."""
    elan = filtre(filtre(vitesse(piece(AILES["battement"], depuis_crete=True), lent), "lowpass", 2500), "highpass", 90)
    poser_crete(p, coupe(elan, 0.3), t, 1.0 * force)
    cuir = filtre(vitesse(piece(AILES["cuir"], depuis_crete=True), lent * 1.08), "lowpass", 5000)
    poser_crete(p, coupe(cuir, 0.25), t, 0.75 * force)
    poser_crete(p, coupe(vitesse(piece(AILES["toile"], depuis_crete=True), 0.8), 0.15), t + 0.02, 0.45 * force)
    poser_crete(p, fondu(piece(AILES["coup_sourd"], depuis_crete=True), 0.5 if premier else 0.3), t,
                (0.5 if premier else 0.2) * force)


def montee(x, d):
    """x avec une entree progressive sur d secondes (en cosinus)."""
    x = x.copy()
    f = min(len(x), n_(d))
    x[:f] *= 0.5 - 0.5 * np.cos(np.pi * np.linspace(0, 1, f))
    return x


POUSSE = 1.26      # la duree de la pousse des ailes, avant le premier battement


def pousse(p, variante):
    """Les ailes qui poussent (0 a POUSSE s) : quelque chose grossit sous la peau, peu a peu (une houle et la matiere qui
    enfle, la chair qui se tend), la peau est percee deux fois (une aile, puis l'autre : la dechirure et la pointe de
    l'os), puis les os se construisent en craquant de plus en plus vite et la membrane se deplie."""
    houle = filtre(vitesse(piece(AILES["houle"], 0.0, 2.4), 1.8), "lowpass", 2500)
    poser(p, fondu(montee(houle, 1.0), 1.5), 0.0, 0.2)
    matiere = filtre(vitesse(piece(AILES["matiere"]), 0.7), "lowpass", 4000)
    poser(p, montee(matiere, 0.9)[-n_(POUSSE - 0.05):], 0.05, 0.2)                       # qui enfle jusqu'a l'envol
    chair = filtre(vitesse(piece(AILES["chair"], 1.0 + 0.6 * variante, 2.4 + 0.6 * variante), 0.8), "lowpass", 5000)
    poser(p, fondu(montee(chair, 0.5), 1.2), 0.05, 0.18)                                    # la chair qui se tend
    percees = (0.5, 0.72) if variante == 0 else (0.46, 0.64)
    dechirure = filtre(piece(AILES["dechirure"], 0.0, 0.7), "lowpass", 7000)
    poser_crete(p, fondu(dechirure, 0.7), percees[0], 0.55)                                # la peau percee : une aile
    poser_crete(p, coupe(filtre(piece(AILES["os_tension"], 0.9, 1.3), "lowpass", 6000), 0.12), percees[0] + 0.01, 0.5)
    poser_crete(p, fondu(vitesse(dechirure, 0.9), 0.6), percees[1], 0.45)                  # puis l'autre
    poser_crete(p, coupe(piece(AILES["os_pointe"], 1.7, 2.2), 0.1), percees[1] + 0.01, 0.45)
    croissance = vitesse(piece(AILES["os_croissance"], 0.2 + 0.1 * variante, 1.45), 0.88)    # les os qui s'allongent
    poser_crete(p, fondu(montee(croissance, 0.6), len(croissance) / SR), POUSSE - 0.1, 0.38)
    membrane = filtre(vitesse(piece(AILES["membrane"], depuis_crete=True), 0.65), "lowpass", 5000)
    poser_crete(p, montee(coupe(membrane, 0.15), 0.4), POUSSE - 0.04, 0.42)                 # la membrane qui se deplie


def envol(variante):
    """Sang Draconique (actif, Destruction) : les ailes de dragon poussent, percent la peau et se construisent, puis
    battent et portent Corrin vers le ciel (trois battements qui s'allegent, le premier le plus lourd), avec la
    bourrasque qui monte et les embruns, sur le sceau de la Destruction (qui entre avec l'envol)."""
    p = piste(POUSSE + 2.9)
    ailes = piste(POUSSE + 0.6)
    pousse(ailes, variante)
    poser(p, ailes, 0.0, 2.0)
    cretes, lents = ((0.24, 0.8, 1.3), (0.66, 0.7, 0.76)) if variante == 0 else ((0.24, 0.74, 1.2), (0.62, 0.68, 0.74))
    for k, (t, lent) in enumerate(zip(cretes, lents)):
        battement(p, POUSSE + t, (1.0, 0.82, 0.62)[k], lent, premier=(k == 0))
    vent = piece(AILES["bourrasque"], 0.3 + 0.4 * variante, 3.0 + 0.4 * variante)
    poser(p, fondu(vent, 2.4), POUSSE + 0.4, 0.25)                                          # l'air qui porte
    poser(p, fondu(filtre(piece(AILES["eau"], 0.1 + 0.6 * variante, 2.2 + 0.6 * variante), "highpass", 800), 1.7),
          POUSSE + 0.18, 0.22)                                                              # les embruns du decollage
    # Le sceau accompagne l'envol (et non la pousse, qu'il couvrirait) : il entre juste avant le premier battement.
    poser(p, sceau("destruction"), POUSSE - 0.25, 0.7 * 10 ** (bible.ORGUE_GAIN / 20))
    return p


EAU = {
    "jet": f"{S18}/Gamemaster Audio - Magic and Spell Sounds/water_blast_projectile_spell_03.flac",
    "impact": f"{S20}/David Dumais Audio - Water Magic 1/Magic_Spells_Impact_Water_Low23.flac",
    "plongeon": f"{S26}/Epic Stock Media - Elemental Mutation Whooshes and Impacts/"
                "WATRImpt_Impact Water Deep Submerge Bubble Drown Ship Hit 05_ESM_EMWI.flac",
    "liquide": f"{S26}/344 Audio - Elemental Palette Designed Vol. 1/"
               "WATRMisc_Water, Liquid Impact, Bubble, Sci Fi, Hit 04_344 Audio_Elemental Palette Designed Vol 1.flac",
    "glace_eau": f"{S23}/BluezoneCorp - Ice Cracking/Bluezone_BC0278_ice_crack_break_water_032.flac",
    "lac": f"{S23}/Pole Position Production - The Frozen Lake/"
           "Ice - HIT - Frozen Lake Surface - Impact - Break Through to Water - Wide AB - MKH8060.flac",
    "versee": f"{S26}/Ivo Vicic - Campfire - Bonfire FX/42 Campfire, Putting Out Fire, Water from Bottle, Variation, Close.flac",
    "eclats": f"{S17}/Double Trouble Audio - Shards/SHARDS [LD Mono] 02 - Impact, Glass, Shatter, Small.flac",
    "flot": AILES["eau"],
}


def glisse(x, de, a):
    """x dont la hauteur glisse de de a a (rapports de vitesse de lecture) : une masse qui tombe s'assombrit."""
    n = len(x)
    pas = np.linspace(de, a, int(n / ((de + a) / 2)))
    pos = np.cumsum(pas) - pas[0]
    pos = pos[pos < n - 1]
    return np.interp(pos, np.arange(n), x)


def brise(variante):
    """La fin du vol : les ailes se brisent en eau (actif, Destruction, sans sceau). Elles se gorgent d'eau et se
    tendent (un craquement de glace), puis eclatent a 0,15 s (les eclats de la membrane, un jet d'eau, la masse
    liquide), et l'eau ruisselle."""
    p = piste(1.8)
    k = (1.0, 0.92)[variante]
    poser_crete(p, coupe(filtre(piece(EAU["glace_eau"], 1.2 + 0.05 * variante, 2.6), "lowpass", 9000), 0.5), 0.15, 0.55)
    poser_crete(p, fondu(filtre(piece(EAU["eclats"], 0.0, 1.2), "highpass", 1800), 0.9), 0.15, 0.3)
    poser_crete(p, fondu(vitesse(piece(EAU["jet"]), k), 1.1), 0.16, 0.8)
    poser_crete(p, fondu(vitesse(piece(EAU["impact"]), k), 1.4), 0.17, 0.6)
    poser_crete(p, fondu(piece(EAU["liquide"]), 1.0), 0.2, 0.35)
    poser(p, fondu(montee(filtre(piece(EAU["versee"], 2.0 + 3.0 * variante, 3.4 + 3.0 * variante), "highpass", 300),
                         0.2), 1.3), 0.35, 0.3)                                            # l'eau qui ruisselle
    return p


def chute(variante):
    """L'eau tombe avec Corrin vers le sol (passif : un fond, joue tant qu'elle tombe, arrete a l'atterrissage) : la
    masse d'eau qui file en s'assombrissant, l'eau qui coule et l'air qui siffle vers le bas."""
    p = piste(3.4)
    flot = glisse(piece(EAU["flot"], 0.5 + 0.4 * variante, 4.3 + 0.4 * variante), 1.0, 0.82)
    poser(p, fondu(montee(flot, 0.15), 3.3), 0.0, 0.6)
    versee = filtre(piece(EAU["versee"], 5.0 + 4.0 * variante, 8.6 + 4.0 * variante), "highpass", 300)
    poser(p, fondu(montee(versee, 0.2), 3.3), 0.0, 0.4)
    air = glisse(piece(AILES["bourrasque"], 1.0, 4.6), 1.05, 0.8)
    poser(p, fondu(montee(filtre(air, "lowpass", 3000), 0.4), 3.3), 0.05, 0.35)
    return p


def atterrissage(variante):
    """L'eau s'ecrase au sol avec Corrin (actif, Destruction, sans sceau) : la masse d'eau qui frappe et s'enfonce,
    la nappe qui eclate, le poids de Corrin, puis l'eau qui s'etale (le carre d'eau)."""
    p = piste(2.2)
    k = (1.0, 0.9)[variante]
    poser_crete(p, fondu(vitesse(piece(EAU["plongeon"]), k), 1.8), 0.05, 0.9)
    poser_crete(p, fondu(filtre(piece(EAU["lac"], 0.0, 2.2), "lowpass", 8000), 1.6), 0.06, 0.6)
    poser_crete(p, fondu(vitesse(piece(EAU["impact"]), 0.85 * k), 1.6), 0.05, 0.5)
    poser_crete(p, fondu(piece(AILES["coup_sourd"], depuis_crete=True), 0.5), 0.05, 0.5)
    poser(p, fondu(montee(piece(EAU["flot"], 2.2 + 0.5 * variante, 4.2 + 0.5 * variante), 0.2), 1.8), 0.2, 0.3)
    return p


VAGUE = {
    "levee": f"{S19}/BlueZone - Lake Wave Sound Effects/Bluezone_BC0252_isolated_lake_wave_01_01.flac",
    "fracas_lac": f"{S19}/BlueZone - Lake Wave Sound Effects/Bluezone_BC0252_isolated_lake_wave_02_04.flac",
    "lac_court": f"{S19}/BlueZone - Lake Wave Sound Effects/Bluezone_BC0252_isolated_lake_wave_short_06.flac",
    "deferlante": f"{S20}/Sound Spark LLC - Ocean Ambience 1 Caves, Crevices and Waves/Ocean_Wave_Crash_Distant_Obstructed_04.flac",
    "rocher": f"{S20}/Sound Spark LLC - Ocean Ambience 1 Caves, Crevices and Waves/Ocean_Transient_Coquina_Rock_Splash_Low_Noise_06.flac",
    "falaise": f"{S20}/justsoundeffects - Ocean Waves/JSE_Ocean Waves Strong Cliff_09.flac",
    "eclabousse": f"{S20}/Bluezone - Splash/Bluezone_BC0256_water_splash_008.flac",
    "gerbe": f"{S20}/Articulated Sounds - Magic Elements vol.2/LIQUID HIT Lake, Branch, Splash, Lake, Seaweed in Water, Small, CU 04.flac",
    "ecume": f"{S20}/Articulated Sounds - Magic Elements vol.2/CHEMICAL ACID Sizzle, Burn, Short 02.flac",
    "scintille": f"{S20}/Articulated Sounds - Magic Elements vol.2/"
                 "MAGIC GENERIC Texture, Shimmer, Processed Glass, Reversed Layer, Disturbing, High.flac",
    "fracas": f"{S20}/Soundholder - Abstract Aqua/Designed 055 Hydrophone Water Splash And Flow.flac",
    "sort": f"{S23}/Rogue Waves - Druid Magic/MAGElem_Water Spell Splash Attack Medium 2_RogueWaves_DruidMagic.flac",
    "large": f"{S24}/Nick McMahan - Cascadia Shore Waves/"
             "WATRSurf_Ocean Hydrophone In Sand Large Near Single 01 _Cascadia Shore Waves.flac",
}


def vague(variante):
    """Les Vagues Bleues (ultime, Destruction) : une vraie vague d'eau magique, jouee sur la crete qui avance (4 s,
    10 blocs/s). Elle se leve des mains de Corrin (une vague isolee et un sort d'eau), roule (la houle d'une grande
    vague du Pacifique, une vague qui deferle, le ressac sur une falaise, un scintillement magique et des cloches en
    la), eclabousse ce qu'elle traverse, puis s'ecrase a 3,9 s et l'ecume gresille."""
    p = piste(5.2)
    d = 0.4 * variante
    poser(p, fondu(montee(filtre(piece(VAGUE["large"], 14.6 + d, 19.8 + d), "highpass", 40), 0.5), 4.1), 0.0, 0.55)
    poser(p, fondu(montee(piece(VAGUE["deferlante"], 0.8 + d, 5.6 + d), 0.4), 4.0), 0.1, 0.5)
    poser(p, fondu(montee(filtre(piece(VAGUE["falaise"], 104.7 - 30 * variante, 109.5 - 30 * variante), "lowpass", 9000),
                          0.6), 4.2), 0.2, 0.35)
    poser_crete(p, fondu(piece(VAGUE["levee"], 0.0, 2.2), 1.6), 0.6, 0.6)            # la vague se leve
    poser_crete(p, fondu(piece(VAGUE["sort"]), 2.0), 0.55, 0.45)                       # l'eau magique
    scintille = filtre(piece(VAGUE["scintille"], 1.0 + 3 * variante, 5.8 + 3 * variante), "highpass", 1500)
    poser(p, fondu(montee(scintille, 0.6), 4.4), 0.2, 0.25)
    for k, t in enumerate((0.6, 1.8, 3.0)):                                            # des eclats de cloche, en la
        c = piece(SOURCES["cloches"][0], 7.6 + 0.4 * ((k + variante) % 3), 9.0 + 0.4 * ((k + variante) % 3))
        poser(p, fondu(c, 1.3), t, 0.15)
    gerbes = (("eclabousse", 1.4, 0.35), ("lac_court", 2.5, 0.4), ("rocher", 2.2, 0.4), ("gerbe", 3.1, 0.35))
    for nom, t, g in gerbes:                                                           # ce qu'elle traverse
        poser_crete(p, fondu(piece(VAGUE[nom]), 1.4), t + 0.15 * variante * (nom == "rocher"), g)
    poser_crete(p, fondu(piece(VAGUE["fracas_lac"]), 1.6), 3.9, 1.0)                   # elle s'ecrase
    poser(p, fondu(filtre(piece(VAGUE["fracas"], 0.0, 2.0), "lowpass", 6000), 1.3), 3.8, 1.0)
    poser_crete(p, fondu(piece(AILES["coup_sourd"], depuis_crete=True), 0.6), 3.9, 0.45)   # son poids
    poser(p, fondu(montee(filtre(piece(VAGUE["ecume"]), "lowpass", 6000), 0.15), 1.1), 4.0, 0.25)
    return p


def corrin():
    """Les sons de Corrin : l'evolution de la Yato, selon la voie choisie (deux variantes chacune), et Sang Draconique
    en entier (deux variantes de chaque moment) : la pousse des ailes et l'envol, les ailes qui se brisent en eau a
    la fin du vol, l'eau qui tombe avec Corrin, l'atterrissage. Les Vagues Bleues sont une exception (leurs
    bruitages d'origine)."""
    sons = {f"corrin_yato_{voie}_{v + 1}": bible.ogive(yato(voie, v), "passif", "destruction")
            for voie in ("lumiere", "tenebres") for v in range(2)}
    for v in range(2):
        sons[f"corrin_sang_{v + 1}"] = bible.ogive(envol(v), "actif", "destruction")
        sons[f"corrin_sang_brise_{v + 1}"] = bible.ogive(brise(v), "actif", "destruction")
        sons[f"corrin_sang_chute_{v + 1}"] = bible.ogive(chute(v), "passif", "destruction")
        sons[f"corrin_sang_eau_{v + 1}"] = bible.ogive(atterrissage(v), "actif", "destruction")
    sons.update(segments_vague(bible.ogive(vague(0), "ultime", "destruction")))
    return sons


SEGMENTS_VAGUE = (0.0, 1.0, 2.0, 3.0)    # les debuts des segments de la vague (s) : un par seconde, 10 blocs de crete
FONDU_VAGUE = 0.3                         # le fondu enchaine entre deux segments (s), centre sur la limite


def segments_vague(x):
    """La vague en quatre segments (ability/corrin_vague_a.ogg ... _d.ogg), joues chacun la ou est la crete quand il
    commence (Corrin.java) : le son avance avec elle. Ils se chevauchent de FONDU_VAGUE autour de chaque limite, en
    fondus a puissance constante ; le dernier garde le fracas et l'ecume jusqu'au bout."""
    out, f = {}, n_(FONDU_VAGUE)
    for k, t0 in enumerate(SEGMENTS_VAGUE):
        debut = max(0, n_(t0 - FONDU_VAGUE / 2)) if k else 0
        fin = n_(SEGMENTS_VAGUE[k + 1] + FONDU_VAGUE / 2) if k + 1 < len(SEGMENTS_VAGUE) else len(x)
        s = x[debut:fin].copy()
        if k:
            s[:f] *= np.sin(np.linspace(0, np.pi / 2, f))
        if k + 1 < len(SEGMENTS_VAGUE):
            s[-f:] *= np.cos(np.linspace(0, np.pi / 2, f))
        out["corrin_vague_" + "abcd"[k]] = s
    return out


SIGNAL = {
    "souffle": f"{S23}/CB Sound Design - Whoosh And Push/W_a_P_Cinematic_Whoosh_Hit_8.flac",
    "impact_la": f"{S23}/344 Audio - Epic Impacts Vol. 1/Impact 038.flac",                  # la1 + 31 centiemes
    "impact_si": f"{S23}/344 Audio - Geophonic Design Vol. 2/DSGNBoom_Cinematic Hit 2_344 Audio_Geophonic Design Vol 2.flac",
    "aspiration": f"{S23}/344 Audio - Epic Impacts Vol. 1/Impact 045.flac",
    "tonnerre": f"{S23}/InspectorJ - Essentials 01 Thunder/THUN_InsJ_Thunder_Extremely-Close_03.flac",
    "braam": f"{S23}/344 Audio - Intense Trailer Elements/DSGNBram_Braam Dystopian C_344 Audio_Intense Trailer Elements.flac",
}


def signal_ultime(variante):
    """Le signal commun a tous les ultimes (et aux Synergies, ultimes en duo, Bursts) : l'air aspire, puis a 0,45 s un
    enorme impact en la (le coup, son poids, un coup de tonnerre), un braam en la et le sceau, qui resonnent. Joue la
    ou l'ultime est lance, entendu a 50 blocs (la meme portee que l'annonce de l'ultime)."""
    p = piste(3.6)
    t = 0.45
    poser_crete(p, fondu(piece(SIGNAL["souffle"], 2.4, 5.6), 2.4), t, 0.5)               # l'air aspire...
    aspiration = piece(SIGNAL["aspiration"], 0.0, 0.42)[::-1]
    poser(p, montee(aspiration, 0.3), t - len(aspiration) / SR, 0.35)
    if variante == 0:                                                                   # ...le coup, en la
        coup = accorde(piece(SIGNAL["impact_la"], depuis_crete=True), 56.0, 55.0)
    else:
        coup = accorde(piece(SIGNAL["impact_si"], 0.3, 4.0), 61.0, 55.0)
    poser_crete(p, fondu(coup, 3.0), t, 1.0)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 1.6), t, 0.6)    # son poids
    poser_crete(p, fondu(filtre(piece(SIGNAL["tonnerre"], 1.0 + 0.4 * variante, 4.0), "highpass", 200), 2.4), t + 0.02, 0.45)
    braam = accorde(piece(SIGNAL["braam"], 0.0, 3.2), 130.0, 110.0)                     # do3 -> la2
    poser(p, fondu(montee(filtre(braam, "lowpass", 4000), 0.03), 2.8), t, 0.55)
    poser(p, sceau("destruction"), t, 0.8 * 10 ** (bible.ORGUE_GAIN / 20))
    grave = fondu(accorde(piece(CORRIN["la1"], 3.0, 5.5), 54.3, 55.0), 2.2)
    poser(p, grave * (0.5 - 0.5 * np.cos(np.pi * np.minimum(1, t_(len(grave)) / 0.05))), t, 0.4)
    return p


def signaux():
    """Le signal des ultimes, deux variantes : ability/ultime_<n>.ogg."""
    return {f"ultime_{v + 1}": bible.ogive(signal_ultime(v), "ultime", "destruction") for v in range(2)}


PACK_PRIVE = ROOT / "resourcepack-prive" / "assets" / "crossfight" / "sounds" / "ability"
ORIGINAUX = ROOT / "prive" / "sons" / "originaux"
# Les exceptions de Marth (les bruitages d'origine de Smash Bros) : seulement le volume de leur rang.
EXCEPTIONS_MARTH = {"marth_contre": "actif", "marth_contre_hit_1": "actif", "marth_contre_hit_2": "actif",
                    "marth_ult_eclat": "ultime", "marth_ult_charge": "ultime", "marth_ult_hit": "ultime"}

EXCEPTIONS_CORRIN = {"corrin_ult": "ultime", "corrin_ult_dragon": "ultime"}
PERSOS = {"marth": (lambda: marth(), EXCEPTIONS_MARTH), "corrin": (lambda: corrin(), EXCEPTIONS_CORRIN),
          "ultime": (lambda: signaux(), {})}

def exporter(sons):
    """Ecrit chaque son dans le pack prive (ability/<nom>.ogg : mono, 44,1 kHz, Vorbis), sans toucher a son volume."""
    PACK_PRIVE.mkdir(parents=True, exist_ok=True)
    ORIGINAUX.mkdir(parents=True, exist_ok=True)
    for nom, x in sons.items():
        # Des variantes (<cle>_<n>) remplacent un son unique <cle>.ogg (un bruitage d'origine refait) : l'original est
        # garde dans prive/sons/originaux, puis retire du pack (sinon il serait tire au sort avec elles).
        base = nom.rsplit("_", 1)[0] if nom.rsplit("_", 1)[-1].isdigit() else None
        if base and (PACK_PRIVE / f"{base}.ogg").exists():
            if not (ORIGINAUX / f"{base}.ogg").exists():
                (ORIGINAUX / f"{base}.ogg").write_bytes((PACK_PRIVE / f"{base}.ogg").read_bytes())
            (PACK_PRIVE / f"{base}.ogg").unlink()
            print(f"pack : ability/{base}.ogg remplace (original dans prive/sons/originaux)")
        pcm = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
        subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1",
                        "-i", "-", "-c:a", "libvorbis", "-q:a", "5", str(PACK_PRIVE / f"{nom}.ogg")], input=pcm, check=True)
        print(f"pack : ability/{nom}.ogg")


def au_rang(exceptions):
    """Met les exceptions au volume de leur rang (la crete du volume percu sur 400 ms, comme la chaine commune), et rien
    d'autre. L'original est garde une fois pour toutes dans prive/sons/originaux : le gain part toujours de lui."""
    ORIGINAUX.mkdir(parents=True, exist_ok=True)
    for nom, rang in exceptions.items():
        fichier, origine = PACK_PRIVE / f"{nom}.ogg", ORIGINAUX / f"{nom}.ogg"
        if not origine.exists():
            origine.write_bytes(fichier.read_bytes())
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(origine), "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"],
                             capture_output=True, check=True).stdout
        x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
        avant = bible.mesure(x)
        x = x * 10 ** ((bible.RANGS[rang][0] - avant) / 20)
        x = np.where(np.abs(x) > 0.89, np.sign(x) * (0.89 + 0.1 * np.tanh((np.abs(x) - 0.89) / 0.1)), x)
        exporter({nom: x})
        print(f"{nom:20s} {rang:6s} {avant:6.1f} -> {bible.mesure(x):6.1f} LUFS")


VOIX_PACK = PACK_PRIVE.parent / "voice"
# Les repliques dites pendant un ultime sans en porter l'id, et celles des ultimes en duo (RWBY : l'appel et la
# reponse par le nom ; Synergies) et des Bursts.
VOIX_ULTIMES_EN_PLUS = ("blake_ult_bond", "byleth_ult_cri", "livai_ult_fonce", "takumi_ult_tir", "weiss_ult_invoque")
VOIX_ULTIMES_MOTIFS = (r"(ruby|weiss|blake|yang)_(duo|nom)_(ruby|weiss|blake|yang)", r"syn_.+", r".+_burst(_.+)?")
NEF_VOIX = 0.25           # la reverberation des voix d'ultime : la nef de la bible, 12 dB sous la voix (legere)


def ids_ultimes():
    """Les id des ultimes, lus dans le code du plugin (les classes qui etendent UltimateAbility)."""
    import re
    ids = set()
    for f in (ROOT / "src" / "main" / "java").rglob("*.java"):
        texte = f.read_text(encoding="utf-8", errors="replace")
        for m in re.finditer(r"extends\s+UltimateAbility[^{]*\{", texte):
            s = re.search(r'super\(\s*"([a-z0-9_]+)"', texte[m.end():m.end() + 3000])
            if s:
                ids.add(s.group(1))
    return ids


def voix_ultimes():
    """Les repliques des ultimes, avec une reverberation legere : la nef de la bible (2,4 s, reflexions precoces puis
    une queue sombre), 25 ms apres la voix, filtree a 5 kHz, 12 dB sous elle ; la queue est coupee 0,8 s apres la
    voix, et la replique garde son volume (la crete du volume percu, mesuree avant et apres). L'original est garde une
    fois pour toutes dans prive/sons/originaux/voice : l'effet part toujours de lui."""
    import re
    from scipy import signal as sig
    cles = ids_ultimes() | set(VOIX_ULTIMES_EN_PLUS)
    origines = ORIGINAUX / "voice"
    origines.mkdir(parents=True, exist_ok=True)
    faits = 0
    for f in sorted(VOIX_PACK.glob("*.ogg")):
        cle = re.sub(r"_\d+$", "", f.stem)
        if cle not in cles and not any(re.fullmatch(m, cle) for m in VOIX_ULTIMES_MOTIFS):
            continue
        origine = origines / f.name
        if not origine.exists():
            origine.write_bytes(f.read_bytes())
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(origine), "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"],
                             capture_output=True, check=True).stdout
        x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
        avant = bible.mesure(x)
        sec = np.concatenate([x, np.zeros(n_(0.8))])
        mouille = filtre(sig.fftconvolve(np.concatenate([np.zeros(n_(0.025)), x]), bible.NEF)[:len(sec)], "lowpass", 5000)
        y = sec + NEF_VOIX * mouille * np.sqrt(np.mean(x ** 2)) / (np.sqrt(np.mean(mouille ** 2)) + 1e-12)
        fin = n_(0.5)
        y[-fin:] *= np.linspace(1, 0, fin) ** 1.5
        y *= 10 ** ((avant - bible.mesure(y)) / 20)
        y = np.where(np.abs(y) > 0.95, np.sign(y) * (0.95 + 0.04 * np.tanh((np.abs(y) - 0.95) / 0.04)), y)
        pcm = (np.clip(y, -1, 1) * 32767).astype("<i2").tobytes()
        subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1",
                        "-i", "-", "-c:a", "libvorbis", "-q:a", "5", "-metadata", "CROSSFIGHT_QUEUE=800", str(f)],
                       input=pcm, check=True)
        faits += 1
        print(f"voix : {f.name:32s} {len(x) / SR:5.2f} s -> {len(y) / SR:5.2f} s, {avant:6.1f} LUFS")
    print(f"{faits} repliques d'ultime reverberees")
    return faits


def main():
    if len(sys.argv) > 1 and sys.argv[1] == "--voix-ultimes":
        voix_ultimes()
        return 0
    perso = sys.argv[2][2:] if len(sys.argv) > 2 else ""
    if len(sys.argv) < 3 or (sys.argv[2] != "--sceaux" and perso not in PERSOS):
        print(__doc__)
        return 1
    if perso in PERSOS:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        import json
        infos = json.loads((out / "sons.json").read_text(encoding="utf-8")) if (out / "sons.json").exists() else {}
        recette, exceptions = PERSOS[perso]
        sons = recette()
        if "--pack" in sys.argv:
            exporter(sons)
            au_rang(exceptions)
        return bible.ecrire(out, sons, infos)
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    infos = {}
    if (out / "sons.json").exists():
        import json
        infos = json.loads((out / "sons.json").read_text(encoding="utf-8"))
    return bible.ecrire(out, sceaux(), infos)


if __name__ == "__main__":
    sys.exit(main())
