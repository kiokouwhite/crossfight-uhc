package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Les jouets mecaniques (inspire de Mario vs. Donkey Kong) : un niveau vu de cote. Un jouet remontable avance tout seul :
 * il marche droit devant lui, fait demi-tour contre un mur, tombe dans les trous, se casse sur les pics ou en tombant
 * hors du niveau, et gagne s'il atteint la porte. On ne le dirige pas : on pose des blocs, en nombre compte, dans les
 * cases prevues (un pont sur un trou, un mur qui le fait tourner). Chaque niveau est tire au hasard et toujours soluble :
 * il est verifie en essayant toutes les poses possibles, et le jouet n'y arrive jamais sans bloc.
 */
public final class ToyLevel {

    public static final int W = 9, H = 6;
    public static final char EMPTY = '.', GIRDER = '#', SPIKES = '^', DOOR = 'D';

    /** Ce qui arrive au jouet. */
    public enum Outcome { WIN, BROKEN, STUCK }

    /** Une case du niveau : vide, poutre (solide), pics, porte. */
    public final char[] grid = new char[W * H];
    /** Les cases ou l'on peut poser un bloc. */
    public final List<Integer> slots = new ArrayList<>();
    /** Combien de blocs on a. */
    public int stock;
    /** Le depart du jouet, et son sens (1 : vers la droite, -1 : vers la gauche). */
    public int start, dir;

    private ToyLevel() { }

    public static int x(int cell) { return cell % W; }
    public static int y(int cell) { return cell / W; }

    /** Le pas suivant du jouet. */
    public record Step(int cell, int dir, boolean fell) { }

    /** La course du jouet avec ces blocs poses : ses pas, et comment elle finit. */
    public record Run(List<Step> steps, Outcome outcome) { }

    boolean solid(int x, int y, BitSet blocks) {
        if (x < 0 || x >= W) return true;
        if (y < 0 || y >= H) return false;
        int c = y * W + x;
        return grid[c] == GIRDER || blocks.get(c);
    }

    /**
     * Un pas du jouet : il tombe s'il n'a rien sous lui, sinon il avance, ou fait demi-tour devant un mur. Rend la case
     * ou il arrive (-1 s'il est tombe hors du niveau) et son sens (dans {@code out}).
     */
    public int step(int cell, int d, BitSet blocks, int[] out) {
        int x = x(cell), y = y(cell);
        out[0] = d;
        out[1] = 0;
        if (!solid(x, y + 1, blocks)) {
            out[1] = 1;
            return y + 1 >= H ? -1 : cell + W;
        }
        if (solid(x + d, y, blocks)) { out[0] = -d; return cell; }
        return cell + d;
    }

    /** La course entiere, d'apres ces blocs (au plus 400 pas ; un etat deja vu : le jouet tourne en rond). */
    public Run run(BitSet blocks) {
        List<Step> steps = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int c = start, d = dir;
        int[] out = new int[2];
        for (int n = 0; n < 400; n++) {
            if (!seen.add((long) c * 4 + d + 1)) return new Run(steps, Outcome.STUCK);
            int next = step(c, d, blocks, out);
            if (next < 0) { steps.add(new Step(-1, out[0], true)); return new Run(steps, Outcome.BROKEN); }
            c = next;
            d = out[0];
            steps.add(new Step(c, d, out[1] == 1));
            if (grid[c] == SPIKES) return new Run(steps, Outcome.BROKEN);
            if (grid[c] == DOOR) return new Run(steps, Outcome.WIN);
        }
        return new Run(steps, Outcome.STUCK);
    }

    public Outcome outcome(BitSet blocks) { return run(blocks).outcome(); }

    /** Les poses gagnantes avec au plus {@code max} blocs, parmi ces cases (les plus petites d'abord). */
    public List<BitSet> solutions(List<Integer> cells, int max) {
        List<BitSet> out = new ArrayList<>();
        int n = cells.size();
        for (int k = 0; k <= max && out.isEmpty(); k++) combine(cells, 0, k, new BitSet(), out, n);
        return out;
    }

    private void combine(List<Integer> cells, int from, int left, BitSet cur, List<BitSet> out, int n) {
        if (left == 0) { if (outcome(cur) == Outcome.WIN) out.add((BitSet) cur.clone()); return; }
        for (int i = from; i <= n - left; i++) {
            cur.set(cells.get(i));
            combine(cells, i + 1, left - 1, cur, out, n);
            cur.clear(cells.get(i));
        }
    }

    /** Un niveau tire au hasard, toujours soluble avec ses blocs, jamais sans. */
    public static ToyLevel generate(Random r) {
        for (int tries = 0; tries < 4000; tries++) {
            ToyLevel l = attempt(r);
            if (l != null) return l;
        }
        return fallback();
    }

