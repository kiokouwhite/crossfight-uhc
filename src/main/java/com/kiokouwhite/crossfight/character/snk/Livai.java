package com.kiokouwhite.crossfight.character.snk;

import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.CustomUse;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.listener.DamageListener;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.MannequinPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Sounds;
import com.kiokouwhite.crossfight.util.Weapons;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Livai Ackerman - Voie de la Chasse. Il paie ses capacites en coeurs : chaque coeur sacrifie devient du Flux,
 * que l'Eveil Ackermann depense en un seul coup, le Demembrement.
 * <ul>
 *   <li>Style Predateur : le grappin plante pres d'un adversaire ne coute pas de gaz ;</li>
 *   <li>Un Choix Sans Regret : une lame lancee, payee 3 coeurs, dont un tir a la tete rend la moitie ;</li>
 *   <li>Echo d'Acier : un demi-coeur par seconde, et chaque coup est repete par l'autre lame, avec la meme ejection ;</li>
 *   <li>L'Eveil Ackermann : le prochain coup demembre, selon le Flux (yeux, bras, jambes, nuque) ;</li>
 *   <li>Ultime, Le Plus Fort de l'Humanite : il tombe a 1 coeur, gagne 9 Flux, ne peut pas mourir pendant 15 s, puis revient a 10 coeurs.</li>
 * </ul>
 */
public final class Livai extends Character implements Listener {

    /** Le grappin plante a cette distance d'un adversaire ne coute pas de gaz. */
    static final double PREDATEUR_RANGE = 10.0;
    /** La lame du Choix Sans Regret : sa portee, et les blocs parcourus par tick. */
    static final double CHOIX_RANGE = 30.0, CHOIX_SPEED = 2.0;
    /** Le coup en echo de l'Echo d'Acier part une demi-seconde apres le coup. */
    static final int ECHO_TICKS = 10;
    /** Le temps qu'il a pour placer le coup de l'Eveil ; passe ce delai, le Flux est perdu. */
    static final int ARM_SECONDS = 15;
    static final int IMMORTAL_SECONDS = 15;
    static final int BLIND_TICKS = 60, DISARM_TICKS = 40, ROOT_TICKS = 40;

    private static final Particle.DustOptions STEEL = new Particle.DustOptions(Color.fromRGB(190, 235, 245), 1.5f);
    private static final Particle.DustOptions BLOOD = new Particle.DustOptions(Color.fromRGB(150, 10, 20), 1.2f);

    /** Ce que Livai porte pendant la partie. */
    static final class L {
        double flux;
        boolean lame;
        long armedUntil;
        long immortalUntil;
        /** Son dernier coup pendant l'Echo d'Acier : l'ejection qu'il a causee, pour l'echo. */
        Hit last;
        boolean armed() { return System.currentTimeMillis() < armedUntil; }
        boolean immortal() { return System.currentTimeMillis() < immortalUntil; }
    }

    /** Un coup porte pendant l'Echo d'Acier, et la vitesse que son recul a donnee a la cible. */
    static final class Hit {
        final UUID victim;
        final int tick;
        Vector knock;
        Hit(UUID victim, int tick) { this.victim = victim; this.tick = tick; }
    }

    private static final Map<UUID, L> STATES = new HashMap<>();
    /** Les bras tranches : qui ne peut plus frapper, et jusqu'a quand. */
    private static final Map<UUID, Long> DISARMED = new HashMap<>();

    /** Le coup en cours, a traiter une fois ses degats arretes (Demembrement, echo). */
    private static EntityDamageByEntityEvent pending;
    private static Player pendingBy;
    /** Le coup en echo en cours : ses degats sont ceux du coup d'origine, a l'identique. */
    private static boolean echoing;
    private static double echoAmount;
    private static UUID echoVictim;

    static L of(Player p) { return STATES.computeIfAbsent(p.getUniqueId(), u -> new L()); }
    static L peek(Player p) { return STATES.get(p.getUniqueId()); }

