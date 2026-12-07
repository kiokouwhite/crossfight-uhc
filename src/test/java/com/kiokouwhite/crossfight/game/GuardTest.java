package com.kiokouwhite.crossfight.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ce qui est garde (game/Guard.java) : les lieux poses selon la regle lieux-proteges et l'avancement de leur pose, et la
 * place des elements du jeu (game/Fixtures.java).
 */
class GuardTest {

    @Test
    void placesAreFreeByDefaultOnceTheirPoseIsDone() {
        assertFalse(Guard.shields(false, true, false), "regle sur non, pose finie : on y fait tout");
        assertFalse(Guard.shields(false, true, true));
        assertTrue(Guard.shields(false, false, true), "une pose en cours, ou qui reprendra, est gardee quoi qu'il arrive");
        assertTrue(Guard.shields(true, true, false), "regle sur oui : la protection d'avant");
        assertTrue(Guard.shields(true, false, false));
    }

    @Test
    void aPoseThatWillNeverResumeIsNotGuardedForever() {
        // Le monde du lieu ne peut plus servir, les lieux sont desactives, ou sa fiche a ete retiree : la pose ne finira pas.
        assertFalse(Guard.shields(false, false, false));
    }

    @Test
    void preciousBlocksAreTheLootOfAPlace() {
        for (String m : new String[]{"NETHERITE_BLOCK", "ANCIENT_DEBRIS", "DIAMOND_BLOCK", "EMERALD_BLOCK", "GOLD_BLOCK", "IRON_BLOCK",
                "RAW_GOLD_BLOCK", "BEACON", "ANVIL", "DAMAGED_ANVIL", "ENCHANTING_TABLE", "HEAVY_CORE", "SHULKER_BOX", "PURPLE_SHULKER_BOX"})
            assertTrue(Guard.precious(m), m);
        for (String m : new String[]{"STONE", "OAK_PLANKS", "DIAMOND_ORE", "DEEPSLATE_GOLD_ORE", "IRON_ORE", "GOLD_NUGGET", "CHEST", "OBSIDIAN"})
            assertFalse(Guard.precious(m), m + " : pas un tresor (les minerais, la map en a)");
    }

    @Test
    void annaHoldsHerTwoBlocksAndTheOneUnderHerFeet() {
        // Un mannequin de 0,6 x 1,8, debout au milieu de la case (10, 64, -3).
        Guard.Span s = Guard.Span.of(10.2, 64, -2.7, 10.8, 65.8, -2.1, true);
        assertTrue(s.holds(10, 63, -3), "le sol sous ses pieds");
        assertTrue(s.holds(10, 64, -3));
        assertTrue(s.holds(10, 65, -3));
        assertFalse(s.holds(10, 66, -3), "rien au-dessus de sa tete");
        assertFalse(s.holds(10, 62, -3), "une seule couche dessous");
        assertFalse(s.holds(9, 64, -3), "pas les cases voisines");
        assertFalse(s.holds(11, 63, -3));
        assertFalse(s.holds(10, 64, -2));
    }

    @Test
    void underIsOnlyTheLayerBeneathItsFeet() {
        Guard.Span s = Guard.Span.of(10.2, 64, -2.7, 10.8, 65.8, -2.1, false);
        assertTrue(s.under(10, 63, -3), "le sol sous ses pieds : il ne se casse pas");
        assertFalse(s.under(10, 64, -3), "sa case : ce qui s'y trouverait se casse");
        assertFalse(s.under(10, 62, -3));
        assertFalse(s.under(11, 63, -3));
    }

    @Test
    void withoutGroundOnlyTheBlocksItStandsIn() {
        Guard.Span s = Guard.Span.of(10.2, 64, -2.7, 10.8, 65.8, -2.1, false);
        assertFalse(s.holds(10, 63, -3), "on peut poser sous elle si son sol manque");
        assertTrue(s.holds(10, 64, -3));
        assertTrue(s.holds(10, 65, -3));
    }

