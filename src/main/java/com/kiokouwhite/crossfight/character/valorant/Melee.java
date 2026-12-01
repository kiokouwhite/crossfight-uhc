package com.kiokouwhite.crossfight.character.valorant;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.ChoiceMenu;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Weapons;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les armes blanches de VALORANT (les valeurs : tools/armes_niveaux.txt).
 *
 * Au debut de la partie, le joueur choisit une categorie, pour toute la partie : Couteau, Balisong, Eventail, ou
 * Marteau et hache. Son arme ne suit pas la courbe des autres : tous les 2 niveaux d'arme (game/WeaponLevels) elle
 * passe au palier suivant de sa categorie, et chaque arme a ses degats fixes. Quand un palier offre plusieurs armes,
 * le joueur choisit par un clic droit, et ce choix decide des armes des paliers suivants (les parents de chaque arme).
 * Le clic droit sert sinon a l'effet actif de l'arme.
 */
public final class Melee implements Listener {

    static final NamespacedKey KEY = new NamespacedKey("crossfight", "valorant_melee");

    /** Une arme blanche : sa categorie, son palier (1..), ses degats, les armes du palier precedent qui y menent. */
    record Arm(String id, String name, String category, int tier, double damage, String effect, String... parents) {}

    static final Map<String, String> CATEGORIES = new LinkedHashMap<>();
    static final Map<String, Arm> ARMS = new LinkedHashMap<>();
    private static void arm(String id, String name, String category, int tier, double damage, String effect, String... parents) {
        ARMS.put(id, new Arm(id, name, category, tier, damage, effect, parents));
    }
    static {
        CATEGORIES.put("couteau", "Couteau");
        CATEGORIES.put("balisong", "Balisong");
        CATEGORIES.put("eventail", "Eventail");
        CATEGORIES.put("marteau", "Marteau et hache");
        arm("tactical", "Tactical Knife", "couteau", 1, 7, null);
        arm("luxe", "Luxe Knife", "couteau", 2, 10, null, "tactical");
        arm("smite", "Smite Knife", "couteau", 2, 8.5, "Clic droit : Force II pendant 5 s (recharge 30 s).", "tactical");
        arm("karambit", "Karambit Knife", "couteau", 3, 13.5, null, "luxe");
        arm("xenohunter", "Xenohunter Knife", "couteau", 3, 12.5, "Clic droit : choisis un ennemi. Force II contre lui seul ; la cible se change a volonte.", "luxe");
        arm("magepunk", "Magepunk Knife", "couteau", 3, 12.5, "Clic droit : Force II pendant 15 s (recharge 30 s).", "smite");
        arm("glitchpop", "Glitchpop Knife", "couteau", 3, 11, "Clic droit : pendant 15 s, les ennemis a 50 blocs brillent et tu as Force II (recharge 30 s).", "smite");
        arm("recon", "Recon Balisong", "balisong", 1, 6, "Passif : Vitesse I.");
        arm("yoru", "Yoru's Stylish Butterfly Comb", "balisong", 2, 8, "Passif : Vitesse I. Clic droit : Vitesse II pendant 10 s (recharge 20 s).", "recon");
        arm("rgx", "RGX 11Z Pro Firefly", "balisong", 3, 10, "Passif : Vitesse II.", "yoru");
        arm("champions", "Champions 2022 Butterfly Knife", "balisong", 4, 12, "Passif : Vitesse II, et 0,2 niveau de Vitesse de plus a chaque kill.", "rgx");
        arm("ignite", "Ignite Fan", "eventail", 1, 10, "Clic droit : Aura de feu pendant 10 s (recharge 20 s).");
        arm("celestial", "Celestial Fan", "eventail", 1, 10, "Clic droit : ruee de 5 blocs ; un adversaire touche est ejecte de 10 blocs en l'air (recharge 15 s).");
        arm("equilibrium", "Equilibrium Fan", "eventail", 1, 10, "Passif : tous les 5 coups, Lenteur 5 s a l'adversaire.");
        arm("sys_axe", ".Sys Axe", "marteau", 1, 6, "Passif : tous les 8 coups, Poison 3 s.");
        arm("crimson", "Crimson Beast Hammer", "marteau", 1, 6, "Clic droit : ton prochain coup donne Lenteur et Faiblesse 4 s (recharge 10 s).");
        arm("prime_axe", "Prime Axe", "marteau", 2, 8, "Passif : tous les 10 coups, Poison 5 s.", "sys_axe");
        arm("cryostasis", "Cryostasis Impact Drill", "marteau", 2, 8, "Clic droit : ton prochain coup donne Lenteur et Faiblesse 7 s (recharge 10 s).", "crimson");
        arm("glitchpop_axe", "Glitchpop Axe", "marteau", 3, 11.5, "Clic droit : ton prochain coup donne Lenteur et Faiblesse 7 s et Poison 3 s (recharge 10 s).", "prime_axe", "cryostasis");
        arm("doombringer", "Doombringer Battleaxe", "marteau", 4, 12.5, "Clic droit : ton prochain coup donne Lenteur et Faiblesse 8 s et Poison 5 s (recharge 10 s).", "glitchpop_axe");
    }

