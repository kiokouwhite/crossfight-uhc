package com.kiokouwhite.crossfight.listener;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.CombatMath;
import com.kiokouwhite.crossfight.game.CombatMode;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Weapons;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.BlocksAttacks;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.blocksattacks.DamageReduction;
import io.papermc.paper.datacomponent.item.blocksattacks.ItemDamageFunction;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.DamageTypeKeys;
import io.papermc.paper.registry.keys.tags.DamageTypeTagKeys;
import io.papermc.paper.registry.set.RegistrySet;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Le Combat Test 8c de Mojang (regle combat : test, le combat par defaut). Le jeu des joueurs reste celui d'aujourd'hui :
 * tout se fait cote serveur, et la jauge d'attaque du jeu montre le temps de charge de l'arme en main.
 *  - on ne frappe qu'a 100 % de charge ; un coup demande des 80 % part tout seul a 100 % ; changer d'objet ne remet pas
 *    la charge a zero ;
 *  - la charge monte jusqu'a 200 % : des 195 %, on frappe un bloc plus loin ;
 *  - chaque arme a sa vitesse, sa portee et ses degats (epee 3 coups par seconde et 3 blocs, hache 2 et 2,5, houe et trident
 *    3,5 blocs, main nue 2 degats et 2,5 blocs...) ; les armes des personnages gardent leurs degats et prennent la vitesse
 *    et la portee d'une epee (d'une hache si elles frappent comme une hache) ; la lance, venue apres, garde ceux
 *    d'aujourd'hui (fer : 3 degats, un coup d'estoc toutes les 0,95 s, jusqu'a 4,5 blocs) : son coup d'estoc touche
 *    toutes les cibles sur sa ligne pour une seule charge, et sa charge au clic droit garde ses degats (Spears.java) ;
 *  - une arme rapide laisse moins d'invulnerabilite a sa victime, pour que tous ses coups portent ;
 *  - les coups critiques se font aussi en courant, et comptent les enchantements (1,5 fois le tout) ;
 *  - un joueur en l'air est repousse vers le haut aussi ;
 *  - le balayage demande Affilage et 185 % de charge (190 % a la hache), pour un quart a 37,5 % des degats ;
 *  - le bouclier se leve sans delai, n'arrete que 5 degats d'un coup de melee (10 avec une banniere), toutes les fleches,
 *    la moitie du recul, sur 148 degres ; accroupi, celui de la main gauche protege aussi, sans empecher de frapper (mais
 *    sans coup a 200 %) ; une hache le bloque 1,6 seconde ; il ne repousse plus l'attaquant ;
 *  - la hache ne s'use que d'un point par coup ;
 *  - l'arc est precis (imprecision 0,25 au lieu de 1) mais perd sa precision et son critique bande plus de 3 secondes ;
 *    l'arbalete aussi est precise ; l'elan vertical du tireur ne devie plus les fleches ;
 *  - fleches, boules de neige et oeufs ne rendent pas invulnerable ; boules de neige et oeufs repoussent les joueurs et se
 *    lancent toutes les 4 ticks ;
 *  - les potions et boissons se boivent en 1 seconde ; Soin instantane rend 6 par niveau ;
 *  - un coup recu interrompt le repas ;
 *  - on frappe a travers l'herbe et les fleurs.
 */
public final class CombatTestListener implements Listener {

    private static final NamespacedKey CT_DAMAGE = new NamespacedKey("crossfight", "ct_damage");
    private static final NamespacedKey CT_SPEED = new NamespacedKey("crossfight", "ct_speed");
    private static final NamespacedKey CT_REACH = new NamespacedKey("crossfight", "ct_reach");
    /** Le temps d'un coup : le jeu ne reduit pas les degats selon sa propre jauge, la charge a deja ete verifiee. */
    private static final NamespacedKey CT_FULL = new NamespacedKey("crossfight", "ct_full");
    private static final double FULL = 1024.0;
    private static final NamespacedKey BASE_DAMAGE = NamespacedKey.minecraft("base_attack_damage");
    private static final NamespacedKey BASE_SPEED = NamespacedKey.minecraft("base_attack_speed");

    /** Le bouclier bloque sur 148 degres : 74 de chaque cote du regard. */
    private static final double SHIELD_ANGLE = 74.0;
    /** Une hache bloque le bouclier 1,6 seconde, en ticks (5 secondes aujourd'hui : le bouclier en prend 32 sur 100). */
    private static final int AXE_STUN = 32;
    private static final float AXE_STUN_TODAY = 100f;

    private static final Set<Material> LIQUIDS = EnumSet.of(Material.POTION, Material.MILK_BUCKET, Material.HONEY_BOTTLE,
            Material.MUSHROOM_STEW, Material.RABBIT_STEW, Material.BEETROOT_SOUP, Material.SUSPICIOUS_STEW, Material.OMINOUS_BOTTLE);