    @Test
    void wideClickZonesDoNotSpillOnNeighbours() {
        // Une borne : zone de clic de 1,4 x 2,2 centree sur la case (0, 70, 0).
        Guard.Span borne = Guard.Span.of(-0.2, 70, -0.2, 1.2, 72.2, 1.2, true);
        assertEquals(new Guard.Span(0, 69, 0, 0, 71, 0), borne, "une colonne : le sol, et deux blocs de haut (2,2 ne mord que de 0,2 sur le troisieme)");
        // Un pilier : 1,1 x 2,5.
        Guard.Span pillar = Guard.Span.of(4.95, 64, 6.95, 6.05, 66.5, 8.05, true);
        assertEquals(new Guard.Span(5, 63, 7, 5, 66, 7), pillar);
        // Un pot : 0,95 x 1.
        Guard.Span pot = Guard.Span.of(2.025, 64, 2.025, 2.975, 65, 2.975, true);
        assertEquals(new Guard.Span(2, 63, 2, 2, 64, 2), pot);
    }

    @Test
    void aBoxAcrossABorderHoldsBothSidesOnlyWhenItReallyBitesOnThem() {
        // Une zone de 2 blocs de large, centree sur une limite de cases : elle tient les deux.
        Guard.Span two = Guard.Span.of(9.0, 64, 0.1, 11.0, 65, 0.9, false);
        assertTrue(two.holds(9, 64, 0));
        assertTrue(two.holds(10, 64, 0));
        assertFalse(two.holds(11, 64, 0), "un bord pile sur la limite ne prend pas la case suivante");
        // A peine 0,1 sur la case voisine : elle ne la tient pas.
        Guard.Span edge = Guard.Span.of(9.9, 64, 0.1, 11.0, 65, 0.9, false);
        assertFalse(edge.holds(9, 64, 0));
        assertTrue(edge.holds(10, 64, 0));
    }

    @Test
    void aDisplayWithoutSizeHoldsTheBlockItIsInAndItsGround() {
        // Un drapeau ou un pilier rallume : un affichage, sans boite, pose au milieu de la case (3, 80, 4).
        Guard.Span flag = Guard.Span.of(3.5, 80, 4.5, 3.5, 80, 4.5, true);
        assertEquals(new Guard.Span(3, 79, 4, 3, 80, 4), flag);
        // Pose pile sur un coin de case : toujours une seule colonne.
        Guard.Span corner = Guard.Span.of(3.0, 80, 4.0, 3.0, 80, 4.0, false);
        assertEquals(new Guard.Span(3, 80, 4, 3, 80, 4), corner);
    }

    @Test
    void standingOnASlabKeepsTheSlab() {
        // Les pieds a mi-hauteur de la case 64 (une dalle) : la dalle est tenue, et le bloc dessous.
        Guard.Span s = Guard.Span.of(0.2, 64.5, 0.2, 0.8, 66.3, 0.8, true);
        assertTrue(s.holds(0, 64, 0));
        assertTrue(s.holds(0, 63, 0));
        assertTrue(s.holds(0, 66, 0));
    }

    @Test
    void negativeCoordinatesRoundDownward() {
        Guard.Span s = Guard.Span.of(-5.8, -10, -5.8, -5.2, -8.2, -5.2, true);
        assertEquals(new Guard.Span(-6, -11, -6, -6, -9, -6), s);
    }

    @Test
    void aPistonTouchesTheBlockWhereItGoesAndWhereItComesFrom() {
        int[][] cells = Guard.pistonCells(10, 64, 10, 1, 0, 0);
        assertArrayEquals(new int[]{10, 64, 10}, cells[0]);
        assertArrayEquals(new int[]{11, 64, 10}, cells[1]);
        assertArrayEquals(new int[]{9, 64, 10}, cells[2]);
        int[][] up = Guard.pistonCells(0, 70, 0, 0, 1, 0);
        assertArrayEquals(new int[]{0, 71, 0}, up[1]);
        assertArrayEquals(new int[]{0, 69, 0}, up[2]);
    }

    @Test
    void theCampfireNearAnnaIsWhereHerQuestLooksForIt() {
        assertTrue(Guard.nearGuide(0, 64, 0, 5, 63, -5), "a cinq blocs et un plus bas");
        assertTrue(Guard.nearGuide(0, 64, 0, -3, 66, 2));
        assertFalse(Guard.nearGuide(0, 64, 0, 6, 64, 0), "six blocs : trop loin");
        assertFalse(Guard.nearGuide(0, 64, 0, 0, 67, 0), "trois blocs plus haut : trop haut");
    }
}