    private static final Map<UUID, String> CATEGORY = new HashMap<>(), ARM = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>(), FIRE = new HashMap<>();
    private static final Map<UUID, Integer> HITS = new HashMap<>(), KILLS = new HashMap<>();
    private static final Map<UUID, UUID> PREY = new HashMap<>();
    private static final Set<UUID> ARMED = new HashSet<>();

    static void reset() {
        CATEGORY.clear(); ARM.clear(); COOLDOWN.clear(); FIRE.clear(); HITS.clear(); KILLS.clear(); PREY.clear(); ARMED.clear(); WARNED.clear(); PROMPTED.clear();
    }

    /** Pour les essais : le joueur rechoisit sa categorie. */
    public static void forget(Player p) {
        UUID u = p.getUniqueId();
        CATEGORY.remove(u); ARM.remove(u); COOLDOWN.remove(u); FIRE.remove(u); HITS.remove(u); KILLS.remove(u); PREY.remove(u); ARMED.remove(u); WARNED.remove(u); PROMPTED.remove(u);
        Boosts.remove(p, "valo_melee"); Boosts.remove(p, "valo_melee_actif");
        refresh(p);
    }

    private static int tiers(String category) {
        int t = 0;
        for (Arm a : ARMS.values()) if (a.category().equals(category)) t = Math.max(t, a.tier());
        return t;
    }

    /** Le niveau d'arme le plus haut d'un joueur de VALORANT : 2 niveaux par palier de sa categorie. */
    public static int maxLevel(Player p) {
        String c = CATEGORY.get(p.getUniqueId());
        if (c == null) return 1;
        int t = tiers(c);
        return t == 1 ? 1 : 2 * t;
    }

    static Arm arm(Player p) { String id = ARM.get(p.getUniqueId()); return id == null ? null : ARMS.get(id); }

    /** Le palier auquel le niveau d'arme du joueur donne droit. */
    private static int tierAllowed(Player p) {
        String c = CATEGORY.get(p.getUniqueId());
        return c == null ? 0 : Math.min(tiers(c), (CrossfightPlugin.get().weaponLevels().level(p) + 1) / 2);
    }

    /** Les armes entre lesquelles le joueur doit choisir maintenant (vide : rien a choisir). */
    private static List<Arm> choices(Player p) {
        List<Arm> out = new ArrayList<>();
        String c = CATEGORY.get(p.getUniqueId());
        if (c == null) return out;
        Arm cur = arm(p);
        int next = cur == null ? 1 : cur.tier() + 1;
        if (next > tierAllowed(p)) return out;
        for (Arm a : ARMS.values()) {
            if (!a.category().equals(c) || a.tier() != next) continue;
            if (cur == null || List.of(a.parents()).contains(cur.id())) out.add(a);
        }
        return out;
    }

    static ItemStack item(Arm a) {
        List<String> lore = new ArrayList<>();
        if (a == null) {
            lore.add("<gray>7 dmg <dark_gray>- Couteau, palier 1/3");
            lore.add("<yellow>Clic droit : choisis ta categorie d'arme blanche.");
            lore.add("<dark_gray>Le choix vaut pour toute la partie.");
        } else {
            lore.add("<gray>" + String.valueOf(a.damage()).replaceAll("\\.0$", "") + " dmg <dark_gray>- " + CATEGORIES.get(a.category()) + ", palier " + a.tier() + "/" + tiers(a.category()));
            if (a.effect() != null) lore.add("<aqua>" + a.effect());
        }
        ItemStack it = Items.of(Material.IRON_SWORD, "<red><bold>" + (a == null ? "Tactical Knife" : a.name()), lore);
        // Avant le choix de la categorie, le joueur a deja le palier 1 du Couteau.
        Weapons.setDamage(it, a == null ? ARMS.get("tactical").damage() : a.damage());
        Items.tag(it, KEY, a == null ? "aucune" : a.id());
        return Items.unbreakable(it);
    }

