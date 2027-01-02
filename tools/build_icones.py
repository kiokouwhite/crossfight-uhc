#!/usr/bin/env python3
"""Icones des capacites, prises dans les packs d'icones achetes (prive/icones/, jamais versionnes).

Usage :  python3 tools/build_icones.py                              ecrit les icones dans le pack complet
         python3 tools/build_icones.py --apercu image.png [licence]   planche d'apercu d'une licence

Une recette designe un dessin d'un pack de competences et sa couleur : "Wizard 23 vert", ou une fusion "fond + motif"
(motif au centre) ou "fond ++ motif" (motif dans le coin en bas a droite). Chaque pack
contient 32 dessins, declines dans plusieurs couleurs (fichiers Original/32/<n>.png, un bloc de 32 par couleur).
Les icones vont dans resourcepack-prive/ (images achetees, jamais versionnees) : une image, un modele et une
definition d'objet "icone/<identifiant>" par capacite. tools/build_pack.py les declare ("icone.<identifiant>") et le
plugin donne ce modele a l'objet de la capacite quand le pack complet le contient.
tools/build_recharge.py (appele a la fin) y ajoute l'icone grisee et le temps de recharge ecrit dessus.
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
PACKS = ROOT / "prive" / "icones" / "Collection" / "New_updates" / "New updates"

# L'ordre des blocs de couleur dans chaque pack.
COLOURS = {
    "Warrior": ["gris", "acier", "feu", "bleu", "vert", "brun", "cramoisi", "or", "violet"],
    "Wizard": ["violet", "feu", "vert", "brun", "cramoisi", "or", "bleu", "gris"],
    "Rogue": ["violet", "feu", "bleu", "vert", "brun", "cramoisi", "or", "gris"],
    "Acolyte": ["or", "feu", "bleu", "vert", "brun", "cramoisi", "violet", "gris"],
}

# Les licences dont la planche est validee : seules leurs icones vont dans le pack.
VALIDATED = ["Fire Emblem", "RWBY", "Valorant", "SNK", "unOrdinary", "Earth Delta", "Bloody Snow", "Shoja's Memories", "Solitaires"]
# Dans une licence validee, les capacites encore en attente (Hano : une icone par tome, a faire).
PENDING = {"hano_tomes", "hano_ult"}

# licence -> personnage -> [(capacite, identifiant dans le plugin, recette)]
RECIPES = {
    "Fire Emblem": {
        "Byleth": [
            ("Emblème de Feu", "byleth_embleme", "Warrior 27 or + Acolyte 3 feu"),
            ("Tutorat", "byleth_tutorat", "Wizard 23 or"),
            # Les trois domaines du Tutorat (le menu de Byleth).
            ("Tutorat : maîtrise d'arme", "tutorat_arme", "Warrior 2 or"),
            ("Tutorat : entraînement physique", "tutorat_physique", "Warrior 31 or"),
            ("Tutorat : amélioration de capacité", "tutorat_capacite", "Wizard 21 or"),
            ("Déchaînement d'Épine", "byleth_epine", "Warrior 1 or"),
            ("Les Ténèbres se consumeront elles-mêmes", "byleth_ult", "Wizard 21 violet"),
        ],
        "Corrin": [
            ("Dragon Gardien", "corrin_gardien", "Acolyte 14 bleu"),
            ("Sang Draconique", "corrin_sang", "Wizard 3 cramoisi"),
            ("Dragon de l'eau", "corrin_eau", "Wizard 8 bleu"),
            ("Les Vagues Bleues de l'Océan Gris", "corrin_ult", "Wizard 29 bleu"),
        ],
        "Marth": [
            ("Contre", "marth_contre", "Warrior 27 bleu-fonce"),
            ("Charisme", "marth_charisme", "Acolyte 26 bleu-fonce"),
            ("Esprit du Leader", "marth_leader", "Acolyte 9 bleu-fonce"),
            ("Coup Critique", "marth_ult", "Warrior 2 bleu-fonce"),
            # L'objet de Lootbox de Marth (game/Lootbox.java) : une pierre ronde, rouge, au reflet orange.
            ("Emblème de Feu (objet)", "marth_embleme", "Objets 568"),
        ],
        "Takumi": [
            ("Contre Rapproché", "takumi_contre", "Warrior 10 gris-clair"),
            ("Vengeance", "takumi_vengeance", "Warrior 23 gris-clair"),
            ("Furie", "takumi_furie", "Wizard 11 gris-clair"),
            ("Rayon Démoniaque", "takumi_ult", "Wizard 19 gris-clair"),
        ],
    },
    "RWBY": {
        "Ruby Rose": [
            ("Explosion de Pétales (rapide)", "ruby_petales_rapide", "Rogue 32 rouge"),
            ("Explosion de Pétales (lent)", "ruby_petales_lent", "Wizard 30 rouge"),
            ("Yeux d'Argent", "ruby_yeux", "Acolyte 25 gris"),
            ("Rush du Chaperon Rouge", "ruby_ult", "Warrior 3 rouge"),
        ],
        "Weiss Schnee": [
            ("Glyphs (Type 1)", "weiss_glyphs1", "Wizard 17 bleu"),
            ("Glyphs (Type 2)", "weiss_glyphs2", "Wizard 26 bleu"),
            ("Glyphs (passif)", "weiss_glyphs_passif", "Wizard 18 bleu"),
            ("Invocation", "weiss_ult", "Wizard 9 bleu"),
        ],
        "Blake Belladonna": [
            ("Ombre", "blake_ombre", "Rogue 20 violet"),
            ("Discrétion", "blake_discretion", "Rogue 16 violet"),
            ("Effacement", "blake_effacement", "Rogue 9 violet"),
            ("Instinct Animal", "blake_ult", "Rogue 13 violet"),
        ],
        "Yang Xiao Long": [
            ("Brûlure", "yang_brulure", "Wizard 7 or"),
            ("Incendie Interne", "yang_incendie", "Wizard 21 or"),
            ("Colère Flamboyante", "yang_colere", "Warrior 25 or"),
            ("Courroux Impérissable", "yang_ult", "Wizard 12 or"),
        ],
        "Duo": [
            ("Ultime en Duo", "rwby_duo", "Acolyte 4 or"),
            # Une icone par paire, dans le menu des Ultimes en Duo : moitie gauche a la couleur de la premiere,
            # moitie droite a celle de la seconde (RWBY.duos : "duo_<a>_<b>", dans l'ordre Ruby, Weiss, Blake, Yang).
            ("Ice Flower", "duo_ruby_weiss", "Wizard 30 rouge / Wizard 30 bleu"),
            ("Ladybug", "duo_ruby_blake", "Rogue 25 rouge / Rogue 25 violet"),
            ("Strawberry Sunrise", "duo_ruby_yang", "Acolyte 18 rouge / Acolyte 18 or"),
            ("Checkmate", "duo_weiss_blake", "Acolyte 26 bleu / Acolyte 26 violet"),
            ("Freezerburn", "duo_weiss_yang", "Wizard 7 bleu / Wizard 7 or"),
            ("Bumblebee", "duo_blake_yang", "Animaux 10"),
        ],
    },
    "Valorant": {
        "Jett": [
            ("Vent Arrière", "jett_vent", "Rogue 32 blanc"),
            ("Courant Ascendant", "jett_courant", "Wizard 29 blanc"),
            ("Flottement", "jett_flottement", "Rogue 9 blanc"),
            ("Tempête de Lames", "jett_ult", "Rogue 27 blanc"),
        ],
        "Neon": [
            ("Vitesse Supérieure", "neon_vitesse", "Rogue 3 neon"),
            ("Éclair Relais", "neon_relais", "Wizard 14 neon"),
            ("Voie Rapide", "neon_voie", "Wizard 20 neon"),
            ("Surmultipliée", "neon_ult", "Acolyte 32 neon"),
        ],
        "Sage": [
            ("Orbe de Soin", "sage_soin", "Acolyte 3 vert"),
            ("Orbe de Lenteur", "sage_lenteur", "Wizard 13 vert"),
            ("Orbe Barrière", "sage_barriere", "Wizard 17 vert"),
            ("Résurrection", "sage_ult", "Acolyte 9 vert"),
        ],
        "Sova": [
            ("Électroflèche", "sova_electro", "Rogue 29 gris"),
            ("Flèche de reconnaissance", "sova_reco", "Rogue 8 gris"),
            ("Drone Rapace", "sova_drone", "Animaux 14"),
            ("Fureur du Chasseur", "sova_ult", "Wizard 19 gris"),
        ],
    },
    "SNK": {
        # L'equipement tridimensionnel, commun aux quatre personnages : un grappin au bout de sa chaine.
        "Commun": [
            ("Équipement tridimensionnel", "snk_odm", "Rogue 30 gris"),
            # Les trois bonus d'Armin (Strategie des Murs), aux couleurs de leurs particules.
            ("Bonus Force", "bonus_force", "Warrior 31 rouge"),
            ("Bonus Résistance", "bonus_resistance", "Warrior 27 gris"),
            ("Bonus Speed", "bonus_speed", "Rogue 3 bleu"),
            # Le sac a dos d'equipe (listener/Backpack) : le sac de cuir de la collection.
            ("Sac à dos d'équipe", "sac_a_dos", "Objets 1868"),
            # Le temps de la partie, dans le tableau de droite (game/ScoreboardManager) : un sablier.
            ("Temps (tableau de droite)", "hud_temps", "Objets 342"),
            # La carte de la map (game/WorldMap) : le parchemin a la fleche du nord.
            ("Carte de la map", "carte", "Objets 1704"),
            # L'amelioration d'armure (game/ArmorUpgrades) : un plastron bleu, couleur diamant, et la fleche verte qui monte.
            ("Amélioration d'armure", "amelioration_armure", "Objets 5559 ++ Objets 3217"),
        ],
        "Eren Jaeger": [
            # (Se mordre la main et Determination reprennent pour l'instant les icones de la Charge tridimensionnelle et
            # de l'Elimination Morale, disparues avec la refonte ; la Forge, celle du Marteau d'Armes.)
            ("Se mordre la main", "eren_morsure", "Warrior 9 vert"),
            ("Détermination", "eren_determination", "Acolyte 21 vert"),
            ("Rage des Titans primordiaux", "eren_titans", "Wizard 10 vert"),
            # Un pouvoir par titan primordial vole (les objets d'Eren sous forme de Titan).
            ("Titan Colossal", "eren_t_colossal", "Wizard 12 vert"),
            ("Titan Féminin", "eren_t_feminin", "Wizard 17 vert"),
            ("Titan Cuirassé", "eren_t_cuirasse", "Warrior 19 vert"),
            ("Titan Bestial", "eren_t_bestial", "Wizard 32 vert"),
            ("Titan Mâchoire", "eren_t_machoire", "Wizard 8 vert"),
            ("Titan Charrette", "eren_t_charrette", "Warrior 32 vert"),
            ("Titan Marteau d'Armes", "eren_t_marteau", "Warrior 11 vert"),
            ("Forge du Marteau d'Armes", "eren_t_forge", "Warrior 11 vert"),
            ("Titan Assaillant", "eren_ult", "Wizard 11 vert"),
        ],
        "Armin Arlert": [
            ("Les Deux Ailes", "armin_regroupement", "Rogue 5 or"),
            ("Stratégie des Murs", "armin_strategie", "Wizard 23 or"),
            ("Flux Résiduel", "armin_flux", "Warrior 31 or"),
            ("Second Souffle du Bataillon", "armin_souffle", "Warrior 24 or"),
            ("Le Rêve Au-delà des Murs", "armin_ult", "Acolyte 5 or"),
        ],
        "Mikasa Ackerman": [
            ("Assommage", "mikasa_assommage", "Warrior 5 rouge"),
            ("Sus à la Cible", "mikasa_cible", "Rogue 6 rouge"),
            ("Style Force", "mikasa_force", "Warrior 31 rouge"),
            ("Loyauté Ackermann", "mikasa_loyaute", "Acolyte 3 rouge"),
            ("Je le sauverai", "mikasa_ult", "Acolyte 1 rouge"),
        ],
        "Livai Ackerman": [
            ("Un Choix Sans Regret", "livai_choix", "Warrior 29 acier"),
            ("Écho d'Acier", "livai_echo", "Warrior 3 acier"),
            ("L'Éveil Ackermann", "livai_eveil", "Acolyte 17 gris"),
            ("Le Plus Fort de l'Humanité", "livai_ult", "Acolyte 24 gris"),
        ],
    },
    "unOrdinary": {
        "Arlo": [
            ("Barrière", "arlo_barriere", "Acolyte 14 or"),
            ("Barrière Ultime", "arlo_barriere_ultime", "Acolyte 15 or"),
            ("Enfermement", "arlo_enfermement", "Wizard 28 or"),
            ("Étouffement", "arlo_etouffement", "Acolyte 21 or"),
            ("Bulle géante", "arlo_ult", "Wizard 21 or"),
        ],
        "John": [
            ("Absorption d'aura", "john_absorption", "Wizard 27 ambre"),
            ("Allez vous faire f*utre", "john_ult", "Wizard 11 ambre"),
        ],
        "Remi": [
            ("Dash électrique", "remi_dash", "Rogue 32 rose"),
            ("Électricité", "remi_electricite", "Wizard 14 rose"),
            ("Électrocution", "remi_electrocution", "Wizard 5 rose"),
            ("Dôme électrique", "remi_ult", "Wizard 24 rose"),
        ],
        "Seraphina": [
            ("Retour dans le temps", "seraphina_retour", "Objets 342 violet"),
            ("Choc Temporel", "seraphina_choc", "Warrior 17 violet"),
            ("Arrêt Temporel", "seraphina_arret", "Objets 3230"),
            ("Explosion temporelle", "seraphina_ult", "Wizard 12 violet"),
        ],
    },
    "Earth Delta": {
        "Hano": [
            ("Tomes enchantés", "hano_tomes", "Wizard 23 vert"),
            ("Maîtresse de la Connaissance", "hano_ult", "Acolyte 25 vert"),
        ],
        "Kishi": [
            ("Explosion Aveuglante", "kishi_explosion", "Acolyte 18 or"),
            ("Aura Lumineuse", "kishi_aura", "Acolyte 32 or"),
            ("Lumière Étincelante", "kishi_lumiere", "Acolyte 2 or"),
            ("Paradis blanc", "kishi_ult", "Objets 2606"),
        ],
        "Kura": [
            ("Voie de l'assassin", "kura_assassin", "Rogue 6 rouge"),
            ("Ruée Mortelle", "kura_ruee", "Warrior 9 rouge"),
            ("Meurtre Parfait", "kura_meurtre", "Warrior 18 rouge"),
            ("Reine du Crime", "kura_reine", "Acolyte 26 rouge"),
            ("Récompense méritée", "kura_recompense", "Rogue 7 rouge"),
            ("Pluie de Couteaux", "kura_ult", "Rogue 27 rouge"),
        ],
        "Taka": [
            ("Épée Flottante", "taka_sword", "Objets 4937"),
            ("Lance Volante", "taka_spear", "Objets 4951"),
            ("Hache Tournoyante", "taka_axe", "Objets 4955"),
            ("Multi-Invocation", "taka_ult", "Acolyte 24 vert"),
        ],
    },
    "Bloody Snow": {
        # Une icone par Synergie : le meme dessin, moitie gauche a la couleur du premier personnage, moitie droite a celle du
        # second (Synergy.pairKey : "syn_<a>_<b>", par ordre alphabetique). Dans le menu et sur l'objet de Synergie.
        "Synergies": [
            ("Complémentarité fraternelle", "syn_kaze_netsu", "Acolyte 19 noir / Acolyte 19 rouge"),
            ("Invincibles ensemble", "syn_hannah_netsu", "Acolyte 13 vert / Acolyte 13 rouge"),
            ("Vision Émettrice", "syn_eirika_netsu", "Acolyte 25 nuit / Acolyte 25 rouge"),
            ("Défense et Attaque", "syn_hannah_kaze", "Acolyte 23 vert / Acolyte 23 noir"),
            ("Hémorragie Puissante", "syn_eirika_kaze", "Warrior 6 nuit / Warrior 6 noir"),
            ("Défense Acérée", "syn_eirika_hannah", "Warrior 15 nuit / Warrior 15 vert"),
        ],
        "Eirika Fischer": [
            ("Marque de Sang", "eirika_marque", "Objets 2835 nuit"),
            ("Absorption de sang", "eirika_absorption", "Acolyte 1 nuit"),
            ("Effroi sanglant", "eirika_effroi", "Wizard 11 nuit"),
            ("Exécution Atroce", "eirika_ult", "Rogue 13 nuit"),
        ],
        "Hannah Fedorava": [
            ("Résister pour mieux régner", "hannah_resister", "Warrior 27 vert"),
            ("Protection chevaleresque", "hannah_protection", "Acolyte 14 vert"),
            ("Abnégation Enrageante", "hannah_abnegation", "Warrior 22 vert"),
            ("Relâchement de Rage", "hannah_ult", "Warrior 25 vert"),
        ],
        "Kaze Lewis": [
            ("Power Hit", "kaze_powerhit", "Objets 3220"),
            ("Prise en traître", "kaze_prise", "Rogue 6 noir"),
            ("Goût du risque", "kaze_risque", "Rogue 10 noir"),
            ("Amour du danger", "kaze_ult", "Warrior 12 noir"),
        ],
        "Netsu Lewis": [
            ("Nuée de Papillons", "netsu_papillons", "Papillon"),
            ("Ailes Éphémères", "netsu_ailes", "Wizard 1 rouge"),
            ("Jetée Éclatante", "netsu_jetee", "Rogue 30 rouge"),
            ("Vision Trigonométrique", "netsu_ult", "Acolyte 25 rouge"),
        ],
    },
    "Armed Blue Gunvolt": {
        # Une icone par Synergie : le meme dessin, moitie gauche a la couleur du premier personnage, moitie droite a celle du
        # second (Synergy.pairKey : "syn_<a>_<b>", par ordre alphabetique). Dans le menu et sur l'objet de Synergie.
        "Synergies": [
            ("Vol Électrique", "syn_acura_gunvolt", "Acolyte 6 framboise / Acolyte 6 bleu"),
            ("Lame Électrisante", "syn_gunvolt_kirin", "Warrior 2 bleu / Warrior 2 rose"),
            ("Double Électrocution", "syn_asimov_gunvolt", "Wizard 14 bleu-fonce / Wizard 14 bleu"),
            ("Dash Double Lame", "syn_acura_kirin", "Warrior 4 framboise / Warrior 4 rose"),
            ("Prison de Chaîne", "syn_acura_asimov", "Rogue 5 framboise / Rogue 5 bleu-fonce"),
            ("Talisman Électrifiant", "syn_asimov_kirin", "Wizard 16 bleu-fonce / Wizard 16 rose"),
        ],
        "Gunvolt": [
            ("Champ Électrique", "gv_champ", "Wizard 14 bleu"),
            ("Chaîne de Télesquive", "gv_telesquive", "Warrior 18 bleu"),
            ("Dash Azur", "gv_dash", "Rogue 31 bleu"),
            ("Astrasphère", "gv_ult", "Rogue 5 bleu"),
        ],
        "Acura": [
            ("Avenger Dash", "acura_dash", "Warrior 15 framboise"),
            ("Envolée Lumineuse", "acura_envolee", "Acolyte 22 framboise"),
            ("Ex Weapon", "acura_ex", "Rogue 14 framboise"),
            ("Twin Shredder", "acura_ult", "Warrior 4 framboise"),
        ],
        "Asimov": [
            ("Septimal Dash", "asimov_dash", "Wizard 1 bleu"),
            ("Electric Shotgun", "asimov_shotgun", "Rogue 29 bleu"),
            ("Kunai Tourelle", "asimov_turret", "Rogue 23 bleu"),
            ("Voltaic Chain", "asimov_ult", "Wizard 13 bleu"),
        ],
        "Kirin": [
            ("Jet de Talisman", "kirin_talisman", "Wizard 16 rose"),
            ("Arc Chain", "kirin_arc", "Wizard 26 rose"),
            ("Slash", "kirin_slash", "Warrior 1 rose"),
            ("92nd Hit Rite - Divine Ruin Arc", "kirin_ult", "Acolyte 11 rose"),
        ],
        "Duo": [
            ("Synergie", "duo_synergie", "Acolyte 4 bleu"),
        ],
    },
    "Shoja's Memories": {
        # Une icone par Synergie : le meme dessin, moitie gauche a la couleur du premier personnage, moitie droite a celle du
        # second (Synergy.pairKey : "syn_<a>_<b>", par ordre alphabetique). Dans le menu et sur l'objet de Synergie.
        "Synergies": [
            ("Pardon Temporaire", "syn_hiro_pinkou", "Rogue 32 feu / Rogue 32 rose-pale"),
            ("Bulles Bouillantes", "syn_aida_hiro", "Wizard 30 bleu / Wizard 30 feu"),
            ("Emprunt Douloureux", "syn_crystal_hiro", "Acolyte 21 cyan / Acolyte 21 feu"),
            ("Tir Curatif", "syn_aida_pinkou", "Acolyte 1 bleu / Acolyte 1 rose-pale"),
            ("Souffrance Abrégée", "syn_crystal_pinkou", "Acolyte 3 cyan / Acolyte 3 rose-pale"),
            ("Amitié Éternelle", "syn_aida_crystal", "Acolyte 14 bleu / Acolyte 14 cyan"),
        ],
        "Hiro": [
            ("Dash Explosif", "hiro_dash", "Wizard 32 feu"),
            ("Grenade Enflammée", "hiro_grenade", "Wizard 3 feu"),
            ("Consumation Ardente", "hiro_consumation", "Acolyte 12 feu"),
            ("Détonation Imminente", "hiro_ult", "Wizard 30 feu"),
        ],
        "Pinkou": [
            ("Cocon Mortel", "pinkou_cocon", "Acolyte 15 rose-pale"),
            ("Armure de Ronces", "pinkou_ronces", "Acolyte 27 rose-pale"),
            ("Vigne Incapacitante", "pinkou_vigne", "Objets 2933 rose-pale"),
            ("Nature Éternelle", "pinkou_ult", "Objets 3639 rose-pale"),
        ],
        "Aida": [
            ("Bulle d'eau", "aida_bulle", "Objets 3085"),
            ("Clone d'eau", "aida_clone", "Objets 3759"),
            ("Éponge Capacitive", "aida_eponge", "Wizard 18 bleu"),
            ("Pluie bouillante", "aida_ult", "Objets 3086"),
        ],
        "Crystal": [
            ("Patin à glace", "crystal_patin", "Rogue 3 cyan"),
            ("Crystallization", "crystal_cristal", "Objets 2860 cyan"),
            ("Surcharge de Flux", "crystal_surcharge", "Objets 3751 cyan"),
            ("Œil pour Œil", "crystal_ult", "Rogue 19 cyan"),
        ],
    },
    "Solitaires": {
        "Yuki": [
            ("Souffrante", "yuki_souffrante", "Rogue 11 blanc-motif"),
            ("Insatiable", "yuki_insatiable", "Acolyte 21 blanc"),
            ("Insaisissable", "yuki_insaisissable", "Objets 3234 blanc [12,8,30,32]"),
            ("Désespérée", "yuki_desesperee", "Warrior 28 blanc"),
            ("Parfaite | Imparfaite", "yuki_ult", "Acolyte 9 blanc / Wizard 10 blanc"),
            # Chaque solitaire a son Burst a lui : icone solo_burst_<perso> (Solo.BurstItem).
            ("Burst : Monstre", "solo_burst_yuki", "Acolyte 18 blanc"),
        ],
    },
}


# Teintes pour recolorer les bleus d'un objet de la grande collection.
HUES = {"violet": 0.76, "rose": 0.9, "rouge": 0.0, "or": 0.12, "vert": 0.38}

# Couleurs absentes des packs, derivees d'une couleur existante : (base, decalage de teinte, saturation, luminosite).
DERIVED = {# Couleurs des personnages sans equivalent dans les packs (Takumi, John, Acura, Crystal).
           "gris-clair": ("violet", [(0.0, (40, 40, 46)), (0.25, (110, 110, 118)), (0.5, (190, 190, 196)), (1.0, (250, 250, 252))]),
           "ambre": ("feu", [(0.0, (40, 18, 6)), (0.3, (120, 62, 14)), (0.55, (208, 138, 42)), (0.8, (240, 190, 90)), (1.0, (255, 240, 200))]),
           "framboise": ("feu", [(0.0, (45, 8, 18)), (0.3, (130, 24, 44)), (0.55, (224, 74, 90)), (0.8, (245, 140, 150)), (1.0, (255, 235, 235))]),
           "cyan": ("bleu", [(0.0, (6, 34, 44)), (0.3, (20, 100, 112)), (0.55, (60, 190, 186)), (0.75, (95, 224, 216)), (1.0, (235, 255, 252))]),
           "bleu-fonce": ("bleu", 0.03, 1.2, 0.68), "rouge": ("feu", -0.05, 1.1, 0.95), "rose": ("feu", -0.14, 0.85, 1.0),
           # Blanc (Yuki) : la neige, ombres gris bleu, lumieres blanches.
           "blanc": ("violet", [(0.0, (22, 24, 34)), (0.15, (70, 76, 96)), (0.35, (165, 172, 192)), (0.55, (225, 230, 240)), (1.0, (255, 255, 255))]),
           # Blanc au motif sombre (Souffrante) : les tons les plus clairs du dessin foncent, le reste reste blanc.
           "blanc-motif": ("violet", [(0.0, (22, 24, 34)), (0.35, (150, 156, 176)), (0.61, (250, 250, 255)), (0.75, (120, 125, 145)), (0.9, (40, 44, 58)), (1.0, (40, 44, 58))]),
           # Rose pale contraste (Pinkou) : ombres prune foncees, lumieres presque blanches.
           "rose-pale": ("feu", [(0.0, (35, 10, 30)), (0.2, (95, 30, 75)), (0.45, (200, 90, 145)), (0.7, (250, 170, 205)), (1.0, (255, 250, 252))]), "nuit": ("bleu", 0.04, 1.15, 0.42),
           # Noir : les couleurs passent en gris tres sombres, les lumieres en gris clair.
           "noir": ("violet", [(0.0, (6, 6, 9)), (0.3, (26, 26, 32)), (0.6, (72, 72, 84)), (1.0, (205, 205, 215))]),
           # Neon : ombres bleu neon, lumieres jaunes.
           "neon": ("or", [(0.0, (14, 16, 70)), (0.3, (30, 70, 235)), (0.55, (0, 200, 255)), (0.68, (70, 220, 255)), (0.72, (255, 232, 70)), (1.0, (255, 255, 225))])}


def icon(recipe: str) -> Image.Image:
    """Une recette, ou une fusion "fond + motif" : le motif, pris en 16 pixels, est pose au centre du fond."""
    if recipe.endswith("]"):               # "Objets 3234 blanc [12,8,30,32]" : recadre puis agrandit pour remplir la case
        recipe, box = recipe[:-1].split(" [")
        part = icon(recipe).crop(tuple(int(v) for v in box.split(",")))
        k = min(32 / part.width, 32 / part.height)
        part = part.resize((round(part.width * k), round(part.height * k)), Image.NEAREST)
        im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        im.alpha_composite(part, ((32 - part.width) // 2, (32 - part.height) // 2))
        return im
    if " / " in recipe:                    # "A / B" : moitie gauche de A, moitie droite de B (Parfaite | Imparfaite)
        left, right = recipe.split(" / ")
        im = icon(left)
        im.paste(icon(right).crop((16, 0, 32, 32)), (16, 0))
        return im
    if " ++ " in recipe:                   # "fond ++ motif" : le motif, en 16 pixels, dans le coin en bas a droite (un bonus)
        base, mark = recipe.split(" ++ ")
        im = icon(base)
        im.alpha_composite(icon_of(mark, 16), (16, 16))
        return im
    if " + " in recipe:
        base, mark = recipe.split(" + ")
        im = icon(base)
        im.alpha_composite(icon_of(mark, 16), (8, 8))
        return im
    return icon_of(recipe, 32)


def cube(colour: str) -> Image.Image:
    """Un cube vu de trois quarts, dessine ici (aucun pack n'en a), dans les tons d'une couleur des packs."""
    ref = icon_of(f"Acolyte 3 {colour}", 32)
    tones = sorted({p[:3] for p in ref.get_flattened_data() if p[3] > 200}, key=lambda c: 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2])
    pick = lambda t: tones[min(len(tones) - 1, round(t * (len(tones) - 1)))] + (255,)
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    top, left, right = [(15, 3), (27, 9), (15, 15), (4, 9)], [(4, 9), (15, 15), (15, 28), (4, 22)], [(16, 15), (27, 9), (27, 22), (16, 28)]
    d.polygon(top, fill=pick(0.85)); d.polygon(left, fill=pick(0.55)); d.polygon(right, fill=pick(0.3))
    for face in (top, left, right): d.line(face + face[:1], fill=pick(0.0))
    d.line([(6, 9), (15, 5), (24, 9)], fill=pick(1.0))          # l'arete du haut, eclairee
    d.line([(6, 12), (6, 20)], fill=pick(0.8))                    # un reflet sur la face gauche
    d.point([(8, 14), (8, 15)], fill=pick(1.0))
    return im


def butterfly() -> Image.Image:
    """Un papillon rouge vu de face, dessine ici : aucun pack n'en a (Nuee de Papillons de Netsu)."""
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    out, mid, light, body = (70, 10, 25, 255), (200, 30, 45, 255), (255, 110, 110, 255), (40, 20, 30, 255)
    for wing in ([(15, 15), (5, 4), (2, 8), (4, 15)], [(17, 15), (27, 4), (30, 8), (28, 15)],
                 [(15, 16), (6, 19), (5, 26), (11, 27)], [(17, 16), (26, 19), (27, 26), (21, 27)]):
        d.polygon(wing, fill=mid, outline=out)
    d.polygon([(14, 13), (6, 6), (5, 10), (8, 14)], fill=light)
    d.polygon([(18, 13), (26, 6), (27, 10), (24, 14)], fill=light)
    d.rectangle([15, 9, 16, 26], fill=body)
    d.line([(15, 9), (12, 4)], fill=body)
    d.line([(16, 9), (19, 4)], fill=body)
    return im


def gradient(im: Image.Image, stops) -> Image.Image:
    """Degrade par luminosite : chaque pixel colore prend la couleur de sa luminosite (les gris restent)."""
    import colorsys
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)[1] <= 0.05:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255
            for (l0, c0), (l1, c1) in zip(stops, stops[1:]):
                if lum <= l1 or (l1, c1) == stops[-1]:
                    t = max(0, min(1, (lum - l0) / (l1 - l0)))
                    px[x, y] = tuple(round(c0[k] + (c1[k] - c0[k]) * t) for k in range(3)) + (a,)
                    break
    return im


