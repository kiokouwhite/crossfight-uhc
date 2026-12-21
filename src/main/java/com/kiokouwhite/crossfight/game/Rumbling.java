package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Le Grand Terrassement, un evenement aleatoire. Quand un joueur elimine Eren pour de bon (sa derniere vie), il a
 * "grand-terrassement" % de chances (10) de se declencher. Des Titans se dressent aux quatre coins de la map, et toutes
 * les "terrassement-intervalle" minutes (10) un lieu de la map est detruit : un Titan s'y dresse, et son avantage est
 * perdu pour tout le monde jusqu'a la fin de la partie. Quand tous les lieux sont detruits, Eren arrive au centre de
 * la map sous sa forme du Grand Terrassement : un boss. Celui qui lui porte le dernier coup a, jusqu'a la fin de la
 * partie, l'avantage de tous les lieux de la map, detruits ou non.
 *
 * Les attaques du boss ne sont pas encore definies : il ne fait qu'encaisser (HITS coups).
 */
public final class Rumbling implements Listener {

    private static final int HITS = 300;
    private static final String TAG = "cf_terrassement";

    private final CrossfightPlugin plugin;
    private boolean active;
    private int nextIn;
    private final Set<String> destroyed = new HashSet<>();
    private final Set<UUID> allAccess = new HashSet<>();
    private final List<LivingEntity> titans = new ArrayList<>();
    private final Map<LivingEntity, Integer> visitors = new HashMap<>();
    private LivingEntity boss;
    private Location bossAt;
    private int hits;
    private final Map<UUID, Long> lastHit = new HashMap<>();
    private final BossBar bar = BossBar.bossBar(Msg.mm("<dark_red>Le Grand Terrassement"), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);

