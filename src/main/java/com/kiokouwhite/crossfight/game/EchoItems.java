package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Weapons;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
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
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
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
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les objets qu'Anna donne au bout de la quete d'un lieu Echo, a la place d'une recette : l'arc (Mondstadt), le trident
 * (Chromapolis), les elytres (Laputa), le bouclier (le Village Cocorico), l'arbalete (le Pueblo) et la lance (Beacon
 * Academy). Chacun porte l'identifiant de celui a qui il a ete donne, et ne va qu'a lui, tant qu'il a le privilege du
 * lieu (game/Places.java, privilege) :
 *  - ecarte du lieu (une autre equipe a pris sa place) ou la partie finie, l'objet disparait (les elytres s'envolent, et
 *    il redescend en douceur) ; chez un autre, il disparait aussi ; personne d'autre ne le ramasse ; un seul de chaque ;
 *  - il ne tombe pas a la mort : Anna en redonne un a qui n'en a plus ;
 *  - il ne s'use pas et n'entre dans aucune recette (etabli, crafter, enclume, meule, table de forgeron, table
 *    d'enchantement) ;
 *  - il suit le niveau d'arme de celui a qui il est (regle niveaux-armes ; sinon, le niveau 1) : Puissance de l'arc et
 *    Perforation de l'arbalete au niveau d'arme moins un ; le trident (Loyaute III) frappe d'un point de plus par
 *    niveau au-dessus du premier, en main comme lance ; le bouclier encaisse 10 coups et les elytres volent 10 secondes,
 *    deux de plus par niveau au-dessus du premier (game/EchoGauge.java).
 * Le bouclier : chaque coup arrete (leve au clic droit, ou accroupi en Combat Test et a Bedrock) en use un, et un coup
 * revient toutes les 5 secondes ; a bout, il se baisse, et les boucliers ne se levent plus jusqu'au prochain coup. Les
 * elytres : le vol use leurs secondes, et une seconde revient toutes les 5 secondes hors vol ; a bout, elles ne volent
 * plus. Ces jauges sont celles du joueur (un autre bouclier d'Anna repart de la meme), la barre de l'objet les montre,
 * et elles repartent pleines a chaque partie.
 */
public final class EchoItems implements Listener {

    /** L'objet de chaque service. */
    private static final Map<String, Material> TYPES = Map.of("arc", Material.BOW, "trident", Material.TRIDENT, "elytres", Material.ELYTRA,
            "bouclier", Material.SHIELD, "arbalete", Material.CROSSBOW, "lance", Material.IRON_SPEAR);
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
    /** La part des degats du trident qui suit le niveau d'arme : une modification a part, que les combats laissent telle quelle. */
    private final NamespacedKey bonusKey;
    /** Les jauges de chaque joueur : les coups du bouclier, les ticks de vol des elytres. */
    private final Map<UUID, EchoGauge> shieldGauges = new HashMap<>(), wingGauges = new HashMap<>();
    /** Les secondes de vol montrees en dernier a chaque joueur en vol : on ne les remontre qu'au changement. */
    private final Map<UUID, Integer> shownWings = new HashMap<>();
    /** Ceux dont le bouclier, a bout, est tenu baisse par le temps de recharge des boucliers. */
    private final Set<UUID> held = new HashSet<>();
    /** Ceux qui redescendent en douceur : un seul parachute a la fois. */
    private final Set<UUID> landing = new HashSet<>();

    public EchoItems(CrossfightPlugin plugin) {
        this.plugin = plugin;
        for (String use : TYPES.keySet()) owners.put(use, new NamespacedKey(plugin, use));
        this.placeKey = new NamespacedKey(plugin, "lieu_anna");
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

    /** Vrai si ce joueur a sur lui (inventaire, armure, seconde main, sous la souris) l'objet d'Anna de ce service. */
    public boolean has(Player p, String use) {
        for (ItemStack it : p.getInventory().getContents()) if (isEchoOf(it, p, use)) return true;
        return isEchoOf(p.getItemOnCursor(), p, use);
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
        it.editMeta(m -> {
            m.displayName(Msg.mm("<gold>" + EchoWords.name(use, title(place))).decoration(TextDecoration.ITALIC, false));
            m.getPersistentDataContainer().set(owners.get(use), PersistentDataType.STRING, p.getUniqueId().toString());
            m.getPersistentDataContainer().set(placeKey, PersistentDataType.STRING, place);
        });
        sync(p, it, use);
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItem(p.getLocation(), left);
        p.playSound(p.getLocation(), switch (use) {
            case "elytres" -> Sound.ITEM_ARMOR_EQUIP_ELYTRA;
            case "trident" -> Sound.ITEM_TRIDENT_RETURN;
            case "bouclier" -> Sound.ITEM_SHIELD_BLOCK;
            case "arbalete" -> Sound.ITEM_CROSSBOW_LOADING_END;
            case "lance" -> Sound.ITEM_SPEAR_USE;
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
        int up = level(p) - 1;
        boolean changed = false;
        switch (use) {
            case "arc" -> { if (it.getEnchantmentLevel(Enchantment.POWER) != up) { Weapons.setPower(it, up); changed = true; } }
            case "arbalete" -> changed = enchant(it, Enchantment.PIERCING, up);
            case "trident" -> changed = enchant(it, Enchantment.LOYALTY, 3) | tridentBonus(it, up);
            case "bouclier" -> {
                EchoGauge g = shieldOf(p);
                boolean was = g.empty();
                // Un niveau de plus alors qu'il etait a bout : il se releve tout de suite.
                if (g.resize(EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, up + 1)) && was && !g.empty()) release(p);
                changed = bar(it, g.cap(), g.value());
            }
            case "elytres" -> {
                EchoGauge g = wingsOf(p);
                g.resize(20 * EchoGauge.capacity(EchoGauge.SECONDS, EchoGauge.STEP, up + 1));
                changed = bar(it, g.cap() / 20, EchoGauge.seconds(g.value()));
            }
            default -> { }
        }
        return lore(it, use) | changed;
    }

    private static boolean enchant(ItemStack it, Enchantment e, int level) {
        level = Math.max(0, level);
        if (it.getEnchantmentLevel(e) == level) return false;
        it.removeEnchantment(e);
        if (level > 0) it.addUnsafeEnchantment(e, level);
        return true;
    }

    /**
     * Les degats du trident : ceux du jeu (9 en main ; les combats les ramenent aux leurs), plus un point par niveau
     * d'arme au-dessus du premier, a part. Lance, le point de plus vient de onTridentHit.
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

    /** La barre de l'objet montre sa jauge : vide, il est pret a casser (des elytres ainsi ne volent plus). Vrai si elle a change. */
    private static boolean bar(ItemStack it, int cap, int left) {
        int max = EchoGauge.maxDamage(cap), damage = EchoGauge.damage(cap, left);
        Integer m = it.getData(DataComponentTypes.MAX_DAMAGE), d = it.getData(DataComponentTypes.DAMAGE);
        if (m != null && m == max && d != null && d == damage) return false;
        it.setData(DataComponentTypes.MAX_DAMAGE, max);
        it.setData(DataComponentTypes.DAMAGE, damage);
        return true;
    }

    /** Le texte sous le nom : le privilege du lieu qui l'a donne, puis ce qui suit le niveau d'arme. Vrai s'il a change. */
    private boolean lore(ItemStack it, String use) {
        String place = it.getPersistentDataContainer().get(placeKey, PersistentDataType.STRING);
        if (place == null) return false; // des elytres d'avant : leur texte reste
        List<String> want = new ArrayList<>(EchoWords.privilege(use, title(place)));
        want.addAll(EchoWords.scaling(use, plugin.game().rules().combat() == CombatMode.TEST));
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

    /** Pourquoi l'objet part (le message), ou null s'il reste : il est a lui, il en a le privilege, et c'est le premier. */
    private String verdict(Player p, ItemStack it, String use, Map<String, Boolean> rights, Set<String> kept) {
        if (!isEchoOf(it, p, use)) return EchoWords.stray(use);
        if (!rights.computeIfAbsent(use, u -> allowed(p, u))) return EchoWords.lost(use);
        if (!kept.add(use)) return EchoWords.extra(use);
        return null;
    }

    // ------------------------------------------------------------------ les jauges : bouclier, elytres

    /** Tous les 5 ticks : les coups du bouclier reviennent ; le vol use les secondes des elytres, le repos les rend. */
    private void gauges() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            EchoGauge s = shieldGauges.get(id);
            if (s != null) {
                if (s.rest(TICK)) {
                    show(p, "bouclier");
                    if (!s.empty()) held.remove(id);
                }
                if (s.empty()) hold(p, s);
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
        if (g.use(1) == 0) return;
        // Au tick suivant : le jeu finit d'abord de parer le coup avec le bouclier leve (le recul de l'attaquant).
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!v.isOnline()) return;
            show(v, "bouclier");
            if (!g.empty()) {
                Msg.actionBar(v, "<yellow>Bouclier : <white>" + g.value() + "<gray>/" + g.cap());
                return;
            }
            if (isEchoOf(v.getActiveItem(), v, "bouclier")) v.clearActiveItem();
            hold(v, g);
            v.getWorld().playSound(v.getLocation(), Sound.ITEM_SHIELD_BREAK, 1f, 1f);
            Msg.actionBar(v, "<red>Ton bouclier est à bout : <gray>un coup revient dans " + Math.max(1, EchoGauge.seconds(g.untilNext())) + " s.");
        });
    }

    /**
     * Le bouclier a bout reste baisse jusqu'au prochain coup : le temps de recharge des boucliers (celui du jeu, qui les
     * tient tous) court jusque-la. Il n'est jamais raccourci (une hache peut l'avoir allonge).
     */
    private void hold(Player p, EchoGauge g) {
        int ticks = g.untilNext();
        if (ticks <= 0 || !has(p, "bouclier")) return;
        held.add(p.getUniqueId());
        if (p.getCooldown(Material.SHIELD) < ticks) p.setCooldown(Material.SHIELD, ticks);
    }

    /** Le bouclier n'est plus a bout avant l'heure (un niveau d'arme de plus) : il se releve tout de suite. */
    private void release(Player p) {
        if (held.remove(p.getUniqueId())) p.setCooldown(Material.SHIELD, 0);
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
        p.setGliding(false);
        shownWings.remove(id);
        if (took == 0) return; // deja a bout : il ne vole plus, sans le lui redire
        p.playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1f, 0.8f);
        Msg.send(p, "<red>Tes élytres sont à bout : <gray>une seconde revient toutes les " + EchoGauge.REGEN_TICKS / 20 + " secondes hors vol.");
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
        if (!isEchoOf(t.getItemStack(), owner, "trident")) return;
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

    /** Il ne se ramasse que par celui a qui il est, tant qu'il en a le privilege et n'en a pas deja un. */
    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        ItemStack it = e.getItem().getItemStack();
        String use = useOf(it);
        if (use == null) return;
        if (!(e.getEntity() instanceof Player p) || !isEchoOf(it, p, use) || !allowed(p, use) || has(p, use)) e.setCancelled(true);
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
        if (!isEchoOf(it, p, "trident")) { e.setCancelled(true); return; }
        String why = !allowed(p, "trident") ? EchoWords.lost("trident") : has(p, "trident") ? EchoWords.extra("trident") : null;
        if (why == null) return;
        // Il ne le reprend pas : le trident disparait (sinon, il resterait suspendu sur lui).
        e.setCancelled(true);
        t.remove();
        Msg.send(p, why);
        p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
    }

    /** A sa mort, il ne tombe pas : personne d'autre ne s'en servirait (Anna en redonne un a qui n'en a plus). */
    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isEcho);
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
}
