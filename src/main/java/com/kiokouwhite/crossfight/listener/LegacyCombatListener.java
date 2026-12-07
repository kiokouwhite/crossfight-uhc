package com.kiokouwhite.crossfight.listener;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.CombatMath;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Mannequins;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.util.RayTraceResult;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Combat facon 1.7.10 ou 1.8.9 (regle combat : 1.7 ou 1.8). Les deux versions se battaient pareil cote serveur ; ce qui les
 * separe tient au jeu de chaque joueur (le delai apres un coup dans le vide de la 1.8 : le jeu d'aujourd'hui l'a deja). Pour tous les deux :
 *  - aucun temps de recharge d'attaque (spam clic a pleine puissance), pas d'attaque balayante ;
 *  - six coups par seconde au plus ; avec la regle clic-maintenu (non par defaut), un clic sur un ennemi enchaine ensuite
 *    les coups tout seul, a ce rythme, tant qu'il reste dans le viseur ;
 *  - le recul d'epoque : 0,4 a l'horizontale et a la verticale, la vitesse de la victime divisee par deux, et le
 *    coup en courant (ou Recul) qui pousse de 0,5 de plus dans le regard de l'attaquant ;
 *  - les coups critiques d'epoque : en tombant, les degats de l'arme (Force comprise) font 1,5 fois plus, avant Tranchant, et meme en courant ;
 *  - Tranchant a 1,25 par niveau ; l'armure a 4 % par point, quelle que soit la force du coup ;
 *  - l'epee peut parer (regle blocage-epee, non par defaut) : clic droit maintenu, la moitie des degats, de tous les cotes (sauf l'epee dont
 *    le clic droit lance une capacite) ;
 *  - la canne a peche, les boules de neige et les oeufs repoussent les joueurs ;
 *  - pas de delai entre deux perles ; la pomme doree enchantee rend ses effets d'epoque ; les joueurs ne se poussent pas.
 * En 1.7 seulement : on ne monte d'un pas que 0,5 bloc (0,6 depuis la 1.8), les perles ne font jamais naitre d'endermite, et la
 * carotte et la pomme de terre cuite nourrissent d'un point de plus (elles ont perdu un point en 1.8).
 *
 * Le combat bedrock (BedrockCombatListener) reprend d'ici ce qui n'a pas de temps de recharge : la pleine puissance a chaque
 * clic, pas de balayage, les six coups par seconde et l'enchainement, et le recul (0,4 a l'horizontale et a la verticale,
 * en l'air aussi). Mais a sa facon : courir ne pousse pas plus (comme sur The Hive), Recul pousse dans l'axe des deux
 * joueurs et non dans le regard de l'attaquant, et la perle aussi repousse le joueur qu'elle touche.
 */
public final class LegacyCombatListener implements Listener {

    private static final double NO_COOLDOWN_ATTACK_SPEED = 1024.0;
    private static final double REACH = 3.0;

    private final CrossfightPlugin plugin;

    public LegacyCombatListener(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.game().rules().combat().legacy();
    }

    /** Un combat sans temps de recharge : 1.7, 1.8 ou bedrock (ce qui suit cette regle sert aux trois). */
    public boolean noCooldown() {
        return plugin.game().rules().combat().noCooldown();
    }

    private boolean bedrock() {
        return plugin.game().rules().combat() == com.kiokouwhite.crossfight.game.CombatMode.BEDROCK;
    }

    /** Le combat de la 1.7.10 precisement (la 1.8 n'a que ce qui est commun). */
    private boolean v17() {
        return plugin.game().rules().combat() == com.kiokouwhite.crossfight.game.CombatMode.V17;
    }

    /** L'epee pare-t-elle ? */
    public boolean blocking() {
        return enabled() && plugin.game().rules().on("blocage-epee");
    }

