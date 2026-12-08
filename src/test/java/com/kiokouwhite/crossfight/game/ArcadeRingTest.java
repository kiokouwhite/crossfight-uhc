package com.kiokouwhite.crossfight.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Le plan de la salle des mini-jeux (game/ArcadeRing.java) : la place des postes, et les mondes ou l'on reste dans la salle. */
class ArcadeRingTest {

    /** Dix-neuf postes : les quatorze enigmes de la reserve, le casse-briques, les deux tirs, la simulation, la forge. */
    private static final int POSTS = 19;

    @Test
    void theFirstPostIsStraightAheadOfTheArrival() {
        int[][] spots = ArcadeRing.spots(POSTS, ArcadeRing.RADIUS);
        assertEquals(POSTS, spots.length);
        assertArrayEquals(new int[]{0, ArcadeRing.RADIUS}, spots[0], "l'arrivee regarde vers +z");
    }

    @Test
    void postsAreApartFromEachOtherAndFromTheWalls() {
        int[][] spots = ArcadeRing.spots(POSTS, ArcadeRing.RADIUS);
        for (int i = 0; i < spots.length; i++) {
            // un tableau se dresse devant son poste, cote arrivee : il lui faut de la place jusqu'au mur derriere, et sur les cotes
            assertTrue(Math.abs(spots[i][0]) <= ArcadeRing.HALF - 4 && Math.abs(spots[i][1]) <= ArcadeRing.HALF - 4, "poste " + i + " trop pres d'un mur");
            double centre = Math.hypot(spots[i][0], spots[i][1]);
            assertTrue(centre >= ArcadeRing.RADIUS - 1 && centre <= ArcadeRing.RADIUS + 1, "poste " + i + " hors du cercle");
            for (int j = i + 1; j < spots.length; j++) {
                double gap = Math.hypot(spots[i][0] - spots[j][0], spots[i][1] - spots[j][1]);
                assertTrue(gap >= 4, "postes " + i + " et " + j + " a " + gap + " blocs");
            }
        }
    }

    @Test
    void aSinglePostOrNoneStillWorks() {
        assertEquals(0, ArcadeRing.spots(0, ArcadeRing.RADIUS).length);
        assertArrayEquals(new int[]{0, 7}, ArcadeRing.spots(1, 7)[0]);
    }

    @Test
    void thePlayerStaysInTheArcadeOnlyInItsRoomAndTheDarkRooms() {
        assertTrue(ArcadeRing.keeps("crossfight_minijeux", "crossfight_minijeux", "crossfight_forge"));
        assertTrue(ArcadeRing.keeps("crossfight_forge", "crossfight_minijeux", "crossfight_forge"), "la forge et la simulation l'emmenent dans une salle noire");
        assertFalse(ArcadeRing.keeps("world", "crossfight_minijeux", "crossfight_forge"), "/cf lobby, une partie : il est sorti");
        assertFalse(ArcadeRing.keeps("crossfight_test", "crossfight_minijeux", "crossfight_forge"), "/cf test : il est sorti");
        assertFalse(ArcadeRing.keeps(null, "crossfight_minijeux", "crossfight_forge"));
    }
}
