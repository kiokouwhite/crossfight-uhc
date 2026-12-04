package com.kiokouwhite.crossfight.game.enigme;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Les enigmes de la reserve des Echos : chacune, tiree au hasard des centaines de fois, est toujours faisable, jamais
 * deja resolue, et sa reponse est unique quand elle doit l'etre. Les verifications refont le travail autrement que le
 * generateur quand c'est possible (recherche exhaustive independante).
 */
class EnigmesTest {

    // ---------------------------------------------------------------- les jouets

    @Test
    void toysAreSolvableOnlyWithTheirBlocks() {
        for (int seed = 0; seed < 150; seed++) {
            ToyLevel l = ToyLevel.generate(new Random(seed));
            assertNotEquals(ToyLevel.Outcome.WIN, l.outcome(new BitSet()), "seed " + seed + " : gagne sans bloc");
            assertTrue(l.stock >= 2 && l.stock <= 3, "seed " + seed);
            assertEquals(new HashSet<>(l.slots).size(), l.slots.size());
            for (int c : l.slots) {
                assertEquals(ToyLevel.EMPTY, l.grid[c], "seed " + seed + " : case de pose occupee");
                assertNotEquals(l.start, c);
            }
            // recherche independante : toutes les poses d'au plus `stock` blocs parmi les cases prevues
            int best = Integer.MAX_VALUE;
            for (int mask = 0; mask < 1 << l.slots.size(); mask++) {
                if (Integer.bitCount(mask) > l.stock) continue;
                BitSet b = new BitSet();
                for (int i = 0; i < l.slots.size(); i++) if ((mask >> i & 1) != 0) b.set(l.slots.get(i));
                if (l.outcome(b) == ToyLevel.Outcome.WIN) best = Math.min(best, Integer.bitCount(mask));
            }
            assertEquals(l.stock, best, "seed " + seed + " : il faut exactement le stock");
        }
    }

    @Test
    void toyWalksTurnsAndFalls() {
        ToyLevel l = ToyLevel.generate(new Random(1));
        // il marche toujours d'une case, tombe d'une case, ou fait demi-tour sur place
        ToyLevel.Run run = l.run(new BitSet());
        int prev = l.start;
        for (ToyLevel.Step s : run.steps()) {
            if (s.cell() < 0) break;
            int dx = Math.abs(ToyLevel.x(s.cell()) - ToyLevel.x(prev)), dy = ToyLevel.y(s.cell()) - ToyLevel.y(prev);
            assertTrue((dx == 1 && dy == 0) || (dx == 0 && dy == 1) || (dx == 0 && dy == 0), "pas impossible");
            prev = s.cell();
        }
    }

    // ---------------------------------------------------------------- le poeme

    @Test
    void poemHasOneOrderAndNoUselessVerse() {
        for (int seed = 0; seed < 400; seed++) {
            Poem p = Poem.generate(new Random(seed));
            assertEquals(Poem.SHOWN, new HashSet<>(p.keys).size());
            assertTrue(p.keys.containsAll(p.answer));
            // le poeme nomme exactement les quatre cloches a sonner : c'est comme ca qu'on sait lesquelles
            assertEquals(new HashSet<>(p.answer), p.named(), "seed " + seed + " : cloches non nommees");
            List<int[]> sols = p.solutions();
            assertEquals(1, sols.size(), "seed " + seed);
            assertArrayEquals(p.answer.stream().mapToInt(Integer::intValue).toArray(), sols.get(0));
            assertTrue(p.clues.size() >= 3 && p.clues.size() <= 4);
            assertEquals(p.clues.size() + 1, p.lines.size());
            for (int i = 0; i < p.clues.size(); i++) {
                List<Poem.Clue> less = new ArrayList<>(p.clues);
                less.remove(i);
                assertTrue(Poem.orders(p.answer, less).size() > 1, "seed " + seed + " : vers de trop");
            }
            for (String line : p.lines) assertTrue(line.length() <= 62, "vers trop long : " + line);
            assertTrue(p.right(p.answer));
            List<Integer> wrong = new ArrayList<>(p.answer);
            java.util.Collections.swap(wrong, 0, 1);
            assertFalse(p.right(wrong));
        }
    }

