package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Le reflet (inspire de Pocket Mirror) : deux salles cote a cote, de part et d'autre d'un miroir. Dans l'une, une fille ;
 * dans l'autre, son reflet. On ne dirige que la fille : quand elle va a gauche, le reflet va a droite, et inversement ;
 * en haut et en bas, ils vont ensemble. Un mur arrete l'un sans arreter l'autre : c'est ainsi qu'on les decale. Il faut
 * que chacun atteigne sa marque, en meme temps. Chaque paire de salles est tiree au hasard : le chemin le plus court est
 * calcule en essayant tout, il ne suffit jamais de marcher droit vers la marque, et on ne peut jamais s'enfermer.
 */
public final class MirrorWalk {

    public static final int N = 5;
    /** Les directions : haut, droite, bas, gauche. */
    public static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};

    public final boolean[] wallA = new boolean[N * N], wallB = new boolean[N * N];
    public int startA, startB, goalA, goalB;
    /** Le moins de pas qu'il faut. */
    public int best;

    private MirrorWalk() { }

    /** La direction du reflet quand la fille va dans celle-ci. */
    public static int mirror(int d) { return d == 1 ? 3 : d == 3 ? 1 : d; }

    /** Ou arrive celui qui part de cette case dans cette direction (sur place s'il bute). */
    public static int move(boolean[] wall, int cell, int d) {
        int x = cell % N + DX[d], y = cell / N + DY[d];
        if (x < 0 || x >= N || y < 0 || y >= N || wall[y * N + x]) return cell;
        return y * N + x;
    }

    /** Le pas de la fille dans cette direction : la nouvelle case de la fille et celle du reflet. */
    public int[] step(int a, int b, int d) { return new int[]{move(wallA, a, d), move(wallB, b, mirror(d))}; }

    /** Le moins de pas pour aller de (a, b) aux deux marques (-1 : impossible). */
    public int distance(int a, int b) {
        int[] dist = new int[N * N * N * N];
        Arrays.fill(dist, -1);
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(a * N * N + b));
        dist[a * N * N + b] = 0;
        while (!q.isEmpty()) {
            int s = q.poll(), sa = s / (N * N), sb = s % (N * N);
            if (sa == goalA && sb == goalB) return dist[s];
            for (int d = 0; d < 4; d++) {
                int[] t = step(sa, sb, d);
                int k = t[0] * N * N + t[1];
                if (dist[k] < 0) { dist[k] = dist[s] + 1; q.add(k); }
            }
        }
        return -1;
    }

    /** Les etats (a * N * N + b) qu'on peut atteindre depuis le depart. */
    boolean[] reachable() {
        boolean[] seen = new boolean[N * N * N * N];
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(startA * N * N + startB));
        seen[startA * N * N + startB] = true;
        while (!q.isEmpty()) {
            int s = q.poll();
            for (int d = 0; d < 4; d++) {
                int[] t = step(s / (N * N), s % (N * N), d);
                int k = t[0] * N * N + t[1];
                if (!seen[k]) { seen[k] = true; q.add(k); }
            }
        }
        return seen;
    }

    /** Le moins de pas pour aller d'une case a une autre, seul dans sa salle. */
    static int alone(boolean[] wall, int from, int to) {
        int[] dist = new int[N * N];
        Arrays.fill(dist, -1);
        dist[from] = 0;
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(from));
        while (!q.isEmpty()) {
            int c = q.poll();
            if (c == to) return dist[c];
            for (int d = 0; d < 4; d++) { int o = move(wall, c, d); if (dist[o] < 0) { dist[o] = dist[c] + 1; q.add(o); } }
        }
        return -1;
    }

    public static MirrorWalk generate(Random r) {
        for (int tries = 0; tries < 5000; tries++) {
            MirrorWalk m = attempt(r);
            if (m != null) return m;
        }
        throw new IllegalStateException("aucun reflet");
    }

    private static MirrorWalk attempt(Random r) {
        MirrorWalk m = new MirrorWalk();
        for (boolean[] wall : new boolean[][]{m.wallA, m.wallB}) for (int k = 5 + r.nextInt(3); k > 0; k--) wall[r.nextInt(N * N)] = true;
        m.startA = free(m.wallA, r);
        m.goalA = free(m.wallA, r);
        m.startB = free(m.wallB, r);
        m.goalB = free(m.wallB, r);
        if (m.startA == m.goalA || m.startB == m.goalB) return null;
        int da = alone(m.wallA, m.startA, m.goalA), db = alone(m.wallB, m.startB, m.goalB);
        if (da < 2 || db < 2) return null;
        m.best = m.distance(m.startA, m.startB);
        if (m.best < 8 || m.best > 16 || m.best < Math.max(da, db) + 3) return null;
        // on ne doit jamais pouvoir s'enfermer : de tout etat atteignable, les marques restent atteignables
        boolean[] seen = m.reachable(), back = m.leading();
        for (int s = 0; s < seen.length; s++) if (seen[s] && !back[s]) return null;
        return m;
    }

    /** Les etats d'ou l'on peut encore atteindre les deux marques (en remontant les pas depuis l'arrivee). */
    boolean[] leading() {
        int states = N * N * N * N;
        List<List<Integer>> from = new java.util.ArrayList<>();
        for (int s = 0; s < states; s++) from.add(new java.util.ArrayList<>());
        for (int s = 0; s < states; s++) for (int d = 0; d < 4; d++) {
            int[] t = step(s / (N * N), s % (N * N), d);
            from.get(t[0] * N * N + t[1]).add(s);
        }
        boolean[] ok = new boolean[states];
        int goal = goalA * N * N + goalB;
        ok[goal] = true;
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(goal));
        while (!q.isEmpty()) for (int p : from.get(q.poll())) if (!ok[p]) { ok[p] = true; q.add(p); }
        return ok;
    }

    private static int free(boolean[] wall, Random r) {
        int c;
        do c = r.nextInt(N * N); while (wall[c]);
        return c;
    }
}
