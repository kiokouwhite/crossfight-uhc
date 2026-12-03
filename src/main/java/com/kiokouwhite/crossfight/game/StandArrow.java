package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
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
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * La Fleche, un evenement aleatoire. A la minute "la-fleche-minute" (35) de chaque partie, elle a "la-fleche" % de
 * chances (10) d'arriver : "La Fleche est tombee dans <lieu>", et elle apparait a un endroit tire au sort dans ce lieu
 * (un objet au sol, qui brille et ne disparait pas).
 *
 * Qui la tient fait un clic droit pour se piquer : il perd HURT coeurs sur le coup (jamais le dernier demi-coeur), puis
 * il a WORTHY % de chances d'etre digne. Digne, il eveille un Stand : un bienfait tire au sort (Force I, Vitesse I,
 * Resistance I ou HEARTS coeurs de vie maximale), qu'il garde jusqu'a la fin de la partie. Indigne, il a l'effet
 * Wither II pendant WITHER secondes et rien d'autre. La Fleche sert USES fois, une seule par joueur.
 */
public final class StandArrow implements Listener {

    public static final int HURT = 3, WORTHY = 70, HEARTS = 3, WITHER = 10, USES = 3;
    private static final String[] STANDS = {"Force I", "Vitesse I", "Résistance I", "+" + HEARTS + " cœurs de vie maximale"};
    private static final NamespacedKey KEY = new NamespacedKey("crossfight", "stand_arrow");
    private static final NamespacedKey HEALTH = new NamespacedKey("crossfight", "stand_health");
    private static final String SOURCE = "stand";

    private final CrossfightPlugin plugin;
    /** Par joueur digne, son Stand (un rang de STANDS). */
    private final Map<UUID, Integer> stands = new HashMap<>();
    /** Ceux qui se sont deja piques, dignes ou non. */
    private final Set<UUID> pierced = new HashSet<>();
    private Item dropped;

