package com.kiokouwhite.crossfight.game;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SpreadTest {

    @Test
    void unRayonPlusPetitQueLaBordureResteTelQuel() {
        assertEquals(500, Spread.insideBorder(500, 2000));
        assertEquals(800, Spread.insideBorder(800, 2000));
    }

    @Test
    void laDispersionTientDansUneBordurePlusPetite() {
        // /cf prevoir 12 : bordure de 600 blocs de rayon, dispersion de 800.
        assertEquals(590, Spread.insideBorder(800, 1200));
    }

    @Test
    void laReapparitionTientDansLaBordureReduite() {
        // Bordure finale de 100 blocs de rayon, reapparition dans 500.
        assertEquals(90, Spread.insideBorder(500, 200));
    }

    @Test
    void uneBordureMinusculeNeDonneJamaisUnRayonNul() {
        assertEquals(10, Spread.insideBorder(500, 20));
        assertEquals(1, Spread.insideBorder(500, 1));
        assertEquals(500, Spread.insideBorder(500, 5.9e7));
    }
}
