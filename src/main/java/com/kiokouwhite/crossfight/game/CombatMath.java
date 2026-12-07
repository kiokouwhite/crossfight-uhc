package com.kiokouwhite.crossfight.game;

import java.util.Locale;

/**
 * Les formules des combats (regle combat), sans rien de Minecraft dedans : elles se verifient seules (CombatMathTest).
 * Les chiffres du Combat Test sont ceux de sa derniere version, la 8c (aout 2020).
 */
public final class CombatMath {

    private CombatMath() { }

    // ------------------------------------------------------------------ 1.7 et 1.8

    /** Le bonus de Tranchant d'aujourd'hui (et du Combat Test) : 1 au niveau I, puis 0,5 par niveau. */
    public static double modernSharpness(int level) {
        return level > 0 ? 0.5 * level + 0.5 : 0;
    }

    /**
     * Les degats d'un coup en 1.7 ou en 1.8 : ceux de l'arme (Force comprise) font 1,5 fois plus en tombant, puis
     * Tranchant ajoute 1,25 par niveau (EntityPlayer.attackTargetEntityWithCurrentItem de la 1.7.10).
     */
    public static double oldDamage(double plain, boolean crit, int sharpness) {
        return plain * (crit && plain > 0 ? 1.5 : 1.0) + 1.25 * sharpness;
    }

    // ------------------------------------------------------------------ Combat Test : les armes

    /** Ce que vaut un objet en main au Combat Test : degats (base comprise), vitesse d'attaque (coups par seconde), portee. */
    public record Stats(double damage, double speed, double reach) {}

    /** La main nue, et tout objet qui n'est pas une arme ou un outil. */
    public static final Stats FIST = new Stats(2, 2.5, 2.5);

    public enum Kind { SWORD, AXE, PICKAXE, SHOVEL, HOE, TRIDENT, MACE, SPEAR, OTHER }

    /** La famille d'un objet, d'apres le nom de son materiau ("IRON_SWORD" donne SWORD, "IRON_SPEAR" donne SPEAR). */
    public static Kind kind(String material) {
        String m = material.toUpperCase(Locale.ROOT);
        if (m.endsWith("_SWORD")) return Kind.SWORD;
        if (m.endsWith("_PICKAXE")) return Kind.PICKAXE;
        if (m.endsWith("_AXE")) return Kind.AXE;
        if (m.endsWith("_SHOVEL")) return Kind.SHOVEL;
        if (m.endsWith("_HOE")) return Kind.HOE;
        if (m.equals("TRIDENT")) return Kind.TRIDENT;
        if (m.equals("MACE")) return Kind.MACE;
        if (m.endsWith("_SPEAR")) return Kind.SPEAR;
        return Kind.OTHER;
    }

    /** Le rang du materiau : 0 bois, or, pierre et cuivre ; 1 fer ; 2 diamant ; 3 netherite. */
    private static int tier(String material) {
        String m = material.toUpperCase(Locale.ROOT);
        if (m.startsWith("NETHERITE_")) return 3;
        if (m.startsWith("DIAMOND_")) return 2;
        if (m.startsWith("IRON_")) return 1;
        return 0;
    }

    /**
     * Les chiffres du Combat Test 8c pour un objet de Minecraft (le cuivre, venu apres, compte comme la pierre). Rend FIST
     * pour ce qui n'est ni arme ni outil, et null pour la masse, qui garde ceux d'aujourd'hui (elle est venue apres). La
     * lance, venue apres elle aussi, garde ceux d'aujourd'hui (spear) : le Combat Test n'en avait pas.
     */
    public static Stats stats(String material) {
        String m = material.toUpperCase(Locale.ROOT);
        int t = tier(m);
        return switch (kind(m)) {
            case SWORD -> new Stats(4 + t, 3.0, 3.0);
            case AXE -> new Stats(5 + t, 2.0, 2.5);
            case PICKAXE -> new Stats(3 + t, 2.5, 2.5);
            case SHOVEL -> new Stats(2 + t, 2.0, 2.5);
            case HOE -> {
                double damage = t == 3 ? 4 : t >= 1 ? 3 : 2;
                double speed = m.startsWith("GOLDEN_") || t >= 2 ? 3.5 : t == 1 ? 3.0 : m.startsWith("WOODEN_") ? 2.0 : 2.5;
                yield new Stats(damage, speed, 3.5);
            }
            case TRIDENT -> new Stats(7, 2.0, 3.5);
            case MACE -> null;
            case SPEAR -> spear(m);
            case OTHER -> FIST;
        };
    }

