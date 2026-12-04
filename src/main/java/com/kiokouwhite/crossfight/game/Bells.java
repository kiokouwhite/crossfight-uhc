package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.Poem;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Le poeme (inspire de Silent Hill), dans la reserve des enigmes des Echos : un poeme, et dessous sept cloches gravees.
 * On sonne quatre cloches (un clic chacune) ; le chant n'est juge qu'une fois les quatre sonnees (Poem). Faux : tout se
 * tait et on recommence.
 */
final class Bells extends PanelGame {

    private static final double BELL_V = -0.42, GAP = 0.64, SLOT_V = -1.1;
    /** La hauteur de chaque cloche (de gauche a droite) : une gamme mineure. */
    private static final float[] PITCH = {0.6f, 0.67f, 0.71f, 0.8f, 0.9f, 0.95f, 1.07f};

    final Poem poem;
    final List<TextDisplay[]> bells = new ArrayList<>();
    final TextDisplay[] slots = new TextDisplay[Poem.RUNG], marks = new TextDisplay[Poem.RUNG];
    final List<Integer> rung = new ArrayList<>();
    final int[] glow = new int[Poem.SHOWN];
    TextDisplay status;
    int hover = -1, judge = -1, silence = -1;

    Bells(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 5.0, 3.7, theme, solved);
        poem = Poem.generate(r);
        build();
        draw();
    }

    double bu(int k) { return (k - (Poem.SHOWN - 1) / 2.0) * GAP; }

    void build() {
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Sonne les cloches dans l'ordre du poème", 0.6f);
        plate(0, 0.7, 4.6, 1.02);
        for (int i = 0; i < poem.lines.size(); i++) label(0, 1.02 - i * 0.175, (i == 0 ? "<gray><i>" : "<white>") + poem.lines.get(i), 0.52f);
        for (int k = 0; k < Poem.SHOWN; k++) {
            double u = bu(k), v = BELL_V;
            Poem.Bell b = Poem.BELLS.get(poem.keys.get(k));
            bells.add(new TextDisplay[]{
                    rect(u, v + 0.21, 0.07, 0.05, 0.02, wire),
                    rect(u, v + 0.12, 0.2, 0.13, 0.02, wire),
                    rect(u, v - 0.01, 0.3, 0.15, 0.02, wire),
                    rect(u, v - 0.12, 0.38, 0.08, 0.02, wire),
                    rect(u, v - 0.19, 0.07, 0.06, 0.015, dark)});
            label(u, v - 0.1, "<white>" + b.sign(), 0.8f);
            label(u, v - 0.44, "<gray>" + b.name(), 0.42f);
        }
        for (int k = 0; k < Poem.RUNG; k++) {
            double u = (k - (Poem.RUNG - 1) / 2.0) * 0.44;
            slots[k] = tile(u, SLOT_V, 0.36, 0.36, 0.02, onWindow());
            marks[k] = label(u, SLOT_V - 0.11, "", 0.75f);
        }
        status = label(0, -1.44, "", 0.5f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: sonner une cloche   <yellow>Accroupi <gray>: fermer", 0.6f);
        boxes();
    }

    void draw() {
        for (int k = 0; k < Poem.SHOWN; k++) {
            org.bukkit.Color c = glow[k] > 0 ? gold : k == hover && judge < 0 && silence < 0 ? pointed : wire;
            for (int i = 0; i < 4; i++) paint(bells.get(k)[i], c);
        }
        for (int k = 0; k < Poem.RUNG; k++) {
            say(marks[k], k < rung.size() ? "<white>" + Poem.BELLS.get(rung.get(k)).sign() : "");
            paint(slots[k], silence >= 0 ? bad : k < rung.size() ? faded : onWindow());
        }
    }

    int bellAt() {
        if (!aimed || Math.abs(cv - BELL_V) > 0.3) return -1;
        for (int k = 0; k < Poem.SHOWN; k++) if (Math.abs(cu - bu(k)) < 0.27) return k;
        return -1;
    }

    @Override void onClick() {
        int k = bellAt();
        if (k < 0 || judge >= 0 || silence >= 0) return;
        rung.add(poem.keys.get(k));
        glow[k] = 8;
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, PITCH[k]);
        player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 0.35f, PITCH[k] * 0.9f);
        say(status, "");
        if (rung.size() == Poem.RUNG) judge = 12;
        draw();
    }

    @Override void onTick() {
        boolean redraw = false;
        int over = bellAt();
        if (over != hover) { hover = over; redraw = true; }
        for (int k = 0; k < glow.length; k++) if (glow[k] > 0 && --glow[k] == 0) redraw = true;
        if (judge >= 0 && --judge < 0) {
            if (poem.right(rung)) {
                for (TextDisplay s : slots) paint(s, good);
                say(status, "<green>La brume se lève.");
                win(Sound.BLOCK_BELL_RESONATE);
                return;
            }
            say(status, "<red>Le chant est faux. Tout se tait...");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
            player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, 0.6f, 0.5f);
            silence = 30;
            redraw = true;
        }
        if (silence >= 0 && --silence < 0) {
            rung.clear();
            say(status, "");
            redraw = true;
        }
        if (redraw) draw();
    }

    @Override String hint() { return "<aqua>Lis le poème, puis sonne quatre cloches dans le bon ordre (clic sur une cloche)."; }
}
