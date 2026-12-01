package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

/**
 * La simulation d'Anna (le service "simulation", au Sanctuaire de Lige-Feu) : une course sans fin, vue de cote. Le
 * coureur avance tout seul ; un clic le fait sauter, un second clic en l'air le fait sauter une seconde fois. Il faut
 * passer par-dessus les obstacles au sol et sous ceux qui volent. Chaque eclat ramasse donne de l'experience a l'arme
 * du joueur (WeaponLevels.simulated : un seul niveau toutes les 20 minutes). Un obstacle touche arrete la course ; un
 * clic la relance.
 */
final class Runner extends PanelGame {

    private static final double LEFT = -2.2, RIGHT = 2.2, GROUND = -0.95, RUN_U = -1.5, SIZE = 0.24;
    private static final double GRAVITY = 0.02, JUMP = 0.155;
    private static final int OBSTACLES = 5, SHARDS = 6;

    final Random random;
    final TextDisplay[] blocks = new TextDisplay[OBSTACLES];
    final double[] blockU = new double[OBSTACLES], blockV = new double[OBSTACLES], blockW = new double[OBSTACLES], blockH = new double[OBSTACLES];
    final boolean[] blockOn = new boolean[OBSTACLES];
    final ItemDisplay[] shards = new ItemDisplay[SHARDS];
    final double[] shardU = new double[SHARDS], shardV = new double[SHARDS];
    final boolean[] shardOn = new boolean[SHARDS];
    TextDisplay runner, status, notice;
    double v = GROUND, vel, speed, untilNext;
    int jumps, picked;
    boolean running;
    String shown = "";

