package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Les charmes (inspire de Hollow Knight) : sept charmes, chacun coute des encoches (une a trois) et donne des signes
 * (attaque, vie, ame) ; certains en retirent un. On n'a que cinq ou six encoches. Il faut porter des charmes qui donnent
 * exactement les signes demandes, sans depasser ses encoches. Chaque enigme est tiree au hasard et n'a qu'une solution :
 * on essaie toutes les facons de porter les charmes.
 */
public final class Charms {

    /** Les signes : attaque, vie, ame (des caracteres de la police bitmap du jeu, verifies par EnigmesTest). */
    public static final int SIGNS = 3, COUNT = 7;
    public static final char[] GLYPHS = {'⚔', '♥', '◆'};
    public static final String[] SIGN_NAMES = {"attaque", "vie", "âme"};
    private static final String[] NAMES = {
            "Croc de lune", "Cœur de verre", "Plume vive", "Écaille d'ombre", "Larme de pierre", "Épine sœur", "Sève lente",
            "Œil de cendre", "Corne creuse", "Fil d'argent", "Ruche pâle", "Coquille sourde", "Lanterne froide", "Ailes de suie"};

    /** Un charme : son nom, son cout en encoches, et ce qu'il donne de chaque signe (negatif : il en retire). */
    public record Charm(String name, int cost, int[] gives) { }

    public final List<Charm> charms = new ArrayList<>();
    public int notches;
    public final int[] target = new int[SIGNS];
    /** Les charmes de la solution (un bit par charme). */
    public int answer;

    private Charms() { }

    public int cost(int worn) {
        int c = 0;
        for (int i = 0; i < charms.size(); i++) if ((worn >> i & 1) != 0) c += charms.get(i).cost();
        return c;
    }

    public int[] totals(int worn) {
        int[] t = new int[SIGNS];
        for (int i = 0; i < charms.size(); i++) if ((worn >> i & 1) != 0) for (int s = 0; s < SIGNS; s++) t[s] += charms.get(i).gives()[s];
        return t;
    }

    /** Vrai si ces charmes portes tiennent dans les encoches et donnent exactement les signes demandes. */
    public boolean solved(int worn) { return cost(worn) <= notches && Arrays.equals(totals(worn), target); }

    /** Toutes les facons de porter les charmes qui resolvent l'enigme. */
    public List<Integer> solutions() {
        List<Integer> out = new ArrayList<>();
        for (int worn = 0; worn < 1 << charms.size(); worn++) if (solved(worn)) out.add(worn);
        return out;
    }

    public static Charms generate(Random r) {
        for (int tries = 0; tries < 5000; tries++) {
            Charms c = attempt(r);
            if (c != null) return c;
        }
        throw new IllegalStateException("aucun jeu de charmes");
    }

    private static Charms attempt(Random r) {
        Charms c = new Charms();
        c.notches = 5 + r.nextInt(2);
        List<String> names = new ArrayList<>(List.of(NAMES));
        Collections.shuffle(names, r);
        for (int i = 0; i < COUNT; i++) {
            int cost = 1 + (r.nextInt(10) < 4 ? 0 : r.nextInt(10) < 6 ? 1 : 2);
            int[] gives = new int[SIGNS];
            // un ou deux signes donnes, d'autant plus que le charme coute cher ; parfois un signe retire
            int budget = cost + 1;
            int first = r.nextInt(SIGNS);
            if (cost == 1 || r.nextBoolean()) gives[first] = budget;
            else {
                int second = (first + 1 + r.nextInt(SIGNS - 1)) % SIGNS;
                gives[first] = 1 + r.nextInt(budget - 1);
                gives[second] = budget - gives[first];
            }
            if (cost >= 2 && r.nextInt(3) == 0) {
                int minus = r.nextInt(SIGNS);
                if (gives[minus] == 0) gives[minus] = -1;
            }
            // les charmes a un seul signe n'en donnent pas plus de trois
            for (int s = 0; s < SIGNS; s++) gives[s] = Math.min(gives[s], 3);
            c.charms.add(new Charm(names.get(i), cost, gives));
        }
        // la solution : deux a quatre charmes qui remplissent juste les encoches
        List<Integer> fits = new ArrayList<>();
        for (int worn = 0; worn < 1 << COUNT; worn++) {
            int n = Integer.bitCount(worn);
            if (n >= 2 && n <= 4 && c.cost(worn) == c.notches) fits.add(worn);
        }
        if (fits.size() < 4) return null;
        c.answer = fits.get(r.nextInt(fits.size()));
        int[] t = c.totals(c.answer);
        int sum = 0;
        for (int s = 0; s < SIGNS; s++) { if (t[s] < 0) return null; sum += t[s]; }
        if (sum < 4) return null;
        System.arraycopy(t, 0, c.target, 0, SIGNS);
        if (c.solutions().size() != 1) return null;
        // pas trop facile : des facons de faire presque juste (un signe de travers) doivent exister
        int close = 0;
        for (int worn = 0; worn < 1 << COUNT; worn++) {
            if (worn == c.answer || c.cost(worn) > c.notches) continue;
            int[] o = c.totals(worn);
            int off = 0;
            for (int s = 0; s < SIGNS; s++) off += Math.abs(o[s] - t[s]);
            if (off == 1) close++;
        }
        if (close < 2) return null;
        return c;
    }
}
