package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * La Triforce, un evenement aleatoire. Au debut de chaque partie, il a "triforce" % de chances (10) d'arriver : le
 * Temple du Temps se dresse alors a l'est de la ville du chateau d'Hyrule, et la Triforce repose dans sa derniere
 * salle. Les autres parties, le temple n'est pas la : il ne reste que son terre-plein.
 *
 * Personne n'est prevenu au debut. C'est Anna qui le dit, a l'equipe qui finit la quete de la ville (Quests.grant).
 * Le premier joueur qui s'approche de la Triforce la prend : c'est annonce a tous. Ce qu'elle donne n'est pas encore
 * defini.
 *
 * Le temple fait partie du lieu "hyrule" : il est copie avec lui. A chaque debut de partie, on le recopie depuis le
 * monde d'origine du lieu (l'evenement a lieu) ou on le vide (il n'a pas lieu), quelques milliers de blocs par tick.
 */
public final class Triforce {

    private static final String PLACE = "hyrule";
    /** Le temple, dans le monde d'origine du lieu : sa boite au-dessus du terre-plein, et ou flotte la Triforce. */
    private static final int X1 = 3424, Y1 = 59, Z1 = 870, X2 = 3514, Y2 = 127, Z2 = 922;
    private static final double[] RELIC = {3491.0, 67.0, 896.5};
    private static final int PER_TICK = 12000;
    private static final NamespacedKey KEY = new NamespacedKey("crossfight", "triforce");

    private final CrossfightPlugin plugin;
    private boolean active;
    private String holder;
    private TextDisplay relic;
    private BukkitRunnable work;

    public Triforce(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 10L);
    }

    public boolean active() { return active; }

    /** La Triforce : un objet qu'on garde sur soi (elle ne donne encore rien). */
    public static ItemStack item() {
        ItemStack it = Items.of(Material.GOLD_NUGGET, "<gold><bold>Triforce", List.of("<gray>La relique des Déesses.", "<dark_gray>Son pouvoir n'est pas encore défini."));
        Items.tag(it, KEY, "1");
        return it;
    }

    /** Une nouvelle partie : le tirage. Le temple est dresse ou retire selon lui. */
    public void roll() {
        set(ThreadLocalRandom.current().nextInt(100) < plugin.game().rules().value("triforce"));
    }

    /** Fait arriver l'evenement, ou l'arrete (le tirage, et /cf triforce). Faux si la ville n'est pas sur cette map. */
    public boolean set(boolean on) {
        active = on;
        holder = null;
        if (relic != null) { relic.remove(); relic = null; }
        World w = plugin.game().world();
        Structures.Placed town = town(w);
        if (town == null) { active = false; return false; }
        temple(w, town, on);
        return true;
    }

    private Structures.Placed town(World w) {
        if (w == null) return null;
        for (Structures.Placed p : plugin.structures().placed(w)) if (p.name().equals(PLACE)) return p;
        return null;
    }

    /** Dresse le temple (une copie de celui du monde d'origine) ou le retire (de l'air), par tranches. */
    private void temple(World w, Structures.Placed town, boolean raise) {
        if (work != null) work.cancel();
        Structures.Sheet sheet = plugin.structures().sheet(PLACE);
        World from = raise && sheet != null ? plugin.structures().source(sheet) : null;
        if (raise && from == null) { plugin.getLogger().warning("Triforce : le monde d'origine de la ville n'est pas lisible, le temple reste comme il est."); return; }
        Location corner = plugin.structures().fromSource(w, town, X1, Y1, Z1);
        int ox = corner.getBlockX(), oy = corner.getBlockY(), oz = corner.getBlockZ();
        // Les chunks du temple restent charges le temps du travail, ici et dans le monde d'origine : sans cela, celui-ci,
        // ou il n'y a personne, les rechargerait a chaque tick.
        java.util.List<Runnable> release = new java.util.ArrayList<>();
        for (int cx = X1 >> 4; cx <= X2 >> 4; cx++) for (int cz = Z1 >> 4; cz <= Z2 >> 4; cz++) {
            int fx = cx, fz = cz;
            if (from != null && from.addPluginChunkTicket(fx, fz, plugin)) release.add(() -> from.removePluginChunkTicket(fx, fz, plugin));
        }
        for (int cx = ox >> 4; cx <= (ox + X2 - X1) >> 4; cx++) for (int cz = oz >> 4; cz <= (oz + Z2 - Z1) >> 4; cz++) {
            int tx = cx, tz = cz;
            if (w.addPluginChunkTicket(tx, tz, plugin)) release.add(() -> w.removePluginChunkTicket(tx, tz, plugin));
        }
        long began = System.currentTimeMillis();
        work = new BukkitRunnable() {
            int x = X1, y = Y1, z = Z1;
            @Override public synchronized void cancel() { release.forEach(Runnable::run); release.clear(); super.cancel(); }
            @Override public void run() {
                for (int n = 0; n < PER_TICK; n++) {
                    org.bukkit.block.Block to = w.getBlockAt(ox + x - X1, oy + y - Y1, oz + z - Z1);
                    if (raise) to.setBlockData(from.getBlockAt(x, y, z).getBlockData(), false);
                    else if (!to.getType().isAir()) to.setType(Material.AIR, false);
                    if (++x > X2) { x = X1; if (++z > Z2) { z = Z1; if (++y > Y2) {
                        cancel(); work = null;
                        plugin.getLogger().info("Triforce : le Temple du Temps est " + (raise ? "dresse" : "retire") + " (" + (System.currentTimeMillis() - began) + " ms).");
                        if (raise && active) show(w, town);
                        return;
                    } } }
                }
            }
        };
        work.runTaskTimer(plugin, 1L, 1L);
    }

    /** La Triforce, dans la derniere salle du temple : trois triangles d'or qui flottent. */
    private void show(World w, Structures.Placed town) {
        if (relic != null) relic.remove();
        Location at = plugin.structures().fromSource(w, town, RELIC[0], RELIC[1], RELIC[2]);
        relic = w.spawn(at, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.setGlowing(true);
            d.text(Msg.mm("<gold><bold>▲\n▲ ▲"));
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(4f, 4f, 4f), new org.joml.Quaternionf()));
        });
    }

    /** Ce qu'Anna ajoute a la fin de la quete de la ville, ou null. */
    public String word() {
        if (!active) return null;
        return holder == null
                ? "Ah, et tends l'oreille… Le Temple du Temps s'est dressé à l'est de la ville, cette fois. On dit que la Triforce y repose, dans la dernière salle !"
                : "Le Temple du Temps s'est dressé à l'est de la ville, cette fois… mais " + holder + " y a déjà pris la Triforce.";
    }

    private void tick() {
        if (!active || relic == null || !relic.isValid() || holder != null) return;
        Location at = relic.getLocation();
        at.getWorld().spawnParticle(Particle.END_ROD, at, 4, 0.6, 0.6, 0.6, 0.01);
        for (Player p : at.getWorld().getPlayers()) {
            if (p.isDead() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.getLocation().distanceSquared(at) > 3 * 3) continue;
            var cf = plugin.players().get(p);
            if (cf == null || !cf.isAlive()) continue;
            holder = p.getName();
            relic.remove();
            relic = null;
            for (ItemStack rest : p.getInventory().addItem(item()).values()) p.getWorld().dropItem(p.getLocation(), rest);
            at.getWorld().playSound(at, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f);
            at.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, at, 80, 0.8, 0.8, 0.8, 0.3);
            for (Player o : Bukkit.getOnlinePlayers()) {
                Msg.send(o, "<gold><bold>" + p.getName() + "</bold> a pris la Triforce dans le Temple du Temps.");
                o.playSound(o.getLocation(), Sound.BLOCK_BELL_RESONATE, 0.8f, 1f);
            }
            return;
        }
    }
}
