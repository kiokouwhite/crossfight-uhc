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
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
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
 * (Gridshot). Il se joue sur place : un tableau sombre flotte devant le joueur, a hauteur de ses yeux, du cote d'Anna ;
 * au milieu, le plan d'amelioration (l'icone de l'amelioration) est pris dans un bloc de pierre. Trois boules cyan flottent devant le tableau,
 * chacune dans une case d'une grille de 5 x 3 (la case du milieu est celle de la pierre) : on vise, on clique, la boule
 * touchee eclate et une autre apparait dans une case libre.
 *
 * Le tableau se pose entre 1,2 et 2,2 blocs des yeux (moins loin devant un mur, ou devant Anna) et sa taille suit sa
 * distance : vu du joueur, il fait toujours 35 degres de large, et les boules sont a 14 degres du milieu au plus, pour
 * viser sans grands gestes de souris.
 *
 * La pierre cede toute seule en trente secondes ; chaque boule touchee l'entame d'un quarante-cinquieme de plus, mais
 * elle ne cede jamais en moins de dix secondes (trois boules par seconde y suffisent). Elle cede : le plan s'en
 * echappe et vole jusqu'au joueur ; ArmorUpgrades lui donne le droit de fabriquer une amelioration de plus.
 *
 * Ce sont les entites des boules (des boites de clic) qui recoivent les coups : le jeu sait laquelle le joueur a
 * touchee, sans dependre du regard que le serveur connait (en retard d'un tick sur un geste vif). Une boule touchee
 * change de boite, pour qu'un second clic sur sa place vide ne compte pas.
 */
final class Gridshot extends PanelGame {

    private static final int COLS = 5, ROWS = 3, BALLS = 3, MIDDLE = (ROWS / 2) * COLS + COLS / 2;
    /**
     * Le tableau, en unites de tableau (k blocs chacune) : sa taille, l'ecart des cases, la hauteur de leur milieu, la
     * boule, ou flottent les boules et la pierre, la jauge.
     */
    private static final double W = 4.4, H = 2.7, SX = 0.78, SY = 0.66, MID = -0.02, BALL = 0.46, DEPTH = 0.6, STONE = 0.6, BAR_V = -1.0, BAR_W = 1.6;
    /** Le tableau se pose entre NEAR et FAR blocs des yeux ; une unite de tableau y vaut SIZE fois sa distance. */
    static final double NEAR = 1.2, FAR = 2.2, SIZE = 1 / 7.0;
    /** La pierre cede seule en 30 s, jamais avant 10 s ; chaque boule touchee l'entame d'un 45e. */
    private static final int SLOW = 30 * 20, FAST = 10 * 20;
    private static final double PER_HIT = 1 / 45.0;
    private static final Color FRAME = Color.fromARGB(255, 62, 68, 88), BACK = Color.fromARGB(242, 16, 18, 26), LINE = Color.fromARGB(255, 29, 33, 45),
            TRACK = Color.fromARGB(255, 40, 44, 58), FILL = Color.fromARGB(255, 92, 220, 245), CRACK = Color.fromARGB(200, 74, 70, 66);
    private static final NamespacedKey REACH = new NamespacedKey("crossfight", "tir_hyrule_portee");
    /** L'etiquette des boites des boules (pour les retrouver par commande, aux essais). */
    private static final String TARGET = "crossfight_tir_cible";

    final Random random;
    /** Avec le pack : la boule ombree et les fissures de la pierre (tools/build_gridshot.py). */
    final boolean pack;
    /** Combien de blocs vaut une unite de tableau. */
    final double k;
    final Entity[] balls = new Entity[BALLS];
    final Interaction[] targets = new Interaction[BALLS];
    final int[] cell = {-1, -1, -1};
    BlockDisplay stone;
    ItemDisplay plan;
    TextDisplay crack, stats, fill;
    int age, hits, misses, stage = -1, struckAt = -100;
    double progress;
    boolean broken;

    /** Le tableau, a {@code distance} blocs des yeux du joueur (pillar() dit ou poser le pilier pour cela). */
    Gridshot(CrossfightPlugin plugin, Player player, Location pillar, double distance, Random random, ItemStack prize, Consumer<Player> solved) {
        super(plugin, player, pillar, W * SIZE * distance, H * SIZE * distance, solved);
        this.k = SIZE * distance;
        this.random = random;
        this.hand = false;
        this.pack = Sounds.has("font.gridshot") && Sounds.hasPackLoaded(player);
        build(prize);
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

    private void build(ItemStack prize) {
        // le fond : un cadre, le noir bleute, un quadrillage discret (la salle d'entrainement)
        rect(0, 0, width, height, 0, FRAME);
        rect(0, 0, width - 0.06 * k, height - 0.06 * k, 0.002, BACK);
        for (double u = -2.0; u <= 2.01; u += 0.5) rect(u * k, 0, 0.006, height - 0.06 * k, 0.004, LINE);
        for (double v = -1.0; v <= 1.01; v += 0.5) rect(0, v * k, width - 0.06 * k, 0.006, 0.004, LINE);
        stats = text(0, H / 2 - 0.30, "", 0.6f);
        text(0, -H / 2 + 0.07, "<#8a93ad>VISE LES BOULES ET CLIQUE     <#5b6380>ACCROUPI : ABANDONNER", 0.5f);
        // la jauge de la pierre
        rect(0, BAR_V * k, (BAR_W + 0.04) * k, 0.09 * k, 0.008, TRACK);
        fill = rect(-BAR_W * k / 2, BAR_V * k, 0.001, 0.05 * k, 0.012, FILL);
        // la pierre, et le plan pris dedans (sur sa face, sous les fissures)
        stone = centre.getWorld().spawn(at(0, MID, DEPTH), BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setBlock(Material.STONE.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(1f);
            float side = (float) (STONE * k), h = side / 2;
            d.setTransformation(new Transformation(new Vector3f(-h, -h, -h), new Quaternionf(), new Vector3f(side, side, side), new Quaternionf()));
        });
        player.showEntity(plugin, stone);
        all.add(stone);
        double face = (DEPTH + STONE / 2) * k;
        plan = item(0, MID * k, 0.4 * k, face + 0.004, prize);
        if (pack) crack = picture("gridshot", '', 16, 16, 0, MID * k, STONE * k, STONE * k, face + 0.008, NONE);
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
            boolean used = c == MIDDLE || c == from;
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

    /** Une boule touchee : elle eclate, la pierre s'ecaille, une autre boule apparait. */
    private void hit(int i) {
        hits++;
        Location where = at(cellU(cell[i]), cellV(cell[i]), DEPTH);
        player.spawnParticle(Particle.DUST, where, 12, 0.2 * BALL * k, 0.2 * BALL * k, 0.2 * BALL * k, 0, new Particle.DustOptions(Color.fromRGB(80, 228, 255), 0.5f));
        player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.35f, 1.55f + random.nextFloat() * 0.25f);
        player.spawnParticle(Particle.BLOCK, at(0, MID, DEPTH + STONE / 2 + 0.05), 3, 0.15 * k, 0.15 * k, 0.01, 0, Material.STONE.createBlockData());
        player.playSound(player.getLocation(), Sound.BLOCK_STONE_HIT, 0.45f, 0.8f + random.nextFloat() * 0.3f);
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
        double p = Math.min(1, Math.min((double) age / FAST, (double) age / SLOW + hits * PER_HIT));
        if (p != progress) {
            progress = p;
            double w = Math.max(0.001, BAR_W * k * p);
            resize(fill, w, 0.05 * k);
            fill.teleport(spot(-BAR_W * k / 2 + w / 2, (BAR_V - 0.025) * k, 0.012));
        }
        // les fissures : la premiere a un onzieme, la derniere juste avant que la pierre cede
        int s = Math.min(9, (int) Math.floor(progress * 11) - 1);
        if (crack != null && s != stage && s >= 0) {
            stage = s;
            glyph(crack, "gridshot", (char) (0xE910 + s));
            paint(crack, CRACK);
            player.playSound(player.getLocation(), Sound.BLOCK_STONE_HIT, 0.7f, 0.6f);
        }
        if (age % 10 == 0) hud();
        if (progress >= 1) shatter();
    }

    /** La pierre cede : elle vole en eclats, le plan s'en echappe, grandit et vole jusqu'au joueur. */
    private void shatter() {
        broken = true;
        player.spawnParticle(Particle.BLOCK, at(0, MID, DEPTH), 70, STONE * k / 3, STONE * k / 3, STONE * k / 3, 0, Material.STONE.createBlockData());
        player.playSound(player.getLocation(), Sound.BLOCK_STONE_BREAK, 1f, 0.75f);
        player.playSound(player.getLocation(), Sound.BLOCK_DEEPSLATE_BREAK, 0.8f, 0.6f);
        stone.remove();
        if (crack != null) crack.remove();
        for (int i = 0; i < BALLS; i++) {
            if (balls[i] != null) balls[i].remove();
            if (targets[i] != null) targets[i].remove();
        }
        stats.text(Msg.mm("<#6fe6ff>BRISÉE EN <white>" + String.format("%.1f", age / 20.0).replace('.', ',') + " s     <#6fe6ff>TOUCHÉES <white>" + hits
                + "     <#6fe6ff>PRÉCISION <white>" + accuracy()));
        float grown = (float) (0.7 * k);
        plan.setGlowing(true);
        plan.setGlowColorOverride(Color.fromRGB(110, 235, 255));
        plan.setInterpolationDelay(0);
        plan.setInterpolationDuration(6);
        plan.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY((float) Math.PI), new Vector3f(grown, grown, 0.01f), new Quaternionf()));
        ItemDisplay flying = plan;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!flying.isValid() || !player.isOnline()) return;
            Location eye = player.getEyeLocation();
            Location to = eye.clone().add(eye.getDirection().multiply(0.7)).add(0, -0.35, 0);
            to.setYaw(flying.getLocation().getYaw());
            to.setPitch(0);
            flying.setTeleportDuration(12);
            flying.teleport(to);
            flying.setInterpolationDelay(0);
            flying.setInterpolationDuration(12);
            flying.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY((float) Math.PI), new Vector3f(0.15f, 0.15f, 0.01f), new Quaternionf()));
        }, 8L);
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

    @Override String hint() { return "<aqua>Touche les boules cyan : chaque boule touchée fait céder la pierre plus vite. <gray>Accroupi : abandonner."; }

    @Override String quit() {
        // (dans la salle des mini-jeux, il n'y a ni Anna ni plan)
        if (plugin.arcade().has(player)) return "<gray>Tir abandonné : reclique sur le poste pour réessayer.";
        return "<gray>Tir abandonné : le plan d'amélioration reste dans la pierre. Reparle à Anna pour réessayer.";
    }
}