    /** Chaque seconde : les reglages suivent la regle (elle se change en jeu), les epees gagnent ou perdent la parade. */
    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            boolean block = blocking();
            for (Player p : Bukkit.getOnlinePlayers()) {
                apply(p);
                p.setCollidable(!enabled());
                var inv = p.getInventory();
                for (int i = 0; i < inv.getSize(); i++) {
                    org.bukkit.inventory.ItemStack it = inv.getItem(i);
                    if (it == null || !it.getType().name().endsWith("_SWORD")) continue;
                    boolean has = it.hasData(io.papermc.paper.datacomponent.DataComponentTypes.BLOCKS_ATTACKS);
                    // Une epee dont le clic droit lance une capacite ne pare pas : ce clic est pris.
                    boolean parry = block && !plugin.abilities().rightClickTaken(p, it);
                    if (parry == has) continue;
                    if (parry) it.setData(io.papermc.paper.datacomponent.DataComponentTypes.BLOCKS_ATTACKS, PARRY);
                    else it.resetData(io.papermc.paper.datacomponent.DataComponentTypes.BLOCKS_ATTACKS);
                    inv.setItem(i, it);
                }
            }
        }, 20L, 20L);        Bukkit.getScheduler().runTaskTimer(plugin, this::chain, 1L, 1L);
    }

    /** La parade de l'epee : pas de delai, la moitie des degats, de tous les cotes ; ce qui traverse un bouclier la traverse. */
    private static final io.papermc.paper.datacomponent.item.BlocksAttacks PARRY = io.papermc.paper.datacomponent.item.BlocksAttacks.blocksAttacks()
            .blockDelaySeconds(0f).disableCooldownScale(0f)
            .addDamageReduction(io.papermc.paper.datacomponent.item.blocksattacks.DamageReduction.damageReduction().horizontalBlockingAngle(180f).base(0f).factor(0.5f).build())
            .bypassedBy(io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry(io.papermc.paper.registry.RegistryKey.DAMAGE_TYPE).getTag(io.papermc.paper.registry.keys.tags.DamageTypeTagKeys.BYPASSES_SHIELD))
            .build();

    /** Le pas de la 1.7 : 0,5 bloc au lieu de 0,6 (une modification, pour ne pas defaire la taille de titan d'Eren). */
    private static final org.bukkit.NamespacedKey OLD_STEP = new org.bukkit.NamespacedKey("crossfight", "old_step");

    /** Supprime le temps de recharge d'attaque du joueur (et le rend hors des combats 1.7, 1.8 et bedrock) ; le pas suit la version. */
    public void apply(Player p) {
        AttributeInstance speed = p.getAttribute(Attribute.ATTACK_SPEED);
        if (speed != null) speed.setBaseValue(noCooldown() ? NO_COOLDOWN_ATTACK_SPEED : 4.0);
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
        if (step == null) return;
        boolean old = v17(), has = step.getModifier(OLD_STEP) != null;
        if (old && !has) step.addTransientModifier(new org.bukkit.attribute.AttributeModifier(OLD_STEP, -0.1, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
        else if (!old && has) step.removeModifier(OLD_STEP);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        apply(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSweep(EntityDamageByEntityEvent e) {
        if (noCooldown() && e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ le rythme des coups

    /** Six coups par seconde au plus (et autant pour l'enchainement, quand la regle clic-maintenu est activee). */
    private static final double CPS = 6.0, PER_TICK = CPS / 20.0;
    /** La reserve de coups : elle se remplit de 0,3 par tick ; un peu plus d'un coup d'avance, pour que des clics reguliers tiennent bien 6 par seconde. */
    private static final double RESERVE = 1.45;
    /** En ticks : le clic est tenu pour relache quand l'ennemi a quitte le viseur depuis ce temps. */
    static final int LOST = 12;
    /** En blocs : l'enchainement tient tant que l'ennemi est dans le viseur jusqu'a cette distance (repousse, il reste vise) ; les coups, eux, ne partent qu'a portee. */
    static final double KEPT = 14.0;

    private static final class Rhythm {
        double ready = RESERVE;
        int seen = Bukkit.getCurrentTick();
        /** L'enchainement : le dernier tick ou un ennemi etait dans le viseur ; -1 hors enchainement. */
        int aimed = -1;
        /** Le tick de son dernier coup d'estoc de lance : les cibles suivantes de ce coup-la ne prennent rien dans la reserve. */
        int stab = -1;
    }

    private final Map<UUID, Rhythm> rhythms = new HashMap<>();
    /** Vrai pendant un coup que le plugin porte lui-meme (l'enchainement) : il ne relance pas l'enchainement. */
    private boolean chained;

    private Rhythm rhythm(Player p) {
        Rhythm r = rhythms.computeIfAbsent(p.getUniqueId(), k -> new Rhythm());
        int now = Bukkit.getCurrentTick();
        r.ready = Math.min(RESERVE, r.ready + (now - r.seen) * PER_TICK);
        r.seen = now;
        return r;
    }

    /**
     * Chaque coup porte prend dans la reserve : au-dela de 6 par seconde, il ne part pas. Un vrai clic sur un ennemi ouvre
     * l'enchainement. Un coup d'estoc de lance, qui touche tout ce qui est sur sa ligne, n'y prend qu'un coup ; les touches
     * de sa charge (clic droit tenu) ne sont pas des coups (Spears.java).
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (!noCooldown() || Spears.charging(e.getPlayer())) return;
        Rhythm r = rhythm(e.getPlayer());
        int now = Bukkit.getCurrentTick();
        boolean stab = !chained && Spears.piercing(e.getPlayer().getInventory().getItemInMainHand());
        if (stab && r.stab == now) return;
        if (r.ready < 1) { e.setCancelled(true); return; }
        r.ready -= 1;
        if (stab) r.stab = now;
        if (!chained && holds() && plugin.game().isRunning() && e.getAttacked() instanceof LivingEntity) r.aimed = Bukkit.getCurrentTick();
    }

    /** Le clic gauche garde enfonce enchaine-t-il les coups ? */
    public boolean holds() {
        return noCooldown() && plugin.game().rules().on("clic-maintenu");
    }

    /** La portee de frappe du joueur : elle suit l'attribut de portee d'interaction (capacites de "Reach"). */
    private double reach(Player p) {
        var range = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        return range == null ? REACH : Math.max(1.0, range.getValue());
    }

    /** L'ennemi que le joueur a dans le viseur, jusqu'a cette distance et sans mur entre eux (le viseur est pris un peu large au-dela de la portee). */
    static LivingEntity aimedAt(Player p, double reach) {
        RayTraceResult hit = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(), reach, reach > 6 ? 0.7 : 0.3,
                ent -> ent != p && ent instanceof LivingEntity le && (Effects.isEnemy(p, le) || Mannequins.isMannequin(le)));
        if (hit == null || !(hit.getHitEntity() instanceof LivingEntity target)) return null;
        var block = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), reach);
        if (block != null && block.getHitPosition().distanceSquared(p.getEyeLocation().toVector())
                < hit.getHitPosition().distanceSquared(p.getEyeLocation().toVector())) return null;
        return target;
    }

    /** Un balancement de bras (un clic dans le vide, ou le clic tenu sur un bloc) : s'il vise un ennemi, l'enchainement s'ouvre. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent e) {
        if (!holds() || e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player p = e.getPlayer();
        if (!plugin.game().isRunning() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        if (aimedAt(p, KEPT) != null) rhythm(p).aimed = Bukkit.getCurrentTick();
    }

    /**
     * A chaque tick : tant que l'ennemi reste dans le viseur, les coups partent seuls, au rythme de la reserve (6 par seconde).
     * Le jeu ne dit pas au serveur quand le bouton est relache : l'enchainement s'arrete quand le viseur quitte l'ennemi.
     */
    private void chain() {
        if (!holds()) return;
        int now = Bukkit.getCurrentTick();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Rhythm r = rhythms.get(p.getUniqueId());
            if (r == null || r.aimed < 0) continue;
            if (!plugin.game().isRunning() || p.isDead() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) { r.aimed = -1; continue; }
            // Repousse hors de portee, l'ennemi reste vise : l'enchainement attend qu'il revienne a portee.
            if (aimedAt(p, KEPT) == null) { if (now - r.aimed > LOST) r.aimed = -1; continue; }
            r.aimed = now;
            LivingEntity target = aimedAt(p, reach(p));
            if (target == null || rhythm(p).ready < 1) continue;
            chained = true;
            try { p.swingMainHand(); p.attack(target); } finally { chained = false; }
        }
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent e) {
        rhythms.remove(e.getPlayer().getUniqueId());
        knock.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ les degats d'epoque

    private final java.util.Random random = new java.util.Random();

    /**
     * Coups critiques et Tranchant de la 1.7 et de la 1.8, avant que les capacites ne lisent les degats : en tombant, les degats
     * de l'arme font 1,5 fois plus (meme en courant), puis Tranchant ajoute 1,25 par niveau.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onOldDamage(EntityDamageByEntityEvent e) {
        if (!enabled() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(e.getDamager() instanceof Player p) || Effects.isAbilityDamage()) return;
        int sharp = p.getInventory().getItemInMainHand().getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SHARPNESS);
        double plain = Math.max(0, e.getDamage() - CombatMath.modernSharpness(sharp)) / (e.isCritical() ? 1.5 : 1.0);
        @SuppressWarnings("deprecation")
        boolean falling = p.getFallDistance() > 0 && !p.isOnGround() && !p.isClimbing() && !p.isInWater() && !p.isInsideVehicle()
                && !p.hasPotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS);
        boolean crit = falling && plain > 0;
        // En courant, le jeu d'aujourd'hui ne montre pas le coup critique : on le montre.
        if (crit && !e.isCritical()) e.getEntity().getWorld().spawnParticle(org.bukkit.Particle.CRIT, e.getEntity().getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.2);
        e.setDamage(CombatMath.oldDamage(plain, crit, sharp));
    }

    /** L'armure de la 1.7 : 4 % par point, sans tenir compte de la force du coup. Le reste (Resistance, Protection, absorption) suit. */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOldArmor(EntityDamageEvent e) {
        if (!enabled() || !(e.getEntity() instanceof Player victim) || Effects.isAbilityDamage()) return;
        var ARMOR = EntityDamageEvent.DamageModifier.ARMOR;
        if (!e.isApplicable(ARMOR) || e.getDamage(ARMOR) == 0) return;
        AttributeInstance attr = victim.getAttribute(Attribute.ARMOR);
        if (attr == null) return;
        double before = 0;
        for (var m : EntityDamageEvent.DamageModifier.values()) {
            if (m == ARMOR) break;
            if (e.isApplicable(m)) before += e.getDamage(m);
        }
        double armor0 = e.getDamage(ARMOR), armor1 = -before * Math.min(20, attr.getValue()) * 0.04;
        double after0 = before + armor0, after1 = before + armor1;
        e.setDamage(ARMOR, armor1);
        var RES = EntityDamageEvent.DamageModifier.RESISTANCE;
        var MAGIC = EntityDamageEvent.DamageModifier.MAGIC;
        var ABS = EntityDamageEvent.DamageModifier.ABSORPTION;
        double res0 = e.isApplicable(RES) ? e.getDamage(RES) : 0, res1 = after0 > 1e-6 ? res0 * after1 / after0 : 0;
        if (e.isApplicable(RES)) e.setDamage(RES, res1);
        double magic0 = e.isApplicable(MAGIC) ? e.getDamage(MAGIC) : 0, magic1 = after0 + res0 > 1e-6 ? magic0 * (after1 + res1) / (after0 + res0) : 0;
        if (e.isApplicable(MAGIC)) e.setDamage(MAGIC, magic1);
        if (e.isApplicable(ABS)) e.setDamage(ABS, -Math.min(victim.getAbsorptionAmount(), Math.max(0, after1 + res1 + magic1)));
    }

    // ------------------------------------------------------------------ le recul d'epoque

    /** Le recul calcule pour une victime, en attendant que le jeu envoie le sien. */
    private final Map<UUID, org.bukkit.util.Vector> knock = new HashMap<>();

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKnock(EntityDamageByEntityEvent e) {
        if (!noCooldown() || !(e.getEntity() instanceof LivingEntity victim) || Effects.isAbilityDamage()) return;
        Player attacker = null;
        boolean melee = false;
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK && e.getDamager() instanceof Player p) { attacker = p; melee = true; }
        else if (e.getDamager() instanceof org.bukkit.entity.Projectile pr && pushes(pr) && pr.getShooter() instanceof Player p) attacker = p;
        if (attacker == null || attacker.equals(victim)) return;
        // Un bouclier qui arrete tout le coup arrete aussi le recul.
        var BLOCKING = EntityDamageEvent.DamageModifier.BLOCKING;
        if (e.isApplicable(BLOCKING) && e.getDamage(BLOCKING) < 0 && e.getFinalDamage() <= 0) return;
        AttributeInstance firm = victim.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (firm != null && firm.getValue() >= 1) return;
        org.bukkit.util.Vector v = victim.getVelocity();
        double dx = attacker.getLocation().getX() - victim.getLocation().getX(), dz = attacker.getLocation().getZ() - victim.getLocation().getZ();
        while (dx * dx + dz * dz < 1e-4) { dx = (random.nextDouble() - random.nextDouble()) * 0.01; dz = (random.nextDouble() - random.nextDouble()) * 0.01; }
        double far = Math.sqrt(dx * dx + dz * dz);
        double x = v.getX() / 2 - dx / far * 0.4, y = Math.min(0.4, v.getY() / 2 + 0.4), z = v.getZ() / 2 - dz / far * 0.4;
        if (melee) {
            boolean bedrock = bedrock();
            // A bedrock, courir ne pousse pas plus (comme sur The Hive) ; Recul pousse dans l'axe des deux joueurs.
            int extra = (attacker.isSprinting() && !bedrock ? 1 : 0) + attacker.getInventory().getItemInMainHand().getEnchantmentLevel(org.bukkit.enchantments.Enchantment.KNOCKBACK);
            if (extra > 0) {
                double yaw = Math.toRadians(attacker.getLocation().getYaw());
                x += (bedrock ? -dx / far : -Math.sin(yaw)) * extra * 0.5;
                y += 0.1;
                z += (bedrock ? -dz / far : Math.cos(yaw)) * extra * 0.5;
            }
        }
        org.bukkit.util.Vector push = new org.bukkit.util.Vector(x, y, z);
        UUID id = victim.getUniqueId();
        knock.put(id, push);
        // Sans paquet de vitesse du jeu a remplacer (une creature, un coup sans recul) : applique au tick suivant.
        Bukkit.getScheduler().runTask(plugin, () -> { if (knock.remove(id) == push && victim.isValid()) victim.setVelocity(push); });
    }

    /** Le jeu envoie son recul a la victime : c'est celui de la 1.7 qui part a la place. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVelocity(org.bukkit.event.player.PlayerVelocityEvent e) {
        org.bukkit.util.Vector push = knock.remove(e.getPlayer().getUniqueId());
        if (push != null) e.setVelocity(push);
    }

    /** Ce qui repousse sans faire de degats : canne a peche, boule de neige, oeuf ; et la perle a bedrock. */
    private boolean pushes(org.bukkit.entity.Projectile pr) {
        return pr instanceof org.bukkit.entity.FishHook || pr instanceof org.bukkit.entity.Snowball || pr instanceof org.bukkit.entity.Egg
                || (pr instanceof org.bukkit.entity.EnderPearl && bedrock());
    }

    /** Canne a peche, boule de neige, oeuf (et perle a bedrock) : un coup sans degats, qui repousse comme en 1.7. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLightHit(org.bukkit.event.entity.ProjectileHitEvent e) {
        if (!noCooldown() || !pushes(e.getEntity()) || !(e.getHitEntity() instanceof LivingEntity target) || !(e.getEntity().getShooter() instanceof Player p) || p.equals(target)) return;
        if (!plugin.game().isRunning() && !Mannequins.isMannequin(target)) return;
        target.damage(0.0001, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.THROWN).withCausingEntity(p).withDirectEntity(e.getEntity()).build());
    }

    // ------------------------------------------------------------------ perles et pommes

    /** En 1.7, les perles ne font jamais naitre d'endermite (une chance sur vingt depuis la 1.8). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEndermite(org.bukkit.event.entity.CreatureSpawnEvent e) {
        if (e.getSpawnReason() == org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.ENDER_PEARL && v17()) e.setCancelled(true);
    }

    /** En 1.7, la carotte nourrit de 4 et la pomme de terre cuite de 6 (un point de moins depuis la 1.8), saturation comprise. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOldFood(org.bukkit.event.player.PlayerItemConsumeEvent e) {
        var type = e.getItem().getType();
        if ((type != org.bukkit.Material.CARROT && type != org.bukkit.Material.BAKED_POTATO) || !v17()) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            p.setFoodLevel(Math.min(20, p.getFoodLevel() + 1));
            p.setSaturation((float) Math.min(p.getFoodLevel(), p.getSaturation() + 1.2));
        });
    }

    /** Pas de delai entre deux perles. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPearl(org.bukkit.event.entity.ProjectileLaunchEvent e) {
        if (!enabled() || !(e.getEntity() instanceof org.bukkit.entity.EnderPearl) || !(e.getEntity().getShooter() instanceof Player p)) return;
        Bukkit.getScheduler().runTask(plugin, () -> p.setCooldown(org.bukkit.Material.ENDER_PEARL, 0));
    }

    /** La pomme doree enchantee de la 1.7 : Regeneration V 30 s, Absorption 2 min, Resistance et Resistance au feu 5 min. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNotchApple(org.bukkit.event.player.PlayerItemConsumeEvent e) {
        if (!enabled() || e.getItem().getType() != org.bukkit.Material.ENCHANTED_GOLDEN_APPLE) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (var type : new org.bukkit.potion.PotionEffectType[]{org.bukkit.potion.PotionEffectType.REGENERATION, org.bukkit.potion.PotionEffectType.ABSORPTION,
                    org.bukkit.potion.PotionEffectType.RESISTANCE, org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE}) p.removePotionEffect(type);
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.REGENERATION, 20 * 30, 4));
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.ABSORPTION, 20 * 120, 0));
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.RESISTANCE, 20 * 300, 0));
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE, 20 * 300, 0));
        });
    }
}
