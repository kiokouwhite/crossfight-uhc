package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Sounds;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Le tir d'Hyrule : la recompense de la ville du chateau d'Hyrule, dans le gout des jeux d'entrainement a la visee
 * (Gridshot). Il se joue sur place : un tableau sombre flotte devant le joueur, a hauteur de ses yeux, du cote d'Anna.
 * Trois boules cyan flottent devant le tableau, chacune dans une case d'une grille de 5 x 3 : on vise, on clique, la
 * boule touchee eclate et une autre apparait dans une case libre. Sous la grille, une jauge.
 *
 * Le tableau se pose entre 1,2 et 2,2 blocs des yeux (moins loin devant un mur, ou devant Anna) et sa taille suit sa
 * distance : vu du joueur, il fait toujours 64 degres de large, et les boules sont a 26 degres du milieu au plus, pour
 * qu'il remplisse bien l'ecran.
 *
 * La jauge se remplit toute seule en une minute, et chaque boule touchee la fait avancer d'un soixantieme de plus, d'un
 * coup : a deux boules par seconde, elle est pleine en vingt secondes. Pleine, le tir est
 * gagne : le bilan s'affiche, et ArmorUpgrades donne au joueur le droit de fabriquer une amelioration de plus.
 *
 * Ce sont les entites des boules (des boites de clic) qui recoivent les coups : le jeu sait laquelle le joueur a
 * touchee, sans dependre du regard que le serveur connait (en retard d'un tick sur un geste vif). Une boule touchee
 * change de boite, pour qu'un second clic sur sa place vide ne compte pas.
 */
final class Gridshot extends PanelGame {

    private static final int COLS = 5, ROWS = 3, BALLS = 3;
    /**
     * Le tableau, en unites de tableau (k blocs chacune) : sa taille, l'ecart des cases, la hauteur de leur milieu, la
     * boule, ou flottent les boules, la jauge.
     */
    private static final double W = 4.4, H = 2.7, SX = 0.78, SY = 0.66, MID = -0.02, BALL = 0.46, DEPTH = 0.6, BAR_V = -1.0, BAR_W = 1.6;
    /** Le tableau se pose entre NEAR et FAR blocs des yeux ; une unite de tableau y vaut SIZE fois sa distance. */
    static final double NEAR = 1.2, FAR = 2.2, SIZE = 2 / 7.0;
    /** La jauge se remplit seule en 60 s ; chaque boule touchee la fait avancer d'un 60e de plus, tout de suite. */
    private static final int SLOW = 60 * 20;
    private static final double PER_HIT = 1 / 60.0;
    private static final Color FRAME = Color.fromARGB(255, 62, 68, 88), BACK = Color.fromARGB(242, 16, 18, 26), LINE = Color.fromARGB(255, 29, 33, 45),
            TRACK = Color.fromARGB(255, 40, 44, 58), FILL = Color.fromARGB(255, 92, 220, 245);
    private static final NamespacedKey REACH = new NamespacedKey("crossfight", "tir_hyrule_portee");
    /** L'etiquette des boites des boules (pour les retrouver par commande, aux essais). */
    private static final String TARGET = "crossfight_tir_cible";

    final Random random;
    /** Avec le pack : la boule ombree (tools/build_gridshot.py). */
    final boolean pack;
    /** Combien de blocs vaut une unite de tableau. */
    final double k;
    final Entity[] balls = new Entity[BALLS];
    final Interaction[] targets = new Interaction[BALLS];
    final int[] cell = {-1, -1, -1};
    TextDisplay stats, fill;
    int age, hits, misses, struckAt = -100;
    double progress;
    boolean broken;

    /** Le tableau, a {@code distance} blocs des yeux du joueur (pillar() dit ou poser le pilier pour cela). */
    Gridshot(CrossfightPlugin plugin, Player player, Location pillar, double distance, Random random, Consumer<Player> solved) {
        super(plugin, player, pillar, W * SIZE * distance, H * SIZE * distance, solved);
        this.k = SIZE * distance;
        this.random = random;
        this.hand = false;
        this.pack = Sounds.has("font.gridshot") && Sounds.hasPackLoaded(player);
        build();
        reach(true);
    }

    /** Ou poser le pilier (Panel) pour que le milieu du tableau soit a {@code distance} blocs de ces yeux, dans cette direction (horizontale). */
    static Location pillar(Location eye, Vector dir, double distance) {
        return eye.clone().add(dir.clone().multiply(distance + 0.7)).subtract(0, 2.0, 0);
    }

    /**
     * Jusqu'ou le tableau peut s'eloigner de ces yeux, dans cette direction (horizontale), sans entrer dans un bloc : FAR
     * au plus, NEAR au moins (contre un mur, tant pis). Vu d'ici, il a la meme taille a toute distance : des rayons vers
     * son milieu, ses coins et le milieu de ses bords disent ou il bute.
     */
    static double room(Location eye, Vector dir) {
        Vector right = new Vector(-dir.getZ(), 0, dir.getX());
        double hw = W * SIZE / 2 + 0.03, hh = H * SIZE / 2 + 0.03, best = FAR;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            Vector ray = dir.clone().add(right.clone().multiply(i * hw)).add(new Vector(0, j * hh, 0));
            double len = ray.length();
            var hit = eye.getWorld().rayTraceBlocks(eye, ray.clone().multiply(1 / len), FAR * len + 0.5, FluidCollisionMode.NEVER, true);
            if (hit != null) best = Math.min(best, hit.getHitPosition().distance(eye.toVector()) / len - 0.15);
        }
        return Math.max(NEAR, best);
    }

    /** Un point du tableau, en unites de tableau. */
    private Location at(double u, double v, double depth) { return spot(u * k, v * k, depth * k); }

    /** Un texte dans la police du jeu, sans ombre, pose par le bas en (u, v) (unites de tableau). */
    private TextDisplay text(double u, double v, String mini, float scale) {
        float s = (float) (scale * k);
        TextDisplay d = centre.getWorld().spawn(spot(u * k, v * k, 0.02), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(1f);
            t.setLineWidth(400);
            t.text(Msg.mm(mini));
            t.setBackgroundColor(NONE);
            t.setShadowed(false);
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, 1), new Quaternionf()));
        });
        player.showEntity(plugin, d);
        all.add(d);
        return d;
    }

    private void build() {
        // le fond : un cadre, le noir bleute, un quadrillage discret (la salle d'entrainement)
        rect(0, 0, width, height, 0, FRAME);
        rect(0, 0, width - 0.06 * k, height - 0.06 * k, 0.002, BACK);
        for (double u = -2.0; u <= 2.01; u += 0.5) rect(u * k, 0, 0.006, height - 0.06 * k, 0.004, LINE);
        for (double v = -1.0; v <= 1.01; v += 0.5) rect(0, v * k, width - 0.06 * k, 0.006, 0.004, LINE);
        stats = text(0, H / 2 - 0.30, "", 0.6f);
        text(0, -H / 2 + 0.07, "<#8a93ad>VISE LES BOULES ET CLIQUE     <#5b6380>ACCROUPI : ABANDONNER", 0.5f);
        // la jauge
        rect(0, BAR_V * k, (BAR_W + 0.04) * k, 0.09 * k, 0.008, TRACK);
        fill = rect(-BAR_W * k / 2, BAR_V * k, 0.001, 0.05 * k, 0.012, FILL);
        backstop();
        for (int i = 0; i < BALLS; i++) ball(i);
        hud();
    }

    /**
     * Les clics a cote (le clic droit a main nue ne part que vers une entite) : des boites juste derriere le tableau. Les
     * boites des boules, devant lui, sont plus pres du joueur : un clic sur une boule la touche, elle.
     */
    private void backstop() {
        double side = 0.3;
        int n = (int) Math.ceil(width / side);
        for (int i = 0; i < n; i++) {
            double u = -width / 2 + side * (i + 0.5);
            Interaction box = centre.getWorld().spawn(spot(u, -height / 2, -side / 2 - 0.02), Interaction.class, t -> {
                t.setPersistent(false);
                t.setVisibleByDefault(false);
                t.setInteractionWidth((float) side);
                t.setInteractionHeight((float) height);
                t.setResponsive(false);
            });
            player.showEntity(plugin, box);
            all.add(box);
        }
    }

    /** Le milieu d'une case de la grille (0 a 14, de gauche a droite et de haut en bas), en unites de tableau. */
    private static double cellU(int c) { return (c % COLS - (COLS - 1) / 2.0) * SX; }
    private static double cellV(int c) { return MID + ((ROWS - 1) / 2.0 - c / COLS) * SY; }

    /** La boule i (re)part dans une case libre, autre que la sienne ; sa boite de clic est neuve. */
    private void ball(int i) {
        int from = cell[i];
        List<Integer> free = new ArrayList<>();
        for (int c = 0; c < COLS * ROWS; c++) {
            boolean used = c == from;
            for (int b = 0; b < BALLS; b++) if (cell[b] == c) used = true;
            if (!used) free.add(c);
        }
        int c = free.get(random.nextInt(free.size()));
        cell[i] = c;
        double u = cellU(c), v = cellV(c);
        if (balls[i] == null) balls[i] = pack ? picture("gridshot", '', 64, 64, u * k, v * k, BALL * k, BALL * k, DEPTH * k, Color.WHITE)
                : item(u * k, v * k, BALL * 1.35 * k, DEPTH * k, new ItemStack(Material.HEART_OF_THE_SEA));
        else balls[i].teleport(pack ? at(u, v - BALL / 2, DEPTH) : at(u, v, DEPTH));
        if (targets[i] != null) { all.remove(targets[i]); targets[i].remove(); }
        double box = BALL + 0.08;
        Interaction t = centre.getWorld().spawn(at(u, v - box / 2, DEPTH), Interaction.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setInteractionWidth((float) (box * k));
            e.setInteractionHeight((float) (box * k));
            e.setResponsive(false);
            e.addScoreboardTag(TARGET);
        });
        player.showEntity(plugin, t);
        all.add(t);
        targets[i] = t;
    }

    /** Une boule touchee : elle eclate, une autre boule apparait (la jauge en tient compte au tick suivant). */
    private void hit(int i) {
        hits++;
        Location where = at(cellU(cell[i]), cellV(cell[i]), DEPTH);
        player.spawnParticle(Particle.DUST, where, 12, 0.2 * BALL * k, 0.2 * BALL * k, 0.2 * BALL * k, 0, new Particle.DustOptions(Color.fromRGB(80, 228, 255), 0.5f));
        player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.35f, 1.55f + random.nextFloat() * 0.25f);
        ball(i);
        hud();
    }

    @Override boolean strike(Entity e) {
        if (broken || solvedAt >= 0) return true;
        struckAt = Bukkit.getCurrentTick();
        for (int i = 0; i < BALLS; i++) if (e.equals(targets[i])) { hit(i); return true; }
        // derriere le tableau, ou une autre entite : un coup a cote
        misses++;
        hud();
        return true;
    }

    /** Un coup de bras sans entite touchee (hors du tableau) : un coup dans le vide. Celui qui suit un coup sur le tableau ne compte pas. */
    @Override void onClick() {
        if (broken || Bukkit.getCurrentTick() - struckAt <= 1) return;
        misses++;
        hud();
    }

    private static String clock(int ticks) {
        int s = ticks / 20;
        return s / 60 + ":" + String.format("%02d", s % 60);
    }

    private String accuracy() {
        int shots = hits + misses;
        return shots == 0 ? "-" : Math.round(100.0 * hits / shots) + " %";
    }

    private void hud() {
        stats.text(Msg.mm("<#6fe6ff>TOUCHÉES <white>" + hits + "     <#6fe6ff>PRÉCISION <white>" + accuracy() + "     <#6fe6ff>TEMPS <white>" + clock(age)));
    }

    @Override void onTick() {
        if (broken) return;
        age++;
        double p = Math.min(1, (double) age / SLOW + hits * PER_HIT);
        if (p != progress) {
            progress = p;
            double w = Math.max(0.001, BAR_W * k * p);
            resize(fill, w, 0.05 * k);
            fill.teleport(spot(-BAR_W * k / 2 + w / 2, (BAR_V - 0.025) * k, 0.012));
        }
        if (age % 10 == 0) hud();
        if (progress >= 1) shatter();
    }

    /** La jauge est pleine : les boules disparaissent et le bilan s'affiche. */
    private void shatter() {
        broken = true;
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1f, 1.1f);
        for (int i = 0; i < BALLS; i++) {
            if (balls[i] != null) balls[i].remove();
            if (targets[i] != null) targets[i].remove();
        }
        stats.text(Msg.mm("<#6fe6ff>TERMINÉ EN <white>" + String.format("%.1f", age / 20.0).replace('.', ',') + " s     <#6fe6ff>TOUCHÉES <white>" + hits
                + "     <#6fe6ff>PRÉCISION <white>" + accuracy()));
        win(Sound.BLOCK_AMETHYST_BLOCK_CHIME);
    }

    /** Le temps du jeu, le joueur porte un peu plus loin sur les entites : un pas en arriere ne le prive pas des boules. */
    private void reach(boolean on) {
        AttributeInstance a = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (a == null) return;
        a.removeModifier(REACH);
        if (on) a.addTransientModifier(new AttributeModifier(REACH, 2.0, AttributeModifier.Operation.ADD_NUMBER));
    }

    @Override void remove() {
        reach(false);
        super.remove();
    }

    @Override String hint() { return "<aqua>Touche les boules cyan : chaque boule touchée remplit la jauge plus vite. <gray>Accroupi : abandonner."; }

    @Override String quit() {
        // (dans la salle des mini-jeux, il n'y a pas d'Anna)
        if (plugin.arcade().has(player)) return "<gray>Tir abandonné : reclique sur le poste pour réessayer.";
        return "<gray>Tir abandonné. Reparle à Anna pour réessayer.";
    }
}