    private final CrossfightPlugin plugin;
    private final Random random = new Random();
    private CombatMode lastMode;

    /** Ce que le serveur suit d'un joueur. */
    private static final class State {
        /** Le tick de son dernier coup. */
        int last = -1000;
        /** La charge du coup en train d'etre porte. */
        double charge;
        /** Le coup demande entre 80 et 100 % de charge, qui partira a 100 %. */
        LivingEntity buffered;
        /** Clic maintenu : le dernier tick ou l'ennemi etait dans le viseur ; -1 hors enchainement. */
        int aimed = -1;
        /** Ou il etait au tick d'avant et a celui-ci : son elan, pour les fleches. */
        Location before, at;
        /** Le tick ou son bouclier a arrete un coup : il ne prend alors que la moitie du recul. */
        int shielded = -1;
        /** Le tick de son dernier coup d'estoc de lance : les cibles suivantes de ce coup-la passent sans charge. */
        int stab = -1;
    }

    private final Map<UUID, State> states = new HashMap<>();
    /** Vrai pendant un coup que le plugin porte lui-meme (coup mis en attente, clic maintenu, a travers l'herbe). */
    private boolean dealing;
    /** Vrai pendant le balayage : ces degats-la ne sont pas des coups. */
    private boolean sweeping;
    /** Vrai pendant la tache de chaque tick (coups mis en attente, clic maintenu). */
    private boolean inTick;

    public CombatTestListener(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.game().rules().combat() == CombatMode.TEST;
    }

    /** Le clic gauche garde enfonce enchaine-t-il les coups ? */
    private boolean holds() {
        return enabled() && plugin.game().rules().on("clic-maintenu");
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    /**
     * L'heure des coups. Un clic arrive entre deux ticks, les taches du plugin au debut du tick suivant : les deux tombent
     * avant que l'invulnerabilite des victimes ne baisse, et comptent donc pour le meme instant. Sans ce decalage, un coup
     * mis en attente partirait un demi-tick trop tot pour l'invulnerabilite, et ne ferait rien.
     */
    private int clock() {
        return Bukkit.getCurrentTick() - (inTick ? 1 : 0);
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::shields, 20L, 20L);
    }

    // ------------------------------------------------------------------ chaque tick

