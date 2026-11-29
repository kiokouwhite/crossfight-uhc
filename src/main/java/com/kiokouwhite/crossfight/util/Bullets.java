package com.kiokouwhite.crossfight.util;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * "Balles" : une fleche invisible (physique et degats d'une fleche) habillee d'une
 * petite bille lumineuse qui la suit, avec une trainee de la meme couleur.
 */
public final class Bullets implements Listener {

    public static Arrow shoot(LivingEntity shooter, Vector dir, double speed, double damage, Material bullet, Color trail) {
        return shoot(shooter, dir, speed, damage, bullet, trail, true);
    }

    /** @param shootSound faux : sans le tir de fleche de Minecraft (l'arme joue son propre bruitage) */
    public static Arrow shoot(LivingEntity shooter, Vector dir, double speed, double damage, Material bullet, Color trail, boolean shootSound) {
        Arrow arrow = Effects.shootInstantArrow(shooter, shooter.getEyeLocation().add(dir.clone().multiply(0.5)), dir, speed, damage, shootSound);
        arrow.setInvisible(true);
        BlockDisplay bead = arrow.getWorld().spawn(arrow.getLocation(), BlockDisplay.class, d -> {
            d.setBlock(bullet.createBlockData());
            float s = 0.18f;
            d.setTransformation(new org.bukkit.util.Transformation(new Vector3f(-s / 2, -s / 2, -s / 2), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(trail);
            d.setPersistent(false);
        });
        return fly(arrow, bead, trail);
    }

    /**
     * Le meme tir, habille d'un objet au lieu d'une bille : couche le long du tir (un couteau de lancer), ou
     * toujours face a celui qui regarde (un orbe).
     */
    public static Arrow shoot(LivingEntity shooter, Vector dir, double speed, double damage, org.bukkit.inventory.ItemStack look, float size, boolean billboard, Color trail) {
        return shoot(shooter, dir, speed, damage, look, size, billboard, false, trail);
    }

    /** @param upright l'objet est une image d'effet dessinee debout (pointe en haut), pas une image d'objet en diagonale */
    public static Arrow shoot(LivingEntity shooter, Vector dir, double speed, double damage, org.bukkit.inventory.ItemStack look, float size, boolean billboard, boolean upright, Color trail) {
        return shoot(shooter, dir, speed, damage, look, size, billboard, upright, trail, true);
    }

    /** @param shootSound faux : sans le tir de fleche de Minecraft (la capacite joue son propre bruitage) */
    public static Arrow shoot(LivingEntity shooter, Vector dir, double speed, double damage, org.bukkit.inventory.ItemStack look, float size, boolean billboard, boolean upright, Color trail, boolean shootSound) {
        Arrow arrow = Effects.shootInstantArrow(shooter, shooter.getEyeLocation().add(dir.clone().multiply(0.5)), dir, speed, damage, shootSound);
        arrow.setInvisible(true);
        Location at = arrow.getLocation();
        at.setYaw(0);
        at.setPitch(0);
        org.bukkit.entity.ItemDisplay shown = Fx.show(at, look, size, billboard);
        if (!billboard) {
            Vector up = new Vector(0, 1, 0);
            shown.setTransformation(new org.bukkit.util.Transformation(new Vector3f(), upright ? Fx.upright(dir, up) : Fx.along(dir, up), new Vector3f(size, size, size), new Quaternionf()));
        }
        return fly(arrow, shown, trail);
    }

    /** L'habillage suit la fleche, laisse une trainee de sa couleur, et disparait avec elle. */
    private static Arrow fly(Arrow arrow, Display bead, Color trail) {
        arrow.addPassenger(bead);
        Particle.DustOptions dust = new Particle.DustOptions(trail, 0.9f);
        new BukkitRunnable() {
            int ticks = 0;
            Location last = arrow.getLocation();
            @Override public void run() {
                ticks++;
                // On laisse au moins deux ticks a la fleche pour que l'impact soit signale (tirs rases vers le sol).
                if (!arrow.isValid() || ticks > 60 || (ticks > 2 && (arrow.isOnGround() || arrow.isInBlock()))) {
                    bead.remove();
                    if (arrow.isValid()) arrow.remove();
                    cancel();
                    return;
                }
                Location now = arrow.getLocation();
                Vector step = now.toVector().subtract(last.toVector());
                double len = step.length();
                if (len > 0.01) {
                    step.normalize();
                    for (double d = 0; d < len; d += 0.4) arrow.getWorld().spawnParticle(Particle.DUST, last.clone().add(step.clone().multiply(d)), 1, 0, 0, 0, 0, dust);
                }
                last = now;
            }
        }.runTaskTimer(CrossfightPlugin.get(), 0L, 1L);
        return arrow;
    }

    private static final org.bukkit.NamespacedKey HIT_ENTITY = new org.bukkit.NamespacedKey("crossfight", "balle_son_cible");
    private static final org.bukkit.NamespacedKey HIT_BLOCK = new org.bukkit.NamespacedKey("crossfight", "balle_son_decor");

    /**
     * Les impacts de cette balle ont leurs bruitages (sons du pack) : sur une creature, dans le decor. Le bruit
     * d'impact de la fleche de Minecraft est alors retire. Sans le pack, rien ne change.
     */
    public static void hitSounds(Arrow a, String onEntity, String onBlock) {
        if (!Sounds.has(onEntity) && !Sounds.has(onBlock)) return;
        a.setHitSound(org.bukkit.Sound.INTENTIONALLY_EMPTY);
        var pdc = a.getPersistentDataContainer();
        pdc.set(HIT_ENTITY, org.bukkit.persistence.PersistentDataType.STRING, onEntity);
        pdc.set(HIT_BLOCK, org.bukkit.persistence.PersistentDataType.STRING, onBlock);
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Arrow a) || !a.isInvisible()) return;
        for (var passenger : a.getPassengers()) if (passenger instanceof Display) passenger.remove();
        var pdc = a.getPersistentDataContainer();
        String sound = e.getHitEntity() != null ? pdc.get(HIT_ENTITY, org.bukkit.persistence.PersistentDataType.STRING)
                : e.getHitBlock() != null ? pdc.get(HIT_BLOCK, org.bukkit.persistence.PersistentDataType.STRING) : null;
        if (sound != null) Sounds.at(a.getLocation(), sound);
        if (e.getHitEntity() != null) {
            a.getWorld().spawnParticle(Particle.CRIT, a.getLocation(), 8, 0.2, 0.2, 0.2, 0.1);
        }
        // Une balle ne reste pas plantee dans le decor.
        org.bukkit.Bukkit.getScheduler().runTask(CrossfightPlugin.get(), () -> { if (a.isValid()) a.remove(); });
    }
}
