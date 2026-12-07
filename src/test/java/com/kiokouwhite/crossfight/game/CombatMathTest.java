package com.kiokouwhite.crossfight.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Les chiffres des combats contre leurs sources : le tableau des armes du Combat Test 8c (wiki de Minecraft, page
 * "Java Edition Combat Tests") et le code de la 1.7.10 (coups critiques, Tranchant).
 */
class CombatMathTest {

    private static void stats(String material, double damage, double speed, double reach) {
        CombatMath.Stats s = CombatMath.stats(material);
        assertNotNull(s, material);
        assertEquals(damage, s.damage(), 1e-9, material + " : degats");
        assertEquals(speed, s.speed(), 1e-9, material + " : vitesse");
        assertEquals(reach, s.reach(), 1e-9, material + " : portee");
    }

    @Test
    void weaponsMatchCombatTest8c() {
        stats("WOODEN_SWORD", 4, 3, 3); stats("GOLDEN_SWORD", 4, 3, 3); stats("STONE_SWORD", 4, 3, 3);
        stats("IRON_SWORD", 5, 3, 3); stats("DIAMOND_SWORD", 6, 3, 3); stats("NETHERITE_SWORD", 7, 3, 3);
        stats("WOODEN_AXE", 5, 2, 2.5); stats("GOLDEN_AXE", 5, 2, 2.5); stats("STONE_AXE", 5, 2, 2.5);
        stats("IRON_AXE", 6, 2, 2.5); stats("DIAMOND_AXE", 7, 2, 2.5); stats("NETHERITE_AXE", 8, 2, 2.5);
        stats("WOODEN_PICKAXE", 3, 2.5, 2.5); stats("IRON_PICKAXE", 4, 2.5, 2.5); stats("DIAMOND_PICKAXE", 5, 2.5, 2.5); stats("NETHERITE_PICKAXE", 6, 2.5, 2.5);
        stats("WOODEN_SHOVEL", 2, 2, 2.5); stats("IRON_SHOVEL", 3, 2, 2.5); stats("DIAMOND_SHOVEL", 4, 2, 2.5); stats("NETHERITE_SHOVEL", 5, 2, 2.5);
        stats("WOODEN_HOE", 2, 2, 3.5); stats("GOLDEN_HOE", 2, 3.5, 3.5); stats("STONE_HOE", 2, 2.5, 3.5);
        stats("IRON_HOE", 3, 3, 3.5); stats("DIAMOND_HOE", 3, 3.5, 3.5); stats("NETHERITE_HOE", 4, 3.5, 3.5);
        stats("TRIDENT", 7, 2, 3.5);
        stats("COPPER_SWORD", 4, 3, 3);
        stats("AIR", 2, 2.5, 2.5); stats("GOLDEN_APPLE", 2, 2.5, 2.5);
        assertNull(CombatMath.stats("MACE"));
        assertEquals(CombatMath.Kind.PICKAXE, CombatMath.kind("IRON_PICKAXE"));
        assertEquals(CombatMath.Kind.AXE, CombatMath.kind("IRON_AXE"));
    }

    /**
     * La lance (26.3, que le Combat Test n'avait pas) garde ses chiffres d'aujourd'hui (Item.Properties.spear) : 1 degat
     * plus le bonus du materiau, une attaque par duree (en float, comme le jeu), 4,5 blocs de portee.
     */
    @Test
    void spearsKeepTodaysValues() {
        String[] tiers = {"WOODEN", "GOLDEN", "STONE", "COPPER", "IRON", "DIAMOND", "NETHERITE"};
        double[] damage = {1, 1, 2, 2, 3, 4, 5};
        float[] duration = {0.65f, 0.95f, 0.75f, 0.85f, 0.95f, 1.05f, 1.15f};
        double[] perSecond = {1.538, 1.053, 1.333, 1.176, 1.053, 0.952, 0.870};
        for (int i = 0; i < tiers.length; i++) {
            String spear = tiers[i] + "_SPEAR";
            stats(spear, damage[i], 1f / duration[i], 4.5);
            assertEquals(perSecond[i], CombatMath.stats(spear).speed(), 1e-3, spear + " : coups par seconde");
            // La vitesse du jeu : 4 de base plus la modification de l'objet (1/duree - 4) ; le Combat Test n'y ajoute rien.
            assertEquals(4.0 + ((double) (1f / duration[i]) - 4.0), CombatMath.stats(spear).speed(), 1e-9, spear + " : ecart de vitesse");
            assertEquals(CombatMath.Kind.SPEAR, CombatMath.kind(spear));
            assertEquals(damage[i], CombatMath.bedrockWeapon(spear), 1e-9, spear + " : Bedrock");
        }
        // La lance d'Anna (fer) ne frappe plus comme la main nue.
        assertNotEquals(CombatMath.FIST, CombatMath.stats("IRON_SPEAR"));
        assertNotEquals(1.0, CombatMath.bedrockWeapon("IRON_SPEAR"));
        // Les autres objets gardent leur famille.
        assertEquals(CombatMath.Kind.SWORD, CombatMath.kind("IRON_SWORD"));
        assertEquals(CombatMath.Kind.TRIDENT, CombatMath.kind("TRIDENT"));
        assertEquals(CombatMath.Kind.OTHER, CombatMath.kind("STICK"));
    }