    public StandArrow(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 20L);
    }

    /** Une nouvelle partie : plus de Fleche, plus de Stand. */
    public void reset() {
        if (dropped != null) dropped.remove();
        dropped = null;
        for (UUID id : new ArrayList<>(stands.keySet())) { Player p = Bukkit.getPlayer(id); if (p != null) strip(p); }
        stands.clear();
        pierced.clear();
    }

    /** La minute de l'evenement : il arrive peut-etre. */
    public void onMinute(int minute) {
        if (minute != plugin.game().rules().value("la-fleche-minute")) return;
        if (ThreadLocalRandom.current().nextInt(100) < plugin.game().rules().value("la-fleche")) drop();
    }

    public static ItemStack arrow(int uses) {
        ItemStack it = Items.of(Material.ARROW, "<gold><bold>La Flèche",
                List.of("<gray>Clic droit : te piquer. Tu perds " + HURT + " cœurs.", "<gray>" + WORTHY + " % de chances d'éveiller un Stand :", "<gray>un bienfait gardé jusqu'à la fin de la partie.",
                        "<dark_gray>Une seule fois par joueur. Usages restants : " + uses));
        var meta = it.getItemMeta();
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return Items.tag(it, KEY, String.valueOf(uses));
    }

    private static boolean isArrow(ItemStack it) { return it != null && Items.tag(it, KEY) != null; }

    /** La Fleche tombe dans un lieu tire au sort ; faux s'il n'y a aucun lieu sur la map. */
    public boolean drop() {
        World w = plugin.game().world();
        List<Structures.Placed> places = new ArrayList<>(plugin.structures().finished(w));
        if (places.isEmpty()) return false;
        Structures.Placed p = places.get(ThreadLocalRandom.current().nextInt(places.size()));
        Location at = plugin.places().questSpot(w, p);
        if (at == null) {
            at = new Location(w, p.x() + p.sx() / 2.0, 0, p.z() + p.sz() / 2.0);
            at.setY(w.getHighestBlockYAt(at) + 1);
        }
        if (dropped != null) dropped.remove();
        dropped = w.dropItem(at.clone().add(0, 0.5, 0), arrow(USES), i -> {
            i.setUnlimitedLifetime(true);
            i.setGlowing(true);
            i.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            i.setInvulnerable(true);
        });
        Msg.broadcast("<gold><bold>Evenement :</bold> <yellow>la Flèche. <white>Elle est tombée dans " + plugin.structures().title(p.name()) + ".");
        for (Player q : Bukkit.getOnlinePlayers()) q.playSound(q, Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1.4f);
        return true;
    }

    /** Donne au joueur le bienfait de son Stand (ou le lui rend : la mort efface les bienfaits). */
    private void grant(Player p, int stand) {
        switch (stand) {
            case 0 -> Boosts.set(p, SOURCE, new Boosts.Boost(1, 0, 0, 0));
            case 1 -> Boosts.set(p, SOURCE, new Boosts.Boost(0, 1, 0, 0));
            case 2 -> Boosts.set(p, SOURCE, new Boosts.Boost(0, 0, 1, 0));
            default -> {
                var max = p.getAttribute(Attribute.MAX_HEALTH);
                if (max != null && max.getModifier(HEALTH) == null) max.addModifier(new AttributeModifier(HEALTH, 2.0 * HEARTS, AttributeModifier.Operation.ADD_NUMBER));
            }
        }
    }

    private void strip(Player p) {
        Boosts.remove(p, SOURCE);
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) { max.removeModifier(HEALTH); if (p.getHealth() > max.getValue()) p.setHealth(max.getValue()); }
    }

    /** Le Stand dure jusqu'a la fin de la partie : il est rendu a qui l'aurait perdu (une mort, un nettoyage des bienfaits). */
    private void tick() {
        if (stands.isEmpty() || !plugin.game().isRunning()) return;
        for (var e : stands.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || p.isDead()) continue;
            if (e.getValue() < 3 ? Boosts.get(p, SOURCE) == null : p.getAttribute(Attribute.MAX_HEALTH).getModifier(HEALTH) == null) grant(p, e.getValue());
        }
    }

    /** On ne tire pas la Fleche a l'arc. */
    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (isArrow(e.getConsumable())) { e.setCancelled(true); if (e.getEntity() instanceof Player p) { p.updateInventory(); Msg.actionBar(p, "<red>La Flèche ne se tire pas : clic droit pour te piquer."); } }
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        ItemStack held = e.getItem();
        if (!isArrow(held)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!pierced.add(p.getUniqueId())) { Msg.actionBar(p, "<red>Tu t'es déjà piqué avec la Flèche."); return; }
        int uses;
        try { uses = Integer.parseInt(Items.tag(held, KEY)) - 1; } catch (NumberFormatException ex) { uses = 0; }
        p.getInventory().setItemInMainHand(uses > 0 ? arrow(uses) : null);
        p.setHealth(Math.max(1.0, p.getHealth() - 2.0 * HURT));
        p.playHurtAnimation(0);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_HIT, 1f, 0.8f);
        if (ThreadLocalRandom.current().nextInt(100) >= WORTHY) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, WITHER * 20, 1));
            p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<dark_gray><bold>Indigne"), Msg.mm("<gray>La Flèche te rejette.")));
            Msg.send(p, "<dark_gray>La Flèche te juge indigne : <gray>aucun Stand, et Wither II pendant " + WITHER + " secondes.");
            p.playSound(p, Sound.ENTITY_WITHER_HURT, 0.8f, 0.6f);
        } else {
            int stand = ThreadLocalRandom.current().nextInt(STANDS.length);
            stands.put(p.getUniqueId(), stand);
            grant(p, stand);
            p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<gold><bold>Digne"), Msg.mm("<yellow>Ton Stand s'éveille : " + STANDS[stand])));
            Msg.send(p, "<gold>La Flèche te juge digne : <yellow>ton Stand s'éveille. <white>" + STANDS[stand] + " <gray>jusqu'à la fin de la partie.");
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.5f);
            p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 60, 0.5, 0.9, 0.5, 0.08);
            Msg.broadcast("<gold>" + p.getName() + " <yellow>a éveillé un Stand.");
        }
        if (uses <= 0) Msg.send(p, "<gray>La Flèche se brise : elle a servi " + USES + " fois.");
    }
}
