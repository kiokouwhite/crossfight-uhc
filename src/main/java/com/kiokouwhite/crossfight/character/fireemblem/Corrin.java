package com.kiokouwhite.crossfight.character.fireemblem;

import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.PassiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.ChoiceMenu;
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
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.World;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Corrin - Path of Destruction. Elle choisit une voie en debut de partie, et tout son kit en depend :
 * les Tenebres en font une attaquante (la Malediction abyssale), la Lumiere une attaquante qui protege son
 * equipe (la Benediction aquatique). Ses capacites posent de l'eau, « l'eau de Corrin » ({@link Water}).
 */
public final class Corrin extends Character implements Listener {

    public Corrin() {
        super("corrin", "Corrin", Voie.DESTRUCTION, Material.GOLDEN_SWORD);
        addAbility(new Yato().bindToWeapon());
        addAbility(new DragonDechu());
        addAbility(new DragonGardien());
        addAbility(new SangDraconique());
        addAbility(new CrocDuDragon());
        setUltimate(new VaguesBleues());
    }

    static final String LIGHT = "light", DARK = "dark";

    /** La voie choisie par chaque Corrin (« light », « dark »), relue ici par ce qui n'a pas son etat sous la main. */
    private static final Map<UUID, String> PATHS = new HashMap<>();
    /** Le palier de sa Yato (0 a 2). */
    private static final Map<UUID, Integer> STAGES = new HashMap<>();

    static String path(LivingEntity e) { return e == null ? null : PATHS.get(e.getUniqueId()); }
    static int stage(LivingEntity e) { return e == null ? 0 : STAGES.getOrDefault(e.getUniqueId(), 0); }
    static boolean light(LivingEntity e) { return LIGHT.equals(path(e)); }
    static boolean dark(LivingEntity e) { return DARK.equals(path(e)); }

    /** Fin de partie : l'eau est retiree, les Benedictions et les Maledictions s'arretent. */
    public static void resetAll() {
        Water.clear();
        Blessing.clear();
        Curse.ALL.clear();
        PATHS.clear();
        STAGES.clear();
    }

    private static boolean ticking;

    /** L'horloge commune de l'eau, des Benedictions et des Maledictions (une fois par tick). */
    private static void ensureClock() {
        if (ticking) return;
        ticking = true;
        new BukkitRunnable() {
            long tick = 0;
            @Override public void run() {
                tick++;
                try { Water.tick(); Blessing.tick(tick); Curse.tick(); }
                catch (Exception ex) { com.kiokouwhite.crossfight.CrossfightPlugin.get().getLogger().warning("Horloge de Corrin : " + ex); }
            }
        }.runTaskTimer(com.kiokouwhite.crossfight.CrossfightPlugin.get(), 1L, 1L);
    }

    /** Vrai si Corrin tient sa Yato : ses effets ne valent que pour un coup d'epee porte avec elle. */
    private static boolean yatoHit(Player p, EntityDamageByEntityEvent e) {
        return e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK && !Effects.isAbilityDamage()
                && "corrin".equals(Items.tag(p.getInventory().getItemInMainHand(), AbilityEngine.WEAPON_KEY));
    }

    /** La voie de la Yato ("light", "dark" ou null) et ses kills (d'equipe pour la Lumiere), pour le HUD. */
    private String yatoPath(Player p) {
        var a = ability("corrin_yato");
        return a == null ? null : com.kiokouwhite.crossfight.CrossfightPlugin.get().abilities().state(p, a).get("path", null);
    }

    @Override
    public String hudWeaponVariant(Player p) {
        String path = yatoPath(p);
        return "light".equals(path) ? "l" : "dark".equals(path) ? "t" : "";
    }

    @Override
    public String hudOrbVariant(Player p) {
        String path = yatoPath(p);
        // Le badge se pose sur la carte de l'arme : rien si elle n'est pas montree.
        if (path == null || !com.kiokouwhite.crossfight.hud.PassiveHud.weaponShown(p, this)) return "";
        var plugin = com.kiokouwhite.crossfight.CrossfightPlugin.get();
        CfPlayer cf = plugin.players().get(p);
        int kills = 0;
        if ("light".equals(path)) {
            Team t = cf.team();
            if (t != null) for (UUID u : t.members()) { CfPlayer m = plugin.players().get(u); if (m != null) kills += m.kills(); }
            else kills = cf.kills();
        } else kills = cf.kills();
        return "yato_" + ("light".equals(path) ? "l" : "t") + Math.min(5, kills);
    }

