package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.LoopGrid;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.Random;
import java.util.function.Consumer;

/**
 * Le reve qui boucle (inspire de Yume Nikki), dans la reserve des enigmes des Echos : a gauche la figure du reve, a droite
 * une grille ou le monde boucle (LoopGrid). Les fleches au bout des rangees et des colonnes les font glisser d'une case ;
 * ce qui sort d'un cote revient de l'autre. F : recommencer.
 */
final class Dream extends PanelGame {

    private static final int N = LoopGrid.N;
    private static final double CELL = 0.385, LEFT = -0.13, TOP = 0.69, ARROW = 0.25, GAP = 0.23;
    private static final double SMALL = 0.24, PREV_LEFT = -1.75, PREV_TOP = 0.51;

    final LoopGrid grid;
    final TextDisplay[] tiles = new TextDisplay[N * N];
    /** Les fleches : un glissement (LoopGrid.apply) par fleche, et ou elle est. */
    final TextDisplay[] arrows = new TextDisplay[4 * N];
    final double[][] arrowAt = new double[4 * N][2];
    TextDisplay count;
    int state, moves, hover = -1;

    Dream(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 4.4, 3.5, theme, solved);
        grid = LoopGrid.generate(r);
        state = grid.start;
        build();
        draw();
    }

    void build() {
        backdrop();
        header(0, height / 2 - 0.47, "<aqua>Recrée la figure en faisant glisser les éléments", 0.52f);
        label(PREV_LEFT + N * SMALL / 2, PREV_TOP + 0.1, "<gray>La figure", 0.5f);
        plate(PREV_LEFT + N * SMALL / 2, PREV_TOP - N * SMALL / 2, N * SMALL + 0.06, N * SMALL + 0.06);
        for (int c = 0; c < N * N; c++)
            tile(PREV_LEFT + (c % N + 0.5) * SMALL, PREV_TOP - (c / N + 0.5) * SMALL, SMALL - 0.03, SMALL - 0.03, 0.02, (grid.target >> c & 1) != 0 ? gold : dark);
        count = label(PREV_LEFT + N * SMALL / 2, PREV_TOP - N * SMALL - 0.32, "", 0.5f);
        plate(LEFT + N * CELL / 2, TOP - N * CELL / 2, N * CELL + 0.06, N * CELL + 0.06);
        for (int c = 0; c < N * N; c++) tiles[c] = tile(LEFT + (c % N + 0.5) * CELL, TOP - (c / N + 0.5) * CELL, CELL - 0.04, CELL - 0.04, 0.02, dark);
        String[] signs = {"→", "←", "↓", "↑"};
        for (int m = 0; m < 4 * N; m++) {
            int line = m % N, kind = m / N;
            double u, v;
            if (kind < 2) { u = kind == 0 ? LEFT + N * CELL + GAP : LEFT - GAP; v = TOP - (line + 0.5) * CELL; }
            else { u = LEFT + (line + 0.5) * CELL; v = kind == 2 ? TOP - N * CELL - GAP : TOP + GAP; }
            arrowAt[m][0] = u;
            arrowAt[m][1] = v;
            arrows[m] = tile(u, v, ARROW, ARROW, 0.02, empty);
            label(u, v - 0.07, "<white>" + signs[kind], 0.5f);
        }
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: glisser   <yellow>F <gray>: recommencer   <yellow>Accroupi <gray>: fermer", 0.55f);
        boxes();
    }

    void draw() {
        for (int c = 0; c < N * N; c++) paint(tiles[c], (state >> c & 1) != 0 ? gold : dark);
        for (int m = 0; m < 4 * N; m++) paint(arrows[m], m == hover ? pointed : empty);
        say(count, "<gray>Glissements : <white>" + moves);
    }

    int arrowAt() {
        if (!aimed) return -1;
        for (int m = 0; m < 4 * N; m++) if (Math.abs(cu - arrowAt[m][0]) < ARROW / 2 + 0.02 && Math.abs(cv - arrowAt[m][1]) < ARROW / 2 + 0.02) return m;
        return -1;
    }

    @Override void onClick() {
        int m = arrowAt();
        if (m < 0) return;
        state = LoopGrid.apply(state, m);
        moves++;
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_STEP, 1f, 0.8f + 0.1f * (m % N));
        draw();
        if (state == grid.target) win(Sound.BLOCK_AMETHYST_BLOCK_RESONATE);
    }

    @Override void onRotate() {
        state = grid.start;
        moves = 0;
        player.playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.15f, 2f);
        draw();
    }

    @Override void onTick() {
        int over = arrowAt();
        if (over != hover) { hover = over; draw(); }
    }

    @Override String hint() { return "<aqua>Clique les flèches pour faire glisser rangées et colonnes : ce qui sort d'un côté revient de l'autre."; }
}
