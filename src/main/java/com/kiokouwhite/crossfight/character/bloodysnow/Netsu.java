package com.kiokouwhite.crossfight.character.bloodysnow;

import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.CustomUse;
import com.kiokouwhite.crossfight.ability.SwitchAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.character.duo.Synergy;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Stealth;
import com.kiokouwhite.crossfight.util.Weapons;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Netsu Lewis - Voie de la Destruction. Papillons, dashs et lancer d'arme.
 */
public final class Netsu extends Character implements Listener {

    static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(255, 170, 220), 0.8f);

    public Netsu() {
        super("netsu", "Netsu Lewis", Voie.DESTRUCTION, Material.PINK_PETALS);
        addAbility(new Crawnatus().bindToWeapon());
        addAbility(new NueeDePapillons());
        addAbility(new AilesEphemeres());
        addAbility(new JeteeEclatante());
        addAbility(Synergy.ITEM);
        setUltimate(new VisionTrigonometrique());
    }

    /** Revenue en jeu (les cartes sont oubliees au depart) : la carte du mode de Crawnatus se rouvre. */
    @org.bukkit.event.EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent e) {
        Player p = e.getPlayer();
        org.bukkit.Bukkit.getScheduler().runTaskLater(BloodySnow.plugin(), () -> {
            CfPlayer cf = BloodySnow.plugin().players().get(p);
            if (!p.isOnline() || cf == null || cf.character() != this) return;
            if (ability("netsu_crawnatus") instanceof Crawnatus c) c.apply(p, BloodySnow.plugin().abilities().state(p, c).mode());
        }, 20L);
    }

    /** La carte de Crawnatus ne dit que le mode en cours : "o" offensif, "d" defensif (tools/build_actifs.py). */
    @Override
    public String hudActiveVariant(Player p, String abilityId) {
        // La Nuee, le clone mort : la carte ne porte plus que la consigne du retour.
        if ("netsu_papillons".equals(abilityId))
            return com.kiokouwhite.crossfight.util.Sounds.has("actif.netsu.v") && BloodySnow.plugin().abilities().state(p, ability(abilityId)).get("swarm", false) ? "v" : "";
        if (!"netsu_crawnatus".equals(abilityId) || !com.kiokouwhite.crossfight.util.Sounds.has("actif.netsu.o")) return "";
        return BloodySnow.plugin().abilities().state(p, ability(abilityId)).mode() == 0 ? "o" : "d";
    }

    @Override
    public boolean hudActiveNeedsText(String abilityId, String variant) { return "netsu_papillons".equals(abilityId) && "v".equals(variant); }

    @Override
    public ItemStack createWeapon() {
        return Weapons.melee(Material.DIAMOND_SWORD, 9.0, "<light_purple><bold>Crawnatus", List.of("<gray>9 dmg."));
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Crawnatus : mode offensif (Speed II) ou defensif (portee 3.5)",
                "<white>Nuee de Papillons : un clone de 4 coeurs, puis vol en papillons",
                "<white>Ailes Ephemeres : 3 dashs de 4 blocs",
                "<white>Jetee Eclatante : lance Crawnatus, Cecite 3 s",
                "<light_purple>Ultime : Vision Trigonometrique, distances et teleportation sur les ennemis");
    }

    static void butterflies(World w, Location c, int n) {
        w.spawnParticle(Particle.CHERRY_LEAVES, c, n, 0.5, 0.6, 0.5, 0.02);
        w.spawnParticle(Particle.DUST, c, n / 2, 0.5, 0.6, 0.5, 0, PINK);
    }

    // ------------------------------------------------------------------ arme

    /** Intervertible : offensif = Speed II, defensif = portee de 3.5 blocs. */
    static final class Crawnatus extends SwitchAbility {
        Crawnatus() { super("netsu_crawnatus", "Crawnatus", "Clic droit : alterne entre le mode offensif (Speed II) et le mode defensif (portee de frappe de 3.5 blocs).", Material.DIAMOND_SWORD, List.of("Offensif", "Defensif")); }
        @Override public List<String> weaponLore() { return List.of("<light_purple>Clic droit : <gray>mode offensif (Speed II) / defensif (portee 3.5)"); }
        @Override public void onEquip(Player p, CfPlayer cf) { apply(p, BloodySnow.plugin().abilities().state(p, this).mode()); }
        @Override public void onUnequip(Player p, CfPlayer cf) { Boosts.remove(p, "netsu_mode"); BloodySnow.setReach(p, "netsu_mode", null); com.kiokouwhite.crossfight.hud.InfluenceHud.selfDrop(p, this); }
        @Override public void onSwitch(Player p, CfPlayer cf, AbilityState st, int oldMode, int newMode) { apply(p, newMode); }
        void apply(Player p, int mode) {
            // Sa carte, en haut a gauche, dit le mode en cours : celle de l'autre mode s'en va, la nouvelle reste tant
            // que le mode ne change pas.
            com.kiokouwhite.crossfight.hud.InfluenceHud.selfDrop(p, this);
            final AbilityState state = BloodySnow.plugin().abilities().state(p, this);
            final CfPlayer owner = BloodySnow.plugin().players().get(p);
            showWhile(p, () -> state.mode() == mode && owner != null && owner.character() instanceof Netsu);
            if (mode == 0) { Boosts.set(p, "netsu_mode", new Boosts.Boost(0, 2, 0, 0)); BloodySnow.setReach(p, "netsu_mode", null); }
            else { Boosts.remove(p, "netsu_mode"); BloodySnow.setReach(p, "netsu_mode", 3.5); }
            if (!BloodySnow.reworked()) p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 1f, mode == 0 ? 1.6f : 0.8f);
        }
    }

    // ---------------------------------------------------------------- pouvoirs

    /**
     * Netsu incarne un clone de 4 coeurs : les degats qu'elle recoit vont au clone. Quand il est tue,
     * elle s'envole en nuee de papillons (invisible, intouchable, en vol) et re-clique pour reapparaitre la ou elle se trouve.
     */
    static final class NueeDePapillons extends ActiveAbility implements CustomUse {
        NueeDePapillons() { super("netsu_papillons", "Nuee de Papillons", "Netsu incarne un clone de 4 coeurs pendant 30 secondes : les coups qu'elle recoit frappent le clone. Quand il est tue, elle s'envole en nuee de papillons (10 s) et un clic droit la fait reapparaitre la ou elle se trouve.", Material.PINK_PETALS, 60); }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            st.set("cloneHp", 8.0);
            st.set("cloneUntil", System.currentTimeMillis() + 30000L);
            st.set("swarm", false);
            com.kiokouwhite.crossfight.hud.EffectHud.veil(p, 600);      // elle regarde le monde depuis ailleurs, a travers un ecran
            World w = p.getWorld();
            butterflies(w, p.getLocation().add(0, 1, 0), 40);
            flock(p.getLocation(), 10);
            // Tant qu'elle incarne le clone, des papillons 3D volettent autour d'elle.
            new BukkitRunnable() {
                @Override public void run() {
                    if (!p.isOnline() || System.currentTimeMillis() > st.get("cloneUntil", 0L)) { cancel(); return; }
                    flock(p.getLocation(), 2);
                }
            }.runTaskTimer(BloodySnow.plugin(), 10L, 10L);
            if (!BloodySnow.reworked()) w.playSound(p.getLocation(), Sound.ENTITY_ALLAY_AMBIENT_WITHOUT_ITEM, 1f, 1.5f);
            Msg.actionBar(p, "<light_purple>Nuee de Papillons : clone de 4 coeurs (30 s)");
            return true;
        }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            if (st.get("swarm", false)) return "<light_purple>Papillons <white>clic : reapparaitre";
            if (System.currentTimeMillis() < st.get("cloneUntil", 0L)) return "<light_purple>Clone <white>" + String.format(java.util.Locale.US, "%.1f", st.get("cloneHp", 0.0) / 2) + " coeur(s)";
            return null;
        }
        /** Sur son icone : les secondes qu'elle peut encore rester dans le clone. */
        @Override public int itemActive(Player p, CfPlayer cf, AbilityState st) {
            long until = st.get("cloneUntil", 0L);
            return (int) Math.max(0, Math.ceil((until - System.currentTimeMillis()) / 1000.0));
        }
        /** Le clic qui la fait reapparaitre : son son est joue a l'arrivee (land). */
        @Override public String useSoundKey(Player p, AbilityState st) { return BloodySnow.reworked() ? "" : null; }
        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            if (!st.get("swarm", false)) return false;
            land(p, st, p.getLocation());       // la ou elle se trouve : elle a vole jusque-la, elle ne vise rien
            return true;
        }
        @Override public void onDamaged(Player victim, EntityDamageEvent e, AbilityState st) {
            if (st.get("swarm", false)) { e.setCancelled(true); return; }
            if (System.currentTimeMillis() > st.get("cloneUntil", 0L)) return;
            double hp = st.get("cloneHp", 0.0) - e.getFinalDamage();
            e.setCancelled(true);
            butterflies(victim.getWorld(), victim.getLocation().add(0, 1, 0), 6);
            flock(victim.getLocation(), 3);
            if (hp > 0) {
                st.set("cloneHp", hp);
                if (BloodySnow.reworked()) com.kiokouwhite.crossfight.util.Sounds.on(victim, "ability.netsu_clone_coup");
                return;
            }
            // Le clone meurt : Netsu s'envole.
            st.set("cloneUntil", 0L);
            com.kiokouwhite.crossfight.hud.EffectHud.veil(victim, 0);
            com.kiokouwhite.crossfight.hud.EffectHud.crack(victim, 200);      // son ecran se fend, le temps du vol
            st.set("swarm", true);
            st.set("swarmUntil", System.currentTimeMillis() + 10000L);
            com.kiokouwhite.crossfight.hud.InfluenceHud.selfDrop(victim, this);      // la carte qui suit sera celle de la consigne
            Effects.give(victim, PotionEffectType.INVISIBILITY, 0, 200);      // 10 s, comme le vol : la carte en haut a gauche les decompte
            Stealth.hideArmorOnly(victim);
            victim.setAllowFlight(true); victim.setFlying(true);
            Effects.noFallUntil(victim, 15000);
            World w = victim.getWorld();
            if (!BloodySnow.reworked()) w.playSound(victim.getLocation(), Sound.ENTITY_ALLAY_DEATH, 1f, 1.4f);
            butterflies(w, victim.getLocation().add(0, 1, 0), 80);
            flock(victim.getLocation(), 14);
            burst(victim.getLocation());
            Msg.actionBar(victim, "<light_purple>Le clone est tombe : fais un clic droit pour retourner dans le monde reel.");
            com.kiokouwhite.crossfight.util.Sounds.ability(victim, "netsu_papillons_fin");
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!victim.isOnline() || !st.get("swarm", false)) { cancel(); return; }
                    butterflies(w, victim.getLocation().add(0, 1, 0), 4);
                    if (t % 4 == 0) flock(victim.getLocation(), 2);      // la nuee qu'elle est devenue
                    if (t >= 200) { land(victim, st, victim.getLocation()); cancel(); }
                }
            }.runTaskTimer(BloodySnow.plugin(), 1L, 1L);
        }
        static void land(Player p, AbilityState st, Location to) {
            st.set("swarm", false);
            com.kiokouwhite.crossfight.hud.EffectHud.crack(p, 0);
            if (p.getGameMode() == org.bukkit.GameMode.SURVIVAL || p.getGameMode() == org.bukkit.GameMode.ADVENTURE) { p.setFlying(false); p.setAllowFlight(false); }
            Effects.noFallUntil(p, 5000);
            p.teleport(to);
            // Elle sort d'une faille spatio-temporelle qu'elle ouvre de ses mains. On ne voit d'abord que ses mains :
            // elles sortent d'une fente fine et la saisissent (RIFT_GRAB ticks), l'ecartent (RIFT_OPEN) ; puis le
            // reste de son corps parait et elle sort de la faille en marchant (RIFT_WALK), et la faille se referme
            // dans son dos. Avec son modele articule (pack complet) ; sinon elle traverse sans les gestes.
            Vector ahead = to.getDirection().setY(0);
            if (ahead.lengthSquared() < 1e-6) ahead = new Vector(0, 0, 1);
            final Vector front = ahead.normalize();
            rift(to.clone().add(front.clone().multiply(0.55)), to.getYaw(), p);
            com.kiokouwhite.crossfight.hud.EffectHud.rift(p);
            p.removePotionEffect(PotionEffectType.INVISIBILITY);
            com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, "netsu", null, "debout");
            if (pu != null) { pu.only("arm_r", "arm_l"); pu.pose("netsu_faille_prise", 4); pu.endAfter(RIFT_GRAB + RIFT_OPEN + RIFT_WALK + 3, 6); }
            if (pu != null) pu.pin(to);
            org.bukkit.util.RayTraceResult wall = to.getWorld().rayTraceBlocks(to.clone().add(0, 1, 0), front, RIFT_STEP + 0.4, org.bukkit.FluidCollisionMode.NEVER, true);
            final double reach = wall == null ? RIFT_STEP : Math.max(0, wall.getHitPosition().distance(to.toVector().add(new Vector(0, 1, 0))) - 0.4);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || st.get("swarm", false)) { cancel(); return; }
                    com.kiokouwhite.crossfight.util.Puppet now = com.kiokouwhite.crossfight.util.Puppet.of(p);
                    if (t == RIFT_GRAB && now != null) now.pose("netsu_faille_ouvre", RIFT_OPEN);
                    int walk = t - (RIFT_GRAB + RIFT_OPEN + 1);
                    if (walk < 0) return;
                    // La faille est ouverte : tout son corps parait derriere elle, et elle la franchit en deux pas.
                    if (walk == 0 && now != null) { now.only(); now.pose("netsu_faille_sort", 3); }
                    if (walk == RIFT_WALK / 2 && now != null) now.pose("netsu_faille_pas", 4);
                    // Son modele avance de lui-meme a travers la faille (RIFT_STEP blocs en tout, moins si un mur l'arrete) ;
                    // elle est poussee du meme pas, et recalee a l'arrivee si elle n'a pas suivi.
                    double far = reach * Math.min(1.0, (double) walk / RIFT_WALK);
                    if (now != null) now.pin(to.clone().add(front.clone().multiply(far)));
                    p.setVelocity(front.clone().multiply(reach / RIFT_WALK).setY(p.getVelocity().getY()));
                    if (walk >= RIFT_WALK) {
                        Location end = to.clone().add(front.clone().multiply(reach));
                        end.setYaw(p.getLocation().getYaw()); end.setPitch(p.getLocation().getPitch());
                        if (p.getLocation().distanceSquared(end) > 0.36) p.teleport(end);
                        cancel();
                    }
                }
            }.runTaskTimer(BloodySnow.plugin(), 1L, 1L);
            butterflies(p.getWorld(), to.clone().add(0, 1, 0), 50);
            flock(to, 10);
            if (BloodySnow.reworked()) com.kiokouwhite.crossfight.util.Sounds.at(to.clone().add(0, 1, 0), "ability.netsu_papillons_retour");
            else p.getWorld().playSound(to, Sound.ENTITY_ALLAY_ITEM_GIVEN, 1f, 1.2f);
            Msg.actionBar(p, "<light_purple>Netsu reapparait !");
        }
        /** La faille : une fente fine pendant RIFT_GRAB ticks (ses mains en sortent et la saisissent), RIFT_OPEN pour
         *  s'ouvrir sous ses mains, RIFT_HOLD ouverte (elle en sort en RIFT_WALK ticks), RIFT_CLOSE pour se refermer. */
        static final int RIFT_GRAB = 10, RIFT_OPEN = 6, RIFT_WALK = 10, RIFT_HOLD = 15, RIFT_CLOSE = 5;
        /** Les blocs qu'elle parcourt en sortant de la faille (la faille est a 0,55 bloc devant elle). */
        static final double RIFT_STEP = 1.5;
        /** Ses lueurs, du coeur vers le bord : le bleu, le violet et le rouge des failles du monde (game/Structures). */
        private static final Material[] RIFT_GLOW = {Material.BLUE_STAINED_GLASS, Material.PURPLE_STAINED_GLASS, Material.RED_STAINED_GLASS};

        /**
         * Une dechirure dans l'air, debout, face a {@code yaw} : une fente noire en zigzag, haute de 2,6 blocs, large au
         * milieu et pointue aux deux bouts, ourlee de trois lueurs de verre (bleu, violet, rouge) de plus en plus larges.
         * D'abord un simple trait noir, elle s'ouvre, tient, puis se referme et disparait. Des affichages, aucun bloc pose.
         * {@code owner} ne la voit pas dans le monde quand son ecran la lui montre.
         */
        static void rift(Location feet, float yaw, Player owner) {
            World w = feet.getWorld();
            Location at = feet.clone(); at.setYaw(yaw); at.setPitch(0);
            java.util.Random r = new java.util.Random();
            int slices = 10; float height = 2.6f, each = height / slices;
            List<Display> parts = new java.util.ArrayList<>();
            List<Transformation> open = new java.util.ArrayList<>(), shut = new java.util.ArrayList<>();
            float drift = 0f;
            for (int i = 0; i < slices; i++) {
                float mid = (i + 0.5f) / slices, wide = 0.95f * (float) Math.pow(Math.sin(Math.PI * mid), 0.8);
                drift = Math.max(-0.22f, Math.min(0.22f, drift + (r.nextFloat() - 0.5f) * 0.3f));     // le zigzag
                Quaternionf tilt = new Quaternionf().rotateZ((r.nextFloat() - 0.5f) * 0.5f);
                Vector3f centre = new Vector3f(drift, -0.1f + (i + 0.5f) * each, 0f);
                for (int layer = 0; layer <= RIFT_GLOW.length; layer++) {
                    Material block = layer == 0 ? Material.BLACK_CONCRETE : RIFT_GLOW[layer - 1];
                    float lw = wide * (1f + 0.32f * layer) + (layer == 0 ? 0f : 0.05f), lh = each * (layer == 0 ? 1.25f : 1.25f + 0.12f * layer);
                    float depth = layer == 0 ? 0.04f : 0.015f, back = -0.012f * layer;
                    Vector3f size = new Vector3f(lw, lh, depth), flat = new Vector3f(layer == 0 ? 0.05f : 0f, lh, depth);      // fermee : un trait noir
                    Vector3f c = new Vector3f(centre).add(0f, 0f, back);
                    open.add(new Transformation(new Vector3f(c).sub(tilt.transform(new Vector3f(size).mul(0.5f))), tilt, size, new Quaternionf()));
                    Transformation closed = new Transformation(new Vector3f(c).sub(tilt.transform(new Vector3f(flat).mul(0.5f))), tilt, flat, new Quaternionf());
                    shut.add(closed);
                    parts.add(w.spawn(at, BlockDisplay.class, d -> {
                        d.setBlock(block.createBlockData());
                        d.setTransformation(closed);
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setPersistent(false);
                    }));
                    // Elle a le nez dessus : a la premiere personne, c'est son ecran qui montre la faille s'ouvrir
                    // (EffectHud.rift, "overlay.faille" du pack complet), pas ces pieces de verre collees a ses yeux.
                    if (owner != null && com.kiokouwhite.crossfight.util.Sounds.has("overlay.faille")) owner.hideEntity(BloodySnow.plugin(), parts.get(parts.size() - 1));
                }
            }
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (t == RIFT_GRAB || t == RIFT_GRAB + RIFT_OPEN + RIFT_HOLD) {
                        boolean opening = t == RIFT_GRAB;
                        for (int k = 0; k < parts.size(); k++) {
                            Display d = parts.get(k);
                            if (!d.isValid()) continue;
                            d.setInterpolationDelay(0); d.setInterpolationDuration(opening ? RIFT_OPEN : RIFT_CLOSE);
                            d.setTransformation(opening ? open.get(k) : shut.get(k));
                        }
                    }
                    if (t >= 1 + RIFT_GRAB + RIFT_OPEN + RIFT_HOLD + RIFT_CLOSE) { for (Display d : parts) d.remove(); cancel(); }
                }
            }.runTaskTimer(BloodySnow.plugin(), 1L, 1L);
        }

        @Override public void onUnequip(Player p, CfPlayer cf) {
            AbilityState st = BloodySnow.plugin().abilities().state(p, this);
            if (st.get("swarm", false)) { st.set("swarm", false); p.removePotionEffect(PotionEffectType.INVISIBILITY); if (p.getGameMode() == org.bukkit.GameMode.SURVIVAL) { p.setFlying(false); p.setAllowFlight(false); } }
            st.set("cloneUntil", 0L);
            com.kiokouwhite.crossfight.hud.EffectHud.veil(p, 0);
            com.kiokouwhite.crossfight.hud.EffectHud.crack(p, 0);
        }
    }

    static final class AilesEphemeres extends ActiveAbility implements CustomUse {
        static final int MAX = 3; static final long RELOAD_MS = 5000L;
        /** Ses poses pendant le dash (poses.txt, "netsu_ailes_<nom>"). */
        static final String[] POSES = {"arabesque", "reverence", "pirouette", "baiser", "victoire"};
        AilesEphemeres() { super("netsu_ailes", "Ailes Ephemeres", "3 dashs de 4 blocs, un dash revient toutes les 5 secondes.", Material.FEATHER, 0); }
        int count(AbilityState st) {
            int b = st.get("n", MAX); long last = st.get("reloadAt", 0L); long now = System.currentTimeMillis();
            if (b < MAX) { if (last == 0L) st.set("reloadAt", now); else while (b < MAX && now - last >= RELOAD_MS) { b++; last += RELOAD_MS; } st.set("n", b); st.set("reloadAt", b >= MAX ? 0L : last); }
            return b;
        }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) { int b = count(st); return "<light_purple>Ailes " + "●".repeat(b) + "<dark_gray>" + "●".repeat(MAX - b); }
        @Override public int itemWait(Player p, CfPlayer cf, AbilityState st) { int b = count(st); return chargeWait(b, st.get("reloadAt", 0L) + RELOAD_MS); }
        /** Sur son icone : les dashs qu'il reste, en haut a gauche, et le temps avant le prochain, en bas a droite. */
        @Override public int itemCharges(Player p, CfPlayer cf, AbilityState st) { return count(st); }
        @Override public int itemReload(Player p, CfPlayer cf, AbilityState st) {
            return count(st) >= MAX ? 0 : (int) Math.max(1, Math.ceil((st.get("reloadAt", 0L) + RELOAD_MS - System.currentTimeMillis()) / 1000.0));
        }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }
        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            int b = count(st);
            if (b <= 0) { Msg.actionBar(p, "<red>Plus de dash."); return true; }
            if (b == MAX) st.set("reloadAt", System.currentTimeMillis());
            st.set("n", b - 1);
            // Le dash part du cote des touches tenues (gauche, droite, arriere, les diagonales) ; sans touche, devant elle.
            double yaw = Math.toRadians(p.getLocation().getYaw());
            Vector front = new Vector(-Math.sin(yaw), 0, Math.cos(yaw)), left = new Vector(front.getZ(), 0, -front.getX());
            org.bukkit.Input in = p.getCurrentInput();
            // Pas de touches a lire (un mannequin sans testeur) : droit devant.
            Vector dir = in == null ? front : front.clone().multiply((in.isForward() ? 1 : 0) - (in.isBackward() ? 1 : 0)).add(left.clone().multiply((in.isLeft() ? 1 : 0) - (in.isRight() ? 1 : 0)));
            if (dir.lengthSquared() < 0.01) dir = front;
            Location from = p.getLocation();
            Effects.rush(p, p.getLocation().add(dir.normalize().multiply(4)), 2, Particle.CHERRY_LEAVES);
            trail(from, dir.clone().normalize());
            com.kiokouwhite.crossfight.hud.EffectHud.rush(p);          // l'espace se tord et file sur son ecran
            // Elle prend la pose le temps du dash : une des cinq, jamais deux fois la meme de suite.
            int pose = java.util.concurrent.ThreadLocalRandom.current().nextInt(POSES.length - 1);
            if (pose >= st.get("pose", -1)) pose++;
            st.set("pose", pose);
            com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, "netsu", null, "debout");
            // Elle part de la position debout et y revient : la pose se prend et se quitte en douceur, sans saut.
            if (pu != null) { pu.pose("netsu_ailes_" + POSES[pose], 3); pu.endAfter(13, 6); }
            wings(p, st, 20);
            if (!BloodySnow.reworked()) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ALLAY_AMBIENT_WITH_ITEM, 0.8f, 1.6f);
            return true;
        }
    }

    /** Les ailes de papillon : taille (blocs par image), racine dans l'image, ecart au milieu du dos, recul, hauteur. */
    private static final float WING_SIZE = 1.9f, WING_U = 6 / 128f, WING_V = 64 / 128f;
    private static final double WING_GAP = 0.06, WING_BACK = 0.2, WING_HEIGHT = 1.3;

    /**
     * Pendant les Ailes Ephemeres, deux grandes ailes de papillon s'ouvrent dans son dos (pack complet :
     * tools/build_ailes_papillon.py). Elles se deploient, battent pendant le dash, puis se replient et s'effacent ;
     * un dash enchaine les garde ouvertes. Une aile par cote (la meme image, la gauche en miroir), en objets
     * affiches qui suivent son dos. Elle ne les voit pas a la premiere personne (elles lui barreraient l'ecran).
     */
    static void wings(Player p, AbilityState st, int ticks) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("model.netsu_aile")) return;
        long until = System.currentTimeMillis() + ticks * 50L;
        boolean running = st.get("wings", 0L) > System.currentTimeMillis();
        st.set("wings", until);
        if (running) return;                                    // deja ouvertes : elles restent le temps du nouveau dash
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey(com.kiokouwhite.crossfight.util.Sounds.NS, "netsu_aile"));
        it.setItemMeta(meta);
        ItemDisplay[] pair = new ItemDisplay[2];
        for (int k = 0; k < 2; k++) {
            pair[k] = p.getWorld().spawn(wingAnchor(p), ItemDisplay.class, d -> {
                d.setItemStack(it);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setPersistent(false);
                d.setTeleportDuration(1);
                d.setInterpolationDuration(2);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0, 0, 0), new Quaternionf()));
            });
            if (!BloodySnow.plugin().getConfig().getBoolean("animations.voir-son-pantin", false)) p.hideEntity(BloodySnow.plugin(), pair[k]);
        }
        new BukkitRunnable() {
            int t = 0, closing = -1;
            @Override public void run() {
                t++;
                boolean gone = !p.isOnline() || p.isDead() || !pair[0].isValid() || !pair[1].isValid() || !pair[0].getWorld().equals(p.getWorld());
                if (!gone && closing < 0 && System.currentTimeMillis() >= st.get("wings", 0L)) closing = 0;
                if (gone || closing >= 5) { for (ItemDisplay d : pair) d.remove(); st.set("wings", 0L); cancel(); return; }
                if (closing >= 0) closing++;
                // Elles s'ouvrent en trois ticks, battent (un battement toutes les 8 ticks), se replient en cinq.
                float open = closing >= 0 ? 1 - closing / 5f : Math.min(1f, t / 3f);
                float beat = (float) Math.sin(t * 2 * Math.PI / 8);
                float sweep = 62 - 44 * open + 14 * beat * open, size = WING_SIZE * (0.25f + 0.75f * open);
                Location at = wingAnchor(p);
                for (int k = 0; k < 2; k++) {
                    pair[k].teleport(at);
                    pair[k].setInterpolationDelay(0);
                    pair[k].setTransformation(wingShape(k == 0, sweep, 6 * beat * open, closing >= 5 ? 0 : size));
                }
            }
        }.runTaskTimer(BloodySnow.plugin(), 1L, 1L);
    }

    /** Le point de son dos ou s'attachent les ailes, tourne comme son corps. */
    private static Location wingAnchor(Player p) {
        Location l = p.getLocation();
        double rad = Math.toRadians(p.getBodyYaw());
        Location at = l.clone().add(Math.sin(rad) * WING_BACK, WING_HEIGHT, -Math.cos(rad) * WING_BACK);
        at.setYaw(p.getBodyYaw());
        at.setPitch(0);
        return at;
    }

    /** Une aile dans le repere du corps (comme util/AngelWings) : l'image, racine a gauche, en miroir pour l'aile droite. */
    private static Transformation wingShape(boolean isRight, float sweepDeg, float rollDeg, float size) {
        float side = isRight ? -1 : 1;
        Vector3f scale = new Vector3f(size * side, size, size);
        Quaternionf rot = new Quaternionf().rotateY((float) Math.toRadians(side * sweepDeg)).rotateZ((float) Math.toRadians(side * rollDeg)).rotateX((float) Math.toRadians(-8));
        Vector3f root = new Vector3f(WING_U - 0.5f, 0.5f - WING_V, 0).mul(scale);
        rot.transform(root);
        Vector3f translation = new Vector3f((float) (side * WING_GAP), 0, 0).sub(root);
        return new Transformation(translation, rot, scale, new Quaternionf().rotationY((float) Math.PI));
    }

    /**
     * La trainee des Ailes Ephemeres : des papillons low poly en trois dimensions naissent le long du dash, battent des
     * ailes en s'elevant, puis s'effacent. Chacun est fait de deux ItemDisplay, un par aile, qui tournent autour du
     * corps (tools/build_papillon_3d.py, "modele.papillon" du pack complet). Sans le pack, rien de plus.
     */
    static void trail(Location from, Vector dir) { trail(from, dir, 4.2, 7); }

    /** Les volumes de sa silhouette, en blocs : {x min, x max, y min, y max, part des papillons}. Tete, buste, bras, jambes. */
    private static final double[][] BODY = {{-0.25, 0.25, 1.5, 2.0, 0.2}, {-0.25, 0.25, 0.75, 1.5, 0.3}, {-0.5, -0.25, 0.75, 1.5, 0.1}, {0.25, 0.5, 0.75, 1.5, 0.1}, {-0.25, 0, 0, 0.75, 0.15}, {0, 0.25, 0, 0.75, 0.15}};
    static final int BURST = 220;

    /**
     * La mort du clone : il n'etait fait que de papillons. BURST petits papillons 3D apparaissent d'un coup a sa place,
     * ranges selon sa silhouette (tete, buste, bras, jambes), tiennent la forme un instant, puis s'envolent tous
     * ensemble, chacun de son cote, en battant des ailes, et s'effacent. Un seul deplacement par papillon, que le
     * client lisse : des centaines d'affichages sans charger le serveur. Avec "modele.papillon" du pack complet.
     */
    static void burst(Location feet) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("modele.papillon")) return;
        World w = feet.getWorld();
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        double yaw = Math.toRadians(feet.getYaw()), cos = Math.cos(yaw), sin = Math.sin(yaw);
        final int HOLD = 4, FLY = 30;
        List<ItemDisplay> wings = new java.util.ArrayList<>();
        List<Location> goals = new java.util.ArrayList<>();
        List<float[]> looks = new java.util.ArrayList<>();        // {taille, inclinaison}
        for (int k = 0; k < BURST; k++) {
            double pick = r.nextDouble(), sum = 0; double[] box = BODY[0];
            for (double[] b : BODY) { sum += b[4]; if (pick <= sum) { box = b; break; } }
            double x = r.nextDouble(box[0], box[1]), y = r.nextDouble(box[2], box[3]), z = r.nextDouble(-0.13, 0.13);
            Location at = feet.clone().add(x * cos - z * sin, y, x * sin + z * cos);
            // Il part du coeur de la silhouette vers le dehors, et monte.
            Vector out = new Vector(x * cos - z * sin, 0, x * sin + z * cos).add(new Vector(r.nextDouble(-0.4, 0.4), 0, r.nextDouble(-0.4, 0.4)));
            if (out.lengthSquared() < 1e-4) out = new Vector(1, 0, 0);
            out.normalize();
            at.setDirection(out); at.setPitch(0);
            Location goal = at.clone().add(out.multiply(r.nextDouble(2.5, 7.5))).add(0, r.nextDouble(1.5, 6.5), 0);
            float[] look = {(float) r.nextDouble(0.13, 0.24), (float) Math.toRadians(r.nextDouble(-30, 30))};
            for (String model : new String[]{"papillon_aile_g", "papillon_aile_d"}) {
                ItemStack it = new ItemStack(Material.PAPER);
                it.setData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL, net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, model));
                boolean right = model.endsWith("d");
                wings.add(w.spawn(at, ItemDisplay.class, d -> {
                    d.setItemStack(it);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setPersistent(false);
                    d.setTeleportDuration(FLY);
                    d.setTransformation(wing(look, right, 20f, 1f));
                }));
                goals.add(goal); looks.add(look);
            }
        }
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                t++;
                if (t == HOLD) for (int k = 0; k < wings.size(); k++) if (wings.get(k).isValid()) wings.get(k).teleport(goals.get(k));
                // Un battement toutes les 6 ticks ; ils rapetissent sur la fin du vol.
                if (t >= HOLD && (t - HOLD) % 3 == 0) {
                    boolean up = (t - HOLD) / 3 % 2 == 0;
                    float s = t > HOLD + FLY - 9 ? 0f : 1f + (t - HOLD) / (float) FLY;      // ils grossissent un peu en s'eloignant, puis s'effacent
                    for (int k = 0; k < wings.size(); k++) {
                        ItemDisplay d = wings.get(k);
                        if (!d.isValid()) continue;
                        d.setInterpolationDelay(0); d.setInterpolationDuration(s == 0f ? 8 : 3);
                        d.setTransformation(wing(looks.get(k), k % 2 == 1, up ? 62f : -18f, s));
                    }
                }
                if (t >= HOLD + FLY + 2) { for (ItemDisplay d : wings) d.remove(); cancel(); }
            }
        }.runTaskTimer(BloodySnow.plugin(), 1L, 1L);
    }
    /** Une aile d'un papillon de l'envol : levee de {@code degrees} autour du corps, a {@code s} fois sa taille. */
    private static Transformation wing(float[] look, boolean right, float degrees, float s) {
        Quaternionf q = new Quaternionf().rotateX(look[1]).rotateZ((right ? 1 : -1) * (float) Math.toRadians(degrees));
        return new Transformation(new Vector3f(), q, new Vector3f(look[0] * s, look[0] * s, look[0] * s), new Quaternionf());
    }

    /** {@code n} papillons 3D qui s'envolent autour d'un point (les pieds de Netsu), chacun de son cote. */
    static void flock(Location feet, int n) {
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        for (int k = 0; k < n; k++) {
            double a = r.nextDouble(Math.PI * 2);
            Vector dir = new Vector(Math.cos(a), 0, Math.sin(a));
            trail(feet.clone().add(dir.clone().multiply(r.nextDouble(0.2, 0.9))), dir, 0.6, 1);
        }
    }

    /** La meme, sur {@code length} blocs, avec {@code n} papillons. */
    static void trail(Location from, Vector dir, double length, int n) { trail(from, dir, length, n, 1f); }

    /** La meme, les papillons grossis {@code scale} fois (ceux de la Vision, vus de loin). */
    static void trail(Location from, Vector dir, double length, int n, float scale) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("modele.papillon")) return;
        World w = from.getWorld();
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        for (int k = 0; k < n; k++) {
            final int delay = k / 2;                                    // ils naissent derriere elle, l'un apres l'autre
            Vector side = new Vector(-dir.getZ(), 0, dir.getX()).multiply(r.nextDouble(-0.7, 0.7));
            Location at = from.clone().add(dir.clone().multiply(length * (k + 0.5) / n)).add(side).add(0, r.nextDouble(0.5, 1.7), 0);
            at.setDirection(dir.clone().rotateAroundY(Math.toRadians(r.nextDouble(-50, 50))));
            at.setPitch(0);
            final float size = scale * (float) r.nextDouble(0.32, 0.55), tilt = (float) Math.toRadians(r.nextDouble(-25, 25));
            final Vector drift = at.getDirection().multiply(0.05).setY(r.nextDouble(0.03, 0.07));
            new BukkitRunnable() {
                int t = -delay;
                ItemDisplay left, right;
                ItemDisplay wing(String model) {
                    ItemStack it = new ItemStack(Material.PAPER);
                    it.setData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL, net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, model));
                    return w.spawn(at, ItemDisplay.class, d -> {
                        d.setItemStack(it);
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setPersistent(false);
                        d.setTeleportDuration(3);
                        if (scale > 1f) d.setViewRange(Math.min(6f, scale));     // les gros, ceux de la Vision, se voient de loin
                        d.setTransformation(pose(0f, 1, 0f));
                    });
                }
                /** Une aile : inclinee de {@code angle} autour du corps (vers le haut si positif), a la taille {@code s}. */
                Transformation pose(float angle, int sign, float s) {
                    Quaternionf q = new Quaternionf().rotateX(tilt).rotateZ(sign * angle);
                    return new Transformation(new Vector3f(), q, new Vector3f(s, s, s), new Quaternionf());
                }
                void flap(float angle, float s, int ticks) {
                    for (ItemDisplay d : new ItemDisplay[]{left, right}) {
                        d.setInterpolationDelay(0); d.setInterpolationDuration(ticks);
                        d.setTransformation(pose(angle, d == right ? 1 : -1, s));
                    }
                }
                @Override public void run() {
                    if (t++ < 0) return;
                    if (t == 1) { left = wing("papillon_aile_g"); right = wing("papillon_aile_d"); return; }
                    if (!left.isValid() || !right.isValid() || t > 34) { left.remove(); right.remove(); cancel(); return; }
                    // Un battement toutes les 6 ticks : ailes levees, puis rabattues ; a la fin il rapetisse et s'efface.
                    if (t % 3 == 2) {
                        boolean up = t / 3 % 2 == 0;
                        float s = t < 5 ? size : t > 28 ? 0f : size;
                        flap((float) Math.toRadians(up ? 62 : -18), s, 3);
                        at.add(drift.clone().multiply(3));
                        left.teleport(at); right.teleport(at);
                    }
                }
            }.runTaskTimer(BloodySnow.plugin(), 0L, 1L);
        }
    }

    static final class JeteeEclatante extends ActiveAbility {
        JeteeEclatante() { super("netsu_jetee", "Jetee Eclatante", "Netsu lance Crawnatus en avant (10 blocs), a travers les blocs : chaque adversaire sur l'aller ou le retour subit les degats de l'arme et Cecite 3 secondes, et la recharge tombe a 5 secondes.", Material.DIAMOND_SWORD, 15); }
        /** L'aller et le retour, en ticks : les deux sauts du son (tools/atelier_sonore.py, netsu_jetee : 1 s et 2 s). */
        static final int JUMP = 20;
        static final double REACH = 10;
        /**
         * Crawnatus n'a pas encore son dessin : c'est une barre. Elle reste sur place devant Netsu, saute d'un coup au
         * bout de l'aller (10 blocs) au premier saut du son, y reste, puis saute d'un coup jusqu'a elle au second. Des
         * papillons suivent l'aller, puis le retour. Elle traverse les blocs et ne disparait pas quand elle touche :
         * chaque adversaire sur un trajet est frappe, une fois par lancer.
         */
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            World w = p.getWorld();
            Location start = p.getEyeLocation().add(0, -0.3, 0);
            Vector dir = start.getDirection().normalize();
            Location far = start.clone().add(dir.clone().multiply(REACH));
            final float thick = 0.09f, len = 1.5f;
            BlockDisplay bar = w.spawn(start.clone().add(dir.clone().multiply(0.9)), BlockDisplay.class, d -> {
                d.setBlock(Material.IRON_BLOCK.createBlockData());
                d.setTransformation(new Transformation(new Vector3f(-thick / 2, -thick / 2, -len / 2), new Quaternionf(), new Vector3f(thick, thick, len), new Quaternionf()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setGlowing(true);
                d.setGlowColorOverride(Color.fromRGB(255, 170, 220));
                d.setPersistent(false);
            });
            final boolean reworked = BloodySnow.reworked();
            if (!reworked) w.playSound(start, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.4f);
            final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
            new BukkitRunnable() {
                int t = 0;
                /** La barre saute de {@code a} a {@code b} : les papillons suivent, les adversaires sur le trajet sont frappes. */
                void jump(Location a, Location b) {
                    Vector way = b.toVector().subtract(a.toVector());
                    double length = way.length();
                    if (length < 0.1) return;
                    Vector unit = way.clone().multiply(1 / length);
                    Location to = b.clone(); to.setDirection(unit);
                    bar.teleport(to);
                    trail(a, unit, length, (int) Math.max(4, Math.round(length * 1.2)));
                    w.spawnParticle(Particle.DUST, b, 12, 0.2, 0.2, 0.2, 0, PINK);
                    for (double d = 0; d <= length; d += 1.0) {
                        Location l = a.clone().add(unit.clone().multiply(d));
                        for (LivingEntity e : Effects.enemiesWithin(p, l, 1.3)) {
                            if (!hit.add(e.getUniqueId())) continue;
                            e.setNoDamageTicks(0);
                            Effects.damage(e, 9.0, p);
                            Effects.give(e, PotionEffectType.BLINDNESS, 0, 60);
                            st.startCooldown(5);
                            w.spawnParticle(Particle.SWEEP_ATTACK, e.getLocation().add(0, 1, 0), 2, 0.3, 0.3, 0.3, 0);
                            if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(e.getLocation().add(0, 1, 0), "ability.netsu_jetee_impact");
                            else w.playSound(e.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
                            Msg.actionBar(p, "<light_purple>Jetee Eclatante : touche ! Recharge 5 s.");
                        }
                    }
                }
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || !bar.isValid() || t > 2 * JUMP + 6) { bar.remove(); cancel(); return; }
                    if (t == JUMP) jump(start, far);
                    else if (t == 2 * JUMP) jump(far, p.getEyeLocation().add(0, -0.3, 0).add(p.getLocation().getDirection().multiply(0.9)));
                }
            }.runTaskTimer(BloodySnow.plugin(), 0L, 1L);
            return true;
        }
    }

    // ----------------------------------------------------------------- ultime

    /** 30 s : portee 4 et Speed II ; distances affichees au-dessus des ennemis a 100 blocs ; clic sur eux pour se teleporter a 4 blocs. */
    static final class VisionTrigonometrique extends UltimateAbility implements CustomUse {
        static final Map<UUID, Map<UUID, TextDisplay>> LABELS = new HashMap<>();
        VisionTrigonometrique() { super("netsu_ult", "Vision Trigonometrique", "Pendant 30 secondes : portee 4 et Speed II, la distance de chaque ennemi a 100 blocs s'affiche au-dessus de lui, et un clic droit en visant un ennemi teleporte Netsu a 4 blocs de lui.", Material.SPYGLASS); }
        static boolean active(AbilityState st) { return System.currentTimeMillis() < st.get("until", 0L); }
        /** Un clic pendant la Vision est une teleportation : elle joue son propre son (netsu_ult_tp), pas celui de l'ultime. */
        @Override public String useSoundKey(Player p, AbilityState st) { return ""; }
        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            if (!active(st)) return false;
            Vector dir = p.getEyeLocation().getDirection().normalize();
            LivingEntity best = null; double bestDot = 0.95;
            for (LivingEntity e : Effects.enemiesWithin(p, 100)) {
                Vector to = e.getLocation().add(0, 1, 0).toVector().subtract(p.getEyeLocation().toVector());
                double dot = to.normalize().dot(dir);
                if (dot > bestDot) { bestDot = dot; best = e; }
            }
            if (best == null) { Msg.actionBar(p, "<red>Vise un ennemi."); return true; }
            Vector back = p.getLocation().toVector().subtract(best.getLocation().toVector()).setY(0);
            if (back.lengthSquared() < 0.01) back = new Vector(1, 0, 0);
            Location to = best.getLocation().add(back.normalize().multiply(4));
            com.kiokouwhite.crossfight.util.Sounds.ability(p, "netsu_ult_tp");
            to.setDirection(best.getLocation().add(0, 1, 0).toVector().subtract(to.toVector().add(new Vector(0, 1.6, 0))));
            butterflies(p.getWorld(), p.getLocation().add(0, 1, 0), 30);
            p.teleport(to);
            butterflies(p.getWorld(), to.clone().add(0, 1, 0), 30);
            if (!BloodySnow.reworked()) p.getWorld().playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.6f);
            return true;
        }
        /**
         * La cote entre Netsu et un ennemi, comme sur une figure de geometrie : un trait fin au sol de ses pieds a ceux de
         * l'ennemi, une petite barre en travers a chaque bout, et la distance ecrite a plat au milieu, lisible depuis elle.
         * Tout le monde la voit (les distances au-dessus des tetes, elles, restent pour elle seule). {@code old} : la cote deja posee, qu'on deplace.
         */
        private static Display[] cote(Player p, LivingEntity e, Display[] old, String dist) {
            World w = p.getWorld();
            Location a = p.getLocation().add(0, 0.06, 0), b = e.getLocation().add(0, 0.06, 0);
            Vector3f dir = new Vector3f((float) (b.getX() - a.getX()), (float) (b.getY() - a.getY()), (float) (b.getZ() - a.getZ()));
            float len = dir.length();
            if (len < 0.05f) dir.set(1, 0, 0); else dir.div(len);
            Display[] c = old;
            if (c == null || !c[0].isValid() || !c[3].isValid()) {
                if (c != null) for (Display d : c) d.remove();
                c = new Display[4];
                for (int i = 0; i < 3; i++) c[i] = w.spawn(i == 2 ? b : a, BlockDisplay.class, d -> {
                    d.setBlock(Material.PINK_STAINED_GLASS.createBlockData());
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setViewRange(4f);
                    d.setTeleportDuration(2);
                    d.setPersistent(false);
                });
                c[3] = w.spawn(a, TextDisplay.class, d -> {
                    d.setBillboard(Display.Billboard.FIXED);
                    d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setViewRange(4f);
                    d.setTeleportDuration(2);
                    d.setPersistent(false);
                });
            }
            a.setYaw(0); a.setPitch(0); b.setYaw(0); b.setPitch(0);
            Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(1, 0, 0), dir);
            float th = 0.05f, bar = 0.7f;
            // Le trait : couche le long de l'axe X, puis tourne vers l'ennemi.
            c[0].setTransformation(new Transformation(rot.transform(new Vector3f(0, -th / 2, -th / 2)), rot, new Vector3f(len, th, th), new Quaternionf()));
            c[0].teleport(a);
            // Les deux barres en travers, a ses pieds et a ceux de l'ennemi.
            Transformation tick = new Transformation(rot.transform(new Vector3f(-th / 2, -th / 2, -bar / 2)), rot, new Vector3f(th, th, bar), new Quaternionf());
            c[1].setTransformation(tick); c[1].teleport(a);
            c[2].setTransformation(tick); c[2].teleport(b);
            // Le nombre : a plat au milieu, juste a cote du trait, le haut des chiffres vers l'ennemi.
            float yaw = (float) Math.atan2(-dir.x, -dir.z), size = Math.min(4f, 1.2f + len / 20f);
            Quaternionf flat = new Quaternionf().rotationY(yaw).rotateX((float) -Math.PI / 2);
            Location mid = a.clone().add(b).multiply(0.5);
            mid.add(-dir.z * 0.15, 0.02, dir.x * 0.15);
            TextDisplay td = (TextDisplay) c[3];
            td.setTransformation(new Transformation(new Vector3f(), flat, new Vector3f(size, size, size), new Quaternionf()));
            td.text(Msg.mm("<#ffb0e0>d = " + dist));
            td.teleport(mid);
            return c;
        }
        @Override public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            st.set("until", System.currentTimeMillis() + 30000L);
            Boosts.set(p, "netsu_vision", new Boosts.Boost(0, 2, 0, 0));
            BloodySnow.setReach(p, "netsu_vision", 4.0);
            Map<UUID, TextDisplay> labels = LABELS.computeIfAbsent(p.getUniqueId(), u -> new HashMap<>());
            Map<UUID, Display[]> cotes = new HashMap<>();
            World w = p.getWorld();
            if (!BloodySnow.reworked()) w.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.8f);
            // Elle cadre sa cible entre ses mains, le temps que son espace se deploie (pack complet).
            com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, "netsu", null, "debout");
            // Ses mains montent cadrer la cible en un tiers de seconde, et redescendent aussi doucement.
            if (pu != null) { pu.pose("netsu_vision", 7); pu.endAfter(30, 9); }
            new BukkitRunnable() {
                int t = 0;
                final Grid grid = new Grid(p);
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || !active(st) || t > 600) {
                        grid.remove();
                        for (TextDisplay d : labels.values()) d.remove();
                        labels.clear();
                        for (Display[] c : cotes.values()) for (Display d : c) d.remove();
                        cotes.clear();
                        Boosts.remove(p, "netsu_vision"); BloodySnow.setReach(p, "netsu_vision", null);
                        cancel(); return;
                    }
                    grid.follow(p, t);
                    grid.glitch(p);
                    // L'espace calcule est blanc tant qu'il s'etire, puis noir et froid, pour tous ceux qui s'y trouvent, elle comprise.
                    for (Player o : w.getPlayers()) if (o.getLocation().distanceSquared(p.getLocation()) <= Grid.RADIUS * Grid.RADIUS) com.kiokouwhite.crossfight.hud.EffectHud.cold(o, grid.spreading());
                    Set<UUID> seen = new HashSet<>();
                    for (LivingEntity e : Effects.enemiesWithin(p, 100)) {
                        seen.add(e.getUniqueId());
                        String dist = String.format(java.util.Locale.ROOT, "%.3f", e.getLocation().distance(p.getLocation()));
                        TextDisplay d = labels.get(e.getUniqueId());
                        if (d == null || !d.isValid()) {
                            d = w.spawn(e.getLocation().add(0, 2.6, 0), TextDisplay.class, td -> {
                                td.setBillboard(Display.Billboard.CENTER);
                                td.setSeeThrough(true);
                                td.setBrightness(new Display.Brightness(15, 15));
                                td.setPersistent(false);
                            });
                            labels.put(e.getUniqueId(), d);
                            for (Player o : Bukkit.getOnlinePlayers()) if (o != p) o.hideEntity(BloodySnow.plugin(), d);
                        }
                        d.text(Msg.mm("<light_purple>" + dist + " blocs"));
                        d.teleport(e.getLocation().add(0, 2.6, 0));
                        cotes.put(e.getUniqueId(), cote(p, e, cotes.get(e.getUniqueId()), dist));
                    }
                    for (UUID id : new HashSet<>(labels.keySet())) if (!seen.contains(id)) { labels.remove(id).remove(); }
                    for (UUID id : new HashSet<>(cotes.keySet())) if (!seen.contains(id)) { for (Display d : cotes.remove(id)) d.remove(); }
                }
            }.runTaskTimer(BloodySnow.plugin(), 0L, 2L);
            Msg.send(p, "<light_purple><bold>Vision Trigonometrique :</bold> <gray>clic droit sur l'ultime en visant un ennemi pour te teleporter a 4 blocs de lui.");
            return true;
        }
        /**
         * L'espace que Netsu calcule, rendu visible : un disque de 100 blocs de rayon qui se deploie d'un coup autour d'elle : une grille de traits fins dans les airs (trois plans, des
         * verticales) et des formules qui flottent, avec ses vraies valeurs. La grille est calee sur le monde (un trait
         * tous les 4 blocs) et se recentre sur elle par sauts de 4 : on ne la voit pas bouger. Tout le monde la voit.
         */
        static final class Grid {
            /** RADIUS : le rayon de l'espace, un disque centre sur elle. HALF : la zone proche, ou formules et papillons sont plus serres. */
            static final int STEP = 4, HALF = 16, RADIUS = 100;
            /** Les formules : combien a la fois, et le nombre de passages (un tous les 2 ticks) pour apparaitre ou s'effacer. */
            static final int FORMULAS = 64, FADE = 6;
            /** Le deploiement : l'espace sort d'elle en cercle et gagne son bord petit a petit, en SPREAD passages (deux
             *  secondes, le temps de sa pose) ; une verticale s'etire en GROW ticks quand le cercle l'atteint. */
            static final int SPREAD = 20, GROW = 6;
            /** Le cercle s'etend de facon exponentielle (lent pres d'elle, tres vite au loin) : CURVE regle la courbure.
             *  Un trait atteint est noir pendant DARK passages, brille pendant SHINE passages, puis prend sa couleur. */
            static final double CURVE = 4.0;
            static final int DARK = 3, SHINE = 3;
            private final List<Display> parts = new java.util.ArrayList<>();
            private final List<Formula> formulas = new java.util.ArrayList<>();
            private final List<Grow> growing = new java.util.ArrayList<>();
            private final List<Chord> chords = new java.util.ArrayList<>();
            private final List<Ghost> ghosts = new java.util.ArrayList<>();
            private final java.util.Random random = new java.util.Random();
            private int ox, oy, oz, n;
            /** Les deux cibles posees devant ses yeux : les autres les voient, pas elle (elles lui boucheraient la vue). */
            private final TextDisplay[] eyes = new TextDisplay[2];

            /** Une formule posee quelque part dans la zone : elle ne bouge plus, et s'efface a la fin de sa vie. */
            private record Formula(TextDisplay text, int born, int life) {}
            /** Un trait du sol ou d'un plan, a {@code k} blocs du centre : une corde du cercle, qui s'allonge avec lui. */
            private record Chord(Display part, int k, float thick, boolean alongX, Material normal) {}
            /** Un trait qui attend son tour de s'etirer jusqu'a sa vraie taille. */
            private record Grow(Display part, Transformation full, int at, Material normal) {}
            /** Une image parasite de Netsu, et le passage ou elle s'eteint. */
            private record Ghost(List<org.bukkit.entity.ItemDisplay> parts, int until) {}

            Grid(Player p) {
                World w = p.getWorld();
                Location l = p.getLocation();
                ox = Math.floorDiv(l.getBlockX(), STEP) * STEP; oy = l.getBlockY(); oz = Math.floorDiv(l.getBlockZ(), STEP) * STEP;
                // Des traits de verre teinte, tres fins : on voit le monde a travers. Chacun est coupe au bord du disque.
                float thin = 0.035f;
                for (int plane = 0; plane < 3; plane++) {
                    float y = plane * STEP + 0.03f, th = plane == 0 ? 0.05f : thin;
                    for (int k = -RADIUS; k <= RADIUS; k += STEP) {
                        if (2 * Math.sqrt((double) RADIUS * RADIUS - (double) k * k) < STEP) continue;
                        chords.add(new Chord(line(w, 0, y, k, 0f, th, th, Material.WHITE_STAINED_GLASS, -1), k, th, true, Material.WHITE_STAINED_GLASS));
                        chords.add(new Chord(line(w, k, y, 0, th, th, 0f, Material.WHITE_STAINED_GLASS, -1), k, th, false, Material.WHITE_STAINED_GLASS));
                    }
                }
                // Des verticales sur une partie des croisements, toujours les memes pour un meme endroit du monde :
                // serrees pres d'elle, rares au loin (elles seraient des centaines sinon).
                for (int x = -RADIUS; x <= RADIUS; x += STEP) for (int z = -RADIUS; z <= RADIUS; z += STEP) {
                    int d2 = x * x + z * z;
                    if (d2 > RADIUS * RADIUS) continue;
                    int h = (ox + x) * 31 + (oz + z) * 17;
                    if (d2 <= 24 * 24 ? Math.floorMod(h, 5) < 2 : Math.floorMod(h, 23) == 0)
                        line(w, x, STEP, z, thin, 2 * STEP, thin, Material.PURPLE_STAINED_GLASS, wave(Math.sqrt(d2)));
                }
                for (int i = 0; i < 2; i++) {
                    eyes[i] = w.spawn(eye(p, i), TextDisplay.class, d -> {
                        d.setBillboard(Display.Billboard.FIXED);
                        d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                        d.setBrightness(new Display.Brightness(15, 15));
                        // Le texte nait au-dessus de son point d'attache : on le redescend pour le centrer sur l'oeil.
                        d.setTransformation(new Transformation(new Vector3f(0f, -0.075f, 0f), new Quaternionf(), new Vector3f(0.55f, 0.55f, 0.55f), new Quaternionf()));
                        d.setTeleportDuration(2);
                        d.setPersistent(false);
                        d.text(Msg.mm("<#ff3b5c>◎"));
                    });
                    p.hideEntity(BloodySnow.plugin(), eyes[i]);
                }
            }

            /** Le passage ou le cercle atteint cette distance. */
            private static int wave(double distance) { return Math.max(1, (int) Math.ceil(Math.log1p(Math.min(1.0, distance / RADIUS) * Math.expm1(CURVE)) / CURVE * SPREAD)); }

            /** Le rayon du cercle a ce passage : il part d'elle et gagne RADIUS en SPREAD passages, a vitesse egale. */
            /** Vrai tant que le cercle n'a pas atteint son bord. */
            boolean spreading() { return n < SPREAD; }
            private double reach() { return RADIUS * Math.expm1(CURVE * Math.min(1.0, (double) n / SPREAD)) / Math.expm1(CURVE); }
            /** Noir, puis brillant, puis sa couleur : {@code age} compte les passages depuis que le cercle a atteint le trait. */
            private static void tint(Display part, int age, Material normal) {
                if (!part.isValid() || !(part instanceof BlockDisplay b)) return;
                if (age == DARK) { b.setBlock(Material.WHITE_CONCRETE.createBlockData()); b.setGlowColorOverride(Color.WHITE); b.setGlowing(true); }
                else if (age == DARK + SHINE) { b.setBlock(normal.createBlockData()); b.setGlowing(false); }
            }

            /** Juste devant un oeil (0 : le gauche, 1 : le droit), tourne comme sa tete. */
            private static Location eye(Player p, int i) {
                Location l = p.getLocation();
                double h = p.isSneaking() ? 1.27 : 1.62, yaw = Math.toRadians(l.getYaw());
                Vector side = new Vector(Math.cos(yaw), 0, Math.sin(yaw)).multiply(i == 0 ? 0.125 : -0.125);
                Location at = l.clone().add(0, h, 0).add(l.getDirection().multiply(0.27)).add(side);
                at.setYaw(l.getYaw()); at.setPitch(l.getPitch());
                return at;
            }

            /** Un trait centre sur (x, y, z), de taille (sx, sy, sz) : il nait sans longueur et s'etire au passage
             *  {@code at} (negatif : une corde, que {@link #follow} allonge elle-meme avec le cercle). */
            private Display line(World w, float x, float y, float z, float sx, float sy, float sz, Material block, int at) {
                boolean alongX = at < 0 ? sx == 0f : sx >= sy && sx >= sz, alongY = at >= 0 && !alongX && sy >= sz;
                Vector3f size = new Vector3f(sx, sy, sz), flat = new Vector3f(alongX ? 0f : sx, alongY ? 0f : sy, alongX || alongY ? sz : 0f);
                Transformation full = new Transformation(new Vector3f(size).mul(-0.5f), new Quaternionf(), size, new Quaternionf());
                Display part = w.spawn(new Location(w, ox + x, oy + y, oz + z), BlockDisplay.class, d -> {
                    d.setBlock(Material.BLACK_CONCRETE.createBlockData());      // il nait noir : tint() lui rend sa couleur
                    d.setTransformation(new Transformation(new Vector3f(flat).mul(-0.5f), new Quaternionf(), flat, new Quaternionf()));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setViewRange(4f);      // un trait fait jusqu'a 200 blocs : on doit le voir loin de son milieu
                    d.setPersistent(false);
                });
                parts.add(part);
                if (at >= 0) growing.add(new Grow(part, full, at, block));
                return part;
            }

            /**
             * Netsu bugge dans son propre espace : par a-coups, des images parasites d'elle apparaissent une fraction de
             * seconde. Tout contre elle, deux silhouettes cyan et magenta decalees de quelques centimetres (l'image
             * bave, comme un ecran qui decroche) : elle ne les voit pas, elles lui boucheraient la vue. Plus loin, un
             * double d'elle a un ou deux blocs, la ou elle n'est pas. Pack complet (son modele articule) ; sinon rien.
             */
            void glitch(Player p) {
                for (java.util.Iterator<Ghost> it = ghosts.iterator(); it.hasNext(); ) {
                    Ghost g = it.next();
                    if (n >= g.until()) { for (var d : g.parts()) d.remove(); it.remove(); }
                }
                if (!ghosts.isEmpty() || random.nextInt(7) != 0) return;
                Location l = p.getLocation();
                double yaw = Math.toRadians(l.getYaw());
                Vector side = new Vector(Math.cos(yaw), 0, Math.sin(yaw));
                java.util.function.Consumer<org.bukkit.entity.ItemDisplay> lit = d -> d.setBrightness(new Display.Brightness(15, 15));
                int burst = 1 + random.nextInt(3);
                // L'image qui bave : rouge-magenta d'un cote, cyan de l'autre, parfois une tranche plus haut ou plus bas.
                double gap = 0.12 + random.nextDouble() * 0.22, lift = random.nextInt(3) == 0 ? (random.nextDouble() - 0.5) * 0.5 : 0;
                for (int i = 0; i < 2; i++) {
                    Location at = l.clone().add(side.clone().multiply(i == 0 ? gap : -gap)).add(0, i == 0 ? lift : -lift, 0);
                    at.setPitch(0);
                    List<org.bukkit.entity.ItemDisplay> parts = com.kiokouwhite.crossfight.util.Puppet.statue(at, "netsu",
                            i == 0 ? Color.fromRGB(255, 40, 110) : Color.fromRGB(60, 235, 255), null, "debout", 1f, 1f, lit);
                    if (parts.isEmpty()) return;
                    for (var d : parts) p.hideEntity(BloodySnow.plugin(), d);
                    ghosts.add(new Ghost(parts, n + burst));
                }
                // Le double : elle-meme, a cote de la ou elle est, tournee autrement.
                if (random.nextBoolean()) {
                    double a = random.nextDouble() * Math.PI * 2, r = 1.2 + random.nextDouble() * 1.8;
                    Location at = l.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    at.setYaw(l.getYaw() + random.nextInt(91) - 45); at.setPitch(0);
                    List<org.bukkit.entity.ItemDisplay> parts = com.kiokouwhite.crossfight.util.Puppet.statue(at, "netsu", null, null,
                            AilesEphemeres.POSES.length > 0 && random.nextInt(3) == 0 ? "netsu_ailes_" + AilesEphemeres.POSES[random.nextInt(AilesEphemeres.POSES.length)] : "debout", 1f, 1f, lit);
                    if (!parts.isEmpty()) ghosts.add(new Ghost(parts, n + burst + 1));
                }
            }

            /** La grille suit Netsu par sauts d'une maille ; les formules, elles, restent ou elles sont nees, apparaissent
             *  et s'effacent un peu partout autour d'elle. */
            void follow(Player p, int t) {
                Location l = p.getLocation();
                int nx = Math.floorDiv(l.getBlockX(), STEP) * STEP, nz = Math.floorDiv(l.getBlockZ(), STEP) * STEP;
                int ny = Math.abs(l.getBlockY() - oy) >= STEP && p.isOnGround() ? l.getBlockY() : oy;
                if (nx != ox || ny != oy || nz != oz) {
                    Vector d = new Vector(nx - ox, ny - oy, nz - oz);
                    for (Display part : parts) if (part.isValid()) part.teleport(part.getLocation().add(d));
                    ox = nx; oy = ny; oz = nz;
                }
                for (int i = 0; i < 2; i++) if (eyes[i] != null && eyes[i].isValid()) eyes[i].teleport(eye(p, i));
                n++;
                // Le deploiement : le cercle grandit, chaque corde s'allonge avec lui (le client lisse entre deux passages).
                if (n <= SPREAD + DARK + SHINE) {
                    double r = reach();
                    for (Chord c : chords) {
                        if (Math.abs(c.k()) >= r || !c.part().isValid()) continue;
                        tint(c.part(), n - wave(Math.abs(c.k())), c.normal());
                        if (n > SPREAD) continue;
                        float len = 2f * (float) Math.sqrt(r * r - (double) c.k() * c.k());
                        Vector3f size = c.alongX() ? new Vector3f(len, c.thick(), c.thick()) : new Vector3f(c.thick(), c.thick(), len);
                        c.part().setInterpolationDelay(0); c.part().setInterpolationDuration(2);
                        c.part().setTransformation(new Transformation(new Vector3f(size).mul(-0.5f), new Quaternionf(), size, new Quaternionf()));
                    }
                    if (n == SPREAD + DARK + SHINE) chords.clear();
                }
                // Les verticales s'etirent quand le cercle les atteint.
                for (java.util.Iterator<Grow> it = growing.iterator(); it.hasNext(); ) {
                    Grow g = it.next();
                    if (n < g.at()) continue;
                    if (n == g.at() && g.part().isValid()) { g.part().setInterpolationDelay(0); g.part().setInterpolationDuration(GROW); g.part().setTransformation(g.full()); }
                    tint(g.part(), n - g.at(), g.normal());
                    if (n >= g.at() + DARK + SHINE || !g.part().isValid()) it.remove();
                }
                for (java.util.Iterator<Formula> it = formulas.iterator(); it.hasNext(); ) {
                    Formula f = it.next();
                    int age = n - f.born(), left = f.life() - age;
                    if (left <= 0 || !f.text().isValid()) { f.text().remove(); it.remove(); continue; }
                    f.text().setTextOpacity((byte) opacity(Math.min(age, left)));
                }
                // Deux formules par passage : une pres d'elle (une fois sur deux), une n'importe ou dans le disque.
                // Pendant le deploiement, elles naissent plus vite et seulement la ou le cercle est deja passe.
                if (formulas.size() < FORMULAS && (n % 2 == 0 || n <= SPREAD)) spawn(p, n, false);
                for (int k = n <= SPREAD ? 2 : 1; k > 0; k--) if (formulas.size() < FORMULAS) spawn(p, n, true);
                // Des papillons 3D naissent dans tout le disque (pack complet) : une quarantaine a la fois pres d'elle,
                // une centaine dans le reste de l'espace, plus gros a mesure qu'ils sont loin pour rester visibles.
                for (int k = n % 2 == 0 ? 9 : 8; k > 0; k--) {
                    double a = random.nextDouble() * Math.PI * 2;
                    Location at = spot(p, k > 3).add(0, random.nextDouble() * 7, 0);
                    float far = (float) (Math.hypot(at.getX() - l.getX(), at.getZ() - l.getZ()) / 30);
                    trail(at, new Vector(Math.cos(a), 0, Math.sin(a)), 0.6, 1, 2.4f * (1 + far));
                }
            }

            /** De presque rien a plein en FADE passages (sous 26, le jeu ne dessine plus le texte). */
            private static int opacity(int step) { return step >= FADE ? 255 : 30 + 225 * Math.max(0, step) / FADE; }

            /** Un point au niveau du sol de l'espace : dans la zone proche, ou ({@code far}) n'importe ou dans le disque. */
            private Location spot(Player p, boolean far) {
                Location l = p.getLocation();
                // Jamais au-dela du cercle : pendant le deploiement, rien n'existe encore hors de lui.
                double reach = Math.max(3, reach() - 2), half = Math.min(HALF, reach * 0.7);
                if (!far) return new Location(p.getWorld(), l.getX() + (random.nextDouble() * 2 - 1) * half, oy, l.getZ() + (random.nextDouble() * 2 - 1) * half);
                double a = random.nextDouble() * Math.PI * 2, r = reach * Math.sqrt(random.nextDouble());
                return new Location(p.getWorld(), l.getX() + Math.cos(a) * r, oy, l.getZ() + Math.sin(a) * r);
            }

            private void spawn(Player p, int born, boolean anywhere) {
                Location l = p.getLocation();
                World w = p.getWorld();
                Location at = spot(p, anywhere);
                // Au loin, les formules sont plus grandes et montent plus haut, pour se lire d'ou elle est.
                float far = (float) (Math.hypot(at.getX() - l.getX(), at.getZ() - l.getZ()) / 25);
                at.add(0, 1.2 + random.nextDouble() * 8 * (1 + far / 2), 0);
                // Pas dans son visage : une formule nee tout contre elle est poussee plus loin.
                if (at.distanceSquared(l.clone().add(0, 1.6, 0)) < 9) at.add(3, 0, 3);
                float scale = (2.2f + random.nextFloat() * 2.6f) * (1 + far);
                String text = formula(p, at);
                TextDisplay td = w.spawn(at, TextDisplay.class, d -> {
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
                    d.setViewRange(1.5f + far);
                    d.setPersistent(false);
                    d.setTextOpacity((byte) opacity(0));
                    d.text(Msg.mm("<#c8f0ff>" + text));
                });
                formulas.add(new Formula(td, born, 2 * FADE + 15 + random.nextInt(35)));
            }

            /** Une formule ou un signe, avec les vraies valeurs de l'instant ou elle nait (elle ne change plus ensuite). */
            private String formula(Player p, Location at) {
                Location l = p.getLocation();
                java.util.Locale fr = java.util.Locale.FRANCE;
                double th = Math.toRadians(l.getYaw()), dx = at.getX() - l.getX(), dz = at.getZ() - l.getZ();
                double near = -1;
                for (LivingEntity e : Effects.enemiesWithin(p, 100)) { double d = e.getLocation().distance(l); if (near < 0 || d < near) near = d; }
                return switch (random.nextInt(16)) {
                    case 0 -> String.format(fr, "sin θ = %.3f", Math.sin(th));
                    case 1 -> String.format(fr, "cos θ = %.3f", Math.cos(th));
                    case 2 -> String.format(fr, "θ = %.1f°", Math.floorMod((int) (l.getYaw() * 10), 3600) / 10.0);
                    case 3 -> "d = √(Δx² + Δz²)";
                    case 4 -> String.format(fr, "√(%.1f² + %.1f²) = %.3f", Math.abs(dx), Math.abs(dz), Math.hypot(dx, dz));
                    case 5 -> "x = " + l.getBlockX() + "   z = " + l.getBlockZ();
                    case 6 -> near < 0 ? "sin² θ + cos² θ = 1" : String.format(fr, "d = %.3f", near);
                    case 7 -> String.format(fr, "tan θ = %.3f", Math.tan(th));
                    case 8 -> String.format(fr, "Δx = %.2f   Δz = %.2f", dx, dz);
                    case 9 -> "π";
                    case 10 -> "∑";
                    case 11 -> "∫";
                    case 12 -> "θ";
                    case 13 -> "√";
                    case 14 -> "∞";
                    default -> "Δ";
                };
            }

            void remove() {
                for (Display part : parts) part.remove();
                parts.clear();
                for (Formula f : formulas) f.text().remove();
                for (Ghost g : ghosts) for (var d : g.parts()) d.remove();
                ghosts.clear(); growing.clear(); chords.clear();
                for (TextDisplay e : eyes) if (e != null) e.remove();
                formulas.clear();
            }
        }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) { return active(st) ? "<light_purple><bold>VISION</bold> <white>" + ((st.get("until", 0L) - System.currentTimeMillis()) / 1000 + 1) + "s" : null; }
    }
}
