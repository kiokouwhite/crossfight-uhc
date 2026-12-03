package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * La Transmission du One for All, un evenement aleatoire. A la minute "one-for-all-minute" (10) de chaque partie, il a
 * "one-for-all" % de chances (10) d'arriver : un joueur en vie tire au sort recoit le One for All. Le serveur dit
 * qu'il a un porteur, pas qui.
 *
 * Le pouvoir donne des degats en plus : START % au depart, STEP % de plus toutes les "one-for-all-palier" minutes (5),
 * CAP % au plus. Cette reserve est celle du pouvoir, pas du porteur : elle continue de grandir d'un porteur a l'autre.
 * Le porteur le donne a un allie : accroupi, main vide, deux clics droits sur lui en CONFIRM secondes. L'allie recoit
 * le pouvoir avec toute sa reserve ; le donneur en garde les braises (la reserve du moment du don, qui ne grandit
 * plus) pendant "one-for-all-braises" minutes (5). Si le porteur perd une vie sans l'avoir donne, le pouvoir est
 * perdu jusqu'a la fin de la partie.
 */
public final class OneForAll implements Listener {

    public static final int START = 10, STEP = 5, CAP = 50, CONFIRM = 5;

    private final CrossfightPlugin plugin;
    private UUID holder;
    /** La reserve du pouvoir, en % de degats, et les secondes ecoulees depuis son dernier palier. */
    private int stock, seconds;
    /** L'ancien porteur : ses braises (en %) et les secondes qu'il lui en reste. */
    private UUID former;
    private int embers, emberSeconds;
    /** Le don a confirmer : a qui, et jusqu'a quand. */
    private UUID asked;
    private long askedUntil;

    public OneForAll(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 20L);
    }

    /** Une nouvelle partie : plus de porteur. */
    public void reset() {
        holder = null; former = null; asked = null;
        stock = 0; seconds = 0; embers = 0; emberSeconds = 0;
    }

    public UUID holder() { return holder; }

    /** Les degats en plus de ce joueur, en % : la reserve du porteur, ou les braises de l'ancien porteur. */
    public int bonus(Player p) {
        if (p.getUniqueId().equals(holder)) return stock;
        if (p.getUniqueId().equals(former) && emberSeconds > 0) return embers;
        return 0;
    }

    /** La minute de l'evenement : il arrive peut-etre. */
    public void onMinute(int minute) {
        if (minute != plugin.game().rules().value("one-for-all-minute")) return;
        if (ThreadLocalRandom.current().nextInt(100) < plugin.game().rules().value("one-for-all")) award(null);
    }

    /** Donne le One for All a ce joueur, ou a un joueur en vie tire au sort ; faux s'il n'y a personne. */
    public boolean award(Player to) {
        if (to == null) {
            List<Player> alive = new ArrayList<>();
            for (Player q : Bukkit.getOnlinePlayers()) {
                CfPlayer cf = plugin.players().get(q);
                if (cf != null && cf.isAlive() && q.getGameMode() != GameMode.SPECTATOR) alive.add(q);
            }
            if (alive.isEmpty()) return false;
            to = alive.get(ThreadLocalRandom.current().nextInt(alive.size()));
        }
        holder = to.getUniqueId();
        former = null;
        stock = START;
        seconds = 0;
        Msg.broadcast("<green><bold>Evenement :</bold> <yellow>la Transmission du One for All. <white>Un joueur vient d'en hériter.");
        for (Player q : Bukkit.getOnlinePlayers()) q.playSound(q, Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.2f);
        greet(to, "<gray>Tu as hérité du pouvoir.");
        return true;
    }

    private void greet(Player p, String how) {
        p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<green><bold>One for All"), Msg.mm("<yellow>+" + stock + " % de dégâts")));
        p.playSound(p, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6f, 1.6f);
        p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 60, 0.5, 0.8, 0.5, 0.2);
        Msg.send(p, "<green><bold>One for All.</bold> " + how + " <yellow>+" + stock + " % de dégâts<gray>, et " + STEP + " % de plus toutes les "
                + plugin.game().rules().value("one-for-all-palier") + " minutes (" + CAP + " % au plus). Pour le donner à un allié : accroupi, main vide, deux clics droits sur lui."
                + " <red>Si tu perds une vie sans l'avoir donné, il est perdu.");
    }

    private void tick() {
        if (!plugin.game().isRunning()) return;
        if (former != null && emberSeconds > 0 && --emberSeconds == 0) {
            Player p = Bukkit.getPlayer(former);
            if (p != null) Msg.send(p, "<gray>Les braises du One for All se sont éteintes.");
            former = null;
        }
        if (holder == null || stock >= CAP) return;
        if (++seconds < Math.max(1, plugin.game().rules().value("one-for-all-palier")) * 60) return;
        seconds = 0;
        stock = Math.min(CAP, stock + STEP);
        Player p = Bukkit.getPlayer(holder);
        if (p != null) {
            Msg.send(p, "<green>Le One for All grandit : <yellow>+" + stock + " % de dégâts.");
            p.playSound(p, Sound.BLOCK_BEACON_AMBIENT, 1f, 1.6f);
        }
    }

    /** Le joueur vient de perdre une vie : porteur, le pouvoir est perdu ; ancien porteur, ses braises s'eteignent. */
    public void onLifeLost(Player p) {
        if (p.getUniqueId().equals(former)) { former = null; emberSeconds = 0; }
        if (!p.getUniqueId().equals(holder)) return;
        holder = null;
        Msg.broadcast("<gray>Le porteur du One for All est tombé sans l'avoir transmis : <white>le pouvoir est perdu.");
    }

    /** Le don : accroupi, main vide, deux clics droits sur un allie. */
    @EventHandler
    public void onGive(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof Player to)) return;
        Player p = e.getPlayer();
        if (!p.getUniqueId().equals(holder) || !p.isSneaking() || p.getInventory().getItemInMainHand().getType() != Material.AIR) return;
        CfPlayer me = plugin.players().get(p), cf = plugin.players().get(to);
        if (me == null || cf == null || me.team() == null || me.team() != cf.team() || !cf.isAlive()) {
            Msg.actionBar(p, "<red>Le One for All ne se donne qu'à un allié en vie.");
            return;
        }
        long now = System.currentTimeMillis();
        if (!to.getUniqueId().equals(asked) || now > askedUntil) {
            asked = to.getUniqueId();
            askedUntil = now + CONFIRM * 1000L;
            Msg.actionBar(p, "<yellow>Donner le One for All à " + to.getName() + " ? Clique encore pour confirmer.");
            return;
        }
        asked = null;
        former = p.getUniqueId();
        embers = stock;
        emberSeconds = Math.max(1, plugin.game().rules().value("one-for-all-braises")) * 60;
        holder = to.getUniqueId();
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.4f);
        Msg.send(p, "<green>Tu as transmis le One for All à <white>" + to.getName() + "<green>. <gray>Tu en gardes les braises (+" + embers + " % de dégâts) pendant "
                + plugin.game().rules().value("one-for-all-braises") + " minutes.");
        greet(to, "<white>" + p.getName() + " <gray>te l'a transmis.");
    }

    /** Les degats du porteur (et de l'ancien porteur tant qu'il a ses braises), au corps a corps comme a distance. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (holder == null && former == null) return;
        Player p = e.getDamager() instanceof Player q ? q : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player q ? q : null;
        if (p == null) return;
        int n = bonus(p);
        if (n > 0) e.setDamage(e.getDamage() * (1 + n / 100.0));
    }
}