    public Rumbling(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 20L);
    }

    public boolean active() { return active; }
    public boolean destroyed(String place) { return destroyed.contains(place); }
    public boolean allAccess(Player p) { return allAccess.contains(p.getUniqueId()); }

    private int interval() { return Math.max(1, plugin.game().rules().value("terrassement-intervalle")) * 60; }

    /** Une nouvelle partie : tout s'efface. */
    public void reset() {
        stop();
        destroyed.clear();
        allAccess.clear();
    }

    /** Un joueur vient de perdre sa derniere vie : si c'etait Eren et qu'un joueur l'a tue, l'evenement se declenche peut-etre. */
    public void onEliminated(Player victim, Player killer) {
        CfPlayer cf = plugin.players().get(victim);
        if (active || killer == null || cf == null || cf.character() == null || !"eren".equals(cf.character().id())) return;
        if (ThreadLocalRandom.current().nextInt(100) < plugin.game().rules().value("grand-terrassement")) start();
    }

    public void start() {
        if (active) return;
        active = true;
        nextIn = interval();
        Msg.broadcast("<dark_red><bold>Evenement :</bold> le Grand Terrassement commence. <red>Des Titans se dressent aux quatre coins de la map : "
                + "toutes les " + interval() / 60 + " minutes, ils détruiront un lieu.");
        World w = plugin.game().world();
        for (Player p : Bukkit.getOnlinePlayers()) { p.playSound(p, Sound.ENTITY_WARDEN_ROAR, 1f, 0.5f); p.showBossBar(bar); }
        // Les quatre coins de la bordure.
        var border = w.getWorldBorder();
        // Sur un disque, les coins sont dans le vide : les Titans se dressent sur le terrain, en diagonale.
        double half = Math.min(border.getSize() / 2 - 8, 2000) * (plugin.disc().on() ? 0.5 : 1);
        for (int[] s : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            Location at = border.getCenter().clone().add(s[0] * half, 0, s[1] * half);
            at.setY(w.getHighestBlockYAt(at) + 1);
            at.setDirection(border.getCenter().toVector().subtract(at.toVector()).setY(0));
            titans.add(titan(at, "<dark_red>Titan colossal", 12));
        }
    }

    /** L'evenement s'arrete (fin de partie, ou a la main) : les Titans et le boss disparaissent ; les lieux detruits le restent. */
    public void stop() {
        active = false;
        for (LivingEntity t : titans) t.remove();
        titans.clear();
        for (LivingEntity t : visitors.keySet()) t.remove();
        visitors.clear();
        if (boss != null) boss.remove();
        boss = null;
        bossAt = null;
        for (Player p : Bukkit.getOnlinePlayers()) p.hideBossBar(bar);
    }

    private LivingEntity titan(Location at, String name, double size) {
        return at.getWorld().spawn(at, Mannequin.class, v -> {
            v.setPersistent(false);
            v.setImmovable(true);
            v.setSilent(true);
            v.setGlowing(true);
            v.setCollidable(false);
            v.addScoreboardTag(TAG);
            var skin = com.kiokouwhite.crossfight.util.Skins.profile("titan_quete");
            if (skin != null) v.setProfile(skin);
            var scale = v.getAttribute(Attribute.SCALE);
            if (scale == null) { v.registerAttribute(Attribute.SCALE); scale = v.getAttribute(Attribute.SCALE); }
            if (scale != null) scale.setBaseValue(size);
            v.customName(Msg.mm(name));
            v.setCustomNameVisible(true);
            v.setDescription(net.kyori.adventure.text.Component.empty());
        });
    }

    /** Les lieux encore debout qui rendent un service. */
    private List<Structures.Placed> standing() {
        List<Structures.Placed> out = new ArrayList<>();
        for (Structures.Placed p : plugin.structures().finished(plugin.game().world()))
            if (plugin.places().useOf(p.name()) != null && !destroyed.contains(p.name())) out.add(p);
        return out;
    }

    /** Detruit un lieu tire au sort ; faux s'il n'en reste aucun. */
    public boolean destroyNext() {
        List<Structures.Placed> left = standing();
        if (left.isEmpty()) return false;
        Structures.Placed p = left.get(ThreadLocalRandom.current().nextInt(left.size()));
        destroyed.add(p.name());
        World w = plugin.game().world();
        Location at = new Location(w, p.x() + p.sx() / 2.0, 0, p.z() + p.sz() / 2.0);
        at.setY(w.getHighestBlockYAt(at) + 1);
        // Un Titan se dresse au milieu du lieu pendant trente secondes.
        visitors.put(titan(at, "<dark_red>Titan colossal", 12), 30);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, at.clone().add(0, 6, 0), 12, 10, 6, 10, 0);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.5f);
        Msg.broadcast("<dark_red><bold>Le Grand Terrassement :</bold> <red>" + plugin.structures().title(p.name())
                + " est détruit. Son avantage est perdu. <gray>(" + (left.size() - 1) + " lieu(x) encore debout)");
        for (Player q : Bukkit.getOnlinePlayers()) q.playSound(q, Sound.ENTITY_WITHER_BREAK_BLOCK, 0.8f, 0.5f);
        return true;
    }

    /** Eren, sous sa forme du Grand Terrassement, arrive au centre de la map. */
    public void spawnBoss() {
        if (bossAt != null) return;
        World w = plugin.game().world();
        Location at = w.getWorldBorder().getCenter().clone();
        at.setY(w.getHighestBlockYAt(at) + 1);
        bossAt = at;
        hits = HITS;
        body();
        Msg.broadcast("<dark_red><bold>Tous les lieux sont détruits.</bold> <red>Eren arrive au centre de la map, en " + at.getBlockX() + " " + at.getBlockZ()
                + " : celui qui le terrasse gagne l'avantage de tous les lieux.");
        for (Player q : Bukkit.getOnlinePlayers()) q.playSound(q, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 0.5f);
    }

    /** Le corps du boss, la ou il se tient. Il disparait quand plus personne n'est pres de lui (le monde se decharge) : il reparait alors, avec les coups deja portes. */
    private void body() {
        if (boss != null && boss.isValid()) return;
        boolean near = false;
        for (Player p : bossAt.getWorld().getPlayers()) if (p.getLocation().distanceSquared(bossAt) < 128 * 128) { near = true; break; }
        if (!near) { boss = null; return; }
        boss = titan(bossAt, "<dark_red><bold>Eren, le Grand Terrassement", 16);
        var skin = com.kiokouwhite.crossfight.util.Skins.profile("eren_titan");
        if (skin != null && boss instanceof Mannequin m) m.setProfile(skin);
    }

    private void tick() {
        if (!active) return;
        if (!plugin.game().isRunning()) { stop(); return; }
        visitors.entrySet().removeIf(e -> { if (e.getValue() <= 1 || !e.getKey().isValid()) { e.getKey().remove(); return true; } e.setValue(e.getValue() - 1); return false; });
        for (Player p : Bukkit.getOnlinePlayers()) p.showBossBar(bar);
        if (bossAt != null) {
            body();
            bar.name(Msg.mm("<dark_red><bold>Eren, le Grand Terrassement</bold> <gray>- <white>" + hits + " <gray>coups"));
            bar.progress(Math.max(0f, Math.min(1f, hits / (float) HITS)));
            return;
        }
        if (--nextIn <= 0) {
            if (destroyNext()) nextIn = interval();
            if (standing().isEmpty()) { spawnBoss(); return; }
        }
        bar.name(Msg.mm("<dark_red><bold>Le Grand Terrassement</bold> <gray>- prochain lieu détruit dans <white>" + Msg.time(nextIn)));
        bar.progress(Math.max(0f, Math.min(1f, nextIn / (float) interval())));
    }

    @EventHandler
    public void onHurt(EntityDamageEvent e) {
        if (!e.getEntity().getScoreboardTags().contains(TAG)) return;
        e.setCancelled(true);
        if (boss == null || e.getEntity() != boss || !(e instanceof EntityDamageByEntityEvent by)) return;
        Player p = by.getDamager() instanceof Player pl ? pl
                : by.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player sh ? sh : null;
        if (p == null) return;
        long now = System.currentTimeMillis();
        Long last = lastHit.get(p.getUniqueId());
        if (last != null && now - last < 500) return;
        lastHit.put(p.getUniqueId(), now);
        hits--;
        boss.playHurtAnimation(0);
        boss.getWorld().playSound(boss.getLocation(), Sound.ENTITY_ZOMBIE_HURT, 2f, 0.4f);
        if (hits > 0) return;
        // Terrasse : l'avantage de tous les lieux a celui qui a porte le dernier coup.
        allAccess.add(p.getUniqueId());
        Location at = boss.getLocation();
        at.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, at.clone().add(0, 10, 0), 20, 6, 10, 6, 0);
        at.getWorld().playSound(at, Sound.ENTITY_WITHER_DEATH, 4f, 0.5f);
        stop();
        Msg.broadcast("<gold><bold>" + p.getName() + " a terrassé Eren !</bold> <yellow>Il a désormais l'avantage de tous les lieux de la map.");
    }
}
