package com.kiokouwhite.crossfight.character.snk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LivaiMathTest {

    @Test
    void lesPaliersDuDemembrement() {
        assertEquals(0, LivaiMath.tier(0));
        assertEquals(0, LivaiMath.tier(2.5));
        assertEquals(1, LivaiMath.tier(3));
        assertEquals(1, LivaiMath.tier(5.5));
        assertEquals(2, LivaiMath.tier(6));
        assertEquals(3, LivaiMath.tier(9));
        assertEquals(4, LivaiMath.tier(12));
        assertEquals(4, LivaiMath.tier(40));
    }

    @Test
    void leCoupNeDepenseQueLePalierAtteint() {
        assertEquals(0, LivaiMath.spent(2), 1e-9);
        assertEquals(6, LivaiMath.spent(7), 1e-9);
        assertEquals(1, 7 - LivaiMath.spent(7), 1e-9);
        assertEquals(12, LivaiMath.spent(14), 1e-9);
        assertEquals(2, 14 - LivaiMath.spent(14), 1e-9);
    }

    @Test
    void laDeuxiemeLameNeTuePas() {
        assertEquals(0.5, LivaiMath.drain(10), 1e-9);
        assertEquals(0.5, LivaiMath.drain(1), 1e-9);
        assertEquals(0.25, LivaiMath.drain(0.75), 1e-9);
        assertEquals(0, LivaiMath.drain(0.5), 1e-9);
        assertFalse(LivaiMath.drained(1));
        assertTrue(LivaiMath.drained(0.5));
        assertTrue(LivaiMath.drained(0.495));
    }

    @Test
    void lUltimeLaisseUnCoeur() {
        assertEquals(9, LivaiMath.offered(10), 1e-9);
        assertEquals(2.5, LivaiMath.offered(3.5), 1e-9);
        assertEquals(0, LivaiMath.offered(1), 1e-9);
        assertEquals(0, LivaiMath.offered(0.5), 1e-9);
    }

    @Test
    void laTeteEstLeQuartDuHaut() {
        // Un joueur debout : 1,8 bloc de haut, la tete a partir de 1,35.
        assertTrue(LivaiMath.head(64 + 1.6, 64, 64 + 1.8));
        assertTrue(LivaiMath.head(64 + 1.35, 64, 64 + 1.8));
        assertFalse(LivaiMath.head(64 + 1.3, 64, 64 + 1.8));
        assertFalse(LivaiMath.head(64 + 0.4, 64, 64 + 1.8));
    }
}
