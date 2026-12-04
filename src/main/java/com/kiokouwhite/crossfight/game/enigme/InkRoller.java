package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * La guerre d'encre (inspire de Splatoon) : un sol couvert de l'encre adverse, des murs, et un rouleau. On choisit une
 * direction ; le rouleau file tout droit jusqu'au mur et repeint de son encre tout ce qu'il traverse. Il faut repeindre
 * tout le sol en un nombre de coups compte (le meilleur, plus un). Chaque sol est tire au hasard et toujours faisable :
 * il ne garde que les cases que le rouleau peut atteindre, et le meilleur nombre de coups est calcule en essayant tout.
 */
public final class InkRoller {

    public static final int W = 7, H = 5;
    /** Les directions : haut, droite, bas, gauche. */
    public static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};

    public final boolean[] wall = new boolean[W * H];
    public int start;
    /** Le moins de coups qu'il faut, et ceux qu'on a. */
    public int best, limit;

    private InkRoller() { }

    boolean open(int x, int y) { return x >= 0 && x < W && y >= 0 && y < H && !wall[y * W + x]; }

    /** Les cases que traverse le rouleau parti de cette case dans cette direction, jusqu'au mur (la derniere : ou il s'arrete). */
    public List<Integer> slide(int cell, int d) {
        List<Integer> out = new ArrayList<>();
        int x = cell % W, y = cell / W;
        while (open(x + DX[d], y + DY[d])) {
            x += DX[d];
            y += DY[d];
            out.add(y * W + x);
        }
        return out;
    }

    /** Le nombre de cases de sol. */
    public int floor() {
        int n = 0;
        for (boolean b : wall) if (!b) n++;
        return n;
    }

    /** Le moins de coups pour tout repeindre, en partant de cette case avec ces cases deja peintes (-1 : impossible, ou trop long a chercher). */
    public int solve(int from, long painted) {
        long all = 0;
        for (int c = 0; c < W * H; c++) if (!wall[c]) all |= 1L << c;
        if (painted == all) return 0;
        Map<Long, Integer> dist = new HashMap<>();
        ArrayDeque<long[]> queue = new ArrayDeque<>();
        dist.put(painted << 6 | from, 0);
        queue.add(new long[]{from, painted});
        while (!queue.isEmpty()) {
            long[] s = queue.poll();
            int pos = (int) s[0];
            long mask = s[1];
            int d0 = dist.get(mask << 6 | pos);
            for (int d = 0; d < 4; d++) {
                List<Integer> path = slide(pos, d);
                if (path.isEmpty()) continue;
                long m = mask;
                for (int c : path) m |= 1L << c;
                int to = path.get(path.size() - 1);
                if (m == all) return d0 + 1;
                long key = m << 6 | to;
                if (dist.containsKey(key)) continue;
                if (dist.size() > 300_000) return -1;
                dist.put(key, d0 + 1);
                queue.add(new long[]{to, m});
            }
        }
        return -1;
    }

    public static InkRoller generate(Random r) {
        for (int tries = 0; tries < 3000; tries++) {
            InkRoller l = attempt(r);
            if (l != null) return l;
        }
        throw new IllegalStateException("aucun sol");
    }

    private static InkRoller attempt(Random r) {
        InkRoller l = new InkRoller();
        for (int c = 0; c < W * H; c++) l.wall[c] = r.nextInt(100) < 26;
        List<Integer> free = new ArrayList<>();
        for (int c = 0; c < W * H; c++) if (!l.wall[c]) free.add(c);
        if (free.isEmpty()) return null;
        l.start = free.get(r.nextInt(free.size()));
        // les cases que le rouleau peut traverser depuis le depart ; les autres deviennent des murs (elles n'arretaient personne)
        boolean[] seen = new boolean[W * H], crossed = new boolean[W * H];
        ArrayDeque<Integer> stops = new ArrayDeque<>(List.of(l.start));
        seen[l.start] = crossed[l.start] = true;
        while (!stops.isEmpty()) {
            int c = stops.poll();
            for (int d = 0; d < 4; d++) {
                List<Integer> path = l.slide(c, d);
                for (int p : path) crossed[p] = true;
                if (!path.isEmpty() && !seen[path.get(path.size() - 1)]) { seen[path.get(path.size() - 1)] = true; stops.add(path.get(path.size() - 1)); }
            }
        }
        for (int c = 0; c < W * H; c++) if (!crossed[c]) l.wall[c] = true;
        int floor = l.floor();
        if (floor < 18 || floor > 28) return null;
        l.best = l.solve(l.start, 1L << l.start);
        if (l.best < 6 || l.best > 10) return null;
        l.limit = l.best + 1;
        return l;
    }
}
