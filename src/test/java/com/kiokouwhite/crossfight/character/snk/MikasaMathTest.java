package com.kiokouwhite.crossfight.character.snk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Les paliers de Mikasa (character/snk/MikasaMath.java) : ce que ses coups, ses coeurs encaisses et ses Plaies lui donnent. */
class MikasaMathTest {

    @Test
    void aForceTierEveryTenHitsUpToThree() {
        assertEquals(0, MikasaMath.forceTier(0));
        assertEquals(0, MikasaMath.forceTier(9));
        assertEquals(1, MikasaMath.forceTier(10));
        assertEquals(1, MikasaMath.forceTier(19.5));
        assertEquals(2, MikasaMath.forceTier(20));
        assertEquals(3, MikasaMath.forceTier(30));
        assertEquals(3, MikasaMath.forceTier(45), "pas de Force IV");
    }

    @Test
    void dixMilleLamesFollowsTheForceTier() {
        assertEquals(0.10, MikasaMath.lamesBonus(0), 1e-9);
        assertEquals(0.25, MikasaMath.lamesBonus(1), 1e-9);
        assertEquals(0.45, MikasaMath.lamesBonus(2), 1e-9);
        assertEquals(0.70, MikasaMath.lamesBonus(3), 1e-9);
    }

    @Test
    void theOathGivesResistanceAtFiveTenTwentyThirtyHearts() {
        assertEquals(0, MikasaMath.resistanceLevel(4.9));
        assertEquals(1, MikasaMath.resistanceLevel(5));
        assertEquals(2, MikasaMath.resistanceLevel(10));
        assertEquals(2, MikasaMath.resistanceLevel(19.9));
        assertEquals(3, MikasaMath.resistanceLevel(20));
        assertEquals(4, MikasaMath.resistanceLevel(30));
        assertEquals(4, MikasaMath.resistanceLevel(80), "Resistance IV au plus");
        assertEquals(5, MikasaMath.nextResistanceAt(0));
        assertEquals(20, MikasaMath.nextResistanceAt(12));
        assertEquals(0, MikasaMath.nextResistanceAt(30));
    }

    @Test
    void theOfferingScalesWithTheHeartsGiven() {
        int[][] expected = {{2, 1, 0}, {4, 1, 1}, {6, 2, 1}, {8, 3, 2}};
        for (int[] row : expected) {
            assertEquals(row[1], MikasaMath.offrandeSpeed(row[0]), row[0] + " coeurs : Speed");
            assertEquals(row[2], MikasaMath.offrandeForce(row[0]), row[0] + " coeurs : Force");
        }
    }

    @Test
    void woundsStackTheirDebuffs() {
        // Plaies -> Brittleness, Lenteur, Faiblesse, pommes dorees coupees
        int[][] expected = {{0, 0, 0, 0, 0}, {1, 0, 0, 0, 0}, {2, 1, 0, 0, 0}, {3, 1, 0, 0, 0}, {4, 2, 1, 0, 0}, {6, 3, 2, 0, 0},
                {7, 3, 2, 0, 0}, {8, 3, 2, 1, 0}, {9, 3, 2, 1, 0}, {10, 3, 2, 1, 1}};
        for (int[] row : expected) {
            assertEquals(row[1], MikasaMath.plaieBrittleness(row[0]), row[0] + " Plaies : Brittleness");
            assertEquals(row[2], MikasaMath.plaieSlowness(row[0]), row[0] + " Plaies : Lenteur");
            assertEquals(row[3] == 1, MikasaMath.plaieWeakness(row[0]), row[0] + " Plaies : Faiblesse");
            assertEquals(row[4] == 1, MikasaMath.plaieNoApple(row[0]), row[0] + " Plaies : pommes dorees");
        }
    }

    @Test
    void theLastOathFollowsTheWoundsOfEachEnemy() {
        double[][] expected = {{0, 0.10, 0}, {1, 0.10, 0}, {2, 0.20, 1}, {4, 0.30, 1}, {6, 0.45, 2}, {8, 0.55, 2}, {10, 0.70, 3}};
        for (double[] row : expected) {
            assertEquals(row[1], MikasaMath.sermentBonus((int) row[0]), 1e-9, (int) row[0] + " Plaies : vitesse");
            assertEquals((int) row[2], MikasaMath.sermentResistance((int) row[0]), (int) row[0] + " Plaies : Resistance");
        }
    }

    @Test
    void aFasterStrikeLeavesLessImmunityWithoutAttackCooldown() {
        assertEquals(20, MikasaMath.legacyNoDamageTicks(0), "sans bonus : l'invulnerabilite habituelle");
        assertEquals(19, MikasaMath.legacyNoDamageTicks(0.10));
        assertEquals(16, MikasaMath.legacyNoDamageTicks(0.70));
        for (double b = 0; b <= 0.7; b += 0.05)
            assertTrue(MikasaMath.legacyNoDamageTicks(b) > 10, "la victime reste invulnerable un instant");
    }
}