    @Test
    void characterWeaponsKeepTheirShape() {
        assertEquals(3.0, CombatMath.characterWeapon("IRON_SWORD", false).speed());
        assertEquals(3.0, CombatMath.characterWeapon("IRON_SWORD", false).reach());
        assertEquals(2.0, CombatMath.characterWeapon("IRON_AXE", true).speed());
        assertEquals(2.5, CombatMath.characterWeapon("IRON_AXE", true).reach());
        assertEquals(3.5, CombatMath.characterWeapon("DIAMOND_HOE", false).reach());
    }

    @Test
    void chargeAndTiming() {
        // Epee : 3 coups par seconde, soit 100 % en 6,7 ticks : le coup part au 7e tick, les 195 % au 13e.
        assertEquals(7, CombatMath.ticksTo(3.0, 1.0));
        assertEquals(13, CombatMath.ticksTo(3.0, CombatMath.LONG_REACH));
        assertTrue(CombatMath.charge(7, 3.0) >= 1.0);
        assertTrue(CombatMath.charge(6, 3.0) < 1.0);
        assertTrue(CombatMath.charge(6, 3.0) >= CombatMath.BUFFER);
        assertTrue(CombatMath.charge(13, 3.0) >= CombatMath.LONG_REACH);
        assertTrue(CombatMath.charge(12, 3.0) < CombatMath.LONG_REACH);
        assertEquals(2.0, CombatMath.charge(10_000, 3.0));
        // Hache : 2 coups par seconde, 100 % en 10 ticks. Main nue : 2,5, en 8.
        assertEquals(10, CombatMath.ticksTo(2.0, 1.0));
        assertEquals(8, CombatMath.ticksTo(2.5, 1.0));
        assertEquals(1, CombatMath.ticksTo(1000, 1.0));
    }

    @Test
    void fasterWeaponsLeaveLessImmunity() {
        // L'invulnerabilite (la moitie de ce nombre) ne doit jamais empecher le coup suivant d'une arme bien rythmee.
        for (double speed : new double[]{2.0, 2.5, 3.0, 3.5}) {
            int next = CombatMath.ticksTo(speed, 1.0);
            int max = CombatMath.immunity(speed);
            assertTrue(max - next <= max / 2.0, "vitesse " + speed + " : le coup suivant tomberait encore dans l'invulnerabilite");
        }
        assertEquals(20, CombatMath.immunity(2.0));
        assertEquals(14, CombatMath.immunity(3.0));
        // Une arme sans temps de recharge ne fait pas tomber l'invulnerabilite sous 6 ticks.
        assertEquals(12, CombatMath.immunity(1000));
    }

    @Test
    void oldCritsAreOneAndAHalf() {
        // Epee en fer (6) en tombant, Tranchant II : 6 x 1,5 + 2,5.
        assertEquals(11.5, CombatMath.oldDamage(6, true, 2), 1e-9);
        assertEquals(8.5, CombatMath.oldDamage(6, false, 2), 1e-9);
        assertEquals(2.5, CombatMath.oldDamage(0, true, 2), 1e-9);
        assertEquals(0, CombatMath.modernSharpness(0));
        assertEquals(1.0, CombatMath.modernSharpness(1));
        assertEquals(3.0, CombatMath.modernSharpness(5));
    }

