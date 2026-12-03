package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les avantages de depart : un administrateur de partie donne a un joueur moins experimente de quoi mieux commencer.
 * Trois reglages par joueur, gardes dans config.yml (avantages.&lt;uuid&gt;) jusqu'a ce qu'on les retire :
 * <ul>
 *   <li>pommes : des pommes dorees en plus de celles de tout le monde (regle pommes-depart) ;</li>
 *   <li>armure : des pieces de l'armure de depart deja en diamant, comme apres autant d'Ameliorations d'armure
 *   (plastron, jambieres, casque, bottes, dans cet ordre) ;</li>
 *   <li>arme : le niveau auquel son arme commence (1 a 5, regle niveaux-armes).</li>
 * </ul>
 * Ils se reglent dans le menu de l'outil « Avantages » (lobby) ou par /cf avantage, et s'appliquent au lancement.
 */
public final class Advantages implements Listener {

    /** Un reglage : son nom, sa valeur sans avantage, ses bornes, son icone, ce qu'il donne. */
    public record Kind(String name, int base, int max, Material icon, String title, String help) {}

    public static final List<Kind> KINDS = List.of(
            new Kind("pommes", 0, 10, Material.GOLDEN_APPLE, "Pommes dorées en plus", "Pommes dorées en plus de celles de tout le monde"),
            new Kind("armure", 0, 4, Material.DIAMOND_CHESTPLATE, "Améliorations d'armure", "Pièces de l'armure de départ déjà en diamant"),
            new Kind("arme", 1, WeaponLevels.MAX, Material.DIAMOND_SWORD, "Niveau de l'arme", "Niveau auquel son arme commence"));

    public static Kind kind(String name) {
        for (Kind k : KINDS) if (k.name().equalsIgnoreCase(name)) return k;
        return null;
    }

    /** Les pieces changees en diamant, dans l'ordre : plastron, jambieres, casque, bottes (cases de l'armure). */
    private static final int[] ORDER = {2, 1, 3, 0};
    private static final int SIZE = 54, FIRST = 9;

    private final CrossfightPlugin plugin;

    public Advantages(CrossfightPlugin plugin) { this.plugin = plugin; }

    // ------------------------------------------------------------------ les valeurs

    public int value(UUID id, Kind k) {
        return Math.max(k.base(), Math.min(k.max(), plugin.getConfig().getInt("avantages." + id + "." + k.name(), k.base())));
    }

    public boolean any(UUID id) {
        for (Kind k : KINDS) if (value(id, k) != k.base()) return true;
        return false;
    }

    public void set(UUID id, String name, Kind k, int v) {
        v = Math.max(k.base(), Math.min(k.max(), v));
        plugin.getConfig().set("avantages." + id + "." + k.name(), v == k.base() ? null : v);
        if (any(id)) plugin.getConfig().set("avantages." + id + ".nom", name);
        else plugin.getConfig().set("avantages." + id, null);
        plugin.saveConfig();
    }

    public void clear(UUID id) {
        plugin.getConfig().set("avantages." + id, null);
        plugin.saveConfig();
    }

