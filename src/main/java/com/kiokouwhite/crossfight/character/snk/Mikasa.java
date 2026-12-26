package com.kiokouwhite.crossfight.character.snk;

import com.kiokouwhite.crossfight.ability.Ability;
import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.CustomUse;
import com.kiokouwhite.crossfight.ability.PassiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Brittleness;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.MannequinPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Stealth;
import com.kiokouwhite.crossfight.util.Weapons;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Mikasa Ackerman : un DPS rapide, a moitie soutien pour un seul allie. Son echarpe decide de sa stance.
 *
 *  - Stance Chasse (echarpe gardee) : Mille Entailles, Ombre de l'Echarpe Rouge, Dix Mille Lames, Style Traque ;
 *  - Stance Harmonie (echarpe donnee a un allie) : Serment de l'Echarpe Rouge, Offrande du Coeur, Ombre Ackermann, Style Garde ;
 *  - Stance Nihilite (toute son equipe est morte) : Plaies Sans Fin, Dernier Serment, Ombre Sans Echarpe, Style Deuil.
 *
 * Chaque stance monte en puissance tant qu'elle y reste ; changer de stance remet a zero tous les effets de la
 * stance quittee (les temps de chargement, eux, continuent). L'ultime, L'Egale de Cent Soldats, est le meme partout :
 * tout ce qu'elle accumule compte double.
 */
public final class Mikasa extends Character implements Listener {

    static final Particle.DustOptions SCARF = new Particle.DustOptions(Color.fromRGB(200, 30, 40), 1.2f);
    static final Particle.DustOptions SHADOW = new Particle.DustOptions(Color.fromRGB(18, 10, 16), 1.5f);
    static final Particle.DustOptions BLOOD = new Particle.DustOptions(Color.fromRGB(150, 10, 20), 0.9f);

    enum Stance {
        CHASSE("Chasse", "mikasa_lames", "mikasa_ombre_rouge"),
        HARMONIE("Harmonie", "mikasa_offrande", "mikasa_ombre_ackermann"),
        NIHILITE("Nihilite", "mikasa_dernier_serment", "mikasa_ombre_sans_echarpe");

        final String label, active, shadow;
        Stance(String label, String active, String shadow) { this.label = label; this.active = active; this.shadow = shadow; }
    }

    // ------------------------------------------------------------- reglages

    /** L'echarpe se donne et se reprend a 10 blocs, 10 secondes entre deux changements. */
    static final double SCARF_RANGE = 10.0;
    static final int SCARF_COOLDOWN = 10;
    /** Le Serment, l'Offrande et le Style Garde portent a 100 blocs. */
    static final double BOND_RANGE = 100.0;
    /** Mille Entailles : le compteur contre un adversaire perd 1 coup toutes les 3 secondes. */
    static final long HIT_DECAY_MS = 3000L;
    /** Un coup porte donne 0,5 seconde de Flux ; un coeur (perdu par le porteur, ou rendu par le saignement) en donne 1. */
    static final double FLUX_PER_HIT = 0.5, FLUX_PER_HEART = 1.0;
    /** Dix Mille Lames dure 15 secondes, Dernier Serment 8, l'Offrande 15, l'ultime 15. */
    static final int LAMES_SECONDS = 15, SERMENT_SECONDS = 8, OFFRANDE_SECONDS = 15, ULT_SECONDS = 15;
    /** L'Ombre Ackermann fait 3 blocs de large ; l'Ombre Sans Echarpe s'etale a 3 blocs autour d'elle. */
    static final double GROUND_RADIUS = 1.5, SPREAD_RADIUS = 3.0;
    /** Plaies : un quart de coeur par Plaie toutes les 2 secondes ; elles se referment apres 4 secondes sans coup, 1 par seconde. */
    static final double BLEED_PER_PLAIE = 0.5;
    static final long BLEED_MS = 2000L, CLOSE_AFTER_MS = 4000L, CLOSE_EVERY_MS = 1000L;
    /** Les grappins de stance : Traque et Deuil 30 secondes, Garde 20. */
    static final int TRAQUE_COOLDOWN = 30, DEUIL_COOLDOWN = 30, GARDE_COOLDOWN = 20;

    private static final NamespacedKey LAMES_SPEED = new NamespacedKey("crossfight", "mikasa_lames");
    private static final Set<String> STANCE_ITEMS = Set.of("mikasa_lames", "mikasa_ombre_rouge", "mikasa_offrande",
            "mikasa_ombre_ackermann", "mikasa_dernier_serment", "mikasa_ombre_sans_echarpe");
    private static final int[] OFFRANDE_HEARTS = {2, 4, 6, 8};

    // ----------------------------------------------------------------- etat

    /** Les Plaies posees sur un adversaire. */
    static final class Plaie {
        final LivingEntity victim;
        int count;
        long lastHit, lastBleed, lastClose, inShadowUntil;
        boolean weak;
        Plaie(LivingEntity victim, long now) { this.victim = victim; this.lastHit = now; this.lastBleed = now; this.lastClose = now; }
    }

    /** L'etat d'une Mikasa : sa stance et tout ce qu'elle y a accumule. */
    static final class M {
        Stance stance = Stance.CHASSE;
        LivingEntity carrier;
        /** Le mode test, seule : la Stance Nihilite s'essaie sans equipe (clic accroupi sur l'echarpe). */
        boolean testNihilite;
        // Chasse
        final Map<UUID, double[]> hits = new HashMap<>();   // adversaire -> {coups, dernier retrait (ms)}
        // Harmonie
        double absorbed;
        int resistance;
        int offrande;            // indice dans OFFRANDE_HEARTS
        LivingEntity blessed;    // l'allie qui porte le bonus de l'Offrande
        long blessedUntil, shadowForceUntil;
        // Nihilite
        final Map<UUID, Plaie> plaies = new HashMap<>();
        long appleForceUntil;
        // commun
        double flux;
        boolean shadow;
        long activeUntil;        // Dix Mille Lames ou Dernier Serment
        long ultUntil;
        UUID lastTarget;
        long lastTargetAt;
        double speedBonus;
        int ticks;

        int mult() { return System.currentTimeMillis() < ultUntil ? 2 : 1; }
        boolean activeOn() { return System.currentTimeMillis() < activeUntil; }
        int plaiesOn(UUID id) { Plaie pl = plaies.get(id); return pl == null ? 0 : pl.count; }
        double hitsOn(UUID id) { double[] h = hits.get(id); return h == null ? 0 : h[0]; }
    }

    private static final Map<UUID, M> STATES = new HashMap<>();
    private static BukkitTask ticker;

    static M of(Player p) { return STATES.computeIfAbsent(p.getUniqueId(), u -> new M()); }
    static M peek(Player p) { return STATES.get(p.getUniqueId()); }
    static UUID key(Entity e) { return MannequinPlayer.real(e).getUniqueId(); }

    public Mikasa() {
        super("mikasa", "Mikasa Ackerman", Voie.DESTRUCTION, Material.DIAMOND_SWORD);
        addAbility(new Gear());
        addAbility(new Echarpe());
        addAbility(new DixMilleLames());
        addAbility(new OmbreRouge());
        addAbility(new OffrandeDuCoeur());
        addAbility(new OmbreAckermann());
        addAbility(new DernierSerment());
        addAbility(new OmbreSansEcharpe());
        addAbility(new MilleEntailles());
        addAbility(new Serment());
        addAbility(new PlaiesSansFin());
        setUltimate(new EgaleDeCentSoldats());
    }

