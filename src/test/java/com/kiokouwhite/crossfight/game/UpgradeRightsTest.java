package com.kiokouwhite.crossfight.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Les droits de fabriquer une Amelioration d'armure, et l'attente entre deux tirs d'Hyrule (game/UpgradeRights.java). */
class UpgradeRightsTest {

    @Test
    void oneRightPerGamePlusOnePerShotWon() {
        assertEquals(1, UpgradeRights.left(0, 0), "le droit de base");
        assertEquals(0, UpgradeRights.left(0, 1), "une fabriquee : plus rien sans tir gagne");
        assertEquals(1, UpgradeRights.left(1, 1), "un tir gagne en rend une");
        assertEquals(3, UpgradeRights.left(2, 0), "les droits se cumulent");
        assertEquals(0, UpgradeRights.left(1, 5), "jamais negatif");
    }

    @Test
    void theWaitFollowsThePlaceMood() {
        assertEquals(20, UpgradeRights.minutes(UpgradeRights.WAIT, 1));
        assertEquals(10, UpgradeRights.minutes(UpgradeRights.WAIT, 2), "lieu renforce");
        assertEquals(40, UpgradeRights.minutes(UpgradeRights.WAIT, 0.5), "lieu affaibli");
        assertEquals(1, UpgradeRights.minutes(1, 1), "arrondi vers le haut : jamais 0 minute tant qu'il reste de l'attente");
    }
}
