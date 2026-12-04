package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.ToyLevel;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Les jouets (inspire de Mario vs. Donkey Kong), dans la reserve des enigmes des Echos : un niveau vu de cote, un jouet
 * remontable et une porte. Le jouet avance seul (ToyLevel) ; on pose des blocs, en nombre compte, dans les cases
 * marquees (un clic pose, un autre reprend), puis on le lance (le bouton, ou F). S'il se casse ou tourne en rond, il
 * revient a son depart et les blocs restent : on corrige et on relance.
 */
final class Toys extends PanelGame {

    private static final int W = ToyLevel.W, H = ToyLevel.H;
    private static final double CELL = 0.36, LEFT = -2.3, TOP = 1.12;
    private static final double BUTTON_U = 1.62, BUTTON_V = -0.3, BUTTON_W = 1.3, BUTTON_H = 0.42;

    /** Une piece du jouet : son decalage depuis le milieu de ses pieds (du vers l'avant), sa taille. */
    private record Part(TextDisplay d, double du, double dv, double b) { }

    final ToyLevel level;
    final BitSet blocks = new BitSet();
    final Map<Integer, TextDisplay> slots = new HashMap<>();
    final List<Part> toy = new ArrayList<>();
    TextDisplay button, stock, status, door;
    List<ToyLevel.Step> steps;
    ToyLevel.Outcome outcome;
    int stepAt, wait, pos, dir, hover = -1, rest = -1;
    boolean overButton;

