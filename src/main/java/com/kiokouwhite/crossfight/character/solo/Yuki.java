package com.kiokouwhite.crossfight.character.solo;

import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.CustomUse;
import com.kiokouwhite.crossfight.ability.PassiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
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
import com.kiokouwhite.crossfight.util.Puppet;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.List;

/**
 * Yuki - Voie de la Chasse. Plus elle souffre, plus elle est forte.
 */
public final class Yuki extends Character implements Listener, Solo.Burst {

    static final NamespacedKey MAXHP = new NamespacedKey("crossfight", "yuki_maxhp");
    static final Particle.DustOptions SNOW = new Particle.DustOptions(Color.fromRGB(235, 245, 255), 1.0f);

    public Yuki() {
        super("yuki", "Yuki", Voie.CHASSE, Material.SNOWBALL);
        addAbility(new BleedingSnow().bindToWeapon());
        addAbility(new Souffrante());
        addAbility(new Insatiable());
        addAbility(new Insaisissable());
        addAbility(new Desesperee());
        addAbility(Solo.ITEM);
        setUltimate(new ParfaiteImparfaite());
    }

    /** Les sons refaits selon la bible (pack prive : ability.yuki_burst n'existe que la) remplacent ceux de Minecraft. */
    static boolean reworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.yuki_burst"); }

