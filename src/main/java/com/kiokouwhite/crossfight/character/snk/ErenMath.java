package com.kiokouwhite.crossfight.character.snk;

/**
 * Les chiffres d'Eren : la Rage, ce qu'elle devient a la transformation, l'Acharnement et l'armure affaiblie par le
 * Titan Machoire. Les coeurs sont des coeurs, sauf mention contraire (1 coeur = 2 points de vie).
 */
final class ErenMath {

    private ErenMath() {}

    /** Les titans primordiaux a voler. */
    static final int TITANS = 7;

    /** La jauge de Rage : 50 sans titan, 100 avec les sept. */
    static final double RAGE_BASE = 50.0, RAGE_FULL = 100.0, RAGE_PER_TITAN = 7.0;

    /** Le maximum de la jauge de Rage avec {@code titans} titans voles : +7 par titan, le septieme arrondit a 100. */
    static double rageMax(int titans) {
        if (titans >= TITANS) return RAGE_FULL;
        return RAGE_BASE + RAGE_PER_TITAN * Math.max(0, titans);
    }

    /** La Rage que donne un coeur perdu : une barre de vie entiere (10 coeurs) remplit toujours la jauge. */
    static double ragePerHeart(int titans) { return rageMax(titans) / 10.0; }

    /** La Rage gagnee pour {@code health} points de vie perdus. */
    static double rageFor(double health, int titans) { return Math.max(0, health) / 2.0 * ragePerHeart(titans); }

    /** A la transformation, un point de Rage devient 0,2 coeur de Titan en plus : ici en points de vie. */
    static double titanHealth(double rage) { return Math.max(0, rage) * 0.4; }

    /** Se mordre la main : les coeurs sacrifies, la charge d'ultime rendue (en %), son temps de chargement. */
    static final double BITE_HEARTS = 2.0, BITE_CHARGE = 15.0;
    static final int BITE_COOLDOWN = 30;

    /** Determination : la Rage depensee par seconde. */
    static final double RESOLVE_DRAIN = 5.0;

    /** Acharnement : les degats ajoutes par coup sur le meme porteur, le nombre de coups qui comptent, et l'oubli. */
    static final double HOUND_STEP = 0.5;
    static final int HOUND_MAX = 5;
    static final long HOUND_FORGET_MS = 5000L;

    /** Les degats ajoutes au {@code n}-ieme coup de suite sur le meme porteur (le premier compte pour 1). */
    static double hound(int n) { return HOUND_STEP * Math.max(0, Math.min(HOUND_MAX, n)); }

    /** Titan Cuirasse : sous ce nombre de coeurs les plaques se brisent, et le temps qu'elles mettent a repousser. */
    static final double PLATES_BREAK = 5.0;
    static final int PLATES_BACK_SECONDS = 60;

    /** Titan Feminin : le temps passe dans le cristal, et les coeurs qu'il a en en sortant. */
    static final int CRYSTAL_TICKS = 100;
    static final double CRYSTAL_HEARTS = 5.0;

    /** Titan Machoire : une piece en diamant (ou mieux) ne protege plus que comme la meme piece en fer. */
    static final int JAW_TICKS = 200;
    static final double JAW_RANGE = 20.0, JAW_DAMAGE_HEARTS = 3.0;

    /** Les points d'armure qu'une piece perd quand elle ne vaut plus que du fer (0 : elle n'est ni en diamant ni en netherite). */
    static double armorLost(String material) {
        boolean diamond = material.startsWith("DIAMOND_"), netherite = material.startsWith("NETHERITE_");
        if (!diamond && !netherite) return 0;
        if (material.endsWith("_CHESTPLATE")) return 2;
        if (material.endsWith("_HELMET") || material.endsWith("_LEGGINGS") || material.endsWith("_BOOTS")) return 1;
        return 0;
    }

    /** La robustesse d'armure qu'une telle piece perd (le fer n'en a pas). */
    static double toughnessLost(String material) {
        if (armorLost(material) == 0) return 0;
        return material.startsWith("NETHERITE_") ? 3 : 2;
    }

    /** La resistance au recul qu'une piece en netherite perd. */
    static double knockbackLost(String material) {
        return armorLost(material) > 0 && material.startsWith("NETHERITE_") ? 0.1 : 0;
    }
}