    Toys(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 5.0, 3.7, theme, solved);
        level = ToyLevel.generate(r);
        pos = level.start;
        dir = level.dir;
        build();
        draw();
    }

    double xu(int c) { return LEFT + (ToyLevel.x(c) + 0.5) * CELL; }
    double yv(int c) { return TOP - (ToyLevel.y(c) + 0.5) * CELL; }

    /** Une case de poutre (les rangees impaires) : une poutre n'occupe que le haut de sa case. */
    private static boolean beam(int c) { return ToyLevel.y(c) % 2 == 1; }

    void build() {
        backdrop();
        plate(LEFT + W * CELL / 2, TOP - H * CELL / 2, W * CELL + 0.08, H * CELL + 0.08);
        header(0, height / 2 - 0.42, "<aqua>Mène le jouet jusqu'à la porte", 0.6f);
        for (int c = 0; c < W * H; c++) {
            char g = level.grid[c];
            double u = xu(c), v = yv(c), floor = v - CELL / 2;
            if (g == ToyLevel.GIRDER) {
                if (beam(c)) rect(u, v + CELL / 4, CELL + 0.005, CELL / 2, 0.02, wire);
                else tile(u, v, CELL - 0.02, CELL - 0.02, 0.02, wire);
            } else if (g == ToyLevel.SPIKES) {
                rect(u, floor + 0.02, CELL - 0.04, 0.04, 0.02, bad);
                for (int k = -1; k <= 1; k++) rect(u + k * 0.1, floor + 0.09, 0.05, 0.12, 0.02, bad);
            } else if (g == ToyLevel.DOOR) {
                door = rect(u, floor + 0.17, 0.24, 0.34, 0.02, good);
                rect(u + 0.06, floor + 0.15, 0.035, 0.035, 0.025, dark);
            }
        }
        for (int c : level.slots) {
            slots.put(c, beam(c) ? rect(xu(c), yv(c) + CELL / 4, CELL - 0.03, CELL / 2 - 0.02, 0.025, NONE)
                    : rect(xu(c), yv(c), CELL - 0.05, CELL - 0.05, 0.025, NONE));
        }
        // le jouet : un corps, un oeil devant, la clef du remontoir dans le dos
        toy.add(new Part(rect(0, 0, 0.22, 0.17, 0.04, accent), 0, 0.095, 0.17));
        toy.add(new Part(rect(0, 0, 0.18, 0.05, 0.045, accent2), 0, 0.03, 0.05));
        toy.add(new Part(rect(0, 0, 0.045, 0.045, 0.045, dark), 0.06, 0.12, 0.045));
        toy.add(new Part(rect(0, 0, 0.07, 0.03, 0.04, accent2), -0.14, 0.11, 0.03));
        toy.add(new Part(rect(0, 0, 0.03, 0.13, 0.04, accent2), -0.18, 0.11, 0.13));
        for (Part p : toy) p.d().setTeleportDuration(3);
        button = tile(BUTTON_U, BUTTON_V, BUTTON_W, BUTTON_H, 0.02, accent);
        TextDisplay go = label(BUTTON_U, BUTTON_V - 0.07, hex(dark) + "Lancer le jouet", 0.55f);
        go.setShadowed(false);
        label(BUTTON_U, 0.85, "<gray>Blocs à poser", 0.5f);
        stock = label(BUTTON_U, 0.45, "", 0.9f);
        status = label(BUTTON_U, -0.95, "", 0.5f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: poser / reprendre   <yellow>F <gray>: lancer   <yellow>Accroupi <gray>: fermer", 0.55f);
        boxes();
        place(false);
    }

    /** Pose le jouet sur sa case (ou plus bas, s'il est tombe hors du niveau). */
    void place(boolean gone) {
        double u = xu(pos), feet = yv(pos) - CELL / 2 - (gone ? CELL * 1.4 : 0);
        for (Part p : toy) move(p.d(), u + p.du() * dir, feet + p.dv(), p.b(), 0.04);
    }

    int left() { return level.stock - blocks.cardinality(); }

    void draw() {
        for (Map.Entry<Integer, TextDisplay> e : slots.entrySet()) {
            int c = e.getKey();
            paint(e.getValue(), blocks.get(c) ? gold : over(pointed, c == hover && steps == null ? 0.8 : 0.35));
        }
        paint(button, steps != null ? faded : overButton ? pointed : accent);
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < level.stock; k++) s.append(k < left() ? "<gold>■ " : "<gray>□ ");
        say(stock, s.toString().trim());
    }

    int slotAt() {
        if (!aimed) return -1;
        int x = (int) Math.floor((cu - LEFT) / CELL), y = (int) Math.floor((TOP - cv) / CELL);
        if (x < 0 || x >= W || y < 0 || y >= H) return -1;
        int c = y * W + x;
        return slots.containsKey(c) ? c : -1;
    }

    boolean onButton() {
        return aimed && Math.abs(cu - BUTTON_U) < BUTTON_W / 2 && Math.abs(cv - BUTTON_V) < BUTTON_H / 2;
    }

    /** Le jouet revient a son depart (les blocs restent). */
    void home() {
        steps = null;
        rest = -1;
        pos = level.start;
        dir = level.dir;
        place(false);
    }

    void launch() {
        if (steps != null) return;
        ToyLevel.Run run = level.run(blocks);
        steps = run.steps();
        outcome = run.outcome();
        stepAt = 0;
        wait = 4;
        say(status, "");
        player.playSound(player.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1f, 1.6f);
        draw();
    }

    @Override void onClick() {
        if (onButton()) { launch(); return; }
        int c = slotAt();
        if (c < 0) return;
        if (steps != null) home();
        if (blocks.get(c)) {
            blocks.clear(c);
            player.playSound(player.getLocation(), Sound.BLOCK_WOOD_BREAK, 0.8f, 1.3f);
        } else if (left() > 0) {
            blocks.set(c);
            player.playSound(player.getLocation(), Sound.BLOCK_WOOD_PLACE, 1f, 1.1f);
        } else {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
            say(status, "<red>Plus de bloc : reprends-en un.");
        }
        draw();
    }

    @Override void onRotate() { launch(); }

    @Override void onTick() {
        int over = slotAt();
        boolean b = onButton();
        if (over != hover || b != overButton) { hover = over; overButton = b; draw(); }
        if (rest >= 0) { if (--rest < 0) { home(); draw(); } return; }
        if (steps == null || --wait > 0) return;
        if (stepAt < steps.size()) {
            ToyLevel.Step s = steps.get(stepAt++);
            if (s.cell() < 0) place(true);
            else {
                pos = s.cell();
                dir = s.dir();
                place(false);
            }
            player.playSound(player.getLocation(), s.fell() ? Sound.ENTITY_ITEM_FRAME_REMOVE_ITEM : Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, s.fell() ? 1.4f : 1.8f);
            wait = s.fell() ? 2 : 4;
            return;
        }
        switch (outcome) {
            case WIN -> {
                paint(door, Color.fromARGB(255, 255, 250, 210));
                say(status, "<green>La porte s'ouvre !");
                win(Sound.BLOCK_WOODEN_DOOR_OPEN);
            }
            case BROKEN -> {
                say(status, "<red>Le jouet s'est cassé.");
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
                rest = 25;
            }
            default -> {
                say(status, "<gold>Il tourne en rond...");
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.8f, 0.8f);
                rest = 25;
            }
        }
    }

    @Override String hint() { return "<aqua>Pose les blocs dans les cases marquées, puis lance le jouet (F) : il doit atteindre la porte."; }
}
