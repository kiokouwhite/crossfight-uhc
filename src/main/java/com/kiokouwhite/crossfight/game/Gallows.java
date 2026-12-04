package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.Hangman;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Le pendu (inspire d'Omori), dans la reserve des enigmes des Echos : une devinette, le mot cache, un clavier et la
 * potence (Hangman). Chaque lettre ratee ajoute un morceau au pendu ; au sixieme, le mot est montre et un autre est
 * tire.
 */
final class Gallows extends PanelGame {

    private static final double KEY = 0.31, KEY_STEP = 0.34, KEY_V1 = -0.62, KEY_V2 = -1.02;
    private static final double BOX_STEP = 0.31, WORD_U = 0.55, WORD_V = 0.2;
    private static final double POST_U = -1.95, BASE_V = -0.25;

    final Random random;
    Hangman game;
    final TextDisplay[] keys = new TextDisplay[26];
    final List<TextDisplay> letters = new ArrayList<>();
    final List<TextDisplay> body = new ArrayList<>();
    TextDisplay status;
    int hover = -1, next = -1;

    Gallows(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 5.2, 3.6, theme, solved);
        random = r;
        game = Hangman.draw(r, null);
        build();
        draw();
    }

    double keyU(int i) { return ((i % 13) - 6) * KEY_STEP; }
    double keyV(int i) { return i < 13 ? KEY_V1 : KEY_V2; }

    void build() {
        letters.clear();
        body.clear();
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Trouve le mot caché", 0.6f);
        label(0, 0.92, "<white>" + wrap("« " + game.clue + " »", 50), 0.58f);
        // la potence
        rect(POST_U, BASE_V, 0.8, 0.06, 0.02, wire);
        rect(POST_U - 0.25, BASE_V + 0.5, 0.06, 1.0, 0.02, wire);
        rect(POST_U + 0.02, BASE_V + 0.97, 0.6, 0.06, 0.02, wire);
        rect(POST_U + 0.28, BASE_V + 0.88, 0.025, 0.14, 0.02, wire);
        // le pendu, morceau par morceau : la tete, le corps, les bras, les jambes
        double x = POST_U + 0.28, neck = BASE_V + 0.7;
        body.add(rect(x, neck + 0.04, 0.12, 0.12, 0.03, NONE));
        body.add(rect(x, neck - 0.13, 0.04, 0.22, 0.03, NONE));
        body.add(bar(x - 0.07, neck - 0.1, 0.035, 0.17, -40, 0.03, NONE));
        body.add(bar(x + 0.07, neck - 0.1, 0.035, 0.17, 40, 0.03, NONE));
        body.add(bar(x - 0.06, neck - 0.32, 0.035, 0.19, -25, 0.03, NONE));
        body.add(bar(x + 0.06, neck - 0.32, 0.035, 0.19, 25, 0.03, NONE));
        // le mot
        int n = game.word.length();
        for (int i = 0; i < n; i++) {
            double u = WORD_U + (i - (n - 1) / 2.0) * BOX_STEP;
            tile(u, WORD_V, 0.26, 0.34, 0.02, onWindow());
            rect(u, WORD_V - 0.13, 0.18, 0.025, 0.025, wire);
            letters.add(label(u, WORD_V - 0.1, "", 0.75f));
        }
        for (int i = 0; i < 26; i++) {
            keys[i] = tile(keyU(i), keyV(i), KEY, KEY + 0.04, 0.02, empty);
            label(keyU(i), keyV(i) - 0.09, "<white>" + (char) ('A' + i), 0.6f);
        }
        status = label(WORD_U, -0.25, "", 0.5f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: essayer une lettre   <yellow>Accroupi <gray>: fermer", 0.6f);
        boxes();
    }

    void draw() {
        for (int i = 0; i < 26; i++) {
            char c = (char) ('A' + i);
            boolean tried = game.tried.contains(c);
            paint(keys[i], !tried ? (i == hover && next < 0 ? pointed : empty) : game.word.indexOf(c) >= 0 ? good : faded);
        }
        boolean shown = game.lost();
        for (int i = 0; i < game.word.length(); i++) {
            char c = game.word.charAt(i);
            say(letters.get(i), game.tried.contains(c) ? "<white>" + c : shown ? "<red>" + c : "");
        }
        for (int k = 0; k < body.size(); k++) paint(body.get(k), k < game.misses ? bad : NONE);
        say(status, game.misses == 0 ? "" : "<gray>Erreurs : <red>" + game.misses + " <gray>/ " + Hangman.MISSES);
    }

    int keyAt() {
        if (!aimed) return -1;
        for (int i = 0; i < 26; i++) if (Math.abs(cu - keyU(i)) < KEY / 2 && Math.abs(cv - keyV(i)) < (KEY + 0.04) / 2) return i;
        return -1;
    }

    @Override void onClick() {
        int i = keyAt();
        if (i < 0 || next >= 0) return;
        char c = (char) ('A' + i);
        if (game.tried.contains(c)) return;
        boolean in = game.guess(c);
        player.playSound(player.getLocation(), in ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, in ? 1.5f : 0.7f);
        draw();
        if (game.solved()) { win(Sound.BLOCK_NOTE_BLOCK_CHIME); return; }
        if (game.lost()) {
            say(status, "<red>Perdu ! <gray>Un autre mot arrive...");
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT, 0.7f, 0.8f);
            next = 50;
        }
    }

    @Override void onTick() {
        if (next >= 0) {
            if (--next < 0) {
                game = Hangman.draw(random, game.word);
                hover = -1;
                wipe();
                build();
                draw();
            }
            return;
        }
        int over = keyAt();
        if (over != hover) { hover = over; draw(); }
    }

    @Override String hint() { return "<aqua>Lis la devinette et clique les lettres du mot. Six erreurs, et c'est un autre mot."; }
}
