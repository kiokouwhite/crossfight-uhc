package com.kiokouwhite.crossfight.character.fireemblem;

import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.PassiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.ArenaWorlds;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.ChoiceMenu;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Weapons;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Byleth - Path of Harmony.
 */
public final class Byleth extends Character implements Listener {

    static final String DIMENSION_WORLD = "crossfight_tenebres";
    static final String SWORD_ID = "byleth_sword";

    public Byleth() {
        super("byleth", "Byleth", Voie.HARMONIE, Material.DIAMOND_SWORD);
        addAbility(new EpeeDuCreateur().bindToWeapon());
        addAbility(new EmblemeDeFeu());
        addAbility(new Tutorat());
        addAbility(new DechainementDEpine());
        setUltimate(new Tenebres());
    }

    @Override
    public ItemStack createWeapon() {
        ItemStack sword = Weapons.melee(Material.DIAMOND_SWORD, 8, "<gold><bold>Epee du Createur", List.of());
        Items.tag(sword, AbilityEngine.ABILITY_KEY, SWORD_ID);
        // Le modele 3D retouche dans Blockbench (tools/build_armes.py), si le pack le contient.
        return com.kiokouwhite.crossfight.util.Models.mark(sword, "epee_createur");
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Epee du Createur (8) : fouet de 30 blocs",
                "<white>Embleme de Feu : vol de vie 25 %, allies 10 %",
                "<white>Tutorat : fait progresser un allie",
                "<white>Dechainement d'Epine : zone qui ejecte, 3 coeurs",
                "<light_purple>Ultime : emprisonne les ennemis dans une dimension");
    }

    /** /cf demo ult (game/DemoAdversaire) : la mise en scene de l'ultime autour d'un mannequin de Byleth. */
    public static void ultDemo(org.bukkit.entity.LivingEntity byleth, List<org.bukkit.entity.LivingEntity> marked,
                               List<org.bukkit.entity.LivingEntity> caught, Runnable carry, Runnable abort) {
        Tenebres.sequence(byleth, marked, caught, carry, abort);
    }

    /** Les Tenebres : un sol noir infini sous un ciel noir, sans aucune lumiere. */
    public static World dimension() {
        World w = ArenaWorlds.get(DIMENSION_WORLD,
                new ArenaWorlds.InfiniteFloorGenerator(Material.BLACK_CONCRETE), World.Environment.THE_END);
        w.setTime(18000);
        return w;
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        Material m = e.getItem().getType();
        if (m != Material.GOLDEN_APPLE && m != Material.ENCHANTED_GOLDEN_APPLE) return;
        Player p = e.getPlayer();
        if (!p.getWorld().getName().equals(DIMENSION_WORLD)) return;
        CfPlayer cf = plugin().players().get(p);
        if (cf.character() != null && "byleth".equals(cf.character().id())) {
            e.setCancelled(true);
            Msg.actionBar(p, "<red>Impossible de manger une pomme doree ici.");
        }
    }

    private static com.kiokouwhite.crossfight.CrossfightPlugin plugin() {
        return com.kiokouwhite.crossfight.CrossfightPlugin.get();
    }

    // ------------------------------------------------------------- fouet d'os

    /** Chaine de segments d'os (BlockDisplay) alignee sur une direction. */
    static final class BoneWhip {
        static final double SEGMENT = 0.5;
        private final List<BlockDisplay> bones = new ArrayList<>();
        private final boolean glowing;

        BoneWhip(boolean glowing) { this.glowing = glowing; }

        void layout(Location origin, Vector dir, double len) {
            int needed = (int) Math.ceil(len / SEGMENT);
            while (bones.size() < needed) bones.add(spawn(origin));
            while (bones.size() > needed) bones.remove(bones.size() - 1).remove();
            var rot = rotationFor(dir);
            for (int i = 0; i < bones.size(); i++) {
                Location l = origin.clone().add(dir.clone().multiply(0.6 + i * SEGMENT)).subtract(0, 0.25, 0);
                BlockDisplay b = bones.get(i);
                b.teleport(l);
                b.setTransformation(transformFor(rot));
            }
        }

        /** Position d'un point du fouet a une distance donnee. */
        static Location pointAt(Location origin, Vector dir, double d) {
            return origin.clone().add(dir.clone().multiply(d)).subtract(0, 0.25, 0);
        }

        void clear() {
            for (BlockDisplay b : bones) b.remove();
            bones.clear();
        }

        private BlockDisplay spawn(Location at) {
            return at.getWorld().spawn(at, BlockDisplay.class, d -> {
                d.setBlock(Material.BONE_BLOCK.createBlockData());
                d.setTeleportDuration(1);
                d.setInterpolationDuration(1);
                d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
                d.setPersistent(false);
                if (glowing) {
                    d.setGlowing(true);
                    d.setGlowColorOverride(org.bukkit.Color.fromRGB(255, 40, 60));
                }
            });
        }

        /** Oriente l'axe Z local du bloc vers la direction donnee. */
        private static org.joml.Quaternionf rotationFor(Vector dir) {
            float yaw = (float) Math.atan2(dir.getX(), dir.getZ());
            float pitch = (float) -Math.asin(Math.max(-1, Math.min(1, dir.getY())));
            return new org.joml.Quaternionf().rotationY(yaw).rotateX(pitch);
        }

        private static org.bukkit.util.Transformation transformFor(org.joml.Quaternionf rot) {
            org.joml.Vector3f scale = new org.joml.Vector3f(0.22f, 0.22f, (float) SEGMENT + 0.05f);
            org.joml.Vector3f offset = new org.joml.Vector3f(-scale.x / 2, -scale.y / 2, -scale.z / 2);
            rot.transform(offset);
            return new org.bukkit.util.Transformation(offset, new org.joml.Quaternionf(rot), scale, new org.joml.Quaternionf());
        }
    }

    // ------------------------------------------------------------------ arme

    static final class EpeeDuCreateur extends ActiveAbility implements com.kiokouwhite.crossfight.ability.EnemyCastable {
        EpeeDuCreateur() {
            super(SWORD_ID, "Epee du Createur", "Clic droit : Byleth se fige et son epee s'etend presque instantanement tout droit sur 30 blocs pour ramener le joueur attrape.", Material.DIAMOND_SWORD, 10);
        }

        /** La portee du fouet, en blocs. */
        static final double RANGE = 30;
        /** Avancee par tick : les 30 blocs en 4 ticks (0,2 s). */
        private static final double SPEED_PER_TICK = RANGE / 4;
        /** Le rappel : a vide, le fouet rentre en 6 ticks ; avec une prise, il ramene sa cible a cette vitesse (blocs par tick). */
        private static final double BACK_PER_TICK = RANGE / 6, PULL_PER_TICK = 1.8;

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            perform(p, p.getEyeLocation().getDirection().normalize(), Effects.enemiesOf(p, null));
            return true;
        }

        @Override
        public boolean castOn(org.bukkit.entity.LivingEntity caster, Player target, AbilityState st) {
            Vector dir = target.getEyeLocation().toVector().subtract(caster.getEyeLocation().toVector());
            if (dir.lengthSquared() < 0.01) dir = caster.getLocation().getDirection();
            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(caster.getLocation(), "ability.byleth_sword");
            perform(caster, dir.normalize(), Effects.enemiesOf(caster, target));
            return true;
        }

        /**
         * Les bruitages refaits de l'epee (tools/atelier_sonore.py --byleth) sont dans le pack : le fouet qui file (joue
         * au lancer par le moteur des capacites), la prise, le rappel et la lame qui se referme, a la place des sons de
         * Minecraft.
         */
        private static boolean reworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.byleth_sword_verrou"); }

        /** Le fouet d'os part tout droit depuis les yeux du lanceur et ramene la premiere cible attrapee. */
        static void perform(org.bukkit.entity.LivingEntity caster, Vector lockedDir, java.util.function.Predicate<org.bukkit.entity.LivingEntity> isTarget) {
            if (!reworked()) caster.getWorld().playSound(caster.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 1f, 1.5f);
            // Le lanceur est immobilise tant que le fouet est sorti (au plus 3 secondes de securite).
            Effects.root(caster, 60);
            // Byleth se fend et tend le bras de l'epee droit devant : la lame-fouet part de sa main.
            final var puppet = caster instanceof Player pl ? com.kiokouwhite.crossfight.util.Puppet.show(pl, "byleth", DechainementDEpine.heldSword(pl), "debout") : null;
            if (puppet != null) {
                Location facing = caster.getLocation().clone();
                facing.setDirection(lockedDir);
                puppet.face(facing.getYaw());
                puppet.pose("byleth_epee_tendue", 1);
                puppet.endAfter(60, 4);
            }
            BoneWhip whip = new BoneWhip(false);
            new BukkitRunnable() {
                double length = 0;
                boolean retracting = false;
                org.bukkit.entity.LivingEntity caught;
                int pulled;

                @Override public void run() {
                    if (!caster.isValid() || caster.isDead()) { clear(); cancel(); return; }
                    if (retracting && caught != null) {
                        // La prise revient avec le fouet : il la tire vers Byleth, tick apres tick, et raccourcit avec elle.
                        Vector pull = caster.getLocation().toVector().subtract(caught.getLocation().toVector());
                        double dist = pull.length();
                        if (!caught.isValid() || caught.isDead() || !caught.getWorld().equals(caster.getWorld()) || dist < 2.5 || ++pulled > 40) {
                            // Arrivee devant Byleth, la prise s'arrete net : sans cela, son elan l'emporterait derriere elle.
                            if (caught.isValid()) caught.setVelocity(new Vector(0, Math.min(0, caught.getVelocity().getY()), 0));
                            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(start(), "ability.byleth_sword_verrou");
                            clear(); cancel(); return;
                        }
                        caught.setVelocity(pull.normalize().multiply(Math.min(PULL_PER_TICK, dist)).setY(Math.max(0.12, pull.getY() * 0.3)));
                        if (caught instanceof Player cp) Effects.noFallUntil(cp, 3000);
                        length = Math.max(0.5, dist - 0.6);
                        whip.layout(start(), caught.getLocation().add(0, 1, 0).toVector().subtract(start().toVector()).normalize(), length);
                        if (pulled % 3 == 0) stone();
                        return;
                    }
                    if (retracting) {
                        length -= BACK_PER_TICK;
                        if (length <= 0) {
                            // La lame est rentree : elle redevient epee.
                            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(start(), "ability.byleth_sword_verrou");
                            clear(); cancel(); return;
                        }
                        whip.layout(start(), lockedDir, length);
                        stone();
                        return;
                    }
                    double from = length;
                    length = Math.min(RANGE, length + SPEED_PER_TICK);
                    Location eye = caster.getEyeLocation();
                    // Le fouet s'arrete sur un mur.
                    for (double d = 0.5; d <= length; d += 0.5) {
                        if (!eye.clone().add(lockedDir.clone().multiply(d)).getBlock().isPassable()) {
                            length = Math.max(0.5, d - 0.5);
                            retract();
                            break;
                        }
                    }
                    whip.layout(start(), lockedDir, length);
                    // La pointe avance vite : on cherche la cible tout le long du troncon parcouru ce tick.
                    for (double d = Math.min(from + 0.5, length); d <= length + 1e-6; d += 0.5) {
                        Location tip = eye.clone().add(lockedDir.clone().multiply(d));
                        for (org.bukkit.entity.LivingEntity enemy : Effects.within(tip, 1.2, isTarget)) {
                            if (enemy == caster) continue;
                            length = d;
                            whip.layout(start(), lockedDir, length);
                            caught = enemy;
                            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(enemy.getLocation().add(0, 1, 0), "ability.byleth_sword_prise");
                            else enemy.getWorld().playSound(enemy.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1f, 0.7f);
                            enemy.getWorld().spawnParticle(Particle.CRIT, enemy.getLocation().add(0, 1, 0), 15, 0.3, 0.4, 0.3, 0.1);
                            Effects.say(enemy, "<gold>Byleth t'attrape avec son epee !");
                            Effects.say(caster, "<gold>Attrape !");
                            retract();
                            return;
                        }
                    }
                    if (length >= RANGE) retract();
                }

                /** Le fouet revient (prise, mur ou bout de sa portee). */
                void retract() {
                    if (retracting) return;
                    retracting = true;
                    stone();
                }

                /** Une pierre du fouet qui revient, a son bout : a chaque tick du rappel, de plus en plus pres de Byleth. */
                void stone() {
                    if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(BoneWhip.pointAt(start(), lockedDir, 0.6 + length), "ability.byleth_sword_rappel");
                }

                /** Le fouet sort de la main tendue (des yeux, sans modele articule). */
                Location start() {
                    if (puppet != null && caster instanceof Player pl && com.kiokouwhite.crossfight.util.Puppet.of(pl) == puppet) return puppet.hand();
                    return caster.getEyeLocation();
                }

                void clear() {
                    whip.clear();
                    Effects.unroot(caster);
                    if (puppet != null && caster instanceof Player pl && com.kiokouwhite.crossfight.util.Puppet.of(pl) == puppet) puppet.endAfter(0, 4);
                }
            }.runTaskTimer(plugin(), 0L, 1L);
        }
    }

    // --------------------------------------------------------------- pouvoirs

    static final class EmblemeDeFeu extends PassiveAbility {
        EmblemeDeFeu() {
            super("byleth_embleme", "Embleme de Feu", "Byleth regenere 25 % des degats qu'elle inflige, ses allies a moins de 10 blocs 10 %.", Material.BLAZE_ROD);
        }

        @Override
        public void onDealDamage(Player attacker, org.bukkit.entity.LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) {
            double dmg = e.getFinalDamage();
            if (dmg <= 0) return;
            signal(attacker);
            allies(attacker, !Effects.alliesWithin(attacker, 10).isEmpty());
            Bukkit.getScheduler().runTask(plugin(), () -> {
                Effects.heal(attacker, dmg * 0.25);
                for (var ally : Effects.alliesWithin(attacker, 10)) Effects.heal(ally, dmg * 0.10);
            });
        }
    }

    /** Les lignes du Tutorat recu par ce joueur, pour le bas du tableau de droite (Tutorat.sidebar). */
    public static List<String> tutoratLines(Player student) { return Tutorat.sidebar(student); }

    /** /cf demo tutorat : met ou retire le joueur de la demonstration (vrai : il y entre). */
    public static boolean tutoratDemo(Player p) {
        if (Tutorat.DEMO.remove(p.getUniqueId())) return false;
        Tutorat.DEMO.add(p.getUniqueId());
        return true;
    }

    /** Un clic droit d'un joueur : s'il est dans la demonstration du Tutorat, le menu s'ouvre. */
    public static void tutoratDemoClick(Player p) {
        if (Tutorat.DEMO.contains(p.getUniqueId()) && Tutorat.current != null) Tutorat.current.demoMenu(p);
    }

    public static void tutoratDemoQuit(Player p) { Tutorat.DEMO.remove(p.getUniqueId()); }

    /**
     * Tutorat : Byleth choisit une categorie pour l'allie le plus proche, qui gagne
     * 50 a 90 XP. A 100 XP, un niveau (max 4 par categorie).
     *  - Maitrise d'arme : +0.2 degats par niveau
     *  - Entrainement physique : +0.2 Force, Resistance ou Vitesse par niveau
     *  - Amelioration de capacite : -5 % de temps de chargement par niveau
     */
    static final class Tutorat extends ActiveAbility {

        static final class Progress {
            final int[] level = new int[3];
            final double[] xp = new double[3];
            double force, speed, resistance, weapon;
        }

        private final Map<UUID, Progress> progress = new HashMap<>();
        /** Les eleves fictifs du mode test (un joueur seul) : leur progression n'a aucun effet. */
        private final Map<String, Progress> placeholders = new HashMap<>();
        private static final String[] CATEGORIES = {"Maitrise d'arme", "Entrainement physique", "Amelioration de capacite"};
        private static final String[] SHORT = {"arme", "physique", "capacites"};
        /** Le Tutorat du jeu (un seul Byleth par partie) : le tableau de droite y lit la progression de chaque eleve. */
        private static Tutorat current;
        { current = this; }

        /**
         * Ce que le tableau de droite ecrit en bas pour un eleve de Byleth, pour une categorie ou il a progresse : son
         * nom (« Tutorat arme »), une barre remplie selon son XP avec le niveau ecrit dessus, et l'XP sur 100 dessous
         * (pas au niveau maximum, ou la barre est pleine). S'il a progresse dans plusieurs categories, l'affichage passe
         * de l'une a l'autre toutes les 3 secondes. Sans le pack, une seule ligne de texte (« Tutorat arme niv. 2
         * 40/100 »). Vide pour qui n'a rien appris.
         */
        static List<String> sidebar(Player student) {
            Progress pr = current == null ? null : current.progress.get(student.getUniqueId());
            if (pr == null) return List.of();
            List<Integer> learnt = new java.util.ArrayList<>();
            for (int cat = 0; cat < 3; cat++) if (pr.level[cat] > 0 || pr.xp[cat] > 0) learnt.add(cat);
            if (learnt.isEmpty()) return List.of();
            int cat = learnt.get((int) (System.currentTimeMillis() / 3000L % learnt.size()));
            int level = Math.max(0, Math.min(4, pr.level[cat])), xp = level >= 4 ? 100 : (int) pr.xp[cat];
            if (!FireEmblem.drawsBar(student))
                return List.of("<gold>Tutorat <white>" + SHORT[cat] + " <yellow>niv. " + level + (level >= 4 ? "" : " <gray>" + xp + "/100"));
            List<String> out = new java.util.ArrayList<>();
            out.add("<gold>Tutorat <white>" + SHORT[cat]);
            out.addAll(FireEmblem.gauge(level == 0 ? 0 : 4 + level, xp, level < 4));
            return out;
        }

        /** Les joueurs de la demonstration (/cf demo tutorat) : un clic droit leur donne une lecon, sans Byleth. */
        static final java.util.Set<UUID> DEMO = new java.util.HashSet<>();
        private final Map<UUID, Long> demoClicks = new HashMap<>();

        /**
         * La demonstration : le joueur choisit sous quel personnage il recoit la lecon (sa tete sur la carte d'EXP), puis
         * le domaine. La lecon est vraie (bonus, barre du tableau) et fait toujours gagner un niveau ; un domaine deja
         * au niveau 4 repart de zero.
         */
        private void demoMenu(Player p) {
            long now = System.currentTimeMillis();
            if (now - demoClicks.getOrDefault(p.getUniqueId(), 0L) < 600) return;
            demoClicks.put(p.getUniqueId(), now);
            if (p.getOpenInventory().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING) return;
            List<Character> who = new ArrayList<>();
            CfPlayer cf = plugin().players().get(p);
            // Deux eleves, en cartes illustrees comme le menu de Byleth : son propre personnage s'il est de Fire Emblem,
            // puis les autres de la licence.
            Character me = plugin().characters().character("byleth");
            if (me == null) return;
            if (cf != null && cf.character() != null && cf.character() != me && me.licence().characters().contains(cf.character())) who.add(cf.character());
            for (Character c : me.licence().characters()) if (c != me && !who.contains(c) && who.size() < 2) who.add(c);
            List<ChoiceMenu.Option> options = new ArrayList<>();
            for (Character c : who) {
                options.add(new ChoiceMenu.Option(Material.PLAYER_HEAD, c.name(), List.of("<gray>Recevoir la lecon de Byleth sous ce personnage"),
                        () -> demoCategory(p, c)).withCard(c.id()));
            }
            ChoiceMenu.open(p, "<dark_gray>Quel élève ?", options, pl -> { });
        }

        private void demoCategory(Player p, Character c) {
            Progress pr = progress.computeIfAbsent(p.getUniqueId(), u -> new Progress());
            List<ChoiceMenu.Option> options = new ArrayList<>();
            String[] models = {"tutorat_arme", "tutorat_physique", "tutorat_capacite"};
            for (int i = 0; i < 3; i++) {
                final int cat = i;
                options.add(new ChoiceMenu.Option(Material.PAPER, CATEGORIES[i], List.of(
                        "<white>Niveau " + pr.level[i] + "/4 <gray>(" + (int) pr.xp[i] + " XP)"), () -> {
                    if (pr.level[cat] >= 4) {                      // au maximum : le domaine repart de zero, ses bonus retires
                        if (cat == 0) pr.weapon = 0;
                        else if (cat == 1) pr.force = pr.speed = pr.resistance = 0;
                        else { CfPlayer acf = plugin().players().get(p); if (acf != null) acf.scaleCooldown(Math.pow(1 / 0.95, pr.level[cat])); }
                        pr.level[cat] = 0;
                        pr.xp[cat] = 0;
                    }
                    // de quoi passer un niveau : le tirage habituel (50 a 90), releve s'il ne suffit pas
                    int gain = Math.max(ThreadLocalRandom.current().nextInt(50, 91), 100 - (int) pr.xp[cat]);
                    teach(null, p, c.name(), pr, cat, null, gain, c.id());
                }, models[i]));
            }
            ChoiceMenu.openCentered(p, "<dark_gray>Quel domaine entraîner ?", options, pl -> { });
        }

        Tutorat() {
            super("byleth_tutorat", "Tutorat", "Fait progresser un allie, ou qu'il soit, dans une categorie : arme, physique ou capacites.",
                    Material.BOOK, 15 * 60);
        }

        /** Le Tutorat n'a pas d'effet sur Byleth : pas de carte a gauche (le gain de l'eleve s'ecrit a droite). */
        @Override
        public boolean hudShown(Player p) { return false; }

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            // Mannequin en troisieme personne : son eleve est le testeur qui le pilote. Pas de choix d'allie, on passe
            // tout de suite a celui du domaine, et la lecon s'applique vraiment au testeur.
            if (com.kiokouwhite.crossfight.util.MannequinPlayer.isProxy(p)) {
                UUID id = com.kiokouwhite.crossfight.util.MannequinPlayer.controllerId(p);
                Player tester = id == null ? null : Bukkit.getPlayer(id);
                if (tester == null) return false;
                startReading(p);
                chooseCategory(p, tester, tester.getName(), progress.computeIfAbsent(id, u -> new Progress()), st);
                return true;
            }
            // Tous les allies vivants, quelle que soit la distance (meme dans un autre monde).
            List<org.bukkit.entity.LivingEntity> allies = new ArrayList<>();
            for (World world : Bukkit.getWorlds()) {
                for (org.bukkit.entity.LivingEntity e : world.getLivingEntities()) {
                    if (Effects.isAlly(p, e)) allies.add(e);
                }
            }
            // Etape 1 : choisir l'allie a former. Fire Emblem joue en trio : les deux allies, chacun montre par la carte
            // illustree de son personnage (ChoiceMenu, menu a cartes).
            List<ChoiceMenu.Option> options = new ArrayList<>();
            boolean test = plugin().game().isTest();
            // En mode test, un allie sans personnage (un mannequin) prend la carte d'un autre personnage de la licence.
            List<String> spare = new ArrayList<>();
            Character me = plugin().characters().character("byleth");
            if (test && me != null) for (Character c : me.licence().characters()) if (c != me) spare.add(c.id());
            if (allies.isEmpty()) {
                if (!test) {
                    Msg.actionBar(p, "<red>Tutorat : aucun allie en vie.");
                    return false;
                }
                // Mode test, seul : deux eleves fictifs, pour voir les menus et la lecture. Rien n'est applique.
                for (int k = 0; k < 2; k++) {
                    String card = k < spare.size() ? spare.get(k) : null;
                    var c = card == null ? null : plugin().characters().character(card);
                    String name = c != null ? c.name() : "Eleve " + (k + 1);
                    Progress pr = placeholders.computeIfAbsent(p.getUniqueId() + ":" + k, u -> new Progress());
                    List<String> lore = new ArrayList<>();
                    for (int i = 0; i < 3; i++) lore.add("<gray>" + CATEGORIES[i] + " : <white>" + pr.level[i] + "/4 <dark_gray>(" + (int) pr.xp[i] + " XP)");
                    lore.add("<dark_gray>Mode test : aucun effet reel");
                    options.add(new ChoiceMenu.Option(Material.PLAYER_HEAD, name, lore, () -> chooseCategory(p, null, name, pr, st)).withCard(card));
                }
            }
            for (org.bukkit.entity.LivingEntity ally : allies) {
                Progress pr = progress.computeIfAbsent(ally.getUniqueId(), u -> new Progress());
                String card = com.kiokouwhite.crossfight.character.duo.Synergy.characterOf(ally);
                if (card == null && !spare.isEmpty()) card = spare.remove(0);
                else spare.remove(card);
                var c = card == null ? null : plugin().characters().character(card);
                List<String> lore = new ArrayList<>();
                if (c != null) lore.add("<gray>Personnage : <white>" + c.name());
                for (int i = 0; i < 3; i++) lore.add("<gray>" + CATEGORIES[i] + " : <white>" + pr.level[i] + "/4 <dark_gray>(" + (int) pr.xp[i] + " XP)");
                lore.add(ally.getWorld().equals(p.getWorld())
                        ? "<gray>Distance : " + (int) ally.getLocation().distance(p.getLocation()) + " blocs"
                        : "<gray>Dans une autre dimension");
                options.add(new ChoiceMenu.Option(ally instanceof Player ? Material.PLAYER_HEAD : Material.ZOMBIE_HEAD,
                        allyName(ally), lore, () -> chooseCategory(p, ally, allyName(ally), pr, st)).withCard(card));
            }
            startReading(p);
            ChoiceMenu.open(p, "<dark_gray>Quel allié former ?", options,
                    pl -> { st.clearCooldown(); Msg.actionBar(pl, "<gray>Tutorat annule."); stopReading(pl, 0); });
            // Le temps de chargement ne part que si une categorie est choisie.
            return true;
        }

        /** Etape 2 : choisir la categorie. */
        private void chooseCategory(Player p, org.bukkit.entity.LivingEntity ally, String name, Progress pr, AbilityState st) {
            if (ally != null && (!ally.isValid() || ally.isDead())) {
                Msg.actionBar(p, "<red>Tutorat : " + name + " n'est plus disponible.");
                st.clearCooldown();
                stopReading(p, 0);
                return;
            }
            List<ChoiceMenu.Option> options = new ArrayList<>();
            Material[] icons = {Material.PAPER, Material.PAPER, Material.PAPER};
            String[] models = {"tutorat_arme", "tutorat_physique", "tutorat_capacite"};
            String[] desc = {"+0.2 degats par niveau", "+0.2 Force, Resistance ou Vitesse par niveau", "-5 % de temps de chargement par niveau"};
            for (int i = 0; i < 3; i++) {
                final int cat = i;
                options.add(new ChoiceMenu.Option(icons[i], CATEGORIES[i], List.of(
                        "<gray>" + desc[i],
                        "<white>Niveau " + pr.level[i] + "/4 <gray>(" + (int) pr.xp[i] + " XP)"),
                        () -> teach(p, ally, name, pr, cat, st, 0, null), models[i]));
            }
            ChoiceMenu.openCentered(p, "<dark_gray>Quel domaine entraîner ?", options,
                    pl -> { st.clearCooldown(); Msg.actionBar(pl, "<gray>Tutorat annule."); stopReading(p, 0); });
        }

        private static String allyName(org.bukkit.entity.LivingEntity e) {
            return e instanceof Player pl ? pl.getName() : "Mannequin allie";
        }

        /** byleth et st nuls, gain et character donnes : la lecon de la demonstration (/cf demo tutorat), sans Byleth. */
        private void teach(Player byleth, org.bukkit.entity.LivingEntity ally, String name, Progress pr, int cat, AbilityState st, int forced, String character) {
            if (byleth != null && pr.level[cat] >= 4) {
                Msg.send(byleth, "<red>" + name + " est deja au niveau maximum en " + CATEGORIES[cat] + ".");
                st.clearCooldown();
                stopReading(byleth, 0);
                return;
            }
            int gain = forced > 0 ? forced : ThreadLocalRandom.current().nextInt(50, 91);
            final double before = pr.xp[cat];
            int levels = 0;
            pr.xp[cat] += gain;
            String bonusText = "";
            java.util.Set<String> gained = new java.util.LinkedHashSet<>();     // ce que les niveaux passes ont donne
            while (pr.xp[cat] >= 100 && pr.level[cat] < 4) {
                pr.xp[cat] -= 100;
                pr.level[cat]++;
                levels++;
                switch (cat) {
                    case 0 -> { pr.weapon += 0.2; bonusText = "<gold>+0.2 degats"; gained.add("arme"); }
                    case 1 -> {
                        int roll = ThreadLocalRandom.current().nextInt(3);
                        if (roll == 0) { pr.force += 0.2; bonusText = "<red>+0.2 Force"; gained.add("force"); }
                        else if (roll == 1) { pr.resistance += 0.2; bonusText = "<gray>+0.2 Resistance"; gained.add("resistance"); }
                        else { pr.speed += 0.2; bonusText = "<aqua>+0.2 Vitesse"; gained.add("vitesse"); }
                    }
                    default -> {
                        if (ally instanceof Player ap) {
                            CfPlayer acf = plugin().players().get(ap);
                            acf.scaleCooldown(0.95);
                        }
                        bonusText = "<yellow>-5 % de temps de chargement";
                        gained.add("capacites");
                    }
                }
            }
            if (ally != null) Boosts.set(ally, "tutorat", new Boosts.Boost(pr.force, pr.speed, pr.resistance, pr.weapon));
            // Ce que l'eleve vient de gagner, en haut a droite de son ecran pendant 15 secondes (hud/InfluenceHud).
            if (ally instanceof Player ap) for (String g : gained) com.kiokouwhite.crossfight.hud.InfluenceHud.threat(ap, "byleth_tutorat_" + g, true, 15 * 20);
            if (byleth != null) Msg.send(byleth, "<gold>Tutorat : " + name + " gagne " + gain + " XP en " + CATEGORIES[cat]
                    + " <gray>(niveau " + pr.level[cat] + ", " + (int) pr.xp[cat] + " XP)"
                    + (bonusText.isEmpty() ? "" : " <gray>- " + bonusText));
            // (en troisieme personne, l'eleve est le testeur, qui recoit deja les messages et la carte de Byleth)
            boolean self = byleth != null && ally != null && ally.getUniqueId().equals(com.kiokouwhite.crossfight.util.MannequinPlayer.controllerId(byleth));
            if (!self && ally instanceof Player ap) {
                Msg.send(ap, "<gold>Byleth t'enseigne " + CATEGORIES[cat] + " : +" + gain + " XP"
                        + (bonusText.isEmpty() ? "" : " <gray>- niveau " + pr.level[cat] + " ! " + bonusText));
            }
            var heard = ally != null ? ally : byleth;
            // La lecon recue, la ou est l'eleve : une harpe qui monte en la et des cloches (ability.byleth_tutorat_lecon).
            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(heard.getLocation().add(0, 1, 0), "ability.byleth_tutorat_lecon");
            else heard.getWorld().playSound(heard.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            // La carte d'EXP au bas de l'ecran, pour Byleth et pour son eleve : la barre monte de l'ancienne valeur a la nouvelle.
            String card = character != null ? character : ally != null ? com.kiokouwhite.crossfight.character.duo.Synergy.characterOf(ally) : null;
            if (card == null) for (Character c : plugin().characters().character("byleth").licence().characters()) if (c.name().equals(name)) card = c.id();
            if (byleth != null) card(byleth, card, before, gain, levels, pr.level[cat]);
            if (!self && ally instanceof Player ap) card(ap, card, before, gain, levels, pr.level[cat]);
            // La lecon est donnee : elle lit encore un instant, puis referme son livre.
            if (byleth != null) stopReading(byleth, 30);
        }

        private static final net.kyori.adventure.key.Key CARD_FONT = net.kyori.adventure.key.Key.key("crossfight", "tutorat");
        private static String back(int n) { return String.valueOf((char) (0xE900 + n)); }
        private static String ahead(int n) { return String.valueOf((char) (0xEA00 + n)); }

        /**
         * La carte d'EXP (tools/build_tutorat_exp.py), en sous-titre : la tete de l'eleve, "EXP", la barre, le nombre et
         * le niveau du domaine. fill : les pixels remplis (0 a 60) ; gold : la barre pleine et doree du passage de niveau.
         */
        private static net.kyori.adventure.text.Component cardFrame(Player viewer, String character, int fill, int number, boolean gold, int level) {
            var c = net.kyori.adventure.text.Component.text();
            java.util.function.Function<String, net.kyori.adventure.text.Component> own = s ->
                    net.kyori.adventure.text.Component.text(s).font(CARD_FONT).color(net.kyori.adventure.text.format.NamedTextColor.WHITE);
            c.append(own.apply("\uE800" + back(155) + ahead(5)));
            var head = com.kiokouwhite.crossfight.util.Heads.prefix(viewer, character);
            c.append(head != null ? head : own.apply(ahead(14)));
            // La carte est mesuree sur les lettres de Minecraft : quand le pack change la police du jeu (font.police_texte),
            // ses textes restent ecrits dans celle d'origine ("minecraft:include/default", qui n'a pas d'espace).
            var plain = com.kiokouwhite.crossfight.util.Sounds.has("font.police_texte")
                    ? net.kyori.adventure.key.Key.key("minecraft", "include/default") : net.kyori.adventure.key.Key.key("minecraft", "default");
            c.append(net.kyori.adventure.text.Component.text("EXP").font(plain).color(net.kyori.adventure.text.format.NamedTextColor.WHITE));
            String bar = ahead(3) + "\uE801" + back(61);
            if (gold) bar += "\uE802" + back(61);
            else if (fill > 0) bar += (char) (0xE810 + fill) + back(fill + 1);
            c.append(own.apply(bar + ahead(63)));
            String digits = String.valueOf(number);
            c.append(net.kyori.adventure.text.Component.text(digits).font(plain).color(net.kyori.adventure.text.format.NamedTextColor.GOLD));
            // Le niveau du domaine, a droite : "Nv 2" (22 pixels), a 22 pixels du debut du nombre.
            c.append(own.apply(ahead(Math.max(1, 22 - 6 * digits.length()))));
            var tint = gold ? net.kyori.adventure.text.format.NamedTextColor.GOLD : net.kyori.adventure.text.format.NamedTextColor.WHITE;
            c.append(net.kyori.adventure.text.Component.text("Nv").font(plain).color(tint));
            c.append(own.apply(ahead(4)));           // l'espace de « Nv 2 », quatre pixels
            c.append(net.kyori.adventure.text.Component.text(String.valueOf(level)).font(plain).color(tint));
            c.append(own.apply(ahead(8)));
            return c.build();
        }

        /**
         * Joue la carte d'EXP a {@code viewer} : un temps sur l'ancienne valeur, la montee, puis la valeur finale. A chaque
         * niveau passe : la barre pleine et doree, « LVL UP ! » au-dessus de la carte et son bruitage, puis la barre repart
         * de zero au niveau suivant. level : le niveau du domaine apres la lecon.
         */
        private static void card(Player viewer, String character, double before, int gain, int levels, int level) {
            if (!com.kiokouwhite.crossfight.util.Sounds.has("font.tutorat") || !com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(viewer)) return;
            final int first = level - levels;
            List<int[]> frames = new ArrayList<>();     // {pixels remplis, nombre, dore (2 : le debut d'un passage de niveau), niveau, « LVL UP ! »}
            for (int i = 0; i < 6; i++) frames.add(new int[]{(int) Math.round(Math.min(100, before) * 0.6), (int) Math.min(100, before), 0, first, 0});
            int passed = 0, banner = 0;
            for (int i = 1; i <= 30; i++) {
                double v = before + gain * i / 30.0;
                int now = Math.min(levels, (int) (v / 100));
                if (now > passed) {
                    passed = now;
                    banner = 30;
                    for (int k = 0; k < 8; k++) frames.add(new int[]{60, 100, k == 0 ? 2 : 1, first + now, banner-- > 0 ? 1 : 0});
                }
                double shown = Math.min(100, v - 100 * now);
                frames.add(new int[]{(int) Math.round(shown * 0.6), (int) shown, 0, first + now, banner-- > 0 ? 1 : 0});
            }
            for (int i = 0; i < 30; i++) { int[] last = frames.get(frames.size() - 1); frames.add(new int[]{last[0], last[1], 0, last[3], banner-- > 0 ? 1 : 0}); }
            var times = net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(400), java.time.Duration.ofMillis(350));
            new BukkitRunnable() {
                int i = 0;
                @Override public void run() {
                    if (!viewer.isOnline() || i >= frames.size()) { cancel(); return; }
                    int[] f = frames.get(i++);
                    if (f[2] == 2) {
                        if (com.kiokouwhite.crossfight.util.Sounds.has("ability.byleth_tutorat_niveau"))
                            viewer.playSound(viewer.getLocation(), "crossfight:ability.byleth_tutorat_niveau", org.bukkit.SoundCategory.PLAYERS, 1f, 1f);
                        else viewer.playSound(viewer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
                    }
                    viewer.showTitle(net.kyori.adventure.title.Title.title(
                            f[4] == 1 ? net.kyori.adventure.text.Component.text("LVL UP !").color(net.kyori.adventure.text.format.NamedTextColor.GOLD) : net.kyori.adventure.text.Component.empty(),
                            cardFrame(viewer, character, f[0], f[1], f[2] != 0, f[3]), times));
                }
            }.runTaskTimer(plugin(), 4L, 1L);
        }

        // ------------------------------------------------------------ la lecture

        /** Les bruitages refaits du Tutorat (tools/atelier_sonore.py --byleth) sont dans le pack. */
        private static boolean reworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.byleth_tutorat_lecon"); }

        /** Les pantins de celles qui sont en train de lire. */
        private static final Map<UUID, com.kiokouwhite.crossfight.util.Puppet> READING = new HashMap<>();

        /** Le livre ouvert du pack (items/book_open.json) ou l'une des trois images de la page qui tourne. */
        private static ItemStack book(String look) {
            ItemStack it = new ItemStack(Material.BOOK);
            var meta = it.getItemMeta();
            meta.setItemModel(new org.bukkit.NamespacedKey("crossfight", look));
            it.setItemMeta(meta);
            return it;
        }

        /** Byleth ouvre un livre devant elle et le lit, en tournant une page toutes les secondes et demie. */
        private static void startReading(Player p) {
            var puppet = com.kiokouwhite.crossfight.util.Puppet.show(p, "byleth", book("book_open"), "debout");
            if (puppet == null) return;
            puppet.pose("byleth_tutorat", 5);
            READING.put(p.getUniqueId(), puppet);
            final String[] flip = {"book_turn1", "book_turn2", "book_turn3", "book_open"};
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || READING.get(p.getUniqueId()) != puppet || com.kiokouwhite.crossfight.util.Puppet.of(p) != puppet) {
                        READING.remove(p.getUniqueId(), puppet);
                        cancel();
                        return;
                    }
                    int phase = (t - 16) % 30;   // premiere page au bout de 0,8 s, puis une toutes les 1,5 s
                    if (t >= 16 && phase < 8 && phase % 2 == 0) {
                        puppet.heldLook(book(flip[phase / 2]));
                        if (phase == 0) {
                            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 1, 0), "ability.byleth_tutorat_page");
                            else p.getWorld().playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
                        }
                    }
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }

        /** Elle referme son livre dans {@code delay} ticks. */
        private static void stopReading(Player p, int delay) {
            var puppet = READING.remove(p.getUniqueId());
            if (puppet == null || com.kiokouwhite.crossfight.util.Puppet.of(p) != puppet) return;
            puppet.endAfter(delay, 4);
            // Le livre se referme au moment ou elle le ferme (ability.byleth_tutorat_ferme).
            if (reworked()) Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                if (p.isOnline()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 1, 0), "ability.byleth_tutorat_ferme");
            }, Math.max(1, delay));
        }

        @Override
        public void onEquip(Player p, CfPlayer cf) {
            // Les allies gardent leurs bonus de Tutorat apres une mort.
            for (Player ally : Bukkit.getOnlinePlayers()) {
                Progress pr = progress.get(ally.getUniqueId());
                if (pr != null) Boosts.set(ally, "tutorat", new Boosts.Boost(pr.force, pr.speed, pr.resistance, pr.weapon));
            }
        }
    }

    static final class DechainementDEpine extends ActiveAbility implements com.kiokouwhite.crossfight.ability.EnemyCastable {
        DechainementDEpine() {
            super("byleth_epine", "Dechainement d'Epine", "Byleth balaie un grand arc avec son epee-fouet : les ennemis dans la zone de 5 blocs devant elle sont ejectes a 10 blocs et perdent 3 coeurs.",
                    Material.RED_DYE, 20);
        }

        // Chronologie (ticks) : preparation 0-7, ruee a 8, balayage 8-16, explosion a 17, fin a 24.
        private static final int WINDUP_END = 8;
        private static final int SWEEP_END = 16;
        private static final int BLAST_TICK = 17;
        private static final int TOTAL = 24;
        private static final double WHIP_LENGTH = 6.0;
        private static final double HALF_ARC = Math.toRadians(100);
        private static final Particle.DustOptions RED = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 30, 50), 1.8f);
        private static final Particle.DustOptions PINK = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 110, 160), 1.3f);
        private static final Particle.DustOptions MIST = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 150, 190), 3.5f);
        private static final Particle.DustTransition FLASH = new Particle.DustTransition(
                org.bukkit.Color.fromRGB(255, 235, 200), org.bukkit.Color.fromRGB(255, 50, 70), 2.6f);

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            perform(p, Effects.towards(p, null), Effects.enemiesOf(p, null));
            return true;
        }

        @Override
        public boolean castOn(org.bukkit.entity.LivingEntity caster, Player target, AbilityState st) {
            // Un mannequin adverse : personne ne joue le son de la capacite pour lui, il le joue ici.
            if (reworked()) com.kiokouwhite.crossfight.util.Sounds.at(caster.getLocation(), "ability.byleth_epine");
            perform(caster, Effects.towards(caster, target), Effects.enemiesOf(caster, target));
            return true;
        }

        /** Le son refait (tools/atelier_sonore.py --byleth) suit deja tout le coup : les sons de Minecraft se taisent. */
        private static boolean reworked() { return com.kiokouwhite.crossfight.util.Sounds.has("ability.byleth_tutorat_lecon"); }

        static void perform(org.bukkit.entity.LivingEntity caster, Vector fwd, java.util.function.Predicate<org.bukkit.entity.LivingEntity> isTarget) {
            final double baseAngle = Math.atan2(fwd.getZ(), fwd.getX());
            final Location center = caster.getLocation().add(fwd.clone().multiply(3.5));
            final double groundY = caster.getLocation().getY();
            final List<java.util.UUID> hit = new ArrayList<>();
            final World w = caster.getWorld();

            Effects.root(caster, TOTAL + 5);
            final boolean vanilla = !reworked();
            if (vanilla) {
                w.playSound(caster.getLocation(), Sound.ENTITY_EVOKER_PREPARE_ATTACK, 0.8f, 1.4f);
                w.playSound(caster.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.8f);
            }
            BoneWhip whip = new BoneWhip(true);
            // Le modele de Byleth suit le coup : epee basse devant elle, bras arme a gauche, grand balayage
            // jusqu'a sa droite. Il garde la direction du coup, meme si le joueur tourne la tete.
            final var puppet = caster instanceof Player pl ? com.kiokouwhite.crossfight.util.Puppet.show(pl, "byleth", heldSword(pl), "debout") : null;
            if (puppet != null) {
                puppet.face((float) Math.toDegrees(Math.atan2(-fwd.getX(), fwd.getZ())));
                puppet.pose("byleth_epine_garde", 3);
                puppet.endAfter(TOTAL - 3, 4);
            }

            new BukkitRunnable() {
                int tick = 0;

                @Override public void run() {
                    if (!caster.isValid() || caster.isDead() || tick > TOTAL) { whip.clear(); Effects.unroot(caster); cancel(); return; }
                    int current = tick++;
                    try {
                        if (puppet != null && caster instanceof Player pl && com.kiokouwhite.crossfight.util.Puppet.of(pl) == puppet) {
                            // Elle arme a gauche juste avant le balayage, puis le bras traverse pendant qu'il dure.
                            if (current == WINDUP_END - 2) puppet.pose("byleth_epine_gauche", 2);
                            if (current == WINDUP_END) puppet.pose("byleth_epine_droite", SWEEP_END - WINDUP_END);
                        }
                        if (current < WINDUP_END) windup(current);
                        else if (current <= SWEEP_END) sweep(current);
                        else if (current == BLAST_TICK) blast();
                        else aftermath(current);
                    } catch (Exception ex) {
                        plugin().getLogger().warning("Dechainement d'Epine interrompu : " + ex);
                        whip.clear();
                        Effects.unroot(caster);
                        cancel();
                    }
                }

                /** Fouet court tenu bas devant, etincelles blanches a la pointe. */
                void windup(int tick) {
                    Location origin = caster.getEyeLocation().subtract(0, 0.6, 0);
                    Vector dir = fwd.clone().setY(-0.45).normalize();
                    whip.layout(origin, dir, 2.5 + tick * 0.15);
                    Location tip = BoneWhip.pointAt(origin, dir, 2.5 + tick * 0.15);
                    w.spawnParticle(Particle.END_ROD, tip, 4, 0.25, 0.25, 0.25, 0.03);
                    w.spawnParticle(Particle.ELECTRIC_SPARK, tip, 6, 0.4, 0.3, 0.4, 0.1);
                    w.spawnParticle(Particle.DUST, tip, 3, 0.15, 0.15, 0.15, 0, PINK);
                    if (tick == WINDUP_END - 1) {
                        // Ruee en avant d'environ deux blocs.
                        caster.setVelocity(fwd.clone().multiply(0.85).setY(0.12));
                        if (vanilla) {
                            w.playSound(caster.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.5f);
                            w.playSound(caster.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.6f);
                        }
                        w.spawnParticle(Particle.FLASH, caster.getEyeLocation().add(fwd), 1, 0, 0, 0, 0, org.bukkit.Color.fromRGB(255, 200, 220));
                    }
                }

                /** Grand coup horizontal au ras du sol, vague rouge et poussiere blanche. */
                void sweep(int tick) {
                    double t = (double) (tick - WINDUP_END) / (SWEEP_END - WINDUP_END);
                    double eased = t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
                    double angle = baseAngle - HALF_ARC + eased * 2 * HALF_ARC;
                    Vector dir = new Vector(Math.cos(angle), -0.12, Math.sin(angle)).normalize();
                    Location origin = caster.getLocation().add(0, 1.0, 0);
                    whip.layout(origin, dir, WHIP_LENGTH);
                    Location base = caster.getLocation();
                    for (double a = baseAngle - HALF_ARC; a <= angle; a += Math.toRadians(9)) {
                        for (double r = 1.5; r <= WHIP_LENGTH; r += 1.5) {
                            Location l = new Location(w, base.getX() + Math.cos(a) * r, groundY + 0.4 + Math.random() * 0.5, base.getZ() + Math.sin(a) * r);
                            w.spawnParticle(Particle.DUST, l, 1, 0.1, 0.1, 0.1, 0, r > 3.5 ? RED : PINK);
                        }
                    }
                    for (double r = 2.0; r <= WHIP_LENGTH; r += 1.0) {
                        Location l = BoneWhip.pointAt(origin, dir, r);
                        l.setY(groundY + 0.3);
                        w.spawnParticle(Particle.DUST, l, 2, 0.5, 0.4, 0.5, 0, MIST);
                        w.spawnParticle(Particle.CLOUD, l, 2, 0.3, 0.1, 0.3, 0.02);
                    }
                    Location tip = BoneWhip.pointAt(origin, dir, WHIP_LENGTH);
                    w.spawnParticle(Particle.SWEEP_ATTACK, tip, 1);
                    w.spawnParticle(Particle.DUST_COLOR_TRANSITION, tip, 3, 0.2, 0.2, 0.2, 0, FLASH);
                    if (vanilla && (tick - WINDUP_END) % 3 == 0) w.playSound(tip, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 0.7f);
                }

                /** Explosion rose-rouge au coeur de la zone : degats et projection. */
                void blast() {
                    whip.clear();
                    Location c = center.clone().add(0, 1.0, 0);
                    w.spawnParticle(Particle.FLASH, c, 2, 0, 0, 0, 0, org.bukkit.Color.fromRGB(255, 90, 120));
                    w.spawnParticle(Particle.EXPLOSION_EMITTER, c, 1, 0, 0, 0, 0);
                    w.spawnParticle(Particle.EXPLOSION, c, 8, 1.6, 0.6, 1.6, 0);
                    w.spawnParticle(Particle.DUST_COLOR_TRANSITION, c, 260, 2.6, 1.4, 2.6, 0, FLASH);
                    w.spawnParticle(Particle.DUST, c, 140, 3.0, 1.6, 3.0, 0, MIST);
                    w.spawnParticle(Particle.CRIT, c, 120, 2.0, 1.0, 2.0, 0.9);
                    w.spawnParticle(Particle.LAVA, c, 30, 1.8, 0.4, 1.8, 0);
                    // L'onde de choc : un anneau rouge qui part du coeur de la zone, au ras du sol.
                    for (int k = 0; k < 48; k++) {
                        double a = k * Math.PI / 24;
                        Location ring = new Location(w, center.getX() + Math.cos(a) * 3.2, groundY + 0.3, center.getZ() + Math.sin(a) * 3.2);
                        w.spawnParticle(Particle.DUST, ring, 2, 0.1, 0.1, 0.1, 0, RED);
                        w.spawnParticle(Particle.CLOUD, ring, 1, 0, 0, 0, 0.12);
                    }
                    if (vanilla) {
                        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.8f);
                        w.playSound(c, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.6f);
                        w.playSound(c, Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1.6f);
                    }
                    for (org.bukkit.entity.LivingEntity enemy : Effects.within(center, 2.5, isTarget)) {
                        if (enemy == caster || hit.contains(enemy.getUniqueId())) continue;
                        hit.add(enemy.getUniqueId());
                        strike(caster, enemy);
                    }
                    Effects.say(caster, hit.isEmpty() ? "<gray>Aucun ennemi dans la zone" : "<green>" + hit.size() + " ennemi(s) ejecte(s)");
                }

                void aftermath(int tick) {
                    Location c = center.clone().add(0, 0.5, 0);
                    w.spawnParticle(Particle.DUST, c, 8, 2.5, 0.8, 2.5, 0, MIST);
                    w.spawnParticle(Particle.CLOUD, c, 4, 2.5, 0.3, 2.5, 0.01);
                    if (tick == BLAST_TICK + 3) Effects.unroot(caster);
                }
            }.runTaskTimer(plugin(), 0L, 1L);
        }

        /** L'Epee du Createur que porte Byleth, pour la montrer dans la main du modele. */
        private static ItemStack heldSword(Player p) {
            for (ItemStack it : p.getInventory().getContents()) {
                if (it != null && SWORD_ID.equals(com.kiokouwhite.crossfight.util.Items.tag(it, AbilityEngine.ABILITY_KEY))) return it;
            }
            return new ItemStack(Material.DIAMOND_SWORD);
        }

        private static void strike(org.bukkit.entity.LivingEntity caster, org.bukkit.entity.LivingEntity enemy) {
            Effects.damage(enemy, 6.0, caster);
            Vector dir = enemy.getLocation().toVector().subtract(caster.getLocation().toVector()).setY(0);
            if (dir.lengthSquared() < 0.01) dir = caster.getLocation().getDirection().setY(0);
            dir.normalize();
            enemy.setVelocity(dir.multiply(1.6).setY(0.9));
            Location at = enemy.getLocation().add(0, 1, 0);
            at.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 25, 0.5, 0.6, 0.5, 0, FLASH);
            at.getWorld().spawnParticle(Particle.CRIT, at, 20, 0.4, 0.5, 0.4, 0.2);
        }

        private static double normalize(double a) {
            while (a > Math.PI) a -= 2 * Math.PI;
            while (a < -Math.PI) a += 2 * Math.PI;
            return a;
        }

        private static void strike(Player byleth, org.bukkit.entity.LivingEntity enemy, Location center) {
            Effects.damage(enemy, 6.0, byleth);
            // Projection a 10 blocs en s'eloignant de Byleth, avec une bonne composante verticale comme dans le jeu.
            Vector dir = enemy.getLocation().toVector().subtract(byleth.getLocation().toVector()).setY(0);
            if (dir.lengthSquared() < 0.01) dir = byleth.getLocation().getDirection().setY(0);
            dir.normalize();
            enemy.setVelocity(dir.multiply(1.6).setY(0.9));
            Location at = enemy.getLocation().add(0, 1, 0);
            at.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 25, 0.5, 0.6, 0.5, 0, FLASH);
            at.getWorld().spawnParticle(Particle.CRIT, at, 20, 0.4, 0.5, 0.4, 0.2);
        }
    }

    // ----------------------------------------------------------------- ultime

    /**
     * Les Tenebres se consumeront elles-memes : les ennemis a 20 blocs sont
     * envoyes dans une dimension avec Byleth. Elle y a Force, Vitesse et
     * Resistance mais ne peut pas manger de pomme doree. Les ennemis ne sortent
     * que si Byleth meurt, et cette mort ne lui coute pas de vie.
     */
    static final class Tenebres extends UltimateAbility {

        /** Positions de retour, pour Byleth et ses prisonniers. */
        private final Map<UUID, Location> returnPoints = new HashMap<>();
        private UUID activeByleth;
        private long castAt;

        Tenebres() {
            super("byleth_ult", "Les Tenebres se consumeront elles-memes",
                    "Teleporte les ennemis a 20 blocs dans une autre dimension avec Byleth. Ils n'en sortent que si elle meurt, ce qui ne lui coute pas de vie.",
                    Material.ECHO_SHARD);
        }

        // Chronologie (ticks) : Byleth enveloppee 0-30, vague 30-70, zone emportee a 80.
        private static final int ENVELOP_END = 30;
        private static final int WAVE_END = 70;
        private static final int CARRY_TICK = 80;
        private static final double RANGE = 20.0;
        private static final Particle.DustOptions DEEP = new Particle.DustOptions(org.bukkit.Color.fromRGB(70, 10, 110), 2.6f);
        private static final Particle.DustOptions VIOLET = new Particle.DustOptions(org.bukkit.Color.fromRGB(130, 30, 190), 1.8f);
        private static final Particle.DustOptions BRIGHT = new Particle.DustOptions(org.bukkit.Color.fromRGB(200, 90, 255), 1.0f);

        @Override
        public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            if (activeByleth != null && stale()) {
                World dim = Bukkit.getWorld(DIMENSION_WORLD);
                if (dim != null) releaseAll(dim, null);
                finish();
            }
            if (activeByleth != null) {
                Msg.actionBar(p, "<red>La dimension est deja occupee.");
                return false;
            }
            List<org.bukkit.entity.LivingEntity> marked = Effects.enemiesWithin(p, RANGE);
            if (marked.isEmpty()) {
                Msg.actionBar(p, "<red>Aucun ennemi a moins de 20 blocs.");
                return false;
            }
            activeByleth = p.getUniqueId();
            castAt = System.currentTimeMillis();
            cf.setUltimateLocked(true);
            returnPoints.clear();
            // Byleth est figee et intouchable le temps que les Tenebres l'enveloppent.
            st.set("invulnUntil", System.currentTimeMillis() + (CARRY_TICK + 10) * 50L);
            Effects.root(p, CARRY_TICK + 10);
            final List<org.bukkit.entity.LivingEntity> caught = new ArrayList<>();
            sequence(p, marked, caught, () -> {
                World dim = dimension();
                returnPoints.put(p.getUniqueId(), p.getLocation());
                p.teleport(ArenaWorlds.center(dim));
                ThreadLocalRandom r = ThreadLocalRandom.current();
                int n = 0;
                for (org.bukkit.entity.LivingEntity enemy : caught) {
                    if (enemy.isDead()) continue;
                    returnPoints.put(enemy.getUniqueId(), enemy.getLocation());
                    enemy.teleport(ArenaWorlds.center(dim).add(r.nextInt(-12, 13), 0, r.nextInt(-12, 13)));
                    if (enemy instanceof Player ep) {
                        Msg.send(ep, "<dark_purple>Byleth t'a entraine dans les Tenebres. Tu n'en sortiras que par sa mort.");
                        ep.playSound(ep.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
                    }
                    n++;
                }
                Msg.send(p, "<dark_purple>Tu entraines " + n + " ennemi(s) dans les Tenebres.");
                dim.playSound(ArenaWorlds.center(dim), Sound.ENTITY_WITHER_SPAWN, 1f, 0.6f);
                if (n == 0) {
                    // Plus personne a emporter : Byleth ressort aussitot.
                    Location back = returnPoints.get(p.getUniqueId());
                    if (back != null) p.teleport(back);
                    finish();
                }
            }, this::finish);
            return true;
        }

        /**
         * La mise en scene de l'ultime autour de {@code p} (Byleth, ou le mannequin de /cf demo ult) : les Tenebres
         * l'enveloppent (0-30), la vague s'etend et immobilise ceux de {@code marked} qu'elle atteint, ranges dans
         * {@code caught} (30-70), la zone se remplit (70-80), puis {@code carry} les emporte. {@code abort} si Byleth
         * disparait avant.
         */
        static void sequence(org.bukkit.entity.LivingEntity p, List<org.bukkit.entity.LivingEntity> marked,
                             List<org.bukkit.entity.LivingEntity> caught, Runnable carry, Runnable abort) {
            final Location origin = p.getLocation();
            final World w = p.getWorld();
            w.playSound(origin, Sound.ENTITY_WITHER_AMBIENT, 1f, 0.4f);
            // Les Tenebres la font ployer, un genou a terre, puis la plaquent au sol, sur le dos.
            final var puppet = com.kiokouwhite.crossfight.util.Puppet.show(p, "byleth", null, "debout");
            if (puppet != null) {
                puppet.face(origin.getYaw());
                puppet.pose("byleth_ult_ploie", 6);
                Bukkit.getScheduler().runTaskLater(com.kiokouwhite.crossfight.CrossfightPlugin.get(), () -> {
                    if (com.kiokouwhite.crossfight.util.Puppet.of(p) == puppet) {
                        puppet.pose("byleth_ult_couchee", 8);
                        w.playSound(p.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 0.6f, 0.5f);
                    }
                }, 14L);
                puppet.endAfter(CARRY_TICK + 30, 6);
            }
            // Une seconde apres sa replique : son cri et le fracas du Final Smash.
            Bukkit.getScheduler().runTaskLater(com.kiokouwhite.crossfight.CrossfightPlugin.get(), () -> { if (gone(p)) return; if (p instanceof Player pl) com.kiokouwhite.crossfight.util.Sounds.ability(pl, "byleth_ult_cri"); else com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 1, 0), "ability.byleth_ult_cri"); }, 20L);
            w.playSound(origin, Sound.BLOCK_PORTAL_TRIGGER, 0.6f, 0.5f);

            new BukkitRunnable() {
                int tick = 0;
                @Override public void run() {
                    if (gone(p)) { Effects.unroot(p); for (var e : caught) Effects.unroot(e); abort.run(); cancel(); return; }
                    int t = tick++;
                    try {
                        if (t < ENVELOP_END) envelop(t);
                        else if (t < WAVE_END) wave(t);
                        else if (t < CARRY_TICK) climax(t);
                        else { depart(); carry.run(); cancel(); }
                    } catch (Exception ex) {
                        com.kiokouwhite.crossfight.CrossfightPlugin.get().getLogger().warning("Ultime de Byleth interrompu : " + ex);
                        Effects.unroot(p);
                        for (var e : caught) Effects.unroot(e);
                        abort.run();
                        cancel();
                    }
                }

                /** La masse violette monte le long de Byleth et l'enveloppe entierement (au ras du sol une fois couchee). */
                void envelop(int t) {
                    double height = puppet != null && t >= 14 ? 0.8 : Math.min(2.2, 0.2 + t * 0.08);
                    Location base = p.getLocation();
                    for (int i = 0; i < 14; i++) {
                        double a = Math.random() * Math.PI * 2, r = 0.3 + Math.random() * 0.6, y = Math.random() * height;
                        Location l = base.clone().add(Math.cos(a) * r, y, Math.sin(a) * r);
                        w.spawnParticle(Particle.DUST, l, 1, 0.05, 0.05, 0.05, 0, y > height - 0.4 ? VIOLET : DEEP);
                    }
                    w.spawnParticle(Particle.WITCH, base.clone().add(0, height, 0), 3, 0.4, 0.2, 0.4, 0);
                    w.spawnParticle(Particle.SMOKE, base.clone().add(0, 0.2, 0), 2, 0.3, 0.1, 0.3, 0.01);
                    if (t % 10 == 0) w.playSound(base, Sound.ENTITY_ENDERMAN_AMBIENT, 0.6f, 0.5f);
                }

                /** La vague violette s'etend depuis Byleth et piege chaque ennemi qu'elle atteint. */
                void wave(int t) {
                    envelopAround(p.getLocation(), puppet != null ? 1.4 : 1.0, puppet != null ? 0.8 : 2.2, puppet != null ? 12 : 8);
                    double radius = (t - ENVELOP_END) / (double) (WAVE_END - ENVELOP_END) * RANGE;
                    for (double a = 0; a < Math.PI * 2; a += Math.toRadians(12)) {
                        Location l = origin.clone().add(Math.cos(a) * radius, 0.3 + Math.random() * 1.5, Math.sin(a) * radius);
                        w.spawnParticle(Particle.DUST, l, 1, 0.3, 0.3, 0.3, 0, VIOLET);
                        if (Math.random() < 0.3) w.spawnParticle(Particle.DUST, l, 1, 0.5, 0.8, 0.5, 0, DEEP);
                    }
                    for (org.bukkit.entity.LivingEntity e : marked) {
                        if (caught.contains(e) || e.isDead()) continue;
                        if (e.getLocation().distance(origin) <= radius + 1.0) {
                            caught.add(e);
                            Effects.root(e, CARRY_TICK - t + 10);
                            w.playSound(e.getLocation(), Sound.ENTITY_WITHER_HURT, 0.5f, 0.5f);
                            if (e instanceof Player ep) Msg.actionBar(ep, "<dark_purple>Les Tenebres t'enveloppent...");
                        }
                    }
                    for (org.bukkit.entity.LivingEntity e : caught) envelopAround(e.getLocation(), 0.8, 2.0, 6);
                    if (t % 8 == 0) w.playSound(origin, Sound.ENTITY_PHANTOM_AMBIENT, 0.5f, 0.4f);
                }

                /** Tout la zone se remplit de violet avant d'etre emportee. */
                void climax(int t) {
                    for (int i = 0; i < 40; i++) {
                        double a = Math.random() * Math.PI * 2, r = Math.random() * RANGE;
                        Location l = origin.clone().add(Math.cos(a) * r, Math.random() * 4, Math.sin(a) * r);
                        w.spawnParticle(Particle.DUST, l, 1, 0.5, 0.5, 0.5, 0, Math.random() < 0.7 ? DEEP : VIOLET);
                    }
                    w.spawnParticle(Particle.DRAGON_BREATH, origin.clone().add(0, 1, 0), 10, RANGE / 2, 1.5, RANGE / 2, 0.02, 1.0f);
                    for (org.bukkit.entity.LivingEntity e : caught) envelopAround(e.getLocation(), 1.0, 2.2, 10);
                    envelopAround(p.getLocation(), puppet != null ? 1.5 : 1.2, puppet != null ? 0.9 : 2.4, 14);
                    if (t == WAVE_END) {
                        w.playSound(origin, Sound.ENTITY_WITHER_SPAWN, 1f, 0.5f);
                        Effects.give(p, PotionEffectType.DARKNESS, 0, 60);
                        for (org.bukkit.entity.LivingEntity e : caught) Effects.give(e, PotionEffectType.DARKNESS, 0, 60);
                    }
                }

                void envelopAround(Location base, double radius, double height, int count) {
                    for (int i = 0; i < count; i++) {
                        double a = Math.random() * Math.PI * 2, r = Math.random() * radius, y = Math.random() * height;
                        w.spawnParticle(Particle.DUST, base.clone().add(Math.cos(a) * r, y, Math.sin(a) * r), 1, 0, 0, 0, 0, Math.random() < 0.5 ? DEEP : VIOLET);
                    }
                    w.spawnParticle(Particle.DUST, base.clone().add(0, height / 2, 0), 1, radius, height / 2, radius, 0, BRIGHT);
                }

                /** La zone disparait dans un souffle violet, juste avant le depart. */
                void depart() {
                    for (int i = 0; i < 80; i++) {
                        double a = Math.random() * Math.PI * 2, r = Math.random() * RANGE;
                        w.spawnParticle(Particle.DUST, origin.clone().add(Math.cos(a) * r, Math.random() * 3, Math.sin(a) * r), 1, 0, 0, 0, 0, DEEP);
                    }
                    w.spawnParticle(Particle.REVERSE_PORTAL, origin.clone().add(0, 1, 0), 200, RANGE / 2, 1.5, RANGE / 2, 0.5);
                    w.playSound(origin, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.4f);
                    Effects.unroot(p);
                    for (org.bukkit.entity.LivingEntity e : caught) Effects.unroot(e);
                }
            }.runTaskTimer(com.kiokouwhite.crossfight.CrossfightPlugin.get(), 0L, 1L);
        }

        private static boolean gone(org.bukkit.entity.LivingEntity p) {
            return p.isDead() || (p instanceof Player pl ? !pl.isOnline() : !p.isValid());
        }

        @Override
        public void onDamaged(Player victim, org.bukkit.event.entity.EntityDamageEvent e, AbilityState st) {
            if (System.currentTimeMillis() < (long) st.get("invulnUntil", 0L)) e.setCancelled(true);
        }

        @Override
        public void tick(Player p, CfPlayer cf, AbilityState st) {
            if (!p.getUniqueId().equals(activeByleth)) return;
            if (!p.getWorld().getName().equals(DIMENSION_WORLD)) {
                // Sortie de la dimension autrement que par sa mort ou la fin des ennemis : tout le monde est libere.
                if (stale()) {
                    World dim = Bukkit.getWorld(DIMENSION_WORLD);
                    if (dim != null) releaseAll(dim, p);
                    finish();
                }
                return;
            }
            Effects.refresh(p, PotionEffectType.STRENGTH, 0, 45);
            Effects.refresh(p, PotionEffectType.SPEED, 0, 45);
            Effects.refresh(p, PotionEffectType.RESISTANCE, 0, 45);
            // Plus aucun ennemi vivant dans la dimension : Byleth rentre. On laisse 3 secondes aux
            // teleportations inter-mondes pour se terminer avant de verifier.
            if (System.currentTimeMillis() - castAt < 3000) return;
            boolean enemyInside = false;
            for (UUID u : returnPoints.keySet()) {
                if (u.equals(p.getUniqueId())) continue;
                org.bukkit.entity.Entity e = Bukkit.getEntity(u);
                if (e instanceof org.bukkit.entity.LivingEntity le && le.isValid() && !le.isDead()
                        && le.getWorld().getName().equals(DIMENSION_WORLD) && Effects.isEnemy(p, le)) { enemyInside = true; break; }
            }
            if (!enemyInside) {
                Location back = returnPoints.get(p.getUniqueId());
                if (back != null) p.teleport(back);
                Msg.send(p, "<dark_purple>Plus aucun ennemi dans les Tenebres, tu reviens.");
                finish();
            }
        }

        @Override
        public boolean onDeath(Player p, CfPlayer cf, AbilityState st) {
            if (!p.getUniqueId().equals(activeByleth) || !p.getWorld().getName().equals(DIMENSION_WORLD)) return false;
            // Byleth meurt dans sa dimension : tout le monde sort, aucune vie perdue.
            Msg.broadcast("<dark_purple>Byleth est tombee dans les Tenebres : ses prisonniers sont liberes.");
            World dim = p.getWorld();
            releaseAll(dim, p);
            Location back = returnPoints.get(p.getUniqueId());
            Location target = back != null ? back : plugin().game().randomGroundLocation(300);
            finish();
            // Deux ticks plus tard : apres la reapparition vanilla declenchee par DeathListener.
            Bukkit.getScheduler().runTaskLater(plugin(), () -> plugin().lives().respawnAt(p, target), 2L);
            Msg.send(p, "<green>Ta mort dans les Tenebres ne te coute aucune vie.");
            return true;
        }

        /** Renvoie tous les prisonniers (joueurs et mannequins) a leur position d'origine. */
        private void releaseAll(World dim, Player byleth) {
            for (org.bukkit.entity.LivingEntity o : new ArrayList<>(dim.getLivingEntities())) {
                if (o == byleth || !returnPoints.containsKey(o.getUniqueId())) continue;
                Location back = returnPoints.get(o.getUniqueId());
                o.teleport(back != null ? back : plugin().game().randomGroundLocation(300));
                if (o instanceof Player op) Msg.send(op, "<dark_purple>Tu es libere des Tenebres.");
            }
        }

        /**
         * Vrai si l'ultime en cours n'a plus de Byleth dans la dimension (deconnexion, changement de personnage,
         * teleportation hors de la dimension, fin de test...) : la dimension est alors libre.
         */
        private boolean stale() {
            Player b = com.kiokouwhite.crossfight.util.MannequinPlayer.getPlayer(activeByleth);
            if (b == null || !b.isOnline() || b.isDead()) return true;
            CfPlayer cf = plugin().players().get(b);
            if (cf == null || cf.character() == null || !"byleth".equals(cf.character().id())) return true;
            return System.currentTimeMillis() - castAt > (CARRY_TICK + 40) * 50L && !b.getWorld().getName().equals(DIMENSION_WORLD);
        }

        private void finish() {
            if (activeByleth != null) {
                Player b = com.kiokouwhite.crossfight.util.MannequinPlayer.getPlayer(activeByleth);
                if (b != null) plugin().players().get(b).setUltimateLocked(false);
            }
            activeByleth = null;
            returnPoints.clear();
        }

        @Override
        public void onUnequip(Player p, CfPlayer cf) {
            // Fin de partie ou mort hors dimension pendant qu'elle est active : on libere tout le monde.
            if (p.getUniqueId().equals(activeByleth) && !p.getWorld().getName().equals(DIMENSION_WORLD)) {
                World dim = Bukkit.getWorld(DIMENSION_WORLD);
                if (dim != null) releaseAll(dim, p);
                finish();
            }
        }
    }
}
