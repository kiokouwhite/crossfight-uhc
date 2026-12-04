package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.DollPush;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.Random;
import java.util.function.Consumer;

/**
 * Les poupees (inspire de Mad Father), dans la reserve des enigmes des Echos : une chambre vue de haut, une fille, deux
 * poupees et deux chaises (DollPush). On clique vers ou marcher ; la fille pousse une poupee en marchant contre elle.
 * Les deux poupees doivent etre assises. F : tout remettre en place.
 */
final class Dolls extends PanelGame {

    private static final int W = DollPush.W, H = DollPush.H;
    private static final double CELL = 0.44, LEFT = -W * CELL / 2, TOP = 1.02;

    final DollPush room;
    int[] state;
    TextDisplay girlBody, girlHead, count;
    final TextDisplay[][] dolls = new TextDisplay[2][2];
    int steps;

    Dolls(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 4.4, 3.5, theme, solved);
        room = DollPush.generate(r);
        state = room.start();
        build();
        draw();
    }

    double xu(int c) { return LEFT + (c % W + 0.5) * CELL; }
    double yv(int c) { return TOP - (c / W + 0.5) * CELL; }

    void build() {
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Assieds les deux poupées sur les chaises", 0.6f);
        plate(0, TOP - H * CELL / 2, W * CELL + 0.06, H * CELL + 0.06);
        for (int c = 0; c < W * H; c++) tile(xu(c), yv(c), CELL - 0.03, CELL - 0.03, 0.02, room.wall[c] ? solid() : empty);
        // les chaises, dans la couleur de la reussite (une poupee assise prend la meme, plus vive) : pas celle des murs
        Color chair = over(good, 0.45);
        for (int c : room.chairs) {
            rect(xu(c), yv(c) + 0.11, 0.3, 0.07, 0.025, chair);
            rect(xu(c), yv(c) - 0.03, 0.3, 0.16, 0.025, chair);
            rect(xu(c), yv(c) - 0.03, 0.2, 0.08, 0.03, over(good, 0.8));
        }
        for (int k = 0; k < 2; k++) {
            int c = state[k + 1];
            dolls[k][0] = rect(xu(c), yv(c) - 0.07, 0.24, 0.17, 0.04, accent2);
            dolls[k][1] = rect(xu(c), yv(c) + 0.08, 0.14, 0.14, 0.045, pointed);
        }
        girlBody = rect(xu(state[0]), yv(state[0]) - 0.07, 0.22, 0.17, 0.04, accent);
        girlHead = rect(xu(state[0]), yv(state[0]) + 0.08, 0.13, 0.13, 0.045, gold);
        for (TextDisplay d : new TextDisplay[]{girlBody, girlHead, dolls[0][0], dolls[0][1], dolls[1][0], dolls[1][1]}) d.setTeleportDuration(2);
        count = label(0, -1.35, "", 0.5f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: marcher   <yellow>F <gray>: recommencer   <yellow>Accroupi <gray>: fermer", 0.55f);
        boxes();
    }

    void place() {
        move(girlBody, xu(state[0]), yv(state[0]) - 0.07, 0.17, 0.04);
        move(girlHead, xu(state[0]), yv(state[0]) + 0.08, 0.13, 0.045);
        for (int k = 0; k < 2; k++) {
            int c = state[k + 1];
            move(dolls[k][0], xu(c), yv(c) - 0.07, 0.17, 0.04);
            move(dolls[k][1], xu(c), yv(c) + 0.08, 0.14, 0.045);
        }
    }

    void draw() {
        for (int k = 0; k < 2; k++) {
            boolean seated = state[k + 1] == room.chairs[0] || state[k + 1] == room.chairs[1];
            paint(dolls[k][0], seated ? good : accent2);
        }
        say(count, "<gray>Pas : <white>" + steps);
    }

    @Override void onClick() {
        if (!aimed) return;
        double du = cu - xu(state[0]), dv = cv - yv(state[0]);
        if (Math.abs(du) < CELL / 2 && Math.abs(dv) < CELL / 2) return;
        int d = Math.abs(du) > Math.abs(dv) ? (du > 0 ? 1 : 3) : (dv > 0 ? 0 : 2);
        int[] next = room.step(state, d);
        if (next == null) {
            player.playSound(player.getLocation(), Sound.BLOCK_WOOD_HIT, 0.7f, 0.8f);
            return;
        }
        boolean pushed = next[1] != state[1] || next[2] != state[2];
        state = next;
        steps++;
        place();
        player.playSound(player.getLocation(), pushed ? Sound.BLOCK_WOOL_PLACE : Sound.BLOCK_WOOD_STEP, 0.8f, pushed ? 0.8f : 1.2f);
        draw();
        if (room.seated(state)) win(Sound.BLOCK_NOTE_BLOCK_CHIME);
    }

    @Override void onRotate() {
        state = room.start();
        steps = 0;
        place();
        player.playSound(player.getLocation(), Sound.BLOCK_WOOL_BREAK, 0.8f, 1f);
        draw();
    }

    @Override void onTick() { }

    @Override String hint() { return "<aqua>Clique vers où marcher : la fille pousse les poupées. Assieds-les toutes les deux. F : tout remettre en place."; }
}
