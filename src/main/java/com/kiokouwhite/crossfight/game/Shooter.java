package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;
import java.util.function.IntSupplier;

/**
 * Le jeu de tir d'Anna : la recompense de Sun-Speckled Terrace. Un jeu de tir vu de dessus, qui defile de bas en haut,
 * dans le gout des jeux MS-DOS : ecran noir, les seize couleurs de l'EGA, des vaisseaux faits de gros carres, des bips.
 * Le vaisseau du joueur, en bas, suit le viseur et tire tout seul ; les vaisseaux ennemis descendent par vagues, de
 * plus en plus serrees. Chaque vaisseau abattu donne de l'experience (1, 2 ou 5 points selon sa taille ; doublee ou
 * divisee par deux par l'evenement des lieux). Les vaisseaux abattus a la suite font un combo, qui multiplie cette
 * experience : x2 a 5 vaisseaux, x3 a 10, x4 a 20, x5 a 35. Le combo retombe a zero si l'on est touche, ou apres
 * quatre secondes sans rien abattre. Trois vies ; la partie perdue, un clic en relance une. On y joue autant qu'on veut.
 */
final class Shooter extends PanelGame {

    /** Les couleurs de l'EGA dont le jeu se sert. */
    private static final Color BLACK = Color.fromARGB(255, 0, 0, 0), GRAY = Color.fromARGB(255, 170, 170, 170), DARK = Color.fromARGB(255, 85, 85, 85),
            WHITE = Color.fromARGB(255, 255, 255, 255), CYAN = Color.fromARGB(255, 85, 255, 255), BLUE = Color.fromARGB(255, 85, 85, 255),
            GREEN = Color.fromARGB(255, 85, 255, 85), MAGENTA = Color.fromARGB(255, 255, 85, 255), RED = Color.fromARGB(255, 255, 85, 85),
            YELLOW = Color.fromARGB(255, 255, 255, 85), BROWN = Color.fromARGB(255, 170, 85, 0), DEEP = Color.fromARGB(255, 170, 0, 0);

    /** Le terrain, en blocs depuis le milieu du tableau. */
    private static final double LEFT = -1.65, RIGHT = 1.65, TOP = 1.3, FLOOR = -1.5, SHIP_V = -1.25;
    /** Le combo : a partir de combien de vaisseaux abattus a la suite l'experience est multipliee par 2, 3, 4, 5 ; et combien de ticks il tient sans rien abattre. */
    private static final int[] COMBO_AT = {5, 10, 20, 35};
    private static final int COMBO_TICKS = 80;
    private static final int STARS = 14, SHOTS = 10, FOES = 10, BOLTS = 6, BLASTS = 4, LIVES = 3;
    /** Par sorte d'ennemi (chasseur, zigzag, croiseur) : largeur, hauteur, vies, experience, vitesse de descente. */
    private static final double[] FOE_W = {0.2, 0.24, 0.42}, FOE_H = {0.16, 0.16, 0.26}, FOE_SPEED = {0.024, 0.018, 0.009};
    private static final int[] FOE_HP = {1, 2, 5}, FOE_EXP = {1, 2, 5};
    private static final Color[] FOE_BODY = {GREEN, MAGENTA, BROWN}, FOE_WING = {DARK, BLUE, YELLOW}, FOE_EYE = {RED, WHITE, RED};

    final Random random;
    final IntSupplier mood;
    final TextDisplay[] stars = new TextDisplay[STARS], shots = new TextDisplay[SHOTS], bolts = new TextDisplay[BOLTS], blasts = new TextDisplay[BLASTS];
    final double[] starU = new double[STARS], starV = new double[STARS], shotU = new double[SHOTS], shotV = new double[SHOTS];
    final double[] boltU = new double[BOLTS], boltV = new double[BOLTS], blastU = new double[BLASTS], blastV = new double[BLASTS];
    final boolean[] shotOn = new boolean[SHOTS], boltOn = new boolean[BOLTS];
    final int[] blastAge = new int[BLASTS];
    /** Chaque ennemi : sa coque, ses ailes, son oeil. */
    final TextDisplay[][] foes = new TextDisplay[FOES][3];
    final double[] foeU = new double[FOES], foeV = new double[FOES], foeFrom = new double[FOES];
    final int[] foeKind = new int[FOES], foeHp = new int[FOES], foeAge = new int[FOES];
    final boolean[] foeOn = new boolean[FOES];
    /** Le vaisseau du joueur : sa coque, ses ailes, sa verriere, sa flamme. */
    TextDisplay hull, wings, glass, flame, scoreText, livesText, expText, banner, again, comboText, comboBar;
    double shipU;
    int age, score, earned, lives = LIVES, kills, safe, nextFoe = 30, combo, comboLeft;
    boolean over;

