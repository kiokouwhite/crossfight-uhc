package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Les doigts de Sukuna, un evenement aleatoire. A la minute "doigts-de-sukuna-minute" (25) de chaque partie, il a
 * "doigts-de-sukuna" % de chances (10) d'arriver : "doigts-de-sukuna-nombre" doigts (5) tombent chacun dans un lieu
 * tire au sort (a un endroit tire au sort sous la bordure s'il n'y a pas de lieu), et le serveur dit ou.
 *
 * Qui en ramasse un fait un clic droit pour le manger : par doigt mange, HEART coeur de vie maximale et PERCENT % de
 * degats en plus, et l'effet Wither II pendant WITHER secondes. Quand il perd une vie, ses doigts manges retombent
 * la ou il est tombe (des objets au sol, qui brillent et ne disparaissent pas) et il perd leurs bienfaits.
 */
public final class SukunaFingers implements Listener {

    public static final int HEART = 1, PERCENT = 5, WITHER = 6, MAX = 20;
    private static final NamespacedKey KEY = new NamespacedKey("crossfight", "sukuna_finger");
    private static final NamespacedKey HEALTH = new NamespacedKey("crossfight", "sukuna_health");

    private final CrossfightPlugin plugin;
    /** Par joueur, le nombre de doigts manges. */
    private final Map<UUID, Integer> eaten = new HashMap<>();
    private final List<Item> dropped = new ArrayList<>();

    public SukunaFingers(CrossfightPlugin plugin) { this.plugin = plugin; }

    /** Une nouvelle partie : plus de doigts, plus de bienfaits. */
    public void reset() {
        for (Item i : dropped) i.remove();
        dropped.clear();
        for (UUID id : new ArrayList<>(eaten.keySet())) { Player p = Bukkit.getPlayer(id); if (p != null) apply(p, 0); }
        eaten.clear();
    }

    /** La minute de l'evenement : il arrive peut-etre. */
    public void onMinute(int minute) {
        if (minute != plugin.game().rules().value("doigts-de-sukuna-minute")) return;
        if (ThreadLocalRandom.current().nextInt(100) < plugin.game().rules().value("doigts-de-sukuna")) scatter();
    }

    public static ItemStack finger() {
        ItemStack it = Items.of(Material.ROTTEN_FLESH, "<dark_red><bold>Doigt de Sukuna",
                List.of("<gray>Clic droit : le manger.", "<gray>+" + HEART + " cœur de vie maximale et +" + PERCENT + " % de dégâts par doigt mangé.",
                        "<dark_gray>Wither II pendant " + WITHER + " s. Tes doigts retombent si tu perds une vie."));
        return Items.tag(it, KEY, "1");
    }

    static boolean isFinger(ItemStack it) { return it != null && Items.tag(it, KEY) != null; }

    /** Le nombre de doigts que ce joueur a manges. */
    public int count(Player p) { return eaten.getOrDefault(p.getUniqueId(), 0); }

    private Item lay(Location at) {
        Item i = at.getWorld().dropItem(at, finger(), it -> {
            it.setUnlimitedLifetime(true);
            it.setGlowing(true);
            it.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            it.setInvulnerable(true);
        });
        dropped.add(i);
        return i;
    }

