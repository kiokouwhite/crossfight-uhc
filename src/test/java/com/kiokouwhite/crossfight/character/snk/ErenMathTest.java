package com.kiokouwhite.crossfight.character.snk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ErenMathTest {

    @Test
    void laJaugeVaDe50A100() {
        assertEquals(50, ErenMath.rageMax(0));
        assertEquals(57, ErenMath.rageMax(1));
        assertEquals(92, ErenMath.rageMax(6));
        assertEquals(100, ErenMath.rageMax(7));
    }

    @Test
    void uneBarreDeViePerdueRemplitToujoursLaJauge() {
        for (int n = 0; n <= 7; n++) assertEquals(ErenMath.rageMax(n), ErenMath.rageFor(20, n), 1e-9);
        assertEquals(5, ErenMath.ragePerHeart(0));
        assertEquals(10, ErenMath.ragePerHeart(7));
    }

    @Test
    void laRageDevientDesCoeursDeTitan() {
        // 50 de Rage : 10 coeurs, soit 20 points de vie ; 100 de Rage : 20 coeurs.
        assertEquals(20, ErenMath.titanHealth(50), 1e-9);
        assertEquals(40, ErenMath.titanHealth(100), 1e-9);
        assertEquals(0, ErenMath.titanHealth(0));
    }

    @Test
    void lAcharnementMonteJusquaCinqCoups() {
        assertEquals(0.5, ErenMath.hound(1));
        assertEquals(2.5, ErenMath.hound(5));
        assertEquals(2.5, ErenMath.hound(9));
        assertEquals(0, ErenMath.hound(0));
    }

    @Test
    void leDiamantNeVautPlusQueDuFer() {
        assertEquals(2, ErenMath.armorLost("DIAMOND_CHESTPLATE"));
        assertEquals(1, ErenMath.armorLost("DIAMOND_HELMET"));
        assertEquals(1, ErenMath.armorLost("DIAMOND_LEGGINGS"));
        assertEquals(1, ErenMath.armorLost("DIAMOND_BOOTS"));
        assertEquals(0, ErenMath.armorLost("IRON_CHESTPLATE"));
        assertEquals(0, ErenMath.armorLost("DIAMOND_SWORD"));
        assertEquals(2, ErenMath.toughnessLost("DIAMOND_BOOTS"));
        assertEquals(0, ErenMath.toughnessLost("IRON_BOOTS"));
        assertEquals(3, ErenMath.toughnessLost("NETHERITE_HELMET"));
    }
}
