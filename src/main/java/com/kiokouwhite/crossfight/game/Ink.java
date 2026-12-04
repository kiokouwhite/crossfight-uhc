package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.InkRoller;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Random;
import java.util.function.Consumer;

/**
 * La guerre d'encre (inspire de Splatoon), dans la reserve des enigmes des Echos : un sol couvert de l'encre adverse et
 * un rouleau (InkRoller). On clique dans une direction : le rouleau file jusqu'au mur en repeignant. Tout le sol doit
 * etre repeint avant d'avoir use ses coups ; sinon (ou avec F), tout redevient comme au debut.
 */
final class Ink extends PanelGame {

    private static final int W = InkRoller.W, H = InkRoller.H;
    private static final double CELL = 0.42, LEFT = -W * CELL / 2, TOP = 1.08;

    final InkRoller level;
    final BitSet painted = new BitSet();
    final TextDisplay[] cells = new TextDisplay[W * H];
    final ArrayDeque<Integer> path = new ArrayDeque<>();
    TextDisplay roller, core, count;
    int pos, moves, wash = -1;

    Ink(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 4.4, 3.5, theme, solved);
        level = InkRoller.generate(r);
        build();
        reset();
    }

    double xu(int c) { return LEFT + (c % W + 0.5) * CELL; }
    double yv(int c) { return TOP - (c / W + 0.5) * CELL; }

    void build() {
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Repeins tout le sol de ton encre", 0.6f);
        plate(0, TOP - H * CELL / 2, W * CELL + 0.08, H * CELL + 0.08);
        for (int c = 0; c < W * H; c++) cells[c] = tile(xu(c), yv(c), CELL - 0.03, CELL - 0.03, 0.02, level.wall[c] ? dark : bad);
        roller = rect(xu(level.start), yv(level.start), 0.26, 0.26, 0.04, gold);
        core = rect(xu(level.start), yv(level.start), 0.12, 0.12, 0.045, carried);
        roller.setTeleportDuration(1);
        core.setTeleportDuration(1);
        count = label(0, TOP - H * CELL - 0.3, "", 0.55f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: rouler   <yellow>F <gray>: recommencer   <yellow>Accroupi <gray>: fermer", 0.55f);
        boxes();
    }

    void reset() {
        path.clear();
        wash = -1;
        painted.clear();
        pos = level.start;
        painted.set(pos);
        moves = 0;
        place();
        draw();
    }

    void place() {
        move(roller, xu(pos), yv(pos), 0.26, 0.04);
        move(core, xu(pos), yv(pos), 0.12, 0.045);
    }

    void draw() {
        for (int c = 0; c < W * H; c++) if (!level.wall[c]) paint(cells[c], painted.get(c) ? accent : bad);
        int floor = level.floor();
        say(count, "<white>Coups : " + (moves >= level.limit ? "<red>" : "<yellow>") + moves + " / " + level.limit
                + "   <gray>Sol repeint : <white>" + painted.cardinality() + " / " + floor);
    }

    @Override void onClick() {
        if (!aimed || !path.isEmpty() || wash >= 0) return;
        double du = cu - xu(pos), dv = cv - yv(pos);
        if (Math.abs(du) < CELL / 2 && Math.abs(dv) < CELL / 2) return;
        int d = Math.abs(du) > Math.abs(dv) ? (du > 0 ? 1 : 3) : (dv > 0 ? 0 : 2);
        java.util.List<Integer> slide = level.slide(pos, d);
        if (slide.isEmpty()) {
            player.playSound(player.getLocation(), Sound.BLOCK_SLIME_BLOCK_HIT, 0.8f, 0.8f);
            return;
        }
        path.addAll(slide);
        moves++;
        player.playSound(player.getLocation(), Sound.ITEM_BUCKET_EMPTY, 0.8f, 1.4f);
    }

    @Override void onRotate() {
        if (!path.isEmpty()) return;
        player.playSound(player.getLocation(), Sound.ITEM_BUCKET_FILL, 0.8f, 1f);
        reset();
    }

    @Override void onTick() {
        if (wash >= 0) { if (--wash < 0) reset(); return; }
        if (path.isEmpty()) return;
        pos = path.poll();
        boolean fresh = !painted.get(pos);
        painted.set(pos);
        place();
        if (fresh) player.playSound(player.getLocation(), Sound.BLOCK_HONEY_BLOCK_STEP, 0.5f, 1.5f);
        draw();
        if (!path.isEmpty()) return;
        if (painted.cardinality() == level.floor()) { win(Sound.ENTITY_GENERIC_SPLASH); return; }
        if (moves >= level.limit) {
            say(count, "<red>Plus d'encre ! <gray>Tout s'efface...");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
            wash = 30;
        }
    }

    @Override String hint() { return "<aqua>Clique dans une direction : le rouleau file jusqu'au mur. Repeins tout le sol en " + level.limit + " coups."; }
}
