package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.game.PikminRules.Kind;
import com.kiokouwhite.crossfight.game.PikminRules.Stage;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Les chiffres des Pikmin de Forest of Hope (game/PikminRules.java). */
class PikminRulesTest {

    @Test
    void aBodyGivesTwoToFivePikminOfTheThreeColours() {
        Random r = new Random(7);
        Set<Integer> counts = new java.util.TreeSet<>();
        Set<Kind> kinds = EnumSet.noneOf(Kind.class);
        for (int i = 0; i < 2000; i++) {
            List<Kind> made = PikminRules.hatch(r, 0);
            counts.add(made.size());
            kinds.addAll(made);
        }
        assertEquals(Set.of(2, 3, 4, 5), counts);
        assertEquals(EnumSet.allOf(Kind.class), kinds);
    }

    @Test
    void theEventOfThePlaceSetsTheCount() {
        Random r = new Random(1);
        for (int i = 0; i < 50; i++) {
            assertEquals(5, PikminRules.count(r, 1), "lieu renforce");
            assertEquals(2, PikminRules.count(r, -1), "lieu affaibli");
        }
    }

    @Test
    void aBiteIsATenthOfAHeartDoubledForRedHalvedForBlue() {
        assertEquals(0.2, PikminRules.bite(Kind.JAUNE), 1e-9);
        assertEquals(0.4, PikminRules.bite(Kind.ROUGE), 1e-9);
        assertEquals(0.1, PikminRules.bite(Kind.BLEU), 1e-9);
        assertEquals("0,1 cœur", PikminRules.hearts(PikminRules.bite(Kind.JAUNE)));
        assertEquals("0,2 cœur", PikminRules.hearts(PikminRules.bite(Kind.ROUGE)));
        assertEquals("0,05 cœur", PikminRules.hearts(PikminRules.bite(Kind.BLEU)));
        assertEquals("1 cœur", PikminRules.hearts(2));
        assertEquals("2 cœurs", PikminRules.hearts(4));
    }

    @Test
    void itBitesOnceASecondForFiveSecondsThenLetsGo() {
        int bites = 0;
        for (int t = 1; t <= 200; t++) {
            if (PikminRules.bites(t)) bites++;
            assertEquals(t >= 100, PikminRules.lets(t), "tick " + t);
        }
        assertEquals(5, bites);
        assertTrue(PikminRules.bites(20));
        assertFalse(PikminRules.bites(19));
        assertTrue(PikminRules.bites(100), "la cinquieme morsure, au moment de lacher");
        assertFalse(PikminRules.bites(120));
        assertEquals(1.0, PikminRules.total(Kind.JAUNE), 1e-9, "un demi-coeur en cinq secondes");
        assertEquals(2.0, PikminRules.total(Kind.ROUGE), 1e-9);
        assertEquals(0.5, PikminRules.total(Kind.BLEU), 1e-9);
    }

    @Test
    void waterWashesRedAndYellowButNotBlue() {
        assertTrue(PikminRules.washes(Kind.ROUGE));
        assertTrue(PikminRules.washes(Kind.JAUNE));
        assertFalse(PikminRules.washes(Kind.BLEU));
    }

    @Test
    void yellowIsThrownTwiceAsFarAndCatchesWhatItGrazes() {
        double plain = PikminRules.range(PikminRules.speed(Kind.ROUGE)), far = PikminRules.range(PikminRules.speed(Kind.JAUNE));
        assertEquals(PikminRules.speed(Kind.ROUGE), PikminRules.speed(Kind.BLEU), 1e-9);
        assertEquals(2.0, far / plain, 0.01, "la portee du jaune est le double");
        assertTrue(plain > 18 && plain < 26, "une vingtaine de blocs : " + plain);
        assertTrue(PikminRules.speed(Kind.JAUNE) < 2 * PikminRules.speed(Kind.ROUGE), "la portee croit plus vite que la vitesse");
        assertEquals(0, PikminRules.reach(Kind.ROUGE), 1e-9);
        assertEquals(0, PikminRules.reach(Kind.BLEU), 1e-9);
        assertTrue(PikminRules.reach(Kind.JAUNE) > 0.5);
    }

