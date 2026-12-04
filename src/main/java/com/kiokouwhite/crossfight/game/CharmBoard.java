package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.enigme.Charms;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.util.Random;
import java.util.function.Consumer;

/**
 * Les charmes (inspire de Hollow Knight), dans la reserve des enigmes des Echos : sept charmes (Charms), des encoches,
 * et les signes qu'il faut reunir. Un clic porte un charme ou le retire ; on ne peut pas depasser ses encoches. L'enigme
 * est resolue quand les charmes portes donnent exactement les signes demandes.
 */
final class CharmBoard extends PanelGame {

    private static final double CARD_W = 0.66, CARD_H = 1.25, STEP = 0.71, CARD_V = -0.52, NOTCH_V = 0.42;
    /** La couleur de chaque signe : attaque, vie, ame. */
    private static final int[] SIGN_COLORS = {0xD8DCE4, 0xE5484D, 0x7FC8F0};

    final Charms charms;
    final TextDisplay[] cards = new TextDisplay[Charms.COUNT];
    final TextDisplay[] notches;
    TextDisplay have;
    int worn, hover = -1, flash;

    CharmBoard(CrossfightPlugin plugin, Player player, Location pillar, Random r, PuzzleTheme theme, Consumer<Player> solved) {
        super(plugin, player, pillar, 5.2, 3.6, theme, solved);
        charms = Charms.generate(r);
        notches = new TextDisplay[charms.notches];
        build();
        draw();
    }

    double cardU(int k) { return (k - (Charms.COUNT - 1) / 2.0) * STEP; }

    /** Des signes : "2⚔ 1◆", chacun dans sa couleur (un signe retire, en rouge). */
    static String signs(int[] amounts, boolean zeros) {
        StringBuilder b = new StringBuilder();
        for (int s = 0; s < Charms.SIGNS; s++) {
            if (amounts[s] == 0 && !zeros) continue;
            if (b.length() > 0) b.append("  ");
            b.append(amounts[s] < 0 ? "<red>" : hex(SIGN_COLORS[s])).append(amounts[s]).append(Charms.GLYPHS[s]);
        }
        return b.toString();
    }

    void build() {
        backdrop();
        header(0, height / 2 - 0.42, "<aqua>Porte les charmes qu'il faut", 0.6f);
        label(0, 0.98, "<gray>Il te faut exactement :  " + signs(charms.target, true), 0.62f);
        have = label(0, 0.72, "", 0.55f);
        double first = -(charms.notches - 1) / 2.0 * 0.3 + 0.45;
        label(first - 0.62, NOTCH_V - 0.06, "<gray>Encoches", 0.5f);
        for (int k = 0; k < charms.notches; k++) notches[k] = bar(first + k * 0.3, NOTCH_V, 0.15, 0.15, 45, 0.02, onWindow());
        for (int k = 0; k < Charms.COUNT; k++) {
            Charms.Charm c = charms.charms.get(k);
            double u = cardU(k), v = CARD_V;
            cards[k] = tile(u, v, CARD_W, CARD_H, 0.02, empty);
            // l'embleme du charme, de la couleur de son signe le plus fort
            int main = 0;
            for (int s = 1; s < Charms.SIGNS; s++) if (c.gives()[s] > c.gives()[main]) main = s;
            bar(u, v + 0.38, 0.22, 0.22, 45, 0.03, Color.fromARGB(0xFF000000 | SIGN_COLORS[main]));
            bar(u, v + 0.38, 0.1, 0.1, 45, 0.035, dark);
            label(u, v - 0.02, "<white>" + wrap(c.name(), 9), 0.4f);
            for (int i = 0; i < c.cost(); i++) bar(u + (i - (c.cost() - 1) / 2.0) * 0.12, v - 0.17, 0.07, 0.07, 45, 0.03, gold);
            label(u, v - 0.5, signs(c.gives(), false), 0.5f);
        }
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: porter / retirer un charme   <yellow>Accroupi <gray>: fermer", 0.6f);
        boxes();
    }

    void draw() {
        int used = charms.cost(worn);
        for (int k = 0; k < charms.notches; k++) paint(notches[k], flash > 0 ? bad : k < used ? gold : onWindow());
        for (int k = 0; k < Charms.COUNT; k++) paint(cards[k], (worn >> k & 1) != 0 ? carried : k == hover ? pointed : empty);
        int[] t = charms.totals(worn);
        StringBuilder b = new StringBuilder("<gray>Tes charmes donnent :  ");
        for (int s = 0; s < Charms.SIGNS; s++) b.append(t[s] == charms.target[s] ? "<green>" : "<red>").append(t[s]).append(Charms.GLYPHS[s]).append("  ");
        say(have, b.toString().trim());
    }

    int cardAt() {
        if (!aimed || Math.abs(cv - CARD_V) > CARD_H / 2) return -1;
        for (int k = 0; k < Charms.COUNT; k++) if (Math.abs(cu - cardU(k)) < CARD_W / 2) return k;
        return -1;
    }

    @Override void onClick() {
        int k = cardAt();
        if (k < 0) return;
        int next = worn ^ 1 << k;
        if (charms.cost(next) > charms.notches) {
            flash = 10;
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.6f);
            draw();
            return;
        }
        worn = next;
        player.playSound(player.getLocation(), (worn >> k & 1) != 0 ? Sound.BLOCK_AMETHYST_BLOCK_PLACE : Sound.BLOCK_AMETHYST_BLOCK_HIT, 1f, 1.2f);
        draw();
        if (charms.solved(worn)) win(Sound.BLOCK_AMETHYST_BLOCK_RESONATE);
    }

    @Override void onTick() {
        int over = cardAt();
        boolean redraw = over != hover;
        hover = over;
        if (flash > 0 && --flash == 0) redraw = true;
        if (redraw) draw();
    }

    @Override String hint() { return "<aqua>Porte des charmes (clic) qui donnent exactement les signes demandés, sans dépasser tes encoches."; }
}