    /** La portee du coup d'estoc de la lance : de 2 a 4,5 blocs (son composant attack_range). */
    public static final double SPEAR_REACH = 4.5;

    /**
     * La lance d'aujourd'hui (26.3) : 1 degat de base plus le bonus du materiau (bois et or 1, pierre et cuivre 2, fer 3,
     * diamant 4, netherite 5) ; un coup par duree d'attaque (bois 0,65 s, pierre 0,75, cuivre 0,85, fer et or 0,95,
     * diamant 1,05, netherite 1,15), calcule comme le jeu (1/duree en float) ; portee 4,5 blocs.
     */
    public static Stats spear(String material) {
        String m = material.toUpperCase(Locale.ROOT);
        float duration = m.startsWith("NETHERITE_") ? 1.15f : m.startsWith("DIAMOND_") ? 1.05f : m.startsWith("IRON_") || m.startsWith("GOLDEN_") ? 0.95f
                : m.startsWith("COPPER_") ? 0.85f : m.startsWith("STONE_") ? 0.75f : 0.65f;
        return new Stats(1 + bedrockTier(m), (double) (1f / duration), SPEAR_REACH);
    }

    /**
     * La vitesse et la portee d'une arme de personnage (elle garde ses degats) : celles d'une hache si elle frappe comme une
     * hache, d'une houe ou d'un trident si elle en a la forme, d'une epee sinon.
     */
    public static Stats characterWeapon(String material, boolean axeLike) {
        Kind k = kind(material);
        double reach = k == Kind.HOE || k == Kind.TRIDENT ? 3.5 : axeLike ? 2.5 : 3.0;
        return new Stats(0, axeLike ? 2.0 : 3.0, reach);
    }

    // ------------------------------------------------------------------ Combat Test : la charge

    /** La charge d'une attaque, de 0 a 2 (200 %), apres tant de ticks depuis la derniere, a cette vitesse (coups par seconde). */
    public static double charge(int ticksSince, double speed) {
        double delay = 20.0 / Math.max(0.01, speed);
        return Math.max(0, Math.min(2.0, (ticksSince + 0.5) / delay));
    }

    /** Les ticks qu'il faut depuis la derniere attaque pour atteindre cette charge (1 : 100 %) ; au moins un. */
    public static int ticksTo(double speed, double charge) {
        double delay = 20.0 / Math.max(0.01, speed);
        return Math.max(1, (int) Math.ceil(charge * delay - 0.5 - 1e-9));
    }

    /** La charge a partir de laquelle un coup porte un bloc plus loin (195 %). */
    public static final double LONG_REACH = 1.95;
    /** Une attaque demandee des 80 % de charge part a 100 %. */
    public static final double BUFFER = 0.8;

    /**
     * L'invulnerabilite que laisse un coup a sa victime, en ticks de "maximumNoDamageTicks" (elle est invulnerable la moitie
     * de ce temps) : une arme qui recharge en moins de 10 ticks en laisse moins, pour que chacun de ses coups porte.
     */
    public static int immunity(double speed) {
        return Math.max(12, Math.min(20, 2 * ticksTo(speed, 1.0)));
    }

    /** La part des degats que fait le balayage (Affilage I, II, III) : la moitie de celle d'aujourd'hui. */
    public static double sweepRatio(int level) {
        return level <= 0 ? 0 : (1.0 - 1.0 / (level + 1)) / 2.0;
    }

    /** La charge qu'il faut pour balayer : 185 % a l'epee, 190 % a la hache. */
    public static double sweepCharge(Kind kind) {
        return kind == Kind.AXE ? 1.90 : 1.85;
    }