    private void tick() {
        CombatMode mode = plugin.game().rules().combat();
        boolean on = mode == CombatMode.TEST;
        if (mode != lastMode) {
            // La regle vient de changer : tout suit tout de suite (vitesse d'attaque des combats 1.7 et 1.8 comprise).
            lastMode = mode;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!on) clear(p);
                plugin.legacyCombat().apply(p);
            }
            if (!on) states.clear();
            shields();
        }
        if (!on) return;
        inTick = true;
        try {
            int now = clock();
            for (Player p : Bukkit.getOnlinePlayers()) {
                State s = state(p);
                s.before = s.at;
                s.at = p.getLocation();
                refresh(p, s, now);
                drink(p);
                buffered(p, s, now);
                chain(p, s, now);
            }
        } finally {
            inTick = false;
        }
    }

    /** Hors du Combat Test : le joueur reprend ses chiffres d'aujourd'hui. */
    private static void clear(Player p) {
        set(p, Attribute.ATTACK_DAMAGE, CT_DAMAGE, 0);
        set(p, Attribute.ATTACK_SPEED, CT_SPEED, 0);
        set(p, Attribute.ENTITY_INTERACTION_RANGE, CT_REACH, 0);
        set(p, Attribute.ATTACK_SPEED, CT_FULL, 0);
    }

    /** Pose (ou retire, a 0) une modification d'attribut du Combat Test, seulement si elle change. */
    private static void set(Player p, Attribute a, NamespacedKey key, double amount) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) return;
        AttributeModifier cur = inst.getModifier(key);
        if (Math.abs(amount) < 1e-9) {
            if (cur != null) inst.removeModifier(key);
            return;
        }
        if (cur != null && Math.abs(cur.getAmount() - amount) < 1e-9) return;
        if (cur != null) inst.removeModifier(key);
        inst.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    /** Ce que le Combat Test ajoute aux chiffres du joueur pour l'objet qu'il tient : degats, vitesse, portee. */
    record Deltas(double damage, double speed, double reach) {}

    private static final Deltas NONE = new Deltas(0, 0, 0);

    /**
     * Les chiffres du Combat Test pour cet objet, en ecart avec ceux du jeu. Les modifications propres a un objet du plugin
     * (l'Epee Heros sans delai, l'allonge courte des haches de Lootbox) restent ; une arme de personnage garde ses degats.
     */
    static Deltas deltas(ItemStack hand) {
        Material type = hand == null ? Material.AIR : hand.getType();
        String name = type.name();
        double baseDamage = 0, baseSpeed = 0;
        boolean ownDamage = false, ownReach = false;
        if (!type.isAir()) {
            ItemAttributeModifiers mods = hand.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (mods != null) for (ItemAttributeModifiers.Entry en : mods.modifiers()) {
                AttributeModifier m = en.modifier();
                if (!en.getGroup().test(EquipmentSlot.HAND) || m.getOperation() != AttributeModifier.Operation.ADD_NUMBER) continue;
                if (en.attribute().equals(Attribute.ATTACK_DAMAGE)) {
                    if (m.getKey().equals(BASE_DAMAGE)) baseDamage += m.getAmount();
                    else if (m.getKey().equals(Weapons.DAMAGE_KEY)) ownDamage = true;
                } else if (en.attribute().equals(Attribute.ATTACK_SPEED)) {
                    if (m.getKey().equals(BASE_SPEED) || m.getKey().equals(Weapons.SPEED_KEY)) baseSpeed += m.getAmount();
                } else if (en.attribute().equals(Attribute.ENTITY_INTERACTION_RANGE)) ownReach = true;
            }
        }
        CombatMath.Stats ct = ownDamage ? CombatMath.characterWeapon(name, CombatMath.kind(name) == CombatMath.Kind.AXE) : CombatMath.stats(name);
        if (ct == null) return NONE;
        return new Deltas(ownDamage ? 0 : ct.damage() - (1.0 + baseDamage), ct.speed() - (4.0 + baseSpeed), ownReach ? 0 : ct.reach() - 3.0);
    }

    /** Les chiffres du joueur suivent l'objet en main, et sa portee grandit d'un bloc a 195 % de charge. */
    private void refresh(Player p, State s, int now) {
        Deltas d = deltas(p.getInventory().getItemInMainHand());
        set(p, Attribute.ATTACK_DAMAGE, CT_DAMAGE, d.damage());
        set(p, Attribute.ATTACK_SPEED, CT_SPEED, d.speed());
        boolean far = fights(p) && !crouchShielding(p) && CombatMath.charge(now - s.last, speedOf(p)) >= CombatMath.LONG_REACH;
        set(p, Attribute.ENTITY_INTERACTION_RANGE, CT_REACH, d.reach() + (far ? 1.0 : 0.0));
    }

    /**
     * La vitesse d'attaque du joueur, sans le coup de pouce du temps d'un coup. Pendant ce coup, le jeu plafonne la valeur
     * a 1024 : elle est alors recalculee sans lui, comme le jeu la calcule (ajouts, puis multiplications).
     */
    private static double speedOf(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        if (a == null) return 4.0;
        if (a.getModifier(CT_FULL) == null) return a.getValue();
        double base = a.getBaseValue();
        for (AttributeModifier m : a.getModifiers())
            if (m.getOperation() == AttributeModifier.Operation.ADD_NUMBER && !m.getKey().equals(CT_FULL)) base += m.getAmount();
        double v = base;
        for (AttributeModifier m : a.getModifiers())
            if (m.getOperation() == AttributeModifier.Operation.ADD_SCALAR) v += base * m.getAmount();
        for (AttributeModifier m : a.getModifiers())
            if (m.getOperation() == AttributeModifier.Operation.MULTIPLY_SCALAR_1) v *= 1.0 + m.getAmount();
        return Math.max(0.0, Math.min(FULL, v));
    }

    /** Les modes ou la charge compte (pas en creatif ni en spectateur). */
    private static boolean fights(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    /** Potions, lait, miel et soupes se boivent en 20 ticks (32 pour le reste). */
    private static void drink(Player p) {
        if (!p.hasActiveItem() || !LIQUIDS.contains(p.getActiveItem().getType())) return;
        if (p.getActiveItemUsedTime() >= 20) p.completeUsingActiveItem();
    }

    // ------------------------------------------------------------------ la charge

    /**
     * Avant 100 %, le coup ne part pas ; des 80 %, il est garde et partira a 100 %. Les touches de la charge d'une lance ne
     * sont pas des coups ; les cibles d'un meme coup d'estoc, apres la premiere, passent. Un porte-armures n'est pas un
     * adversaire : le jeu le casse en deux coups a moins d'un quart de seconde, ce que la charge empecherait toujours.
     * Sauf les armes invoquees de Taka (des porte-armures aussi) : chaque coup y compte, et elles se brisent en deux a
     * quatre coups ; ceux-la restent des coups charges.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        if (!enabled() || !e.willAttack() || !(e.getAttacked() instanceof LivingEntity target)) return;
        if (target instanceof org.bukkit.entity.ArmorStand stand && !stand.getScoreboardTags().contains(com.kiokouwhite.crossfight.character.earthdelta.Taka.TAG)) return;
        Player p = e.getPlayer();
        if (!fights(p) || Spears.charging(p)) return;
        State s = state(p);
        if (!dealing && s.stab == clock() && Spears.piercing(p.getInventory().getItemInMainHand())) return;
        double charge = CombatMath.charge(clock() - s.last, speedOf(p));
        if (charge >= 1.0) return;
        e.setCancelled(true);
        if (charge >= CombatMath.BUFFER && !dealing) s.buffered = target;
    }

    /** Le coup part : la charge repart de zero, et le jeu frappe a pleine puissance le temps du coup. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttackDone(PrePlayerAttackEntityEvent e) {
        if (!enabled() || !e.willAttack() || !(e.getAttacked() instanceof LivingEntity target)) return;
        Player p = e.getPlayer();
        if (Spears.charging(p)) return;
        State s = state(p);
        int now = clock();
        // Un coup d'estoc : la premiere cible lance le coup, les suivantes (meme tick) sont du meme coup.
        boolean stab = !dealing && Spears.piercing(p.getInventory().getItemInMainHand());
        if (stab && s.stab == now) return;
        if (stab) s.stab = now;
        double charge = fights(p) ? CombatMath.charge(now - s.last, speedOf(p)) : 1.0;
        // Accroupi derriere son bouclier, on frappe encore, mais jamais a plus de 100 %.
        if (crouchShielding(p)) charge = Math.min(charge, 1.0);
        s.charge = charge;
        s.last = now;
        s.buffered = null;
        if (!dealing && holds() && plugin.game().isRunning() && LegacyCombatListener.aimedAt(p, LegacyCombatListener.KEPT) == target) s.aimed = now;
        full(p, true);
        // Le coup du jeu se joue juste apres cet evenement ; au tick suivant (avant que le jeu ne l'envoie), tout est rendu.
        Bukkit.getScheduler().runTask(plugin, () -> full(p, false));
    }

    private static void full(Player p, boolean on) {
        set(p, Attribute.ATTACK_SPEED, CT_FULL, on ? FULL : 0);
    }

    /** Le coup garde part a 100 %, si l'ennemi est toujours au bout du viseur. */
    private void buffered(Player p, State s, int now) {
        LivingEntity t = s.buffered;
        if (t == null || CombatMath.charge(now - s.last, speedOf(p)) < 1.0) return;
        s.buffered = null;
        if (!t.isValid() || t.isDead() || p.isDead() || !fights(p) || !inSight(p, t, reach(p))) return;
        strike(p, t, true);
    }

    /** Un coup porte par le plugin, qui passe par les memes regles qu'un clic. */
    private void strike(Player p, LivingEntity target, boolean swing) {
        dealing = true;
        try {
            if (swing) p.swingMainHand();
            p.attack(target);
        } finally {
            dealing = false;
            full(p, false);
        }
    }

    /** La portee de frappe du joueur (celle du Combat Test, et ce que lui ajoutent ses capacites). */
    private static double reach(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        return a == null ? 3.0 : Math.max(0.5, a.getValue());
    }

    /** L'entite est-elle au bout du viseur, a portee, sans mur entre les deux ? */
    private static boolean inSight(Player p, LivingEntity t, double reach) {
        if (!t.getWorld().equals(p.getWorld())) return false;
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        var hit = t.getBoundingBox().expand(0.1).rayTrace(eye.toVector(), dir, reach);
        if (hit == null) return false;
        var block = p.getWorld().rayTraceBlocks(eye, dir, reach, FluidCollisionMode.NEVER, true);
        return block == null || block.getHitPosition().distanceSquared(eye.toVector()) >= hit.getHitPosition().distanceSquared(eye.toVector());
    }

    /**
     * Clic maintenu (regle clic-maintenu) : tant que l'ennemi reste dans le viseur, le coup suivant part un tick apres 100 %,
     * comme au Combat Test. Le jeu ne dit pas au serveur quand le bouton est relache : l'enchainement s'arrete quand le
     * viseur quitte l'ennemi.
     */
    private void chain(Player p, State s, int now) {
        if (s.aimed < 0) return;
        if (!holds() || !plugin.game().isRunning() || p.isDead() || !fights(p)) { s.aimed = -1; return; }
        if (LegacyCombatListener.aimedAt(p, LegacyCombatListener.KEPT) == null) {
            if (now - s.aimed > LegacyCombatListener.LOST) s.aimed = -1;
            return;
        }
        s.aimed = now;
        if (now - s.last < CombatMath.ticksTo(speedOf(p), 1.0) + 1) return;
        LivingEntity target = LegacyCombatListener.aimedAt(p, reach(p));
        if (target != null) strike(p, target, true);
    }

    /** On frappe a travers l'herbe, les fleurs et tout ce qui ne bloque pas le passage (le coup d'estoc d'une lance y passe deja). */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onThroughGrass(PlayerInteractEvent e) {
        if (!enabled() || e.getAction() != Action.LEFT_CLICK_BLOCK || e.getClickedBlock() == null || !e.getClickedBlock().isPassable()) return;
        Player p = e.getPlayer();
        if (!fights(p) || Spears.piercing(p.getInventory().getItemInMainHand())) return;
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTrace(eye, eye.getDirection(), reach(p), FluidCollisionMode.NEVER, true, 0.0,
                ent -> ent != p && ent instanceof LivingEntity le && !le.isDead() && !(ent instanceof org.bukkit.entity.ArmorStand));
        if (r == null || !(r.getHitEntity() instanceof LivingEntity target)) return;
        e.setCancelled(true);
        strike(p, target, false);
    }

    // ------------------------------------------------------------------ les degats

    /**
     * Les degats d'un coup : un critique (en tombant, meme en courant) fait 1,5 fois les degats enchantements compris.
     * L'invulnerabilite laissee a la victime suit la vitesse de l'arme ; les projectiles n'en laissent pas ; le balayage
     * d'aujourd'hui est remplace par celui du Combat Test.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity victim)) return;
        if (!enabled()) {
            if (victim.getMaximumNoDamageTicks() != 20) victim.setMaximumNoDamageTicks(20);
            return;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) { e.setCancelled(true); return; }
        // Seul un coup qui touche une victime sans invulnerabilite la rend invulnerable : lui seul en fixe la duree.
        boolean fresh = victim.getNoDamageTicks() <= victim.getMaximumNoDamageTicks() / 2.0;
        EntityDamageByEntityEvent by = e instanceof EntityDamageByEntityEvent x ? x : null;
        if (by != null && e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK && by.getDamager() instanceof Player p
                && !sweeping && !Effects.isAbilityDamage() && hitting(p) && !Spears.charging(p)) {
            hit(p, victim, by);
            if (fresh) victim.setMaximumNoDamageTicks(CombatMath.immunity(speedOf(p)));
            return;
        }
        if (fresh && victim.getMaximumNoDamageTicks() != 20) victim.setMaximumNoDamageTicks(20);
        if (by != null && by.getDamager() instanceof Projectile) keepImmunity(victim);
    }

    /** Vrai pendant un coup du joueur (le temps ou le jeu frappe a pleine puissance). */
    private static boolean hitting(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        return a != null && a.getModifier(CT_FULL) != null;
    }

    private void hit(Player p, LivingEntity victim, EntityDamageByEntityEvent e) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType() == Material.MACE) return; // la masse frappe comme aujourd'hui
        AttributeInstance attr = p.getAttribute(Attribute.ATTACK_DAMAGE);
        double weapon = attr == null ? 1.0 : attr.getValue();
        double enchant = Math.max(0, e.getDamage() - weapon * (e.isCritical() ? 1.5 : 1.0));
        boolean crit = e.isCritical() || (weapon > 0 && falling(p));
        if (crit && !e.isCritical()) {
            victim.getWorld().spawnParticle(Particle.CRIT, victim.getLocation().add(0, victim.getHeight() / 2, 0), 12, 0.3, 0.5, 0.3, 0.2);
            victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
        }
        e.setDamage(CombatMath.testDamage(weapon, enchant, crit));
        State s = state(p);
        int edge = hand.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SWEEPING_EDGE);
        CombatMath.Kind kind = CombatMath.kind(hand.getType().name());
        if (edge > 0 && (kind == CombatMath.Kind.SWORD || kind == CombatMath.Kind.AXE) && s.charge >= CombatMath.sweepCharge(kind)) {
            double sweep = 1.0 + CombatMath.sweepRatio(edge) * weapon;
            Bukkit.getScheduler().runTask(plugin, () -> sweep(p, victim, sweep));
        }
    }

    /** En tombant : pas au sol, ni sur une echelle, ni dans l'eau, ni aveugle, ni sur une monture. */
    @SuppressWarnings("deprecation")
    private static boolean falling(Player p) {
        return p.getFallDistance() > 0 && !p.isOnGround() && !p.isClimbing() && !p.isInWater() && !p.isInsideVehicle()
                && !p.hasPotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS);
    }

    /** Le balayage : les ennemis autour de la victime prennent une part des degats et un peu de recul. */
    private void sweep(Player p, LivingEntity victim, double damage) {
        if (!p.isOnline() || !victim.isValid()) return;
        double yaw = Math.toRadians(p.getLocation().getYaw());
        for (Entity en : victim.getWorld().getNearbyEntities(victim.getBoundingBox().expand(1.0, 0.25, 1.0))) {
            if (!(en instanceof LivingEntity le) || le == p || le == victim || le instanceof org.bukkit.entity.ArmorStand) continue;
            if (le instanceof Player other && !Effects.isEnemy(p, other)) continue;
            if (le.getLocation().distanceSquared(p.getLocation()) >= 9.0) continue;
            sweeping = true;
            try { le.damage(damage, p); } finally { sweeping = false; }
            le.knockback(0.4, Math.sin(yaw), -Math.cos(yaw));
        }
        Location at = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize()).add(0, p.getHeight() * 0.5, 0);
        p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, at, 1);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1f);
    }

    /** Un projectile ne rend pas invulnerable : au tick suivant, la victime retrouve l'invulnerabilite qu'elle avait. */
    private void keepImmunity(LivingEntity victim) {
        int before = victim.getNoDamageTicks();
        int set = victim.getMaximumNoDamageTicks();
        Bukkit.getScheduler().runTask(plugin, () -> {
            // Seulement si rien d'autre ne l'a touchee entre-temps.
            if (victim.isValid() && victim.getNoDamageTicks() >= set - 1) victim.setNoDamageTicks(Math.max(0, before - 1));
        });
    }

    // ------------------------------------------------------------------ le recul

    /**
     * En l'air, on est repousse vers le haut aussi ; derriere un bouclier, de moitie ; le bouclier ne repousse plus
     * l'attaquant. (Le recul de l'evenement s'ajoute a la vitesse de la victime.)
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent e) {
        if (!enabled() || !(e.getEntity() instanceof LivingEntity v)) return;
        var cause = e.getCause();
        if (cause == EntityKnockbackEvent.Cause.SHIELD_BLOCK) { e.setCancelled(true); return; }
        if (cause != EntityKnockbackEvent.Cause.DAMAGE && cause != EntityKnockbackEvent.Cause.ENTITY_ATTACK
                && cause != EntityKnockbackEvent.Cause.SWEEP_ATTACK) return;
        Vector now = v.getVelocity();
        Vector fin = now.clone().add(e.getKnockback());
        if (!v.isOnGround()) {
            double strength = e instanceof com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent k ? k.getKnockbackStrength() : 0.4;
            fin.setY(CombatMath.airKnockbackY(now.getY(), strength));
        }
        if (v instanceof Player pv && state(pv).shielded == Bukkit.getCurrentTick()) {
            fin.setX(now.getX() / 2 + (fin.getX() - now.getX() / 2) * 0.5);
            fin.setZ(now.getZ() / 2 + (fin.getZ() - now.getZ() / 2) * 0.5);
        }
        e.setKnockback(fin.subtract(now));
    }

    // ------------------------------------------------------------------ le bouclier

    /** Accroupi, au sol, un bouclier en main gauche qui n'est pas bloque, sans rien utiliser d'autre. */
    @SuppressWarnings("deprecation")
    private static boolean crouchShielding(Player v) {
        if (!v.isSneaking() || !v.isOnGround() || v.hasActiveItem()) return false;
        ItemStack off = v.getInventory().getItemInOffHand();
        return off.getType() == Material.SHIELD && !v.hasCooldown(off);
    }

    /** La source du coup est-elle devant (74 degres de chaque cote du regard) ? */
    private static boolean inFront(Player v, Location from) {
        if (from == null) return false;
        Vector look = v.getLocation().getDirection().setY(0);
        Vector to = from.toVector().subtract(v.getLocation().toVector()).setY(0);
        if (look.lengthSquared() < 1e-6 || to.lengthSquared() < 1e-6) return true;
        return look.angle(to) <= Math.toRadians(SHIELD_ANGLE);
    }

    private static boolean banner(ItemStack shield) {
        if (shield.hasData(DataComponentTypes.BASE_COLOR)) return true;
        var layers = shield.getData(DataComponentTypes.BANNER_PATTERNS);
        return layers != null && !layers.patterns().isEmpty();
    }

    private static boolean melee(DamageType t) {
        return t == DamageType.PLAYER_ATTACK || t == DamageType.MOB_ATTACK || t == DamageType.MOB_ATTACK_NO_AGGRO
                || t == DamageType.STING || t == DamageType.MACE_SMASH;
    }

    /**
     * Le bouclier accroupi (main gauche) : il arrete 5 degats d'un coup de melee (10 avec une banniere), tous ceux d'une
     * fleche ou d'une explosion qu'aucun joueur n'a causee. Le bouclier leve au clic droit, lui, suit son composant.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCrouchShield(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player v) || Effects.isAbilityDamage() || !crouchShielding(v)) return;
        var source = e.getDamageSource();
        DamageType type = source.getDamageType();
        boolean projectile = e.getDamager() instanceof Projectile;
        boolean explosion = type == DamageType.EXPLOSION;
        if (!projectile && !explosion && !melee(type)) return;
        Location from = source.getSourceLocation() != null ? source.getSourceLocation() : e.getDamager().getLocation();
        if (!inFront(v, from)) return;
        ItemStack shield = v.getInventory().getItemInOffHand();
        double damage = e.getDamage();
        double blocked = projectile || explosion ? damage : CombatMath.shieldBlocks(damage, banner(shield));
        if (blocked <= 0) return;
        if (projectile) e.setCancelled(true);
        else e.setDamage(Math.max(0, damage - blocked));
        state(v).shielded = Bukkit.getCurrentTick();
        // Le bouclier d'Anna (le Village Cocorico) compte ses coups (game/EchoItems.java).
        plugin.echoItems().shieldBlocked(v, shield);
        v.getWorld().playSound(v.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 0.8f + random.nextFloat() * 0.4f);
        if (blocked >= 3) v.damageItemStack(EquipmentSlot.OFF_HAND, 1 + (int) Math.floor(blocked));
        // Une hache bloque le bouclier 1,6 seconde.
        if (!projectile && source.getCausingEntity() instanceof LivingEntity attacker && attacker.getEquipment() != null
                && attacker.getEquipment().getItemInMainHand().getType().name().endsWith("_AXE")
                && !attacker.getEquipment().getItemInMainHand().getType().name().endsWith("PICKAXE")) {
            v.setCooldown(Material.SHIELD, AXE_STUN);
            v.getWorld().playSound(v.getLocation(), Sound.ITEM_SHIELD_BREAK, 0.8f, 0.8f + random.nextFloat() * 0.4f);
        }
    }

    /** Le bouclier leve au clic droit a arrete le coup : le recul est de moitie (rien quand il a tout arrete, comme aujourd'hui). */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShieldBlock(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player v)) return;
        if (e.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING) && e.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0)
            state(v).shielded = Bukkit.getCurrentTick();
    }

    /** Le bouclier du Combat Test, avec ou sans banniere. */
    private static BlocksAttacks buildShield(boolean banner) {
        var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.DAMAGE_TYPE);
        var meleeTypes = RegistrySet.keySet(RegistryKey.DAMAGE_TYPE, DamageTypeKeys.PLAYER_ATTACK, DamageTypeKeys.MOB_ATTACK,
                DamageTypeKeys.MOB_ATTACK_NO_AGGRO, DamageTypeKeys.STING, DamageTypeKeys.MACE_SMASH);
        var explosion = RegistrySet.keySet(RegistryKey.DAMAGE_TYPE, DamageTypeKeys.EXPLOSION);
        return BlocksAttacks.blocksAttacks()
                .blockDelaySeconds(0f)
                .disableCooldownScale(AXE_STUN / AXE_STUN_TODAY)
                .addDamageReduction(DamageReduction.damageReduction().type(meleeTypes).horizontalBlockingAngle((float) SHIELD_ANGLE).base(banner ? 10f : 5f).factor(0f).build())
                .addDamageReduction(DamageReduction.damageReduction().type(registry.getTag(DamageTypeTagKeys.IS_PROJECTILE)).horizontalBlockingAngle((float) SHIELD_ANGLE).base(0f).factor(1f).build())
                .addDamageReduction(DamageReduction.damageReduction().type(explosion).horizontalBlockingAngle((float) SHIELD_ANGLE).base(0f).factor(1f).build())
                .itemDamage(ItemDamageFunction.itemDamageFunction().threshold(3f).base(1f).factor(1f).build())
                .bypassedBy(io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry(io.papermc.paper.registry.RegistryKey.DAMAGE_TYPE).getTag(io.papermc.paper.registry.keys.tags.DamageTypeTagKeys.BYPASSES_SHIELD))
                .blockSound(Key.key("minecraft", "item.shield.block"))
                .disableSound(Key.key("minecraft", "item.shield.break"))
                .build();
    }

    private BlocksAttacks plainShield, bannerShield;

    /** Le bouclier est-il deja celui du Combat Test ? (le delai d'activation nul et l'echelle de 0,32 le signent) */
    private static boolean isTestShield(ItemStack it) {
        if (!it.isDataOverridden(DataComponentTypes.BLOCKS_ATTACKS)) return false;
        BlocksAttacks b = it.getData(DataComponentTypes.BLOCKS_ATTACKS);
        return b != null && b.blockDelaySeconds() == 0f && Math.abs(b.disableCooldownScale() - AXE_STUN / AXE_STUN_TODAY) < 1e-4;
    }

    private static float meleeBase(ItemStack it) {
        BlocksAttacks b = it.getData(DataComponentTypes.BLOCKS_ATTACKS);
        return b == null || b.damageReductions().isEmpty() ? -1 : b.damageReductions().get(0).base();
    }

    /** Chaque seconde (et quand la regle change) : les boucliers des joueurs suivent le combat de la partie. */
    private void shields() {
        boolean on = enabled();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (it == null || it.getType() != Material.SHIELD) continue;
                boolean ours = isTestShield(it);
                if (!on) {
                    if (!ours) continue;
                    it.resetData(DataComponentTypes.BLOCKS_ATTACKS);
                } else {
                    boolean banner = banner(it);
                    if (ours && meleeBase(it) == (banner ? 10f : 5f)) continue;
                    if (plainShield == null) { plainShield = buildShield(false); bannerShield = buildShield(true); }
                    it.setData(DataComponentTypes.BLOCKS_ATTACKS, banner ? bannerShield : plainShield);
                }
                inv.setItem(i, it);
            }
        }
    }

    // ------------------------------------------------------------------ haches, arcs, projectiles, potions, repas

    /** La hache ne s'use que d'un point par coup (deux aujourd'hui). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAxeWear(PlayerItemDamageEvent e) {
        if (enabled() && CombatMath.kind(e.getItem().getType().name()) == CombatMath.Kind.AXE && e.getOriginalDamage() >= 2)
            e.setDamage(Math.min(e.getDamage(), 1));
    }

    /**
     * L'arc : imprecision 0,25 fois la fatigue (0,5 jusqu'a 3 secondes bande, puis de plus en plus), critique perdu apres
     * 3 secondes ; l'arbalete : imprecision 0,25. Seul l'elan horizontal du tireur s'ajoute a la fleche.
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        // Avant les arcs de la Lootbox (qui tirent droit), et seulement pour une fleche tiree par le joueur lui-meme.
        if (!enabled() || !(e.getEntity() instanceof Player p) || !(e.getProjectile() instanceof AbstractArrow arrow) || e.getBow() == null
                || arrow.getShooter() != p) return;
        Vector look = p.getEyeLocation().getDirection().normalize();
        Vector v = arrow.getVelocity();
        double inaccuracy, speed;
        if (e.getBow().getType() == Material.BOW) {
            int drawn = p.getActiveItemUsedTime();
            inaccuracy = CombatMath.bowInaccuracy(drawn);
            speed = e.getForce() * 3.0;
            if (!CombatMath.bowKeepsCrit(drawn)) arrow.setCritical(false);
        } else if (e.getBow().getType() == Material.CROSSBOW) {
            // Seule la fleche tiree droit devant (pas celles de Tir multiple, tirees de biais).
            if (v.lengthSquared() < 1e-6 || v.angle(look) > Math.toRadians(4)) return;
            inaccuracy = 0.25;
            speed = v.length();
        } else return;
        if (speed <= 0) return;
        double dev = 0.0172275 * inaccuracy;
        Vector dir = look.clone().add(new Vector(triangle(dev), triangle(dev), triangle(dev))).multiply(speed);
        State s = state(p);
        if (s.before != null && s.at != null && s.before.getWorld().equals(s.at.getWorld())) {
            Vector move = s.at.toVector().subtract(s.before.toVector());
            if (move.lengthSquared() < 4) dir.add(new Vector(move.getX(), 0, move.getZ()));
        }
        arrow.setVelocity(dir);
    }

    private double triangle(double deviation) {
        return deviation * (random.nextDouble() - random.nextDouble());
    }

    /** Boules de neige et oeufs : une toutes les 4 ticks. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onThrow(ProjectileLaunchEvent e) {
        if (!enabled() || !(e.getEntity().getShooter() instanceof Player p)) return;
        if (e.getEntity() instanceof Snowball) p.setCooldown(Material.SNOWBALL, 4);
        else if (e.getEntity() instanceof Egg) p.setCooldown(Material.EGG, 4);
    }

    /** Boules de neige et oeufs repoussent les joueurs (un coup sans degats). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLightHit(ProjectileHitEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Snowball || e.getEntity() instanceof Egg)) return;
        if (!(e.getHitEntity() instanceof Player target) || !(e.getEntity().getShooter() instanceof Player p) || p.equals(target)) return;
        if (!plugin.game().isRunning() && !com.kiokouwhite.crossfight.util.Mannequins.isMannequin(target)) return;
        target.damage(0.0001, org.bukkit.damage.DamageSource.builder(DamageType.THROWN).withCausingEntity(p).withDirectEntity(e.getEntity()).build());
    }

    /** Soin instantane : 6 par niveau (au lieu de 4, puis 8). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInstantHealth(EntityRegainHealthEvent e) {
        if (enabled() && e.getRegainReason() == EntityRegainHealthEvent.RegainReason.MAGIC) e.setAmount(e.getAmount() * CombatMath.INSTANT_HEALTH);
    }

    /** Un coup (d'un joueur ou d'une creature, de pres ou de loin) interrompt le repas ou la boisson. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitWhileEating(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player v) || !v.hasActiveItem()) return;
        Entity d = e.getDamager();
        Object source = d instanceof Projectile pr ? pr.getShooter() : d;
        if (!(source instanceof LivingEntity) || source == v) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (v.isOnline() && v.hasActiveItem() && v.getActiveItem().hasData(DataComponentTypes.CONSUMABLE)) v.clearActiveItem();
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        states.remove(e.getPlayer().getUniqueId());
        clear(e.getPlayer());
    }
}
