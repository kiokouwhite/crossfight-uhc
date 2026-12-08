package com.kiokouwhite.crossfight.game;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Les calculs de « /cf test <lieu> » (game/Rush.java). */
class RushTest {

    private static final List<String> NAMES = List.of("beacon_academy", "central_town", "chromapolis", "cocorico", "jouki", "laputa", "mondstadt", "pearl", "pueblo");

    @Test
    void aPlaceIsNamedExactlyOrByItsOnlyPrefix() {
        assertEquals("jouki", Rush.resolve("jouki", NAMES));
        assertEquals("jouki", Rush.resolve("JOUKI", NAMES), "la casse ne compte pas");
        assertEquals("mondstadt", Rush.resolve("mond", NAMES));
        assertEquals("beacon_academy", Rush.resolve("beacon-academy", NAMES), "un tiret vaut un souligne");
        assertEquals("pearl", Rush.resolve("pea", NAMES));
        assertNull(Rush.resolve("pe", NAMES), "trois lettres au moins : une faute de frappe ne pose pas un lieu");
        assertNull(Rush.resolve("sel", List.of("selva")), "selection commence pareil : on ne devine pas");
        assertNull(Rush.resolve("for", List.of("forteresse")), "foret (autre nom d'arbre) commence pareil");
        assertEquals("selva", Rush.resolve("selv", List.of("selva")));
        assertNull(Rush.resolve("c", NAMES), "trois lieux commencent par c : on ne devine pas");
        assertNull(Rush.resolve("p", NAMES));
        assertNull(Rush.resolve("hyrule", NAMES));
        assertNull(Rush.resolve("", NAMES));
        assertNull(Rush.resolve(null, NAMES));
    }

    @Test
    void anExactNameWinsOverLongerOnes() {
        assertEquals("pearl", Rush.resolve("pearl", List.of("pearl_harbor", "pearl")));
    }

    @Test
    void completionOffersThePlacesThatStartSo() {
        assertEquals(List.of("central_town", "chromapolis", "cocorico"), Rush.complete("c", NAMES));
        assertEquals(List.of("chromapolis"), Rush.complete("CH", NAMES));
        assertEquals(NAMES, Rush.complete("", NAMES));
        assertTrue(Rush.complete("z", NAMES).isEmpty());
    }

    @Test
    void aPlaceIsInsideTheBorderWhenItsCentreIs() {
        assertTrue(Rush.inside(850, -192, -192, 384, 384), "le lieu du centre");
        assertTrue(Rush.inside(850, 700, -400, 256, 256), "il depasse, mais son centre (828) est dedans");
        assertFalse(Rush.inside(850, 2992, 100, 320, 320), "pose avec une bordure plus grande");
        assertFalse(Rush.inside(850, 0, -2608, 320, 320));
        assertTrue(Rush.inside(3000, 2592, -2608, 320, 320));
    }

    @Test
    void onlyTheAwaitedPlaceGoesFaster() {
        assertEquals(2, Rush.batch(false, 2, 6));
        assertEquals(6, Rush.batch(true, 2, 6));
        assertEquals(2, Rush.batch(true, 2, 0), "jamais plus lent que les autres");
        assertEquals(16, Rush.batch(true, 2, 500), "ni au point de figer le serveur");
    }

    @Test
    void progressIsOnlyFullAtTheEnd() {
        assertEquals(0, Rush.percent(0, 225));
        assertEquals(50, Rush.percent(113, 225));
        assertEquals(99, Rush.percent(224, 225));
        assertEquals(100, Rush.percent(225, 225));
        assertEquals(100, Rush.percent(0, 0));
    }

    @Test
    void theTimeLeftFollowsThePaceSoFar() {
        assertEquals(-1, Rush.eta(0, 0, 225, 0), "rien de fait : on ne sait pas");
        assertEquals(10, Rush.eta(0, 75, 225, 5000), "75 chunks en 5 s, il en reste 150");
        assertEquals(5, Rush.eta(100, 150, 200, 5000), "une pose reprise ne compte que ce qu'elle a fait depuis");
        assertEquals(-1, Rush.eta(100, 100, 200, 3000));
        assertEquals(0, Rush.eta(0, 225, 225, 9000));
    }

    @Test
    void theTimeLeftIsSaidInFrench() {
        assertEquals("", Rush.left(-1));
        assertEquals("encore 1 s", Rush.left(0));
        assertEquals("encore 12 s", Rush.left(12));
        assertEquals("encore 1 min 05", Rush.left(65));
    }
}
