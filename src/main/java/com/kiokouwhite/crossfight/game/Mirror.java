package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.MirrorWalk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.Random;
import java.util.function.Consumer;

/**
 * Le reflet (inspire de Pocket Mirror), dans la reserve des enigmes des Echos : deux salles de part et d'autre d'un
 * miroir (MirrorWalk). On fait marcher la fille avec les fleches (ou en cliquant dans une salle, vers ou aller) ; son
 * reflet va a l'oppose de gauche a droite. Les deux doivent etre sur leurs marques en meme temps. F : recommencer.
 */
final class Mirror extends PanelGame {

    private static final int N = MirrorWalk.N;
    private static final double CELL = 0.38, LEFT_A = -2.2, LEFT_B = 0.3, TOP = 1.06, ARROW_V = -1.27;
    /** Les fleches, de gauche a droite : leur direction (gauche, haut, bas, droite) et leur signe. */
    private static final int[] ARROWS = {3, 0, 2, 1};
    private static final String[] ARROW_SIGNS = {"←", "↑", "↓", "→"};
    private static final double[] ARROW_U = {-1.05, -0.35, 0.35, 1.05};

    final MirrorWalk level;
    final TextDisplay[] arrows = new TextDisplay[4];
    TextDisplay girlBody, girlHead, echoBody, echoHead, count;
    int a, b, steps, hover = -1;

    Mirror(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 5.0, 3.7, theme, solved);
        level = MirrorWalk.generate(r);
        a = level.startA;
        b = level.startB;
        build();
        draw();
    }

    double xu(double left, int c) { return left + (c % N + 0.5) * CELL; }
    double yv(int c) { return TOP - (c / N + 0.5) * CELL; }

    void build() {
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Mène la fille et son reflet sur leurs marques", 0.6f);
        for (double left : new double[]{LEFT_A, LEFT_B}) {
            boolean[] wall = left == LEFT_A ? level.wallA : level.wallB;
            plate(left + N * CELL / 2, TOP - N * CELL / 2, N * CELL + 0.06, N * CELL + 0.06);
            for (int c = 0; c < N * N; c++) tile(xu(left, c), yv(c), CELL - 0.03, CELL - 0.03, 0.02, wall[c] ? solid() : empty);
        }
        label(LEFT_A + N * CELL / 2, TOP + 0.05, "<gray>Toi", 0.45f);
        label(LEFT_B + N * CELL / 2, TOP + 0.05, "<gray>Ton reflet", 0.45f);
        // le miroir, et ses marques
        rect(0, TOP - N * CELL / 2, 0.07, N * CELL + 0.1, 0.02, wire);
        rect(0.012, TOP - N * CELL / 2, 0.02, N * CELL, 0.025, pointed);
        mark(xu(LEFT_A, level.goalA), yv(level.goalA), accent);
        mark(xu(LEFT_B, level.goalB), yv(level.goalB), accent2);
        girlBody = rect(xu(LEFT_A, a), yv(a) - 0.06, 0.22, 0.16, 0.04, accent);
        girlHead = rect(xu(LEFT_A, a), yv(a) + 0.07, 0.13, 0.13, 0.045, gold);
        echoBody = rect(xu(LEFT_B, b), yv(b) - 0.06, 0.22, 0.16, 0.04, accent2);
        echoHead = rect(xu(LEFT_B, b), yv(b) + 0.07, 0.13, 0.13, 0.045, gold);
        for (TextDisplay d : new TextDisplay[]{girlBody, girlHead, echoBody, echoHead}) d.setTeleportDuration(2);
        for (int k = 0; k < 4; k++) {
            arrows[k] = tile(ARROW_U[k], ARROW_V, 0.56, 0.4, 0.02, empty);
            label(ARROW_U[k], ARROW_V - 0.11, "<white>" + ARROW_SIGNS[k], 0.8f);
        }
        count = label(1.85, ARROW_V - 0.07, "", 0.5f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: marcher   <yellow>F <gray>: recommencer   <yellow>Accroupi <gray>: fermer", 0.55f);
        boxes();
    }

    /** Une marque au sol : un carre creux de cette couleur. */
    void mark(double u, double v, Color c) {
        rect(u, v, 0.3, 0.3, 0.025, c);
        rect(u, v, 0.2, 0.2, 0.03, empty);
    }

    void place() {
        move(girlBody, xu(LEFT_A, a), yv(a) - 0.06, 0.16, 0.04);
        move(girlHead, xu(LEFT_A, a), yv(a) + 0.07, 0.13, 0.045);
        move(echoBody, xu(LEFT_B, b), yv(b) - 0.06, 0.16, 0.04);
        move(echoHead, xu(LEFT_B, b), yv(b) + 0.07, 0.13, 0.045);
    }

    void draw() {
        for (int k = 0; k < 4; k++) paint(arrows[k], k == hover ? pointed : empty);
        say(count, "<gray>Pas : <white>" + steps);
    }

    int arrowAt() {
        if (!aimed || Math.abs(cv - ARROW_V) > 0.2) return -1;
        for (int k = 0; k < 4; k++) if (Math.abs(cu - ARROW_U[k]) < 0.28) return k;
        return -1;
    }

    /** La direction voulue d'apres le viseur : une fleche, ou un clic dans une salle (vers ou doit aller la fille, ou son reflet). */
    int wanted() {
        int k = arrowAt();
        if (k >= 0) return ARROWS[k];
        if (!aimed || cv > TOP || cv < TOP - N * CELL) return -1;
        boolean inA = cu > LEFT_A && cu < LEFT_A + N * CELL, inB = cu > LEFT_B && cu < LEFT_B + N * CELL;
        if (!inA && !inB) return -1;
        double du = cu - xu(inA ? LEFT_A : LEFT_B, inA ? a : b), dv = cv - yv(inA ? a : b);
        if (Math.abs(du) < CELL / 2 && Math.abs(dv) < CELL / 2) return -1;
        int d = Math.abs(du) > Math.abs(dv) ? (du > 0 ? 1 : 3) : (dv > 0 ? 0 : 2);
        return inA ? d : MirrorWalk.mirror(d);
    }

    @Override void onClick() {
        int d = wanted();
        if (d < 0) return;
        int[] t = level.step(a, b, d);
        if (t[0] == a && t[1] == b) {
            player.playSound(player.getLocation(), Sound.BLOCK_GLASS_HIT, 0.8f, 0.8f);
            return;
        }
        a = t[0];
        b = t[1];
        steps++;
        place();
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_STEP, 1f, 1.3f);
        draw();
        if (a == level.goalA && b == level.goalB) win(Sound.BLOCK_AMETHYST_BLOCK_CHIME);
    }

    @Override void onRotate() {
        a = level.startA;
        b = level.startB;
        steps = 0;
        place();
        player.playSound(player.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.6f, 1.6f);
        draw();
    }

    @Override void onTick() {
        int over = arrowAt();
        if (over != hover) { hover = over; draw(); }
    }

    @Override String hint() { return "<aqua>Fais marcher la fille (flèches) : son reflet va à l'opposé. Les deux doivent finir sur leurs marques."; }
}