    /** Remet l'arme blanche du joueur a ce qu'elle doit etre, la fait monter d'un palier quand il n'y a rien a choisir. */
    static void refresh(Player p) {
        CfPlayer cf = CrossfightPlugin.get().players().get(p);
        if (cf == null || cf.character() == null) return;
        // Le choix de la categorie s'ouvre tout seul au debut : le joueur commence avec le palier 1 de l'arme qu'il choisit.
        if (!CATEGORY.containsKey(p.getUniqueId()) && PROMPTED.add(p.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> {
                if (!p.isOnline() || CATEGORY.containsKey(p.getUniqueId())) return;
                CfPlayer now = CrossfightPlugin.get().players().get(p);
                if (now == null || now.character() == null || now.character().licence() == null || !"valorant".equals(now.character().licence().id())) { PROMPTED.remove(p.getUniqueId()); return; }
                // Un autre menu est ouvert : on reessaiera.
                if (p.getOpenInventory().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING) { PROMPTED.remove(p.getUniqueId()); return; }
                chooseCategory(p);
            }, 40L);
        }
        List<Arm> ch = choices(p);
        while (ch.size() == 1) {
            Arm a = ch.get(0);
            boolean first = arm(p) == null;
            ARM.put(p.getUniqueId(), a.id());
            if (!first) announce(p, a);
            ch = choices(p);
        }
        if (ch.size() > 1 && arm(p) != null && !WARNED.contains(p.getUniqueId())) {
            WARNED.add(p.getUniqueId());
            Msg.send(p, "<red>Ton arme blanche peut passer au palier suivant : <white>clic droit avec elle pour choisir.");
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
        }
        Arm a = arm(p);
        var inv = p.getInventory();
        String want = a == null ? "aucune" : a.id();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || !cf.character().id().equals(Items.tag(it, AbilityEngine.WEAPON_KEY)) || Items.tag(it, Guns.GUN_KEY) != null) continue;
            if (Weapons.isFixed(it)) continue;
            if (!want.equals(Items.tag(it, KEY))) {
                ItemStack w = item(a);
                AbilityEngine.decorateWeapon(w, cf.character());
                inv.setItem(i, w);
            }
            break;
        }
        // Les passifs de Vitesse des Balisong.
        double speed = a == null ? 0 : switch (a.id()) {
            case "recon", "yoru" -> 1;
            case "rgx" -> 2;
            case "champions" -> 2 + 0.2 * KILLS.getOrDefault(p.getUniqueId(), 0);
            default -> 0;
        };
        Boosts.Boost b = Boosts.get(p, "valo_melee");
        if (speed == 0) { if (b != null) Boosts.remove(p, "valo_melee"); }
        else if (b == null || Math.abs(b.speed - speed) > 1e-6) Boosts.set(p, "valo_melee", new Boosts.Boost(0, speed, 0, 0));
    }

    private static final Set<UUID> WARNED = new HashSet<>(), PROMPTED = new HashSet<>();

    private static void announce(Player p, Arm a) {
        Msg.send(p, "<red>Ton arme blanche passe au palier " + a.tier() + " : <white>" + a.name());
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1.5f);
    }

    static void onKill(Player p) {
        Arm a = arm(p);
        if (a != null && a.id().equals("champions")) KILLS.merge(p.getUniqueId(), 1, Integer::sum);
        refresh(p);
    }

    private static void chooseCategory(Player p) {
        List<ChoiceMenu.Option> options = new ArrayList<>();
        for (var c : CATEGORIES.entrySet()) {
            List<String> lore = new ArrayList<>();
            int t = tiers(c.getKey());
            lore.add("<gray>" + (t == 1 ? "Un seul palier, trois armes au choix" : t + " paliers, un tous les 2 niveaux d'arme"));
            for (Arm a : ARMS.values()) if (a.category().equals(c.getKey())) lore.add("<dark_gray>" + a.tier() + ". <white>" + a.name() + " <gray>" + String.valueOf(a.damage()).replaceAll("\\.0$", ""));
            lore.add("<yellow>Le choix vaut pour toute la partie.");
            options.add(new ChoiceMenu.Option(Material.IRON_SWORD, "<red>" + c.getValue(), lore, () -> {
                if (CATEGORY.containsKey(p.getUniqueId())) return;
                CATEGORY.put(p.getUniqueId(), c.getKey());
                Msg.send(p, "<red>Categorie d'arme blanche : <white>" + c.getValue());
                refresh(p);
                if (choices(p).size() > 1) Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> chooseArm(p), 2L);
            }));
        }
        ChoiceMenu.open(p, "<dark_gray>Ton arme blanche", options);
    }

    private static void chooseArm(Player p) {
        List<Arm> ch = choices(p);
        if (ch.size() < 2) return;
        List<ChoiceMenu.Option> options = new ArrayList<>();
        for (Arm a : ch) {
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + String.valueOf(a.damage()).replaceAll("\\.0$", "") + " dmg");
            if (a.effect() != null) lore.add("<aqua>" + a.effect());
            List<String> after = new ArrayList<>();
            for (Arm n : ARMS.values()) if (List.of(n.parents()).contains(a.id())) after.add(n.name());
            if (!after.isEmpty()) lore.add("<dark_gray>Ensuite : " + String.join(", ", after));
            options.add(new ChoiceMenu.Option(Material.IRON_SWORD, "<red>" + a.name(), lore, () -> {
                if (!choices(p).contains(a)) return;
                boolean first = arm(p) == null;
                ARM.put(p.getUniqueId(), a.id());
                WARNED.remove(p.getUniqueId());
                if (first) Msg.send(p, "<red>Ton arme blanche : <white>" + a.name()); else announce(p, a);
                refresh(p);
            }));
        }
        ChoiceMenu.open(p, "<dark_gray>Palier " + ch.get(0).tier(), options);
    }

    private static boolean ready(Player p, int seconds) {
        long now = System.currentTimeMillis();
        long until = COOLDOWN.getOrDefault(p.getUniqueId(), 0L);
        if (until > now && !CrossfightPlugin.get().game().isTest()) {
            Msg.actionBar(p, "<red>Recharge : " + (int) Math.ceil((until - now) / 1000.0) + " s");
            return false;
        }
        COOLDOWN.put(p.getUniqueId(), now + seconds * 1000L);
        return true;
    }

    /** Un bonus passager porte par l'arme : il s'en va au bout de son temps, sauf si un autre l'a remplace. */
    private static void timed(Player p, Boosts.Boost b, int seconds) {
        Boosts.set(p, "valo_melee_actif", b);
        Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> { if (Boosts.get(p, "valo_melee_actif") == b) Boosts.remove(p, "valo_melee_actif"); }, seconds * 20L);
    }

    @EventHandler
    public void onClick(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player p = e.getPlayer();
        ItemStack held = p.getInventory().getItemInMainHand();
        String id = Items.tag(held, KEY);
        if (id == null) return;
        if (!CATEGORY.containsKey(p.getUniqueId())) { chooseCategory(p); return; }
        if (choices(p).size() > 1) { chooseArm(p); return; }
        Arm a = arm(p);
        if (a == null) return;
        switch (a.id()) {
            case "smite" -> { if (ready(p, 30)) { timed(p, new Boosts.Boost(2, 0, 0, 0), 5); used(p, "Force II, 5 s"); } }
            case "magepunk" -> { if (ready(p, 30)) { timed(p, new Boosts.Boost(2, 0, 0, 0), 15); used(p, "Force II, 15 s"); } }
            case "glitchpop" -> {
                if (!ready(p, 30)) return;
                timed(p, new Boosts.Boost(2, 0, 0, 0), 15);
                int n = 0;
                for (LivingEntity le : Effects.enemiesWithin(p, 50)) { Effects.give(le, PotionEffectType.GLOWING, 0, 300); n++; }
                used(p, "Force II, 15 s ; " + n + " ennemi" + (n > 1 ? "s" : "") + " en vue");
            }
            case "yoru" -> { if (ready(p, 20)) { timed(p, new Boosts.Boost(0, 1, 0, 0), 10); used(p, "Vitesse II, 10 s"); } }
            case "ignite" -> { if (ready(p, 20)) { FIRE.put(p.getUniqueId(), System.currentTimeMillis() + 10_000L); used(p, "Aura de feu, 10 s"); } }
            case "celestial" -> { if (ready(p, 15)) dash(p); }
            case "crimson", "cryostasis", "glitchpop_axe", "doombringer" -> {
                if (ARMED.contains(p.getUniqueId())) { Msg.actionBar(p, "<yellow>Ton prochain coup est deja charge."); return; }
                if (ready(p, 10)) { ARMED.add(p.getUniqueId()); used(p, "prochain coup charge"); }
            }
            case "xenohunter" -> prey(p);
            default -> { }
        }
    }

    private static void used(Player p, String what) {
        Msg.actionBar(p, "<red>" + arm(p).name() + " <gray>: " + what);
        p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.9f, 1.3f);
    }

    /** Celestial Fan : une ruee de 5 blocs, les adversaires sur le passage sont ejectes de 10 blocs en l'air. */
    private static void dash(Player p) {
        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-6) dir = new Vector(0, 0, 1);
        dir.normalize();
        Location from = p.getLocation();
        Effects.rush(p, from.clone().add(dir.clone().multiply(5)), 5, Particle.CLOUD);
        p.playSound(from, Sound.ENTITY_BREEZE_WIND_BURST, 1f, 1.2f);
        Set<UUID> done = new HashSet<>();
        for (int t = 0; t <= 6; t++) {
            Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> {
                for (LivingEntity le : Effects.enemiesWithin(p, 1.8)) {
                    if (!done.add(le.getUniqueId())) continue;
                    Effects.launchUp(le, 10);
                    le.getWorld().spawnParticle(Particle.GUST, le.getLocation().add(0, 1, 0), 1);
                }
            }, t);
        }
        Msg.actionBar(p, "<red>Celestial Fan <gray>: ruee");
    }

    /** Xenohunter Knife : le menu des ennemis ; Force II contre celui qu'on choisit. */
    private static void prey(Player p) {
        List<ChoiceMenu.Option> options = new ArrayList<>();
        List<LivingEntity> enemies = new ArrayList<>();
        if (CrossfightPlugin.get().game().isTest()) enemies.addAll(Effects.enemiesWithin(p, 100));
        else for (Player o : Bukkit.getOnlinePlayers()) if (o != p && !o.isDead() && Effects.isEnemy(p, o)) enemies.add(o);
        for (LivingEntity le : enemies) {
            if (options.size() >= 45) break;
            boolean cur = le.getUniqueId().equals(PREY.get(p.getUniqueId()));
            options.add(new ChoiceMenu.Option(Material.PLAYER_HEAD, (cur ? "<green>" : "<white>") + le.getName(), List.of(cur ? "<green>Ta cible" : "<gray>Force II contre lui"), () -> {
                PREY.put(p.getUniqueId(), le.getUniqueId());
                Msg.send(p, "<red>Xenohunter Knife : <white>" + le.getName() + " <red>est ta cible.");
            }));
        }
        if (options.isEmpty()) { Msg.actionBar(p, "<red>Aucun ennemi a traquer."); return; }
        ChoiceMenu.open(p, "<dark_gray>Ta cible", options);
    }

    /** Un coup porte par un joueur de VALORANT avec son arme blanche (Economy.onDealDamage). */
    static void onHit(Player p, LivingEntity victim, EntityDamageByEntityEvent e) {
        if (e.getDamager() != p || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (Items.tag(p.getInventory().getItemInMainHand(), KEY) == null) return;
        Arm a = arm(p);
        if (a == null) return;
        UUID u = p.getUniqueId();
        switch (a.id()) {
            case "xenohunter" -> { if (victim.getUniqueId().equals(PREY.get(u))) e.setDamage(e.getDamage() + 2 * Boosts.forcePoints()); }
            case "ignite" -> { if (FIRE.getOrDefault(u, 0L) > System.currentTimeMillis()) victim.setFireTicks(Math.max(victim.getFireTicks(), 80)); }
            case "equilibrium" -> { if (every(u, 5)) Effects.give(victim, PotionEffectType.SLOWNESS, 0, 100); }
            case "sys_axe" -> { if (every(u, 8)) Effects.give(victim, PotionEffectType.POISON, 0, 60); }
            case "prime_axe" -> { if (every(u, 10)) Effects.give(victim, PotionEffectType.POISON, 0, 100); }
            case "crimson" -> armed(u, victim, 4, 0);
            case "cryostasis" -> armed(u, victim, 7, 0);
            case "glitchpop_axe" -> armed(u, victim, 7, 3);
            case "doombringer" -> armed(u, victim, 8, 5);
            default -> { }
        }
    }

    private static boolean every(UUID u, int n) {
        int h = HITS.merge(u, 1, Integer::sum);
        if (h < n) return false;
        HITS.put(u, 0);
        return true;
    }

    private static void armed(UUID u, LivingEntity victim, int seconds, int poison) {
        if (!ARMED.remove(u)) return;
        Effects.give(victim, PotionEffectType.SLOWNESS, 0, seconds * 20);
        Effects.give(victim, PotionEffectType.WEAKNESS, 0, seconds * 20);
        if (poison > 0) Effects.give(victim, PotionEffectType.POISON, 0, poison * 20);
        victim.getWorld().playSound(victim.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.7f, 0.7f);
    }
}
