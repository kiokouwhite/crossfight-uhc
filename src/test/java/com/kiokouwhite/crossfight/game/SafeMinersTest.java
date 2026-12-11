package com.kiokouwhite.crossfight.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Le scenario Safe Miners (game/SafeMiners.java) : ce qu'il reduit, et pour qui. */
class SafeMinersTest {

    private static double kept(double y, String cause) {
        return SafeMiners.kept(y, true, false, cause, false, false, null, 1000);
    }

    @Test
    void underLayer32DamageThatNoPlayerDealtIsHalved() {
        for (String cause : new String[]{"FALL", "LAVA", "FIRE", "FIRE_TICK", "ENTITY_ATTACK", "PROJECTILE", "ENTITY_EXPLOSION", "DROWNING", "SUFFOCATION"})
            assertEquals(0.5, kept(12, cause), cause);
        assertEquals(0.5, kept(31.99, "FALL"));
        assertEquals(0.5, kept(-58, "LAVA"));
    }

    @Test
    void fromLayer32UpNothingChanges() {
        assertEquals(1, kept(32, "FALL"));
        assertEquals(1, kept(64, "LAVA"));
    }

    @Test
    void aPlayersBlowOrAnAbilityIsNeverReduced() {
        assertEquals(1, SafeMiners.kept(12, true, false, "ENTITY_ATTACK", true, false, null, 1000));
        assertEquals(1, SafeMiners.kept(12, true, false, "PROJECTILE", true, false, null, 1000));
        assertEquals(1, SafeMiners.kept(12, true, false, "ENTITY_ATTACK", false, true, null, 1000));
    }

    @Test
    void decidedDeathsPluginDamageAndPoisonsKeepTheirFullDamage() {
        for (String cause : new String[]{"VOID", "KILL", "SUICIDE", "WORLD_BORDER", "CUSTOM", "POISON", "WITHER"})
            assertEquals(1, kept(12, cause), cause);
    }

    @Test
    void onlyOnTheMapAndOutsidePlaces() {
        assertEquals(1, SafeMiners.kept(12, false, false, "FALL", false, false, null, 1000));
        assertEquals(1, SafeMiners.kept(12, true, true, "FALL", false, false, null, 1000));
    }

    @Test
    void aPlayerHitByAnotherStaysUnprotectedForTenSeconds() {
        assertEquals(1, SafeMiners.kept(12, true, false, "FALL", false, false, 900, 1000));
        assertEquals(1, SafeMiners.kept(12, true, false, "FIRE_TICK", false, false, 801, 1000));
        assertEquals(0.5, SafeMiners.kept(12, true, false, "FALL", false, false, 800, 1000));
        assertEquals(0.5, SafeMiners.kept(12, true, false, "FALL", false, false, 100, 1000));
    }
}
