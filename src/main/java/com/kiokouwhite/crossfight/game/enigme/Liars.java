package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Les menteurs (inspire d'Ib) : cinq tableaux dans une galerie, chacun dans un cadre de couleur, et chacun parle. Une
 * cle est cachee derriere l'un d'eux. On sait combien d'entre eux mentent ; un menteur ne dit que des choses fausses, les
 * autres que des choses vraies. On clique le tableau qui cache la cle. Un mauvais choix et la galerie change (d'autres
 * paroles, une autre cachette). Chaque galerie est tiree au hasard : on essaie toutes les cachettes et toutes les facons
 * de mentir, et une seule colle a ce qui est dit.
 */
public final class Liars {

    public static final int N = 5;
    /** Les cadres, de gauche a droite, et leur nom dans les paroles. */
    public static final String[] NAMES = {"le rouge", "le bleu", "le vert", "le jaune", "le violet"};
    public static final int[] COLORS = {0xC8323C, 0x2F6FD0, 0x3C9A4A, 0xE0B42C, 0x8A4CC0};

    /** Ce que dit un tableau : sa forme et le tableau dont il parle. */
    public record Saying(int type, int about) {
        public static final int MINE = 0, NOT_MINE = 1, THERE = 2, NOT_THERE = 3, LIES = 4, TRUTHFUL = 5;

        /** Vrai si c'est vrai, la cle etant derriere {@code key} et {@code honest} disant qui dit vrai, pour ce tableau-la. */
        boolean holds(int speaker, int key, boolean[] honest) {
            return switch (type) {
                case MINE -> key == speaker;
                case NOT_MINE -> key != speaker;
                case THERE -> key == about;
                case NOT_THERE -> key != about;
                case LIES -> !honest[about];
                default -> honest[about];
            };
        }

        public String text() {
            String who = about >= 0 ? NAMES[about] : "";
            String Who = who.isEmpty() ? "" : Character.toUpperCase(who.charAt(0)) + who.substring(1);
            return switch (type) {
                case MINE -> "La clé est derrière moi.";
                case NOT_MINE -> "La clé n'est pas derrière moi.";
                case THERE -> "La clé est derrière " + who + ".";
                case NOT_THERE -> "La clé n'est pas derrière " + who + ".";
                case LIES -> Who + " ment.";
                default -> Who + " dit vrai.";
            };
        }
    }

    /** Combien mentent. */
    public int liars;
    public int key;
    public final boolean[] honest = new boolean[N];
    public final List<Saying> sayings = new ArrayList<>();

    private Liars() { }

    /** La regle, telle que les tableaux la disent. */
    public String rule() {
        return switch (liars) {
            case 1 -> "Un seul d'entre nous ment.";
            case 2 -> "Deux d'entre nous mentent.";
            case 3 -> "Trois d'entre nous mentent.";
            default -> liars + " d'entre nous mentent.";
        };
    }

    /** Toutes les cachettes possibles d'apres ce qui est dit (chacune autant de fois qu'il y a de facons de mentir qui collent). */
    public List<Integer> keys() {
        List<Integer> out = new ArrayList<>();
        boolean[] h = new boolean[N];
        for (int k = 0; k < N; k++) for (int m = 0; m < 1 << N; m++) {
            if (N - Integer.bitCount(m) != liars) continue;
            for (int i = 0; i < N; i++) h[i] = (m >> i & 1) != 0;
            boolean ok = true;
            for (int i = 0; i < N && ok; i++) ok = sayings.get(i).holds(i, k, h) == h[i];
            if (ok) out.add(k);
        }
        return out;
    }

    public static Liars generate(Random r) {
        for (int tries = 0; tries < 20000; tries++) {
            Liars l = attempt(r);
            if (l != null) return l;
        }
        throw new IllegalStateException("aucune galerie");
    }

    private static Liars attempt(Random r) {
        Liars l = new Liars();
        l.liars = 1 + r.nextInt(3);
        l.key = r.nextInt(N);
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4));
        java.util.Collections.shuffle(order, r);
        for (int i = 0; i < N; i++) l.honest[i] = true;
        for (int k = 0; k < l.liars; k++) l.honest[order.get(k)] = false;
        for (int i = 0; i < N; i++) {
            // une parole au hasard, vraie si le tableau dit vrai, fausse s'il ment
            Saying s;
            do {
                int type = r.nextInt(6);
                int about = type <= Saying.NOT_MINE ? -1 : (i + 1 + r.nextInt(N - 1)) % N;
                s = new Saying(type, about);
            } while (s.holds(i, l.key, l.honest) != l.honest[i]);
            l.sayings.add(s);
        }
        List<Integer> keys = l.keys();
        // une seule facon de lire la galerie : une cachette, et une seule facon de mentir
        if (keys.size() != 1) return null;
        // pas de parole qui donne la cachette d'emblee chez tous (il faut deviner qui ment)
        int direct = 0;
        for (Saying s : l.sayings) if (s.type() == Saying.MINE || s.type() == Saying.THERE) direct++;
        if (direct > 2) return null;
        return l;
    }
}
