package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Weapons;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.item.BundleContents;
import io.papermc.paper.datacomponent.item.ItemContainerContents;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import io.papermc.paper.event.inventory.PrepareHopperTransferEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les objets qu'Anna donne au bout de la quete d'un lieu, a la place d'une recette (des Echos, et un Ancrage, Forest of
 * Hope, ou chaque membre de l'equipe recoit le sien) : l'arc (Mondstadt), le trident
 * (Chromapolis), les elytres (Laputa), le bouclier (le Village Cocorico), l'arbalete (le Pueblo), la lance (Beacon
 * Academy) et le sifflet (Forest of Hope : il rappelle les Pikmin, game/Pikmin.java). Chacun porte l'identifiant de celui a qui il a ete donne, et ne va qu'a lui, tant qu'il a le privilege du
 * lieu (game/Places.java, privilege) :
 *  - ecarte du lieu (une autre equipe a pris sa place) ou la partie finie, l'objet disparait (les elytres s'envolent, et
 *    il redescend en douceur) ; chez un autre, il disparait aussi ; personne d'autre ne le ramasse ; un seul de chaque :
 *    le dernier qu'Anna lui a donne (un d'avant, ressorti d'un coffre, disparait) ;
 *  - il ne tombe pas a la mort (ni de l'inventaire, ni de sous la souris, ni d'une grille d'artisanat, ni d'un sac ou
 *    d'une boite de Shulker) : Anna en redonne un a qui n'en a plus (ni sur lui, ni lance en l'air) ;
 *  - il ne s'use pas et n'entre dans aucune recette (etabli, crafter, enclume, meule, table de forgeron, table
 *    d'enchantement ; aucun four ne le prend, dans aucune case) ;
 *  - il ne va ni dans un sac ni dans une boite de Shulker (il y passerait a un autre, et tomberait avec eux a la mort) ;
 *    une tremie le laisse ou il est et prend ce qui suit ;
 *  - il suit le niveau d'arme de celui a qui il est (regle niveaux-armes ; sinon, le niveau 1) : Puissance de l'arc et
 *    Perforation de l'arbalete au niveau d'arme moins un ; le trident (Loyaute III) frappe d'un point de plus par
 *    niveau au-dessus du premier, en main comme lance ; le bouclier encaisse 10 coups et les elytres volent 10 secondes,
 *    deux de plus par niveau au-dessus du premier (game/EchoGauge.java). Son texte dit les chiffres de son niveau
 *    (game/EchoWords.java) ; le trident cache ceux du jeu, que les combats changent.
 * Le bouclier : chaque coup arrete (leve au clic droit, ou accroupi en Combat Test et a Bedrock) en use un, et un coup
 * revient toutes les 5 secondes sans en encaisser (le compte repart a chaque coup arrete) ; a bout, il se baisse, et
 * les boucliers ne se levent plus jusqu'au prochain coup (la barre d'action en fait le compte). Les
 * elytres : le vol use leurs secondes, et une seconde revient toutes les 5 secondes hors vol ; a bout, elles ne volent
 * plus. Ces jauges sont celles du joueur (un autre bouclier d'Anna repart de la meme), la barre de l'objet les montre,
 * et elles repartent pleines a chaque partie.
 */
public final class EchoItems implements Listener {

    /** L'objet de chaque service. */
    private static final Map<String, Material> TYPES = Map.of("arc", Material.BOW, "trident", Material.TRIDENT, "elytres", Material.ELYTRA,
            "bouclier", Material.SHIELD, "arbalete", Material.CROSSBOW, "lance", Material.IRON_SPEAR, "sifflet", Material.DISC_FRAGMENT_5);
    /**
     * Le sifflet (Forest of Hope, game/Pikmin.java) : un fragment de disque, qui ne fait rien de lui-meme au clic droit
     * et dont rien d'autre ne se sert ici, sous l'image d'une corne de chevre (une vraie corne sonnerait toute seule,
     * a 256 blocs).
     */
    private static final net.kyori.adventure.key.Key WHISTLE_LOOK = net.kyori.adventure.key.Key.key("minecraft", "goat_horn");
    private static final Map<Material, String> USES = new EnumMap<>(Material.class);
    static { TYPES.forEach((use, type) -> USES.put(type, use)); }

    /** Les degats et la vitesse du trident tels que le jeu les donne : les combats (Combat Test, Bedrock) les lisent sous ces noms. */
    private static final NamespacedKey BASE_DAMAGE = NamespacedKey.minecraft("base_attack_damage"), BASE_SPEED = NamespacedKey.minecraft("base_attack_speed");
    private static final double TRIDENT_SPEED = -2.9;
    /** Le pas de la minuterie des jauges, en ticks. */
    private static final int TICK = 5;
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final CrossfightPlugin plugin;
    /** Par service, la cle qui porte sur l'objet l'identifiant de celui a qui il a ete donne (celle des elytres d'avant). */
    private final Map<String, NamespacedKey> owners = new HashMap<>();
    /** Le lieu qui l'a donne (son dossier) : pour son texte. */
    private final NamespacedKey placeKey;
    /**
     * Le numero de l'objet, tire a chaque don ; le joueur garde (dans ses donnees, par service) celui du dernier qu'Anna
     * lui a donne : un d'avant (range dans un coffre, un sac, une boite) disparait, il n'en accumule pas.
     */
    private final NamespacedKey serialKey;
    private final Map<String, NamespacedKey> latest = new HashMap<>();
    /** La part des degats du trident qui suit le niveau d'arme : une modification a part, que les combats laissent telle quelle. */
    private final NamespacedKey bonusKey;
    /** Les jauges de chaque joueur : les coups du bouclier, les ticks de vol des elytres. */
    private final Map<UUID, EchoGauge> shieldGauges = new HashMap<>(), wingGauges = new HashMap<>();
    /** Les secondes de vol montrees en dernier a chaque joueur en vol : on ne les remontre qu'au changement. */
    private final Map<UUID, Integer> shownWings = new HashMap<>();
    /** Pareil pour le compte d'un bouclier a bout : les secondes avant le prochain coup, montrees en dernier. */
    private final Map<UUID, Integer> shownShield = new HashMap<>();
    /**
     * Ceux dont le bouclier, a bout, est tenu baisse par le temps de recharge des boucliers : le tick du serveur ou ce
     * temps-la prend fin.
     */
    private final Map<UUID, Integer> held = new HashMap<>();
    /** Ceux qui redescendent en douceur : un seul parachute a la fois. */
    private final Set<UUID> landing = new HashSet<>();

    public EchoItems(CrossfightPlugin plugin) {
        this.plugin = plugin;
        for (String use : TYPES.keySet()) {
            owners.put(use, new NamespacedKey(plugin, use));
            latest.put(use, new NamespacedKey(plugin, "anna_" + use));
        }
        this.placeKey = new NamespacedKey(plugin, "lieu_anna");
        this.serialKey = new NamespacedKey(plugin, "serie_anna");
        this.bonusKey = new NamespacedKey(plugin, "degats_anna");
        Bukkit.getScheduler().runTaskTimer(plugin, this::sweepAll, 100L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::gauges, 100L, TICK);
    }

    // ------------------------------------------------------------------ reconnaitre, donner

    /** Le service dont cet objet est l'objet d'Anna ("arc", "elytres"...), ou null. */
    public String useOf(ItemStack it) {
        if (it == null || it.isEmpty()) return null;
        String use = USES.get(it.getType());
        return use != null && it.getPersistentDataContainer().has(owners.get(use), PersistentDataType.STRING) ? use : null;
    }

    /** Vrai si c'est un objet d'Anna. */
    public boolean isEcho(ItemStack it) {
        return useOf(it) != null;
    }

    /** Vrai si c'est un objet d'Anna donne a ce joueur. */
    public boolean isEchoOf(ItemStack it, Player p) {
        return isEchoOf(it, p, null);
    }

    /** Vrai si c'est l'objet d'Anna de ce service ({@code use} null : de n'importe lequel) donne a ce joueur. */
    public boolean isEchoOf(ItemStack it, Player p, String use) {
        String u = useOf(it);
        if (u == null || use != null && !use.equals(u)) return false;
        return p.getUniqueId().toString().equals(it.getPersistentDataContainer().get(owners.get(u), PersistentDataType.STRING));
    }

    /** Vrai si Anna donne un objet pour ce service. */
    public boolean gives(String use) {
        return EchoWords.gives(use);
    }

    /**
     * Vrai si c'est le dernier objet de ce service qu'Anna a donne a ce joueur (sinon, elle lui en a redonne un depuis).
     * Sans numero chez lui (rien recu depuis), tout objet a lui compte.
     */
    private boolean current(ItemStack it, Player p, String use) {
        Long want = p.getPersistentDataContainer().get(latest.get(use), PersistentDataType.LONG);
        return want == null || want.equals(it.getPersistentDataContainer().get(serialKey, PersistentDataType.LONG));
    }

    /** Vrai si ce joueur a sur lui (inventaire, armure, seconde main, sous la souris) son objet d'Anna de ce service. */
    private boolean carries(Player p, String use) {
        for (ItemStack it : p.getInventory().getContents()) if (isEchoOf(it, p, use) && current(it, p, use)) return true;
        ItemStack cursor = p.getItemOnCursor();
        return isEchoOf(cursor, p, use) && current(cursor, p, use);
    }

    /**
     * Vrai si ce joueur a son objet d'Anna de ce service : sur lui (inventaire, armure, seconde main, sous la souris), ou,
     * pour le trident, lance (il revient).
     */
    public boolean has(Player p, String use) {
        if (carries(p, use)) return true;
        if (!"trident".equals(use)) return false;
        for (Trident t : p.getWorld().getEntitiesByClass(Trident.class))
            if (t.getShooter() instanceof Player s && s.getUniqueId().equals(p.getUniqueId()) && isEchoOf(t.getItemStack(), p, use) && current(t.getItemStack(), p, use)) return true;
        return false;
    }

    /** Vrai si ce joueur a droit a l'objet de ce service : le privilege d'un lieu de la map qui le donne. */
    public boolean allowed(Player p, String use) {
        return plugin.places().privilege(p, use);
    }

    /**
     * Anna donne a ce joueur l'objet de ce service (a ses pieds si son inventaire est plein) : a son nom, il ne va qu'a
     * lui, et suit deja son niveau d'arme. {@code giver} : qui le lui dit, ou null (le message de fin de quete le dit deja).
     */
    public void give(Player p, String use, String place, String giver) {
        Material type = TYPES.get(use);
        if (type == null) return;
        ItemStack it = new ItemStack(type);
        long serial = java.util.concurrent.ThreadLocalRandom.current().nextLong();
        it.editMeta(m -> {
            m.displayName(Msg.mm("<gold>" + EchoWords.name(use, title(place))).decoration(TextDecoration.ITALIC, false));
            m.getPersistentDataContainer().set(owners.get(use), PersistentDataType.STRING, p.getUniqueId().toString());
            m.getPersistentDataContainer().set(placeKey, PersistentDataType.STRING, place);
            m.getPersistentDataContainer().set(serialKey, PersistentDataType.LONG, serial);
        });
        if ("sifflet".equals(use)) it.setData(DataComponentTypes.ITEM_MODEL, WHISTLE_LOOK);
        // Le dernier donne : ceux d'avant ne comptent plus.
        p.getPersistentDataContainer().set(latest.get(use), PersistentDataType.LONG, serial);
        sync(p, it, use);
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItem(p.getLocation(), left);
        p.playSound(p.getLocation(), switch (use) {
            case "elytres" -> Sound.ITEM_ARMOR_EQUIP_ELYTRA;
            case "trident" -> Sound.ITEM_TRIDENT_RETURN;
            case "bouclier" -> Sound.ITEM_SHIELD_BLOCK;
            case "arbalete" -> Sound.ITEM_CROSSBOW_LOADING_END;
            case "lance" -> Sound.ITEM_SPEAR_USE;
            case "sifflet" -> Sound.BLOCK_NOTE_BLOCK_FLUTE;
            default -> Sound.ENTITY_ARROW_SHOOT;
        }, 1f, 1f);
        if (giver != null) Msg.send(p, "<yellow>" + giver + " <gray>: <white>" + EchoWords.another(use));
    }

    /** Pourquoi personne ne fabrique cet objet : Anna le donne au bout de la quete du lieu de la map qui rend ce service. */
    public String notMade(String use) {
        String place = plugin.places().placeWith(use);
        return EchoWords.notMade(use, place == null ? null : title(place));
    }

    /** Ce qu'Anna dit quand le lieu ne donne plus l'objet (il ne compte plus dans la partie) : "Le Pueblo ne donne plus..." */
    public String noMore(String use, String place) {
        return EchoWords.noMore(use, title(place));
    }

    private String title(String place) {
        String t = plugin.structures().title(place);
        return t == null || t.isBlank() ? place : t;
    }

    /** Une nouvelle partie : les jauges repartent pleines. */
    public void reset() {
        shieldGauges.clear();
        wingGauges.clear();
        shownWings.clear();
        shownShield.clear();
        held.clear();
    }

    // ------------------------------------------------------------------ le niveau d'arme

    /** Le niveau d'arme qui compte pour ce joueur (regle niveaux-armes ; sinon, le niveau 1). */
    private int level(Player p) {
        return plugin.game().rules().on("niveaux-armes") ? Math.max(1, plugin.weaponLevels().level(p)) : 1;
    }

    private EchoGauge shieldOf(Player p) {
        return shieldGauges.computeIfAbsent(p.getUniqueId(), k -> new EchoGauge(EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, level(p)), EchoGauge.REGEN_TICKS, 1));
    }

    private EchoGauge wingsOf(Player p) {
        return wingGauges.computeIfAbsent(p.getUniqueId(), k -> new EchoGauge(20 * EchoGauge.capacity(EchoGauge.SECONDS, EchoGauge.STEP, level(p)), EchoGauge.REGEN_TICKS, 20));
    }

    /**
     * L'objet d'Anna suit le niveau d'arme de celui a qui il est : Puissance, Perforation, degats du trident, capacite du
     * bouclier et des elytres ; et son texte. Vrai s'il a change (il faut alors le remettre a sa place).
     */
    private boolean sync(Player p, ItemStack it, String use) {
        int lv = level(p), up = lv - 1;
        boolean changed = false;
        switch (use) {
            case "arc" -> { if (it.getEnchantmentLevel(Enchantment.POWER) != up) { Weapons.setPower(it, up); changed = true; } }
            case "arbalete" -> changed = enchant(it, Enchantment.PIERCING, up);
            case "trident" -> changed = enchant(it, Enchantment.LOYALTY, 3) | tridentBonus(it, up) | hideAttributes(it);
            case "bouclier" -> {
                EchoGauge g = shieldOf(p);
                boolean was = g.empty();
                if (g.resize(EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, up + 1))) {
                    // Un niveau de plus alors qu'il etait a bout : il se releve tout de suite. Un niveau de moins l'a vide :
                    // a bout, comme au dernier coup.
                    if (was && !g.empty()) release(p);
                    else if (!was && g.empty()) spent(p, g);
                }
                changed = bar(it, g.cap(), g.value());
            }
            case "elytres" -> {
                EchoGauge g = wingsOf(p);
                boolean was = g.empty();
                g.resize(20 * EchoGauge.capacity(EchoGauge.SECONDS, EchoGauge.STEP, up + 1));
                changed = bar(it, g.cap() / 20, EchoGauge.seconds(g.value()));
                // Un niveau de moins les a videes en plein vol : a bout, il redescend en douceur.
                if (!was && g.empty() && p.isGliding() && isEchoOf(p.getInventory().getChestplate(), p, "elytres")) drained(p);
            }
            default -> { }
        }
        return lore(it, use, lv) | changed;
    }

    private static boolean enchant(ItemStack it, Enchantment e, int level) {
        level = Math.max(0, level);
        if (it.getEnchantmentLevel(e) == level) return false;
        it.removeEnchantment(e);
        if (level > 0) it.addUnsafeEnchantment(e, level);
        return true;
    }

    /**
     * Les degats du trident : ceux du jeu (9 en main ; les combats les ramenent aux leurs : 7 au Combat Test), plus un
     * point par niveau d'arme au-dessus du premier, a part. Lance, le point de plus vient de onTridentHit. L'infobulle du
     * jeu ne montrerait que ceux du jeu (hideAttributes) : le texte de l'objet dit ceux du combat de la partie.
     */
    private boolean tridentBonus(ItemStack it, int bonus) {
        bonus = Math.max(0, bonus);
        ItemAttributeModifiers mods = it.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        double have = 0;
        boolean base = false;
        if (mods != null) for (ItemAttributeModifiers.Entry en : mods.modifiers()) {
            if (en.modifier().getKey().equals(bonusKey)) have += en.modifier().getAmount();
            else if (en.modifier().getKey().equals(BASE_DAMAGE)) base = true;
        }
        if (base && Math.abs(have - bonus) < 1e-9) return false;
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.itemAttributes()
                .addModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(BASE_DAMAGE, EchoWords.TRIDENT_MELEE - 1.0, AttributeModifier.Operation.ADD_NUMBER,
                        EquipmentSlotGroup.MAINHAND), EquipmentSlotGroup.MAINHAND)
                .addModifier(Attribute.ATTACK_SPEED, new AttributeModifier(BASE_SPEED, TRIDENT_SPEED, AttributeModifier.Operation.ADD_NUMBER,
                        EquipmentSlotGroup.MAINHAND), EquipmentSlotGroup.MAINHAND);
        if (bonus > 0) b.addModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(bonusKey, bonus, AttributeModifier.Operation.ADD_NUMBER,
                EquipmentSlotGroup.MAINHAND), EquipmentSlotGroup.MAINHAND);
        it.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, b.build());
        return true;
    }

    /**
     * L'infobulle du jeu ne montre pas les degats et la vitesse de l'objet : ce sont ceux du jeu, et les combats (Combat
     * Test, Bedrock) frappent avec les leurs ; son texte dit les vrais. Vrai si elle a change.
     */
    private static boolean hideAttributes(ItemStack it) {
        TooltipDisplay d = it.getData(DataComponentTypes.TOOLTIP_DISPLAY);
        if (d != null && d.hiddenComponents().contains(DataComponentTypes.ATTRIBUTE_MODIFIERS)) return false;
        Set<DataComponentType> hidden = new HashSet<>();
        if (d != null) hidden.addAll(d.hiddenComponents());
        hidden.add(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(d != null && d.hideTooltip()).hiddenComponents(hidden).build());
        return true;
    }

    /** La barre de l'objet montre sa jauge : vide, il est pret a casser (des elytres ainsi ne volent plus). Vrai si elle a change. */
    private static boolean bar(ItemStack it, int cap, int left) {
        int max = EchoGauge.maxDamage(cap), damage = EchoGauge.damage(cap, left);
        Integer m = it.getData(DataComponentTypes.MAX_DAMAGE), d = it.getData(DataComponentTypes.DAMAGE);
        if (m != null && m == max && d != null && d == damage) return false;
        it.setData(DataComponentTypes.MAX_DAMAGE, max);
        it.setData(DataComponentTypes.DAMAGE, damage);
        return true;
    }

    /**
     * Le texte sous le nom : le privilege du lieu qui l'a donne, puis ce que fait l'objet a ce niveau d'arme (il change
     * avec lui, et avec le combat de la partie). Vrai s'il a change.
     */
    private boolean lore(ItemStack it, String use, int level) {
        String place = it.getPersistentDataContainer().get(placeKey, PersistentDataType.STRING);
        if (place == null) return false; // des elytres d'avant : leur texte reste
        List<String> want = new ArrayList<>(EchoWords.privilege(use, title(place)));
        want.addAll(EchoWords.scaling(use, level, plugin.game().rules().on("niveaux-armes"), plugin.game().rules().combat() == CombatMode.TEST));
        List<Component> lines = new ArrayList<>();
        for (String l : want) lines.add(Msg.mm("<gray>" + l).decoration(TextDecoration.ITALIC, false));
        List<Component> have = it.lore();
        if (have != null && have.size() == lines.size()) {
            boolean same = true;
            for (int i = 0; i < lines.size() && same; i++) same = PLAIN.serialize(have.get(i)).equals(PLAIN.serialize(lines.get(i)));
            if (same) return false;
        }
        it.lore(lines);
        return true;
    }

    /** Remet un objet a sa place (sans bruit pour l'armure et la seconde main) ; null l'enleve. */
    private static void put(Player p, int slot, ItemStack it) {
        EquipmentSlot eq = switch (slot) {
            case 36 -> EquipmentSlot.FEET;
            case 37 -> EquipmentSlot.LEGS;
            case 38 -> EquipmentSlot.CHEST;
            case 39 -> EquipmentSlot.HEAD;
            case 40 -> EquipmentSlot.OFF_HAND;
            default -> null;
        };
        if (eq != null) p.getEquipment().setItem(eq, it, true);
        else p.getInventory().setItem(slot, it);
    }

    /** Remet la barre des objets d'Anna de ce service, chez ce joueur, a sa jauge. */
    private void show(Player p, String use) {
        boolean shield = "bouclier".equals(use);
        EchoGauge g = (shield ? shieldGauges : wingGauges).get(p.getUniqueId());
        if (g == null) return;
        int cap = shield ? g.cap() : g.cap() / 20, left = shield ? g.value() : EchoGauge.seconds(g.value());
        ItemStack[] all = p.getInventory().getContents();
        for (int i = 0; i < all.length; i++) if (isEchoOf(all[i], p, use) && bar(all[i], cap, left)) put(p, i, all[i]);
        ItemStack cursor = p.getItemOnCursor();
        if (isEchoOf(cursor, p, use) && bar(cursor, cap, left)) p.setItemOnCursor(cursor);
    }

    // ------------------------------------------------------------------ chaque seconde : a qui il est

    /**
     * Chaque seconde : l'objet d'Anna disparait de chez qui n'y a pas droit (celui a qui il n'est pas ; celui qui a perdu
     * le privilege : ecarte du lieu, fin de la partie ; un deuxieme du meme), et suit le niveau d'arme de celui a qui il
     * est. Des elytres qui s'envolent en vol : il redescend en douceur.
     */
    private void sweepAll() {
        for (Player p : Bukkit.getOnlinePlayers()) sweep(p);
    }

    private void sweep(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] all = inv.getContents();
        ItemStack cursor = p.getItemOnCursor();
        boolean any = isEcho(cursor);
        for (int i = 0; i < all.length && !any; i++) any = isEcho(all[i]);
        if (!any) return;
        Map<String, Boolean> rights = new HashMap<>();
        Set<String> kept = new HashSet<>();
        // ce qui est parti : le message, et le service
        Map<String, String> gone = new LinkedHashMap<>();
        // D'abord ce qu'il porte et ce qu'il tient : c'est celui-la qu'il garde s'il en a deux (les elytres sur son dos,
        // avant celles du sac).
        int hand = inv.getHeldItemSlot();
        List<Integer> order = new ArrayList<>(List.of(38, hand, 40, 39, 37, 36));
        for (int i = 0; i < 36; i++) if (i != hand) order.add(i);
        // des elytres d'Anna parties de son dos
        boolean worn = false;
        for (int i : order) {
            if (i >= all.length) continue;
            String use = useOf(all[i]);
            if (use == null) continue;
            String why = verdict(p, all[i], use, rights, kept);
            if (why == null) {
                if (sync(p, all[i], use)) put(p, i, all[i]);
                continue;
            }
            put(p, i, null);
            gone.putIfAbsent(why, use);
            if (i == 38 && "elytres".equals(use)) worn = true;
        }
        String use = useOf(cursor);
        if (use != null) {
            String why = verdict(p, cursor, use, rights, kept);
            if (why == null) { if (sync(p, cursor, use)) p.setItemOnCursor(cursor); }
            else { p.setItemOnCursor(null); gone.putIfAbsent(why, use); }
        }
        if (gone.isEmpty()) return;
        boolean flew = false, vanished = false;
        for (Map.Entry<String, String> e : gone.entrySet()) {
            Msg.send(p, e.getKey());
            if ("elytres".equals(e.getValue())) flew = true; else vanished = true;
        }
        if (flew) p.playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1f, 1.3f);
        if (vanished) p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
        // Ses elytres envolees en vol, en l'air, ou la-haut sur l'ile (on n'y monte qu'en volant) : il redescend en douceur.
        // Pareil s'il volait avec des elytres d'Anna qui n'etaient pas les siennes.
        if (gone.containsKey(EchoWords.lost("elytres")) && (p.isGliding() || !p.isOnGround() || aloft(p)) || worn && p.isGliding()) softLanding(p);
    }

    /**
     * Pourquoi l'objet part (le message), ou null s'il reste : il est a lui, il en a le privilege, c'est le dernier
     * qu'Anna lui a donne, et le premier sur lui.
     */
    private String verdict(Player p, ItemStack it, String use, Map<String, Boolean> rights, Set<String> kept) {
        if (!isEchoOf(it, p, use)) return EchoWords.stray(use);
        if (!rights.computeIfAbsent(use, u -> allowed(p, u))) return EchoWords.lost(use);
        if (!current(it, p, use)) return EchoWords.replaced(use);
        if (!kept.add(use)) return EchoWords.extra(use);
        return null;
    }

    // ------------------------------------------------------------------ les jauges : bouclier, elytres

    /**
     * Tous les 5 ticks : les coups du bouclier reviennent (5 secondes apres le dernier coup arrete, puis toutes les 5
     * secondes) ; le vol use les secondes des elytres, le repos les rend.
     */
    private void gauges() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            EchoGauge s = shieldGauges.get(id);
            if (s != null) {
                boolean was = s.empty();
                if (s.rest(TICK)) {
                    show(p, "bouclier");
                    if (!s.empty()) held.remove(id);
                    // Un coup revient alors qu'il etait a bout : il peut de nouveau le lever, la barre d'action le dit.
                    if (was && !s.empty()) {
                        shownShield.remove(id);
                        if (holdsShield(p)) Msg.actionBar(p, EchoWords.shieldLeft(s.value(), s.cap()));
                    }
                }
                if (s.empty()) {
                    hold(p, s);
                    countdown(p, s, false);
                }
            }
            EchoGauge w = wingGauges.get(id);
            if (w != null) fly(p, w);
        }
    }

    /**
     * Un coup arrete par le bouclier d'Anna de ce joueur (leve au clic droit, ou accroupi en Combat Test et a Bedrock :
     * listener/CombatTestListener.java, listener/BedrockCombatListener.java) : il en use un. A bout, il se baisse.
     */
    public void shieldBlocked(Player v, ItemStack shield) {
        if (!isEchoOf(shield, v, "bouclier")) return;
        EchoGauge g = shieldOf(v);
        // Deja a bout (un niveau d'arme de moins vient de le vider) : le coup passe, mais il se baisse aussitot.
        boolean took = g.use(1) > 0;
        // Au tick suivant : le jeu finit d'abord de parer le coup avec le bouclier leve (le recul de l'attaquant).
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!v.isOnline()) return;
            if (took) show(v, "bouclier");
            if (!g.empty()) {
                if (took) Msg.actionBar(v, EchoWords.shieldLeft(g.value(), g.cap()));
                return;
            }
            spent(v, g);
        });
    }

    /** Le bouclier d'Anna de ce joueur est a bout : il se baisse, et les boucliers ne se levent plus jusqu'au prochain coup. */
    private void spent(Player v, EchoGauge g) {
        if (isEchoOf(v.getActiveItem(), v, "bouclier")) v.clearActiveItem();
        hold(v, g);
        v.getWorld().playSound(v.getLocation(), Sound.ITEM_SHIELD_BREAK, 1f, 1f);
        countdown(v, g, true);
    }

    /**
     * Le compte d'un bouclier a bout, dans la barre d'action : "un coup revient dans 5 s", puis 4, 3... Il suit la jauge
     * (la barre d'action ne reste que quelques secondes) tant qu'il tient son bouclier d'Anna ; {@code now} : le montrer
     * tout de suite (il vient d'etre vide).
     */
    private void countdown(Player p, EchoGauge g, boolean now) {
        int left = Math.max(1, EchoGauge.seconds(g.untilNext()));
        Integer shown = shownShield.put(p.getUniqueId(), left);
        if (now || (shown == null || shown != left) && holdsShield(p)) Msg.actionBar(p, EchoWords.shieldSpent(left));
    }

    /** Vrai s'il tient son bouclier d'Anna, en main ou en seconde main. */
    private boolean holdsShield(Player p) {
        return isEchoOf(p.getInventory().getItemInMainHand(), p, "bouclier") || isEchoOf(p.getInventory().getItemInOffHand(), p, "bouclier");
    }

    /**
     * Le bouclier a bout reste baisse jusqu'au prochain coup : le temps de recharge des boucliers (celui du jeu, qui les
     * tient tous) court jusque-la. Il n'est jamais raccourci (une hache peut l'avoir allonge).
     */
    private void hold(Player p, EchoGauge g) {
        int ticks = g.untilNext();
        if (ticks <= 0 || !carries(p, "bouclier")) return;
        held.put(p.getUniqueId(), Bukkit.getCurrentTick() + ticks);
        if (p.getCooldown(Material.SHIELD) < ticks) p.setCooldown(Material.SHIELD, ticks);
    }

    /**
     * Le bouclier n'est plus a bout avant l'heure (un niveau d'arme de plus) : il se releve tout de suite. Seulement le
     * temps que hold a mis : une hache qui l'a allonge garde le sien.
     */
    private void release(Player p) {
        Integer end = held.remove(p.getUniqueId());
        if (end != null && p.getCooldown(Material.SHIELD) <= end - Bukkit.getCurrentTick() + 1) p.setCooldown(Material.SHIELD, 0);
    }

    /** Les elytres d'Anna en vol : chaque tick de vol use la jauge ; hors vol, elle revient. A bout, il redescend en douceur. */
    private void fly(Player p, EchoGauge g) {
        UUID id = p.getUniqueId();
        if (!p.isGliding() || !isEchoOf(p.getInventory().getChestplate(), p, "elytres")) {
            shownWings.remove(id);
            int before = EchoGauge.seconds(g.value());
            if (!p.isGliding() && g.rest(TICK) && EchoGauge.seconds(g.value()) != before) show(p, "elytres");
            return;
        }
        int took = g.use(TICK);
        int left = EchoGauge.seconds(g.value());
        Integer shown = shownWings.put(id, left);
        if (shown == null || shown != left) {
            show(p, "elytres");
            Msg.actionBar(p, "<yellow>Élytres : <white>" + left + " s");
            if (left == 3) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.6f);
        }
        if (!g.empty()) return;
        if (took > 0) { drained(p); return; }
        // Deja a bout (des elytres vides passees sur le dos en vol) : il ne vole plus, et redescend en douceur, sans le
        // lui redire.
        p.setGliding(false);
        shownWings.remove(id);
        softLanding(p);
    }

    /** Les elytres d'Anna de ce joueur sont a bout en plein vol : le vol s'arrete, et il redescend en douceur. */
    private void drained(Player p) {
        p.setGliding(false);
        shownWings.remove(p.getUniqueId());
        p.playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1f, 0.8f);
        Msg.send(p, EchoWords.wingsSpent());
        softLanding(p);
    }

    /** Vrai si ce joueur est au-dessus d'une ile volante, plus haut que le bord de son gouffre : sur l'ile, ou en l'air. */
    private boolean aloft(Player p) {
        Structures.Placed s = plugin.structures().at(p.getLocation());
        return s != null && plugin.structures().floating(s) && p.getLocation().getY() > plugin.structures().rim(s) + 8;
    }

    /**
     * Celui dont les elytres viennent de s'envoler (ou sont a bout) tombe lentement, jusqu'a toucher le sol ou l'eau
     * (trois minutes au plus), ou jusqu'a ce qu'il revole. Tant qu'il est au-dessus d'une ile volante (debout sur l'ile, ou
     * en l'air), le parachute reste pret, sans limite de temps : il joue des qu'il quitte le sol, pour qu'il puisse
     * sauter de l'ile sans s'ecraser au fond du gouffre.
     */
    private void softLanding(Player p) {
        if (!landing.add(p.getUniqueId())) return;
        new BukkitRunnable() {
            int n = 0, runs = 0;
            @Override public void run() {
                if (!p.isOnline() || p.isDead()) { stop(); return; }
                // Il revole (des elytres de nouveau pretes) : plus de parachute. (Pas au premier passage : le jeu ne
                // l'arrete qu'au tick qui suit l'envol de ses elytres.)
                if (runs++ > 0 && p.isGliding()) { stop(); return; }
                boolean high = aloft(p);
                if (!high && (n++ > 360 || n > 2 && (p.isOnGround() || p.isInWater()))) { stop(); return; }
                if (high && p.isOnGround()) return;
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 30, 0, false, false, true));
            }
            private void stop() {
                landing.remove(p.getUniqueId());
                cancel();
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    // ------------------------------------------------------------------ les evenements

    /** Le bouclier d'Anna leve au clic droit a arrete un coup (l'epee qui pare, en 1.7 et 1.8, ne compte pas). */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlock(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        if (!e.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING) || e.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) >= 0) return;
        ItemStack active = v.getActiveItem();
        if (isEchoOf(active, v, "bouclier")) shieldBlocked(v, active);
    }

    /** Le trident d'Anna lance frappe aussi d'un point de plus par niveau d'arme au-dessus du premier, avant les armures du plugin. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTridentHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Trident t) || !(t.getShooter() instanceof Player owner)) return;
        if (!isEchoOf(t.getItemStack(), owner, "trident") || !current(t.getItemStack(), owner, "trident")) return;
        int bonus = level(owner) - 1;
        if (bonus > 0) e.setDamage(e.getDamage() + bonus);
    }

    /** Des elytres d'Anna a bout ne s'ouvrent pas (leur barre le dit deja au jeu ; ceci au cas ou elle ne serait pas a jour). */
    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent e) {
        if (!e.isGliding() || !(e.getEntity() instanceof Player p) || !isEchoOf(p.getInventory().getChestplate(), p, "elytres")) return;
        EchoGauge g = wingGauges.get(p.getUniqueId());
        if (g != null && g.empty()) e.setCancelled(true);
    }

    /**
     * Il ne se ramasse que par celui a qui il est, tant qu'il en a le privilege, que c'est le dernier qu'Anna lui a donne,
     * et qu'il n'en a pas deja un sur lui.
     */
    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        ItemStack it = e.getItem().getItemStack();
        String use = useOf(it);
        if (use == null) return;
        if (!(e.getEntity() instanceof Player p) || !isEchoOf(it, p, use) || !allowed(p, use) || !current(it, p, use) || carries(p, use)) e.setCancelled(true);
    }

    /** Une tremie (ou un wagon a tremie) ne le ramasse pas non plus. */
    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryPickupItemEvent e) {
        if (isEcho(e.getItem().getItemStack())) e.setCancelled(true);
    }

    /** Pareil pour le trident d'Anna lance (Loyaute : il revient a celui qui l'a lance). */
    @EventHandler(ignoreCancelled = true)
    public void onTridentPickup(PlayerPickupArrowEvent e) {
        if (!(e.getArrow() instanceof Trident t)) return;
        ItemStack it = t.getItemStack();
        if (!"trident".equals(useOf(it))) return;
        Player p = e.getPlayer();
        if (!isEchoOf(it, p, "trident")) {
            e.setCancelled(true);
            // Celui qui l'a lance sans qu'il soit a lui : Loyaute le ramene sur lui, il disparait. Un passant (celui qui l'a
            // lance est parti) le laisse ou il est.
            if (!(t.getShooter() instanceof Player s) || !s.getUniqueId().equals(p.getUniqueId())) return;
        }
        String why = !isEchoOf(it, p, "trident") ? EchoWords.stray("trident") : !allowed(p, "trident") ? EchoWords.lost("trident")
                : !current(it, p, "trident") ? EchoWords.replaced("trident") : carries(p, "trident") ? EchoWords.extra("trident") : null;
        if (why == null) return;
        // Il ne le reprend pas : le trident disparait (sinon, Loyaute le tiendrait suspendu sur celui qui l'a lance).
        e.setCancelled(true);
        t.remove();
        Msg.send(p, why);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
    }

    /**
     * A sa mort, il ne tombe pas : personne d'autre ne s'en servirait (Anna en redonne un a qui n'en a plus). Ce qui tombe
     * de l'inventaire, c'est la liste du jeu : on l'en retire en dernier (apres ceux qui y ajoutent, comme le butin
     * double de Hano), et on le retire aussi des sacs et des boites de Shulker qui y sont (il n'y entre plus, mais un
     * d'avant pourrait en tenir un). Sans keepInventory, le jeu vide ensuite l'inventaire : l'objet disparait avec lui.
     * Avec keepInventory, la liste est vide et il le garde : Anna ne lui en redonne pas (il l'a deja).
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isEcho);
        for (ListIterator<ItemStack> i = e.getDrops().listIterator(); i.hasNext(); ) {
            ItemStack purged = withoutEchoes(i.next(), 0);
            if (purged != null) i.set(purged);
        }
    }

    /**
     * Sous la souris ou dans la petite grille de son inventaire (ouvert, touche E), il n'est pas dans cette liste, et le
     * jeu ne ferme pas cet inventaire-la a la mort : il le retrouverait au retour. On l'en retire, une fois la mort
     * acquise (avec keepInventory, il retourne dans l'inventaire ; s'il est plein, il disparait et Anna en redonne un).
     * Un autre menu ouvert (coffre, etabli, enclume), le jeu le ferme apres cet evenement : ce qui en tombe disparait
     * (onSpawn).
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeathHands(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        List<ItemStack> taken = new ArrayList<>();
        ItemStack cursor = p.getItemOnCursor();
        if (isEcho(cursor)) {
            taken.add(cursor);
            p.setItemOnCursor(null);
        }
        if (p.getOpenInventory().getType() == InventoryType.CRAFTING && p.getOpenInventory().getTopInventory() instanceof CraftingInventory grid) {
            ItemStack[] matrix = grid.getMatrix();
            boolean changed = false;
            for (int k = 0; k < matrix.length; k++) if (isEcho(matrix[k])) {
                taken.add(matrix[k]);
                matrix[k] = null;
                changed = true;
            }
            if (changed) grid.setMatrix(matrix);
        }
        if (e.getKeepInventory() && !taken.isEmpty()) p.getInventory().addItem(taken.toArray(ItemStack[]::new));
    }

    /**
     * Ce qui ne passe pas par cette liste tombe quand meme : l'objet sous la souris, ou dans une grille (etabli, enclume,
     * meule...), quand le jeu ferme le menu ouvert sur un joueur mort. L'objet d'Anna qui tombe ainsi pendant que
     * celui a qui il est est mort disparait.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawn(ItemSpawnEvent e) {
        ItemStack it = e.getEntity().getItemStack();
        String use = useOf(it);
        if (use == null) return;
        Player p;
        try {
            p = Bukkit.getPlayer(UUID.fromString(it.getPersistentDataContainer().get(owners.get(use), PersistentDataType.STRING)));
        } catch (IllegalArgumentException | NullPointerException ex) { return; }
        if (p != null && p.isDead()) e.setCancelled(true);
    }

    /** Il ne s'use pas : sa barre montre sa jauge, pas son usure. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onWear(PlayerItemDamageEvent e) {
        if (isEcho(e.getItem())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMend(PlayerItemMendEvent e) {
        if (isEcho(e.getItem())) e.setCancelled(true);
    }

    /**
     * Aucune recette avec lui : deux objets d'Anna repares ensemble (la recette du jeu, a l'etabli ou dans un crafteur)
     * en feraient un ordinaire, a personne ; l'enclume, la meule, la table de forgeron et la table d'enchantement le
     * changeraient.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix()) if (isEcho(it)) { e.getInventory().setResult(null); return; }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        if (!(e.getBlock().getState() instanceof org.bukkit.block.Crafter c)) return;
        for (ItemStack it : c.getInventory().getContents()) if (isEcho(it)) { e.setCancelled(true); return; }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PrepareAnvilEvent e) {
        if (isEcho(e.getInventory().getFirstItem()) || isEcho(e.getInventory().getSecondItem())) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGrindstone(PrepareGrindstoneEvent e) {
        if (isEcho(e.getInventory().getUpperItem()) || isEcho(e.getInventory().getLowerItem())) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSmithing(PrepareSmithingEvent e) {
        if (isEcho(e.getInventory().getInputEquipment()) || isEcho(e.getInventory().getInputMineral()) || isEcho(e.getInventory().getInputTemplate())) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEnchantTable(PrepareItemEnchantEvent e) {
        if (isEcho(e.getItem())) e.setCancelled(true);
    }

    /**
     * Un four (fourneau, haut fourneau, fumoir) ne le prend dans aucune case : ni pose a la souris, ni par clic
     * maj, ni glisse, ni echange avec la barre (touche chiffre, seconde main). Il ne le fondrait pas (la lance de fer en
     * pepite) et ne le brulerait pas (l'arc et l'arbalete sont du combustible), mais le combustible, lui, brulerait pour
     * rien. Une boite de Shulker non plus : il y passerait a un autre, et tomberait avec elle a la mort. Pas plus dans
     * un sac qui le contient (un d'avant).
     * <p>
     * Au clic maj, un four ne prend que ce qu'il fond ou ce qui brule : le reste (les elytres, le trident, le bouclier)
     * passe de l'inventaire a la barre, comme pour tout objet, et ce clic-la reste permis.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onContainerClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        boolean furnace = top instanceof FurnaceInventory;
        if (!furnace && top.getType() != InventoryType.SHULKER_BOX || e.getClickedInventory() == null) return;
        ItemStack moved = null;
        if (e.getRawSlot() < top.getSize()) {
            // Ce qui arrive dans la case du haut : sous la souris (ou dans le sac sous la souris), ou de la barre, ou de
            // la seconde main.
            if (echoIn(e.getCursor()) != null) moved = e.getCursor();
            else if (e.getHotbarButton() >= 0) moved = e.getWhoClicked().getInventory().getItem(e.getHotbarButton());
            else if (e.getClick() == ClickType.SWAP_OFFHAND) moved = e.getWhoClicked().getInventory().getItemInOffHand();
        } else if (e.isShiftClick()) {
            moved = e.getCurrentItem();
            if (furnace && moved != null && !moved.isEmpty() && !((FurnaceInventory) top).canSmelt(moved) && !((FurnaceInventory) top).isFuel(moved))
                moved = null;
        }
        ItemStack echo = echoIn(moved);
        if (echo == null) return;
        e.setCancelled(true);
        if (e.getWhoClicked() instanceof Player p) Msg.actionBar(p, furnace ? EchoWords.noFurnace(useOf(echo)) : EchoWords.noShulker(useOf(echo)));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onContainerDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        boolean furnace = top instanceof FurnaceInventory;
        if (!furnace && top.getType() != InventoryType.SHULKER_BOX) return;
        ItemStack echo = echoIn(e.getOldCursor());
        if (echo == null) return;
        for (int slot : e.getRawSlots()) if (slot < top.getSize()) {
            e.setCancelled(true);
            if (e.getWhoClicked() instanceof Player p) Msg.actionBar(p, furnace ? EchoWords.noFurnace(useOf(echo)) : EchoWords.noShulker(useOf(echo)));
            return;
        }
    }

    /**
     * Il ne va pas dans un sac : ni le sac tenu a la souris pose sur lui, ni lui tenu a la souris pose sur un sac (le clic
     * gauche ; c'est le seul qui remplit un sac, et il ne fait rien d'autre sur un sac, refuse ou pas). Dans un
     * inventaire, un coffre, n'importe quel menu.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBundleClick(InventoryClickEvent e) {
        if (e.getClick() != ClickType.LEFT && !intoBundle(e.getAction())) return;
        ItemStack cursor = e.getCursor(), current = e.getCurrentItem();
        ItemStack echo = bundle(cursor) ? echoIn(current) : bundle(current) ? echoIn(cursor) : null;
        if (echo == null) return;
        e.setCancelled(true);
        if (e.getWhoClicked() instanceof Player p) Msg.actionBar(p, EchoWords.noBundle(useOf(echo)));
    }

    private static boolean intoBundle(InventoryAction a) {
        return a == InventoryAction.PICKUP_ALL_INTO_BUNDLE || a == InventoryAction.PICKUP_SOME_INTO_BUNDLE
                || a == InventoryAction.PLACE_ALL_INTO_BUNDLE || a == InventoryAction.PLACE_SOME_INTO_BUNDLE;
    }

    private static boolean bundle(ItemStack it) {
        return it != null && !it.isEmpty() && Tag.ITEMS_BUNDLES.isTagged(it.getType());
    }

    /** Un sac ou une boite de Shulker : ce qui peut contenir d'autres objets. */
    private static boolean holder(ItemStack it) {
        return bundle(it) || it != null && !it.isEmpty() && Tag.ITEMS_SHULKER_BOXES.isTagged(it.getType());
    }

    /** Ce que contient un sac ou une boite de Shulker (vide pour le reste). */
    private static List<ItemStack> contents(ItemStack it) {
        BundleContents bundle = it.getData(DataComponentTypes.BUNDLE_CONTENTS);
        if (bundle != null) return bundle.contents();
        ItemContainerContents box = it.getData(DataComponentTypes.CONTAINER);
        return box != null ? box.contents() : List.of();
    }

    /** Le plus de sacs et de boites les uns dans les autres qu'on fouille. */
    private static final int DEPTH = 8;

    /** L'objet d'Anna que c'est, ou qu'il contient (un sac, une boite de Shulker, l'un dans l'autre), ou null. */
    private ItemStack echoIn(ItemStack it) {
        return echoIn(it, 0);
    }

    private ItemStack echoIn(ItemStack it, int depth) {
        if (it == null || it.isEmpty()) return null;
        if (isEcho(it)) return it;
        if (depth >= DEPTH || !holder(it)) return null;
        for (ItemStack in : contents(it)) {
            ItemStack echo = echoIn(in, depth + 1);
            if (echo != null) return echo;
        }
        return null;
    }

    /**
     * Une copie de ce sac ou de cette boite de Shulker sans les objets d'Anna qu'il contient (ceux des sacs qu'il contient
     * aussi), ou null s'il n'en contient pas. La boite garde ses autres objets a leur place.
     */
    private ItemStack withoutEchoes(ItemStack it, int depth) {
        if (depth >= DEPTH || !holder(it)) return null;
        boolean isBundle = it.hasData(DataComponentTypes.BUNDLE_CONTENTS);
        if (!isBundle && !it.hasData(DataComponentTypes.CONTAINER)) return null;
        List<ItemStack> kept = new ArrayList<>();
        boolean changed = false;
        for (ItemStack in : contents(it)) {
            if (isEcho(in)) {
                changed = true;
                if (!isBundle) kept.add(ItemStack.empty());
                continue;
            }
            ItemStack purged = in == null || in.isEmpty() ? null : withoutEchoes(in, depth + 1);
            if (purged != null) changed = true;
            if (purged != null) kept.add(purged);
            else if (in != null && !in.isEmpty()) kept.add(in);
            else if (!isBundle) kept.add(ItemStack.empty());
        }
        if (!changed) return null;
        ItemStack copy = it.clone();
        if (isBundle) copy.setData(DataComponentTypes.BUNDLE_CONTENTS, BundleContents.bundleContents(kept));
        else copy.setData(DataComponentTypes.CONTAINER, ItemContainerContents.containerContents(kept));
        return copy;
    }

    /**
     * Une tremie (ou un wagon a tremie) ne le prend pas d'ou il est (un coffre, une autre tremie ou on l'a pose) : elle
     * saute sa case et prend ce qui suit. (Refuser le passage lui-meme, plus bas, la bloquerait sur lui : elle ne
     * prendrait plus rien.) Pareil pour un sac ou une boite qui en contiendrait un.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onHopperSlots(PrepareHopperTransferEvent e) {
        Inventory from = e.getSource();
        for (int i = 0, n = Math.min(from.getSize(), Long.SIZE); i < n; i++) {
            ItemStack it = from.getItem(i);
            if (isEcho(it) || holder(it) && echoIn(it) != null) e.setSlotAllowed(i, false);
        }
    }

    /**
     * Ni par une tremie ni par un dropper, dans un four ou une boite de Shulker (une tremie l'aura deja saute ; un
     * dropper, lui, tire une case au hasard et n'envoie rien cette fois-la).
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFurnaceHopper(InventoryMoveItemEvent e) {
        Inventory to = e.getDestination();
        if ((to instanceof FurnaceInventory || to.getType() == InventoryType.SHULKER_BOX) && echoIn(e.getItem()) != null) e.setCancelled(true);
    }

    /** S'il y est quand meme (pose avant, ou par un autre plugin) : le four ne le fond pas... */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSmelt(FurnaceSmeltEvent e) {
        if (isEcho(e.getSource())) e.setCancelled(true);
    }

    /** ...ne le brule pas, et ne brule pas de combustible pour lui. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFuel(FurnaceBurnEvent e) {
        if (isEcho(e.getFuel()) || e.getBlock().getState(false) instanceof org.bukkit.block.Furnace f && isEcho(f.getInventory().getSmelting()))
            e.setCancelled(true);
    }
}