    @Override public ItemStack createWeapon() { return Weapons.melee(Material.IRON_SWORD, 8.5, "<white><bold>Bleeding Snow", List.of("<gray>8.5 dmg.")); }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Bleeding Snow : -2 coeurs, Force, Vitesse et Resistance",
                "<white>Souffrante : bonus selon sa vie - Insatiable : survit a 0.5 coeur 15 s",
                "<white>Insaisissable : 3 dashs invisibles - Desesperee : malus selon sa vie",
                "<light_purple>Ultime : Obscurite et Lenteur II a tous, Yuki perd 7.5 coeurs 20 s",
                "<gold>Burst : Monstre, explosion de 50 blocs, -9 coeurs definitifs");
    }

    /** Yuki porte ses ailes d'ange (util/AngelWings) tant qu'elle est en jeu, vivante. */
    static boolean wearsWings(Player p) {
        CfPlayer cf = Solo.plugin().players().get(p);
        return cf != null && cf.character() != null && "yuki".equals(cf.character().id()) && cf.isAlive() && !cf.isWaitingRespawn();
    }

    /** Monstre (son Burst) a eu lieu : la vie max a perdu son modificateur definitif "yuki_burst". */
    static boolean monstre(Player p) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh == null) return false;
        NamespacedKey k = new NamespacedKey("crossfight", "yuki_burst");
        for (AttributeModifier m : mh.getModifiers()) if (m.getKey().equals(k)) return true;
        return false;
    }

    /** Modificateur de vie max (temporaire ou definitif), negatif. */
    static void maxHealthDelta(Player p, double delta, String key) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh == null) return;
        NamespacedKey k = new NamespacedKey("crossfight", key);
        double cur = 0;
        for (AttributeModifier m : mh.getModifiers()) if (m.getKey().equals(k)) cur = m.getAmount();
        mh.removeModifier(k);
        double v = cur + delta;
        if (Math.abs(v) > 1e-6) mh.addModifier(new AttributeModifier(k, v, AttributeModifier.Operation.ADD_NUMBER));
        if (p.getHealth() > mh.getValue()) p.setHealth(Math.max(1.0, mh.getValue()));
    }

    static final class BleedingSnow extends ActiveAbility {
        BleedingSnow() { super("yuki_snow", "Bleeding Snow", "Clic droit : Yuki perd 2 coeurs mais gagne Force, Vitesse et Resistance pendant 10 secondes.", Material.IRON_SWORD, 15); }
        @Override public List<String> weaponLore() { return List.of("<white>Clic droit : <gray>-2 coeurs, Force, Vitesse, Resistance 10 s"); }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            Boosts.set(p, "yuki_snow", new Boosts.Boost(1, 1, 1, 0));
            Bukkit.getScheduler().runTaskLater(Solo.plugin(), () -> Boosts.remove(p, "yuki_snow"), 200L);
            aspirer(p);
            Msg.actionBar(p, "<white>Bleeding Snow : -2 coeurs, bonus 10 s");
            return true;
        }

        static final Color SANG = Color.fromRGB(140, 0, 16), SANG_VIF = Color.fromRGB(215, 18, 38), NEIGE = Color.fromRGB(235, 245, 255);
        static final int POULS = 4, ECART = 5, FIN = 20, DUREE = 34;   // en ticks : un coeur arrache tous les 5 ticks
        /** Elle prend l'arme, la leve lentement, prend son elan (LEVE ticks), se la plante ; le sang jaillit jusqu'a RETOUR, puis lui revient jusqu'a FIN. */
        static final int LEVE = 30, RETOUR = 9;
        @Override public int soundDelayTicks() { return LEVE; }

        /** Un point d'un fil : la courbe qui va de a a c en passant pres de b (u de 0 a 1). */
        private static Vector courbe(Vector a, Vector b, Vector c, double u) {
            double v = 1 - u;
            return a.clone().multiply(v * v).add(b.clone().multiply(2 * v * u)).add(c.clone().multiply(u * u));
        }

        /** Un grain de fil ; Yuki ne voit pas ceux qui sont tout pres d'elle (ils lui cacheraient l'ecran). */
        private static void trace(Player p, World w, Location base, Vector at, Particle.DustOptions fil) {
            Location l = at.toLocation(w);
            if (l.distanceSquared(base.clone().add(0, 1.2, 0)) < 0.8 * 0.8) autres(p, Particle.DUST, l, 1, 0, 0, 0, 0, fil);
            else w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, fil);
        }

        /**
         * Yuki se plante son arme dans le ventre : elle la retourne contre elle a deux mains, se la plante (la lame
         * ressort dans son dos), et a chacune des quatre pulsations (un demi-coeur, le corps secoue, un battement de
         * coeur) le sang s'ecoule de la plaie en fils, qui s'etirent tout autour d'elle et y restent tendus. Puis les
         * fils lachent la plaie et reviennent sur elle dans tous les sens, de plus en plus vite, se coudre a son corps. A la
         * fin elle arrache la lame, se cambre, et le sang rentre d'un coup : une onde rouge et blanche, une aura qui
         * monte le long de son corps. Avec son modele articule (pack complet) ; sans lui, le sang seul.
         * Le son (ability.yuki_snow, tools/atelier_sonore.py --yuki) est cale sur ces instants : battements, dechirures et
         * giclees aux pulsations, aspiration qui monte, eclat a la fin. Pendant ce temps, un voile rouge bat sur l'ecran
         * de Yuki ; elle ne voit pas le sang tout pres d'elle (il lui cacherait l'ecran), seulement celui qui flotte au loin.
         */
        /** Les parties de son corps ou les fils se cousent, et ou sur elle (a droite, hauteur, etendue en hauteur). */
        static final String[] PARTIES = {"body", "arm_r", "arm_l", "leg_r", "leg_l", "head"};
        static final double[][] CIBLES = {{0, 0.8, 0.5}, {0.36, 0.85, 0.5}, {-0.36, 0.85, 0.5}, {0.13, 0.1, 0.55}, {-0.13, 0.1, 0.55}, {0, 1.5, 0.4}};

        static void aspirer(Player p) {
            java.util.Random rnd = java.util.concurrent.ThreadLocalRandom.current();
            com.kiokouwhite.crossfight.util.Puppet pu = com.kiokouwhite.crossfight.util.Puppet.show(p, "yuki", p.getInventory().getItemInMainHand(), "debout");
            if (pu != null) { pu.face(p.getLocation().getYaw()); pu.pose("yuki_snow_prend", 6); pu.endAfter(LEVE + DUREE - 4, 5); }
            final float lacet = p.getLocation().getYaw();
            // Une goutte : la ou elle flotte (droite, haut, avant), sa progression de sortie, de retour, l'angle et le
            // sens de sa spirale, l'instant ou elle repart.
            List<double[]> gouttes = new java.util.ArrayList<>();
            new BukkitRunnable() {
                int t = 0, elan = 0;
                final java.util.Set<String> rougis = new java.util.HashSet<>();
                final int[] cousus = new int[PARTIES.length];
                final double[] niveau = new double[PARTIES.length];
                int fils = 0;
                double rouge = 0;
                @Override public void run() {
                    if (!p.isValid()) { vignette(p, 0); cancel(); return; }
                    if (elan < LEVE) {
                        // Elle prend l'arme devant elle, la leve lentement, inspire en se cambrant, la tient un instant
                        // au plus haut ; puis le coup part, les bras d'abord, le corps ensuite.
                        elan++;
                        var pre = com.kiokouwhite.crossfight.util.Puppet.of(p);
                        if (pre != null) {
                            if (elan == 7) pre.pose("yuki_snow_arme", 11);
                            else if (elan == 18) pre.pose("yuki_snow_elan", 8);
                            else if (elan == LEVE - 3) pre.pose("yuki_snow_frappe", 2);
                            else if (elan == LEVE - 1) pre.pose("yuki_snow_plante", 2);
                        }
                        return;
                    }
                    World w = p.getWorld();
                    Location base = p.getLocation();
                    double rad = Math.toRadians(lacet);
                    Vector avant = new Vector(-Math.sin(rad), 0, Math.cos(rad));
                    Vector droite = new Vector(-avant.getZ(), 0, avant.getX());
                    Location ventre = local(base, droite, avant, 0, 0.95, 0.15);
                    Location dos = local(base, droite, avant, 0, 0.85, -0.3);
                    com.kiokouwhite.crossfight.util.Puppet now = com.kiokouwhite.crossfight.util.Puppet.of(p);

                    if (t == 1 && now != null) now.pose("yuki_snow_plie", 11);           // puis elle se replie sur la lame
                    if (t == FIN && now != null) now.pose("yuki_snow_renforce", 3);

                    // Le rouge la recouvre au fur et a mesure que les fils reviennent sur elle : chaque fil qui se coud a
                    // une partie de son corps la rougit d'un cran (trois fils par partie) ; d'abord ses couleurs
                    // rougissent, puis le rouge la couvre entierement. A la fin il explose hors d'elle et elle
                    // retrouve ses couleurs.
                    if (now != null && t <= FIN) {
                        for (int k = 0; k < PARTIES.length; k++) {
                            if (t >= FIN - 3) cousus[k] = 3;                                   // tout est revenu
                            niveau[k] += (cousus[k] / 3.0 - niveau[k]) * 0.45;
                            double plein = Math.min(1, niveau[k] * 1.04);
                            boolean couvert = plein >= 0.5;
                            double u = couvert ? (plein - 0.5) / 0.5 : plein / 0.5;
                            Color c = t >= FIN ? null : couvert ? Color.fromRGB(225 - (int) (u * 45), 40 - (int) (u * 28), 52 - (int) (u * 28))
                                    : Color.fromRGB(255 - (int) (u * 25), 255 - (int) (u * 170), 255 - (int) (u * 160));
                            String part = PARTIES[k];
                            if (t >= FIN) { if (rougis.remove(part)) now.look(part, "yuki"); }
                            else if (couvert && rougis.add(part)) now.look(part, "plein");
                            if (t >= FIN || plein > 0.01) now.tint(part, c);
                        }
                    }
                    if (t >= FIN && t <= FIN + 4) {
                        double r = 0.5 + (t - FIN) * 0.75;
                        Location coeur = base.clone().add(0, 1.1, 0);
                        for (int k = 0; k < 70; k++) {
                            double u = rnd.nextDouble() * 2 - 1, a = rnd.nextDouble() * Math.PI * 2, q = Math.sqrt(1 - u * u);
                            Location l = coeur.clone().add(Math.cos(a) * q * r, u * r, Math.sin(a) * q * r);
                            w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(t - FIN < 2 ? SANG_VIF : SANG, 1.9f - (t - FIN) * 0.25f));
                        }
                        if (t == FIN) w.spawnParticle(Particle.BLOCK, coeur, 90, 0.3, 0.5, 0.3, 1.2, Material.REDSTONE_BLOCK.createBlockData());
                    }

                    // Les pulsations : un demi-coeur arrache, le corps secoue, le sang jaillit de la plaie des deux cotes.
                    if (t % ECART == 0 && t / ECART < POULS) {
                        int i = t / ECART;
                        p.setHealth(Math.max(1.0, p.getHealth() - 1.0));
                        if (i == 0) p.damage(0.01); else p.playHurtAnimation(0);
                        autres(p, Particle.DUST, ventre, 14, 0.12, 0.12, 0.12, 0, new Particle.DustOptions(SANG_VIF, 1.6f));
                        autres(p, Particle.BLOCK, dos, 12, 0.1, 0.1, 0.1, 0.2, Material.REDSTONE_BLOCK.createBlockData());
                        autres(p, Particle.DAMAGE_INDICATOR, ventre, 2, 0.15, 0.15, 0.15, 0.1, null);
                        // Des fils de sang : ils partent de la plaie dans tous les sens, tout autour d'elle.
                        int n = 6 - i;
                        for (int k = 0; k < n; k++) {
                            double a = rnd.nextDouble() * Math.PI * 2, r = 1.5 + rnd.nextDouble() * 1.3;
                            // Chaque fil reviendra se coudre a une partie de son corps, a tour de role.
                            int partie = fils++ % PARTIES.length;
                            double[] ou = CIBLES[partie];
                            gouttes.add(new double[]{Math.sin(a) * r, 0.15 + rnd.nextDouble() * 2.6, Math.cos(a) * r,
                                    0, 0, rnd.nextDouble() * Math.PI * 2, ou[0] + (rnd.nextDouble() - 0.5) * 0.1,
                                    Math.min(t + 3 + rnd.nextInt(5), FIN - 5), ou[1] + rnd.nextDouble() * ou[2], (rnd.nextDouble() - 0.5) * 0.3,
                                    (rnd.nextDouble() - 0.5) * 2.4, partie});
                        }
                        rouge = 0.95;
                    }

                    // Le sang s'ecoule en fils : chaque fil sort de la plaie et s'etire en pendant, jusqu'a un point autour
                    // d'elle, ou il reste tendu et ondule. Puis il lache la plaie et revient sur elle, chacun de son cote,
                    // en fouettant l'air, pour se coudre a un endroit de son corps.
                    for (var it = gouttes.iterator(); it.hasNext(); ) {
                        double[] g = it.next();
                        Vector loin = local(base, droite, avant, g[0], g[1], g[2]).toVector();
                        Vector plaie = (g[2] < 0 ? dos : ventre).toVector();
                        // Le fil pend entre la plaie et son bout, et ondule.
                        Vector creux = plaie.clone().add(loin).multiply(0.5).add(new Vector(0, -0.55 + Math.sin((t + g[5] * 4) * 0.5) * 0.12, 0));
                        boolean revient = t >= g[7] && g[3] >= 1;
                        if (!revient) g[3] = Math.min(1, g[3] + 0.5);
                        // De plus en plus vite, et toujours revenu avant la fin.
                        else g[4] = Math.min(1, g[4] + Math.max(0.08 + g[4] * 0.28, 1.0 / Math.max(1, FIN - 3 - g[7])));
                        double sorti = 1 - (1 - g[3]) * (1 - g[3]);                      // vite, puis il ralentit
                        double lache = Math.min(1, g[4] * 2.5);                          // le bout cote plaie rejoint l'autre
                        Particle.DustOptions fil = new Particle.DustOptions(revient ? SANG_VIF : SANG, 0.55f);
                        if (lache < 1) for (double u = lache; u <= sorti + 1e-6; u += 0.04) trace(p, w, base, courbe(plaie, creux, loin, u), fil);
                        if (revient) {
                            // Le retour : du bout du fil a un point de son corps, par un grand detour de cote.
                            Vector corps = local(base, droite, avant, g[6], g[8], g[9]).toVector();
                            Vector vers = corps.clone().subtract(loin);
                            Vector cote = new Vector(-vers.getZ(), 0, vers.getX());
                            if (cote.lengthSquared() > 1e-6) cote.normalize();
                            Vector detour = loin.clone().add(corps).multiply(0.5).add(cote.multiply(g[10])).add(new Vector(0, Math.abs(g[10]) * 0.5, 0));
                            double tete = g[4], queue = Math.max(0, tete - 0.4);
                            for (double u = queue; u <= tete + 1e-6; u += 0.035) trace(p, w, base, courbe(loin, detour, corps, u), fil);
                            if (g[4] >= 1) {
                                // Cousu dans son corps : il y blanchit en neige.
                                autres(p, Particle.DUST_COLOR_TRANSITION, corps.toLocation(w), 2, 0.08, 0.1, 0.08, 0, new Particle.DustTransition(SANG_VIF, NEIGE, 0.9f));
                                cousus[(int) g[11]] = Math.min(3, cousus[(int) g[11]] + 1);
                                it.remove();
                            }
                        }
                    }

                    // Son corps se gorge du sang qui revient : des veines rouges qui montent le long d'elle.
                    if (t >= RETOUR + 3 && t < FIN) {
                        double h = (t - RETOUR - 3) / (double) (FIN - RETOUR - 3);
                        for (int k = 0; k < 4; k++) {
                            double a = t * 0.9 + k * Math.PI / 2;
                            autres(p, Particle.DUST, base.clone().add(Math.cos(a) * 0.42, 0.2 + h * 1.6, Math.sin(a) * 0.42), 1, 0, 0, 0, 0, new Particle.DustOptions(SANG_VIF, 0.9f));
                        }
                    }
                    // La fin : la lame arrachee, le sang rentre d'un coup. Un eclat rouge et blanc, une onde au sol,
                    // puis une aura qui monte autour d'elle.
                    if (t == FIN) {
                        Location milieu = base.clone().add(0, 1.1, 0);
                        autres(p, Particle.DUST_COLOR_TRANSITION, milieu, 45, 0.4, 0.6, 0.4, 0, new Particle.DustTransition(SANG_VIF, NEIGE, 1.4f));
                        autres(p, Particle.SNOWFLAKE, milieu, 40, 0.2, 0.4, 0.2, 0.16, null);
                        p.spawnParticle(Particle.SNOWFLAKE, local(base, droite, avant, 0, 1.2, 1.2), 15, 0.4, 0.3, 0.2, 0.05);
                    }
                    if (t > FIN && t <= FIN + 5) {
                        double r = (t - FIN) * 0.4;
                        for (int k = 0; k < 20; k++) {
                            double a = k * Math.PI / 10;
                            Location l = base.clone().add(Math.cos(a) * r, 0.1, Math.sin(a) * r);
                            w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(k % 2 == 0 ? SANG : NEIGE, 1.1f));
                        }
                    }
                    if (t > FIN && t <= FIN + 10) {
                        double h = (t - FIN) / 10.0;
                        for (int k = 0; k < 8; k++) {
                            double a = t * 0.7 + k * Math.PI / 4, r = 0.55 + 0.15 * Math.sin(h * Math.PI);
                            autres(p, Particle.DUST_COLOR_TRANSITION, base.clone().add(Math.cos(a) * r, h * 2.1, Math.sin(a) * r), 1, 0, 0, 0, 0,
                                    new Particle.DustTransition(SANG_VIF, NEIGE, 1.2f));
                        }
                    }

                    vignette(p, rouge);
                    rouge *= 0.82;
                    if (++t > DUREE) { vignette(p, 0); cancel(); }
                }
            }.runTaskTimer(Solo.plugin(), 0L, 1L);
        }

        /** Des particules vues par tous sauf le joueur : de si pres, elles lui cacheraient l'ecran. */
        static <T> void autres(Player p, Particle type, Location at, int n, double dx, double dy, double dz, double v, T data) {
            for (Player o : at.getWorld().getPlayers()) {
                if (o.getUniqueId().equals(p.getUniqueId()) || o.getLocation().distanceSquared(at) > 64 * 64) continue;
                o.spawnParticle(type, at, n, dx, dy, dz, v, data);
            }
        }

        /** Un point pres du joueur : x vers sa droite, y vers le haut, z devant lui. */
        static Location local(Location base, Vector droite, Vector avant, double x, double y, double z) {
            return base.clone().add(droite.clone().multiply(x)).add(0, y, 0).add(avant.clone().multiply(z));
        }

        /**
         * Un voile rouge sur l'ecran du joueur seul, de force 0 a 1 : sa bordure du monde (la vraie, copiee) l'avertit
         * comme s'il en etait tout pres. 0 lui rend la vraie bordure.
         */
        static void vignette(Player p, double force) {
            if (force < 0.03) {
                com.kiokouwhite.crossfight.CrossfightPlugin.getPlugin(com.kiokouwhite.crossfight.CrossfightPlugin.class).disc().veil(p);
                return;
            }
            org.bukkit.WorldBorder vraie = p.getWorld().getWorldBorder();
            org.bukkit.WorldBorder b = Bukkit.createWorldBorder();
            b.setCenter(vraie.getCenter());
            b.setSize(vraie.getSize());
            Location l = p.getLocation();
            double demi = vraie.getSize() / 2;
            double d = Math.max(1, Math.min(demi - Math.abs(l.getX() - vraie.getCenter().getX()), demi - Math.abs(l.getZ() - vraie.getCenter().getZ())));
            b.setWarningDistance((int) Math.min(Integer.MAX_VALUE, d / (1 - Math.min(0.97, force))));
            b.setWarningTime(0);
            p.setWorldBorder(b);
        }
    }

    static final class Souffrante extends PassiveAbility {
        Souffrante() { super("yuki_souffrante", "Souffrante", "Selon sa vie : moins de 7.5 coeurs, Vitesse ; moins de 5, Vitesse et Force ; moins de 3, Vitesse, Force et Resistance.", Material.SNOWBALL); }
        @Override public void tick(Player p, CfPlayer cf, AbilityState st) {
            // Ses ailes, dans son dos tant qu'elle est en jeu (rouges jusqu'a la racine apres Monstre).
            com.kiokouwhite.crossfight.util.AngelWings wings = com.kiokouwhite.crossfight.util.AngelWings.ensure(p, Yuki::wearsWings);
            if (wings != null) wings.blood(monstre(p));
            double hp = p.getHealth();
            active(p, hp < 15);
            Boosts.Boost b = hp < 6 ? new Boosts.Boost(1, 1, 1, 0) : hp < 10 ? new Boosts.Boost(1, 1, 0, 0) : hp < 15 ? new Boosts.Boost(0, 1, 0, 0) : null;
            Boosts.Boost cur = Boosts.get(p, "yuki_souffrante");
            if (b == null) { if (cur != null) Boosts.remove(p, "yuki_souffrante"); }
            else if (cur == null || cur.force != b.force || cur.speed != b.speed || cur.resistance != b.resistance) Boosts.set(p, "yuki_souffrante", b);
        }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            double hp = p.getHealth();
            return "<white>Souffrante <gray>[" + (hp < 6 ? "V+F+R" : hp < 10 ? "V+F" : hp < 15 ? "V" : "-") + "]";
        }
        @Override public void onUnequip(Player p, CfPlayer cf) { Boosts.remove(p, "yuki_souffrante"); Boosts.remove(p, "yuki_snow"); com.kiokouwhite.crossfight.util.AngelWings.remove(p); }
    }

    /** Passif : le coup fatal la laisse a un demi-coeur pendant 15 secondes, sans regeneration (une fois toutes les 5 minutes). */
    static final class Insatiable extends PassiveAbility {
        static final int COOLDOWN = 300;
        Insatiable() { super("yuki_insatiable", "Insatiable", "Quand Yuki devrait mourir, elle reste a un demi-coeur pendant 15 secondes, sans pouvoir regenerer. Une fois toutes les 5 minutes.", Material.TOTEM_OF_UNDYING); }
        @Override public void tick(Player p, CfPlayer cf, AbilityState st) { active(p, System.currentTimeMillis() < st.get("until", 0L)); }
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            if (System.currentTimeMillis() < st.get("until", 0L)) return "<red><bold>INSATIABLE</bold> <white>" + ((st.get("until", 0L) - System.currentTimeMillis()) / 1000 + 1) + "s";
            return st.onCooldown() ? "<gray>Insatiable <red>" + st.cooldownLeftSeconds() + "s" : "<green>Insatiable ✔";
        }
        @Override public void onDamaged(Player victim, EntityDamageEvent e, AbilityState st) {
            boolean active = System.currentTimeMillis() < st.get("until", 0L);
            if (e.getFinalDamage() < victim.getHealth()) return;
            if (active) { e.setDamage(0); victim.setHealth(Math.max(1.0, victim.getHealth())); return; }
            if (st.onCooldown() && !Solo.plugin().game().isTest()) return;
            e.setDamage(0);
            victim.setHealth(1.0);
            st.set("until", System.currentTimeMillis() + 15000L);
            com.kiokouwhite.crossfight.util.Sounds.ability(victim, "yuki_insatiable");
            st.startCooldown((int) Math.ceil(COOLDOWN * Solo.plugin().players().get(victim).cooldownFactor()));
            victim.getWorld().spawnParticle(Particle.SNOWFLAKE, victim.getLocation().add(0, 1, 0), 60, 0.5, 0.8, 0.5, 0.1);
            if (!reworked()) victim.getWorld().playSound(victim.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.5f);
            Msg.send(victim, "<red><bold>Insatiable :</bold> <white>tu tiens a un demi-coeur pendant 15 secondes !");
        }
    }

    /** Pas de regeneration pendant Insatiable. */
    @EventHandler(ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        CfPlayer cf = Solo.plugin().players().get(p);
        if (cf.character() == null || !"yuki".equals(cf.character().id())) return;
        var a = cf.character().ability("yuki_insatiable");
        if (a != null && System.currentTimeMillis() < Solo.plugin().abilities().state(p, a).get("until", 0L)) e.setCancelled(true);
    }

    static final class Insaisissable extends ActiveAbility implements CustomUse {
        Insaisissable() { super("yuki_insaisissable", "Insaisissable", "Jusqu'a trois dashs de 4 blocs en 5 secondes. Un dash qui touche un ennemi lui inflige 1.5 coeur. Yuki est invisible jusqu'au troisieme dash, ou jusqu'a ce qu'elle frappe.", Material.FEATHER, 15); }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) { return false; }
        /** Le premier dash a le son de la capacite (les ailes repliees, Yuki qui disparait) ; les suivants, le leur. */
        @Override public String useSoundKey(Player p, AbilityState st) {
            return st.get("first", true) || !com.kiokouwhite.crossfight.util.Sounds.has("ability.yuki_insaisissable_dash") ? null : "yuki_insaisissable_dash";
        }
        @Override public boolean onUse(Player p, CfPlayer cf, AbilityState st, boolean sneaking) {
            long now = System.currentTimeMillis();
            boolean running = now < st.get("until", 0L) && st.get("dashes", 0) > 0;
            st.set("first", !running);
            if (!running) {
                if (st.onCooldown()) { Msg.actionBar(p, "<red>Insaisissable : encore " + st.cooldownLeftSeconds() + "s"); return true; }
                st.set("until", now + 5000L); st.set("dashes", 3);
                showFor(p, 100);
                st.startCooldown((int) Math.ceil(cooldownSeconds() * cf.cooldownFactor()));
                vanish(p, st, true);
                elancer(p, st);
            }
            // Au deuxieme dash, on ne la voit pas : seuls des flocons a sa forme filent avec elle, puis s'envolent.
            if (running && st.get("dashes", 0) == 2) filer(p);
            dash(p, st);
            int left = st.get("dashes", 0) - 1;
            st.set("dashes", left);
            if (left <= 0) { vanish(p, st, false); hideFor(p); }
            Msg.actionBar(p, "<white>Insaisissable : " + left + " dash(s) restant(s)");
            return true;
        }
        /**
         * Au premier dash, Yuki s'elance et disparait dans des flocons : elle se ramasse, s'elance en avant (son pantin,
         * que ses ennemis voient encore alors que son vrai corps est deja cache), et des flocons taches de sang (pack
         * complet : tools/build_flocons.py) la recouvrent des pieds a la tete des qu'elle se ramasse : elle n'est plus
         * qu'une silhouette de flocons, qui s'elance. Elle disparait d'un coup au milieu de son elan : ses ailes volent en eclats de sang et les flocons s'envolent,
         * chasses vers le haut et sur sa lancee, puis retombent comme de vrais flocons (lentement, en se balancant et
         * en papillonnant), se posent a plat sur le sol et fondent.
         */
        static void elancer(Player p, AbilityState st) {
            Location depart = p.getLocation();
            Vector dir = depart.getDirection().setY(0);
            if (dir.lengthSquared() < 0.01) dir = new Vector(1, 0, 0);
            dir.normalize();
            final Vector vers = dir;
            Puppet pu = Puppet.show(p, "yuki", null, "debout");
            // Sans pantin (pack public) : les flocons la recouvrent sur place, puis s'envolent.
            if (pu == null) {
                double c = Math.cos(Math.toRadians(depart.getYaw())), si = Math.sin(Math.toRadians(depart.getYaw()));
                Runnable seuls = entourer(depart, vers, 52, part -> switch (part) {
                    case "head" -> depart.clone().add(0, 1.75, 0);
                    case "arm_r" -> depart.clone().add(-c * 0.36, 1.15, -si * 0.36);
                    case "arm_l" -> depart.clone().add(c * 0.36, 1.15, si * 0.36);
                    case "leg_r" -> depart.clone().add(-c * 0.12, 0.4, -si * 0.12);
                    case "leg_l" -> depart.clone().add(c * 0.12, 0.4, si * 0.12);
                    default -> depart.clone().add(0, 1.15, 0);
                });
                Bukkit.getScheduler().runTaskLater(Solo.plugin(), seuls, PREND + DISPARAIT);
                return;
            }
            // Les flocons epousent son corps : chacun suit la partie du pantin sur laquelle il s'est pose.
            Runnable lacher = entourer(depart, vers, 52, pu::center);
            pu.face(depart.getYaw());
            pu.pin(depart);
            // Elle garde ses ailes le temps de sa course : elles suivent sa silhouette, tirees en arriere, et ne
            // disparaissent qu'avec elle.
            com.kiokouwhite.crossfight.util.AngelWings ailes = com.kiokouwhite.crossfight.util.AngelWings.of(p);
            if (ailes != null) { ailes.fold(false, o -> false); ailes.pin(dos(depart, 0.1, -0.15)); }
            Runnable replier = () -> { if (ailes != null) { ailes.pin(null); if (st.get("invisible", false)) ailes.fold(true, o -> Effects.isEnemy(p, o)); } };
            pu.pose("yuki_elance_prend", PREND);
            pu.endAfter(PREND + COURSE + 2, 0);
            new BukkitRunnable() {
                int t = 0;
                Location arrivee;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || Puppet.of(p) != pu) { replier.run(); lacher.run(); cancel(); return; }
                    if (t == PREND) {
                        // Son vrai corps, invisible, a deja fini son dash : la silhouette le rejoint.
                        arrivee = p.getLocation();
                        if (arrivee.getWorld() != depart.getWorld() || arrivee.distanceSquared(depart) > 36) arrivee = depart.clone().add(vers.clone().multiply(4));
                        pu.pose("yuki_elance", 3);
                    }
                    // Recouverte, elle n'est plus qu'une silhouette de neige sous ses flocons.
                    if (t == 3) for (String part : BleedingSnow.PARTIES) { pu.look(part, "plein"); pu.tint(part, Color.fromRGB(236, 244, 255)); }
                    if (t > PREND) {
                        double e = Math.min(1, (t - PREND) / (double) COURSE), va = e * e * (3 - 2 * e);
                        Location ici = depart.clone().add(arrivee.toVector().subtract(depart.toVector()).multiply(va));
                        pu.pin(ici);
                        if (ailes != null) ailes.pin(dos(ici, 0.55, -0.45));
                        // Elle disparait d'un coup, au milieu de son elan, et ses flocons s'envolent.
                        if (t - PREND >= DISPARAIT) { lacher.run(); if (ailes != null) eclater(ailes.surface(22), dos(ici, 0.55, -0.45).add(0, 1.4, 0), vers); pu.removeNow(); replier.run(); cancel(); }
                    }
                }
            }.runTaskTimer(Solo.plugin(), 1L, 1L);
        }
        static final int PREND = 5, COURSE = 6, DISPARAIT = 4;
        /**
         * Ses ailes volent en eclats de sang : sur les ailes elles-memes (des points pris sur leur surface, la ou elles
         * sont), des eclats rouges projetes depuis son dos vers le dehors, une brume de sang, et des gouttes qui retombent.
         *
         * @param points sur les ailes ; @param dos d'ou partent les eclats ; @param elan le sens de sa course
         */
        static void eclater(java.util.List<Location> points, Location dos, Vector elan) {
            World w = dos.getWorld();
            java.util.Random rnd = java.util.concurrent.ThreadLocalRandom.current();
            Color sang = Color.fromRGB(150, 6, 18), vif = Color.fromRGB(215, 20, 38), seche = Color.fromRGB(80, 8, 14);
            var bloc = Material.REDSTONE_BLOCK.createBlockData();
            int k = 0;
            for (Location l : points) {
                Vector v = l.toVector().subtract(dos.toVector());
                if (v.lengthSquared() < 1e-4) v = new Vector(0, 1, 0);
                v.normalize().multiply(0.3 + rnd.nextDouble() * 0.35).add(elan.clone().multiply(0.2)).add(new Vector(0, 0.1, 0));
                for (int n = 0; n < 3; n++)
                    w.spawnParticle(Particle.BLOCK, l, 0, v.getX() + (rnd.nextDouble() - 0.5) * 0.25, v.getY() + (rnd.nextDouble() - 0.5) * 0.2, v.getZ() + (rnd.nextDouble() - 0.5) * 0.25, 1.0, bloc);
                w.spawnParticle(Particle.DUST, l, 2, 0.05, 0.05, 0.05, 0, new Particle.DustOptions(k % 3 == 0 ? seche : k % 2 == 0 ? sang : vif, 1.3f + (float) rnd.nextDouble() * 0.6f));
                if (k % 2 == 0) w.spawnParticle(Particle.FALLING_DUST, l, 1, 0.05, 0.05, 0.05, 0, bloc);
                if (k % 4 == 0) w.spawnParticle(Particle.DUST_COLOR_TRANSITION, l, 1, 0.08, 0.08, 0.08, 0, new Particle.DustTransition(vif, seche, 1.8f));
                k++;
            }
        }

        /**
         * Le deuxieme dash, sans Yuki : des flocons taches de sang ranges en pointe de fleche, a hauteur de poitrine,
         * la pointe en avant, comme une fleche humaine qui transperce. Ils traversent le dash avec son corps invisible,
         * puis s'envolent et retombent.
         */
        static void filer(Player p) {
            Location depart = p.getLocation();
            Vector d = depart.getDirection().setY(0);
            if (d.lengthSquared() < 0.01) d = new Vector(1, 0, 0);
            final Vector vers = d.normalize();
            final double cx = -vers.getZ(), cz = vers.getX();        // en travers de sa course
            Location ici = depart.clone();
            final int N = 72, FER = 46;                              // le fer de la fleche, puis sa hampe
            String[] forme = new String[N];
            for (int k = 0; k < N; k++) forme[k] = "p" + k;
            Runnable lacher = entourer(depart, vers, N, part -> {
                if (part.equals("body")) return ici.clone().add(0, 1.1, 0);     // le milieu de la fleche
                int k = Integer.parseInt(part.substring(1));
                double avant, rayon, angle = k * 2.399963;
                if (k < FER) { double le = Math.sqrt((k + 0.5) / FER); avant = 2.3 - 1.7 * le; rayon = 0.44 * le; }
                else { double le = (k - FER + 0.5) / (N - FER); avant = 0.6 - 2.2 * le; rayon = 0.07; }
                double cote = Math.cos(angle) * rayon, haut = Math.sin(angle) * rayon;
                return ici.clone().add(vers.getX() * avant + cx * cote, 1.1 + haut, vers.getZ() * avant + cz * cote);
            }, forme);
            new BukkitRunnable() {
                int t = 0;
                Location arrivee = depart.clone().add(vers.clone().multiply(4));
                @Override public void run() {
                    t++;
                    // Son vrai corps a fini son dash au bout de deux ticks : c'est la que les flocons vont.
                    if (t == 3 && p.isOnline() && p.getWorld().equals(depart.getWorld())) arrivee = p.getLocation();
                    double k = Math.min(1.0, (t - 1) / 5.0), a = k * k * (3 - 2 * k);
                    ici.setX(depart.getX() + (arrivee.getX() - depart.getX()) * a);
                    ici.setY(depart.getY() + (arrivee.getY() - depart.getY()) * a);
                    ici.setZ(depart.getZ() + (arrivee.getZ() - depart.getZ()) * a);
                    if (t >= 7) { lacher.run(); cancel(); }
                }
            }.runTaskTimer(Solo.plugin(), 1, 1);
        }

        /** Ou tombe son dos quand elle se penche : ses pieds, avances de {@code avant} blocs et baisses. */
        static Location dos(Location pieds, double avant, double haut) {
            Vector d = pieds.getDirection().setY(0);
            if (d.lengthSquared() > 0.01) d.normalize(); else d = new Vector(0, 0, 0);
            return pieds.clone().add(d.multiply(avant)).add(0, haut, 0);
        }

        /**
         * Des flocons qui la recouvrent des pieds a la tete, colles a son corps, et qui s'envolent quand on les lache.
         *
         * @param elan   le sens de sa course : laches, les flocons continuent un peu sur sa lancee
         * @param partie ou est, a cet instant, le milieu de chaque partie de son corps ("head", "body", "arm_r"...)
         * @return de quoi les lacher : elle a disparu, les flocons s'envolent
         */
        static Runnable entourer(Location debut, Vector elan, int nombre, java.util.function.Function<String, Location> partie) {
            return entourer(debut, elan, nombre, partie, null);
        }

        /** Les memes flocons, mais ranges selon une forme : {@code forme} nomme la place de chacun ("p0", "p1"...), sans ecart au hasard. */
        static Runnable entourer(Location debut, Vector elan, int nombre, java.util.function.Function<String, Location> partie, String[] forme) {
            World w = debut.getWorld();
            java.util.Random rnd = java.util.concurrent.ThreadLocalRandom.current();
            Color sang = Color.fromRGB(170, 8, 22), vif = Color.fromRGB(220, 24, 42), neige = Color.fromRGB(240, 248, 255);
            Location[] ou = {debut.clone()};
            // Ou va chaque flocon : la tete, le buste, les bras et les jambes, a proportion de leur taille.
            String[] corps = forme != null ? forme : new String[]{"head", "body", "body", "arm_r", "arm_l", "leg_r", "leg_l", "body", "head", "leg_r", "leg_l", "arm_r", "arm_l"};
            boolean[] lache = {false};
            List<ItemDisplay> flocons = new java.util.ArrayList<>();
            List<double[]> vols = new java.util.ArrayList<>();
            List<String> sortes = new java.util.ArrayList<>();
            for (String nom : new String[]{"yuki_flocon", "yuki_flocon_2", "yuki_flocon_3"})
                if (com.kiokouwhite.crossfight.util.Sounds.has("model." + nom)) sortes.add(nom);
            for (int k = 0; !sortes.isEmpty() && k < nombre; k++) {
                ItemStack it = new ItemStack(Material.PAPER);
                var meta = it.getItemMeta();
                meta.setItemModel(new org.bukkit.NamespacedKey(com.kiokouwhite.crossfight.util.Sounds.NS, sortes.get(k % sortes.size())));
                it.setItemMeta(meta);
                // Sur sa peau : un point pris au hasard a la surface de la partie qu'il recouvre.
                String part = corps[k % corps.length];
                double a = rnd.nextDouble() * Math.PI * 2, b = (rnd.nextDouble() - 0.5) * Math.PI;
                double large = forme != null ? 0.03 : part.equals("head") ? 0.27 : part.equals("body") ? 0.26 : 0.15, haut = forme != null ? 0.03 : part.equals("head") ? 0.27 : 0.34;
                double h = forme != null ? 0 : part.equals("head") ? 1.75 : part.startsWith("leg") ? 0.4 : 1.15;
                flocons.add(w.spawn(debut.clone().add(0, h, 0), ItemDisplay.class, d -> {
                    d.setItemStack(it);
                    d.setPersistent(false);
                    d.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                    d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                    d.setTeleportDuration(1);
                    d.setInterpolationDuration(2);
                    d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(0, 0, 0), new org.joml.Quaternionf()));
                }));
                vols.add(new double[]{
                        0,                                       // 0 angle de son envol (connu quand on le lache)
                        rnd.nextBoolean() ? 1 : -1,              // 1 sens de rotation sur lui-meme
                        0,                                       // 2 hauteur d'ou il s'envole
                        0.5 + rnd.nextDouble() * 1.7,            // 3 distance de l'envol
                        0.3 + rnd.nextDouble() * 1.1,            // 4 hauteur de l'envol
                        0.032 + rnd.nextDouble() * 0.026,        // 5 vitesse de chute (blocs par tick)
                        0.14 + rnd.nextDouble() * 0.26,          // 6 ampleur du balancement
                        0.13 + rnd.nextDouble() * 0.1,           // 7 rythme du balancement
                        rnd.nextDouble() * Math.PI * 2,          // 8 dephasage
                        forme != null ? 0.2 + rnd.nextDouble() * 0.1 : 0.42 + rnd.nextDouble() * 0.2,   // 9 taille (petits pour dessiner une forme)
                        0.5 + rnd.nextDouble() * 0.7,            // 10 inclinaison de repos
                        0.05 + rnd.nextDouble() * 0.13,          // 11 vitesse de rotation sur lui-meme
                        rnd.nextInt(3) == 0 ? 0.035 : 0,         // 12 un sur trois descend en spirale
                        Double.NaN,                              // 13 hauteur du sol sous lui
                        -1, 0, 0,                                // 14 tick ou il s'est pose, 15-16 ou
                        Math.floor(h / 1.92 * 2.5),              // 17 tick ou il se pose sur elle : des pieds vers la tete, en un instant
                        Math.cos(a) * Math.cos(b) * large, Math.sin(a) * Math.cos(b) * large, Math.sin(b) * haut,   // 18-20 sa place sur cette partie (x, z, y)
                        0, 0,                                    // 21-22 d'ou il s'envole
                        k % corps.length});                      // 23 la partie qu'il recouvre
            }
            new BukkitRunnable() {
                int ronde = 0, t = 0;
                boolean parti = false;
                final double[][] places = new double[vols.size()][3];
                static final int JET = 9, POSE = 16, FONTE = 10;
                @Override public void run() {
                    Location c = ou[0];
                    if (!lache[0] && ronde < 60) {
                        // Ils la recouvrent : chacun se pose a sa place sur elle, y fremit, et suit son corps qui s'elance.
                        ronde++;
                        java.util.Map<String, Location> ouEst = new java.util.HashMap<>();
                        Location buste = ouEst.computeIfAbsent("body", partie);
                        c = debut.clone(); c.setX(buste.getX()); c.setZ(buste.getZ());
                        ou[0] = c;
                        for (int k = 0; k < flocons.size(); k++) {
                            ItemDisplay d = flocons.get(k);
                            if (!d.isValid()) continue;
                            double[] v = vols.get(k);
                            double age = ronde - v[17];
                            if (age < 0) continue;
                            Location la = ouEst.computeIfAbsent(corps[(int) v[23]], partie);
                            double fremit = 0.02 * Math.sin(v[7] * 6 * ronde + v[8]);
                            double x = la.getX() - c.getX() + v[18] + fremit, y = la.getY() - c.getY() + v[20], z = la.getZ() - c.getZ() + v[19] - fremit;
                            places[k][0] = x; places[k][1] = y; places[k][2] = z;
                            d.teleport(c.clone().add(x, y, z));
                            float s = (float) (v[9] * Math.min(1, (age + 1) / 2));
                            d.setInterpolationDelay(0);
                            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                                    new org.joml.Quaternionf().rotationZ((float) (v[8] + v[1] * 0.12 * ronde)), new org.joml.Vector3f(s, s, s), new org.joml.Quaternionf()));
                        }
                        w.spawnParticle(Particle.SNOWFLAKE, c.clone().add(0, 1, 0), 5, 0.3, 0.6, 0.3, 0.01);
                        if (ronde % 2 == 0) w.spawnParticle(Particle.DUST, c.clone().add(0, 1, 0), 2, 0.3, 0.6, 0.3, 0, new Particle.DustOptions(sang, 1f));
                        return;
                    }
                    if (!parti) {
                        // Elle n'est plus la : il ne reste que les flocons, qui s'envolent d'ou ils etaient sur elle.
                        parti = true;
                        Location milieu = c.clone().add(0, 1.0, 0);
                        w.spawnParticle(Particle.SNOWFLAKE, milieu, 50, 0.25, 0.6, 0.25, 0.09);
                        w.spawnParticle(Particle.DUST, milieu, 30, 0.25, 0.65, 0.25, 0, new Particle.DustOptions(neige, 1.4f));
                        w.spawnParticle(Particle.DUST, milieu, 25, 0.25, 0.65, 0.25, 0, new Particle.DustOptions(vif, 1.3f));
                        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, milieu, 20, 0.3, 0.7, 0.3, 0, new Particle.DustTransition(vif, neige, 1.5f));
                        for (int k = 0; k < flocons.size(); k++) {
                            double[] v = vols.get(k);
                            // Celui qui n'avait pas encore eu le temps de se poser part de son corps quand meme.
                            if (ronde < v[17]) { places[k][0] = v[18]; places[k][1] = 1 + v[20]; places[k][2] = v[19]; }
                            v[21] = places[k][0]; v[2] = places[k][1]; v[22] = places[k][2];
                            v[0] = Math.abs(v[21]) + Math.abs(v[22]) < 0.02 ? rnd.nextDouble() * Math.PI * 2 : Math.atan2(v[22], v[21]) + (rnd.nextDouble() - 0.5) * 0.8;
                            ItemDisplay d = flocons.get(k);
                            if (d.isValid()) { d.setBillboard(org.bukkit.entity.Display.Billboard.FIXED); d.setTeleportDuration(2); }
                        }
                    }
                    t++;
                    boolean reste = false;
                    for (int k = 0; k < flocons.size(); k++) {
                        ItemDisplay d = flocons.get(k);
                        if (!d.isValid()) continue;
                        double[] v = vols.get(k);
                        double x, y, z, taille = v[9];
                        org.joml.Quaternionf tourne;
                        if (v[14] >= 0) {
                            // Pose a plat sur le sol : il y reste un instant, puis fond.
                            double depuis = t - v[14];
                            if (depuis >= POSE + FONTE) { d.remove(); continue; }
                            x = v[15]; z = v[16]; y = v[13] + 0.02;
                            taille *= depuis > POSE ? 1 - (depuis - POSE) / FONTE : 1;
                            tourne = new org.joml.Quaternionf().rotationY((float) v[8]).rotateX((float) (Math.PI / 2));
                        } else {
                            double e = Math.min(1, t / (double) JET), sorti = 1 - (1 - e) * (1 - e), tf = Math.max(0, t - JET);
                            // Il s'envole (vers le haut, vers le dehors, et sur sa lancee a elle), puis retombe : la chute
                            // prend sa vitesse en quelques ticks.
                            double chute = v[5] * (tf < 6 ? tf * tf / 12 : tf - 3);
                            double a = v[0] + v[1] * (0.6 * sorti + v[12] * tf), r = v[3] * sorti;
                            double balance = v[6] * Math.min(1, tf / 8) * Math.sin(v[7] * tf + v[8]);
                            // Le balancement, en travers de sa course ; il ralentit sa chute au bout de chaque oscillation.
                            x = v[21] + Math.cos(a) * r - Math.sin(a) * balance + elan.getX() * 1.1 * sorti;
                            z = v[22] + Math.sin(a) * r + Math.cos(a) * balance + elan.getZ() * 1.1 * sorti;
                            y = v[2] + v[4] * sorti - chute + 0.05 * Math.min(1, tf / 8) * Math.cos(2 * (v[7] * tf + v[8]));
                            if (Double.isNaN(v[13]) && t >= JET) {
                                var sol = w.rayTraceBlocks(c.clone().add(x, y + 0.3, z), new Vector(0, -1, 0), 10, org.bukkit.FluidCollisionMode.NEVER, true);
                                v[13] = sol != null ? sol.getHitPosition().getY() - c.getY() : 0;
                            }
                            if (!Double.isNaN(v[13]) && y <= v[13] + 0.02) {
                                v[14] = t; v[15] = x; v[16] = z; y = v[13] + 0.02;
                                if (k % 3 == 0) w.spawnParticle(Particle.DUST, c.clone().add(x, y + 0.05, z), 2, 0.05, 0, 0.05, 0, new Particle.DustOptions(sang, 0.7f));
                            }
                            // Il papillonne : il penche d'un cote puis de l'autre au rythme du balancement, en tournant.
                            float penche = (float) (v[10] * sorti + 0.75 * Math.sin(v[7] * tf + v[8] + 1.2) * Math.min(1, t / 6.0));
                            tourne = new org.joml.Quaternionf().rotationY((float) (v[1] * v[11] * t + v[8])).rotateX(penche).rotateZ((float) (v[1] * v[11] * 0.6 * t));
                        }
                        reste = true;
                        d.teleport(c.clone().add(x, y, z));
                        float s = (float) Math.max(0, taille);
                        d.setInterpolationDelay(0);
                        d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), tourne, new org.joml.Vector3f(s, s, s), new org.joml.Quaternionf()));
                    }
                    // Un peu de neige qui s'eleve et de sang qui retombe, la ou elle etait.
                    if (t <= 10) {
                        Location milieu = c.clone().add(0, 1.0, 0);
                        w.spawnParticle(Particle.SNOWFLAKE, milieu, 5, 0.5, 0.6, 0.5, 0.03);
                        w.spawnParticle(Particle.FALLING_DUST, milieu.clone().add(0, 0.6, 0), 3, 0.5, 0.3, 0.5, 0, Material.REDSTONE_BLOCK.createBlockData());
                    }
                    if ((!reste && t > 12) || t > 400) { for (ItemDisplay d : flocons) d.remove(); cancel(); }
                }
            }.runTaskTimer(Solo.plugin(), 1L, 1L);
            return () -> lache[0] = true;
        }

        static final double DEGATS_DASH = 3;      // 1.5 coeur
        static void dash(Player p, AbilityState st) {
            Vector dir = p.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() < 0.01) dir = new Vector(1, 0, 0);
            dir.normalize();
            // Un dash qui touche un ennemi lui inflige 1.5 coeur : ceux qui se trouvent sur ses 4 blocs de course, une
            // fois chacun par dash. Ce coup-la ne la fait pas reapparaitre (seule une frappe a la main le fait).
            Location de = p.getLocation();
            st.set("dashing", true);
            try {
                for (LivingEntity e : Effects.enemiesAround(p, de.clone().add(dir.clone().multiply(2)), 4.5)) {
                    Vector vers = e.getLocation().toVector().subtract(de.toVector());
                    double brut = vers.getX() * dir.getX() + vers.getZ() * dir.getZ();
                    if (brut < -0.6) continue;              // derriere elle : son dash ne le touche pas
                    double le = Math.max(0, Math.min(4, brut));
                    double cx = de.getX() + dir.getX() * le - e.getLocation().getX(), cz = de.getZ() + dir.getZ() * le - e.getLocation().getZ();
                    if (cx * cx + cz * cz > 1.2 * 1.2 || Math.abs(e.getLocation().getY() - de.getY()) > 2.2) continue;
                    Effects.damage(e, DEGATS_DASH, p);
                    Location l = e.getLocation().add(0, 1, 0);
                    e.getWorld().spawnParticle(Particle.BLOCK, l, 14, 0.2, 0.3, 0.2, 0.2, Material.REDSTONE_BLOCK.createBlockData());
                    e.getWorld().spawnParticle(Particle.SNOWFLAKE, l, 8, 0.2, 0.3, 0.2, 0.05);
                }
            } finally { st.set("dashing", false); }
            Effects.rush(p, de.clone().add(dir.clone().multiply(4)), 2, Particle.SNOWFLAKE);
            if (!reworked()) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_SNOW_STEP, 1f, 1.4f);
        }
        static void vanish(Player p, AbilityState st, boolean on) {
            com.kiokouwhite.crossfight.util.AngelWings wings = com.kiokouwhite.crossfight.util.AngelWings.of(p);
            if (on) {
                Stealth.hideFromAll(p, "yuki", o -> Effects.isEnemy(p, o)); Stealth.hideArmor(p); st.set("invisible", true);
                // Elle replie ses ailes sur elle ; les ennemis ne les voient pas plus qu'elle.
                if (wings != null) wings.fold(true, o -> Effects.isEnemy(p, o));
            }
            else if (st.get("invisible", false)) {
                Stealth.reveal(p, "yuki"); st.set("invisible", false);
                // Elle reapparait, ses ailes se rouvrent.
                if (reworked()) com.kiokouwhite.crossfight.util.Sounds.on(p, "ability.yuki_insaisissable_fin");
                if (wings != null) wings.fold(false, o -> false);
            }
        }
        @Override public void onDealDamage(Player attacker, LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) { if (!st.get("dashing", false)) vanish(attacker, st, false); }
        @Override public void tick(Player p, CfPlayer cf, AbilityState st) { if (st.get("invisible", false) && System.currentTimeMillis() > st.get("until", 0L)) vanish(p, st, false); }
        @Override public void onUnequip(Player p, CfPlayer cf) { vanish(p, Solo.plugin().abilities().state(p, this), false); }
    }

    static final class Desesperee extends ActiveAbility {
        Desesperee() { super("yuki_desesperee", "Desesperee", "Tous les ennemis a 30 blocs subissent un effet selon la vie de Yuki : moins de 7.5 coeurs Lenteur, moins de 5 Cecite, moins de 2.5 Obscurite, moins de 1 coeur Obscurite, Lenteur III et Faiblesse III.", Material.WITHER_ROSE, 20); }
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            double hp = p.getHealth();
            if (hp >= 15) { Msg.actionBar(p, "<red>Desesperee : il faut avoir moins de 7.5 coeurs."); return false; }
            int n = 0;
            for (LivingEntity e : Effects.enemiesWithin(p, 30)) {
                if (hp < 2) { Effects.give(e, PotionEffectType.DARKNESS, 0, 200); Effects.give(e, PotionEffectType.SLOWNESS, 2, 200); Effects.give(e, PotionEffectType.WEAKNESS, 2, 200); }
                else if (hp < 5) Effects.give(e, PotionEffectType.DARKNESS, 0, 200);
                else if (hp < 10) Effects.give(e, PotionEffectType.BLINDNESS, 0, 200);
                else Effects.give(e, PotionEffectType.SLOWNESS, 0, 200);
                e.getWorld().spawnParticle(Particle.SNOWFLAKE, e.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.05);
                n++;
            }
            if (!reworked()) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.6f, 1.4f);
            Msg.actionBar(p, "<white>Desesperee : " + n + " ennemi(s) touche(s).");
            return true;
        }
    }

    static final class ParfaiteImparfaite extends UltimateAbility {
        ParfaiteImparfaite() { super("yuki_ult", "Parfaite | Imparfaite", "Pendant 20 secondes, tous les ennemis de la carte ont Obscurite et Lenteur II ; Yuki perd temporairement 7.5 coeurs.", Material.SNOW_BLOCK); }
        @Override public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            for (Player o : Bukkit.getOnlinePlayers()) if (Effects.isEnemy(p, o)) { Effects.give(o, PotionEffectType.DARKNESS, 0, 400); Effects.give(o, PotionEffectType.SLOWNESS, 1, 400); Msg.send(o, "<white>Yuki : Obscurite et Lenteur II pendant 20 s !"); }
            for (LivingEntity e : Effects.enemiesWithin(p, 100)) if (!(e instanceof Player)) { Effects.give(e, PotionEffectType.DARKNESS, 0, 400); Effects.give(e, PotionEffectType.SLOWNESS, 1, 400); }
            maxHealthDelta(p, -15, "yuki_ult");
            showFor(p, 400);
            com.kiokouwhite.crossfight.util.AngelWings wings = com.kiokouwhite.crossfight.util.AngelWings.of(p);
            if (wings != null) wings.spread(400);
            Bukkit.getScheduler().runTaskLater(Solo.plugin(), () -> maxHealthDelta(p, 15, "yuki_ult"), 400L);
            World w = p.getWorld();
            w.spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(0, 1, 0), 150, 3, 2, 3, 0.1);
            if (!reworked()) w.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 1f, 0.8f);
            Msg.actionBar(p, "<white>Parfaite | Imparfaite : 20 s");
            return true;
        }
    }

    @Override public String burstName() { return "Monstre"; }
    @Override public String burstDescription() { return "Yuki perd definitivement 7 coeurs : enorme explosion sur 50 blocs, les ennemis a 10 blocs perdent definitivement 9 coeurs."; }
    @Override public boolean burst(Player p, CfPlayer cf, AbilityState st) {
        maxHealthDelta(p, -14, "yuki_burst");
        com.kiokouwhite.crossfight.util.AngelWings wings = com.kiokouwhite.crossfight.util.AngelWings.of(p);
        if (wings != null) wings.blood(true);
        World w = p.getWorld();
        Location c = p.getLocation();
        // L'explosion de 50 blocs, ses cinq ondes comprises, est un seul son (entendu a 48 blocs).
        final boolean reworked = reworked();
        if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(c.clone().add(0, 1, 0), "ability.yuki_burst", 3f);
        new BukkitRunnable() {
            int r = 0;
            @Override public void run() {
                r += 2;
                if (r > 50) { cancel(); return; }
                for (int i = 0; i < 24; i++) { double a = i * Math.PI / 12; w.spawnParticle(Particle.EXPLOSION, c.clone().add(Math.cos(a) * r, 1, Math.sin(a) * r), 1); w.spawnParticle(Particle.SNOWFLAKE, c.clone().add(Math.cos(a) * r, 1.5, Math.sin(a) * r), 3, 0.5, 0.8, 0.5, 0.05); }
                if (r % 10 == 0 && !reworked) w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
            }
        }.runTaskTimer(Solo.plugin(), 0L, 1L);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, c.clone().add(0, 1, 0), 5, 2, 1, 2, 0);
        int n = 0;
        for (LivingEntity e : Effects.enemiesWithin(p, 10)) {
            if (e instanceof Player ep) maxHealthDelta(ep, -18, "yuki_monstre");
            e.setNoDamageTicks(0);
            Effects.damage(e, 18.0, p);
            if (e instanceof Player ep) Msg.send(ep, "<white><bold>Monstre :</bold> <red>tu perds definitivement 9 coeurs !");
            n++;
        }
        Msg.actionBar(p, "<gold>Monstre : " + n + " ennemi(s), -7 coeurs definitifs pour Yuki.");
        return true;
    }

    /** Degats definitifs : on retire les modificateurs permanents a la nouvelle partie seulement. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onNothing(EntityDamageEvent e) { }
}
