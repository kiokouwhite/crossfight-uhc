package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Le poeme (inspire de Silent Hill) : une rangee de sept cloches gravees d'un signe, et un court poeme. Il nomme quatre
 * des cloches et dit, a mots couverts mais sans ambiguite, dans quel ordre les sonner ; les trois autres ne servent a
 * rien. On sonne quatre cloches : si ce n'est pas le bon chant, tout se tait et on recommence (le chant n'est juge
 * qu'entier, on ne peut pas tatonner cloche par cloche). Chaque poeme est tire au hasard : ses vers sont choisis pour
 * qu'un seul ordre leur obeisse, et aucun n'est de trop.
 */
public final class Poem {

    /**
     * Une cloche : son signe, son nom court, et son nom dans le poeme. Le signe doit etre dans la police bitmap du jeu
     * (sinon il s'affiche en carre chez qui n'a pas la police unifont) : EnigmesTest le verifie.
     */
    public record Bell(char sign, String name, String noun) {
        /** Le nom en tete de phrase. */
        String capital() { return Character.toUpperCase(noun.charAt(0)) + noun.substring(1); }
    }

    public static final List<Bell> BELLS = List.of(
            new Bell('☽', "Lune", "la lune"),
            new Bell('☀', "Soleil", "le soleil"),
            new Bell('❄', "Flocon", "le flocon"),
            new Bell('☂', "Parapluie", "le parapluie"),
            new Bell('♥', "Cœur", "le cœur"),
            new Bell('★', "Étoile", "l'étoile"),
            new Bell('⚓', "Ancre", "l'ancre"),
            new Bell('⌛', "Sablier", "le sablier"),
            new Bell('☠', "Crâne", "le crâne"),
            new Bell('◎', "Œil", "l'œil"));

    /** Les premiers vers possibles. */
    private static final String[] OPENINGS = {
            "Quatre cloches chassent la brume :",
            "Dans la ville sans bruit, quatre voix :",
            "Quatre cloches pour une porte close :",
            "Le brouillard se lève au quatrième son :"};

    public static final int RUNG = 4, SHOWN = 7;

    /** Les cloches de la rangee, de gauche a droite (des indices de BELLS). */
    public final List<Integer> keys = new ArrayList<>();
    /** Les quatre cloches a sonner, dans l'ordre (des indices de BELLS). */
    public final List<Integer> answer = new ArrayList<>();
    /** Le premier vers, puis un vers par indice. */
    public final List<String> lines = new ArrayList<>();
    /** Les indices du poeme. */
    final List<Clue> clues = new ArrayList<>();

    private Poem() { }

    /** Un indice : son genre, ses cloches (des indices de BELLS) et son vers. */
    record Clue(int type, int a, int b, int c) {
        static final int FIRST = 0, LAST = 1, NOT_FIRST = 2, NOT_LAST = 3, INNER = 4, BEFORE = 5, NEXT = 6, APART = 7, BETWEEN = 8;

        /** Vrai si cet ordre (quatre cloches) lui obeit. */
        boolean holds(int[] order) {
            int pa = pos(order, a), pb = pos(order, b), pc = pos(order, c);
            return switch (type) {
                case FIRST -> pa == 0;
                case LAST -> pa == order.length - 1;
                case NOT_FIRST -> pa != 0;
                case NOT_LAST -> pa != order.length - 1;
                case INNER -> pa != 0 && pa != order.length - 1;
                case BEFORE -> pa < pb;
                case NEXT -> pb == pa + 1;
                case APART -> Math.abs(pa - pb) > 1;
                default -> (pa < pb && pb < pc) || (pc < pb && pb < pa);
            };
        }

        String verse(boolean alt) {
            Bell x = BELLS.get(a), y = b >= 0 ? BELLS.get(b) : null, z = c >= 0 ? BELLS.get(c) : null;
            return switch (type) {
                case FIRST -> x.capital() + " ouvre le chant.";
                case LAST -> x.capital() + " ferme le chant.";
                case NOT_FIRST -> x.capital() + " n'ouvre pas le chant.";
                case NOT_LAST -> x.capital() + " ne ferme pas le chant.";
                case INNER -> x.capital() + " n'ouvre ni ne ferme le chant.";
                case BEFORE -> alt ? y.capital() + " attend que " + x.noun() + " ait sonné." : x.capital() + " sonne avant " + y.noun() + ".";
                case NEXT -> x.capital() + " sonne juste avant " + y.noun() + ".";
                case APART -> x.capital() + " et " + y.noun() + " ne sonnent jamais côte à côte.";
                default -> y.capital() + " sonne entre " + x.noun() + " et " + z.noun() + ".";
            };
        }
    }

