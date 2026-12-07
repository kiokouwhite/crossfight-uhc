package com.kiokouwhite.crossfight.listener;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.CombatMath;
import com.kiokouwhite.crossfight.game.CombatMode;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Weapons;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Le combat de Minecraft Bedrock tel qu'on le joue sur The Hive (regle combat : bedrock). LegacyCombatListener s'occupe de
 * ce qu'il partage avec les combats 1.7 et 1.8 : pas de temps de recharge d'attaque, pas de balayage, six coups par seconde
 * au plus, et le recul (0,4 a l'horizontale et a la verticale, en l'air aussi), sans bonus en courant. Ici :
 *  - les degats des armes de Bedrock : epee 5 a 9 (diamant 8), hache 4 a 8, pioche et houe 3 a 7, pelle 2 a 6, trident 9 ;
 *    la lance, ceux d'aujourd'hui (1 a 5, fer 3), et sa charge au clic droit garde les siens (Spears.java) ; les armes
 *    des personnages gardent les leurs ;
 *  - Tranchant 1,25 par niveau, Chatiment et Fleau des arthropodes 2,5 (contre leurs cibles), Empalement 2,5 contre une
 *    cible dans l'eau ou sous la pluie, le tout arrondi vers le bas (Tranchant V : 6) ;
 *  - pas de coup critique (The Hive les retire) ;
 *  - les projectiles ne prennent pas l'elan du tireur ; une fleche d'arbalete fait toujours 9 ; ses propres fleches ne
 *    touchent pas le tireur (pas d'envol a l'arc : The Hive le retire) ;
 *  - accroupi, un bouclier (dans une main ou l'autre) se leve au bout de 5 ticks ; il arrete tout coup de melee, projectile
 *    (sauf Perforation) ou explosion de creeper ou de TNT allumee par un joueur venu de devant (180 degres), sans degats ni
 *    recul ; il repousse l'attaquant ; une hache le bloque 5 secondes ; il s'use des degats arretes, arrondis au-dessus,
 *    a partir de 3 ; il se baisse 5 ticks apres chaque coup porte ;
 *  - le bouclier leve au clic droit repousse lui aussi l'attaquant ;
 *  - la pomme doree enchantee donne Regeneration II pendant 30 secondes (20 aujourd'hui) ;
 *  - la regeneration naturelle rend 1 PV toutes les 4 secondes, sans l'acceleration de la saturation.
 */
public final class BedrockCombatListener implements Listener {

    private static final NamespacedKey BASE_DAMAGE = NamespacedKey.minecraft("base_attack_damage");

    /** Le bouclier accroupi se leve au bout de 5 ticks, et 5 ticks apres un coup porte. */
    private static final int RAISE = 5;
    /** Une hache bloque les boucliers 5 secondes. */
    private static final int AXE_STUN = 100;
    /** Le bouclier repousse l'attaquant de 0,5. */
    private static final double SHIELD_PUSH = 0.5;
    /** La regeneration naturelle : 1 PV toutes les 80 ticks (10 avec la saturation aujourd'hui). */
    private static final int REGEN = 80, REGEN_TODAY = 10;

    private final CrossfightPlugin plugin;
    private final Random random = new Random();

    /** Le tick ou chaque joueur s'est accroupi. */
    private final Map<UUID, Integer> sneakSince = new HashMap<>();
    /** Le tick du dernier coup porte par chaque joueur. */
    private final Map<UUID, Integer> lastAttack = new HashMap<>();
    /** Les reglages de Paper de chaque monde avant le combat bedrock : critiques coupes, elan des projectiles coupe. */
    private final Map<UUID, boolean[]> saved = new HashMap<>();
    private boolean configBroken;
    private boolean wasOn;
    private int ticks;

    public BedrockCombatListener(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.game().rules().combat() == CombatMode.BEDROCK;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** Quand la regle change, tout suit tout de suite ; chaque seconde, les reglages sont repris (mondes charges depuis, /paper reload). */
    private void tick() {
        boolean on = enabled();
        if (on == wasOn && ++ticks % 20 != 0) return;
        wasOn = on;
        sync(on);
    }

    private void sync(boolean on) {
        for (World w : Bukkit.getWorlds()) worldFlags(w, on);
        for (Player p : Bukkit.getOnlinePlayers()) regen(p, on);
        if (!on) { sneakSince.clear(); lastAttack.clear(); }
    }

    /** A l'arret du plugin : les mondes et les joueurs reprennent leurs reglages. */
    public void stop() {
        sync(false);
        wasOn = false;
    }

    /** La regeneration de Bedrock : la saturation n'accelere plus la regeneration naturelle. */
    private static void regen(Player p, boolean on) {
        if (on && p.getSaturatedRegenRate() != REGEN) p.setSaturatedRegenRate(REGEN);
        else if (!on && p.getSaturatedRegenRate() == REGEN) p.setSaturatedRegenRate(REGEN_TODAY);
    }

    /**
     * Les coups critiques et l'elan des projectiles se coupent dans les reglages de Paper de chaque monde
     * (entities.behavior.disable-player-crits et misc.disable-relative-projectile-velocity), sans toucher au fichier.
     */
    private void worldFlags(World w, boolean on) {
        if (configBroken || (!on && !saved.containsKey(w.getUID()))) return;
        try {
            Object handle = w.getClass().getMethod("getHandle").invoke(w);
            Object config = handle.getClass().getMethod("paperConfig").invoke(handle);
            Object behavior = field(field(config, "entities"), "behavior");
            Object misc = field(config, "misc");
            Field crits = behavior.getClass().getField("disablePlayerCrits");
            Field relative = misc.getClass().getField("disableRelativeProjectileVelocity");
            if (on) {
                saved.putIfAbsent(w.getUID(), new boolean[]{crits.getBoolean(behavior), relative.getBoolean(misc)});
                crits.setBoolean(behavior, true);
                relative.setBoolean(misc, true);
            } else {
                boolean[] old = saved.remove(w.getUID());
                crits.setBoolean(behavior, old[0]);
                relative.setBoolean(misc, old[1]);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            configBroken = true;
            plugin.getLogger().warning("Combat bedrock : reglages de Paper introuvables (" + ex + ") ; les coups critiques "
                    + "et l'elan des projectiles restent ceux du jeu.");
        }
    }

    private static Object field(Object o, String name) throws ReflectiveOperationException {
        return o.getClass().getField(name).get(o);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        regen(e.getPlayer(), enabled());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        sneakSince.remove(id);
        lastAttack.remove(id);
    }

    // ------------------------------------------------------------------ les degats

    /**
     * L'ecart entre les degats d'un objet a Bedrock et ceux du jeu. Zero pour une arme de personnage (elle garde ses
     * degats) et pour la masse (les memes partout).
     */
    static double weaponDelta(ItemStack hand) {
        Material type = hand == null ? Material.AIR : hand.getType();
        double bedrock = CombatMath.bedrockWeapon(type.name());
        if (bedrock < 0) return 0;
        double base = 0;
        if (!type.isAir()) {
            ItemAttributeModifiers mods = hand.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (mods != null) for (ItemAttributeModifiers.Entry en : mods.modifiers()) {
                AttributeModifier m = en.modifier();
                if (!en.attribute().equals(Attribute.ATTACK_DAMAGE) || !en.getGroup().test(EquipmentSlot.HAND)
                        || m.getOperation() != AttributeModifier.Operation.ADD_NUMBER) continue;
                if (m.getKey().equals(Weapons.DAMAGE_KEY)) return 0;
                if (m.getKey().equals(BASE_DAMAGE)) base += m.getAmount();
            }
        }
        return bedrock - (1.0 + base);
    }

    /**
     * Les degats de Bedrock, avant que les capacites ne les lisent : un coup fait les degats de l'arme de Bedrock (Force
     * comprise) plus ceux des enchantements arrondis vers le bas, jamais de critique ; une fleche d'arbalete fait 9 ;
     * Empalement compte contre une cible dans l'eau ou sous la pluie ; ses propres fleches ne touchent pas le tireur.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof LivingEntity victim) || Effects.isAbilityDamage()) return;
        Entity d = e.getDamager();
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK && d instanceof Player p) {
            melee(p, victim, e);
        } else if (d instanceof Trident t) {
            int impaling = t.getItemStack().getEnchantmentLevel(Enchantment.IMPALING);
            if (impaling > 0 && victim.isInWaterOrRain() && !Tag.ENTITY_TYPES_SENSITIVE_TO_IMPALING.isTagged(victim.getType()))
                e.setDamage(e.getDamage() + CombatMath.bedrockEnchant(0, 0, 0, impaling));
        } else if (d instanceof AbstractArrow arrow) {
            if (victim.equals(arrow.getShooter())) { e.setCancelled(true); return; }
            ItemStack weapon = arrow.getWeapon();
            if (weapon != null && weapon.getType() == Material.CROSSBOW) e.setDamage(CombatMath.BEDROCK_CROSSBOW);
        }
    }

    private static void melee(Player p, LivingEntity victim, EntityDamageByEntityEvent e) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType() == Material.MACE) return; // la masse frappe comme aujourd'hui
        if (Spears.charging(p)) return;              // la charge de la lance aussi : ses degats suivent sa vitesse
        AttributeInstance attr = p.getAttribute(Attribute.ATTACK_DAMAGE);
        double weapon = (attr == null ? 1.0 : attr.getValue()) + weaponDelta(hand);
        var type = victim.getType();
        int smite = Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(type) ? hand.getEnchantmentLevel(Enchantment.SMITE) : 0;
        int bane = Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(type) ? hand.getEnchantmentLevel(Enchantment.BANE_OF_ARTHROPODS) : 0;
        int impaling = victim.isInWaterOrRain() ? hand.getEnchantmentLevel(Enchantment.IMPALING) : 0;
        double enchant = CombatMath.bedrockEnchant(hand.getEnchantmentLevel(Enchantment.SHARPNESS), smite, bane, impaling);
        e.setDamage(Math.max(0, weapon) + enchant);
    }

    // ------------------------------------------------------------------ le bouclier

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        if (e.isSneaking()) sneakSince.put(id, Bukkit.getCurrentTick());
        else sneakSince.remove(id);
    }

    /** Un coup porte baisse le bouclier accroupi. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        if (enabled() && e.willAttack()) lastAttack.put(e.getPlayer().getUniqueId(), Bukkit.getCurrentTick());
    }

    /**
     * La main du bouclier leve en s'accroupissant, ou null : accroupi depuis 5 ticks, sans coup porte depuis 5 ticks, un
     * bouclier qu'aucune hache ne bloque dans une main, sans rien utiliser (le bouclier leve au clic droit suit le jeu).
     */
    @SuppressWarnings("deprecation")
    private EquipmentSlot crouchShield(Player p) {
        if (!p.isSneaking() || p.hasActiveItem()) return null;
        EquipmentSlot slot = p.getInventory().getItemInOffHand().getType() == Material.SHIELD ? EquipmentSlot.OFF_HAND
                : p.getInventory().getItemInMainHand().getType() == Material.SHIELD ? EquipmentSlot.HAND : null;
        if (slot == null || p.hasCooldown(p.getInventory().getItem(slot))) return null;
        int now = Bukkit.getCurrentTick();
        int since = sneakSince.computeIfAbsent(p.getUniqueId(), k -> now);
        int struck = lastAttack.getOrDefault(p.getUniqueId(), -1000);
        return now - Math.max(since, struck) >= RAISE ? slot : null;
    }

    private static boolean meleeType(DamageType t) {
        return t == DamageType.PLAYER_ATTACK || t == DamageType.MOB_ATTACK || t == DamageType.MOB_ATTACK_NO_AGGRO
                || t == DamageType.STING || t == DamageType.MACE_SMASH;
    }

    /** La source est-elle devant (180 degres, la hauteur ne compte pas) ? */
    private static boolean inFront(Player v, Location from) {
        Vector look = v.getLocation().getDirection().setY(0);
        Vector to = from.toVector().subtract(v.getLocation().toVector()).setY(0);
        if (look.lengthSquared() < 1e-6 || to.lengthSquared() < 1e-6) return true;
        return look.dot(to) >= 0;
    }

    private static boolean axe(LivingEntity attacker) {
        if (attacker.getEquipment() == null) return false;
        String name = attacker.getEquipment().getItemInMainHand().getType().name();
        return name.endsWith("_AXE") && !name.endsWith("PICKAXE");
    }

    /** Le bouclier accroupi arrete le coup : ni degats ni recul ; l'attaquant au corps a corps est repousse. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCrouchShield(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player v) || Effects.isAbilityDamage()) return;
        EquipmentSlot slot = crouchShield(v);
        if (slot == null) return;
        DamageSource source = e.getDamageSource();
        Entity d = e.getDamager();
        boolean projectile = d instanceof Projectile;
        boolean hand = !projectile && meleeType(source.getDamageType());
        boolean blast = d instanceof Creeper || (d instanceof TNTPrimed tnt && tnt.getSource() instanceof Player);
        if (!projectile && !hand && !blast) return;
        if (d instanceof AbstractArrow a && a.getPierceLevel() > 0) return; // Perforation traverse le bouclier
        Location from = projectile ? d.getLocation().subtract(d.getVelocity())
                : source.getSourceLocation() != null ? source.getSourceLocation() : d.getLocation();
        if (!inFront(v, from)) return;
        double damage = e.getDamage();
        e.setCancelled(true);
        // Le bouclier d'Anna (le Village Cocorico) compte ses coups (game/EchoItems.java).
        plugin.echoItems().shieldBlocked(v, v.getInventory().getItem(slot));
        v.getWorld().playSound(v.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 0.8f + random.nextFloat() * 0.4f);
        int wear = CombatMath.bedrockShieldWear(damage);
        if (wear > 0) v.damageItemStack(slot, wear);
        if (!hand || !(source.getCausingEntity() instanceof LivingEntity attacker) || attacker.equals(v)) return;
        if (axe(attacker)) {
            v.setCooldown(v.getInventory().getItem(slot), AXE_STUN);
            v.getWorld().playSound(v.getLocation(), Sound.ITEM_SHIELD_BREAK, 0.8f, 0.8f + random.nextFloat() * 0.4f);
        }
        push(attacker, v);
    }

    /** Le bouclier leve au clic droit a arrete un coup de melee : l'attaquant est repousse aussi. */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShieldBlock(EntityDamageByEntityEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player v) || e.getDamager() instanceof Projectile) return;
        var BLOCKING = EntityDamageEvent.DamageModifier.BLOCKING;
        if (!e.isApplicable(BLOCKING) || e.getDamage(BLOCKING) >= 0 || !meleeType(e.getDamageSource().getDamageType())) return;
        if (e.getDamageSource().getCausingEntity() instanceof LivingEntity attacker && !attacker.equals(v)) push(attacker, v);
    }

    /**
     * Repousse l'attaquant loin du bouclier, de 0,5 a l'horizontale et jusqu'a 0,4 en hauteur. Le jeu ne l'envoie pas a un
     * joueur qui attaque : la vitesse est posee au tick suivant, une fois le coup fini.
     */
    private void push(LivingEntity attacker, Player defender) {
        AttributeInstance firm = attacker.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        double strength = SHIELD_PUSH * (1 - (firm == null ? 0 : Math.min(1, firm.getValue())));
        if (strength <= 0) return;
        double dx = attacker.getLocation().getX() - defender.getLocation().getX();
        double dz = attacker.getLocation().getZ() - defender.getLocation().getZ();
        double far = Math.sqrt(dx * dx + dz * dz);
        if (far < 1e-4) {
            Vector look = defender.getLocation().getDirection();
            dx = look.getX();
            dz = look.getZ();
            far = Math.max(1e-4, Math.sqrt(dx * dx + dz * dz));
        }
        double nx = dx / far, nz = dz / far;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!attacker.isValid()) return;
            Vector v = attacker.getVelocity();
            attacker.setVelocity(new Vector(v.getX() / 2 + nx * strength, Math.min(0.4, v.getY() / 2 + 0.4), v.getZ() / 2 + nz * strength));
        });
    }

    // ------------------------------------------------------------------ les pommes

    /** La pomme doree enchantee de Bedrock : Regeneration II pendant 30 secondes (le reste comme aujourd'hui). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNotchApple(PlayerItemConsumeEvent e) {
        if (!enabled() || e.getItem().getType() != Material.ENCHANTED_GOLDEN_APPLE) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            PotionEffect regen = p.getPotionEffect(PotionEffectType.REGENERATION);
            if (regen != null && (regen.getAmplifier() > 1 || regen.getDuration() >= 20 * 30)) return;
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 30, 1));
        });
    }
}