    // ---------------------------------------------------------------- qui est-ce ?

    @Test
    void facesHaveOneMatchAndNoUselessLine() {
        for (int seed = 0; seed < 400; seed++) {
            Faces f = Faces.generate(new Random(seed));
            assertEquals(Faces.COUNT, f.faces.size());
            assertEquals(Faces.COUNT, new HashSet<>(f.faces).size(), "visages en double");
            assertEquals(List.of(f.answer), f.matches(), "seed " + seed);
            assertTrue(f.clues.size() >= 3 && f.clues.size() <= 4);
            for (int i = 0; i < f.clues.size(); i++) {
                List<Faces.Clue> less = new ArrayList<>(f.clues);
                less.remove(i);
                int n = 0;
                for (Faces.Face x : f.faces) if (Faces.fits(x, less)) n++;
                assertTrue(n > 1, "seed " + seed + " : ligne de trop");
            }
        }
    }

    // ---------------------------------------------------------------- la guerre d'encre

    @Test
    void inkNeedsExactlyItsBestMoves() {
        for (int seed = 0; seed < 25; seed++) {
            InkRoller l = InkRoller.generate(new Random(seed));
            assertTrue(l.best >= 6 && l.best <= 10);
            assertEquals(l.best + 1, l.limit);
            assertFalse(l.wall[l.start]);
            long all = 0;
            for (int c = 0; c < InkRoller.W * InkRoller.H; c++) if (!l.wall[c]) all |= 1L << c;
            // recherche independante, en profondeur : rien en moins de `best` coups, et une facon en `best`
            for (int depth = 1; depth < l.best; depth++) assertFalse(paints(l, l.start, 1L << l.start, all, depth), "seed " + seed);
            assertTrue(paints(l, l.start, 1L << l.start, all, l.best), "seed " + seed);
        }
    }