def icon_of(recipe: str, size: int) -> Image.Image:
    if recipe.startswith("Animaux "):      # le pack d'animaux : un seul jeu de couleurs
        return Image.open(PACKS.parents[2] / "Pets_and_Animals" / "Original" / str(size) / f"{recipe.split()[1]}.png").convert("RGBA")
    if recipe.startswith("Objets "):       # la grande collection d'objets : a<n>.png en 16, b<n>.png en 32
        parts = recipe.split()
        im = Image.open(PACKS.parents[1] / "Separated_Files" / "Separated Files" / f"{size}x{size}" / f"{ {16: 'a', 32: 'b', 64: 'c'}[size] }{parts[1]}.png").convert("RGBA")
        if len(parts) > 2 and isinstance(DERIVED.get(parts[2], (0, 0))[1], list):
            return gradient(im, DERIVED[parts[2]][1])    # "Objets 3640 rose-pale" : toutes ses couleurs, par luminosite
        if len(parts) > 2:                 # "Objets 342 violet" : ses bleus (le sable d'un sablier) passent a cette teinte
            import colorsys
            hue, px = HUES.get(parts[2]), im.load()
            for y in range(im.height):
                for x in range(im.width):
                    r, g, bl, al = px[x, y]
                    h, sat, v = colorsys.rgb_to_hsv(r / 255, g / 255, bl / 255)
                    if 0.45 <= h <= 0.70 and sat > 0.2:
                        if parts[2] == "nuit":          # ses bleus foncent, comme la couleur derivee du meme nom
                            r, g, bl = colorsys.hsv_to_rgb((h + 0.04) % 1, min(1, sat * 1.15), v * 0.42)
                            px[x, y] = (round(r * 255), round(g * 255), round(bl * 255), al)
                            continue
                        r, g, bl = colorsys.hsv_to_rgb(hue, sat * 0.55, min(1, v * 1.08))     # adouci, dans les tons des packs
                        px[x, y] = (round(r * 255), round(g * 255), round(bl * 255), al)
        return im
    if recipe == "Papillon":
        return butterfly()
    if recipe.startswith("Cube "):
        return cube(recipe.split()[1])
    pack, number, colour = recipe.split()
    shift = DERIVED.get(colour)
    block = COLOURS[pack].index(shift[0] if shift else colour)
    im = Image.open(PACKS / f"{pack} Skills" / "Original" / str(size) / f"{block * 32 + int(number)}.png").convert("RGBA")
    if shift:
        import colorsys
        px = im.load()
        for y in range(im.height):
            for x in range(im.width):
                r, g, b, a = px[x, y]
                h, sat, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
                # Les gris (lames, contours clairs) gardent leur teinte : seule la couleur fonce.
                if shift[0:1] and isinstance(shift[1], list):
                    # Degrade par luminosite : les ombres dans une couleur, les lumieres dans une autre.
                    if sat > 0.05:
                        lum, stops = (0.299 * r + 0.587 * g + 0.114 * b) / 255, shift[1]
                        for (l0, c0), (l1, c1) in zip(stops, stops[1:]):
                            if lum <= l1 or (l1, c1) == stops[-1]:
                                t = max(0, min(1, (lum - l0) / (l1 - l0)))
                                px[x, y] = tuple(round(c0[k] + (c1[k] - c0[k]) * t) for k in range(3)) + (a,)
                                break
                    continue
                if sat > 0.15: h, sat, v = (h + shift[1]) % 1, min(1, sat * shift[2]), min(1, v * shift[3])
                r, g, b = colorsys.hsv_to_rgb(h, sat, v)
                px[x, y] = (round(r * 255), round(g * 255), round(b * 255), a)
    return im


