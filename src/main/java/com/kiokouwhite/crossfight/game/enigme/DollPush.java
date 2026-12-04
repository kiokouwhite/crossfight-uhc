package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Les poupees (inspire de Mad Father) : une chambre vue de haut, une fille, deux poupees et deux chaises. La fille pousse
 * une poupee en marchant contre elle (si rien ne la retient derriere) ; elle ne peut pas la tirer. Il faut asseoir les
 * deux poupees. Chaque chambre est tiree au hasard et toujours faisable : elle est faite a l'envers (les poupees partent
 * des chaises et la fille les tire), puis le plus court chemin est calcule en essayant tout. Une poupee coincee dans un
 * coin ne bouge plus : on recommence.
 */
public final class DollPush {

    public static final int W = 7, H = 5;
    /** Les directions : haut, droite, bas, gauche. */
    public static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};

    public final boolean[] wall = new boolean[W * H];
    public final int[] chairs = new int[2];
    public int girl;
    public final int[] dolls = new int[2];
    /** Le moins de pas qu'il faut. */
    public int best;

    private DollPush() { }

    int at(int cell, int d) {
        int x = cell % W + DX[d], y = cell / W + DY[d];
        return x < 0 || x >= W || y < 0 || y >= H ? -1 : y * W + x;
    }

    boolean free(int cell) { return cell >= 0 && !wall[cell]; }

    /**
     * Un pas de la fille dans cette direction, depuis cet etat ({fille, poupee, poupee}) : le nouvel etat, ou null si
     * elle bute (un mur, ou une poupee qu'elle ne peut pas pousser).
     */
    public int[] step(int[] s, int d) {
        int to = at(s[0], d);
        if (!free(to)) return null;
        int[] out = s.clone();
        for (int k = 1; k <= 2; k++) if (s[k] == to) {
            int push = at(to, d);
            if (!free(push) || push == s[3 - k]) return null;
            out[k] = push;
        }
        out[0] = to;
        return out;
    }

    /** Vrai si les deux poupees sont assises. */
    public boolean seated(int[] s) {
        return (s[1] == chairs[0] && s[2] == chairs[1]) || (s[1] == chairs[1] && s[2] == chairs[0]);
    }

    private int key(int[] s) {
        int a = Math.min(s[1], s[2]), b = Math.max(s[1], s[2]);
        return (s[0] * W * H + a) * W * H + b;
    }

    /** Le moins de pas pour asseoir les poupees depuis cet etat (-1 : impossible). */
    public int distance(int[] from) {
        int n = W * H;
        int[] dist = new int[n * n * n];
        Arrays.fill(dist, -1);
        dist[key(from)] = 0;
        ArrayDeque<int[]> q = new ArrayDeque<>(List.<int[]>of(from.clone()));
        while (!q.isEmpty()) {
            int[] s = q.poll();
            if (seated(s)) return dist[key(s)];
            for (int d = 0; d < 4; d++) {
                int[] t = step(s, d);
                if (t == null || dist[key(t)] >= 0) continue;
                dist[key(t)] = dist[key(s)] + 1;
                q.add(t);
            }
        }
        return -1;
    }

    public int[] start() { return new int[]{girl, dolls[0], dolls[1]}; }

    public static DollPush generate(Random r) {
        for (int tries = 0; tries < 5000; tries++) {
            DollPush p = attempt(r);
            if (p != null) return p;
        }
        throw new IllegalStateException("aucune chambre");
    }

    private static DollPush attempt(Random r) {
        DollPush p = new DollPush();
        for (int k = 3 + r.nextInt(4); k > 0; k--) p.wall[r.nextInt(W * H)] = true;
        // toute la chambre doit tenir d'un seul tenant
        List<Integer> floor = new ArrayList<>();
        for (int c = 0; c < W * H; c++) if (!p.wall[c]) floor.add(c);
        boolean[] seen = new boolean[W * H];
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(floor.get(0)));
        seen[floor.get(0)] = true;
        int count = 1;
        while (!q.isEmpty()) {
            int c = q.poll();
            for (int d = 0; d < 4; d++) { int o = p.at(c, d); if (p.free(o) && !seen[o]) { seen[o] = true; count++; q.add(o); } }
        }
        if (count != floor.size()) return null;
        // les chaises : deux cases au hasard
        java.util.Collections.shuffle(floor, r);
        p.chairs[0] = floor.get(0);
        p.chairs[1] = floor.get(1);
        // a l'envers : les poupees sur les chaises, la fille quelque part, et elle tire au hasard
        int[] s = {floor.get(2), p.chairs[0], p.chairs[1]};
        for (int k = 0; k < 80; k++) {
            int d = r.nextInt(4);
            int to = p.at(s[0], d);
            if (!p.free(to) || to == s[1] || to == s[2]) continue;
            int behind = p.at(s[0], (d + 2) % 4);
            boolean pull = r.nextInt(3) > 0;
            for (int j = 1; j <= 2 && pull; j++) if (s[j] == behind) { s[j] = s[0]; pull = false; }
            s[0] = to;
        }
        // les poupees ne partent pas assises
        if (s[1] == p.chairs[0] || s[1] == p.chairs[1] || s[2] == p.chairs[0] || s[2] == p.chairs[1]) return null;
        p.girl = s[0];
        p.dolls[0] = s[1];
        p.dolls[1] = s[2];
        p.best = p.distance(p.start());
        if (p.best < 14 || p.best > 45) return null;
        // il faut pousser plusieurs fois (pas une poupee a un pas de sa chaise)
        for (int k = 1; k <= 2; k++) for (int c : p.chairs) if (Math.abs(s[k] % W - c % W) + Math.abs(s[k] / W - c / W) <= 1) return null;
        return p;
    }
}