    @Test
    void aFlatThrowLandsCloserThanAnArchedOne() {
        double v = PikminRules.THROW;
        assertTrue(PikminRules.range(v, 0) < PikminRules.range(v, 30));
        assertTrue(PikminRules.range(v, 0) > 6, "a plat : " + PikminRules.range(v, 0));
        assertEquals(PikminRules.range(v), Math.max(PikminRules.range(v, 39), PikminRules.range(v, 40)), 0.05);
    }

    @Test
    void wordsOfTheItems() {
        assertEquals(Kind.ROUGE, Kind.of("rouge"));
        assertEquals(Kind.BLEU, Kind.of("bleu"));
        assertNull(Kind.of("vert"));
        assertNull(Kind.of(null));
        assertEquals("3 Pikmin rouges", PikminRules.counted(Kind.ROUGE, 3));
        assertEquals("1 Pikmin bleu", PikminRules.counted(Kind.BLEU, 1));
        assertEquals("<red>2 Pikmin rouges<white>, <yellow>1 Pikmin jaune<white> et <aqua>1 Pikmin bleu<white>",
                PikminRules.summary(List.of(Kind.ROUGE, Kind.BLEU, Kind.ROUGE, Kind.JAUNE)));
        assertEquals("<yellow>2 Pikmin jaunes<white>", PikminRules.summary(List.of(Kind.JAUNE, Kind.JAUNE)));
        for (Kind k : Kind.values()) {
            List<String> lore = PikminRules.lore(k);
            assertTrue(lore.get(2).contains(PikminRules.hearts(PikminRules.bite(k))), lore.toString());
            assertEquals(lore, PikminRules.lore(k, Stage.FEUILLE));
            for (Stage g : Stage.values()) {
                List<String> at = PikminRules.lore(k, g);
                assertTrue(at.get(2).contains(PikminRules.hearts(PikminRules.bite(k, g))), at.toString());
                for (String line : at) assertTrue(line.length() <= 40, line);
            }
        }
    }

    @Test
    void aStageDoublesTheBite() {
        for (Kind k : Kind.values()) {
            assertEquals(PikminRules.bite(k), PikminRules.bite(k, Stage.FEUILLE), 1e-9);
            assertEquals(2 * PikminRules.bite(k), PikminRules.bite(k, Stage.BOURGEON), 1e-9);
            assertEquals(4 * PikminRules.bite(k), PikminRules.bite(k, Stage.FLEUR), 1e-9);
            assertEquals(4 * PikminRules.total(k), PikminRules.total(k, Stage.FLEUR), 1e-9);
        }
        assertEquals(1.6, PikminRules.bite(Kind.ROUGE, Stage.FLEUR), 1e-9, "un rouge a fleur : 0,8 coeur par morsure");
        assertEquals(Stage.BOURGEON, Stage.FEUILLE.next());
        assertEquals(Stage.FLEUR, Stage.BOURGEON.next());
        assertNull(Stage.FLEUR.next());
        assertEquals(Stage.FEUILLE, Stage.of(null), "un objet sans stade est une feuille");
        assertEquals(Stage.FEUILLE, Stage.of("inconnu"));
        assertEquals(Stage.BOURGEON, Stage.of("bourgeon"));
        assertEquals(Stage.FLEUR, Stage.of("fleur"));
    }

