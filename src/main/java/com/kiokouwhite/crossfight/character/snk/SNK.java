package com.kiokouwhite.crossfight.character.snk;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.CustomUse;
import com.kiokouwhite.crossfight.ability.ToggleAbility;
import com.kiokouwhite.crossfight.character.Licence;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.team.TeamSize;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Licence SHINGEKI NO KYOJIN : chaque personnage a un equipement tridimensionnel (un grappin)
 * avec une jauge de gaz de 100 qui baisse de 1 par seconde d'utilisation et remonte de 1 toutes les 2 secondes.
 */
public final class SNK {

    static final NamespacedKey HOOK = new NamespacedKey("crossfight", "snk_hook");
    static final Particle.DustOptions CABLE = new Particle.DustOptions(Color.fromRGB(190, 190, 200), 0.6f);
    static final Particle.DustOptions GAS = new Particle.DustOptions(Color.fromRGB(235, 235, 235), 1.2f);

    private SNK() {}

    public static Licence create() {
        Licence l = new Licence("snk", "SHINGEKI NO KYOJIN", TeamSize.TRIO,
                "Equipement tridimensionnel (grappin) avec une jauge de gaz de 100 : -1 par seconde d'utilisation, +1 toutes les 2 secondes.");
        Eren eren = new Eren();
        Mikasa mikasa = new Mikasa();
        Livai livai = new Livai();
        Armin armin = new Armin();
        l.add(eren); l.add(mikasa); l.add(livai); l.add(armin);
        l.listener(new Events());
        l.listener(eren);
        l.listener(mikasa);
        return l;
    }

    static CrossfightPlugin plugin() { return CrossfightPlugin.get(); }

    /** Les bruitages de la licence refaits selon la bible sont dans le pack : ils remplacent les sons de Minecraft. */
    static boolean reworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.snk_odm_vol"); }

    /** Un bruitage entendu par ce joueur seul : celui du pack s'il y est, sinon le son de Minecraft. */
    static void hear(Player p, String key, Sound fallback, float volume, float pitch) {
        if (com.kiokouwhite.crossfight.util.Sounds.has(key)) p.playSound(p.getLocation(), com.kiokouwhite.crossfight.util.Sounds.NS + ":" + key, org.bukkit.SoundCategory.PLAYERS, 1f, 1f);
        else p.playSound(p.getLocation(), fallback, volume, pitch);
    }

    // ------------------------------------------------------------------ equipe

    /** Allies en vie et en ligne du joueur (sans lui). */
    static List<Player> allies(Player p) {
        List<Player> out = new ArrayList<>();
        Team t = plugin().teams().teamOf(p);
        if (t == null) return out;
        for (Player m : t.onlineMembers()) {
            if (m == p) continue;
            CfPlayer cf = plugin().players().get(m);
            if (cf.isAlive() && !cf.isWaitingRespawn()) out.add(m);
        }
        return out;
    }

    /** L'Eren de l'equipe du joueur, s'il est en vie. */
    static Player erenOf(Player p) {
        for (Player m : allies(p)) {
            CfPlayer cf = plugin().players().get(m);
            if (cf.character() != null && "eren".equals(cf.character().id())) return m;
        }
        return null;
    }

    /** Moins de 5 coeurs. */
    static boolean isLow(Player p) { return p != null && p.getHealth() < 10.0; }

    // ------------------------------------------------------------ invincibilite

    static void invincible(Player p, long millis) { Effects.invincible(p, millis); }
    static boolean isInvincible(Entity e) { return Effects.isInvincible(e); }

    // ----------------------------------------------------------------- ruees

    static void rush(Player p, Location to, int ticks, Particle particle) { Effects.rush(p, to, ticks, particle); }