    private static boolean paints(InkRoller l, int pos, long mask, long all, int left) {
        if (mask == all) return true;
        if (left == 0) return false;
        for (int d = 0; d < 4; d++) {
            List<Integer> path = l.slide(pos, d);
            if (path.isEmpty()) continue;
            long m = mask;
            for (int c : path) m |= 1L << c;
            if (paints(l, path.get(path.size() - 1), m, all, left - 1)) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- les charmes

    @Test
    void charmsHaveOneWay() {
        for (int seed = 0; seed < 300; seed++) {
            Charms c = Charms.generate(new Random(seed));
            assertEquals(Charms.COUNT, c.charms.size());
            assertEquals(List.of(c.answer), c.solutions(), "seed " + seed);
            assertTrue(c.cost(c.answer) <= c.notches);
            assertFalse(c.solved(0));
            for (int t : c.target) assertTrue(t >= 0);
            Set<String> names = new HashSet<>();
            for (Charms.Charm ch : c.charms) {
                assertTrue(ch.cost() >= 1 && ch.cost() <= 3);
                assertTrue(names.add(ch.name()));
            }
        }
    }

    // ---------------------------------------------------------------- le reflet

    @Test
    void mirrorMovesAreMirrored() {
        assertEquals(3, MirrorWalk.mirror(1));
        assertEquals(1, MirrorWalk.mirror(3));
        assertEquals(0, MirrorWalk.mirror(0));
        assertEquals(2, MirrorWalk.mirror(2));
        boolean[] none = new boolean[MirrorWalk.N * MirrorWalk.N];
        assertEquals(0, MirrorWalk.move(none, 0, 0), "bute contre le bord");
        assertEquals(1, MirrorWalk.move(none, 0, 1));
        boolean[] wall = none.clone();
        wall[1] = true;
        assertEquals(0, MirrorWalk.move(wall, 0, 1), "bute contre le mur");
    }

    @Test
    void mirrorIsSolvableNeverStuckAndNotStraight() {
        int states = MirrorWalk.N * MirrorWalk.N;
        for (int seed = 0; seed < 150; seed++) {
            MirrorWalk m = MirrorWalk.generate(new Random(seed));
            assertTrue(m.best >= 8 && m.best <= 16);
            assertEquals(m.best, m.distance(m.startA, m.startB));
            assertTrue(m.best >= Math.max(MirrorWalk.alone(m.wallA, m.startA, m.goalA), MirrorWalk.alone(m.wallB, m.startB, m.goalB)) + 3);
            // de tout etat atteignable, on peut encore finir (verifie etat par etat)
            boolean[] seen = m.reachable();
            for (int s = 0; s < seen.length; s++) if (seen[s]) assertTrue(m.distance(s / states, s % states) >= 0, "seed " + seed + " : impasse");
        }
    }

    // ---------------------------------------------------------------- le pendu

    @Test
    void hangmanWordsAreClean() {
        Set<String> seen = new HashSet<>();
        for (Hangman.Word w : Hangman.WORDS) {
            assertTrue(w.word().matches("[A-Z]{5,12}"), w.word());
            assertTrue(seen.add(w.word()), "en double : " + w.word());
            assertFalse(w.clue().isBlank());
            assertTrue(w.clue().length() <= 64, w.clue());
        }
    }

    @Test
    void hangmanCountsMisses() {
        Hangman h = new Hangman(new Hangman.Word("PIANO", "x"));
        assertTrue(h.guess('p'));
        assertFalse(h.guess('Z'));
        assertFalse(h.guess('Z'));
        assertEquals(1, h.misses, "une lettre ratee deux fois ne compte qu'une fois");
        assertEquals("P____", h.shown());
        for (char c : "IANO".toCharArray()) h.guess(c);
        assertTrue(h.solved());
        Hangman g = new Hangman(new Hangman.Word("PIANO", "x"));
        for (char c : "BCDEFG".toCharArray()) g.guess(c);
        assertTrue(g.lost());
        assertFalse(g.solved());
    }

    // ---------------------------------------------------------------- les menteurs

    @Test
    void liarsHaveOneReading() {
        for (int seed = 0; seed < 400; seed++) {
            Liars l = Liars.generate(new Random(seed));
            assertEquals(Liars.N, l.sayings.size());
            int lying = 0;
            for (int i = 0; i < Liars.N; i++) {
                if (!l.honest[i]) lying++;
                assertEquals(l.honest[i], l.sayings.get(i).holds(i, l.key, l.honest), "seed " + seed + " : parole incoherente");
                assertNotEquals(i, l.sayings.get(i).about(), "un tableau parle de lui par son nom");
            }
            assertEquals(l.liars, lying);
            assertEquals(List.of(l.key), l.keys(), "seed " + seed);
        }
    }

    // ---------------------------------------------------------------- le reve qui boucle

    @Test
    void loopShiftsWrapAround() {
        int m = 0b1000_0000_0000_0001;
        for (int row = 0; row < LoopGrid.N; row++) {
            int s = m;
            for (int k = 0; k < LoopGrid.N; k++) s = LoopGrid.shiftRow(s, row, 1);
            assertEquals(m, s);
            assertEquals(m, LoopGrid.shiftRow(LoopGrid.shiftRow(m, row, 1), row, -1));
            assertEquals(m, LoopGrid.shiftCol(LoopGrid.shiftCol(m, row, 1), row, -1));
        }
        assertEquals(0b1000, LoopGrid.shiftRow(0b0001, 0, -1), "ce qui sort a gauche revient a droite");
        assertEquals(1 << 12, LoopGrid.shiftCol(1, 0, -1), "ce qui sort en haut revient en bas");
    }

    @Test
    void loopNeedsItsBestMoves() {
        for (int seed = 0; seed < 30; seed++) {
            LoopGrid g = LoopGrid.generate(new Random(seed));
            assertTrue(g.best >= 4 && g.best <= 6);
            assertNotEquals(g.target, g.start);
            assertEquals(Integer.bitCount(g.target), Integer.bitCount(g.start));
            for (int depth = 1; depth < g.best; depth++) assertFalse(reaches(g.start, g.target, depth), "seed " + seed);
            assertTrue(reaches(g.start, g.target, g.best));
        }
    }

    private static boolean reaches(int s, int target, int left) {
        if (s == target) return true;
        if (left == 0) return false;
        for (int m = 0; m < 4 * LoopGrid.N; m++) if (reaches(LoopGrid.apply(s, m), target, left - 1)) return true;
        return false;
    }

    // ---------------------------------------------------------------- les poupees

    @Test
    void dollsPushButNeverPull() {
        DollPush p = DollPush.generate(new Random(3));
        int[] s = p.start();
        for (int d = 0; d < 4; d++) {
            int[] t = p.step(s, d);
            if (t == null) continue;
            // la fille avance d'une case ; une poupee ne bouge que si elle etait devant elle, et d'une case dans le meme sens
            for (int k = 1; k <= 2; k++) if (t[k] != s[k]) assertEquals(t[0], s[k]);
        }
    }

    @Test
    void dollRoomsAreSolvable() {
        for (int seed = 0; seed < 120; seed++) {
            DollPush p = DollPush.generate(new Random(seed));
            int[] s = p.start();
            assertTrue(p.best >= 14 && p.best <= 45, "seed " + seed);
            assertEquals(p.best, p.distance(s));
            assertFalse(p.seated(s));
            for (int c : new int[]{s[0], s[1], s[2], p.chairs[0], p.chairs[1]}) assertFalse(p.wall[c]);
            assertEquals(3, new HashSet<>(List.of(s[0], s[1], s[2])).size());
        }
    }

    // ---------------------------------------------------------------- les signes

    /**
     * Des symboles de la police bitmap du jeu (assets/minecraft/font/include/default.json du client 1.21.10). Les autres
     * viennent de la police unifont, qui peut manquer : ils s'afficheraient en carre.
     */
    private static final String GAME_FONT = "←↑→↓•–—’“”…■□▲△▶▷▼▽◀◁◆◇○◎●◘◦☀☁☂☃☄★☆☈☐☑☒☔☜☞☠☮☯☰☱☲☳☴☵☶☷☹☺☻☽"
            + "♀♂♠♡♢♣♤♥♦♧♩♪♫♬♭♮♯⚀⚁⚂⚃⚄⚅⚐⚑⚓⚔⚗⚠⚡⚥⛄⛈⛏⛨✂✉✎✔✘❄❌❣❤⭐⭘⌛⏳";

    @Test
    void signsAreInTheGameFont() throws IOException {
        for (Poem.Bell b : Poem.BELLS) assertTrue(GAME_FONT.indexOf(b.sign()) >= 0, "cloche " + b.name());
        for (char c : Charms.GLYPHS) assertTrue(GAME_FONT.indexOf(c) >= 0, "charme " + c);
        // et les symboles ecrits en dur dans les tableaux des enigmes
        Path game = Path.of("src/main/java/com/kiokouwhite/crossfight/game");
        for (String f : List.of("Toys", "Bells", "WhoIsIt", "Ink", "CharmBoard", "Mirror", "Gallows", "Gallery", "Dream", "Dolls")) {
            String src = Files.readString(game.resolve(f + ".java"));
            src.codePoints().filter(cp -> cp >= 0x2010 && cp <= 0x2BFF).forEach(cp ->
                    assertTrue(GAME_FONT.indexOf(cp) >= 0, f + " : " + Character.toString(cp) + " (U+" + Integer.toHexString(cp) + ")"));
        }
    }
}
