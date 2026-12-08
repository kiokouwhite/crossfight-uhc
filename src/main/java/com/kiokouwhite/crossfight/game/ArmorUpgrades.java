package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.ClickType;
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
 * Chaque joueur a le droit d'en fabriquer une par partie. Le lieu qui rend le service "amelioration" (la ville du
 * chateau d'Hyrule), une fois sa quete faite, donne d'autres droits : Anna y garde un plan d'amelioration pris dans la
 * pierre, et le tir d'Hyrule (Gridshot) l'en degage. Chaque tir gagne donne le droit de fabriquer une amelioration de
 * plus (avec la meme recette) ; il ne donne pas l'objet. Les droits se cumulent.
 *
 * Apres un tir gagne, le joueur attend vingt minutes de partie avant de pouvoir rejouer (dix quand le lieu est renforce
 * par l'evenement des lieux, quarante quand il est affaibli). Un tir abandonne ne lance pas l'attente. Hors partie
 * (un administrateur qui essaie le tir), rien n'est limite : ni attente, ni compte des fabrications.
 */
public final class ArmorUpgrades implements Listener {

    private static final NamespacedKey TAG = new NamespacedKey("crossfight", "amelioration_armure");
    /** L'ancien "module d'amelioration" (un objet qui se chargeait) : il n'existe plus, ceux qui restent sont retires. */
    private static final NamespacedKey OLD_MODULE = new NamespacedKey("crossfight", "module_amelioration");

    private final CrossfightPlugin plugin;
    private final NamespacedKey recipeKey;
    /** Par joueur : combien il en a fabrique, et combien de droits de plus il a gagnes au tir. */
    private final Map<UUID, Integer> crafted = new HashMap<>(), credits = new HashMap<>();
    /** Par joueur : ce qui reste de son attente avant le prochain tir, en secondes (sur UpgradeRights.WAIT). */
    private final Map<UUID, Double> wait = new HashMap<>();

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

    /** L'icone de l'amelioration, avec le pack complet (tools/build_icones.py) ; sinon, l'etoile du Nether. */
    private static void icon(ItemStack it) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("icone.amelioration_armure")) return;
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey(com.kiokouwhite.crossfight.util.Sounds.NS, "icone/amelioration_armure"));
        it.setItemMeta(meta);
    }

    public static ItemStack item() {
        ItemStack it = Items.of(Material.NETHER_STAR, "<aqua><bold>Amélioration d'armure",
                List.of("<gray>Clic droit : une pièce d'armure en fer que tu portes,", "<gray>tirée au hasard, devient en diamant."));
        icon(it);
        return Items.tag(it, TAG, "1");
    }

    public static boolean isUpgrade(ItemStack it) { return it != null && Items.tag(it, TAG) != null; }

    private static boolean isOldModule(ItemStack it) { return it != null && Items.tag(it, OLD_MODULE) != null; }

    /** Une nouvelle partie : tout le monde repart avec une seule amelioration a fabriquer, sans droit gagne ni attente. */
    public void reset() {
        crafted.clear();
        credits.clear();
        wait.clear();
    }

    /** Combien d'ameliorations ce joueur peut encore fabriquer (game/UpgradeRights.java). */
    public int left(Player p) {
        return UpgradeRights.left(credits.getOrDefault(p.getUniqueId(), 0), crafted.getOrDefault(p.getUniqueId(), 0));
    }

    /** Le lieu des ameliorations que ce joueur a debloque, ou null. */
    private String unlockedPlace(Player p) {
        for (Structures.Placed s : plugin.structures().finished(plugin.game().world())) {
            if ("amelioration".equals(plugin.places().useOf(s.name())) && plugin.quests().unlocked(p, s.name())) return s.name();
        }
        return null;
    }

    private String placeName(String place) {
        String title = plugin.structures().title(place);
        return title == null || title.isBlank() ? place : title;
    }

    private static String plural(int n, String one, String many) { return n + " " + (n > 1 ? many : one); }

    // ------------------------------------------------------------------ le tir d'Hyrule : le droit de fabriquer

    /** Combien de secondes d'attente passent par seconde : 2 quand le lieu est renforce, 1/2 quand il est affaibli. */
    private double rate() {
        int mood = plugin.placeEvents().mood("amelioration");
        return mood > 0 ? 2 : mood < 0 ? 0.5 : 1;
    }

    /**
     * Un clic sur Anna, dans le lieu des ameliorations, une fois sa quete faite : le tir d'Hyrule, si le joueur n'attend
     * pas apres un tir gagne. La pierre montre l'icone de l'amelioration.
     */
    public void forge(Player p, Location npc, String place) {
        // Un tir gagne dont la pierre finit de ceder est compte tout de suite, avant de regarder l'attente.
        plugin.quests().puzzles().close(p);
        Double w = plugin.game().isRunning() ? wait.get(p.getUniqueId()) : null;
        if (w != null) {
            Msg.send(p, "<yellow>Anna <gray>: <white>Le forgeron taille encore le prochain plan ! Reviens dans "
                    + plural(UpgradeRights.minutes(w, rate()), "minute", "minutes") + "."
                    + (left(p) > 0 ? " <gray>En attendant, il te reste " + plural(left(p), "Amélioration d'armure", "Améliorations d'armure") + " à fabriquer." : ""));
            return;
        }
        if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        plugin.quests().puzzles().openGridshot(p, npc, item(), this::grant);
    }

    /** La pierre a cede : le joueur gagne le droit de fabriquer une amelioration de plus, et son attente commence. */
    private void grant(Player p) {
        credits.merge(p.getUniqueId(), 1, Integer::sum);
        Msg.send(p, "<aqua>Tir gagné ! <white>Tu peux fabriquer une Amélioration d'armure de plus : 8 diamants autour d'un bloc d'or."
                + (left(p) > 1 ? " <gray>(" + left(p) + " à fabriquer en tout)" : ""));
        // L'attente ne s'ecoule qu'en partie : hors partie, elle ne finirait jamais.
        if (plugin.game().isRunning()) {
            wait.put(p.getUniqueId(), (double) UpgradeRights.WAIT);
            Msg.send(p, "<gray>Prochain tir dans " + plural(UpgradeRights.minutes(UpgradeRights.WAIT, rate()), "minute", "minutes") + ".");
        }
        p.playSound(p.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.8f, 1.2f);
    }

    private void tick() {
        // L'attente compte en temps de partie.
        if (plugin.game().isRunning() && !wait.isEmpty()) {
            double rate = rate();
            for (var it = wait.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                e.setValue(e.getValue() - rate);
                if (e.getValue() > 0) continue;
                it.remove();
                Player p = Bukkit.getPlayer(e.getKey());
                // Seulement a qui peut encore y aller : en jeu, et son equipe tient toujours le lieu.
                if (p == null || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || unlockedPlace(p) == null) continue;
                Msg.send(p, "<aqua>Le tir d'Hyrule t'attend de nouveau : <white>reparle à Anna pour gagner une Amélioration d'armure de plus à fabriquer.");
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.4f);
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) purge(p);
    }

    /**
     * Retire les anciens modules d'amelioration (une partie commencee avant leur retrait). Chacun venait d'un tir gagne :
     * il est echange contre le droit de fabriquer une amelioration.
     */
    private void purge(Player p) {
        int found = 0;
        ItemStack[] all = p.getInventory().getContents();
        for (int slot = 0; slot < all.length; slot++) if (isOldModule(all[slot])) { found += all[slot].getAmount(); p.getInventory().setItem(slot, null); }
        if (isOldModule(p.getItemOnCursor())) { found += p.getItemOnCursor().getAmount(); p.setItemOnCursor(null); }
        if (found == 0) return;
        credits.merge(p.getUniqueId(), found, Integer::sum);
        Msg.send(p, "<aqua>Le Module d'amélioration n'existe plus : <white>à la place, tu peux fabriquer "
                + plural(found, "Amélioration d'armure", "Améliorations d'armure") + " de plus (8 diamants autour d'un bloc d'or).");
    }

    /** Ce qui se dit a qui n'a plus rien a fabriquer. */
    private static final String NONE_LEFT = "<red>Tu n'as plus d'Amélioration d'armure à fabriquer : gagne le tir d'Hyrule (Anna) pour en fabriquer une autre.";

    // ------------------------------------------------------------------ la fabrication, l'usage

    private static boolean isArmor(ItemStack it) {
        if (it == null) return false;
        String n = it.getType().name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent e) {
        ItemStack result = e.getInventory().getResult();
        if (result == null || e.getViewers().isEmpty() || !(e.getViewers().get(0) instanceof Player p)) return;
        // Une amelioration est une etoile du Nether : elle ne sert pas a fabriquer une balise.
        for (ItemStack in : e.getInventory().getMatrix()) if (isUpgrade(in) || isOldModule(in)) { e.getInventory().setResult(null); return; }
        if (isUpgrade(result)) {
            if (plugin.game().isRunning() && left(p) <= 0) {
                e.getInventory().setResult(null);
                Msg.actionBar(p, NONE_LEFT);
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
        // Une a la fois, d'un clic simple : avec Maj ou Ctrl+jeter, une seule fabrication comptee en donnerait plusieurs.
        boolean simple = e.getClick() == ClickType.LEFT || e.getClick() == ClickType.RIGHT;
        if (!simple || left(p) <= 0) {
            e.setCancelled(true);
            Msg.actionBar(p, left(p) <= 0 ? NONE_LEFT : "<red>Fabrique-la d'un clic simple.");
            return;
        }
        ItemStack cursor = e.getCursor();
        if (cursor != null && !cursor.getType().isAir()) { e.setCancelled(true); return; }
        crafted.merge(p.getUniqueId(), 1, Integer::sum);
        String place = unlockedPlace(p);
        Msg.send(p, "<aqua>Amélioration d'armure fabriquée. <gray>" + (left(p) > 0
                ? "Il t'en reste " + left(p) + " à fabriquer."
                : place != null ? "C'était la dernière : gagne le tir d'Anna (<gold>" + placeName(place) + "<gray>) pour en fabriquer une autre."
                : credits.getOrDefault(p.getUniqueId(), 0) > 0 ? "C'était la dernière."
                : "C'était la seule : un lieu de la map donne le droit d'en fabriquer d'autres."));
    }

    /** Le bloc Crafter ne fabrique pas d'amelioration : il passerait a cote du compte des droits. */
    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        if (isUpgrade(e.getResult())) e.setCancelled(true);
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
