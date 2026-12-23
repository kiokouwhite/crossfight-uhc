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
        python3 -I tools/atelier_sonore.py <dossier> --unordinary [--pack]
        python3 -I tools/atelier_sonore.py <dossier> --bloody_snow [--pack]
        Les licences unOrdinary (les epees d'Aura dans les deux voies, John, Arlo, Remi, Seraphina) et Bloody Snow (Netsu,
        Kaze, Hannah, Eirika, leurs six Synergies), comme les autres licences refaites (--snk, --valorant...).
        python3 -I tools/atelier_sonore.py <dossier> --yuki [--pack]
        Yuki (la solitaire de l'univers de Bloody Snow) ; son Bleeding Snow remplace celui de tools/son_bleeding_snow.py.
        python3 -I tools/atelier_sonore.py <dossier> --earth_delta [--pack]
        Earth Delta : la licence (mutation, Explosion), Kishi, Kura, Taka et Hano (un son par tome actif).
        python3 -I tools/atelier_sonore.py <dossier> --gunvolt [--pack]
        Armed Blue Gunvolt : la zone electrique commune, Gunvolt, Acura (ses Ex-Weapons), Kirin, Asimov, six Synergies.
        python3 -I tools/atelier_sonore.py <dossier> --shojas_memories [--pack]
        Shoja's Memories : Hiro (le feu), Pinkou (les plantes), Aida (l'eau), Crystal (le cristal), six Synergies.
        python3 -I tools/atelier_sonore.py <dossier> --solos [--pack]
        Les solitaires : le Drifter (pistolets, Hard Light, Chain Dash, Judgement) et Shoja (un son par capacite de l'arbre).
        python3 -I tools/atelier_sonore.py <dossier> --course [--pack]
        Les deux sons de la course d'Anna (ability/runner_saut.ogg, ability/runner_chute.ogg), en 8 bits.
        python3 -I tools/atelier_sonore.py <dossier> --sons-reels [--pack]
        Seulement les 79 sons qui avaient une couche synthetisee (SONS_REELS), refaits avec de vrais enregistrements
        (REELS, COURSE) ; les autres sons de leurs licences ne sont pas touches.
        python3 -I tools/atelier_sonore.py <dossier> --<licence> --seulement=<son>,<son> [--pack]
        Seulement ces sons de la licence (leurs variantes <son>_<n>) : la licence est refaite en entier, puis triee ;
        ses autres sons ne changent pas. Par exemple, les sons d'Hannah passee dans l'Harmonie :
        --bloody_snow --seulement=hannah_resister,hannah_protection,hannah_protection_recu,hannah_abnegation,hannah_ult,
        syn_hannah_netsu,syn_hannah_kaze,syn_eirika_hannah (sans espace ni retour a la ligne).
        python3 -I tools/atelier_sonore.py --voix-ultimes
        Les repliques des ultimes (et des ultimes en duo, Synergies, Bursts) avec une reverberation legere, dans le pack
        prive ; les originaux restent dans prive/sons/originaux/voice.

Ecrit dans <dossier> un .wav et un .mp3 par son, et les ajoute a sons.json (le meme format que bible_sonore.py, pour la
page de la bible).

Les sources (SOURCES) : un passage tenu de chaque enregistrement, sa note de base mesuree (pour l'accorder en la) et le
registre ou il sonne le plus naturellement. Chaque son en est tire par transposition (lecture plus lente ou plus rapide),
bouclage en fondu si le passage est trop court, puis la forme de l'orgue continu : une montee douce sans attaque et une
extinction progressive. Les enregistrements sont dans le bucket Backblaze prive (sons sous licence, jamais
versionnes) : tools/banque_cloud.py les rapatrie a la demande dans prive/banques_cache/.
"""
import importlib.util
import subprocess
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
BANQUES = ROOT / "prive" / "banques"
_spec_b2 = importlib.util.spec_from_file_location("banque_cloud", ROOT / "tools" / "banque_cloud.py")
banque_cloud = importlib.util.module_from_spec(_spec_b2)
_spec_b2.loader.exec_module(banque_cloud)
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
    """Un passage d'un son de la banque, mono, a SR, en flottants. Le fichier est l'original : sur place, ou
    telecharge du bucket Backblaze la premiere fois (tools/banque_cloud.py)."""
    cmd = ["ffmpeg", "-hide_banner", "-loglevel", "error", "-ss", str(debut)]
    if fin is not None:
        cmd += ["-t", str(fin - debut)]
    cmd += ["-i", str(banque_cloud.fichier_banque(chemin)), "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"]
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

# Les enregistrements qui remplacent les anciennes couches synthetisees (le gaz de l'equipement tridimensionnel, les
# papillons, les notes pures, le laser, les des, le drone, le sifflet de la fusee) : tout vient des banques.
REELS = {
    "jets_vapeur": f"{S24}/Justsoundeffects - Steampunk Gadgets/AIRBrst_Steam Release Short 03_JSE_SG_Mono.flac",
    "air_comprime": f"{S17}/Fascinated Sound - Scene Shop Tool Box/Compressed Air 06 Hiss and Spurt.flac",
    "souffleur": f"{S20}/Pole Position - The Ironwork Machinery Library/"
                 "Compressed_Air_Blower_On_Run_Air_Release_Sustained_Off_CO100k.flac",
    "sifflet": f"{S23}/InspectorJ - Essentials 03 Fireworks/FRWKComr_InsJ_Fireworks_Single_Close_03-10-Whistle.flac",
    "des_bois": f"{S17}/Articulated Sounds - Dice/DICE on Hard Wood, Throw and Roll , Standard, 2 Two Dice, v1.flac",
    "des_plateau": f"{S23}/CB Sound Design - Board Games \u2013 Gamedesigners Audio Toolkit 01/"
                   "Plastic_Dice_on_wooden_board_2_Dice_16.flac",
    "pages": f"{S23}/Sonic Bat - Turning The Page/SBttp_Regular Book Flip Through 001.flac",
    "verre": f"{S17}/Raconteur Sound - Crystal Glasses- Tones and Drones/"
             "Crystal, Glass, Tall Narrow, Tone, Rubbing, Musical_05.flac",
    "quadricoptere": f"{S26}/Sonik Sound Library - Toy Quadcopter/"
                     "AERORadio_Quadcopter, Toy, Flying Sustained Close to Mic_KSL_KS013.flac",
    "laser": f"{S18}/Sound Spark LLC \u2013 Analog Synth Volume 1 Bleeps, Sweeps and Creeps/"
             "Laser-Like_Synth_Basic_Laser4_08.flac",
    "laser_court": "sonniss_gdc2015/TheLibrarybyEmptySea - Robobiotics/TheLibrarybyMTC_Robo_LaserBlast_Medium_027.flac",
}
_entiers = {}
_tours = {}


def entier(cle, debut=0.0, fin=None):
    """Un enregistrement de REELS (ou un passage), lu une fois pour toutes."""
    if (cle, debut, fin) not in _entiers:
        _entiers[cle, debut, fin] = lire_banque(REELS[cle], debut, fin)
    return _entiers[cle, debut, fin]


def a_tour(cle, n):
    """Le numero suivant, de 0 a n - 1, pour cle : chaque appel prend la prise suivante (toujours dans le meme ordre)."""
    k = _tours.get(cle, 0)
    _tours[cle] = k + 1
    return k % n


def a_longueur(x, n):
    """x ramene a n echantillons : coupe, ou complete de silence."""
    return x[:n] if len(x) >= n else np.pad(x, (0, n - len(x)))


def prolonge(x, n, fondu=0.3):
    """x ramene a n echantillons : coupe, ou recolle a lui-meme en fondu enchaine s'il est plus court."""
    f = min(n_(fondu), len(x) // 3)
    out = x.copy()
    while len(out) < n:
        out = np.concatenate([out[:-f], out[-f:] * np.linspace(1, 0, f) + x[:f] * np.linspace(0, 1, f), x[f:]])
    return out[:n]


def des_l_attaque(x, seuil=0.05):
    """x sans le silence avant son attaque (4 ms gardees)."""
    e = np.abs(x)
    return x[max(0, int(np.argmax(e > seuil * e.max())) - n_(0.004)):]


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


TAKUMI = {
    "tir_arc": f"{S19}/2496SoundEffects - Super Heroes Sound Design/Hawk's Arrow Flies Bow and Arrow shoot 2.flac",
    "degaine": f"{S19}/Rock The Speakerbox - Hero/HERO - DESIGNED - SWORD Unsheathe.flac",
    "bois": f"{S23}/David Dumais Audio - Melee Weapons Sound Effects Pack 1/WOODImpt_Impact Wood 23_DDUMAIS_NONE.flac",
    "bois_roche": f"{S18}/Antisample - Rocks and Stones/Rock_Impact_Slide_Wood_Cave_MONO_04.flac",
    "jet": f"{S16}/SoundBits - Just Whoosh 3 _ Whoosh Essentials/Whoosh_Rod_Pole_022.flac",
    "corde": f"{S17}/Double Trouble Audio - Metal Resonances/MR - Small Metal Box, Bright Creaking, Tonal, Dragging [96 kHz].flac",
    "vent": f"{S19}/Articulated Sounds - Magic Elements vol.1/MAGIC AIR Large Whoosh, Swirl, Wind Gust, Foliage 01.flac",
    "allumage": f"{S18}/Gregor Quendel \u2013 Designed Fire/Designed Fire - Impacts - Large, ignition 03.flac",
    "feu_volute": f"{S18}/Gregor Quendel \u2013 Designed Fire/Designed Fire - Swooshes - Burst, evolving 34.flac",
    "torche": f"{S18}/Soundrangers - Whooshes And Transitions/torch_whoosh_20.flac",
    "feu_sourd": f"{S17}/Zero-G - Dark Skies - Cinematic Ambiences/Firedrone - Firedrone 3.flac",
    "braises": f"{S26}/Ivo Vicic - Campfire - Bonfire FX/24 Campfire, Dropping Fresh Pine Branches in Fire, Crackling, Sizzling Strong, Close 02.flac",
    "feu_grondant": f"{S26}/Epic Stock Media - Elemental Mutation Whooshes and Impacts/FIREWhsh_Whoosh Fire Deep Growl Monster Saturated Crisp 03_ESM_EMWI.flac",
    "gerbe_feu": f"{S19}/Sound Spark LLC \u2013 Magic Spells, Buffs and Attacks/Fire_Spell_Dragon_Trap_03.flac",
    "flamme_monte": f"{S20}/Bluezone - Mountain Dweller - Orc Sound Effects/Bluezone_BC0261_mountain_dweller_texture_fire_whoosh_003.flac",
    "coup_sol": f"{S23}/344 Audio - Epic Impacts Vol. 1/Impact 021.flac",
    "craque": f"{S23}/344 Audio - Flesh, Bones & Gore/Heavy Body Crunch 02.flac",
    "coeur": f"{S16}/ShapingWaves - STETHOSCOPE/SW002_Stethoscope_Chest_Heart_Heartbeat_Blood_Flow_A.flac",
    "verre_inverse": f"{S24}/Mechanical Wave - Glass/GLASMisc_Reverse Glass Effect_04_MWSFX_GL.flac",
    "demon": f"{S20}/Sound Spark LLC - Metal Souls/Metal_Souls_Vocalization_Textures_Reverse_Delay_Demon_03.flac",
    "rayon": f"{S24}/Doex Studio - 90s Anime SFX Pack/Laser_Beam_004.flac",
    "cristal": f"{S26}/Epic Stock Media - Elemental Mutation Whooshes and Impacts/GLASMvmt_Whoosh Glass Crystal Fragments Sharp Shards Dry 05_ESM_EMWI.flac",
    "eclat_puissance": f"{S26}/Epic Stock Media - Anime Game/DSGNStngr_Power Up Bright Positive Successful Light Saturation Crash Shimmer 05_ESM_AG.flac",
    "tension": f"{S26}/Alexander Kopeikin - Emotion and Magic/magic, drone, tension, spellbound, evanescence-002.flac",
    "montee_inverse": f"{S20}/Async Audio - Trailer Reverses/Async Tonal Deep.flac",
    "accord": f"{S26}/Cinematic Sound Design - Ultra Transitions & Impacts/Impact Hit Rapid Chord Reverb.flac",
    "carillon": f"{S23}/BluezoneCorp - Eternity - Ethereal Ambient/Bluezone_BC0273_eternity_synth_chimes_texture_001.flac",
    "scintillement": f"{S19}/2496SoundEffects - Sound Design FX Super Pack 1/Drone shimmer 3.flac",
    "eclats_verre": f"{S17}/Double Trouble Audio - Shards/SHARDS [LD Mono] 16 - Drop, Glass, Small Shards.flac",
    "verre_brise": f"{S24}/Mechanical Wave - Glass/GLASBrk_Glass Break Hit_04_MWSFX_GL.flac",
    "impact_net": f"{S23}/344 Audio - Epic Impacts Vol. 1/Impact 045.flac",
}
SCEAU_ACTIF = 0.7 * 10 ** (bible.ORGUE_GAIN / 20)


def contre(variante):
    """Contre Rapproche (actif, Chasse) : Takumi leve son arc (le cuir, l'air), le jette a 0,35 s, l'arc s'ecrase au sol a
    0,6 s puis rebondit a 0,9 s ; il degaine sa lame (1,1 s). Cale sur l'animation (Takumi.java : 7, 12, 18 ticks)."""
    p = piste(2.0)
    poser(p, sceau("chasse"), 0.05, SCEAU_ACTIF)
    poser_crete(p, coupe(filtre(vitesse(piece(AILES["cuir"], depuis_crete=True), 0.9), "lowpass", 6000), 0.15), 0.3, 0.22)
    poser_crete(p, coupe(vitesse(piece(TAKUMI["jet"], depuis_crete=True), (1.0, 0.92)[variante]), 0.25), 0.38, 0.4)
    choc = piece(TAKUMI["bois"], depuis_crete=True)
    poser_crete(p, fondu(choc, 0.8), 0.6, 1.0)                                          # l'arc s'ecrase
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), 0.6, 0.45)
    poser_crete(p, fondu(piece(TAKUMI["bois_roche"], 0.0 + 0.5 * variante, 0.45 + 0.5 * variante), 0.4), 0.6, 0.45)
    poser_crete(p, fondu(filtre(piece(MARTH["roche_a"], depuis_crete=True), "lowpass", 3000), 0.5), 0.61, 0.25)
    poser_crete(p, fondu(vitesse(choc, 1.25), 0.4), 0.9, 0.35)                          # il rebondit
    degaine = piece(TAKUMI["degaine"], (0.0, 3.6)[variante], (1.8, 5.4)[variante])
    poser_crete(p, fondu(filtre(degaine, "highpass", 300), 1.0), 1.15, 0.85)             # la lame en main
    return p


def contre_retour(variante):
    """La fin du Contre Rapproche : l'arc glisse jusqu'a ses pieds dans un souffle de vent (le Yumi Fujin est l'arc du
    dieu du vent), et Takumi l'attrape a 0,45 s : le cuir, le bois, une note claire de l'arc divin."""
    p = piste(1.6)
    vent = filtre(piece(TAKUMI["vent"], 0.1 + 0.1 * variante, 2.2), "highpass", 150)
    poser_crete(p, fondu(vent, 1.2), 0.3, 0.7)
    poser_crete(p, coupe(piece(AILES["membrane"], depuis_crete=True), 0.15), 0.45, 0.45)
    poser_crete(p, fondu(vitesse(piece(TAKUMI["bois"], depuis_crete=True), 1.45), 0.3), 0.46, 0.3)
    poser(p, fondu(piece(SOURCES["cloches"][0], 7.6 + 0.4 * variante, 8.8 + 0.4 * variante), 1.0), 0.45, 0.14)
    return p


def vengeance(variante):
    """Vengeance (actif, Chasse) : Takumi tend les bras (0 a 0,3 s), le feu prend aux poings a 0,3 s et remonte jusqu'aux
    epaules ; puis ses bras brulent tant que dure la Vengeance (5 s), et s'eteignent."""
    p = piste(5.4)
    poser(p, sceau("chasse"), 0.05, SCEAU_ACTIF)
    poser_crete(p, coupe(filtre(vitesse(piece(AILES["cuir"], depuis_crete=True), 0.85), "lowpass", 5000), 0.15), 0.25, 0.4)
    feu = piece(TAKUMI["allumage"], 0.0 + 2.0 * variante, 5.0 + 2.0 * variante)
    forme = np.interp(t_(len(feu)), [0, 1.3, 2.2, 4.4, 4.7], [1, 1, 0.32, 0.3, 0])
    poser(p, montee(feu * forme, 0.02), 0.3, 0.75)                                      # le feu prend, puis brule
    poser_crete(p, fondu(piece(TAKUMI["torche"]), 1.0), 0.42, 0.6)                      # il remonte vers l'epaule
    poser_crete(p, fondu(piece(TAKUMI["flamme_monte"]), 1.8), 0.72, 0.45)
    braises = piece(TAKUMI["braises"], 80.0 + 6 * variante, 84.6 + 6 * variante)
    poser(p, fondu(montee(braises, 0.4), 4.4), 0.8, 0.3)                                # les bras qui crepitent
    poser_crete(p, fondu(filtre(piece(VAGUE["ecume"]), "lowpass", 6000), 0.6), 5.0, 0.3)  # le feu s'eteint
    return p


def furie(variante):
    """Furie (actif, Chasse) : Takumi perd 5 coeurs (un battement de coeur sourd), leve le poing, et frappe le sol a
    0,4 s : le sol tremble, le feu jaillit de l'impact et monte en vrille autour de lui (1,3 s), puis crepite."""
    p = piste(3.0)
    poser(p, sceau("chasse"), 0.05, SCEAU_ACTIF)
    coeur = piece(TAKUMI["coeur"], 52.3, 53.0)
    poser_crete(p, fondu(filtre(coeur, "lowpass", 400), 0.6), 0.06, 0.6)                # ses coeurs perdus
    poser_crete(p, fondu(piece(TAKUMI["feu_grondant"]), 1.6), 0.42, 0.65)                # le poing leve, le feu qui gronde
    poser_crete(p, fondu(piece(TAKUMI["coup_sol"]), 1.8), 0.4, 1.0)                      # l'impact
    poser_crete(p, fondu(piece(TAKUMI["craque"], 0.0, 1.2), 0.7), 0.42, 0.4)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.4, 0.6)
    poser_crete(p, fondu(filtre(piece(MARTH[("roche_a", "roche_b")[variante]], depuis_crete=True), "lowpass", 4000), 0.5), 0.41, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["gerbe_feu"]), 2.2), 0.55, 0.8)                    # le feu jaillit
    volute = piece(TAKUMI["feu_volute"], 4.4 + 0.6 * variante, 7.2 + 0.6 * variante)
    poser(p, fondu(montee(volute, 0.3), 2.2), 0.45, 0.5)                                  # la colonne qui monte en vrille
    poser(p, fondu(montee(piece(TAKUMI["braises"], 90.0, 92.4), 0.3), 2.0), 1.0, 0.25)
    return p


# Les pulsations de la charge du Rayon Demoniaque (Takumi.java : un eclat tous les 14, puis 9, puis 5 ticks).
PULSES_RAYON = (0.70, 1.40, 2.25, 2.70, 3.15, 3.25, 3.50, 3.75)
NOTES_RAYON = (-12, -9, -5, 0, 3, 7, 12, 15)                 # en demi-tons sous la des cloches : la, do, mi qui montent


def rayon_charge(variante):
    """Le Rayon Demoniaque, la charge (ultime, Chasse ; 4 s) : une tension sombre et des voix de demon qui montent,
    la corde de l'arc qui se tend en trois temps (0,3, 0,55, 0,8 s), l'energie qui converge (une montee inversee qui
    culmine au tir, a 4 s) et les eclats qui pulsent de plus en plus vite et de plus en plus haut, en la mineur."""
    p = piste(4.05)
    poser(p, sceau("chasse"), 0.1, SCEAU_ACTIF)
    tension = filtre(piece(TAKUMI["tension"], 20.0 + 6 * variante, 24.1 + 6 * variante), "lowpass", 6000)
    poser(p, montee(tension, 0.8), 0.0, 0.28)
    inverse = piece(TAKUMI["montee_inverse"], 3.0, 7.0)                                  # culmine a 7 s dans le fichier
    poser(p, montee(inverse, 0.5), 0.0, 0.42)
    demon = piece(TAKUMI["demon"], 0.0, 3.25)
    poser(p, montee(filtre(demon, "lowpass", 5000), 0.6), 4.0 - len(demon) / SR, 0.35)
    sourd = filtre(vitesse(piece(TAKUMI["feu_sourd"], 1.0, 6.0), 0.75), "lowpass", 2500)  # les flammes violettes
    poser(p, montee(sourd, 1.0)[:n_(4.0)], 0.0, 0.3)
    for k, t in enumerate((0.3, 0.55, 0.8)):                                             # la corde se tend
        c = filtre(vitesse(piece(TAKUMI["corde"], 2.4 + 0.5 * k + 0.2 * variante, 2.85 + 0.5 * k + 0.2 * variante), 0.7 + 0.08 * k), "lowpass", 4000)
        poser(p, fondu(montee(c, 0.05), 0.5), t, 0.35)
    for t, st in zip(PULSES_RAYON, NOTES_RAYON):                                         # les eclats qui pulsent
        c = vitesse(piece(SOURCES["cloches"][0], 7.6 + 0.37 * variante, 8.3 + 0.37 * variante), 2 ** (st / 12))
        poser(p, fondu(c, 0.5), t, 0.42 + 0.03 * NOTES_RAYON.index(st))
        poser_crete(p, coupe(filtre(piece(TAKUMI["verre_inverse"], 0.0, 1.0), "highpass", 800), 0.05), t, 0.22)
    f = n_(0.03)
    p[-f:] *= np.linspace(1, 0, f)
    return p


def rayon_tir(variante):
    """Le Rayon Demoniaque, le tir (ultime, Chasse) : la corde lachee et le rayon qui part (un trait de lumiere, un eclat
    de puissance, un accord, le poids) ; le verre qui se forme le long du rayon (0 a 0,5 s), le rayon qui tient en
    resonnant (jusqu'a 1,3 s), puis qui se dissout en eclats (jusqu'a 2,4 s)."""
    p = piste(3.0)
    poser_crete(p, fondu(piece(TAKUMI["tir_arc"]), 1.2), 0.04, 0.55)
    poser(p, fondu(piece(TAKUMI["rayon"], 0.0 + 2.8 * variante, 1.6 + 2.8 * variante), 1.2), 0.0, 0.7)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.4), 0.06, 0.6)
    poser_crete(p, fondu(piece(TAKUMI["accord"]), 2.4), 0.08, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.02, 0.5)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 1.4), 0.45, 0.5)                       # le verre qui se forme
    carillon = accorde(piece(TAKUMI["carillon"], 2.0, 3.6), 493.9, 440.0)                # si -> la
    poser(p, fondu(montee(carillon, 0.3), 1.3), 0.4, 0.35)                               # le rayon qui tient
    scint = accorde(piece(TAKUMI["scintillement"], 6.0, 7.8), 246.9, 220.0)
    poser(p, fondu(montee(scint, 0.3), 1.4), 0.3, 0.3)
    poser(p, fondu(piece(TAKUMI["eclats_verre"], 0.0, 1.6), 1.2), 1.3, 0.45)             # il se dissout
    poser_crete(p, fondu(filtre(piece(TAKUMI["verre_brise"]), "highpass", 1200), 0.8), 1.35, 0.3)
    return p


def rayon_impact(variante):
    """Un ennemi frappe par le Rayon Demoniaque : le verre qui eclate sur lui, un coup net."""
    p = piste(0.9)
    poser_crete(p, fondu(vitesse(piece(TAKUMI["verre_brise"]), (1.0, 0.9)[variante]), 0.7), 0.03, 0.8)
    poser_crete(p, fondu(piece(TAKUMI["impact_net"]), 0.7), 0.02, 0.7)
    return p


YUMI = {
    "corde": f"{S18}/Alexander Kopeikin - Prepared Piano/piano string pick resonant muted 02.flac",           # vers 84,5 Hz
    "chair": f"{S19}/PMSFX - BLOODBATH/PM_BB_CLEAN_STABS_20.flac",
    "pew": f"{S26}/Cinematic Sound Design - System & UI Feedback Elements/Interface Sci-Fi Ping Down.flac",     # vers 370 Hz
    "arpege": f"{S26}/Cinematic Sound Design - System & UI Feedback Elements/Interface Arp Reveal Down Long.flac",  # sol# m7
    "energie": f"{S24}/Rogue Waves - Anime Studio/WEAPSwrd_Mecha Energy Sword Cut_RogueWaves_AnimeStudio.flac",
    "zap": f"{S24}/Rescopic Sound - Parallax/SCIMisc_Zap Short 14_RSCPC_PX.flac",
    "brule": f"{S17}/SoundMorph - ENERGY/Energy - electric_fuse-08.flac",
    "trait": f"{S24}/Rescopic Sound - Distinct Whooshes/WHSH_Pure SciFi-Whoosh Fast 03_RSCPC_DW.flac",
    "lueur": f"{S26}/Epic Stock Media - Fantasy Game 2 - Sound Kit for Enchanted Realms/MAGAngl_Magic Light Spell Enchantment Potion Effect Tonal Bright 03_ESM_FG2.flac",
}


def laser(d, f0, f1):
    """Un trait de laser qui part de f0 (Hz) et plonge vers le grave en d secondes, attaque franche et chute rapide.
    Un trait aigu : le balayage d'un synthetiseur analogique enregistre, qui part de 4,6 kHz ; un trait plus bas : le
    tir d'un robot, qui part de 725 Hz. L'un ou l'autre est ralenti ou accelere pour partir de f0 ; f1 (la note
    d'arrivee des anciens traits) n'est plus qu'indicatif : l'enregistrement plonge a sa facon."""
    src, depart = (entier("laser", 0.11, 1.0), 4620.0) if f0 > 1200 else (entier("laser_court", 0.0, 0.45), 725.0)
    n = n_(d)
    t = np.arange(n) / SR
    x = a_longueur(vitesse(src, f0 / depart), n)
    return x / (np.abs(x).max() + 1e-9) * np.minimum(1, t / 0.003) * np.exp(-t / (d / 2.5)) / 1.5


def yumi_tir(variante):
    """Une fleche du Yumi Fujin (son arme, Chasse ; a la place du tir de l'arc de Minecraft) : une fleche de lumiere,
    comme un laser. La corde lachee, discrete, puis le trait de laser qui plonge en la, l'energie qui part, la fleche
    de lumiere qui file et la lumiere qui scintille un instant."""
    p = piste(1.2)
    corde = accorde(piece(YUMI["corde"], 0.3, 1.2), 84.5, 110.0)
    poser_crete(p, fondu(filtre(corde, "highpass", 90), 0.5), 0.02, 0.25)                                 # la corde
    poser(p, laser(0.22, (1760.0, 2637.0)[variante], 440.0), 0.0, 0.35)                                  # le trait
    poser(p, fondu(accorde(piece(YUMI["pew"], 0.09, 0.6), 370.0, 440.0), 0.4), 0.0, 0.6)
    poser_crete(p, fondu(piece(YUMI["energie"], 0.0, 0.6), 0.45), 0.03, 0.5)                             # l'energie
    trait = vitesse(piece(YUMI["trait"], 0.3, 1.0), 1.5 + 0.1 * variante)
    poser_crete(p, fondu(filtre(trait, "highpass", 800), 0.4), 0.08, 0.35)                                # elle file
    lueur = filtre(piece(YUMI["lueur"], 0.6 + 0.4 * variante, 1.6 + 0.4 * variante), "highpass", 1500)
    poser(p, fondu(montee(lueur, 0.02), 0.6), 0.0, 0.2)                                                   # elle scintille
    return p


def yumi_impact(variante):
    """Une fleche de lumiere du Yumi Fujin qui touche une creature (joue la ou elle frappe) : un zap, la lumiere qui
    brule et eclate, la fleche qui la transperce, puis un arpege de lumiere qui descend (la Lenteur), en la mineur."""
    p = piste(1.2)
    poser(p, fondu(piece(YUMI["zap"], 0.0 + 0.4 * variante, 0.3 + 0.4 * variante), 0.3), 0.0, 0.55)       # le zap
    poser(p, fondu(piece(YUMI["brule"], 0.01, 0.5), 0.45), 0.0, 0.5)                                      # elle brule
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 0.5), 0.02, 0.35)                              # elle eclate
    poser_crete(p, fondu(piece(YUMI["chair"], 0.0, 0.4), 0.3), 0.02, 0.3)                                 # elle transperce
    arpege = accorde(piece(YUMI["arpege"]), 838.0, 880.0)                                                 # sol# m7 -> la m7
    poser(p, fondu(filtre(arpege, "highpass", 600), 0.8), 0.05, 0.25)                                     # la Lenteur
    return p


def yumi_sol(variante):
    """Une fleche de lumiere du Yumi Fujin qui frappe un bloc : un zap, le bloc qui gresille, un petit trait qui plonge."""
    p = piste(0.8)
    poser(p, fondu(piece(YUMI["zap"], 0.05 + 0.3 * variante, 0.3 + 0.3 * variante), 0.25), 0.0, 0.6)
    poser(p, fondu(piece(YUMI["brule"], 0.01, 0.6), 0.55), 0.0, 0.45)
    poser(p, laser(0.12, 880.0, 220.0), 0.0, 0.2)
    return p


def takumi():
    """Les sons de Takumi, refaits selon la bible et cales sur ses animations (deux variantes de chacun) : le Contre
    Rapproche et le retour de l'arc, la Vengeance, la Furie, le Rayon Demoniaque (la charge, le tir, l'impact) et les
    fleches du Yumi Fujin (le tir, la fleche qui touche, la fleche plantee)."""
    sons = {}
    for v in range(2):
        n = v + 1
        sons[f"takumi_contre_{n}"] = bible.ogive(contre(v), "actif", "chasse")
        sons[f"takumi_contre_retour_{n}"] = bible.ogive(contre_retour(v), "passif", "chasse")
        sons[f"takumi_vengeance_{n}"] = bible.ogive(vengeance(v), "actif", "chasse")
        sons[f"takumi_furie_{n}"] = bible.ogive(furie(v), "actif", "chasse")
        sons[f"takumi_ult_{n}"] = bible.ogive(rayon_charge(v), "ultime", "chasse")
        sons[f"takumi_ult_tir_{n}"] = bible.ogive(rayon_tir(v), "ultime", "chasse")
        sons[f"takumi_ult_impact_{n}"] = bible.ogive(rayon_impact(v), "actif", "chasse")
        sons[f"takumi_yumi_tir_{n}"] = bible.ogive(yumi_tir(v), "passif", "chasse")
        sons[f"takumi_yumi_impact_{n}"] = bible.ogive(yumi_impact(v), "passif", "chasse")
        sons[f"takumi_yumi_sol_{n}"] = bible.ogive(yumi_sol(v), "interface", "chasse")
    return sons


BYLETH = {
    "feuillette": f"{S26}/344 Audio - Antique Books/PAPRMisc_Antique Books Flicking Through Pages 11_344 Audio_Antiques - Books.flac",
    "pages_lentes": f"{S26}/344 Audio - Antique Books/PAPRMisc_Antique Books Slow Page Turns 6_344 Audio_Antiques - Books.flac",
    "livres_tombent": f"{S26}/344 Audio - Antique Books/PAPRMisc_Pile Of Antique Books Falling Over 8_344 Audio_Antiques - Books.flac",
    "page_glacee": f"{S26}/Cinematic Sound Design - Paper Foley/Encyclopedia Glossy Page Turn Muted.flac",
    "page_papier": f"{S26}/Cinematic Sound Design - Paper Foley/A4 Printing Paper Rattle Page Turn Tail.flac",
    "harpe": MARTH["harpe"],                                                            # en la
    "cloches": SOURCES["cloches"][0],
}


def tutorat(variante):
    """Tutorat (actif, Harmonie) : Byleth ouvre son livre (la couverture, les pages qui s'ecartent) ; une harpe qui monte
    et une cloche, sur le sceau de l'Harmonie. Les pages qu'elle tourne ensuite ont leur son (tutorat_page)."""
    p = piste(2.6)
    poser(p, sceau("harmonie"), 0.1, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(BYLETH["feuillette"], 0.1 + 0.3 * variante, 0.9 + 0.3 * variante), 0.7), 0.2, 0.7)
    poser(p, fondu(piece(BYLETH["harpe"], depuis_crete=True), 2.0), 0.2, 0.35)
    poser(p, fondu(piece(BYLETH["cloches"], 7.6 + 0.4 * variante, 8.8 + 0.4 * variante), 1.2), 0.45, 0.2)
    return p


def tutorat_page(variante):
    """Une page qu'elle tourne en lisant (toutes les 1,5 s, tant qu'elle lit)."""
    p = piste(1.0)
    if variante == 0:
        poser_crete(p, fondu(piece(BYLETH["page_glacee"]), 0.55), 0.15, 0.8)
    else:
        poser_crete(p, fondu(piece(BYLETH["pages_lentes"], 1.8, 2.8), 0.8), 0.15, 0.8)
    return p


def tutorat_lecon(variante):
    """La lecon recue : la ou est l'eleve, une harpe qui monte en la et des cloches, comme un niveau gagne."""
    p = piste(2.4)
    poser(p, fondu(accorde(piece(BYLETH["harpe"], depuis_crete=True), 440.0, 440.0 * (1, 2 ** (7 / 12))[variante] / 1), 2.0), 0.0, 0.6)
    for k, t in enumerate((0.25, 0.55, 0.85)):
        poser(p, fondu(piece(BYLETH["cloches"], 7.6 + 0.37 * k, 8.6 + 0.37 * k), 1.2), t, 0.3 - 0.04 * k)
    poser(p, sceau("harmonie"), 0.05, SCEAU_ACTIF * 0.8)
    return p


def tutorat_niveau(variante):
    """Un niveau passe pendant la lecon (la carte d'EXP, « LVL UP ! ») : un arpege de harpe qui grimpe vite en la majeur
    (la, do diese, mi, la) et s'acheve sur un eclat de cloches."""
    p = piste(2.2)
    harpe = piece(BYLETH["harpe"], depuis_crete=True)
    for k, demi in enumerate((0, 4, 7, 12)):
        poser(p, fondu(accorde(harpe, 440.0, 440.0 * 2 ** ((demi + 2 * variante) / 12)), 1.4), 0.09 * k, 0.5 + 0.1 * k)
    poser(p, fondu(piece(BYLETH["cloches"], 7.6, 9.0), 1.6), 0.36, 0.5)
    poser(p, fondu(accorde(harpe, 440.0, 880.0 * 2 ** (2 * variante / 12)), 1.6), 0.36, 0.45)
    return p


def tutorat_ferme(variante):
    """Elle referme son livre : le bruit sourd de la couverture, un souffle de pages."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(BYLETH["livres_tombent"], 0.8 + 0.05 * variante, 1.4), 0.5), 0.12, 0.9)
    poser_crete(p, fondu(filtre(piece(BYLETH["page_papier"]), "highpass", 1500), 0.5), 0.08, 0.35)
    return p


EPINE = {
    "chaines": f"{S23}/InspectorJ - Essentials 04 Chains/CHAINMvmt_InsJ_Chains_Metal_Movement_Distant_Moderate_02-01.flac",
    "etincelles": f"{S24}/BluezoneCorp - High Voltage/Bluezone_BC0299_electricity_texture_sizzling_crackling_006.flac",
    "cliquetis": f"{S26}/344 Audio - Elemental Palette Designed Vol. 1/METLMisc_Metal, Slow Whoosh, Rattle, Pass By x4 01_344 Audio_Elemental Palette Designed Vol 1.flac",
    "ruee": f"{S26}/David Dumais Audio - Melee Weapons Sound Effects Pack 2/METLFric_SWING SCRAPE Swift Melee Weapon Swing With A Long Blade 14_DDUMAIS_MWP2.flac",
    "fouette": f"{S19}/Airborne Sound - Power Accents/Whoosh,Sound Design,Whip By,Airy,Thick,Release to Choppy,Very Slow.flac",
    "claque": f"{S26}/David Dumais Audio - Melee Weapons Sound Effects Pack 2/WEAPWhip_WHIP Snap Crack 05_DDUMAIS_MWP2.flac",
    "explosion": f"{S20}/David Dumais Audio - Magic Sound FX Pack 1/Magic_Explosion_Short19.flac",
    "souffle": f"{S26}/Epic Stock Media - Anime Game/EXPLDsgn_Explosion Small Blast Enemy Death Crunchy Boom Cartoon Noisy Crash Impact Delay 03_ESM_AG.flac",
    "boom_metal": f"{S24}/Jake Fielding - Haunted Metal Vol.1 - Cinematic Hits & Impacts/DSGNBoom_Cinematic Metallic Hit, Boom, Trailer, Sub_JF_Haunted Metal Vol 1_02.flac",
    "decharge": f"{S18}/Gamemaster Audio - Magic and Spell Sounds/electric_surge_blast_04.flac",
    "craquement": f"{S19}/Rock The Speakerbox - Melee/MELEE - DESIGNED - HEADBUTT Crack.flac",
    "boom_sature": f"{S23}/344 Audio - Intense Trailer Elements/DSGNBoom_Distorted Hit 07_344 Audio_Intense Trailer Elements.flac",
    "sub": f"{S19}/344 Audio - Low Frequency Elements/Explosive Hit 10 Filtered, Low End.flac",
    "boom": f"{S24}/BluezoneCorp - Modern Cinematic Impact/Bluezone_BC0294_modern_cinematic_impact_boom_003.flac",
    "metal_broye": f"{S23}/BluezoneCorp - Demolisher - Robot/Bluezone_BC0290_demolisher_metal_impact_002.flac",
    "eclats_metal": f"{S17}/SoundBits - Just Impacts - Extension II/Metal_Hit_Crash_199.flac",
    "eclats_verre": EAU["eclats"],
    "arc": f"{S24}/BluezoneCorp - High Voltage/Bluezone_BC0299_electricity_surge_discharge_electrical_arc_crackling_002_01.flac",
    "chaine_queue": f"{S18}/Olivier Girardot - Monsters/Monster Tail Hit on Chainmail.flac",
}


def epine(variante):
    """Le Dechainement d'Epine (actif, Harmonie), cale sur l'animation (Byleth.java : preparation 0 a 7 ticks, ruee a 7,
    balayage 8 a 16, explosion a 17) : les segments de l'Epee du Createur qui se deploient et crepitent a la pointe, la
    ruee, le grand fouette au ras du sol ; puis le fouet claque en rafale (des epines qui cinglent) et son claquement fait
    exploser la zone a 0,86 s : un gros coup sature et son grave, des eclats de metal et de verre qui fusent, une decharge,
    et les epines qui retombent en cliquetant. Tout ce qui precede reste tres retenu : l'explosion domine le son."""
    p = piste(2.8)
    poser(p, sceau("harmonie"), 0.05, SCEAU_ACTIF * 0.8)
    poser(p, fondu(montee(piece(EPINE["chaines"], 0.05 + 0.6 * variante, 0.6 + 0.6 * variante), 0.05), 0.5), 0.0, 0.2)    # les segments
    poser(p, fondu(montee(filtre(piece(EPINE["etincelles"], 0.2, 0.75), "highpass", 2000), 0.1), 0.5), 0.0, 0.14)         # les etincelles
    poser_crete(p, coupe(filtre(piece(EPINE["cliquetis"]), "lowpass", 7000), 0.1), 0.32, 0.2)
    poser_crete(p, fondu(piece(EPINE["ruee"]), 0.6), 0.36, 0.28)                                                           # la ruee
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.3), 0.36, 0.18)
    poser_crete(p, fondu(piece(EPINE["fouette"], 3.4, 4.9), 0.8), 0.62, 0.34)                                               # le grand fouette
    poser_crete(p, coupe(piece(EPINE["cliquetis"]), 0.2), 0.6, 0.3)
    # Le fouet claque en rafale : des epines qui cinglent, la derniere fait exploser la zone.
    claque = piece(EPINE["claque"])
    for t0, a, b, g in ((0.76, 0.15, 0.27, 0.35), (0.8, 0.25, 0.42, 0.42), (0.83, 0.15, 0.27, 0.48)):
        poser_crete(p, coupe(vitesse(claque[n_(a):n_(b)], (1.0, 1.06)[variante]), 0.06), t0, g)
    poser_crete(p, fondu(piece(EPINE["craquement"], 1.55 + 1.9 * variante, 2.4 + 1.9 * variante), 0.5), 0.855, 0.95)
    poser_crete(p, fondu(claque[n_(0.4):], 0.7), 0.86, 1.0)
    # L'explosion, saturee pour etre violente.
    e = piste(2.4)
    poser_crete(e, fondu(piece(EPINE["explosion"]), 1.1), 0.02, 1.0)
    poser_crete(e, fondu(piece(EPINE["boom_sature"], 0.0, 2.4), 1.8), 0.02, 0.9)
    poser_crete(e, fondu(piece(EPINE["metal_broye"]), 1.0), 0.03, 0.7)
    poser_crete(e, fondu(piece(EPINE["boom"], 0.0, 2.4), 2.0), 0.02, 0.8)
    poser_crete(e, fondu(piece(EPINE["boom_metal"], 0.0, 2.4), 2.0), 0.02, 0.8)
    poser_crete(e, fondu(piece(EPINE["souffle"]), 1.4), 0.03, 0.7)
    poser_crete(e, fondu(piece(EPINE["decharge"]), 1.0), 0.04, 0.5)
    e = norm(e)
    e = np.tanh(4.0 * e) / np.tanh(4.0)
    poser(p, e, 0.84, 1.3)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.8), 0.86, 1.2)                                                             # le grave
    # Les epines qui fusent, puis retombent.
    poser_crete(p, fondu(filtre(piece(EPINE["eclats_metal"]), "highpass", 1500), 1.4), 0.88, 0.55)
    poser_crete(p, fondu(filtre(piece(EPINE["eclats_verre"], 0.0, 1.5), "highpass", 2500), 1.2), 0.87, 0.45)
    poser(p, fondu(filtre(piece(EPINE["arc"], 0.0, 0.9), "highpass", 1500), 0.8), 0.86, 0.35)
    poser_crete(p, fondu(piece(EPINE["chaine_queue"], 0.0, 1.6), 1.2), 1.12, 0.35)
    poser(p, fondu(filtre(piece(EPINE["eclats_verre"], 3.2, 4.4), "highpass", 2500), 1.0), 1.35, 0.25)
    return p


EPEE = {
    "degaine": f"{S19}/Rock The Speakerbox - Hero/HERO - DESIGNED - SWORD Unsheathe.flac",              # la lame : 4,1 a 4,8 s
    "jet": f"{S23}/Pole Position Production - The Cinematic Transformation Library/CINEMATIC - WHOOSH - Upfront Short - 2 Jet Sharp Ricochet Metallic Sliding Whipping.flac",
    "verrou": f"{S26}/Epic Stock Media - HD Lock And Mechanism Sound Design Kit/MECHLtch_Click Deep Mechanism Latch Button Nearfield Thunk 02_ESM_HDLM.flac",
    "declic": f"{S26}/Epic Stock Media - HD Lock And Mechanism Sound Design Kit/MACHMech_Mechanism Counting Machine Interact Loose Container Short 01_ESM_HDLM.flac",
    "ruban": f"{S26}/Epic Stock Media - HD Lock And Mechanism Sound Design Kit/MECHMisc_Tool Tape Measure Pull Retract Spring Slide Spin Long 07_ESM_HDLM.flac",
    "maillons": f"{S23}/InspectorJ - Essentials 04 Chains/CHAINImpt_InsJ_Chains_Metal_Dropping_Close_01-03.flac",
    "corde": f"{S16}/SoundBits - Just Whoosh 3 _ Whoosh Essentials/Swoosh_Rope_Whip_075.flac",
    "cotte": f"{S17}/Double Trouble Audio - Medieval Armor and Impacts/Chainmail_Impact_Hard_03.flac",
    "chaine_coup": f"{S17}/SoundBits - The Blacksmith/Metal_Chain_Hit_10.flac",
    "frappe_metal": f"{S26}/David Dumais Audio - Melee Weapons Sound Effects Pack 2/METLImpt_METAL SWING HIT Weapon Swing To Metallic Body Impact And Resonant Tail 01_DDUMAIS_MWP2.flac",
    "pierres": f"{S24}/BluezoneCorp - Stone Impact/Bluezone_BC0297_stone_impact_041.flac",                     # coups de 0 a 0,5 s
    "raclement": f"{S20}/Wav Junction Sound Effects - Rocks/0093_Rock_Quick_Drag_On_Rock_003.flac",           # 0,56 a 0,8 s
    "pierre_a": f"{S20}/Tatak Audio - Rocks and Debris/Tatak_ROCKS_Single Rock Impact on Stones.flac",       # coup a 0,04 s
    "pierre_b": f"{S17}/Mechanical Wave - Rock,Brick and Dirt - Part 02/Rock Hit and Bounce Dirt_RBDII 06.flac",  # 0,06 s
    "pierre_c": f"{S24}/BluezoneCorp - Stone Impact/Bluezone_BC0297_stone_impact_015.flac",
    "graviers": f"{S19}/Soundholder - Props Box/props stones small multiple dropped on the concrete floor mono 8040.flac",
}


def epee(variante):
    """L'Epee du Createur (actif, Harmonie), calee sur le coup (Byleth.java : la lame-fouet file sur 10 blocs en 4 ticks) :
    les segments qui se deverrouillent d'un declic rocailleux (des pierres qui s'entrechoquent et raclent), la lame qui
    sort dans un shing, puis le fouet qui file droit devant,
    un jet de metal qui glisse, la corde qui fend l'air et les maillons qui se deroulent, sur le sceau de l'Harmonie.
    La prise, le rappel et la lame qui se referme ont chacun leur son (epee_prise, epee_rappel, epee_verrou)."""
    p = piste(1.4)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.7)
    # Le declic, rocailleux : les segments de pierre qui se deverrouillent en s'entrechoquant et en raclant.
    poser_crete(p, coupe(vitesse(piece(EPEE["pierres"], 0.0, 0.07), (1.0, 0.92)[variante]), 0.05), 0.012, 0.6)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.29 + 0.07 * variante, 0.33 + 0.07 * variante), 0.03), 0.035, 0.35)
    poser(p, fondu(montee(piece(EPEE["raclement"], 0.56, 0.8), 0.005), 0.22), 0.0, 0.4)
    poser_crete(p, coupe(piece(EPEE["declic"]), 0.05), 0.015, 0.15)
    poser_crete(p, fondu(piece(EPEE["degaine"], 4.25, 5.6), 0.9), 0.07, 0.6)                              # la lame qui sort
    jet = vitesse(piece(EPEE["jet"], 0.22 + 0.4 * variante, 1.2 + 0.4 * variante), 1.6)                   # le fouet qui file
    poser(p, fondu(montee(jet, 0.03), 0.4), 0.0, 0.65)
    poser_crete(p, coupe(vitesse(piece(EPEE["corde"]), 1.2), 0.18), 0.13, 0.5)                            # la corde
    maillons = filtre(piece(EPEE["maillons"], 0.75 + 0.25 * variante, 1.2 + 0.25 * variante), "highpass", 1500)
    poser(p, fondu(montee(maillons, 0.02), 0.4), 0.02, 0.35)                                               # les maillons
    return p


def epee_prise(variante):
    """L'Epee du Createur attrape (joue la ou est l'ennemi) : la pointe qui claque, les segments qui s'enroulent autour
    de lui (des maillons sur une cotte de mailles), le choc sur le corps, puis l'ennemi arrache vers Byleth."""
    p = piste(1.1)
    claque = piece(EPINE["claque"])
    poser_crete(p, coupe(vitesse(claque[n_(0.15):n_(0.27)], (1.0, 1.08)[variante]), 0.08), 0.03, 0.8)  # la pointe
    poser_crete(p, fondu(piece(EPEE["cotte"]), 0.5), 0.045, 0.7)                                          # l'enroulement
    poser_crete(p, fondu(piece(EPEE["chaine_coup"], 0.0, 0.6), 0.5), 0.08, 0.4)
    poser_crete(p, fondu(piece(EPEE["frappe_metal"], 0.3 + 0.05 * variante, 1.4), 0.7), 0.05, 0.35)       # le choc
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.3), 0.05, 0.35)
    poser_crete(p, coupe(vitesse(piece(EPEE["corde"]), 0.78), 0.3), 0.22, 0.5)                            # arrache vers elle
    return p


def epee_rappel(variante):
    """La lame-fouet qui revient, segment par segment : une pierre qui revient et claque en reprenant sa place, avec
    quelques graviers. Joue a chaque tick du rappel, au bout du fouet (Byleth.java) : les pierres reviennent petit a
    petit, de plus en plus pres de Byleth, jusqu'au verrou. Trois variantes, tirees au sort a chaque pierre."""
    p = piste(0.5)
    pierre, debut_p, fin_p = (("pierre_a", 0.02, 0.12), ("pierre_b", 0.04, 0.14), ("pierre_c", 0.0, 0.08))[variante]
    poser_crete(p, coupe(vitesse(piece(EPEE[pierre], debut_p, fin_p), (1.0, 1.05, 0.95)[variante]), 0.05), 0.01, 0.9)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.36 + 0.06 * variante, 0.41 + 0.06 * variante), 0.03), 0.02, 0.3)
    graviers = filtre(piece(EPEE["graviers"], 0.18 + 0.08 * variante, 0.32 + 0.08 * variante), "lowpass", 9000)
    poser(p, fondu(graviers, 0.14), 0.012, 0.25)
    return p


def epee_verrou(variante):
    """La lame redevenue epee (joue quand le fouet est rentre) : le verrou qui claque et la lame qui sonne un instant."""
    p = piste(0.8)
    poser_crete(p, vitesse(piece(EPEE["verrou"]), (1.0, 0.94)[variante]), 0.01, 0.9)
    poser_crete(p, coupe(piece(EPEE["declic"]), 0.06), 0.035, 0.35)
    poser(p, fondu(filtre(piece(EPEE["degaine"], 4.6, 5.6), "highpass", 3000), 0.6), 0.015, 0.2)
    return p


def byleth():
    """Les sons de Byleth : le Tutorat refait (l'ouverture du livre, les pages, la lecon, le livre referme), le
    Dechainement d'Epine et l'Epee du Createur (le fouet qui file, la prise, le rappel, la lame qui se referme) ; deux
    variantes de chacun. L'ultime est une exception (ses bruitages d'origine, au volume de leur rang)."""
    sons = {}
    for v in range(2):
        n = v + 1
        sons[f"byleth_tutorat_{n}"] = bible.ogive(tutorat(v), "actif", "harmonie")
        sons[f"byleth_tutorat_page_{n}"] = bible.ogive(tutorat_page(v), "interface", "harmonie")
        sons[f"byleth_tutorat_lecon_{n}"] = bible.ogive(tutorat_lecon(v), "actif", "harmonie")
        sons[f"byleth_tutorat_niveau_{n}"] = bible.ogive(tutorat_niveau(v), "interface", "harmonie")
        sons[f"byleth_tutorat_ferme_{n}"] = bible.ogive(tutorat_ferme(v), "passif", "harmonie")
        sons[f"byleth_epine_{n}"] = bible.ogive(epine(v), "actif", "harmonie")
        sons[f"byleth_sword_{n}"] = bible.ogive(epee(v), "actif", "harmonie")
        sons[f"byleth_sword_prise_{n}"] = bible.ogive(epee_prise(v), "actif", "harmonie")
        sons[f"byleth_sword_verrou_{n}"] = bible.ogive(epee_verrou(v), "interface", "harmonie")
    for v in range(3):
        # Des pierres breves : le volume de l'interface n'est atteint qu'en ecretant ; un peu en dessous (elles se
        # suivent a chaque tick, leur somme porte assez).
        sons[f"byleth_sword_rappel_{v + 1}"] = 0.85 * bible.ogive(epee_rappel(v), "interface", "harmonie")
    return sons


EXCEPTIONS_BYLETH = {"byleth_ult": "ultime", "byleth_ult_cri": "ultime"}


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

# Les tirs et canons libres du pack public (OpenGameArt, CC0 : resourcepack/CREDITS.md) : les banques n'ont aucune arme
# a feu.
SFX_PUBLIC = ROOT / "resourcepack" / "assets" / "crossfight" / "sounds" / "sfx"
RUBY = {
    "tir": [str(SFX_PUBLIC / f"gun/{i}.ogg") for i in (1, 2, 3)],
    "canon": str(SFX_PUBLIC / "big_explosion/2.ogg"),
    "punch": f"{S24}/Doex Studio - 90s Anime SFX Pack/Noise_Punch_006.flac",
    "douille": f"{S26}/Epic Stock Media - HD Lock And Mechanism Sound Design Kit/METLTonl_Item Spring Wire Impact Flick Top Clatter Light Tap Roll Handling Short 01_ESM_HDLM.flac",
    "papier": f"{S26}/Cinematic Sound Design - Paper Foley/Newspaper Static Foley Rummage.flac",
    "papier_vif": f"{S26}/Cinematic Sound Design - Paper Foley/A4 Printing Paper Rattle Page Turn Tail.flac",
    "feuillage": TAKUMI["vent"],                                                    # tourbillon de vent dans le feuillage
    "sifflement": f"{S20}/David Dumais Audio - Air Magic 1/Magic_Spells_CastShort_Air_Whistling04.flac",
    "souffle_air": f"{S20}/David Dumais Audio - Air Magic 1/Magic_Spells_Impact_Air24.flac",
    "faux": f"{S20}/David Dumais Audio - Weapon Sounds - Weapon Swings/MeleeSwingsPack_96khz_Stereo_HighSwings15.flac",
    "faux_longue": f"{S20}/David Dumais Audio - Weapon Sounds - Weapon Swings/MeleeSwingsPack_96khz_Mono_DesignedSwings12.flac",
    "lame": f"{S26}/344 Audio - Historical Weapons Vol. 2/WEAPSwrd_Sword Slide Cuts, Metallic, Impact CM4 2_344 Audio_Medieval Weapons Vol 2.flac",
    "chair": f"{S24}/Justsoundeffects - Melee Weapons/WEAPAxe_Long Two-Handed Axe Flesh Hit_JSE_MW.flac",
    "fantome": f"{S20}/Fox Audio Post-Production - Ghost Whoosh \u2013 Male&Female/SFX_Ghost_Whoosh_Female_05.flac",
    "cloches": f"{S23}/CB Sound Design - Dreamcatcher - The Sound of Dreams & Magic/Enchanting_Bells_4.flac",   # do majeur
    "harpe": f"{S23}/CB Sound Design - Dreamcatcher - The Sound of Dreams & Magic/Harp_Glissando_10b.flac",   # fa# majeur
    "roche": f"{S17}/Mechanical Wave - Rock,Brick and Dirt - Part 02/Crumbling Rock Slide_RBDII 07.flac",
    "vent_rush": f"{S26}/344 Audio - Elemental Palette Designed Vol. 1/WINDDsgn_Wind, Rush, Whoosh, Long x5 01_344 Audio_Elemental Palette Designed Vol 1.flac",
    "tempete": f"{S26}/344 Audio - Extreme Winds Vol. 1/WINDDsgn_EXT, Eye Of The Storm_344 Audio_Extreme Winds Vol 1.flac",
}
VRILLE = 4.75          # Petales (rapide) : la vrille de Ruby, pres de cinq tours par seconde (Ruby.java, SPIN_PER_TICK)


def tourne(x, f=VRILLE, fond=0.55):
    """x qui tourne : son volume bat f fois par seconde (une toupie, une vrille)."""
    t = np.arange(len(x)) / SR
    return x * (fond + (1 - fond) * (0.5 + 0.5 * np.sin(2 * np.pi * f * t)))


def poser_fin(p, x, t, g):
    """Pose x de facon qu'il finisse a l'instant t (s) : une montee a l'envers qui aboutit sur un coup."""
    debut = t - len(x) / SR
    if debut < 0:
        x, debut = x[n_(-debut):], 0.0
    poser(p, x, debut, g)


def crescent(variante):
    """Crescent Rose, le tir (son arme, Chasse ; Ruby a genou, l'oeil dans la lunette) : un tir de gros calibre (le coup,
    le canon dessous, un punch d'anime, le grave, le claquement de la balle), sur le sceau de la Chasse ; la culasse qui
    ejecte la douille a 0,2 s et la douille qui tinte au sol. Trois variantes (des tirs enchaines)."""
    p = piste(2.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.6)
    poser_crete(p, piece(RUBY["tir"][variante]), 0.01, 0.9)                                              # le coup
    poser_crete(p, fondu(filtre(piece(RUBY["canon"]), "lowpass", 2500), 1.4), 0.012, 0.7)               # le calibre
    poser_crete(p, fondu(piece(RUBY["punch"], 0.05, 0.4), 0.3), 0.012, 0.3)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.0), 0.015, 0.6)                                          # le grave
    claque = piece(EPINE["claque"])
    poser_crete(p, coupe(filtre(claque[n_(0.15):n_(0.27)], "highpass", 2500), 0.04), 0.008, 0.3)        # la balle
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), (1.0, 0.94, 1.06)[variante]), 0.08), 0.2, 0.45)  # la culasse
    poser_crete(p, coupe(piece(EPEE["declic"]), 0.05), 0.24, 0.3)
    douille = filtre(piece(RUBY["douille"], 0.27 + 0.5 * variante, 0.9 + 0.5 * variante), "highpass", 1500)
    poser(p, fondu(douille, 0.6), 0.55, 0.3)                                                             # la douille
    return p


def crescent_impact(variante):
    """Une balle de Crescent Rose qui touche une creature (joue la ou elle frappe) : le choc sourd dans le corps."""
    p = piste(0.8)
    poser_crete(p, fondu(vitesse(piece(RUBY["chair"], 0.0, 0.6), (1.0, 1.1)[variante]), 0.5), 0.03, 0.8)
    poser_crete(p, fondu(piece(YUMI["chair"], 0.0, 0.4), 0.3), 0.03, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.4), 0.03, 0.5)
    return p


def crescent_sol(variante):
    """Une balle de Crescent Rose dans le decor : l'impact sur la pierre, des eclats, et un ricochet qui siffle."""
    p = piste(0.9)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.0 + 0.29 * variante, 0.07 + 0.29 * variante), 0.05), 0.02, 0.8)
    poser(p, fondu(filtre(piece(EPEE["graviers"], 0.18, 0.5), "lowpass", 9000), 0.3), 0.02, 0.35)
    ricochet = filtre(vitesse(piece(EPEE["jet"], 0.34, 0.75), 1.8 + 0.2 * variante), "highpass", 1500)
    poser(p, fondu(montee(ricochet, 0.01), 0.22), 0.04, 0.35)
    return p


def petales_rapide(variante):
    """Explosion de Petales, la ruee (actif, Chasse) : l'explosion de petales au depart (un souffle d'air, le feuillage
    qui s'envole, le papier qui claque), puis la vrille (la faux qui fend l'air et les petales qui battent pres de cinq
    fois par seconde, au rythme de ses tours) jusqu'a 0,6 s, et les petales qui retombent a l'arrivee."""
    p = piste(1.6)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.6)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.8), 0.6), 0.02, 0.6)                          # l'explosion
    poser_crete(p, fondu(piece(RUBY["papier_vif"]), 0.6), 0.04, 0.45)
    poser(p, fondu(montee(piece(RUBY["feuillage"], 0.4, 1.4), 0.04), 0.9), 0.0, 0.5)
    vrille = tourne(filtre(vitesse(piece(RUBY["faux_longue"]), (1.1, 1.18)[variante]), "highpass", 300))
    poser(p, fondu(montee(vrille, 0.05), 0.7), 0.08, 0.6)                                                # la vrille
    papier = tourne(piece(RUBY["papier"], 0.4 + 0.8 * variante, 1.3 + 0.8 * variante), fond=0.35)
    poser(p, fondu(montee(papier, 0.05), 0.8), 0.1, 0.35)
    poser(p, fondu(filtre(piece(RUBY["papier_vif"], 0.3, 1.2), "highpass", 1500), 0.8), 0.6, 0.3)       # l'arrivee
    return p


def petales_impact(variante):
    """La ruee de Ruby qui touche un adversaire (joue la ou il est) : la faux qui fend l'air et tranche, la chair, et
    une gerbe de petales."""
    p = piste(1.0)
    poser_crete(p, coupe(piece(RUBY["faux"]), 0.12), 0.0, 0.5)
    poser_crete(p, fondu(piece(RUBY["lame"], 0.1 + 0.0 * variante, 0.6), 0.45), 0.03, 0.8)
    poser_crete(p, fondu(vitesse(piece(RUBY["chair"], 0.0, 0.6), (1.0, 0.92)[variante]), 0.5), 0.035, 0.6)
    poser_crete(p, fondu(piece(RUBY["papier_vif"]), 0.7), 0.06, 0.35)
    return p


def petales_lent(variante):
    """Explosion de Petales, la lente (actif, Chasse) : Ruby se defait en petales et disparait, un souffle leger,
    le feuillage qui tourbillonne, le papier qui bruisse, sur le sceau de la Chasse."""
    p = piste(1.8)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(piece(RUBY["fantome"], 0.55, 1.6), 0.03), 1.0), 0.0, 0.5)
    poser(p, fondu(montee(piece(RUBY["feuillage"], 0.45 + 0.2 * variante, 1.5), 0.05), 1.0), 0.02, 0.45)
    poser(p, fondu(montee(piece(RUBY["papier"], 1.0 + 0.6 * variante, 2.2 + 0.6 * variante), 0.1), 1.1), 0.05, 0.3)
    return p


def petales_lent_fin(variante):
    """Ruby reapparait (fin de l'Explosion de Petales lente) : un petit souffle, et les petales qui retombent."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.5), 0.4), 0.02, 0.5)
    poser(p, fondu(filtre(piece(RUBY["papier_vif"], 0.1 + 0.3 * variante, 1.0), "highpass", 1200), 0.8), 0.03, 0.4)
    return p


VERRE = (1.0, 14.5, 843.4)     # le verre de cristal frotte : le passage tenu (s) et sa note mesuree (Hz)


def lumiere_argent(d):
    """Le faisceau des Yeux d'Argent : un accord tenu en la majeur (la, do#, mi, la), tres aigu. Le chant d'un verre de
    cristal frotte, accorde sur chacune des quatre notes, et pris a quatre endroits du passage pour qu'elles vivent
    chacune a leur facon."""
    debut, fin, f_verre = VERRE
    src = entier("verre", debut, fin)
    n = n_(d)
    x = np.zeros(n)
    for k, (f, g) in enumerate(((880.0, 1.0), (1108.7, 0.7), (1318.5, 0.6), (1760.0, 0.4))):
        y = prolonge(accorde(src[n_(2.5 * k):], f_verre, f), n)
        x += g * y / (np.abs(y).max() + 1e-9)
    return x / 2.7


def yeux(variante):
    """Les Yeux d'Argent (passif, Chasse), cales sur l'animation (Ruby.java : la lumiere se rassemble 12 ticks, l'eclair
    a 0,6 s, le faisceau 1,5 s) : des cloches a l'envers qui montent vers l'eclair et un coeur qui bat ; l'eclair, un
    grand coup de lumiere (un eclat de puissance, un souffle d'air, le poids), une harpe qui monte et des cloches en la
    majeur ; puis le faisceau, un accord tres aigu qui scintille et s'eteint."""
    p = piste(3.0)
    cloches = accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 2.6 + 0.8 * variante), 527.0, 440.0)
    poser_fin(p, montee(cloches[::-1], 0.3), 0.6, 0.35)                                                   # elle monte
    poser_crete(p, fondu(piece(TAKUMI["coeur"], depuis_crete=True), 0.35), 0.15, 0.3)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.6), 0.6, 0.8)                               # l'eclair
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 1.4), 0.6, 0.55)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.9), 0.6, 0.5)
    harpe = accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0)
    poser(p, fondu(harpe, 1.5), 0.6, 0.35)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8, 3.0), 527.0, 440.0), 1.8), 0.62, 0.3)
    poser(p, fondu(montee(lumiere_argent(1.7), 0.08), 1.7), 0.62, 0.12)                                  # le faisceau
    return p


def yeux_pierre(variante):
    """Un ennemi frappe par les Yeux d'Argent (joue la ou il est) : il se petrifie un instant, la pierre qui craque."""
    p = piste(1.0)
    poser(p, fondu(montee(piece(RUBY["roche"], 0.1 + 0.5 * variante, 0.9 + 0.5 * variante), 0.02), 0.8), 0.0, 0.6)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.0, 0.07), 0.05), 0.02, 0.5)
    return p


def ruby_ult(variante):
    """Le Rush du Chaperon Rouge, le depart (ultime, Chasse) : une grande explosion de roses (un souffle d'air, le
    feuillage et les petales qui s'envolent, le papier qui claque), un vent qui se leve et siffle, sur le sceau de la
    Chasse. Le vent de la course a son son (ruby_ult_rush)."""
    p = piste(2.6)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 1.6), 0.03, 0.8)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.9), 0.03, 0.5)
    poser(p, fondu(montee(piece(RUBY["feuillage"], 0.3, 1.8), 0.03), 1.5), 0.0, 0.6)
    poser_crete(p, fondu(piece(RUBY["papier_vif"]), 1.0), 0.06, 0.5)
    poser(p, fondu(montee(piece(RUBY["papier"], 0.4 + 1.0 * variante, 2.4 + 1.0 * variante), 0.05), 1.8), 0.05, 0.4)
    poser(p, fondu(montee(piece(RUBY["sifflement"], 0.1, 2.0), 0.2), 1.6), 0.15, 0.4)
    return p


RUSH = 15.0            # le Rush du Chaperon Rouge dure 15 s (Ruby.java)


def ruby_ult_rush():
    """Le vent de la course (15 s, attache a Ruby) : le vent qui file, et des petales qui battent par bouffees."""
    p = piste(RUSH)
    vent = piece(RUBY["vent_rush"])
    while len(vent) < n_(RUSH):
        vent = np.concatenate([vent, piece(RUBY["tempete"])])
    vent = filtre(vent[:n_(RUSH)], "highpass", 200)
    poser(p, vent, 0.0, 0.7)
    t = 0.3
    k = 0
    while t < RUSH - 1.2:
        bouffee = piece(RUBY["papier"], 0.4 + (0.7 * k) % 3.5, 1.2 + (0.7 * k) % 3.5)
        poser(p, fondu(montee(bouffee, 0.1), 0.8), t, 0.25)
        t += 1.1 + 0.3 * ((k * 7) % 3)
        k += 1
    p = montee(p, 0.4)
    p[-n_(1.0):] *= np.linspace(1, 0, n_(1.0)) ** 1.5
    return p


def ruby():
    """Les sons de Ruby Rose, refaits selon la bible et cales sur ses animations : Crescent Rose (le tir, trois
    variantes ; la balle qui touche une creature, ou le decor), l'Explosion de Petales rapide (la ruee, la frappe) et
    lente (elle disparait, elle reapparait), les Yeux d'Argent (l'eclair, l'ennemi petrifie) et le Rush du Chaperon Rouge
    (le depart et le vent de la course)."""
    sons = {}
    for v in range(3):
        sons[f"ruby_crescent_{v + 1}"] = bible.ogive(crescent(v), "actif", "chasse")
    for v in range(2):
        n = v + 1
        sons[f"ruby_crescent_impact_{n}"] = bible.ogive(crescent_impact(v), "passif", "chasse")
        sons[f"ruby_crescent_sol_{n}"] = bible.ogive(crescent_sol(v), "interface", "chasse")
        sons[f"ruby_petales_rapide_{n}"] = bible.ogive(petales_rapide(v), "actif", "chasse")
        sons[f"ruby_petales_impact_{n}"] = bible.ogive(petales_impact(v), "actif", "chasse")
        sons[f"ruby_petales_lent_{n}"] = bible.ogive(petales_lent(v), "actif", "chasse")
        sons[f"ruby_petales_lent_fin_{n}"] = bible.ogive(petales_lent_fin(v), "passif", "chasse")
        sons[f"ruby_yeux_{n}"] = bible.ogive(yeux(v), "passif", "chasse")
        sons[f"ruby_yeux_pierre_{n}"] = bible.ogive(yeux_pierre(v), "passif", "chasse")
        sons[f"ruby_ult_{n}"] = bible.ogive(ruby_ult(v), "ultime", "chasse")
    sons["ruby_ult_rush"] = bible.ogive(ruby_ult_rush(), "interface", "chasse")
    return sons


WEISS = {
    "givre": f"{S20}/David Dumais Audio - Ice & Frost Magic 1/Magic_Spells_CastLong_Frost03.flac",
    "glace_sort": f"{S20}/David Dumais Audio - Ice & Frost Magic 1/Magic_Spells_CastShort_Ice_General24.flac",
    "glace_impact": f"{S20}/David Dumais Audio - Ice & Frost Magic 1/Magic_Spells_Impact_Ice13.flac",
    "glace_epaisse": f"{S17}/Mindful Audio - Elements - Ice/thick ice hits impacts debris bright 03.flac",     # coups a 0 et 1,6 s
    "glace_glisse": f"{S19}/Soundopolis - Icy Snow 2 HD/Icicle_Sliding on Ice_Fienup_001_SIS2.flac",
    "glace_eclats": f"{S19}/Soundopolis - Icy Snow 2 HD/Ice_Impact_Debris_Heavy_Single_Fienup_015_SIS2.flac",
    "elec_sort": f"{S20}/David Dumais Audio - Electricity Magic 1/Magic_Spells_CastShort_Electricity_General08.flac",
    "elec_impact": f"{S20}/David Dumais Audio - Electricity Magic 1/Magic_Spells_Impact_Electricity25.flac",
    "elec_long": f"{S20}/David Dumais Audio - Electricity Magic 1/Magic_Spells_CastLong_Electricity11.flac",
    "poussee": f"{S20}/David Dumais Audio - Spells Magic 1/Magic_Spells_CastShort_Push14.flac",
    "creation": f"{S20}/David Dumais Audio - Spells Magic 1/Magic_Spells_Impact_Creation20.flac",
    "sombre": f"{S20}/David Dumais Audio - Spells Magic 1/Magic_Spells_CastLong_Combo_Dark02.flac",
    "transformation": f"{S20}/David Dumais Audio - Magic Sound FX Pack 1/Magic_Transformation03.flac",
    "verre_ton": f"{S24}/Mechanical Wave - Glass/GLASTonl_Dark Tone Thrill_07_MWSFX_GL.flac",
    "nappe": RUBY["harpe"].replace("Harp_Glissando_10b", "Synth_Pad_12"),                                      # la m7
    "cotte": EPEE["cotte"],
}
DUSTS = ("rouge", "bleu", "jaune", "cyan", "blanc", "violet")     # l'ordre de Weiss.java


def glyphe(p, t, g, variante, grave=False):
    """Le signe des Schnee qui apparait a t : une creation magique, un anneau de verre en la (ou en mi), des eclats de
    cristal ; grave : une poussee sourde dessous (les grands signes)."""
    poser_crete(p, fondu(piece(WEISS["creation"]), 0.8), t + 0.02, 0.5 * g)
    anneau = accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, (1760.0, 1318.5)[variante])
    poser(p, fondu(filtre(anneau, "highpass", 600), 1.2), t, 0.35 * g)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.9), t + 0.05, 0.4 * g)
    if grave:
        poser_crete(p, fondu(piece(WEISS["poussee"]), 0.9), t + 0.05, 0.45 * g)


def weiss_glyphs(type_, variante):
    """Glyphs, le signe commun aux six Dust (joue au lancer par le moteur) : le signe des Schnee qui apparait ; le type 2,
    plus grand, a une poussee sourde dessous. Chaque Dust joue en plus son bruitage, cale sur son animation."""
    p = piste(1.4)
    glyphe(p, 0.0, 1.0, variante, grave=type_ == 2)
    return p


def myrtenaster(variante):
    """Myrtenaster change de Dust : le barillet qui tourne d'un cran (deux declics) et le cristal qui tinte."""
    p = piste(0.7)
    poser_crete(p, coupe(vitesse(piece(EPEE["declic"]), (1.0, 1.1)[variante]), 0.05), 0.01, 0.7)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), (1.15, 1.25)[variante]), 0.05), 0.07, 0.5)
    anneau = accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, (3520.0, 2637.0)[variante])
    poser(p, fondu(filtre(anneau, "highpass", 1500), 0.5), 0.08, 0.2)
    return p


def g1_rouge(variante):
    """Glyphs 1, Dust rouge (Weiss.java fireSlash) : elle arme, et a 0,2 s le grand coup en diagonale dans le vide ; la
    lame s'embrase (l'allumage, une torche qui fend l'air) et le feu reste sur elle."""
    p = piste(1.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.0, 0.92)[variante]), 0.15), 0.2, 0.6)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.2), 0.21, 0.8)
    poser_crete(p, fondu(piece(TAKUMI["torche"]), 0.8), 0.2, 0.6)
    poser(p, fondu(montee(piece(TAKUMI["braises"], 0.5 + 1.0 * variante, 2.0 + 1.0 * variante), 0.2), 1.4), 0.3, 0.3)
    return p


def g1_bleu(variante):
    """Glyphs 1, Dust bleue (iceBlade) : des eclats de glace convergent vers la lame (une glace a l'envers qui monte),
    la main glisse sur la lame de 0,3 a 0,7 s (la glace qui crisse) et a 0,7 s la glace prend sur elle."""
    p = piste(2.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    poser_fin(p, montee(piece(WEISS["glace_sort"], 0.0, 0.9)[::-1], 0.1), 0.7, 0.5)
    poser(p, fondu(montee(piece(WEISS["glace_glisse"], 0.0 + 0.2 * variante, 0.45 + 0.2 * variante), 0.05), 0.4), 0.3, 0.45)
    poser_crete(p, fondu(piece(WEISS["glace_impact"]), 1.2), 0.72, 0.8)
    poser_crete(p, fondu(piece(WEISS["glace_eclats"], 0.2, 1.0), 0.6), 0.74, 0.4)
    return p


def plante(p, t, variante):
    """Weiss plante Myrtenaster dans le sol a t : l'acier dans la pierre, le poids."""
    poser(p, piece(MARTH["acier_pierre"], depuis_crete=True), t, 0.8)
    poser(p, filtre(piece(MARTH[("roche_a", "roche_b")[variante]], depuis_crete=True), "lowpass", 3500), t + 0.004, 0.4)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), t, 0.5)


def g1_jaune(variante):
    """Glyphs 1, Dust jaune (plantSword, speedZone) : l'epee plantee a 0,3 s, l'onde du signe qui part de la pointe en
    crepitant, la zone de vitesse qui s'eveille (une electricite qui file)."""
    p = piste(2.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    plante(p, 0.3, variante)
    poser_crete(p, fondu(piece(WEISS["elec_sort"]), 1.4), 0.34, 0.6)
    poser(p, fondu(montee(filtre(piece(EPINE["etincelles"], 0.2 + 0.4 * variante, 1.4 + 0.4 * variante), "highpass", 2000), 0.05), 1.2), 0.32, 0.3)
    poser(p, fondu(montee(piece(RUBY["sifflement"], 0.2, 1.3), 0.1), 1.0), 0.35, 0.3)
    return p


def g1_cyan(variante):
    """Glyphs 1, Dust cyan (plantSword, barriere) : l'epee plantee a 0,3 s fait surgir d'un coup la barriere de verre
    (le verre qui se forme, un ton de verre), le signe cyan dessus."""
    p = piste(2.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    plante(p, 0.3, variante)
    poser_fin(p, fondu(piece(TAKUMI["verre_inverse"]), 1.5), 0.32, 0.4)
    poser_crete(p, fondu(piece(WEISS["verre_ton"]), 1.6), 0.33, 0.6)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 1.0), 0.34, 0.5)
    glyphe(p, 0.32, 0.6, variante)
    return p


def g1_blanc(variante):
    """Glyphs 1, Dust blanche (tapBlade) : une pichenette sur la lame a 0,35 s, qui sonne et rebondit quatre fois
    (0,35, 0,45, 0,55, 0,65 s), de plus en plus doucement, en la ; une lueur blanche reste."""
    p = piste(1.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(piece(EPEE["declic"]), 0.04), 0.35, 0.6)
    anneau = filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, (1760.0, 1760.0)[variante]), "highpass", 600)
    for k, g in enumerate((1.0, 0.7, 0.5, 0.35)):
        poser(p, fondu(anneau, 1.2 - 0.2 * k), 0.35 + 0.1 * k, 0.5 * g)
    poser(p, fondu(montee(lumiere_argent(1.0), 0.05), 1.0), 0.36, 0.06)
    return p


def g1_violet(variante):
    """Glyphs 1, Dust violette (heavyBlade) : a 0,2 s la lame tombe vers le sol, lourde (une poussee grave, le poids,
    un souffle sombre) ; de 0,45 a 1,05 s elle la remonte en tremblant (un grondement sombre qui tremble)."""
    p = piste(1.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    poser_crete(p, fondu(vitesse(piece(WEISS["poussee"]), (0.85, 0.8)[variante]), 1.0), 0.2, 0.8)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.2, 0.6)
    tremble = tourne(filtre(piece(WEISS["sombre"], 0.8, 1.6), "lowpass", 3000), f=11.0, fond=0.3)
    poser(p, fondu(montee(tremble, 0.15), 0.7), 0.45, 0.45)
    return p


def glace_prison(variante):
    """La cage de glace (Dust bleue, le coup suivant ; joue la ou est l'ennemi) : la glace epaisse qui se referme, des
    eclats, le givre."""
    p = piste(1.4)
    poser(p, fondu(piece(WEISS["glace_epaisse"], 0.0 + 1.6 * variante, 0.5 + 1.6 * variante), 0.45), 0.02, 0.8)
    poser_crete(p, fondu(piece(WEISS["glace_impact"]), 1.0), 0.04, 0.6)
    poser_crete(p, fondu(piece(WEISS["glace_eclats"], 0.2, 1.0), 0.6), 0.08, 0.4)
    return p


def recul(variante):
    """Le coup suivant de la Dust blanche (Recul III ; joue la ou est l'ennemi) : un souffle qui projette, l'anneau."""
    p = piste(1.2)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.9), 0.8), 0.03, 0.8)
    anneau = filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, 1760.0), "highpass", 600)
    poser(p, fondu(anneau, 0.9), 0.02, 0.3)
    return p


def lenteur(variante):
    """Le coup suivant de la Dust violette (Lenteur II ; joue la ou est l'ennemi) : un poids sombre qui descend."""
    p = piste(1.2)
    poser(p, fondu(glisse(piece(WEISS["sombre"], 0.1, 1.2), 1.0, 0.6), 0.9), 0.0, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), 0.03, 0.5)
    return p


def g2_rouge(variante):
    """Glyphs 2, Dust rouge (fireArrow) : le signe rouge devant elle, l'estoc a 0,25 s, et a 0,35 s la fleche de feu
    qui sort du signe (l'allumage, une torche qui file)."""
    p = piste(1.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.25), 0.1), 0.25, 0.5)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.0), 0.36, 0.7)
    poser_crete(p, fondu(vitesse(piece(TAKUMI["torche"]), (1.15, 1.25)[variante]), 0.8), 0.36, 0.7)
    poser_crete(p, fondu(piece(TAKUMI["feu_volute"]), 1.0), 0.4, 0.35)
    return p


def weiss_feu_zone(variante):
    """La fleche de feu tombe (Dust rouge, type 2 ; joue la ou elle tombe) : la zone de 5 x 5 s'embrase d'un coup."""
    p = piste(1.8)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.2), 0.03, 0.8)
    poser_crete(p, fondu(piece(TAKUMI["feu_grondant"]), 1.2), 0.05, 0.6)
    poser(p, fondu(montee(piece(TAKUMI["braises"], 0.5 + 1.0 * variante, 2.3 + 1.0 * variante), 0.1), 1.6), 0.1, 0.45)
    return p


def g2_bleu(variante):
    """Glyphs 2, Dust bleue (pirouetteRink) : elle tourne sur un pied de 0,15 a 0,95 s (une lame qui crisse sur la glace
    en tournant), et la patinoire s'etend en anneaux toutes les 0,1 s de 0,15 a 0,65 s (la glace qui prend)."""
    p = piste(2.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    patin = tourne(piece(WEISS["glace_glisse"], 0.0, 1.0), f=2.5, fond=0.4)
    poser(p, fondu(montee(patin, 0.05), 0.85), 0.15, 0.5)
    for k in range(6):
        eclat = piece(WEISS["glace_eclats"], 0.3, 0.7)
        poser_crete(p, coupe(vitesse(eclat, 1.0 + 0.06 * k + 0.03 * variante), 0.12), 0.15 + 0.1 * k, 0.25 + 0.05 * k)
    poser(p, fondu(montee(piece(WEISS["givre"], 0.1, 1.3), 0.1), 1.2), 0.15, 0.45)
    return p


def g2_jaune(variante):
    """Glyphs 2, Dust jaune (kneelLightning) : un genou a terre, la charge monte sur le signe des 0,2 s, et a 0,5 s les
    eclairs tombent sur les ennemis (le coup electrique, la decharge, le poids ; le tonnerre est celui de Minecraft)."""
    p = piste(2.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    poser_fin(p, montee(piece(WEISS["elec_long"], 0.2 + 0.5 * variante, 0.6 + 0.5 * variante), 0.1), 0.5, 0.45)
    poser_crete(p, fondu(piece(WEISS["elec_impact"], 0.0, 1.2), 1.0), 0.5, 0.8)
    poser_crete(p, fondu(piece(EPINE["decharge"]), 1.1), 0.5, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.5, 0.5)
    return p


def g2_cyan(variante):
    """Glyphs 2, Dust cyan (glassCircle) : le cercle de verre se forme, puis cinq estocs (0,2 a 1,0 s) et une fleche qui
    sort du verre 0,1 s apres chacun (le verre qui tinte, la fleche qui file)."""
    p = piste(2.2)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.35)
    poser_crete(p, fondu(piece(WEISS["verre_ton"]), 1.0), 0.04, 0.25)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.7), 0.05, 0.25)
    anneau = filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, 2637.0), "highpass", 1200)
    for k in range(5):
        t0 = 0.2 + 0.2 * k
        poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.3 + 0.04 * k), 0.06), t0, 0.5)
        poser(p, coupe(fondu(anneau, 0.3), 0.12), t0 + 0.1, 0.45)
        fleche = filtre(piece(TAKUMI["tir_arc"], 0.6, 1.0), "highpass", 800)
        poser_crete(p, coupe(vitesse(fleche, 1.1 + 0.03 * k + 0.05 * variante), 0.1), t0 + 0.11, 0.6)
    return p


def g2_blanc(variante):
    """Glyphs 2, Dust blanche (holdThen ; joue la ou est l'ennemi) : il est retenu sur le signe une seconde (un signe
    clair qui bourdonne et monte), puis a 1,05 s il s'envole de 10 blocs (un grand souffle, un vent qui siffle)."""
    p = piste(2.4)
    glyphe(p, 0.0, 0.8, variante)
    poser(p, fondu(montee(piece(TAKUMI["carillon"], 1.5, 2.6), 0.3), 1.0), 0.05, 0.3)
    poser_fin(p, montee(piece(RUBY["souffle_air"], 0.0, 0.8)[::-1], 0.2), 1.05, 0.35)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 1.2), 1.07, 0.9)
    poser(p, fondu(montee(piece(RUBY["sifflement"], 0.2, 1.4), 0.05), 1.1), 1.08, 0.4)
    return p


def g2_violet(variante):
    """Glyphs 2, Dust violette (holdThen, sink ; joue la ou est l'ennemi) : il est retenu sur le signe une seconde (un
    signe sombre qui gronde et descend), puis a 1,05 s le sol s'ouvre sous lui (la pierre qui s'effondre, le poids)."""
    p = piste(2.6)
    glyphe(p, 0.0, 0.6, variante, grave=True)
    poser(p, fondu(montee(glisse(piece(WEISS["sombre"], 0.1, 1.3), 1.0, 0.75), 0.2), 1.0), 0.05, 0.45)
    poser(p, fondu(montee(piece(RUBY["roche"], 0.1 + 0.5 * variante, 1.4 + 0.5 * variante), 0.01), 1.2), 1.05, 0.7)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 1.0), 1.06, 0.8)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.0, 0.07), 0.05), 1.07, 0.5)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.0), 1.07, 0.5)
    return p


def weiss_ult(variante):
    """L'Invocation, le lancer (ultime, Destruction ; le menu du choix s'ouvre) : le grand signe d'invocation s'eveille
    (le signe des Schnee, une transformation magique, une nappe en la mineur, le poids), sur le sceau de la Destruction."""
    p = piste(3.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    glyphe(p, 0.0, 1.0, variante, grave=True)
    poser_crete(p, fondu(piece(WEISS["transformation"]), 2.4), 0.5, 0.6)
    poser(p, fondu(montee(piece(WEISS["nappe"], 7.0 + 2.0 * variante, 10.0 + 2.0 * variante), 0.5), 2.6), 0.1, 0.45)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 1.0), 0.04, 0.5)
    return p


def weiss_invoque(variante):
    """L'Invocation, le rappel (ultime ; l'ennemi choisi revient dans son equipe) : le chevalier blanc surgit du signe
    (une creation magique, le poids, l'armure qui claque, la lame qui sort)."""
    p = piste(2.6)
    glyphe(p, 0.0, 0.9, variante, grave=True)
    poser_crete(p, fondu(piece(EPINE["boom_metal"], 0.5, 2.5), 1.8), 0.08, 0.6)
    poser_crete(p, fondu(piece(WEISS["cotte"]), 0.6), 0.25, 0.6)
    poser_crete(p, fondu(piece(EPEE["frappe_metal"], 0.3, 1.6), 1.0), 0.28, 0.5)
    poser_crete(p, fondu(piece(EPEE["degaine"], 4.25, 5.6), 1.0), 0.5, 0.45)
    return p


def weiss():
    """Les sons de Weiss Schnee, refaits selon la bible (voie de la Destruction) et cales sur ses animations : le signe
    commun des Glyphs (type 1 et 2), un bruitage par Dust pour chaque type, les coups suivants (cage de glace, Recul,
    Lenteur), la zone de feu, Myrtenaster qui change de Dust, et l'Invocation (le lancer, le rappel)."""
    sons = {}
    rangs = {"g1_rouge": g1_rouge, "g1_bleu": g1_bleu, "g1_jaune": g1_jaune, "g1_cyan": g1_cyan, "g1_blanc": g1_blanc,
             "g1_violet": g1_violet, "g2_rouge": g2_rouge, "g2_bleu": g2_bleu, "g2_jaune": g2_jaune, "g2_cyan": g2_cyan,
             "g2_blanc": g2_blanc, "g2_violet": g2_violet}
    for v in range(2):
        n = v + 1
        sons[f"weiss_glyphs1_{n}"] = bible.ogive(weiss_glyphs(1, v), "interface", "destruction")
        sons[f"weiss_glyphs2_{n}"] = bible.ogive(weiss_glyphs(2, v), "interface", "destruction")
        sons[f"weiss_myrtenaster_{n}"] = bible.ogive(myrtenaster(v), "interface", "destruction")
        for cle, recette in rangs.items():
            sons[f"weiss_{cle}_{n}"] = bible.ogive(recette(v), "actif", "destruction")
        sons[f"weiss_glace_prison_{n}"] = bible.ogive(glace_prison(v), "actif", "destruction")
        sons[f"weiss_recul_{n}"] = bible.ogive(recul(v), "passif", "destruction")
        sons[f"weiss_lenteur_{n}"] = bible.ogive(lenteur(v), "passif", "destruction")
        sons[f"weiss_feu_zone_{n}"] = bible.ogive(weiss_feu_zone(v), "passif", "destruction")
        sons[f"weiss_ult_{n}"] = bible.ogive(weiss_ult(v), "ultime", "destruction")
        sons[f"weiss_ult_invoque_{n}"] = bible.ogive(weiss_invoque(v), "ultime", "destruction")
    return sons


BLAKE = {
    "rugissement": f"{S24}/Chupapsound - Essential Scifi/GRWL ROAR ANGRY.flac",                                   # crete 0,81
    "feulement": f"{S20}/Audiomeals - Dark Creature Sounds/Creature Snarl 2_Mono.flac",                            # crete 0,37
    "souffle_hostile": f"{S18}/Airborne Sound - Variety 1 Sound Effects/Breaths,Male,Exhale,Ghost,Evil,Hostile,Snarl,1.flac",
    "ombre": f"{S26}/Epic Stock Media - Anime Game/DSGNMisc_Misc Monster Tentacle Modulated Creature Shadow Abstract Swept Wobble Lfo 02_ESM_AG.flac",
    "goutte": f"{S26}/344 Audio - Elemental Palette Designed Vol. 1/WATRMisc_Water, Liquid Impact, Bubble, Sci Fi, Hit 04_344 Audio_Elemental Palette Designed Vol 1.flac",
    "eclabousse": f"{S26}/Epic Stock Media - Tower Defense Game/WOODImpt_Hit Blood Spill Splat Wood Impact Light Hit Squelch Small Thump 03_ESM_TDG.flac",
    "vie": f"{S19}/Sound Spark LLC – Magic Spells, Buffs and Attacks/Dark_Spell_Life_Tap_03.flac",           # crete 0,17
    "energie_sombre": f"{S23}/Rogue Waves - Druid Magic/MAGEvil_Dark Spell Dark Energy Attack_RogueWaves_DruidMagic.flac",
    "fantome": f"{S20}/Fox Audio Post-Production - Ghost Whoosh – Male&Female/SFX_Ghost_Whoosh_Male_03.flac",  # crete 1,43
    "bois": f"{S26}/344 Audio - Historical Weapons Vol. 2/WEAPBlnt_Spear And Stick Impact, Wooden MKH 2_344 Audio_Medieval Weapons Vol 2.flac",
    "verre_sombre": WEISS["verre_ton"],
}


def gambol_mode(variante):
    """Gambol Shroud change de forme (couperet, katana, pistolet) : un declic, la lame qui glisse, le verrou."""
    p = piste(0.8)
    poser_crete(p, coupe(vitesse(piece(EPEE["declic"]), (1.0, 0.92)[variante]), 0.05), 0.01, 0.6)
    glisse_ = filtre(piece(EPEE["degaine"], 4.4, 4.75), "highpass", 1500)
    poser(p, fondu(montee(vitesse(glisse_, 1.4), 0.02), 0.25), 0.04, 0.4)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), (1.1, 1.0)[variante]), 0.06), 0.24, 0.7)
    return p


def gambol_katana(variante):
    """Gambol Shroud, le lancer du katana (Blake.java : armement 4 ticks, la lame part a 0,2 s) : le bras qui arme,
    la lame qui part et le ruban qui claque derriere elle, puis la lame qui tournoie en vol, sur le sceau de la
    Nihilite."""
    p = piste(1.6)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_fin(p, montee(filtre(piece(RUBY["faux"], 0.0, 0.12), "lowpass", 3000), 0.05), 0.2, 0.25)       # elle arme
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.0, 1.08)[variante]), 0.15), 0.2, 0.8)             # la lame part
    poser_crete(p, coupe(piece(EPEE["corde"]), 0.2), 0.24, 0.55)                                           # le ruban
    vol = tourne(filtre(vitesse(piece(RUBY["faux_longue"]), 1.3), "highpass", 600), f=3.0, fond=0.3)
    poser(p, fondu(montee(vol, 0.05), 0.7), 0.25, 0.4)                                                    # elle tournoie
    return p


def katana_plante(variante):
    """La lame lancee se plante (joue la ou elle touche) : le coup sec dans le bloc, la lame qui vibre."""
    p = piste(0.9)
    poser(p, fondu(piece(BLAKE["bois"], 0.0 + 0.6 * variante, 0.4 + 0.6 * variante), 0.35), 0.0, 0.8)
    anneau = filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, 1318.5), "highpass", 800)
    poser(p, fondu(tourne(anneau, f=18.0, fond=0.3), 0.6), 0.01, 0.25)
    return p


def blake_ruee(variante):
    """La ruee vers la lame (quelques ticks) : Blake file le long du ruban, une ombre qui passe et le ruban qui se
    rembobine."""
    p = piste(0.9)
    fantome = vitesse(piece(BLAKE["fantome"], 0.9, 1.8), 1.6 + 0.1 * variante)
    poser(p, fondu(montee(fantome, 0.02), 0.45), 0.0, 0.7)
    poser(p, fondu(montee(vitesse(piece(EPEE["ruban"], 1.38, 1.8), 1.6), 0.02), 0.3), 0.0, 0.4)
    return p


def katana_rattrape(variante):
    """Elle rattrape la lame au bout de la ruee : un petit coup d'air, la poignee qui claque dans sa main."""
    p = piste(0.6)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.3), 0.08), 0.0, 0.35)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), (1.2, 1.3)[variante]), 0.05), 0.04, 0.8)
    poser_crete(p, coupe(piece(EPEE["declic"]), 0.04), 0.06, 0.4)
    return p


def gambol_tir(variante):
    """Gambol Shroud, le tir au pistolet (tenu a deux mains) : un tir plus leger que Crescent Rose, la culasse, et
    une ombre dans l'echo, sur le sceau de la Nihilite."""
    p = piste(1.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, vitesse(piece(RUBY["tir"][(1, 2)[variante]]), 1.1), 0.01, 0.9)
    poser_crete(p, fondu(piece(RUBY["punch"], 0.05, 0.35), 0.25), 0.012, 0.25)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), 1.3), 0.05), 0.12, 0.45)
    poser_crete(p, fondu(filtre(piece(BLAKE["vie"]), "highpass", 800), 0.6), 0.05, 0.2)
    return p


def ombre(variante):
    """L'Ombre (actif, Nihilite), calee sur la revelation (Blake.java : silhouettes violettes, puis jambes, corps, bras
    et tete reviennent a 0,3, 0,45, 0,6 et 0,75 s, l'eclat final a 0,8 s) : l'ombre qui se dedouble, quatre eclats
    sombres de plus en plus hauts, puis l'ombre qui se brise et les copies qui partent."""
    p = piste(2.0)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.6)
    poser(p, fondu(montee(piece(BLAKE["ombre"], 0.0, 0.9), 0.03), 0.8), 0.0, 0.6)                          # elle se dedouble
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.0, 0.6), 0.5), 0.1, 0.4)
    vie = coupe(piece(BLAKE["vie"], 0.0, 0.5), 0.1)
    for k, t0 in enumerate((0.3, 0.45, 0.6, 0.75)):
        poser_crete(p, vitesse(vie, 1.0 + 0.12 * k + 0.05 * variante), t0, 0.35 + 0.05 * k)                 # les eclats
    poser_crete(p, fondu(piece(BLAKE["verre_sombre"]), 1.0), 0.8, 0.6)                                     # elle se brise
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.9, 1.9), 0.9), 0.82, 0.5)
    poser(p, fondu(montee(vitesse(piece(BLAKE["fantome"], 1.0, 2.0), 1.3), 0.05), 0.7), 0.85, 0.35)       # les copies partent
    return p


def ombre_dissipe(variante):
    """Une copie de l'Ombre se dissipe (elle a atteint l'adversaire, ou il l'a frappee) : un eclat sombre, un souffle."""
    p = piste(0.8)
    poser_crete(p, coupe(vitesse(piece(BLAKE["vie"], 0.0, 0.5), (1.2, 1.3)[variante]), 0.15), 0.02, 0.6)
    poser(p, fondu(montee(vitesse(piece(BLAKE["fantome"], 1.2, 1.9), 1.5), 0.02), 0.4), 0.0, 0.4)
    return p


def discretion(variante):
    """La Discretion (actif, Nihilite) : Blake s'enfonce dans une flaque noire et disparait (le liquide qui s'ouvre,
    une ombre qui l'avale et descend), sur le sceau de la Nihilite."""
    p = piste(1.6)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, piece(BLAKE["eclabousse"]), 0.0, 0.4)
    poser_crete(p, fondu(vitesse(piece(BLAKE["goutte"]), (0.7, 0.66)[variante]), 0.9), 0.08, 0.6)        # la flaque
    descente = glisse(filtre(piece(BLAKE["ombre"], 0.3, 1.5), "lowpass", 3500), 0.9, 0.6)
    poser(p, fondu(montee(descente, 0.1), 1.0), 0.1, 0.55)                                                # elle s'enfonce
    return p


def discretion_fin(variante):
    """La Discretion prend fin (elle frappe, ou la jauge est vide) : Blake ressort de l'ombre, un souffle sombre qui
    monte et se dissipe."""
    p = piste(0.9)
    sortie = piece(BLAKE["ombre"], 0.2, 0.9)[::-1]
    poser_fin(p, montee(sortie, 0.1), 0.35, 0.45)
    poser_crete(p, fondu(piece(BLAKE["goutte"], 0.15, 0.7), 0.4), 0.33, 0.3)
    return p


def blake_ult(variante):
    """L'Instinct Animal (ultime, Nihilite) : Blake rugit, penchee en avant, les mains en griffes (un feulement qui
    prend, un rugissement de fauve, le poids), et l'onde qui part d'elle, sur le sceau de la Nihilite."""
    p = piste(2.8)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(vitesse(piece(BLAKE["feulement"]), (1.15, 1.1)[variante]), 0.6), 0.12, 0.55)     # le feulement
    rugit = vitesse(piece(BLAKE["rugissement"], 0.1, 2.4), (1.12, 1.06)[variante])
    poser_crete(p, fondu(rugit, 2.0), 0.5, 0.9)                                                          # le rugissement
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 1.0), 0.18, 0.5)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 1.4), 0.25, 0.5)                                     # l'onde
    return p


def blake_bond(variante):
    """Un bond de l'Instinct Animal (clic droit pendant l'ultime) : le bond du chat, un souffle bref, un feulement."""
    p = piste(0.9)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (0.85, 0.9)[variante]), 0.2), 0.05, 0.7)
    poser_crete(p, fondu(vitesse(piece(BLAKE["feulement"], 0.1, 0.7), 1.3), 0.4), 0.06, 0.3)
    return p


def blake():
    """Les sons de Blake Belladonna, refaits selon la bible (voie de la Nihilite) et cales sur ses animations : Gambol
    Shroud (le changement de forme ; le katana : le lancer, la lame qui se plante, la ruee, la lame rattrapee ; le tir
    au pistolet et ses impacts), l'Ombre, la Discretion (et sa fin) et l'Instinct Animal (le rugissement, les bonds)."""
    sons = {}
    for v in range(2):
        n = v + 1
        sons[f"blake_gambol_mode_{n}"] = bible.ogive(gambol_mode(v), "interface", "nihilite")
        sons[f"blake_gambol_katana_{n}"] = bible.ogive(gambol_katana(v), "actif", "nihilite")
        sons[f"blake_katana_plante_{n}"] = bible.ogive(katana_plante(v), "passif", "nihilite")
        sons[f"blake_ruee_{n}"] = bible.ogive(blake_ruee(v), "passif", "nihilite")
        sons[f"blake_katana_rattrape_{n}"] = bible.ogive(katana_rattrape(v), "interface", "nihilite")
        sons[f"blake_gambol_tir_{n}"] = bible.ogive(gambol_tir(v), "actif", "nihilite")
        sons[f"blake_balle_impact_{n}"] = bible.ogive(crescent_impact(v), "passif", "nihilite")
        sons[f"blake_balle_sol_{n}"] = bible.ogive(crescent_sol(v), "interface", "nihilite")
        sons[f"blake_ombre_{n}"] = bible.ogive(ombre(v), "actif", "nihilite")
        sons[f"blake_ombre_dissipe_{n}"] = bible.ogive(ombre_dissipe(v), "interface", "nihilite")
        sons[f"blake_discretion_{n}"] = bible.ogive(discretion(v), "actif", "nihilite")
        sons[f"blake_discretion_fin_{n}"] = bible.ogive(discretion_fin(v), "passif", "nihilite")
        sons[f"blake_ult_{n}"] = bible.ogive(blake_ult(v), "ultime", "nihilite")
        sons[f"blake_ult_bond_{n}"] = bible.ogive(blake_bond(v), "passif", "nihilite")
    return sons


YANG = {
    "enclume": f"{S17}/Mononeshot - MEDIEVAL, Smithy/MEDIEVAL, Smithy - 08 - Anvil hits - Tree hits.flac",       # coups a 0,3, 0,85, 1,3 s
    "enclume_cine": f"{S20}/Bluezone - Cinematic Metal Impacts/Bluezone_BC0258_cinematic_metal_anvil_impact_005.flac",
    "punch_lourd": f"{S20}/Shapeforms - Hit & Punch/PUNCH_PERCUSSIVE_HEAVY_06.flac",
    "punch_grave": f"{S20}/PMSFX - Lethal Blow/PM_LB_DESIGNED_PUNCH_SIMPLE_CLEAN_DEEP_48.flac",
    "punch_corps": f"{S26}/344 Audio - Cinematic Fight Vol. 1/FGHTImpt_4 x Punch, Body 02_344 Audio_Cinematic Fight Vol 1.flac",  # 0,3, 1,15, 2,2, 3,2 s
    "vent_feu": f"{S18}/Gregor Quendel – Designed Fire/Designed Fire - Winds - Binaural, swoosh, waves 02.flac",       # crete 1,8 s
    "gresille": f"{S20}/Articulated Sounds - Magic Elements vol.2/CHEMICAL ACID Sizzle, Burn, Short 02.flac",
    "eteint": f"{S26}/Ivo Vicic - Campfire - Bonfire FX/42 Campfire, Putting Out Fire, Water from Bottle, Variation, Close.flac",
    "artifice": f"{S26}/Ivo Vicic - Fireworks FX/13 Fireworks_powerful explosions_multiples in a row_near.flac",           # 1,4 et 2,6 s
}
EMBER = (0.2, 0.6)     # Ember Celica : les deux directs (Yang.java, PUNCH_1 = 4 et PUNCH_2 = 12 ticks)


def armement(p, t, g, variante):
    """Le gantelet d'Ember Celica qui s'arme : la culasse qui se referme sur une cartouche, un declic."""
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), (0.85, 0.8)[variante]), 0.06), t, 0.7 * g)
    poser_crete(p, coupe(vitesse(piece(EPEE["declic"]), 0.9), 0.04), t + 0.05, 0.4 * g)
    poser(p, fondu(filtre(piece(RUBY["douille"], 0.27, 0.5), "highpass", 2000), 0.2), t + 0.02, 0.25 * g)


def decharge(p, t, g, variante, forte=False):
    """Une decharge d'Ember Celica a t : le poing qui fend l'air, le coup de fusil du gantelet (plus grave que
    Crescent Rose), la gerbe de feu qui en sort, le grave ; la douille ejectee qui tinte au sol."""
    poser_fin(p, montee(filtre(piece(RUBY["faux"], 0.0, 0.1), "lowpass", 3500), 0.03), t, 0.3 * g)          # le poing part
    poser_crete(p, coupe(piece(YANG["punch_lourd"]), 0.1), t, 0.5 * g)
    poser_crete(p, vitesse(piece(RUBY["tir"][(variante + (1 if forte else 0)) % 3]), 0.82), t + 0.005, 0.9 * g)
    poser_crete(p, fondu(filtre(piece(RUBY["canon"]), "lowpass", 1800), 0.9), t + 0.01, (0.6 if forte else 0.45) * g)
    feu = fondu(montee(piece(TAKUMI["allumage"], 0.06, 0.7), 0.01), 0.32)                                 # le feu
    poser(p, feu, t + 0.01, (0.5 if forte else 0.4) * g)
    poser_crete(p, fondu(piece(EPINE["sub"]), 0.7), t + 0.01, 0.5 * g)
    douille = filtre(piece(RUBY["douille"], 0.27 + 0.5 * variante, 0.8 + 0.5 * variante), "highpass", 1500)
    poser(p, fondu(douille, 0.45), t + 0.3, 0.1 * g)


def ember(variante):
    """Ember Celica (son arme, Chasse) : le gantelet s'arme, puis les deux directs dans le vide a 0,2 et 0,6 s, chacun
    une decharge de fusil et de feu ; le second plus fort. Les coups sur l'adversaire ont leurs sons."""
    p = piste(1.6)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    armement(p, 0.02, 1.0, variante)
    decharge(p, EMBER[0], 0.85, variante)
    decharge(p, EMBER[1], 1.0, variante, forte=True)
    return p


def ember_impact(variante):
    """La premiere decharge touche l'adversaire (joue la ou il est) : un coup dans le corps, une bouffee de feu."""
    p = piste(0.8)
    poser_crete(p, fondu(piece(YANG["punch_corps"], (0.15, 1.0)[variante], (0.6, 1.5)[variante]), 0.4), 0.03, 0.8)
    poser(p, fondu(filtre(piece(TAKUMI["allumage"], 0.06, 0.6), "highpass", 500), 0.4), 0.03, 0.4)
    return p


def ember_explosion(variante):
    """La seconde decharge explose sur l'adversaire (joue la ou il est) : l'explosion, le coup dans le corps, la gerbe
    de feu qui l'enflamme, le grave qui le repousse."""
    p = piste(1.8)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.0), 0.03, 0.9)
    poser_crete(p, fondu(piece(YANG["artifice"], (1.3, 2.5)[variante], (2.4, 3.6)[variante]), 1.0), 0.03, 0.6)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 0.9), 0.04, 0.5)
    poser_crete(p, fondu(piece(YANG["punch_corps"], 2.05, 2.6), 0.4), 0.03, 0.6)
    poser_crete(p, fondu(piece(TAKUMI["gerbe_feu"]), 1.4), 0.06, 0.6)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.0), 0.03, 0.6)
    poser(p, fondu(montee(piece(TAKUMI["braises"], 82.0 + 3 * variante, 83.6 + 3 * variante), 0.1), 1.2), 0.2, 0.3)
    return p


def brulure(variante):
    """Brulure (actif, Chasse ; Yang.java : elle ecarte les poings, ils se frappent devant sa poitrine a 0,4 s) : les
    deux gantelets qui s'arment, les poings qui se rejoignent dans un souffle, puis le choc : le metal contre le metal
    comme une enclume, l'explosion qui part entre ses poings, le feu qui gronde et crepite."""
    p = piste(2.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.6)
    armement(p, 0.02, 0.8, variante)
    armement(p, 0.1, 0.7, 1 - variante)
    souffle = montee(filtre(vitesse(piece(RUBY["faux_longue"]), 0.9), "lowpass", 4000), 0.1)
    poser_fin(p, fondu(souffle, 0.3), 0.38, 0.25)                                                        # ils se rejoignent
    choc = 0.4
    poser_crete(p, fondu(vitesse(piece(YANG["enclume"], 0.75, 1.25), (0.8, 0.86)[variante]), 0.5), choc, 0.8)  # le metal
    poser_crete(p, fondu(filtre(piece(YANG["enclume_cine"]), "lowpass", 5000), 1.0), choc, 0.35)
    poser_crete(p, fondu(piece(EPINE["boom_metal"]), 1.4), choc, 0.6)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.0), choc + 0.01, 0.75)                          # l'explosion
    poser(p, fondu(montee(piece(TAKUMI["allumage"], 0.06, 1.6), 0.01), 1.2), choc, 0.55)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), choc, 0.55)
    poser(p, fondu(montee(piece(TAKUMI["feu_grondant"], 0.45, 1.8), 0.05), 1.2), choc + 0.06, 0.35)     # le feu gronde
    poser(p, fondu(montee(piece(TAKUMI["braises"], 85.0 + 4 * variante, 86.8 + 4 * variante), 0.2), 1.6), choc + 0.2, 0.3)
    return p


INCENDIE = (0.2, 0.45)  # Incendie Interne : le feu court des epaules aux poings de 0,2 a 0,45 s (Yang.java, SPREAD + 3)


def incendie(variante):
    """Incendie Interne (actif, Chasse ; un interrupteur) : le feu s'allume en elle (un grondement sourd qui monte), elle
    etend les bras, le feu court des epaules aux poings et s'embrase au bout a 0,45 s ; puis ses bras brulent et
    crepitent."""
    p = piste(2.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.6)
    poser(p, coupe(filtre(piece(TAKUMI["allumage"], 0.06, 0.6), "highpass", 300), 0.12), 0.02, 0.5)        # il s'allume
    sourd = filtre(vitesse(piece(TAKUMI["feu_sourd"], 2.0, 4.0), 0.8), "lowpass", 1500)
    poser_fin(p, montee(fondu(sourd, 0.55)[::-1], 0.3), INCENDIE[1] + 0.02, 0.5)                          # en elle
    course = piece(YANG["vent_feu"], 1.4 + 0.4 * variante, 1.85 + 0.4 * variante)
    poser_fin(p, montee(course, 0.2), INCENDIE[1], 0.4)                                                   # il court
    poser_crete(p, fondu(piece(TAKUMI["torche"]), 0.8), INCENDIE[1], 0.45)                                 # il s'embrase
    poser(p, fondu(montee(piece(TAKUMI["allumage"], 0.06, 0.6), 0.01), 0.4), INCENDIE[1], 0.5)
    poser_crete(p, fondu(piece(TAKUMI["flamme_monte"]), 1.4), INCENDIE[1] + 0.03, 0.45)
    braises = piece(TAKUMI["braises"], 88.0 + 4 * variante, 89.9 + 4 * variante)
    poser(p, fondu(montee(braises, 0.2), 1.8), INCENDIE[1] + 0.05, 0.3)                                 # ses bras brulent
    return p


def incendie_fin(variante):
    """Incendie Interne s'eteint (elle le coupe, ou n'a plus assez de vie) : les flammes qui gresillent et meurent,
    une fumee."""
    p = piste(1.4)
    poser_crete(p, fondu(piece(YANG["gresille"], 0.1 + 0.2 * variante, 1.6), 1.2), 0.2, 0.6)
    poser(p, fondu(montee(piece(YANG["eteint"], (2.4, 3.1)[variante], (3.4, 4.1)[variante]), 0.02), 0.9), 0.02, 0.5)
    poser(p, fondu(filtre(piece(RUBY["souffle_air"], 0.0, 0.6), "lowpass", 2000), 0.5), 0.05, 0.3)
    return p


def colere_feu(variante):
    """La Colere Flamboyante (passif, Chasse) : sous 5 coeurs, le coup de Yang enflamme l'adversaire (joue la ou il
    est) : une flamme breve qui prend sur lui."""
    p = piste(0.8)
    poser_crete(p, fondu(filtre(piece(TAKUMI["torche"]), "highpass", 400), 0.5), 0.05, 0.6)
    poser(p, fondu(montee(piece(TAKUMI["allumage"], 0.06 + 1.0 * variante, 0.8 + 1.0 * variante), 0.01), 0.35), 0.04, 0.45)
    return p


COURROUX = (0.3, 1.0)   # Courroux Imperissable : elle s'embrase a 0,3 s, les rubans de feu montent jusqu'a 1 s (Yang.java)


def yang_ult(variante):
    """Le Courroux Imperissable (ultime, Chasse ; Yang.java : le poing leve, l'embrasement a 0,3 s, deux rubans de feu
    qui montent en spirale de ses pieds au poing jusqu'a 1 s) : une force qui monte vers l'embrasement, l'explosion de
    feu a ses pieds, les deux rubans qui tournent en montant, puis le brasier qui gronde autour d'elle."""
    p = piste(3.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    monte = piece(TAKUMI["montee_inverse"], 6.0, 7.0)                                                   # culmine a 7 s
    poser_fin(p, montee(monte, 0.2), COURROUX[0], 0.45)
    poser_fin(p, montee(filtre(piece(YANG["vent_feu"], 1.0, 1.85), "lowpass", 5000), 0.2), COURROUX[0], 0.35)
    t = COURROUX[0]
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.4), 1.8), t, 0.7)                                  # l'embrasement
    poser(p, fondu(montee(piece(TAKUMI["gerbe_feu"], 0.55, 2.6), 0.01), 1.8), t, 0.7)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.0), t, 0.55)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 1.0), t, 0.6)
    poser(p, fondu(montee(piece(TAKUMI["feu_grondant"], 0.5, 2.3), 0.05), 1.6), t + 0.05, 0.5)
    spirale = tourne(filtre(piece(YANG["vent_feu"], 1.5 + 0.5 * variante, 2.5 + 0.5 * variante), "highpass", 300),
                     f=2.0 / (COURROUX[1] - COURROUX[0]), fond=0.4)                                     # deux tours
    poser(p, fondu(montee(spirale, 0.1), 1.0), t + 0.02, 0.55)
    volute = piece(TAKUMI["feu_volute"], 4.4 + 0.6 * variante, 6.8 + 0.6 * variante)
    poser(p, fondu(montee(volute, 0.2), 2.2), t + 0.05, 0.45)                                           # le brasier
    poser(p, fondu(montee(piece(TAKUMI["braises"], 90.0, 92.6), 0.3), 2.2), COURROUX[1] - 0.2, 0.3)
    return p


def yang_ult_tient(variante):
    """Un coup mortel pendant le Courroux : Yang ne tombe pas (elle reste a un demi-coeur) ; un battement de coeur
    sourd et le feu qui se ravive sur elle."""
    p = piste(1.2)
    coeur = piece(TAKUMI["coeur"], 52.3, 53.0)
    poser_crete(p, fondu(filtre(coeur, "lowpass", 400), 0.6), 0.05, 0.8)
    poser_crete(p, fondu(piece(TAKUMI["torche"]), 0.8), 0.12, 0.55)
    poser(p, fondu(montee(piece(TAKUMI["allumage"], 0.06 + 2.0 * variante, 1.0 + 2.0 * variante), 0.01), 0.6), 0.1, 0.45)
    return p


def yang_ult_fin(variante):
    """Le Courroux prend fin (25 s) et Yang regenere toute sa vie : le feu qui retombe, puis un souffle chaud qui
    monte, un coeur qui bat fort, un eclat de puissance, une harpe qui monte et des cloches en la majeur."""
    p = piste(2.8)
    retombe = filtre(piece(TAKUMI["feu_volute"], 6.0, 7.4), "lowpass", 4000)
    poser(p, fondu(retombe, 0.9), 0.0, 0.35)                                                          # le feu retombe
    cloches = accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 1.8 + 0.8 * variante), 527.0, 440.0)
    poser_fin(p, montee(cloches[::-1], 0.3), 0.5, 0.3)
    poser_crete(p, fondu(piece(TAKUMI["coeur"], 52.3, 53.0), 0.6), 0.5, 0.45)                         # son coeur
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.6), 0.5, 0.65)                          # la vie revient
    harpe = accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0)
    poser(p, fondu(harpe, 1.5), 0.5, 0.35)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8, 3.0), 527.0, 440.0), 1.8), 0.52, 0.3)
    poser(p, fondu(montee(piece(TAKUMI["braises"], 94.0, 95.6), 0.2), 1.2), 0.55, 0.15)
    return p


def yang():
    """Les sons de Yang Xiao Long, refaits selon la bible (voie de la Chasse) et cales sur ses animations : Ember Celica
    (le gantelet s'arme, les deux directs ; la decharge qui touche, celle qui explose), Brulure (le choc des poings),
    l'Incendie Interne (il s'allume, il s'eteint), la Colere Flamboyante (le coup qui enflamme) et le Courroux
    Imperissable (l'embrasement, le coup mortel tenu, la vie regeneree a la fin)."""
    sons = {}
    for v in range(2):
        n = v + 1
        sons[f"yang_ember_{n}"] = bible.ogive(ember(v), "actif", "chasse")
        sons[f"yang_ember_impact_{n}"] = bible.ogive(ember_impact(v), "passif", "chasse")
        sons[f"yang_ember_explosion_{n}"] = bible.ogive(ember_explosion(v), "actif", "chasse")
        sons[f"yang_brulure_{n}"] = bible.ogive(brulure(v), "actif", "chasse")
        sons[f"yang_incendie_{n}"] = bible.ogive(incendie(v), "actif", "chasse")
        sons[f"yang_incendie_fin_{n}"] = bible.ogive(incendie_fin(v), "passif", "chasse")
        sons[f"yang_colere_feu_{n}"] = bible.ogive(colere_feu(v), "interface", "chasse")
        sons[f"yang_ult_{n}"] = bible.ogive(yang_ult(v), "ultime", "chasse")
        sons[f"yang_ult_tient_{n}"] = bible.ogive(yang_ult_tient(v), "passif", "chasse")
        sons[f"yang_ult_fin_{n}"] = bible.ogive(yang_ult_fin(v), "actif", "chasse")
    return sons


# --------------------------------------------------------------------------- les Ultimes en Duo de RWBY

DUO = {
    "plongee": f"{S26}/Epic Stock Media - Elemental Mutation Whooshes and Impacts/WATRImpt_Impact Water Deep Submerge Bubble Drown Ship Hit 05_ESM_EMWI.flac",
}


def sceau_duo(p, a, b, g=SCEAU_ACTIF):
    """Les sceaux des deux voies d'un duo, ensemble (un seul quand les deux sont de la meme voie)."""
    if a == b:
        poser(p, sceau(a), 0.0, g)
    else:
        poser(p, sceau(a), 0.0, g * 0.6)
        poser(p, sceau(b), 0.0, g * 0.6)


def tourne_var(x, f, fond=0.5):
    """Comme tourne, mais la vitesse de rotation f (tours par seconde) change au fil du son (un tableau, un par
    echantillon) : une toupie qui ralentit."""
    f = np.broadcast_to(np.asarray(f, dtype=float), (len(x),))
    phase = 2 * np.pi * np.cumsum(f) / SR
    return x * (fond + (1 - fond) * (0.5 + 0.5 * np.sin(phase)))


def vent_long(d, debut=0.0):
    """Un vent qui file pendant d secondes (la tempete, sans son grondement grave)."""
    return filtre(piece(RUBY["tempete"], debut, debut + d), "highpass", 250)


def lame_levee(p, t, g, variante):
    """Weiss leve Myrtenaster : la lame qui glisse et chante, en la (ou en mi)."""
    lame = filtre(piece(EPEE["degaine"], 4.4, 4.9), "highpass", 1200)
    poser(p, fondu(montee(lame, 0.02), 0.4), t, 0.35 * g)
    anneau = accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, (1760.0, 1318.5)[variante])
    poser(p, fondu(filtre(anneau, "highpass", 600), 0.8), t + 0.05, 0.2 * g)


def apparait_ombre(p, t, g):
    """Blake apparait d'un pas d'ombre a cote de sa partenaire : un souffle sombre, bref."""
    poser(p, fondu(montee(vitesse(piece(BLAKE["fantome"], 0.9, 1.8), 1.4), 0.02), 0.45), t, 0.45 * g)
    poser_crete(p, coupe(filtre(piece(BLAKE["vie"], 0.0, 0.5), "highpass", 600), 0.12), t + 0.08, 0.2 * g)


IF_PLANTE, IF_FIN = 0.3, 1.8   # Ice Flower : l'epee plantee (PLANT = 6 ticks), la glace a 25 blocs (PLANT + SPREAD)


def ice_flower(variante):
    """Ice Flower (Ruby et Weiss ; joue la ou Weiss plante son epee) : Weiss leve son epee et la plante dans le sol a
    0,3 s (la glace epaisse, le signe des Schnee, le poids) ; la glace s'etend jusqu'a 25 blocs (le givre qui gagne, des
    eclats en anneaux toutes les 0,15 s, de plus en plus aigus) ; a 1,8 s Ruby revient a sa place dans un tourbillon
    de petales, et des cloches en la majeur. La course de Ruby a son son, qui la suit (duo_ruby_weiss_course)."""
    p = piste(3.6)
    sceau_duo(p, "destruction", "chasse")
    lame_levee(p, 0.0, 1.0, variante)
    t = IF_PLANTE
    poser(p, fondu(piece(WEISS["glace_epaisse"], 0.0 + 1.6 * variante, 0.6 + 1.6 * variante), 0.55), t, 0.8)
    poser_crete(p, fondu(piece(WEISS["glace_impact"]), 1.0), t + 0.01, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.9), t, 0.6)
    glyphe(p, t, 0.7, variante, grave=True)
    poser(p, fondu(montee(piece(WEISS["givre"], 0.15, 1.8), 0.1), 1.6), t + 0.05, 0.45)        # la glace gagne
    eclat = piece(WEISS["glace_eclats"], 0.3, 0.7)
    for k in range(10):
        poser_crete(p, coupe(vitesse(eclat, 0.9 + 0.06 * k + 0.03 * variante), 0.1), t + 0.15 * (k + 1), 0.2 + 0.02 * k)
    r = IF_FIN                                                                                    # Ruby revient
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.8), 0.6), r, 0.5)
    poser(p, fondu(filtre(piece(RUBY["papier_vif"], 0.1, 1.0), "highpass", 1200), 0.8), r, 0.35)
    cloches = accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 2.6 + 0.8 * variante), 527.0, 440.0)
    poser(p, fondu(cloches, 1.6), r, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.9), r + 0.02, 0.3)
    return p


def ice_flower_course(variante):
    """Ruby fait le tour de la patinoire (attache a elle, de 0,3 a 1,8 s : pres de trois tours) : le vent de sa course,
    la faux qui fend l'air et les petales qui battent cinq fois par seconde."""
    d = IF_FIN - IF_PLANTE
    p = piste(d + 0.3)
    poser(p, fondu(montee(vent_long(d, 2.0 + 3.0 * variante), 0.1), d), 0.0, 0.6)
    lame = tourne(filtre(vitesse(piece(RUBY["faux_longue"]), 1.1), "highpass", 300), f=5.0, fond=0.3)
    poser(p, fondu(montee(lame, 0.05), 0.7), 0.0, 0.4)
    papier = tourne(piece(RUBY["papier"], 0.4 + 0.8 * variante, 0.4 + 0.8 * variante + d), f=5.0, fond=0.35)
    poser(p, fondu(montee(papier, 0.1), d), 0.0, 0.35)
    poser(p, fondu(montee(piece(RUBY["sifflement"], 0.1, 0.1 + d), 0.2), d), 0.0, 0.25)
    return p


SS_LANCER, SS_VOL, SS_RALENTI = 0.35, 1.2, 0.25   # Strawberry Sunrise : THROW = 7, FLIGHT = 24, 5 ticks de ralenti
SS_TOURS = 72.0 * 20 / 360                        # la toupie de Ruby : 72 degres par tick, quatre tours par seconde
SS_RALENTIS = (60.0, 48.0, 36.0, 24.0, 12.0)      # TOP_LANDING (degres par tick)


def strawberry(variante):
    """Strawberry Sunrise (Ruby et Yang ; joue la ou est Yang) : Yang arme son gantelet, Ruby deja en toupie devant son
    poing (la faux qui tourne, quatre tours par seconde), et a 0,35 s le coup part : le gantelet explose et projette
    Ruby (la decharge, l'explosion, la gerbe de feu, le grave). Le vol de Ruby a son son, qui la suit (duo_ruby_yang_vol)."""
    p = piste(2.6)
    sceau_duo(p, "chasse", "chasse")
    armement(p, 0.02, 1.0, variante)
    toupie = tourne(filtre(vitesse(piece(RUBY["faux_longue"]), 1.15), "highpass", 400), f=SS_TOURS, fond=0.3)
    poser_fin(p, montee(fondu(toupie, 0.25), 0.15), SS_LANCER, 0.3)
    t = SS_LANCER
    decharge(p, t, 1.0, variante, forte=True)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.0), t + 0.01, 0.8)
    poser_crete(p, fondu(piece(YANG["artifice"], (1.3, 2.5)[variante], (2.4, 3.6)[variante]), 1.0), t + 0.01, 0.5)
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.0), 1.6), t, 0.5)
    poser(p, fondu(montee(piece(TAKUMI["gerbe_feu"], 0.55, 2.0), 0.01), 1.2), t, 0.45)
    return p


def strawberry_vol(variante):
    """Le vol de Ruby (attache a elle, 1,2 s puis le ralenti) : la toupie qui file a quatre tours par seconde dans une
    couronne de petales et le vent, les flammes du depart, ce qu'elle brise sur son passage, puis la toupie qui
    ralentit en retombant (60, 48, 36, 24, 12 degres par tick)."""
    d = SS_VOL + SS_RALENTI
    p = piste(d + 0.4)
    vitesse_ = np.concatenate([np.full(n_(SS_VOL), SS_TOURS),
                               np.repeat([a * 20 / 360 for a in SS_RALENTIS], n_(SS_RALENTI / 5))])
    lame = filtre(vitesse(piece(RUBY["faux_longue"]), 1.1), "highpass", 300)
    while len(lame) < len(vitesse_):
        lame = np.concatenate([lame, lame])
    lame = tourne_var(lame[:len(vitesse_)], vitesse_, fond=0.25)
    lame[-n_(SS_RALENTI):] *= np.linspace(1, 0.3, n_(SS_RALENTI))
    poser(p, montee(lame, 0.02), 0.0, 0.5)
    vent = vent_long(len(vitesse_) / SR, 4.0 + 2.0 * variante)
    poser(p, fondu(montee(tourne_var(vent, vitesse_, fond=0.6), 0.05), d), 0.0, 0.55)
    papier = piece(RUBY["papier"], 0.4 + 0.8 * variante, 0.4 + 0.8 * variante + d)
    poser(p, fondu(montee(tourne_var(papier, vitesse_[:len(papier)], fond=0.35), 0.05), d), 0.0, 0.35)
    poser(p, fondu(filtre(piece(TAKUMI["torche"], 0.3, 1.0), "highpass", 400), 0.35), 0.0, 0.35)   # le feu du depart
    for k, t0 in enumerate((0.15, 0.5, 0.85)):                                                     # ce qu'elle brise
        roche = piece(RUBY["roche"], 0.1 + 0.4 * k + 0.3 * variante, 0.5 + 0.4 * k + 0.3 * variante)
        poser(p, fondu(montee(roche, 0.01), 0.35), t0, 0.2)
    return p


def strawberry_impact(variante):
    """La toupie de Ruby frappe un adversaire (joue la ou il est) : la faux qui tranche en tournant, la chair, une gerbe
    de petales et le feu de l'explosion qui l'a lancee."""
    p = piste(1.0)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.15), 0.12), 0.0, 0.5)
    poser_crete(p, fondu(piece(RUBY["lame"], 0.1, 0.6), 0.45), 0.03, 0.8)
    poser_crete(p, fondu(vitesse(piece(RUBY["chair"], 0.0, 0.6), (1.0, 0.92)[variante]), 0.5), 0.035, 0.6)
    poser_crete(p, fondu(piece(RUBY["papier_vif"]), 0.7), 0.06, 0.35)
    poser(p, fondu(filtre(piece(TAKUMI["allumage"], 0.06, 0.5), "highpass", 600), 0.3), 0.03, 0.25)
    return p


LB_MAINS, LB_ENFONCE, LB_FIN = 0.4, 0.6, 1.5      # Ladybug : HANDS = 8, SINK = 12, SUNK = 30 ticks


def ladybug(variante):
    """Ladybug (Ruby et Blake ; joue la ou elles sont) : Blake apparait a cote de Ruby dans une ombre et lui tend la main ;
    Ruby la prend (le gant, une note claire en la), et a 0,4 s la flaque noire s'ouvre sous elles (le liquide qui
    s'ouvre, une ombre) ; elles s'y enfoncent ensemble de 0,6 a 1,5 s, les petales avales avec elles, et la flaque se
    referme dans un dernier remous."""
    p = piste(2.8)
    sceau_duo(p, "chasse", "nihilite")
    apparait_ombre(p, 0.0, 1.0)
    poser(p, fondu(filtre(piece(RUBY["papier_vif"], 0.1, 0.8), "highpass", 1500), 0.5), 0.05, 0.15)
    poser_crete(p, coupe(filtre(piece(AILES["cuir"], depuis_crete=True), "lowpass", 5000), 0.1), 0.22, 0.3)   # la main
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 1.8 + 0.8 * variante), 527.0, 440.0), 0.9), 0.22, 0.2)
    t = LB_MAINS                                                                                  # la flaque s'ouvre
    poser(p, piece(BLAKE["eclabousse"]), t, 0.35)
    poser_crete(p, fondu(vitesse(piece(BLAKE["goutte"]), (0.7, 0.66)[variante]), 0.9), t + 0.05, 0.55)
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.0, 0.6), 0.5), t + 0.02, 0.3)
    d = LB_FIN - LB_ENFONCE                                                                       # elles s'enfoncent
    descente = glisse(filtre(piece(BLAKE["ombre"], 0.3, 1.5), "lowpass", 3500), 0.9, 0.6)
    poser(p, fondu(montee(descente, 0.1), d + 0.2), LB_ENFONCE, 0.42)
    poser(p, fondu(montee(piece(DUO["plongee"], 0.3, 1.6), 0.15), d + 0.2), LB_ENFONCE, 0.28)
    petales = glisse(filtre(piece(RUBY["papier"], 1.0 + 0.6 * variante, 2.2 + 0.6 * variante), "lowpass", 4000), 1.0, 0.6)
    poser(p, fondu(montee(petales, 0.1), d), LB_ENFONCE, 0.25)
    poser_crete(p, fondu(vitesse(piece(BLAKE["goutte"], 0.0, 0.6), 0.5), 0.5), LB_FIN, 0.45)    # elle se referme
    return p


FB_GLYPHE, FB_SAUT, FB_RECEPTION = 0.35, 0.45, 1.1   # Freezerburn : FB_GLYPH = 7, FB_JUMP = 9, FB_LAND = 22 ticks


def freezerburn(variante):
    """Freezerburn (Weiss et Yang ; joue au centre du glyphe) : Weiss leve son epee et la pointe ; a 0,35 s le grand
    glyphe de 12 blocs se dessine au sol (une force qui monte vers lui, le signe des Schnee, une poussee sourde, le
    givre qui court sur son bord). Le bond de Yang et ses trois coups ont leurs sons."""
    p = piste(2.6)
    sceau_duo(p, "destruction", "chasse")
    lame_levee(p, 0.0, 0.7, variante)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.25), 0.08), 0.2, 0.35)                      # l'estoc
    monte = piece(TAKUMI["montee_inverse"], 6.3, 7.0)
    poser_fin(p, montee(monte, 0.2), FB_GLYPHE, 0.3)
    t = FB_GLYPHE
    glyphe(p, t, 1.0, variante, grave=True)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.9), t, 0.5)
    givre = tourne(piece(WEISS["givre"], 0.15, 2.0), f=1.5, fond=0.5)                           # le bord qui tourne
    poser(p, fondu(montee(givre, 0.1), 1.8), t + 0.05, 0.4)
    return p


def freezerburn_bond(variante):
    """Le bond de Yang sur le glyphe (attache a elle ; elle retombe 0,65 s apres) : le feu sous ses pieds qui la lance,
    l'air qui file, puis la reception lourde sur la glace au centre du glyphe."""
    p = piste(1.5)
    poser(p, fondu(montee(piece(TAKUMI["allumage"], 0.06, 0.6), 0.01), 0.35), 0.0, 0.6)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.6), 0.5), 0.02, 0.5)
    poser(p, fondu(montee(vent_long(0.6, 8.0 + 1.0 * variante), 0.15), 0.6), 0.05, 0.4)
    t = FB_RECEPTION - FB_SAUT
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), t, 0.8)
    poser_crete(p, coupe(piece(YANG["punch_lourd"]), 0.1), t, 0.35)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.29 * variante, 0.07 + 0.29 * variante), 0.05), t + 0.01, 0.4)
    poser_crete(p, fondu(piece(WEISS["glace_impact"]), 0.6), t + 0.01, 0.3)
    return p


def freezerburn_frappe(variante, fin=False):
    """Un coup de Yang sur le glyphe (joue au centre) : le poing qui frappe la glace (la decharge de feu, l'explosion,
    le grave), le pic de glace qui jaillit en quatre etages (0,2 s : la glace epaisse qui monte, des eclats) et le feu
    qui prend a son pied. Le dernier coup est plus fort : la zone de glace et de feu s'eveille et tourbillonne."""
    p = piste(2.4 if fin else 1.4)
    g = 1.0 if fin else 0.85
    poser_crete(p, coupe(piece(YANG["punch_lourd"]), 0.1), 0.02, 0.6 * g)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 0.8), 0.02, 0.7 * g)
    poser(p, fondu(montee(piece(TAKUMI["allumage"], 0.06, 0.6), 0.01), 0.4), 0.02, 0.5 * g)
    poser_crete(p, fondu(piece(EPINE["sub"]), 0.7), 0.02, 0.5 * g)
    poser(p, fondu(piece(WEISS["glace_epaisse"], 0.0 + 1.6 * variante, 0.5 + 1.6 * variante), 0.45), 0.03, 0.7 * g)
    eclat = piece(WEISS["glace_eclats"], 0.3, 0.7)
    for k in range(4):                                                                           # les quatre etages
        poser_crete(p, coupe(vitesse(eclat, 0.95 + 0.1 * k), 0.1), 0.04 + 0.05 * k, 0.3 * g)
    poser_crete(p, fondu(piece(WEISS["glace_eclats"], 0.2, 1.0), 0.6), 0.22, 0.3 * g)
    poser(p, fondu(montee(piece(TAKUMI["braises"], 82.0 + 3 * variante, 83.2 + 3 * variante), 0.1), 1.0), 0.2, 0.25)
    if fin:
        poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.0), 1.6), 0.02, 0.5)
        poser(p, fondu(montee(piece(TAKUMI["feu_grondant"], 0.5, 2.3), 0.1), 1.8), 0.15, 0.35)
        tourbillon = tourne(piece(WEISS["givre"], 0.3, 2.3), f=1.2, fond=0.4)
        poser(p, fondu(montee(tourbillon, 0.2), 2.0), 0.2, 0.3)
    return p


CM_GLYPHE, CM_SAUT, CM_RECEPTION, CM_ENFONCE, CM_ENGLOUTIES, CM_FIN = 0.25, 0.5, 0.85, 0.95, 1.75, 1.95


def checkmate(variante):
    """Checkmate (Weiss et Blake ; joue la ou elles sont) : Blake apparait a cote de Weiss dans une ombre, Weiss leve son
    epee ; a 0,25 s le glyphe se dessine sous elles ; elles sautent ensemble a 0,5 s et retombent a 0,85 s : l'enorme
    flaque noire jaillit du glyphe (le liquide qui eclate, l'ombre, le poids) ; elles s'enfoncent de 0,95 a 1,75 s, et a
    1,95 s la flaque se referme sur le glyphe (le verre sombre qui se brise, l'ombre qui se dissipe)."""
    p = piste(3.4)
    sceau_duo(p, "destruction", "nihilite")
    apparait_ombre(p, 0.0, 0.9)
    lame_levee(p, 0.05, 0.6, variante)
    glyphe(p, CM_GLYPHE, 0.8, variante)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 0.8), 0.2), CM_SAUT + 0.03, 0.4)                # le saut
    t = CM_RECEPTION                                                                             # la flaque jaillit
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), t, 0.7)
    poser(p, fondu(piece(DUO["plongee"]), 1.4), t, 0.7)
    poser(p, piece(BLAKE["eclabousse"]), t, 0.5)
    poser_crete(p, fondu(vitesse(piece(BLAKE["goutte"]), (0.6, 0.56)[variante]), 0.9), t + 0.04, 0.5)
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.0, 0.8), 0.7), t + 0.02, 0.45)
    d = CM_ENGLOUTIES - CM_ENFONCE                                                               # elles s'enfoncent
    descente = glisse(filtre(piece(BLAKE["ombre"], 0.3, 1.5), "lowpass", 3500), 0.85, 0.55)
    poser(p, fondu(montee(descente, 0.1), d + 0.2), CM_ENFONCE, 0.55)
    t = CM_FIN                                                                                   # elle se referme
    poser_crete(p, fondu(piece(BLAKE["verre_sombre"]), 1.0), t, 0.5)
    poser_crete(p, coupe(vitesse(piece(BLAKE["vie"], 0.0, 0.5), 0.9), 0.2), t, 0.35)
    poser_crete(p, fondu(vitesse(piece(BLAKE["goutte"], 0.0, 0.6), 0.45), 0.5), t + 0.02, 0.4)
    return p


def checkmate_gel(variante):
    """Un coup de Weiss ou de Blake pendant Checkmate (joue la ou est l'adversaire) : il est immobilise 5 s ; la glace
    qui le saisit d'un coup, des eclats, et une ombre."""
    p = piste(1.2)
    poser(p, fondu(piece(WEISS["glace_epaisse"], 0.0 + 1.6 * variante, 0.4 + 1.6 * variante), 0.4), 0.02, 0.7)
    poser_crete(p, fondu(piece(WEISS["glace_impact"]), 0.7), 0.03, 0.5)
    poser_crete(p, fondu(piece(WEISS["glace_eclats"], 0.2, 0.9), 0.5), 0.06, 0.3)
    poser_crete(p, coupe(filtre(piece(BLAKE["vie"], 0.0, 0.5), "highpass", 600), 0.15), 0.05, 0.25)
    return p


BB_MAIN, BB_CLONES, BB_ELAN = 0.3, (0.4, 0.6, 0.8), 1.1   # Bumblebee : BB_TOUCH = 6, BB_FIRST = 8 tous les 4, BB_RUN = 22


def bumblebee(variante):
    """Bumblebee (Blake et Yang ; joue la ou est Yang) : Blake apparait derriere Yang dans une ombre et pose la main a
    plat sur son dos a 0,3 s (l'ombre qui la traverse, le feu de Yang qui s'allume) ; les trois clones sortent d'elle a
    0,4, 0,6 et 0,8 s (un eclat sombre et une flamme, de plus en plus hauts) et s'elancent a 1,1 s (trois ombres qui
    filent). Chaque clone qui explose a son son (duo_blake_yang_explosion)."""
    p = piste(2.6)
    sceau_duo(p, "nihilite", "chasse")
    apparait_ombre(p, 0.0, 1.0)
    t = BB_MAIN
    poser_crete(p, coupe(filtre(piece(AILES["cuir"], depuis_crete=True), "lowpass", 5000), 0.1), t, 0.3)   # la main
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.0, 0.7), 0.6), t + 0.02, 0.45)
    poser_crete(p, fondu(piece(TAKUMI["torche"]), 0.6), t + 0.05, 0.4)
    vie = coupe(piece(BLAKE["vie"], 0.0, 0.5), 0.12)
    vie = vie[max(0, crete(vie) - n_(0.05)):]                                                    # l'eclat, sans sa montee
    for k, t0 in enumerate(BB_CLONES):                                                           # les clones sortent
        poser_crete(p, vitesse(vie, 1.0 + 0.12 * k + 0.05 * variante), t0, 0.5 + 0.05 * k)
        flamme = filtre(piece(TAKUMI["allumage"], 0.06 + 0.5 * k, 0.4 + 0.5 * k), "highpass", 500)
        poser(p, fondu(montee(flamme, 0.01), 0.18), t0, 0.35)
    for k in range(3):                                                                           # ils s'elancent
        fantome = vitesse(piece(BLAKE["fantome"], 1.0, 2.0), 1.4 + 0.12 * k + 0.05 * variante)
        poser(p, fondu(montee(fantome, 0.02), 0.5), BB_ELAN + 0.05 * k, 0.25)
    return p


def bumblebee_explosion(variante):
    """Un clone de Yang explose (joue la ou il est) : l'explosion de feu, la gerbe de flammes, le grave, et l'ombre de
    Blake qui se dechire."""
    p = piste(1.6)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.0), 0.03, 0.9)
    poser_crete(p, fondu(piece(YANG["artifice"], (1.3, 2.5)[variante], (2.4, 3.6)[variante]), 1.0), 0.03, 0.5)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 0.9), 0.04, 0.45)
    poser(p, fondu(montee(piece(TAKUMI["gerbe_feu"], 0.55, 1.8), 0.01), 1.0), 0.03, 0.5)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.0), 0.03, 0.55)
    poser_crete(p, fondu(piece(BLAKE["verre_sombre"]), 0.8), 0.05, 0.3)
    return p


def rwby_duo_menu(variante):
    """Le menu des Ultimes en Duo s'ouvre : deux notes claires en la (la, mi) et un souffle leger."""
    p = piste(1.0)
    note = filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, 880.0), "highpass", 400)
    poser(p, fondu(note, 0.7), 0.0, 0.3)
    note2 = filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, (1318.5, 1760.0)[variante]), "highpass", 600)
    poser(p, fondu(note2, 0.6), 0.09, 0.25)
    poser(p, fondu(filtre(piece(RUBY["souffle_air"], 0.0, 0.5), "lowpass", 3000), 0.4), 0.0, 0.2)
    return p


def duos():
    """Les Ultimes en Duo de RWBY, refaits selon la bible et cales sur leurs animations (DuoUltimates.java) : Ice Flower
    (l'epee plantee, la glace qui s'etend, la course de Ruby), Strawberry Sunrise (le lancer, le vol de la toupie, ses
    coups), Ladybug (la flaque qui les avale), Freezerburn (le glyphe, le bond de Yang, ses trois coups), Checkmate (la
    flaque qui jaillit du glyphe, l'adversaire gele) et Bumblebee (les clones, leurs explosions) ; et le menu."""
    sons = {}
    for v in range(2):
        n = v + 1
        sons[f"duo_ruby_weiss_{n}"] = bible.ogive(ice_flower(v), "ultime", "destruction")
        sons[f"duo_ruby_weiss_course_{n}"] = bible.ogive(ice_flower_course(v), "actif", "chasse")
        sons[f"duo_ruby_yang_{n}"] = bible.ogive(strawberry(v), "ultime", "chasse")
        sons[f"duo_ruby_yang_vol_{n}"] = bible.ogive(strawberry_vol(v), "actif", "chasse")
        sons[f"duo_ruby_yang_impact_{n}"] = bible.ogive(strawberry_impact(v), "actif", "chasse")
        sons[f"duo_ruby_blake_{n}"] = bible.ogive(ladybug(v), "ultime", "nihilite")
        sons[f"duo_weiss_yang_{n}"] = bible.ogive(freezerburn(v), "ultime", "destruction")
        sons[f"duo_weiss_yang_bond_{n}"] = bible.ogive(freezerburn_bond(v), "actif", "chasse")
        sons[f"duo_weiss_yang_frappe_{n}"] = bible.ogive(freezerburn_frappe(v), "actif", "destruction")
        sons[f"duo_weiss_yang_frappe_fin_{n}"] = bible.ogive(freezerburn_frappe(v, fin=True), "actif", "destruction")
        sons[f"duo_weiss_blake_{n}"] = bible.ogive(checkmate(v), "ultime", "nihilite")
        sons[f"duo_weiss_blake_gel_{n}"] = bible.ogive(checkmate_gel(v), "passif", "destruction")
        sons[f"duo_blake_yang_{n}"] = bible.ogive(bumblebee(v), "ultime", "nihilite")
        sons[f"duo_blake_yang_explosion_{n}"] = bible.ogive(bumblebee_explosion(v), "actif", "nihilite")
        sons[f"rwby_duo_{n}"] = bible.ogive(rwby_duo_menu(v), "interface", "chasse")
    return sons


# --------------------------------------------------------------------------- Valorant

VALO = {
    "rafale": f"{S24}/Rescopic Sound - Distinct Whooshes/WHSH_Airy-Whoosh Wind Gust 11_RSCPC_DW.flac",          # crete 1,4 s
    "scifi": f"{S24}/Rescopic Sound - Distinct Whooshes/WHSH_Pure SciFi-Whoosh Fast 03_RSCPC_DW.flac",          # crete 0,5 s
    "lame_glisse": f"{S18}/L.A. Sounds – Transitions 001/Sword Slide Swish.flac",                          # crete 0,6 s
    "lames_eventail": f"{S26}/Epic Stock Media - Tower Defense Game/DSGNStngr_Action Deploy Units Sword Slice Special Move Layered Swish 04_ESM_TDG.flac",
    "lame_energie": f"{S24}/Rogue Waves - Anime Studio/WEAPSwrd_Mecha Energy Sword Cut_RogueWaves_AnimeStudio.flac",
    "poignard": f"{S18}/Articulated Sounds - Bones & Blood - Gore Elements/GORE Impact stab dagger in bodyparts flesh.flac",  # 0, 1,2, 2,4 s
    "arc_elec": f"{S19}/Airborne Sound - Electric-Magnetic/Accent,Sound Design,Electric,Arc,Buzz,Resonant,Fizzle,Surges,Long.flac",  # 98 Hz
    "elec_sol": f"{S18}/Wakerone - Electric Deluxe/30-Electric-Ground-Woosh-Flow.flac",
    "elec_souffle": f"{S18}/Gamemaster Audio - Magic and Spell Sounds/electric_surge_blast_04.flac",              # crete 0,3-0,5 s
    "charge": f"{S18}/Gamemaster Audio - Magic and Spell Sounds/casting_charge_matter_grow_04.flac",               # monte jusqu'a 1,1 s
    "zap": f"{S24}/Rescopic Sound - Parallax/SCIMisc_Zap Short 14_RSCPC_PX.flac",
    "elec_grand": f"{S19}/Rock The Speakerbox - Sorcery/SORCERY - DESIGNED - MAGIC ELECTRIC Cast Large.flac",
    "servo": f"{S26}/Epic Stock Media - Tower Defense Game/ROBTMvmt_Tower Deploy Hitech Robot Motor Dark Thump Servo Whine 04_ESM_TDG.flac",
    "robot": f"{S16}/Soundbankster - The Sci-Fi Book/SF_sdb__ROBOT_electronic_01.flac",
    "ping": f"{S20}/Federico Soler Fernandez - Effective Trailer Pings/Ping 003.flac",                            # sol, 386 Hz
    "ping_clair": f"{S23}/MatiasMacSD - Informer/DSGNTonl_Ping Cinematic Clean thought B 001_MMSD.flac",         # si, 490 Hz
    "ping_bas": f"{S26}/Cinematic Sound Design - System & UI Feedback Elements/Interface Sci-Fi Ping Down.flac",  # fa#, 370 Hz
    "lumiere": f"{S26}/Epic Stock Media - Fantasy Game 2 - Sound Kit for Enchanted Realms/MAGAngl_Magic Light Spell Enchantment Potion Effect Tonal Bright 03_ESM_FG2.flac",  # re, 294 Hz
    "credits": f"{S26}/Epic Stock Media - Fantasy Game 2 - Sound Kit for Enchanted Realms/UIAlert_Collect Scifi Futuristic Electronic Bass Burst Sweep Heavy 04_ESM_FG2.flac",
    "piece": f"{S26}/Cinematic Sound Design - Hybrid Game & UI Elements/Foley Coin Flip Single Fast.flac",
    "loquet": f"{S26}/Epic Stock Media - HD Lock And Mechanism Sound Design Kit/MECHLtch_Click Deep Mechanism Latch Button Nearfield Thunk 02_ESM_HDLM.flac",
    "ressort": f"{S26}/Epic Stock Media - HD Lock And Mechanism Sound Design Kit/MECHMisc_Tool Tape Measure Pull Retract Spring Slide Spin Long 07_ESM_HDLM.flac",
    "mecanisme": f"{S26}/Epic Stock Media - HD Lock And Mechanism Sound Design Kit/MACHMech_Mechanism Counting Machine Interact Loose Container Short 01_ESM_HDLM.flac",
}


def boucle(x, d, xf=0.3):
    """x repete en fondu enchaine jusqu'a durer d secondes (un bourdon, un moteur)."""
    f = n_(xf)
    out = x.copy()
    while len(out) < n_(d):
        a, b = out[-f:] * np.linspace(1, 0, f), x[:f] * np.linspace(0, 1, f)
        out = np.concatenate([out[:-f], a + b, x[f:]])
    return out[:n_(d)]


def note_la(st, g=1.0, d=0.8, coupure=600):
    """Une note claire (l'anneau de la Falchion) a st demi-tons du la 880."""
    return fondu(filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, 880.0 * 2 ** (st / 12)), "highpass", coupure), d) * g


def eclair_sec(variante, d=0.35):
    """Une decharge electrique seche (le zap, sans sa queue)."""
    return coupe(piece(VALO["zap"], 0.0 + 0.5 * variante, 0.6 + 0.5 * variante), d)


# Jett (Destruction) ------------------------------------------------------------

def jett_vent(variante):
    """Vent Arriere (actif, Destruction ; Jett.java : 8 ticks de dash) : une bourrasque s'ouvre derriere Jett et la jette
    en avant (le souffle qui claque, le vent qui file 0,4 s, l'air fendu), sur le sceau de la Destruction."""
    p = piste(1.3)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.0 + 0.2 * variante, 2.0 + 0.2 * variante), 0.01), 0.8), 0.0, 0.7)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.7), 0.6), 0.02, 0.7)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.0, 0.92)[variante]), 0.15), 0.04, 0.4)
    poser(p, fondu(montee(filtre(piece(RUBY["sifflement"], 0.1, 0.6), "highpass", 1200), 0.05), 0.45), 0.05, 0.25)
    return p


JETT_VRILLE = 0.9 * 20 / (2 * np.pi)    # Courant Ascendant : la colonne de vent tourne de 0,9 radian par tick


def jett_courant(variante):
    """Courant Ascendant (actif, Destruction ; 12 ticks) : la bourrasque s'ouvre au sol sous ses pieds (un souffle sourd
    qui la projette) et une colonne de vent en vrille monte avec elle pendant 0,6 s, de plus en plus aigue."""
    p = piste(1.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 0.9), 0.02, 0.8)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), 0.02, 0.4)
    colonne = glisse(filtre(piece(VALO["rafale"], 1.0 + 0.3 * variante, 1.9 + 0.3 * variante), "highpass", 300), 0.9, 1.3)
    poser(p, fondu(montee(tourne(colonne, f=JETT_VRILLE, fond=0.45), 0.03), 0.7), 0.0, 0.6)
    poser(p, fondu(montee(glisse(piece(RUBY["sifflement"], 0.1, 0.8), 0.9, 1.25), 0.1), 0.6), 0.05, 0.3)
    return p


def jett_flottement(variante):
    """Flottement (actif, Destruction ; un interrupteur) : le vent se leve sous ses mains, un souffle doux et porteur
    qui monte, et une note claire en la."""
    p = piste(1.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.35)
    poser(p, fondu(montee(filtre(piece(VALO["rafale"], 0.6 + 0.3 * variante, 1.9 + 0.3 * variante), "lowpass", 4000), 0.3), 1.2), 0.0, 0.5)
    poser(p, fondu(montee(piece(TAKUMI["vent"], 0.3, 1.5), 0.3), 1.1), 0.05, 0.3)
    poser(p, note_la((0, 7)[variante], d=1.0), 0.15, 0.15)
    return p


JETT_LAMES = (0, 3, 7, 12, 15)          # les cinq couteaux : la, do, mi, la, do (la mineur)


def jett_ult(variante):
    """La Tempete de Lames (ultime, Destruction) : une bourrasque tourne a ses pieds et les cinq couteaux sortent de son
    dos en eventail (cinq lames qui glissent et chantent, de 0,05 a 0,4 s, en la mineur qui monte), puis flottent
    derriere elle dans un vent qui tourne."""
    p = piste(2.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 1.2), 0.02, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.02, 0.4)
    tourbillon = tourne(filtre(piece(VALO["rafale"], 0.8, 2.6), "highpass", 250), f=2.0, fond=0.5)
    poser(p, fondu(montee(tourbillon, 0.1), 1.8), 0.0, 0.45)
    poser_crete(p, fondu(piece(VALO["lames_eventail"]), 1.4), 0.3, 0.5)
    lame = filtre(piece(VALO["lame_glisse"], 0.35, 0.9), "highpass", 1500)
    for k, st in enumerate(JETT_LAMES):
        t0 = 0.05 + 0.09 * k
        poser_crete(p, coupe(vitesse(lame, 1.2 + 0.08 * k + 0.04 * variante), 0.12), t0, 0.35)
        poser(p, note_la(st, d=0.7), t0, 0.14)
    return p


def jett_lance(variante):
    """Un couteau de la Tempete de Lames, lance (clic droit pendant l'ultime) : un geste sec, la lame qui fend l'air et
    siffle, un souffle de vent."""
    p = piste(0.9)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.35, 1.45)[variante]), 0.12), 0.03, 0.6)
    poser_crete(p, fondu(filtre(vitesse(piece(VALO["lame_glisse"], 0.3, 0.9), 1.5), "highpass", 1500), 0.4), 0.04, 0.4)
    poser(p, fondu(montee(filtre(piece(RUBY["sifflement"], 0.1, 0.7), "highpass", 1500), 0.02), 0.5), 0.04, 0.3)
    poser_crete(p, coupe(filtre(piece(RUBY["souffle_air"], 0.0, 0.4), "highpass", 600), 0.15), 0.03, 0.35)
    return p


def jett_lame_impact(variante):
    """Un couteau de Jett touche une creature (joue la ou il frappe) : la lame qui entre, la chair."""
    p = piste(0.8)
    poser_crete(p, coupe(piece(VALO["poignard"], (0.0, 1.15)[variante], (0.5, 1.6)[variante]), 0.2), 0.03, 0.8)
    poser_crete(p, fondu(piece(RUBY["chair"], 0.0, 0.5), 0.4), 0.035, 0.4)
    return p


def jett_lame_sol(variante):
    """Un couteau de Jett se plante dans le decor : le coup sec, la lame qui vibre en la."""
    p = piste(0.9)
    poser(p, fondu(piece(BLAKE["bois"], 0.0 + 0.6 * variante, 0.35 + 0.6 * variante), 0.3), 0.0, 0.6)
    poser(p, fondu(tourne(note_la(12, d=0.6, coupure=800), f=24.0, fond=0.3), 0.6), 0.01, 0.2)
    return p


# Neon (Chasse) ------------------------------------------------------------------

def neon_vitesse(variante):
    """Vitesse Superieure (actif, Chasse ; un interrupteur) : Neon se ramasse et part, l'electricite jaillit (une
    decharge seche, l'energie qui siffle) et un sillage crepite au sol derriere elle."""
    p = piste(1.6)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, eclair_sec(variante, 0.15), 0.02, 0.6)
    poser_crete(p, fondu(piece(WEISS["elec_sort"]), 0.6), 0.03, 0.4)
    poser(p, fondu(montee(piece(VALO["elec_sol"], 0.15 + 0.6 * variante, 1.4 + 0.6 * variante), 0.05), 1.2), 0.03, 0.55)
    poser_crete(p, fondu(piece(VALO["scifi"]), 0.8), 0.15, 0.4)
    return p


def neon_vitesse_fin(variante):
    """Vitesse Superieure s'arrete (elle la coupe, ou la jauge est vide) : l'energie qui retombe, une decharge breve."""
    p = piste(0.9)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 1.6, 2.2), 1.0, 0.55), 0.01), 0.6), 0.0, 0.5)
    poser_crete(p, coupe(vitesse(piece(VALO["zap"], 0.0, 0.3), (0.8, 0.75)[variante]), 0.1), 0.02, 0.35)
    return p


def neon_relais(variante):
    """L'Eclair Relais, le lancer (actif, Chasse ; il part de sa main a 0,2 s) : l'energie qui se ramasse dans sa main,
    le bras qui jette, l'eclair qui part en crepitant et file."""
    p = piste(1.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_fin(p, montee(piece(VALO["charge"], 0.6, 1.1), 0.1), 0.2, 0.35)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.2), 0.1), 0.2, 0.4)
    poser_crete(p, eclair_sec(variante, 0.2), 0.2, 0.7)
    poser(p, fondu(montee(filtre(piece(VALO["scifi"], 0.3, 1.0), "highpass", 800), 0.02), 0.6), 0.2, 0.4)
    return p


def neon_relais_rebond(variante):
    """L'eclair rebondit sur le sol : une decharge qui ricoche."""
    p = piste(0.7)
    poser_crete(p, vitesse(eclair_sec(variante, 0.12), 1.15), 0.02, 0.7)
    poser_crete(p, coupe(filtre(piece(WEISS["elec_impact"], 0.0, 0.5), "highpass", 1200), 0.15), 0.03, 0.4)
    return p


RELAIS = 1.0     # l'explosion de l'Eclair Relais, une seconde apres l'impact (RELAY_DELAY_TICKS)


def neon_cercle(variante):
    """Le cercle de l'Eclair Relais (joue la ou il touche le sol) : l'impact, puis l'anneau interieur qui grandit
    pendant 1 s (un bourdon electrique qui monte et quatre bips, la, do, mi, la) ; a 1 s l'explosion de 15 blocs (le
    souffle electrique, la decharge, le grave) qui immobilise."""
    p = piste(2.8)
    poser_crete(p, fondu(piece(WEISS["elec_impact"], 0.0, 0.6), 0.4), 0.02, 0.4)
    bourdon = glisse(piece(VALO["arc_elec"], 0.1 + 0.3 * variante, 1.5 + 0.3 * variante), 0.95, 1.35)
    poser(p, montee(fondu(bourdon, RELAIS + 0.1), 0.1), 0.0, 0.4)
    for k, st in enumerate((0, 3, 7, 12)):
        ping = accorde(piece(VALO["ping_bas"], 0.0, 0.5), 370.0, 440.0 * 2 ** (st / 12))
        poser(p, fondu(ping, 0.3), 0.25 * k, 0.22 + 0.04 * k)
    t = RELAIS
    poser(p, fondu(montee(piece(VALO["elec_souffle"], 0.25, 1.6), 0.005), 1.3), t, 0.8)
    poser_crete(p, fondu(piece(WEISS["elec_impact"]), 1.0), t + 0.01, 0.6)
    poser_crete(p, fondu(piece(EPINE["decharge"]), 1.0), t + 0.01, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), t, 0.6)
    poser_crete(p, fondu(filtre(piece(EPINE["boom"], 0.0, 2.0), "lowpass", 3000), 1.4), t, 0.4)
    return p


VOIE = 5.0       # la Voie Rapide dure 5 s (DURATION_TICKS)


def neon_voie(variante):
    """La Voie Rapide (actif, Chasse) : les deux bras tendus, l'energie part de ses mains (deux arcs qui crepitent, de
    0,15 a 0,45 s), les deux murs filent sur 50 blocs en un quart de seconde (un souffle electrique qui s'eloigne), puis
    bourdonnent et crepitent jusqu'a leur fin. Leur disparition a son son."""
    p = piste(VOIE + 0.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.6)
    poser_crete(p, fondu(piece(WEISS["elec_sort"]), 0.6), 0.1, 0.5)
    for k in range(2):
        poser_crete(p, eclair_sec((k + variante) % 2, 0.15), 0.15 + 0.15 * k, 0.45)
    elan = glisse(filtre(piece(VALO["elec_sol"], 0.15, 0.9), "highpass", 400), 1.2, 0.8)
    poser(p, fondu(montee(elan, 0.02), 0.6), 0.05, 0.6)
    poser_crete(p, fondu(piece(VALO["scifi"]), 0.7), 0.15, 0.4)
    bourdon = filtre(accorde(boucle(piece(VALO["arc_elec"], 0.0, 3.9), 5.6), 98.0, 110.0), "lowpass", 5000)
    bourdon = montee(bourdon[:n_(VOIE - 0.4)], 0.5)
    bourdon[-n_(0.4):] *= np.linspace(1, 0, n_(0.4))
    poser(p, bourdon, 0.4, 0.3)
    for k, t0 in enumerate((1.0, 1.8, 2.5, 3.3, 4.0)):
        poser_crete(p, vitesse(eclair_sec(k % 2, 0.1), 1.0 + 0.1 * ((k + variante) % 3)), t0, 0.15)
    return p


def neon_voie_fin(variante):
    """Les murs de la Voie Rapide disparaissent : l'energie qui retombe, le verre qui tinte et s'efface."""
    p = piste(1.4)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 1.6, 2.4), 1.0, 0.6), 0.01), 0.8), 0.0, 0.45)
    poser(p, fondu(piece(TAKUMI["eclats_verre"], 0.0 + 0.6 * variante, 1.2 + 0.6 * variante), 1.0), 0.02, 0.4)
    poser_crete(p, fondu(piece(WEISS["verre_ton"]), 0.9), 0.05, 0.25)
    return p


def neon_ult(variante):
    """La Surmultipliee (ultime, Chasse) : Neon se cambre, les poings serres ; la foudre tombe sur elle (le tonnerre est
    celui de l'eclair de Minecraft), l'energie monte en elle, quatre eclairs la frappent de plus en plus aigus (0,05,
    0,25, 0,45, 0,65 s) et deux anneaux d'electricite s'ouvrent a ses pieds."""
    p = piste(3.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.9), 0.02, 0.5)
    poser(p, fondu(montee(piece(VALO["elec_grand"], 0.05, 2.7), 0.02), 2.5), 0.0, 0.55)
    poser_crete(p, fondu(piece(VALO["elec_souffle"]), 1.2), 0.3, 0.55)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 1.6, 2.4), 0.8, 1.4), 0.1), 0.8), 0.1, 0.4)
    for k, t0 in enumerate((0.05, 0.25, 0.45, 0.65)):
        poser_crete(p, vitesse(eclair_sec((k + variante) % 2, 0.15), 1.0 + 0.1 * k), t0, 0.4)
    poser(p, fondu(montee(piece(VALO["elec_sol"], 0.15, 0.7), 0.02), 0.5), 0.05, 0.4)          # les anneaux
    return p


# Sage (Harmonie) ----------------------------------------------------------------

def jade(debut, fin, g=1.0):
    """La lumiere de jade de Sage : un ton clair accorde en mi."""
    return accorde(piece(VALO["lumiere"], debut, fin), 294.0, 330.0) * g


def sage_soin(variante):
    """L'Orbe de Soin (actif, Harmonie) : l'orbe vert se forme dans sa main (une lumiere claire en mi, une note), elle
    le tend, et il quitte sa main a 0,3 s pour rejoindre son allie (un souffle doux). Le soin a son son, sur l'allie."""
    p = piste(1.6)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(jade(0.4, 1.6), 0.1), 1.0), 0.0, 0.45)
    poser(p, note_la((7, 4)[variante], d=0.9), 0.02, 0.2)
    souffle = filtre(piece(VALO["rafale"], 1.0, 1.6), "lowpass", 5000)
    poser(p, fondu(montee(souffle, 0.05), 0.4), 0.3, 0.35)
    poser(p, fondu(montee(accorde(piece(TAKUMI["scintillement"], 6.0, 7.0), 246.9, 220.0), 0.1), 0.8), 0.3, 0.2)
    return p


def sage_soin_recu(variante):
    """Le soin de Sage arrive sur l'allie (attache a lui, pendant le soin) : des cloches en la majeur, une lumiere de
    jade qui l'enveloppe, une harpe qui monte et un scintillement qui s'eteint."""
    p = piste(3.4)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 2.4 + 0.8 * variante), 527.0, 440.0), 1.4), 0.0, 0.35)
    poser(p, fondu(montee(jade(0.6, 3.4), 0.2), 2.8), 0.0, 0.45)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0), 1.5), 0.1, 0.25)
    poser(p, fondu(montee(accorde(piece(TAKUMI["scintillement"], 6.0, 9.0), 246.9, 220.0), 0.3), 3.0), 0.05, 0.25)
    return p


def sage_lenteur(variante):
    """L'Orbe de Lenteur, le lancer (actif, Harmonie ; l'orbe part de sa main a 0,2 s) : l'orbe dans sa paume, le bras
    qui lance par en dessous, l'orbe qui file en tintant."""
    p = piste(1.2)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(jade(0.5, 0.9), 0.05), 0.3), 0.0, 0.3)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (0.9, 0.85)[variante]), 0.12), 0.2, 0.45)
    poser(p, fondu(montee(filtre(piece(VALO["rafale"], 1.1, 1.8), "highpass", 500), 0.02), 0.5), 0.2, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.6), 0.22, 0.25)
    return p


SAGE_ACCORD = (0, 4, 7, 12, 16)          # la majeur : la, do#, mi, la, do#


def sage_lenteur_eclat(variante):
    """L'Orbe de Lenteur eclate au sol (joue la ou il tombe) : le verre qui eclate, le tapis de cristal qui s'etend en
    0,25 s (cinq eclats, la majeur qui monte), puis un ton qui ralentit et descend sur la zone, le givre."""
    p = piste(3.2)
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 0.8), 0.02, 0.7)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.9), 0.03, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), 0.02, 0.35)
    eclat = piece(WEISS["glace_eclats"], 0.3, 0.7)
    for k, st in enumerate(SAGE_ACCORD):
        poser(p, note_la(st, d=0.7), 0.05 * (k + 1), 0.16)
        poser_crete(p, coupe(vitesse(eclat, 1.0 + 0.08 * k + 0.04 * variante), 0.08), 0.05 * (k + 1), 0.2)
    poser(p, fondu(montee(glisse(jade(0.6, 3.0), 1.0, 0.8), 0.2), 2.6), 0.25, 0.3)
    poser(p, fondu(montee(piece(WEISS["givre"], 0.3, 2.4), 0.2), 2.2), 0.25, 0.22)
    return p


BARRIERE = 0.4   # Orbe Barriere : l'orbe touche le sol (RISE_AT = 8 ticks), puis une rangee tous les 2 ticks


def sage_barriere(variante):
    """L'Orbe Barriere (actif, Harmonie) : l'orbe dans sa paume (une note en mi), elle l'abat vers le sol, il touche a
    0,4 s (le verre qui eclate, le poids) et le mur d'emeraude se leve en quatre rangees jusqu'a 0,7 s (la pierre et le
    cristal qui craquent, la majeur qui monte)."""
    p = piste(2.2)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.6)
    poser(p, fondu(montee(jade(0.5, 1.0), 0.05), 0.35), 0.0, 0.35)
    poser(p, note_la(7, d=0.6), 0.02, 0.15)
    poser_fin(p, fondu(filtre(piece(VALO["rafale"], 1.1, 1.5), "lowpass", 4000), 0.15), BARRIERE, 0.3)
    t = BARRIERE
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 0.6), t, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), t, 0.6)
    eclat = piece(WEISS["glace_eclats"], 0.3, 0.7)
    for k in range(4):
        t0 = t + 0.1 * k
        pierre = piece(EPEE["pierres"], 0.29 * ((k + variante) % 3), 0.07 + 0.29 * ((k + variante) % 3))
        poser_crete(p, coupe(vitesse(pierre, 1.0 + 0.06 * k), 0.06), t0, 0.45)
        poser_crete(p, coupe(vitesse(eclat, 0.9 + 0.08 * k), 0.1), t0 + 0.01, 0.3)
        poser(p, note_la(SAGE_ACCORD[k], d=0.6), t0, 0.12)
    poser(p, fondu(montee(accorde(piece(TAKUMI["scintillement"], 6.0, 7.2), 246.9, 220.0), 0.1), 1.0), t + 0.3, 0.2)
    return p


def sage_ult(variante):
    """La Resurrection, le lancer (ultime, Harmonie ; le menu du choix s'ouvre) : la lumiere de jade qui grandit en elle,
    une harpe qui monte, un eclat de puissance et un carillon en la, sur le sceau de l'Harmonie."""
    p = piste(3.0)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(montee(jade(0.0, 2.6), 0.3), 2.4), 0.0, 0.5)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0), 1.6), 0.2, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.6), 0.6, 0.45)
    poser(p, fondu(montee(accorde(piece(TAKUMI["carillon"], 2.0 + variante, 3.6 + variante), 493.9, 440.0), 0.3), 1.4), 0.5, 0.3)
    return p


RESURRECTION = 1.35   # le cocon eclate et l'allie se releve (t == 27)


def sage_resurrection(variante):
    """La Resurrection (joue la ou l'allie revient) : le cocon de jade pousse du sol (0,1 a 0,6 s : le cristal qui
    grandit), la colonne de lumiere et quatre resonances en la majeur qui montent (0,3, 0,6, 0,9, 1,2 s), un coeur qui
    bat, puis a 1,35 s le cocon vole en eclats : il se releve (le verre, un eclat de puissance, des cloches, une
    harpe)."""
    p = piste(3.8)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.7)
    pousse = glisse(filtre(piece(WEISS["glace_glisse"], 0.0, 0.8), "highpass", 800), 0.8, 1.3)
    poser(p, fondu(montee(pousse, 0.05), 0.6), 0.1, 0.4)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.9), 0.55, 0.35)
    poser(p, fondu(montee(jade(0.0, 1.5), 0.2), RESURRECTION), 0.0, 0.45)
    for k, st in enumerate((0, 4, 7, 12)):
        poser(p, note_la(st - 12, d=0.9), 0.3 * (k + 1), 0.2 + 0.03 * k)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 400), 0.5), 1.15, 0.5)
    t = RESURRECTION
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 0.8), t, 0.6)
    poser(p, fondu(piece(TAKUMI["eclats_verre"], 0.0, 1.4), 1.2), t, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.6), t, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), t, 0.45)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 3.0 + 0.8 * variante), 527.0, 440.0), 2.0), t, 0.35)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0), 1.6), t + 0.02, 0.3)
    return p


# Sova (Nihilite) ----------------------------------------------------------------

SOVA_CHARGE = 1.0     # l'arc est bande a fond en 20 ticks


def sova_arc_charge(variante):
    """Sova bande son arc electrique (attache a lui ; coupe s'il tire plus tot) : l'energie qui monte le long de la
    corde pendant 1 s (un bourdon, cinq bips de plus en plus aigus), et a pleine charge un tintement en la."""
    p = piste(1.8)
    poser_fin(p, montee(piece(VALO["charge"], 0.0, 1.1), 0.1), SOVA_CHARGE, 0.5)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 0.2, 1.4), 0.85, 1.25), 0.2), 1.1), 0.0, 0.25)
    for k in range(5):
        bip = accorde(piece(VALO["ping_bas"], 0.0, 0.3), 370.0, 440.0 * 2 ** ((0, 3, 5, 7, 10)[k] / 12))
        poser(p, fondu(bip, 0.18), 0.2 * k, 0.15 + 0.02 * k)
    poser(p, fondu(accorde(piece(VALO["ping_clair"], 0.0, 1.2), 490.0, 880.0), 0.8), SOVA_CHARGE, 0.4)
    poser(p, fondu(montee(piece(VALO["arc_elec"], 1.6, 2.3), 0.05), 0.7), SOVA_CHARGE, 0.2)
    return p


def sova_tir(variante, reco=False):
    """Une fleche de Sova part (actif, Nihilite) : la corde lachee, le dard electrique qui file (un souffle, une
    decharge), sur le sceau de la Nihilite ; la fleche de reconnaissance laisse un sonar dans son sillage."""
    p = piste(1.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.45)
    poser_crete(p, fondu(piece(TAKUMI["tir_arc"]), 0.9), 0.03, 0.6)
    poser_crete(p, coupe(piece(YUMI["corde"]), 0.2), 0.02, 0.45)
    poser_crete(p, vitesse(eclair_sec(variante, 0.15), 1.2), 0.04, 0.45)
    poser(p, fondu(montee(filtre(piece(VALO["scifi"], 0.3, 1.1), "highpass", 700), 0.02), 0.6), 0.04, 0.4)
    if reco:
        poser(p, fondu(accorde(piece(VALO["ping"], 0.0, 1.2), 386.0, 330.0), 1.0), 0.1, 0.3)
    return p


ELECTRO_BIPS, ELECTRO = (0.05, 0.3, 0.55, 0.8), 1.05   # l'Electrofleche clignote (tick % 5 == 1), explose au tick 21


def sova_electro_impact(variante):
    """L'Electrofleche se plante (joue la ou elle touche) : le dard dans le bloc, quatre bips de plus en plus aigus, et
    a 1,05 s la sphere electrique de 6 blocs (le souffle, la decharge, le grave)."""
    p = piste(2.4)
    poser(p, fondu(piece(BLAKE["bois"], 0.0 + 0.6 * variante, 0.3 + 0.6 * variante), 0.25), 0.0, 0.5)
    poser_crete(p, coupe(piece(VALO["mecanisme"]), 0.05), 0.01, 0.3)
    for k, t0 in enumerate(ELECTRO_BIPS):
        bip = accorde(piece(VALO["ping_bas"], 0.0, 0.25), 370.0, 880.0 * 2 ** ((0, 2, 3, 5)[k] / 12))
        poser(p, fondu(bip, 0.15), t0, 0.25 + 0.04 * k)
    t = ELECTRO
    poser(p, fondu(montee(piece(VALO["elec_souffle"], 0.25, 1.5), 0.005), 1.1), t, 0.8)
    poser_crete(p, vitesse(eclair_sec(variante, 0.2), 0.9), t, 0.6)
    poser_crete(p, fondu(piece(WEISS["elec_impact"]), 0.9), t + 0.01, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.7), t, 0.5)
    return p


RECO_ONDES, RECO_FIN = (0.05, 1.55, 3.05), 6.0   # la Fleche de reconnaissance : trois ondes (ticks 1, 31, 61), fin au tick 120


def sova_reco_impact(variante):
    """La Fleche de reconnaissance se plante (joue la ou elle touche) : le dard dans le bloc, puis trois ondes de sonar
    qui balaient 40 blocs (un ping en mi, un souffle qui s'etend, une decharge sourde), et a 6 s le dard qui se brise."""
    p = piste(RECO_FIN + 0.8)
    poser(p, fondu(piece(BLAKE["bois"], 0.0 + 0.6 * variante, 0.3 + 0.6 * variante), 0.25), 0.0, 0.5)
    for k, t0 in enumerate(RECO_ONDES):
        poser(p, fondu(accorde(piece(VALO["ping"], 0.0, 1.4), 386.0, 330.0), 1.3), t0, 0.55)
        onde = glisse(filtre(piece(VALO["rafale"], 1.1, 2.2), "highpass", 400), 1.1, 0.8)
        poser(p, fondu(montee(onde, 0.05), 1.0), t0, 0.3)
        poser_crete(p, coupe(filtre(piece(WEISS["elec_impact"], 0.0, 0.5), "lowpass", 2500), 0.2), t0 + 0.01, 0.3)
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 0.5), RECO_FIN, 0.4)
    poser_crete(p, vitesse(eclair_sec(variante, 0.12), 1.2), RECO_FIN, 0.35)
    return p


DRONE = 10.0     # le Drone Rapace vole 10 s (200 ticks)


QUADRICOPTERE = (5.5, 18.5, 2235.0)   # le petit drone en vol tenu (s), et le chant de ses moteurs (Hz)


def rotor(d):
    """Le bourdon du drone : un petit quadricoptere qui vole sur place, pres du micro. Ses moteurs chantent vers
    2,2 kHz : accordes sur le do# (la tierce du la). Chaque appel le prend a un autre endroit du vol."""
    debut, fin, f_moteurs = QUADRICOPTERE
    x = accorde(entier("quadricoptere", debut, fin), f_moteurs, 2217.5)
    n = n_(d)
    k = n_(1.5 * a_tour("rotor", 3))
    x = x[k:k + n] if len(x) - k >= n else prolonge(x, n)
    return 0.65 * x / (np.abs(x).max() + 1e-9)


def sova_drone(variante):
    """Le Drone Rapace (actif, Nihilite) : Sova leve le bras et lache le drone (le moteur qui se deploie, l'electronique
    qui s'eveille, un souffle qui monte), sur le sceau de la Nihilite. Son vol a son son, qui le suit."""
    p = piste(1.6)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(VALO["servo"]), 0.9), 0.15, 0.7)
    poser(p, fondu(montee(filtre(piece(VALO["robot"], 0.0 + 0.4 * variante, 1.2 + 0.4 * variante), "highpass", 500), 0.05), 0.9), 0.05, 0.35)
    poser(p, fondu(montee(glisse(filtre(piece(VALO["rafale"], 1.0, 1.8), "highpass", 600), 0.9, 1.3), 0.1), 0.7), 0.05, 0.3)
    poser(p, fondu(montee(rotor(1.2), 0.4), 1.2), 0.3, 0.35)
    return p


def sova_drone_vol(variante):
    """Le vol du drone (attache a lui, 10 s) : le bourdon des pales et du moteur, qui se tait a la fin."""
    p = piste(DRONE)
    poser(p, fondu(montee(rotor(DRONE), 0.5), DRONE), 0.0, 0.6)
    p[-n_(0.8):] *= np.linspace(1, 0, n_(0.8)) ** 1.5
    return p


def sova_drone_tir(variante):
    """Le drone tire une fleche de Faiblesse : une petite corde electrique et une decharge breve."""
    p = piste(0.7)
    poser_crete(p, coupe(vitesse(piece(TAKUMI["tir_arc"]), 1.4), 0.2), 0.02, 0.5)
    poser_crete(p, vitesse(eclair_sec(variante, 0.1), 1.4), 0.02, 0.4)
    return p


def sova_drone_fin(variante):
    """Le drone se detruit au bout de 10 s : un petit eclat, le metal, une decharge."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 0.6), 0.02, 0.6)
    poser_crete(p, fondu(piece(EPINE["metal_broye"], 0.0, 0.5), 0.4), 0.03, 0.4)
    poser_crete(p, vitesse(eclair_sec(variante, 0.12), 1.1), 0.03, 0.4)
    return p


def sova_ult(variante):
    """La Fureur du Chasseur (ultime, Nihilite) : Sova leve son arc et l'energie converge sur lui (une charge qui monte,
    des eclairs qui arrivent de 0,15 a 0,75 s, un grand bourdon electrique), sur le sceau de la Nihilite."""
    p = piste(3.0)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.02, 0.45)
    poser(p, fondu(montee(piece(VALO["elec_grand"], 0.05, 2.6), 0.05), 2.4), 0.0, 0.5)
    poser(p, montee(piece(VALO["charge"], 0.0, 1.1), 0.2), 0.0, 0.4)
    for k, t0 in enumerate((0.15, 0.35, 0.55, 0.75)):
        poser_crete(p, vitesse(eclair_sec((k + variante) % 2, 0.12), 0.9 + 0.08 * k), t0, 0.3)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 1.6, 2.4), 0.8, 1.2), 0.2), 1.4), 0.2, 0.35)
    return p


def sova_ult_charge(variante):
    """Un tir de la Fureur se prepare (0,4 s) : l'energie se rassemble en une boule devant l'arc, qui monte."""
    p = piste(0.6)
    poser_fin(p, montee(piece(VALO["charge"], 0.6, 1.1), 0.05), 0.4, 0.6)
    poser_fin(p, montee(glisse(piece(VALO["arc_elec"], 1.6, 2.0), 0.8, 1.5), 0.05), 0.4, 0.35)
    return p


def sova_ult_tir(variante):
    """Un rayon de la Fureur du Chasseur : la corde qui claque, le rayon qui traverse tout sur 60 blocs (une decharge
    enorme, le rayon, le grave), et les eclairs qui serpentent autour de lui."""
    p = piste(2.4)
    poser_crete(p, coupe(piece(YUMI["corde"]), 0.2), 0.01, 0.5)
    poser(p, fondu(montee(piece(VALO["elec_souffle"], 0.25, 1.8), 0.005), 1.5), 0.0, 0.8)
    poser(p, fondu(piece(TAKUMI["rayon"], 0.0 + 2.8 * variante, 1.4 + 2.8 * variante), 1.2), 0.0, 0.55)
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.0), 1.6), 0.02, 0.55)
    poser_crete(p, fondu(piece(EPINE["decharge"]), 1.0), 0.02, 0.5)
    for k, t0 in enumerate((0.08, 0.16, 0.24)):
        poser_crete(p, vitesse(eclair_sec((k + variante) % 2, 0.1), 1.1 + 0.1 * k), t0, 0.3)
    return p


def sova_ult_impact(variante):
    """Un adversaire traverse par le rayon de la Fureur (joue la ou il est) : la decharge qui le frappe."""
    p = piste(0.9)
    poser_crete(p, fondu(piece(WEISS["elec_impact"]), 0.7), 0.02, 0.7)
    poser_crete(p, vitesse(eclair_sec(variante, 0.15), 1.0), 0.02, 0.5)
    poser_crete(p, fondu(piece(RUBY["chair"], 0.0, 0.5), 0.4), 0.03, 0.3)
    return p


def sova_ult_fin(variante):
    """La Fureur du Chasseur prend fin : l'energie de l'arc qui retombe et s'eteint."""
    p = piste(1.2)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 1.6, 2.4), 1.0, 0.55), 0.01), 0.8), 0.0, 0.5)
    poser(p, fondu(accorde(piece(VALO["ping_bas"], 0.0, 0.6), 370.0, 220.0), 0.6), 0.02, 0.3)
    return p


# Les armes a feu (toutes les agents) --------------------------------------------

ARMES = ("pistolet", "smg", "pompe", "fusil", "sniper", "mitrailleuse")   # les categories de Guns.java


def arme_tir(categorie, variante):
    """Un tir d'arme a feu, par categorie (les tirs libres du pack public, et la mecanique) : le pistolet, net et
    claquant, sa culasse ; le SMG, leger et sec ; le fusil a pompe, lourd et large, le coup de pompe a 0,35 s ; le
    fusil, le claquement de la balle ; le sniper, enorme, son echo et la culasse a 0,5 s ; la mitrailleuse, breve et
    grave (elle tire en rafale)."""
    tir = piece(RUBY["tir"][variante % 3])
    if categorie == "pistolet":
        p = piste(0.7)
        poser_crete(p, vitesse(tir, 1.2), 0.01, 0.9)
        poser_crete(p, fondu(piece(RUBY["punch"], 0.05, 0.3), 0.2), 0.012, 0.25)
        poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), 1.3), 0.04), 0.06, 0.35)
    elif categorie == "smg":
        p = piste(0.45)
        poser_crete(p, coupe(vitesse(tir, 1.4), 0.12), 0.01, 0.9)
        poser_crete(p, coupe(piece(VALO["mecanisme"]), 0.04), 0.04, 0.25)
    elif categorie == "pompe":
        p = piste(1.3)
        poser_crete(p, vitesse(tir, 0.8), 0.01, 0.9)
        poser_crete(p, fondu(filtre(piece(RUBY["canon"]), "lowpass", 2500), 0.8), 0.012, 0.6)
        poser_crete(p, fondu(piece(RUBY["punch"], 0.05, 0.4), 0.3), 0.012, 0.35)
        poser_crete(p, fondu(piece(EPINE["sub"]), 0.6), 0.015, 0.5)
        poser_crete(p, coupe(piece(VALO["loquet"]), 0.06), 0.35, 0.5)                       # la pompe
        poser(p, fondu(piece(VALO["ressort"], 1.35, 1.65), 0.25), 0.37, 0.35)
    elif categorie == "fusil":
        p = piste(0.8)
        poser_crete(p, tir, 0.01, 0.9)
        poser_crete(p, fondu(filtre(piece(RUBY["canon"]), "lowpass", 2000), 0.5), 0.012, 0.35)
        claque = piece(EPINE["claque"])
        poser_crete(p, coupe(filtre(claque[n_(0.15):n_(0.27)], "highpass", 2500), 0.04), 0.008, 0.3)
    elif categorie == "sniper":
        p = piste(1.6)
        poser_crete(p, vitesse(tir, 0.75), 0.01, 0.9)
        poser_crete(p, fondu(filtre(piece(RUBY["canon"]), "lowpass", 2500), 1.2), 0.012, 0.7)
        poser_crete(p, fondu(piece(EPINE["sub"]), 1.0), 0.015, 0.6)
        claque = piece(EPINE["claque"])
        poser_crete(p, coupe(filtre(claque[n_(0.15):n_(0.27)], "highpass", 2500), 0.04), 0.008, 0.35)
        poser_crete(p, coupe(piece(VALO["loquet"]), 0.06), 0.5, 0.45)                       # la culasse
        poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), 0.95), 0.06), 0.62, 0.4)
    else:
        p = piste(0.5)
        poser_crete(p, coupe(vitesse(tir, 1.1), 0.2), 0.01, 0.9)
        poser_crete(p, fondu(piece(EPINE["sub"]), 0.3), 0.015, 0.4)
    return p


def arme_recharge(variante):
    """Le rechargement commence : le chargeur qui se libere et glisse hors de l'arme."""
    p = piste(0.9)
    poser_crete(p, coupe(vitesse(piece(VALO["loquet"]), (1.1, 1.0)[variante]), 0.05), 0.02, 0.6)
    poser(p, fondu(piece(VALO["ressort"], 1.35 + 0.3 * variante, 1.75 + 0.3 * variante), 0.35), 0.08, 0.4)
    poser_crete(p, coupe(piece(VALO["mecanisme"]), 0.05), 0.3, 0.35)
    return p


def arme_recharge_fin(variante):
    """Le rechargement est fini : le chargeur qui claque en place, la culasse armee."""
    p = piste(0.8)
    poser_crete(p, coupe(piece(VALO["mecanisme"]), 0.05), 0.02, 0.5)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), (1.0, 1.1)[variante]), 0.06), 0.12, 0.6)
    poser_crete(p, coupe(piece(EPEE["declic"]), 0.04), 0.16, 0.35)
    return p


def arme_tete(variante):
    """Un tir a la tete (joue la ou est la victime) : un tintement metallique tres aigu en la, et le coup sec."""
    p = piste(0.9)
    poser(p, note_la((12, 19)[variante], d=0.6, coupure=1500), 0.0, 0.45)
    poser_crete(p, coupe(filtre(piece(YANG["punch_lourd"]), "highpass", 800), 0.08), 0.01, 0.5)
    poser_crete(p, fondu(piece(RUBY["chair"], 0.0, 0.4), 0.3), 0.015, 0.3)
    return p


def arme_achat(variante):
    """Un achat a la boutique d'armes : une piece qui tinte, le compte de credits qui s'affiche, une note claire."""
    p = piste(0.9)
    poser_crete(p, fondu(piece(VALO["piece"]), 0.5), 0.02, 0.5)
    poser_crete(p, fondu(piece(VALO["credits"]), 0.3), 0.04, 0.4)
    poser(p, note_la((7, 12)[variante], d=0.5, coupure=900), 0.05, 0.2)
    return p


def valorant():
    """Les sons de Valorant, refaits selon la bible et cales sur leurs animations : Jett (Destruction), Neon (Chasse),
    Sage (Harmonie), Sova (Nihilite), et les armes a feu et la boutique de tous les agents."""
    sons = {}
    for v in range(2):
        n = v + 1
        for cle, recette, rang, voie in (
                ("jett_vent", jett_vent, "actif", "destruction"), ("jett_courant", jett_courant, "actif", "destruction"),
                ("jett_flottement", jett_flottement, "actif", "destruction"), ("jett_ult", jett_ult, "ultime", "destruction"),
                ("jett_ult_lance", jett_lance, "actif", "destruction"), ("jett_lame_impact", jett_lame_impact, "passif", "destruction"),
                ("jett_lame_sol", jett_lame_sol, "interface", "destruction"),
                ("neon_vitesse", neon_vitesse, "actif", "chasse"), ("neon_vitesse_fin", neon_vitesse_fin, "passif", "chasse"),
                ("neon_relais", neon_relais, "actif", "chasse"), ("neon_relais_rebond", neon_relais_rebond, "interface", "chasse"),
                ("neon_relais_cercle", neon_cercle, "actif", "chasse"), ("neon_voie", neon_voie, "actif", "chasse"),
                ("neon_voie_fin", neon_voie_fin, "passif", "chasse"), ("neon_ult", neon_ult, "ultime", "chasse"),
                ("sage_soin", sage_soin, "actif", "harmonie"), ("sage_soin_recu", sage_soin_recu, "passif", "harmonie"),
                ("sage_lenteur", sage_lenteur, "actif", "harmonie"), ("sage_lenteur_eclat", sage_lenteur_eclat, "actif", "harmonie"),
                ("sage_barriere", sage_barriere, "actif", "harmonie"), ("sage_ult", sage_ult, "ultime", "harmonie"),
                ("sage_ult_resurrection", sage_resurrection, "ultime", "harmonie"),
                ("sova_arc_charge", sova_arc_charge, "interface", "nihilite"),
                ("sova_electro", sova_tir, "actif", "nihilite"), ("sova_reco", lambda x: sova_tir(x, reco=True), "actif", "nihilite"),
                ("sova_electro_impact", sova_electro_impact, "actif", "nihilite"),
                ("sova_reco_impact", sova_reco_impact, "actif", "nihilite"),
                ("sova_drone", sova_drone, "actif", "nihilite"), ("sova_drone_tir", sova_drone_tir, "interface", "nihilite"),
                ("sova_drone_fin", sova_drone_fin, "passif", "nihilite"), ("sova_ult", sova_ult, "ultime", "nihilite"),
                ("sova_ult_charge", sova_ult_charge, "actif", "nihilite"), ("sova_ult_tir", sova_ult_tir, "ultime", "nihilite"),
                ("sova_ult_impact", sova_ult_impact, "passif", "nihilite"), ("sova_ult_fin", sova_ult_fin, "passif", "nihilite"),
                ("valorant_recharge", arme_recharge, "interface", "chasse"),
                ("valorant_recharge_fin", arme_recharge_fin, "interface", "chasse"),
                ("valorant_tete", arme_tete, "passif", "chasse"), ("valorant_achat", arme_achat, "interface", "chasse"),
                ("valorant_balle_impact", crescent_impact, "passif", "chasse"),
                ("valorant_balle_sol", crescent_sol, "interface", "chasse")):
            sons[f"{cle}_{n}"] = bible.ogive(recette(v), rang, voie)
    sons["sova_drone_vol"] = bible.ogive(sova_drone_vol(0), "interface", "nihilite")
    for cat in ARMES:
        for v in range(3):
            sons[f"valorant_tir_{cat}_{v + 1}"] = bible.ogive(arme_tir(cat, v), "actif" if cat in ("pompe", "sniper") else "passif", "chasse")
    return sons


# --------------------------------------------------------------------------- Shingeki no Kyojin

SNK_S = {
    "rugissement": f"{S17}/MatiasMacSD - CREATURES ZONE/Creature_Dragon_Roar_01.flac",                  # 0,1 a 1,4 s
    "grognement": f"{S18}/Olivier Girardot - Monsters/Monster Growls 4.flac",                           # 0,2 a 1,0 s
    "morsure": f"{S18}/Olivier Girardot - Monsters/Monster Bite 3.flac",                                # crete 0,2 s
    "hurlement": f"{S26}/Epic Stock Media - Humanoid Creatures Vol 4 - Monstrous and Undead Creature Vocalization Sound Sets/CREAMnstr_Designed Sea Beast Creature Pain Intense Yell Long 04_ESM_HC4.flac",
    "souffle_titan": f"{S26}/SoundBits - Vox Bestiae - Source Elements/CREAHmn_Violent Humanoid Creature Exhale Short 4_SNDBTS_VB-SE.flac",
    "gorge": f"{S17}/Eiravaein Sound - Mouthy/Mouthy,growl,sustained,low,steady.flac",
    "os": f"{S18}/Articulated Sounds - Bones & Blood - Gore Elements/GORE Crack bones crush and break with tension.flac",    # craque a 0,85 s
    "chair_pression": f"{S18}/Articulated Sounds - Bones & Blood - Gore Elements/GORE Squeeze flesh with squealing air pressure.flac",  # 1,45 s
    "chair_dechire": f"{S19}/Sound Spark LLC – Gore/Attack_Gore_Flesh_Rip_01.flac",
    "chair_ecrase": f"{S19}/Sound Spark LLC – Gore/Smash_Gore_Juicy_Smash_07.flac",
    "sourd": f"{S20}/Shapeforms - Hit & Punch/IMPACT_LOW_THUD_10.flac",
    "corde": f"{S19}/Rock The Speakerbox - Melee/MELEE - CK - ROPE WHOOSH Fast Light 01.flac",            # 0,1-0,3 s
    "mousqueton": f"{S26}/344 Audio - Climbing Gear Foley Vol. 1/EQUISprt_Climbing Gear, Flicking Carabiner On Rope_344 Audio_Climbing Gear Foley Vol 1.flac",  # 0,1, 1,0 s
}


JETS_VAPEUR = ((0.0, 0.98), (2.38, 3.48), (4.8, 5.63), (7.21, 8.03), (9.6, 10.55))   # les cinq jets de l'enregistrement (s)
SOUFFLE_TENU = (2.0, 10.6)     # le souffleur d'air comprime en marche, sans sa mise en route ni son arret (s)


def gaz(d, coupure=1800, chute=0.35):
    """Le gaz de l'equipement tridimensionnel qui part d'un coup : un vrai jet sous pression, sec, qui s'eteint vite.
    Les cinq jets de vapeur et le jet d'air comprime de la banque, a tour de role ; un jet trop court pour d est
    ralenti (plus grave, comme un plus gros jet), jusqu'a 0,7 fois sa vitesse."""
    k = a_tour("gaz", len(JETS_VAPEUR) + 1)
    x = des_l_attaque(entier("air_comprime", 0.0, 0.45) if k == len(JETS_VAPEUR) else entier("jets_vapeur", *JETS_VAPEUR[k]))
    n = n_(d)
    if len(x) < 0.8 * n:
        x = vitesse(x, max(0.7, len(x) / (0.8 * n)))
    t = np.arange(n) / SR
    b = filtre(filtre(a_longueur(x, n), "highpass", coupure), "lowpass", 11000)
    return b / (np.abs(b).max() + 1e-9) * np.minimum(1, t / 0.004) * np.exp(-t / (d * chute))


def jet_gaz(d, coupure=2200):
    """Le gaz qui pousse en continu (la traction, la vapeur) : le souffle tenu d'un souffleur d'air comprime, pris a un
    autre endroit a chaque appel (et recolle a lui-meme si d est plus long que le passage)."""
    x = entier("souffleur", *SOUFFLE_TENU)
    n = n_(d)
    k = min(n_(1.3 * a_tour("jet_gaz", 5)), max(0, len(x) - n))
    x = x[k:k + n] if len(x) - k >= n else prolonge(x, n)
    t = np.arange(n) / SR
    b = filtre(filtre(x, "highpass", coupure), "lowpass", 9000)
    env = np.minimum(1, t / 0.03)
    env[-n_(min(0.2, d / 3)):] *= np.linspace(1, 0, n_(min(0.2, d / 3)))
    return b / (np.abs(b).max() + 1e-9) * env


def deux_lames(p, t, g, variante):
    """Les deux lames de l'equipement qui fendent l'air ensemble, et leur acier qui chante."""
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.1, 1.0)[variante]), 0.15), t, 0.55 * g)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.25, 1.15)[variante]), 0.15), t + 0.04, 0.45 * g)
    poser(p, fondu(filtre(piece(EPEE["degaine"], 4.45, 4.85), "highpass", 1500), 0.3), t, 0.3 * g)


# L'equipement tridimensionnel (commun aux quatre) ----------------------------

ODM_VOL = 3.0    # la traction du grappin dure au plus 3 s (60 ticks)


def odm_tir(variante):
    """L'equipement tridimensionnel, le tir du grappin : le gaz qui part d'un coup, le lanceur qui claque, le cable
    qui se deroule en sifflant."""
    p = piste(0.9)
    poser(p, gaz(0.35), 0.0, 0.5)
    poser_crete(p, coupe(vitesse(piece(VALO["loquet"]), (1.2, 1.1)[variante]), 0.05), 0.01, 0.6)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.5), 0.3), 0.02, 0.3)
    poser(p, fondu(montee(vitesse(piece(VALO["ressort"], 1.35 + 0.2 * variante, 1.8 + 0.2 * variante), 1.3), 0.01), 0.4), 0.03, 0.4)
    poser_crete(p, coupe(piece(SNK_S["corde"], 0.05, 0.4), 0.15), 0.06, 0.35)
    return p


def odm_accroche(variante):
    """Le grappin mord (joue la ou il s'accroche) : le crochet qui se plante, le mousqueton qui claque, le cable qui
    se tend."""
    p = piste(0.8)
    poser(p, fondu(piece(BLAKE["bois"], 0.0 + 0.6 * variante, 0.25 + 0.6 * variante), 0.2), 0.0, 0.5)
    poser_crete(p, coupe(piece(SNK_S["mousqueton"], (0.0, 0.85)[variante], (0.45, 1.3)[variante]), 0.12), 0.02, 0.6)
    poser_crete(p, coupe(filtre(piece(TAKUMI["corde"], 2.4, 2.8), "highpass", 800), 0.2), 0.05, 0.3)
    return p


def odm_vol(variante):
    """La traction du grappin (attachee au joueur ; coupee quand il arrive) : le gaz qui pousse en continu, le vent de
    la vitesse, le cable qui s'enroule."""
    p = piste(ODM_VOL)
    poser(p, jet_gaz(ODM_VOL), 0.0, 0.3)
    poser(p, gaz(0.3), 0.0, 0.45)
    poser(p, fondu(montee(vent_long(ODM_VOL, 10.0 + 3.0 * variante), 0.15), ODM_VOL), 0.0, 0.55)
    enroule = boucle(vitesse(piece(VALO["ressort"], 1.35, 1.9), 1.2), ODM_VOL)
    poser(p, montee(tourne(enroule, f=9.0, fond=0.6), 0.1), 0.0, 0.22)
    p[-n_(0.3):] *= np.linspace(1, 0, n_(0.3))
    return p


def odm_vide(variante):
    """Plus de gaz : la detente qui claque a vide, un dernier souffle qui crachote."""
    p = piste(0.7)
    poser_crete(p, coupe(vitesse(piece(VALO["mecanisme"]), (1.0, 0.9)[variante]), 0.05), 0.01, 0.6)
    g = gaz(0.35, 2500, 0.5)
    t = np.arange(len(g)) / SR
    poser(p, g * (0.5 + 0.5 * np.sign(np.sin(2 * np.pi * 17 * t))), 0.06, 0.35)
    return p


# Eren (Destruction) ------------------------------------------------------------

def eren_charge(variante):
    """La Charge tridimensionnelle (actif, Destruction) : le gaz qui part a fond, Eren qui file tete la premiere sur
    l'adversaire, les deux lames qui fendent l'air en arrivant."""
    p = piste(1.3)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, gaz(0.5), 0.0, 0.6)
    poser(p, jet_gaz(0.45), 0.02, 0.3)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.1 + 0.2 * variante, 1.8 + 0.2 * variante), 0.02), 0.6), 0.0, 0.6)
    deux_lames(p, 0.3, 1.0, variante)
    return p


def eren_haine(variante):
    """Le Style Haine : le grappin a attrape un adversaire, Eren lui fonce dessus de toute sa rage (le gaz, la ruee,
    le vent)."""
    p = piste(1.3)
    poser(p, gaz(0.5), 0.0, 0.6)
    poser(p, jet_gaz(1.0), 0.0, 0.3)
    poser(p, fondu(montee(vent_long(1.0, 14.0 + variante), 0.05), 1.0), 0.0, 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux_longue"]), 0.9), 0.3), 0.15, 0.4)
    return p


def eren_haine_impact(variante):
    """Le Style Haine, l'impact (joue sur l'adversaire) : la lame qui frappe de toute la vitesse, le souffle de
    l'impact, la chair, le poids."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(RUBY["lame"], 0.1, 0.6), 0.45), 0.02, 0.8)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 0.6), 0.02, 0.5)
    poser_crete(p, fondu(piece(SNK_S["chair_ecrase"], 0.0, 0.6), 0.5), 0.03, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), 0.02, 0.5)
    return p


EREN_MORSURE, EREN_ECLAIR, EREN_PEAU = 0.45, 0.7, 2.85                 # Eren.java : BITE = 9, BOLT = 14, SKIN = 57 ticks
EREN_OS, EREN_CHAIR = (1.05, 1.25, 1.45, 1.65), (1.95, 2.15, 2.35, 2.55)   # BONES = 21, FLESH = 39, puis tous les 4 ticks


def eren_ult(variante):
    """Le Titan Assaillant (ultime, Destruction ; la transformation de 3,7 s) : Eren se mord la main a 0,45 s (la
    morsure, la chair), l'etincelle doree monte, l'eclair dore a 0,7 s (le grave, l'explosion, l'eclat ; le tonnerre
    est celui de l'eclair de Minecraft), la vapeur qui siffle, les os qui sortent un a un en craquant (1,05 a 1,65 s),
    les muscles qui poussent a vif (1,95 a 2,55 s), puis la peau se referme dans un jet de vapeur et le Titan rugit
    (2,85 s)."""
    p = piste(4.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    t = EREN_MORSURE
    poser_crete(p, fondu(piece(SNK_S["morsure"]), 0.5), t, 0.7)
    poser_crete(p, fondu(piece(SNK_S["chair_dechire"], 0.3, 0.6), 0.25), t + 0.02, 0.45)
    poser_fin(p, montee(piece(VALO["charge"], 0.8, 1.1), 0.05), EREN_ECLAIR, 0.4)
    poser_crete(p, vitesse(eclair_sec(variante, 0.1), 0.8), 0.55, 0.25)
    t = EREN_ECLAIR
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.4), 2.0), t, 0.8)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.0), t, 0.6)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.4), t, 0.4)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 1.0), t, 0.6)
    poser(p, montee(filtre(jet_gaz(3.0, 1500), "lowpass", 6000), 0.3), t + 0.05, 0.22)      # la vapeur
    poser(p, fondu(montee(piece(YANG["eteint"], 2.4, 5.2), 0.1), 2.7), t + 0.05, 0.28)
    for k, t0 in enumerate(EREN_OS):                                                        # les os
        poser_crete(p, coupe(vitesse(piece(SNK_S["os"], 0.7, 1.0), 1.0 - 0.05 * k), 0.2), t0, 0.5)
        poser_crete(p, coupe(piece(TAKUMI["craque"], 0.0, 0.6), 0.2), t0 + 0.01, 0.35)
    for k, t0 in enumerate(EREN_CHAIR):                                                     # les muscles
        poser_crete(p, fondu(vitesse(piece(SNK_S["chair_pression"], 1.25, 1.75), 1.0 - 0.04 * k), 0.4), t0, 0.6)
        poser_crete(p, fondu(piece(SNK_S["chair_dechire"], 0.7, 1.0), 0.3), t0 + 0.01, 0.45)
    t = EREN_PEAU                                                                           # il rugit
    poser(p, gaz(0.8, 1200, 0.5), t, 0.45)
    poser(p, fondu(montee(piece(SNK_S["rugissement"], 0.05, 1.8), 0.02), 1.7), t, 0.9)
    poser(p, fondu(montee(vitesse(piece(SNK_S["hurlement"], 0.2, 2.0), 0.85), 0.05), 1.6), t + 0.02, 0.4)
    return p


def eren_titan_souffle(variante):
    """Le Titan respire (toutes les 6 s tant qu'il l'est) : un souffle lourd et de la vapeur."""
    p = piste(1.2)
    poser(p, fondu(filtre(vitesse(piece(SNK_S["souffle_titan"]), (0.7, 0.65)[variante]), "lowpass", 3000), 0.6), 0.0, 0.6)
    poser(p, filtre(jet_gaz(1.0, 1500), "lowpass", 5000), 0.05, 0.2)
    return p


def eren_ult_regen(variante):
    """La regeneration du Titan (clic droit, 3 s immobile) : la vapeur qui siffle fort, la chair qui se reforme, une
    gorge qui gronde."""
    p = piste(3.2)
    poser(p, fondu(montee(piece(YANG["eteint"], 10.0 + 3.0 * variante, 13.0 + 3.0 * variante), 0.2), 2.9), 0.0, 0.45)
    poser(p, montee(filtre(jet_gaz(3.0, 1500), "lowpass", 6000), 0.3), 0.0, 0.25)
    poser(p, fondu(montee(piece(SNK_S["chair_pression"], 0.1, 1.3), 0.1), 1.2), 0.3, 0.35)
    poser(p, fondu(montee(filtre(vitesse(piece(SNK_S["gorge"], 0.2, 2.6), 0.8), "lowpass", 2500), 0.3), 2.8), 0.1, 0.4)
    return p


def eren_titan_mort(variante):
    """Le Titan s'effondre (Eren sort de sa nuque) : un grand corps qui tombe, un dernier rugissement qui s'eteint, la
    vapeur qui jaillit."""
    p = piste(3.0)
    poser(p, fondu(montee(vitesse(piece(SNK_S["hurlement"], 0.3, 2.0), 0.7), 0.05), 1.6), 0.0, 0.45)
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.0), 1.8), 0.5, 0.7)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 1.0), 0.5, 0.7)
    poser(p, gaz(1.5, 1200, 0.5), 0.5, 0.5)
    poser(p, fondu(montee(piece(YANG["eteint"], 2.4, 4.6), 0.1), 2.2), 0.55, 0.3)
    return p


CHALEUR = 5      # la chaleur du Colossal a la mort du Titan : 5 s, un coup par seconde


def eren_chaleur(variante):
    """La zone de chaleur du Colossal (7 blocs, 5 s) : la vapeur qui explose, puis la chaleur qui gronde et brule une
    fois par seconde."""
    p = piste(CHALEUR + 0.6)
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.0), 1.6), 0.02, 0.6)
    poser(p, gaz(1.2, 1200, 0.5), 0.0, 0.5)
    poser(p, fondu(montee(filtre(piece(TAKUMI["feu_sourd"], 1.0, 1.0 + CHALEUR), "lowpass", 2500), 0.3), CHALEUR), 0.0, 0.35)
    for k in range(CHALEUR):
        poser(p, fondu(piece(YANG["gresille"], 0.2, 1.2), 0.8), float(k), 0.3)
    return p


def eren_colossal(variante):
    """Le Titan Colossal (pouvoir vole) : il leve les deux poings en grondant et les abat sur le sol a 0,35 s (le
    coup, le grave), la vapeur brulante jaillit et s'etend sur 5 blocs, puis monte."""
    p = piste(2.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    poser(p, fondu(montee(filtre(piece(SNK_S["grognement"], 0.15, 0.9), "lowpass", 4000), 0.05), 0.6), 0.0, 0.5)
    t = 0.35
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 2.0), 1.6), t, 0.7)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), t, 0.7)
    poser_crete(p, fondu(piece(RUBY["roche"], 0.1, 0.9), 0.6), t + 0.02, 0.4)
    poser(p, gaz(1.0, 1200, 0.45), t, 0.6)
    poser(p, fondu(montee(piece(YANG["eteint"], 2.4, 4.4), 0.05), 1.9), t + 0.05, 0.35)
    return p


FEMININ = (0.0, 0.45, 0.9, 1.35)   # le cristal gagne le corps en quatre etages (CRYSTAL_EVERY = 9 ticks)


def eren_feminin(variante):
    """Le Titan Feminin (pouvoir vole) : le cristal gagne son corps en quatre etages, des pieds a la tete (le cristal
    qui pousse, la majeur qui monte)."""
    p = piste(2.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    eclat = piece(WEISS["glace_eclats"], 0.3, 0.7)
    for k, t0 in enumerate(FEMININ):
        poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.6), t0 + 0.05, 0.35)
        poser_crete(p, coupe(vitesse(eclat, 0.9 + 0.1 * k), 0.1), t0 + 0.02, 0.35)
        poser(p, note_la(SAGE_ACCORD[k], d=0.7), t0, 0.18)
    poser(p, fondu(montee(piece(WEISS["givre"], 0.3, 2.0), 0.2), 1.8), 0.05, 0.25)
    return p


def eren_feminin_fin(variante):
    """Le cristal du Titan Feminin vole en eclats (fin des 10 s)."""
    p = piste(1.4)
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 0.8), 0.02, 0.7)
    poser(p, fondu(piece(TAKUMI["eclats_verre"], 0.0 + 0.6 * variante, 1.2 + 0.6 * variante), 1.0), 0.02, 0.4)
    return p


def eren_cuirasse(variante):
    """Le Titan Cuirasse (pouvoir vole, intervertir) : les plaques glissent du torse aux jambes (ou l'inverse) en 0,5 s
    dans un raclement d'os et de metal, et se fixent d'un coup."""
    p = piste(1.2)
    poser(p, fondu(montee(piece(EPEE["raclement"], 0.0 + 0.4 * variante, 0.6 + 0.4 * variante), 0.05), 0.5), 0.0, 0.5)
    poser(p, fondu(piece(WEISS["cotte"]), 0.5), 0.02, 0.35)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), 0.7), 0.08), 0.5, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.4), 0.5, 0.4)
    return p


def eren_bestial(variante):
    """Le Titan Bestial (pouvoir vole) : il gronde, le rocher grossit entre ses mains au-dessus de sa tete (la pierre
    qui craque, de 0,1 a 0,4 s), et il le jette a 0,4 s (un grand souffle, son effort)."""
    p = piste(1.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(vitesse(piece(SNK_S["grognement"], 0.2, 0.8), 1.1), 0.05), 0.5), 0.0, 0.3)
    poser(p, fondu(montee(piece(RUBY["roche"], 0.2 + 0.4 * variante, 0.6 + 0.4 * variante), 0.05), 0.35), 0.1, 0.45)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux_longue"]), 0.6), 0.35), 0.42, 0.8)
    poser(p, fondu(filtre(piece(SNK_S["souffle_titan"]), "lowpass", 3500), 0.4), 0.38, 0.5)
    return p


def eren_bestial_impact(variante):
    """Le rocher du Titan Bestial s'ecrase (joue la ou il tombe) : la pierre qui eclate, le grave, les gravats."""
    p = piste(1.8)
    poser_crete(p, fondu(piece(EPINE["boom"], 0.0, 1.6), 1.4), 0.02, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.02, 0.7)
    poser_crete(p, fondu(filtre(piece(MARTH[("roche_a", "roche_b")[variante]], depuis_crete=True), "lowpass", 5000), 0.6), 0.03, 0.5)
    poser(p, fondu(piece(RUBY["roche"], 0.1, 1.4), 1.2), 0.03, 0.5)
    poser(p, fondu(filtre(piece(EPEE["graviers"], 0.18, 0.9), "lowpass", 8000), 0.7), 0.08, 0.3)
    return p


def eren_machoire(variante):
    """Le Titan Machoire (pouvoir vole) : il arme sa griffe en grondant, la rabat a 0,2 s (trois griffes qui fendent
    l'air), et la machoire claque."""
    p = piste(1.2)
    poser(p, fondu(montee(filtre(piece(SNK_S["grognement"], 0.25, 0.6), "lowpass", 4000), 0.03), 0.3), 0.0, 0.35)
    for k in range(3):
        poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 0.85 + 0.08 * k), 0.12), 0.2 + 0.03 * k, 0.45)
    poser_crete(p, fondu(piece(SNK_S["morsure"]), 0.5), 0.26, 0.6)
    poser_crete(p, fondu(piece(SNK_S["chair_dechire"], 0.3, 0.6), 0.25), 0.24, 0.35)
    return p


GALOP = 5.25     # le Titan Charrette : le dash, puis le galop pendant les 5 s de vitesse (GALLOP = 105 ticks)


def eren_charrette(variante):
    """Le Titan Charrette (pouvoir vole ; attache a lui) : il se jette a quatre pattes et file (le dash, la vapeur),
    puis galope 5 s (des pas lourds deux par deux toutes les 0,3 s, la terre, un souffle par seconde)."""
    p = piste(GALOP + 0.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.1, 1.9), 0.02), 0.7), 0.0, 0.5)
    poser(p, gaz(0.6, 1200, 0.5), 0.0, 0.35)
    pas = filtre(piece(SNK_S["sourd"]), "lowpass", 2500)
    t, k = 0.25, 0
    while t < GALOP - 0.1:
        poser_crete(p, pas, t, 0.55)
        poser_crete(p, vitesse(pas, 1.1), t + 0.09, 0.4)
        if k % 2 == 0:
            terre = piece(EPEE["pierres"], 0.29 * (k % 3), 0.07 + 0.29 * (k % 3))
            poser_crete(p, coupe(filtre(terre, "lowpass", 4000), 0.05), t + 0.01, 0.25)
        if k % 4 == 0:
            poser(p, fondu(filtre(vitesse(piece(SNK_S["souffle_titan"]), 0.75), "lowpass", 3000), 0.5), t + 0.15, 0.3)
        t += 0.3
        k += 1
    p[-n_(0.5):] *= np.linspace(1, 0, n_(0.5))
    return p


def eren_marteau(variante):
    """Le Titan Marteau d'Armes (pouvoir vole) : l'arme jaillit du sol devant lui (la pierre qui eclate, le cristal qui
    pousse et monte) et il l'empoigne a 0,3 s : elle est forgee (le metal qui sonne en la)."""
    p = piste(1.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(piece(RUBY["roche"], 0.1 + 0.4 * variante, 0.7 + 0.4 * variante), 0.5), 0.0, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), 0.02, 0.45)
    poser(p, fondu(montee(glisse(filtre(piece(WEISS["glace_glisse"], 0.0, 0.5), "highpass", 800), 0.9, 1.3), 0.02), 0.3), 0.03, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.6), 0.2, 0.35)
    t = 0.3
    poser_crete(p, fondu(vitesse(piece(YANG["enclume"], 0.75, 1.25), (0.75, 0.8)[variante]), 0.6), t, 0.6)
    poser(p, note_la(-12, d=1.0, coupure=200), t, 0.25)
    return p


def eren_marteau_arbalete(variante):
    """L'arbalete du Marteau d'Armes tire son carreau : la corde lourde, le mecanisme."""
    p = piste(0.8)
    poser_crete(p, coupe(vitesse(piece(TAKUMI["tir_arc"]), 0.75), 0.3), 0.02, 0.7)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), 0.85), 0.06), 0.01, 0.5)
    return p


def eren_marteau_lance(variante):
    """La lance du Marteau d'Armes frappe a 5 blocs : l'estoc qui fend l'air."""
    p = piste(0.7)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (0.9, 0.85)[variante]), 0.15), 0.03, 0.7)
    poser_crete(p, coupe(piece(RUBY["lame"], 0.1, 0.4), 0.1), 0.05, 0.4)
    return p


def eren_marteau_brise(variante):
    """Une arme du Marteau d'Armes se brise : le cristal durci qui eclate."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 0.7), 0.02, 0.7)
    poser_crete(p, fondu(piece(MARTH[("roche_a", "roche_b")[variante]], depuis_crete=True), 0.4), 0.03, 0.4)
    return p


def eren_titan_vole(variante):
    """Eren devore une cible et vole le pouvoir d'un titan (entendu par lui seul) : un grondement lointain qui monte,
    un os qui craque, un eclat sombre."""
    p = piste(1.8)
    poser(p, fondu(montee(filtre(vitesse(piece(SNK_S["gorge"], 0.3, 1.8), 0.7), "lowpass", 2000), 0.3), 1.5), 0.0, 0.5)
    poser_crete(p, coupe(piece(TAKUMI["craque"], 0.0, 0.6), 0.2), 0.5, 0.45)
    poser_crete(p, fondu(piece(BLAKE["verre_sombre"]), 0.9), 0.55, 0.3)
    return p


# Mikasa (Destruction) ----------------------------------------------------------

def mikasa_assommage(variante):
    """L'Assommage (actif, Destruction) : Mikasa leve sa lame (l'acier qui glisse), porte un estoc droit devant elle a
    0,15 s, et sa lame se met a scintiller (une note claire qui vibre)."""
    p = piste(1.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(filtre(piece(EPEE["degaine"], 4.4, 4.9), "highpass", 1200), 0.4), 0.0, 0.4)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.2, 1.3)[variante]), 0.1), 0.15, 0.55)
    poser(p, fondu(tourne(note_la(12, d=0.9, coupure=1200), f=11.0, fond=0.3), 0.9), 0.3, 0.2)
    return p


def mikasa_assommage_coup(variante):
    """Le coup qui assomme (joue sur l'adversaire) : un choc lourd, l'acier qui sonne, et la tete qui tourne (une note
    qui vacille)."""
    p = piste(1.3)
    poser_crete(p, coupe(piece(YANG["punch_lourd"]), 0.1), 0.02, 0.7)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), 0.02, 0.6)
    poser_crete(p, fondu(vitesse(piece(YANG["enclume"], 0.75, 1.25), 1.1), 0.5), 0.03, 0.4)
    poser(p, fondu(tourne(glisse(note_la(7, d=1.0), 1.0, 0.85), f=6.0, fond=0.3), 1.0), 0.1, 0.25)
    return p


def mikasa_cible(variante):
    """Sus a la Cible (actif, Destruction ; au choix dans le menu) : Mikasa pointe sa lame sur sa cible (l'acier qui
    chante en mi), son echarpe qui claque, et un tambour sourd : la traque commence."""
    p = piste(1.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(filtre(piece(VALO["lame_glisse"], 0.3, 0.9), "highpass", 1200), 0.5), 0.0, 0.45)
    poser(p, note_la(-5, d=1.0, coupure=400), 0.05, 0.2)
    poser_crete(p, coupe(piece(AILES["toile"], depuis_crete=True), 0.15), 0.08, 0.35)
    for k in range(2):
        poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 300), 0.4), 0.3 + 0.45 * k, 0.5)
    return p


def mikasa_traque(variante):
    """La cible de Mikasa (entendu par elle seule) : un frisson, un coeur qui cogne."""
    p = piste(1.4)
    poser(p, fondu(montee(filtre(piece(TAKUMI["tension"], 20.0 + 3.0 * variante, 21.4 + 3.0 * variante), "lowpass", 5000), 0.2), 1.2), 0.0, 0.4)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 350), 0.4), 0.2, 0.55)
    return p


def mikasa_ult(variante):
    """Je le sauverai (ultime, Destruction) : Mikasa file aupres d'Eren (le gaz, le vent), et a 0,2 s ses deux lames se
    croisent devant elle en un coup en croix (l'acier qui chante, la meme note en la), sur le sceau de la Destruction."""
    p = piste(2.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser(p, gaz(0.5), 0.0, 0.55)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.2, 1.9), 0.01), 0.6), 0.0, 0.45)
    t = 0.2
    deux_lames(p, t, 1.0, variante)
    poser_crete(p, fondu(piece(RUBY["lame"], 0.1, 0.6), 0.4), t + 0.03, 0.45)
    poser(p, note_la(0, d=1.6, coupure=300), t + 0.02, 0.25)
    poser(p, note_la(7, d=1.4, coupure=500), t + 0.06, 0.18)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), t, 0.4)
    return p


# Livai (Chasse) ----------------------------------------------------------------

TOUPIE = 5.0     # la Toupie de Livai : 5 s, trois tours par seconde (54 degres par tick)


def livai_toupie(variante):
    """La Toupie (son arme, Chasse ; attachee a lui) : le gaz qui le lance, puis 5 s a tourner sur lui-meme a trois
    tours par seconde, les deux lames qui fendent l'air a chaque tour."""
    p = piste(TOUPIE + 0.3)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, gaz(0.4), 0.0, 0.5)
    deux_lames(p, 0.05, 0.8, variante)
    # Deux lames a bout de bras : chacune passe pres de l'oreille une fois par tour, six fois par seconde en tout.
    passe = coupe(filtre(vitesse(piece(RUBY["faux"]), 1.3), "highpass", 400), 0.07)
    periode = 1.0 / (2 * 54.0 * 20 / 360)
    t, k = 0.15, 0
    while t < TOUPIE:
        poser_crete(p, vitesse(passe, (1.0, 1.06)[k % 2]), t, (0.42, 0.3)[k % 2] * min(1.0, (TOUPIE - t) / 0.4))
        t += periode
        k += 1
    fond_ = tourne(filtre(vent_long(TOUPIE, 20.0 + 2.0 * variante), "highpass", 500), f=54.0 * 20 / 360, fond=0.4)
    fond_[-n_(0.4):] *= np.linspace(1, 0, n_(0.4))
    poser(p, montee(fond_, 0.1), 0.1, 0.35)
    poser(p, filtre(jet_gaz(TOUPIE, 2500), "lowpass", 7000), 0.1, 0.15)
    return p


def livai_charge(variante):
    """La Charge Destructrice (actif, Chasse) : le gaz qui part a fond, Livai file au ras du sol sur 10 blocs en un
    quart de seconde, la lame en avant."""
    p = piste(1.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, gaz(0.5), 0.0, 0.6)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.2 + 0.2 * variante, 1.8 + 0.2 * variante), 0.01), 0.5), 0.0, 0.6)
    deux_lames(p, 0.08, 1.0, variante)
    return p


def lame_chair(variante):
    """Une lame de l'equipement tranche un adversaire (joue sur lui) : la lame, la chair."""
    p = piste(0.8)
    poser_crete(p, coupe(piece(RUBY["lame"], 0.1, 0.5), 0.2), 0.02, 0.7)
    poser_crete(p, fondu(vitesse(piece(RUBY["chair"], 0.0, 0.5), (1.0, 1.1)[variante]), 0.4), 0.03, 0.5)
    return p


def livai_assaut(variante):
    """L'Assaut Impetueux (actif, Chasse) : le gaz explose sous ses pieds et le projette a 5 blocs (le souffle, la
    poussiere, le vent qui monte)."""
    p = piste(1.3)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, gaz(0.6, 1200, 0.45), 0.0, 0.6)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 0.6), 0.02, 0.45)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 0.8), 0.02, 0.5)
    poser(p, fondu(montee(glisse(piece(VALO["rafale"], 1.1, 1.9), 0.9, 1.2), 0.02), 0.7), 0.03, 0.4)
    return p


def livai_assaut_impact(variante):
    """Livai retombe de l'Assaut (joue la ou il atterrit) : la lame qui frappe le sol, le souffle de l'impact, les
    gravats."""
    p = piste(1.2)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 0.85), 0.12), 0.0, 0.5)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 0.6), 0.02, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), 0.02, 0.6)
    poser(p, fondu(filtre(piece(EPEE["graviers"], 0.18, 0.8), "lowpass", 8000), 0.6), 0.04, 0.3)
    return p


def livai_ult(variante):
    """Pro de l'equipement tridimensionnel (ultime, Chasse) : le gaz rugit dans l'equipement, et a 0,2 s Livai ouvre
    par un coup en croix (les deux lames, l'acier qui chante en la et mi), sur le sceau de la Chasse."""
    p = piste(2.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser(p, gaz(0.9, 1500, 0.5), 0.0, 0.55)
    poser(p, jet_gaz(1.2), 0.0, 0.3)
    t = 0.2
    deux_lames(p, t, 1.0, variante)
    poser(p, note_la(0, d=1.5, coupure=400), t + 0.02, 0.22)
    poser(p, note_la(7, d=1.3, coupure=600), t + 0.05, 0.18)
    return p


def livai_fonce(variante):
    """Pendant l'ultime de Livai, la traction du grappin, bien plus rapide : le gaz a fond et le vent."""
    p = piste(1.0)
    poser(p, gaz(0.4), 0.0, 0.6)
    poser(p, jet_gaz(0.7), 0.0, 0.35)
    poser(p, fondu(montee(glisse(piece(VALO["rafale"], 1.1, 1.8), 1.0, 1.25), 0.01), 0.6), 0.0, 0.6)
    return p


def livai_frappe(variante):
    """Pendant l'ultime, Livai frappe l'ennemi qu'il a attrape en arrivant sur lui (joue sur lui) : les deux lames, la
    chair, et l'ennemi souleve."""
    p = piste(1.0)
    deux_lames(p, 0.02, 1.0, variante)
    poser_crete(p, fondu(piece(RUBY["lame"], 0.1, 0.6), 0.4), 0.05, 0.6)
    poser_crete(p, fondu(piece(RUBY["chair"], 0.0, 0.5), 0.4), 0.06, 0.45)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.5), 0.4), 0.08, 0.3)
    return p


# Armin (Harmonie) --------------------------------------------------------------

def sifflet(d, f0=900.0, f1=2400.0):
    """Le sifflement d'une fusee de signal : le sifflet d'une fusee de feu d'artifice (vers 3,6 kHz), transpose
    d'environ une octave vers le bas, selon f0 et f1 (le registre des anciens sifflets)."""
    n = n_(d)
    t = np.arange(n) / SR
    x = a_longueur(vitesse(entier("sifflet", 0.0, 0.9), np.sqrt(f0 * f1) / 2940.0), n)
    return x / (np.abs(x).max() + 1e-9) * np.minimum(1, t / 0.05) * np.linspace(1, 0.3, n)


def armin_regroupement(variante):
    """Le Regroupement Militaire (actif, Harmonie ; au choix dans le menu) : Armin leve le poing et tire une fusee de
    signal (le coup du pistolet, le sifflement qui monte, la fumee), et ses allies arrivent dans un souffle de gaz."""
    p = piste(1.8)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["tir"][variante]), 1.6), 0.15), 0.03, 0.85)
    poser(p, fondu(sifflet(0.9, (900.0, 1000.0)[variante], (2400.0, 2600.0)[variante]), 0.9), 0.05, 0.3)
    poser(p, filtre(jet_gaz(1.2, 1500), "lowpass", 5000), 0.05, 0.15)
    poser(p, gaz(0.4), 0.3, 0.3)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.2, 1.8), 0.01), 0.5), 0.3, 0.25)
    return p


def armin_strategie_menu(variante):
    """La carte de la Strategie se deplie (le menu s'ouvre)."""
    p = piste(0.7)
    poser(p, fondu(piece(RUBY["papier_vif"], 0.1 + 0.3 * variante, 0.6 + 0.3 * variante), 0.45), 0.0, 0.5)
    poser(p, fondu(piece(BYLETH["feuillette"], 0.1, 0.5), 0.35), 0.03, 0.3)
    return p


def armin_strategie(variante):
    """La Strategie (actif, Harmonie ; au choix de l'effet) : Armin jette le bras a 0,15 s, l'effet file jusqu'a son
    allie (un souffle) et l'atteint a 0,55 s (deux notes claires en la majeur)."""
    p = piste(1.4)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.15), 0.12), 0.15, 0.45)
    poser(p, fondu(montee(filtre(piece(VALO["rafale"], 1.2, 1.7), "highpass", 600), 0.02), 0.4), 0.15, 0.35)
    poser(p, note_la((4, 7)[variante], d=0.8), 0.55, 0.25)
    poser(p, note_la(12, d=0.8), 0.6, 0.2)
    return p


def armin_recu(variante):
    """L'effet d'Armin arrive sur un allie (entendu par lui) : une harpe qui monte, une note claire."""
    p = piste(1.2)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.0), 372.0, 440.0), 0.9), 0.0, 0.4)
    poser(p, note_la((12, 16)[variante], d=0.7), 0.05, 0.2)
    return p


def armin_ruee(variante):
    """Le Style Soutien : le grappin a attrape un allie, Armin file jusqu'a lui (le gaz, le vent)."""
    p = piste(1.0)
    poser(p, gaz(0.4), 0.0, 0.55)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.2, 1.9), 0.01), 0.7), 0.0, 0.5)
    return p


def armin_annulation(variante):
    """L'Annulation Tactique (passif, Harmonie ; joue sur l'adversaire) : ses capacites s'eteignent (un ton qui
    retombe, un verrou qui se ferme)."""
    p = piste(1.2)
    poser(p, fondu(glisse(note_la(7, d=1.0, coupure=300), 1.0, 0.6), 0.9), 0.0, 0.35)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 1.6, 2.2), 0.9, 0.5), 0.01), 0.6), 0.02, 0.3)
    poser_crete(p, coupe(vitesse(piece(VALO["loquet"]), 0.9), 0.05), 0.05, 0.5)
    return p


def armin_ult(variante):
    """L'Abnegation, le lancer (ultime, Harmonie ; le choix du bonus s'ouvre) : le poing sur le coeur (un battement),
    une lumiere qui monte en la, sur le sceau de l'Harmonie."""
    p = piste(2.6)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 400), 0.5), 0.05, 0.6)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 2.2), 294.0, 440.0), 0.4), 2.0), 0.1, 0.45)
    poser(p, fondu(montee(accorde(piece(TAKUMI["carillon"], 2.0 + variante, 3.4 + variante), 493.9, 440.0), 0.3), 1.2), 0.4, 0.25)
    return p


ABNEGATION = 0.7   # la lumiere descend sur Armin pendant 14 ticks, puis eclate


def armin_ult_lumiere(variante):
    """L'Abnegation (Armin un genou a terre) : la lumiere descend du ciel sur lui (une lumiere tenue en la, trois
    tintements qui montent), et eclate a 0,7 s (un eclat de puissance, des cloches, une harpe) ; l'effet part vers
    chaque allie."""
    p = piste(3.0)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.6)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 1.0), 294.0, 440.0), 0.3), ABNEGATION + 0.1), 0.0, 0.45)
    for k, st in enumerate((0, 4, 7)):
        poser(p, note_la(st, d=0.6), 0.2 * (k + 1), 0.18)
    t = ABNEGATION
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.6), t, 0.7)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 0.9), t, 0.45)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 2.8 + 0.8 * variante), 527.0, 440.0), 1.8), t, 0.35)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0), 1.5), t + 0.02, 0.3)
    return p


def snk():
    """Les sons de Shingeki no Kyojin, refaits selon la bible et cales sur les animations : l'equipement
    tridimensionnel (commun), Eren (Destruction, et ses pouvoirs de Titan), Mikasa (Destruction), Livai (Chasse) et
    Armin (Harmonie)."""
    sons = {}
    table = (
        ("snk_odm", odm_tir, "passif", "chasse"), ("snk_odm_accroche", odm_accroche, "interface", "chasse"),
        ("snk_odm_vol", odm_vol, "passif", "chasse"), ("snk_odm_vide", odm_vide, "interface", "chasse"),
        ("eren_charge", eren_charge, "actif", "destruction"), ("eren_haine", eren_haine, "actif", "destruction"),
        ("eren_haine_impact", eren_haine_impact, "actif", "destruction"), ("eren_ult", eren_ult, "ultime", "destruction"),
        ("eren_titan_souffle", eren_titan_souffle, "interface", "destruction"),
        ("eren_ult_regen", eren_ult_regen, "actif", "destruction"), ("eren_titan_mort", eren_titan_mort, "actif", "destruction"),
        ("eren_chaleur", eren_chaleur, "actif", "destruction"), ("eren_t_colossal", eren_colossal, "actif", "destruction"),
        ("eren_t_feminin", eren_feminin, "actif", "destruction"), ("eren_t_feminin_fin", eren_feminin_fin, "passif", "destruction"),
        ("eren_t_cuirasse", eren_cuirasse, "actif", "destruction"), ("eren_t_bestial", eren_bestial, "actif", "destruction"),
        ("eren_t_bestial_impact", eren_bestial_impact, "actif", "destruction"), ("eren_t_machoire", eren_machoire, "actif", "destruction"),
        ("eren_t_charrette", eren_charrette, "actif", "destruction"), ("eren_t_marteau", eren_marteau, "actif", "destruction"),
        ("eren_marteau_arbalete", eren_marteau_arbalete, "passif", "destruction"),
        ("eren_marteau_lance", eren_marteau_lance, "passif", "destruction"),
        ("eren_marteau_brise", eren_marteau_brise, "passif", "destruction"),
        ("eren_titan_vole", eren_titan_vole, "interface", "destruction"),
        ("mikasa_assommage", mikasa_assommage, "actif", "destruction"),
        ("mikasa_assommage_coup", mikasa_assommage_coup, "actif", "destruction"),
        ("mikasa_cible", mikasa_cible, "actif", "destruction"), ("mikasa_cible_traque", mikasa_traque, "interface", "destruction"),
        ("mikasa_ult", mikasa_ult, "ultime", "destruction"),
        ("livai_toupie", livai_toupie, "actif", "chasse"), ("livai_charge", livai_charge, "actif", "chasse"),
        ("livai_charge_impact", lame_chair, "passif", "chasse"), ("livai_assaut", livai_assaut, "actif", "chasse"),
        ("livai_assaut_impact", livai_assaut_impact, "actif", "chasse"), ("livai_ult", livai_ult, "ultime", "chasse"),
        ("livai_ult_fonce", livai_fonce, "passif", "chasse"), ("livai_ult_frappe", livai_frappe, "actif", "chasse"),
        ("armin_regroupement", armin_regroupement, "actif", "harmonie"),
        ("armin_strategie_menu", armin_strategie_menu, "interface", "harmonie"),
        ("armin_strategie", armin_strategie, "actif", "harmonie"), ("armin_strategie_recu", armin_recu, "interface", "harmonie"),
        ("armin_soutien_ruee", armin_ruee, "passif", "harmonie"), ("armin_annulation", armin_annulation, "passif", "harmonie"),
        ("armin_ult", armin_ult, "ultime", "harmonie"), ("armin_ult_lumiere", armin_ult_lumiere, "ultime", "harmonie"))
    for v in range(2):
        for cle, recette, rang, voie in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, voie)
    return sons


# ============================================================ unOrdinary
# Pas d'arme attitree : les cinq epees d'Aura (communes, jouees dans la voie de celui qui la tient), John (Destruction),
# Arlo (Destruction, l'Aura doree : verre et or), Remi (Nihilite, l'electricite) et Seraphina (Nihilite, le temps).

UNO = {
    "buff": f"{S19}/Sound Spark LLC – Magic Spells, Buffs and Attacks/Ice_Spell_Ice_Spell_Buff_Positive_02.flac",   # crete 0,05 s
    "arcane": f"{S19}/Sound Spark LLC – Magic Spells, Buffs and Attacks/Arcane_Spell_Doppler_Shift_03.flac",        # 0,05-0,4 ; 0,9-1,7 s
    "bouclier_sf": f"{S18}/SoundMorph - FUTURE WEAPONS 3/Future Weapons 3 - Shield_03.flac",
    "bouclier_metal": f"{S19}/2496SoundEffects - Super Heroes Sound Design/The Captain's Shield Metal Hit 5.flac",  # crete 0,55 s
    "bol": f"{S19}/Prismo Sound - Singing Bowls/SINGING_BOWL_Strike_Sustain_D_02.flac",                          # 290 Hz, frappe a 2,85 s
    "gelee": f"{S16}/SoundBits - Just Gore _ Add On/Blood-Squeeze_Drip_045.flac",                              # 0,25-1,05 s
    "splat": f"{S16}/SoundBits - Just Gore _ Add On/Splatter_Splat_153.flac",
    "pasteque": f"{S20}/Pole Position - The Gut-Wrenching Gore Library/Drip Watermelon Sloppy MKH8040.flac",
    "verre_chatoie": f"{S20}/Articulated Sounds - Magic Elements vol.2/MAGIC GENERIC Texture, Shimmer, Processed Glass, Reversed Layer, Disturbing, High.flac",
    "verre_epais": f"{S19}/Airborne Sound - Elements Glass/Glass,Plate Glass,Thick,Break,Topple,Schoeps.flac",   # crete 0,5 s
    "verre_ecrase": f"{S19}/Airborne Sound - Elements Glass/Glass,Crush,Debris,Compress,Constant,Heavy,Violent,Uneasy,Neumann.flac",  # 0,2-1,6 s
    "eclats": f"{S17}/Double Trouble Audio - Shards/SHARDS [LD Mono] 02 - Impact, Glass, Shatter, Small.flac",  # 0 ; 3,3 ; 5,2 ; 7,65 s
    "portail_sombre": f"{S18}/Gamemaster Audio - Magic and Spell Sounds/dark_portal_wind_effect_04.flac",        # crete 2,5 s
    "necro": f"{S19}/Rock The Speakerbox - Sorcery/SORCERY - DESIGNED - MAGIC BLACK Summon Necromancer.flac",     # crete 1,45 s
    "arc_hv": f"{S18}/Hear and Now Sound - High Voltage Electricity - The Essential Collection/High Voltage Electric Arcs 2.flac",
    "choc_reverb": f"{S20}/Sound Spark LLC - Electric Arcs and Energy/Electric_Arc_Reverberant_Shock_Long_05.flac",  # crete 1,2 s
    "warble": f"{S20}/Sound Spark LLC - Electric Arcs and Energy/Electric_Energy_Ambient_Warble_Powerup_03.flac",    # 0,35-1,9 s
    "erosion": f"{S20}/Sound Spark LLC - Electric Arcs and Energy/Electric_Energy_Bit_Erosion_Blast_Powerup_01.flac",  # 0,85-2,95 s
    "ambiance_elec": f"{S20}/David Dumais Audio - Electricity Magic 1/Magic_Ambience_Electricity01.flac",
    "ton_la": f"{S20}/Sound Sower - Electric Field/Electric, Permanent Tone, High frequency, note A4.flac",       # 422 Hz
    "horloge": f"{S26}/344 Audio - Antique Clocks/CLOCKTick_You're Running Late _344 Audio_Antique Clocks.flac",  # un tic toutes les 0,37 s
    "horloge_lente": f"{S26}/344 Audio - Antique Clocks/CLOCKTick_Crooked Antique Clock_344 Audio_Antique Clocks.flac",  # un tic par seconde
    "rouage": f"{S23}/Sound Design Tiedemann - Metal Gears Cast Iron/inner_cogwheel_turning_long_upwards_screeching_Rode_NTG2_17.flac",
    "rouage_coup": f"{S23}/Sound Design Tiedemann - Metal Gears Cast Iron/outer_cogwheel_single_hammer_impacts_NTG2 + C417_12.flac",
    "remontoir": f"{S26}/Sonic Bat - Music Boxes/SBmb_Music Box C Wind Up 006.flac",                             # 0-1,1 s
    "cloches_inverse": f"{S17}/MatiasMacSD - REVERSE_PRODUCTION ELEMENTS/Reverse_Production Element_Bells-001.flac",  # monte jusqu'a 3,7 s
    "echo_temps": f"{S20}/Sound Spark LLC - Metal Souls/Metal_Souls_Stinger_Echos_of_Time_05.flac",              # 3,0-4,05 s
    "cloche": f"{S26}/Ivo Vicic - Church Bells/04 Church Bells, Near Distance, In Church Tower-3 Different Bell 02.flac",  # 702 Hz, frappe a 1,6 s
}


def uno_voie(recette, voie):
    """Une epee d'Aura dans la voie de celui qui la tient : le sceau de sa voie sous le pouvoir de l'epee."""
    def f(variante):
        p = recette(variante)
        poser(p, sceau(voie)[:len(p)], 0.0, SCEAU_ACTIF * 0.45)
        return p
    return f


def lame_aura(p, t, g, variante):
    """L'epee d'Aura levee : la lame qui chante, l'Aura qui s'y allume."""
    lame = filtre(piece(EPEE["degaine"], 4.4, 4.9), "highpass", 1400)
    poser(p, fondu(montee(vitesse(lame, (1.0, 1.06)[variante]), 0.02), 0.4), t, 0.3 * g)
    poser(p, fondu(montee(piece(UNO["warble"], 0.35, 1.2), 0.08), 0.6), t, 0.15 * g)


def uno_soin(variante):
    """Aura de Soin : la lame levee, une lumiere claire qui descend sur lui (la, mi), la Regeneration qui s'installe."""
    p = piste(2.2)
    lame_aura(p, 0.0, 1.0, variante)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 1.8), 294.0, 440.0), 0.15), 1.6), 0.05, 0.5)
    poser_crete(p, fondu(piece(UNO["buff"]), 0.8), 0.12, 0.45)
    for k, st in enumerate((0, 7, 12)):
        poser(p, note_la(st, d=0.7), 0.15 + 0.14 * k, 0.12)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.6), 372.0, 440.0), 1.3), 0.2, 0.22)
    return p


def uno_immunite(variante):
    """Aura d'Immunite : une coque d'Aura se referme sur lui (un bouclier qui claque, un bol qui sonne en la, le champ
    qui vibre)."""
    p = piste(2.4)
    lame_aura(p, 0.0, 0.8, variante)
    poser_crete(p, fondu(piece(UNO["bouclier_metal"]), 1.0), 0.12, 0.55)
    poser(p, fondu(accorde(piece(UNO["bol"], 2.85, 6.0), 290.0, 440.0), 2.2), 0.1, 0.35)
    poser(p, fondu(montee(filtre(piece(UNO["bouclier_sf"], 0.15 + 0.6 * variante, 2.2 + 0.6 * variante), "lowpass", 6000), 0.05), 1.8), 0.05, 0.35)
    return p


def uno_laser(variante):
    """Aura Laser : le rayon part de la lame et file sur 20 blocs (une charge breve, le rayon qui siffle, l'air brule)."""
    p = piste(1.5)
    lame_aura(p, 0.0, 0.6, variante)
    poser_fin(p, montee(piece(VALO["charge"], 0.75, 1.1), 0.05), 0.12, 0.3)
    rayon = piece(TAKUMI["rayon"], (0.0, 2.75)[variante], (1.2, 3.95)[variante])
    poser(p, fondu(rayon, 0.9), 0.1, 0.6)
    poser_crete(p, coupe(piece(VALO["zap"], 0.0, 0.5), 0.15), 0.12, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["feu_volute"]), 0.6), 0.16, 0.2)
    return p


def uno_chaleur(variante):
    """Chaleur Augmentee (5 s) : la chaleur monte d'un coup autour de lui (l'allumage, le souffle chaud), puis la zone
    brule cinq secondes en grondant et en crepitant, et retombe."""
    p = piste(5.6)
    lame_aura(p, 0.0, 0.5, variante)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.4), 0.12, 0.55)
    poser_crete(p, fondu(piece(TAKUMI["feu_volute"]), 1.0), 0.2, 0.4)
    gronde = montee(boucle(filtre(piece(TAKUMI["feu_sourd"], 1.0, 9.0), "lowpass", 3000), 5.2), 0.4)
    gronde[-n_(0.8):] *= np.linspace(1, 0, n_(0.8)) ** 1.5
    poser(p, gronde, 0.2, 0.45)
    crepite = montee(piece(TAKUMI["braises"], 3.0 + 5.0 * variante, 8.2 + 5.0 * variante), 0.3)
    crepite[-n_(0.6):] *= np.linspace(1, 0, n_(0.6))
    poser(p, crepite, 0.3, 0.4)
    for k in range(4):                                   # chaque seconde, la zone mord
        poser_crete(p, fondu(piece(YANG["vent_feu"], 0.3 + 0.4 * k, 1.5 + 0.4 * k), 0.7), 1.0 + k, 0.22)
    return p


def uno_glue(variante):
    """Aura Glue, le jet : la lame fouette, une boule gluante part en gargouillant."""
    p = piste(1.0)
    lame_aura(p, 0.0, 0.4, variante)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.1, 1.2)[variante]), 0.12), 0.06, 0.45)
    poser_crete(p, fondu(piece(UNO["gelee"], 0.25, 1.05), 0.5), 0.1, 0.55)
    poser_crete(p, fondu(vitesse(piece(BLAKE["goutte"]), 0.8), 0.5), 0.12, 0.35)
    return p


def uno_glue_impact(variante):
    """La glue touche : un gros splat collant, la masse qui s'etale et colle (l'adversaire englue)."""
    p = piste(1.2)
    poser_crete(p, fondu(piece(UNO["splat"], 0.0, 0.25), 0.25), 0.03, 0.8)
    poser_crete(p, fondu(piece(BLAKE["eclabousse"]), 0.3), 0.03, 0.6)
    poser(p, fondu(vitesse(piece(UNO["pasteque"], 0.1 + 1.5 * variante, 1.3 + 1.5 * variante), 0.85), 1.0), 0.05, 0.5)
    return p


# John (Destruction) ------------------------------------------------------------

def john_absorption(variante):
    """Absorption d'aura (passif) : John frappe un personnage, son aura lui est arrachee (une aspiration sombre, un coeur
    qui cogne)."""
    p = piste(1.4)
    poser(p, fondu(montee(piece(BLAKE["vie"], 0.0, 1.4), 0.02), 1.2), 0.0, 0.6)
    poser_fin(p, montee(vitesse(piece(UNO["arcane"], 0.9, 1.7), 0.8), 0.1), 0.6, 0.35)
    poser_crete(p, fondu(piece(TAKUMI["coeur"], 2.0 + 1.2 * variante, 3.0 + 1.2 * variante), 0.5), 0.62, 0.4)
    return p


def john_choose(variante):
    """Un pouvoir absorbe (choisi dans le menu) : l'aura volee entre en lui (une montee sombre qui se referme)."""
    p = piste(1.3)
    poser_fin(p, montee(piece(TAKUMI["verre_inverse"], 0.6, 2.4), 0.3), 0.55, 0.35)
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.0, 0.75), 0.7), 0.55, 0.55)
    poser(p, note_la((3, 7)[variante], d=0.7, coupure=800), 0.55, 0.12)
    return p


def john_menu(variante):
    """Le menu d'Absorption s'ouvre : un souffle sombre, bref."""
    p = piste(0.8)
    poser(p, fondu(montee(filtre(piece(UNO["portail_sombre"], 1.8 + 0.6 * variante, 2.6 + 0.6 * variante), "highpass", 300), 0.1), 0.6), 0.0, 0.5)
    return p


def john_ult(variante):
    """Allez vous faire f*utre (ultime, Destruction) : John tend son aura vers les ultimes de tous (le grand souffle noir,
    une invocation qui monte), le temps de choisir celui qu'il vole."""
    p = piste(2.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(montee(piece(UNO["necro"], 0.0, 2.8), 0.05), 2.6), 0.0, 0.55)
    poser(p, fondu(montee(piece(UNO["portail_sombre"], 0.8, 3.6), 0.4), 2.6), 0.1, 0.4)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.05, 0.4)
    return p


def john_ult_vol(variante):
    """L'ultime vole : John l'arrache a son proprietaire (une aspiration, un claquement sombre) juste avant de le lancer."""
    p = piste(1.2)
    poser_fin(p, montee(piece(TAKUMI["montee_inverse"], 6.2, 7.1), 0.4), 0.4, 0.5)
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.9, 1.75), 0.7), 0.42, 0.6)
    poser_crete(p, fondu(piece(SNK_S["sourd"], depuis_crete=True), 0.5), 0.42, 0.4)
    return p


# Arlo (Destruction) ------------------------------------------------------------
# Le geste (Arlo.throwArms) : le bras s'arme, se jette a 0,2 s, et l'Aura doree jaillit de la paume a 0,3 s.
JET_PAUME = 0.3


def or_verre(p, t, g, variante, grave=False):
    """L'Aura doree d'Arlo qui prend forme : du verre qui se cristallise (un eclat inverse qui aboutit), un tintement en
    la, un bol qui sonne."""
    poser_fin(p, montee(piece(TAKUMI["verre_inverse"], 1.4 + 0.3 * variante, 3.0), 0.3), t, 0.4 * g)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.9), t + 0.02, 0.35 * g)
    poser(p, fondu(accorde(piece(UNO["bol"], 2.85, 6.0), 290.0, 220.0 if grave else 440.0), 1.6), t, 0.3 * g)
    poser(p, note_la((0, 7)[variante] - (12 if grave else 0), d=0.9), t, 0.14 * g)


def geste_arlo(p, variante, deux=False):
    """Le bras (les deux) qui s'arme puis se jette, paume ouverte."""
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (0.85, 0.9)[variante] - (0.1 if deux else 0)), 0.12), JET_PAUME - 0.05, 0.4)
    if deux:
        poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 0.78), 0.12), JET_PAUME - 0.02, 0.3)


def arlo_barriere(variante):
    """Barriere (actif, Destruction ; un interrupteur) : il jette la main en avant et un disque d'or se forme devant lui
    (verre qui prend, un tintement en la), puis vibre doucement."""
    p = piste(2.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    geste_arlo(p, variante)
    or_verre(p, JET_PAUME, 1.0, variante)
    poser(p, fondu(montee(piece(UNO["verre_chatoie"], 2.0 + 3.0 * variante, 3.6 + 3.0 * variante), 0.2), 1.4), JET_PAUME, 0.25)
    return p


def arlo_barriere_ultime(variante):
    """Barriere Ultime (actif, Destruction ; un interrupteur) : les deux bras jetes, une bulle d'or l'enferme (le verre qui
    prend plus grave, le bol en la grave, la bulle qui tourne)."""
    p = piste(2.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.6)
    geste_arlo(p, variante, deux=True)
    or_verre(p, JET_PAUME, 1.2, variante, grave=True)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), JET_PAUME, 0.3)
    bulle = tourne(piece(UNO["verre_chatoie"], 2.0 + 3.0 * variante, 4.0 + 3.0 * variante), f=1.6, fond=0.5)
    poser(p, fondu(montee(bulle, 0.3), 1.8), JET_PAUME, 0.3)
    return p


def arlo_barriere_fin(variante, grave=False):
    """La barriere s'eteint : le verre d'or qui se dissout, une note qui retombe."""
    p = piste(1.0)
    poser(p, fondu(glisse(piece(TAKUMI["eclats_verre"], 0.0 + 0.6 * variante, 1.0 + 0.6 * variante), 1.0, 0.8), 0.8), 0.0, 0.4)
    poser(p, fondu(glisse(note_la(0 - (12 if grave else 0), d=0.8), 1.0, 0.9), 0.7), 0.0, 0.12)
    return p


def arlo_barriere_coup(variante):
    """Un coup sur le disque d'or : il encaisse la moitie (un choc de verre epais, la vibration en la)."""
    p = piste(0.9)
    poser_crete(p, coupe(piece(UNO["verre_epais"], 0.0, 1.2), 0.15), 0.03, 0.6)
    poser_crete(p, fondu(piece(UNO["bouclier_metal"], 0.4, 1.4), 0.6), 0.03, 0.4)
    poser(p, note_la((0, 3)[variante], d=0.6), 0.03, 0.15)
    return p


def arlo_barriere_ultime_coup(variante):
    """Un coup sur la bulle d'or : rien ne passe et le coup repart vers l'attaquant (le choc, un eclat qui rebondit)."""
    p = piste(1.0)
    poser_crete(p, coupe(piece(UNO["verre_epais"], 0.0, 1.2), 0.15), 0.03, 0.55)
    poser_crete(p, fondu(piece(UNO["bouclier_metal"], 0.4, 1.4), 0.6), 0.03, 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.3), 0.1), 0.12, 0.3)
    poser(p, note_la((-12, -9)[variante], d=0.7), 0.03, 0.2)
    return p


def arlo_enfermement(variante):
    """Enfermement (actif, Destruction) : le bras se jette vers l'adversaire, l'Aura part de sa paume (la bulle se forme
    sur l'adversaire : son propre son)."""
    p = piste(1.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.45)
    geste_arlo(p, variante)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.8), JET_PAUME, 0.45)
    poser(p, fondu(montee(filtre(piece(VALO["scifi"], 0.3, 1.0), "highpass", 900), 0.02), 0.5), JET_PAUME, 0.3)
    poser(p, note_la((0, 7)[variante], d=0.6), JET_PAUME, 0.12)
    return p


def arlo_etouffement(variante):
    """Etouffement (actif, Destruction) : les deux bras jetes vers le sol, une Aura lourde qui part."""
    p = piste(1.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.45)
    geste_arlo(p, variante, deux=True)
    poser_crete(p, fondu(vitesse(piece(TAKUMI["cristal"]), 0.75), 0.8), JET_PAUME, 0.45)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), JET_PAUME, 0.35)
    poser(p, note_la((-12, -9)[variante], d=0.7), JET_PAUME, 0.14)
    return p


def arlo_cage(variante):
    """La bulle d'Enfermement se referme sur l'adversaire (joue sur lui) : le verre d'or qui prend autour de lui."""
    p = piste(1.6)
    or_verre(p, 0.25, 1.0, variante)
    poser(p, fondu(montee(tourne(piece(UNO["verre_chatoie"], 6.0 + 2.0 * variante, 7.4 + 2.0 * variante), f=1.2), 0.1), 1.2), 0.25, 0.3)
    return p


def arlo_cage_etouffe(variante):
    """La petite bulle de l'Etouffement plaque l'adversaire au sol (joue sur lui) : le verre qui se resserre, le corps
    qui tombe, l'air qui manque."""
    p = piste(1.5)
    or_verre(p, 0.2, 0.8, variante, grave=True)
    poser_crete(p, fondu(piece(SNK_S["sourd"], depuis_crete=True), 0.5), 0.22, 0.55)
    poser_crete(p, coupe(piece(UNO["verre_epais"], 0.0, 1.2), 0.2), 0.22, 0.35)
    poser(p, fondu(montee(piece(SNK_S["chair_pression"], 1.2, 2.3), 0.1), 0.9), 0.3, 0.25)
    return p


def arlo_liberation(variante):
    """Une bulle d'Arlo se rompt (il relache, ou l'Aura manque) : le verre d'or qui eclate en poussiere."""
    p = piste(1.2)
    poser_crete(p, fondu(piece(UNO["eclats"], (0.0, 3.3)[variante], (0.6, 3.9)[variante]), 0.6), 0.03, 0.6)
    poser(p, fondu(piece(TAKUMI["eclats_verre"], 0.0 + 0.6 * variante, 1.2 + 0.6 * variante), 1.0), 0.05, 0.35)
    poser(p, fondu(glisse(note_la(7, d=0.8), 1.0, 0.85), 0.6), 0.03, 0.12)
    return p


def arlo_ult(variante):
    """La Bulle geante (ultime, Destruction) : Arlo pose la main sur le sol, et une sphere de verre de 30 blocs monte
    autour de lui en une demi-seconde (le verre qui prend partout, de grave en aigu, le bol en la grave), puis la Force
    gagne ses allies."""
    p = piste(3.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.9), 0.15, 0.55)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.2), 0.15, 0.4)
    monte = glisse(piece(UNO["verre_chatoie"], 1.0 + 4.0 * variante, 3.5 + 4.0 * variante), 0.7, 1.3)
    poser(p, fondu(montee(monte, 0.2), 2.6), 0.15, 0.45)
    poser_fin(p, montee(piece(TAKUMI["verre_inverse"], 0.3, 3.0), 0.6), 0.7, 0.5)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 1.2), 0.7, 0.5)
    poser(p, fondu(accorde(piece(UNO["bol"], 2.85, 7.0), 290.0, 110.0), 2.6), 0.15, 0.45)
    poser(p, fondu(accorde(piece(UNO["bol"], 2.85, 7.0), 290.0, 440.0), 2.4), 0.7, 0.3)
    for k, st in enumerate((0, 4, 7, 12)):
        poser(p, note_la(st, d=1.0), 0.7 + 0.1 * k, 0.12)
    return p


def arlo_ult_fin(variante):
    """La Bulle geante se brise au bout d'une minute (jouee en son centre, entendue de loin) : trente blocs de verre qui
    eclatent et retombent."""
    p = piste(3.6)
    poser_crete(p, fondu(piece(UNO["verre_ecrase"], 0.2, 1.7), 1.5), 0.08, 0.8)
    poser_crete(p, fondu(piece(UNO["verre_epais"]), 1.2), 0.06, 0.6)
    poser(p, fondu(piece(UNO["eclats"], 0.0, 3.2), 3.0), 0.2, 0.45)
    poser(p, fondu(piece(TAKUMI["eclats_verre"], 0.0 + 2.0 * variante, 3.0 + 2.0 * variante), 2.8), 0.5, 0.45)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.06, 0.35)
    poser(p, fondu(glisse(accorde(piece(UNO["bol"], 2.85, 6.0), 290.0, 220.0), 1.0, 0.85), 2.4), 0.06, 0.2)
    return p


# Remi (Nihilite) ------------------------------------------------------------------
REMI_RUEE = 0.3        # Remi.DASH_TICKS : la ruee dure 6 ticks


def crepite(d, variante, g=1.0):
    """De l'electricite qui crepite sur un corps, d secondes."""
    x = piece(UNO["arc_hv"], 0.3 + 3.0 * variante, 0.3 + 3.0 * variante + d + 0.2)
    x = montee(x[:n_(d)], 0.05)
    x[-n_(min(0.3, d / 3)):] *= np.linspace(1, 0, n_(min(0.3, d / 3)))
    return x * g


def remi_dash(variante):
    """Dash electrique (actif, Nihilite) : Remi part d'un coup (un claquement de foudre sec), fonce 10 blocs en 0,3 s
    dans un sillage qui crepite, et s'arrete (la zone qu'elle laisse a son propre son)."""
    p = piste(1.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(piece(SIGNAL["tonnerre"], 0.0, 1.5), 0.25), 0.03, 0.4)
    poser_crete(p, eclair_sec(variante, 0.15), 0.02, 0.6)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.1, 1.9), 0.01), 0.6), 0.0, 0.5)
    poser(p, fondu(montee(piece(VALO["elec_sol"], 0.15 + 0.5 * variante, 1.2 + 0.5 * variante), 0.02), 0.7), 0.0, 0.45)
    poser_crete(p, vitesse(eclair_sec(1 - variante, 0.1), 1.1), REMI_RUEE, 0.35)
    return p


def remi_zone(variante):
    """La trainee magenta du dash (5 s, jouee en son milieu) : un bourdon electrique en la qui crepite, et mord chaque
    seconde."""
    p = piste(5.4)
    ton = filtre(accorde(boucle(piece(UNO["ton_la"], 0.5, 9.0), 5.3), 422.0, 220.0), "lowpass", 4000)
    ton = montee(ton, 0.2)
    ton[-n_(0.6):] *= np.linspace(1, 0, n_(0.6)) ** 1.5
    poser(p, ton, 0.0, 0.22)
    poser(p, crepite(5.1, variante), 0.05, 0.35)
    for k in range(5):
        poser_crete(p, vitesse(eclair_sec((k + variante) % 2, 0.12), 0.9 + 0.08 * k), 1.0 * k + 0.95, 0.2)
    return p


def remi_electrise(variante):
    """Un corps electrise (une seconde, rejouee tant que ca dure) : des arcs qui claquent et crepitent sur lui."""
    p = piste(1.05)
    poser(p, crepite(1.0, variante, 0.8), 0.0, 1.0)
    for t0 in ((0.05, 0.45, 0.8), (0.15, 0.55, 0.9))[variante]:
        poser_crete(p, vitesse(eclair_sec(variante, 0.08), 1.25), t0, 0.35)
    return p


def remi_electricite(variante):
    """Electricite (actif, Nihilite) : Remi tend la main, des arcs crepitent autour de ses doigts (0,65 s), et l'eclair
    part en serpentant (8 blocs par seconde) : un zap, la decharge qui file et s'eloigne en crepitant."""
    p = piste(2.0)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, crepite(0.65, variante, 0.7), 0.0, 0.8)
    poser_crete(p, eclair_sec(variante, 0.15), 0.04, 0.6)
    poser_crete(p, fondu(piece(WEISS["elec_sort"]), 0.7), 0.06, 0.5)
    serpent = glisse(piece(UNO["arc_hv"], 4.0 + 1.5 * variante, 5.4 + 1.5 * variante), 1.05, 0.85)
    serpent = montee(serpent, 0.05)
    serpent *= np.linspace(1, 0.25, len(serpent))
    poser(p, fondu(serpent, 1.3), 0.06, 0.5)
    return p


def remi_electricite_impact(variante):
    """L'eclair touche (joue sur l'adversaire) : la decharge qui le frappe et le cloue (l'electrisation suit)."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(WEISS["elec_impact"]), 0.8), 0.03, 0.7)
    poser_crete(p, coupe(piece(UNO["choc_reverb"], 0.9, 2.4), 0.4), 0.03, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.4), 0.03, 0.3)
    return p


def remi_electrocution(variante):
    """Electrocution (actif, Nihilite) : un eclair blanc, et l'electricite monte sur tout son corps (un courant qui
    s'enroule et tient ; les arcs eux-memes sont l'electrisation)."""
    p = piste(1.8)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(UNO["warble"], 0.35, 2.3), 1.6), 0.6, 0.5)
    poser_crete(p, eclair_sec(variante, 0.15), 0.03, 0.55)
    poser(p, fondu(montee(piece(VALO["arc_elec"], 0.1 + 0.3 * variante, 1.6 + 0.3 * variante), 0.05), 1.4), 0.05, 0.35)
    poser(p, fondu(tourne(note_la(0, d=1.2, coupure=500), f=9.0, fond=0.3), 1.0), 0.05, 0.12)
    return p


def remi_electrocution_coup(variante):
    """Un ennemi frappe Remi sous Electrocution (joue sur lui) : la decharge le mord."""
    p = piste(0.7)
    poser_crete(p, vitesse(eclair_sec(variante, 0.15), 0.9), 0.02, 0.7)
    poser_crete(p, coupe(filtre(piece(WEISS["elec_impact"], 0.0, 0.6), "highpass", 800), 0.2), 0.03, 0.45)
    return p


REMI_ENVOL = 0.6       # DomeElectrique.RISE : 12 ticks en l'air, puis elle fond vers le sol


def remi_ult(variante):
    """Le Dome electrique, l'envol (ultime, Nihilite) : elle s'eleve (un souffle qui monte, l'electricite qui se
    rassemble autour d'elle en montant), reste un instant suspendue, puis fond vers le sol a 0,6 s (l'impact et le dome
    ont leur propre son)."""
    p = piste(1.6)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 0.8), 0.04, 0.5)
    poser(p, fondu(montee(glisse(piece(UNO["erosion"], 0.85, 2.0), 0.8, 1.3), 0.1), 0.8), 0.0, 0.5)
    poser_fin(p, montee(piece(VALO["charge"], 0.3, 1.1), 0.1), REMI_ENVOL, 0.4)
    poser_crete(p, fondu(piece(VALO["rafale"], 1.0, 2.2), 0.8), REMI_ENVOL + 0.08, 0.6)
    poser_crete(p, vitesse(eclair_sec(variante, 0.12), 1.2), REMI_ENVOL, 0.4)
    return p


def remi_ult_impact(variante):
    """Les deux poings frappent le sol (joue la, entendu de loin) : le sol qui encaisse, la foudre qui la frappe, et le
    dome de 40 blocs qui se deploie en une demi-seconde (le souffle electrique qui s'ouvre, le bourdon qui monte en la)."""
    p = piste(3.0)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.6), 0.03, 0.7)
    poser_crete(p, fondu(piece(TAKUMI["coup_sol"]), 1.2), 0.03, 0.55)
    poser_crete(p, fondu(piece(SIGNAL["tonnerre"]), 2.4), 0.06, 0.6)
    poser_crete(p, fondu(piece(VALO["elec_souffle"]), 1.4), 0.1, 0.6)
    poser(p, fondu(montee(glisse(accorde(piece(UNO["ton_la"], 0.5, 3.5), 422.0, 110.0), 0.8, 1.0), 0.1), 2.6), 0.05, 0.35)
    poser(p, fondu(montee(piece(VALO["elec_sol"], 0.15, 1.5), 0.02), 1.3), 0.05, 0.45)
    return p


def remi_ult_dome(variante):
    """Le dome tient 15 s (joue en son centre) : un bourdon electrique en la, grave, qui tourne lentement et crepite."""
    d = 15.0
    p = piste(d + 0.4)
    ton = accorde(boucle(piece(UNO["ton_la"], 0.5 + 2.0 * variante, 9.0), d), 422.0, 110.0)
    ton = montee(filtre(ton, "lowpass", 2500), 0.8)
    ton[-n_(1.2):] *= np.linspace(1, 0, n_(1.2)) ** 1.5
    poser(p, tourne(ton, f=0.35, fond=0.6), 0.0, 0.4)
    nappe = montee(boucle(filtre(piece(UNO["ambiance_elec"], 0.0, 12.0), "highpass", 200), d), 0.8)
    nappe[-n_(1.2):] *= np.linspace(1, 0, n_(1.2)) ** 1.5
    poser(p, nappe, 0.0, 0.35)
    return p


def remi_ult_eclair(variante):
    """Un eclair tombe dans le dome (joue ou il frappe) : le claquement sec, une decharge au sol."""
    p = piste(1.0)
    poser_crete(p, coupe(piece(SIGNAL["tonnerre"], 0.0, 1.5), 0.3), 0.04, 0.5)
    poser_crete(p, vitesse(eclair_sec(variante, 0.15), (0.95, 1.1)[variante]), 0.03, 0.6)
    poser_crete(p, coupe(filtre(piece(WEISS["elec_impact"], 0.0, 0.8), "highpass", 500), 0.3), 0.04, 0.4)
    return p


def remi_ult_fin(variante):
    """Le dome s'eteint : l'energie qui retombe et se defait."""
    p = piste(1.6)
    poser(p, fondu(montee(glisse(piece(VALO["arc_elec"], 1.6, 2.6), 1.0, 0.5), 0.01), 1.0), 0.0, 0.5)
    poser(p, fondu(glisse(accorde(piece(UNO["ton_la"], 0.5, 2.5), 422.0, 110.0), 1.0, 0.6), 1.3), 0.0, 0.35)
    poser_crete(p, coupe(vitesse(piece(VALO["zap"], 0.0, 0.3), 0.7), 0.1), 0.03, 0.3)
    return p


# Seraphina (Nihilite) -------------------------------------------------------------
REMBOBINE = 0.65       # RetourDansLeTemps : 100 positions, 8 par tick (13 ticks), puis les rouages tournent jusqu'a 1,2 s


def tic_tac(d, vit=1.0, debut=0.0):
    """Les tics d'une vieille horloge (un tic toutes les 0,37 s), joues plus vite (vit > 1) ou plus lentement."""
    x = piece(UNO["horloge"], debut, debut + d * vit + 0.1)
    return vitesse(x, vit)[:n_(d)]


def seraphina_retour(variante):
    """Retour dans le temps (actif, Nihilite) : Seraphina remonte son trajet a toute vitesse (0,65 s), comme une bobine
    : des tics d'horloge a l'envers qui s'emballent, un souffle inverse, les rouages qui tournent, et la note qui se pose
    quand elle arrive."""
    p = piste(1.8)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    tics = tic_tac(REMBOBINE + 0.1, 4.0 + 0.5 * variante, 2.0 + 6.0 * variante)[::-1].copy()
    poser(p, glisse(tics, 0.8, 1.4), 0.0, 0.5)
    poser_fin(p, montee(piece(UNO["cloches_inverse"], 2.2, 3.75), 0.3), REMBOBINE, 0.35)
    poser_fin(p, montee(piece(RUBY["souffle_air"])[::-1].copy(), 0.2), REMBOBINE, 0.35)
    poser(p, fondu(montee(piece(UNO["remontoir"], 0.0, 1.1), 0.02), 1.1), 0.05, 0.3)
    poser(p, note_la((0, 7)[variante], d=0.9), REMBOBINE, 0.16)
    poser_crete(p, coupe(piece(UNO["rouage_coup"]), 0.15), REMBOBINE, 0.35)
    return p


def seraphina_choc(variante):
    """Choc Temporel (passif) : le sixieme coup fige l'adversaire 2 s (un tic, un tac, et le temps qui se bloque sur une
    cloche)."""
    p = piste(1.6)
    poser(p, tic_tac(0.4, 1.4, 1.0 + 3.0 * variante), 0.0, 0.5)
    poser_crete(p, coupe(piece(UNO["rouage_coup"]), 0.15), 0.3, 0.45)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 4.0), 702.0, 660.0), 1.3), 0.3, 0.3)
    poser_crete(p, fondu(piece(SNK_S["sourd"], depuis_crete=True), 0.3), 0.3, 0.3)
    return p


ARRET = 3.0            # ArretTemporel : les ennemis sont figes 3 s


def seraphina_arret(variante):
    """Arret Temporel (actif, Nihilite) : le temps s'arrete a 10 blocs (une aspiration inverse qui aboutit sur un grand
    coup de cloche, l'horloge qui ralentit et se tait, un coeur lent dans le silence gris), et il repart a 3 s (le souffle
    qui reprend, un tic)."""
    p = piste(ARRET + 0.9)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.6)
    poser_fin(p, montee(piece(UNO["echo_temps"], 3.0, 4.05), 0.4), 0.3, 0.45)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 6.0), 702.0, 330.0), 2.6), 0.3, 0.5)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.3, 0.45)
    poser(p, glisse(tic_tac(1.2, 1.0, 4.0 + 4.0 * variante), 1.0, 0.45), 0.3, 0.3)
    coeur = filtre(piece(TAKUMI["coeur"], 5.0 + 3.0 * variante, 7.4 + 3.0 * variante), "lowpass", 900)
    poser(p, fondu(montee(coeur, 0.3), 2.2), 0.7, 0.35)
    poser_fin(p, montee(piece(TAKUMI["montee_inverse"], 6.2, 7.1), 0.3), ARRET, 0.35)
    poser(p, tic_tac(0.8, 1.0, 10.0), ARRET, 0.4)
    return p


ONDE = 1.0             # ExplosionTemporelle : l'onde grise les 30 blocs en 20 ticks ; le sol revient a 6 s


def seraphina_ult(variante):
    """L'Explosion temporelle (ultime, Nihilite) : une explosion sourde, un coup de cloche grave, et l'onde grise qui
    file sur 30 blocs en une seconde (un souffle qui s'eloigne, les tics de toutes les horloges qui se figent un a un)."""
    p = piste(3.6)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.6), 0.03, 0.6)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.4), 0.03, 0.45)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 6.0), 702.0, 220.0), 3.2), 0.03, 0.55)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 5.0), 702.0, 440.0), 2.6), 0.04, 0.25)
    onde = glisse(piece(RUBY["vent_rush"], 0.2, 1.8), 1.1, 0.7)
    poser(p, fondu(montee(onde, 0.05), ONDE + 0.4), 0.05, 0.45)
    for k in range(6):                                  # les horloges figees en chemin
        poser_crete(p, coupe(vitesse(piece(UNO["rouage_coup"]), 1.0 - 0.06 * k), 0.12), 0.15 + ONDE * k / 6, 0.3 - 0.03 * k)
    poser(p, fondu(piece(UNO["echo_temps"], 3.0, 4.05), 1.0), 0.6, 0.3)
    return p


def seraphina_ult_fin(variante):
    """Le temps reprend, 6 s apres l'Explosion (joue en son centre) : la cloche qui se reveille a l'envers, et
    l'horloge qui repart."""
    p = piste(2.0)
    poser_fin(p, montee(piece(UNO["cloches_inverse"], 2.0, 3.75), 0.3), 0.5, 0.45)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 4.0), 702.0, 440.0), 1.4), 0.5, 0.3)
    poser(p, tic_tac(1.3, 1.0, 20.0 + 5.0 * variante), 0.5, 0.45)
    return p


def unordinary():
    """Les sons d'unOrdinary, refaits selon la bible et cales sur les animations : les cinq epees d'Aura (dans les deux
    voies de la licence, la Destruction et la Nihilite), John, Arlo, Remi et Seraphina."""
    sons = {}
    table = [("uno_glue_impact", uno_glue_impact, "passif", "destruction")]
    for voie in ("destruction", "nihilite"):
        for cle, recette in (("soin", uno_soin), ("immunite", uno_immunite), ("laser", uno_laser), ("chaleur", uno_chaleur),
                             ("glue", uno_glue)):
            table.append((f"uno_{cle}_{voie}", uno_voie(recette, voie), "actif", voie))
    table += [
        ("john_absorption", john_absorption, "passif", "destruction"), ("john_choose", john_choose, "interface", "destruction"),
        ("john_menu", john_menu, "interface", "destruction"), ("john_ult", john_ult, "ultime", "destruction"),
        ("john_ult_vol", john_ult_vol, "actif", "destruction"),
        ("arlo_barriere", arlo_barriere, "actif", "destruction"),
        ("arlo_barriere_fin", arlo_barriere_fin, "interface", "destruction"),
        ("arlo_barriere_coup", arlo_barriere_coup, "passif", "destruction"),
        ("arlo_barriere_ultime", arlo_barriere_ultime, "actif", "destruction"),
        ("arlo_barriere_ultime_fin", lambda v: arlo_barriere_fin(v, grave=True), "interface", "destruction"),
        ("arlo_barriere_ultime_coup", arlo_barriere_ultime_coup, "passif", "destruction"),
        ("arlo_enfermement", arlo_enfermement, "actif", "destruction"), ("arlo_cage", arlo_cage, "passif", "destruction"),
        ("arlo_etouffement", arlo_etouffement, "actif", "destruction"),
        ("arlo_cage_etouffe", arlo_cage_etouffe, "passif", "destruction"),
        ("arlo_liberation", arlo_liberation, "passif", "destruction"),
        ("arlo_ult", arlo_ult, "ultime", "destruction"), ("arlo_ult_fin", arlo_ult_fin, "actif", "destruction"),
        ("remi_dash", remi_dash, "actif", "nihilite"), ("remi_zone", remi_zone, "passif", "nihilite"),
        ("remi_electrise", remi_electrise, "interface", "nihilite"),
        ("remi_electricite", remi_electricite, "actif", "nihilite"),
        ("remi_electricite_impact", remi_electricite_impact, "passif", "nihilite"),
        ("remi_electrocution", remi_electrocution, "actif", "nihilite"),
        ("remi_electrocution_coup", remi_electrocution_coup, "passif", "nihilite"),
        ("remi_ult", remi_ult, "ultime", "nihilite"), ("remi_ult_impact", remi_ult_impact, "ultime", "nihilite"),
        ("remi_ult_dome", remi_ult_dome, "passif", "nihilite"), ("remi_ult_eclair", remi_ult_eclair, "passif", "nihilite"),
        ("remi_ult_fin", remi_ult_fin, "interface", "nihilite"),
        ("seraphina_retour", seraphina_retour, "actif", "nihilite"), ("seraphina_choc", seraphina_choc, "passif", "nihilite"),
        ("seraphina_arret", seraphina_arret, "actif", "nihilite"), ("seraphina_ult", seraphina_ult, "ultime", "nihilite"),
        ("seraphina_ult_fin", seraphina_ult_fin, "actif", "nihilite"),
    ]
    for v in range(2):
        for cle, recette, rang, voie in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, voie)
    return sons


# ============================================================ Bloody Snow
# Netsu (Destruction : papillons, la lance Crawnatus), Kaze (Chasse : la batte Home Run, le risque), Hannah
# (Harmonie : le bouclier, la rage), Eirika (Nihilite : le sang) et leurs six Synergies.

BS = {
    "baton": f"{S26}/344 Audio - Historical Weapons Vol. 2/WEAPBlnt_Spear And Stick Impact, Wooden MKH 2_344 Audio_Medieval Weapons Vol 2.flac",
    "swing_coup": f"{S26}/David Dumais Audio - Melee Weapons Sound Effects Pack 2/SWSH_SWING IMPACTS Quick Heavy Weapon Swing To Thud Impact Var 01_DDUMAIS_MWP2.flac",  # un coup toutes les 3 s
    "swing_large": f"{S23}/David Dumais Audio - Melee Weapons Sound Effects Pack 1/SWSH_Swing 3 Large 03_DDUMAIS_NONE.flac",
    "swing_grave": f"{S20}/David Dumais Audio - Weapon Sounds - Weapon Swings/MeleeSwingsPack_96khz_Stereo_LowSwings31.flac",
    "roule_bois": f"{S26}/Epic Stock Media - HD Game Materials/WOODFric_Wood Shaker Microphone Head Roll Table Alternate Grainy 05_ESM_HDGM.flac",
    "coeur_panique": f"{S18}/Airborne Sound - Human/Heartbeat,Sound Design,Pulse,Throb,Steady,Accelerate,Panic,Fear.flac",
    "teleport": f"{S19}/PMSFX - Forgotten Neons/PM_FN_Spawns_Portals_Teleports_1.flac",
    "bouclier_bloque": f"{S24}/Justsoundeffects - Melee Weapons/WEAPArmr_Metal Shield Block Hits_JSE_MW.flac",   # 0 ; 2,45 ; 4,8 ; 7,3 ; 9,7 s
    "plaque": f"{S17}/Double Trouble Audio - Medieval Armor and Impacts/Plate_Impact_Hard_02.flac",
    "parade": f"{S17}/Double Trouble Audio - Medieval Armor and Impacts/Weapon_Impact_Parry_01.flac",
    "bouclier_sol": f"{S26}/344 Audio - Historical Weapons Vol. 2/WEAPArmr_Metal Shield Spin On Floor, Buckler MKH_344 Audio_Medieval Weapons Vol 2.flac",
    "coupe_sang": f"{S19}/PMSFX - BLOODBATH/PM_BB_DESIGNED_CINEMATIC_CHOPS_19.flac",
    "coupe_sang2": f"{S19}/PMSFX - BLOODBATH/PM_BB_DESIGNED_CINEMATIC_CHOPS_25.flac",
    "estoc": f"{S19}/PMSFX - BLOODBATH/PM_BB_CLEAN_STABS_20.flac",
    "plaie": f"{S19}/Sound Spark LLC – Gore/Melee_Deep_Wound_05.flac",
    "sang_eclabousse": f"{S24}/Justsoundeffects - Gore Mini Pack/GORESplt_Gore Splatter 01_JSE_GMP.flac",   # 0 ; 2,4 ; 4,8 ; 7,25 ; 9,6 s
    "sang_pluie": f"{S18}/SoundMorph - Gore/GORE - Blood_Splatter_Concrete_Small_4.flac",
    "murmure": f"{S26}/Epic Stock Media - Halloween Game - Haunted House and Horror Audio Scare Kit/DSGNEthr_Jumpscare Vocal Aggressive Whisper Harsh Distortion 02_ESM_HALG.flac",
    "cordes_effroi": f"{S18}/Sir Bedlam Productions – Bedlam Stingers - Cinematic Horror Sound FX/Stinger-String5.flac",
    "effroi_grave": f"{S18}/Sir Bedlam Productions – Bedlam Stingers - Cinematic Horror Sound FX/Stinger-Low13.flac",
    "braam_sombre": f"{S26}/Jake Fielding - Cinematic Horn Braams/DSGNBram____Cinematic Horn Braam, Epic, Cinematic, Dark, Instrument, Huge-32.flac",
    "braam_lent": f"{S26}/Cinematic Sound Design - Ultra Transitions & Impacts/Transition Braam Slow Dark Creepy.flac",
    "souffle_spectre": f"{S20}/344 Audio - Supernatural Ghosts/Female Ghostly Breath, Reverse, Exhale, Air, Spirit, Ethereal, Wet 4.flac",
    "sorciere": f"{S17}/Articulated Sounds - Ghosts/GHOSTS Pass-By Witchery Shiver.LR.flac",
}
_ailes = np.random.default_rng(31)


FEUILLETAGE = (2.0, 110.0)     # le livre feuillete d'un bout a l'autre (s)


def papillons(d, n=6, g=1.0, f0=14.0, clair=4200.0):
    """Une nuee de papillons : n prises d'un livre qu'on feuillette vite (le papier qui bat comme des ailes), chacune
    tiree d'un autre endroit du livre (jamais d'un blanc entre deux pages), acceleree selon f0 (le battement : a 14, la
    vitesse de l'enregistrement), filtree plus ou moins clair, et qui passe a son rythme (approche puis s'eloigne) ;
    elles se croisent."""
    m = n_(d)
    t = np.arange(m) / SR
    src = entier("pages", *FEUILLETAGE)
    rms = np.sqrt(np.mean(src ** 2))
    out = np.zeros(m)
    for k in range(n):
        v = f0 / 14.0 * (0.85 + 0.4 * _ailes.random())
        long = int(m * v) + 2
        for essai in range(12):
            i = int(_ailes.random() * (len(src) - long))
            if np.sqrt(np.mean(src[i:i + long] ** 2)) > 0.6 * rms:
                break
        b = filtre(filtre(a_longueur(vitesse(src[i:i + long], v), m), "highpass", clair * (0.6 + 0.5 * _ailes.random())),
                   "lowpass", 11000)
        passage = 0.5 - 0.5 * np.cos(2 * np.pi * (t / (0.5 + 1.2 * _ailes.random()) + _ailes.random()))
        out += b * (0.3 + 0.7 * passage)
    out /= np.abs(out).max() + 1e-9
    f_ = min(m // 3, n_(0.15))
    out[:f_] *= np.linspace(0, 1, f_)
    out[-f_:] *= np.linspace(1, 0, f_)
    return out * g


def poussiere_rose(p, t, g, variante, d=1.2):
    """La poussiere des papillons : des cloches claires en la, une harpe."""
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 0.8 + 0.8 * variante + d + 0.6), 527.0, 440.0), d), t, 0.3 * g)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0 * (1, 2 ** (7 / 12))[variante]), d), t + 0.02, 0.2 * g)


# Netsu (Destruction) --------------------------------------------------------------

TORDU = f"{S18}/Phil Michalski - SCI-FI Mechanics/PM_SFE_WARPED_15.flac"      # une texture tordue


def netsu_crawnatus(variante):
    """Crawnatus change de mode : l'arme s'allonge ou se retrecit sans aucun mecanisme, Netsu tord l'espace. Grave et
    mystique, rien d'aigu ni de metallique : un grand verre grave qui se courbe (il descend puis remonte), des cloches
    a l'envers ralenties et assourdies qui l'amenent, une texture tordue sourde, une pression grave tres douce a la fin."""
    p = piste(1.1)
    verre = vitesse(piece(BRISURE["verre_grave"], 20.0, 21.3), (0.8, 0.7)[variante])
    courbe = np.concatenate([glisse(verre[:len(verre) // 2], 1.0, 0.72), glisse(verre[len(verre) // 2:], 0.72, 1.25)])
    poser(p, fondu(montee(filtre(courbe, "lowpass", 1200), 0.12), 1.0), 0.0, 0.6)
    poser_fin(p, montee(sourd(vitesse(piece(FROID["cloches"], 2.6, 3.0), 0.35), 900), 0.3), 0.62, 0.3)
    poser(p, fondu(montee(sourd(vitesse(piece(TORDU, 1.0, 1.6), 0.5), 700), 0.15), 0.9), 0.05, 0.3)
    poser_crete(p, coupe(sourd(vitesse(piece(FROID["choc"], 0.0, 0.8), 0.7), 300), 0.25), 0.62, 0.4)
    return p


# Le depart froid de la Nuee de Papillons : des enregistrements de verre, de gel et d'energie, loin de sa voix mignonne.
FROID = {
    "verre": f"{S17}/Raconteur Sound - Crystal Glasses- Tones and Drones/"
             "Crystal, Glass, Tall Narrow, Tone, Rubbing, Musical_01.flac",
    "aspiration": f"{S17}/Sergey Eybog - Artificial Life/Articulations - Reverses - Energy 01.flac",
    "choc": f"{S17}/Sergey Eybog - Artificial Life/Impacts and Hits - Sub Zero 02.flac",
    "gel": f"{S18}/Soundrangers - Foley Elements Ice and Snow/ice_freeze_crack_04.flac",
    "cloches": f"{S17}/MatiasMacSD - REVERSE_PRODUCTION ELEMENTS/Reverse_Production Element_Bells-001.flac",
    "brise": f"{S26}/Epic Stock Media - Tower Defense Game/"
             "ICEBrk_Skill Freeze Whoosh Break Impact Layered Movement Shatter 03_ESM_TDG.flac",
}
DEDOUBLE = 0.62      # l'instant ou Netsu existe deux fois


def double(p, x, t, g, ecart=0.13, desaccord=0.94):
    """Le meme son deux fois : l'original, puis sa copie un rien plus grave et plus faible (l'autre version d'elle)."""
    poser_crete(p, x, t, g)
    poser_crete(p, vitesse(x, desaccord), t + ecart, g * 0.7)


def netsu_papillons(variante):
    """La Nuee de Papillons (actif, Destruction) : Netsu cree une autre version d'elle, comme un dedoublement quantique.
    Un son froid, presque cosmique, a l'oppose de sa voix : un cristal frotte qui monte, une energie aspiree, puis le
    choc et le gel entendus deux fois (elle, et sa copie), le cristal qui se fend en deux notes voisines, des cloches a
    l'envers en traine."""
    p = piste(2.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    papillons(1.7, n=10, g=0.8)      # plus entendus ici ; tires quand meme, pour que le hasard des sons suivants reste le meme
    verre = vitesse(piece(FROID["verre"], 1.0, 4.2), (1.0, 2 ** (3 / 12))[variante])
    poser(p, fondu(montee(verre, 0.5), 1.8), 0.0, 0.42)
    poser(p, fondu(montee(vitesse(verre, 0.965), 0.2), 1.3), DEDOUBLE, 0.4)
    poser_fin(p, montee(filtre(piece(FROID["aspiration"], 1.5, 2.35), "highpass", 400), 0.3), DEDOUBLE + 0.02, 0.38)
    double(p, coupe(filtre(piece(FROID["choc"], 0.0, 1.0), "highpass", 250), 0.4), DEDOUBLE, 0.45, ecart=0.15, desaccord=0.9)
    double(p, coupe(filtre(piece(FROID["gel"], 0.6, 1.2), "highpass", 1500), 0.18), DEDOUBLE + 0.02, 0.4)
    poser(p, fondu(filtre(piece(FROID["cloches"], 2.2, 3.5), "highpass", 4000)[::-1].copy(), 1.2), DEDOUBLE + 0.05, 0.2)
    return p


def netsu_clone_coup(variante):
    """Un coup sur le clone (pas sur Netsu) : la nuee qui s'eparpille un instant."""
    p = piste(0.7)
    poser(p, papillons(0.6, n=5, g=0.8, f0=18.0), 0.0, 0.6)
    poser_crete(p, coupe(vitesse(piece(RUBY["papier_vif"]), 1.3), 0.12), 0.03, 0.35)
    poser(p, note_la((12, 15)[variante], d=0.4), 0.02, 0.1)
    return p


def netsu_papillons_fin(variante):
    """Le clone tombe : Netsu s'envole en papillons, et la realite s'effondre devant celui qui vient de tuer un clone
    incomprehensible. Froid, presque mystique : le clone se brise comme une vitre de glace, la note de cristal
    s'affaisse (deux notes voisines qui cedent), les papillons s'envolent, clairs et froids, des cloches a l'envers
    les emportent."""
    p = piste(2.0)
    nuee = papillons(1.8, n=14, g=1.0, f0=17.0)
    poser_crete(p, coupe(filtre(piece(FROID["brise"], 0.0, 1.6), "highpass", 200), 0.7), 0.06, 0.6)
    double(p, coupe(filtre(piece(FROID["gel"], 0.6, 1.2), "highpass", 1500), 0.18), 0.08, 0.4)
    verre = vitesse(piece(FROID["verre"], 1.0, 4.6), (1.0, 2 ** (3 / 12))[variante])
    poser(p, fondu(glisse(verre, 1.0, 0.62), 1.5), 0.05, 0.42)
    poser(p, fondu(glisse(vitesse(verre, 0.965), 1.0, 0.55), 1.5), 0.12, 0.3)
    poser(p, montee(filtre(nuee, "highpass", 2200), 0.25), 0.2, 0.5)
    poser(p, fondu(filtre(piece(FROID["cloches"], 2.2, 3.7), "highpass", 4000)[::-1].copy(), 1.5), 0.3, 0.22)
    return p


def netsu_papillons_retour(variante):
    """Netsu reapparait la ou elle vise : la nuee se reforme en elle et se pose (les ailes qui se rassemblent, la
    poussiere qui aboutit sur une note)."""
    p = piste(1.6)
    poser(p, papillons(0.9, n=12, g=1.0), 0.0, 0.6)
    poser_fin(p, montee(piece(TAKUMI["verre_inverse"], 1.6, 2.9), 0.3), 0.6, 0.3)
    poser(p, note_la((0, 7)[variante], d=0.8), 0.6, 0.15)
    poussiere_rose(p, 0.6, 0.8, variante, d=0.9)
    return p


def netsu_ailes(variante):
    """Ailes Ephemeres (un des trois dashs de 4 blocs, en 2 ticks) : un coup d'ailes, l'air fendu, des petales."""
    p = piste(0.9)
    poser(p, sceau("destruction")[:n_(0.9)], 0.0, SCEAU_ACTIF * 0.25)
    poser(p, papillons(0.5, n=6, g=1.0, f0=20.0), 0.0, 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.25, 1.35)[variante]), 0.12), 0.05, 0.5)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.15, 1.7), 0.01), 0.45), 0.0, 0.35)
    poser(p, note_la((7, 12)[variante], d=0.4), 0.05, 0.08)
    return p


JETEE = 1.0            # Jetee Eclatante : Crawnatus file 20 ticks (10 blocs) et revient en 20 ticks
JETEE_TOURS = 2.2      # il tourne de 40 degres par tick


SAUT = f"{S18}/Glitchedtones - Data Disruption/Quick Glitch 26.flac"      # un accroc numerique : la lame saute


def hache(x, f, plein=0.45):
    """x decoupe en battements identiques, f par seconde, aux bords nets : une machine, pas une main."""
    ph = (np.arange(len(x)) / SR * f) % 1.0
    return x * np.clip(np.minimum(ph, plein - ph) / 0.06, 0, 1) * (ph < plein)


def jetee_vol(ton):
    """Le vol de Crawnatus : la lame qui glisse, hachee 16 fois par seconde, toujours pareille, sans s'eloigner."""
    lame = filtre(vitesse(piece(VALO["lame_glisse"], 0.3, 0.9), ton), "highpass", 900)
    return hache(boucle(lame, JETEE + 0.2, 0.1)[:n_(JETEE - 0.07)], 16)


def jetee_saut(p, t, ton):
    """La lame disparait et reparait : un accroc numerique, un eclat de gel, une note de cristal breve."""
    poser_crete(p, coupe(vitesse(piece(SAUT), ton), 0.12), t, 0.5)
    poser_crete(p, coupe(filtre(piece(FROID["gel"], 0.6, 1.2), "highpass", 2500), 0.1), t, 0.3)
    poser(p, fondu(vitesse(piece(FROID["verre"], 2.0, 2.6), 2.0 * ton), 0.35), t, 0.22)


def netsu_jetee(variante):
    """Jetee Eclatante (actif, Destruction) : Netsu jette Crawnatus (un pied de biche) a une vitesse inhumaine et
    parfaitement reguliere. Un lancer sec, un vol hache 16 fois par seconde, sans s'eloigner ; au bout de l'aller (1 s)
    le son se coupe net et la lame saute, comme teleportee ; le meme vol au retour, un ton plus haut, et un second saut
    au bout du retour (2 s)."""
    p = piste(2.3)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux_longue"]), (1.5, 1.6)[variante]), 0.08), 0.04, 0.5)
    poser(p, jetee_vol(1.5), 0.05, 0.5)
    jetee_saut(p, JETEE, 1.0)
    poser(p, jetee_vol(1.5 * 2 ** (2 / 12)), JETEE + 0.06, 0.5)
    jetee_saut(p, 2 * JETEE, 2 ** (5 / 12))
    return p


def netsu_jetee_impact(variante):
    """Crawnatus touche (joue sur l'adversaire) : le fer qui entre, un eclat de lumiere (la Cecite)."""
    p = piste(1.0)
    poser_crete(p, coupe(piece(VALO["poignard"], (0.0, 1.15)[variante], (0.5, 1.6)[variante]), 0.2), 0.03, 0.7)
    poser_crete(p, coupe(piece(BS["parade"]), 0.15), 0.03, 0.4)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 0.7), 0.05, 0.25)
    return p


# La Vision Trigonometrique : l'espace qui se brise (des bris de verre et de glace, ralentis et etouffes).
BRISURE = {
    "vitre": "sonniss_gdc2015/Soundopolis - Glass Smash Full/Glass_Break_Pane_702T_Fienup_005.flac",
    "plaque": f"{S19}/Airborne Sound - Elements Glass/Glass,Plate Glass,Thick,Break,Topple,Schoeps.flac",
    "iceberg": f"{S17}/Mattia Cellotto - Glacier Ice/Iceberg,Designed,Impact,Crack,Shatter,Huge_08.flac",
    "espace": f"{S18}/Glitchedtones - Impact/Impact - Large Space 02.flac",
    "verre_grave": f"{S17}/Raconteur Sound - Crystal Glasses- Tones and Drones/"
                   "Crystal, Glass, Huge, Tone, Rubbing, Musical_04.flac",
    "presence": f"{S26}/SoundBits - Vox Bestiae - Source Elements/CREAEthr_Ethereal Entity Grim Pain Long 4_SNDBTS_VB-SE.flac",
    "glace_seche": f"{S18}/Alexander Kopeikin - The Dry Ice Library/"
                   "dry ice shriek - block of dry ice on thin metal plate 002.flac",
}
BRISE = 0.55      # l'instant ou l'espace cede


def sourd(x, coupure):
    """x entendu a travers une paroi : deux passes de filtre, plus rien de cristallin."""
    return filtre(filtre(x, "lowpass", coupure), "lowpass", coupure * 1.4)


def netsu_ult(variante):
    """La Vision Trigonometrique (ultime, Destruction) : l'espace lui-meme se brise pour obeir a la volonte de Netsu.
    Tout est aspire, un bref vide, puis la brisure, soudaine : des eclats ralentis de moitie et etouffes (on n'entend
    plus du verre, mais quelque chose d'immense qui cede), un iceberg et une pression grave dessous ; un grand verre
    grave qui descend (l'espace-temps a change), les fragments qui retombent tres lentement, une presence etheree, la
    glace seche qui crie de loin et un coeur lent qui reste a la fin ; 30 s de traque."""
    p = piste(3.0)
    t = BRISE
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    papillons(2.2, n=6, g=0.6)      # plus entendus ici ; tires quand meme, pour que le hasard des sons suivants reste le meme
    poser_fin(p, montee(filtre(piece(FROID["aspiration"], 1.2, 2.35), "highpass", 300), 0.35), t - 0.12, 0.5)
    i, j, f = n_(t - 0.14), n_(t), n_(0.012)      # le vide : tout se tait d'un coup, le sceau revient en retrait
    p[i:i + f] *= np.linspace(1, 0, f)
    p[i + f:j] = 0.0
    p[j:] *= 0.45
    poser_crete(p, fondu(filtre(vitesse(piece(FROID["choc"], 0.0, 2.4), 0.6), "lowpass", 220), 2.2), t, 1.3)
    poser_crete(p, fondu(filtre(vitesse(piece(BRISURE["espace"]), 0.7), "lowpass", 900), 2.4), t, 0.5)
    verre = vitesse(piece(BRISURE["verre_grave"], 20.0, 24.0), (1.0, 2 ** (-2 / 12))[variante])
    poser(p, fondu(montee(glisse(verre, 1.0, 0.8), 0.25), 2.4), t, 0.4)
    poser(p, fondu(montee(glisse(vitesse(verre, 1.06), 1.0, 0.86), 0.4), 2.2), t + 0.1, 0.28)
    vitre = piece(BRISURE["vitre"], depuis_crete=True)
    poser_crete(p, fondu(sourd(vitesse(vitre, 0.5), 1300), 2.2), t, 1.0)
    poser_crete(p, fondu(sourd(vitesse(piece(BRISURE["plaque"], depuis_crete=True), (0.45, 0.42)[variante]), 1100), 2.4), t + 0.02, 0.9)
    poser_crete(p, fondu(sourd(vitesse(piece(BRISURE["iceberg"], depuis_crete=True), 0.55), 900), 2.4), t, 0.9)
    poser(p, fondu(montee(sourd(vitesse(vitre, 0.3), 1800), 0.2), 2.2), t + 0.3, 0.3)
    poser(p, fondu(montee(filtre(vitesse(piece(BRISURE["presence"]), 0.45), "lowpass", 3000), 0.3), 2.2), t + 0.25, 0.35)
    poser(p, fondu(montee(filtre(vitesse(piece(BRISURE["glace_seche"], 2.0, 4.5), 0.7), "highpass", 1500), 0.8), 2.2), t + 0.3, 0.1)
    coeur = filtre(piece(TAKUMI["coeur"], 2.0 + 2.0 * variante, 4.6 + 2.0 * variante), "lowpass", 700)
    poser(p, fondu(montee(coeur, 0.6), 2.2), t + 0.5, 0.35)
    return p


def netsu_ult_tp(variante):
    """Netsu se teleporte a 4 blocs de sa cible : elle se defait en papillons et se reforme d'un coup."""
    p = piste(1.0)
    poser(p, papillons(0.7, n=10, g=1.0, f0=19.0), 0.0, 0.6)
    poser_crete(p, fondu(piece(BS["teleport"]), 0.7), 0.1, 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.4), 0.1), 0.12, 0.35)
    poser(p, note_la((12, 7)[variante], d=0.5), 0.12, 0.12)
    return p


# Kaze (Chasse) ---------------------------------------------------------------------

def batte(p, t, g, variante, lourd=False):
    """La batte de Kaze frappe : l'elan qui siffle, le bois qui claque sec."""
    poser_crete(p, coupe(vitesse(piece(BS["swing_large"]), (0.9, 0.85)[variante] - (0.1 if lourd else 0)), 0.1), t - 0.03, 0.5 * g)
    poser_crete(p, coupe(piece(BS["baton"], (0.6, 1.3)[variante], (0.9, 1.6)[variante]), 0.15), t, 0.8 * g)
    poser_crete(p, coupe(piece(TAKUMI["bois"]), 0.2), t, 0.6 * g)


def kaze_homerun(variante):
    """Home Run (actif, Chasse) : Kaze cogne l'ennemi a la batte (le bois qui claque) et ils partent tous les deux sur 10
    blocs (le vent qui file)."""
    p = piste(1.6)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    batte(p, 0.08, 1.0, variante, lourd=True)
    poser_crete(p, fondu(piece(YANG["punch_corps"], 0.0, 0.5), 0.4), 0.09, 0.4)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.0, 2.2), 0.02), 1.2), 0.08, 0.55)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 0.7), 0.1, 0.45)
    return p


def kaze_powerhit(variante):
    """Power Hit (passif) : seul face a un adversaire, Kaze s'emballe (deux battements de coeur forts, un souffle)."""
    p = piste(1.3)
    coeur = piece(BS["coeur_panique"], (26.5, 28.0)[variante], (27.6, 29.1)[variante])
    poser(p, fondu(filtre(coeur, "lowpass", 1200), 1.0), 0.0, 0.8)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.4), 0.05, 0.3)
    poser(p, fondu(montee(filtre(piece(YANG["vent_feu"], 0.2, 1.0), "highpass", 400), 0.2), 0.7), 0.3, 0.25)
    return p


def kaze_prise(variante):
    """Prise en traitre (actif, Chasse) : Kaze disparait dans la fumee et reapparait dans le dos de l'adversaire (deux
    bouffees, un glissement)."""
    p = piste(1.1)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(BLAKE["fantome"]), 0.7), 0.1, 0.45)
    poser_crete(p, coupe(filtre(piece(RUBY["souffle_air"]), "highpass", 500), 0.2), 0.05, 0.35)
    poser_crete(p, coupe(filtre(piece(RUBY["souffle_air"]), "highpass", 800), 0.15), 0.2, 0.3)
    poser_crete(p, coupe(piece(VALO["loquet"]), 0.1), 0.22, 0.3)
    return p


def des_rouler(d, variante):
    """Des qui roulent sur une table : deux des lances qui roulent et s'arretent, sur du bois (une prise de la banque
    par variante : des de bois, des de plastique sur un plateau)."""
    x = a_longueur(des_l_attaque(entier(("des_bois", "des_plateau")[variante]), 0.1), n_(d))
    f = n_(0.06)
    x[-f:] *= np.linspace(1, 0, f)
    return filtre(x, "highpass", 150) / (np.abs(x).max() + 1e-9)


def kaze_risque(variante):
    """Le Gout du risque (actif, Chasse) : Kaze jette les des (ils roulent et s'arretent), puis la Force III le prend d'un
    coup (une flamme qui monte, un coup sourd)."""
    p = piste(1.8)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(piece(BS["roule_bois"], 0.0 + 1.0 * variante, 0.7 + 1.0 * variante), 0.6), 0.0, 0.3)
    poser(p, des_rouler(0.6, variante), 0.0, 0.45)
    poser_crete(p, coupe(piece(VALO["piece"]), 0.1), 0.6, 0.3)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.0), 0.7, 0.45)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), 0.68, 0.45)
    poser(p, note_la((3, 7)[variante], d=0.7), 0.68, 0.12)
    return p


def kaze_ult(variante):
    """L'Amour du danger (ultime, Chasse) : Kaze arme la batte et frappe de toutes ses forces (l'elan lourd, le bois qui
    claque) ; l'impact sur l'adversaire a son propre son."""
    p = piste(2.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser_crete(p, coupe(vitesse(piece(BS["swing_grave"]), 0.85), 0.2), 0.08, 0.6)
    batte(p, 0.1, 1.2, variante, lourd=True)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 0.9), 0.12, 0.45)
    return p


def kaze_ult_impact(variante):
    """L'adversaire encaisse l'Amour du danger (joue sur lui) : une explosion seche, le corps projete."""
    p = piste(2.0)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 1.4), 0.04, 0.7)
    poser_crete(p, fondu(piece(YANG["punch_grave"]), 0.8), 0.03, 0.6)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.2), 0.03, 0.45)
    poser_crete(p, coupe(piece(BS["baton"], 2.4, 2.8), 0.2), 0.03, 0.5)
    return p


# Hannah (Harmonie) ---------------------------------------------------------------

def bouclier(p, t, g, k=0):
    """Un coup sur le bouclier d'Hannah : le metal qui encaisse et resonne."""
    a = (0.0, 2.45, 4.8, 7.3, 9.7)[k % 5]
    poser_crete(p, fondu(piece(BS["bouclier_bloque"], a, a + 0.6), 0.55), t, 0.7 * g)
    poser_crete(p, coupe(piece(BS["plaque"]), 0.2), t, 0.4 * g)


def hannah_resister(variante):
    """Resister pour mieux regner (passif) : la barre de resistance est pleine (dix coups encaisses) : le bouclier qui
    sonne une derniere fois, la tension qui tient en la."""
    p = piste(1.6)
    bouclier(p, 0.04, 0.8, 1 + variante)
    poser(p, fondu(accorde(piece(UNO["bol"], 2.85, 5.0), 290.0, 220.0), 1.4), 0.04, 0.35)
    poser(p, fondu(montee(piece(TAKUMI["tension"], 0.5, 2.0), 0.1), 1.2), 0.1, 0.25)
    return p


def hannah_protection(variante):
    """Protection chevaleresque (actif, Harmonie) : Hannah leve le bouclier, la barre devient des coeurs d'absorption
    pour elle et sa partenaire (le bouclier qui sonne, une lumiere d'or en la)."""
    p = piste(1.8)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    bouclier(p, 0.08, 1.0, variante)
    poser_crete(p, coupe(piece(EPEE["cotte"]), 0.15), 0.06, 0.35)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 1.6), 294.0, 440.0), 0.1), 1.4), 0.1, 0.4)
    for k, st in enumerate((0, 4, 7)):
        poser(p, note_la(st, d=0.7), 0.15 + 0.1 * k, 0.12)
    return p


def hannah_protection_recu(variante):
    """La partenaire recoit la Protection : une lumiere d'or breve, une note."""
    p = piste(1.0)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.2, 1.2), 294.0, 440.0), 0.05), 0.8), 0.0, 0.5)
    poser(p, note_la((7, 12)[variante], d=0.7), 0.03, 0.15)
    return p


def hannah_abnegation(variante):
    """Abnegation Enrageante (actif, Harmonie) : Hannah frappe trois fois son bouclier de son epee pour provoquer, et
    un cor de guerre sombre repond."""
    p = piste(2.2)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    for k, t0 in enumerate((0.05, 0.3, 0.55)):
        bouclier(p, t0, 0.8 + 0.1 * k, k + variante)
    poser(p, fondu(montee(piece(BS["braam_lent"], 0.6, 3.0), 0.15), 1.6), 0.5, 0.45)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), 0.55, 0.4)
    return p


def hannah_ult(variante):
    """Le Relachement de Rage (ultime, Harmonie) : toute la resistance encaissee devient de la Force (le coeur qui
    cogne, la rage qui monte en flammes, un grand coup sur le bouclier, le braam)."""
    p = piste(3.0)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF)
    coeur = piece(BS["coeur_panique"], (40.0, 42.0)[variante], (41.4, 43.4)[variante])
    poser(p, fondu(filtre(coeur, "lowpass", 1100), 1.2), 0.0, 0.6)
    poser_fin(p, montee(piece(TAKUMI["flamme_monte"]), 0.2), 0.6, 0.45)
    poser_crete(p, fondu(piece(TAKUMI["feu_grondant"]), 1.6), 0.65, 0.55)
    bouclier(p, 0.6, 1.0, 3)
    poser(p, fondu(montee(piece(BS["braam_sombre"], 0.15, 3.0), 0.05), 2.2), 0.6, 0.4)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.2), 0.6, 0.4)
    return p


# Eirika (Nihilite) ----------------------------------------------------------------

def sang(p, t, g, variante):
    """Du sang qui gicle et tombe."""
    a = (0.0, 2.4, 4.8)[variante % 3]
    poser_crete(p, fondu(piece(BS["sang_eclabousse"], a, a + 0.9), 0.8), t, 0.5 * g)


def eirika_rain(variante):
    """Bloody Rain (actif, Nihilite) : Eirika tranche en cercle (la rapiere qui siffle autour d'elle), le sang gicle de
    tous ceux qu'elle touche a 5 blocs et retombe en pluie."""
    p = piste(2.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux_longue"]), (0.95, 1.05)[variante]), 0.2), 0.12, 0.55)
    poser(p, fondu(tourne(montee(piece(VALO["lame_glisse"], 0.3, 0.9), 0.02), f=4.0, fond=0.4), 0.5), 0.0, 0.3)
    poser_crete(p, fondu(piece(BS["coupe_sang"], 0.0, 0.8), 0.7), 0.15, 0.55)
    sang(p, 0.2, 1.0, variante)
    pluie = filtre(piece(BS["sang_pluie"], 1.1, 5.3), "highpass", 300)
    poser(p, fondu(montee(pluie, 0.1), 2.0), 0.35, 0.45)
    return p


def eirika_marque(variante):
    """Une Marque de Sang (passif ; joue sur l'adversaire marque) : une entaille humide, le sceau de sang qui se pose (un
    ton sombre en la)."""
    p = piste(1.1)
    poser_crete(p, coupe(piece(BS["plaie"]), 0.2), 0.03, 0.55)
    poser_crete(p, fondu(piece(UNO["gelee"], 0.25, 1.05), 0.5), 0.08, 0.35)
    poser(p, fondu(piece(WEISS["verre_ton"], 0.0, 1.5), 0.9), 0.05, 0.2)
    poser(p, note_la((-12, -9)[variante], d=0.8, coupure=300), 0.05, 0.12)
    return p


def eirika_absorption(variante):
    """L'Absorption de sang (actif, Nihilite) : le sang des marques est aspire jusqu'a Eirika (une aspiration humide qui
    monte), elle le boit (un coeur qui reprend fort)."""
    p = piste(2.0)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_fin(p, montee(piece(BS["souffle_spectre"], 1.95, 5.0), 0.4), 0.8, 0.45)
    poser(p, fondu(montee(piece(UNO["pasteque"], 0.5 + 1.5 * variante, 1.6 + 1.5 * variante), 0.2), 1.0), 0.0, 0.35)
    poser_fin(p, montee(piece(SNK_S["chair_pression"], 0.4, 1.45), 0.3), 0.8, 0.3)
    poser_crete(p, fondu(piece(BLAKE["vie"], 0.0, 1.2), 1.0), 0.82, 0.5)
    coeur = filtre(piece(TAKUMI["coeur"], 3.0 + 2.0 * variante, 4.4 + 2.0 * variante), "lowpass", 1000)
    poser(p, fondu(coeur, 1.1), 0.82, 0.45)
    return p


def eirika_effroi(variante):
    """L'Effroi sanglant (actif, Nihilite) : chaque marque se change en terreur (des cordes qui grincent, un murmure
    deforme, le grave qui tombe)."""
    p = piste(2.6)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(BS["cordes_effroi"]), 0.8), 0.05, 0.55)
    poser(p, fondu(montee(piece(BS["murmure"], 0.1, 2.45), 0.05), 2.2), 0.1, 0.4)
    poser(p, fondu(montee(piece(BS["effroi_grave"], 0.25, 3.0), 0.05), 2.4), 0.05, 0.5)
    poser(p, fondu(piece(BS["sorciere"], 1.1 + 1.5 * variante, 3.2 + 1.5 * variante), 1.8), 0.4, 0.25)
    return p


def eirika_ult(variante):
    """L'Execution Atroce (ultime, Nihilite) : Eirika leve Bloody Rain (la lame qui chante sombre), un braam noir, et toutes
    les marques sont executees d'un coup (les impacts ont leur propre son, sur chaque adversaire)."""
    p = piste(3.2)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    lame = filtre(piece(EPEE["degaine"], 4.4, 4.9), "highpass", 1000)
    poser(p, fondu(montee(glisse(lame, 0.8, 0.7), 0.02), 0.5), 0.0, 0.35)
    poser(p, fondu(montee(piece(BS["braam_sombre"], 0.15, 3.2), 0.05), 2.8), 0.15, 0.55)
    poser_crete(p, fondu(piece(BS["coupe_sang2"], 0.0, 0.85), 0.8), 0.4, 0.55)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.2), 0.4, 0.4)
    poser(p, fondu(montee(piece(BS["murmure"], 0.3, 2.4), 0.1), 2.0), 0.5, 0.2)
    return p


def eirika_ult_impact(variante):
    """L'Execution frappe un adversaire marque (joue sur lui) : la lame qui tranche profond, le sang qui gicle."""
    p = piste(1.2)
    poser_crete(p, coupe(piece(BS["estoc"], 0.05, 0.4), 0.2), 0.03, 0.6)
    poser_crete(p, fondu(piece(BS["coupe_sang"], 0.0, 0.8), 0.6), 0.04, 0.55)
    sang(p, 0.06, 0.9, variante + 1)
    return p


def bs_aceree_coup(variante):
    """Defense Aceree : l'ennemi qui frappe saigne selon ses marques (joue sur lui) : une entaille, le sang."""
    p = piste(0.9)
    poser_crete(p, coupe(piece(BS["plaie"]), 0.2), 0.03, 0.55)
    sang(p, 0.05, 0.7, variante + 2)
    poser(p, note_la((-12, -9)[variante], d=0.6, coupure=300), 0.03, 0.1)
    return p


# Les Synergies (ultime de la paire ; le signal commun des ultimes passe en meme temps) --------------------------

def syn_kaze_netsu(variante):
    """Complementarite fraternelle (Netsu et Kaze) : la batte qui claque, la nuee qui s'envole avec elle."""
    p = piste(2.0)
    sceau_duo(p, "destruction", "chasse")
    batte(p, 0.1, 0.9, variante)
    poser(p, papillons(1.5, n=10, g=0.8), 0.1, 0.5)
    poussiere_rose(p, 0.12, 1.0, variante, d=1.4)
    return p


def syn_hannah_netsu(variante):
    """Invincibles ensemble (Netsu et Hannah) : le bouclier qui sonne, la nuee qui l'entoure, une lumiere d'or en la."""
    p = piste(2.0)
    sceau_duo(p, "destruction", "harmonie")
    bouclier(p, 0.1, 1.0, variante)
    poser(p, papillons(1.4, n=8, g=0.7), 0.1, 0.4)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 1.6), 294.0, 440.0), 0.1), 1.4), 0.12, 0.35)
    return p


def syn_eirika_netsu(variante):
    """Vision Emettrice (Netsu et Eirika) : la visee de Netsu (des bips en la mineur), et les marques de sang qui tombent
    sur tous les ennemis a 100 blocs."""
    p = piste(2.2)
    sceau_duo(p, "destruction", "nihilite")
    for k, st in enumerate((0, 3, 7)):
        ping = accorde(piece(VALO["ping_bas"], 0.0, 0.5), 370.0, 440.0 * 2 ** (st / 12))
        poser(p, fondu(ping, 0.3), 0.05 + 0.18 * k, 0.25)
    poser_crete(p, coupe(piece(BS["plaie"]), 0.2), 0.65, 0.5)
    sang(p, 0.7, 0.8, variante)
    poser(p, fondu(montee(piece(BS["braam_lent"], 1.0, 3.0), 0.1), 1.4), 0.6, 0.35)
    return p


def syn_hannah_kaze(variante):
    """Defense et Attaque (Kaze et Hannah) : la batte frappe le bouclier, l'absorption et la Force arrivent ensemble."""
    p = piste(2.0)
    sceau_duo(p, "chasse", "harmonie")
    batte(p, 0.1, 0.8, variante)
    bouclier(p, 0.11, 0.9, variante + 2)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 1.6), 294.0, 440.0), 0.1), 1.3), 0.15, 0.3)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.0), 0.3, 0.3)
    return p


def syn_eirika_kaze(variante):
    """Hemorragie Puissante (Kaze et Eirika) : la batte et la rapiere ensemble, le sang qui gicle, la Force qui monte."""
    p = piste(2.0)
    sceau_duo(p, "chasse", "nihilite")
    batte(p, 0.1, 0.8, variante)
    poser_crete(p, fondu(piece(BS["coupe_sang"], 0.0, 0.8), 0.7), 0.14, 0.5)
    sang(p, 0.18, 0.9, variante)
    poser_crete(p, fondu(piece(TAKUMI["feu_grondant"]), 1.2), 0.4, 0.3)
    return p


def syn_eirika_hannah(variante):
    """Defense Aceree (Hannah et Eirika) : le bouclier se herisse de sang (le metal qui sonne, des lames de sang qui
    sortent)."""
    p = piste(2.0)
    sceau_duo(p, "harmonie", "nihilite")
    bouclier(p, 0.08, 1.0, variante + 1)
    for k, t0 in enumerate((0.25, 0.38, 0.5)):
        poser_crete(p, coupe(piece(BS["estoc"], 0.05, 0.4), 0.15), t0, 0.4 - 0.05 * k)
    sang(p, 0.3, 0.7, variante)
    poser(p, note_la((-12, -9)[variante], d=1.0, coupure=300), 0.25, 0.12)
    return p


def bloody_snow():
    """Les sons de Bloody Snow, refaits selon la bible et cales sur les animations : Netsu, Kaze, Hannah, Eirika, leurs
    six Synergies et les Marques de Sang."""
    sons = {}
    table = (
        ("netsu_crawnatus", netsu_crawnatus, "interface", "destruction"),
        ("netsu_papillons", netsu_papillons, "actif", "destruction"),
        ("netsu_clone_coup", netsu_clone_coup, "passif", "destruction"),
        ("netsu_papillons_fin", netsu_papillons_fin, "actif", "destruction"),
        ("netsu_papillons_retour", netsu_papillons_retour, "actif", "destruction"),
        ("netsu_ailes", netsu_ailes, "actif", "destruction"), ("netsu_jetee", netsu_jetee, "actif", "destruction"),
        ("netsu_jetee_impact", netsu_jetee_impact, "passif", "destruction"),
        ("netsu_ult", netsu_ult, "ultime", "destruction"), ("netsu_ult_tp", netsu_ult_tp, "actif", "destruction"),
        ("kaze_homerun", kaze_homerun, "actif", "chasse"), ("kaze_powerhit", kaze_powerhit, "passif", "chasse"),
        ("kaze_prise", kaze_prise, "actif", "chasse"), ("kaze_risque", kaze_risque, "actif", "chasse"),
        ("kaze_ult", kaze_ult, "ultime", "chasse"), ("kaze_ult_impact", kaze_ult_impact, "ultime", "chasse"),
        ("hannah_resister", hannah_resister, "passif", "harmonie"),
        ("hannah_protection", hannah_protection, "actif", "harmonie"),
        ("hannah_protection_recu", hannah_protection_recu, "interface", "harmonie"),
        ("hannah_abnegation", hannah_abnegation, "actif", "harmonie"), ("hannah_ult", hannah_ult, "ultime", "harmonie"),
        ("eirika_rain", eirika_rain, "actif", "nihilite"), ("eirika_marque", eirika_marque, "passif", "nihilite"),
        ("eirika_absorption", eirika_absorption, "actif", "nihilite"), ("eirika_effroi", eirika_effroi, "actif", "nihilite"),
        ("eirika_ult", eirika_ult, "ultime", "nihilite"), ("eirika_ult_impact", eirika_ult_impact, "actif", "nihilite"),
        ("bs_aceree_coup", bs_aceree_coup, "passif", "nihilite"),
        ("syn_kaze_netsu", syn_kaze_netsu, "ultime", "destruction"), ("syn_hannah_netsu", syn_hannah_netsu, "ultime", "destruction"),
        ("syn_eirika_netsu", syn_eirika_netsu, "ultime", "nihilite"), ("syn_hannah_kaze", syn_hannah_kaze, "ultime", "chasse"),
        ("syn_eirika_kaze", syn_eirika_kaze, "ultime", "nihilite"), ("syn_eirika_hannah", syn_eirika_hannah, "ultime", "nihilite"))
    for v in range(2):
        for cle, recette, rang, voie in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, voie)
    return sons


# ============================================================ Yuki (Chasse ; solitaire de l'univers de Bloody Snow)
# Un ange aux ailes blanches rougies, dont le theme est le sang : la neige, la glace, le sang, le coeur, les ailes.

YUKI = {
    "neige_pas": f"{S18}/Alexander Fokshtein - Snow Steps/Snow Impact Stomp Hard.flac",              # 0 ; 0,8 ; 1,75 ; 2,8 s
    "boule_neige": f"{S18}/Soundrangers - Foley Elements Ice and Snow/snowball_impact_hard_13.flac",
    "gel_craque": f"{S18}/Soundrangers - Foley Elements Ice and Snow/ice_freeze_crack_04.flac",
    "givre_nappe": f"{S20}/David Dumais Audio - Ice & Frost Magic 1/Magic_Ambience_Ice05.flac",
    "plainte": f"{S26}/SoundBits - Vox Bestiae - Source Elements/CREAEthr_Ethereal Entity Grim Pain Long 4_SNDBTS_VB-SE.flac",
    "iceberg": f"{S17}/Mattia Cellotto - Glacier Ice/Iceberg,Designed,Impact,Crack,Shatter,Huge_08.flac",  # 0,1-2,6 ; crete 3,05 s
    "glacier": f"{S18}/Soundrangers - Foley Elements Ice and Snow/glacier_huge_shift_01.flac",
    "glace_magie": f"{S20}/David Dumais Audio - Ice & Frost Magic 1/Magic_Spells_Impact_Ice13.flac",
    "chair": f"{S19}/Sound Spark LLC – Gore/Attack_Gore_Flesh_Rip_01.flac",
}
BLEED_POULS = (0.0, 0.25, 0.5, 0.75)   # Yuki.BleedingSnow : un demi-coeur arrache tous les 5 ticks, quatre fois
BLEED_FIN = 1.0                        # la lame eclate en neige rouge et blanche (FIN = 20 ticks)


def aile_ange(p, t, g, variante, lent=1.0):
    """Un battement d'ailes d'ange dont la crete tombe a t : l'air que l'aile pousse, la toile des plumes, un froissement
    leger (plus clair et moins lourd que les ailes de dragon de Corrin)."""
    elan = filtre(filtre(vitesse(piece(AILES["battement"], depuis_crete=True), 1.1 * lent), "lowpass", 5000), "highpass", 250)
    poser_crete(p, coupe(elan, 0.3), t, 0.7 * g)
    poser_crete(p, coupe(vitesse(piece(AILES["toile"], depuis_crete=True), (0.85, 0.9)[variante] * lent), 0.2), t + 0.02, 0.55 * g)
    poser_crete(p, coupe(filtre(vitesse(piece(AILES["cuir"], depuis_crete=True), 1.25 * lent), "highpass", 900), 0.2), t, 0.35 * g)
    poser_crete(p, papillons(0.45, n=6, g=1.0, f0=24.0, clair=2600.0), t, 0.3 * g)


def coeur_yuki(p, t, g, variante, k=0):
    """Un battement de coeur (double), net, dont le premier coup tombe a t."""
    a = (2.0, 3.2, 4.4, 5.6, 6.8)[(k + 2 * variante) % 5]
    x = filtre(piece(TAKUMI["coeur"], a, a + 0.9), "lowpass", 1100)
    poser_crete(p, fondu(x, 0.8), t + 0.04, 0.9 * g)
    poser_crete(p, fondu(piece(SNK_S["sourd"], depuis_crete=True), 0.25), t, 0.35 * g)


def neige(p, t, g, variante, k=0):
    """Une bouffee de neige (un pas lourd dans la neige, la neige qui retombe)."""
    a = (0.0, 0.8, 1.75, 2.8)[(k + variante) % 4]
    poser_crete(p, fondu(piece(YUKI["neige_pas"], a, a + 0.5), 0.45), t, 0.6 * g)


def yuki_snow(variante):
    """Bleeding Snow (actif, Chasse) : l'epee arrache la vie de Yuki. Quatre pulsations (0 ; 0,25 ; 0,5 ; 0,75 s) : un
    battement de coeur, la chair qui se dechire, le sang qui gicle ; une aspiration qui monte tout du long ; a 1 s la lame
    eclate en neige rouge et blanche (la glace qui vole en eclats, une note en la, la neige qui retombe)."""
    p = piste(2.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.6)
    poser_fin(p, montee(piece(BS["souffle_spectre"], 1.95, 5.0), 0.5), BLEED_FIN, 0.45)
    poser_fin(p, montee(piece(TAKUMI["montee_inverse"], 6.0, 7.1), 0.4), BLEED_FIN, 0.4)
    for k, t in enumerate(BLEED_POULS):
        g = 0.8 + 0.07 * k
        coeur_yuki(p, t + 0.01, g, variante, k)
        poser_crete(p, coupe(piece(YUKI["chair"], 0.05, 0.95), 0.2), t + 0.03, 0.35 * g)
        poser_crete(p, coupe(vitesse(piece(BS["plaie"]), 1.0 + 0.05 * k), 0.15), t + 0.02, 0.35 * g)
        poser_crete(p, fondu(vitesse(piece(UNO["gelee"], 0.25, 1.05), 1.15), 0.3), t + 0.05, 0.3 * g)
    t = BLEED_FIN
    poser_crete(p, fondu(piece(WEISS["glace_eclats"]), 1.0), t, 0.75)
    poser_crete(p, fondu(piece(YUKI["glace_magie"], 0.1, 1.0), 0.9), t, 0.55)
    poser_crete(p, coupe(piece(YUKI["boule_neige"]), 0.2), t, 0.5)
    poser_crete(p, fondu(piece(BS["coupe_sang"], 0.0, 0.8), 0.6), t + 0.01, 0.4)
    poser(p, note_la((0, 7)[variante], d=1.0), t, 0.18)
    poser(p, fondu(piece(TAKUMI["eclats_verre"], 0.0 + 0.8 * variante, 1.2 + 0.8 * variante), 1.1), t + 0.05, 0.3)
    return p


def yuki_insatiable(variante):
    """Insatiable (passif) : le coup qui devait la tuer ; le coeur s'arrete sur un coup lourd, un silence, une inspiration
    a l'envers, puis le froid la retient a un demi-coeur (un eclat de givre, une note aigue qui tient)."""
    p = piste(2.4)
    coeur_yuki(p, 0.02, 1.1, variante, 3)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.7), 0.02, 0.45)
    poser_fin(p, montee(piece(BS["souffle_spectre"], 1.95, 5.0), 0.4), 0.85, 0.45)
    poser_crete(p, fondu(piece(WEISS["givre"]), 1.2), 0.9, 0.5)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 2.6 + 0.8 * variante), 527.0, 880.0), 1.4), 0.88, 0.25)
    poser(p, fondu(tourne(note_la(12, d=1.4, coupure=900), f=6.0, fond=0.5), 1.3), 0.88, 0.14)
    return p


def yuki_insaisissable(variante):
    """Insaisissable, le premier dash (actif, Chasse) : Yuki replie ses ailes sur elle et disparait dans la neige (un
    battement, un souffle a l'envers qui l'efface), puis file 4 blocs."""
    p = piste(1.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    aile_ange(p, 0.08, 0.9, variante)
    poser_fin(p, montee(piece(RUBY["fantome"], 0.4, 1.6)[::-1].copy(), 0.2), 0.3, 0.4)
    neige(p, 0.3, 0.8, variante)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.2, 1.3)[variante]), 0.12), 0.32, 0.4)
    poser(p, fondu(montee(filtre(piece(VALO["rafale"], 1.15, 1.8), "highpass", 500), 0.01), 0.45), 0.28, 0.35)
    return p


def yuki_insaisissable_dash(variante):
    """Un des dashs suivants, invisible : la neige qui file sous elle."""
    p = piste(0.8)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.25, 1.35)[variante]), 0.12), 0.04, 0.45)
    neige(p, 0.06, 0.7, variante, 1)
    poser(p, fondu(montee(filtre(piece(VALO["rafale"], 1.15, 1.7), "highpass", 700), 0.01), 0.4), 0.0, 0.3)
    return p


def yuki_insaisissable_fin(variante):
    """Yuki reapparait (le troisieme dash, un coup porte, ou les 5 s passees) : ses ailes se rouvrent, la neige retombe."""
    p = piste(1.2)
    aile_ange(p, 0.12, 0.8, variante)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 1.6 + 0.8 * variante, 2.8 + 0.8 * variante), 527.0, 440.0), 0.9), 0.1, 0.18)
    poser(p, note_la((7, 12)[variante], d=0.7), 0.12, 0.1)
    return p


def yuki_desesperee(variante):
    """Desesperee (actif, Chasse) : le desespoir de Yuki gagne tous les ennemis a 30 blocs (une plainte qui n'est pas
    humaine, un vent glace qui part d'elle, son coeur, le givre)."""
    p = piste(2.6)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(piece(YUKI["plainte"], 0.0, 1.6), 0.05), 1.5), 0.05, 0.45)
    poser(p, fondu(montee(glisse(piece(RUBY["tempete"], 20.0, 22.4), 1.0, 0.85), 0.15), 2.2), 0.1, 0.4)
    poser_crete(p, fondu(piece(WEISS["givre"]), 1.4), 0.3, 0.4)
    coeur_yuki(p, 0.05, 0.7, variante, 1)
    poser(p, fondu(montee(piece(BS["effroi_grave"], 0.25, 2.6), 0.1), 2.0), 0.2, 0.3)
    return p


def yuki_ult(variante):
    """Parfaite | Imparfaite (ultime, Chasse) : Yuki deploie ses ailes (deux grands battements), un accord clair en la
    majeur s'eleve puis sombre en la mineur (l'ange qui devient terrible), une tempete de neige monte et l'obscurite
    tombe sur toute la carte ; son coeur bat lent dessous."""
    p = piste(4.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    aile_ange(p, 0.15, 1.2, variante, lent=0.85)
    aile_ange(p, 0.55, 1.3, 1 - variante, lent=0.8)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 2.0), 294.0, 440.0), 0.2), 1.6), 0.2, 0.45)
    for k, st in enumerate((0, 4, 7, 12)):                    # la majeur qui monte
        poser(p, note_la(st, d=0.9), 0.25 + 0.12 * k, 0.12)
    for k, st in enumerate((12, 3, 0)):                       # puis la mineur qui retombe
        poser(p, note_la(st - 12, d=1.2, coupure=400), 1.2 + 0.18 * k, 0.12)
    poser(p, fondu(montee(piece(BS["braam_lent"], 0.6, 3.0), 0.2), 2.4), 1.1, 0.45)
    poser(p, fondu(montee(vent_long(3.0, 30.0 + 10.0 * variante), 0.6), 3.0), 0.8, 0.4)
    poser(p, fondu(montee(piece(YUKI["givre_nappe"], 3.0, 6.5), 0.5), 3.0), 0.9, 0.3)
    for k in range(3):
        coeur_yuki(p, 1.3 + 0.9 * k, 0.6, variante, k)
    return p


MONSTRE = 0.25         # Yuki.burst : l'onde avance de 2 blocs par tick ; une explosion tous les 10 blocs (0,25 s), jusqu'a 50


def yuki_burst(variante):
    """Monstre (le Burst) : les ailes de Yuki se gorgent de sang (la chair qui se dechire, le sang qui gicle) et une
    enorme explosion de neige et de glace part d'elle sur 50 blocs : le coup, puis cinq explosions qui s'eloignent
    (0,25 a 1,25 s), la glace qui se fend sur toute la plaine."""
    p = piste(4.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser_crete(p, coupe(piece(YUKI["chair"], 0.05, 0.95), 0.3), 0.02, 0.5)
    poser_crete(p, fondu(piece(BS["coupe_sang"], 0.0, 0.8), 0.7), 0.03, 0.5)
    poser_crete(p, fondu(piece(EPINE["boom"]), 2.0), 0.05, 0.8)
    poser_crete(p, fondu(piece(EPINE["sub"]), 1.8), 0.05, 0.6)
    poser_crete(p, fondu(piece(YUKI["iceberg"], 0.1, 2.6), 2.4), 0.1, 0.55)
    for k in range(5):
        t = MONSTRE * (k + 1)
        poser_crete(p, fondu(filtre(piece(EPINE["souffle"]), "lowpass", 5000 - 700 * k), 1.0), t, 0.45 - 0.07 * k)
        neige(p, t + 0.02, 0.6 - 0.08 * k, variante, k)
    poser(p, fondu(montee(piece(YUKI["glacier"], 6.0 + 2.0 * variante, 9.5 + 2.0 * variante), 0.3), 3.2), 0.4, 0.35)
    coeur_yuki(p, 1.6, 0.6, variante, 4)
    return p


def yuki():
    """Les sons de Yuki, refaits selon la bible (voie de la Chasse) et cales sur ses animations : Bleeding Snow (le meme
    calage que l'ancien son : quatre pulsations et l'eclat de la lame), Insatiable, Insaisissable (le premier dash, les
    suivants, la reapparition), Desesperee, Parfaite | Imparfaite et Monstre (le Burst)."""
    sons = {}
    table = (("yuki_snow", yuki_snow, "actif"), ("yuki_insatiable", yuki_insatiable, "passif"),
             ("yuki_insaisissable", yuki_insaisissable, "actif"), ("yuki_insaisissable_dash", yuki_insaisissable_dash, "passif"),
             ("yuki_insaisissable_fin", yuki_insaisissable_fin, "interface"), ("yuki_desesperee", yuki_desesperee, "actif"),
             ("yuki_ult", yuki_ult, "ultime"), ("yuki_burst", yuki_burst, "ultime"))
    for v in range(2):
        for cle, recette, rang in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, "chasse")
    return sons


# ============================================================ Earth Delta
# La Maison du triangle : bronze patine, terre et mutations. Kishi (Nihilite, la lumiere), Kura (Chasse, l'assassin et ses
# couteaux), Taka (Chasse, les armes invoquees), Hano (Nihilite, les tomes enchantes et l'arc Henkama).

ED = {
    "eclat_chime": f"{S19}/Airborne Sound - Crisis Accents/Impact,Sound Design,Hit,Chime,Resonant Hit,Chime Accent,Tinkle,Fast.flac",
    "insecte": f"{S26}/SoundBits - Vox Bestiae - Source Elements/CREAInsc_Insectoid Creature Tremble Attack Long 1_SNDBTS_VB-SE.flac",
    "zombie": f"{S23}/344 Audio - Flesh, Bones & Gore/Zombie Bite 04.flac",
    "terre_effondre": f"{S18}/Soundrangers - Foley Elements Rocks, Dirt And Stone/dirt_collapse_05.flac",
    "eboulis": f"{S23}/BluezoneCorp - Building Collapse/Bluezone_BC0275_building_collapse_debris_falling_rock_008.flac",
    "seisme": f"{S24}/BluezoneCorp - Alien Tripod/Bluezone_BC0292_alien_tripod_debris_rock_collapse_earthquake_rumble_large_005.flac",
    "eau_impact": f"{S20}/David Dumais Audio - Water Magic 1/Magic_Spells_Impact_Water_Low23.flac",
    "eau_sort": f"{S20}/David Dumais Audio - Water Magic 1/Magic_Spells_CastLong_Water_General05.flac",
    "eclaboussure": f"{S20}/Bluezone - Splash/Bluezone_BC0256_water_splash_008.flac",
    "acide": f"{S20}/Articulated Sounds - Magic Elements vol.2/CHEMICAL ACID Sizzle, Burn, Short 02.flac",
    "sortilege": f"{S17}/Articulated Sounds - Ghosts/GHOSTS Spell Hocus Pocus 2.LR.flac",
    "metal_fracas": f"{S17}/SoundBits - Just Impacts - Extension II/Metal_Hit_Crash_090.flac",
    "magma": f"{S20}/Olivier Girardot - Monster Sounds & Atmospheres/Fire Monster Vocals_6.flac",
}


def bronze(p, t, g, st=0, grave=False):
    """Le metal de la Maison, le bronze patine : un anneau de metal accorde en la (plus sourd que l'argent)."""
    x = filtre(accorde(piece(MARTH["anneau"], depuis_crete=True), 1610.0, 440.0 * 2 ** (st / 12) / (2 if grave else 1)), "lowpass", 2600)
    poser(p, fondu(x, 1.2), t, 0.25 * g)


# La licence ------------------------------------------------------------------------

def delta_mutation(variante):
    """Une mutation de plus (a chaque mort, entendue par le joueur seul) : la terre gronde, quelque chose change dans le
    corps (une chair qui se tend), le triangle de bronze sonne."""
    p = piste(1.8)
    poser(p, fondu(montee(piece(ED["seisme"], 0.15, 1.6), 0.2), 1.3), 0.0, 0.35)
    poser(p, fondu(montee(piece(SNK_S["chair_pression"], 1.2, 2.2), 0.1), 0.9), 0.1, 0.3)
    bronze(p, 0.45, 1.2, (0, 7)[variante])
    poser(p, note_la((0, 7)[variante] + 7, d=0.8), 0.6, 0.12)
    return p


def delta_explosion(variante):
    """L'Explosion de la mutation : un joueur tue fait sauter ceux de son equipe (joue sur chacun)."""
    p = piste(1.6)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.2), 0.03, 0.8)
    poser_crete(p, fondu(piece(ED["terre_effondre"], 0.2, 1.4), 1.0), 0.05, 0.4)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), 0.03, 0.4)
    return p


# Kishi (Nihilite) -------------------------------------------------------------------

def lumiere_la(debut, fin):
    """La lumiere de Kishi : un ton clair, accorde en la."""
    return accorde(piece(VALO["lumiere"], debut, fin), 294.0, 440.0)


def kishi_explosion(variante):
    """Explosion Aveuglante (passif) : le septieme coup encaisse par l'equipe donne un cone de lumiere a Kishi (une
    lumiere qui eclot au-dessus de sa tete, un tintement en la)."""
    p = piste(1.4)
    poser(p, fondu(montee(lumiere_la(0.0, 1.2), 0.04), 1.0), 0.0, 0.45)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 0.9), 0.08, 0.35)
    poser(p, note_la((12, 19)[variante], d=0.9), 0.06, 0.14)
    return p


def kishi_aveugle(variante):
    """L'eclair qui aveugle (joue sur l'ennemi : Explosion Aveuglante, Lumiere Etincelante) : un claquement de lumiere
    blanche, un tintement qui sonne."""
    p = piste(1.4)
    poser_crete(p, fondu(piece(ED["eclat_chime"], 0.0, 1.6), 1.2), 0.03, 0.6)
    poser_crete(p, coupe(filtre(piece(RUBY["souffle_air"]), "highpass", 1500), 0.15), 0.03, 0.4)
    poser_crete(p, coupe(piece(VALO["ping_clair"], 0.0, 0.8), 0.5), 0.04, 0.3)
    return p


def kishi_aura(variante):
    """Aura Lumineuse (actif, Nihilite) : l'allie choisi s'entoure de la lumiere de Kishi (une lumiere chaude qui monte en
    la majeur)."""
    p = piste(1.8)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(lumiere_la(0.0, 1.6), 0.2), 1.4), 0.0, 0.5)
    for k, st in enumerate((0, 4, 7)):
        poser(p, note_la(st, d=0.8), 0.15 + 0.12 * k, 0.12)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.6), 372.0, 440.0), 1.2), 0.1, 0.2)
    return p


def kishi_lumiere(variante):
    """Lumiere Etincelante (actif, Nihilite) : Kishi depense un cone ; la lumiere part de lui vers l'ennemi le plus proche
    (un trait clair qui file ; l'eclair qui l'aveugle a son son, sur lui)."""
    p = piste(1.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_fin(p, montee(lumiere_la(0.3, 0.9), 0.1), 0.2, 0.4)
    poser(p, fondu(montee(filtre(piece(VALO["scifi"], 0.3, 1.0), "highpass", 1200), 0.02), 0.6), 0.15, 0.45)
    poser(p, note_la((7, 12)[variante], d=0.6), 0.2, 0.12)
    return p


def kishi_ult(variante):
    """Paradis blanc (ultime, Nihilite) : la lumiere eclot autour de Kishi (un grand flash blanc, une nappe claire), et dix
    cones s'allument un a un au-dessus de lui (dix tintements qui montent en la majeur)."""
    p = piste(3.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(ED["eclat_chime"], 0.0, 2.2), 1.8), 0.04, 0.6)
    poser(p, fondu(montee(lumiere_la(0.0, 2.8), 0.1), 2.6), 0.0, 0.5)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 3.6 + 0.8 * variante), 527.0, 440.0), 2.6), 0.1, 0.3)
    for k in range(10):
        st = (0, 4, 7, 12, 16, 19, 24, 19, 24, 28)[k]
        poser(p, note_la(st - 12, d=0.7), 0.3 + 0.13 * k, 0.1)
    return p


# Kura (Chasse) ----------------------------------------------------------------------

def kura_assassin(variante):
    """La Voie de l'assassin (actif, Chasse) : Kura se defait en fumee et reapparait dans le dos de l'adversaire (deux
    bouffees, le couteau qui sort de sa gaine)."""
    p = piste(1.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(BS["teleport"]), 0.7), 0.08, 0.5)
    poser_crete(p, coupe(filtre(piece(RUBY["souffle_air"]), "highpass", 600), 0.2), 0.04, 0.35)
    poser_crete(p, fondu(filtre(piece(EPEE["degaine"], 4.4, 4.9), "highpass", 1500), 0.4), 0.16, 0.3)
    return p


def kura_ruee(variante):
    """La Ruee Mortelle (actif, Chasse) : un dash de 5 blocs en 0,25 s, le couteau en avant."""
    p = piste(1.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.15, 1.25)[variante]), 0.12), 0.05, 0.5)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.15, 1.8), 0.01), 0.4), 0.0, 0.45)
    poser(p, fondu(filtre(piece(VALO["lame_glisse"], 0.35, 0.9), "highpass", 1500), 0.35), 0.03, 0.3)
    return p


def kura_ruee_impact(variante):
    """L'adversaire percute par la Ruee (joue sur lui) : le couteau qui entre."""
    p = piste(0.8)
    poser_crete(p, coupe(piece(VALO["poignard"], (0.0, 1.15)[variante], (0.5, 1.6)[variante]), 0.2), 0.03, 0.75)
    poser_crete(p, fondu(piece(RUBY["chair"], 0.0, 0.5), 0.4), 0.035, 0.4)
    return p


def kura_meurtre(variante):
    """Meurtre Parfait : la cible est choisie (un feulement sourd, un coeur, une note grave qui tient)."""
    p = piste(1.6)
    poser(p, fondu(filtre(vitesse(piece(BLAKE["feulement"]), 0.8), "lowpass", 2500), 1.2), 0.0, 0.45)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 2.0 + 1.2 * variante, 3.0 + 1.2 * variante), "lowpass", 1000), 0.8), 0.15, 0.5)
    poser(p, note_la(-12, d=1.2, coupure=300), 0.1, 0.12)
    return p


def kura_recompense(variante):
    """Recompense meritee : la cible de la prime est abattue (des pieces, un tintement sombre, la Force)."""
    p = piste(1.6)
    for k in range(3):
        poser_crete(p, coupe(vitesse(piece(VALO["piece"]), 1.0 + 0.08 * k), 0.3), 0.05 + 0.12 * k, 0.4)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 1.6 + 0.8 * variante, 2.8 + 0.8 * variante), 527.0, 440.0 * 2 ** (-5 / 12)), 1.0), 0.1, 0.25)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), 0.42, 0.35)
    return p


KURA_CHUTE = 0.4       # Pluie de Couteaux : les douze couteaux tombent 8 ticks avant de frapper


def kura_ult(variante):
    """La Pluie de Couteaux (ultime, Chasse) : Kura leve la main et douze couteaux apparaissent au-dessus de l'adversaire
    (douze lames qui sortent et chantent, en eventail)."""
    p = piste(1.8)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(VALO["lames_eventail"]), 1.2), 0.1, 0.55)
    lame = filtre(piece(VALO["lame_glisse"], 0.35, 0.9), "highpass", 1500)
    for k in range(6):
        poser_crete(p, coupe(vitesse(lame, 1.2 + 0.07 * k + 0.03 * variante), 0.1), 0.03 + 0.04 * k, 0.25)
    return p


def kura_ult_pluie(variante):
    """La pluie elle-meme (jouee sur l'adversaire) : les couteaux sifflent en tombant (0,4 s) et le criblent d'un coup."""
    p = piste(1.4)
    chute = glisse(filtre(piece(RUBY["sifflement"], 0.1, 0.8), "highpass", 1200), 1.25, 0.85)
    poser_fin(p, montee(chute, 0.1), KURA_CHUTE, 0.45)
    for k in range(4):
        poser_crete(p, coupe(piece(VALO["poignard"], (0.0, 1.15, 2.3, 1.15)[k], (0.5, 1.6, 2.8, 1.6)[k]), 0.15), KURA_CHUTE + 0.02 * k, 0.45 - 0.05 * k)
    poser_crete(p, fondu(piece(BS["coupe_sang"], 0.0, 0.8), 0.6), KURA_CHUTE + 0.02, 0.45)
    poser_crete(p, fondu(piece(SNK_S["sourd"], depuis_crete=True), 0.4), KURA_CHUTE, 0.4)
    return p


# Taka (Chasse) ----------------------------------------------------------------------

def taka_apparait(p, t, g, variante):
    """Une arme invoquee prend forme : un souffle qui s'enroule, le metal qui sonne en la."""
    poser_fin(p, montee(filtre(piece(TAKUMI["verre_inverse"], 1.8, 3.0), "lowpass", 5000), 0.2), t, 0.25 * g)
    poser_crete(p, fondu(piece(EPEE["frappe_metal"], 0.3, 2.9), 1.2), t + 0.02, 0.45 * g)
    bronze(p, t, g, (0, 7)[variante])


def taka_sword(variante):
    """L'Epee Flottante (actif, Chasse) : une epee apparait et se plante dans le sol devant Taka (l'acier sur la pierre,
    la lame qui vibre)."""
    p = piste(1.6)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    taka_apparait(p, 0.12, 0.8, variante)
    poser_crete(p, fondu(piece(MARTH["acier_pierre"]), 0.8), 0.16, 0.6)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.0, 0.5), 0.2), 0.17, 0.35)
    poser(p, fondu(tourne(note_la(12, d=0.8, coupure=800), f=24.0, fond=0.3), 0.8), 0.17, 0.15)
    return p


def taka_spear(variante):
    """La Lance Volante (actif, Chasse) : une lance apparait a l'horizontale et part dans son va-et-vient (un elan d'air)."""
    p = piste(1.5)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    taka_apparait(p, 0.12, 0.8, variante)
    poser(p, fondu(montee(glisse(piece(VALO["rafale"], 1.0, 2.0), 1.0, 0.9), 0.1), 1.0), 0.15, 0.4)
    poser_crete(p, fondu(piece(EPEE["jet"]), 0.8), 0.2, 0.4)
    return p


def taka_axe(variante):
    """La Hache Tournoyante (actif, Chasse) : une hache apparait et se met a tourner autour de Taka (un vrombissement qui
    part)."""
    p = piste(1.8)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    taka_apparait(p, 0.12, 0.8, variante)
    vrombit = tourne(boucle(filtre(piece(RUBY["faux_longue"]), "highpass", 250), 1.6, 0.1), f=4.0, fond=0.2)
    poser(p, fondu(montee(vrombit, 0.15), 1.5), 0.15, 0.4)
    return p


def taka_ult_arme(variante):
    """Une arme de la Multi-Invocation tombe la ou elle est invoquee (jouee sur place) : elle se fiche dans la terre."""
    p = piste(1.2)
    poser_crete(p, coupe(piece(MARTH["acier_pierre"]), 0.5), 0.05, 0.6)
    poser_crete(p, coupe(piece(EPEE["pierres"], 0.0, 0.5), 0.2), 0.06, 0.35)
    bronze(p, 0.05, 0.8, (7, 12)[variante])
    return p


def taka_epee_frappe(variante):
    """L'Epee Flottante jaillit du sol sur l'adversaire qui s'approche (jouee sur elle) : la terre qui s'ouvre, la lame
    qui monte (0,15 s) et s'abat (0,3 s), puis se replante (0,6 s)."""
    p = piste(1.2)
    poser_crete(p, coupe(piece(EPEE["graviers"], 0.0, 0.6), 0.2), 0.02, 0.5)
    poser_crete(p, fondu(filtre(piece(EPEE["degaine"], 4.4, 4.9), "highpass", 1200), 0.35), 0.12, 0.35)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.1, 1.0)[variante]), 0.12), 0.28, 0.6)
    poser_crete(p, coupe(piece(VALO["poignard"], 0.0, 0.5), 0.15), 0.3, 0.35)
    poser_crete(p, coupe(piece(MARTH["acier_pierre"]), 0.3), 0.6, 0.4)
    return p


def taka_coup(variante):
    """La Lance Volante ou la Hache Tournoyante touche (jouee sur l'adversaire) : la lame qui frappe."""
    p = piste(0.8)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.15, 1.0)[variante]), 0.1), 0.02, 0.5)
    poser_crete(p, coupe(piece(VALO["poignard"], (0.0, 1.15)[variante], (0.5, 1.6)[variante]), 0.15), 0.04, 0.55)
    return p


def taka_heurt(variante):
    """L'adversaire frappe une arme invoquee : le metal qui encaisse."""
    p = piste(0.8)
    poser_crete(p, coupe(piece(BS["parade"]), 0.2), 0.02, 0.6)
    bronze(p, 0.02, 0.6, (12, 7)[variante])
    return p


def taka_brise(variante):
    """Une arme invoquee se brise (ses coups encaisses, ou sa minute passee) : le metal qui casse et retombe."""
    p = piste(1.2)
    poser_crete(p, fondu(piece(ED["metal_fracas"], 0.2, 1.1), 0.9), 0.04, 0.6)
    poser_crete(p, fondu(piece(EPINE["eclats_metal"]), 0.9), 0.05, 0.35)
    poser(p, fondu(glisse(note_la(7, d=0.8), 1.0, 0.85), 0.6), 0.04, 0.1)
    return p


TAKA_VOL = 0.5         # Multi-Arme : les armes filent 10 ticks jusqu'a l'adversaire


def taka_multiarme(variante):
    """La Multi-Arme (clic droit avec l'arme) : Taka fend l'air et toutes ses armes invoquees partent sur l'adversaire (un
    froissement de metal qui file)."""
    p = piste(1.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux_longue"]), (0.95, 1.05)[variante]), 0.15), 0.08, 0.55)
    poser(p, fondu(montee(piece(EPINE["cliquetis"], 0.0, 1.0), 0.05), TAKA_VOL + 0.2), 0.05, 0.4)
    poser(p, fondu(montee(filtre(piece(VALO["rafale"], 1.0, 1.8), "highpass", 500), 0.05), TAKA_VOL + 0.1), 0.05, 0.4)
    return p


def taka_multiarme_impact(variante):
    """Les armes de la Multi-Arme arrivent sur l'adversaire (jouee sur lui) : plusieurs lames d'un coup."""
    p = piste(1.0)
    for k in range(3):
        poser_crete(p, coupe(piece(VALO["poignard"], (0.0, 1.15, 2.3)[k], (0.5, 1.6, 2.8)[k]), 0.15), 0.03 + 0.03 * k, 0.5 - 0.08 * k)
    poser_crete(p, fondu(piece(EPINE["eclats_metal"]), 0.6), 0.05, 0.3)
    return p


def taka_ult(variante):
    """La Multi-Invocation (ultime, Chasse) : l'enclume qui frappe, la forge qui s'emballe, et dix armes qui sonnent tout
    autour a 50 blocs (dix anneaux de bronze qui montent)."""
    p = piste(3.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(YANG["enclume_cine"]), 1.6), 0.06, 0.7)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 0.06, 0.45)
    poser(p, fondu(montee(piece(EPINE["cliquetis"], 0.0, 2.4), 0.1), 2.2), 0.2, 0.35)
    for k in range(10):
        bronze(p, 0.3 + 0.16 * k, 0.6, (0, 4, 7, 12, 7, 12, 16, 19, 12, 24)[k] - 12)
    return p


# Hano (Nihilite) --------------------------------------------------------------------

def tome(p, variante, g=1.0):
    """Hano ouvre un tome : la couverture, les pages qui s'ecartent, l'enchantement qui scintille (un accord en mi)."""
    poser_crete(p, fondu(piece(BYLETH["page_glacee"]), 0.5), 0.04, 0.6 * g)
    poser_crete(p, fondu(piece(BYLETH["feuillette"], 0.3 + 0.2 * variante, 0.9 + 0.2 * variante), 0.5), 0.1, 0.4 * g)
    poser(p, fondu(montee(piece(TAKUMI["scintillement"], 0.5, 1.6), 0.1), 0.9), 0.05, 0.25 * g)
    poser(p, note_la((7, 19)[variante], d=0.7), 0.12, 0.1 * g)


T0 = 0.2               # l'effet d'un tome part 0,2 s apres l'ouverture


def tome_aqua(variante):
    """Prison Aquatique : l'eau jaillit et se referme en cage sur l'adversaire."""
    p = piste(1.8)
    tome(p, variante)
    poser_crete(p, fondu(piece(ED["eau_impact"], 0.0, 1.2), 1.0), T0, 0.6)
    poser(p, fondu(montee(piece(ED["eau_sort"], 0.1, 1.6), 0.05), 1.4), T0, 0.45)
    poser_crete(p, fondu(piece(DUO["plongee"]), 1.0), T0 + 0.1, 0.35)
    return p


def tome_bete(variante, araignees):
    """Arachnophobie et Apocalypse Now : trois araignees (ou trois Husks) sortent de terre et chargent."""
    p = piste(2.0)
    tome(p, variante)
    poser_crete(p, fondu(piece(ED["terre_effondre"], 0.2, 1.2), 0.8), T0, 0.45)
    if araignees:
        poser(p, fondu(montee(piece(ED["insecte"], 0.0, 1.8), 0.05), 1.6), T0, 0.55)
    else:
        poser_crete(p, fondu(piece(ED["zombie"], 0.3, 0.8), 0.5), T0 + 0.2, 0.5)
        poser(p, fondu(montee(vitesse(piece(SNK_S["grognement"], 0.2, 1.2), 1.15), 0.1), 1.0), T0 + 0.1, 0.5)
    return p


def tome_arme(variante, fleches):
    """Explosion Desarmante et Explosion d'Epines, armees : le tome se ferme sur une menace (une meche qui siffle sourd,
    des pointes qui se dressent)."""
    p = piste(1.5)
    tome(p, variante)
    poser(p, fondu(montee(piece(ED["acide"], 0.1, 1.2), 0.2), 1.0), T0, 0.3)
    if fleches:
        for k in range(3):
            poser_crete(p, coupe(piece(VALO["loquet"]), 0.08), T0 + 0.15 + 0.08 * k, 0.25)
    else:
        poser_crete(p, coupe(piece(EPEE["cotte"]), 0.15), T0 + 0.2, 0.35)
    return p


def tome_channeling(variante):
    """Paratonnerre : la foudre tombe sur Hano (le tonnerre est celui de l'eclair de Minecraft) et ouvre une zone
    electrique de 5 blocs (son bourdon a son propre son, celui de la traînee de Remi)."""
    p = piste(1.6)
    tome(p, variante)
    poser_crete(p, eclair_sec(variante, 0.2), T0, 0.6)
    poser_crete(p, fondu(piece(VALO["elec_souffle"]), 1.0), T0 + 0.05, 0.5)
    return p


def tome_depth(variante):
    """Patinoire Aqueuse : une nappe d'eau de 10x10 monte autour de Hano."""
    p = piste(2.0)
    tome(p, variante)
    poser(p, fondu(montee(piece(ED["eau_sort"], 0.1, 2.0), 0.1), 1.7), T0, 0.55)
    poser_crete(p, fondu(piece(ED["eclaboussure"], 0.0, 1.6), 1.3), T0 + 0.1, 0.45)
    return p


def tome_efficiency(variante):
    """Effondrement Terrestre : la terre s'ouvre sous l'adversaire, un trou de 10 blocs."""
    p = piste(2.2)
    tome(p, variante)
    poser_crete(p, fondu(piece(ED["terre_effondre"], 0.2, 2.4), 1.8), T0 + 0.05, 0.6)
    poser(p, fondu(piece(ED["eboulis"], 0.8, 3.0), 1.8), T0 + 0.15, 0.4)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), T0, 0.4)
    return p


def tome_feather(variante):
    """Envolee Celeste : Hano et l'adversaire sont projetes a 10 blocs (un grand souffle qui monte)."""
    p = piste(1.8)
    tome(p, variante)
    poser_crete(p, fondu(piece(RUBY["souffle_air"]), 0.9), T0, 0.6)
    poser(p, fondu(montee(glisse(piece(VALO["rafale"], 0.9, 2.3), 0.9, 1.3), 0.05), 1.3), T0, 0.5)
    return p


def tome_fire_aspect(variante):
    """Magma Torture : une bulle de lave se referme sur l'adversaire (la lave qui gronde et bouillonne)."""
    p = piste(2.0)
    tome(p, variante)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.2), T0 + 0.05, 0.5)
    poser(p, fondu(montee(filtre(piece(ED["magma"], 2.0, 4.0), "lowpass", 3000), 0.2), 1.6), T0, 0.45)
    poser(p, fondu(montee(vitesse(piece(UNO["pasteque"], 0.1, 2.0), 0.7), 0.1), 1.5), T0 + 0.1, 0.35)
    return p


def tome_fire_protection(variante):
    """Armure d'Hades : des flammes s'enroulent autour de Hano pour dix secondes."""
    p = piste(1.8)
    tome(p, variante)
    poser_crete(p, fondu(piece(TAKUMI["feu_volute"]), 1.2), T0 + 0.1, 0.55)
    poser(p, fondu(tourne(montee(piece(YANG["vent_feu"], 0.3, 1.8), 0.2), f=2.5, fond=0.5), 1.4), T0, 0.4)
    return p


def tome_flame(variante):
    """Feu du ciel : une zone de feu de 5x5 s'embrase sous l'adversaire."""
    p = piste(1.8)
    tome(p, variante)
    poser_crete(p, fondu(piece(TAKUMI["gerbe_feu"]), 1.4), T0 + 0.1, 0.6)
    poser(p, fondu(montee(piece(TAKUMI["braises"], 3.0 + 4.0 * variante, 4.6 + 4.0 * variante), 0.2), 1.3), T0 + 0.2, 0.35)
    return p


def tome_lance(variante):
    """Empalement et Javelot Desarmant : Hano jette une lance (le bras, la lance qui fend l'air)."""
    p = piste(1.4)
    tome(p, variante, 0.8)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux_longue"]), (1.05, 1.15)[variante]), 0.15), T0 + 0.05, 0.55)
    poser_crete(p, fondu(piece(EPEE["jet"]), 0.8), T0 + 0.08, 0.5)
    return p


def tome_knockback(variante):
    """Projection : un souffle invisible projette l'adversaire a 10 blocs."""
    p = piste(1.6)
    tome(p, variante)
    poser_crete(p, fondu(piece(WEISS["poussee"]), 1.0), T0, 0.6)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 1.0), T0 + 0.02, 0.45)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.5), T0, 0.35)
    return p


def tome_loyalty(variante):
    """Lance Affaiblissante : le trident file 10 blocs et revient a Hano (2 s, il siffle en tournant)."""
    p = piste(2.4)
    tome(p, variante, 0.7)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux_longue"]), 1.05), 0.15), T0, 0.5)
    moulinet = tourne(boucle(filtre(piece(VALO["lame_glisse"], 0.3, 0.9), "highpass", 600), 2.1, 0.1), f=3.0, fond=0.2)
    loin = np.concatenate([np.linspace(1, 0.3, n_(1.0)), np.linspace(0.3, 1, len(moulinet) - n_(1.0))])
    poser(p, fondu(montee(moulinet * loin, 0.05), 2.0), T0, 0.4)
    return p


def tome_luck(variante):
    """Comptons sur la chance ! : une piece lancee, puis cinq fleches en eventail aux effets tires au sort."""
    p = piste(1.6)
    tome(p, variante, 0.7)
    poser_crete(p, coupe(piece(VALO["piece"]), 0.25), T0, 0.35)
    for k in range(5):
        poser_crete(p, coupe(vitesse(piece(TAKUMI["tir_arc"], depuis_crete=True), 1.0 + 0.05 * k), 0.25), T0 + 0.25 + 0.04 * k, 0.4 - 0.04 * k)
    return p


def tome_lure(variante):
    """Clone : un leurre de Hano se detache d'elle (un souffle fantome)."""
    p = piste(1.6)
    tome(p, variante)
    poser_crete(p, fondu(piece(RUBY["fantome"], 0.4, 1.6), 1.1), T0 + 0.2, 0.55)
    poser(p, fondu(piece(ED["sortilege"], 0.35, 1.8), 1.3), T0, 0.3)
    return p


def tome_protection(variante):
    """Desarmez les soldats : le casque et les bottes de l'adversaire sautent (le metal qui tombe)."""
    p = piste(1.6)
    tome(p, variante)
    poser_crete(p, coupe(piece(BS["plaque"]), 0.25), T0 + 0.05, 0.55)
    poser_crete(p, coupe(piece(EPEE["cotte"]), 0.2), T0 + 0.15, 0.45)
    poser_crete(p, fondu(piece(EPEE["maillons"], 0.0, 0.8), 0.7), T0 + 0.3, 0.35)
    return p


def tome_respiration(variante):
    """Concentration Ultime : Hano s'immobilise et se concentre dix secondes (un souffle long, un bourdon sombre qui monte ;
    la fin a son propre son)."""
    p = piste(3.2)
    tome(p, variante)
    poser(p, fondu(montee(piece(BS["souffle_spectre"], 1.95, 5.0), 0.4), 2.6), T0, 0.35)
    poser(p, fondu(montee(piece(TAKUMI["tension"], 0.5, 3.4), 0.8), 2.8), T0, 0.35)
    return p


def tome_riptide(variante):
    """Dash Poison : un dash de 10 blocs dans un sillage visqueux."""
    p = piste(1.4)
    tome(p, variante, 0.7)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.1, 1.9), 0.01), 0.5), T0, 0.5)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.2), 0.12), T0 + 0.02, 0.4)
    poser(p, fondu(vitesse(piece(UNO["gelee"], 0.25, 1.05), 1.1), 0.6), T0 + 0.05, 0.4)
    poser(p, fondu(piece(ED["acide"], 0.1, 1.0), 0.8), T0 + 0.1, 0.25)
    return p


def tome_silk(variante):
    """Vol Merite : Hano copie une capacite de l'adversaire (une aspiration, une page qui se grave)."""
    p = piste(1.6)
    tome(p, variante)
    poser_fin(p, montee(piece(TAKUMI["verre_inverse"], 0.6, 2.4), 0.3), T0 + 0.45, 0.4)
    poser_crete(p, fondu(piece(BLAKE["energie_sombre"], 0.0, 0.75), 0.7), T0 + 0.45, 0.45)
    poser_crete(p, fondu(piece(BYLETH["pages_lentes"], 1.8, 2.8), 0.6), T0 + 0.5, 0.35)
    return p


def tome_sweeping(variante):
    """Triple Slash : trois coupures devant Hano, qui laissent le Wither."""
    p = piste(1.6)
    tome(p, variante, 0.7)
    for k in range(3):
        poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.05 + 0.08 * k), 0.12), T0 + 0.1 * k, 0.5)
    poser(p, fondu(montee(piece(WEISS["sombre"], 0.05, 1.2), 0.1), 1.0), T0 + 0.2, 0.35)
    return p


def tome_unbreaking(variante):
    """Brise Glace : l'adversaire se fend comme de la glace (il prend le double des degats)."""
    p = piste(1.6)
    tome(p, variante)
    poser_crete(p, fondu(piece(YUKI["gel_craque"], 0.1, 1.0), 0.9), T0 + 0.05, 0.55)
    poser_crete(p, fondu(piece(WEISS["glace_eclats"]), 0.9), T0 + 0.15, 0.45)
    return p


def hano_concentration_fin(variante):
    """La Concentration Ultime eclate au bout de dix secondes : le Wither II tombe sur tous les adversaires a 30 blocs."""
    p = piste(2.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.6)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.6), 0.04, 0.55)
    poser(p, fondu(montee(piece(WEISS["sombre"], 0.05, 2.2), 0.05), 2.0), 0.02, 0.5)
    poser(p, fondu(montee(piece(BS["effroi_grave"], 0.25, 2.2), 0.05), 1.8), 0.04, 0.35)
    return p


def hano_explosion_desarmante(variante):
    """L'Explosion Desarmante se declenche (au coup recu) : l'explosion, les plastrons qui sautent."""
    p = piste(1.6)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.2), 0.03, 0.75)
    poser_crete(p, coupe(piece(BS["plaque"]), 0.25), 0.15, 0.45)
    poser_crete(p, fondu(piece(EPEE["maillons"], 0.0, 0.8), 0.7), 0.25, 0.3)
    return p


def hano_explosion_epines(variante):
    """L'Explosion d'Epines se declenche (au coup recu) : seize fleches partent d'elle en etoile."""
    p = piste(1.4)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 1.0), 0.03, 0.5)
    for k in range(8):
        poser_crete(p, coupe(vitesse(piece(TAKUMI["tir_arc"], depuis_crete=True), 0.95 + 0.04 * k), 0.2), 0.03 + 0.015 * k, 0.3)
    return p


def hano_immortalite(variante):
    """Immortalite (le tome a usage unique) : le coup fatal lui rend toute sa vie (une lumiere qui eclot, une harpe qui
    monte, le tome qui se consume)."""
    p = piste(2.2)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.4), 0.08, 0.55)
    poser(p, fondu(accorde(piece(RUBY["harpe"], 0.05, 1.8), 372.0, 440.0), 1.5), 0.05, 0.35)
    poser(p, fondu(accorde(piece(RUBY["cloches"], 0.8 + 0.8 * variante, 2.6 + 0.8 * variante), 527.0, 440.0), 1.5), 0.1, 0.25)
    coeur_yuki(p, 0.0, 0.7, variante, 2)
    return p


def hano_tome_brule(variante):
    """Un tome a usage unique se consume : la page qui brule, un souffle de cendres."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(BYLETH["page_papier"]), 0.5), 0.03, 0.45)
    poser(p, fondu(piece(YANG["gresille"], 0.0, 0.8), 0.7), 0.05, 0.3)
    return p


def hano_lance_impact(variante):
    """Une lance de Hano touche (Empalement, Javelot Desarmant, Lance Affaiblissante) : le fer qui entre."""
    p = piste(0.8)
    poser_crete(p, coupe(piece(VALO["poignard"], (0.0, 1.15)[variante], (0.5, 1.6)[variante]), 0.2), 0.03, 0.7)
    poser_crete(p, coupe(piece(BLAKE["bois"], 0.0 + 0.6 * variante, 0.35 + 0.6 * variante), 0.2), 0.035, 0.4)
    return p


def hano_fleche_feu(variante):
    """Une fleche de Henkama enchantee Flame touche le sol : une explosion de feu."""
    p = piste(1.4)
    poser_crete(p, fondu(piece(TAKUMI["allumage"]), 1.2), 0.04, 0.55)
    poser_crete(p, fondu(piece(EPINE["explosion"]), 1.0), 0.03, 0.55)
    return p


def hano_ult(variante):
    """Maitresse de la Connaissance (ultime, Nihilite) : cinq tomes apparaissent autour de Hano (une pile de livres qui
    s'ouvrent ensemble, les pages qui volent, cinq enchantements qui scintillent en montant)."""
    p = piste(3.0)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(BYLETH["livres_tombent"], depuis_crete=True), 1.2), 0.15, 0.55)
    poser(p, fondu(montee(piece(BYLETH["feuillette"], 0.2, 1.4), 0.05), 1.2), 0.1, 0.45)
    poser(p, fondu(montee(piece(ED["sortilege"], 0.35, 3.0), 0.2), 2.4), 0.1, 0.4)
    for k, st in enumerate((0, 3, 7, 10, 12)):
        poser(p, note_la(st + 7, d=0.9), 0.35 + 0.18 * k, 0.12)
    return p


ED_TOMES = {
    "aqua_affinity": tome_aqua, "bane_of_arthropods": lambda v: tome_bete(v, True), "smite": lambda v: tome_bete(v, False),
    "blast_protection": lambda v: tome_arme(v, False), "projectile_protection": lambda v: tome_arme(v, True),
    "channeling": tome_channeling, "depth_strider": tome_depth, "efficiency": tome_efficiency, "feather_falling": tome_feather,
    "fire_aspect": tome_fire_aspect, "fire_protection": tome_fire_protection, "flame": tome_flame, "impaling": tome_lance,
    "sharpness": tome_lance, "knockback": tome_knockback, "loyalty": tome_loyalty, "luck_of_the_sea": tome_luck,
    "lure": tome_lure, "protection": tome_protection, "respiration": tome_respiration, "riptide": tome_riptide,
    "silk_touch": tome_silk, "sweeping_edge": tome_sweeping, "unbreaking": tome_unbreaking,
}


def earth_delta():
    """Les sons d'Earth Delta, refaits selon la bible et cales sur les animations : la licence (la mutation, l'Explosion),
    Kishi, Kura, Taka et Hano (un son par tome actif, les declenchements, l'arc Henkama)."""
    sons = {}
    table = [
        ("delta_mutation", delta_mutation, "interface", "destruction"), ("delta_explosion", delta_explosion, "passif", "destruction"),
        ("kishi_explosion", kishi_explosion, "passif", "nihilite"), ("kishi_aveugle", kishi_aveugle, "passif", "nihilite"),
        ("kishi_aura", kishi_aura, "actif", "nihilite"), ("kishi_lumiere", kishi_lumiere, "actif", "nihilite"),
        ("kishi_ult", kishi_ult, "ultime", "nihilite"),
        ("kura_assassin", kura_assassin, "actif", "chasse"), ("kura_ruee", kura_ruee, "actif", "chasse"),
        ("kura_ruee_impact", kura_ruee_impact, "passif", "chasse"), ("kura_meurtre", kura_meurtre, "actif", "chasse"),
        ("kura_recompense", kura_recompense, "passif", "chasse"), ("kura_ult", kura_ult, "ultime", "chasse"),
        ("kura_ult_pluie", kura_ult_pluie, "ultime", "chasse"),
        ("taka_sword", taka_sword, "actif", "chasse"), ("taka_spear", taka_spear, "actif", "chasse"),
        ("taka_axe", taka_axe, "actif", "chasse"), ("taka_ult_arme", taka_ult_arme, "passif", "chasse"),
        ("taka_epee_frappe", taka_epee_frappe, "passif", "chasse"), ("taka_coup", taka_coup, "passif", "chasse"),
        ("taka_heurt", taka_heurt, "interface", "chasse"), ("taka_brise", taka_brise, "passif", "chasse"),
        ("taka_multiarme", taka_multiarme, "actif", "chasse"), ("taka_multiarme_impact", taka_multiarme_impact, "passif", "chasse"),
        ("taka_ult", taka_ult, "ultime", "chasse"),
        ("hano_concentration_fin", hano_concentration_fin, "actif", "nihilite"),
        ("hano_explosion_desarmante", hano_explosion_desarmante, "actif", "nihilite"),
        ("hano_explosion_epines", hano_explosion_epines, "actif", "nihilite"),
        ("hano_immortalite", hano_immortalite, "passif", "nihilite"), ("hano_tome_brule", hano_tome_brule, "interface", "nihilite"),
        ("hano_lance_impact", hano_lance_impact, "passif", "nihilite"), ("hano_fleche_feu", hano_fleche_feu, "passif", "nihilite"),
        ("hano_ult", hano_ult, "ultime", "nihilite"),
    ]
    for tid, recette in ED_TOMES.items():
        table.append((f"hano_tome_{tid}", (lambda r: lambda v: (lambda p: (poser(p, sceau("nihilite")[:len(p)], 0.0, SCEAU_ACTIF * 0.45), p)[1])(r(v)))(recette), "actif", "nihilite"))
    for v in range(2):
        for cle, recette, rang, voie in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, voie)
    return sons


# ============================================================ Armed Blue Gunvolt
# Gunvolt, Acura et Kirin (Destruction), Asimov (Chasse) : l'electricite bleue de la licence (un bourdon en la, des
# arcs qui crepitent et mordent chaque seconde), les scies d'Acura, les talismans et le sabre de Kirin, les chaines
# d'Asimov, et leurs six Synergies.

GV = {
    "buzz": f"{S26}/InMotionAudio - Arc/ELECBuzz_Buzz27_InMotionAudio_Arc.flac",                             # 192 Hz tenu
    "arc_court": f"{S26}/InMotionAudio - Arc/ELECArc_ArcDesign15_InMotionAudio_Arc.flac",                     # 0,9 s
    "arc_montee": f"{S26}/InMotionAudio - Arc/ELECArc_ArcPowerUpDesign04_InMotionAudio_Arc.flac",             # monte 2,5-5,2 s
    "choc_humide": f"{S18}/Hear and Now Sound - High Voltage Electricity - The Essential Collection/Damp Electric Shock 8.flac",
    "generateur": f"{S17}/SoundMorph - ENERGY/Energy - handheld generators 6.flac",                           # 2208 Hz
    "puissance": f"{S23}/SanojSounds - Essentials Vol.1/ELECArc_ElectricPower_SanojSounds_2496-Designed-Stereo.flac",
    "zappeur": f"{S23}/Rogue Waves - Druid Magic/ELECZap_Bug zapper zapping, electricity, crackle,_RogueWaves_DruidMagic_37.flac",
    "sort_elec": f"{S23}/David Dumais Audio - Magic Sound FX Pack 2/MagicPack2_ElectricitySpells_Spell2-002.flac",  # crete 1,0-1,2 s
    "impact_tonal": f"{S26}/Epic Stock Media - Elemental Mutation Whooshes and Impacts/ELECMisc_Impact Electric Tonal Deep Movement Motion Hiss Glitch 01_ESM_EMWI.flac",
    "descente": f"{S24}/Rogue Waves - Anime Studio/DSGNMisc_Charge Down Classic 1_RogueWaves_AnimeStudio.flac",  # 5 -> 1 kHz en 1 s
    "combo": f"{S24}/Rogue Waves - Anime Studio/FGHTImpt_Fight Combo x4_RogueWaves_AnimeStudio.flac",        # coups 0 ; 0,2 ; 0,4 ; 0,6 s
    "vortex": f"{S24}/Chupapsound - Essential Scifi/DSGN VORTEX IN.flac",
    "sf_coup": f"{S23}/CB Sound Design - Whoosh And Push/W_a_P_Sci_Fi_Hit_3.flac",
    "neon_up": f"{S19}/PMSFX - Forgotten Neons/PM_FN_Events_LvlUps_PowerUps_25.flac",
    "souffle_crepitant": f"{S19}/Airborne Sound - Power Accents/Whoosh,Sound Design,Blast,Energy,Crispy,Very Slow,Crackling Approach.flac",  # crete 2,2 s
    "souffle_tonal": f"{S19}/Airborne Sound - Power Accents/Whoosh,Sound Design,Blast,Tonal,Dissonant,Medium.flac",  # crete 2,0 s
    "vaisseau": f"{S16}/Soundbankster - The Sci-Fi Book/SF_sdb_WHOOSH_15_space_vehicle.flac",                # crete 1,2 s
    "meule": f"{S18}/Bluezone Corporation - Metal Sound Effects/Bluezone_BC0231_metal_grinding_013.flac",      # tenu 0-2,6 s
    "meule_seche": f"{S17}/Alexander Kopeikin - Black Metal/dry hard metal grind 09.flac",
    "metal_vole": f"{S18}/Bluezone Corporation - Metal Debris/Bluezone_BC0236_metal_whoosh_037.flac",
    "metal_vole2": f"{S18}/Bluezone Corporation - Metal Debris/Bluezone_BC0236_metal_whoosh_021.flac",
    "coup_metal": f"{S19}/BlueZone - Spectral Density Cinematic Samples/Bluezone_BC0245_103_whoosh_hit_metal.flac",  # coup a 1,2 s
    "chaine_lourde": f"{S20}/Conor Bradley - Metal Chains/Heavy_Chain-Foley_On_Wood.flac",                  # 0,25-1,5 ; 2,4-4,2 s...
    "chaine_hache": f"{S17}/Soundopolis - Heavy Metal!/Metal Bang_Collins Axe + Chains_MK4_Fienup_002.flac",  # 0 ; 2,5 ; 5,0 ; 7,0 s
    "chaine_chute": f"{S20}/SmartSoundFX – Medieval/ARMOR Body Drop Chain Leather Short 02.flac",          # crete 0,65 s
    "sabre": f"{S23}/David Dumais Audio - Melee Weapons Sound Effects Pack 1/SWSH_Sword Slash Impact V2 Assorted 18_DDUMAIS_NONE.flac",
    "sabre_lourd": f"{S19}/Sound Spark LLC – Gore/Melee_Sword_Attack_04.flac",                             # crete 0,3 s
    "sabre_metal": f"{S20}/SmartSoundFX – Medieval/SWORD Hit Metal 02.flac",
    "fourreau": f"{S23}/David Dumais Audio - Melee Weapons Sound Effects Pack 1/METLFric_Designed Metal Sword Sheath 04_DDUMAIS_NONE.flac",
    "sabre_raclements": f"{S20}/344 Audio - Medieval Battle/Sword Scrapes Multiple, Battle, Metal, Slash, Draw.flac",  # 0,1 ; 1,6 ; 3,2 ; 4,5 s
    "sabre_fendu": f"{S17}/Soundopolis - Halloween 101/SH101_Sword Attack_Hollywood_Fienup_004.flac",
    "fouet_air": f"{S20}/Sound Spark LLC - Whooshes Impacts and Transitions/Whoosh_Fast_02.flac",
    "cartes": f"{S26}/Epic Stock Media - Fantasy Game 2 - Sound Kit for Enchanted Realms/GAMEMisc_Source Card Tarot Deck Generic Neutral Dry Heavy Shuffle 01_ESM_FG2.flac",  # la carte claque a 2,9 s
    "glitch": f"{S26}/The Noisery - Rich Glitch/UIGlitch_User interface_Glitch_High_Electronic_The Noisery_Rich Glitch_05.flac",
    "jet": f"{S26}/344 Audio - Air Designed/AEROJet_Blast Off Clean_344 Audio_Air Designed.flac",
}
ASTRA = 5.0            # Astrasphere : 100 ticks
ORBITAL = 8.0          # Orbital Edge : 160 ticks ; les deux scies font un tour en 1,57 s (0,2 rad par tick)
SHREDDER = 3.0         # Twin Shredder : 60 ticks, un coup par seconde
CHAINES = 8.0          # Voltaic Chain : 160 ticks, un coup par seconde
TOURELLE = 10.0        # Kunai Tourelle : 200 ticks, une salve a 5 et 10 s


def gv_bourdon(d, variante=0):
    """Le bourdon d'un champ electrique, en la (220 Hz), d secondes."""
    a = min(0.3 + 2.0 * (variante % 4), 9.4 - d * 1.2 - 0.2)
    return accorde(piece(GV["buzz"], a, a + d * 1.2 + 0.2), 192.0, 220.0)[:n_(d)]


def gv_crepite(d, variante=0):
    """L'electricite qui crepite (une decharge humide qui grésille), d secondes."""
    a = min(0.4 + 2.6 * (variante % 4), 11.5 - d)
    return piece(GV["choc_humide"], a, a + d)


def gv_morsure(variante=0, g=1.0):
    """La morsure d'un arc (le zap sec, sans sa queue)."""
    return coupe(piece(GV["zappeur"], 0.0, 0.45), (0.12, 0.1)[variante % 2]) * g


def gv_pew(variante=0, vit=2.4, d=0.4):
    """Le pew d'un tir d'energie : une note qui tombe tres vite."""
    return fondu(vitesse(piece(GV["descente"], 0.06, 1.2), vit * (1.0, 0.94)[variante % 2]), d)


def gv_zone(variante):
    """Une zone electrique (une seconde, rejouee tant qu'elle tient) : le bourdon en la qui enfle et crepite, et la
    morsure a 0,9 s, quand elle blesse ceux qui sont dedans."""
    p = piste(1.2)
    poser(p, fondu(montee(gv_bourdon(1.1, variante + 2), 0.5), 1.1), 0.0, 0.45)
    poser(p, fondu(montee(gv_crepite(1.0, variante + 2), 0.3), 1.0), 0.0, 0.35)
    poser_crete(p, gv_morsure(variante), 0.9, 0.55)
    poser_crete(p, coupe(filtre(piece(GV["arc_court"], 0.0, 0.5), "highpass", 600), 0.1), 0.9, 0.35)
    return p


def gv_balle_decor(variante):
    """Une balle d'energie touche le decor : une etincelle qui ricoche."""
    p = piste(0.5)
    poser_crete(p, gv_morsure(variante, 0.8), 0.01, 0.7)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "highpass", 2500), 0.05), 0.01, 0.35)
    return p


# Gunvolt (Destruction) ---------------------------------------------------------------

def gv_cerbere(variante):
    """Cerbere (le pistolet, une balle toutes les 1,5 s) : un tir d'energie bleue, sec : le claquement du tir, le pew
    qui tombe, l'etincelle qui part avec la balle."""
    p = piste(0.8)
    poser(p, fondu(filtre(piece(GV["sf_coup"], 0.0, 0.3), "highpass", 250), 0.18), 0.0, 0.7)
    poser(p, gv_pew(variante), 0.0, 0.45)
    poser_crete(p, gv_morsure(variante), 0.02, 0.4)
    poser(p, fondu(filtre(piece(GV["arc_court"], 0.1 + 0.3 * variante, 0.6 + 0.3 * variante), "highpass", 2000), 0.25), 0.03, 0.2)
    return p


def gv_septimale(variante, n):
    """Une balle pose l'Electricite Septimale (joue sur la cible) : l'arc qui la mord, et une note claire qui monte avec
    le nombre de stacks (la, do diese, mi)."""
    p = piste(0.9)
    poser_crete(p, gv_morsure(variante), 0.01, 0.6)
    poser(p, fondu(filtre(piece(GV["arc_court"], 0.05 + 0.3 * variante, 0.5 + 0.3 * variante), "highpass", 1200), 0.35), 0.0, 0.3 + 0.08 * n)
    poser(p, note_la((0, 4, 7)[n - 1], d=0.6, coupure=800), 0.02, 0.22)
    return p


def gv_champ(variante):
    """Champ Electrique, active (Destruction) : le champ s'allume autour de Gunvolt (une montee d'energie, l'arc qui
    gonfle, le bourdon en la qui s'installe)."""
    p = piste(1.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(piece(GV["neon_up"], 0.0, 1.6), 1.3), 0.0, 0.5)
    poser(p, fondu(montee(piece(GV["arc_montee"], 4.4, 6.0), 0.15), 1.2), 0.0, 0.45)
    poser(p, fondu(montee(gv_bourdon(1.5, variante), 0.3), 1.4), 0.05, 0.4)
    poser_crete(p, gv_morsure(variante), 0.03, 0.4)
    return p


def gv_champ_tenue(variante):
    """Le champ tient (une seconde, rejouee a chaque seconde, quand il blesse) : la morsure, puis le bourdon qui
    crepite autour de Gunvolt. Le Stellar Spark d'Acura sonne de meme."""
    p = piste(1.1)
    poser_crete(p, gv_morsure(variante), 0.02, 0.5)
    poser(p, fondu(gv_bourdon(1.1, variante), 1.05), 0.0, 0.45)
    poser(p, fondu(gv_crepite(1.05, variante), 1.0), 0.0, 0.35)
    return p


def gv_champ_fin(variante):
    """Le champ s'eteint : le bourdon qui tombe, l'energie qui se defait."""
    p = piste(1.2)
    poser(p, fondu(glisse(gv_bourdon(1.0, variante), 1.0, 0.5), 0.9), 0.0, 0.5)
    poser(p, fondu(filtre(vitesse(piece(GV["descente"], 0.05, 1.2), 1.2), "lowpass", 4000), 0.8), 0.0, 0.3)
    poser_crete(p, coupe(vitesse(piece(GV["zappeur"], 0.0, 0.3), 0.8), 0.08), 0.02, 0.3)
    return p


def gv_telesquive(variante):
    """Chaine de Telesquive (passif) : l'attaque passe a travers Gunvolt, qui glisse de cote dans un eclair (un
    clignotement numerique, l'arc, le souffle du pas de cote)."""
    p = piste(0.8)
    poser(p, fondu(piece(GV["glitch"], 1.5 + 4.0 * variante, 1.75 + 4.0 * variante), 0.22), 0.0, 0.3)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.4), 0.1), 0.06, 0.5)
    poser_crete(p, gv_morsure(variante), 0.01, 0.55)
    poser(p, fondu(vitesse(piece(GV["descente"], 0.05, 0.6), 3.0), 0.15)[::-1].copy(), 0.0, 0.3)
    return p


def gv_telesquive_vide(variante):
    """La derniere Telesquive est partie (30 s pour les ravoir) : l'energie qui retombe."""
    p = piste(1.2)
    poser(p, fondu(vitesse(piece(GV["descente"], 0.05, 1.5), 0.7), 1.1), 0.0, 0.4)
    poser(p, fondu(glisse(accorde(piece(GV["generateur"], 0.3, 1.6), 2208.0, 1760.0), 1.0, 0.45), 1.0), 0.0, 0.25)
    return p


def gv_dash(variante):
    """Dash Azur (actif, Destruction ; 5 blocs en arriere en 3 ticks) : le bond en arriere dans un eclair (l'air
    fendu, la decharge seche, une trainee qui grésille)."""
    p = piste(1.1)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(vitesse(piece(GV["vaisseau"], 0.6, 2.2), 1.6), 0.6), 0.1, 0.55)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), (1.2, 1.1)[variante]), 0.15), 0.08, 0.6)
    poser_crete(p, gv_morsure(variante), 0.02, 0.5)
    poser(p, fondu(filtre(gv_crepite(0.6, variante + 1), "highpass", 1500), 0.5), 0.02, 0.3)
    return p


def gv_ult(variante):
    """Astrasphere (ultime, Destruction ; 5 s) : la foudre tombe (son tonnerre reste celui de Minecraft), une sphere
    d'electricite s'ouvre sur 10 blocs et tourne autour de Gunvolt en bourdonnant ; elle mord a chaque seconde, puis
    retombe a 5 s."""
    d = ASTRA
    p = piste(d + 1.2)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 2.4), 0.03, 0.8)
    poser_crete(p, fondu(piece(GV["souffle_crepitant"], 1.5, 3.4), 1.6), 0.12, 0.5)
    a = 2.0 + 6.0 * variante
    corps = montee(piece(GV["puissance"], a, a + d), 0.3)
    corps[-n_(0.5):] *= np.linspace(1, 0.3, n_(0.5))
    poser(p, tourne(corps, f=0.8, fond=0.6), 0.1, 0.5)
    poser(p, tourne(montee(gv_bourdon(d, variante), 0.4), f=0.8, fond=0.5), 0.1, 0.35)
    for k in range(5):
        poser_crete(p, gv_morsure(k + variante), 0.95 + k, 0.45)
        poser_crete(p, coupe(filtre(piece(GV["impact_tonal"]), "highpass", 300), 0.25), 0.95 + k, 0.3)
    poser(p, fondu(glisse(gv_bourdon(1.2, variante + 1), 1.0, 0.5), 1.1), d, 0.4)
    poser(p, fondu(vitesse(piece(GV["descente"], 0.05, 1.5), 0.8), 1.2), d, 0.3)
    return p


# Acura (Destruction) -------------------------------------------------------------------

def bips_cible(p, t, g=1.0):
    """Deux bips de verrouillage, en la."""
    for k in range(2):
        poser(p, note_la(12, d=0.1, coupure=1500), t + 0.1 * k, 0.3 * g)


def acura_pod(variante):
    """Lola Combat Pod (une balle toutes les 2 s, guidee sur la cible) : le petit pod tire, plus leger et plus aigu
    que Cerbere."""
    p = piste(0.6)
    poser(p, gv_pew(variante, vit=3.4, d=0.3), 0.0, 0.5)
    poser(p, fondu(filtre(piece(GV["sf_coup"], 0.0, 0.2), "highpass", 1200), 0.1), 0.0, 0.5)
    poser_crete(p, gv_morsure(variante, 0.7), 0.015, 0.3)
    return p


def acura_dash(variante):
    """Avenger Dash (actif, Destruction ; 10 blocs en 5 ticks) : Acura file dans une trainee de lumiere jaune."""
    p = piste(1.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(vitesse(piece(GV["vaisseau"], 0.6, 2.2), 1.4), 0.6), 0.12, 0.55)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), (1.0, 0.92)[variante]), 0.15), 0.1, 0.6)
    poser(p, fondu(filtre(piece(GV["neon_up"], 0.0, 0.8), "highpass", 2500), 0.5), 0.02, 0.3)
    return p


def acura_percute(variante):
    """L'Avenger Dash percute un adversaire (joue sur lui) : le choc, Acura rebondit, et le pod verrouille la cible
    (deux bips)."""
    p = piste(0.9)
    poser_crete(p, coupe(piece(GV["combo"], 0.5, 1.0), 0.2), 0.02, 0.8)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.3), 0.1), 0.12, 0.35)
    bips_cible(p, 0.25)
    return p


def acura_ancre(variante):
    """Anchor Nexus (l'Ex-Weapon frappe pendant le dash, joue sur l'adversaire) : l'ancre et sa chaine qui s'abattent."""
    p = piste(1.2)
    a = (2.4, 4.85)[variante]
    poser_crete(p, fondu(piece(GV["chaine_hache"], a, a + 1.0), 0.9), 0.02, 0.8)
    poser_crete(p, fondu(piece(GV["coup_metal"], 1.1, 2.2), 0.8), 0.02, 0.5)
    poser_crete(p, gv_morsure(variante), 0.03, 0.35)
    return p


def acura_envolee(variante):
    """Envolee Lumineuse (actif, Destruction) : Acura s'envole de 10 blocs dans une lumiere blanche (une note qui
    monte, l'air qui file, un scintillement en la)."""
    p = piste(1.5)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    monte = vitesse(piece(GV["descente"], 0.05, 1.2), (1.0, 1.08)[variante])[::-1].copy()
    poser(p, fondu(montee(monte, 0.1), 1.1), 0.0, 0.3)
    poser_crete(p, fondu(piece(GV["vaisseau"], 0.5, 2.4), 1.2), 0.35, 0.55)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.7), 0.6), 0.03, 0.5)
    for k, st in enumerate((0, 7, 12)):
        poser(p, note_la(st, d=0.6, coupure=1000), 0.15 + 0.12 * k, 0.12)
    return p


def acura_ex(variante):
    """Ex Weapon s'active (Destruction) : l'arme se deploie (un claquement mecanique, l'energie mecanique qui monte)."""
    p = piste(1.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.4)
    poser(p, fondu(filtre(piece(GV["sf_coup"], 0.2, 0.8), "lowpass", 2500), 0.45), 0.0, 0.6)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "highpass", 1500), 0.06), 0.04, 0.35)
    poser(p, fondu(montee(glisse(accorde(piece(GV["generateur"], 0.3, 1.4), 2208.0, 1760.0), 0.7, 1.0), 0.2), 0.8), 0.05, 0.25)
    return p


def acura_ex_fin(variante):
    """L'Ex-Weapon activable se coupe : l'energie qui tombe, un declic."""
    p = piste(0.9)
    poser(p, fondu(glisse(accorde(piece(GV["generateur"], 0.3, 1.4), 2208.0, 1760.0), 1.0, 0.5), 0.7), 0.0, 0.3)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "highpass", 1500), 0.05), 0.02, 0.35)
    return p


def acura_ex_photon(variante):
    """Photon Detonator (Ex-Weapon, Destruction) : le projectile part en sifflant (il explose a 10 blocs ou sur un
    adversaire : son explosion a son propre son)."""
    p = piste(1.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, fondu(piece(GV["souffle_tonal"], 1.6, 2.8), 0.8), 0.15, 0.6)
    poser(p, gv_pew(variante, vit=1.3, d=0.5), 0.0, 0.4)
    poser(p, fondu(filtre(piece(GV["sf_coup"], 0.0, 0.3), "highpass", 400), 0.2), 0.0, 0.5)
    return p


def acura_photon_explosion(variante):
    """Le Photon Detonator explose (5x5) : une explosion d'energie, l'arc qui crepite apres."""
    p = piste(1.6)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.2), 0.02, 0.7)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.3), 0.02, 0.6)
    poser(p, fondu(filtre(gv_crepite(1.0, variante), "highpass", 800), 0.9), 0.05, 0.3)
    return p


def acura_ex_orbital(variante):
    """Orbital Edge (Ex-Weapon, Destruction ; 8 s) : deux scies circulaires sortent et tournent a 5 blocs d'Acura (le
    sifflement de la meule, le metal qui fend l'air, a chaque demi-tour), puis se taisent."""
    d = ORBITAL
    p = piste(d + 0.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "lowpass", 5000), 0.1), 0.03, 0.4)
    meule = boucle(piece(GV["meule"], 0.1 + 0.2 * variante, 2.5), d)
    meule = montee(filtre(meule, "highpass", 300), 0.4)
    meule[-n_(0.6):] *= np.linspace(1, 0, n_(0.6)) ** 1.5
    poser(p, tourne(meule, f=1.27, fond=0.4), 0.05, 0.4)
    vole = boucle(piece(GV["metal_vole"], 0.3, 2.3), d)
    vole[-n_(0.6):] *= np.linspace(1, 0, n_(0.6)) ** 1.5
    poser(p, tourne(montee(vole, 0.3), f=1.27, fond=0.2), 0.05, 0.3)
    return p


def acura_scie_coup(variante):
    """Une scie touche (joue la ou elle frappe) : le metal qui mord, une etincelle."""
    p = piste(0.7)
    poser(p, fondu(piece(GV["meule_seche"], 0.6 + 0.6 * variante, 1.2 + 0.6 * variante), 0.4), 0.0, 0.6)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "highpass", 800), 0.08), 0.02, 0.45)
    return p


def acura_ex_shroud(variante):
    """Shroud Spear (Ex-Weapon, Destruction) : la lance d'ombre part, sombre et lourde."""
    p = piste(1.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 0.8), 0.2), 0.12, 0.6)
    poser(p, fondu(filtre(piece(GV["vortex"], 0.4, 1.4), "lowpass", 2500), 0.8), 0.0, 0.45)
    poser(p, fondu(filtre(piece(GV["souffle_tonal"], 1.2, 2.4), "lowpass", 1200), 0.8), 0.0, 0.35)
    return p


def acura_shroud_impact(variante):
    """La Shroud Spear touche (joue sur l'adversaire) : l'ombre l'enveloppe, aveugle et immobilise 5 s."""
    p = piste(1.2)
    poser_crete(p, fondu(piece(GV["coup_metal"], 1.15, 2.4), 0.8), 0.02, 0.5)
    poser(p, fondu(glisse(piece(GV["vortex"], 0.5, 1.6), 1.0, 0.75), 1.0), 0.0, 0.5)
    return p


def acura_muse(variante):
    """Muse's Kiss (Ex-Weapon activable, une fleche par seconde sur l'adversaire le plus proche) : un tir leger, et
    un baiser de lumiere (une note claire)."""
    p = piste(0.7)
    poser(p, gv_pew(variante, vit=3.0, d=0.25), 0.0, 0.35)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.5), 0.08), 0.04, 0.45)
    poser(p, note_la((7, 12)[variante], d=0.45, coupure=1200), 0.02, 0.15)
    return p


def acura_cyclone(variante):
    """Rising Cyclone (Ex-Weapon activable, une seconde, rejouee tant qu'elle tient) : la tornade qui tourne et aspire,
    traversee d'arcs."""
    p = piste(1.1)
    vent = filtre(piece(RUBY["tempete"], 8.0 + 3.0 * variante, 9.15 + 3.0 * variante), "highpass", 200)
    poser(p, tourne(montee(vent, 0.15), f=3.0, fond=0.5), 0.0, 0.6)
    poser(p, fondu(filtre(piece(GV["jet"], 4.0, 5.1), "highpass", 400), 1.05), 0.0, 0.3)
    poser_crete(p, gv_morsure(variante, 0.7), 0.5, 0.25)
    return p


def acura_ult(variante):
    """Twin Shredder (ultime, Destruction ; 3 s) : deux broyeuses tournent autour d'Acura sur 10 blocs (la meule qui
    hurle, le metal qui tourne vite) et frappent a chaque seconde, puis s'arretent."""
    d = SHREDDER
    p = piste(d + 1.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser_crete(p, fondu(piece(GV["coup_metal"], 0.6, 2.2), 1.4), 0.6, 0.45)
    meule = montee(boucle(piece(GV["meule"], 0.1, 2.5), d), 0.2)
    poser(p, tourne(filtre(meule, "highpass", 250), f=2.0, fond=0.45), 0.0, 0.5)
    vole = montee(boucle(piece(GV["metal_vole2"], 0.5, 2.3), d), 0.2)
    poser(p, tourne(vole, f=2.0, fond=0.2), 0.0, 0.35)
    for k in range(3):
        t = 0.95 + k
        poser_crete(p, coupe(vitesse(piece(GV["sabre"]), (1.0, 0.92)[(k + variante) % 2]), 0.15), t, 0.6)
        poser(p, fondu(piece(GV["meule_seche"], 0.6 + 0.4 * k, 1.1 + 0.4 * k), 0.4), t - 0.02, 0.4)
    poser(p, fondu(glisse(piece(GV["meule"], 1.0, 2.5), 1.0, 0.4), 1.0), d, 0.4)
    return p


# Kirin (Destruction) -------------------------------------------------------------------

def kirin_yakumo(variante):
    """Shadow Yakumo (clic droit du sabre) : Kirin disparait dans un eclair rouge et reapparait dans le dos de la cible
    (le sabre qui glisse du fourreau, un clignotement, l'arrivee)."""
    p = piste(0.9)
    poser_fin(p, montee(piece(RUBY["souffle_air"], 0.0, 0.5)[::-1].copy(), 0.1), 0.12, 0.35)
    poser(p, fondu(piece(GV["glitch"], 6.0 + 3.0 * variante, 6.2 + 3.0 * variante), 0.18), 0.1, 0.25)
    poser_crete(p, coupe(piece(GV["fourreau"]), 0.15), 0.14, 0.55)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.3), 0.1), 0.13, 0.4)
    poser(p, note_la((-5, -2)[variante], d=0.5, coupure=600), 0.14, 0.12)
    return p


def kirin_talisman(variante):
    """Jet de Talisman : Kirin lance un talisman de papier (le papier qui claque en partant, il file)."""
    p = piste(0.7)
    poser_crete(p, coupe(piece(BYLETH["page_papier"]), 0.12), 0.03, 0.5)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.6), 0.08), 0.05, 0.5)
    poser(p, note_la((7, 5)[variante], d=0.35, coupure=1500), 0.04, 0.1)
    return p


def kirin_talisman_elec(variante):
    """Talisman Electrifiant (Synergie avec Asimov) : le talisman part, charge d'electricite."""
    p = kirin_talisman(variante)
    poser_crete(p, gv_morsure(variante), 0.04, 0.45)
    poser(p, fondu(filtre(gv_crepite(0.5, variante), "highpass", 1500), 0.4), 0.04, 0.25)
    return p


def kirin_marque(variante):
    """Le talisman se colle sur l'adversaire (joue sur lui) : la carte qui claque, un sceau rouge (une note grave et
    sombre) : il est cible 10 s."""
    p = piste(0.9)
    poser_crete(p, coupe(piece(GV["cartes"], 2.7, 3.3), 0.12), 0.02, 0.7)
    poser(p, note_la((-12, -9)[variante], d=0.7, coupure=300), 0.03, 0.2)
    poser(p, note_la(-6, d=0.6, coupure=300), 0.05, 0.1)
    return p


def kirin_arc(variante):
    """Arc Chain (actif, Destruction) : un arc part de Kirin et enchaine toutes les cibles marquees (la decharge,
    l'eclair qui serpente, les maillons)."""
    p = piste(1.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(GV["sort_elec"], 0.6, 2.2), 1.2), 0.1, 0.6)
    poser_crete(p, gv_morsure(variante), 0.03, 0.5)
    poser_crete(p, coupe(piece(GV["chaine_chute"], 0.4, 1.2), 0.2), 0.12, 0.35)
    return p


def kirin_arc_impact(variante):
    """L'Arc Chain frappe une cible (joue sur elle) : la decharge qui la traverse."""
    p = piste(0.8)
    poser_crete(p, gv_morsure(variante), 0.02, 0.6)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 0.6), 0.02, 0.45)
    return p


def kirin_tensho(variante):
    """Tensho Slash (Slash en l'air, Destruction) : un coup de sabre vers le haut, qui ejecte l'adversaire de 10 blocs."""
    p = piste(1.2)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(piece(GV["sabre"]), 0.25), 0.05, 0.75)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 0.9), 0.25), 0.06, 0.45)
    poser(p, fondu(glisse(filtre(piece(RUBY["sifflement"], 0.1, 0.9), "highpass", 1200), 0.85, 1.3), 0.7), 0.08, 0.25)
    return p


def kirin_ressen(variante):
    """Ressen Slash, le saut (Slash accroupi, Destruction) : Kirin bondit de 6 blocs, le sabre en main."""
    p = piste(1.1)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.7), 0.6), 0.03, 0.55)
    poser_crete(p, coupe(piece(GV["fourreau"]), 0.15), 0.12, 0.4)
    return p


def kirin_ressen_chute(variante):
    """Ressen Slash, la chute (au clic suivant) : Kirin plonge vers le sol, lame en avant."""
    p = piste(0.8)
    chute = glisse(filtre(piece(RUBY["sifflement"], 0.1, 0.8), "highpass", 1000), 1.2, 0.8)
    poser(p, fondu(montee(chute, 0.03), 0.6), 0.0, 0.4)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 0.85), 0.2), 0.1, 0.5)
    return p


def kirin_ressen_impact(variante):
    """La chute du Ressen touche le sol (4 coeurs autour) : le sabre s'abat, le sol encaisse."""
    p = piste(1.3)
    poser_crete(p, coupe(piece(GV["sabre_lourd"]), 0.35), 0.03, 0.8)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.0), 0.03, 0.55)
    poser_crete(p, fondu(piece(TAKUMI["coup_sol"]), 0.9), 0.03, 0.4)
    return p


def kirin_issen(variante):
    """Issen Slash (Slash immobile, Destruction) : un dash de 5 blocs en tirant le sabre, une seule coupe."""
    p = piste(1.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(piece(GV["fourreau"]), 0.12), 0.03, 0.5)
    poser_crete(p, coupe(vitesse(piece(GV["sabre_fendu"], 0.15, 0.6), (1.0, 1.08)[variante]), 0.15), 0.1, 0.7)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.2), 0.12), 0.1, 0.45)
    return p


def kirin_ult(variante):
    """92nd Hit Rite - Divine Ruin Arc (ultime, Destruction) : une pluie de coups de sabre (0,55 s, de plus en plus
    vite et aigu), puis le coup final qui frappe toutes les cibles marquees, ou qu'elles soient (la lame, l'arc, le
    sabre qui revient au fourreau)."""
    p = piste(2.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    for k in range(6):
        t = 0.05 + 0.1 * k - 0.004 * k * k
        poser_crete(p, coupe(vitesse(piece(GV["sabre"]), 1.0 + 0.06 * k), 0.07), t, 0.4 + 0.03 * k)
    poser(p, fondu(vitesse(piece(GV["combo"], 0.0, 0.9), 1.6), 0.5), 0.02, 0.4)
    poser_crete(p, coupe(piece(GV["sabre_lourd"]), 0.35), 0.55, 0.9)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.4), 0.56, 0.6)
    poser_crete(p, gv_morsure(variante), 0.57, 0.5)
    poser(p, fondu(filtre(gv_crepite(1.0, variante), "highpass", 1000), 0.9), 0.6, 0.25)
    poser_crete(p, coupe(piece(GV["fourreau"]), 0.2), 1.5, 0.4)
    poser(p, note_la(-12, d=1.0, coupure=300), 1.5, 0.15)
    return p


# Asimov (Chasse) -----------------------------------------------------------------------

def asimov_rifle(variante):
    """Electromagnetic Anti-Tank Rifle, la charge (3 s) : le fusil se charge en sifflant de plus en plus haut, un bip
    par demi-seconde (le tir a son propre son, a 3 s)."""
    p = piste(3.1)
    poser(p, fondu(montee(piece(GV["arc_montee"], 2.4, 5.4), 0.2), 3.0), 0.0, 0.4)
    gen = glisse(accorde(piece(GV["generateur"], 0.3, 4.3), 2208.0, 880.0), 0.7, 1.4)
    poser(p, montee(gen[:n_(3.0)], 0.4), 0.0, 0.3)
    for k, st in enumerate((0, 3, 5, 7, 10, 12)):
        poser(p, note_la(st - 12, d=0.12, coupure=800), 0.5 * k, 0.15 + 0.02 * k)
    return p


def asimov_rifle_tir(variante):
    """Le tir du fusil a 3 s (Puissance III ; entendu de loin) : une decharge electromagnetique qui claque, la balle
    qui part en sifflant grave."""
    p = piste(1.8)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.5), 0.02, 0.8)
    poser_crete(p, coupe(piece(SIGNAL["tonnerre"], 0.0, 1.5), 0.3), 0.02, 0.5)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.0), 0.02, 0.45)
    poser(p, gv_pew(variante, vit=0.9, d=0.9), 0.0, 0.35)
    poser(p, fondu(filtre(gv_crepite(1.0, variante), "highpass", 1000), 0.9), 0.05, 0.25)
    return p


def asimov_rifle_impact(variante):
    """La balle du fusil touche : un impact lourd qui grésille."""
    p = piste(0.8)
    poser_crete(p, fondu(piece(GV["sf_coup"], 0.2, 1.0), 0.6), 0.02, 0.6)
    poser_crete(p, gv_morsure(variante), 0.02, 0.45)
    return p


def asimov_rifle_double(variante):
    """Le tir a bout portant (moins de 5 blocs, degats doubles ; joue sur l'adversaire) : une explosion electrique."""
    p = piste(1.3)
    poser_crete(p, fondu(piece(EPINE["souffle"]), 1.1), 0.02, 0.7)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.0), 0.02, 0.5)
    poser_crete(p, gv_morsure(variante), 0.03, 0.4)
    return p


def asimov_dash(variante):
    """Septimal Dash (actif, Chasse ; 10 blocs en 8 ticks) : Asimov file en laissant une trainee electrique (la zone,
    5 s, a son propre son)."""
    p = piste(1.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(GV["vaisseau"], 0.5, 2.3), 1.0), 0.25, 0.6)
    poser_crete(p, gv_morsure(variante), 0.02, 0.5)
    trainee = montee(filtre(gv_crepite(0.5, variante + 2), "highpass", 1200), 0.05)
    poser(p, fondu(trainee, 0.5), 0.02, 0.35)
    return p


def asimov_shotgun(variante):
    """Electric Shotgun (actif, Chasse) : Asimov s'envole de 5 blocs, fonce 12 blocs a 0,6 s et tire trois fois au sol
    (0,75 ; 0,9 ; 1,05 s : chaque impact a son propre son)."""
    p = piste(1.8)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.7), 0.6), 0.03, 0.5)
    poser_crete(p, fondu(piece(GV["vaisseau"], 0.5, 2.3), 0.9), 0.7, 0.45)
    for k in range(3):
        t = 0.75 + 0.15 * k
        poser(p, fondu(filtre(piece(GV["sf_coup"], 0.0, 0.3), "highpass", 200), 0.2), t, 0.55)
        poser(p, gv_pew(k + variante, vit=1.8, d=0.3), t, 0.3)
    return p


def asimov_shotgun_sol(variante):
    """Un tir de l'Electric Shotgun touche le sol (2 coeurs, une zone de 2x2) : la decharge qui eclate au sol."""
    p = piste(0.9)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 0.7), 0.02, 0.6)
    poser_crete(p, gv_morsure(variante), 0.02, 0.45)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coup_sol"]), "lowpass", 3000), 0.5), 0.02, 0.3)
    return p


def asimov_turret(variante):
    """Kunai Tourelle (actif, Chasse) : Asimov jette un kunai qui se plante 5 blocs devant lui (la tourelle a son
    propre son)."""
    p = piste(0.9)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.4), 0.1), 0.05, 0.5)
    poser_crete(p, coupe(piece(GV["sabre_metal"]), 0.12), 0.15, 0.55)
    return p


def asimov_tourelle(variante):
    """La tourelle (10 s, jouee au kunai) : elle s'allume et bourdonne, tire ses huit boules electriques a 5 et 10 s
    (une salve de pews), puis s'eteint dans la fumee."""
    d = TOURELLE
    p = piste(d + 1.2)
    poser(p, fondu(filtre(piece(GV["neon_up"], 0.0, 1.0), "highpass", 1500), 0.6), 0.0, 0.35)
    ton = montee(gv_bourdon(d, variante), 0.5)
    poser(p, filtre(ton, "highpass", 400), 0.0, 0.25)
    gen = montee(boucle(accorde(piece(GV["generateur"], 0.5, 3.0), 2208.0, 1760.0), d), 0.5)
    poser(p, gen, 0.0, 0.08)
    for t0 in (5.0, d):
        poser_crete(p, gv_morsure(variante), t0, 0.5)
        for k in range(8):
            poser(p, gv_pew(k, vit=2.0 + 0.1 * k, d=0.3), t0 + 0.012 * k, 0.12)
    poser(p, fondu(vitesse(piece(GV["descente"], 0.05, 1.5), 0.6), 1.2), d + 0.1, 0.3)
    poser(p, fondu(filtre(gv_crepite(0.8, variante + 1), "highpass", 1500), 0.8), d + 0.1, 0.2)
    return p


def asimov_boule_impact(variante):
    """Une boule electrique de la tourelle touche (Lenteur II) : la decharge, et l'energie qui ralentit."""
    p = piste(0.8)
    poser_crete(p, gv_morsure(variante), 0.02, 0.6)
    poser(p, fondu(filtre(vitesse(piece(GV["descente"], 0.05, 1.0), 1.5), "lowpass", 3500), 0.5), 0.02, 0.3)
    return p


def asimov_ult(variante):
    """Voltaic Chain (ultime, Chasse) : Asimov jette des chaines electriques qui se deroulent au hasard sur 30 blocs
    (le metal qui file et retombe, l'arc qui les charge) ; elles tiennent 8 s (leur son, au centre)."""
    p = piste(2.2)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(piece(GV["chaine_lourde"], 0.25 + 2.15 * variante, 1.8 + 2.15 * variante), 1.4), 0.05, 0.7)
    poser_crete(p, fondu(piece(GV["chaine_hache"], 0.0, 1.2), 1.0), 0.15, 0.6)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.4), 0.1, 0.55)
    poser_crete(p, fondu(piece(GV["souffle_crepitant"], 1.5, 3.4), 1.4), 0.2, 0.4)
    return p


def asimov_ult_chaines(variante):
    """Les chaines tiennent 8 s (jouees au centre, entendues sur 30 blocs) : elles grésillent et cliquettent, et mordent
    chaque seconde ceux qui sont dessus ; puis elles s'eteignent."""
    d = CHAINES
    p = piste(d + 1.0)
    cliquetis = montee(boucle(piece(GV["chaine_lourde"], 2.4, 7.9), d), 0.3)
    cliquetis[-n_(0.8):] *= np.linspace(1, 0, n_(0.8)) ** 1.5
    poser(p, cliquetis, 0.0, 0.35)
    crep = montee(gv_crepite(d, variante), 0.3)
    crep[-n_(0.8):] *= np.linspace(1, 0, n_(0.8)) ** 1.5
    poser(p, filtre(crep, "highpass", 600), 0.0, 0.35)
    ton = montee(gv_bourdon(d, variante), 0.5)
    ton[-n_(0.8):] *= np.linspace(1, 0, n_(0.8)) ** 1.5
    poser(p, ton, 0.0, 0.3)
    for k in range(8):
        poser_crete(p, gv_morsure(k + variante), 0.95 + k, 0.45)
    return p


def asimov_chaine_coup(variante):
    """Une chaine frappe un adversaire (joue sur lui ; aussi la Prison de Chaine) : le maillon qui claque, l'arc."""
    p = piste(0.9)
    a = (5.0, 7.0)[variante]
    poser_crete(p, fondu(piece(GV["chaine_hache"], a - 0.1, a + 0.6), 0.6), 0.02, 0.7)
    poser_crete(p, gv_morsure(variante), 0.03, 0.45)
    return p


# Les Synergies (ultime de la paire ; le signal commun des ultimes passe en meme temps) --------------------------

def syn_acura_gunvolt(variante):
    """Vol Electrique (Gunvolt et Acura) : les deux s'envolent, une barriere electrique autour de chacune (la zone a son
    propre son)."""
    p = piste(2.2)
    sceau_duo(p, "destruction", "destruction")
    monte = vitesse(piece(GV["descente"], 0.05, 1.2), 0.9)[::-1].copy()
    poser(p, fondu(montee(monte, 0.1), 1.3), 0.0, 0.3)
    poser_crete(p, fondu(piece(GV["vaisseau"], 0.5, 2.4), 1.4), 0.5, 0.5)
    poser(p, fondu(montee(piece(GV["arc_montee"], 4.4, 6.2), 0.15), 1.6), 0.1, 0.45)
    poser_crete(p, gv_morsure(variante), 0.05, 0.45)
    return p


def syn_gunvolt_kirin(variante):
    """Lame Electrisante (Gunvolt et Kirin) : le sabre se charge d'electricite (il sort du fourreau, l'arc qui le
    remonte) ; 10 s de coups qui immobilisent."""
    p = piste(2.0)
    sceau_duo(p, "destruction", "destruction")
    poser_crete(p, coupe(piece(GV["fourreau"]), 0.2), 0.08, 0.6)
    poser(p, fondu(montee(piece(GV["arc_montee"], 4.5, 6.0), 0.1), 1.4), 0.08, 0.45)
    poser_crete(p, fondu(piece(GV["sort_elec"], 0.6, 2.2), 1.2), 0.3, 0.45)
    poser(p, note_la(0, d=1.2, coupure=600), 0.1, 0.15)
    return p


def syn_gunvolt_kirin_coup(variante):
    """Un coup sous Lame Electrisante (joue sur l'adversaire) : l'arc le cloue sur place 10 s."""
    p = piste(0.8)
    poser_crete(p, gv_morsure(variante), 0.02, 0.6)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "highpass", 800), 0.1), 0.02, 0.4)
    poser(p, fondu(filtre(vitesse(piece(GV["descente"], 0.05, 1.0), 1.6), "lowpass", 3000), 0.4), 0.02, 0.3)
    return p


def syn_asimov_gunvolt(variante):
    """Double Electrocution (Gunvolt et Asimov) : la foudre tombe (son tonnerre reste celui de Minecraft) et une zone
    electrique de 20 blocs s'ouvre d'un coup (la zone a son propre son)."""
    p = piste(2.4)
    sceau_duo(p, "destruction", "chasse")
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 2.0), 0.03, 0.7)
    poser_crete(p, fondu(piece(GV["souffle_crepitant"], 1.5, 3.4), 1.6), 0.15, 0.55)
    poser(p, fondu(montee(gv_bourdon(2.0, variante), 0.2), 1.9), 0.1, 0.35)
    return p


def syn_acura_kirin(variante):
    """Dash Double Lame (Acura et Kirin) : les deux lames sortent ensemble, dans la lumiere (trois dashs chacune)."""
    p = piste(2.0)
    sceau_duo(p, "destruction", "destruction")
    poser_crete(p, coupe(piece(GV["fourreau"]), 0.2), 0.08, 0.6)
    poser_crete(p, coupe(vitesse(piece(GV["fourreau"]), 0.9), 0.2), 0.2, 0.45)
    poser(p, fondu(piece(GV["neon_up"], 0.0, 1.6), 1.3), 0.1, 0.4)
    return p


def syn_acura_kirin_dash(variante):
    """Un des trois dashs de la Dash Double Lame (10 blocs, 3 coeurs) : la ruee et la coupe."""
    p = piste(0.9)
    poser_crete(p, coupe(vitesse(piece(GV["sabre_fendu"], 0.15, 0.6), (1.0, 1.08)[variante]), 0.15), 0.08, 0.7)
    poser_crete(p, fondu(vitesse(piece(GV["vaisseau"], 0.6, 2.2), 1.5), 0.6), 0.12, 0.45)
    return p


def syn_acura_asimov(variante):
    """Prison de Chaine (Acura et Asimov) : les chaines s'abattent sur tous les ennemis a 30 blocs et les enferment
    10 s (les coups ont le son des chaines d'Asimov)."""
    p = piste(2.4)
    sceau_duo(p, "destruction", "chasse")
    poser(p, fondu(piece(GV["chaine_lourde"], 0.25, 1.8), 1.4), 0.05, 0.6)
    for k, a in enumerate((2.45, 4.95)):
        poser_crete(p, fondu(piece(GV["chaine_hache"], a - 0.1, a + 0.8), 0.8), 0.3 + 0.25 * k, 0.55)
    poser(p, fondu(filtre(gv_crepite(1.4, variante), "highpass", 1000), 1.3), 0.3, 0.3)
    return p


def syn_asimov_kirin(variante):
    """Talisman Electrifiant (Kirin et Asimov) : les talismans se chargent d'electricite (10 s de jets ; un talisman
    qui touche teleporte et immobilise)."""
    p = piste(2.0)
    sceau_duo(p, "destruction", "chasse")
    poser(p, fondu(piece(GV["cartes"], 2.2, 3.8), 1.4), 0.0, 0.5)
    poser(p, fondu(montee(piece(GV["arc_montee"], 4.5, 6.0), 0.1), 1.4), 0.1, 0.4)
    poser_crete(p, gv_morsure(variante), 0.4, 0.4)
    poser(p, note_la(-5, d=1.0, coupure=400), 0.4, 0.15)
    return p


def gunvolt():
    """Les sons d'Armed Blue Gunvolt, refaits selon la bible et cales sur les animations : la zone electrique commune,
    Gunvolt, Acura (ses sept Ex-Weapons), Kirin, Asimov et leurs six Synergies."""
    sons = {}
    D, C = "destruction", "chasse"
    table = [
        ("gv_zone", gv_zone, "interface", D), ("gv_balle_decor", gv_balle_decor, "interface", D),
        ("gv_cerbere", gv_cerbere, "passif", D),
        ("gv_septimale_un", lambda v: gv_septimale(v, 1), "passif", D),
        ("gv_septimale_deux", lambda v: gv_septimale(v, 2), "passif", D),
        ("gv_septimale_trois", lambda v: gv_septimale(v, 3), "passif", D),
        ("gv_champ", gv_champ, "actif", D), ("gv_champ_tenue", gv_champ_tenue, "interface", D),
        ("gv_champ_fin", gv_champ_fin, "interface", D), ("gv_telesquive", gv_telesquive, "passif", D),
        ("gv_telesquive_vide", gv_telesquive_vide, "interface", D), ("gv_dash", gv_dash, "actif", D),
        ("gv_ult", gv_ult, "ultime", D),
        ("acura_pod", acura_pod, "passif", D), ("acura_dash", acura_dash, "actif", D),
        ("acura_percute", acura_percute, "passif", D), ("acura_ancre", acura_ancre, "passif", D),
        ("acura_envolee", acura_envolee, "actif", D), ("acura_ex", acura_ex, "actif", D),
        ("acura_ex_fin", acura_ex_fin, "interface", D), ("acura_ex_photon", acura_ex_photon, "actif", D),
        ("acura_photon_explosion", acura_photon_explosion, "actif", D),
        ("acura_ex_orbital", acura_ex_orbital, "actif", D), ("acura_scie_coup", acura_scie_coup, "passif", D),
        ("acura_ex_shroud", acura_ex_shroud, "actif", D), ("acura_shroud_impact", acura_shroud_impact, "passif", D),
        ("acura_muse", acura_muse, "passif", D), ("acura_cyclone", acura_cyclone, "interface", D),
        ("acura_ult", acura_ult, "ultime", D),
        ("kirin_yakumo", kirin_yakumo, "passif", D), ("kirin_talisman", kirin_talisman, "passif", D),
        ("kirin_talisman_elec", kirin_talisman_elec, "passif", D), ("kirin_marque", kirin_marque, "passif", D),
        ("kirin_arc", kirin_arc, "actif", D), ("kirin_arc_impact", kirin_arc_impact, "passif", D),
        ("kirin_tensho", kirin_tensho, "actif", D), ("kirin_ressen", kirin_ressen, "actif", D),
        ("kirin_ressen_chute", kirin_ressen_chute, "passif", D),
        ("kirin_ressen_impact", kirin_ressen_impact, "actif", D), ("kirin_issen", kirin_issen, "actif", D),
        ("kirin_ult", kirin_ult, "ultime", D),
        ("asimov_rifle", asimov_rifle, "passif", C), ("asimov_rifle_tir", asimov_rifle_tir, "actif", C),
        ("asimov_rifle_impact", asimov_rifle_impact, "passif", C),
        ("asimov_rifle_double", asimov_rifle_double, "passif", C),
        ("asimov_dash", asimov_dash, "actif", C), ("asimov_shotgun", asimov_shotgun, "actif", C),
        ("asimov_shotgun_sol", asimov_shotgun_sol, "passif", C), ("asimov_turret", asimov_turret, "actif", C),
        ("asimov_tourelle", asimov_tourelle, "passif", C), ("asimov_boule_impact", asimov_boule_impact, "passif", C),
        ("asimov_ult", asimov_ult, "ultime", C), ("asimov_ult_chaines", asimov_ult_chaines, "passif", C),
        ("asimov_chaine_coup", asimov_chaine_coup, "passif", C),
        ("syn_acura_gunvolt", syn_acura_gunvolt, "ultime", D), ("syn_gunvolt_kirin", syn_gunvolt_kirin, "ultime", D),
        ("syn_gunvolt_kirin_coup", syn_gunvolt_kirin_coup, "passif", D),
        ("syn_asimov_gunvolt", syn_asimov_gunvolt, "ultime", C), ("syn_acura_kirin", syn_acura_kirin, "ultime", D),
        ("syn_acura_kirin_dash", syn_acura_kirin_dash, "actif", D),
        ("syn_acura_asimov", syn_acura_asimov, "ultime", C), ("syn_asimov_kirin", syn_asimov_kirin, "ultime", C),
    ]
    for v in range(2):
        for cle, recette, rang, voie in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, voie)
    return sons


# ============================================================ Shoja's Memories
# Quatre elementalistes : Hiro (Destruction, le feu), Pinkou (Harmonie, les plantes), Aida (Nihilite, l'eau) et Crystal
# (Nihilite, le cristal qu'elle paie de sa vie), et leurs six Synergies.

SM = {
    "allumette": f"{S20}/InspectorJ - Party Pack/Party-Pack_Match_Ignite_02-03.flac",                        # frotte, s'embrase
    "explosion": f"{S24}/DavidDumais - Explosion SFX Pack/EXPLReal_Medium Realistic Explosion 15_DDUMAIS_NONE.flac",
    "explosion_profonde": f"{S20}/Stefano Cremona - Explosions/DeepExplosion02.flac",                       # crete 0,4 s
    "nucleaire": f"{S24}/DavidDumais - Explosion SFX Pack/EXPLDsgn_Nuclear Explosion 07_DDUMAIS_NONE.flac",  # crete 0,25 s, 10 s de queue
    "explosion_souffle": f"{S17}/Bluezone Corporation - War Zone (Designed Explosions)/Bluezone-BC0214-explosion-whooshe-003.flac",  # crete 3,1 s
    "feu_vents": f"{S18}/Gregor Quendel – Designed Fire/Designed Fire - Winds - Binaural, swoosh, waves 02.flac",
    "braises": f"{S26}/Ivo Vicic - Campfire - Bonfire FX/24 Campfire, Dropping Fresh Pine Branches in Fire, Crackling, Sizzling Strong, Close 02.flac",
    "metal_eau": f"{S17}/SoundBits - The Blacksmith/Smoldering_Metal_In_Water_Bucket_08.flac",              # l'eau qui bout, 0-4,8 s
    "glace_melodique": f"{S18}/Gregor Quendel - Designed Ice/Designed Ice - EVO23 - Melodic cracking texture 2.flac",
    "glace_coup": f"{S18}/Gregor Quendel - Designed Ice/Designed Ice - HIT26 - Rhythmic crack impact 6.flac",
    "glace_texture": f"{S18}/Gregor Quendel - Designed Ice/Designed Ice - HIT27 - Texture, flap filtered movement.flac",
    "glace_brute": f"{S18}/Gregor Quendel - Designed Ice/Designed Ice - RAW07.flac",                       # crete 1,65 s
    "glace_ecrase": f"{S26}/Alexander Kopeikin - 100 kHz Designed Ice/ice, block of ice crushed, heavy-015.flac",
    "glace_casse": f"{S26}/Alexander Kopeikin - 100 kHz Designed Ice/ice, crack, ice block snapping-001.flac",
    "glace_fissure": f"{S26}/Alexander Kopeikin - 100 kHz Designed Ice/ice, surface cracking, fissure, fast, hard-003.flac",
    "celeri": f"{S17}/Nikkö Barrera-Amaya - Vegetable Madness/BREAK_HIT_Celery_2.flac",                    # le claquement d'une tige
    "chou": f"{S17}/Nikkö Barrera-Amaya - Vegetable Madness/BREAK_Spatula_Cabbage_3.flac",                 # des feuilles qui craquent
    "tomate": f"{S17}/Nikkö Barrera-Amaya - Vegetable Madness/SQUEEZE_Tomato_8.flac",                      # mouille, presse
    "magie": f"{S17}/Alexander Ahura - Groats Part1/Magic Effect-000.flac",
    "charme": f"{S20}/David Dumais Audio - Air Magic 1/Magic_Spells_CastLong_Air_Charm02.flac",              # 1,9-7,7 s
    "cloches_sombres": f"{S23}/344 Audio - Cymbals From Hell Vol. 3/BELLMisc_Chimes, Atmos, Dark Magic, Unsetting, Magical 01_344 Audio_Cymbals From Hell Vol 3.flac",
    "sort_souffle": f"{S23}/CB Sound Design - Whoosh And Push/W_a_P_Spell_Whoosh_19.flac",                  # crete 0,5 s
    "baton": f"{S23}/Justsoundeffects - Transition Whooshes Vol. 1/SWSH_Woodstick Swish 03_JSE_TW1.flac",
    "bois": f"{S23}/David Dumais Audio - Melee Weapons Sound Effects Pack 1/WOODImpt_Impact Wood 23_DDUMAIS_NONE.flac",
}
NATURE = 15.0          # Nature Eternelle : 15 s
COCON = 5.0            # Cocon Mortel : le cocon tombe a 5 s
PATIN = 5.0            # Patin a glace : Speed III 5 s


def braise(d, variante=0):
    """Un feu qui crepite (des branches de pin dans un feu de camp), d secondes."""
    a = 30.0 + 7.0 * (variante % 5)
    return piece(SM["braises"], a, a + d)


def bouillon(d, variante=0):
    """De l'eau qui bout et siffle (du metal brulant plonge dans l'eau), d secondes."""
    x = piece(SM["metal_eau"], 0.1 + 0.4 * (variante % 3), 4.6)
    return boucle(x, d, 0.4) if len(x) < n_(d) else x[:n_(d)]


def tinte(st, d=0.6, g=1.0):
    """Une note de cristal, a st demi-tons du la 880 (la lame de la Falchion, plus courte et plus claire)."""
    return note_la(st, g=g, d=d, coupure=1200)


def feuilles(p, t, g, variante, d=0.9):
    """Des feuilles et des tiges qui poussent et craquent, autour de t."""
    a = (0.6, 1.75, 2.6)[variante % 3]
    poser(p, fondu(filtre(piece(SM["chou"], a, a + d + 0.1), "highpass", 300), d), t, 0.6 * g)
    poser(p, fondu(filtre(piece(AILES["membrane"]), "highpass", 800), d), t + 0.05, 0.35 * g)


def explosion_feu(p, t, g, variante, grande=False):
    """Une explosion de feu : le souffle, la boule de feu, les braises qui retombent."""
    poser_crete(p, fondu(piece(SM["explosion"]), 1.4), t, 0.8 * g)
    if grande:
        poser_crete(p, fondu(piece(SM["explosion_profonde"]), 2.2), t, 0.7 * g)
    poser(p, fondu(montee(braise(1.6, variante), 0.05), 1.5), t + 0.05, 0.3 * g)


# Hiro (Destruction : le feu) ---------------------------------------------------------

def hiro_pyra(variante):
    """Pyra-Mira, la charge commence : l'allumette qui frotte et s'embrase, la flamme qui s'enroule autour de la lame."""
    p = piste(1.4)
    poser(p, fondu(piece(SM["allumette"], 0.0 + 0.02 * variante, 1.0), 0.9), 0.0, 0.7)
    poser(p, fondu(montee(piece(SM["feu_vents"], 0.4 + 3.6 * variante, 1.8 + 3.6 * variante), 0.25), 1.3), 0.05, 0.5)
    poser(p, fondu(montee(braise(1.2, variante), 0.2), 1.1), 0.1, 0.3)
    return p


def hiro_pyra_tenue(variante):
    """La charge tient (une seconde, rejouee chaque seconde) : la lame qui flambe et crepite."""
    p = piste(1.1)
    poser(p, fondu(montee(piece(SM["feu_vents"], 4.0 + 1.1 * variante, 5.2 + 1.1 * variante), 0.1), 1.05), 0.0, 0.45)
    poser(p, fondu(braise(1.05, variante + 2), 1.0), 0.0, 0.45)
    return p


def hiro_pyra_fin(variante):
    """La charge s'arrete : la flamme qui s'eteint en sifflant."""
    p = piste(1.0)
    poser(p, fondu(montee(piece(SM["metal_eau"], 0.15 + 0.85 * variante, 1.0 + 0.85 * variante), 0.02), 0.7), 0.0, 0.4)
    poser(p, fondu(piece(SM["feu_vents"], 2.0, 2.8), 0.5)[::-1].copy(), 0.0, 0.2)
    return p


def hiro_pyra_max(variante):
    """La Puissance est pleine : une flambee, et une note claire."""
    p = piste(1.4)
    poser_crete(p, fondu(piece(TAKUMI["flamme_monte"]), 1.0), 0.2, 0.6)
    poser(p, tinte((7, 12)[variante], d=1.0), 0.18, 0.2)
    return p


def hiro_dash(variante):
    """Dash Explosif, le depart (Destruction) : Hiro s'arrache du sol dans un jet de flammes."""
    p = piste(1.4)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(SM["explosion_souffle"], 2.4, 3.6), 0.8), 0.15, 0.5)
    poser_crete(p, coupe(piece(SM["explosion"]), 0.3), 0.05, 0.35)
    poser(p, fondu(montee(piece(SM["feu_vents"], 0.4 + 4.0 * variante, 1.6 + 4.0 * variante), 0.05), 1.1), 0.0, 0.5)
    return p


def hiro_dash_vol(variante):
    """Hiro vole (une seconde, rejouee chaque seconde) : le jet de flammes qui le pousse."""
    p = piste(1.1)
    jet = piece(SM["feu_vents"], 9.0 + 1.0 * variante, 10.2 + 1.0 * variante)
    poser(p, fondu(montee(filtre(jet, "lowpass", 5000), 0.08), 1.05), 0.0, 0.6)
    poser(p, fondu(braise(1.05, variante + 1), 1.0), 0.0, 0.3)
    return p


def hiro_dash_fin(variante):
    """Le vol s'arrete avant 3 s (sans explosion) : le jet qui s'eteint."""
    p = piste(0.9)
    poser(p, fondu(glisse(piece(SM["feu_vents"], 9.5, 10.5), 1.0, 0.6), 0.7), 0.0, 0.45)
    poser(p, fondu(piece(SM["metal_eau"], 0.2, 0.9), 0.5), 0.05, 0.25)
    return p


def shoja_explosion(variante):
    """Une explosion de feu (le Dash Explosif, une petite grenade, les rafales de la grande, les Bulles Bouillantes)."""
    p = piste(1.8)
    explosion_feu(p, 0.02, 1.0, variante)
    return p


def shoja_explosion_grande(variante):
    """Une grande explosion de feu (la Grenade Enflammee a 40 Puissance et plus : 10 a 20 blocs)."""
    p = piste(2.6)
    explosion_feu(p, 0.02, 1.0, variante, grande=True)
    poser(p, fondu(filtre(piece(SM["nucleaire"], 1.0, 3.5), "lowpass", 1500), 2.2), 0.3, 0.35)
    return p


def hiro_grenade(variante):
    """Grenade Enflammee, le jet (Destruction) : une boule de feu qui part en grondant (l'explosion a son propre son)."""
    p = piste(1.3)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, fondu(piece(SM["sort_souffle"]), 0.9), 0.12, 0.6)
    poser(p, fondu(montee(piece(SM["feu_vents"], 1.2 + 2.5 * variante, 2.3 + 2.5 * variante), 0.05), 1.0), 0.0, 0.5)
    poser(p, fondu(filtre(piece(ED["magma"], 2.0, 3.0), "lowpass", 3000), 0.8), 0.05, 0.25)
    return p


def hiro_consumation(variante):
    """Consumation Ardente (Destruction) : Hiro brule de l'interieur (un battement, le feu qui monte et rugit)."""
    p = piste(1.8)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 400), 0.5), 0.05, 0.5)
    poser_fin(p, montee(piece(SM["feu_vents"], 0.3, 1.0), 0.4), 0.5, 0.4)
    poser_crete(p, fondu(piece(TAKUMI["feu_grondant"]), 1.2), 0.5, 0.55)
    poser(p, fondu(braise(1.2, variante + 3), 1.1), 0.5, 0.3)
    return p


DETONATION = 0.5       # Detonation Imminente : le cratere commence a 10 ticks, un anneau par tick (rayon 25 a 1,75 s)


def hiro_ult(variante):
    """Detonation Imminente (ultime, Destruction) : le feu se ramasse, puis tout eclate a 0,5 s ; Hiro est projete en
    l'air (le cratere qui se creuse a son propre son)."""
    p = piste(3.2)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser_fin(p, montee(piece(SM["explosion_souffle"], 1.6, 3.05), 0.4), DETONATION, 0.5)
    poser_crete(p, fondu(piece(SM["nucleaire"], 0.0, 3.0), 2.6), DETONATION, 0.9)
    poser_crete(p, fondu(piece(SM["explosion_profonde"]), 2.0), DETONATION, 0.6)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.8), 0.7), DETONATION + 0.05, 0.4)
    return p


def hiro_ult_cratere(variante):
    """Le cratere de 50 blocs se creuse (joue en son centre, entendu de loin) : six coups sourds qui s'eloignent, la
    terre qui gronde, puis le magma qui grésille."""
    p = piste(5.0)
    for k in range(6):
        t = DETONATION + 0.25 * k
        poser_crete(p, fondu(piece(SM["explosion_profonde"]), 1.0), t, 0.55 - 0.05 * k)
    poser(p, fondu(filtre(piece(SM["nucleaire"], 0.6, 4.6), "lowpass", 900), 3.8), DETONATION, 0.5)
    poser(p, fondu(montee(filtre(piece(ED["magma"], 1.0, 4.0), "lowpass", 2500), 0.5), 2.8), 1.6, 0.3)
    poser(p, fondu(montee(braise(3.0, variante + 4), 0.5), 2.8), 1.6, 0.25)
    return p


# Pinkou (Harmonie : les plantes) -----------------------------------------------------

def pinkou_cocon(variante):
    """Cocon Mortel (Harmonie) : la mousse et les feuilles se referment sur Pinkou et l'adversaire, l'interieur est
    etouffe ; le cocon tombe a 5 s."""
    d = COCON
    p = piste(d + 1.0)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    feuilles(p, 0.0, 1.0, variante, d=1.1)
    poser_crete(p, fondu(piece(SM["bois"]), 0.6), 0.5, 0.5)
    poser_crete(p, fondu(filtre(piece(MARTH["coup_sourd"], depuis_crete=True), "lowpass", 800), 0.6), 0.5, 0.4)
    dedans = filtre(boucle(piece(SM["charme"], 2.0, 7.5), d - 0.6), "lowpass", 900)
    dedans = montee(dedans, 0.4); dedans[-n_(0.4):] *= np.linspace(1, 0, n_(0.4))
    poser(p, dedans, 0.6, 0.3)
    feuilles(p, d, 0.8, variante + 1, d=0.9)
    return p


def pinkou_ronces(variante):
    """Armure de Ronces (Harmonie) : des ronces s'enroulent autour d'un allie (les tiges qui craquent, une harpe)."""
    p = piste(1.8)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    for k in range(3):
        poser_crete(p, coupe(vitesse(piece(SM["celeri"]), 1.0 + 0.12 * k), 0.12), 0.1 + 0.18 * k, 0.45)
    feuilles(p, 0.05, 0.8, variante, d=0.8)
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 1.3), 0.15, 0.3)
    return p


def pinkou_ronces_coup(variante):
    """Un adversaire frappe un allie sous l'Armure de Ronces (joue sur lui) : les epines le piquent."""
    p = piste(0.7)
    poser_crete(p, coupe(vitesse(piece(SM["celeri"]), (1.1, 0.95)[variante]), 0.1), 0.02, 0.7)
    poser(p, fondu(filtre(piece(SM["chou"], 0.6, 1.0), "highpass", 600), 0.35), 0.02, 0.4)
    return p


def pinkou_vigne(variante):
    """Vigne Incapacitante (Harmonie) : des vignes couvrent le sol sur 5x5 en rampant, et leur poison bouillonne."""
    p = piste(1.8)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF * 0.5)
    feuilles(p, 0.0, 1.0, variante + 1, d=1.3)
    poser(p, fondu(montee(piece(BS["roule_bois"], 0.2 + 0.8 * variante, 1.6 + 0.8 * variante), 0.1), 1.3), 0.05, 0.4)
    poser(p, fondu(piece(UNO["gelee"], 0.25, 1.05), 0.7), 0.5, 0.35)
    return p


def pinkou_ult(variante):
    """Nature Eternelle (ultime, Harmonie) : un enorme cocon pousse autour de Pinkou et les ronces couvrent le sol sur
    12 blocs (le bois qui craque, les feuilles en vague, un accord qui s'ouvre)."""
    p = piste(3.2)
    poser(p, sceau("harmonie"), 0.0, SCEAU_ACTIF)
    feuilles(p, 0.0, 1.0, variante, d=1.6)
    feuilles(p, 0.4, 0.8, variante + 1, d=1.6)
    for k in range(3):
        poser_crete(p, fondu(vitesse(piece(SM["bois"]), 0.85 + 0.1 * k), 0.6), 0.3 + 0.3 * k, 0.45)
    poser(p, fondu(montee(piece(SM["charme"], 4.0, 7.6), 0.3), 2.8), 0.2, 0.45)
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 2.2), 0.3, 0.35)
    for k, st in enumerate((0, 4, 7, 12)):
        poser(p, tinte(st - 12, d=1.6), 0.6 + 0.15 * k, 0.12)
    return p


def pinkou_ult_nature(variante):
    """La nature tient 15 s (jouee au centre) : un souffle de feuilles et le charme qui chatoie, puis tout retombe."""
    d = NATURE
    p = piste(d + 0.6)
    charme = montee(boucle(piece(SM["charme"], 2.2, 7.6), d), 1.0)
    charme[-n_(1.5):] *= np.linspace(1, 0, n_(1.5)) ** 1.5
    poser(p, filtre(charme, "lowpass", 4000), 0.0, 0.35)
    for k in range(int(d) // 3):
        feuilles(p, 1.0 + 3.0 * k, 0.4, variante + k, d=1.0)
    return p


# Aida (Nihilite : l'eau) --------------------------------------------------------------

def aida_jet(variante):
    """Lacerateurs Aqueux (clic droit, Nihilite) : un jet d'eau sous pression sur 5 blocs."""
    p = piste(1.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, fondu(vitesse(piece(EAU["jet"]), (1.1, 1.0)[variante]), 0.9), 0.08, 0.7)
    poser_crete(p, fondu(piece(ED["eclaboussure"], 0.0, 1.2), 0.9), 0.2, 0.4)
    poser(p, fondu(montee(filtre(piece(EAU["versee"], 2.0 + 3.0 * variante, 3.0 + 3.0 * variante), "highpass", 600), 0.03), 0.6), 0.02, 0.35)
    return p


def aida_bulle(variante):
    """Bulle d'eau (Nihilite) : une bulle se forme devant Aida et tremble (un blop, l'eau qui ondule)."""
    p = piste(1.2)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.8), 0.05, 0.6)
    poser(p, fondu(glisse(tinte((-5, -3)[variante], d=0.4), 0.7, 1.2), 0.35), 0.05, 0.2)
    return p


def aida_bulle_piege(variante):
    """Un adversaire touche une bulle (joue sur lui) : elle l'avale, tout est etouffe 3 s, puis elle eclate."""
    p = piste(3.6)
    poser_crete(p, fondu(piece(EAU["plongeon"]), 1.0), 0.05, 0.7)
    sous = filtre(boucle(piece(EAU["flot"], 0.5 + 0.5 * variante, 3.5 + 0.5 * variante), 2.9), "lowpass", 700)
    poser(p, fondu(montee(sous, 0.1), 2.9), 0.1, 0.4)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.6), 3.0, 0.5)
    return p


def aida_clone(variante):
    """Clone d'eau (Nihilite) : l'eau s'enroule autour d'Aida et la couvre pour 5 s."""
    p = piste(1.8)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(tourne(piece(EAU["flot"], 1.0 + 0.6 * variante, 2.6 + 0.6 * variante), f=2.5, fond=0.5), 0.15), 1.5), 0.0, 0.55)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.8), 0.3, 0.35)
    return p


def aida_clone_esquive(variante):
    """Le coup traverse le clone d'eau : Aida eclate en eau et reapparait derriere l'attaquant."""
    p = piste(1.2)
    poser_crete(p, fondu(piece(ED["eclaboussure"], 0.0, 1.0), 0.8), 0.03, 0.7)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.2), 0.12), 0.12, 0.45)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.6), 0.2, 0.4)
    return p


def aida_eponge(variante):
    """Eponge Capacitive (passif) : l'eponge absorbe le mauvais effet et le renvoie (une eponge pressee, un blop)."""
    p = piste(1.0)
    a = (1.0, 3.0)[variante]
    poser(p, fondu(piece(SM["tomate"], a, a + 0.4), 0.35), 0.0, 0.6)
    poser_crete(p, fondu(vitesse(piece(EAU["liquide"]), 1.2), 0.5), 0.3, 0.45)
    return p


def aida_ult(variante):
    """Pluie bouillante (ultime, Nihilite) : l'eau se met a bouillir et a siffler, et la pluie tombe sur toute la carte
    pendant 10 s (la pluie elle-meme est celle de Minecraft)."""
    p = piste(3.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(montee(bouillon(3.0, variante), 0.4), 2.9), 0.0, 0.55)
    poser_crete(p, fondu(piece(ED["eau_impact"], 0.0, 1.6), 1.4), 0.6, 0.6)
    poser(p, fondu(montee(piece(ED["eau_sort"], 0.1, 2.8), 0.2), 2.6), 0.3, 0.45)
    return p


def aida_ult_brulure(variante):
    """La pluie bouillante brule un adversaire (une fois par seconde, sur lui) : un grésillement."""
    p = piste(1.0)
    poser(p, fondu(montee(bouillon(0.8, variante + 1), 0.02), 0.7), 0.0, 0.6)
    poser(p, fondu(piece(YANG["gresille"], 0.1, 0.8), 0.6), 0.0, 0.35)
    return p


# Crystal (Nihilite : le cristal qu'elle paie de sa vie) -------------------------------

def crystal_prix(variante):
    """Crystal paie un pouvoir de sa vie (sur elle) : le cristal qui se fend en elle, un battement sourd."""
    p = piste(1.0)
    poser_crete(p, coupe(piece(SM["glace_casse"], 0.9 + 0.65 * variante, 1.9 + 0.65 * variante), 0.25), 0.05, 0.6)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 350), 0.5), 0.1, 0.55)
    return p


def crystal_lance(variante):
    """Lance Adamante (clic droit, Nihilite) : la lance se brise en eclats et sa malediction part vers l'ennemi le plus
    proche (elle revient a 5 s, avec son propre son)."""
    p = piste(1.5)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 0.9), 0.05, 0.6)
    poser_crete(p, fondu(piece(SM["glace_coup"], 0.0, 1.2), 0.9), 0.05, 0.45)
    poser(p, fondu(vitesse(piece(SM["sort_souffle"]), 0.8), 0.9), 0.15, 0.35)
    return p


def crystal_lance_impact(variante):
    """La malediction de la Lance Adamante touche (Wither II, joue sur l'ennemi) : un tintement sombre qui se fend."""
    p = piste(1.6)
    poser(p, fondu(piece(SM["cloches_sombres"], 7.0 + 2.0 * variante, 8.6 + 2.0 * variante), 1.4), 0.0, 0.5)
    poser_crete(p, coupe(piece(SM["glace_fissure"], 0.3, 1.4), 0.4), 0.05, 0.45)
    poser(p, tinte(-6, d=1.0), 0.05, 0.15)
    return p


def crystal_lance_retour(variante):
    """La Lance Adamante se reforme (5 s plus tard) : les eclats qui se rassemblent, une note."""
    p = piste(1.2)
    poser_fin(p, montee(piece(TAKUMI["eclats_verre"], 1.0, 2.0)[::-1].copy(), 0.3), 0.5, 0.45)
    poser(p, tinte((0, 7)[variante], d=0.7), 0.5, 0.2)
    return p


def crystal_patin(variante):
    """Patin a glace (Nihilite ; Speed III 5 s) : la glace se forme sous Crystal et elle file en patinant, une traînee
    de cristal qui chante derriere elle."""
    d = PATIN
    p = piste(d + 0.8)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(SM["glace_coup"], 0.0, 1.2), 1.0), 0.05, 0.5)
    trainee = montee(boucle(piece(SM["glace_melodique"], 0.1 + 2.0 * variante, 7.8), d), 0.3)
    trainee[-n_(0.6):] *= np.linspace(1, 0, n_(0.6)) ** 1.5
    poser(p, filtre(trainee, "highpass", 500), 0.1, 0.4)
    for k in range(5):
        poser_crete(p, coupe(filtre(piece(SM["glace_texture"], 0.0, 1.0), "highpass", 1500), 0.3), 0.6 + 0.9 * k, 0.3)
    return p


def crystal_cristal(variante):
    """Crystallization (Nihilite) : Crystal tend la main, le cristal file vers l'ennemi le plus proche (il se forme
    sur lui avec son propre son)."""
    p = piste(1.3)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser_crete(p, fondu(piece(TAKUMI["cristal"]), 0.9), 0.12, 0.6)
    poser(p, tinte((4, 7)[variante], d=0.6), 0.1, 0.15)
    return p


def crystal_cristal_impact(variante):
    """Le cristal enferme l'ennemi 3 s (joue sur lui) : il pousse en craquant autour de lui et se fige."""
    p = piste(1.8)
    poser(p, fondu(montee(piece(SM["glace_brute"], 0.9, 1.8), 0.1), 0.9), 0.0, 0.55)
    poser_crete(p, fondu(piece(SM["glace_ecrase"], 0.5, 1.8), 1.0), 0.75, 0.6)
    poser(p, fondu(piece(SM["glace_melodique"], 3.0 + 2.0 * variante, 4.4 + 2.0 * variante), 1.1), 0.7, 0.3)
    poser(p, tinte(0, d=1.0), 0.75, 0.15)
    return p


def crystal_surcharge(variante):
    """Surcharge de Flux (Nihilite) : le cristal se charge d'un flux qui monte et vibre, puis le decharge (l'impact a
    son propre son)."""
    p = piste(1.6)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF * 0.5)
    poser(p, fondu(montee(piece(TAKUMI["scintillement"], 0.5, 1.6), 0.3), 1.0), 0.0, 0.4)
    poser_fin(p, montee(glisse(tinte(-12, d=0.6), 0.8, 1.2), 0.3), 0.55, 0.25)
    poser_crete(p, fondu(piece(SM["magie"], 0.0, 1.2), 0.9), 0.55, 0.5)
    return p


def crystal_surcharge_impact(variante):
    """La Surcharge touche (Lenteur, Faiblesse, Wither II ; joue sur l'ennemi) : le flux qui eclate en eclats sombres."""
    p = piste(1.4)
    poser_crete(p, fondu(piece(TAKUMI["eclats_verre"], 0.0, 1.0), 0.9), 0.05, 0.5)
    poser(p, fondu(piece(SM["cloches_sombres"], 11.0 + 1.5 * variante, 12.4 + 1.5 * variante), 1.2), 0.0, 0.45)
    poser(p, tinte(-11, d=0.9), 0.05, 0.15)
    return p


def crystal_ult(variante):
    """Oeil pour Oeil (ultime, Nihilite) : Crystal paie 8 coeurs, un oeil de cristal s'ouvre sur toute la carte (des
    cloches sombres, le cristal qui se brise de partout, un grave)."""
    p = piste(3.4)
    poser(p, sceau("nihilite"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(montee(piece(SM["cloches_sombres"], 6.0, 9.2), 0.2), 3.0), 0.0, 0.55)
    poser_crete(p, fondu(piece(SM["glace_ecrase"], 0.5, 2.0), 1.3), 0.4, 0.6)
    poser_crete(p, fondu(piece(TAKUMI["verre_brise"]), 1.0), 0.45, 0.45)
    poser(p, fondu(piece(SM["glace_melodique"], 1.0, 3.6), 2.4), 0.5, 0.3)
    poser(p, note_la(-24, d=2.4, coupure=150), 0.4, 0.25)
    return p


def crystal_ult_marque(variante):
    """Oeil pour Oeil frappe un adversaire (sur lui) : l'oeil le regarde (un tintement sombre, le cristal qui se fend)."""
    p = piste(1.6)
    poser(p, fondu(piece(SM["cloches_sombres"], 9.0 + 1.5 * variante, 10.4 + 1.5 * variante), 1.3), 0.0, 0.5)
    poser_crete(p, coupe(piece(SM["glace_fissure"], 0.3, 1.4), 0.3), 0.1, 0.4)
    return p


# Les Synergies -------------------------------------------------------------------

def syn_hiro_pinkou(variante):
    """Pardon Temporaire (Hiro et Pinkou) : une cage de bois tombe sur tous les ennemis a 50 blocs (les planches qui
    claquent), et les coups du duo s'embrasent."""
    p = piste(2.4)
    sceau_duo(p, "destruction", "harmonie")
    for k in range(4):
        poser_crete(p, fondu(vitesse(piece(SM["bois"]), 0.8 + 0.08 * k), 0.6), 0.1 + 0.12 * k, 0.6)
    poser_crete(p, fondu(piece(BS["baton"], 0.0, 0.8), 0.6), 0.5, 0.4)
    poser(p, fondu(montee(piece(SM["feu_vents"], 0.4, 1.8), 0.2), 1.4), 0.5, 0.4)
    return p


def syn_hiro_pinkou_fin(variante):
    """La cage du Pardon Temporaire se defait a 20 s : le bois qui craque et tombe."""
    p = piste(1.4)
    for k in range(3):
        poser_crete(p, fondu(vitesse(piece(SM["bois"]), 0.9 - 0.08 * k), 0.5), 0.05 + 0.15 * k, 0.5)
    poser(p, fondu(piece(SM["baton"], 0.3, 1.3), 0.9), 0.1, 0.3)
    return p


def syn_aida_hiro(variante):
    """Bulles Bouillantes (Hiro et Aida) : dix bulles d'eau bouillante apparaissent a 50 blocs (des blops, l'eau qui
    siffle)."""
    p = piste(2.4)
    sceau_duo(p, "destruction", "nihilite")
    for k in range(4):
        poser_crete(p, fondu(vitesse(piece(EAU["liquide"]), 0.9 + 0.1 * k), 0.5), 0.1 + 0.2 * k, 0.45)
    poser(p, fondu(montee(bouillon(1.8, variante), 0.3), 1.7), 0.2, 0.5)
    return p


def syn_crystal_hiro(variante):
    """Emprunt Douloureux (Hiro et Crystal) : Crystal paie, et le feu brule tous les ennemis a 50 blocs 10 s (un battement,
    le cristal qui se fend, le feu qui gronde)."""
    p = piste(2.4)
    sceau_duo(p, "destruction", "nihilite")
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 350), 0.5), 0.1, 0.55)
    poser_crete(p, coupe(piece(SM["glace_casse"], 0.9, 1.9), 0.3), 0.12, 0.45)
    poser_crete(p, fondu(piece(TAKUMI["feu_grondant"]), 1.4), 0.5, 0.55)
    poser(p, fondu(braise(1.6, variante), 1.5), 0.5, 0.3)
    return p


def syn_aida_pinkou(variante):
    """Tir Curatif (Pinkou et Aida) : 20 s de tirs qui soignent (une harpe, l'eau claire)."""
    p = piste(2.2)
    sceau_duo(p, "harmonie", "nihilite")
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 1.8), 0.1, 0.45)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.7), 0.2, 0.4)
    poser(p, fondu(montee(piece(SM["charme"], 4.0, 6.0), 0.2), 1.6), 0.2, 0.3)
    return p


def syn_aida_pinkou_tir(variante):
    """Un tir du Tir Curatif (toutes les 2 s) : un trait rose qui part en tintant."""
    p = piste(0.8)
    poser(p, gv_pew(variante, vit=3.2, d=0.25), 0.0, 0.3)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.4), 0.08), 0.04, 0.45)
    poser(p, tinte((12, 7)[variante], d=0.5), 0.02, 0.15)
    return p


def syn_crystal_pinkou(variante):
    """Souffrance Abregee (Pinkou et Crystal) : 1 minute sans payer de vie (un soulagement : un accord doux, le cristal
    qui chatoie)."""
    p = piste(2.4)
    sceau_duo(p, "harmonie", "nihilite")
    poser(p, fondu(montee(piece(SM["charme"], 3.5, 6.5), 0.3), 2.2), 0.0, 0.45)
    poser(p, fondu(piece(SM["glace_melodique"], 5.0, 7.0), 1.8), 0.2, 0.3)
    for k, st in enumerate((0, 4, 7)):
        poser(p, tinte(st, d=1.4), 0.3 + 0.12 * k, 0.12)
    return p


def syn_aida_crystal(variante):
    """Amitie Eternelle (Aida et Crystal) : l'eau enveloppe Crystal, intouchable 30 s (l'eau qui s'enroule, le cristal
    qui tinte)."""
    p = piste(2.4)
    sceau_duo(p, "nihilite", "nihilite")
    poser(p, fondu(montee(tourne(piece(EAU["flot"], 1.0, 3.0), f=1.5, fond=0.5), 0.2), 1.9), 0.0, 0.5)
    poser(p, fondu(piece(SM["glace_melodique"], 2.0, 4.0), 1.8), 0.3, 0.3)
    poser(p, tinte(7, d=1.2), 0.4, 0.15)
    return p


def shojas_memories():
    """Les sons de Shoja's Memories, refaits selon la bible et cales sur les animations : Hiro, Pinkou, Aida, Crystal,
    les explosions de feu communes et leurs six Synergies."""
    sons = {}
    D, H, N = "destruction", "harmonie", "nihilite"
    table = [
        ("shoja_explosion", shoja_explosion, "passif", D), ("shoja_explosion_grande", shoja_explosion_grande, "actif", D),
        ("hiro_pyra", hiro_pyra, "passif", D), ("hiro_pyra_tenue", hiro_pyra_tenue, "interface", D),
        ("hiro_pyra_fin", hiro_pyra_fin, "interface", D), ("hiro_pyra_max", hiro_pyra_max, "passif", D),
        ("hiro_dash", hiro_dash, "actif", D), ("hiro_dash_vol", hiro_dash_vol, "interface", D),
        ("hiro_dash_fin", hiro_dash_fin, "interface", D), ("hiro_grenade", hiro_grenade, "actif", D),
        ("hiro_consumation", hiro_consumation, "actif", D), ("hiro_ult", hiro_ult, "ultime", D),
        ("hiro_ult_cratere", hiro_ult_cratere, "actif", D),
        ("pinkou_cocon", pinkou_cocon, "actif", H), ("pinkou_ronces", pinkou_ronces, "actif", H),
        ("pinkou_ronces_coup", pinkou_ronces_coup, "passif", H), ("pinkou_vigne", pinkou_vigne, "actif", H),
        ("pinkou_ult", pinkou_ult, "ultime", H), ("pinkou_ult_nature", pinkou_ult_nature, "passif", H),
        ("aida_jet", aida_jet, "actif", N), ("aida_bulle", aida_bulle, "actif", N),
        ("aida_bulle_piege", aida_bulle_piege, "passif", N), ("aida_clone", aida_clone, "actif", N),
        ("aida_clone_esquive", aida_clone_esquive, "passif", N), ("aida_eponge", aida_eponge, "passif", N),
        ("aida_ult", aida_ult, "ultime", N), ("aida_ult_brulure", aida_ult_brulure, "passif", N),
        ("crystal_prix", crystal_prix, "passif", N), ("crystal_lance", crystal_lance, "actif", N),
        ("crystal_lance_impact", crystal_lance_impact, "passif", N), ("crystal_lance_retour", crystal_lance_retour, "interface", N),
        ("crystal_patin", crystal_patin, "actif", N), ("crystal_cristal", crystal_cristal, "actif", N),
        ("crystal_cristal_impact", crystal_cristal_impact, "passif", N), ("crystal_surcharge", crystal_surcharge, "actif", N),
        ("crystal_surcharge_impact", crystal_surcharge_impact, "passif", N), ("crystal_ult", crystal_ult, "ultime", N),
        ("crystal_ult_marque", crystal_ult_marque, "passif", N),
        ("syn_hiro_pinkou", syn_hiro_pinkou, "ultime", D), ("syn_hiro_pinkou_fin", syn_hiro_pinkou_fin, "interface", D),
        ("syn_aida_hiro", syn_aida_hiro, "ultime", N), ("syn_crystal_hiro", syn_crystal_hiro, "ultime", D),
        ("syn_aida_pinkou", syn_aida_pinkou, "ultime", H), ("syn_aida_pinkou_tir", syn_aida_pinkou_tir, "passif", H),
        ("syn_crystal_pinkou", syn_crystal_pinkou, "ultime", H), ("syn_aida_crystal", syn_aida_crystal, "ultime", N),
    ]
    for v in range(2):
        for cle, recette, rang, voie in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, voie)
    return sons


# ============================================================ Les solitaires : le Drifter et Shoja
# Le Drifter (Chasse) : six pistolets, la lumiere dure, le Chain Dash, la grenade, Judgement (une enclume geante).
# Shoja (Destruction) : l'Epee de l'Ego, l'arbre (une capacite par son, en six elements), Couronne Angelique ou
# Araignee Malefique, Dieu du monde ou Dieu des enfers.

JUDGEMENT = 0.35       # Judgement : l'enclume tombe de 12 blocs en 7 ticks


def bips(p, t0, n, pas, st=12, g=0.3):
    """n bips courts en la, espaces de pas secondes."""
    for k in range(n):
        poser(p, note_la(st, d=0.08, coupure=1500), t0 + pas * k, g)


def drifter_hardlight(variante):
    """Hard Light, l'attaque circulaire (clic droit, Chasse) : la lame de lumiere dure tourne autour du Drifter."""
    p = piste(1.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.4)
    for k in range(2):
        poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (1.0, 0.9)[variante] + 0.12 * k), 0.15), 0.08 + 0.1 * k, 0.55)
    poser(p, fondu(accorde(piece(VALO["lumiere"], 0.0, 1.2), 294.0, 440.0), 1.0), 0.05, 0.3)
    poser(p, fondu(piece(TAKUMI["scintillement"], 0.5, 1.4), 0.8), 0.1, 0.2)
    return p


def drifter_renvoi(variante):
    """Hard Light renvoie un projectile (sur le Drifter) : la lumiere qui le frappe et le relance."""
    p = piste(0.9)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "highpass", 1200), 0.1), 0.02, 0.6)
    poser(p, note_la((12, 19)[variante], d=0.5, coupure=1500), 0.02, 0.3)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.4), 0.1), 0.06, 0.45)
    return p


def drifter_pistol(variante):
    """Le Pistol : un tir net."""
    return arme_tir("pistolet", variante)


def drifter_zeliska_charge(variante):
    """La Zeliska charge (2 s, le Drifter immobile) : le canon qui monte en sifflant (le tir a son propre son)."""
    p = piste(2.1)
    poser_fin(p, montee(piece(VALO["charge"], 0.0, 1.1), 0.3), 2.0, 0.5)
    gen = glisse(accorde(piece(GV["generateur"], 0.3, 2.8), 2208.0, 880.0), 0.6, 1.3)
    poser(p, montee(gen[:n_(2.0)], 0.5), 0.0, 0.25)
    bips(p, 0.5, 3, 0.5, st=0, g=0.2)
    return p


def drifter_zeliska(variante):
    """La Zeliska tire (a 2 s) : une detonation lourde, son echo."""
    p = arme_tir("sniper", variante)
    poser_crete(p, fondu(piece(SM["explosion"]), 0.8), 0.02, 0.4)
    return p


def drifter_shotgun(variante):
    """Le Diamond Shotgun : trois balles d'un coup."""
    return arme_tir("pompe", variante)


def drifter_blunderbuss(variante):
    """Le Blunderbuss : cinq balles eparpillees, un recul qui cloue le Drifter 1 s."""
    p = arme_tir("pompe", variante + 1)
    poser_crete(p, fondu(piece(EPINE["sub"]), 0.8), 0.02, 0.5)
    for k in range(4):
        poser(p, gv_pew(k, vit=2.6 + 0.2 * k, d=0.15), 0.03 + 0.03 * k, 0.12)
    return p


def drifter_impact_railgun(variante):
    """L'Impact Railgun : une balle d'energie qui traverse (le claquement electrique, un grave)."""
    p = piste(1.0)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 0.8), 0.02, 0.7)
    poser(p, gv_pew(variante, vit=1.4, d=0.6), 0.0, 0.45)
    poser_crete(p, gv_morsure(variante), 0.02, 0.4)
    return p


def drifter_railgun(variante):
    """Le Railgun : un trait presque invisible et instantane (un claquement sec et aigu, l'air dechire)."""
    p = piste(0.8)
    poser(p, gv_pew(variante, vit=3.6, d=0.25), 0.0, 0.5)
    poser_crete(p, coupe(filtre(piece(GV["sf_coup"], 0.0, 0.3), "highpass", 1500), 0.08), 0.01, 0.6)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.6), 0.08), 0.03, 0.45)
    return p


def drifter_change(variante):
    """Le Drifter change de pistolet (accroupi + clic) : l'arme rangee, l'autre armee."""
    p = piste(0.6)
    poser_crete(p, coupe(vitesse(piece(VALO["loquet"]), (1.1, 1.2)[variante]), 0.05), 0.02, 0.6)
    poser_crete(p, coupe(piece(VALO["mecanisme"]), 0.05), 0.2, 0.45)
    return p


def drifter_vide(variante):
    """Un pistolet vide : la gachette claque dans le vide."""
    p = piste(0.4)
    poser_crete(p, coupe(vitesse(piece(EPEE["declic"]), (1.2, 1.3)[variante]), 0.05), 0.02, 0.7)
    return p


def drifter_recharge(variante):
    """Tous les pistolets sont vides : ils se rechargent tous (les chargeurs qui claquent en place)."""
    p = piste(1.0)
    for k in range(3):
        poser_crete(p, coupe(vitesse(piece(VALO["mecanisme"]), 1.0 + 0.08 * k), 0.05), 0.05 + 0.15 * k, 0.45)
    poser_crete(p, coupe(vitesse(piece(EPEE["verrou"]), (1.0, 1.1)[variante]), 0.06), 0.55, 0.6)
    return p


def drifter_chain(variante):
    """Chain Dash (Chasse ; un dash de 5 blocs a chaque clic en rythme) : la ruee, et un temps en la (le rythme)."""
    p = piste(1.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.3)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), (1.1, 1.0)[variante]), 0.15), 0.08, 0.6)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.5), 0.4), 0.03, 0.35)
    poser(p, note_la((0, 7)[variante], d=0.3, coupure=800), 0.0, 0.2)
    return p


def drifter_chain_coup(variante):
    """Le Chain Dash percute un ennemi (2 coeurs) : le choc du corps."""
    p = piste(0.7)
    poser_crete(p, fondu(piece(RUBY["punch"], 0.05, 0.4), 0.3), 0.02, 0.7)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.4), 0.02, 0.4)
    return p


def drifter_chain_rate(variante):
    """Le rythme est rate : la chaine casse (15 s sans Chain Dash) - un maillon qui tombe, une note fausse."""
    p = piste(1.0)
    poser_crete(p, coupe(piece(EPEE["maillons"]), 0.3), 0.03, 0.5)
    poser(p, note_la(-6, d=0.6, coupure=300), 0.03, 0.2)
    return p


def drifter_grenade(variante):
    """Special Grenade (Chasse) : la goupille saute, la grenade est lancee."""
    p = piste(1.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF * 0.4)
    poser_crete(p, coupe(vitesse(piece(EPEE["declic"]), 1.2), 0.04), 0.02, 0.5)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.1), 0.12), 0.15, 0.5)
    return p


def drifter_grenade_sol(variante):
    """La grenade touche le sol (jouee la) : trois bips, puis elle explose a 0,95 s."""
    p = piste(2.6)
    poser_crete(p, coupe(filtre(piece(GV["sabre_metal"]), "lowpass", 4000), 0.08), 0.02, 0.4)
    bips(p, 0.25, 3, 0.25, st=12, g=0.3)
    explosion_feu(p, 0.95, 1.0, variante)
    return p


def drifter_judgement(variante):
    """Judgement tombe (joue sous lui, entendu de loin) : une presence sombre, l'enclume geante qui siffle en tombant
    de 12 blocs, et l'ecrasement a 0,35 s."""
    p = piste(2.6)
    poser(p, fondu(montee(piece(BS["braam_sombre"], 0.15, 2.4), 0.05), 2.0), 0.0, 0.35)
    chute = glisse(filtre(piece(RUBY["sifflement"], 0.1, 0.6), "highpass", 800), 1.3, 0.8)
    poser_fin(p, montee(chute, 0.05), JUDGEMENT, 0.4)
    poser_crete(p, piece(CORRIN["enclume"], depuis_crete=True)[:n_(2.0)], JUDGEMENT, 0.8)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.4), JUDGEMENT, 0.6)
    poser_crete(p, fondu(piece(ED["eboulis"], 0.8, 2.6), 1.5), JUDGEMENT + 0.05, 0.3)
    return p


def drifter_hallucination(variante):
    """Le Drifter hallucine Judgement (sante sous 20) : des murmures, l'ombre de l'enclume."""
    p = piste(2.4)
    poser(p, fondu(montee(piece(BS["murmure"], 0.1, 2.3), 0.2), 2.0), 0.0, 0.45)
    poser(p, fondu(filtre(piece(CORRIN["enclume"], depuis_crete=True), "lowpass", 600), 1.6), 0.4, 0.3)
    return p


def drifter_ult(variante):
    """Affronter ses demons (ultime, Chasse) : le Drifter appelle Judgement sur l'ennemi le plus proche (un appel
    sombre, un glas ; l'enclume a son propre son)."""
    p = piste(2.4)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(montee(piece(BS["braam_sombre"], 0.15, 2.4), 0.05), 2.0), 0.05, 0.5)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 4.0), 702.0, 220.0), 2.0), 0.1, 0.4)
    return p


def drifter_burst(variante):
    """Monde en Ruine (Burst) : le Drifter entraine ses adversaires dans l'arene finale (le monde qui se dechire, un
    grand coup sourd, le vent des ruines)."""
    p = piste(3.0)
    poser(p, sceau("chasse"), 0.0, SCEAU_ACTIF)
    poser_fin(p, montee(piece(UNO["portail_sombre"], 0.8, 2.6), 0.3), 0.6, 0.5)
    poser_crete(p, fondu(piece(SM["explosion_profonde"]), 1.8), 0.6, 0.6)
    poser_crete(p, piece(CORRIN["enclume"], depuis_crete=True)[:n_(2.0)], 0.6, 0.4)
    poser(p, fondu(montee(filtre(piece(RUBY["tempete"], 4.0, 6.4), "lowpass", 2000), 0.3), 2.2), 0.6, 0.35)
    return p


# Shoja (Destruction) -------------------------------------------------------------------

def shoja_ego(variante):
    """Epee de l'Ego (passif) : l'epee de Shoja prend les enchantements de l'arme du premier tue (la lame qui sonne,
    une harpe)."""
    p = piste(1.8)
    poser(p, note_la(0, d=1.2, coupure=600), 0.0, 0.3)
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 1.4), 0.05, 0.45)
    poser(p, fondu(piece(TAKUMI["scintillement"], 0.5, 1.8), 1.2), 0.1, 0.3)
    return p


def shoja_arbre(variante):
    """L'arbre des capacites s'ouvre : des feuilles, un charme."""
    p = piste(1.0)
    feuilles(p, 0.0, 0.6, variante, d=0.6)
    poser(p, fondu(piece(SM["charme"], 4.5, 5.6), 0.8), 0.05, 0.35)
    return p


def shoja_arbre_equipe(variante):
    """Une capacite de l'arbre est equipee : une note claire."""
    p = piste(0.8)
    poser(p, note_la((7, 12)[variante], d=0.6, coupure=800), 0.0, 0.4)
    poser(p, fondu(piece(TAKUMI["scintillement"], 0.5, 1.2), 0.6), 0.0, 0.25)
    return p


def shoja_ult(variante):
    """Couronne Angelique | Araignee Malefique, le lancement (ultime, Destruction ; la forme a son propre son)."""
    p = piste(1.6)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser_fin(p, montee(piece(RUBY["souffle_air"], 0.0, 0.8)[::-1].copy(), 0.2), 0.4, 0.4)
    return p


def shoja_ult_couronne(variante):
    """Couronne Angelique (plus de 5 coeurs) : une couronne de lumiere, des ailes, elle s'envole (20 s de vol)."""
    p = piste(3.0)
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 2.4), 0.0, 0.45)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 2.4), 294.0, 440.0), 0.1), 2.2), 0.05, 0.4)
    poser(p, fondu(accorde(piece(UNO["bol"], 2.85, 6.0), 290.0, 440.0), 2.4), 0.1, 0.3)
    for k in range(2):
        poser_crete(p, coupe(vitesse(piece(AILES["battement"], depuis_crete=True), 1.2), 0.3), 0.6 + 0.6 * k, 0.35)
    return p


def shoja_ult_araignee(variante):
    """Araignee Malefique (5 coeurs ou moins) : des pattes qui grouillent, une presence sombre (Force IV, elle perd sa
    vie)."""
    p = piste(3.0)
    poser(p, fondu(montee(piece(ED["insecte"], 0.0, 2.4), 0.05), 2.2), 0.0, 0.55)
    poser(p, fondu(montee(piece(BS["braam_sombre"], 0.15, 2.8), 0.05), 2.4), 0.1, 0.45)
    poser(p, note_la(-18, d=2.0, coupure=150), 0.1, 0.25)
    return p


def shoja_burst_monde(variante):
    """Dieu du monde (Burst, plus de 5 coeurs) : Shoja s'immobilise dans la lumiere (la vie gagnee a 10 s a son propre
    son)."""
    p = piste(3.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(montee(accorde(piece(VALO["lumiere"], 0.0, 2.6), 294.0, 220.0), 0.2), 2.4), 0.0, 0.5)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 4.4), 702.0, 440.0), 2.6), 0.1, 0.4)
    poser(p, fondu(piece(MARTH["cloches"], 7.4, 9.6), 2.0), 0.4, 0.3)
    return p


def shoja_burst_vie(variante):
    """Dieu du monde, 10 s plus tard : Shoja gagne une vie (un accord qui monte et s'ouvre)."""
    p = piste(2.2)
    for k, st in enumerate((0, 4, 7, 12)):
        poser(p, note_la(st - 12, d=1.4, coupure=400), 0.1 * k, 0.2)
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 1.8), 0.0, 0.45)
    poser_crete(p, fondu(piece(TAKUMI["eclat_puissance"]), 1.2), 0.4, 0.4)
    return p


def shoja_burst_enfers(variante):
    """Dieu des enfers (Burst, 5 coeurs ou moins) : Shoja perd 4 coeurs pour toujours, le feu des ames la prend (un
    braam, le feu qui rugit, un grave)."""
    p = piste(3.0)
    poser(p, sceau("destruction"), 0.0, SCEAU_ACTIF)
    poser(p, fondu(montee(piece(BS["braam_sombre"], 0.15, 3.0), 0.05), 2.6), 0.0, 0.55)
    poser_crete(p, fondu(piece(TAKUMI["feu_grondant"]), 1.6), 0.3, 0.55)
    poser(p, fondu(braise(2.4, variante), 2.2), 0.3, 0.3)
    poser(p, note_la(-24, d=2.4, coupure=150), 0.1, 0.25)
    return p


# L'arbre : un son par capacite active, par element ---------------------------------------------

def arbre(element, recette):
    """Une capacite de l'arbre : son effet, sur le sceau de la Destruction, la voie de Shoja."""
    def faire(variante):
        p = recette(variante)
        poser(p, sceau("destruction")[:len(p)], 0.0, SCEAU_ACTIF * 0.4)
        return p
    return faire


def feu_zone(variante, g, d):
    """Une zone qui s'enflamme (taille g)."""
    p = piste(d + 0.4)
    poser(p, fondu(piece(SM["allumette"], 0.0, 1.0), 0.8), 0.0, 0.5)
    poser(p, fondu(montee(piece(SM["feu_vents"], 0.4 + 3.6 * variante, 0.4 + 3.6 * variante + d), 0.15), d), 0.05, 0.4 * g)
    poser(p, fondu(montee(braise(d, variante), 0.1), d), 0.1, 0.35 * g)
    return p


def t_inflammation(v): return feu_zone(v, 0.8, 1.3)
def t_incendie(v): return feu_zone(v, 1.2, 1.8)


def t_explosion_infernale(v):
    p = piste(1.3)
    poser_crete(p, fondu(piece(TAKUMI["gerbe_feu"]), 1.0), 0.15, 0.6)
    poser(p, fondu(montee(piece(SM["feu_vents"], 1.0, 2.1), 0.05), 1.0), 0.0, 0.45)
    return p


def shoja_infernale_impact(variante):
    """La boule de feu de l'Explosion Infernale touche : une grande explosion de feu, la zone qui s'embrase."""
    p = piste(2.8)
    explosion_feu(p, 0.02, 1.0, variante, grande=True)
    poser(p, fondu(montee(piece(SM["feu_vents"], 5.0, 7.0), 0.1), 1.8), 0.3, 0.35)
    return p


def t_mer_de_magma(v):
    p = piste(3.2)
    poser(p, fondu(piece(EAU["versee"], 2.0 + 2.0 * v, 3.6 + 2.0 * v), 1.4), 0.0, 0.4)
    poser(p, fondu(montee(filtre(piece(ED["magma"], 1.0, 4.0), "lowpass", 2500), 0.3), 2.8), 0.1, 0.55)
    poser(p, fondu(montee(bouillon(2.6, v), 0.4), 2.6), 0.3, 0.35)
    return p


def t_absorption_ardente(v):
    p = piste(1.6)
    poser_fin(p, montee(piece(SM["feu_vents"], 0.3, 1.0)[::-1].copy(), 0.3), 0.5, 0.45)
    poser_crete(p, fondu(piece(TAKUMI["flamme_monte"]), 1.0), 0.5, 0.5)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 400), 0.4), 0.5, 0.45)
    return p


def t_brulure_instantanee(v):
    p = piste(1.2)
    poser(p, fondu(montee(bouillon(0.9, v), 0.02), 0.9), 0.0, 0.45)
    poser(p, fondu(piece(YANG["gresille"], 0.1, 1.0), 0.8), 0.0, 0.4)
    poser(p, note_la(-5, d=0.6, coupure=500), 0.0, 0.15)
    return p


def tir_eau(v, vit, g=1.0):
    p = piste(1.0)
    poser_crete(p, fondu(vitesse(piece(EAU["jet"]), vit), 0.7), 0.06, 0.6 * g)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.5), 0.1, 0.3)
    return p


def t_pistolet_a_eau(v): return tir_eau(v, 1.25)
def t_fusil_a_eau(v): return tir_eau(v, 1.0, 1.1)


def t_sniper_a_eau(v):
    p = tir_eau(v, 1.5)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.5), 0.1), 0.05, 0.5)
    poser_crete(p, coupe(filtre(piece(GV["sf_coup"], 0.0, 0.3), "highpass", 800), 0.08), 0.01, 0.4)
    return p


def t_pompe_a_eau(v):
    p = piste(1.4)
    for k in range(3):
        poser_crete(p, fondu(piece(ED["eclaboussure"], 0.0, 0.9), 0.6), 0.05 + 0.3 * k, 0.6)
        poser_crete(p, fondu(vitesse(piece(EAU["jet"]), 1.2), 0.5), 0.04 + 0.3 * k, 0.4)
    return p


def mine_eau(v, st):
    p = piste(1.0)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.6), 0.05, 0.6)
    poser(p, fondu(glisse(note_la(st, d=0.4, coupure=500), 0.8, 1.1), 0.35), 0.05, 0.2)
    return p


def t_mine_sousmarine(v): return mine_eau(v, -5)
def t_piege_meduse(v): return mine_eau(v, -2)
def t_bombe_poisson_globe(v): return mine_eau(v, -9)


def shoja_mine_explosion(variante):
    """Une mine d'eau de Shoja eclate sous un ennemi : une gerbe d'eau qui le frappe."""
    p = piste(1.6)
    poser_crete(p, fondu(piece(ED["eau_impact"], 0.0, 1.4), 1.2), 0.03, 0.7)
    poser_crete(p, fondu(piece(ED["eclaboussure"], 0.0, 1.2), 1.0), 0.05, 0.5)
    return p


def shoja_eau_impact(variante):
    """Un tir d'eau touche (Lenteur) : l'eau qui eclabousse."""
    p = piste(0.8)
    poser_crete(p, fondu(piece(EAU["impact"], 0.0, 0.7), 0.6), 0.02, 0.6)
    poser_crete(p, fondu(piece(EAU["liquide"]), 0.4), 0.05, 0.3)
    return p


def t_boule_electrifiante(v):
    p = piste(1.0)
    poser(p, gv_pew(v, vit=1.2, d=0.5), 0.0, 0.35)
    poser(p, fondu(filtre(piece(GV["arc_court"], 0.1, 0.9), "highpass", 800), 0.7), 0.02, 0.4)
    poser_crete(p, gv_morsure(v), 0.02, 0.4)
    return p


def t_rayon_electrique(v):
    p = piste(1.2)
    poser_crete(p, fondu(piece(GV["sort_elec"], 0.6, 2.0), 1.0), 0.1, 0.6)
    poser_crete(p, gv_morsure(v), 0.02, 0.5)
    return p


def t_scie_circulaire(v):
    p = piste(1.4)
    poser(p, fondu(montee(tourne(piece(GV["meule"], 0.1, 1.4), f=6.0, fond=0.4), 0.05), 1.2), 0.0, 0.5)
    poser(p, fondu(filtre(gv_crepite(1.2, v), "highpass", 1200), 1.1), 0.0, 0.3)
    return p


def t_sol_electrifiant(v):
    d = 5.0
    p = piste(d + 0.6)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.2), 0.03, 0.55)
    crep = montee(gv_crepite(d, v), 0.2); crep[-n_(0.6):] *= np.linspace(1, 0, n_(0.6)) ** 1.5
    poser(p, filtre(crep, "highpass", 600), 0.0, 0.4)
    ton = montee(gv_bourdon(d, v), 0.3); ton[-n_(0.6):] *= np.linspace(1, 0, n_(0.6)) ** 1.5
    poser(p, ton, 0.0, 0.3)
    for k in range(10):
        poser_crete(p, gv_morsure(k + v, 0.7), 0.05 + 0.5 * k, 0.25)
    return p


def t_foudroiement_circulaire(v):
    p = piste(1.6)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.4), 0.03, 0.7)
    poser_crete(p, coupe(piece(SIGNAL["tonnerre"], 0.0, 1.5), 0.4), 0.03, 0.4)
    poser_crete(p, gv_morsure(v), 0.03, 0.4)
    return p


def t_foudre_incontrolable(v):
    p = piste(1.6)
    poser_crete(p, fondu(piece(GV["souffle_crepitant"], 1.5, 3.2), 1.2), 0.1, 0.6)
    poser_crete(p, fondu(piece(GV["impact_tonal"]), 1.0), 0.05, 0.5)
    poser_crete(p, fondu(piece(RUBY["souffle_air"], 0.0, 0.7), 0.6), 0.08, 0.4)
    return p


def t_explosion_denergie(v):
    d = 5.0
    p = piste(d + 0.8)
    poser(p, fondu(montee(piece(GV["arc_montee"], 4.4, 6.0), 0.1), 1.2), 0.0, 0.45)
    corps = montee(piece(GV["puissance"], 2.0 + 6.0 * v, 2.0 + 6.0 * v + d), 0.3)
    corps[-n_(0.6):] *= np.linspace(1, 0, n_(0.6)) ** 1.5
    poser(p, corps, 0.0, 0.45)
    for k in range(10):
        poser_crete(p, gv_morsure(k + v, 0.8), 0.05 + 0.5 * k, 0.3)
    return p


def vent(v, g, d, vit=1.0):
    p = piste(d + 0.4)
    poser_crete(p, fondu(vitesse(piece(RUBY["souffle_air"]), vit), d), 0.06, 0.7 * g)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.0 + 0.2 * v, 1.0 + 0.2 * v + d), 0.02), d), 0.0, 0.5 * g)
    return p


def t_rafale_de_vent(v): return vent(v, 0.8, 0.8, 1.1)


def t_tornade_repoussante(v):
    p = vent(v, 1.0, 1.3, 0.85)
    poser(p, fondu(tourne(filtre(piece(RUBY["tempete"], 8.0, 9.4), "highpass", 200), f=4.0, fond=0.4), 1.2), 0.05, 0.4)
    return p


def t_oeil_du_cyclone(v):
    p = vent(v, 1.0, 1.6, 0.8)
    poser(p, fondu(montee(glisse(piece(RUBY["vent_rush"], 0.2, 1.8), 0.8, 1.3), 0.1), 1.5), 0.0, 0.5)
    return p


def aspire(v, g, d):
    p = piste(d + 0.5)
    poser_fin(p, montee(piece(RUBY["souffle_air"], 0.0, 0.8)[::-1].copy(), 0.2), d * 0.7, 0.6 * g)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.0 + 0.2 * v, 1.0 + 0.2 * v + d)[::-1].copy(), 0.1), d), 0.0, 0.4 * g)
    return p


def t_bourrasque_attirante(v): return aspire(v, 0.8, 0.9)
def t_cyclone_amenant(v): return aspire(v, 1.1, 1.2)


def t_attraction_lacerante(v):
    p = np.concatenate([aspire(v, 0.8, 1.0), np.zeros(n_(4.2))])
    for k in range(5):
        poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.2 + 0.05 * k), 0.12), 0.05 + 1.0 * k, 0.45)
    return p


def lame_vent(v, g):
    p = piste(1.2)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), (0.95, 0.88)[v]), 0.2), 0.08, 0.6 * g)
    poser(p, fondu(montee(piece(VALO["rafale"], 1.1, 1.9), 0.01), 0.7), 0.0, 0.45 * g)
    poser(p, fondu(montee(filtre(piece(RUBY["sifflement"], 0.1, 0.7), "highpass", 1200), 0.02), 0.5), 0.05, 0.3)
    return p


def t_vent_tranchant(v): return lame_vent(v, 0.85)


def t_tornade_destructrice(v):
    p = lame_vent(v, 1.1)
    poser(p, fondu(tourne(filtre(piece(RUBY["tempete"], 12.0, 13.0), "highpass", 300), f=5.0, fond=0.4), 0.9), 0.05, 0.35)
    return p


def t_epee_eventail(v):
    p = piste(1.6)
    poser(p, fondu(tourne(montee(piece(VALO["rafale"], 0.8, 2.0), 0.1), f=4.0, fond=0.4), 1.1), 0.0, 0.5)
    poser(p, note_la(0, d=1.2, coupure=600), 0.3, 0.25)
    poser_crete(p, coupe(vitesse(piece(RUBY["faux"]), 1.1), 0.15), 0.35, 0.4)
    return p


def shoja_armure_de_vent(variante):
    """Armure de Vent (passif) : une charge de vent annule un coup (le souffle qui le devie)."""
    p = piste(0.7)
    poser_crete(p, coupe(vitesse(piece(RUBY["souffle_air"]), 1.4), 0.2), 0.04, 0.6)
    poser_crete(p, coupe(vitesse(piece(GV["fouet_air"]), 1.3), 0.1), 0.05, 0.4)
    return p


def trou(v, g, d):
    p = piste(d + 0.6)
    poser_crete(p, fondu(piece(ED["terre_effondre"], 0.2, 0.2 + d), d), 0.05, 0.6 * g)
    poser(p, fondu(piece(ED["eboulis"], 0.8, 0.8 + d), d), 0.15, 0.4 * g)
    poser(p, fondu(montee(piece(ED["seisme"], 0.15, 0.15 + d), 0.1), d), 0.0, 0.35 * g)
    return p


def t_division_du_territoire(v): return trou(v, 0.8, 1.2)
def t_crevasse(v): return trou(v, 1.0, 1.8)


def t_puits_sans_fond(v):
    p = trou(v, 1.0, 1.6)
    poser(p, fondu(glisse(filtre(piece(ED["eboulis"], 1.0, 3.0), "lowpass", 2000), 1.0, 0.6), 1.8), 0.3, 0.35)
    return p


def t_soulevement_terrestre(v):
    p = piste(2.4)
    poser(p, fondu(montee(piece(ED["seisme"], 0.15, 2.2), 0.3), 2.0), 0.0, 0.55)
    poser_crete(p, fondu(piece(ED["terre_effondre"], 0.2, 1.4), 1.0)[::-1].copy(), 0.9, 0.4)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.8), 1.0, 0.45)
    return p


def portail(v, g, d):
    p = piste(d + 0.5)
    poser(p, fondu(montee(piece(UNO["portail_sombre"], 0.8, 0.8 + d), 0.2), d), 0.0, 0.55 * g)
    poser_crete(p, fondu(piece(BS["teleport"]), 0.9), d * 0.6, 0.45)
    return p


def t_nouvelle_dimension(v): return portail(v, 0.8, 1.4)
def t_espace_incapacitant(v): return portail(v, 1.0, 1.6)


def t_vide_interstellaire(v):
    p = portail(v, 1.1, 2.0)
    poser(p, note_la(-24, d=1.8, coupure=150), 0.2, 0.3)
    return p


def shoja_dimension(variante):
    """Un ennemi est envoye dans une autre dimension (joue la ou il disparait) : le portail qui l'avale."""
    p = piste(1.2)
    poser_crete(p, fondu(piece(BS["teleport"]), 0.9), 0.1, 0.6)
    poser(p, fondu(piece(UNO["portail_sombre"], 2.0, 3.0), 0.9), 0.0, 0.35)
    return p


def t_legere_suppression(v):
    p = piste(1.2)
    poser_crete(p, fondu(piece(EPINE["boom_sature"]), 0.8), 0.05, 0.45)
    poser(p, fondu(filtre(piece(UNO["portail_sombre"], 2.2, 3.0), "highpass", 500), 0.7), 0.0, 0.35)
    return p


def t_souffle_destructeur(v):
    p = piste(1.6)
    poser_crete(p, fondu(piece(EPINE["boom_sature"]), 1.2), 0.05, 0.6)
    poser_crete(p, fondu(piece(GV["coup_metal"], 1.1, 2.4), 1.0), 0.08, 0.4)
    poser(p, fondu(piece(EPEE["maillons"]), 0.8), 0.2, 0.3)
    return p


def t_incapacitation(v):
    p = piste(1.8)
    poser(p, fondu(montee(piece(ED["sortilege"], 0.35, 2.0), 0.1), 1.5), 0.0, 0.5)
    poser(p, note_la(-6, d=1.4, coupure=300), 0.1, 0.25)
    return p


def gel(v, g, d):
    p = piste(d + 0.8)
    poser(p, tic_tac(0.5, 1.4, 1.0 + 3.0 * v), 0.0, 0.4)
    poser_crete(p, coupe(piece(UNO["rouage_coup"]), 0.15), 0.4, 0.45)
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 1.6 + d), 702.0, 660.0 if g < 1 else 440.0 if g < 1.2 else 330.0), d), 0.4, 0.35 * g)
    poser(p, fondu(piece(UNO["echo_temps"], 3.0, 4.05), 1.0), 0.5, 0.25 * g)
    return p


def t_panne_dhorloge(v): return gel(v, 0.9, 1.2)
def t_boom_temporel(v): return gel(v, 1.1, 1.6)


def t_explosion_du_temps(v):
    p = gel(v, 1.3, 2.0)
    poser_crete(p, fondu(piece(EPINE["boom"]), 1.2), 0.4, 0.4)
    return p


def t_le_temps_est_incontrolable(v):
    p = gel(v, 1.1, 1.6)
    poser(p, glisse(tic_tac(1.2, 2.0, 8.0), 1.2, 0.7), 0.4, 0.3)
    return p


def t_lorem_ipsum(v):
    p = gel(v, 1.3, 2.0)
    poser(p, fondu(piece(BYLETH["feuillette"], 0.5, 2.0), 1.4), 0.4, 0.35)
    return p


def t_cogito_ergo_sum(v):
    p = gel(v, 1.1, 1.6)
    poser_crete(p, fondu(filtre(piece(TAKUMI["coeur"], 52.3, 53.0), "lowpass", 400), 0.5), 0.05, 0.5)
    return p


def rembobine(v, g):
    p = piste(1.6)
    tics = tic_tac(0.65, 4.0 + 0.5 * v, 2.0 + 6.0 * v)[::-1].copy()
    poser(p, glisse(tics, 0.8, 1.4), 0.0, 0.45)
    poser_fin(p, montee(piece(UNO["cloches_inverse"], 2.2, 3.75), 0.3), 0.65, 0.4 * g)
    poser(p, note_la((0, 4)[v], d=0.8), 0.65, 0.16)
    return p


def t_back_to_back(v): return rembobine(v, 0.9)


def t_tic_tac(v):
    p = rembobine(v, 1.0)
    poser(p, fondu(piece(MARTH["harpe"], depuis_crete=True), 0.9), 0.65, 0.3)
    return p


def t_ding_dong(v):
    p = rembobine(v, 1.0)
    p = np.concatenate([p, np.zeros(n_(1.6))])
    poser(p, fondu(accorde(piece(UNO["cloche"], 1.6, 4.0), 702.0, 330.0), 2.0), 0.65, 0.6)
    poser_crete(p, fondu(piece(MARTH["coup_sourd"], depuis_crete=True), 0.6), 0.65, 0.4)
    return p


ARBRE = {
    "inflammation": t_inflammation, "incendie": t_incendie, "explosion_infernale": t_explosion_infernale,
    "mer_de_magma": t_mer_de_magma, "absorption_ardente": t_absorption_ardente, "brulure_instantanee": t_brulure_instantanee,
    "pistolet_a_eau": t_pistolet_a_eau, "fusil_a_eau": t_fusil_a_eau, "sniper_a_eau": t_sniper_a_eau, "pompe_a_eau": t_pompe_a_eau,
    "mine_sousmarine": t_mine_sousmarine, "piege_meduse": t_piege_meduse, "bombe_poisson_globe": t_bombe_poisson_globe,
    "boule_electrifiante": t_boule_electrifiante, "rayon_electrique": t_rayon_electrique, "scie_circulaire": t_scie_circulaire,
    "sol_electrifiant": t_sol_electrifiant, "foudroiement_circulaire": t_foudroiement_circulaire,
    "foudre_incontrolable": t_foudre_incontrolable, "explosion_denergie": t_explosion_denergie,
    "rafale_de_vent": t_rafale_de_vent, "tornade_repoussante": t_tornade_repoussante, "oeil_du_cyclone": t_oeil_du_cyclone,
    "bourrasque_attirante": t_bourrasque_attirante, "cyclone_amenant": t_cyclone_amenant,
    "attraction_lacerante": t_attraction_lacerante, "vent_tranchant": t_vent_tranchant,
    "tornade_destructrice": t_tornade_destructrice, "epee_eventail": t_epee_eventail,
    "division_du_territoire": t_division_du_territoire, "crevasse": t_crevasse, "puits_sans_fond": t_puits_sans_fond,
    "soulevement_terrestre": t_soulevement_terrestre, "nouvelle_dimension": t_nouvelle_dimension,
    "espace_incapacitant": t_espace_incapacitant, "vide_interstellaire": t_vide_interstellaire,
    "legere_suppression": t_legere_suppression, "souffle_destructeur": t_souffle_destructeur, "incapacitation": t_incapacitation,
    "panne_dhorloge": t_panne_dhorloge, "boom_temporel": t_boom_temporel, "explosion_du_temps": t_explosion_du_temps,
    "le_temps_est_incontrolable": t_le_temps_est_incontrolable, "lorem_ipsum": t_lorem_ipsum,
    "cogito_ergo_sum": t_cogito_ergo_sum, "back_to_back": t_back_to_back, "tic_tac": t_tic_tac, "ding_dong": t_ding_dong,
}


def solos():
    """Les sons des solitaires refaits selon la bible : le Drifter (ses six pistolets, Hard Light, le Chain Dash, la
    grenade, Judgement, Monde en Ruine) et Shoja (l'Epee de l'Ego, une capacite de l'arbre par son, ses deux ultimes et
    ses deux Bursts)."""
    sons = {}
    C, D = "chasse", "destruction"
    table = [
        ("drifter_hardlight", drifter_hardlight, "actif", C), ("drifter_renvoi", drifter_renvoi, "passif", C),
        ("drifter_pistol", drifter_pistol, "passif", C), ("drifter_zeliska_charge", drifter_zeliska_charge, "passif", C),
        ("drifter_zeliska", drifter_zeliska, "passif", C), ("drifter_shotgun", drifter_shotgun, "passif", C),
        ("drifter_blunderbuss", drifter_blunderbuss, "passif", C), ("drifter_impact_railgun", drifter_impact_railgun, "passif", C),
        ("drifter_railgun", drifter_railgun, "passif", C), ("drifter_change", drifter_change, "interface", C),
        ("drifter_vide", drifter_vide, "interface", C), ("drifter_recharge", drifter_recharge, "interface", C),
        ("drifter_chain", drifter_chain, "actif", C), ("drifter_chain_coup", drifter_chain_coup, "passif", C),
        ("drifter_chain_rate", drifter_chain_rate, "interface", C), ("drifter_grenade", drifter_grenade, "actif", C),
        ("drifter_grenade_sol", drifter_grenade_sol, "passif", C), ("drifter_judgement", drifter_judgement, "actif", C),
        ("drifter_hallucination", drifter_hallucination, "passif", C), ("drifter_ult", drifter_ult, "ultime", C),
        ("drifter_burst", drifter_burst, "ultime", C),
        ("shoja_ego", shoja_ego, "passif", D), ("shoja_arbre", shoja_arbre, "interface", D),
        ("shoja_arbre_equipe", shoja_arbre_equipe, "interface", D), ("shoja_ult", shoja_ult, "ultime", D),
        ("shoja_ult_couronne", shoja_ult_couronne, "actif", D), ("shoja_ult_araignee", shoja_ult_araignee, "actif", D),
        ("shoja_burst_monde", shoja_burst_monde, "ultime", D), ("shoja_burst_vie", shoja_burst_vie, "actif", D),
        ("shoja_burst_enfers", shoja_burst_enfers, "ultime", D),
        ("shoja_infernale_impact", shoja_infernale_impact, "actif", D), ("shoja_mine_explosion", shoja_mine_explosion, "passif", D),
        ("shoja_eau_impact", shoja_eau_impact, "passif", D), ("shoja_armure_de_vent", shoja_armure_de_vent, "passif", D),
        ("shoja_dimension", shoja_dimension, "passif", D),
    ]
    for tid, recette in ARBRE.items():
        table.append((f"shoja_{tid}", arbre(tid, recette), "actif", D))
    for v in range(2):
        for cle, recette, rang, voie in table:
            sons[f"{cle}_{v + 1}"] = bible.ogive(recette(v), rang, voie)
    return sons


EXCEPTIONS_CORRIN = {"corrin_ult": "ultime", "corrin_ult_dragon": "ultime"}
COURSE = {
    "saut": f"{S20}/The Chris Alan - 8-Bit Complete SFX & UI/The Chris Alan - 8-Bit SFX & UI - Jump Delay.flac",
    "chute": f"{S20}/David Dumais Audio - 8-Bit Retro Game SFX Pack/8BitRetroSFXPack1_Contemporary_GameOver17.flac",
}
COURSE_LUFS = -13.0      # le volume des deux sons de la course : celui de l'ancien saut (l'ancienne chute, a -7, saturait)


def course():
    """Les deux sons de la course d'Anna (game/Runner.java), en 8 bits comme ses images : le saut et la chute. Ce ne
    sont pas des capacites : hors de la chaine commune, ils sont seulement mis a COURSE_LUFS."""
    sons = {}
    for nom, chemin in COURSE.items():
        x = des_l_attaque(piece(chemin), 0.02)
        f = n_(0.03)
        x[-f:] *= np.linspace(1, 0, f)
        x = x * 10 ** ((COURSE_LUFS - bible.mesure(x)) / 20)
        sons[f"runner_{nom}"] = np.where(np.abs(x) > 0.89, np.sign(x) * (0.89 + 0.1 * np.tanh((np.abs(x) - 0.89) / 0.1)), x)
    return sons


# Les sons qui avaient une couche synthetisee (le gaz, les papillons, les notes pures, le laser, les des, le drone, le
# sifflet, la course), refaits avec les enregistrements de REELS et de COURSE : licence -> les noms (sans _<n>).
SONS_REELS = {
    "snk": ("armin_regroupement", "armin_soutien_ruee", "eren_chaleur", "eren_charge", "eren_haine", "eren_t_charrette",
            "eren_t_colossal", "eren_titan_mort", "eren_titan_souffle", "eren_ult", "eren_ult_regen", "livai_assaut",
            "livai_charge", "livai_toupie", "livai_ult", "livai_ult_fonce", "mikasa_ult", "snk_odm", "snk_odm_vide",
            "snk_odm_vol"),
    "bloody_snow": ("kaze_risque", "netsu_ailes", "netsu_clone_coup", "netsu_papillons", "netsu_papillons_fin",
                    "netsu_papillons_retour", "netsu_ult", "netsu_ult_tp", "syn_hannah_netsu", "syn_kaze_netsu"),
    "ruby": ("ruby_yeux",), "valorant": ("sova_drone", "sova_drone_vol"), "takumi": ("takumi_yumi_sol", "takumi_yumi_tir"),
    "weiss": ("weiss_g1_blanc",), "yuki": ("yuki_insaisissable", "yuki_insaisissable_fin", "yuki_ult"),
    "course": ("runner_saut", "runner_chute"),
}


def sons_reels():
    """Les sons de SONS_REELS, et eux seuls (les licences sont refaites en entier, toujours dans le meme ordre, puis
    triees) : les autres sons de ces licences ne changent pas."""
    sons = {}
    for perso, noms in SONS_REELS.items():
        for nom, x in PERSOS[perso][0]().items():
            base, fin = nom.rsplit("_", 1)
            if nom in noms or (fin.isdigit() and base in noms):
                sons[nom] = x
    manquants = [b for noms in SONS_REELS.values() for b in noms
                 if not any(n == b or n.rsplit("_", 1)[0] == b for n in sons)]
    if manquants:
        raise SystemExit(f"sons introuvables : {manquants}")
    return sons


PERSOS = {"marth": (lambda: marth(), EXCEPTIONS_MARTH), "corrin": (lambda: corrin(), EXCEPTIONS_CORRIN),
          "ultime": (lambda: signaux(), {}), "takumi": (lambda: takumi(), {}),
          "byleth": (lambda: byleth(), EXCEPTIONS_BYLETH), "ruby": (lambda: ruby(), {}),
          "weiss": (lambda: weiss(), {}), "blake": (lambda: blake(), {}), "yang": (lambda: yang(), {}),
          "duos": (lambda: duos(), {}), "valorant": (lambda: valorant(), {}),
          "snk": (lambda: snk(), {}), "unordinary": (lambda: unordinary(), {}),
          "bloody_snow": (lambda: bloody_snow(), {}), "yuki": (lambda: yuki(), {}),
          "earth_delta": (lambda: earth_delta(), {}), "gunvolt": (lambda: gunvolt(), {}),
          "shojas_memories": (lambda: shojas_memories(), {}), "solos": (lambda: solos(), {}),
          "course": (lambda: course(), {})}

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
VOIX_ULTIMES_EN_PLUS = ("blake_ult_bond", "byleth_ult_cri", "livai_ult_fonce", "netsu_ult_tp", "takumi_ult_tir", "weiss_ult_invoque")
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


def deja_reverberee(f):
    """Vrai si la replique porte l'etiquette CROSSFIGHT_QUEUE, posee par voix_ultimes."""
    r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format_tags:stream_tags", "-of", "default=nw=1", str(f)],
                       capture_output=True, text=True)
    return "CROSSFIGHT_QUEUE" in r.stdout.upper()


def voix_ultimes():
    """Les repliques des ultimes, avec une reverberation legere : la nef de la bible (2,4 s, reflexions precoces puis
    une queue sombre), 25 ms apres la voix, filtree a 5 kHz, 12 dB sous elle ; la queue est coupee 0,8 s apres la
    voix, et la replique garde son volume (la crete du volume percu, mesuree avant et apres). L'original est garde une
    fois pour toutes dans prive/sons/originaux/voice : l'effet part toujours de lui. Une replique deja reverberee
    (etiquette CROSSFIGHT_QUEUE) dont l'original manque sur cette machine est laissee telle quelle : la reprendre
    comme original la reverbererait une seconde fois."""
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
            if deja_reverberee(f):
                continue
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
    if perso == "sons-reels":
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        import json
        infos = json.loads((out / "sons.json").read_text(encoding="utf-8")) if (out / "sons.json").exists() else {}
        sons = sons_reels()
        if "--pack" in sys.argv:
            exporter(sons)
        return bible.ecrire(out, sons, infos)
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
        seulement = [a.split("=", 1)[1].split(",") for a in sys.argv if a.startswith("--seulement=")]
        if seulement:                 # la licence est refaite en entier (le meme ordre, le meme hasard), puis triee
            garde = set(seulement[0])
            sons = {n: x for n, x in sons.items() if n in garde or n.rsplit("_", 1)[0] in garde}
            manquants = [b for b in garde if not any(n == b or n.rsplit("_", 1)[0] == b for n in sons)]
            if manquants:
                raise SystemExit(f"sons introuvables : {manquants}")
            exceptions = {n: r for n, r in exceptions.items() if n in sons}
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
