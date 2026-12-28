package com.kiokouwhite.crossfight.character.snk;

import com.kiokouwhite.crossfight.ability.Ability;
import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.AbilityType;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.CustomUse;
import com.kiokouwhite.crossfight.ability.PassiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.listener.DamageListener;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.MannequinPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Puppet;
import com.kiokouwhite.crossfight.util.Sounds;
import com.kiokouwhite.crossfight.util.Weapons;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Armin Arlert - Path of Harmony. Un soutien pur : il a perdu le Titan Colossal en arrivant dans le monde de
 * Crossfight, surcharge par le Flux. Tout ce qu'il donne a ses allies fait monter sa jauge, le Flux Residuel ;
 * pleine, c'est la Surcharge : il se bat lui-meme un moment, et ne peut plus rien donner.
 */
public final class Armin extends Character implements Listener {

    static final Particle.DustOptions BLUE = new Particle.DustOptions(Color.fromRGB(90, 160, 255), 1.1f);

    /** Les trois niveaux des deux dons (Strategie des Murs, Second Souffle du Bataillon). */
    static final String[] LEVELS = {"I", "II", "III"};
    /** Ce que chaque niveau fait monter le Flux Residuel. */
    static final double[] COST = {15, 30, 45};
    /** Ce que Les Deux Ailes font monter le Flux Residuel. */
    static final double WINGS_COST = 10;
    /** La portee des deux dons, en blocs. */
    static final double RANGE = 100;
    /** L'ecart le plus grand, en degres, entre le viseur d'Armin et l'allie qu'il designe. */
    static final double AIM_DEGREES = 30;
    /** Les secondes pendant lesquelles un allie soutenu fait baisser la jauge en frappant. */
    static final long LINK_MILLIS = 10_000L;
    /** Les points de degats (2 = 1 coeur) qu'un allie soutenu doit infliger pour retirer 1 de jauge. */
    static final double LINK_DAMAGE = 4.0;
    static final int SURCHARGE_SECONDS = 15;
    static final double STEAM_RADIUS = 3.0;
    /** Les degats de la vapeur par seconde (1 = un demi-coeur). */
    static final double STEAM_DAMAGE = 1.0;
    /** La duree d'une Strategie des Murs sur un allie, en secondes. */
    static final int MURS_SECONDS = 20;

    private static FluxResiduel flux;
    /** Les objets qu'Armin tient pour voir ses allies en surbrillance. */
    static final Set<String> AIMING = Set.of("armin_strategie", "armin_souffle", "armin_regroupement", "armin_ult");

    public Armin() {
        super("armin", "Armin Arlert", Voie.HARMONIE, Material.IRON_SWORD);
        flux = new FluxResiduel();
        addAbility(new StyleSoutien());
        addAbility(new StrategieDesMurs());
        addAbility(new SecondSouffle());
        addAbility(new DeuxAiles());
        addAbility(flux);
        setUltimate(new ReveAuDelaDesMurs());
    }

