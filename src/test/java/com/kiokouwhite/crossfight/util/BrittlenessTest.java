package com.kiokouwhite.crossfight.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Brittleness (util/Brittleness.java) : +20 % de degats subis par palier. */
class BrittlenessTest {

    @Test
    void eachTierAddsTwentyPercent() {
        assertEquals(1.0, Brittleness.multiplierFor(0), 1e-9);
        assertEquals(1.2, Brittleness.multiplierFor(1), 1e-9);
        assertEquals(1.6, Brittleness.multiplierFor(3), 1e-9);
        assertEquals(1.0, Brittleness.multiplierFor(-2), 1e-9, "jamais moins de degats");
    }
}
