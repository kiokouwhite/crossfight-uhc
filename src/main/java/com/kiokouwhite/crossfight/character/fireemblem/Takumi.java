package com.kiokouwhite.crossfight.character.fireemblem;

import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.PassiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.player.CfPlayer;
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
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.AbstractArrow;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * Takumi - Path of Hunt.
 *
 * Hypothese : l'arc a Infinite et une fleche est fournie, sinon un archer sans
 * fleches est injouable en debut de partie.
 */
public final class Takumi extends Character implements Listener {

    static final NamespacedKey TEMP_SWORD = new NamespacedKey("crossfight", "takumi_sword");
    static final int BASE_POWER = 2;

    public Takumi() {
        super("takumi", "Takumi", Voie.CHASSE, Material.BOW);
        addAbility(new YumiFujin().bindToWeapon());
        addAbility(new ContreRapproche());
        addAbility(new Vengeance());
        addAbility(new Furie());
        setUltimate(new RayonDemoniaque());
    }

    @Override
    public ItemStack createWeapon() {
        // Le pack prive montre alors le modele 3D du Yumi Fujin, corde lumineuse (tools/build_armes.py).
        return com.kiokouwhite.crossfight.util.Models.mark(Weapons.bow(BASE_POWER, true, "<gold><bold>Yumi Fujin", List.of()), "yumi_fujin");
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Yumi Fujin (Power II) : Lenteur 10 s",
                "<white>Contre Rapproche : l'arc devient une epee 9 dmg 30 s",
                "<white>Vengeance : +1 Power par 3 coeurs perdus (5 s)",
                "<white>Furie : +1 Power et Vitesse II contre 5 coeurs",
                "<light_purple>Ultime : rayon de verre 10x30, 5 coeurs");
    }

    /** Recalcule le niveau de Puissance de l'arc selon les bonus temporaires. */
    static void refreshPower(Player p) {
        var engine = plugin().abilities();
        var ch = plugin().characters().character("takumi");
        int bonus = 0;
        bonus += engine.state(p, ch.ability("takumi_vengeance")).get("bonus", 0);
        bonus += engine.state(p, ch.ability("takumi_furie")).get("bonus", 0);
        var inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if ("takumi".equals(Items.tag(it, AbilityEngine.WEAPON_KEY))) Weapons.setPower(it, BASE_POWER + bonus);
        }
    }

    static boolean isBowLocked(Player p) {
        var st = plugin().abilities().state(p, plugin().characters().character("takumi").ability("takumi_contre"));
        return System.currentTimeMillis() < (long) st.get("lockedUntil", 0L);
    }

    @EventHandler
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        CfPlayer cf = plugin().players().get(p);
        if (cf.character() == null || !"takumi".equals(cf.character().id())) return;
        if (isBowLocked(p)) {
            e.setCancelled(true);
            Msg.actionBar(p, "<red>Ton arc est range pendant Contre Rapproche.");
        }
    }

    /** Les fleches tirees par le Yumi Fujin (leur impact joue le son de l'arme). */
    static final NamespacedKey YUMI_ARROW = new NamespacedKey("crossfight", "takumi_yumi");

    /**
     * Les fleches du Yumi Fujin ont leurs bruitages (tools/atelier_sonore.py --takumi) : le tir de l'arc de Minecraft est
     * retire (le serveur le joue meme quand le tir est annule, voir ClientSlots.mute) et la fleche joue le sien, plus
     * fort quand l'arc est bien tendu ; elle ne fait plus son bruit d'impact de Minecraft et joue le sien la ou elle
     * touche (une creature, ou un bloc ou elle se plante).
     */
    static boolean arrowsReworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.takumi_yumi_tir"); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onShootSound(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || !arrowsReworked()) return;
        if (!"takumi".equals(Items.tag(e.getBow(), AbilityEngine.WEAPON_KEY))) return;
        CfPlayer cf = plugin().players().get(p);
        if (cf.character() == null || !"takumi".equals(cf.character().id())) return;
        com.kiokouwhite.crossfight.util.ClientSlots.mute(p.getLocation(), "entity.arrow.shoot");
        // L'arc range pendant Contre Rapproche : pas de fleche, donc pas de son.
        if (e.isCancelled()) return;
        com.kiokouwhite.crossfight.util.Sounds.at(p.getEyeLocation(), "ability.takumi_yumi_tir", 0.45f + 0.55f * e.getForce());
        if (e.getProjectile() instanceof AbstractArrow a) {
            a.setHitSound(Sound.INTENTIONALLY_EMPTY);
            a.getPersistentDataContainer().set(YUMI_ARROW, PersistentDataType.BYTE, (byte) 1);
        }
    }

    /** Les fleches du Yumi Fujin sont des fleches de lumiere (sans le pack aussi : rien que des affichages de blocs). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShootLight(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || !(e.getProjectile() instanceof AbstractArrow a)) return;
        if (!"takumi".equals(Items.tag(e.getBow(), AbilityEngine.WEAPON_KEY))) return;
        CfPlayer cf = plugin().players().get(p);
        if (cf.character() == null || !"takumi".equals(cf.character().id())) return;
        a.getPersistentDataContainer().set(YUMI_ARROW, PersistentDataType.BYTE, (byte) 1);
        LightArrow.launch(a);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof AbstractArrow a) || !a.getPersistentDataContainer().has(YUMI_ARROW)) return;
        if (arrowsReworked()) {
            if (e.getHitEntity() != null) com.kiokouwhite.crossfight.util.Sounds.at(a.getLocation(), "ability.takumi_yumi_impact");
            else if (e.getHitBlock() != null) com.kiokouwhite.crossfight.util.Sounds.at(a.getLocation(), "ability.takumi_yumi_sol");
        }
        LightArrow.hit(a, e.getHitEntity(), e.getHitBlock() != null);
    }

    /**
     * Une fleche de lumiere : la fleche de Minecraft est cachee a tous les joueurs (le serveur la fait toujours voler et
     * toucher), et un trait de lumiere la suit, un coeur blanc dans un halo cyan au contour lumineux (les couleurs de la
     * corde du Yumi Fujin), d'autant plus long qu'elle va vite, avec une trainee de lueurs. A l'impact, la lumiere eclate
     * en etincelles ; dans un bloc, le trait reste plante un instant puis se dissipe, et la fleche disparait. Une
     * creature touchee ne garde pas de fleche plantee dans le corps.
     */
    static final class LightArrow {
        static final org.bukkit.Color CYAN = org.bukkit.Color.fromRGB(0, 241, 255);
        /** Les lueurs (particules) : plus claires, les poussieres de Minecraft assombrissent leur couleur. */
        static final org.bukkit.Color LUEUR = org.bukkit.Color.fromRGB(170, 250, 255);
        static final Map<UUID, LightArrow> FLYING = new java.util.HashMap<>();
        final AbstractArrow arrow;
        final org.bukkit.entity.BlockDisplay core, halo;
        Vector dir;
        double length = 0.8;
        boolean landed;

        private LightArrow(AbstractArrow arrow) {
            this.arrow = arrow;
            Vector v = arrow.getVelocity();
            dir = v.lengthSquared() > 1e-4 ? v.clone().normalize() : arrow.getLocation().getDirection();
            core = spawn(arrow.getLocation(), Material.WHITE_CONCRETE, false);
            halo = spawn(arrow.getLocation(), Material.LIGHT_BLUE_STAINED_GLASS, true);
        }

        static void launch(AbstractArrow a) {
            a.setVisibleByDefault(false);
            LightArrow l = new LightArrow(a);
            FLYING.put(a.getUniqueId(), l);
            l.place();
            new BukkitRunnable() {
                int age;
                @Override public void run() {
                    if (l.landed) { cancel(); return; }
                    if (!a.isValid() || ++age > 200) { l.remove(); cancel(); return; }
                    l.follow();
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }

        private static org.bukkit.entity.BlockDisplay spawn(Location at, Material m, boolean glow) {
            return at.getWorld().spawn(at, org.bukkit.entity.BlockDisplay.class, d -> {
                d.setBlock(m.createBlockData());
                d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                d.setTeleportDuration(1);
                d.setInterpolationDuration(1);
                d.setPersistent(false);
                if (glow) { d.setGlowing(true); d.setGlowColorOverride(CYAN); }
            });
        }

        /** Le trait suit la fleche, oriente sur sa course, etire par sa vitesse ; une trainee de lueurs derriere. */
        void follow() {
            Vector v = arrow.getVelocity();
            double speed = v.length();
            if (speed > 0.05) dir = v.clone().multiply(1 / speed);
            length = Math.max(0.6, Math.min(2.4, speed * 0.9));
            place();
            World w = arrow.getWorld();
            Location tail = arrow.getLocation().subtract(dir.clone().multiply(length * 0.6));
            w.spawnParticle(Particle.END_ROD, tail, 1, 0.02, 0.02, 0.02, 0.0);
            w.spawnParticle(Particle.DUST, tail, 2, 0.05, 0.05, 0.05, 0.0, new Particle.DustOptions(LUEUR, 0.8f));
        }

        /** Les deux barres, de la pointe (la fleche) vers l'arriere. */
        void place() { place(1.0); }

        void place(double thickness) {
            Location at = arrow.getLocation();
            org.joml.Quaternionf rot = new org.joml.Quaternionf()
                    .rotationY((float) Math.atan2(dir.getX(), dir.getZ()))
                    .rotateX((float) -Math.asin(Math.max(-1, Math.min(1, dir.getY()))));
            bar(core, at, rot, 0.05 * thickness, length);
            bar(halo, at, rot, 0.15 * thickness, length * 1.04);
        }

        private static void bar(org.bukkit.entity.BlockDisplay d, Location at, org.joml.Quaternionf rot, double t, double len) {
            if (!d.isValid()) return;
            org.joml.Vector3f scale = new org.joml.Vector3f((float) t, (float) t, (float) len);
            org.joml.Vector3f offset = new org.joml.Vector3f(-scale.x / 2, -scale.y / 2, -scale.z);
            rot.transform(offset);
            d.teleport(at);
            d.setInterpolationDelay(0);
            d.setTransformation(new org.bukkit.util.Transformation(offset, new org.joml.Quaternionf(rot), scale, new org.joml.Quaternionf()));
        }

        void remove() {
            FLYING.remove(arrow.getUniqueId());
            core.remove();
            halo.remove();
        }

        /** L'impact : la lumiere eclate ; plantee dans un bloc, elle s'eteint en 8 ticks et la fleche disparait. */
        static void hit(AbstractArrow a, org.bukkit.entity.Entity victim, boolean block) {
            LightArrow l = FLYING.get(a.getUniqueId());
            Location at = a.getLocation();
            World w = at.getWorld();
            w.spawnParticle(Particle.END_ROD, at, 10, 0.1, 0.1, 0.1, 0.08);
            w.spawnParticle(Particle.ELECTRIC_SPARK, at, 12, 0.15, 0.15, 0.15, 0.3);
            w.spawnParticle(Particle.DUST, at, 10, 0.2, 0.2, 0.2, 0.0, new Particle.DustOptions(LUEUR, 1.2f));
            if (victim instanceof org.bukkit.entity.LivingEntity le) {
                int before = le.getArrowsInBody();
                Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                    if (le.isValid() && le.getArrowsInBody() > before) le.setArrowsInBody(before, false);
                }, 1L);
            }
            if (l == null) return;
            if (!block) {
                // Sur une creature, la fleche disparait (ou rebondit, et le trait la suit encore).
                Bukkit.getScheduler().runTaskLater(plugin(), () -> { if (!a.isValid()) l.remove(); }, 1L);
                return;
            }
            l.landed = true;
            new BukkitRunnable() {
                int t;
                @Override public void run() {
                    t++;
                    if (t == 1 && a.isValid()) a.remove();
                    if (t >= 8) {
                        w.spawnParticle(Particle.END_ROD, at, 4, 0.05, 0.05, 0.05, 0.03);
                        l.remove(); cancel(); return;
                    }
                    l.length = Math.max(0.2, l.length * 0.8);
                    l.place(1.0 - t / 9.0);
                    if (t % 2 == 0) w.spawnParticle(Particle.DUST, at, 2, 0.08, 0.08, 0.08, 0.0, new Particle.DustOptions(LUEUR, 0.7f));
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }
    }

    private static com.kiokouwhite.crossfight.CrossfightPlugin plugin() {
        return com.kiokouwhite.crossfight.CrossfightPlugin.get();
    }

    /**
     * Les bruitages refaits de Takumi (tools/atelier_sonore.py --takumi) sont dans le pack : ses capacites jouent alors
     * les leurs (cales sur l'animation) a la place des sons de Minecraft.
     */
    static boolean soundsReworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.takumi_ult_tir"); }

    // ------------------------------------------------------------------ arme

    static final class YumiFujin extends PassiveAbility {
        YumiFujin() {
            super("takumi_yumi", "Yumi Fujin", "Les fleches infligent Lenteur pendant 10 secondes.", Material.ARROW);
        }

        @Override
        public void onDealDamage(Player attacker, org.bukkit.entity.LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) {
            if (e.getDamager() instanceof AbstractArrow) {
                Effects.give(victim, PotionEffectType.SLOWNESS, 0, 20 * 10);
            }
        }

        @Override
        public void onEquip(Player p, CfPlayer cf) {
            // Une fleche pour l'Infinite.
            boolean has = false;
            for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType() == Material.ARROW) { has = true; break; }
            if (!has) p.getInventory().addItem(new ItemStack(Material.ARROW));
        }
    }

    // --------------------------------------------------------------- pouvoirs

    static final class ContreRapproche extends ActiveAbility {
        ContreRapproche() {
            super("takumi_contre", "Contre Rapproche", "Takumi jette son arc au sol : le Yumi Fujin est remplace par une epee de 9 degats pendant 30 secondes, puis il le ramasse.",
                    Material.IRON_SWORD, 90);
        }

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            var inv = p.getInventory();
            int bowSlot = -1;
            for (int i = 0; i < inv.getSize(); i++) {
                if ("takumi".equals(Items.tag(inv.getItem(i), AbilityEngine.WEAPON_KEY))) { bowSlot = i; break; }
            }
            if (bowSlot < 0) {
                Msg.actionBar(p, "<red>Ton arc est introuvable.");
                return false;
            }
            ItemStack sword = Weapons.melee(Material.IRON_SWORD, 9, "<red><bold>Lame de Takumi", Items.wrap("Le Yumi Fujin revient dans 30 secondes."));
            Items.tag(sword, TEMP_SWORD, "1");
            Items.tag(sword, AbilityEngine.WEAPON_KEY, "takumi_temp");
            st.set("bow", inv.getItem(bowSlot).clone());
            inv.setItem(bowSlot, sword);
            st.set("lockedUntil", System.currentTimeMillis() + 30_000L);
            showFor(p, 600);
            if (!soundsReworked()) p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 0.8f);
            Msg.actionBar(p, "<red>Lame en main ! Ton arc revient dans 30 s.");
            final ItemStack bowLook = ((ItemStack) st.get("bow", null)).clone();
            throwBow(p, bowLook);
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                boolean stillOut = st.get("bow", null) != null;
                restoreBow(p, st);
                // Fin normale des 30 secondes : l'arc revient a ses pieds et il le ramasse.
                if (stillOut && p.isOnline() && !p.isDead()) pickUpBow(p, bowLook);
                else removeGroundBow(p.getUniqueId());
            }, 20L * 30);
            return true;
        }

        // ------------------------------------------------ l'arc jete puis ramasse

        /** L'arc que chaque Takumi a jete au sol, le temps de la lame. */
        static final Map<UUID, org.bukkit.entity.ItemDisplay> GROUND_BOWS = new java.util.HashMap<>();

        static void removeGroundBow(UUID id) {
            var d = GROUND_BOWS.remove(id);
            if (d != null) d.remove();
        }

        /** L'arc, couche sur le sol et tourne de {@code yaw} degres, a {@code y} blocs de haut. */
        private static org.bukkit.util.Transformation lying(ItemStack look, float yaw, float tilt, float y) {
            var rot = new org.joml.Quaternionf().rotationY((float) Math.toRadians(yaw)).rotateX((float) Math.toRadians(90 - tilt));
            float size = 0.85f;
            // Le modele 3D du Yumi Fujin, droit dans son fichier : il penche pour se coucher comme l'image de l'arc.
            var model = com.kiokouwhite.crossfight.util.Models.of(look);
            if (model != null) { rot.mul(model.tilt()); size = model.scale(); }
            return new org.bukkit.util.Transformation(new org.joml.Vector3f(0, y, 0), rot, new org.joml.Vector3f(size, size, size), new org.joml.Quaternionf());
        }

        /** Le dessus du premier bloc plein sous ce point (au plus 8 blocs plus bas). */
        private static Location ground(Location from) {
            Block b = from.getBlock();
            for (int i = 0; i < 8 && b.isPassable(); i++) b = b.getRelative(0, -1, 0);
            Location l = from.clone();
            l.setY(b.isPassable() ? from.getY() : b.getY() + 1);
            l.setYaw(0); l.setPitch(0);
            return l;
        }

        /** Devant le joueur, un peu sur sa droite : la ou tombe sa main quand il se baisse. */
        private static Location inFront(Player p, double forward, double right) {
            Vector dir = p.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
            dir.normalize();
            Vector side = new Vector(-dir.getZ(), 0, dir.getX());
            return ground(p.getLocation().add(0, 0.5, 0).add(dir.multiply(forward)).add(side.multiply(right)));
        }

        /** Takumi leve son arc bien haut et le jette violemment au sol, ou il reste jusqu'a la fin de la lame. */
        private static void throwBow(Player p, ItemStack bowLook) {
            var puppet = com.kiokouwhite.crossfight.util.Puppet.show(p, "takumi", bowLook, "takumi_arc");
            if (puppet == null) return;
            puppet.pose("takumi_arc_leve", 4);
            puppet.endAfter(19, 4);
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                if (com.kiokouwhite.crossfight.util.Puppet.of(p) != puppet) return;
                puppet.pose("takumi_arc_jete", 2);
                if (!soundsReworked()) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.7f);
            }, 7L);
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                if (com.kiokouwhite.crossfight.util.Puppet.of(p) != puppet) return;
                // L'arc quitte sa main et va s'ecraser devant lui.
                Location hand = puppet.hand();
                puppet.held(null);
                Location spot = inFront(p, 1.0, 0.3);
                float yaw = (float) (Math.random() * 360), drop = (float) Math.max(0.1, hand.getY() - spot.getY());
                World w = p.getWorld();
                removeGroundBow(p.getUniqueId());
                var bow = w.spawn(spot, org.bukkit.entity.ItemDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setItemStack(bowLook.clone());
                    d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                    d.setTransformation(lying(bowLook, yaw - 60, 70, drop));
                    d.setViewRange(1.5f);
                });
                GROUND_BOWS.put(p.getUniqueId(), bow);
                // Chute, impact, rebond, puis il retombe a plat.
                int[] when = {2, 4, 7};
                float[][] step = {{yaw, 10, 0.03f}, {yaw + 45, 35, 0.4f}, {yaw + 80, 0, 0.03f}};
                for (int i = 0; i < when.length; i++) {
                    final int k = i;
                    Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                        if (!bow.isValid()) return;
                        bow.setInterpolationDelay(0);
                        bow.setInterpolationDuration(k == 0 ? 2 : 3);
                        bow.setTransformation(lying(bowLook, step[k][0], step[k][1], step[k][2]));
                    }, when[i]);
                }
                for (int hit : new int[]{4, 10}) {
                    final boolean first = hit == 4;
                    Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                        if (!bow.isValid()) return;
                        Location c = spot.clone().add(0, 0.1, 0);
                        if (!soundsReworked()) w.playSound(c, Sound.BLOCK_WOOD_BREAK, first ? 1.2f : 0.5f, first ? 0.6f : 0.9f);
                        if (first) {
                            if (!soundsReworked()) w.playSound(c, Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 0.6f, 1.3f);
                            w.spawnParticle(Particle.CRIT, c, 14, 0.25, 0.1, 0.25, 0.25);
                            w.spawnParticle(Particle.CLOUD, c, 5, 0.2, 0.05, 0.2, 0.03);
                            Block under = spot.clone().add(0, -0.5, 0).getBlock();
                            if (!under.isPassable()) w.spawnParticle(Particle.BLOCK, c, 18, 0.25, 0.05, 0.25, under.getBlockData());
                        }
                    }, hit);
                }
            }, 8L);
        }

        /** L'arc glisse jusqu'a ses pieds dans un souffle de vent (c'est l'arc du dieu du vent), il se baisse et l'attrape. */
        private static void pickUpBow(Player p, ItemStack bowLook) {
            var puppet = com.kiokouwhite.crossfight.util.Puppet.show(p, "takumi", null, "debout");
            if (puppet == null) { removeGroundBow(p.getUniqueId()); return; }
            puppet.rest("takumi_arc");
            puppet.pose("takumi_arc_ramasse", 4);
            puppet.endAfter(20, 2);
            World w = p.getWorld();
            Location spot = inFront(p, 0.67, 0.29);
            org.bukkit.entity.ItemDisplay old = GROUND_BOWS.get(p.getUniqueId());
            final org.bukkit.entity.ItemDisplay bow;
            if (old != null && old.isValid() && old.getWorld().equals(w)) {
                bow = old;
                w.spawnParticle(Particle.CLOUD, bow.getLocation().add(0, 0.2, 0), 8, 0.3, 0.1, 0.3, 0.05);
            } else {
                removeGroundBow(p.getUniqueId());
                bow = w.spawn(spot, org.bukkit.entity.ItemDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setItemStack(bowLook.clone());
                    d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                    d.setTransformation(lying(bowLook, (float) (Math.random() * 360), 0, 0.03f));
                    d.setViewRange(1.5f);
                });
                GROUND_BOWS.put(p.getUniqueId(), bow);
            }
            bow.setTeleportDuration(3);
            // L'arc revient dans un souffle de vent et il l'attrape (0,45 s) : ability.takumi_contre_retour.
            if (soundsReworked()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation(), "ability.takumi_contre_retour");
            else w.playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 0.8f, 1.7f);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || p.isDead() || !bow.isValid() || com.kiokouwhite.crossfight.util.Puppet.of(p) != puppet) {
                        removeGroundBow(p.getUniqueId());
                        cancel();
                        return;
                    }
                    if (t < 9) {
                        // L'arc file au ras du sol jusqu'a l'endroit ou sa main va se poser.
                        bow.teleport(inFront(p, 0.67, 0.29));
                        w.spawnParticle(Particle.CLOUD, bow.getLocation().add(0, 0.1, 0), 2, 0.15, 0.05, 0.15, 0.02);
                        return;
                    }
                    // Il le tient : l'arc quitte le sol pour sa main, et il se releve.
                    removeGroundBow(p.getUniqueId());
                    puppet.held(bowLook);
                    puppet.pose("takumi_arc", 4);
                    if (!soundsReworked()) w.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1f, 1.1f);
                    cancel();
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }

        /** Remet le Yumi Fujin a la place de la lame. */
        static void restoreBow(Player p, AbilityState st) {
            ItemStack bow = st.get("bow", null);
            st.remove("bow");
            st.set("lockedUntil", 0L);
            if (bow == null) return;
            var inv = p.getInventory();
            boolean placed = false;
            for (int i = 0; i < inv.getSize(); i++) {
                if (Items.tag(inv.getItem(i), TEMP_SWORD) != null) {
                    inv.setItem(i, bow);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                var left = inv.addItem(bow);
                if (!left.isEmpty()) inv.setItem(0, bow);
            }
            if (p.isOnline()) {
                refreshPower(p);
                Msg.actionBar(p, "<gray>Le Yumi Fujin est de retour.");
                if (!soundsReworked()) p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1.2f);
            }
        }

        @Override
        public void onUnequip(Player p, CfPlayer cf) {
            // Mort ou fin de partie pendant la lame : on remet l'arc pour que le prochain equipement soit propre.
            restoreBow(p, plugin().abilities().state(p, this));
            removeGroundBow(p.getUniqueId());
        }
    }

    static final class Vengeance extends ActiveAbility {
        Vengeance() {
            super("takumi_vengeance", "Vengeance", "Takumi tend les bras et ils s'embrasent : un niveau de Puissance par tranche de 3 coeurs perdus, pendant 5 secondes.",
                    Material.GLOWSTONE_DUST, 30);
        }

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            double max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
            int lostHearts = (int) Math.floor((max - p.getHealth()) / 2.0);
            int bonus = lostHearts / 3;
            if (bonus <= 0) {
                Msg.actionBar(p, "<red>Pas assez de coeurs perdus (3 minimum).");
                return false;
            }
            st.set("bonus", bonus);
            showFor(p, 100);
            refreshPower(p);
            Msg.actionBar(p, "<red>Vengeance : Puissance +" + bonus + " pendant 5 s");
            if (!soundsReworked()) p.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.6f);
            igniteArms(p);
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                st.set("bonus", 0);
                if (p.isOnline()) refreshPower(p);
            }, 100L);
            return true;
        }

        /** Les bras s'embrasent 6 ticks apres le lancement, la pose dure une seconde et demie. */
        private static final int IGNITE = 6, POSE = 30, DURATION = 100;

        /**
         * Takumi tend les bras devant lui et ils s'embrasent, du poing a l'epaule : seulement les bras.
         * Ils restent en feu tant que dure la Vengeance.
         */
        private static void igniteArms(Player p) {
            var puppet = com.kiokouwhite.crossfight.util.Puppet.show(p, "takumi", null, "debout");
            if (puppet != null) {
                puppet.pose("takumi_vengeance", 4);
                puppet.endAfter(POSE, 5);
            }
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    if (!p.isOnline() || p.isDead() || ++t > DURATION) { cancel(); return; }
                    World w = p.getWorld();
                    boolean posing = puppet != null && com.kiokouwhite.crossfight.util.Puppet.of(p) == puppet;
                    // Le son refait (ability.takumi_vengeance) suit deja le feu : il prend a 0,3 s et brule 5 s.
                    boolean vanilla = !soundsReworked();
                    if (t == IGNITE && vanilla) {
                        // Le feu prend aux poings.
                        w.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.1f, 0.8f);
                        w.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.7f, 0.7f);
                    }
                    if (t < IGNITE) return;
                    if (vanilla && t % 8 == 0) w.playSound(p.getLocation(), Sound.BLOCK_FIRE_AMBIENT, posing ? 1.0f : 0.5f, 1.0f);
                    for (boolean right : new boolean[]{true, false}) {
                        if (posing) {
                            // Pendant la pose : le feu remonte du poing vers l'epaule, puis tout le bras flambe.
                            double reach = Math.min(1.0, (t - IGNITE) / 8.0);
                            for (double f = 1.0; f >= 1.0 - reach * 0.9; f -= 0.12) {
                                Location at = puppet.armPoint(right, f);
                                w.spawnParticle(Particle.FLAME, at, 2, 0.05, 0.05, 0.05, 0.012);
                                if (Math.random() < 0.3) w.spawnParticle(Particle.SMALL_FLAME, at.clone().add(0, 0.12, 0), 1, 0.04, 0.04, 0.04, 0.01);
                            }
                            if (t == IGNITE) w.spawnParticle(Particle.LAVA, puppet.armPoint(right, 1.0), 3, 0.05, 0.05, 0.05);
                        } else if (t % 2 == 0) {
                            // Ensuite : ses bras, le long du corps, continuent de bruler.
                            Location feet = p.getLocation();
                            Vector dir = feet.getDirection().setY(0);
                            if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
                            dir.normalize();
                            Vector side = new Vector(-dir.getZ(), 0, dir.getX()).multiply(right ? 0.34 : -0.34);
                            for (double h = 0.75; h <= 1.3; h += 0.27) {
                                w.spawnParticle(Particle.FLAME, feet.clone().add(side).add(0, h, 0), 1, 0.04, 0.05, 0.04, 0.008);
                            }
                        }
                    }
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }
    }

    static final class Furie extends ActiveAbility {
        Furie() {
            super("takumi_furie", "Furie", "Takumi frappe le sol et s'embrase : un niveau de Puissance et Vitesse II pendant 10 secondes, mais il perd 5 coeurs.",
                    Material.BLAZE_POWDER, 10);
        }

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (p.getHealth() <= 10.0) {
                Msg.actionBar(p, "<red>Pas assez de vie pour Furie.");
                return false;
            }
            p.setHealth(p.getHealth() - 10.0);
            st.set("bonus", 1);
            refreshPower(p);
            Effects.give(p, PotionEffectType.SPEED, 1, 20 * 10);
            if (!soundsReworked()) p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.7f);
            strikeGround(p);
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                st.set("bonus", 0);
                if (p.isOnline()) refreshPower(p);
            }, 200L);
            return true;
        }

        /** Le coup part 8 ticks apres le lancement ; Takumi reste sur place le temps de frapper. */
        private static final int IMPACT = 8, HELD = 14;

        /**
         * Takumi leve le poing et frappe le sol : des flammes jaillissent de l'impact et l'engloutissent,
         * puis quelques-unes continuent de l'entourer tant que dure la Furie.
         */
        private static void strikeGround(Player p) {
            Effects.root(p, HELD);
            var puppet = com.kiokouwhite.crossfight.util.Puppet.show(p, "takumi", null, "debout");
            if (puppet != null) {
                puppet.pose("takumi_furie_leve", 3);
                puppet.endAfter(24, 5);
            }
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    if (!p.isOnline() || p.isDead() || ++t > 200) { cancel(); return; }
                    World w = p.getWorld();
                    Location feet = p.getLocation();
                    if (t == IMPACT - 2 && com.kiokouwhite.crossfight.util.Puppet.of(p) == puppet && puppet != null) puppet.pose("takumi_furie_frappe", 2);
                    if (t == IMPACT) {
                        // L'impact : le sol tremble et crache du feu.
                        Vector dir = feet.getDirection().setY(0);
                        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
                        Location fist = feet.clone().add(dir.normalize().multiply(0.6)).add(0, 0.1, 0);
                        if (!soundsReworked()) {
                            w.playSound(fist, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 0.6f);
                            w.playSound(fist, Sound.ITEM_FIRECHARGE_USE, 1.2f, 0.6f);
                            w.playSound(fist, Sound.ENTITY_BLAZE_SHOOT, 0.8f, 0.5f);
                        }
                        w.spawnParticle(Particle.EXPLOSION, fist, 1);
                        w.spawnParticle(Particle.LAVA, fist, 14, 0.4, 0.1, 0.4);
                        Block under = feet.clone().add(0, -0.5, 0).getBlock();
                        if (!under.isPassable()) w.spawnParticle(Particle.BLOCK, fist, 30, 0.6, 0.1, 0.6, under.getBlockData());
                    }
                    if (t >= IMPACT && t < IMPACT + 7) {
                        // L'onde de feu qui s'elargit au ras du sol.
                        double r = 0.5 + (t - IMPACT) * 0.4;
                        for (double a = 0; a < Math.PI * 2; a += Math.PI / 14) {
                            w.spawnParticle(Particle.FLAME, feet.clone().add(Math.cos(a) * r, 0.1, Math.sin(a) * r), 1, 0.03, 0.03, 0.03, 0.01);
                        }
                    }
                    if (t >= IMPACT && t < IMPACT + 26) {
                        // La colonne de flammes qui monte en vrille et l'engloutit.
                        int age = t - IMPACT;
                        double top = Math.min(2.6, 0.4 + age * 0.25);
                        for (int k = 0; k < 14; k++) {
                            double h = Math.random() * top, a = age * 0.7 + k * (Math.PI * 2 / 14) + h * 1.5;
                            double r = 0.75 - h * 0.12;
                            w.spawnParticle(Particle.FLAME, feet.clone().add(Math.cos(a) * r, h, Math.sin(a) * r), 1, 0.02, 0.02, 0.02, 0.015);
                        }
                        w.spawnParticle(Particle.FLAME, feet.clone().add(0, top * 0.5, 0), 10, 0.3, top * 0.35, 0.3, 0.03);
                        w.spawnParticle(Particle.SMALL_FLAME, feet.clone().add(0, top, 0), 4, 0.25, 0.15, 0.25, 0.02);
                        if (age % 5 == 0) w.spawnParticle(Particle.LAVA, feet.clone().add(0, 0.5, 0), 2, 0.4, 0.2, 0.4);
                        if (age % 6 == 0 && !soundsReworked()) w.playSound(feet, Sound.BLOCK_FIRE_AMBIENT, 1.2f, 0.8f);
                    } else if (t >= IMPACT + 26 && t % 3 == 0) {
                        // Ensuite : quelques flammes autour de lui, tant que dure la Furie.
                        w.spawnParticle(Particle.FLAME, feet.clone().add(0, 1, 0), 2, 0.3, 0.5, 0.3, 0.01);
                    }
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }
    }

    // ----------------------------------------------------------------- ultime

    static final class RayonDemoniaque extends UltimateAbility implements com.kiokouwhite.crossfight.ability.EnemyCastable {

        private static final int LENGTH = 30;
        private static final int HALF_WIDTH = 5;        // 10 blocs de large
        private static final int CHARGE_TICKS = 80;     // 4 secondes
        private static final int BLOCKS_PER_TICK = 3;   // le rayon jaillit en 10 ticks
        private static final int HOLD_TICKS = 16;
        private static final int FADE_PER_TICK = 4;
        private static final Particle.DustOptions PINK = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 120, 220), 1.6f);
        private static final Particle.DustOptions MAGENTA = new Particle.DustOptions(org.bukkit.Color.fromRGB(200, 40, 200), 2.2f);
        private static final Particle.DustOptions WHITE = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 240, 255), 1.0f);
        private static final Particle.DustOptions VIOLET = new Particle.DustOptions(org.bukkit.Color.fromRGB(150, 60, 225), 1.5f);
        private static final Particle.DustOptions DARK_VIOLET = new Particle.DustOptions(org.bukkit.Color.fromRGB(70, 15, 110), 1.9f);
        private static final Particle.DustOptions BLACK_ORB = new Particle.DustOptions(org.bukkit.Color.fromRGB(14, 4, 24), 2.6f);
        private static final Particle.DustOptions RED_EYE = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 20, 20), 0.45f);

        RayonDemoniaque() {
            super("takumi_ult", "Rayon Demoniaque",
                    "Takumi bande son arc 4 secondes puis un rayon de verre de 10 blocs de large jaillit sur 30 blocs dans la direction ou il regarde, infligeant 5 coeurs a tous les ennemis visibles sur son passage.",
                    Material.AMETHYST_SHARD);
        }

        @Override
        public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            charge(p, null, Effects.enemiesOf(p, null));
            return true;
        }

        @Override
        public boolean castOn(org.bukkit.entity.LivingEntity caster, Player target, AbilityState st) {
            charge(caster, target, Effects.enemiesOf(caster, target));
            return true;
        }

        /** L'arc que Takumi montre pendant l'ultime : le sien, meme s'il l'a jete au sol pour sa lame. */
        private static ItemStack shownBow(Player p) {
            for (ItemStack it : p.getInventory().getContents()) {
                if (it != null && "takumi".equals(Items.tag(it, AbilityEngine.WEAPON_KEY))) return it;
            }
            return new ItemStack(Material.BOW);
        }

        /**
         * Charge de 4 secondes puis tir. Avec une cible, le rayon part vers elle (direction figee au tir).
         * Comme dans Fire Emblem Fates : Takumi bande son arc, enveloppe de flammes violettes et d'orbes
         * noirs, les yeux rouges, pendant qu'un eclat blanc-rose pulse a la pointe de la fleche.
         */
        static void charge(org.bukkit.entity.LivingEntity p, org.bukkit.entity.LivingEntity target, java.util.function.Predicate<org.bukkit.entity.LivingEntity> isTarget) {
            Effects.give(p, PotionEffectType.SLOWNESS, 2, CHARGE_TICKS);
            Effects.say(p, "<light_purple>Rayon Demoniaque en charge...");
            final World w = p.getWorld();
            final Player player = p instanceof Player pl ? pl : null;
            final ItemStack bow = player == null ? null : shownBow(player).clone();
            final var drawn = bow == null ? null : com.kiokouwhite.crossfight.util.Models.of(bow);
            final var puppet = player == null ? null : com.kiokouwhite.crossfight.util.Puppet.show(player, "takumi", bow, "takumi_arc");
            if (puppet != null) {
                puppet.rest("takumi_arc");
                puppet.pose("takumi_rayon", 6);
                puppet.endAfter(CHARGE_TICKS + 34, 5);
            }
            new BukkitRunnable() {
                int ticks = 0;
                @Override public void run() {
                    if (!p.isValid() || p.isDead()) { cancel(); return; }
                    ticks++;
                    Location feet = p.getLocation();
                    Vector dir = feet.getDirection().setY(0);
                    if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 0, 1);
                    dir.normalize();
                    Vector side = new Vector(-dir.getZ(), 0, dir.getX());
                    double progress = ticks / (double) CHARGE_TICKS;
                    // L'energie rose converge vers la pointe de la fleche, devant l'arc.
                    Location tip = feet.clone().add(0, 1.32, 0).add(dir.clone().multiply(1.15));
                    double r = 2.5 - progress * 2.2;
                    for (int i = 0; i < 4; i++) {
                        double a = Math.random() * Math.PI * 2, b = Math.random() * Math.PI;
                        Location l = tip.clone().add(Math.sin(b) * Math.cos(a) * r, Math.cos(b) * r, Math.sin(b) * Math.sin(a) * r);
                        w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, ticks % 2 == 0 ? PINK : MAGENTA);
                    }
                    w.spawnParticle(Particle.DUST, tip, 2, 0.1, 0.1, 0.1, 0, WHITE);
                    // L'eclat blanc-rose qui pulse a la pointe, de plus en plus vite.
                    int pulse = progress < 0.5 ? 14 : progress < 0.8 ? 9 : 5;
                    if (ticks > 8 && ticks % pulse == 0) {
                        w.spawnParticle(Particle.FLASH, tip, 1, 0, 0, 0, 0, org.bukkit.Color.fromRGB(255, 215, 250));
                        w.spawnParticle(Particle.END_ROD, tip, 6, 0.05, 0.05, 0.05, 0.06 + progress * 0.08);
                        if (!soundsReworked()) w.playSound(tip, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 0.7f + (float) progress);
                    }
                    // Les flammes violettes qui l'enveloppent, en vrille.
                    for (int k = 0; k < 10; k++) {
                        double h = Math.random() * 2.3, a = ticks * 0.45 + k * (Math.PI * 2 / 10) + h * 1.4, rad = 0.85 - h * 0.1;
                        w.spawnParticle(Particle.DUST, feet.clone().add(Math.cos(a) * rad, h, Math.sin(a) * rad), 1, 0.03, 0.03, 0.03, 0,
                                k % 3 == 0 ? DARK_VIOLET : k % 3 == 1 ? VIOLET : MAGENTA);
                    }
                    w.spawnParticle(Particle.WITCH, feet.clone().add(0, 1, 0), 3, 0.45, 0.7, 0.45, 0);
                    if (ticks % 2 == 0) w.spawnParticle(Particle.PORTAL, feet.clone().add(0, 1, 0), 6, 0.5, 0.6, 0.5, 0.4);
                    // Les orbes noirs qui tournent autour de lui.
                    for (int k = 0; k < 4; k++) {
                        double a = ticks * 0.12 + k * Math.PI / 2, h = 0.6 + 1.2 * (0.5 + 0.5 * Math.sin(ticks * 0.07 + k * 1.7));
                        w.spawnParticle(Particle.DUST, feet.clone().add(Math.cos(a) * 1.7, h, Math.sin(a) * 1.7), 1, 0, 0, 0, 0, BLACK_ORB);
                    }
                    // Ses yeux rouges.
                    for (int k = -1; k <= 1; k += 2) {
                        w.spawnParticle(Particle.DUST, feet.clone().add(0, 1.63, 0).add(dir.clone().multiply(0.27)).add(side.clone().multiply(0.1 * k)), 1, 0, 0, 0, 0, RED_EYE);
                    }
                    if (ticks % 10 == 0 && !soundsReworked()) w.playSound(p.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 1f, 0.5f + ticks / 80f);
                    // Le modele 3D du Yumi Fujin : la corde se tend en trois temps pendant qu'il bande son arc.
                    if (drawn != null && (ticks == 6 || ticks == 11 || ticks == 16) && com.kiokouwhite.crossfight.util.Puppet.of(player) == puppet) {
                        puppet.heldLook(com.kiokouwhite.crossfight.util.Models.look(bow.clone(), drawn.name() + "_tire_" + (ticks / 5 - 1)));
                    }
                    if (ticks >= CHARGE_TICKS) {
                        cancel();
                        // Il lache la corde.
                        if (puppet != null && com.kiokouwhite.crossfight.util.Puppet.of(player) == puppet) {
                            puppet.pose("takumi_rayon_tir", 2);
                            if (drawn != null) puppet.heldLook(bow);
                        }
                        w.spawnParticle(Particle.FLASH, tip, 1, 0, 0, 0, 0, org.bukkit.Color.fromRGB(255, 240, 255));
                        fire(p, w, Effects.towards(p, target), isTarget);
                    }
                }
            }.runTaskTimer(plugin(), 0L, 1L);
        }

        private static void fire(org.bukkit.entity.LivingEntity p, World w, Vector dir, java.util.function.Predicate<org.bukkit.entity.LivingEntity> isTarget) {
            // Le rayon part exactement la ou Takumi regarde (a l'horizontale) : droit, en diagonale, ou entre les deux.
            final Vector axis = dir.clone().setY(0).normalize();
            final Vector side = new Vector(-axis.getZ(), 0, axis.getX());
            final Location origin = p.getEyeLocation().getBlock().getLocation(); // hauteur des yeux
            // Les blocs du rayon, ranges par tranche (distance le long de l'axe). Chaque case de la grille dont
            // le centre tombe dans le rectangle du rayon en fait partie : {x, z, ecart au centre en dixiemes}.
            final Map<Integer, List<int[]>> slices = new java.util.HashMap<>();
            {
                int ox = origin.getBlockX(), oz = origin.getBlockZ(), span = LENGTH + HALF_WIDTH + 2;
                for (int dx = -span; dx <= span; dx++) {
                    for (int dz = -span; dz <= span; dz++) {
                        // Le demi-bloc de decalage garde les 10 blocs de large d'avant quand le rayon est droit.
                        double along = dx * axis.getX() + dz * axis.getZ(), lat = Math.abs(dx * side.getX() + dz * side.getZ() - 0.5);
                        if (along <= 0.5 || along > LENGTH + 0.5 || lat >= HALF_WIDTH) continue;
                        slices.computeIfAbsent((int) Math.ceil(along - 0.5), k -> new ArrayList<>()).add(new int[]{ox + dx, oz + dz, (int) (lat * 10)});
                    }
                }
            }
            final Map<Block, BlockState> placed = new LinkedHashMap<>();
            final List<Block> order = new ArrayList<>();
            final List<UUID> hit = new ArrayList<>();
            Effects.root(p, 40);
            // Le rayon part : le tir (la corde lachee, le verre qui se forme, tient puis se dissout), entendu a 40 blocs.
            if (soundsReworked()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation(), "ability.takumi_ult_tir", 2.5f);
            else w.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_SHOOT, 1f, 0.5f);
            // Sa seconde replique.
            if (p instanceof Player tp) com.kiokouwhite.crossfight.util.Sounds.voice(tp, "takumi_ult_tir");
            if (!soundsReworked()) w.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.8f);

            new BukkitRunnable() {
                int tick = 0;
                int reach = 0;   // longueur deja construite
                int faded = 0;   // nombre de blocs deja retires

                @Override public void run() {
                    try {
                        tick++;
                        if (!p.isValid()) { restoreAll(); cancel(); return; }
                        if (reach < LENGTH) {
                            for (int i = 0; i < BLOCKS_PER_TICK && reach < LENGTH; i++) { reach++; buildSlice(reach); }
                            strike(reach);
                            Location front = origin.clone().add(0.5, 0.5, 0.5).add(axis.clone().multiply(reach));
                            w.spawnParticle(Particle.DUST, front, 30, Math.abs(side.getX()) * HALF_WIDTH + 0.5, 1.5, Math.abs(side.getZ()) * HALF_WIDTH + 0.5, 0, PINK);
                            w.spawnParticle(Particle.END_ROD, front, 6, Math.abs(side.getX()) * HALF_WIDTH, 1, Math.abs(side.getZ()) * HALF_WIDTH, 0.05);
                            if (reach % 6 == 0 && !soundsReworked()) w.playSound(front, Sound.BLOCK_GLASS_PLACE, 1f, 1.6f);
                        } else if (tick < LENGTH / BLOCKS_PER_TICK + HOLD_TICKS) {
                            // Le rayon reste allume : brume rose et etincelles le long du faisceau.
                            for (int i = 0; i < 6; i++) {
                                Location l = origin.clone().add(0.5, 0.5, 0.5).add(axis.clone().multiply(Math.random() * LENGTH))
                                        .add(side.clone().multiply(Math.random() * 2 * HALF_WIDTH - HALF_WIDTH)).add(0, Math.random() * 4 - 2, 0);
                                w.spawnParticle(Particle.DUST, l, 1, 0.3, 0.3, 0.3, 0, Math.random() < 0.5 ? PINK : MAGENTA);
                            }
                        } else {
                            // Dissolution depuis la base vers la pointe.
                            for (int i = 0; i < FADE_PER_TICK * HALF_WIDTH * 2 && faded < order.size(); i++) {
                                Block b = order.get(faded++);
                                BlockState state = placed.remove(b);
                                if (state != null) state.update(true, false);
                            }
                            if (faded >= order.size()) { restoreAll(); cancel(); }
                        }
                    } catch (Exception ex) {
                        plugin().getLogger().warning("Rayon Demoniaque interrompu : " + ex);
                        restoreAll();
                        cancel();
                    }
                }

                /** Une tranche du rayon : 10 de large, 3 de haut, coeur blanc, corps rose, bords magenta. */
                void buildSlice(int along) {
                    for (int[] cell : slices.getOrDefault(along, List.of())) {
                        double dist = cell[2] / 10.0; // 0 au centre, 5 au bord
                        for (int up = -1; up <= 1; up++) {
                            // Bords arrondis : pas de coins sur les couches haute et basse.
                            if (up != 0 && dist >= 4) continue;
                            Material m = (dist < 2 && up == 0) ? Material.WHITE_STAINED_GLASS
                                    : (dist < 3 && up == 0) || (dist < 2) ? Material.PINK_STAINED_GLASS
                                    : Material.MAGENTA_STAINED_GLASS;
                            Block b = w.getBlockAt(cell[0], origin.getBlockY() + up, cell[1]);
                            if (!(b.getType().isAir() || b.isReplaceable()) || placed.containsKey(b)) continue;
                            placed.put(b, b.getState());
                            order.add(b);
                            b.setType(m, false);
                        }
                    }
                }

                /** Les ennemis atteints par le front du rayon prennent 5 coeurs. */
                void strike(int reachNow) {
                    Location base = origin.clone().add(0.5, 0.5, 0.5);
                    for (org.bukkit.entity.LivingEntity enemy : Effects.within(base.clone().add(axis.clone().multiply(reachNow / 2.0)), reachNow / 2.0 + HALF_WIDTH + 2, isTarget)) {
                        if (enemy == p || hit.contains(enemy.getUniqueId())) continue;
                        Vector rel = enemy.getLocation().add(0, 1, 0).toVector().subtract(base.toVector());
                        double along = rel.dot(axis), lat = rel.dot(side);
                        if (along < 0.5 || along > reachNow + 0.5 || Math.abs(lat) > HALF_WIDTH + 0.5 || Math.abs(rel.getY()) > 4) continue;
                        if (!Effects.canSee(p, enemy)) continue;
                        hit.add(enemy.getUniqueId());
                        Effects.damage(enemy, 10.0, p);
                        enemy.getWorld().spawnParticle(Particle.DUST, enemy.getLocation().add(0, 1, 0), 30, 0.5, 0.8, 0.5, 0, WHITE);
                        if (soundsReworked()) com.kiokouwhite.crossfight.util.Sounds.at(enemy.getLocation().add(0, 1, 0), "ability.takumi_ult_impact");
                        else enemy.getWorld().playSound(enemy.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.7f);
                        Effects.say(enemy, "<light_purple>Frappe par le Rayon Demoniaque !");
                    }
                }

                void restoreAll() {
                    for (int i = order.size() - 1; i >= 0; i--) {
                        BlockState state = placed.remove(order.get(i));
                        if (state != null) state.update(true, false);
                    }
                    order.clear();
                    placed.clear();
                    Effects.unroot(p);
                }
            }.runTaskTimer(plugin(), 0L, 1L);
        }
    }
}