    private static ToyLevel attempt(Random r) {
        ToyLevel l = new ToyLevel();
        java.util.Arrays.fill(l.grid, EMPTY);
        // trois etages : le jouet marche sur les rangees 0, 2 et 4, posees sur les poutres des rangees 1, 3 et 5
        for (int f : new int[]{1, 3, 5}) for (int x = 0; x < W; x++) l.grid[f * W + x] = GIRDER;
        // des trous dans les poutres : un ou deux par etage (le dernier peut n'en avoir aucun)
        for (int f : new int[]{1, 3, 5}) {
            int holes = f == 5 ? r.nextInt(3) : 1 + r.nextInt(2);
            for (int h = 0; h < holes; h++) {
                int x = 1 + r.nextInt(W - 2);
                l.grid[f * W + x] = EMPTY;
                if (r.nextInt(3) == 0 && x + 1 < W - 1) l.grid[f * W + x + 1] = EMPTY;
            }
        }
        // le depart : en haut, contre un bord, tourne vers l'interieur
        boolean left = r.nextBoolean();
        l.start = left ? 0 : W - 1;
        l.dir = left ? 1 : -1;
        if (l.grid[W + (left ? 0 : W - 1)] != GIRDER) return null;
        // des murs (un bloc de poutre dans un couloir) et des pics, au hasard
        for (int k = r.nextInt(3); k > 0; k--) {
            int y = 2 * r.nextInt(3), x = r.nextInt(W), c = y * W + x;
            if (c != l.start && l.grid[c] == EMPTY && l.grid[c + W] == GIRDER) l.grid[c] = GIRDER;
        }
        for (int k = 1 + r.nextInt(2); k > 0; k--) {
            int y = 2 + 2 * r.nextInt(2), x = r.nextInt(W), c = y * W + x;
            if (l.grid[c] == EMPTY && l.grid[c + W] == GIRDER) l.grid[c] = SPIKES;
        }
        // la porte : sur un sol, a l'etage du milieu ou du bas
        List<Integer> doors = new ArrayList<>();
        for (int y : new int[]{2, 4}) for (int x = 0; x < W; x++) { int c = y * W + x; if (l.grid[c] == EMPTY && l.grid[c + W] == GIRDER) doors.add(c); }
        if (doors.isEmpty()) return null;
        int door = doors.get(r.nextInt(doors.size()));
        l.grid[door] = DOOR;
        // sans bloc, le jouet ne doit pas y arriver
        if (l.outcome(new BitSet()) == Outcome.WIN) return null;
        // les cases ou un bloc peut servir : les trous des poutres, et les cases des couloirs
        List<Integer> cand = new ArrayList<>();
        for (int c = 0; c < W * H; c++) {
            if (l.grid[c] != EMPTY || c == l.start) continue;
            int y = y(c);
            if (y % 2 == 1 || (c + W < W * H && l.grid[c + W] == GIRDER)) cand.add(c);
        }
        Collections.shuffle(cand, r);
        if (cand.size() > 16) cand = new ArrayList<>(cand.subList(0, 16));
        List<BitSet> sols = l.solutions(cand, 3);
        if (sols.isEmpty() || sols.get(0).cardinality() < 2) return null;
        BitSet chosen = sols.get(r.nextInt(sols.size()));
        // les cases montrees : celles de la solution et quelques autres, pour chercher un peu
        List<Integer> shown = new ArrayList<>();
        chosen.stream().forEach(shown::add);
        for (int c : cand) if (shown.size() < chosen.cardinality() + 3 && !chosen.get(c)) shown.add(c);
        Collections.sort(shown);
        List<BitSet> check = l.solutions(shown, 3);
        if (check.isEmpty() || check.get(0).cardinality() < 2) return null;
        // la course gagnante ne doit pas etre interminable
        if (l.run(check.get(0)).steps().size() > 70) return null;
        l.slots.addAll(shown);
        l.stock = check.get(0).cardinality();
        return l;
    }

    /** Un niveau fait a la main, si le hasard n'a rien donne (il n'arrive pas en pratique). */
    private static ToyLevel fallback() {
        ToyLevel l = new ToyLevel();
        String[] rows = {
                ".........",
                "###.#####",
                ".........",
                "#####.###",
                "..^....D.",
                "#########"};
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) l.grid[y * W + x] = rows[y].charAt(x);
        l.start = 0;
        l.dir = 1;
        l.slots.addAll(List.of(W + 3, 3 * W + 5, 2 * W + 6, 4 * W + 1));
        l.stock = 2;
        return l;
    }
}