    public Livai() {
        super("livai", "Livai Ackerman", Voie.CHASSE, Material.DIAMOND_SWORD);
        addAbility(new Gear());
        addAbility(new Choix());
        addAbility(new EchoDAcier());
        addAbility(new Eveil());
        setUltimate(new PlusFort());
    }

    @Override
    public ItemStack createWeapon() {
        return Weapons.melee(Material.DIAMOND_SWORD, 9.5, "<gold><bold>Lames (Style Predateur)", List.of("<gray>Equipement tridimensionnel de Livai."));
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Il paie en coeurs : 1 coeur = 1 Flux",
                "<white>Un Choix Sans Regret : -3 coeurs, une lame ; la tete en rend 1,5",
                "<white>Echo d'Acier : -1/2 coeur par seconde, chaque coup frappe deux fois",
                "<white>L'Eveil Ackermann : le prochain coup demembre selon le Flux",
                "<light_purple>Ultime : 1 coeur, +9 Flux, immortel 15 s, puis 10 coeurs");
    }

    @Override
    public List<String> sidebarLines(Player p) {
        L l = peek(p);
        return l == null ? List.of() : List.of("<aqua>Flux " + fluxText(l.flux));
    }

    static String fluxText(double flux) {
        double r = Math.round(flux * 10) / 10.0;
        return r == Math.rint(r) ? String.valueOf((int) r) : String.format(java.util.Locale.ROOT, "%.1f", r);
    }

    /** Livai sacrifie des coeurs : ils deviennent du Flux. Ne le tue jamais (il lui reste un demi-coeur). */
    static void sacrifice(Player p, double hearts) {
        if (hearts <= 0) return;
        SNK.selfDamage(p, hearts * 2.0);
        of(p).flux += hearts * LivaiMath.FLUX_PER_HEART;
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.1, 0), 6 + (int) (hearts * 4), 0.3, 0.4, 0.3, 0, BLOOD);
    }

    /** Fin de partie, mort : plus rien ne reste. */
    static void cleanup(Player p) {
        STATES.remove(p.getUniqueId());
    }

    /** Style Predateur : le grappin s'est plante sur un adversaire, ou a moins de 10 blocs de l'un d'eux. */
    static boolean nearPrey(Player p, Location where, Entity hit) {
        if (hit instanceof LivingEntity le && Effects.isEnemy(p, le)) return true;
        return !Effects.enemiesWithin(p, where, PREDATEUR_RANGE).isEmpty();
    }

    /** Un son de Minecraft, tant que le pack n'a pas le bruitage de cette capacite. */
    private static void fallback(Location at, String ability, Sound sound, float volume, float pitch) {
        if (!Sounds.has("ability." + ability)) at.getWorld().playSound(at, sound, volume, pitch);
    }

    // ------------------------------------------------------------ equipement

    /** L'equipement tridimensionnel de Livai : pres de sa proie, le gaz ne compte plus. */
    static final class Gear extends SNK.OdmGear {
        Gear() {
            super(SNK.Style.PREDATEUR, "Style Predateur : si le grappin se plante sur un adversaire ou a moins de 10 blocs de l'un d'eux, il ne depense pas de gaz.");
        }
        @Override public void onEquip(Player p, CfPlayer cf) { STATES.put(p.getUniqueId(), new L()); }
        @Override public void onUnequip(Player p, CfPlayer cf) { cleanup(p); }
    }

    // --------------------------------------------------------------- le Choix Sans Regret

    /** Une lame lancee droit devant, payee en coeurs : la tete en rend la moitie. */
    static final class Choix extends ActiveAbility {
        Choix() {
            super("livai_choix", "Un Choix Sans Regret", "Livai sacrifie 3 coeurs et lance une lame en ligne droite, a 30 blocs : 3 coeurs de degats au premier adversaire atteint. "
                    + "Si la lame l'atteint a la tete, 1,5 coeur lui est rendu. Sinon, rien ne lui est rendu.", Material.PRISMARINE_SHARD, 10);
        }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (p.getHealth() <= LivaiMath.CHOIX_COST * 2.0) { Msg.actionBar(p, "<red>Un Choix Sans Regret : pas assez de vie pour sacrifier 3 coeurs."); return false; }
            sacrifice(p, LivaiMath.CHOIX_COST);
            throwBlade(p, cf);
            return true;
        }

        static void throwBlade(Player p, CfPlayer cf) {
            World w = p.getWorld();
            Vector dir = p.getEyeLocation().getDirection().normalize();
            Location start = p.getEyeLocation().add(0, -0.15, 0).add(dir.clone().multiply(0.6));
            ItemStack blade = cf.character() == null ? new ItemStack(Material.DIAMOND_SWORD) : cf.character().createWeapon();
            // La lame file la pointe en avant.
            ItemDisplay shown = w.spawn(start.clone().setDirection(dir), ItemDisplay.class, d -> {
                d.setItemStack(blade);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY((float) (-Math.PI / 2)).rotateZ((float) (-Math.PI / 4)),
                        new Vector3f(0.9f, 0.9f, 0.9f), new Quaternionf()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(1);
                d.setPersistent(false);
            });
            fallback(start, "livai_choix", Sound.ITEM_TRIDENT_THROW, 1f, 1.5f);
            new BukkitRunnable() {
                Location pos = start.clone();
                double done = 0;
                @Override public void run() {
                    if (!p.isOnline() || done >= CHOIX_RANGE) { end(); return; }
                    RayTraceResult r = w.rayTrace(pos, dir, CHOIX_SPEED, FluidCollisionMode.NEVER, true, 0.15,
                            en -> en instanceof LivingEntity le && Effects.isEnemy(p, le));
                    if (r != null && r.getHitEntity() instanceof LivingEntity victim) { hit(victim, r.getHitPosition()); end(); return; }
                    if (r != null) {
                        Location at = r.getHitPosition().toLocation(w);
                        w.spawnParticle(Particle.CRIT, at, 8, 0.1, 0.1, 0.1, 0.1);
                        w.playSound(at, Sound.ITEM_TRIDENT_HIT_GROUND, 0.8f, 1.4f);
                        end();
                        return;
                    }
                    pos.add(dir.clone().multiply(CHOIX_SPEED));
                    done += CHOIX_SPEED;
                    shown.teleport(pos.clone().setDirection(dir));
                    w.spawnParticle(Particle.DUST, pos, 2, 0.05, 0.05, 0.05, 0, STEEL);
                }
                void hit(LivingEntity victim, Vector where) {
                    BoundingBox box = victim.getBoundingBox();
                    boolean head = LivaiMath.head(where.getY(), box.getMinY(), box.getMaxY());
                    Location at = where.toLocation(w);
                    Effects.damage(victim, LivaiMath.CHOIX_DAMAGE * 2.0, p);
                    w.spawnParticle(Particle.DUST, at, 10, 0.15, 0.15, 0.15, 0, BLOOD);
                    w.playSound(at, Sound.ITEM_TRIDENT_HIT, 1f, 1.3f);
                    if (head) {
                        if (!p.isDead()) Effects.heal(p, LivaiMath.CHOIX_REFUND * 2.0);
                        w.spawnParticle(Particle.CRIT, at, 14, 0.2, 0.2, 0.2, 0.2);
                        p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1.2f);
                        Msg.actionBar(p, "<green>Un Choix Sans Regret : en pleine tete, 1,5 coeur rendu.");
                    } else {
                        Msg.actionBar(p, "<gray>Un Choix Sans Regret : dans le corps, rien de rendu.");
                    }
                }
                void end() {
                    shown.remove();
                    cancel();
                }
            }.runTaskTimer(SNK.plugin(), 1L, 1L);
        }
    }

    // --------------------------------------------------------- Echo d'Acier

    /** Tant qu'elle est active, elle lui coute un demi-coeur par seconde et repete chacun de ses coups. */
    static final class EchoDAcier extends ActiveAbility implements CustomUse {
        EchoDAcier() {
            super("livai_echo", "Echo d'Acier", "Un clic l'active, un autre l'arrete. Tant qu'il est actif, Livai perd un demi-coeur par seconde, "
                    + "et chacun de ses coups est repete une demi-seconde plus tard par l'autre lame : les memes degats et la meme ejection, dans la meme direction, "
                    + "meme si la cible s'est eloignee. Il ne peut pas en mourir : quand il ne lui reste qu'un demi-coeur, l'Echo d'Acier se coupe.", Material.FLINT, 0);
        }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            L l = of(p);
            st.set("on", false);
            if (l.lame) { off(p, l, "<gray>Echo d'Acier coupe"); return true; }
            if (LivaiMath.drained(p.getHealth() / 2.0)) { Msg.actionBar(p, "<red>Echo d'Acier : plus assez de vie."); return true; }
            l.lame = true;
            st.set("on", true);
            showWhile(p, () -> { L now = peek(p); return now != null && now.lame; });
            p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, p.getLocation().add(0, 1.1, 0), 2, 0.4, 0.2, 0.4, 0);
            fallback(p.getLocation(), id(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 1.5f);
            Msg.actionBar(p, "<aqua>Echo d'Acier");
            return true;
        }

        /** Le bruitage de la capacite ne se joue que quand elle s'allume. */
        @Override public String useSoundKey(Player p, AbilityState st) { return st.get("on", false) ? null : ""; }

        static void off(Player p, L l, String message) {
            l.lame = false;
            if (message != null) Msg.actionBar(p, message);
        }

        @Override public void tick(Player p, CfPlayer cf, AbilityState st) {
            L l = peek(p);
            if (l == null || !l.lame) return;
            sacrifice(p, LivaiMath.drain(p.getHealth() / 2.0));
            if (LivaiMath.drained(p.getHealth() / 2.0)) off(p, l, "<red>Echo d'Acier : plus assez de vie, il se coupe.");
        }

        /** Tous ses coups d'arme passent par ici : l'Eveil et l'echo se jouent une fois les degats arretes. */
        @Override public void onDealDamage(Player attacker, LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) {
            if (echoing || Effects.isAbilityDamage() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
            if (DamageListener.meleeAttackerOf(e.getDamager()) == null) return;
            L l = peek(attacker);
            if (l == null || (!l.lame && !l.armed())) return;
            pending = e;
            pendingBy = attacker;
        }

        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            L l = peek(p);
            return l != null && l.lame ? "<aqua>Echo d'Acier <white>-1/2 coeur/s" : null;
        }

        /** Sur son icone : les secondes avant qu'elle se coupe d'elle-meme. */
        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) {
            L l = peek(p);
            if (l == null || !l.lame) return 0;
            return (int) Math.max(1, Math.ceil((p.getHealth() / 2.0 - LivaiMath.FLOOR) / LivaiMath.LAME_DRAIN));
        }
    }

    /** Le coup en echo : ce que le premier coup a retire, retire une seconde fois, et la meme ejection. */
    private static void echo(Player p, LivingEntity victim, double amount, Vector knock) {
        echoing = true;
        echoAmount = amount;
        echoVictim = victim.getUniqueId();
        try {
            Effects.sting(victim, amount, p);
        } finally {
            echoing = false;
            echoVictim = null;
        }
        World w = victim.getWorld();
        Location at = victim.getLocation().add(0, 1.1, 0);
        w.spawnParticle(Particle.SWEEP_ATTACK, at, 1, 0.1, 0.1, 0.1, 0);
        w.spawnParticle(Particle.DUST, at, 6, 0.3, 0.3, 0.3, 0, STEEL);
        fallback(at, "livai_echo_echo", Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 1.6f);
        if (knock != null && !victim.isDead()) victim.setVelocity(knock);
    }

    // -------------------------------------------------------- Eveil Ackermann

    /** Il arme son prochain coup : le Demembrement depense le Flux, palier par palier. */
    static final class Eveil extends ActiveAbility implements CustomUse {
        Eveil() {
            super("livai_eveil", "L'Eveil Ackermann", "Chaque coeur que Livai sacrifie lui donne 1 Flux, sans plafond. Il arme son prochain coup et doit le placer dans les 15 secondes : "
                    + "le Demembrement depense le Flux du palier atteint, et il garde le reste. "
                    + "3 Flux, les yeux : cecite 3 secondes. 6 Flux, les bras en plus : la cible ne peut plus frapper pendant 2 secondes. "
                    + "9 Flux, les jambes en plus : elle est clouee sur place 2 secondes. 12 Flux, la nuque en plus : 4 coeurs de degats bruts. "
                    + "S'il ne place pas le coup dans ce delai, tout son Flux est perdu.", Material.ECHO_SHARD, 0);
        }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            L l = of(p);
            if (l.armed()) { Msg.actionBar(p, "<red>L'Eveil Ackermann : le coup est deja pret."); return true; }
            int tier = LivaiMath.tier(l.flux);
            if (tier < 1) { Msg.actionBar(p, "<red>L'Eveil Ackermann : il faut au moins 3 Flux (" + fluxText(l.flux) + ")."); return true; }
            l.armedUntil = System.currentTimeMillis() + ARM_SECONDS * 1000L;
            showWhile(p, () -> { L now = peek(p); return now != null && now.armed(); });
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.1, 0), 30, 0.4, 0.6, 0.4, 0, STEEL);
            fallback(p.getLocation(), id(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.9f, 1.6f);
            Msg.actionBar(p, "<aqua>L'Eveil Ackermann : <white>" + LivaiMath.tierLabel(tier) + " <gray>(" + ARM_SECONDS + " s)");
            return true;
        }

        /** Le coup n'a pas ete place a temps : tout le Flux est perdu. */
        @Override public void tick(Player p, CfPlayer cf, AbilityState st) {
            L l = peek(p);
            if (l == null || l.armedUntil == 0 || l.armed()) return;
            l.armedUntil = 0;
            l.flux = 0;
            Msg.actionBar(p, "<red>L'Eveil Ackermann : trop tard, tout le Flux est perdu.");
            p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 0.8f, 1.2f);
        }

        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            L l = peek(p);
            if (l == null) return null;
            String armed = l.armed() ? " <aqua>coup pret " + Math.max(1, (int) Math.ceil((l.armedUntil - System.currentTimeMillis()) / 1000.0)) + "s" : "";
            return "<aqua>Flux <white>" + fluxText(l.flux) + " <gray>(" + LivaiMath.tierLabel(LivaiMath.tier(l.flux)) + ")" + armed;
        }

        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) {
            L l = peek(p);
            return l == null || !l.armed() ? 0 : (int) Math.max(1, Math.ceil((l.armedUntil - System.currentTimeMillis()) / 1000.0));
        }

        /** Le Demembrement : yeux, bras, jambes, nuque, selon le Flux ; seul le Flux du palier atteint est depense. */
        void dismember(Player p, L l, LivingEntity victim) {
            int tier = LivaiMath.tier(l.flux);
            l.armedUntil = 0;
            if (tier < 1) return;
            l.flux -= LivaiMath.spent(l.flux);
            World w = victim.getWorld();
            Location at = victim.getLocation().add(0, 1.1, 0);
            Effects.give(victim, PotionEffectType.BLINDNESS, 0, BLIND_TICKS);
            if (tier >= 2) DISARMED.put(victim.getUniqueId(), System.currentTimeMillis() + DISARM_TICKS * 50L);
            if (tier >= 3) Effects.root(victim, ROOT_TICKS);
            if (tier >= 4) {
                // La nuque : apres le coup lui-meme, des degats bruts.
                Bukkit.getScheduler().runTask(SNK.plugin(), () -> { if (victim.isValid() && !victim.isDead()) Effects.sting(victim, LivaiMath.NUQUE_DAMAGE * 2.0, p); });
            }
            w.spawnParticle(Particle.SWEEP_ATTACK, at, tier, 0.4, 0.4, 0.4, 0);
            w.spawnParticle(Particle.DUST, at, 10 * tier, 0.35, 0.5, 0.35, 0, BLOOD);
            fallback(at, "livai_eveil_frappe", Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.7f);
            if (tier >= 4) fallback(at, "livai_eveil_frappe", Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 0.6f);
            Msg.actionBar(p, "<aqua>Demembrement : <white>" + LivaiMath.tierLabel(tier) + " <gray>(Flux restant : " + fluxText(l.flux) + ")");
            Player hurt = victim instanceof Player pl ? pl : MannequinPlayer.of(victim);
            if (hurt != null) {
                Effects.say(hurt, "<dark_red>Demembrement : " + LivaiMath.tierLabel(tier));
                explainTo(hurt, tier >= 2 ? DISARM_TICKS : BLIND_TICKS);
            }
        }
    }

    // ----------------------------------------------------------------- ultime

    /** Il tombe a 1 coeur et gagne 9 Flux ; pendant 15 secondes rien ne peut le tuer, puis il revient a 10 coeurs. */
    static final class PlusFort extends UltimateAbility {
        PlusFort() {
            super("livai_ult", "Le Plus Fort de l'Humanite", "Livai tombe a 1 coeur et gagne 9 Flux d'un coup, quelle que soit sa vie. Pendant 15 secondes, il est immortel : "
                    + "aucun coup ne peut le faire descendre sous un demi-coeur. A la fin, il revient a 10 coeurs.", Material.TOTEM_OF_UNDYING);
        }

        @Override public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            L l = of(p);
            // Il tombe a 1 coeur (s'il en avait plus) et gagne 9 Flux, quelle que soit la vie qu'il avait.
            if (p.getHealth() > LivaiMath.ULT_LEFT * 2.0) p.setHealth(LivaiMath.ULT_LEFT * 2.0);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.7f);
            l.flux += LivaiMath.ULT_FLUX;
            final long until = System.currentTimeMillis() + IMMORTAL_SECONDS * 1000L;
            l.immortalUntil = until;
            showFor(p, IMMORTAL_SECONDS * 20);
            // A la fin de l'ultime, il revient a 10 coeurs (s'il est toujours la, et que ce n'est pas un ultime plus recent).
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                L now = peek(p);
                if (now != l || l.immortalUntil != until || !p.isOnline() || p.isDead()) return;
                l.immortalUntil = 0;
                var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                p.setHealth(Math.min(max == null ? 20.0 : max.getValue(), LivaiMath.ULT_RESTORE * 2.0));
                p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 6, 0.4, 0.2, 0.4, 0);
                Msg.actionBar(p, "<aqua>Le Plus Fort de l'Humanite : tu reviens a 10 coeurs.");
            }, IMMORTAL_SECONDS * 20L);
            World w = p.getWorld();
            w.spawnParticle(Particle.DUST, p.getLocation().add(0, 1.1, 0), 60, 0.5, 0.7, 0.5, 0, BLOOD);
            w.spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 5, 0.4, 0.2, 0.4, 0);
            // Il ouvre l'ultime par un coup en croix : les deux lames croisees au-dessus de lui, puis rabattues devant.
            Mikasa.crossSlash(p, cf, "livai", STEEL);
            Msg.send(p, "<aqua><bold>Le Plus Fort de l'Humanite :</bold> <gray>+" + fluxText(LivaiMath.ULT_FLUX) + " Flux (total " + fluxText(l.flux) + "). Immortel pendant " + IMMORTAL_SECONDS + " s.");
            return true;
        }

        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            L l = peek(p);
            if (l == null || !l.immortal()) return null;
            return "<aqua><bold>IMMORTEL</bold> <white>" + Math.max(1, (int) Math.ceil((l.immortalUntil - System.currentTimeMillis()) / 1000.0)) + "s";
        }
    }

    // -------------------------------------------------------------- ecouteurs

    /** Les bras tranches : la cible du Demembrement ne peut plus frapper. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDisarmedHit(EntityDamageByEntityEvent e) {
        if (DISARMED.isEmpty() || Effects.isAbilityDamage()) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK && e.getCause() != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        UUID id = e.getDamager().getUniqueId();
        Long until = DISARMED.get(id);
        if (until == null) return;
        if (System.currentTimeMillis() >= until) { DISARMED.remove(id); return; }
        e.setCancelled(true);
        Player who = DamageListener.meleeAttackerOf(e.getDamager());
        if (who != null) Msg.actionBar(who, "<dark_red>Bras tranches : tu ne peux pas frapper.");
    }

    /** Le coup en echo retire exactement ce que le premier coup a retire ; pendant l'ultime, rien ne tue Livai. */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLastWord(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity body)) return;
        if (echoing && body.getUniqueId().equals(echoVictim)) {
            for (EntityDamageEvent.DamageModifier m : EntityDamageEvent.DamageModifier.values())
                if (m != EntityDamageEvent.DamageModifier.BASE && e.isApplicable(m)) e.setDamage(m, 0);
            e.setDamage(EntityDamageEvent.DamageModifier.BASE, echoAmount);
            if (e.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION))
                e.setDamage(EntityDamageEvent.DamageModifier.ABSORPTION, -Math.min(body.getAbsorptionAmount(), echoAmount));
        }
        if (STATES.isEmpty()) return;
        EntityDamageEvent.DamageCause cause = e.getCause();
        if (cause == EntityDamageEvent.DamageCause.VOID || cause == EntityDamageEvent.DamageCause.KILL || cause == EntityDamageEvent.DamageCause.SUICIDE) return;
        Player p = body instanceof Player pl ? pl : MannequinPlayer.of(body);
        L l = p == null ? null : peek(p);
        if (l == null || !l.immortal() || e.getFinalDamage() < body.getHealth()) return;
        // Le coup qui devait le tuer le laisse a un demi-coeur.
        e.setDamage(0);
        body.setHealth(Math.min(body.getHealth(), LivaiMath.FLOOR * 2.0));
        body.getWorld().spawnParticle(Particle.DUST, body.getLocation().add(0, 1.1, 0), 12, 0.3, 0.4, 0.3, 0, STEEL);
    }

    /** Une fois les degats du coup arretes : le Demembrement s'il etait arme, puis l'echo de l'Echo d'Acier. */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitDone(EntityDamageByEntityEvent e) {
        if (pending != e) return;
        pending = null;
        Player p = pendingBy;
        pendingBy = null;
        if (p == null || !(e.getEntity() instanceof LivingEntity victim)) return;
        L l = peek(p);
        CfPlayer cf = SNK.plugin().players().get(p);
        if (l == null || cf.character() == null) return;
        if (l.armed() && cf.character().ability("livai_eveil") instanceof Eveil eveil) eveil.dismember(p, l, victim);
        if (!l.lame) return;
        // Ce que le coup retire vraiment a la cible, coeurs jaunes compris.
        double amount = e.getFinalDamage();
        if (e.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)) amount -= e.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION);
        if (amount <= 0) return;
        final double dealt = amount;
        Hit h = new Hit(victim.getUniqueId(), Bukkit.getCurrentTick());
        l.last = h;
        Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
            if (!p.isOnline() || p.isDead() || !victim.isValid() || victim.isDead()) return;
            echo(p, victim, dealt, h.knock);
        }, ECHO_TICKS);
    }

    /** Le recul du coup d'origine : la vitesse qu'il donne a la cible, que l'echo lui redonnera. L'echo, lui, ne repousse pas. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKnock(com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent e) {
        if (STATES.isEmpty() || echoing) return;
        Player by = DamageListener.meleeAttackerOf(e.getHitBy());
        L l = by == null ? null : peek(by);
        if (l == null || l.last == null) return;
        Hit h = l.last;
        if (h.tick != Bukkit.getCurrentTick() || !h.victim.equals(e.getEntity().getUniqueId())) return;
        h.knock = e.getEntity().getVelocity().add(e.getKnockback());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEchoKnock(EntityKnockbackEvent e) {
        if (echoing && e.getEntity().getUniqueId().equals(echoVictim)) e.setCancelled(true);
    }
}