    @Override
    public ItemStack createWeapon() {
        return Weapons.melee(Material.DIAMOND_SWORD, 9.5, "<gold><bold>Lames de Mikasa", List.of("<gray>Les lames de l'equipement tridimensionnel."));
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>L'echarpe decide de sa stance : gardee, donnee, ou seule",
                "<white>Chasse : Force par paliers de 10 coups sur le meme adversaire",
                "<white>Harmonie : elle prend la moitie des degats du porteur de l'echarpe",
                "<white>Nihilite (equipe morte) : des Plaies qui saignent et la soignent",
                "<light_purple>Ultime : tout ce qu'elle accumule compte double 15 s");
    }

    @Override
    public List<String> sidebarLines(Player p) {
        M m = peek(p);
        if (m == null) return List.of();
        String who = m.stance == Stance.HARMONIE && m.carrier != null ? " <gray>(" + nameOf(m.carrier) + ")" : "";
        return List.of("<red>Stance " + m.stance.label + who);
    }

    static String nameOf(LivingEntity e) { return e instanceof Player pl ? pl.getName() : "le mannequin"; }

    // --------------------------------------------------------------- stances

    /** Passe dans une stance : tout ce que la stance quittee avait accumule est remis a zero. */
    static void enter(Player p, M m, Stance to, LivingEntity carrier) {
        reset(p, m);
        m.stance = to;
        m.carrier = to == Stance.HARMONIE ? carrier : null;
        layout(p, m);
        World w = p.getWorld();
        w.spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0, to == Stance.NIHILITE ? SHADOW : SCARF);
        if (carrier != null && to == Stance.HARMONIE) w.spawnParticle(Particle.DUST, carrier.getLocation().add(0, 1.4, 0), 30, 0.3, 0.3, 0.3, 0, SCARF);
        Msg.actionBar(p, "<red>Stance " + to.label);
    }

    /** Remet a zero les effets de la stance en cours (les temps de chargement ne bougent pas). */
    static void reset(Player p, M m) {
        if (m.shadow) shadowOff(p, m);
        m.flux = 0;
        m.hits.clear();
        m.absorbed = 0;
        setResistance(p, m, 0);
        clearBlessing(m);
        if (m.carrier != null) Boosts.remove(m.carrier, "mikasa_ombre_force");
        m.shadowForceUntil = 0;
        for (Plaie pl : m.plaies.values()) clearPlaie(pl);
        m.plaies.clear();
        m.activeUntil = 0;
        m.appleForceUntil = 0;
        Boosts.remove(p, "mikasa_pomme");
        m.lastTarget = null;
        setSpeedBonus(p, m, 0);
    }

    /** Fin de partie, mort : plus rien ne reste. */
    static void cleanup(Player p) {
        M m = STATES.remove(p.getUniqueId());
        if (m == null) return;
        reset(p, m);
        Boosts.remove(p, "mikasa_ombre");
        Stealth.reveal(p, "mikasa_ombre");
    }

    /** Les deux actifs de la stance en cours, dans les emplacements 3 et 4 ; ceux des autres stances sont retires. */
    static void layout(Player p, M m) {
        try {
            CfPlayer cf = SNK.plugin().players().get(p);
            if (!(cf.character() instanceof Mikasa ch)) return;
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (it != null && it.hasItemMeta() && STANCE_ITEMS.contains(String.valueOf(Items.tag(it, AbilityEngine.ABILITY_KEY)))) inv.setItem(i, null);
            }
            String[] ids = {m.stance.active, m.stance.shadow};
            for (int k = 0; k < ids.length; k++) {
                Ability a = ch.ability(ids[k]);
                ItemStack it = a instanceof OffrandeDuCoeur o ? o.itemFor(m) : a.createItem(ch);
                int slot = 3 + k;
                if (inv.getItem(slot) == null) inv.setItem(slot, it);
                else inv.addItem(it);
            }
        } catch (Exception ex) {
            SNK.plugin().getLogger().warning("Mikasa, objets de stance : " + ex);
        }
    }

    /** Vrai si toute son equipe est morte (il lui faut des coequipiers, et qu'aucun n'ait encore de vie). */
    static boolean alone(Player p, M m) {
        if (m.testNihilite) return true;
        Team t = SNK.plugin().teams().teamOf(p);
        if (t == null) return false;
        int others = 0;
        for (UUID id : t.members()) {
            if (id.equals(p.getUniqueId())) continue;
            others++;
            if (SNK.plugin().players().get(id).isAlive()) return false;
        }
        return others > 0;
    }

    /** Le porteur de l'echarpe n'est plus la : mort, hors ligne, ou en attente de reapparition. */
    static boolean gone(LivingEntity c) {
        if (c == null || c.isDead() || !c.isValid()) return true;
        if (c instanceof Player cp && !MannequinPlayer.isProxy(cp)) {
            CfPlayer cf = SNK.plugin().players().get(cp);
            return !cp.isOnline() || !cf.isAlive() || cf.isWaitingRespawn();
        }
        return false;
    }

    static boolean inBond(Player p, LivingEntity c) {
        return c != null && c.getWorld().equals(p.getWorld()) && c.getLocation().distance(p.getLocation()) <= BOND_RANGE;
    }

    // ------------------------------------------------------------- compteurs

    /** Ajoute des coups au compteur de Mille Entailles contre cet adversaire. */
    static void addHits(M m, LivingEntity victim, double n) {
        double[] h = m.hits.computeIfAbsent(key(victim), u -> new double[]{0, System.currentTimeMillis()});
        h[0] = Math.min(MikasaMath.MAX_HITS, h[0] + n);
    }

    /** Ajoute des Plaies a cet adversaire (10 au plus). */
    static void addPlaies(Player p, M m, LivingEntity victim, int n, boolean hit) {
        long now = System.currentTimeMillis();
        Plaie pl = m.plaies.computeIfAbsent(key(victim), u -> new Plaie(victim, now));
        int before = pl.count;
        pl.count = Math.min(MikasaMath.MAX_PLAIES, pl.count + n);
        if (hit) pl.lastHit = now;
        if (pl.count != before) {
            victim.getWorld().spawnParticle(Particle.DUST, victim.getLocation().add(0, 1.1, 0), 4 + pl.count, 0.25, 0.4, 0.25, 0, BLOOD);
            if (MikasaMath.plaieBrittleness(pl.count) != MikasaMath.plaieBrittleness(before) || pl.count == MikasaMath.MAX_PLAIES)
                Effects.say(victim, "<dark_red>Plaies : " + pl.count + "/" + MikasaMath.MAX_PLAIES);
        }
    }

    static void clearPlaie(Plaie pl) {
        Brittleness.remove(pl.victim, "mikasa_plaies");
        if (pl.weak) { Boosts.remove(pl.victim, "mikasa_plaies_faiblesse"); pl.weak = false; }
    }

    static void addFlux(M m, double seconds) {
        if (!m.shadow) m.flux += seconds * m.mult();
    }

    static void setResistance(Player p, M m, int level) {
        if (m.resistance == level) return;
        m.resistance = level;
        if (level <= 0) Boosts.remove(p, "mikasa_serment");
        else Boosts.set(p, "mikasa_serment", new Boosts.Boost(0, 0, level, 0));
    }

    static void absorb(Player p, M m, double hearts) {
        m.absorbed += hearts * m.mult();
        int level = MikasaMath.resistanceLevel(m.absorbed);
        if (level > m.resistance) Msg.actionBar(p, "<red>Serment : Resistance " + roman(level));
        setResistance(p, m, level);
    }

    static void clearBlessing(M m) {
        if (m.blessed != null) Boosts.remove(m.blessed, "mikasa_offrande");
        m.blessed = null;
        m.blessedUntil = 0;
    }

    static String roman(int n) { return switch (n) { case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; default -> "0"; }; }

    /** La vitesse de frappe en plus (Dix Mille Lames, Dernier Serment) : un modificateur sur sa vitesse d'attaque. */
    static void setSpeedBonus(Player p, M m, double bonus) {
        if (Math.abs(m.speedBonus - bonus) < 1e-6) return;
        m.speedBonus = bonus;
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        if (a == null) return;
        a.removeModifier(LAMES_SPEED);
        if (bonus > 1e-6) a.addTransientModifier(new AttributeModifier(LAMES_SPEED, bonus, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    /** Le bonus de vitesse de frappe contre cet adversaire, tant que l'actif de la stance tourne (0 sinon). */
    static double speedBonusAgainst(M m, UUID target) {
        if (!m.activeOn()) return 0;
        if (m.stance == Stance.CHASSE) return MikasaMath.lamesBonus(target == null ? 0 : MikasaMath.forceTier(m.hitsOn(target)));
        if (m.stance == Stance.NIHILITE) return MikasaMath.sermentBonus(target == null ? 0 : m.plaiesOn(target));
        return 0;
    }

    // ---------------------------------------------------------------- ombres

    static void shadowOn(Player p, M m) {
        m.shadow = true;
        Boosts.set(p, "mikasa_ombre", new Boosts.Boost(0, 2, 0, 0));
        if (m.stance == Stance.HARMONIE) Stealth.hideFromAll(p, "mikasa_ombre", v -> true);
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.6, 0), 40, 0.5, 0.6, 0.5, 0, SHADOW);
    }

    static void shadowOff(Player p, M m) {
        m.shadow = false;
        Boosts.remove(p, "mikasa_ombre");
        Stealth.reveal(p, "mikasa_ombre");
        if (p.isOnline()) p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.6, 0), 25, 0.5, 0.6, 0.5, 0, SHADOW);
    }

    /** Le clic sur une ombre : elle s'allume si elle a du Flux, s'eteint sinon (le Flux restant est garde). */
    static boolean toggleShadow(Player p, Stance stance, String name) {
        M m = of(p);
        if (m.stance != stance) { Msg.actionBar(p, "<red>" + name + " : seulement en Stance " + stance.label + "."); return true; }
        if (m.shadow) { shadowOff(p, m); Msg.actionBar(p, "<gray>" + name + " arretee <dark_gray>(Flux : " + fluxText(m) + ")"); return true; }
        if (m.flux < 0.5) { Msg.actionBar(p, "<red>" + name + " : pas assez de Flux."); return true; }
        shadowOn(p, m);
        Msg.actionBar(p, "<dark_purple>" + name + " <white>" + fluxText(m));
        return true;
    }

    static String fluxText(M m) { return String.format(java.util.Locale.ROOT, "%.1fs", m.flux); }

    /** Une tache noire au sol, de ce rayon, autour de ce point. */
    static void stain(Location center, double radius, int count) {
        World w = center.getWorld();
        for (int k = 0; k < count; k++) {
            double a = Math.random() * Math.PI * 2, r = Math.sqrt(Math.random()) * radius;
            w.spawnParticle(Particle.DUST, center.clone().add(Math.cos(a) * r, 0.08, Math.sin(a) * r), 1, 0, 0, 0, 0, SHADOW);
        }
    }

    // ----------------------------------------------------------------- tick

    private static void startTicker() {
        if (ticker != null) return;
        ticker = new BukkitRunnable() {
            @Override public void run() {
                if (STATES.isEmpty()) { cancel(); ticker = null; return; }
                for (UUID id : List.copyOf(STATES.keySet())) {
                    Player p = MannequinPlayer.getPlayer(id);
                    M m = STATES.get(id);
                    if (p == null || m == null) continue;
                    CfPlayer cf = SNK.plugin().players().get(p);
                    if (!(cf.character() instanceof Mikasa) || !SNK.plugin().game().isRunning()) { cleanup(p); continue; }
                    if (!cf.isAlive() || cf.isWaitingRespawn() || p.isDead()) continue;
                    try { tick(p, m); }
                    catch (Exception ex) { SNK.plugin().getLogger().warning("Mikasa : " + ex); }
                }
            }
        }.runTaskTimer(SNK.plugin(), 1L, 1L);
    }

    private static void tick(Player p, M m) {
        long now = System.currentTimeMillis();
        m.ticks++;
        // La stance : seule, elle passe en Nihilite ; le porteur de l'echarpe mort, l'echarpe lui revient.
        boolean alone = alone(p, m);
        if (alone && m.stance != Stance.NIHILITE) {
            enter(p, m, Stance.NIHILITE, null);
            Msg.send(p, "<dark_red>Toute ton equipe est morte : Stance Nihilite.");
        } else if (!alone && m.stance == Stance.NIHILITE) {
            enter(p, m, Stance.CHASSE, null);
        } else if (m.stance == Stance.HARMONIE && gone(m.carrier)) {
            enter(p, m, Stance.CHASSE, null);
            Msg.send(p, "<red>Le porteur de l'echarpe est tombe : l'echarpe te revient, Stance Chasse.");
        }

        // L'ombre se paie en Flux.
        if (m.shadow) {
            m.flux -= 0.05;
            if (m.flux <= 0) { m.flux = 0; shadowOff(p, m); Msg.actionBar(p, "<gray>L'ombre s'eteint : plus de Flux."); }
            else shadowTick(p, m, now);
        }

        if (m.stance == Stance.CHASSE) {
            for (Iterator<double[]> it = m.hits.values().iterator(); it.hasNext(); ) {
                double[] h = it.next();
                if (now - h[1] < HIT_DECAY_MS) continue;
                h[1] = now;
                if (--h[0] <= 0) it.remove();
            }
        }

        if (m.stance == Stance.HARMONIE) {
            if (m.blessed != null && now >= m.blessedUntil) clearBlessing(m);
            if (m.shadowForceUntil != 0 && now >= m.shadowForceUntil) {
                if (m.carrier != null) Boosts.remove(m.carrier, "mikasa_ombre_force");
                m.shadowForceUntil = 0;
            }
            if (m.carrier != null && m.ticks % 10 == 0) m.carrier.getWorld().spawnParticle(Particle.DUST, m.carrier.getLocation().add(0, 1.45, 0), 2, 0.18, 0.05, 0.18, 0, SCARF);
        }

        if (m.stance == Stance.NIHILITE) {
            plaiesTick(p, m, now);
            if (m.appleForceUntil != 0 && now >= m.appleForceUntil) { Boosts.remove(p, "mikasa_pomme"); m.appleForceUntil = 0; }
        }

        if (now < m.ultUntil && m.ticks % 2 == 0) {
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.0, 0), 3, 0.35, 0.55, 0.35, 0, SCARF);
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.15, 0), 2, 0.2, 0.05, 0.2, 0, SCARF);
        }

        // La vitesse de frappe suit l'adversaire qu'elle vient de frapper.
        UUID target = m.lastTarget != null && now - m.lastTargetAt < 4000L ? m.lastTarget : null;
        setSpeedBonus(p, m, speedBonusAgainst(m, target));
    }

    private static void shadowTick(Player p, M m, long now) {
        Location feet = p.getLocation();
        switch (m.stance) {
            case CHASSE -> {
                if (m.ticks % 2 == 0) p.getWorld().spawnParticle(Particle.DUST, feet.clone().add(0, 0.5, 0), 3, 0.3, 0.45, 0.3, 0, SHADOW);
            }
            case HARMONIE -> {
                // Elle est dans le sol : on ne la voit pas, on ne la touche pas.
                Effects.invincible(p, 250L);
                stain(feet, GROUND_RADIUS, 6);
                if (m.ticks % 5 != 0) return;
                for (LivingEntity e : Effects.enemiesWithin(p, GROUND_RADIUS)) {
                    if (Brittleness.tier(e) == 0) Effects.say(e, "<dark_purple>Une ombre te fragilise.");
                    Brittleness.set(e, "mikasa_ombre", 1, 100);
                }
                LivingEntity c = m.carrier;
                if (c != null && c.getWorld().equals(p.getWorld()) && c.getLocation().distance(feet) <= GROUND_RADIUS + 0.5) {
                    if (Boosts.get(c, "mikasa_ombre_force") == null) Boosts.set(c, "mikasa_ombre_force", new Boosts.Boost(1, 0, 0, 0));
                    m.shadowForceUntil = now + 5000L;
                }
            }
            case NIHILITE -> {
                stain(feet, SPREAD_RADIUS, 10);
                if (m.ticks % 2 == 0) p.getWorld().spawnParticle(Particle.DUST, feet.clone().add(0, 0.5, 0), 3, 0.3, 0.45, 0.3, 0, SHADOW);
                boolean pulse = m.ticks % 40 == 0;
                for (LivingEntity e : Effects.enemiesWithin(p, SPREAD_RADIUS)) {
                    Plaie pl = m.plaies.get(key(e));
                    if (pulse) { addPlaies(p, m, e, m.mult(), false); pl = m.plaies.get(key(e)); }
                    if (pl != null) pl.inShadowUntil = now + 300L;
                }
            }
        }
    }

    private static void plaiesTick(Player p, M m, long now) {
        for (Iterator<Plaie> it = m.plaies.values().iterator(); it.hasNext(); ) {
            Plaie pl = it.next();
            LivingEntity v = pl.victim;
            if (v.isDead() || !v.isValid() || pl.count <= 0) { clearPlaie(pl); it.remove(); continue; }
            // Elles se referment si Mikasa lache sa proie (sauf dans l'Ombre Sans Echarpe).
            if (now >= pl.inShadowUntil && now - pl.lastHit >= CLOSE_AFTER_MS && now - pl.lastClose >= CLOSE_EVERY_MS) {
                pl.lastClose = now;
                if (--pl.count <= 0) { clearPlaie(pl); it.remove(); continue; }
            }
            // Le saignement, qui la soigne d'autant.
            if (now - pl.lastBleed >= BLEED_MS) {
                pl.lastBleed = now;
                double taken = Effects.sting(v, pl.count * BLEED_PER_PLAIE, p);
                v.getWorld().spawnParticle(Particle.DUST, v.getLocation().add(0, 1.0, 0), 2 + pl.count, 0.25, 0.4, 0.25, 0, BLOOD);
                if (taken > 0) {
                    Effects.heal(p, taken);
                    addFlux(m, taken / 2.0 * FLUX_PER_HEART);
                }
                if (v.isDead()) { clearPlaie(pl); it.remove(); continue; }
            }
            // Les paliers d'effets negatifs.
            if (m.ticks % 10 != 0) continue;
            Brittleness.set(v, "mikasa_plaies", MikasaMath.plaieBrittleness(pl.count), 25);
            int slow = MikasaMath.plaieSlowness(pl.count);
            if (slow > 0) Effects.refresh(v, PotionEffectType.SLOWNESS, slow - 1, 30);
            boolean weak = MikasaMath.plaieWeakness(pl.count);
            if (weak && !pl.weak) Boosts.set(v, "mikasa_plaies_faiblesse", new Boosts.Boost(-1, 0, 0, 0));
            else if (!weak && pl.weak) Boosts.remove(v, "mikasa_plaies_faiblesse");
            pl.weak = weak;
        }
    }

    // ------------------------------------------------------------- les coups

    /** Un coup d'epee porte a un adversaire : ce que chaque stance en tire. Appele par le passif de la stance. */
    static void onHit(Player p, LivingEntity victim, EntityDamageByEntityEvent e) {
        M m = peek(p);
        if (m == null || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || Effects.isAbilityDamage()) return;
        // Dans le sol (Ombre Ackermann), elle ne frappe pas.
        if (m.shadow && m.stance == Stance.HARMONIE) { e.setCancelled(true); return; }
        long now = System.currentTimeMillis();
        UUID id = key(victim);
        m.lastTarget = id;
        m.lastTargetAt = now;
        switch (m.stance) {
            case CHASSE -> {
                // Le palier deja atteint vaut pour ce coup ; le coup compte ensuite.
                int tier = MikasaMath.forceTier(m.hitsOn(id));
                if (tier > 0) e.setDamage(e.getDamage() + tier * Boosts.forcePoints());
                addHits(m, victim, m.mult());
                addFlux(m, FLUX_PER_HIT);
                int after = MikasaMath.forceTier(m.hitsOn(id));
                if (after > tier) Msg.actionBar(p, "<red>Mille Entailles : Force " + roman(after) + " contre " + nameOf(victim));
            }
            case NIHILITE -> {
                addPlaies(p, m, victim, m.mult(), true);
                addFlux(m, FLUX_PER_HIT);
            }
            default -> { }
        }
        // Sans temps de recharge d'attaque (1.7, 1.8, bedrock), frapper plus vite, c'est laisser moins d'invulnerabilite.
        double bonus = speedBonusAgainst(m, id);
        if (bonus > 0 && SNK.plugin().game().rules().combat().noCooldown()) {
            LivingEntity real = MannequinPlayer.real(victim);
            int left = MikasaMath.legacyNoDamageTicks(bonus);
            org.bukkit.Bukkit.getScheduler().runTask(SNK.plugin(), () -> { if (!real.isDead() && real.getNoDamageTicks() > left) real.setNoDamageTicks(left); });
        }
    }

    /** Le grappin de Mikasa a accroche un adversaire : Style Traque (un palier de Mille Entailles) ou Style Deuil (3 Plaies). */
    static void hooked(Player p, AbilityState gearSt, LivingEntity target) {
        M m = peek(p);
        if (m == null) return;
        if (m.stance == Stance.CHASSE && Eren.cdReady(gearSt, "traqueAt")) {
            Eren.startCd(p, gearSt, "traqueAt", TRAQUE_COOLDOWN);
            addHits(m, target, MikasaMath.HITS_PER_TIER * m.mult());
            Msg.actionBar(p, "<red>Style Traque : Force " + roman(MikasaMath.forceTier(m.hitsOn(key(target)))) + " contre " + nameOf(target));
            target.getWorld().spawnParticle(Particle.DUST, target.getLocation().add(0, 1.2, 0), 16, 0.3, 0.4, 0.3, 0, SCARF);
        } else if (m.stance == Stance.NIHILITE && Eren.cdReady(gearSt, "deuilAt")) {
            Eren.startCd(p, gearSt, "deuilAt", DEUIL_COOLDOWN);
            addPlaies(p, m, target, 3 * m.mult(), false);
            Msg.actionBar(p, "<dark_red>Style Deuil : " + m.plaiesOn(key(target)) + " Plaies sur " + nameOf(target));
        }
    }

    // -------------------------------------------------- le Serment (porteur)

    private EntityDamageEvent shared;
    private boolean sharing;

    private static Map.Entry<UUID, M> bondOf(Entity hurt) {
        if (STATES.isEmpty()) return null;
        UUID id = hurt.getUniqueId();
        for (Map.Entry<UUID, M> en : STATES.entrySet()) {
            M m = en.getValue();
            if (m.stance != Stance.HARMONIE || m.carrier == null) continue;
            if (m.carrier.getUniqueId().equals(id) || key(m.carrier).equals(id)) return en;
        }
        return null;
    }

    /** Le porteur de l'echarpe ne prend que la moitie des degats... */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCarrierHurt(EntityDamageEvent e) {
        if (sharing) return;
        Map.Entry<UUID, M> en = bondOf(e.getEntity());
        if (en == null) return;
        Player p = MannequinPlayer.getPlayer(en.getKey());
        if (p == null || p.isDead() || !inBond(p, en.getValue().carrier)) return;
        e.setDamage(e.getDamage() * 0.5);
        shared = e;
    }

    /** ... et Mikasa prend l'autre moitie : ce que le porteur a vraiment perdu, elle le perd aussi. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCarrierHurtDone(EntityDamageEvent e) {
        if (shared != e) return;
        shared = null;
        Map.Entry<UUID, M> en = bondOf(e.getEntity());
        double lost = e.getFinalDamage();
        if (en == null || lost <= 0) return;
        Player p = MannequinPlayer.getPlayer(en.getKey());
        if (p == null || p.isDead()) return;
        M m = en.getValue();
        double hearts = lost / 2.0;
        // Les coeurs perdus par le porteur deviennent du Flux, et ceux qu'elle encaisse nourrissent sa Resistance.
        addFlux(m, hearts * FLUX_PER_HEART);
        Entity from = e instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        if (from instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) from = shooter;
        sharing = true;
        try {
            if (Effects.isInvincible(p)) {
                // Dans le sol, on ne la frappe pas, mais le Serment tient : sa part passe quand meme (sans la tuer).
                double part = lost * Boosts.damageTakenMultiplier(p);
                p.setHealth(Math.max(1.0, p.getHealth() - part));
            } else {
                Effects.sting(p, lost, from);
            }
        } finally {
            sharing = false;
        }
        absorb(p, m, hearts);
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.2, 0), 6, 0.3, 0.4, 0.3, 0, SCARF);
    }

    // ------------------------------------------------------ les pommes dorees

    /**
     * Stance Nihilite : une pomme doree ne regenere plus Mikasa, elle lui donne Force I le temps qu'aurait dure la
     * regeneration (elle garde les coeurs jaunes). Un adversaire a 10 Plaies n'est plus regenere par les siennes.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onApple(PlayerItemConsumeEvent e) {
        Material type = e.getItem().getType();
        if (type != Material.GOLDEN_APPLE && type != Material.ENCHANTED_GOLDEN_APPLE) return;
        if (STATES.isEmpty()) return;
        Player eater = e.getPlayer();
        M own = peek(eater);
        boolean cruel = own != null && own.stance == Stance.NIHILITE;
        boolean wounded = false;
        UUID id = key(eater);
        for (M m : STATES.values()) if (m.stance == Stance.NIHILITE && MikasaMath.plaieNoApple(m.plaiesOn(id))) wounded = true;
        if (!cruel && !wounded) return;
        boolean had = eater.hasPotionEffect(PotionEffectType.REGENERATION);
        final boolean noHeal = wounded;
        org.bukkit.Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
            PotionEffect regen = eater.getPotionEffect(PotionEffectType.REGENERATION);
            if (regen == null || !eater.isOnline()) return;
            int ticks = regen.getDuration();
            // (une regeneration qu'il avait deja avant la pomme n'est pas la sienne : on la lui laisse)
            if (!had) eater.removePotionEffect(PotionEffectType.REGENERATION);
            if (cruel) {
                Boosts.set(eater, "mikasa_pomme", new Boosts.Boost(1, 0, 0, 0));
                own.appleForceUntil = System.currentTimeMillis() + ticks * 50L;
                Msg.actionBar(eater, "<dark_red>La pomme ne te soigne plus : Force I.");
            } else if (noHeal) {
                Msg.actionBar(eater, "<dark_red>Tes Plaies empechent la pomme de te regenerer.");
            }
        }, 2L);
    }

    // ============================================================ capacites

    /** L'equipement tridimensionnel de Mikasa : un style par stance. */
    static final class Gear extends SNK.OdmGear {
        Gear() {
            super(SNK.Style.MIKASA, "Style Traque (Stance Chasse) : accrocher un adversaire donne un palier de Mille Entailles contre lui (30 s). "
                    + "Style Garde (Stance Harmonie) : viser le porteur de l'echarpe, a 100 blocs au plus et en vue, fait foncer Mikasa sur lui, sans pouvoir etre frappee ni arretee (20 s). "
                    + "Style Deuil (Stance Nihilite) : accrocher un adversaire lui pose 3 Plaies (30 s).");
        }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            M m = of(p);
            if (m.stance == Stance.HARMONIE && !Eren.isTitan(p) && !st.isEnabled() && aimsAt(p, m.carrier) && Eren.cdReady(st, "gardeAt")) {
                Eren.startCd(p, st, "gardeAt", GARDE_COOLDOWN);
                garde(p, st, m.carrier);
                return true;
            }
            return super.onUse(p, cf, st, sneaking);
        }

        /** Vrai si elle vise le porteur : en vue, a 100 blocs au plus, dans son viseur. */
        static boolean aimsAt(Player p, LivingEntity c) {
            if (c == null || c.isDead() || !inBond(p, c)) return false;
            LivingEntity real = MannequinPlayer.real(c);
            if (!p.hasLineOfSight(real)) return false;
            var hit = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(), BOND_RANGE, 0.8, x -> x.equals(real));
            return hit != null && hit.getHitEntity() != null;
        }

        /** Style Garde : elle fonce sur le porteur de l'echarpe ; rien ne la frappe ni ne l'arrete en chemin. */
        static void garde(Player p, AbilityState st, LivingEntity c) {
            st.setEnabled(true);
            World w = p.getWorld();
            com.kiokouwhite.crossfight.util.Puppet fly = SNK.flight(p);
            Msg.actionBar(p, "<red>Style Garde");
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    try {
                        if (!p.isOnline() || p.isDead() || c.isDead() || !c.isValid() || !c.getWorld().equals(p.getWorld()) || t > 80) { stop(); return; }
                        Vector diff = c.getLocation().add(0, 1, 0).toVector().subtract(p.getLocation().add(0, 1, 0).toVector());
                        Effects.invincible(p, 250L);
                        Effects.noFallUntil(p, 4000L);
                        // Elle s'arrete a 2 blocs de lui.
                        if (diff.length() <= 2.0) { p.setVelocity(p.getVelocity().multiply(0.15)); stop(); return; }
                        p.setVelocity(diff.normalize().multiply(Math.min(3.2, Math.max(1.2, diff.length() - 1.5))).add(new Vector(0, 0.04, 0)));
                        SNK.aim(fly, p, diff);
                        SNK.OdmGear.cable(p, c.getLocation().add(0, 1, 0));
                        w.spawnParticle(Particle.DUST, p.getLocation().add(0, 0.8, 0), 4, 0.3, 0.3, 0.3, 0, SCARF);
                    } catch (Exception ex) { stop(); }
                }
                void stop() {
                    st.setEnabled(false);
                    SNK.land(p, fly);
                    if (p.isOnline()) Effects.noFallUntil(p, 4000L);
                    cancel();
                }
            }.runTaskTimer(SNK.plugin(), 0L, 1L);
        }

        @Override public void onUnequip(Player p, CfPlayer cf) { cleanup(p); }
    }

    /** L'echarpe : gardee (Chasse), donnee a un allie (Harmonie) ; seule, Mikasa passe en Nihilite. */
    static final class Echarpe extends ActiveAbility {
        Echarpe() {
            super("mikasa_echarpe", "Echarpe Rouge", "L'echarpe decide de la stance de Mikasa. Clic droit : elle la donne a l'allie vise, a 10 blocs au plus (Stance Harmonie), "
                    + "ou la reprend au porteur a 10 blocs au plus (Stance Chasse). Changer de stance remet a zero tous les effets de la stance quittee ; les temps de chargement continuent. "
                    + "Si le porteur meurt, l'echarpe lui revient. Si toute son equipe est morte, elle entre en Stance Nihilite : "
                    + "les pommes dorees ne la regenerent plus et lui donnent Force I a la place (elle garde les coeurs jaunes).", Material.RED_CARPET, SCARF_COOLDOWN);
        }

        @Override public void onEquip(Player p, CfPlayer cf) {
            STATES.put(p.getUniqueId(), new M());
            layout(p, of(p));
            startTicker();
        }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            M m = of(p);
            // En mode test, sans coequipier : s'accroupir et cliquer essaie la Stance Nihilite, puis en sort.
            if (p.isSneaking() && SNK.plugin().game().isTest() && (m.testNihilite || noTeammate(p))) {
                m.testNihilite = !m.testNihilite;
                Msg.send(p, m.testNihilite ? "<dark_red>Mode test : Stance Nihilite." : "<gray>Mode test : retour en Stance Chasse.");
                return true;
            }
            switch (m.stance) {
                case NIHILITE -> { Msg.actionBar(p, "<red>Plus personne a qui donner l'echarpe."); return false; }
                case HARMONIE -> {
                    LivingEntity c = m.carrier;
                    if (c == null || !c.getWorld().equals(p.getWorld()) || c.getLocation().distance(p.getLocation()) > SCARF_RANGE) {
                        Msg.actionBar(p, "<red>Le porteur de l'echarpe est a plus de 10 blocs.");
                        return false;
                    }
                    enter(p, m, Stance.CHASSE, null);
                    Effects.say(c, "<red>" + p.getName() + " reprend son echarpe.");
                    return true;
                }
                default -> {
                    LivingEntity ally = aimedAlly(p);
                    if (ally == null) { Msg.actionBar(p, "<red>Aucun allie a moins de 10 blocs."); return false; }
                    enter(p, m, Stance.HARMONIE, ally);
                    Msg.send(p, "<red>Tu donnes ton echarpe a <white>" + nameOf(ally) + "</white> : Stance Harmonie.");
                    Effects.say(ally, "<red>" + p.getName() + " te confie son echarpe : elle prend la moitie de tes degats.");
                    return true;
                }
            }
        }

        static boolean noTeammate(Player p) {
            Team t = SNK.plugin().teams().teamOf(p);
            return (t == null || t.size() <= 1) && Effects.alliesWithin(p, SCARF_RANGE).isEmpty();
        }

        /** L'allie a 10 blocs le plus pres de son viseur. */
        static LivingEntity aimedAlly(Player p) {
            Vector look = p.getEyeLocation().getDirection();
            LivingEntity best = null;
            double bestAngle = Double.MAX_VALUE;
            for (LivingEntity a : Effects.alliesWithin(p, SCARF_RANGE)) {
                Vector to = a.getLocation().add(0, 1, 0).toVector().subtract(p.getEyeLocation().toVector());
                double angle = to.lengthSquared() < 1e-4 ? 0 : look.angle(to);
                if (angle < bestAngle) { bestAngle = angle; best = a; }
            }
            return best;
        }

        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            M m = peek(p);
            if (m == null) return null;
            String wait = st.onCooldown() ? " <red>" + st.cooldownLeftSeconds() + "s" : "";
            return "<red>Stance " + m.stance.label + wait + " <dark_gray>| <dark_purple>Flux <white>" + fluxText(m);
        }
    }

    /** Une capacite qui n'appartient qu'a une stance : son objet n'est dans la barre que dans cette stance. */
    private abstract static class StanceActive extends ActiveAbility {
        final Stance stance;
        StanceActive(Stance stance, String id, String name, String description, Material icon, int cooldown) {
            super(id, name, description, icon, cooldown);
            this.stance = stance;
        }
        boolean here(Player p) {
            M m = peek(p);
            if (m != null && m.stance == stance) return true;
            Msg.actionBar(p, "<red>" + name() + " : seulement en Stance " + stance.label + ".");
            return false;
        }
        @Override public boolean showInBar(Player p, CfPlayer cf, AbilityState st) { M m = peek(p); return m != null && m.stance == stance; }
    }

    /** Un passif de stance : son icone n'est allumee que dans sa stance. */
    private abstract static class StancePassive extends PassiveAbility {
        final Stance stance;
        StancePassive(Stance stance, String id, String name, String description) { super(id, name, description); this.stance = stance; }
        boolean here(Player p) { M m = peek(p); return m != null && m.stance == stance; }
        @Override public void tick(Player p, CfPlayer cf, AbilityState st) { active(p, here(p)); }
        @Override public void onUnequip(Player p, CfPlayer cf) { active(p, false); }
    }

    // ------------------------------------------------------- Stance Chasse

    static final class MilleEntailles extends StancePassive {
        MilleEntailles() {
            super(Stance.CHASSE, "mikasa_mille_entailles", "Mille Entailles", "Stance Chasse. Mikasa compte ses coups, adversaire par adversaire : tous les 10 coups portes au meme adversaire, "
                    + "elle gagne un palier de Force contre lui (Force I a 10 coups, II a 20, III a 30). Le compteur contre un adversaire perd 1 coup toutes les 3 secondes. "
                    + "Chaque coup donne aussi 0,5 seconde de Flux.");
        }
        /** Tous ses coups passent par ici, quelle que soit la stance. */
        @Override public void onDealDamage(Player attacker, LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) { onHit(attacker, victim, e); }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            M m = peek(p);
            if (m == null || m.stance != Stance.CHASSE || m.lastTarget == null) return null;
            double hits = m.hitsOn(m.lastTarget);
            if (hits <= 0) return null;
            return "<red>Entailles <white>" + (int) hits + "/" + MikasaMath.MAX_HITS + " <gray>(Force " + roman(MikasaMath.forceTier(hits)) + ")";
        }
    }

    static final class OmbreRouge extends StanceActive implements CustomUse {
        OmbreRouge() {
            super(Stance.CHASSE, "mikasa_ombre_rouge", "Ombre de l'Echarpe Rouge", "Stance Chasse. Une ombre colle a Mikasa : elle a Speed II tant que l'ombre est active. "
                    + "L'ombre consomme le Flux (0,5 seconde par coup porte, sans plafond) ; pendant qu'elle est active, les coups ne rechargent pas le Flux. "
                    + "Un nouveau clic l'arrete : le Flux restant est garde.", Material.BLACK_DYE, 0);
        }
        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) { return toggleShadow(p, stance, name()); }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) { M m = peek(p); return m != null && m.shadow ? "<dark_purple>Ombre <white>" + fluxText(m) : null; }
        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) { M m = peek(p); return m != null && m.shadow && m.stance == stance ? (int) Math.ceil(m.flux) : 0; }
    }

    static final class DixMilleLames extends StanceActive {
        DixMilleLames() {
            super(Stance.CHASSE, "mikasa_lames", "Dix Mille Lames", "Stance Chasse. Pendant 15 secondes, Mikasa frappe plus vite, adversaire par adversaire, selon son palier de Mille Entailles contre lui : "
                    + "+10 % sans palier, +25 % a Force I, +45 % a Force II, +70 % a Force III.", Material.IRON_NUGGET, 30);
        }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (!here(p)) return false;
            of(p).activeUntil = System.currentTimeMillis() + LAMES_SECONDS * 1000L;
            showFor(p, LAMES_SECONDS * 20);
            p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, p.getLocation().add(0, 1.1, 0), 3, 0.5, 0.3, 0.5, 0);
            return true;
        }
        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) { return left(p, stance); }
    }

    static int left(Player p, Stance stance) {
        M m = peek(p);
        if (m == null || m.stance != stance) return 0;
        return (int) Math.max(0, Math.ceil((m.activeUntil - System.currentTimeMillis()) / 1000.0));
    }

    // ----------------------------------------------------- Stance Harmonie

    static final class Serment extends StancePassive {
        Serment() {
            super(Stance.HARMONIE, "mikasa_serment", "Serment de l'Echarpe Rouge", "Stance Harmonie. Le porteur de l'echarpe ne prend que 50 % des degats : Mikasa prend l'autre moitie, jusqu'a 100 blocs. "
                    + "Elle part de Resistance 0 et gagne de vrais niveaux de Resistance avec les coeurs encaisses : Resistance I a 5 coeurs, II a 10, III a 20, IV a 30. "
                    + "Remise a zero quand elle reprend l'echarpe.");
        }
        @Override public void tick(Player p, CfPlayer cf, AbilityState st) {
            super.tick(p, cf, st);
            M m = peek(p);
            allies(p, m != null && m.stance == Stance.HARMONIE && inBond(p, m.carrier));
        }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            M m = peek(p);
            if (m == null || m.stance != Stance.HARMONIE) return null;
            int next = MikasaMath.nextResistanceAt(m.absorbed);
            return "<red>Serment <white>Resistance " + roman(m.resistance) + " <gray>(" + (int) m.absorbed + (next > 0 ? "/" + next : "") + " coeurs)"
                    + (inBond(p, m.carrier) ? "" : " <dark_red>hors de portee");
        }
    }

    static final class OffrandeDuCoeur extends StanceActive implements CustomUse {
        OffrandeDuCoeur() {
            super(Stance.HARMONIE, "mikasa_offrande", "Offrande du Coeur", "Stance Harmonie. Mikasa sacrifie des coeurs pour renforcer le porteur de l'echarpe pendant 15 secondes, jusqu'a 100 blocs : "
                    + "2 coeurs, Speed I ; 4 coeurs, Speed I et Force I ; 6 coeurs, Speed II et Force I ; 8 coeurs, Speed III et Force II. "
                    + "Les coeurs sacrifies comptent pour sa Resistance. S'accroupir et cliquer change le nombre de coeurs.", Material.RED_DYE, 30);
        }

        /** L'objet de l'Offrande, au nombre de coeurs choisi : son nom le dit, et il y en a autant dans la pile. */
        ItemStack itemFor(M m) {
            int hearts = OFFRANDE_HEARTS[Math.floorMod(m.offrande, OFFRANDE_HEARTS.length)];
            ItemStack it = createItem();
            var meta = it.getItemMeta();
            meta.setMaxStackSize(64);
            meta.displayName(Msg.mm("<!italic>" + Ability.iconGlyph(id()) + "<gold>" + name() + " <white>(" + hearts + " coeurs)"));
            it.setItemMeta(meta);
            it.setAmount(hearts);
            return it;
        }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            if (!sneaking) return false;
            if (!here(p)) return true;
            M m = of(p);
            m.offrande = Math.floorMod(m.offrande + 1, OFFRANDE_HEARTS.length);
            int hearts = OFFRANDE_HEARTS[m.offrande];
            layout(p, m);
            Msg.actionBar(p, "<gold>Offrande du Coeur : <white>" + hearts + " coeurs <gray>(Speed " + roman(MikasaMath.offrandeSpeed(hearts))
                    + (MikasaMath.offrandeForce(hearts) > 0 ? ", Force " + roman(MikasaMath.offrandeForce(hearts)) : "") + ")");
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
            return true;
        }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (!here(p)) return false;
            M m = of(p);
            LivingEntity c = m.carrier;
            if (!inBond(p, c)) { Msg.actionBar(p, "<red>Le porteur de l'echarpe est a plus de 100 blocs."); return false; }
            int hearts = OFFRANDE_HEARTS[Math.floorMod(m.offrande, OFFRANDE_HEARTS.length)];
            if (p.getHealth() <= hearts * 2.0) { Msg.actionBar(p, "<red>Pas assez de vie pour sacrifier " + hearts + " coeurs."); return false; }
            SNK.selfDamage(p, hearts * 2.0);
            absorb(p, m, hearts);
            clearBlessing(m);
            Boosts.set(c, "mikasa_offrande", new Boosts.Boost(MikasaMath.offrandeForce(hearts), MikasaMath.offrandeSpeed(hearts), 0, 0));
            m.blessed = c;
            m.blessedUntil = System.currentTimeMillis() + OFFRANDE_SECONDS * 1000L;
            World w = p.getWorld();
            w.spawnParticle(Particle.DUST, p.getLocation().add(0, 1.2, 0), 10 + hearts * 3, 0.3, 0.4, 0.3, 0, BLOOD);
            w.spawnParticle(Particle.HEART, c.getLocation().add(0, 2.1, 0), hearts / 2, 0.3, 0.2, 0.3, 0);
            Effects.say(c, "<red>Offrande du Coeur : Speed " + roman(MikasaMath.offrandeSpeed(hearts))
                    + (MikasaMath.offrandeForce(hearts) > 0 ? " et Force " + roman(MikasaMath.offrandeForce(hearts)) : "") + " pendant 15 s.");
            return true;
        }
    }

    static final class OmbreAckermann extends StanceActive implements CustomUse {
        OmbreAckermann() {
            super(Stance.HARMONIE, "mikasa_ombre_ackermann", "Ombre Ackermann", "Stance Harmonie. Les coeurs que perd le porteur de l'echarpe deviennent du Flux : 1 coeur donne 1 seconde, sans plafond ; pas de recharge pendant l'ombre. "
                    + "Activee, Mikasa entre dans le sol en ombre de 3 blocs, avec Speed II : elle ne peut ni frapper ni etre frappee. "
                    + "Les ennemis qui passent dans l'ombre prennent Brittleness (+20 % de degats subis) pendant 5 secondes ; le porteur qui y passe gagne Force I pendant 5 secondes. "
                    + "Un nouveau clic l'arrete : le Flux restant est garde.", Material.INK_SAC, 0);
        }
        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) { return toggleShadow(p, stance, name()); }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) { M m = peek(p); return m != null && m.shadow ? "<dark_purple>Ombre <white>" + fluxText(m) : null; }
        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) { M m = peek(p); return m != null && m.shadow && m.stance == stance ? (int) Math.ceil(m.flux) : 0; }
    }

    // ----------------------------------------------------- Stance Nihilite

    static final class PlaiesSansFin extends StancePassive {
        PlaiesSansFin() {
            super(Stance.NIHILITE, "mikasa_plaies", "Plaies Sans Fin", "Stance Nihilite. Chaque coup pose 1 Plaie sur la cible, jusqu'a 10 par adversaire. Chaque Plaie lui fait perdre un quart de coeur toutes les 2 secondes, "
                    + "et ce saignement soigne Mikasa d'autant. Apres 4 secondes sans frapper la cible, elle perd 1 Plaie par seconde. "
                    + "2 Plaies : Brittleness I. 4 Plaies : Brittleness II et Lenteur I. 6 Plaies : Brittleness III et Lenteur II. 8 Plaies : Faiblesse I en plus. "
                    + "10 Plaies : les pommes dorees ne regenerent plus la cible.");
        }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            M m = peek(p);
            if (m == null || m.stance != Stance.NIHILITE || m.lastTarget == null) return null;
            int n = m.plaiesOn(m.lastTarget);
            return n <= 0 ? null : "<dark_red>Plaies <white>" + n + "/" + MikasaMath.MAX_PLAIES;
        }
    }

    static final class DernierSerment extends StanceActive {
        DernierSerment() {
            super(Stance.NIHILITE, "mikasa_dernier_serment", "Dernier Serment", "Stance Nihilite. Pendant 8 secondes, Mikasa frappe plus vite et resiste mieux, adversaire par adversaire, selon les Plaies de chacun : "
                    + "0 ou 1 Plaie, +10 % ; 2 Plaies, +20 % et Resistance I ; 4 Plaies, +30 % et Resistance I ; 6 Plaies, +45 % et Resistance II ; "
                    + "8 Plaies, +55 % et Resistance II ; 10 Plaies, +70 % et Resistance III. Les degats qui ne viennent d'aucun adversaire ne sont pas reduits.", Material.NETHERITE_SCRAP, 30);
        }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (!here(p)) return false;
            of(p).activeUntil = System.currentTimeMillis() + SERMENT_SECONDS * 1000L;
            showFor(p, SERMENT_SECONDS * 20);
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.1, 0), 30, 0.4, 0.6, 0.4, 0, BLOOD);
            return true;
        }
        /** La Resistance se calcule coup par coup, selon les Plaies de celui qui frappe. */
        @Override public void onDamaged(Player victim, EntityDamageEvent e, AbilityState st) {
            M m = peek(victim);
            if (m == null || m.stance != Stance.NIHILITE || !m.activeOn() || !(e instanceof EntityDamageByEntityEvent by)) return;
            Entity from = by.getDamager();
            if (from instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) from = shooter;
            int level = MikasaMath.sermentResistance(m.plaiesOn(key(from)));
            if (level > 0) e.setDamage(e.getDamage() * (1.0 - 0.2 * level));
        }
        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) { return left(p, stance); }
    }

    static final class OmbreSansEcharpe extends StanceActive implements CustomUse {
        OmbreSansEcharpe() {
            super(Stance.NIHILITE, "mikasa_ombre_sans_echarpe", "Ombre Sans Echarpe", "Stance Nihilite. L'ombre colle a Mikasa et s'etale au sol a 3 blocs autour d'elle : elle a Speed II et peut frapper. "
                    + "Un ennemi dans l'ombre prend 1 Plaie toutes les 2 secondes, et ses Plaies ne se referment pas tant qu'il y reste. "
                    + "Flux : 0,5 seconde par coup porte et 1 seconde par coeur que le saignement lui rend, sans plafond ; pas de recharge pendant l'ombre. "
                    + "Un nouveau clic l'arrete : le Flux restant est garde.", Material.COAL, 0);
        }
        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) { return toggleShadow(p, stance, name()); }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) { M m = peek(p); return m != null && m.shadow ? "<dark_purple>Ombre <white>" + fluxText(m) : null; }
        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) { M m = peek(p); return m != null && m.shadow && m.stance == stance ? (int) Math.ceil(m.flux) : 0; }
    }

    // ----------------------------------------------------------------- ultime

    /** L'ultime, le meme dans les trois stances : pendant 15 secondes, tout ce qu'elle accumule compte double. */
    static final class EgaleDeCentSoldats extends UltimateAbility {
        EgaleDeCentSoldats() {
            super("mikasa_egale", "L'Egale de Cent Soldats", "Pendant 15 secondes, tout ce que Mikasa accumule compte double : les coups de Mille Entailles, le Flux, "
                    + "les coeurs encaisses pour sa Resistance, les Plaies. Changer de stance pendant l'ultime remet tout a zero comme d'habitude, mais l'ultime continue.", Material.RED_WOOL);
        }
        @Override public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            of(p).ultUntil = System.currentTimeMillis() + ULT_SECONDS * 1000L;
            showFor(p, ULT_SECONDS * 20);
            crossSlash(p, cf);
            return true;
        }
    }

    private static final Particle.DustOptions SLASH = new Particle.DustOptions(Color.fromRGB(215, 30, 40), 1.5f);

    /** Le lancement de l'ultime : les deux lames croisees au-dessus de sa tete, puis rabattues en croix devant elle. */
    static void crossSlash(Player p, CfPlayer cf) { crossSlash(p, cf, "mikasa", SLASH); }

    /** Le meme coup en croix pour un autre personnage de SNK (Livai, a l'activation de son ultime), dans sa couleur. */
    static void crossSlash(Player p, CfPlayer cf, String skin, Particle.DustOptions tint) {
        ItemStack blade = cf.character().createWeapon();
        com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, skin, blade, "debout");
        if (pu != null) {
            pu.second(blade);
            pu.pose("mikasa_croix_arme", 3);
            pu.endAfter(13, 3);
        }
        org.bukkit.Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
            if (!p.isOnline() || p.isDead()) return;
            if (pu != null && com.kiokouwhite.crossfight.util.Puppet.of(p) == pu) pu.pose("mikasa_croix", 2);
            World w = p.getWorld();
            // La croix : deux sillons rouges qui se coupent, a un bloc et demi devant elle.
            Vector flat = p.getLocation().getDirection().setY(0);
            if (flat.lengthSquared() < 1e-4) flat = new Vector(0, 0, 1);
            flat.normalize();
            Vector right = new Vector(-flat.getZ(), 0, flat.getX());
            Location c = p.getLocation().add(0, 1.2, 0).add(flat.clone().multiply(1.5));
            for (int k = -6; k <= 6; k++) {
                double f = k / 6.0 * 1.1;
                w.spawnParticle(Particle.DUST, c.clone().add(right.clone().multiply(f)).add(0, f, 0), 1, 0, 0, 0, 0, tint);
                w.spawnParticle(Particle.DUST, c.clone().add(right.clone().multiply(f)).add(0, -f, 0), 1, 0, 0, 0, 0, tint);
            }
            w.spawnParticle(Particle.SWEEP_ATTACK, c, 2, 0.3, 0.3, 0.3, 0);
            // Le coup en croix est dans le bruitage de l'ultime (Mikasa, Livai).
            if (!SNK.reworked()) {
                w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.8f);
                w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.3f);
            }
        }, 4L);
    }
}