    /** Les joueurs qui ont un avantage : leur uuid et leur pseudo. */
    public Map<UUID, String> holders() {
        Map<UUID, String> out = new LinkedHashMap<>();
        var section = plugin.getConfig().getConfigurationSection("avantages");
        if (section != null) for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                if (any(id)) out.put(id, section.getString(key + ".nom", "?"));
            } catch (IllegalArgumentException ignored) { }
        }
        return out;
    }

    /** « +2 pommes dorées, 1 pièce en diamant, arme niveau 3 », ou « aucun ». */
    public String shown(UUID id) {
        List<String> parts = new ArrayList<>();
        int apples = value(id, KINDS.get(0)), armor = value(id, KINDS.get(1)), weapon = value(id, KINDS.get(2));
        if (apples > 0) parts.add("+" + apples + " pomme" + (apples > 1 ? "s" : "") + " dorée" + (apples > 1 ? "s" : ""));
        if (armor > 0) parts.add(armor + " pièce" + (armor > 1 ? "s" : "") + " d'armure en diamant");
        if (weapon > 1) parts.add("arme niveau " + weapon);
        return parts.isEmpty() ? "aucun" : String.join(", ", parts);
    }

    // ------------------------------------------------------------------ au lancement

    /**
     * Le depart de ce joueur : les pommes dorees de tout le monde (regle pommes-depart) plus les siennes, ses pieces
     * d'armure en diamant, le niveau de son arme. A appeler une fois son armure de depart et son arme donnees.
     */
    public void start(Player p) {
        UUID id = p.getUniqueId();
        int apples = plugin.game().rules().value("pommes-depart") + value(id, KINDS.get(0));
        if (apples > 0) p.getInventory().addItem(new ItemStack(Material.GOLDEN_APPLE, apples)).values().forEach(i -> p.getWorld().dropItem(p.getLocation(), i));
        int armor = value(id, KINDS.get(1));
        if (armor > 0) {
            ItemStack[] worn = p.getInventory().getArmorContents();
            int done = 0;
            for (int slot : ORDER) {
                if (done >= armor) break;
                if (worn[slot] == null || !worn[slot].getType().name().startsWith("IRON_")) continue;
                worn[slot] = new ItemStack(Material.valueOf(worn[slot].getType().name().replace("IRON_", "DIAMOND_")));
                done++;
            }
            p.getInventory().setArmorContents(worn);
        }
        int weapon = value(id, KINDS.get(2));
        if (weapon > 1 && plugin.game().rules().on("niveaux-armes")) plugin.weaponLevels().setLevel(p, weapon);
        if (any(id)) Msg.send(p, "<aqua>Avantage de départ : <white>" + shown(id) + "<aqua>.");
    }

    // ------------------------------------------------------------------ le menu

    private static final class Menu implements InventoryHolder {
        Inventory inv;
        /** Le joueur regle (null : la liste des joueurs), et qui est a quelle case. */
        UUID target;
        String targetName;
        final Map<Integer, UUID> slots = new LinkedHashMap<>();
        final Map<UUID, String> names = new LinkedHashMap<>();
        @Override public Inventory getInventory() { return inv; }
    }

    /** Ouvre la liste des joueurs : ceux qui sont en ligne, puis ceux qui ont un avantage sans etre la. */
    public void open(Player host) {
        Menu menu = new Menu();
        menu.inv = Bukkit.createInventory(menu, SIZE, com.kiokouwhite.crossfight.util.ChoiceMenu.window(host, "Avantages de départ", SIZE / 9));
        list(menu);
        host.openInventory(menu.inv);
        host.playSound(host.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.5f, 1.3f);
    }

    private void list(Menu menu) {
        menu.target = null;
        menu.inv.clear();
        menu.slots.clear();
        menu.names.clear();
        ItemStack pane = Items.of(Material.GRAY_STAINED_GLASS_PANE, "<gray> ", null);
        for (int i = 0; i < FIRST; i++) menu.inv.setItem(i, pane);
        menu.inv.setItem(4, Items.of(Material.NETHER_STAR, "<aqua><bold>Avantages de départ", List.of("Pour donner plus de chances à un joueur",
                "moins expérimenté : pommes dorées en plus,", "pièces d'armure en diamant, arme de plus haut niveau.", "",
                "Tout le monde commence avec <white>" + plugin.game().rules().value("pommes-depart") + "</white> pommes dorées", "(règle pommes-depart).", "", "<yellow>Clic sur un joueur <gray>: régler son avantage")));
        for (Player o : Bukkit.getOnlinePlayers()) menu.names.put(o.getUniqueId(), o.getName());
        holders().forEach(menu.names::putIfAbsent);
        int place = FIRST;
        for (var en : menu.names.entrySet()) {
            if (place >= SIZE) break;
            UUID id = en.getKey();
            boolean has = any(id);
            ItemStack head = Items.of(Material.PLAYER_HEAD, (has ? "<aqua><bold>" : "<white>") + en.getValue(),
                    List.of("Avantage : <white>" + shown(id), "", "<yellow>Clic <gray>: régler" + (has ? "   <yellow>Maj + clic droit <gray>: tout retirer" : "")));
            head.editMeta(m -> {
                if (m instanceof SkullMeta sm) sm.setOwningPlayer(Bukkit.getOfflinePlayer(id));
                if (has) m.setEnchantmentGlintOverride(true);
            });
            menu.slots.put(place, id);
            menu.inv.setItem(place++, head);
        }
    }

    private void detail(Menu menu, UUID id, String name) {
        menu.target = id;
        menu.targetName = name;
        menu.inv.clear();
        menu.slots.clear();
        ItemStack pane = Items.of(Material.GRAY_STAINED_GLASS_PANE, "<gray> ", null);
        for (int i = 0; i < SIZE; i++) if (i < 9 || i >= SIZE - 9 || i % 9 == 0 || i % 9 == 8) menu.inv.setItem(i, pane);
        ItemStack head = Items.of(Material.PLAYER_HEAD, "<aqua><bold>" + name, List.of("Avantage : <white>" + shown(id)));
        head.editMeta(m -> { if (m instanceof SkullMeta sm) sm.setOwningPlayer(Bukkit.getOfflinePlayer(id)); });
        menu.inv.setItem(4, head);
        int[] places = {20, 22, 24};
        for (int i = 0; i < KINDS.size(); i++) {
            Kind k = KINDS.get(i);
            int v = value(id, k);
            String shown = k.name().equals("pommes") ? "+" + v : k.name().equals("armure") ? v + " / 4" : "niveau " + v;
            ItemStack it = Items.of(k.icon(), "<gold>" + k.title() + " <white><bold>" + shown, List.of(k.help(), "",
                    "<yellow>Clic gauche <gray>: +1   <yellow>Clic droit <gray>: -1"));
            it.setAmount(Math.max(1, v));
            it.editMeta(m -> { m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES); if (v != k.base()) m.setEnchantmentGlintOverride(true); });
            menu.inv.setItem(places[i], it);
        }
        menu.inv.setItem(SIZE - 9, Items.of(Material.ARROW, "<white>Retour", List.of("La liste des joueurs")));
        menu.inv.setItem(SIZE - 1, Items.of(Material.BARRIER, "<red>Tout retirer", List.of("Ce joueur commence comme les autres")));
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu menu) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != menu.inv) return;
        if (!plugin.hostTools().canHost(p)) { p.closeInventory(); return; }
        int slot = e.getRawSlot();
        if (menu.target == null) {
            UUID id = menu.slots.get(slot);
            if (id == null) return;
            if (e.isShiftClick() && e.isRightClick()) { clear(id); announce(p, menu.names.get(id), id); list(menu); }
            else detail(menu, id, menu.names.get(id));
        } else {
            if (slot == SIZE - 9) list(menu);
            else if (slot == SIZE - 1) { clear(menu.target); announce(p, menu.targetName, menu.target); detail(menu, menu.target, menu.targetName); }
            else {
                int[] places = {20, 22, 24};
                for (int i = 0; i < KINDS.size(); i++) if (places[i] == slot) {
                    Kind k = KINDS.get(i);
                    set(menu.target, menu.targetName, k, value(menu.target, k) + (e.isRightClick() ? -1 : 1));
                    announce(p, menu.targetName, menu.target);
                    detail(menu, menu.target, menu.targetName);
                }
            }
        }
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, e.isRightClick() ? 0.9f : 1.3f);
    }

    /** Dit au joueur concerne, s'il est la, ou en est son avantage (les autres ne sont pas prevenus). */
    public void announce(Player host, String name, UUID id) {
        Player target = Bukkit.getPlayer(id);
        if (target != null && target != host) Msg.actionBar(target, "<aqua>Avantage de départ : <white>" + shown(id));
        Msg.actionBar(host, "<aqua>" + name + " : <white>" + shown(id));
    }
}
