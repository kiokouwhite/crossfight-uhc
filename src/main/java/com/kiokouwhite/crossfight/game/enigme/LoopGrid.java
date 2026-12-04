package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Le reve qui boucle (inspire de Yume Nikki) : une grille de 4 x 4 cases ou le monde boucle sur lui-meme. Des fleches au
 * bout de chaque rangee et de chaque colonne la font glisser d'une case ; ce qui sort d'un cote revient de l'autre. Il
 * faut que les cases marquees dessinent la figure du reve, a sa place. Chaque grille est melangee au hasard, et le moins
 * de glissements qu'il faut est calcule en essayant tout (quatre a six).
 */
public final class LoopGrid {

    public static final int N = 4;
    /** Des figures a former (une rangee de 4 points par ligne, de haut en bas). */
    private static final String[][] SHAPES = {
            {".##.", "#..#", ".##.", "...."},   // un oeil
            {".#..", "###.", ".#..", "...."},   // une croix
            {"##..", "##..", "..#.", "...#"},   // une porte et ses pas
            {"#...", "##..", "###.", "...."},   // un escalier
            {".#..", ".#..", ".#..", "###."},   // un lampadaire
            {"#..#", ".##.", ".##.", "...."},   // un sablier
            {"..#.", ".###", "..#.", "..#."},   // une epee
            {"#.#.", ".#..", "#.#.", "...."}};  // une etoile

    /** Les cases marquees : un bit par case (y * N + x). */
    public int target, start;
    public int best;

    private LoopGrid() { }

    /** Fait glisser la rangee {@code row} d'une case (dir 1 : vers la droite, -1 : vers la gauche). */
    public static int shiftRow(int mask, int row, int dir) {
        int out = mask & ~(0xF << row * N);
        for (int x = 0; x < N; x++) if ((mask >> (row * N + x) & 1) != 0) out |= 1 << (row * N + Math.floorMod(x + dir, N));
        return out;
    }

    /** Fait glisser la colonne {@code col} d'une case (dir 1 : vers le bas, -1 : vers le haut). */
    public static int shiftCol(int mask, int col, int dir) {
        int out = mask;
        for (int y = 0; y < N; y++) out &= ~(1 << (y * N + col));
        for (int y = 0; y < N; y++) if ((mask >> (y * N + col) & 1) != 0) out |= 1 << (Math.floorMod(y + dir, N) * N + col);
        return out;
    }

    /** Un glissement, numerote de 0 a 15 : les rangees vers la droite, vers la gauche, puis les colonnes vers le bas, vers le haut. */
    public static int apply(int mask, int move) {
        int line = move % N;
        return switch (move / N) {
            case 0 -> shiftRow(mask, line, 1);
            case 1 -> shiftRow(mask, line, -1);
            case 2 -> shiftCol(mask, line, 1);
            default -> shiftCol(mask, line, -1);
        };
    }

    /** Le moins de glissements de {@code from} a la figure. */
    public int distance(int from) {
        int[] dist = new int[1 << N * N];
        Arrays.fill(dist, -1);
        dist[from] = 0;
        ArrayDeque<Integer> q = new ArrayDeque<>(List.of(from));
        while (!q.isEmpty()) {
            int s = q.poll();
            if (s == target) return dist[s];
            for (int m = 0; m < 4 * N; m++) {
                int t = apply(s, m);
                if (dist[t] < 0) { dist[t] = dist[s] + 1; q.add(t); }
            }
        }
        return -1;
    }

    public static LoopGrid generate(Random r) {
        for (int tries = 0; tries < 2000; tries++) {
            LoopGrid g = new LoopGrid();
            String[] shape = SHAPES[r.nextInt(SHAPES.length)];
            // la figure, decalee au hasard (le monde boucle : elle peut deborder d'un bord a l'autre)
            int dx = r.nextInt(N), dy = r.nextInt(N);
            for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) if (shape[y].charAt(x) == '#') g.target |= 1 << (((y + dy) % N) * N + (x + dx) % N);
            int s = g.target;
            for (int k = 0; k < 7; k++) s = apply(s, r.nextInt(4 * N));
            g.start = s;
            g.best = g.distance(s);
            if (g.best >= 4 && g.best <= 6) return g;
        }
        throw new IllegalStateException("aucun reve");
    }
}
