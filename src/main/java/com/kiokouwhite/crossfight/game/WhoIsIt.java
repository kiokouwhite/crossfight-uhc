package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.Faces;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.Random;
import java.util.function.Consumer;

/**
 * Qui est-ce ? (inspire des petits avatars a composer soi-meme), dans la reserve des enigmes des Echos : un temoignage
 * et douze visages faits de quelques traits (Faces). On clique le visage que decrit le temoignage. Un mauvais choix et
 * tout change. Chaque visage a sa couleur de peau, tiree au hasard : elle n'est jamais un indice.
 */
final class WhoIsIt extends PanelGame {

    private static final int COLS = 6;
    private static final double CARD_W = 0.7, CARD_H = 0.82, STEP = 0.8;
    private static final double[] ROW_V = {-0.05, -0.95};
    private static final int[] SKINS = {0xF5D6B8, 0xE8B98F, 0xC98E62, 0x9A6440, 0x6B4429};
    private static final int[] HAIR = {0x1C1A1D, 0x6A4024, 0xE6C35C, 0xC4521F};
    private static final int[] CAPS = {0x2E5FB8, 0x3C8A3E, 0xB83A3A, 0x6A4AA8};

    final Random random;
    Faces faces;
    final TextDisplay[] cards = new TextDisplay[Faces.COUNT];
    int hover = -1, picked = -1, change = -1;

    WhoIsIt(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 5.2, 3.6, theme, solved);
        random = r;
        faces = Faces.generate(r);
        build();
        draw();
    }

    double fu(int i) { return (i % COLS - (COLS - 1) / 2.0) * STEP; }
    double fv(int i) { return ROW_V[i / COLS]; }

    void build() {
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Qui est-ce ?", 0.6f);
        plate(0, 0.8, 4.9, 0.7);
        label(0, 0.95, "<gray>Le témoin se souvient :", 0.5f);
        for (int k = 0; k < faces.clues.size(); k++) {
            double u = k % 2 == 0 ? -1.25 : 1.25, v = k < 2 ? 0.72 : 0.52;
            if (faces.clues.size() == 3 && k == 2) u = 0;
            label(u, v, "<white>• " + faces.clues.get(k).text(), 0.52f);
        }
        for (int i = 0; i < Faces.COUNT; i++) {
            cards[i] = tile(fu(i), fv(i), CARD_W, CARD_H, 0.02, empty);
            face(fu(i), fv(i), faces.faces.get(i));
        }
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: désigner ce visage   <yellow>Accroupi <gray>: fermer", 0.6f);
        boxes();
    }

    private static Color rgb(int c) { return Color.fromARGB(0xFF000000 | c); }

    /** Un visage, son milieu en (u, v). */
    void face(double u, double v, Faces.Face f) {
        Color skin = rgb(SKINS[random.nextInt(SKINS.length)]), hair = rgb(HAIR[f.hair()]);
        rect(u, v - 0.04, 0.36, 0.4, 0.03, skin);
        rect(u, v + 0.17, 0.42, 0.12, 0.035, hair);
        rect(u - 0.19, v + 0.06, 0.06, 0.18, 0.035, hair);
        rect(u + 0.19, v + 0.06, 0.06, 0.18, 0.035, hair);
        if (f.glasses()) {
            rect(u - 0.08, v + 0.02, 0.12, 0.1, 0.04, rgb(0xCFE6F5));
            rect(u + 0.08, v + 0.02, 0.12, 0.1, 0.04, rgb(0xCFE6F5));
            rect(u, v + 0.075, 0.3, 0.025, 0.045, rgb(0x2A2A33));
        }
        rect(u - 0.08, v + 0.02, 0.05, 0.06, 0.05, rgb(0x1E1E24));
        rect(u + 0.08, v + 0.02, 0.05, 0.06, 0.05, rgb(0x1E1E24));
        switch (f.hat()) {
            case Faces.CAP -> {
                Color cap = rgb(CAPS[random.nextInt(CAPS.length)]);
                rect(u, v + 0.26, 0.42, 0.12, 0.04, cap);
                rect(u + 0.2, v + 0.21, 0.2, 0.04, 0.045, cap);
            }
            case Faces.BOW -> {
                rect(u + 0.1, v + 0.25, 0.09, 0.09, 0.04, rgb(0xE8508A));
                rect(u + 0.22, v + 0.25, 0.09, 0.09, 0.04, rgb(0xE8508A));
                rect(u + 0.16, v + 0.25, 0.04, 0.05, 0.045, rgb(0xB02F64));
            }
            default -> { }
        }
        Color mouth = rgb(0x8A3B3B);
        switch (f.mouth()) {
            case Faces.SMILE -> {
                rect(u, v - 0.13, 0.12, 0.03, 0.045, mouth);
                rect(u - 0.07, v - 0.11, 0.03, 0.03, 0.045, mouth);
                rect(u + 0.07, v - 0.11, 0.03, 0.03, 0.045, mouth);
            }
            case Faces.FLAT -> rect(u, v - 0.12, 0.12, 0.025, 0.045, mouth);
            default -> rect(u, v - 0.13, 0.07, 0.07, 0.045, rgb(0x5A1520));
        }
    }

    void draw() {
        for (int i = 0; i < Faces.COUNT; i++) {
            Color c = i == picked ? (i == faces.answer ? good : bad) : i == hover && picked < 0 ? pointed : empty;
            paint(cards[i], c);
        }
    }

    int cardAt() {
        if (!aimed) return -1;
        for (int i = 0; i < Faces.COUNT; i++) if (Math.abs(cu - fu(i)) < CARD_W / 2 && Math.abs(cv - fv(i)) < CARD_H / 2) return i;
        return -1;
    }

    @Override void onClick() {
        int i = cardAt();
        if (i < 0 || picked >= 0) return;
        picked = i;
        draw();
        if (i == faces.answer) {
            win(Sound.BLOCK_NOTE_BLOCK_CHIME);
            return;
        }
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.2f);
        Msg.actionBar(player, "<red>Ce n'est pas cette personne. <gray>Le témoin s'embrouille : tout change.");
        change = 30;
    }

    @Override void onTick() {
        if (change >= 0 && --change < 0) {
            faces = Faces.generate(random);
            picked = -1;
            hover = -1;
            wipe();
            build();
            draw();
            return;
        }
        int over = cardAt();
        if (over != hover) { hover = over; draw(); }
    }

    @Override String hint() { return "<aqua>Lis le témoignage, puis clique le seul visage qui lui correspond."; }
}
