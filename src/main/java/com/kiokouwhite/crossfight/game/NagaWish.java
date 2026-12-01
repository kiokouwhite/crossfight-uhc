package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Le Voeu de Naga, un evenement aleatoire. Quand Marth obtient l'Embleme de Feu dans une Lootbox, l'evenement a
 * "voeu-de-naga" % de chances (10) de s'eveiller. Tant qu'il dure (jusqu'a la fin de la partie), chaque Lootbox
 * ouverte a "pierre-de-naga" % de chances (25) de contenir en plus une des cinq pierres de l'Embleme : Azur, Argent,
 * Gueules, Sable, Sinople (de preference une que celui qui l'ouvre n'a pas encore). Qui tient les cinq pierres fait un
 * clic droit avec l'une d'elles pour faire son voeu.
 *
 * Les bienfaits du voeu ne sont pas encore definis : pour l'instant le voeu est annonce a tous, une seule fois par
 * joueur, et les pierres restent a leur porteur (grant()).
 */
public final class NagaWish implements Listener {

    private static final String[][] STONES = {
            {"azur", "Azur", "#4a7fe0", "BLUE_DYE"}, {"argent", "Argent", "#dfe4ee", "WHITE_DYE"}, {"gueules", "Gueules", "#e04a4a", "RED_DYE"},
            {"sable", "Sable", "#7a6f8c", "BLACK_DYE"}, {"sinople", "Sinople", "#4ab86a", "GREEN_DYE"}};
    private static final NamespacedKey KEY = new NamespacedKey("crossfight", "pierre_naga");

    private final CrossfightPlugin plugin;
    private boolean active;
    private final Set<UUID> wished = new HashSet<>();

    public NagaWish(CrossfightPlugin plugin) { this.plugin = plugin; }

    public boolean active() { return active; }

    /** Une nouvelle partie : l'evenement s'eteint. */
    public void reset() { active = false; wished.clear(); }

    /** Marth vient d'obtenir l'Embleme de Feu : l'evenement s'eveille peut-etre. */
    public void onEmblem(Player marth) {
        if (active || ThreadLocalRandom.current().nextInt(100) >= plugin.game().rules().value("voeu-de-naga")) return;
        start();
    }

    public void start() {
        if (active) return;
        active = true;
        Msg.broadcast("<gold><bold>Evenement :</bold> le Voeu de Naga s'eveille. <yellow>Les Lootbox peuvent desormais contenir une des cinq pierres de l'Embleme "
                + "(Azur, Argent, Gueules, Sable, Sinople). Qui les reunit toutes peut faire un voeu.");
        for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p, Sound.BLOCK_END_PORTAL_SPAWN, 0.6f, 1.4f);
    }

    public void stop() { active = false; }

    public static ItemStack stone(int n) {
        String[] s = STONES[n];
        ItemStack it = Items.of(Material.valueOf(s[3]), "<" + s[2] + "><bold>" + s[1],
                List.of("<gray>Une des cinq pierres de l'Emblème de Feu.", "<gray>Réunis les cinq, puis clic droit : le Vœu de Naga."));
        var meta = it.getItemMeta();
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.setMaxStackSize(1);
        it.setItemMeta(meta);
        return Items.tag(it, KEY, s[0]);
    }

    public static int count() { return STONES.length; }

    private static String stoneOf(ItemStack it) { return it == null ? null : Items.tag(it, KEY); }

    private static Set<String> held(Player p) {
        Set<String> out = new HashSet<>();
        for (ItemStack it : p.getInventory().getContents()) { String s = stoneOf(it); if (s != null) out.add(s); }
        return out;
    }

    /** La pierre que cette Lootbox contient pour celui qui l'ouvre, ou null (evenement eteint, ou pas de chance). */
    public ItemStack roll(Player opener) {
        if (!active || ThreadLocalRandom.current().nextInt(100) >= plugin.game().rules().value("pierre-de-naga")) return null;
        Set<String> has = held(opener);
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < STONES.length; i++) if (!has.contains(STONES[i][0])) missing.add(i);
        int n = missing.isEmpty() ? ThreadLocalRandom.current().nextInt(STONES.length) : missing.get(ThreadLocalRandom.current().nextInt(missing.size()));
        return stone(n);
    }

    /** Ce que le voeu accorde : encore a definir. */
    private void grant(Player p) { }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        if (stoneOf(e.getItem()) == null) return;
        e.setCancelled(true);     // une pierre n'est pas une teinture : elle ne colore ni panneau ni mouton
        Player p = e.getPlayer();
        int n = held(p).size();
        if (n < STONES.length) {
            Msg.actionBar(p, "<yellow>Pierres de l'Emblème : " + n + " sur " + STONES.length + ".");
            return;
        }
        if (!wished.add(p.getUniqueId())) {
            Msg.actionBar(p, "<gray>Tu as déjà fait ton vœu.");
            return;
        }
        Msg.broadcast("<gold><bold>" + p.getName() + " a réuni les cinq pierres et fait le Vœu de Naga !");
        for (Player q : Bukkit.getOnlinePlayers()) q.playSound(q, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.9f);
        p.getWorld().spawnParticle(org.bukkit.Particle.END_ROD, p.getLocation().add(0, 1, 0), 80, 0.6, 1.0, 0.6, 0.08);
        grant(p);
        Msg.send(p, "<gray>Les bienfaits du vœu ne sont pas encore définis : tu gardes tes pierres.");
    }

    @EventHandler
    public void onInteractEntity(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (stoneOf(e.getPlayer().getInventory().getItem(e.getHand())) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix()) if (stoneOf(it) != null) { e.getInventory().setResult(null); return; }
    }
}
