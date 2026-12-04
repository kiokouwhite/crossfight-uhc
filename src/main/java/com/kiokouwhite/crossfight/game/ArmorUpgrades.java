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
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ShapedRecipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Les ameliorations d'armure. On ne fabrique plus d'armure : chacun commence en fer (regle armure-depart) et fabrique
 * une "Amelioration d'armure" (8 diamants autour d'un bloc d'or). Un clic droit avec elle change une piece en fer
 * portee, tiree au hasard, en la meme piece en diamant, sans enchantement.
 *
 * Chaque joueur n'en fabrique qu'une par partie. Le lieu qui rend le service "amelioration" (la ville du chateau
 * d'Hyrule), une fois sa quete faite, en donne d'autres : Anna y garde un module d'amelioration pris dans la pierre, et
 * le tir d'Hyrule (Gridshot) l'en degage. Le module va dans l'inventaire et s'y charge en vingt minutes (dix quand le
 * lieu est renforce, quarante quand il est affaibli) ; charge, il devient une Amelioration d'armure. Un module a la fois
 * par joueur : le suivant se degage une fois le premier charge.
 *
 * Le module se charge tant que l'equipe qui l'a degage tient le lieu. Si une autre equipe lui prend sa place, sa charge
 * s'arrete, et l'equipe a cinq minutes pour reprendre le lieu (refaire la quete) ; passe ce delai, le module s'eteint et
 * disparait. Les modules se suivent par un numero (dans l'objet) : ou qu'il soit, un module se met a jour, se change en
 * amelioration ou disparait des qu'il passe dans l'inventaire d'un joueur en ligne.
 */
public final class ArmorUpgrades implements Listener {

    private static final NamespacedKey TAG = new NamespacedKey("crossfight", "amelioration_armure");
    private static final NamespacedKey MODULE = new NamespacedKey("crossfight", "module_amelioration");
    /** La charge d'un module, et le delai pour reprendre le lieu perdu, en secondes. */
    private static final int CHARGE = 20 * 60, GRACE = 5 * 60;
    /** La jauge de charge de l'objet (sa barre d'usure), en crans. */
    private static final int STEPS = 1000;

    /** Un module en charge : son numero, qui l'a degage, pour quelle equipe et de quel lieu, sa charge, le delai qui court. */
    private static final class Module {
        final UUID id, owner;
        final String team, place;
        /** En secondes, sur CHARGE. */
        double charged;
        /** Les secondes qui restent pour reprendre le lieu ; -1 tant que l'equipe le tient. */
        int grace = -1;

        Module(UUID id, UUID owner, String team, String place) {
            this.id = id;
            this.owner = owner;
            this.team = team;
            this.place = place;
        }
    }

    private final CrossfightPlugin plugin;
    private final NamespacedKey recipeKey;
    /** Par joueur : combien il en a fabrique. */
    private final Map<UUID, Integer> crafted = new HashMap<>();
    /** Les modules en charge, par numero ; ceux qui sont charges (a changer en amelioration), ceux qui se sont eteints. */
    private final Map<UUID, Module> modules = new HashMap<>();
    private final Set<UUID> ready = new HashSet<>(), dead = new HashSet<>();
    private int seconds;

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

    /** L'icone de l'amelioration (et du module), avec le pack complet (tools/build_icones.py) ; sinon, l'etoile du Nether. */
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

    private static boolean isModule(ItemStack it) { return it != null && Items.tag(it, MODULE) != null; }

    /** Une nouvelle partie : tout le monde repart avec une seule amelioration a fabriquer, et sans module. */
    public void reset() {
        crafted.clear();
        modules.clear();
        ready.clear();
        dead.clear();
    }

    /** Combien d'ameliorations ce joueur peut encore fabriquer (une par partie). */
    public int left(Player p) { return Math.max(0, 1 - crafted.getOrDefault(p.getUniqueId(), 0)); }

    /** Le lieu des ameliorations que ce joueur a debloque, ou null. */
    private String unlockedPlace(Player p) {
        for (Structures.Placed s : plugin.structures().finished(plugin.game().world())) {
            if ("amelioration".equals(plugin.places().useOf(s.name())) && plugin.quests().unlocked(p, s.name())) return s.name();
        }
        return null;
    }

    // ------------------------------------------------------------------ le module d'amelioration (Hyrule)

    /** Le module que ce joueur a en charge, ou null. */
    private Module moduleOf(Player p) {
        for (Module m : modules.values()) if (m.owner.equals(p.getUniqueId())) return m;
        return null;
    }

    /** Combien de secondes de charge par seconde : 2 quand le lieu est renforce, 1/2 quand il est affaibli. */
    private double rate() {
        int mood = plugin.placeEvents().mood("amelioration");
        return mood > 0 ? 2 : mood < 0 ? 0.5 : 1;
    }

    private static String duration(int s) {
        return s >= 60 ? s / 60 + " min " + String.format("%02d", s % 60) + " s" : s + " s";
    }

    /** Ou en est un module, en une ligne (pour la barre d'action). */
    private String status(Module m) {
        int pct = (int) Math.floor(100 * m.charged / CHARGE);
        if (m.grace >= 0) return "<red>Module en pause (" + pct + " %) : <white>reprends ta place avant " + duration(m.grace) + "<red>, sinon il s'éteint.";
        return "<aqua>Module en charge : <white>" + pct + " % <gray>(encore " + duration((int) Math.ceil((CHARGE - m.charged) / rate())) + ")";
    }

    private String placeName(String place) {
        String title = plugin.structures().title(place);
        return title == null || title.isBlank() ? place : title;
    }

    /** Le module tel qu'il est montre : dans la pierre (le tir), puis dans l'inventaire. Sa jauge (la barre d'usure) dit sa charge. */
    private ItemStack moduleItem(Module m) {
        ItemStack it = new ItemStack(Material.NETHER_STAR);
        icon(it);
        if (m != null) {
            Items.tag(it, MODULE, m.id.toString());
            dress(it, m);
        } else {
            var meta = it.getItemMeta();
            meta.displayName(Msg.mm("<!italic><aqua><bold>Module d'amélioration"));
            it.setItemMeta(meta);
        }
        return it;
    }

    /** Le nom, les lignes et la jauge d'un module, d'apres son etat. */
    private void dress(ItemStack it, Module m) {
        var meta = it.getItemMeta();
        meta.displayName(Msg.mm("<!italic><aqua><bold>Module d'amélioration" + (m.grace >= 0 ? " <red>(en pause)" : " <gray>(en charge)")));
        int pct = (int) Math.floor(100 * m.charged / CHARGE);
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        if (m.grace >= 0) {
            lore.add(Msg.mm("<!italic><red>En pause à " + pct + " % : ta place à " + placeName(m.place) + " est prise."));
            lore.add(Msg.mm("<!italic><red>Reprends-la à temps, sinon le module s'éteint."));
        } else {
            int left = (int) Math.ceil((CHARGE - m.charged) / rate() / 60.0);
            lore.add(Msg.mm("<!italic><gray>Charge : <white>" + pct + " % <gray>(encore " + left + " min environ)"));
        }
        lore.add(Msg.mm("<!italic><dark_gray>Chargé, il devient une Amélioration d'armure."));
        lore.add(Msg.mm("<!italic><dark_gray>Clic droit : où en est la charge."));
        meta.lore(lore);
        // (un objet qui s'use ne s'empile pas : le jeu refuse l'un sans l'autre)
        meta.setMaxStackSize(1);
        if (meta instanceof org.bukkit.inventory.meta.Damageable d) {
            d.setMaxDamage(STEPS);
            d.setDamage(Math.max(1, Math.min(STEPS - 1, (int) Math.round(STEPS * (1 - m.charged / CHARGE)))));
        }
        it.setItemMeta(meta);
    }

    /**
     * Un clic sur Anna, dans le lieu des ameliorations, une fois sa quete faite : le tir d'Hyrule, si le joueur n'a pas
     * deja un module en charge.
     */
    public void forge(Player p, Location npc, String place) {
        Module m = moduleOf(p);
        if (m != null) {
            Msg.send(p, "<yellow>Anna <gray>: <white>Ton module se charge encore ! Reviens quand il sera prêt, il y en a un autre dans la pierre.");
            Msg.actionBar(p, status(m));
            return;
        }
        if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        plugin.quests().puzzles().openGridshot(p, npc, moduleItem(null), who -> give(who, place));
    }

    /** La pierre a cede : le module va dans l'inventaire du joueur (a ses pieds s'il est plein) et commence a se charger. */
    private void give(Player p, String place) {
        if (moduleOf(p) != null) return;
        Module m = new Module(UUID.randomUUID(), p.getUniqueId(), plugin.quests().holderKey(p, place), place);
        modules.put(m.id, m);
        ItemStack it = moduleItem(m);
        for (ItemStack rest : p.getInventory().addItem(it).values()) p.getWorld().dropItem(p.getLocation(), rest);
        int minutes = (int) Math.round(CHARGE / rate() / 60);
        Msg.send(p, "<aqua>Module d'amélioration dégagé ! <gray>Il se charge en " + minutes + " minutes dans ton inventaire, puis devient une Amélioration d'armure.");
        Msg.send(p, "<gray>Si une autre équipe te prend ta place dans ce lieu (<gold>" + placeName(place) + "<gray>), tu as 5 minutes pour la reprendre, sinon le module s'éteint.");
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 0.8f);
        p.playSound(p.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.8f, 1.2f);
    }

    private void tell(UUID owner, String mini) {
        Player p = Bukkit.getPlayer(owner);
        if (p != null) Msg.send(p, mini);
    }

    private void tick() {
        seconds++;
        if (plugin.game().isRunning()) {
            double rate = rate();
            for (Module m : new ArrayList<>(modules.values())) {
                Player owner = Bukkit.getPlayer(m.owner);
                if (plugin.quests().held(m.team, m.place)) {
                    if (m.grace >= 0) {
                        m.grace = -1;
                        tell(m.owner, "<green>Ta place est reprise : ton module d'amélioration se charge de nouveau.");
                        if (owner != null) { owner.playSound(owner.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.4f); refresh(owner); }
                    }
                    m.charged += rate;
                    if (m.charged >= CHARGE) {
                        modules.remove(m.id);
                        ready.add(m.id);
                        if (owner != null) {
                            Msg.send(owner, "<aqua>Ton module d'amélioration est chargé : <white>c'est une Amélioration d'armure. <gray>Clic droit avec elle : une pièce en fer que tu portes passe en diamant.");
                            owner.playSound(owner.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.3f);
                            owner.playSound(owner.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
                        }
                    }
                    continue;
                }
                // La place est perdue : la charge s'arrete, le delai court.
                if (m.grace < 0) {
                    m.grace = GRACE;
                    if (owner != null) {
                        owner.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<red><bold>Module en pause"), Msg.mm("<white>5 minutes pour reprendre ta place")));
                        Msg.send(owner, "<red>Une autre équipe a pris ta place (<gold>" + placeName(m.place) + "<red>) : <white>ton module d'amélioration ne se charge plus. "
                                + "<red>Reprends-la dans les 5 minutes (refais la quête d'Anna), sinon le module s'éteint.");
                        owner.playSound(owner.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 0.8f);
                        refresh(owner);
                    }
                    continue;
                }
                if (--m.grace <= 0) {
                    modules.remove(m.id);
                    dead.add(m.id);
                    if (owner != null) {
                        Msg.send(owner, "<red>Ton module d'amélioration s'est éteint : ta place n'a pas été reprise à temps.");
                        owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 0.7f);
                    }
                    continue;
                }
                if (owner != null && (m.grace % 60 == 0 || m.grace == 30 || m.grace <= 10)) Msg.actionBar(owner, status(m));
            }
        }
        // Les objets : ceux des joueurs en ligne se mettent a jour (toutes les 30 secondes : changer l'objet tenu le fait
        // tressauter dans la main), se changent en amelioration une fois charges, disparaissent une fois eteints.
        for (Player p : Bukkit.getOnlinePlayers()) sync(p, seconds % 30 == 0);
    }

    /** Le module de ce joueur se met a jour tout de suite (il change d'etat). */
    private void refresh(Player p) { sync(p, true); }

    private void sync(Player p, boolean redress) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] all = inv.getContents();
        for (int slot = 0; slot < all.length; slot++) {
            ItemStack it = all[slot];
            if (!isModule(it)) continue;
            ItemStack now = settle(p, it, redress);
            if (now != it) inv.setItem(slot, now);
        }
        ItemStack cursor = p.getItemOnCursor();
        if (isModule(cursor)) {
            ItemStack now = settle(p, cursor, redress);
            if (now != cursor) p.setItemOnCursor(now);
        }
    }

    /** Ce que devient un module : le meme (a jour, ou tel quel), une amelioration (charge), rien (eteint, ou inconnu en partie). */
    private ItemStack settle(Player p, ItemStack it, boolean redress) {
        UUID id;
        try { id = UUID.fromString(Items.tag(it, MODULE)); } catch (IllegalArgumentException e) { return null; }
        if (ready.remove(id)) return item();
        Module m = modules.get(id);
        if (m == null) return plugin.game().isRunning() || dead.contains(id) ? null : it;
        if (!redress) return it;
        ItemStack copy = it.clone();
        dress(copy, m);
        return copy;
    }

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
        // Une amelioration ou un module est une etoile du Nether : elle ne sert pas a fabriquer une balise.
        for (ItemStack in : e.getInventory().getMatrix()) if (isUpgrade(in) || isModule(in)) { e.getInventory().setResult(null); return; }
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
        Msg.send(p, "<aqua>Amélioration d'armure fabriquée. <gray>" + (unlockedPlace(p) != null
                ? "C'était la seule à fabriquer : Anna t'en donne d'autres (<gold>" + placeName(unlockedPlace(p)) + "<gray> : un module à dégager de la pierre)."
                : "C'était la seule : un lieu de la map en donne d'autres."));
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        ItemStack held = e.getItem();
        if (isModule(held)) {
            e.setCancelled(true);
            Player p = e.getPlayer();
            sync(p, true);
            Module m = null;
            try { m = modules.get(UUID.fromString(Items.tag(held, MODULE))); } catch (IllegalArgumentException ignored) { }
            if (m != null) Msg.actionBar(p, status(m));
            return;
        }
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