    /**
     * La pose de vol de l'equipement tridimensionnel : le buste couche vers l'avant, les deux bras rejetes en
     * arriere, une lame dans chaque main. Le pantin suit le joueur ; {@link #aim} l'oriente dans le sens du vol,
     * {@link #land} le fait se redresser. Null sans le modele du personnage dans le pack.
     */
    static com.kiokouwhite.crossfight.util.Puppet flight(Player p) {
        CfPlayer cf = plugin().players().get(p);
        if (cf.character() == null || Eren.isTitan(p)) return null;
        ItemStack blade = cf.character().createWeapon();
        if (blade == null) blade = new ItemStack(Material.IRON_SWORD);
        com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, cf.character().id(), blade, "snk_vol");
        if (pu == null) return null;
        pu.second(blade);
        pu.endAfter(70, 4);
        return pu;
    }

    /** Le pantin en vol regarde ou il va et suit la pente de sa trajectoire. */
    static void aim(com.kiokouwhite.crossfight.util.Puppet pu, Player p, Vector dir) {
        if (pu == null || com.kiokouwhite.crossfight.util.Puppet.of(p) != pu || dir.lengthSquared() < 1e-6) return;
        Location heading = p.getLocation().setDirection(dir);
        pu.face(heading.getYaw());
        // Il est deja couche vers l'avant : on ne suit qu'une partie de la pente, pour qu'il ne pique pas du nez.
        pu.spin(new Vector3f(1, 0, 0), Math.max(-35f, Math.min(35f, heading.getPitch() * 0.6f)), new Vector3f(0, 16, 0), 0);
    }

    /** Fin du vol : il se redresse. */
    static void land(Player p, com.kiokouwhite.crossfight.util.Puppet pu) {
        if (pu != null && com.kiokouwhite.crossfight.util.Puppet.of(p) == pu) pu.endAfter(1, 4);
    }

    /** Degats directs a soi-meme (ignorent l'armure), sans jamais tuer. */
    static void selfDamage(Player p, double amount) {
        double hp = Math.max(1.0, p.getHealth() - amount);
        p.setHealth(hp);
        p.damage(0.01);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.9f);
    }

    // ------------------------------------------------------------ equipement 3D

    enum Style { HAINE, MIKASA, TOUPIE, SOUTIEN }

    /**
     * L'equipement tridimensionnel : clic droit pour lancer un grappin ; la ou il s'accroche, le joueur
     * est tire a travers les airs. La jauge est le gaz. Chaque personnage y ajoute son style.
     */
    static class OdmGear extends ToggleAbility implements CustomUse, com.kiokouwhite.crossfight.ability.WeaponEffect {
        static final double RANGE = 30.0;
        final Style style;
        /** Ce que le style du personnage ajoute a ses lames et a son grappin : l'effet de son arme, dans le guide. */
        final String styleNote;
        @Override public String weaponEffect() { return styleNote; }

        OdmGear(Style style, String extra) {
            super("snk_odm", "Equipement tridimensionnel",
                    "Clic droit : lance un grappin a 30 blocs ; il s'accroche et te tire dans les airs (s'accroupir lache le cable). " + extra
                            + " Chaque utilisation depense 2 % de gaz, qui remonte de 1 % toutes les 2 secondes.",
                    Material.BOW, 0.0, 0.5);
            this.style = style;
            this.styleNote = extra;
        }

        @Override protected List<String> extraLore() { return List.of("", "<yellow>Clic droit : lancer le grappin"); }

        @Override public boolean onEnable(Player p, CfPlayer cf, AbilityState st) { return false; }
        @Override public void onDisable(Player p, CfPlayer cf, AbilityState st) { st.set("stop", true); }

        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            if (Eren.isTitan(p)) { Msg.actionBar(p, "<red>Un Titan n'utilise pas d'equipement tridimensionnel."); return true; }
            if (st.gauge() < 2) { Msg.actionBar(p, "<red>Plus de gaz !"); hear(p, "ability.snk_odm_vide", Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f); return true; }
            if (st.get("hooking", false) || st.isEnabled()) return true;
            fire(p, st);
            return true;
        }

        /** Le grappin n'a son bruitage que s'il part vraiment : pas pour un Titan, sans gaz, ni deja en vol. */
        @Override public String useSoundKey(Player p, AbilityState st) {
            if (!reworked()) return null;
            boolean fired = st.get("fired", false);
            st.set("fired", false);
            return fired ? null : "";
        }

        /** Le gaz que coute chaque utilisation (sur 100). */
        static final double COST = 2.0;

        void fire(Player p, AbilityState st) {
            // L'ultime de Livai : un equipement bien plus rapide (grappin et traction), qui ne depense pas de gaz.
            boolean pro = Livai.ultActive(p);
            if (!pro) st.setGauge(Math.max(0, st.gauge() - COST));
            Vector dir = p.getEyeLocation().getDirection();
            boolean reworked = reworked();
            st.set("fired", true);
            Arrow a = Effects.shootInstantArrow(p, p.getEyeLocation().add(dir.clone().multiply(0.5)), dir, pro ? 6.0 : 3.0, 0.0, !reworked);
            if (reworked) a.setHitSound(Sound.INTENTIONALLY_EMPTY);
            a.setGravity(false);
            a.setInvisible(true);
            a.getPersistentDataContainer().set(HOOK, PersistentDataType.BYTE, (byte) 1);
            ItemDisplay hook = a.getWorld().spawn(a.getLocation(), ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(Material.TRIPWIRE_HOOK));
                d.setTransformation(new Transformation(new Vector3f(0, 0, 0), new Quaternionf(), new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setPersistent(false);
            });
            a.addPassenger(hook);
            st.set("hooking", true);
            if (!reworked) {
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_DISPENSER_LAUNCH, 1f, 1.4f);
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1f, 1.6f);
            }
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!a.isValid() || t > (pro ? 6 : 12) || !p.isOnline()) {
                        hook.remove();
                        if (a.isValid()) a.remove();
                        st.set("hooking", false);
                        cancel();
                        return;
                    }
                    cable(p, a.getLocation());
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }

        /** Le grappin s'est accroche : sur une entite ou sur un bloc. */
        void onHit(Player p, CfPlayer cf, AbilityState st, ProjectileHitEvent e, Arrow a) {
            for (Entity pass : a.getPassengers()) pass.remove();
            st.set("hooking", false);
            Location where = a.getLocation();
            Entity hitEntity = e.getHitEntity();
            e.setCancelled(true);
            a.remove();
            if (hitEntity instanceof LivingEntity target && !target.isDead()) {
                if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(where, "ability.snk_odm_accroche");
                else p.getWorld().playSound(where, Sound.BLOCK_CHAIN_HIT, 1f, 1.2f);
                if (style == Style.HAINE && Effects.isEnemy(p, target) && Eren.haineReady(p, st)) { Eren.haineDash(p, st, target); return; }
                if (style == Style.SOUTIEN && Effects.isAlly(p, target) && Armin.soutienReady(p, st)
                        && target.getLocation().distance(p.getLocation()) <= 20) { Armin.soutienDash(p, st, target); return; }
                // Mikasa : accrocher un adversaire lui donne un palier de Mille Entailles (Style Traque) ou des Plaies (Style Deuil).
                if (style == Style.MIKASA && Effects.isEnemy(p, target)) Mikasa.hooked(p, st, target);
                // Pendant l'ultime de Livai, il attrape l'ennemi vise et le frappe en arrivant sur lui.
                Runnable strike = Livai.ultActive(p) && Effects.isEnemy(p, target) ? () -> Livai.proStrike(p, target) : null;
                pull(p, st, () -> target.isDead() ? null : target.getLocation().add(0, 1, 0), strike);
                return;
            }
            if (e.getHitBlock() == null) { st.set("stop", true); return; }
            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(where, "ability.snk_odm_accroche");
            else p.getWorld().playSound(where, Sound.BLOCK_CHAIN_HIT, 1f, 1.0f);
            Location anchor = where.clone();
            pull(p, st, () -> anchor);
        }

        /** Le joueur est tire vers l'ancre tant qu'il n'y est pas (ou tant qu'il a du gaz). */
        void pull(Player p, AbilityState st, Supplier<Location> anchor) { pull(p, st, anchor, null); }

        /** @param arrived ce qui se passe quand il atteint l'ancre (null : rien) ; pas appele si le vol est interrompu */
        void pull(Player p, AbilityState st, Supplier<Location> anchor, Runnable arrived) {
            boolean pro = Livai.ultActive(p);
            double speed = pro ? 3.2 : 1.35;
            if (pro) com.kiokouwhite.crossfight.util.Sounds.ability(p, "livai_ult_fonce");
            st.set("stop", false);
            st.setEnabled(true);
            Effects.softFallUntil(p, 5000);
            World w = p.getWorld();
            final boolean reworked = reworked();
            // La traction a son son, qui suit le joueur ; pendant l'ultime de Livai, c'est le sien (livai_ult_fonce).
            if (reworked && !pro) com.kiokouwhite.crossfight.util.Sounds.on(p, "ability.snk_odm_vol");
            else if (!reworked) w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_SHOOT, 0.8f, 1.6f);
            com.kiokouwhite.crossfight.util.Puppet fly = flight(p);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    try {
                        Location target = anchor.get();
                        // S'accroupir lache le cable (apres quelques ticks : un joueur accroupi peut quand meme tirer son grappin).
                        if (!p.isOnline() || p.isDead() || target == null || st.get("stop", false) || t > 60 || (t > 3 && p.isSneaking())) { stop(); return; }
                        Vector diff = target.toVector().subtract(p.getLocation().add(0, 1, 0).toVector());
                        double dist = diff.length();
                        if (dist < Math.max(2.0, speed)) { stop(); if (arrived != null) arrived.run(); return; }
                        Vector vel = diff.normalize().multiply(speed).add(new Vector(0, 0.06, 0));
                        p.setVelocity(vel);
                        aim(fly, p, vel);
                        cable(p, target);
                        if (t % 3 == 0) w.spawnParticle(Particle.DUST, p.getLocation().add(0, 0.8, 0), 3, 0.3, 0.2, 0.3, 0, GAS);
                        if (t % 5 == 0 && !reworked) w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_IDLE_AIR, 0.5f, 1.8f);
                    } catch (Exception ex) { stop(); }
                }
                void stop() {
                    st.setEnabled(false);
                    st.set("stop", false);
                    if (reworked && p.isOnline()) com.kiokouwhite.crossfight.util.Sounds.stop(p.getLocation(), 8, "ability.snk_odm_vol");
                    land(p, fly);
                    if (p.isOnline()) {
                        Vector v = p.getVelocity();
                        p.setVelocity(v.multiply(0.4));
                        Effects.softFallUntil(p, 5000);
                    }
                    cancel();
                }
            }.runTaskTimer(plugin(), 0L, 1L);
        }

        /** Le cable entre la main du joueur et le grappin. */
        static void cable(Player p, Location to) {
            Location from = p.getEyeLocation().add(0, -0.4, 0);
            Vector d = to.toVector().subtract(from.toVector());
            double len = d.length();
            if (len < 0.1) return;
            d.normalize();
            for (double x = 0; x < len; x += 0.7) p.getWorld().spawnParticle(Particle.DUST, from.clone().add(d.clone().multiply(x)), 1, 0, 0, 0, 0, CABLE);
        }
    }

    // ---------------------------------------------------------------- events

    static final class Events implements Listener {

        @EventHandler
        public void onHookHit(ProjectileHitEvent e) {
            if (!(e.getEntity() instanceof Arrow a) || !a.getPersistentDataContainer().has(HOOK)) return;
            if (!(a.getShooter() instanceof Player p)) { a.remove(); return; }
            CfPlayer cf = plugin().players().get(p);
            if (cf.character() == null || !(cf.character().ability("snk_odm") instanceof OdmGear gear)) { a.remove(); return; }
            gear.onHit(p, cf, plugin().abilities().state(p, gear), e, a);
        }

    }

    /** Boost "Force" nomme, pose ou retire selon une condition. */
    static void boostIf(Player p, String source, boolean on, Boosts.Boost boost) {
        boolean has = Boosts.get(p, source) != null;
        if (on && !has) Boosts.set(p, source, boost);
        else if (!on && has) Boosts.remove(p, source);
    }
}
