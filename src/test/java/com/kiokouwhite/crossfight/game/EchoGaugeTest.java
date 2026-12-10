package com.kiokouwhite.crossfight.game;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Les objets d'Anna (game/EchoItems.java) : leurs jauges (coups du bouclier, secondes de vol des elytres) et les mots du
 * jeu a leur sujet (game/EchoWords.java).
 */
class EchoGaugeTest {

    @Test
    void capacityGrowsByTwoPerWeaponLevel() {
        assertEquals(10, EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, 1));
        assertEquals(12, EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, 2));
        assertEquals(18, EchoGauge.capacity(EchoGauge.SECONDS, EchoGauge.STEP, 5));
        assertEquals(10, EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, 0), "pas de niveau sous le premier");
    }

    @Test
    void shieldLosesOneHitPerBlockAndGetsOneBackEveryFiveSeconds() {
        EchoGauge g = new EchoGauge(10, EchoGauge.REGEN_TICKS, 1);
        assertEquals(10, g.value());
        assertEquals(0, g.untilNext(), "pleine : rien a attendre");
        assertEquals(1, g.use(1));
        assertEquals(1, g.use(1));
        assertEquals(1, g.use(1));
        assertEquals(7, g.value());
        assertEquals(100, g.untilNext());
        assertFalse(g.rest(95));
        assertEquals(5, g.untilNext());
        assertTrue(g.rest(5));
        assertEquals(8, g.value());
        assertTrue(g.rest(1000));
        assertEquals(10, g.value(), "jamais plus que la capacite");
    }

    @Test
    void shieldTakesAllItsHitsInAFight() {
        // Un coup toutes les 2 secondes : aucun ne revient entre deux, le bouclier encaisse ses 10 coups, pas un de plus.
        EchoGauge g = new EchoGauge(EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, 1), EchoGauge.REGEN_TICKS, 1);
        int hits = 0;
        while (!g.empty()) {
            assertEquals(1, g.use(1));
            hits++;
            for (int t = 0; t < 40; t += 5) assertFalse(g.rest(5), "rien ne revient en plein combat");
        }
        assertEquals(10, hits);
        // Au niveau 5 : 18.
        g = new EchoGauge(EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, 5), EchoGauge.REGEN_TICKS, 1);
        for (hits = 0; !g.empty(); hits++) { g.use(1); g.rest(40); }
        assertEquals(18, hits);
    }

    @Test
    void aHitComesBackFiveSecondsAfterTheLastOneThenEveryFiveSeconds() {
        EchoGauge g = new EchoGauge(10, EchoGauge.REGEN_TICKS, 1);
        g.use(1);
        assertFalse(g.rest(95));
        g.use(1);
        assertEquals(100, g.untilNext(), "le compte repart du dernier coup arrete");
        assertEquals(5, EchoGauge.seconds(g.untilNext()));
        assertFalse(g.rest(95));
        assertTrue(g.rest(5));
        assertEquals(9, g.value());
        assertEquals(100, g.untilNext());
        assertTrue(g.rest(100));
        assertEquals(10, g.value());
        // A bout : le dernier coup a remis le compte a zero, le prochain revient dans 5 s pile, et le compte descend.
        for (int i = 0; i < 10; i++) g.use(1);
        assertTrue(g.empty());
        assertEquals(5, EchoGauge.seconds(g.untilNext()));
        g.rest(25);
        assertEquals(4, EchoGauge.seconds(g.untilNext()));
        g.rest(75);
        assertEquals(1, g.value());
    }

    @Test
    void wingsRestStartsWhenTheFlightEnds() {
        EchoGauge g = new EchoGauge(20 * EchoGauge.SECONDS, EchoGauge.REGEN_TICKS, 20);
        g.use(100);
        assertFalse(g.rest(95));
        g.use(5);
        assertFalse(g.rest(95), "le repos d'avant le vol ne compte plus");
        assertTrue(g.rest(5));
    }

    @Test
    void restWhileFullDoesNotBankTime() {
        EchoGauge g = new EchoGauge(10, EchoGauge.REGEN_TICKS, 1);
        assertFalse(g.rest(95));
        g.use(1);
        assertFalse(g.rest(5), "le repos d'avant, jauge pleine, ne compte pas");
        assertEquals(9, g.value());
        assertTrue(g.rest(95));
        assertEquals(10, g.value());
    }

    @Test
    void emptyShieldWaitsForTheNextHit() {
        EchoGauge g = new EchoGauge(10, EchoGauge.REGEN_TICKS, 1);
        for (int i = 0; i < 12; i++) g.use(1);
        assertTrue(g.empty());
        assertEquals(0, g.value());
        assertEquals(0, g.use(1), "rien a retirer");
        g.rest(40);
        assertEquals(60, g.untilNext());
        assertEquals(3, EchoGauge.seconds(g.untilNext()));
    }

    @Test
    void resizeAddsTheDifferenceAndClamps() {
        EchoGauge g = new EchoGauge(10, EchoGauge.REGEN_TICKS, 1);
        g.use(3);
        assertTrue(g.resize(12));
        assertEquals(9, g.value());
        assertEquals(12, g.cap());
        assertFalse(g.resize(12));
        assertTrue(g.resize(10));
        assertEquals(7, g.value());
        g.use(6);
        assertTrue(g.resize(8));
        assertEquals(0, g.value(), "pas sous zero");
        assertTrue(g.resize(14));
        assertEquals(6, g.value());
    }

    @Test
    void wingsFlyTenSecondsAndGetOneBackEveryFiveSecondsOnTheGround() {
        EchoGauge g = new EchoGauge(20 * EchoGauge.SECONDS, EchoGauge.REGEN_TICKS, 20);
        assertEquals(10, EchoGauge.seconds(g.value()));
        g.use(5);
        assertEquals(10, EchoGauge.seconds(g.value()), "une seconde entamee compte");
        for (int i = 0; i < 39; i++) g.use(5);
        assertTrue(g.empty());
        assertEquals(0, EchoGauge.seconds(g.value()));
        g.rest(95);
        assertTrue(g.empty());
        g.rest(5);
        assertEquals(1, EchoGauge.seconds(g.value()));
    }

    @Test
    void barShowsWhatIsLeftAndEmptyMeansAboutToBreak() {
        assertEquals(11, EchoGauge.maxDamage(10));
        assertEquals(0, EchoGauge.damage(10, 10));
        assertEquals(3, EchoGauge.damage(10, 7));
        // vide : l'usure vaut la durabilite moins une, et le jeu ne laisse plus voler des elytres ainsi usees
        assertEquals(EchoGauge.maxDamage(10) - 1, EchoGauge.damage(10, 0));
        assertEquals(0, EchoGauge.damage(10, 15));
        assertEquals(0, EchoGauge.seconds(0));
        assertEquals(1, EchoGauge.seconds(1));
        assertEquals(1, EchoGauge.seconds(20));
        assertEquals(2, EchoGauge.seconds(21));
    }

    @Test
    void placeNamesTakeTheRightArticle() {
        assertEquals("de Mondstadt", EchoWords.of("Mondstadt"));
        assertEquals("du Village Cocorico", EchoWords.of("Village Cocorico"));
        assertEquals("du Pueblo", EchoWords.of("Pueblo"));
        assertEquals("de Beacon Academy", EchoWords.of("Beacon Academy"));
        assertEquals("d'Hyrule", EchoWords.of("Hyrule"));
        assertEquals("de la Tour", EchoWords.of("La Tour"));
        assertEquals("du Château de Bowser", EchoWords.of("Château de Bowser"));
        assertEquals("Le Pueblo", EchoWords.subject("Pueblo"));
        assertEquals("Laputa", EchoWords.subject("Laputa"));
    }

    @Test
    void wordsAgreeWithTheItem() {
        assertEquals("Arc de Mondstadt", EchoWords.name("arc", "Mondstadt"));
        assertEquals("Bouclier du Village Cocorico", EchoWords.name("bouclier", "Village Cocorico"));
        assertEquals(List.of("Le privilège de Laputa : elles ne vont", "qu'à toi, et s'envolent si tu le perds."), EchoWords.privilege("elytres", "Laputa"));
        assertEquals(List.of("Le privilège du Pueblo : elle ne va", "qu'à toi, et disparaît si tu le perds."), EchoWords.privilege("arbalete", "Pueblo"));
        assertEquals("<red>Tes élytres s'envolent : <gray>tu n'as plus le privilège du lieu qui les donne.", EchoWords.lost("elytres"));
        assertEquals("<red>Ton arc disparaît : <gray>tu n'as plus le privilège du lieu qui le donne.", EchoWords.lost("arc"));
        assertEquals("<red>Ta lance disparaît : <gray>tu n'as plus le privilège du lieu qui la donne.", EchoWords.lost("lance"));
        assertEquals("<red>Ces élytres ne sont pas à toi : <gray>elles s'envolent.", EchoWords.stray("elytres"));
        assertEquals("<red>Cette arbalète n'est pas à toi : <gray>elle disparaît.", EchoWords.stray("arbalete"));
        assertEquals("<red>Tu as déjà ton bouclier : <gray>celui-ci disparaît.", EchoWords.extra("bouclier"));
        assertEquals("<red>Anna t'en a donné un autre : <gray>celui-ci disparaît.", EchoWords.replaced("arc"));
        assertEquals("<red>Anna t'en a donné une autre : <gray>celle-ci disparaît.", EchoWords.replaced("arbalete"));
        assertEquals("<red>Anna t'en a donné une autre paire : <gray>celles-ci s'envolent.", EchoWords.replaced("elytres"));
        assertEquals("Tiens, une autre paire d'élytres. Prends-en soin !", EchoWords.another("elytres"));
        assertEquals("Tiens, un autre trident. Prends-en soin !", EchoWords.another("trident"));
        assertEquals("Laputa ne prête plus ses ailes à personne.", EchoWords.noMore("elytres", "Laputa"));
        assertEquals("Le Pueblo ne donne plus d'arbalète à personne.", EchoWords.noMore("arbalete", "Pueblo"));
        assertEquals("<red>L'arc ne se fabrique pas : Anna en donne un à qui finit la quête de Mondstadt.", EchoWords.notMade("arc", "Mondstadt"));
        assertEquals("<red>Le bouclier ne se fabrique pas : Anna en donne un à qui finit la quête du Village Cocorico.", EchoWords.notMade("bouclier", "Village Cocorico"));
        assertEquals("<red>La lance ne se fabrique pas : Anna en donne une à qui finit la quête d'un lieu Écho.", EchoWords.notMade("lance", null));
        assertTrue(EchoWords.gives("lance"));
        assertFalse(EchoWords.gives("potions"));
        assertFalse(EchoWords.gives(null));
    }

    @Test
    void scalingLinesSayTheValuesOfTheCurrentLevel() {
        assertEquals(List.of("Pas de Puissance au niveau d'arme 1", "(+1 par niveau d'arme après le premier)."), EchoWords.scaling("arc", 1, true, true));
        assertEquals(List.of("Puissance IV au niveau d'arme 5", "(+1 par niveau d'arme après le premier)."), EchoWords.scaling("arc", 5, true, true));
        assertEquals("Perforation II au niveau d'arme 3", EchoWords.scaling("arbalete", 3, true, false).get(0));
        // Le trident : 7 en main au Combat Test, 9 ailleurs ; 8 lance ; +1 par niveau au-dessus du premier.
        assertEquals(List.of("Loyauté III. Dégâts au niveau d'arme 1 :", "7 en main, 8 lancé", "(+1 par niveau d'arme après le premier)."),
                EchoWords.scaling("trident", 1, true, true));
        assertEquals("11 en main, 12 lancé", EchoWords.scaling("trident", 5, true, true).get(1));
        assertEquals("13 en main, 12 lancé", EchoWords.scaling("trident", 5, true, false).get(1));
        assertEquals(List.of("Encaisse 18 coups au niveau d'arme 5", "(+2 par niveau d'arme après le premier) ;",
                "un coup revient toutes les 5 secondes", "sans en encaisser."), EchoWords.scaling("bouclier", 5, true, true));
        assertEquals("Encaisse 10 coups au niveau d'arme 1", EchoWords.scaling("bouclier", 1, true, true).get(0));
        assertEquals(List.of("Volent 14 secondes au niveau d'arme 3", "(+2 par niveau d'arme après le premier) ;",
                "une seconde revient toutes les 5 secondes", "hors vol."), EchoWords.scaling("elytres", 3, true, true));
        assertTrue(EchoWords.scaling("lance", 5, true, true).isEmpty());
    }

    @Test
    void withoutWeaponLevelsTheTextSaysLevelOneAndNoLevel() {
        assertTrue(EchoWords.scaling("arc", 5, false, true).isEmpty(), "sans la regle, l'arc n'a pas de Puissance");
        assertEquals(List.of("Loyauté III. Dégâts : 7 en main,", "8 lancé."), EchoWords.scaling("trident", 5, false, true));
        assertEquals(List.of("Encaisse 10 coups ; un coup revient", "toutes les 5 secondes sans en encaisser."), EchoWords.scaling("bouclier", 4, false, false));
        assertEquals(List.of("Volent 10 secondes ; une seconde revient", "toutes les 5 secondes hors vol."), EchoWords.scaling("elytres", 2, false, false));
        for (String use : List.of("arc", "trident", "elytres", "bouclier", "arbalete", "lance", "sifflet"))
            for (String line : EchoWords.scaling(use, 3, false, true)) assertFalse(line.contains("niveau"), line);
    }

    @Test
    void romanNumeralsLikeTheGame() {
        assertEquals("I", EchoWords.roman(1));
        assertEquals("IV", EchoWords.roman(4));
        assertEquals("IX", EchoWords.roman(9));
        assertEquals("XIV", EchoWords.roman(14));
    }

    @Test
    void gaugeAndAnnaLines() {
        assertEquals("Tu as déjà ton arc.", EchoWords.already("arc"));
        assertEquals("Tu as déjà ton arbalète.", EchoWords.already("arbalete"));
        assertEquals("Tu as déjà ta lance.", EchoWords.already("lance"));
        assertEquals("Tu as déjà tes élytres.", EchoWords.already("elytres"));
        assertEquals("<red>Ta lance ne va pas au four.", EchoWords.noFurnace("lance"));
        assertEquals("<red>Tes élytres ne vont pas au four.", EchoWords.noFurnace("elytres"));
        assertEquals("<red>Ton arc ne va pas dans un sac.", EchoWords.noBundle("arc"));
        assertEquals("<red>Tes élytres ne vont pas dans un sac.", EchoWords.noBundle("elytres"));
        assertEquals("<red>Ta lance ne va pas dans une boîte de Shulker.", EchoWords.noShulker("lance"));
        assertEquals("<red>Ton trident ne va pas dans une boîte de Shulker.", EchoWords.noShulker("trident"));
        assertEquals("<red>Ton bouclier est à bout : <gray>un coup revient dans 5 s.", EchoWords.shieldSpent(5));
        assertEquals("<red>Ton bouclier est à bout : <gray>un coup revient dans 1 s.", EchoWords.shieldSpent(0));
        assertEquals("<yellow>Bouclier : <white>7<gray>/10", EchoWords.shieldLeft(7, 10));
        assertEquals("<red>Tes élytres sont à bout : <gray>une seconde revient toutes les 5 secondes hors vol.", EchoWords.wingsSpent());
    }
}
