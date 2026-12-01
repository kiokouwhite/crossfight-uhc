package com.kiokouwhite.crossfight.character.unordinary;

import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Remi - Path of Nihility.
 */
public final class Remi extends Character {

    static final Particle.DustOptions SPARK = new Particle.DustOptions(Color.fromRGB(255, 240, 120), 1.0f);

    public Remi() {
        super("remi", "Remi", Voie.NIHILITE, Material.LIGHTNING_ROD);
        addAbility(Unordinary.AURA);
        addAbility(new DashElectrique());
        addAbility(new Electricite());
        addAbility(new Electrocution());
        setUltimate(new DomeElectrique());
    }

    @Override public ItemStack createWeapon() { return Unordinary.knife(); }

    /** Les sons refaits selon la bible (pack prive : ability.remi_zone n'existe que la) remplacent ceux de Minecraft. */
    static boolean reworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.remi_zone"); }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Epee d'Aura a crafter (actif selon le craft)",
                "<white>Dash electrique : 10 blocs, zone electrique derriere elle",
                "<white>Electricite : onde de 10 blocs, immobilise 2 s",
                "<white>Electrocution : ceux qui la frappent perdent de la vie",
                "<light_purple>Ultime : dome electrique de 40 blocs 15 s");
    }

    static final Particle.DustOptions MAGENTA = new Particle.DustOptions(Color.fromRGB(230, 90, 255), 1.6f);
    static final Particle.DustOptions MAGENTA_SOFT = new Particle.DustOptions(Color.fromRGB(250, 170, 255), 1.0f);

    /**
     * La trainee du dash : une large bande magenta lumineuse le long du trajet, bordee d'eclairs bleus en zigzag.
     * Degats et Lenteur une fois par seconde.
     */
    static void electricZone(Player p, World w, List<Location> points, Vector dir, int seconds, double radius) {
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 0.01) side = new Vector(1, 0, 0);
        final Vector sd = side.normalize();
        final boolean reworked = reworked();
        // La trainee bourdonne et crepite ses cinq secondes (un son, joue en son milieu).
        if (reworked && !points.isEmpty()) com.kiokouwhite.crossfight.util.Sounds.at(points.get(points.size() / 2).clone().add(0, 1, 0), "ability.remi_zone");
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                t++;
                if (!p.isOnline() || t > seconds * 20) { cancel(); return; }
                // Bande magenta : dense au centre, plus douce sur les bords.
                for (Location l : points) {
                    w.spawnParticle(Particle.DUST, l.clone().add(0, 0.3 + Math.random() * 1.2, 0), 2, 0.3, 0.3, 0.3, 0, MAGENTA);
                    w.spawnParticle(Particle.DUST, l.clone().add(sd.clone().multiply((Math.random() - 0.5) * 2.4)).add(0, 0.2 + Math.random() * 1.6, 0), 1, 0.1, 0.1, 0.1, 0, MAGENTA_SOFT);
                }
                // Eclairs bleus en zigzag qui courent le long des bords.
                if (t % 2 == 0 && points.size() > 1) {
                    for (int k = 0; k < 2; k++) {
                        double edge = (k == 0 ? 1 : -1) * (1.0 + Math.random() * 0.4);
                        int i0 = (int) (Math.random() * (points.size() - 1));
                        Location cur = points.get(i0).clone().add(sd.clone().multiply(edge)).add(0, 0.3 + Math.random() * 0.8, 0);
                        for (int seg = 0; seg < 4 && i0 + seg + 1 < points.size(); seg++) {
                            Location next = points.get(i0 + seg + 1).clone().add(sd.clone().multiply(edge + (Math.random() - 0.5) * 0.8)).add(0, 0.2 + Math.random() * 1.2, 0);
                            arc(w, cur, next, seg == 0);
                            cur = next;
                        }
                    }
                    w.spawnParticle(Particle.ELECTRIC_SPARK, points.get((int) (Math.random() * points.size())).clone().add(0, 0.8, 0), 3, 0.6, 0.4, 0.6, 0.05);
                }
                if (t % 20 == 0) {
                    Set<UUID> hit = new HashSet<>();
                    for (Location l : points) {
                        for (LivingEntity enemy : Effects.enemiesWithin(p, l, radius)) {
                            if (!hit.add(enemy.getUniqueId())) continue;
                            enemy.setNoDamageTicks(0);
                            Effects.damage(enemy, 2.0, p);
                            Effects.give(enemy, PotionEffectType.SLOWNESS, 0, 30);
                            electrify(enemy, 8);
                        }
                    }
                    if (!reworked) w.playSound(points.get(points.size() / 2), Sound.BLOCK_BEACON_AMBIENT, 0.6f, 2f);
                }
            }
        }.runTaskTimer(Unordinary.plugin(), 0L, 1L);
    }

    /** Duree de la ruee, en ticks : assez pour qu'on la voie foncer. */
    static final int DASH_TICKS = 6;
    static final Particle.DustOptions STREAK = new Particle.DustOptions(Color.fromRGB(255, 190, 40), 0.9f);
    static final Particle.DustOptions STREAK_DARK = new Particle.DustOptions(Color.fromRGB(60, 40, 10), 0.7f);
    static final Particle.DustOptions EYE = new Particle.DustOptions(Color.fromRGB(255, 70, 30), 0.6f);

    /**
     * La ruee, vue de l'exterieur : Remi fonce le buste en avant, un poing devant elle et l'autre bras rejete en
     * arriere, les yeux rougeoyants qui laissent une trainee ; des traits de vitesse dores filent autour d'elle et
     * des eclairs bleus s'enroulent sur son corps.
     */
    static void dashLook(Player p, Vector dir) {
        com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, "remi", null, "remi_dash");
        if (pu != null) {
            pu.face(p.getLocation().setDirection(dir).getYaw());
            pu.endAfter(DASH_TICKS + 3, 4);
        }
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0)).normalize();
        World w = p.getWorld();
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                if (!p.isOnline() || t++ > DASH_TICKS + 1) { cancel(); return; }
                Location c = p.getLocation();
                // Les traits de vitesse : de longues pointes dorees, bordees de sombre, qui filent le long d'elle.
                for (int k = 0; k < 5; k++) {
                    Vector off = side.clone().multiply((Math.random() < 0.5 ? -1 : 1) * (0.7 + Math.random() * 1.1)).add(new Vector(0, 0.2 + Math.random() * 1.9, 0));
                    Location head = c.clone().add(off).add(dir.clone().multiply(0.6 + Math.random()));
                    Location tail = head.clone().subtract(dir.clone().multiply(2.2 + Math.random() * 1.6));
                    com.kiokouwhite.crossfight.util.Fx.line(tail, head, 0.2, STREAK);
                    com.kiokouwhite.crossfight.util.Fx.line(tail.clone().add(0, -0.07, 0), head.clone().add(0, -0.07, 0), 0.35, STREAK_DARK);
                }
                // Les yeux rouges, et la trainee qu'ils laissent.
                for (int eye = -1; eye <= 1; eye += 2) {
                    Location at = c.clone().add(0, 1.25, 0).add(dir.clone().multiply(0.75)).add(side.clone().multiply(eye * 0.13));
                    com.kiokouwhite.crossfight.util.Fx.line(at.clone().subtract(dir.clone().multiply(0.9)).add(side.clone().multiply(eye * 0.25)), at, 0.12, EYE);
                }
                // Les eclairs bleus qui s'enroulent autour d'elle.
                for (int k = 0; k < 2; k++) {
                    Location cur = c.clone().add((Math.random() - 0.5) * 1.6, 0.2 + Math.random() * 1.6, (Math.random() - 0.5) * 1.6);
                    for (int seg = 0; seg < 5; seg++) {
                        Location next = cur.clone().add((Math.random() - 0.5) * 1.1, (Math.random() - 0.5) * 0.9, (Math.random() - 0.5) * 1.1).subtract(dir.clone().multiply(0.3));
                        arc(w, cur, next, seg == 0);
                        cur = next;
                    }
                }
            }
        }.runTaskTimer(Unordinary.plugin(), 0L, 1L);
    }

    static final class DashElectrique extends ActiveAbility {
        DashElectrique() {
            super("remi_dash", "Dash electrique", "Remi fonce en avant sur 10 blocs dans une trainee magenta bordee d'eclairs, qui reste 5 secondes : Lenteur et 1 coeur par seconde aux ennemis dedans.", Material.FEATHER, 25);
        }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            Vector dir = p.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() < 0.01) dir = new Vector(1, 0, 0);
            dir.normalize();
            Location from = p.getLocation();
            List<Location> points = new ArrayList<>();
            for (double d = 0; d <= 10; d += 1.0) {
                Location l = from.clone().add(dir.clone().multiply(d));
                if (!l.getBlock().isPassable()) break;
                points.add(l);
            }
            Effects.rush(p, from.clone().add(dir.clone().multiply(10)), DASH_TICKS, Particle.ELECTRIC_SPARK);
            dashLook(p, dir);
            World w = p.getWorld();
            if (!reworked()) w.playSound(from, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.5f, 2f);
            w.spawnParticle(Particle.DUST, from.clone().add(0, 1, 0), 40, 0.8, 0.8, 0.8, 0, MAGENTA);
            // Remi elle-meme crepite d'arcs bleus pendant la ruee.
            electrify(p, 8);
            electricZone(p, w, points, dir, 5, 1.5);
            return true;
        }
    }

    static final Particle.DustOptions BOLT = new Particle.DustOptions(Color.fromRGB(140, 220, 255), 1.0f);
    static final Particle.DustOptions BOLT_CORE = new Particle.DustOptions(Color.fromRGB(235, 250, 255), 0.6f);

    /** Un trait d'eclair entre deux points. */
    static void arc(World w, Location a, Location b, boolean core) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        if (len < 0.05) return;
        d.normalize();
        for (double x = 0; x <= len; x += 0.22) {
            Location l = a.clone().add(d.clone().multiply(x));
            w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, core ? BOLT_CORE : BOLT);
        }
    }

    /** Quelques arcs autour d'un corps, une seule fois. */
    static void electrifyOnce(LivingEntity target) {
        World w = target.getWorld();
        Location c = target.getLocation().add(0, 1, 0);
        for (int k = 0; k < 2; k++) {
            Location cur = c.clone().add((Math.random() - 0.5) * 1.4, (Math.random() - 0.5) * 1.8, (Math.random() - 0.5) * 1.4);
            for (int seg = 0; seg < 4; seg++) {
                Location next = cur.clone().add((Math.random() - 0.5) * 0.9, (Math.random() - 0.5) * 0.9, (Math.random() - 0.5) * 0.9);
                arc(w, cur, next, seg == 0);
                cur = next;
            }
        }
        w.spawnParticle(Particle.ELECTRIC_SPARK, c, 3, 0.4, 0.7, 0.4, 0.05);
    }

    /** L'adversaire est electrise : arcs qui crepitent autour de son corps pendant un temps. */
    static void electrify(LivingEntity target, int ticks) {
        World w = target.getWorld();
        final boolean reworked = reworked();
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                t++;
                if (t > ticks || target.isDead()) { cancel(); return; }
                Location c = target.getLocation().add(0, 1, 0);
                for (int k = 0; k < 3; k++) {
                    Location from = c.clone().add((Math.random() - 0.5) * 0.6, (Math.random() - 0.5) * 1.6, (Math.random() - 0.5) * 0.6);
                    Location cur = from.clone();
                    for (int seg = 0; seg < 4; seg++) {
                        Location next = cur.clone().add((Math.random() - 0.5) * 1.2, (Math.random() - 0.5) * 1.0, (Math.random() - 0.5) * 1.2);
                        arc(w, cur, next, seg == 0);
                        cur = next;
                    }
                }
                w.spawnParticle(Particle.ELECTRIC_SPARK, c, 6, 0.4, 0.7, 0.4, 0.1);
                // Le crepitement des arcs sur lui : une seconde de son, rejouee tant qu'il est electrise.
                if (reworked) { if (t % 20 == 1) com.kiokouwhite.crossfight.util.Sounds.on(target, "ability.remi_electrise"); }
                else {
                    if (t % 5 == 1) w.playSound(c, Sound.ENTITY_BEE_HURT, 0.6f, 1.9f + (float) Math.random() * 0.2f);
                    if (t % 10 == 1) w.playSound(c, Sound.BLOCK_BEACON_DEACTIVATE, 0.4f, 2f);
                }
            }
        }.runTaskTimer(Unordinary.plugin(), 0L, 1L);
    }

    /** L'eclair qui serpente : il avance de 8 blocs par seconde vers l'adversaire le plus proche devant Remi. */
    static final class Electricite extends ActiveAbility {
        Electricite() {
            super("remi_electricite", "Electricite", "Remi lance un eclair qui serpente vers l'adversaire le plus proche devant elle, sur 10 blocs (8 blocs par seconde). S'il le touche, l'adversaire est electrise : immobilise 2 secondes et 1.5 coeur de degats.", Material.LIGHTNING_ROD, 10);
        }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            World w = p.getWorld();
            Location start = p.getEyeLocation().add(0, -0.3, 0);
            Vector dir = p.getEyeLocation().getDirection().normalize();
            // Cible : l'ennemi le plus proche dans un cone de 60 degres devant Remi, a 12 blocs.
            LivingEntity target = null; double best = 99;
            for (LivingEntity e : Effects.enemiesWithin(p, 12)) {
                Vector to = e.getLocation().add(0, 1, 0).toVector().subtract(start.toVector());
                double dist = to.length();
                if (dist < 0.5 || to.normalize().dot(dir) < 0.5) continue;
                if (dist < best) { best = dist; target = e; }
            }
            final LivingEntity aim = target;
            // Elle tend la main vers sa cible : l'eclair en part, des arcs crepitent autour de ses doigts.
            com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, "remi", null, "remi_electricite");
            if (pu != null) pu.endAfter(14, 4);
            new BukkitRunnable() {
                int n = 0;
                @Override public void run() {
                    if (!p.isOnline() || n++ > 12) { cancel(); return; }
                    Vector look = p.getLocation().getDirection().setY(0);
                    if (look.lengthSquared() < 0.01) look = new Vector(0, 0, 1);
                    look.normalize();
                    Location hand = p.getLocation().add(0, 1.35, 0).add(look.clone().multiply(0.8)).add(look.clone().crossProduct(new Vector(0, 1, 0)).multiply(0.3));
                    for (int k = 0; k < 2; k++) {
                        Location cur = hand.clone();
                        for (int seg = 0; seg < 3; seg++) {
                            Location next = cur.clone().add((Math.random() - 0.5) * 0.5, (Math.random() - 0.5) * 0.5, (Math.random() - 0.5) * 0.5).add(look.clone().multiply(0.12));
                            arc(w, cur, next, seg == 0);
                            cur = next;
                        }
                    }
                    w.spawnParticle(Particle.ELECTRIC_SPARK, hand, 2, 0.1, 0.1, 0.1, 0.03);
                }
            }.runTaskTimer(Unordinary.plugin(), 0L, 1L);
            final boolean reworked = reworked();
            if (!reworked) {
                w.playSound(start, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.6f, 1.9f);
                w.playSound(start, Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.8f);
            }
            List<Location> points = new ArrayList<>();
            points.add(start.clone());
            new BukkitRunnable() {
                int t = 0; double travelled = 0; Vector d = dir.clone(); Location head = start.clone();
                @Override public void run() {
                    t++;
                    try {
                        if (!p.isOnline() || travelled >= 10) { cancel(); return; }
                        // Le serpent se dirige vers sa cible.
                        if (aim != null && !aim.isDead()) {
                            Vector to = aim.getLocation().add(0, 1, 0).toVector().subtract(head.toVector());
                            if (to.lengthSquared() > 0.01) d = d.clone().multiply(0.6).add(to.normalize().multiply(0.4)).normalize();
                        }
                        Vector step = d.clone().multiply(0.4);
                        Location next = head.clone().add(step);
                        if (!next.getBlock().isPassable()) { w.spawnParticle(Particle.ELECTRIC_SPARK, head, 15, 0.2, 0.2, 0.2, 0.1); cancel(); return; }
                        head = next; travelled += 0.4;
                        // Un nouveau zigzag a chaque tick (tous les 0,4 bloc).
                        {
                            Vector side = d.clone().crossProduct(new Vector(0, 1, 0));
                            if (side.lengthSquared() < 0.01) side = new Vector(1, 0, 0);
                            side.normalize();
                            points.add(head.clone().add(side.multiply((Math.random() - 0.5) * 1.2)).add(0, (Math.random() - 0.5) * 0.8, 0));
                            while (points.size() > 40) points.remove(0);
                        }
                        // Dessin de l'eclair : segments en zigzag, certains clignotent.
                        for (int i = 1; i < points.size(); i++) {
                            if (Math.random() < 0.15) continue;
                            arc(w, points.get(i - 1), points.get(i), i == points.size() - 1);
                        }
                        arc(w, points.get(points.size() - 1), head, true);
                        w.spawnParticle(Particle.ELECTRIC_SPARK, head, 3, 0.15, 0.15, 0.15, 0.05);
                        if (t % 3 == 0 && !reworked) w.playSound(head, Sound.ENTITY_BEE_HURT, 0.3f, 2f);
                        for (LivingEntity enemy : Effects.enemiesWithin(p, head, 1.2)) {
                            Effects.damage(enemy, 3.0, p);
                            Effects.root(enemy, 40);
                            electrify(enemy, 40);
                            w.spawnParticle(Particle.FLASH, enemy.getLocation().add(0, 1, 0), 1, 0, 0, 0, 0, Color.fromRGB(180, 230, 255));
                            if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(enemy.getLocation().add(0, 1, 0), "ability.remi_electricite_impact");
                            else w.playSound(enemy.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.9f, 1.7f);
                            Effects.say(enemy, "<aqua>Electrise par " + p.getName() + " !");
                            cancel();
                            return;
                        }
                    } catch (Exception ex) { cancel(); }
                }
            }.runTaskTimer(Unordinary.plugin(), 0L, 1L);
            return true;
        }
    }

    static final class Electrocution extends ActiveAbility {
        Electrocution() {
            super("remi_electrocution", "Electrocution", "Pendant 5 secondes, chaque ennemi qui frappe Remi perd 0.5 coeur et subit Faiblesse 10 secondes.", Material.GLOWSTONE_DUST, 10);
        }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            st.set("until", System.currentTimeMillis() + 5000L);
            showFor(p, 100);
            World w = p.getWorld();
            if (!reworked()) w.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f);
            w.spawnParticle(Particle.FLASH, p.getLocation().add(0, 1, 0), 1, 0, 0, 0, 0, Color.fromRGB(150, 210, 255));
            // Aura electrique : des arcs bleus courent sur tout son corps et un anneau d'etincelles tourne a ses pieds.
            electrify(p, 100);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || t > 100) { cancel(); return; }
                    Location c = p.getLocation();
                    for (int i = 0; i < 3; i++) {
                        double a = t * 0.3 + i * Math.PI * 2 / 3;
                        w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * 0.9, 0.1 + (Math.sin(t * 0.2 + i) + 1) * 0.3, Math.sin(a) * 0.9), 1, 0, 0, 0, 0, BOLT);
                    }
                    w.spawnParticle(Particle.ELECTRIC_SPARK, c.clone().add(0, 1.2, 0), 2, 0.5, 0.7, 0.5, 0.03);
                }
            }.runTaskTimer(Unordinary.plugin(), 0L, 1L);
            Msg.actionBar(p, "<yellow>Electrocution : 5 s");
            return true;
        }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            long left = st.get("until", 0L) - System.currentTimeMillis();
            return left > 0 ? "<yellow>Electrocution <white>" + (left / 1000 + 1) + "s" : null;
        }
        @Override public void onDamaged(Player victim, EntityDamageEvent e, AbilityState st) {
            if (System.currentTimeMillis() > st.get("until", 0L) || !(e instanceof EntityDamageByEntityEvent be)) return;
            LivingEntity attacker = com.kiokouwhite.crossfight.listener.DamageListener.livingAttackerOf(be.getDamager());
            if (attacker == null || attacker == victim || !Effects.isEnemy(victim, attacker)) return;
            attacker.setNoDamageTicks(0);
            Effects.damage(attacker, 1.0, victim);
            Effects.give(attacker, PotionEffectType.WEAKNESS, 0, 200);
            attacker.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, attacker.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.15);
            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(attacker.getLocation().add(0, 1, 0), "ability.remi_electrocution_coup");
            else attacker.getWorld().playSound(attacker.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5f, 2f);
        }
    }

    static final class DomeElectrique extends UltimateAbility {
        DomeElectrique() {
            super("remi_ult", "Dome electrique", "Pendant 15 secondes, un dome electrique de 40 blocs de large : des eclairs tombent a l'interieur, les ennemis dedans perdent 1 coeur par seconde, ont Lenteur et sont electrises.", Material.BEACON);
        }
        /** Ticks passes en l'air avant de redescendre frapper le sol, puis delai de secours si elle ne touche rien. */
        static final int RISE = 12, FALL_MAX = 30;

        /**
         * Elle s'eleve un instant, les poings leves, puis fond sur le sol et le frappe des deux poings : un eclair
         * la touche a l'impact, et le dome part de la.
         */
        @Override public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            World w = p.getWorld();
            Effects.noFallUntil(p, 6000);
            p.setVelocity(new Vector(0, 0.95, 0));
            // Avec le pack complet, l'envol et la plongee sont dans le son de l'ultime (ability.remi_ult).
            final boolean reworked = reworked();
            if (!reworked) {
                w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 1.2f);
                w.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.6f);
            }
            com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, "remi", null, "remi_ult_vol");
            new BukkitRunnable() {
                int t = 0;
                boolean falling;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || p.isDead()) { if (pu != null) pu.remove(); cancel(); return; }
                    // Des arcs se rassemblent autour d'elle pendant qu'elle monte.
                    electrifyOnce(p);
                    if (!falling) {
                        // Un instant suspendue en haut, puis elle fond vers le sol.
                        if (t > RISE - 4) p.setVelocity(new Vector(0, 0.04, 0));
                        if (t < RISE) return;
                        falling = true;
                        p.setVelocity(new Vector(0, -2.2, 0));
                        if (pu != null) pu.pose("remi_ult_frappe", 3);
                        if (!reworked) w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_SHOOT, 1f, 0.7f);
                        return;
                    }
                    boolean landed = p.isOnGround() || !p.getLocation().clone().subtract(0, 0.25, 0).getBlock().isPassable();
                    if (!landed && t < RISE + FALL_MAX) { p.setVelocity(new Vector(0, -2.2, 0)); return; }
                    cancel();
                    if (pu != null) pu.endAfter(12, 5);
                    Location c = p.getLocation().clone();
                    // Le sol encaisse : poussiere, onde, puis l'eclair qui la frappe.
                    w.spawnParticle(Particle.BLOCK, c.clone().add(0, 0.1, 0), 60, 1.2, 0.1, 1.2, 0, c.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
                    w.spawnParticle(Particle.EXPLOSION, c.clone().add(0, 0.3, 0), 2, 0.4, 0, 0.4, 0);
                    if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(c, "ability.remi_ult_impact", 3f);
                    else w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 0.7f);
                    Location sky = c.clone().add(0, 18, 0);
                    for (int k = 0; k < 3; k++) com.kiokouwhite.crossfight.util.Fx.bolt(sky.clone().add((Math.random() - 0.5) * 3, 0, (Math.random() - 0.5) * 3), c.clone().add(0, 1, 0), 0.9, k == 0 ? BOLT_CORE : BOLT);
                    electrify(p, 14);
                    dome(p, c);
                }
            }.runTaskTimer(Unordinary.plugin(), 1L, 1L);
            return true;
        }

        private void dome(Player p, Location c) {
            showFor(p, 300);
            World w = p.getWorld();
            final double R = 20.0;
            w.strikeLightningEffect(c);
            final boolean reworked = reworked();
            // Le dome bourdonne ses 15 secondes (un son, en son centre, entendu dans tout le dome).
            if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(c.clone().add(0, 1, 0), "ability.remi_ult_dome", 2f);
            else w.playSound(c, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 1.2f);
            w.spawnParticle(Particle.FLASH, c.clone().add(0, 1, 0), 1, 0, 0, 0, 0, Color.fromRGB(150, 210, 255));
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    try {
                        if (t > 15 * 20) {
                            if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(c.clone().add(0, 1, 0), "ability.remi_ult_fin", 2f);
                            else w.playSound(c, Sound.BLOCK_BEACON_DEACTIVATE, 1f, 1.5f);
                            cancel(); return;
                        }
                        // Le dome se deploie en 10 ticks, puis reste.
                        double r = R * Math.min(1.0, t / 10.0);
                        // Anneau au sol : bleu et magenta qui tournent, avec des etincelles.
                        for (int i = 0; i < 36; i++) {
                            double a = i * Math.PI / 18 + t * 0.05;
                            Location l = c.clone().add(Math.cos(a) * r, 0.2 + (i % 2) * 0.5, Math.sin(a) * r);
                            w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, i % 2 == 0 ? BOLT : MAGENTA);
                            if (i % 6 == 0) w.spawnParticle(Particle.ELECTRIC_SPARK, l, 1, 0.3, 0.5, 0.3, 0.05);
                        }
                        // Arcs qui grimpent le long de la coupole.
                        for (int k = 0; k < 3; k++) {
                            double az = Math.random() * Math.PI * 2, el = Math.random() * 1.2;
                            Location cur = c.clone().add(Math.cos(az) * r * Math.cos(el), r * Math.sin(el), Math.sin(az) * r * Math.cos(el));
                            for (int seg = 0; seg < 5; seg++) {
                                az += (Math.random() - 0.5) * 0.25; el = Math.min(Math.PI / 2, el + 0.08 + Math.random() * 0.12);
                                Location next = c.clone().add(Math.cos(az) * r * Math.cos(el), r * Math.sin(el), Math.sin(az) * r * Math.cos(el));
                                arc(w, cur, next, seg == 0);
                                cur = next;
                            }
                        }
                        // Trame magenta diffuse de la coupole.
                        for (int k = 0; k < 10; k++) {
                            double az = Math.random() * Math.PI * 2, el = Math.random() * Math.PI / 2;
                            w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(az) * r * Math.cos(el), r * Math.sin(el), Math.sin(az) * r * Math.cos(el)), 1, 0, 0, 0, 0, MAGENTA_SOFT);
                        }
                        // Des eclairs tombent a l'interieur, du sommet jusqu'au sol.
                        if (t % 6 == 0 && t > 10) {
                            double a = Math.random() * Math.PI * 2, d = Math.random() * r * 0.9;
                            Location ground = c.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d);
                            int gy = Effects.groundAround(w, ground.getBlockX(), ground.getBlockZ(), c.getBlockY());
                            if (gy != Integer.MIN_VALUE) ground.setY(gy + 1);
                            Location cur = ground.clone().add((Math.random() - 0.5) * 4, Math.min(R * 0.8, 14) , (Math.random() - 0.5) * 4);
                            for (int seg = 0; seg < 7; seg++) {
                                Location next = seg == 6 ? ground.clone() : cur.clone().add((Math.random() - 0.5) * 2.5, -2.0, (Math.random() - 0.5) * 2.5);
                                arc(w, cur, next, true);
                                cur = next;
                            }
                            w.spawnParticle(Particle.ELECTRIC_SPARK, ground, 25, 0.6, 0.3, 0.6, 0.15);
                            w.spawnParticle(Particle.FLASH, ground.clone().add(0, 0.5, 0), 1, 0, 0, 0, 0, Color.fromRGB(170, 220, 255));
                            if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(ground, "ability.remi_ult_eclair");
                            else w.playSound(ground, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5f, 1.6f + (float) Math.random() * 0.4f);
                        }
                        if (t % 20 == 0) {
                            if (!reworked) w.playSound(c, Sound.BLOCK_BEACON_AMBIENT, 1f, 1.8f);
                            for (LivingEntity enemy : Effects.within(c, r, le -> Effects.isEnemy(p, le))) {
                                enemy.setNoDamageTicks(0);
                                Effects.damage(enemy, 2.0, p);
                                Effects.give(enemy, PotionEffectType.SLOWNESS, 0, 30);
                                electrify(enemy, 12);
                            }
                        }
                    } catch (Exception ex) { cancel(); }
                }
            }.runTaskTimer(Unordinary.plugin(), 0L, 1L);
        }
    }
}