    static int pos(int[] order, int bell) {
        if (bell < 0) return -1;
        for (int i = 0; i < order.length; i++) if (order[i] == bell) return i;
        return -1;
    }

    /** Les ordres de ces cloches qui obeissent a tous ces indices. */
    static List<int[]> orders(List<Integer> bells, List<Clue> clues) {
        List<int[]> out = new ArrayList<>();
        permute(bells.stream().mapToInt(Integer::intValue).toArray(), 0, clues, out);
        return out;
    }

    private static void permute(int[] a, int k, List<Clue> clues, List<int[]> out) {
        if (k == a.length) {
            for (Clue c : clues) if (!c.holds(a)) return;
            out.add(a.clone());
            return;
        }
        for (int i = k; i < a.length; i++) {
            int t = a[k]; a[k] = a[i]; a[i] = t;
            permute(a, k + 1, clues, out);
            t = a[k]; a[k] = a[i]; a[i] = t;
        }
    }

    /** Les ordres possibles d'apres le poeme (il n'y en a qu'un : celui de la reponse). */
    public List<int[]> solutions() { return orders(answer, clues); }

    /** Les cloches que ces indices nomment. */
    static java.util.Set<Integer> named(List<Clue> clues) {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (Clue c : clues) for (int i : new int[]{c.a, c.b, c.c}) if (i >= 0) out.add(i);
        return out;
    }

    /** Les cloches que le poeme nomme (ce sont les quatre a sonner). */
    public java.util.Set<Integer> named() { return named(clues); }

    /** Vrai si ces cloches (des indices de BELLS), sonnees dans cet ordre, font le bon chant. */
    public boolean right(List<Integer> rung) { return rung.equals(answer); }

    public static Poem generate(Random r) {
        for (int tries = 0; tries < 500; tries++) {
            Poem p = attempt(r);
            if (p != null) return p;
        }
        throw new IllegalStateException("aucun poeme");
    }

    private static Poem attempt(Random r) {
        Poem p = new Poem();
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < BELLS.size(); i++) all.add(i);
        Collections.shuffle(all, r);
        p.answer.addAll(all.subList(0, RUNG));
        p.keys.addAll(all.subList(0, SHOWN));
        Collections.shuffle(p.keys, r);
        int[] order = p.answer.stream().mapToInt(Integer::intValue).toArray();
        // tous les indices vrais pour la reponse
        List<Clue> truths = new ArrayList<>();
        for (int a : order) for (int t = Clue.FIRST; t <= Clue.INNER; t++) truths.add(new Clue(t, a, -1, -1));
        for (int a : order) for (int b : order) {
            if (a == b) continue;
            truths.add(new Clue(Clue.BEFORE, a, b, -1));
            truths.add(new Clue(Clue.NEXT, a, b, -1));
            if (a < b) truths.add(new Clue(Clue.APART, a, b, -1));
            for (int c : order) if (c != a && c != b && a < c) truths.add(new Clue(Clue.BETWEEN, a, b, c));
        }
        truths.removeIf(c -> !c.holds(order));
        Collections.shuffle(truths, r);
        // on garde ceux qui ecartent encore des ordres, jusqu'a ce qu'il n'en reste qu'un
        List<Clue> chosen = new ArrayList<>();
        int left = 24;
        for (Clue c : truths) {
            chosen.add(c);
            int n = orders(p.answer, chosen).size();
            if (n == left) { chosen.remove(chosen.size() - 1); continue; }
            left = n;
            if (left == 1) break;
        }
        if (left != 1) return null;
        // puis on retire ceux qui sont de trop
        for (int i = chosen.size() - 1; i >= 0; i--) {
            Clue c = chosen.remove(i);
            if (orders(p.answer, chosen).size() != 1) chosen.add(i, c);
        }
        if (chosen.size() < 3 || chosen.size() > 4) return null;
        // le poeme nomme les quatre cloches a sonner (et seulement elles) : sinon on ne saurait pas lesquelles sonner
        if (!named(chosen).equals(new java.util.HashSet<>(p.answer))) return null;
        // pas deux indices qui donnent chacun une place (la premiere et la derniere) : trop facile
        long placed = chosen.stream().filter(c -> c.type == Clue.FIRST || c.type == Clue.LAST).count();
        if (placed > 1) return null;
        p.clues.addAll(chosen);
        p.lines.add(OPENINGS[r.nextInt(OPENINGS.length)]);
        for (Clue c : chosen) p.lines.add(c.verse(r.nextBoolean()));
        return p;
    }
}