    /** Les doigts tombent sur la map, et le serveur dit ou. */
    public void scatter() {
        World w = plugin.game().world();
        int count = Math.max(1, Math.min(MAX, plugin.game().rules().value("doigts-de-sukuna-nombre")));
        List<Structures.Placed> places = new ArrayList<>(plugin.structures().finished(w));
        Collections.shuffle(places);
        List<String> where = new ArrayList<>();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int n = 0; n < count; n++) {
            Location at = null;
            if (!places.isEmpty()) {
                Structures.Placed p = places.get(n % places.size());
                at = plugin.places().questSpot(w, p);
                if (at == null) {
                    at = new Location(w, p.x() + p.sx() / 2.0, 0, p.z() + p.sz() / 2.0);
                    at.setY(w.getHighestBlockYAt(at) + 1);
                }
                // Plusieurs doigts dans le meme lieu ne tombent pas au meme endroit.
                if (n >= places.size()) at.add(r.nextInt(-6, 7), 0, r.nextInt(-6, 7));
                String title = plugin.structures().title(p.name());
                if (!where.contains(title)) where.add(title);
            } else {
                int half = Math.max(16, (int) (w.getWorldBorder().getSize() / 2) - 16);
                double x = 0, z = 0;
                for (int essai = 0; essai < 60; essai++) {
                    x = w.getWorldBorder().getCenter().getX() + r.nextInt(-half, half + 1);
                    z = w.getWorldBorder().getCenter().getZ() + r.nextInt(-half, half + 1);
                    if (plugin.disc().inside(x * 1.08, z * 1.08)) break;
                }
                at = new Location(w, x + 0.5, w.getHighestBlockYAt((int) x, (int) z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1, z + 0.5);
                where.add((int) x + " " + (int) z);
            }
            lay(at.clone().add(0, 0.5, 0));
        }
        Msg.broadcast("<dark_red><bold>Evenement :</bold> <red>les doigts de Sukuna. <white>" + count + (count > 1 ? " doigts sont tombés : " : " doigt est tombé : ") + String.join(", ", where) + ".");
        for (Player q : Bukkit.getOnlinePlayers()) q.playSound(q, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 0.6f);
    }

    /** La vie maximale du joueur, augmentee de ses doigts manges (0 : plus rien). */
    private void apply(Player p, int fingers) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        max.removeModifier(HEALTH);
        if (fingers > 0) max.addModifier(new AttributeModifier(HEALTH, 2.0 * HEART * fingers, AttributeModifier.Operation.ADD_NUMBER));
        if (p.getHealth() > max.getValue()) p.setHealth(max.getValue());
    }

    /** Le joueur vient de perdre une vie : ses doigts manges retombent la ou il est. */
    public void onLifeLost(Player p) {
        Integer n = eaten.remove(p.getUniqueId());
        if (n == null) return;
        apply(p, 0);
        for (int i = 0; i < n; i++) lay(p.getLocation().add(0, 0.5, 0));
        Structures.Placed here = plugin.structures().at(p.getLocation());
        String spot = here != null ? "dans " + plugin.structures().title(here.name()) : "en " + p.getLocation().getBlockX() + " " + p.getLocation().getBlockZ();
        Msg.broadcast("<dark_red>" + p.getName() + " <red>est tombé : " + (n > 1 ? "ses " + n + " doigts de Sukuna sont au sol " : "son doigt de Sukuna est au sol ") + spot + ".");
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        ItemStack held = e.getItem();
        if (!isFinger(held)) return;
        e.setCancelled(true);     // ce n'est pas de la chair putrefiee : on le mange d'un coup
        Player p = e.getPlayer();
        int n = count(p) + 1;
        if (n > MAX) { Msg.actionBar(p, "<red>Tu as déjà mangé les " + MAX + " doigts."); return; }
        held.setAmount(held.getAmount() - 1);
        eaten.put(p.getUniqueId(), n);
        apply(p, n);
        p.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, WITHER * 20, 1));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 1f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.5f, 0.7f);
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 40, 0.4, 0.7, 0.4, new Particle.DustOptions(org.bukkit.Color.fromRGB(120, 10, 20), 1.4f));
        Msg.send(p, "<dark_red>Tu as mangé un doigt de Sukuna <gray>(" + n + ") : <red>+" + (HEART * n) + " cœur" + (HEART * n > 1 ? "s" : "") + " de vie maximale, +" + (PERCENT * n) + " % de dégâts.");
    }

    /** Les degats du mangeur de doigts, au corps a corps comme a distance. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (eaten.isEmpty()) return;
        Player p = e.getDamager() instanceof Player q ? q : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player q ? q : null;
        if (p == null) return;
        int n = count(p);
        if (n > 0) e.setDamage(e.getDamage() * (1 + PERCENT * n / 100.0));
    }
}
