package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Les ameliorations d'armure. On ne fabrique plus d'armure : chacun commence en fer (regle armure-depart) et fabrique
 * une "Amelioration d'armure" (8 diamants autour d'un bloc d'or). Un clic droit avec elle change une piece en fer
 * portee, tiree au hasard, en la meme piece en diamant, sans enchantement.
 *
 * Chaque joueur n'en fabrique qu'une par partie. Le lieu qui rend le service "amelioration" (la ville du chateau
 * d'Hyrule), une fois sa quete faite, en ouvre une de plus tout de suite, puis une toutes les vingt minutes (dix quand
 * le lieu est renforce, quarante quand il est affaibli).
 */
public final class ArmorUpgrades implements Listener {

    private static final NamespacedKey TAG = new NamespacedKey("crossfight", "amelioration_armure");
    private static final int PERIOD = 20 * 60;

    private final CrossfightPlugin plugin;
    private final NamespacedKey recipeKey;
    /** Par joueur : combien il en a fabrique, et les secondes de privilege du lieu qu'il a accumulees (en demi-secondes). */
    private final Map<UUID, Integer> crafted = new HashMap<>();
    private final Map<UUID, Integer> earned = new HashMap<>();

    public ArmorUpgrades(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.recipeKey = new NamespacedKey(plugin, "amelioration_armure");
        ShapedRecipe r = new ShapedRecipe(recipeKey, item());
        r.shape("DDD", "DGD", "DDD");
        r.setIngredient('D', Material.DIAMOND);
        r.setIngredient('G', Material.GOLD_BLOCK);
        Bukkit.removeRecipe(recipeKey);
        Bukkit.addRecipe(r);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 20L);
    }

    public static ItemStack item() {
        ItemStack it = Items.of(Material.NETHER_STAR, "<aqua><bold>Amélioration d'armure",
                List.of("<gray>Clic droit : une pièce d'armure en fer que tu portes,", "<gray>tirée au hasard, devient en diamant."));
        // Avec le pack : son icone (tools/build_icones.py), a la place de l'etoile du Nether.
        if (com.kiokouwhite.crossfight.util.Sounds.has("icone.amelioration_armure")) {
            var meta = it.getItemMeta();
            meta.setItemModel(new NamespacedKey(com.kiokouwhite.crossfight.util.Sounds.NS, "icone/amelioration_armure"));
            it.setItemMeta(meta);
        }
        return Items.tag(it, TAG, "1");
    }

    public static boolean isUpgrade(ItemStack it) { return it != null && Items.tag(it, TAG) != null; }

    /** Une nouvelle partie : tout le monde repart avec une seule amelioration a fabriquer. */
    public void reset() { crafted.clear(); earned.clear(); }

    /** Combien d'ameliorations ce joueur peut fabriquer en tout depuis le debut de la partie. */
    public int allowance(Player p) {
        Integer half = earned.get(p.getUniqueId());
        return 1 + (half == null ? 0 : 1 + half / (2 * PERIOD));
    }

    public int left(Player p) { return Math.max(0, allowance(p) - crafted.getOrDefault(p.getUniqueId(), 0)); }

    /** Le lieu des ameliorations que ce joueur a debloque, ou null. */
    private String unlockedPlace(Player p) {
        for (Structures.Placed s : plugin.structures().finished(plugin.game().world())) {
            if ("amelioration".equals(plugin.places().useOf(s.name())) && plugin.quests().unlocked(p, s.name())) return s.name();
        }
        return null;
    }

    private void tick() {
        if (!plugin.game().isRunning() || !plugin.getConfig().getBoolean("structures.services", true)) return;
        int mood = plugin.placeEvents().mood("amelioration");
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!plugin.players().get(p).isAlive() || unlockedPlace(p) == null) continue;
            int before = allowance(p);
            // En demi-secondes : 2 par seconde d'ordinaire, 4 quand le lieu est renforce, 1 quand il est affaibli.
            earned.merge(p.getUniqueId(), mood > 0 ? 4 : mood < 0 ? 1 : 2, Integer::sum);
            if (allowance(p) > before) {
                Msg.send(p, "<aqua>Tu peux fabriquer une Amélioration d'armure de plus <gray>(8 diamants autour d'un bloc d'or).");
                p.playSound(p.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 1f, 1.2f);
            }
        }
    }

    private static boolean isArmor(ItemStack it) {
        if (it == null) return false;
        String n = it.getType().name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent e) {
        ItemStack result = e.getInventory().getResult();
        if (result == null || e.getViewers().isEmpty() || !(e.getViewers().get(0) instanceof Player p)) return;
        if (isUpgrade(result)) {
            if (plugin.game().isRunning() && left(p) <= 0) {
                e.getInventory().setResult(null);
                Msg.actionBar(p, "<red>Tu as déjà fabriqué ton Amélioration d'armure.");
            }
            return;
        }
        if (isArmor(result) && plugin.game().rules().on("ameliorations-armure")) {
            e.getInventory().setResult(null);
            Msg.actionBar(p, "<red>Les armures ne se fabriquent pas : fabrique une Amélioration d'armure (8 diamants autour d'un bloc d'or).");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!isUpgrade(e.getRecipe().getResult()) || !(e.getWhoClicked() instanceof Player p)) return;
        if (!plugin.game().isRunning()) return;
        // Une a la fois : un clic avec Maj en fabriquerait plusieurs d'un coup.
        if (e.isShiftClick() || left(p) <= 0) {
            e.setCancelled(true);
            Msg.actionBar(p, left(p) <= 0 ? "<red>Tu as déjà fabriqué ton Amélioration d'armure." : "<red>Fabrique-la d'un clic simple.");
            return;
        }
        ItemStack cursor = e.getCursor();
        if (cursor != null && !cursor.getType().isAir()) { e.setCancelled(true); return; }
        crafted.merge(p.getUniqueId(), 1, Integer::sum);
        int left = left(p);
        Msg.send(p, "<aqua>Amélioration d'armure fabriquée. <gray>" + (left > 0 ? "Tu peux encore en fabriquer " + left + "."
                : unlockedPlace(p) != null ? "La prochaine se débloque avec le temps." : "C'était la seule : un lieu de la map en débloque d'autres."));
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        ItemStack held = e.getItem();
        if (!isUpgrade(held)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        ItemStack[] armor = p.getInventory().getArmorContents();
        List<Integer> iron = new ArrayList<>();
        for (int i = 0; i < armor.length; i++) if (armor[i] != null && armor[i].getType().name().startsWith("IRON_") && isArmor(armor[i])) iron.add(i);
        if (iron.isEmpty()) {
            Msg.actionBar(p, "<red>Tu ne portes aucune pièce d'armure en fer.");
            return;
        }
        int slot = iron.get(ThreadLocalRandom.current().nextInt(iron.size()));
        Material diamond = Material.valueOf(armor[slot].getType().name().replace("IRON_", "DIAMOND_"));
        armor[slot] = new ItemStack(diamond);
        p.getInventory().setArmorContents(armor);
        held.setAmount(held.getAmount() - 1);
        String[] names = {"Tes bottes sont", "Tes jambières sont", "Ton plastron est", "Ton casque est"};
        Msg.send(p, "<aqua>" + names[slot] + " maintenant en diamant.");
        p.playSound(p.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 1f, 1f);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_DIAMOND, 1f, 1f);
        p.getWorld().spawnParticle(org.bukkit.Particle.ENCHANT, p.getLocation().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0.5);
    }
}