    @Test
    void tenHeartsMakeABudAndTwentyMoreAFlower() {
        assertEquals(20, PikminRules.grow(Stage.FEUILLE), 1e-9);      // 10 coeurs
        assertEquals(40, PikminRules.grow(Stage.BOURGEON), 1e-9);     // 20 coeurs
        assertEquals(0, PikminRules.grow(Stage.FLEUR), 1e-9);
        assertEquals(0, PikminRules.grown(19.5, Stage.FEUILLE));
        assertEquals(1, PikminRules.grown(20, Stage.FEUILLE));
        assertEquals(2, PikminRules.grown(45, Stage.FEUILLE));
        assertEquals(0, PikminRules.grown(39.5, Stage.BOURGEON));
        assertEquals(1, PikminRules.grown(40, Stage.BOURGEON));
        assertEquals(0, PikminRules.grown(1000, Stage.FLEUR), "une fleur ne grandit plus");
        // cent morsures d'un jaune a feuille font 10 coeurs, malgre les arrondis
        double pool = 0;
        for (int i = 0; i < 100; i++) pool += PikminRules.bite(Kind.JAUNE);
        assertEquals(1, PikminRules.grown(pool, Stage.FEUILLE));
        // un bourgeon mord deux fois plus fort : il lui faut autant de morsures qu'a une feuille
        for (Kind k : Kind.values())
            assertEquals(PikminRules.grow(Stage.FEUILLE) / PikminRules.bite(k, Stage.FEUILLE), PikminRules.grow(Stage.BOURGEON) / PikminRules.bite(k, Stage.BOURGEON), 1e-9);
    }

    @Test
    void wordsOfTheStages() {
        assertEquals("Pikmin rouge", PikminRules.label(Kind.ROUGE, Stage.FEUILLE));
        assertEquals("Pikmin jaune à bourgeon", PikminRules.label(Kind.JAUNE, Stage.BOURGEON));
        assertEquals("Pikmin bleu à fleur", PikminRules.label(Kind.BLEU, Stage.FLEUR));
        assertEquals("Pikmin rouges à feuille", PikminRules.plural(Kind.ROUGE, Stage.FEUILLE));
        assertEquals("Pikmin bleus à bourgeon", PikminRules.plural(Kind.BLEU, Stage.BOURGEON));
        assertEquals("<green>Un de tes <red>Pikmin rouges à feuille<green> bourgeonne : sa morsure double.", PikminRules.grew(Kind.ROUGE, Stage.FEUILLE));
        assertEquals("<green>Un de tes <aqua>Pikmin bleus à bourgeon<green> fleurit : sa morsure double encore.", PikminRules.grew(Kind.BLEU, Stage.BOURGEON));
        assertTrue(String.join(" ", PikminRules.lore(Kind.ROUGE, Stage.FEUILLE)).contains("ont infligé 10 cœurs à des joueurs, l'un d'eux bourgeonne"));
        assertTrue(String.join(" ", PikminRules.lore(Kind.ROUGE, Stage.BOURGEON)).contains("ont infligé 20 cœurs à des joueurs, l'un d'eux fleurit"));
        assertTrue(PikminRules.lore(Kind.ROUGE, Stage.FLEUR).contains("Fleur : sa morsure est quadruplée."));
    }

    @Test
    void theWhistleOfAnna() {
        assertEquals("Sifflet de Forest of Hope", EchoWords.name("sifflet", "Forest of Hope"));
        assertEquals(List.of("Le privilège de Forest of Hope : il ne va", "qu'à toi, et disparaît si tu le perds."), EchoWords.privilege("sifflet", "Forest of Hope"));
        assertEquals("Tu as déjà ton sifflet.", EchoWords.already("sifflet"));
        assertEquals("Tiens, un autre sifflet. Prends-en soin !", EchoWords.another("sifflet"));
        assertEquals("<red>Ton sifflet disparaît : <gray>tu n'as plus le privilège du lieu qui le donne.", EchoWords.lost("sifflet"));
        assertTrue(EchoWords.gives("sifflet"));
        assertFalse(EchoWords.gives("pikmin"), "l'Oignon n'est pas un objet d'Anna : il donne le sifflet");
        assertEquals("sifflet", EchoWords.giftOf("pikmin"));
        assertEquals("arc", EchoWords.giftOf("arc"));
        assertNull(EchoWords.giftOf("potions"));
        assertNull(EchoWords.giftOf(null));
        List<String> lines = EchoWords.scaling("sifflet", 3, true, true);
        assertEquals(lines, EchoWords.scaling("sifflet", 1, false, false), "le sifflet ne suit pas l'arme");
        assertTrue(lines.get(0).contains(String.valueOf(PikminRules.WHISTLE_RANGE)));
        for (String line : lines) assertFalse(line.contains("niveau"), line);
    }
}