    @Override
    public ItemStack createWeapon() {
        return Weapons.melee(Material.GOLDEN_SWORD, 8.5, "<gold><bold>Yato", List.of());
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Yato (8.5) : une voie a choisir, evolue avec les kills",
                "<white>Tenebres : Malediction abyssale, degats en plus sur les maudits",
                "<white>Lumiere : coeurs bleus et Resistance pour toute l'equipe",
                "<white>Sang Draconique : vol 5 s, carre d'eau de 10x10",
                "<white>Croc du Dragon : jet d'eau de 15 blocs, trainee d'eau",
                "<light_purple>Ultime : vague de 40 blocs, ejecte a 30 blocs, laisse de l'eau");
    }

    /** Ce que la forme de la Yato ajoute a ses degats : Tenebres +1 puis +2, Lumiere +0,5 a la Yato Alpha. */
    public static double yatoBonus(Player p) {
        int stage = stage(p);
        return dark(p) ? stage : light(p) && stage >= 2 ? 0.5 : 0;
    }

    /** Les degats de la Yato de depart ; chaque forme y ajoute les siens. */
    private static final double YATO = 8.5;

    /**
     * Remplace l'arme de Corrin dans son inventaire. Avec la regle armes-en-fer, la Yato de depart fait les degats d'une
     * epee en fer et ce que ses formes ajoutent repart de la (comme toute arme qui grandit en cours de partie).
     */
    static void setYato(Player p, double damage, String name, String desc) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if ("corrin".equals(Items.tag(it, AbilityEngine.WEAPON_KEY))) {
                ItemStack sword = Weapons.melee(Material.GOLDEN_SWORD, YATO, name, Items.wrap("<yellow>" + desc));
                if (damage != YATO) Weapons.setDamage(sword, Weapons.flat(YATO) + (damage - YATO));
                var plugin = com.kiokouwhite.crossfight.CrossfightPlugin.get();
                AbilityEngine.decorateWeapon(sword, plugin.characters().character("corrin"));
                inv.setItem(i, sword);
                // Avec les niveaux d'armes, c'est le niveau qui donne la base : la forme s'y ajoute (yatoBonus).
                if (plugin.weaponLevels() != null) plugin.weaponLevels().refresh(p);
                return;
            }
        }
    }

    // ------------------------------------------------------------ l'eau de Corrin

    /**
     * L'eau posee par les capacites de Corrin : une couche d'eau sur le sol, retiree apres un delai. On sait qui l'a
     * posee : la Benediction aquatique ne se regenere que dans l'eau de la Corrin de son equipe.
     */
    static final class Water {
        private static final class Pool {
            UUID owner; long until; final BlockState before;
            Pool(UUID owner, long until, BlockState before) { this.owner = owner; this.until = until; this.before = before; }
        }
        private static final Map<Block, Pool> POOLS = new LinkedHashMap<>();
        private static long now;

        /** Pose de l'eau dans ce bloc s'il est libre et repose sur du solide. Une eau deja posee est prolongee. */
        static boolean pour(UUID owner, Block b, long ticks) {
            ensureClock();
            Pool old = POOLS.get(b);
            if (old != null) { old.until = Math.max(old.until, now + ticks); old.owner = owner; return true; }
            Material t = b.getType();
            if (t == Material.WATER || t == Material.LAVA || !(t.isAir() || b.isReplaceable())) return false;
            if (!b.getRelative(0, -1, 0).getType().isSolid()) return false;
            POOLS.put(b, new Pool(owner, now + ticks, b.getState()));
            b.setType(Material.WATER, false);
            return true;
        }

        /** La Corrin dont l'eau baigne cette entite (a ses pieds), ou null. */
        static UUID ownerAt(LivingEntity e) {
            if (POOLS.isEmpty()) return null;
            Block feet = e.getLocation().getBlock();
            Pool p = POOLS.get(feet);
            if (p == null) p = POOLS.get(feet.getRelative(0, -1, 0));   // un saut dans une eau d'un bloc de haut
            return p == null ? null : p.owner;
        }

        static void tick() {
            now++;
            if (POOLS.isEmpty() || now % 5 != 0) return;
            var it = POOLS.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                if (en.getValue().until > now) continue;
                Block b = en.getKey();
                // Un autre effet occupe le bloc pour l'instant (le verre de la vague) : on attend qu'il l'ait rendu.
                if (b.getType() != Material.WATER && !b.getType().isAir()) { en.getValue().until = now + 20; continue; }
                en.getValue().before.update(true, false);
                it.remove();
            }
        }

        static void clear() {
            List<Map.Entry<Block, Pool>> all = new ArrayList<>(POOLS.entrySet());
            for (int i = all.size() - 1; i >= 0; i--) all.get(i).getValue().before.update(true, false);
            POOLS.clear();
        }
    }

    // ------------------------------------------------- la Benediction aquatique

    /**
     * Lumiere : Corrin et toute son equipe ont des coeurs bleus en plus de leur vie (2, 3 puis 5 selon le palier de
     * la Yato). Ce sont des coeurs d'absorption qui ne s'en vont pas avec le temps ; perdus, ils ne reviennent que
     * dans l'eau de Corrin (1 coeur toutes les 2 s, 1,5 s puis 1 s). Tant qu'il en reste un, Dragon Gardien donne
     * Resistance I, II puis III. L'absorption d'une pomme doree s'ajoute par-dessus et part la premiere.
     */
    static final class Blessing {
        private static final class B {
            UUID owner; int stage; double max, blue, gold; int inWater;
            double resistance = -1;
        }
        private static final Map<UUID, B> ALL = new HashMap<>();
        private static final NamespacedKey KEY = new NamespacedKey("crossfight", "benediction");
        static final String BOOST = "corrin_gardien";
        private static final double[] MAX = {4, 6, 10};
        private static final int[] EVERY = {40, 30, 20};

        static boolean has(LivingEntity e) { return ALL.containsKey(e.getUniqueId()); }
        /** Les coeurs bleus qu'il lui reste, en points de vie. */
        static double blue(LivingEntity e) { B b = ALL.get(e.getUniqueId()); return b == null ? 0 : b.blue; }
        static double max(LivingEntity e) { B b = ALL.get(e.getUniqueId()); return b == null ? 0 : b.max; }

        /** Donne la Benediction a ce joueur (ou la met au palier de la Yato : les coeurs gagnes arrivent pleins). */
        static void grant(Player p, Player corrin, int stage) {
            ensureClock();
            B b = ALL.get(p.getUniqueId());
            if (b == null) {
                b = new B();
                ALL.put(p.getUniqueId(), b);
                b.gold = p.getAbsorptionAmount();
            }
            b.owner = corrin.getUniqueId();
            double max = MAX[Math.max(0, Math.min(2, stage))];
            if (max != b.max) {
                b.blue = Math.max(0, Math.min(max, b.blue + (max - b.max)));
                b.max = max;
                b.stage = stage;
                write(p, b);
            }
        }

        /** Rend des coeurs bleus (en points de vie) a un joueur beni ; rien pour les autres. */
        static boolean restore(LivingEntity e, double amount) {
            B b = ALL.get(e.getUniqueId());
            if (b == null || !(e instanceof Player p) || b.blue >= b.max) return false;
            b.blue = Math.min(b.max, b.blue + amount);
            write(p, b);
            p.getWorld().spawnParticle(Particle.DOLPHIN, p.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0);
            p.playSound(p.getLocation(), Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 0.6f, 1.6f);
            return true;
        }

        static boolean fill(LivingEntity e) { return restore(e, 1000); }

        /** Ecrit les coeurs du joueur : le plafond d'absorption d'abord, puis les coeurs bleus et ceux de la pomme. */
        private static void write(Player p, B b) {
            AttributeInstance cap = p.getAttribute(Attribute.MAX_ABSORPTION);
            if (cap != null) {
                AttributeModifier m = cap.getModifier(KEY);
                if (m == null || m.getAmount() != b.max) {
                    cap.removeModifier(KEY);
                    cap.addTransientModifier(new AttributeModifier(KEY, b.max, AttributeModifier.Operation.ADD_NUMBER));
                }
            }
            p.setAbsorptionAmount(b.blue + b.gold);
        }

        static void revoke(UUID id) {
            B b = ALL.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (b == null || p == null) return;
            AttributeInstance cap = p.getAttribute(Attribute.MAX_ABSORPTION);
            if (cap != null) cap.removeModifier(KEY);
            if (!p.isDead()) p.setAbsorptionAmount(Math.max(0, Math.min(b.gold, p.getAbsorptionAmount())));
            Boosts.remove(p, BOOST);
        }

        static void clear() {
            for (UUID id : new ArrayList<>(ALL.keySet())) revoke(id);
            ALL.clear();
        }

        /** La Benediction tient tant que sa Corrin est en jeu sur la voie de la Lumiere, dans l'equipe du joueur. */
        private static boolean valid(Player p, B b) {
            var plugin = com.kiokouwhite.crossfight.CrossfightPlugin.get();
            CfPlayer owner = plugin.players().get(b.owner);
            if (owner == null || owner.character() == null || !"corrin".equals(owner.character().id()) || !owner.isAlive()) return false;
            if (!LIGHT.equals(PATHS.get(b.owner))) return false;
            if (p.getUniqueId().equals(b.owner)) return true;
            CfPlayer cf = plugin.players().get(p);
            return cf != null && cf.team() != null && cf.team() == owner.team();
        }

        /** Une pomme doree (ou un autre effet d'Absorption) : ses coeurs s'ajoutent par-dessus les bleus. */
        static void apple(Player p, PotionEffect effect) {
            B b = ALL.get(p.getUniqueId());
            if (b == null) return;
            double given = effect == null ? 0 : 4.0 * (effect.getAmplifier() + 1);
            Bukkit.getScheduler().runTask(com.kiokouwhite.crossfight.CrossfightPlugin.get(), () -> {
                B now = ALL.get(p.getUniqueId());
                if (now == null || !p.isOnline() || p.isDead()) return;
                now.gold = effect == null ? 0 : Math.max(now.gold, given);
                write(p, now);
            });
        }

        static void tick(long tick) {
            if (ALL.isEmpty()) return;
            for (var en : new ArrayList<>(ALL.entrySet())) {
                Player p = Bukkit.getPlayer(en.getKey());
                B b = en.getValue();
                if (p == null) continue;
                if (tick % 20 == 0 && !valid(p, b)) { revoke(en.getKey()); continue; }
                // Une mort emporte les coeurs bleus comme les autres : ils ne reviennent que dans l'eau de Corrin.
                if (p.isDead()) continue;
                // Ce que les coups ont pris : les coeurs de la pomme partent les premiers, puis les bleus.
                double have = p.getAbsorptionAmount(), expected = b.blue + b.gold;
                if (have < expected - 1e-6) {
                    double lost = expected - have, fromGold = Math.min(b.gold, lost);
                    b.gold -= fromGold;
                    b.blue = Math.max(0, b.blue - (lost - fromGold));
                } else if (have > expected + 1e-6) {
                    b.gold += have - expected;      // de l'absorption venue d'ailleurs
                }
                // Dans l'eau de sa Corrin, un coeur bleu revient a intervalle regulier.
                if (b.blue < b.max && b.owner.equals(Water.ownerAt(p))) {
                    if (++b.inWater >= EVERY[Math.max(0, Math.min(2, b.stage))]) {
                        b.inWater = 0;
                        restore(p, 2);
                    }
                } else {
                    b.inWater = 0;
                }
                if (tick % 20 == 0) write(p, b);      // le plafond se perd a la reapparition : on le repose
                // Dragon Gardien : Resistance tant qu'il reste un coeur bleu.
                double res = b.blue > 1e-6 ? b.stage + 1 : 0;
                if (res != b.resistance) {
                    b.resistance = res;
                    if (res > 0) Boosts.set(p, BOOST, new Boosts.Boost(0, 0, res, 0)); else Boosts.remove(p, BOOST);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAbsorption(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p) || !Blessing.has(p)) return;
        if (e.getModifiedType() != PotionEffectType.ABSORPTION) return;
        Blessing.apple(p, e.getNewEffect());
    }

    // ------------------------------------------------- la Malediction abyssale

    /**
     * Tenebres : chaque coup de Yato pose la Malediction sur sa cible. Elle perd de la vie chaque seconde, sans que
     * l'armure y change rien (un quart, un demi puis trois quarts de coeur, pendant 4, 5 puis 6 s). Un nouveau coup
     * la relance sans la cumuler ; l'eau ne l'eteint pas.
     */
    static final class Curse {
        private static final class C { UUID source; long until; double perSecond; int age; }
        static final Map<UUID, C> ALL = new HashMap<>();
        private static final double[] PER_SECOND = {0.5, 1.0, 1.5};
        private static final int[] SECONDS = {4, 5, 6};

        static boolean has(LivingEntity e) { return e != null && ALL.containsKey(e.getUniqueId()); }

        static void apply(LivingEntity victim, Player source, int stage) {
            if (victim == null || victim.isDead()) return;
            ensureClock();
            int s = Math.max(0, Math.min(2, stage));
            C c = ALL.computeIfAbsent(victim.getUniqueId(), k -> new C());
            c.source = source == null ? null : source.getUniqueId();
            c.perSecond = Math.max(c.perSecond, PER_SECOND[s]);
            c.until = Math.max(c.until, System.currentTimeMillis() + SECONDS[s] * 1000L);
            if (victim instanceof Player pv) {
                var a = com.kiokouwhite.crossfight.CrossfightPlugin.get().characters().character("corrin").ability("corrin_yato");
                if (a != null) com.kiokouwhite.crossfight.hud.InfluenceHud.threat(pv, a, false, SECONDS[s] * 20);
            }
        }

        static void tick() {
            if (ALL.isEmpty()) return;
            long now = System.currentTimeMillis();
            var it = ALL.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                C c = en.getValue();
                org.bukkit.entity.Entity e = Bukkit.getEntity(en.getKey());
                if (!(e instanceof LivingEntity v) || v.isDead() || !v.isValid() || now > c.until) { it.remove(); continue; }
                c.age++;
                // De l'eau sombre ruisselle sur la cible.
                if (c.age % 3 == 0) {
                    Location at = v.getLocation().add(0, v.getHeight() * 0.7, 0);
                    v.getWorld().spawnParticle(Particle.FALLING_WATER, at, 3, 0.25, 0.3, 0.25, 0);
                    v.getWorld().spawnParticle(Particle.SQUID_INK, at, 1, 0.2, 0.3, 0.2, 0.005);
                }
                if (c.age % 20 == 0) {
                    Player src = c.source == null ? null : Bukkit.getPlayer(c.source);
                    Effects.sting(v, c.perSecond, src);
                    v.getWorld().playSound(v.getLocation(), Sound.ENTITY_DROWNED_HURT_WATER, 0.35f, 0.6f);
                }
            }
        }
    }

    // ------------------------------------------------------------------ arme

    /**
     * Yato : au debut de la partie Corrin choisit la Lumiere ou les Tenebres.
     * Lumiere : la Benediction aquatique pour toute l'equipe ; 2 kills d'equipe -> Yato Eclatante (8.5, Vitesse) ;
     *           5 kills d'equipe -> Yato Alpha (9, Vitesse II).
     * Tenebres : la Malediction abyssale a chaque coup ; 1 kill de Corrin -> Yato de l'Ombre (9.5) ; 5 kills -> Yato Omega (10.5).
     */
    static final class Yato extends PassiveAbility {
        Yato() {
            super("corrin_yato", "Yato", "Choisis ta voie en debut de partie ; la Yato evolue avec les eliminations. "
                    + "Tenebres : chaque coup pose la Malediction abyssale (la cible perd de la vie chaque seconde, malgre son armure). "
                    + "Lumiere : toute l'equipe a des coeurs bleus de Benediction aquatique, qui ne reviennent que dans l'eau de Corrin.", Material.BOOK);
        }

        @Override
        public void onEquip(Player p, CfPlayer cf) {
            AbilityState st = plugin().abilities().state(p, this);
            String path = st.get("path", null);
            if (path == null) {
                PATHS.remove(p.getUniqueId());
                STAGES.remove(p.getUniqueId());
                Bukkit.getScheduler().runTaskLater(plugin(), () -> openChoice(p, st), 40L);
            } else {
                PATHS.put(p.getUniqueId(), path);
                refresh(p, cf, st);
            }
        }

        private void openChoice(Player p, AbilityState st) {
            if (!p.isOnline() || st.get("path", null) != null) return;
            // Le joueur n'est plus Corrin (changement de personnage) : le menu ne se rouvre plus.
            CfPlayer now = plugin().players().get(p);
            if (now == null || now.character() == null || !"corrin".equals(now.character().id())) return;
            ChoiceMenu.open(p, "<dark_gray>Yato : choisis ta voie", List.of(
                    new ChoiceMenu.Option(Material.GLOWSTONE_DUST, "Voie de la Lumiere", List.of(
                            "<white>Benediction aquatique : 2 coeurs bleus",
                            "<gray>  pour toute l'equipe, Resistance tant",
                            "<gray>  qu'il en reste un",
                            "<white>2 kills d'equipe : Yato Eclatante (8.5)",
                            "<gray>  Vitesse, 3 coeurs bleus, Resistance II",
                            "<white>5 kills d'equipe : Yato Alpha (9)",
                            "<gray>  Vitesse II, 5 coeurs bleus, Resistance III"),
                            () -> choose(p, st, LIGHT)),
                    new ChoiceMenu.Option(Material.COAL, "Voie des Tenebres", List.of(
                            "<white>Malediction abyssale a chaque coup",
                            "<gray>  la cible perd de la vie chaque seconde",
                            "<white>1 kill de Corrin : Yato de l'Ombre (9.5)",
                            "<white>5 kills de Corrin : Yato Omega (10.5)",
                            "<gray>  la Malediction dure et blesse plus"),
                            () -> choose(p, st, DARK))
            ), pl -> Bukkit.getScheduler().runTaskLater(plugin(), () -> openChoice(pl, st), 40L));
        }

        private void choose(Player p, AbilityState st, String path) {
            st.set("path", path);
            PATHS.put(p.getUniqueId(), path);
            Msg.send(p, "<gold>Yato : <white>" + (LIGHT.equals(path) ? "Voie de la Lumiere" : "Voie des Tenebres") + "</white> choisie.");
            refresh(p, plugin().players().get(p), st);
        }

        @Override
        public void onKill(Player killer, Player victim, AbilityState st) {
            refresh(killer, plugin().players().get(killer), st);
        }

        @Override
        public void tick(Player p, CfPlayer cf, AbilityState st) {
            String path = st.get("path", null);
            if (path == null) return;
            PATHS.put(p.getUniqueId(), path);
            int stage = stage(cf, path);
            // Les kills d'equipe peuvent evoluer sans que Corrin tue : on verifie chaque seconde.
            if (stage != (int) st.get("stage", 0)) refresh(p, cf, st);
            STAGES.put(p.getUniqueId(), stage);
            if (LIGHT.equals(path)) {
                if (stage >= 1) Effects.refresh(p, PotionEffectType.SPEED, stage >= 2 ? 1 : 0, 45);
                // La Benediction aquatique : Corrin et toute son equipe.
                Blessing.grant(p, p, stage);
                Team t = cf.team();
                if (t != null) for (UUID u : t.members()) {
                    Player m = Bukkit.getPlayer(u);
                    CfPlayer mcf = plugin().players().get(u);
                    if (m != null && m != p && mcf != null && mcf.isAlive()) Blessing.grant(m, p, stage);
                }
            }
        }

        /** Tenebres : un coup de Yato pose la Malediction (apres le coup : il ne compte pas encore pour Dragon Dechu). */
        @Override
        public void onDealDamage(Player attacker, LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) {
            if (!DARK.equals(st.get("path", null)) || !yatoHit(attacker, e)) return;
            int stage = st.get("stage", 0);
            Bukkit.getScheduler().runTask(plugin(), () -> Curse.apply(victim, attacker, stage));
        }

        private int stage(CfPlayer cf, String path) {
            if (LIGHT.equals(path)) {
                int teamKills = 0;
                Team t = cf.team();
                if (t != null) for (UUID u : t.members()) {
                    CfPlayer m = plugin().players().get(u);
                    if (m != null) teamKills += m.kills();
                } else teamKills = cf.kills();
                return teamKills >= 5 ? 2 : teamKills >= 2 ? 1 : 0;
            }
            return cf.kills() >= 5 ? 2 : cf.kills() >= 1 ? 1 : 0;
        }

        private void refresh(Player p, CfPlayer cf, AbilityState st) {
            String path = st.get("path", null);
            if (path == null) return;
            int stage = stage(cf, path);
            int old = st.get("stage", 0);
            st.set("stage", stage);
            STAGES.put(p.getUniqueId(), stage);
            if (LIGHT.equals(path)) {
                switch (stage) {
                    case 0 -> setYato(p, 8.5, "<gold><bold>Yato", "Voie de la Lumiere. 2 coeurs bleus pour l'equipe. 2 kills d'equipe pour evoluer.");
                    case 1 -> setYato(p, 8.5, "<yellow><bold>Yato Eclatante", "Vitesse, 3 coeurs bleus pour l'equipe. 5 kills d'equipe pour evoluer.");
                    default -> setYato(p, 9, "<white><bold>Yato Alpha", "Vitesse II, 5 coeurs bleus pour l'equipe.");
                }
            } else {
                switch (stage) {
                    case 0 -> setYato(p, 8.5, "<gold><bold>Yato", "Voie des Tenebres. Malediction abyssale : 4 s. 1 kill pour evoluer.");
                    case 1 -> setYato(p, 9.5, "<dark_purple><bold>Yato de l'Ombre", "Malediction abyssale : 5 s, plus forte. 5 kills pour evoluer.");
                    default -> setYato(p, 10.5, "<dark_red><bold>Yato Omega", "La lame ultime des Tenebres. Malediction abyssale : 6 s.");
                }
            }
            if (stage > old) {
                Msg.send(p, "<gold><bold>Ta Yato evolue !");
                // Entendu du seul porteur, comme le message : la forge, puis la voie choisie.
                String cle = "ability.corrin_yato_" + (LIGHT.equals(path) ? "lumiere" : "tenebres");
                if (com.kiokouwhite.crossfight.util.Sounds.has(cle)) {
                    p.playSound(p.getLocation(), com.kiokouwhite.crossfight.util.Sounds.NS + ":" + cle, org.bukkit.SoundCategory.PLAYERS, 1f, 1f);
                } else {
                    p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1.5f);
                }
            }
        }
    }

    // --------------------------------------------------------------- pouvoirs

    /** Tenebres : les coups de Yato font plus mal a un adversaire deja sous Malediction abyssale (+1, +2, +3). */
    static final class DragonDechu extends PassiveAbility {
        DragonDechu() {
            super("corrin_dechu", "Dragon Dechu", "Voie des Tenebres. Les coups de Yato font 1 degat de plus a un adversaire sous Malediction abyssale, "
                    + "puis 2 et 3 quand la Yato evolue.", Material.WITHER_ROSE);
        }

        @Override
        public void tick(Player p, CfPlayer cf, AbilityState st) { active(p, dark(p)); }

        @Override
        public void onUnequip(Player p, CfPlayer cf) { active(p, false); }

        @Override
        public void onDealDamage(Player attacker, LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) {
            if (!dark(attacker) || !yatoHit(attacker, e) || !Curse.has(victim)) return;
            e.setDamage(e.getDamage() + 1 + stage(attacker));
            signal(attacker);
            victim.getWorld().spawnParticle(Particle.SQUID_INK, victim.getLocation().add(0, 1, 0), 8, 0.25, 0.4, 0.25, 0.03);
        }
    }

    /** Lumiere : Resistance pour chaque joueur beni a qui il reste un coeur bleu (I, II, III). Voir {@link Blessing}. */
    static final class DragonGardien extends PassiveAbility {
        DragonGardien() {
            super("corrin_gardien", "Dragon Gardien", "Voie de la Lumiere. Corrin et ses allies ont Resistance tant qu'il leur reste au moins un coeur bleu "
                    + "de Benediction aquatique : Resistance I, puis II et III quand la Yato evolue.", Material.IRON_INGOT);
        }

        @Override
        public void tick(Player p, CfPlayer cf, AbilityState st) {
            boolean on = light(p) && Blessing.blue(p) > 0;
            active(p, on);
            boolean shared = false;
            if (light(p) && cf.team() != null) for (UUID u : cf.team().members()) {
                Player m = Bukkit.getPlayer(u);
                if (m != null && m != p && Blessing.blue(m) > 0) { shared = true; break; }
            }
            allies(p, shared);
        }

        @Override
        public void onUnequip(Player p, CfPlayer cf) { active(p, false); allies(p, false); }
    }

    static final class SangDraconique extends ActiveAbility {
        SangDraconique() {
            super("corrin_sang", "Sang Draconique", "Corrin vole pendant 5 secondes. Un carre d'eau de 10x10 apparait la ou elle atterrit, pendant 15 secondes. "
                    + "Tenebres : les adversaires dans le carre perdent 2 coeurs et recoivent la Malediction abyssale. "
                    + "Lumiere : les allies dans le carre recuperent 1 coeur bleu. "
                    + "En permanence : Agilite aquatique IV, respiration sous l'eau, et Vitesse IV dans l'eau.",
                    Material.FEATHER, 20);
        }

        /** Le carre d'eau de l'atterrissage : 10 blocs de cote, 15 secondes. */
        private static final int HALF = 5;
        private static final long WATER_TICKS = 20L * 15;

        /** Son sang de dragon : a l'aise dans l'eau, toujours. */
        @Override
        public void tick(Player p, CfPlayer cf, AbilityState st) {
            Effects.refresh(p, PotionEffectType.DOLPHINS_GRACE, 3, 45);
            Effects.refresh(p, PotionEffectType.WATER_BREATHING, 0, 45);
            if (p.isInWater()) Effects.refresh(p, PotionEffectType.SPEED, 3, 45);
        }

        /** Les ailes de dragon de chaque joueur en vol. */
        static final Map<UUID, com.kiokouwhite.crossfight.util.DragonWings> WINGS = new java.util.HashMap<>();

        /** L'eau des ailes brisees, qui tombe avec chaque joueur jusqu'a son atterrissage. */
        static final Map<UUID, com.kiokouwhite.crossfight.util.DragonWings.Fall> FALLS = new java.util.HashMap<>();

        static void shedWings(Player p) {
            var w = WINGS.remove(p.getUniqueId());
            if (w != null) w.remove();
            var f = FALLS.remove(p.getUniqueId());
            if (f != null) f.remove();
        }

        /** La fin du vol : les ailes se brisent en eau (son et image calés : l'eclat a 0,15 s), et l'eau tombe avec Corrin. */
        private static void breakWings(Player p) {
            var w = WINGS.remove(p.getUniqueId());
            if (w == null) return;
            FALLS.put(p.getUniqueId(), w.shatter());
            com.kiokouwhite.crossfight.util.Sounds.on(p, "ability.corrin_sang_brise");
        }

        /** Le decollage : au premier battement d'ailes du son (sa crete a 1,5 s), une fois les ailes construites. */
        private static final long TAKEOFF = 28L;
        /** Le vol, a partir du decollage (5 s). */
        private static final long FLIGHT = 100L;

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            p.setAllowFlight(true);
            p.setFlying(true);
            showFor(p, (int) (TAKEOFF + FLIGHT));
            st.set("noFallUntil", System.currentTimeMillis() + 15000L);
            shedWings(p);
            // Les ailes poussent sous les yeux pendant 25 ticks (1,25 s), comme la pousse du son, puis battent.
            WINGS.put(p.getUniqueId(), com.kiokouwhite.crossfight.util.DragonWings.sprout(p, 25));
            World w = p.getWorld();
            // Le son de l'envol (ability.corrin_sang : les ailes qui poussent) ; sans le pack, ceux de Minecraft.
            if (!com.kiokouwhite.crossfight.util.Sounds.has("ability.corrin_sang")) {
                w.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1f, 1.2f);
                w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 1f, 1.1f);
            }
            Bukkit.getScheduler().runTaskLater(plugin(), () -> takeOff(p), TAKEOFF);
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                if (!p.isOnline()) { shedWings(p); return; }
                p.setFlying(false);
                p.setAllowFlight(false);
                breakWings(p);
                waitLanding(p, st);
            }, TAKEOFF + FLIGHT);
            return true;
        }

        /**
         * Le premier battement pousse Corrin vers le ciel : une impulsion vers le haut (environ 3 blocs), puis le vol
         * une fois en l'air (au sol, Minecraft coupe aussitot le vol d'un joueur), et les embruns du decollage.
         */
        private void takeOff(Player p) {
            if (!p.isOnline() || p.isDead() || !WINGS.containsKey(p.getUniqueId())) return;
            p.setVelocity(p.getVelocity().setY(0.85));
            World w = p.getWorld();
            w.spawnParticle(Particle.SPLASH, p.getLocation().add(0, 0.2, 0), 120, 1.5, 0.3, 1.5, 0.2);
            w.spawnParticle(Particle.BUBBLE_POP, p.getLocation().add(0, 0.6, 0), 40, 1.2, 0.5, 1.2, 0.1);
            Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                if (p.isOnline() && p.getAllowFlight() && WINGS.containsKey(p.getUniqueId())) p.setFlying(true);
            }, 3L);
        }

        private void waitLanding(Player p, AbilityState st) {
            new BukkitRunnable() {
                int ticks = 0;
                @Override public void run() {
                    ticks++;
                    if (!p.isOnline() || p.isDead() || ticks > 200) { stopFall(p); shedWings(p); cancel(); return; }
                    Location feet = p.getLocation();
                    boolean grounded = feet.clone().subtract(0, 0.1, 0).getBlock().getType().isSolid() || p.isInWater();
                    // L'eau tombe avec Corrin : son bruit commence apres l'eclat des ailes et repart s'il dure.
                    if (!grounded && ticks >= 4 && (ticks - 4) % 56 == 0) com.kiokouwhite.crossfight.util.Sounds.on(p, "ability.corrin_sang_chute");
                    // Au sol (pas avant que l'eau ait eclate et commence a tomber) : l'eau s'ecrase avec elle.
                    if (grounded && ticks >= 6) {
                        cancel();
                        st.set("noFallUntil", 0L);
                        var fall = FALLS.remove(p.getUniqueId());
                        if (fall != null) fall.land();
                        stopFall(p);
                        shedWings(p);
                        spawnWater(p);
                    }
                }
            }.runTaskTimer(plugin(), 1L, 1L);
        }

        private static void stopFall(Player p) {
            com.kiokouwhite.crossfight.util.Sounds.stop(p.getLocation(), 48, "ability.corrin_sang_chute");
        }

        @Override public void onUnequip(Player p, CfPlayer cf) { shedWings(p); }

        /** L'atterrissage : le carre d'eau de Corrin, et ce que sa voie en fait pour ceux qui s'y trouvent. */
        private void spawnWater(Player p) {
            Location loc = p.getLocation();
            World w = loc.getWorld();
            int bx = loc.getBlockX(), by = loc.getBlockY(), bz = loc.getBlockZ();
            for (int x = -HALF; x < HALF; x++) {
                for (int z = -HALF; z < HALF; z++) {
                    // L'eau suit le relief, a deux blocs pres.
                    for (int dy : new int[]{0, 1, -1, 2, -2}) {
                        if (Water.pour(p.getUniqueId(), w.getBlockAt(bx + x, by + dy, bz + z), WATER_TICKS)) break;
                    }
                }
            }
            if (!com.kiokouwhite.crossfight.util.Sounds.has("ability.corrin_sang_eau")) w.playSound(loc, Sound.ENTITY_GENERIC_SPLASH, 1f, 1f);
            com.kiokouwhite.crossfight.util.Sounds.at(loc.clone().add(0.5, 0.5, 0.5), "ability.corrin_sang_eau");
            w.spawnParticle(Particle.SPLASH, loc.clone().add(0, 0.5, 0), 300, HALF * 0.6, 0.3, HALF * 0.6);

            // Ceux qui se trouvent dans le carre a l'atterrissage.
            java.util.function.Predicate<LivingEntity> inSquare = le -> {
                Location l = le.getLocation();
                return l.getX() >= bx - HALF && l.getX() < bx + HALF && l.getZ() >= bz - HALF && l.getZ() < bz + HALF && Math.abs(l.getY() - by) <= 3;
            };
            if (dark(p)) {
                for (LivingEntity enemy : Effects.within(loc, HALF * 1.5, le -> Effects.isEnemy(p, le) && inSquare.test(le))) {
                    Effects.damage(enemy, 4, p);
                    Curse.apply(enemy, p, stage(p));
                    Effects.say(enemy, "<dark_aqua>L'eau de Corrin vous maudit !");
                }
            } else if (light(p)) {
                for (LivingEntity ally : Effects.within(loc, HALF * 1.5, le -> Effects.isAlly(p, le) && inSquare.test(le))) Blessing.restore(ally, 2);
                Blessing.restore(p, 2);
            }
        }

        @Override
        public void onDamaged(Player victim, EntityDamageEvent e, AbilityState st) {
            if (e.getCause() == EntityDamageEvent.DamageCause.FALL && System.currentTimeMillis() < (long) st.get("noFallUntil", 0L)) {
                e.setCancelled(true);
            }
        }
    }

    /**
     * Croc du Dragon : le bras de Corrin devient une gueule de dragon qui crache un jet d'eau tout droit. Le jet
     * laisse sur le sol une trainee d'eau de Corrin, de 2 blocs de large.
     */
    static final class CrocDuDragon extends ActiveAbility {
        private static final double RANGE = 15.0;
        private static final long WATER_TICKS = 20L * 8;
        /** Le jet avance de 3 blocs par tick : 15 blocs en un quart de seconde. */
        private static final double PER_TICK = 3.0;

        CrocDuDragon() {
            super("corrin_croc", "Croc du Dragon", "Crache un jet d'eau tout droit sur 15 blocs, qui laisse une trainee d'eau de 2 blocs de large pendant 8 secondes. "
                    + "Tenebres : le premier adversaire touche perd 2 coeurs et recoit la Malediction abyssale. "
                    + "Lumiere : les allies traverses recuperent 1 coeur bleu, et le premier adversaire touche perd 1 coeur.",
                    Material.PRISMARINE_SHARD, 15);
        }

        @Override
        public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            final World w = p.getWorld();
            final Location from = p.getEyeLocation().subtract(0, 0.25, 0);
            final Vector dir = from.getDirection().normalize();
            final Vector flat = dir.clone().setY(0);
            final Vector side = flat.lengthSquared() < 1e-4 ? new Vector(1, 0, 0) : new Vector(-flat.getZ(), 0, flat.getX()).normalize();
            final boolean dark = dark(p), light = light(p);
            final int stage = stage(p);
            final int feetY = p.getLocation().getBlockY();
            w.playSound(from, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.35f, 1.7f);
            w.playSound(from, Sound.ITEM_TRIDENT_RIPTIDE_1, 1f, 1.3f);
            w.playSound(from, Sound.ENTITY_DOLPHIN_SPLASH, 1f, 0.8f);
            new BukkitRunnable() {
                double done = 0.6;
                int ground = feetY - 1;
                final java.util.Set<UUID> blessed = new java.util.HashSet<>();

                @Override public void run() {
                    double until = Math.min(RANGE, done + PER_TICK);
                    for (; done < until; done += 0.5) {
                        Location at = from.clone().add(dir.clone().multiply(done));
                        if (!at.getBlock().isPassable()) { end(at); return; }
                        w.spawnParticle(Particle.SPLASH, at, 6, 0.15, 0.15, 0.15, 0);
                        w.spawnParticle(Particle.BUBBLE_POP, at, 2, 0.12, 0.12, 0.12, 0.01);
                        w.spawnParticle(Particle.DOLPHIN, at, 2, 0.1, 0.1, 0.1, 0);
                        trail(at);
                        if (light) for (LivingEntity ally : Effects.within(at, 1.0, le -> Effects.isAlly(p, le))) {
                            if (blessed.add(ally.getUniqueId())) Blessing.restore(ally, 2);
                        }
                        LivingEntity enemy = Effects.within(at, 0.8, le -> Effects.isEnemy(p, le)).stream().findFirst().orElse(null);
                        if (enemy != null) {
                            Effects.damage(enemy, dark ? 4 : 2, p);
                            if (dark) Curse.apply(enemy, p, stage);
                            Effects.say(enemy, "<dark_aqua>Touche par le Croc du Dragon de Corrin !");
                            end(enemy.getLocation().add(0, 1, 0));
                            return;
                        }
                    }
                    if (done >= RANGE) end(from.clone().add(dir.clone().multiply(RANGE)));
                }

                /** L'eau sous le jet : la colonne sous ce point et sa voisine de cote. */
                void trail(Location at) {
                    for (int k = 0; k <= 1; k++) {
                        Location l = at.clone().add(side.clone().multiply(k - 0.5));
                        int y = Effects.groundAround(w, l.getBlockX(), l.getBlockZ(), ground + 1);
                        if (y == Integer.MIN_VALUE || at.getY() - y > 8) continue;
                        if (k == 0) ground = y;
                        Water.pour(p.getUniqueId(), w.getBlockAt(l.getBlockX(), y + 1, l.getBlockZ()), WATER_TICKS);
                    }
                }

                void end(Location at) {
                    w.spawnParticle(Particle.SPLASH, at, 60, 0.5, 0.5, 0.5, 0.1);
                    w.spawnParticle(Particle.CLOUD, at, 6, 0.3, 0.3, 0.3, 0.02);
                    w.playSound(at, Sound.ENTITY_GENERIC_SPLASH, 1f, 1.2f);
                    cancel();
                }
            }.runTaskTimer(plugin(), 0L, 1L);
            return true;
        }
    }

    // ----------------------------------------------------------------- ultime

    static final class VaguesBleues extends UltimateAbility implements com.kiokouwhite.crossfight.ability.EnemyCastable {

        /** Un bloc de la vague : decalage derriere le front, hauteur au-dessus du sol, matiere. */
        private record Cell(int back, int up, Material material) {}

        /** Profil de la vague vu de cote : corps bleu, crete bleu clair, ecume blanche qui s'enroule vers l'avant. */
        private static final List<Cell> PROFILE = List.of(
                new Cell(0, 1, Material.LIGHT_BLUE_STAINED_GLASS),
                new Cell(1, 1, Material.BLUE_STAINED_GLASS), new Cell(1, 2, Material.LIGHT_BLUE_STAINED_GLASS),
                new Cell(2, 1, Material.BLUE_STAINED_GLASS), new Cell(2, 2, Material.BLUE_STAINED_GLASS), new Cell(2, 3, Material.LIGHT_BLUE_STAINED_GLASS),
                new Cell(3, 1, Material.BLUE_STAINED_GLASS), new Cell(3, 2, Material.BLUE_STAINED_GLASS), new Cell(3, 3, Material.BLUE_STAINED_GLASS), new Cell(3, 4, Material.LIGHT_BLUE_STAINED_GLASS),
                new Cell(4, 1, Material.BLUE_STAINED_GLASS), new Cell(4, 2, Material.BLUE_STAINED_GLASS), new Cell(4, 3, Material.BLUE_STAINED_GLASS), new Cell(4, 4, Material.LIGHT_BLUE_STAINED_GLASS),
                // La crete s'enroule vers l'avant, au-dessus du front
                new Cell(2, 4, Material.WHITE_STAINED_GLASS), new Cell(1, 4, Material.WHITE_STAINED_GLASS), new Cell(1, 5, Material.WHITE_STAINED_GLASS), new Cell(0, 5, Material.WHITE_STAINED_GLASS),
                // La queue redescend
                new Cell(5, 1, Material.BLUE_STAINED_GLASS), new Cell(5, 2, Material.BLUE_STAINED_GLASS), new Cell(5, 3, Material.LIGHT_BLUE_STAINED_GLASS),
                new Cell(6, 1, Material.BLUE_STAINED_GLASS), new Cell(6, 2, Material.LIGHT_BLUE_STAINED_GLASS),
                new Cell(7, 1, Material.LIGHT_BLUE_STAINED_GLASS));

        private static final int STEPS = 40;
        private static final int TICKS_PER_STEP = 2; // 10 blocs par seconde
        private static final int HALF_WIDTH = 5;     // 10 blocs de large
        /** Duree de la pose, bras plantes dans le sol : Corrin ne peut pas bouger (1,5 s). */
        private static final int PLANT_TICKS = 30;
        /** L'eau laissee par la vague reste 10 secondes apres son passage. */
        private static final long WATER_TICKS = 20L * 10;

        VaguesBleues() {
            super("corrin_ult", "Les Vagues Bleues de l'Ocean Gris",
                    "Corrin plante ses bras dans le sol, immobile 1,5 s : une vraie vague de 10 blocs de large se dresse et deferle sur 40 blocs (10 blocs/s) dans la direction ou elle regarde. Les ennemis touches sont ejectes a 30 blocs de haut et ont Lenteur III pendant 10 secondes. "
                            + "La vague laisse de l'eau sur tout son passage pendant 10 secondes. "
                            + "Tenebres : les ennemis touches perdent aussi 2 coeurs (3 puis 4 quand la Yato evolue) et recoivent la Malediction abyssale. "
                            + "Lumiere : les allies traverses retrouvent tous leurs coeurs bleus.",
                    Material.HEART_OF_THE_SEA);
        }

        @Override
        public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            perform(p, Effects.towards(p, null), Effects.enemiesOf(p, null));
            // Comme son dragon dans Smash Bros : a quatre pattes, les deux bras plantes dans le sol,
            // immobile pendant que la vague se dresse.
            Effects.root(p, PLANT_TICKS);
            var puppet = com.kiokouwhite.crossfight.util.Puppet.show(p, "corrin", null, "debout");
            if (puppet != null) { puppet.pose("corrin_ult", 4); puppet.endAfter(PLANT_TICKS, 5); }
            // Ses ailes de dragon se deploient sur son dos le temps de la pose (sauf si elle les a deja, en plein vol).
            if (puppet != null && !SangDraconique.WINGS.containsKey(p.getUniqueId())) {
                Bukkit.getScheduler().runTaskLater(plugin(), () -> {
                    if (!p.isOnline() || p.isDead() || com.kiokouwhite.crossfight.util.Puppet.of(p) == null) return;
                    var wings = com.kiokouwhite.crossfight.util.DragonWings.grow(p, 0.45, 0.6);
                    Bukkit.getScheduler().runTaskLater(plugin(), wings::remove, PLANT_TICKS - 3L);
                }, 4L);
            }
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    if (!p.isOnline() || p.isDead() || (t += 2) > PLANT_TICKS) { cancel(); return; }
                    // L'eau jaillit autour de ses mains.
                    Location feet = p.getLocation();
                    Vector fwd = feet.getDirection().setY(0);
                    if (fwd.lengthSquared() < 1e-4) fwd = new Vector(0, 0, 1);
                    fwd.normalize();
                    Vector side = new Vector(-fwd.getZ(), 0, fwd.getX());
                    for (int k = -1; k <= 1; k += 2) {
                        Location hand = feet.clone().add(fwd.clone().multiply(0.55)).add(side.clone().multiply(0.32 * k)).add(0, 0.1, 0);
                        p.getWorld().spawnParticle(Particle.SPLASH, hand, 10, 0.15, 0.1, 0.15, 0.1);
                        p.getWorld().spawnParticle(Particle.CLOUD, hand, 1, 0.1, 0.05, 0.1, 0.02);
                    }
                }
            }.runTaskTimer(plugin(), 4L, 2L);
            // Apres sa replique, le rugissement du dragon.
            Bukkit.getScheduler().runTaskLater(plugin(), () -> { if (p.isOnline()) com.kiokouwhite.crossfight.util.Sounds.ability(p, "corrin_ult_dragon"); }, 14L);
            return true;
        }

        @Override
        public boolean castOn(org.bukkit.entity.LivingEntity caster, Player target, AbilityState st) {
            perform(caster, Effects.towards(caster, target), Effects.enemiesOf(caster, target));
            return true;
        }

        /** Ou l'on entend la vague : au milieu de sa crete, a hauteur d'oreille. */
        private static Location crestAt(Location origin, Vector axis, int front) {
            return origin.clone().add(0.5, 2.0, 0.5).add(axis.clone().multiply(front - 1));
        }

        static void perform(org.bukkit.entity.LivingEntity p, Vector dir, java.util.function.Predicate<org.bukkit.entity.LivingEntity> isTarget) {
            // La vague part exactement la ou Corrin regarde (a l'horizontale) : droit, en diagonale, ou entre les deux.
            final Vector axis = dir.clone().setY(0).normalize();
            final Vector side = new Vector(-axis.getZ(), 0, axis.getX());
            final Location origin = p.getLocation().getBlock().getLocation();
            // Toutes les cases de la grille que la vague balaiera : {x, z, distance le long de l'axe en
            // dixiemes, ecart au centre en dixiemes}. Le demi-bloc de decalage garde les 10 blocs de large.
            final List<int[]> swept = new ArrayList<>();
            {
                int ox = origin.getBlockX(), oz = origin.getBlockZ(), span = STEPS + HALF_WIDTH + 4;
                for (int dx = -span; dx <= span; dx++) {
                    for (int dz = -span; dz <= span; dz++) {
                        double along = dx * axis.getX() + dz * axis.getZ(), lat = Math.abs(dx * side.getX() + dz * side.getZ() - 0.5);
                        if (along < 0.5 || along > STEPS + 2.5 || lat >= HALF_WIDTH) continue; // jamais sur Corrin
                        swept.add(new int[]{ox + dx, oz + dz, (int) Math.round(along * 10), (int) (lat * 10)});
                    }
                }
            }
            final World w = p.getWorld();
            final Map<Block, BlockState> placed = new LinkedHashMap<>();
            final List<BlockDisplay> cubes = new ArrayList<>();
            final List<UUID> hit = new ArrayList<>();
            // La voie de Corrin (rien pour un mannequin qui lance la vague) et l'eau qu'elle laisse derriere elle.
            final Player corrin = p instanceof Player pl ? pl : null;
            final boolean dark = dark(corrin), light = light(corrin);
            final int stage = stage(corrin);
            final java.util.Set<UUID> blessed = new java.util.HashSet<>();
            final boolean[] wet = new boolean[swept.size()];

            // Le son de la vague (une vraie vague d'eau magique, 4 s puis son fracas) avance avec la crete : il est
            // decoupe en quatre segments fondus l'un dans l'autre (tools/atelier_sonore.py), chacun joue la ou est la
            // crete quand il commence (une seconde, 10 blocs, d'un segment a l'autre), entendu a 40 blocs. Sans le pack,
            // ceux de Minecraft.
            final boolean ownSound = com.kiokouwhite.crossfight.util.Sounds.has("ability.corrin_vague_a");
            if (ownSound) {
                // Debut de chaque segment, en ticks : 0, puis 0,15 s avant chaque seconde (le fondu est centre dessus).
                final long[] at = {0L, 17L, 37L, 57L};
                for (int k = 0; k < at.length; k++) {
                    final String key = "ability.corrin_vague_" + "abcd".charAt(k);
                    final int front = (int) (at[k] / TICKS_PER_STEP) + 2;
                    Runnable play = () -> { if (p.isValid()) com.kiokouwhite.crossfight.util.Sounds.at(crestAt(origin, axis, front), key, 2.5f); };
                    if (at[k] == 0L) play.run(); else Bukkit.getScheduler().runTaskLater(plugin(), play, at[k]);
                }
            } else {
                w.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.8f, 1.6f);
                w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 1f, 0.7f);
            }

            new BukkitRunnable() {
                int step = 0;

                @Override public void run() {
                    try {
                        if (step >= STEPS || !p.isValid()) { restoreAll(); clearCubes(); flood(Integer.MAX_VALUE); cancel(); return; }
                        step++;
                        int front = step + 1; // la vague part deux blocs devant Corrin
                        restoreAll();
                        // D'abord les ennemis atteints : ils sont ejectes avant que le verre de la vague ne soit pose,
                        // et le verre evite ensuite leur colonne (sinon la crete, au-dessus d'eux, bloque l'ejection).
                        strike(front);
                        build(front);
                        flood(front - 8);
                        splash(front);
                    } catch (Exception ex) {
                        plugin().getLogger().warning("Vagues Bleues interrompues : " + ex);
                        restoreAll();
                        clearCubes();
                        cancel();
                    }
                }

                /**
                 * Les places ou la vague ne pose pas de verre : le corps de chaque etre vivant qu'elle traverse, et
                 * toute la colonne au-dessus de ceux qu'elle vient d'ejecter (leur envol reste libre).
                 */
                List<org.bukkit.util.BoundingBox> keepClear(int front) {
                    List<org.bukkit.util.BoundingBox> out = new ArrayList<>();
                    Location c = origin.clone().add(0.5, 2, 0.5).add(axis.clone().multiply(front - 3));
                    for (org.bukkit.entity.Entity e : w.getNearbyEntities(c, HALF_WIDTH + 9, 12, HALF_WIDTH + 9)) {
                        if (!(e instanceof org.bukkit.entity.LivingEntity le) || le.isDead()) continue;
                        org.bukkit.util.BoundingBox box = le.getBoundingBox().clone().expand(0.3, 0.0, 0.3);
                        if (hit.contains(le.getUniqueId())) box.expand(0, 0, 0, 0, 40, 0);
                        out.add(box);
                    }
                    return out;
                }

                /** Pose les blocs de verre de la vague autour du front, colonne par colonne. */
                void build(int front) {
                    List<org.bukkit.util.BoundingBox> clear = keepClear(front);
                    for (int[] cell : swept) {
                        // A combien de blocs derriere le front se trouve cette colonne.
                        int back = (int) Math.round(front - cell[2] / 10.0);
                        if (back < 0) continue;
                        // Les deux dernieres colonnes de chaque bord sont plus basses, pour arrondir la vague.
                        int edge = Math.max(0, cell[3] / 10 - (HALF_WIDTH - 3));
                        int ground = Integer.MIN_VALUE;
                        for (Cell c : PROFILE) {
                            if (c.back() != back) continue;
                            int up = c.up() - edge;
                            if (up < 1) continue;
                            if (ground == Integer.MIN_VALUE) ground = groundY(cell[0], cell[1]);
                            Block b = w.getBlockAt(cell[0], ground + up, cell[1]);
                            if (!(b.getType().isAir() || b.isReplaceable()) || placed.containsKey(b)) continue;
                            org.bukkit.util.BoundingBox bb = org.bukkit.util.BoundingBox.of(b);
                            boolean free = true;
                            for (org.bukkit.util.BoundingBox k : clear) if (k.overlaps(bb)) { free = false; break; }
                            if (!free) continue;
                            placed.put(b, b.getState());
                            b.setType(c.material(), false);
                        }
                    }
                }

                /**
                 * L'eau que la vague laisse derriere elle : de l'eau de Corrin sur toutes les cases deja balayees
                 * (jusqu'a {@code upTo} blocs le long de l'axe), retiree 10 secondes apres la fin de la vague.
                 */
                void flood(int upTo) {
                    if (corrin == null) return;
                    long left = (long) (STEPS - step) * TICKS_PER_STEP + WATER_TICKS;
                    for (int i = 0; i < wet.length; i++) {
                        int[] cell = swept.get(i);
                        if (wet[i] || cell[2] / 10.0 > upTo) continue;
                        wet[i] = true;
                        Water.pour(corrin.getUniqueId(), w.getBlockAt(cell[0], groundY(cell[0], cell[1]) + 1, cell[1]), left);
                    }
                }

                /** Hauteur du sol sous la vague, en suivant le relief autour de Corrin. */
                int groundY(int x, int z) {
                    int y = origin.getBlockY() - 1;
                    // Monte si le sol est plus haut, descend s'il est plus bas (au plus 3 blocs).
                    for (int i = 0; i < 8 && w.getBlockAt(x, y + 1, z).getType().isSolid(); i++) y++;
                    for (int i = 0; i < 8 && !w.getBlockAt(x, y, z).getType().isSolid(); i++) y--;
                    return y;
                }

                /** Eclaboussures, cubes de verre qui volent et bruit de vague. */
                void splash(int front) {
                    Location crest = origin.clone().add(0.5, 3.5, 0.5).add(axis.clone().multiply(front - 1));
                    double sx = Math.abs(side.getX()) * HALF_WIDTH + Math.abs(axis.getX()) * 1.5;
                    double sz = Math.abs(side.getZ()) * HALF_WIDTH + Math.abs(axis.getZ()) * 1.5;
                    w.spawnParticle(Particle.SPLASH, crest, 80, sx, 1.0, sz, 0);
                    w.spawnParticle(Particle.BUBBLE_POP, crest, 20, sx, 1.0, sz, 0);
                    w.spawnParticle(Particle.CLOUD, crest.clone().add(0, 1, 0), 8, sx, 0.3, sz, 0.01);
                    if (!ownSound && front % 2 == 0) {
                        w.playSound(crest, Sound.ENTITY_GENERIC_SPLASH, 1f, 0.6f);
                        w.playSound(crest, Sound.BLOCK_GLASS_BREAK, 0.4f, 1.4f);
                    }
                    clearCubes();
                    for (int i = 0; i < 8; i++) {
                        Location l = crest.clone().add(axis.clone().multiply(Math.random() * 3)).add(side.clone().multiply(Math.random() * 2 * HALF_WIDTH - HALF_WIDTH)).add(0, Math.random() * 2.5, 0);
                        float size = 0.25f + (float) Math.random() * 0.45f;
                        BlockDisplay d = w.spawn(l, BlockDisplay.class, disp -> {
                            disp.setBlock((Math.random() < 0.5 ? Material.LIGHT_BLUE_STAINED_GLASS : Material.WHITE_STAINED_GLASS).createBlockData());
                            var rot = new org.joml.Quaternionf().rotationXYZ((float) (Math.random() * 6.28), (float) (Math.random() * 6.28), 0);
                            disp.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(-size / 2, -size / 2, -size / 2), rot,
                                    new org.joml.Vector3f(size, size, size), new org.joml.Quaternionf()));
                            disp.setPersistent(false);
                        });
                        cubes.add(d);
                    }
                }

                /** Les ennemis au front de la vague sont emportes. */
                void strike(int front) {
                    Location check = origin.clone().add(0.5, 1, 0.5).add(axis.clone().multiply(front - 1));
                    // Lumiere : les allies que la vague traverse retrouvent tous leurs coeurs bleus.
                    if (light) for (LivingEntity ally : Effects.within(check, HALF_WIDTH + 2.0, le -> Effects.isAlly(corrin, le))) {
                        Vector rel = ally.getLocation().toVector().subtract(check.toVector());
                        if (Math.abs(rel.dot(axis)) > 2.5 || Math.abs(rel.dot(side)) > HALF_WIDTH + 0.5) continue;
                        if (blessed.add(ally.getUniqueId())) Blessing.fill(ally);
                    }
                    for (org.bukkit.entity.LivingEntity enemy : Effects.within(check, HALF_WIDTH + 2.0, isTarget)) {
                        if (enemy == p || hit.contains(enemy.getUniqueId())) continue;
                        // Zone rectangulaire : 2 blocs devant/derriere le front, toute la largeur.
                        Vector rel = enemy.getLocation().toVector().subtract(check.toVector());
                        if (Math.abs(rel.dot(axis)) > 2.5 || Math.abs(rel.dot(side)) > HALF_WIDTH + 0.5) continue;
                        hit.add(enemy.getUniqueId());
                        // Tenebres : la vague blesse (2, 3 puis 4 coeurs) et maudit, avant d'emporter.
                        if (dark) {
                            // Sans recul (sting) : celui d'un coup ordinaire ecraserait l'ejection.
                            Effects.sting(enemy, (2 + stage) * 2, corrin);
                            Curse.apply(enemy, corrin, stage);
                        }
                        Effects.launchUp(enemy, 30);
                        if (corrin != null) hardLanding(enemy);
                        Effects.give(enemy, PotionEffectType.SLOWNESS, 2, 20 * 10);
                        enemy.getWorld().spawnParticle(Particle.SPLASH, enemy.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0);
                        Effects.say(enemy, "<aqua>Emporte par la vague de Corrin !");
                    }
                }

                /**
                 * La vague laisse de l'eau, et l'eau amortit toute chute : un ennemi ejecte qui retombe dans l'eau de
                 * Corrin se blesse quand meme, comme sur le sol (la hauteur tombee, moins 3 blocs).
                 */
                void hardLanding(LivingEntity enemy) {
                    new BukkitRunnable() {
                        int t = 0;
                        double top = enemy.getLocation().getY();
                        @Override public void run() {
                            if (++t > 400 || !enemy.isValid() || enemy.isDead()) { cancel(); return; }
                            double y = enemy.getLocation().getY();
                            top = Math.max(top, y);
                            if (t < 10) return;
                            // Pose sur le sol ou dans l'eau : la chute est finie. Hors de l'eau de Corrin, Minecraft l'a comptee.
                            if (!enemy.isOnGround() && !enemy.isInWater()) return;
                            cancel();
                            if (Water.ownerAt(enemy) == null) return;
                            double fall = top - y - 3;
                            if (fall <= 0) return;
                            LivingEntity real = com.kiokouwhite.crossfight.util.MannequinPlayer.real(enemy);
                            real.damage(fall, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.FALL).build());
                        }
                    }.runTaskTimer(plugin(), 1L, 1L);
                }

                void restoreAll() {
                    List<Map.Entry<Block, BlockState>> entries = new ArrayList<>(placed.entrySet());
                    java.util.Collections.reverse(entries);
                    for (var e : entries) e.getValue().update(true, false);
                    placed.clear();
                }

                void clearCubes() {
                    for (BlockDisplay d : cubes) d.remove();
                    cubes.clear();
                }
            }.runTaskTimer(plugin(), 0L, TICKS_PER_STEP);
        }
    }
}