def preview(out: Path, licence: str):
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 15)
    bold = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 22)
    people = RECIPES[licence]
    cell_w, cell_h, zoom = 230, 230, 4
    cols = max(len(v) for v in people.values())
    sheet = Image.new("RGBA", (cols * cell_w + 20, len(people) * (cell_h + 40) + 10), (30, 32, 44, 255))
    draw = ImageDraw.Draw(sheet)
    for r, (name, abilities) in enumerate(people.items()):
        y = r * (cell_h + 40) + 10
        draw.text((14, y), name, font=bold, fill=(255, 255, 255, 255))
        for c, (ability, _, recipe) in enumerate(abilities):
            x = c * cell_w + 10
            im = icon(recipe).resize((32 * zoom, 32 * zoom), Image.NEAREST)
            sheet.alpha_composite(im, (x + (cell_w - 32 * zoom) // 2, y + 38))
            # A la taille reelle de la barre d'action (x2), a cote.
            sheet.alpha_composite(icon(recipe).resize((64, 64), Image.NEAREST).resize((32, 32), Image.NEAREST), (x + cell_w - 44, y + 38))
            words, lines, line = ability.split(), [], ""
            for w in words:
                if draw.textlength((line + " " + w).strip(), font=font) > cell_w - 16: lines.append(line); line = w
                else: line = (line + " " + w).strip()
            lines.append(line)
            for k, text in enumerate(lines[:3]):
                draw.text((x + (cell_w - draw.textlength(text, font=font)) / 2, y + 38 + 32 * zoom + 6 + k * 18), text, font=font, fill=(225, 228, 240, 255))
            for k, text in enumerate(recipe.replace(" + ", " +\n").split("\n")):
                draw.text((x + (cell_w - draw.textlength(text, font=font)) / 2, y + 38 + 32 * zoom + 6 + (2 + k) * 18), text, font=font, fill=(130, 136, 160, 255))
    sheet.save(out)
    print(out, sheet.size)


def build():
    import json, shutil
    assets = ROOT / "resourcepack-prive" / "assets" / "crossfight"
    folders = [assets / "textures" / "item" / "icone", assets / "models" / "item" / "icone", assets / "items" / "icone"]
    for f in folders:
        if f.is_dir(): shutil.rmtree(f)
        f.mkdir(parents=True)
    count = 0
    for licence, people in RECIPES.items():
        for who, abilities in people.items():
            # Une licence pas encore validee (Armed Blue Gunvolt) n'a que ses Synergies dans le pack.
            # (et l'icone commune de l'objet de Synergie, que portent aussi les licences validees).
            if licence not in VALIDATED and who not in ("Synergies", "Duo"): continue
            for _, ident, recipe in abilities:
                if ident in PENDING: continue
                icon(recipe).save(folders[0] / f"{ident}.png")
                (folders[1] / f"{ident}.json").write_text(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"crossfight:item/icone/{ident}"}}))
                (folders[2] / f"{ident}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"crossfight:item/icone/{ident}"}}))
                count += 1
    # La police des icones : un glyphe par icone (U+E100...), pour le mettre devant le nom de la capacite
    # au-dessus de la barre d'action (Ability.iconGlyph) ; build_pack declare "fonticone.<id>.<hex>".
    providers = []
    for n, png in enumerate(sorted(folders[0].glob("*.png"))):
        providers.append({"type": "bitmap", "file": f"crossfight:item/icone/{png.name}", "height": 9, "ascent": 8, "chars": [chr(0xE100 + n)]})
    font = assets / "font"
    font.mkdir(parents=True, exist_ok=True)
    (font / "icones.json").write_text(json.dumps({"providers": providers}, ensure_ascii=False), encoding="utf-8")
    print(f"{count} icones de capacites dans resourcepack-prive/ (et leur police, {len(providers)} glyphes)")
    # Les memes icones en recharge (grisees, le temps ecrit dessus) : leurs definitions d'objet sont recrites.
    import build_recharge
    build_recharge.build()


if __name__ == "__main__":
    if len(sys.argv) >= 3 and sys.argv[1] == "--apercu":
        preview(Path(sys.argv[2]), sys.argv[3] if len(sys.argv) > 3 else "Fire Emblem")
    elif len(sys.argv) == 1:
        build()
    else:
        print(__doc__)
