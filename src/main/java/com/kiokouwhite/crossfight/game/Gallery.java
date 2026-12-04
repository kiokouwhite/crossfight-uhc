package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.Liars;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.Random;
import java.util.function.Consumer;

/**
 * Les menteurs (inspire d'Ib), dans la reserve des enigmes des Echos : cinq tableaux encadres de couleur, et ce que dit
 * chacun (Liars). On sait combien mentent. On clique le tableau qui cache la cle ; un mauvais choix et la galerie change.
 */
final class Gallery extends PanelGame {

    private static final double STEP = 1.0, FRAME_W = 0.82, FRAME_H = 0.92, FRAME_V = 0.33, LINE = 0.105;

    final Random random;
    Liars liars;
    final TextDisplay[] frames = new TextDisplay[Liars.N];
    int hover = -1, picked = -1, change = -1;

    Gallery(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 5.2, 3.6, theme, solved);
        random = r;
        liars = Liars.generate(r);
        build();
        draw();
    }

    double fu(int i) { return (i - (Liars.N - 1) / 2.0) * STEP; }

    private static Color rgb(int c) { return Color.fromARGB(0xFF000000 | c); }

    /** Cette couleur assombrie (la silhouette dans le tableau). */
    private static Color shade(int c, double k) {
        return Color.fromARGB(255, (int) ((c >> 16 & 255) * k), (int) ((c >> 8 & 255) * k), (int) ((c & 255) * k));
    }

    void build() {
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Derrière quel tableau est la clé ?", 0.6f);
        label(0, 0.98, "<gray>Les tableaux disent : <white>« " + liars.rule() + " »", 0.58f);
        for (int i = 0; i < Liars.N; i++) {
            double u = fu(i);
            int color = Liars.COLORS[i];
            frames[i] = rect(u, FRAME_V, FRAME_W, FRAME_H, 0.02, rgb(color));
            tile(u, FRAME_V, FRAME_W - 0.16, FRAME_H - 0.16, 0.025, empty);
            rect(u, FRAME_V + 0.1, 0.2, 0.22, 0.03, shade(color, 0.45));
            rect(u, FRAME_V - 0.19, 0.42, 0.2, 0.03, shade(color, 0.45));
            String name = Liars.NAMES[i].substring(3);
            label(u, FRAME_V - FRAME_H / 2 - 0.17, hex(color) + name, 0.45f);
            String said = wrap(liars.sayings.get(i).text(), 15);
            int lines = said.split("\n").length;
            label(u, -0.42 - lines * LINE, "<white>" + said, 0.42f);
        }
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: regarder derrière un tableau   <yellow>Accroupi <gray>: fermer", 0.6f);
        boxes();
    }

    void draw() {
        for (int i = 0; i < Liars.N; i++) {
            Color c = rgb(Liars.COLORS[i]);
            if (i == picked) c = i == liars.key ? good : bad;
            else if (i == hover && picked < 0) c = pointed;
            frames[i].setBackgroundColor(c);
        }
    }

    int frameAt() {
        if (!aimed || Math.abs(cv - FRAME_V) > FRAME_H / 2) return -1;
        for (int i = 0; i < Liars.N; i++) if (Math.abs(cu - fu(i)) < FRAME_W / 2) return i;
        return -1;
    }

    @Override void onClick() {
        int i = frameAt();
        if (i < 0 || picked >= 0) return;
        picked = i;
        draw();
        if (i == liars.key) {
            win(Sound.BLOCK_CHEST_OPEN);
            return;
        }
        player.playSound(player.getLocation(), Sound.BLOCK_WOOD_HIT, 1f, 0.7f);
        Msg.actionBar(player, "<red>Rien derrière ce tableau. <gray>Les tableaux se mettent à murmurer autre chose...");
        change = 35;
    }

    @Override void onTick() {
        if (change >= 0 && --change < 0) {
            liars = Liars.generate(random);
            picked = -1;
            hover = -1;
            wipe();
            build();
            draw();
            return;
        }
        int over = frameAt();
        if (over != hover) { hover = over; draw(); }
    }

    @Override String hint() { return "<aqua>Certains tableaux mentent (ils ne disent que du faux), les autres disent vrai. Clique celui qui cache la clé."; }
}