    @Override
    public ItemStack createWeapon() {
        return Weapons.melee(Material.IRON_SWORD, 8.5, "<gold><bold>Lames (Style Soutien)", List.of("<gray>Equipement tridimensionnel d'Armin."));
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Flux Residuel : chaque soutien fait monter la jauge ; pleine, Surcharge (Force, Speed, vapeur, plus de dons 15 s)",
                "<white>Strategie des Murs I, II, III : Speed, puis Force, puis Resistance a l'allie qu'il vise, 20 s",
                "<white>Second Souffle du Bataillon I, II, III : -25 %, -50 % ou -100 % sur les temps de chargement d'un allie",
                "<white>Les Deux Ailes : se teleporte sur un allie, ou le teleporte sur lui",
                "<light_purple>Ultime : remplit l'ultime d'un allie, ou la moitie de celui de ses deux allies");
    }

    /** L'equipement tridimensionnel d'Armin : il n'ajoute rien au grappin, il allege ce que coute le soutien d'un allie en danger. */
    static final class StyleSoutien extends SNK.OdmGear {
        StyleSoutien() { super(SNK.Style.SOUTIEN, "Style Soutien : soutenir un allie sous 5 coeurs fait monter le Flux Residuel moitie moins."); }
    }

    // ------------------------------------------------------------ Flux Residuel

    static AbilityState fluxState(Player p) { return SNK.plugin().abilities().state(p, flux); }
    static double fluxOf(Player p) { return fluxState(p).get("flux", 0.0); }
    static boolean overloaded(Player p) { return System.currentTimeMillis() < fluxState(p).get("surchargeUntil", 0L); }
    static int overloadLeft(Player p) {
        return (int) Math.ceil(Math.max(0, fluxState(p).get("surchargeUntil", 0L) - System.currentTimeMillis()) / 1000.0);
    }

    /** Les trois actifs sont bloques pendant la Surcharge : vrai (et le dit a Armin) s'il ne peut rien donner. */
    static boolean blocked(Player p) {
        if (!overloaded(p)) return false;
        Msg.actionBar(p, "<red>Surcharge : plus de soutien pendant " + overloadLeft(p) + "s");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
        return true;
    }

    /**
     * Armin vient de soutenir {@code ally} : la jauge monte de {@code cost} (moitie moins pour un allie sous 5 coeurs,
     * le Style Soutien), l'allie la fera baisser en frappant pendant 10 s, et une jauge pleine declenche la Surcharge.
     */
    static void pay(Player p, LivingEntity ally, double cost) {
        if (ally != null && ally.getHealth() < 10.0) cost /= 2;
        AbilityState st = fluxState(p);
        double now = Math.min(100.0, st.get("flux", 0.0) + cost);
        st.set("flux", now);
        if (ally != null) LINKS.computeIfAbsent(ally.getUniqueId(), u -> new HashMap<>()).put(p.getUniqueId(), System.currentTimeMillis() + LINK_MILLIS);
        flux.show(p, st);
        if (now >= 100.0) flux.overload(p, st);
    }

    /** Allie soutenu -> (Armin -> jusqu'a quand ses coups font baisser le Flux Residuel de cet Armin). */
    private static final Map<UUID, Map<UUID, Long>> LINKS = new HashMap<>();

    /** Un allie qu'Armin vient de soutenir fait baisser sa jauge : -1 tous les 2 coeurs qu'il inflige, pendant 10 s. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAllyDamage(EntityDamageByEntityEvent e) {
        if (LINKS.isEmpty() || !SNK.plugin().game().isRunning()) return;
        Player attacker = DamageListener.attackerOf(e.getDamager());
        if (attacker == null || !(e.getEntity() instanceof LivingEntity victim) || !Effects.isEnemy(attacker, victim)) return;
        Map<UUID, Long> to = LINKS.get(attacker.getUniqueId());
        if (to == null) return;
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Long>> it = to.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> en = it.next();
            Player armin = MannequinPlayer.getPlayer(en.getKey());
            if (en.getValue() < now || armin == null) { it.remove(); continue; }
            if (overloaded(armin)) continue;
            AbilityState st = fluxState(armin);
            double dealt = st.get("dealt", 0.0) + e.getFinalDamage();
            int points = (int) (dealt / LINK_DAMAGE);
            st.set("dealt", dealt - points * LINK_DAMAGE);
            if (points > 0) { st.set("flux", Math.max(0.0, st.get("flux", 0.0) - points)); flux.show(armin, st); }
        }
        if (to.isEmpty()) LINKS.remove(attacker.getUniqueId());
    }

    /**
     * La jauge d'Armin, de 0 a 100 : elle monte a chaque soutien et redescend de 1 par seconde. Pleine, c'est la
     * Surcharge : pendant 15 s, Force, Speed et une vapeur brulante autour de lui ; ses trois actifs sont bloques (les
     * bonus deja donnes restent), puis la jauge repart de zero.
     */
    static final class FluxResiduel extends PassiveAbility {
        private final Map<UUID, BossBar> bars = new HashMap<>();
        private final Map<UUID, BukkitRunnable> glows = new HashMap<>();

        FluxResiduel() {
            super("armin_flux", "Flux Residuel",
                    "Chaque soutien d'Armin fait monter sa jauge (0 a 100), qui redescend de 1 par seconde. Un allie qu'il vient de soutenir "
                            + "la fait baisser pendant 10 secondes : -1 tous les 2 coeurs infliges. Pleine, c'est la Surcharge : pendant 15 secondes, "
                            + "Armin gagne Force, Speed et une vapeur brulante (un demi-coeur par seconde aux adversaires a 3 blocs), mais ne peut plus "
                            + "utiliser ses trois actifs. Les bonus en cours restent. Ensuite la jauge repart de zero.");
        }

        @Override public void onEquip(Player p, CfPlayer cf) {
            AbilityState st = fluxState(p);
            st.set("flux", 0.0);
            st.set("dealt", 0.0);
            st.remove("surchargeUntil");
            show(p, st);
            if (MannequinPlayer.isProxy(p)) return;
            BukkitRunnable old = glows.remove(p.getUniqueId());
            if (old != null) old.cancel();
            Highlight h = new Highlight(p);
            glows.put(p.getUniqueId(), h);
            h.runTaskTimer(SNK.plugin(), 10L, 2L);
        }

        @Override public void onUnequip(Player p, CfPlayer cf) {
            AbilityState st = fluxState(p);
            st.set("flux", 0.0);
            st.remove("surchargeUntil");
            Boosts.remove(p, "armin_surcharge");
            active(p, false);
            BossBar bar = bars.remove(p.getUniqueId());
            if (bar != null) p.hideBossBar(bar);
            BukkitRunnable h = glows.remove(p.getUniqueId());
            if (h != null) h.cancel();
        }

        @Override public void tick(Player p, CfPlayer cf, AbilityState st) {
            long until = st.get("surchargeUntil", 0L);
            if (until > 0) {
                if (System.currentTimeMillis() >= until) end(p, st);
            } else {
                st.set("flux", Math.max(0.0, st.get("flux", 0.0) - 1.0));
            }
            show(p, st);
        }

        /** La barre du Flux Residuel, en haut de l'ecran : bleue, jaune pres de la Surcharge, rouge pendant. */
        void show(Player p, AbilityState st) {
            if (MannequinPlayer.isProxy(p)) return;
            double v = st.get("flux", 0.0);
            boolean over = overloaded(p);
            net.kyori.adventure.text.Component title = Msg.mm(over
                    ? "<red><bold>Surcharge</bold> <white>" + overloadLeft(p) + "s"
                    : (v >= 70 ? "<yellow>" : "<aqua>") + name() + " <dark_gray>" + (int) v + "/100");
            BossBar.Color color = over ? BossBar.Color.RED : v >= 70 ? BossBar.Color.YELLOW : BossBar.Color.BLUE;
            float progress = (float) Math.max(0.0, Math.min(1.0, v / 100.0));
            BossBar bar = bars.get(p.getUniqueId());
            if (bar == null) {
                bar = BossBar.bossBar(title, progress, color, BossBar.Overlay.NOTCHED_10);
                bars.put(p.getUniqueId(), bar);
                p.showBossBar(bar);
            } else {
                bar.name(title);
                bar.progress(progress);
                bar.color(color);
            }
        }

        /** La jauge est pleine : la Surcharge commence. */
        void overload(Player p, AbilityState st) {
            if (st.get("surchargeUntil", 0L) > 0) return;
            st.set("flux", 100.0);
            st.set("surchargeUntil", System.currentTimeMillis() + SURCHARGE_SECONDS * 1000L);
            Boosts.set(p, "armin_surcharge", new Boosts.Boost(1, 1, 0, 0));
            active(p, true);
            signal(p);
            show(p, st);
            Msg.send(p, "<gold>Surcharge ! <white>Force, Speed et vapeur brulante pendant " + SURCHARGE_SECONDS + "s ; plus de soutien.");
            World w = p.getWorld();
            w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 1, 0), 60, 0.4, 0.6, 0.4, 0.12);
            SNK.hear(p, "ability.armin_flux", Sound.BLOCK_FIRE_EXTINGUISH, 1f, 0.7f);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t += 4;
                    if (!p.isOnline() || p.isDead() || !overloaded(p)) { cancel(); return; }
                    Location c = p.getLocation();
                    c.getWorld().spawnParticle(Particle.CLOUD, c.clone().add(0, 0.9, 0), 6, STEAM_RADIUS * 0.4, 0.5, STEAM_RADIUS * 0.4, 0.01);
                    if (t % 20 != 0) return;
                    for (LivingEntity enemy : Effects.enemiesWithin(p, STEAM_RADIUS)) Effects.sting(enemy, STEAM_DAMAGE, p);
                }
            }.runTaskTimer(SNK.plugin(), 4L, 4L);
        }

        /** Fin de la Surcharge : la jauge repart de zero, Armin peut de nouveau soutenir. */
        void end(Player p, AbilityState st) {
            st.remove("surchargeUntil");
            st.set("flux", 0.0);
            st.set("dealt", 0.0);
            Boosts.remove(p, "armin_surcharge");
            active(p, false);
            Msg.actionBar(p, "<aqua>Fin de la Surcharge : le Flux Residuel repart de zero.");
        }
    }

    // ------------------------------------------------------------------- visee

    /** Les allies qu'Armin peut designer : ceux de son equipe dans son monde, et les mannequins allies du mode test. */
    static List<LivingEntity> candidates(Player p, double range) {
        Set<LivingEntity> out = new LinkedHashSet<>();
        for (Player a : SNK.allies(p)) if (a.getWorld().equals(p.getWorld())) out.add(a);
        out.addAll(Effects.alliesWithin(p, Math.min(range, RANGE)));
        List<LivingEntity> list = new ArrayList<>();
        for (LivingEntity a : out) if (!a.isDead() && a.getLocation().distance(p.getLocation()) <= range) list.add(a);
        return list;
    }

    /** L'allie le plus proche du viseur d'Armin, murs compris ; null si aucun n'est dans son regard. */
    static LivingEntity aimed(Player p, double range) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        LivingEntity best = null;
        double bestAngle = Math.toRadians(AIM_DEGREES);
        for (LivingEntity a : candidates(p, range)) {
            Vector to = a.getLocation().add(0, a.getHeight() / 2, 0).toVector().subtract(eye.toVector());
            if (to.lengthSquared() < 0.01) return a;
            double angle = dir.angle(to);
            if (angle < bestAngle) { bestAngle = angle; best = a; }
        }
        return best;
    }

    /** L'allie vise, ou un refus dit a Armin. */
    static LivingEntity target(Player p, double range) {
        LivingEntity ally = aimed(p, range);
        if (ally == null) {
            Msg.actionBar(p, candidates(p, range).isEmpty() ? "<red>Aucun allie a portee." : "<red>Vise un allie.");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
        }
        return ally;
    }

    static String nameOf(LivingEntity e) { return e instanceof Player pl ? pl.getName() : "ton allie"; }

    /**
     * La surbrillance des allies : tant qu'Armin tient l'un de ses actifs ou son ultime, chaque allie est pris dans un
     * cadre lumineux que lui seul voit, a travers les murs. Celui qu'il designerait en cliquant est en or.
     */
    static final class Highlight extends BukkitRunnable {
        static final Color IDLE = Color.fromRGB(90, 160, 255), AIMED = Color.fromRGB(255, 208, 74);
        final Player p;
        final Map<UUID, BlockDisplay> frames = new HashMap<>();
        Highlight(Player p) { this.p = p; }

        @Override public synchronized void cancel() { clear(); super.cancel(); }

        void clear() {
            for (BlockDisplay d : frames.values()) d.remove();
            frames.clear();
        }

        @Override public void run() {
            if (!p.isOnline()) { cancel(); return; }
            String held = Items.tag(p.getInventory().getItemInMainHand(), AbilityEngine.ABILITY_KEY);
            if (p.isDead() || held == null || !AIMING.contains(held) || !SNK.plugin().game().isRunning()) { clear(); return; }
            double range = held.equals("armin_strategie") || held.equals("armin_souffle") ? RANGE : Double.MAX_VALUE;
            List<LivingEntity> allies = candidates(p, range);
            LivingEntity aim = aimed(p, range);
            Set<UUID> seen = new java.util.HashSet<>();
            for (LivingEntity a : allies) {
                seen.add(a.getUniqueId());
                Location at = a.getLocation().add(-0.35, 0, -0.35);
                at.setYaw(0); at.setPitch(0);
                BlockDisplay d = frames.get(a.getUniqueId());
                if (d == null || !d.isValid() || !d.getWorld().equals(at.getWorld())) {
                    if (d != null) d.remove();
                    float h = (float) a.getHeight() + 0.1f;
                    d = at.getWorld().spawn(at, BlockDisplay.class, n -> {
                        n.setVisibleByDefault(false);
                        n.setPersistent(false);
                        n.setBlock(Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
                        n.setTransformation(new Transformation(new Vector3f(0, 0, 0), new Quaternionf(), new Vector3f(0.7f, h, 0.7f), new Quaternionf()));
                        n.setGlowing(true);
                        n.setViewRange(8f);
                        n.setTeleportDuration(2);
                    });
                    p.showEntity(SNK.plugin(), d);
                    frames.put(a.getUniqueId(), d);
                } else {
                    d.teleport(at);
                }
                d.setGlowColorOverride(a == aim ? AIMED : IDLE);
            }
            for (Iterator<Map.Entry<UUID, BlockDisplay>> it = frames.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, BlockDisplay> en = it.next();
                if (!seen.contains(en.getKey())) { en.getValue().remove(); it.remove(); }
            }
        }
    }

    // ---------------------------------------------------------------- les dons

    /** Speed en bleu clair, Force en rouge, Resistance en gris acier : dans l'ordre ou les niveaux les ajoutent. */
    static final Particle.DustOptions[] TINT = {
            new Particle.DustOptions(Color.fromRGB(110, 215, 255), 1.1f),
            new Particle.DustOptions(Color.fromRGB(225, 45, 45), 1.1f),
            new Particle.DustOptions(Color.fromRGB(165, 175, 190), 1.1f)};
    /** Les icones du pack complet pour ces trois effets. */
    static final String[] MODELS = {"bonus_speed", "bonus_force", "bonus_resistance"};
    /** Ticks que mettent les particules a aller de la main d'Armin a son allie. */
    static final int TRAVEL = 8;

    /** L'icone d'un effet, en affichage toujours tourne vers celui qui regarde ; null sans le pack complet. */
    static ItemDisplay effectIcon(Location at, int effect, float size) {
        if (!Sounds.has("icone." + MODELS[effect])) return null;
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey(Sounds.NS, "icone/" + MODELS[effect]));
        it.setItemMeta(meta);
        Location l = at.clone();
        l.setYaw(0); l.setPitch(0);
        ItemDisplay d = com.kiokouwhite.crossfight.util.Fx.show(l, it, size, true);
        d.setTeleportDuration(2);
        return d;
    }

    static void move(ItemDisplay d, Location to) {
        if (d == null || !d.isValid()) return;
        Location l = to.clone();
        l.setYaw(0); l.setPitch(0);
        d.teleport(l);
    }

    static void drop(ItemDisplay... ds) { for (var d : ds) if (d != null) d.remove(); }

    /**
     * Armin jette son bras vers {@code to} ; des particules a la couleur de {@code dust} quittent sa main et y vont,
     * avec l'icone de {@code effect} (-1 : aucune), puis {@code arrived}.
     */
    static void send(Player p, Location to, Particle.DustOptions dust, int effect, Runnable arrived) {
        Vector toward = to.toVector().subtract(p.getLocation().toVector());
        Puppet pu = Puppet.show(p, "armin", null, "debout");
        if (pu != null) {
            if (toward.clone().setY(0).lengthSquared() > 1e-4) pu.face(p.getLocation().setDirection(toward).getYaw());
            pu.pose("arlo_bras_arme", 2);
            pu.endAfter(TRAVEL + 8, 3);
        }
        World w = p.getWorld();
        new BukkitRunnable() {
            int t = 0;
            Location from;
            ItemDisplay icon;
            @Override public synchronized void cancel() { drop(icon); super.cancel(); }
            @Override public void run() {
                t++;
                if (!p.isOnline() || p.isDead()) { cancel(); return; }
                if (t == 3) {
                    if (pu != null && Puppet.of(p) == pu) pu.pose("arlo_bras_jete", 2);
                    from = pu != null && Puppet.of(p) == pu ? pu.hand() : p.getEyeLocation().add(0, -0.3, 0);
                    if (!SNK.reworked()) w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_SHOOT, 0.7f, 1.7f);
                    if (effect >= 0) icon = effectIcon(from, effect, 0.55f);
                }
                if (t < 3) return;
                // Un paquet de particules qui avance de la main vers l'allie, avec une trainee derriere lui.
                double f = (t - 2) / (double) TRAVEL;
                for (int k = 0; k < 4; k++) {
                    double g = Math.max(0, f - k * 0.05);
                    Location at = from.clone().add(to.toVector().subtract(from.toVector()).multiply(g));
                    w.spawnParticle(Particle.DUST, at, k == 0 ? 6 : 2, 0.12, 0.12, 0.12, 0, dust);
                    if (k == 0) move(icon, at);
                }
                if (f >= 1) { cancel(); if (arrived != null) arrived.run(); }
            }
        }.runTaskTimer(SNK.plugin(), 0L, 1L);
    }

    /**
     * Ce que les deux dons ont en commun : accroupi + clic droit change le niveau (chacun a le sien), clic droit donne
     * a l'allie vise. Ni temps de chargement ni menu : c'est le Flux Residuel qui limite.
     */
    abstract static class Don extends ActiveAbility implements CustomUse {
        Don(String id, String name, String description, Material icon) { super(id, name, description, icon, 0); }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }

        @Override protected List<String> extraLore() {
            return List.of("", "<yellow>Clic droit : donner a l'allie que tu vises", "<yellow>Accroupi + clic droit : changer de niveau",
                    "<yellow>Flux Residuel : <white>+15 / +30 / +45");
        }

        @Override public int itemWait(Player p, CfPlayer cf, AbilityState st) { return overloadLeft(p); }

        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            return (overloaded(p) ? "<gray>" : "<yellow>") + name() + " <white>" + LEVELS[st.mode()];
        }

        /** Le son de la capacite ne part que si le don est parti. */
        @Override public String useSoundKey(Player p, AbilityState st) {
            boolean given = st.get("given", false);
            st.set("given", false);
            return given ? null : "";
        }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            if (sneaking) {
                st.setMode((st.mode() + 1) % LEVELS.length);
                Msg.actionBar(p, "<yellow>" + name() + " : <white>niveau " + LEVELS[st.mode()]);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
                return true;
            }
            if (blocked(p)) return true;
            LivingEntity ally = target(p, RANGE);
            if (ally == null) return true;
            int level = st.mode();
            give(p, ally, level);
            st.set("given", true);
            pay(p, ally, COST[level]);
            return true;
        }

        abstract void give(Player p, LivingEntity ally, int level);
    }

    /** Strategie des Murs : Speed (I), Speed et Force (II), Speed, Force et Resistance (III) pour l'allie vise, 20 s. */
    static final class StrategieDesMurs extends Don {
        /** Allie -> la fin de la Strategie qu'il porte (un nouveau don remplace l'ancien). */
        private static final Map<UUID, Long> UNTIL = new HashMap<>();

        StrategieDesMurs() {
            super("armin_strategie", "Strategie des Murs",
                    "Clic droit sur un allie (100 blocs) : il gagne Speed (niveau I), Speed et Force (niveau II) ou Speed, Force et Resistance "
                            + "(niveau III) pendant 20 secondes. Un nouveau don remplace l'ancien. Accroupi + clic droit change le niveau.",
                    Material.MAP);
        }

        @Override void give(Player p, LivingEntity ally, int level) {
            long until = System.currentTimeMillis() + MURS_SECONDS * 1000L;
            UUID id = ally.getUniqueId();
            UNTIL.put(id, until);
            Boosts.set(ally, "armin_strategie", new Boosts.Boost(level >= 1 ? 1 : 0, 1, level >= 2 ? 1 : 0, 0));
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                if (!Long.valueOf(until).equals(UNTIL.get(id))) return;
                UNTIL.remove(id);
                Boosts.remove(ally, "armin_strategie");
            }, MURS_SECONDS * 20L);
            send(p, ally.getLocation().add(0, 1.1, 0), TINT[level], level, () -> {
                if (ally.isDead() || !ally.isValid()) return;
                for (int k = 0; k <= level; k++) ally.getWorld().spawnParticle(Particle.DUST, ally.getLocation().add(0, 1, 0), 12, 0.4, 0.6, 0.4, 0, TINT[k]);
                if (ally instanceof Player pl) SNK.hear(pl, "ability.armin_strategie_recu", Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
                aura(ally, level, until);
            });
            if (ally instanceof Player pl) Msg.send(pl, "<blue>Strategie des Murs " + LEVELS[level] + " d'Armin : <white>" + effects(level) + "</white> pendant " + MURS_SECONDS + "s.");
            Msg.actionBar(p, "<blue>Strategie des Murs " + LEVELS[level] + " : " + effects(level) + " pour " + nameOf(ally));
        }

        static String effects(int level) { return level == 0 ? "Speed" : level == 1 ? "Speed et Force" : "Speed, Force et Resistance"; }

        /** Tant que l'allie garde le don, une particule par effet tourne autour de lui, avec l'icone du dernier : ses adversaires voient ce qu'il porte. */
        static void aura(LivingEntity ally, int level, long until) {
            UUID id = ally.getUniqueId();
            new BukkitRunnable() {
                int t = 0;
                ItemDisplay[] icons;
                @Override public synchronized void cancel() { if (icons != null) drop(icons); super.cancel(); }
                @Override public void run() {
                    t += 2;
                    if (!ally.isValid() || !Long.valueOf(until).equals(UNTIL.get(id))) { cancel(); return; }
                    if (ally.isDead()) return;
                    if (icons == null) {
                        icons = new ItemDisplay[] {effectIcon(ally.getLocation().add(0, 1, 0), level, 0.45f), effectIcon(ally.getLocation().add(0, 1, 0), level, 0.45f)};
                        // Lui-meme ne les voit pas : elles lui passeraient devant les yeux.
                        if (ally instanceof Player pl && !MannequinPlayer.isProxy(pl)) for (ItemDisplay d : icons) if (d != null) pl.hideEntity(SNK.plugin(), d);
                    }
                    Location c = ally.getLocation();
                    for (int k = 0; k <= level; k++) {
                        double a = t * 0.22 + k * 2.1, y = 0.35 + 0.55 * k;
                        c.getWorld().spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * 0.62, y, Math.sin(a) * 0.62), 1, 0, 0, 0, 0, TINT[k]);
                    }
                    for (int k = 0; k < 2; k++) {
                        double a = t * 0.22 + k * Math.PI + Math.PI / 2;
                        move(icons[k], c.clone().add(Math.cos(a) * 0.85, 1.1, Math.sin(a) * 0.85));
                    }
                }
            }.runTaskTimer(SNK.plugin(), 2L, 2L);
        }
    }

    /** Second Souffle du Bataillon : les temps de chargement en cours de l'allie vise baissent de 25 %, 50 % ou 100 %. */
    static final class SecondSouffle extends Don {
        static final double[] CUT = {0.25, 0.50, 1.0};

        SecondSouffle() {
            super("armin_souffle", "Second Souffle du Bataillon",
                    "Clic droit sur un allie (100 blocs) : ses temps de chargement en cours baissent de 25 % (niveau I), 50 % (niveau II) "
                            + "ou 100 % (niveau III). Sans effet sur son ultime. Accroupi + clic droit change le niveau.",
                    Material.FEATHER);
        }

        @Override void give(Player p, LivingEntity ally, int level) {
            if (ally instanceof Player pl && !MannequinPlayer.isProxy(pl)) {
                for (Ability a : SNK.plugin().abilities().abilitiesOf(pl)) {
                    if (a.type() == AbilityType.ULTIMATE) continue;
                    SNK.plugin().abilities().state(pl, a).reduceTimers(CUT[level]);
                }
                if (SNK.plugin().cooldownIcons() != null) SNK.plugin().cooldownIcons().refresh(pl);
                Msg.send(pl, "<blue>Second Souffle du Bataillon " + LEVELS[level] + " d'Armin : <white>-" + (int) (CUT[level] * 100) + " %</white> sur tes temps de chargement en cours.");
            }
            send(p, ally.getLocation().add(0, 1.1, 0), SNK.GAS, -1, () -> {
                if (ally.isDead() || !ally.isValid()) return;
                ally.getWorld().spawnParticle(Particle.DUST, ally.getLocation().add(0, 1, 0), 24, 0.4, 0.6, 0.4, 0, SNK.GAS);
                ally.getWorld().spawnParticle(Particle.CLOUD, ally.getLocation().add(0, 0.2, 0), 10, 0.3, 0.1, 0.3, 0.03);
                if (ally instanceof Player pl) SNK.hear(pl, "ability.armin_souffle_recu", Sound.ENTITY_BREEZE_INHALE, 0.8f, 1.3f);
            });
            Msg.actionBar(p, "<blue>Second Souffle du Bataillon " + LEVELS[level] + " : -" + (int) (CUT[level] * 100) + " % pour " + nameOf(ally));
        }
    }

    // ----------------------------------------------------------- Les Deux Ailes

    /** Les Deux Ailes : une forme pour rejoindre l'allie vise, une forme pour le rappeler a ses cotes. */
    static final class DeuxAiles extends ActiveAbility implements CustomUse {
        static final String[] FORMS = {"Rejoindre", "Rappeler"};

        DeuxAiles() {
            super("armin_regroupement", "Les Deux Ailes",
                    "Clic droit sur un allie : Armin se teleporte pres de lui (forme Rejoindre) ou le teleporte a cote de lui (forme Rappeler). "
                            + "Accroupi + clic droit change de forme. Tant qu'il tient l'un de ses actifs, ses allies sont en surbrillance a travers les murs.",
                    Material.RECOVERY_COMPASS, 0);
        }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }

        @Override protected List<String> extraLore() {
            return List.of("", "<yellow>Clic droit : l'allie que tu vises", "<yellow>Accroupi + clic droit : changer de forme", "<yellow>Flux Residuel : <white>+10");
        }

        @Override public int itemWait(Player p, CfPlayer cf, AbilityState st) { return overloadLeft(p); }

        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            return (overloaded(p) ? "<gray>" : "<yellow>") + name() + " <white>[" + FORMS[st.mode()] + "]";
        }

        @Override public String useSoundKey(Player p, AbilityState st) {
            boolean done = st.get("given", false);
            st.set("given", false);
            return done ? null : "";
        }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            if (sneaking) {
                st.setMode((st.mode() + 1) % FORMS.length);
                Msg.actionBar(p, "<yellow>" + name() + " : <white>" + FORMS[st.mode()]);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
                return true;
            }
            if (blocked(p)) return true;
            LivingEntity ally = target(p, Double.MAX_VALUE);
            if (ally == null) return true;
            raiseFist(p);
            boolean join = st.mode() == 0;
            LivingEntity mover = join ? p : ally, anchor = join ? ally : p;
            Location to = beside(anchor);
            World w = mover.getWorld();
            w.spawnParticle(Particle.DUST, mover.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0, BLUE);
            mover.teleport(to);
            w.spawnParticle(Particle.DUST, to.clone().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0, BLUE);
            if (!SNK.reworked()) w.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.2f);
            if (ally instanceof Player pl) Msg.send(pl, join ? "<blue>Armin te rejoint." : "<blue>Armin te rappelle pres de lui.");
            Msg.actionBar(p, join ? "<blue>Les Deux Ailes : tu rejoins " + nameOf(ally) + "." : "<blue>Les Deux Ailes : " + nameOf(ally) + " te rejoint.");
            st.set("given", true);
            pay(p, ally, WINGS_COST);
            return true;
        }

        /** Une place libre a un bloc et demi de {@code anchor}, tournee comme lui ; a defaut, sa place meme. */
        static Location beside(LivingEntity anchor) {
            Location base = anchor.getLocation();
            for (int i = 0; i < 6; i++) {
                double ang = Math.toRadians(base.getYaw() + 90) + i * Math.PI / 3;
                Location to = base.clone().add(Math.cos(ang) * 1.5, 0, Math.sin(ang) * 1.5);
                if (to.getBlock().isPassable() && to.clone().add(0, 1, 0).getBlock().isPassable()) return to;
            }
            return base.clone();
        }

        /** Le signal des Deux Ailes : Armin leve le poing. */
        static void raiseFist(Player p) {
            Puppet pu = Puppet.show(p, "armin", null, "debout");
            if (pu == null) return;
            pu.pose("yang_poing_leve", 3);
            pu.endAfter(16, 4);
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 2.4, 0), 12, 0.25, 0.2, 0.25, 0, BLUE);
        }
    }

    // ----------------------------------------------------------------- ultime

    /**
     * Le Reve Au-dela des Murs : Armin donne son ultime. Une forme remplit celui de l'allie vise ; l'autre donne la
     * moitie a chacun de ses deux allies (tout au dernier, s'il n'en reste qu'un). Hors jauge, meme en Surcharge.
     */
    static final class ReveAuDelaDesMurs extends UltimateAbility implements CustomUse {
        static final String[] FORMS = {"Un allie", "Deux allies"};
        static final Particle.DustOptions DREAM = new Particle.DustOptions(Color.fromRGB(120, 200, 255), 1.2f);
        /** Ticks de la lumiere qui descend du ciel sur Armin, avant l'explosion lumineuse. */
        static final int BEAM = 14;

        ReveAuDelaDesMurs() {
            super("armin_ult", "Le Reve Au-dela des Murs",
                    "Armin donne son ultime : il remplit entierement celui de l'allie qu'il vise (forme Un allie), ou de moitie celui de ses deux allies "
                            + "(forme Deux allies ; s'il n'en reste qu'un, il le remplit entierement). Accroupi + clic droit change de forme. "
                            + "Utilisable pendant la Surcharge, sans effet sur le Flux Residuel.",
                    Material.GOLDEN_APPLE);
        }

        @Override protected List<String> extraLore() {
            return List.of("", "<yellow>Accroupi + clic droit : changer de forme", "<light_purple>Se charge avec les degats infliges et recus");
        }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            if (!sneaking) return false;
            st.setMode((st.mode() + 1) % FORMS.length);
            Msg.actionBar(p, "<light_purple>" + name() + " : <white>" + FORMS[st.mode()]);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
            return true;
        }

        /** Changer de forme ne lance pas l'ultime : ni son, ni replique. */
        @Override public String useSoundKey(Player p, AbilityState st) { return ""; }

        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            String charge = cf.isUltimateReady() ? "<light_purple><bold>ULTIME PRET</bold>" : "<light_purple>Ultime " + (int) cf.ultimateCharge() + "%";
            return charge + " <white>[" + FORMS[st.mode()] + "]";
        }

        @Override public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            Map<LivingEntity, Double> gifts = new java.util.LinkedHashMap<>();
            if (st.mode() == 0) {
                LivingEntity ally = target(p, Double.MAX_VALUE);
                if (ally == null) return false;
                gifts.put(ally, 100.0);
            } else {
                List<LivingEntity> allies = candidates(p, Double.MAX_VALUE);
                for (Player a : SNK.allies(p)) if (!allies.contains(a)) allies.add(a);
                if (allies.isEmpty()) { Msg.actionBar(p, "<red>Aucun allie en vie."); return false; }
                if (allies.size() > 2) allies = allies.subList(0, 2);
                for (LivingEntity a : allies) gifts.put(a, allies.size() == 1 ? 100.0 : 50.0);
            }
            showFor(p, 40);
            World w = p.getWorld();
            Puppet pu = Puppet.show(p, "armin", null, "debout");
            if (pu != null) { pu.pose("armin_genou", 4); pu.endAfter(BEAM + 12, 4); }
            final boolean reworked = SNK.reworked();
            if (reworked) Sounds.at(p.getLocation().add(0, 1, 0), "ability.armin_ult_lumiere", 2f);
            else w.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.5f);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!p.isOnline()) { cancel(); return; }
                    Location c = p.getLocation();
                    if (t <= BEAM && !p.isDead()) {
                        // Le rayon : une colonne de lumiere dont le bas descend de 14 blocs jusqu'a lui.
                        double bottom = 14.0 * (1 - t / (double) BEAM);
                        for (double y = bottom; y <= 14; y += 0.45) w.spawnParticle(Particle.END_ROD, c.clone().add(0, y + 0.4, 0), 1, 0.12, 0, 0.12, 0);
                        if (t % 4 == 0 && !reworked) w.playSound(c, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.8f + t * 0.06f);
                        return;
                    }
                    // L'explosion lumineuse : il releve la tete, la lumiere part vers ceux a qui il donne son reve.
                    cancel();
                    if (pu != null && Puppet.of(p) == pu) pu.pose("armin_genou_leve", 3);
                    w.spawnParticle(Particle.END_ROD, c.clone().add(0, 1, 0), 120, 0.2, 0.3, 0.2, 0.35);
                    w.spawnParticle(Particle.FIREWORK, c.clone().add(0, 1, 0), 60, 0.3, 0.4, 0.3, 0.25);
                    if (!reworked) w.playSound(c, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.3f);
                    Location from = c.clone().add(0, 1.1, 0);
                    gifts.forEach((ally, amount) -> fly(from, ally, () -> receive(ally, amount)));
                }
            }.runTaskTimer(SNK.plugin(), 0L, 1L);
            return true;
        }

        /** L'allie recoit la charge : meme s'il etait deja plein, l'ultime d'Armin est depense. */
        static void receive(LivingEntity ally, double amount) {
            ally.getWorld().spawnParticle(Particle.END_ROD, ally.getLocation().add(0, 1, 0), 30, 0.3, 0.5, 0.3, 0.05);
            if (!(ally instanceof Player pl) || MannequinPlayer.isProxy(pl)) return;
            CfPlayer acf = SNK.plugin().players().get(pl);
            boolean ready = acf.isUltimateReady();
            acf.setUltimateCharge(acf.ultimateCharge() + amount);
            SNK.hear(pl, "ability.armin_strategie_recu", Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
            Msg.send(pl, "<gold>Le Reve Au-dela des Murs : <white>Armin te donne " + (int) amount + " % d'ultime."
                    + (!ready && acf.isUltimateReady() ? " <light_purple><bold>Ton Ultime est pret !" : ""));
        }

        /** La lumiere va du point de l'explosion jusqu'a un allie (elle le suit s'il bouge). */
        static void fly(Location from, LivingEntity to, Runnable arrived) {
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!to.isValid() || to.isDead() || !to.getWorld().equals(from.getWorld())) { cancel(); return; }
                    Location goal = to.getLocation().add(0, 1.1, 0);
                    // Elle met d'autant plus de temps que l'allie est loin, sans depasser deux secondes.
                    double f = t / Math.max(TRAVEL, Math.min(40.0, from.distance(goal) / 2.5));
                    for (int k = 0; k < 4; k++) {
                        double g = Math.max(0, Math.min(1, f) - k * 0.05);
                        from.getWorld().spawnParticle(Particle.DUST, from.clone().add(goal.toVector().subtract(from.toVector()).multiply(g)), k == 0 ? 6 : 2, 0.12, 0.12, 0.12, 0, DREAM);
                    }
                    if (f >= 1) { cancel(); arrived.run(); }
                }
            }.runTaskTimer(SNK.plugin(), 0L, 1L);
        }
    }
}
