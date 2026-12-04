package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Sounds;
import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Le tir d'Hyrule : la recompense de la ville du chateau d'Hyrule, dans le gout des jeux d'entrainement a la visee
 * (Gridshot). Le joueur est emmene dans une salle noire (Puzzles.openInRoom ; sans le monde des salles, devant Anna),
 * face a un tableau sombre ; au milieu, le module d'amelioration est pris dans un bloc de pierre. Trois boules cyan flottent devant le tableau, chacune dans une case d'une grille de 5 x 3 (la case du milieu
 * est celle de la pierre) : on vise, on clique, la boule touchee eclate et une autre apparait dans une case libre.
 *
 * La pierre cede toute seule en trente secondes ; chaque boule touchee l'entame d'un quarante-cinquieme de plus, mais
 * elle ne cede jamais en moins de dix secondes (trois boules par seconde y suffisent). Elle cede : le module s'en
 * echappe et vole jusqu'au joueur ; ArmorUpgrades le met dans son inventaire, ou il se charge.
 *
 * Ce sont les entites des boules (des boites de clic) qui recoivent les coups : le jeu sait laquelle le joueur a
 * touchee, sans dependre du regard que le serveur connait (en retard d'un tick sur un geste vif). Une boule touchee
 * change de boite, pour qu'un second clic sur sa place vide ne compte pas. Le temps du jeu, le joueur porte plus loin
 * (sa portee sur les entites), pour toucher les boules du bord du tableau.
 */
final class Gridshot extends PanelGame {

    private static final int COLS = 5, ROWS = 3, BALLS = 3, MIDDLE = (ROWS / 2) * COLS + COLS / 2;
    /** La grille, en blocs : l'ecart des cases, la hauteur de son milieu ; la boule ; ou flottent les boules et la pierre. */
    private static final double SX = 0.78, SY = 0.66, MID = -0.02, BALL = 0.36, DEPTH = 0.6, STONE = 0.6, BAR_V = -1.0, BAR_W = 1.6;
    /** La pierre cede seule en 30 s, jamais avant 10 s ; chaque boule touchee l'entame d'un 45e. */
    private static final int SLOW = 30 * 20, FAST = 10 * 20;
    private static final double PER_HIT = 1 / 45.0;
    private static final Color FRAME = Color.fromARGB(255, 62, 68, 88), BACK = Color.fromARGB(242, 16, 18, 26), LINE = Color.fromARGB(255, 29, 33, 45),
            TRACK = Color.fromARGB(255, 40, 44, 58), FILL = Color.fromARGB(255, 92, 220, 245), CRACK = Color.fromARGB(200, 74, 70, 66);
    private static final NamespacedKey REACH = new NamespacedKey("crossfight", "tir_hyrule_portee");

    final Random random;
    /** Avec le pack : la boule ombree et les fissures de la pierre (tools/build_gridshot.py). */
    final boolean pack;
    final Entity[] balls = new Entity[BALLS];
    final Interaction[] targets = new Interaction[BALLS];
    final int[] cell = {-1, -1, -1};
    BlockDisplay stone;
    ItemDisplay module;
    TextDisplay crack, stats, fill;
    int age, hits, misses, stage = -1, struckAt = -100;
    double progress;
    boolean broken;

    Gridshot(CrossfightPlugin plugin, Player player, Location pillar, Random random, ItemStack prize, Consumer<Player> solved) {
        super(plugin, player, pillar, 4.4, 2.7, solved);
        this.random = random;
        this.hand = false;
        this.pack = Sounds.has("font.gridshot") && Sounds.hasPackLoaded(player);
        build(prize);
        reach(true);
    }

    /** Un texte dans la police du jeu, sans ombre, pose par le bas en (u, v). */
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

    private void build(ItemStack prize) {
        // le fond : un cadre, le noir bleute, un quadrillage discret (la salle d'entrainement)
        rect(0, 0, width, height, 0, FRAME);
        rect(0, 0, width - 0.06, height - 0.06, 0.002, BACK);
        for (double u = -2.0; u <= 2.01; u += 0.5) rect(u, 0, 0.012, height - 0.06, 0.004, LINE);
        for (double v = -1.0; v <= 1.01; v += 0.5) rect(0, v, width - 0.06, 0.012, 0.004, LINE);
        stats = text(0, height / 2 - 0.26, "", 0.5f);
        text(0, -height / 2 + 0.07, "<#8a93ad>VISE LES BOULES ET CLIQUE     <#5b6380>ACCROUPI : ABANDONNER", 0.38f);
        // la jauge de la pierre
        rect(0, BAR_V, BAR_W + 0.04, 0.09, 0.01, TRACK);
        fill = rect(-BAR_W / 2, BAR_V, 0.001, 0.05, 0.02, FILL);
        // la pierre, et le module pris dedans (sur sa face, sous les fissures)
        stone = centre.getWorld().spawn(spot(0, MID, DEPTH), BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setBlock(Material.STONE.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(1f);
            float h = (float) (STONE / 2);
            d.setTransformation(new Transformation(new Vector3f(-h, -h, -h), new Quaternionf(), new Vector3f((float) STONE, (float) STONE, (float) STONE), new Quaternionf()));
        });
        player.showEntity(plugin, stone);
        all.add(stone);
        module = item(0, MID, 0.4, DEPTH + STONE / 2 + 0.006, prize);
        if (pack) crack = picture("gridshot", '', 16, 16, 0, MID, STONE, STONE, DEPTH + STONE / 2 + 0.012, NONE);
        boxes();
        for (int i = 0; i < BALLS; i++) ball(i);
        hud();
    }

    /** Le milieu d'une case de la grille (0 a 14, de gauche a droite et de haut en bas). */
    private static double cellU(int c) { return (c % COLS - (COLS - 1) / 2.0) * SX; }
    private static double cellV(int c) { return MID + ((ROWS - 1) / 2.0 - c / COLS) * SY; }

    /** La boule i (re)part dans une case libre, autre que la sienne ; sa boite de clic est neuve. */
    private void ball(int i) {
        int from = cell[i];
        List<Integer> free = new ArrayList<>();
        for (int c = 0; c < COLS * ROWS; c++) {
            boolean used = c == MIDDLE || c == from;
            for (int k = 0; k < BALLS; k++) if (cell[k] == c) used = true;
            if (!used) free.add(c);
        }
        int c = free.get(random.nextInt(free.size()));
        cell[i] = c;
        double u = cellU(c), v = cellV(c);
        if (balls[i] == null) balls[i] = pack ? picture("gridshot", '', 64, 64, u, v, BALL, BALL, DEPTH, Color.WHITE)
                : item(u, v, BALL * 1.35, DEPTH, new ItemStack(Material.HEART_OF_THE_SEA));
        else balls[i].teleport(pack ? spot(u, v - BALL / 2, DEPTH) : spot(u, v, DEPTH));
        if (targets[i] != null) { all.remove(targets[i]); targets[i].remove(); }
        float box = (float) (BALL + 0.08);
        Interaction t = centre.getWorld().spawn(spot(u, v - box / 2, DEPTH), Interaction.class, e -> {
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setInteractionWidth(box);
            e.setInteractionHeight(box);
            e.setResponsive(false);
        });
        player.showEntity(plugin, t);
        all.add(t);
        targets[i] = t;
    }

    /** Une boule touchee : elle eclate, la pierre s'ecaille, une autre boule apparait. */
    private void hit(int i) {
        hits++;
        Location at = spot(cellU(cell[i]), cellV(cell[i]), DEPTH);
        player.spawnParticle(Particle.DUST, at, 12, 0.09, 0.09, 0.09, 0, new Particle.DustOptions(Color.fromRGB(80, 228, 255), 0.8f));
        player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.35f, 1.55f + random.nextFloat() * 0.25f);
        player.spawnParticle(Particle.BLOCK, spot(0, MID, DEPTH + STONE / 2 + 0.05), 3, 0.15, 0.15, 0.02, 0, Material.STONE.createBlockData());
        player.playSound(player.getLocation(), Sound.BLOCK_STONE_HIT, 0.45f, 0.8f + random.nextFloat() * 0.3f);
        ball(i);
        hud();
    }

    @Override boolean strike(Entity e) {
        if (broken || solvedAt >= 0) return true;
        struckAt = Bukkit.getCurrentTick();
        for (int i = 0; i < BALLS; i++) if (e.equals(targets[i])) { hit(i); return true; }
        // le fond du tableau : un coup dans le vide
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
        stats.text(Msg.mm("<#6fe6ff>TOUCHÉES <white>" + hits + "      <#6fe6ff>PRÉCISION <white>" + accuracy() + "      <#6fe6ff>TEMPS <white>" + clock(age)));
    }

    @Override void onTick() {
        if (broken) return;
        age++;
        double p = Math.min(1, Math.min((double) age / FAST, (double) age / SLOW + hits * PER_HIT));
        if (p != progress) {
            progress = p;
            double w = Math.max(0.001, BAR_W * p);
            resize(fill, w, 0.05);
            fill.teleport(spot(-BAR_W / 2 + w / 2, BAR_V - 0.025, 0.02));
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

    /** La pierre cede : elle vole en eclats, le module s'en echappe, grandit et vole jusqu'au joueur. */
    private void shatter() {
        broken = true;
        Location at = spot(0, MID, DEPTH);
        player.spawnParticle(Particle.BLOCK, at, 70, STONE / 3, STONE / 3, STONE / 3, 0, Material.STONE.createBlockData());
        player.playSound(player.getLocation(), Sound.BLOCK_STONE_BREAK, 1f, 0.75f);
        player.playSound(player.getLocation(), Sound.BLOCK_DEEPSLATE_BREAK, 0.8f, 0.6f);
        stone.remove();
        if (crack != null) crack.remove();
        for (int i = 0; i < BALLS; i++) {
            if (balls[i] != null) balls[i].remove();
            if (targets[i] != null) targets[i].remove();
        }
        stats.text(Msg.mm("<#6fe6ff>PIERRE BRISÉE EN <white>" + String.format("%.1f", age / 20.0).replace('.', ',') + " s      <#6fe6ff>TOUCHÉES <white>" + hits
                + "      <#6fe6ff>PRÉCISION <white>" + accuracy()));
        module.setGlowing(true);
        module.setGlowColorOverride(Color.fromRGB(110, 235, 255));
        module.setInterpolationDelay(0);
        module.setInterpolationDuration(6);
        module.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY((float) Math.PI), new Vector3f(0.7f, 0.7f, 0.01f), new Quaternionf()));
        ItemDisplay flying = module;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!flying.isValid() || !player.isOnline()) return;
            Location eye = player.getEyeLocation();
            Location to = eye.clone().add(eye.getDirection().multiply(0.7)).add(0, -0.35, 0);
            to.setYaw(module.getLocation().getYaw());
            to.setPitch(0);
            flying.setTeleportDuration(12);
            flying.teleport(to);
            flying.setInterpolationDelay(0);
            flying.setInterpolationDuration(12);
            flying.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY((float) Math.PI), new Vector3f(0.2f, 0.2f, 0.01f), new Quaternionf()));
        }, 8L);
        win(Sound.BLOCK_AMETHYST_BLOCK_CHIME);
    }

    /** Le temps du jeu, le joueur porte plus loin sur les entites : les boules du bord du tableau sont a sa portee. */
    private void reach(boolean on) {
        AttributeInstance a = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (a == null) return;
        a.removeModifier(REACH);
        if (on) a.addTransientModifier(new AttributeModifier(REACH, 7.0, AttributeModifier.Operation.ADD_NUMBER));
    }

    @Override void remove() {
        reach(false);
        super.remove();
    }

    @Override String hint() { return "<aqua>Touche les boules cyan : chaque boule touchée fait céder la pierre plus vite. <gray>Accroupi : abandonner."; }

    @Override String quit() { return "<gray>Tir abandonné : le module reste dans la pierre. Reparle à Anna pour réessayer."; }
}