    Shooter(CrossfightPlugin plugin, Player player, Location pillar, Random random, IntSupplier mood) {
        super(plugin, player, pillar, 3.6, 3.7, who -> { });
        this.random = random;
        this.mood = mood;
        this.hand = false;
        build();
    }

    /** Un texte dans la police du jeu (celle qui ressemble le plus a un ecran MS-DOS), sans ombre, centre en (u, v). */
    private TextDisplay text(double u, double v, String mini, float scale) {
        TextDisplay d = centre.getWorld().spawn(spot(u, v, 0.05), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(1f);
            t.setLineWidth(400);
            t.text(Msg.mm(mini));
            t.setBackgroundColor(NONE);
            t.setShadowed(false);
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, 1), new Quaternionf()));
        });
        player.showEntity(plugin, d);
        all.add(d);
        return d;
    }

    private TextDisplay sprite(double a, double b, double depth, Color color) {
        TextDisplay d = rect(0, 0, a, b, depth, color);
        d.setTeleportDuration(1);
        return d;
    }

    /** Pose un rectangle de hauteur b par son milieu. */
    private void move(TextDisplay d, double u, double v, double b, double depth) {
        d.teleport(spot(u, v - b / 2, depth));
    }

    void build() {
        // l'ecran : un cadre gris, le noir dedans
        rect(0, 0, width, height, 0, GRAY);
        rect(0, 0, width - 0.1, height - 0.1, 0.004, BLACK);
        rect(0, TOP + 0.08, width - 0.1, 0.02, 0.008, DARK);
        scoreText = text(-1.05, TOP + 0.14, "", 0.62f);
        livesText = text(0.2, TOP + 0.14, "", 0.62f);
        expText = text(1.15, TOP + 0.14, "", 0.62f);
        text(0, -height / 2 + 0.08, "<#aaaaaa>VISE <#555555>BOUGER   <#aaaaaa>TIR <#555555>AUTO   <#aaaaaa>ACCROUPI <#555555>QUITTER", 0.42f);
        for (int i = 0; i < STARS; i++) {
            starU[i] = LEFT + random.nextDouble() * (RIGHT - LEFT);
            starV[i] = FLOOR + random.nextDouble() * (TOP - FLOOR);
            stars[i] = sprite(0.03, 0.03, 0.01, i % 3 == 0 ? GRAY : DARK);
        }
        for (int k = 0; k < FOES; k++) {
            foes[k][1] = sprite(0.1, 0.1, 0.02, NONE);
            foes[k][0] = sprite(0.1, 0.1, 0.024, NONE);
            foes[k][2] = sprite(0.05, 0.05, 0.028, NONE);
        }
        for (int i = 0; i < BOLTS; i++) bolts[i] = sprite(0.06, 0.06, 0.032, NONE);
        for (int i = 0; i < SHOTS; i++) shots[i] = sprite(0.04, 0.13, 0.034, NONE);
        for (int i = 0; i < BLASTS; i++) blasts[i] = sprite(0.2, 0.2, 0.036, NONE);
        wings = sprite(0.36, 0.08, 0.04, CYAN);
        hull = sprite(0.12, 0.24, 0.044, WHITE);
        glass = sprite(0.06, 0.07, 0.048, BLUE);
        flame = sprite(0.06, 0.07, 0.04, YELLOW);
        comboText = text(0, TOP - 0.2, "", 0.6f);
        comboBar = rect(0, TOP - 0.24, 0.8, 0.025, 0.05, NONE);
        banner = text(0, 0.25, "", 1.4f);
        again = text(0, -0.15, "", 0.6f);
        boxes();
        hud();
    }

    void hud() {
        scoreText.text(Msg.mm("<#55ffff>SCORE <white>" + String.format("%06d", score)));
        livesText.text(Msg.mm("<#55ff55>" + "▲".repeat(Math.max(0, lives)) + "<#555555>" + "▲".repeat(Math.max(0, LIVES - lives))));
        expText.text(Msg.mm("<#ffff55>EXP <white>+" + earned));
    }

    /** Par combien le combo multiplie l'experience. */
    private int times() {
        int m = 1;
        for (int at : COMBO_AT) if (combo >= at) m++;
        return m;
    }

    private void comboHud() {
        if (combo < 2) { comboText.text(net.kyori.adventure.text.Component.empty()); paint(comboBar, NONE); return; }
        int m = times();
        comboText.text(Msg.mm((m >= 4 ? "<#ff5555>" : m >= 2 ? "<#ffff55>" : "<#ff55ff>") + "COMBO " + combo + (m > 1 ? "  <white>EXP x" + m : "")));
    }

    private void dropCombo() {
        if (combo >= COMBO_AT[0]) player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.6f, 0.6f);
        combo = 0;
        comboLeft = 0;
        comboHud();
    }

    private void beep(float pitch, float volume) {
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, volume, pitch);
    }

    /** Un clic : la partie perdue, il en relance une. */
    @Override void onClick() {
        if (!over) return;
        over = false;
        score = 0;
        kills = 0;
        combo = 0;
        comboLeft = 0;
        comboHud();
        lives = LIVES;
        safe = 30;
        nextFoe = 30;
        banner.text(net.kyori.adventure.text.Component.empty());
        again.text(net.kyori.adventure.text.Component.empty());
        paint(hull, WHITE);
        paint(wings, CYAN);
        paint(glass, BLUE);
        hud();
        beep(1.2f, 0.7f);
    }

    private void spawnFoe() {
        int level = kills / 12;
        for (int k = 0; k < FOES; k++) {
            if (foeOn[k]) continue;
            int roll = random.nextInt(100), kind = roll < Math.min(8 + level * 3, 22) ? 2 : roll < Math.min(30 + level * 6, 60) ? 1 : 0;
            foeOn[k] = true;
            foeKind[k] = kind;
            foeHp[k] = FOE_HP[kind];
            foeAge[k] = 0;
            foeFrom[k] = LEFT + FOE_W[kind] / 2 + 0.25 + random.nextDouble() * (RIGHT - LEFT - FOE_W[kind] - 0.5);
            foeU[k] = foeFrom[k];
            foeV[k] = TOP - FOE_H[kind] / 2;
            resize(foes[k][0], FOE_W[kind] * 0.55, FOE_H[kind]);
            resize(foes[k][1], FOE_W[kind], FOE_H[kind] * 0.45);
            paint(foes[k][0], FOE_BODY[kind]);
            paint(foes[k][1], FOE_WING[kind]);
            paint(foes[k][2], FOE_EYE[kind]);
            return;
        }
    }

    private void hideFoe(int k) {
        foeOn[k] = false;
        for (TextDisplay d : foes[k]) paint(d, NONE);
    }

    private void blast(double u, double v) {
        for (int i = 0; i < BLASTS; i++) if (blastAge[i] <= 0) { blastAge[i] = 6; blastU[i] = u; blastV[i] = v; return; }
    }

    /** Le vaisseau du joueur est touche : une vie de moins, et un moment d'invulnerabilite ; a zero, la partie est perdue. */
    private void hit() {
        if (safe > 0 || over) return;
        lives--;
        safe = 40;
        dropCombo();
        blast(shipU, SHIP_V);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        if (lives <= 0) {
            over = true;
            for (int k = 0; k < FOES; k++) hideFoe(k);
            for (int i = 0; i < BOLTS; i++) { boltOn[i] = false; paint(bolts[i], NONE); }
            for (int i = 0; i < SHOTS; i++) { shotOn[i] = false; paint(shots[i], NONE); }
            for (TextDisplay d : new TextDisplay[]{hull, wings, glass, flame}) paint(d, NONE);
            banner.text(Msg.mm("<#ff5555>GAME OVER"));
            again.text(Msg.mm("<#aaaaaa>SCORE <white>" + String.format("%06d", score) + "\n<#ffff55>CLIC <#aaaaaa>POUR REJOUER"));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 0.5f);
        }
        hud();
    }

    /** Un ennemi abattu : son experience (seulement pendant la partie), le score, une explosion. */
    private void kill(int k) {
        int kind = foeKind[k];
        blast(foeU[k], foeV[k]);
        hideFoe(k);
        kills++;
        int before = times();
        combo++;
        comboLeft = COMBO_TICKS;
        int by = times();
        score += FOE_EXP[kind] * 10 * by;
        if (plugin.game().isRunning() && plugin.players().get(player).isAlive() && player.getGameMode() == org.bukkit.GameMode.SURVIVAL) {
            int m = mood.getAsInt(), base = FOE_EXP[kind] * by, exp = m > 0 ? base * 2 : m < 0 ? Math.max(1, base / 2) : base;
            player.giveExp(exp);
            earned += exp;
        }
        beep(kind == 2 ? 0.6f : 0.9f, 0.8f);
        // un palier de combo franchi : deux notes qui montent
        if (by > before) { player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1.2f + 0.15f * by); player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.2f + 0.15f * by); }
        comboHud();
        hud();
    }

    @Override void onTick() {
        age++;
        // les etoiles defilent, meme la partie perdue
        for (int i = 0; i < STARS; i++) {
            starV[i] -= i % 3 == 0 ? 0.03 : 0.015;
            if (starV[i] < FLOOR) { starV[i] = TOP; starU[i] = LEFT + random.nextDouble() * (RIGHT - LEFT); }
            move(stars[i], starU[i], starV[i], 0.03, 0.01);
        }
        for (int i = 0; i < BLASTS; i++) {
            if (blastAge[i] <= 0) continue;
            blastAge[i]--;
            double size = 0.14 + 0.05 * (6 - blastAge[i]);
            resize(blasts[i], size, size);
            paint(blasts[i], blastAge[i] == 0 ? NONE : blastAge[i] > 3 ? YELLOW : blastAge[i] > 1 ? RED : DEEP);
            move(blasts[i], blastU[i], blastV[i], size, 0.036);
        }
        if (over) return;
        if (aimed) shipU = Math.max(LEFT + 0.18, Math.min(RIGHT - 0.18, cu));
        if (safe > 0) safe--;
        // le combo s'eteint si l'on n'abat rien : sa barre se vide
        if (combo > 0 && --comboLeft <= 0) dropCombo();
        if (combo >= 2) {
            double w = 0.8 * comboLeft / COMBO_TICKS;
            resize(comboBar, Math.max(0.01, w), 0.025);
            paint(comboBar, times() >= 4 ? RED : times() >= 2 ? YELLOW : MAGENTA);
        }
        // le vaisseau clignote tant qu'il est invulnerable
        boolean seen = safe == 0 || age % 4 < 2;
        paint(hull, seen ? WHITE : NONE);
        paint(wings, seen ? CYAN : NONE);
        paint(glass, seen ? BLUE : NONE);
        paint(flame, !seen ? NONE : age % 4 < 2 ? YELLOW : RED);
        move(wings, shipU, SHIP_V - 0.06, 0.08, 0.04);
        move(hull, shipU, SHIP_V, 0.24, 0.044);
        move(glass, shipU, SHIP_V + 0.03, 0.07, 0.048);
        move(flame, shipU, SHIP_V - 0.155, 0.07, 0.04);
        // le tir, tout seul
        if (age % 5 == 0) for (int i = 0; i < SHOTS; i++) if (!shotOn[i]) {
            shotOn[i] = true;
            shotU[i] = shipU;
            shotV[i] = SHIP_V + 0.18;
            paint(shots[i], CYAN);
            // (pose d'un coup a son depart : sinon on le voit glisser depuis l'endroit ou il s'est eteint)
            shots[i].setTeleportDuration(0);
            move(shots[i], shotU[i], shotV[i], 0.13, 0.034);
            if (age % 10 == 0) beep(1.9f, 0.25f);
            break;
        }
        for (int i = 0; i < SHOTS; i++) {
            if (!shotOn[i]) continue;
            shotV[i] += 0.13;
            if (shotV[i] > TOP) { shotOn[i] = false; paint(shots[i], NONE); continue; }
            for (int k = 0; k < FOES; k++) {
                if (!foeOn[k] || Math.abs(shotU[i] - foeU[k]) > FOE_W[foeKind[k]] / 2 + 0.03 || Math.abs(shotV[i] - foeV[k]) > FOE_H[foeKind[k]] / 2 + 0.08) continue;
                shotOn[i] = false;
                paint(shots[i], NONE);
                if (--foeHp[k] <= 0) kill(k);
                else { paint(foes[k][0], WHITE); beep(1.5f, 0.4f); }
                break;
            }
            if (shotOn[i]) { shots[i].setTeleportDuration(1); move(shots[i], shotU[i], shotV[i], 0.13, 0.034); }
        }
        // les ennemis : ils arrivent de plus en plus vite
        if (--nextFoe <= 0) { spawnFoe(); nextFoe = Math.max(11, 30 - kills / 4) + random.nextInt(8); }
        for (int k = 0; k < FOES; k++) {
            if (!foeOn[k]) continue;
            int kind = foeKind[k];
            foeAge[k]++;
            foeV[k] -= FOE_SPEED[kind];
            if (kind == 1) foeU[k] = Math.max(LEFT + 0.15, Math.min(RIGHT - 0.15, foeFrom[k] + Math.sin(foeAge[k] * 0.09) * 0.45));
            if (foeV[k] < FLOOR) { hideFoe(k); continue; }
            // (la coque touchee blanchit un tick, puis reprend sa couleur)
            if (foeAge[k] % 3 == 0) paint(foes[k][0], FOE_BODY[kind]);
            // le croiseur tire droit devant lui
            if (kind == 2 && foeAge[k] % 45 == 20) for (int i = 0; i < BOLTS; i++) if (!boltOn[i]) {
                boltOn[i] = true;
                boltU[i] = foeU[k];
                boltV[i] = foeV[k] - FOE_H[kind] / 2;
                paint(bolts[i], RED);
                bolts[i].setTeleportDuration(0);
                move(bolts[i], boltU[i], boltV[i], 0.06, 0.032);
                break;
            }
            for (TextDisplay d : foes[k]) d.setTeleportDuration(foeAge[k] <= 1 ? 0 : 1);
            move(foes[k][0], foeU[k], foeV[k], FOE_H[kind], 0.024);
            move(foes[k][1], foeU[k], foeV[k] + FOE_H[kind] * 0.2, FOE_H[kind] * 0.45, 0.02);
            move(foes[k][2], foeU[k], foeV[k] - FOE_H[kind] * 0.2, 0.05, 0.028);
            if (Math.abs(foeU[k] - shipU) < FOE_W[kind] / 2 + 0.1 && Math.abs(foeV[k] - SHIP_V) < FOE_H[kind] / 2 + 0.12 && safe == 0) { blast(foeU[k], foeV[k]); hideFoe(k); hit(); if (over) return; }
        }
        for (int i = 0; i < BOLTS; i++) {
            if (!boltOn[i]) continue;
            boltV[i] -= 0.045;
            if (boltV[i] < FLOOR) { boltOn[i] = false; paint(bolts[i], NONE); continue; }
            bolts[i].setTeleportDuration(1);
            move(bolts[i], boltU[i], boltV[i], 0.06, 0.032);
            if (Math.abs(boltU[i] - shipU) < 0.1 && Math.abs(boltV[i] - SHIP_V) < 0.14 && safe == 0) { boltOn[i] = false; paint(bolts[i], NONE); hit(); if (over) return; }
        }
    }

    @Override String hint() { return "<aqua>Vise pour déplacer ton vaisseau : il tire tout seul. Chaque vaisseau abattu donne de l'expérience, et les enchaîner la multiplie."; }
}