    Runner(CrossfightPlugin plugin, Player player, Location pillar, Random random) {
        super(plugin, player, pillar, 5.0, 3.2, who -> { });
        this.random = random;
        backdrop();
        status = label(0, 1.2, "", 0.7f);
        notice = label(0, 0.2, "", 0.75f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: sauter (deux fois de suite en l'air)   <yellow>Accroupi <gray>: fermer", 0.55f);
        plate(0, 0.0, 4.6, 2.2);
        rect(0, GROUND - 0.05, RIGHT - LEFT, 0.06, 0.03, drawn ? Color.fromARGB(255, 62, 66, 110) : Color.fromARGB(255, 200, 200, 210));
        for (int i = 0; i < OBSTACLES; i++) { blocks[i] = rect(0, 0, 0.2, 0.3, 0.04, NONE); blocks[i].setTeleportDuration(1); }
        for (int i = 0; i < SHARDS; i++) { shards[i] = item(0, 0, 0.2, 0.05, new ItemStack(Material.AIR)); shards[i].setTeleportDuration(1); }
        runner = rect(RUN_U, GROUND + SIZE / 2, SIZE, SIZE, 0.06, drawn ? Color.fromARGB(255, 176, 44, 60) : Color.fromARGB(255, 240, 90, 90));
        runner.setTeleportDuration(1);
        boxes();
        say("<yellow>Clic pour partir");
    }

    private void say(String mini) {
        net.kyori.adventure.text.Component text = Msg.mm(mini);
        notice.text(lettered ? text.font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_texte")) : text);
    }

    private void start() {
        running = true;
        v = GROUND; vel = 0; jumps = 0; speed = 0.07; untilNext = 1.2; picked = 0;
        for (int i = 0; i < OBSTACLES; i++) { blockOn[i] = false; paint(blocks[i], NONE); }
        for (int i = 0; i < SHARDS; i++) { shardOn[i] = false; shards[i].setItemStack(new ItemStack(Material.AIR)); }
        say("");
    }

    @Override void onClick() {
        if (!running) { start(); return; }
        if (jumps >= 2) return;
        jumps++;
        vel = JUMP * (jumps == 2 ? 0.85 : 1);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, jumps == 2 ? 1.8f : 1.4f);
    }

    /** Ce qui arrive par la droite : un obstacle au sol ou en l'air, et des eclats a ramasser. */
    private void spawn() {
        boolean flying = random.nextInt(4) == 0;
        for (int i = 0; i < OBSTACLES; i++) if (!blockOn[i]) {
            blockOn[i] = true;
            blockW[i] = 0.18 + random.nextInt(3) * 0.07;
            blockH[i] = flying ? 0.22 : 0.24 + random.nextInt(3) * 0.1;
            blockU[i] = RIGHT + blockW[i];
            blockV[i] = flying ? GROUND + 0.5 + blockH[i] / 2 : GROUND + blockH[i] / 2;
            resize(blocks[i], blockW[i], blockH[i]);
            paint(blocks[i], flying ? carried : dark);
            break;
        }
        // Les eclats : au-dessus d'un obstacle au sol (il faut sauter), au ras du sol sous un obstacle qui vole, puis entre deux.
        int n = 1 + random.nextInt(3);
        for (int k = 0; k < n; k++) for (int i = 0; i < SHARDS; i++) if (!shardOn[i]) {
            shardOn[i] = true;
            shardU[i] = RIGHT + 0.2 + (k == 0 ? 0 : 0.45 + 0.3 * k);
            shardV[i] = k == 0 ? (flying ? GROUND + 0.14 : GROUND + 0.75) : GROUND + 0.14 + random.nextInt(2) * 0.45;
            shards[i].setItemStack(new ItemStack(Material.PRISMARINE_SHARD));
            break;
        }
        // L'ecart laisse toujours le temps d'un saut ; il se resserre un peu avec la vitesse.
        untilNext = 1.25 + random.nextDouble() * 0.9 + speed * 4;
    }

    @Override void onTick() {
        if (running) {
            vel -= GRAVITY;
            v += vel;
            if (v <= GROUND) { v = GROUND; vel = 0; jumps = 0; }
            untilNext -= speed;
            if (untilNext <= 0) spawn();
            speed = Math.min(0.115, speed + 0.00002);
            for (int i = 0; i < OBSTACLES; i++) {
                if (!blockOn[i]) continue;
                blockU[i] -= speed;
                if (blockU[i] < LEFT - 0.3) { blockOn[i] = false; paint(blocks[i], NONE); continue; }
                blocks[i].teleport(spot(blockU[i], blockV[i] - blockH[i] / 2, 0.04));
                if (Math.abs(blockU[i] - RUN_U) < (blockW[i] + SIZE) / 2 - 0.03 && Math.abs(blockV[i] - (v + SIZE / 2)) < (blockH[i] + SIZE) / 2 - 0.03) { crash(); break; }
            }
            for (int i = 0; i < SHARDS; i++) {
                if (!shardOn[i]) continue;
                shardU[i] -= speed;
                if (shardU[i] < LEFT - 0.2) { shardOn[i] = false; shards[i].setItemStack(new ItemStack(Material.AIR)); continue; }
                shards[i].teleport(spot(shardU[i], shardV[i], 0.05));
                if (Math.abs(shardU[i] - RUN_U) < SIZE / 2 + 0.12 && Math.abs(shardV[i] - (v + SIZE / 2)) < SIZE / 2 + 0.14) {
                    shardOn[i] = false;
                    shards[i].setItemStack(new ItemStack(Material.AIR));
                    picked++;
                    double got = plugin.weaponLevels().simulated(player, 1);
                    player.playSound(player.getLocation(), got > 0 ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, got > 0 ? 1.3f : 0.7f);
                }
            }
        }
        runner.teleport(spot(RUN_U, v, 0.06));
        WeaponLevels wl = plugin.weaponLevels();
        long wait = wl.simulationWait(player);
        String line = (drawn ? "<#3e426e>" : "<white>") + "Arme niveau " + (drawn ? "<#b02c3c>" : "<gold>") + wl.level(player) + (drawn ? "<#3e426e>" : "<white>") + "/" + wl.max(player)
                + "   " + (wl.level(player) >= wl.max(player) ? "niveau maximum"
                : wait > 0 && wl.progress(player) >= WeaponLevels.PER_LEVEL - 1 ? "prochain niveau dans " + Msg.time((int) Math.ceil(wait / 1000.0))
                : wl.progress(player) + " / " + WeaponLevels.PER_LEVEL);
        if (!line.equals(shown)) {
            shown = line;
            net.kyori.adventure.text.Component text = Msg.mm(line);
            status.text(lettered ? text.font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_texte")) : text);
        }
    }

    private void crash() {
        running = false;
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.7f, 0.7f);
        say((drawn ? "<#b02c3c>" : "<red>") + picked + " éclat" + (picked > 1 ? "s" : "") + (drawn ? "<#3e426e>" : "<white>") + " : clic pour repartir");
    }

    @Override String hint() { return "<aqua>La simulation d'Anna : clique pour sauter, ramasse les éclats, évite les obstacles."; }
}