    /** Un critique du Combat Test : 1,5 fois les degats, enchantements compris (et meme en courant). */
    public static double testDamage(double weapon, double enchant, boolean crit) {
        return (weapon + enchant) * (crit ? 1.5 : 1.0);
    }

    // ------------------------------------------------------------------ Combat Test : recul, bouclier, arc

    /** Le recul vertical d'une victime en l'air : comme au sol (Combat Test 5). */
    public static double airKnockbackY(double vy, double strength) {
        return Math.min(0.4, vy / 2.0 + strength);
    }

    /** Ce qu'arrete un bouclier d'un coup de melee : 5 au plus (10 avec une banniere). */
    public static double shieldBlocks(double damage, boolean banner) {
        return Math.max(0, Math.min(damage, banner ? 10 : 5));
    }

    /** La fatigue de l'arc : la precision se perd apres 3 secondes bande. */
    public static double bowFatigue(int ticksDrawn) {
        return Math.min(10.5, Math.max(0.5, 0.5 + 10.0 * (ticksDrawn - 60) / 140.0));
    }

    /** L'imprecision d'une fleche d'arc (1 aujourd'hui) ; 0,25 a l'arbalete. */
    public static double bowInaccuracy(int ticksDrawn) {
        return 0.25 * bowFatigue(ticksDrawn);
    }

    /** Une fleche bandee plus de 3 secondes perd son critique. */
    public static boolean bowKeepsCrit(int ticksDrawn) {
        return ticksDrawn <= 60;
    }

    /** Les soins instantanes : 6 par niveau au Combat Test (4, puis 8, aujourd'hui), soit 1,5 fois plus aux niveaux I et II. */
    public static final double INSTANT_HEALTH = 1.5;

    // ------------------------------------------------------------------ Bedrock

    /**
     * Le rang du materiau a Bedrock : 0 bois et or, 1 pierre et cuivre, 2 fer, 3 diamant, 4 netherite (c'est aussi le
     * bonus de degats de la lance d'aujourd'hui).
     */
    private static int bedrockTier(String material) {
        String m = material.toUpperCase(Locale.ROOT);
        if (m.startsWith("NETHERITE_")) return 4;
        if (m.startsWith("DIAMOND_")) return 3;
        if (m.startsWith("IRON_")) return 2;
        if (m.startsWith("STONE_") || m.startsWith("COPPER_")) return 1;
        return 0;
    }

    /**
     * Les degats d'un objet en main a Bedrock (bois et or, pierre et cuivre, fer, diamant, netherite) : epee 5 a 9, hache
     * 4 a 8, pioche et houe 3 a 7, pelle 2 a 6, lance 1 a 5 (ceux d'aujourd'hui) ; trident 9 ; main nue et tout le reste
     * 1. Rend -1 pour la masse, qui fait les memes degats qu'aujourd'hui.
     */
    public static double bedrockWeapon(String material) {
        int t = bedrockTier(material);
        return switch (kind(material)) {
            case SWORD -> 5 + t;
            case AXE -> 4 + t;
            case PICKAXE, HOE -> 3 + t;
            case SHOVEL -> 2 + t;
            case SPEAR -> 1 + t;
            case TRIDENT -> 9;
            case MACE -> -1;
            case OTHER -> 1;
        };
    }

    /**
     * Les degats des enchantements a Bedrock : Tranchant 1,25 par niveau ; Chatiment, Fleau des arthropodes et Empalement
     * 2,5 par niveau (a passer a 0 quand la cible n'y est pas sensible). La somme est arrondie a l'unite inferieure :
     * Tranchant I a V donne 1, 2, 3, 5 et 6.
     */
    public static double bedrockEnchant(int sharpness, int smite, int bane, int impaling) {
        return Math.floor(1.25 * sharpness + 2.5 * (smite + bane + impaling));
    }

    /** Une fleche d'arbalete fait toujours 9 degats a Bedrock. */
    public static final double BEDROCK_CROSSBOW = 9.0;

    /** Ce que perd un bouclier de Bedrock qui arrete un coup : les degats arrondis au-dessus, a partir de 3. */
    public static int bedrockShieldWear(double damage) {
        return damage >= 3 ? (int) Math.ceil(damage) : 0;
    }
}