    @Test
    void combatTestDetails() {
        assertEquals(0.25, CombatMath.sweepRatio(1), 1e-9);
        assertEquals(1.0 / 3, CombatMath.sweepRatio(2), 1e-9);
        assertEquals(0.375, CombatMath.sweepRatio(3), 1e-9);
        assertEquals(0, CombatMath.sweepRatio(0));
        assertEquals(9.0, CombatMath.testDamage(5, 1, true), 1e-9);
        assertEquals(5, CombatMath.shieldBlocks(7, false));
        assertEquals(7, CombatMath.shieldBlocks(7, true));
        assertEquals(3, CombatMath.shieldBlocks(3, false));
        assertEquals(0.5, CombatMath.bowFatigue(20));
        assertEquals(0.5, CombatMath.bowFatigue(60));
        assertEquals(10.5, CombatMath.bowFatigue(200));
        assertEquals(0.125, CombatMath.bowInaccuracy(30), 1e-9);
        assertTrue(CombatMath.bowKeepsCrit(60));
        assertFalse(CombatMath.bowKeepsCrit(61));
        assertEquals(0.4, CombatMath.airKnockbackY(0.5, 0.4), 1e-9);
        assertEquals(0.2, CombatMath.airKnockbackY(-0.4, 0.4), 1e-9);
    }

    /** Les tableaux des pages Sword, Axe, Pickaxe, Shovel, Hoe et Trident du wiki de Minecraft, colonne Bedrock Edition. */
    @Test
    void bedrockWeapons() {
        String[] tiers = {"WOODEN", "GOLDEN", "STONE", "COPPER", "IRON", "DIAMOND", "NETHERITE"};
        double[] rank = {0, 0, 1, 1, 2, 3, 4};
        for (int i = 0; i < tiers.length; i++) {
            assertEquals(5 + rank[i], CombatMath.bedrockWeapon(tiers[i] + "_SWORD"), 1e-9, tiers[i] + " sword");
            assertEquals(4 + rank[i], CombatMath.bedrockWeapon(tiers[i] + "_AXE"), 1e-9, tiers[i] + " axe");
            assertEquals(3 + rank[i], CombatMath.bedrockWeapon(tiers[i] + "_PICKAXE"), 1e-9, tiers[i] + " pickaxe");
            assertEquals(3 + rank[i], CombatMath.bedrockWeapon(tiers[i] + "_HOE"), 1e-9, tiers[i] + " hoe");
            assertEquals(2 + rank[i], CombatMath.bedrockWeapon(tiers[i] + "_SHOVEL"), 1e-9, tiers[i] + " shovel");
        }
        assertEquals(8, CombatMath.bedrockWeapon("DIAMOND_SWORD"));
        assertEquals(9, CombatMath.bedrockWeapon("TRIDENT"));
        assertEquals(1, CombatMath.bedrockWeapon("AIR"));
        assertEquals(1, CombatMath.bedrockWeapon("STICK"));
        assertEquals(-1, CombatMath.bedrockWeapon("MACE"));
    }

    /** Page Melee attack du wiki : a Bedrock, les degats des enchantements sont additionnes puis arrondis vers le bas. */
    @Test
    void bedrockEnchantmentsAreFloored() {
        double[] sharpness = {0, 1, 2, 3, 5, 6};
        for (int level = 0; level <= 5; level++)
            assertEquals(sharpness[level], CombatMath.bedrockEnchant(level, 0, 0, 0), 1e-9, "Tranchant " + level);
        // Tranchant I et Chatiment I : 3 et non 3,75.
        assertEquals(3, CombatMath.bedrockEnchant(1, 1, 0, 0), 1e-9);
        assertEquals(12, CombatMath.bedrockEnchant(0, 0, 0, 5), 1e-9);
        assertEquals(9.0, CombatMath.BEDROCK_CROSSBOW);
        assertEquals(0, CombatMath.bedrockShieldWear(2.9));
        assertEquals(3, CombatMath.bedrockShieldWear(3));
        assertEquals(8, CombatMath.bedrockShieldWear(7.2));
    }
}
