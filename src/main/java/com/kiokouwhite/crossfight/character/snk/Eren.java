package com.kiokouwhite.crossfight.character.snk;

import com.kiokouwhite.crossfight.ability.Ability;
import com.kiokouwhite.crossfight.ability.AbilityState;
import com.kiokouwhite.crossfight.ability.ActiveAbility;
import com.kiokouwhite.crossfight.ability.CustomUse;
import com.kiokouwhite.crossfight.ability.PassiveAbility;
import com.kiokouwhite.crossfight.ability.UltimateAbility;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Voie;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Bullets;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Puppet;
import com.kiokouwhite.crossfight.util.Skins;
import com.kiokouwhite.crossfight.util.Weapons;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Eren Jaeger - Voie de la Destruction. Humain, il est faible : tout ce qu'il a sert a atteindre le Titan Assaillant
 * et a le grossir.
 * <ul>
 *   <li>Style Haine (Acharnement) : ses coups frappent de plus en plus fort le meme porteur de titan ;</li>
 *   <li>Rage des Titans primordiaux : les sept titans sont confies a ses adversaires ; prendre une vie a un porteur lui
 *       donne un titan et agrandit sa jauge de Rage, que remplissent les coeurs qu'il perd ;</li>
 *   <li>Se mordre la main : 2 coeurs contre 15 % d'ultime ;</li>
 *   <li>Determination : depense la Rage contre Resistance et Regeneration ;</li>
 *   <li>Ultime, Titan Assaillant : la Rage qui lui reste devient des coeurs de Titan, et chaque titan vole y ajoute
 *       son pouvoir (quatre passifs, trois actifs et la Forge du Marteau d'Armes).</li>
 * </ul>
 * Les chiffres sont dans {@link ErenMath}.
 */
public final class Eren extends Character implements Listener {

    static final NamespacedKey BOLT = new NamespacedKey("crossfight", "eren_bolt");
    static final NamespacedKey TITAN_WEAPON = new NamespacedKey("crossfight", "eren_titan_weapon");
    static final NamespacedKey USES = new NamespacedKey("crossfight", "eren_weapon_uses");
    /** Ce que la Rage ajoute a la vie du Titan, et ce que la morsure du Titan Machoire retire a une armure. */
    static final NamespacedKey TITAN_HEALTH = new NamespacedKey("crossfight", "eren_titan_vie");
    static final NamespacedKey JAW_ARMOR = new NamespacedKey("crossfight", "eren_machoire_armure");
    static final NamespacedKey JAW_TOUGHNESS = new NamespacedKey("crossfight", "eren_machoire_robustesse");
    static final NamespacedKey JAW_KNOCKBACK = new NamespacedKey("crossfight", "eren_machoire_recul");

    public static final String[] TITAN_IDS = {"colossal", "feminin", "cuirasse", "bestial", "machoire", "charrette", "marteau"};
    static final String[] TITAN_NAMES = {"Titan Colossal", "Titan Feminin", "Titan Cuirasse", "Titan Bestial", "Titan Machoire", "Titan Charrette", "Titan Marteau d'Armes"};
    static final String[] TITAN_SHORT = {"Colossal", "Feminin", "Cuirasse", "Bestial", "Machoire", "Charrette", "Marteau"};
    static final Material[] TITAN_ICONS = {Material.CAMPFIRE, Material.QUARTZ, Material.IRON_CHESTPLATE, Material.COBBLESTONE, Material.BONE, Material.SADDLE, Material.ANVIL};
    /** Les titans dont le pouvoir est un passif : ils n'ont pas d'objet dans la barre du Titan. */
    static final java.util.Set<String> PASSIVE_TITANS = java.util.Set.of("colossal", "feminin", "cuirasse", "charrette");
    static final int[] TITAN_CD = {0, 0, 0, 15, 25, 0, 20};
    static final String[] TITAN_DESC = {
            "Le Titan est plus grand (x2,5 au lieu de x2) et gagne Force I de plus. A la mort du Titan : explosion de chaleur, 3 coeurs et une forte projection a 7 blocs, puis la zone brule pendant 5 secondes (un demi-coeur par seconde).",
            "Cristal : une fois par transformation, au lieu de mourir, le Titan est pris dans un cristal. Immobile et intouchable pendant 5 secondes, il en sort avec 5 coeurs.",
            "Plaques : Resistance II. Sous 5 coeurs, les plaques se brisent pendant 1 minute : plus de Resistance, mais Speed I de plus. Elles repoussent ensuite, et ne se brisent a nouveau que s'il repasse au-dessus de 5 coeurs entre-temps.",
            "Volee de pierres : il broie un rocher et lance 7 eclats en cone, jusqu'a 30 blocs. Chaque eclat inflige 1 coeur.",
            "Morsure : il bondit sur l'adversaire qu'il regarde, jusqu'a 20 blocs. S'il l'attrape, les pieces d'armure en diamant de la cible ne valent plus que du fer pendant 10 secondes. Une cible sans diamant prend 3 coeurs. Bond dans le vide : la moitie du temps de chargement.",
            "Endurance : Speed I de plus, et il regagne un demi-coeur toutes les 2 secondes. Ses coequipiers peuvent grimper sur son dos d'un clic droit sur lui (deux au plus) ; s'accroupir fait descendre.",
            "Pieux : des pointes jaillissent du sol sous l'adversaire qu'il regarde, jusqu'a 12 blocs. 3 coeurs, et la cible est clouee sur place 1,5 seconde."};

    public Eren() {
        super("eren", "Eren Jaeger", Voie.DESTRUCTION, Material.IRON_SWORD);
        addAbility(new Gear());
        addAbility(new Morsure());
        addAbility(new Determination());
        addAbility(new TitansPrimordiaux());
        for (String id : TITAN_IDS) addAbility(PASSIVE_TITANS.contains(id) ? new TitanPassive(id) : new TitanPower(id));
        addAbility(new Forge());
        setUltimate(new TitanAssaillant());
    }

    @Override
    public ItemStack createWeapon() {
        return Weapons.melee(Material.IRON_SWORD, 9.0, "<gold><bold>Lames (Style Haine)", List.of("<gray>Equipement tridimensionnel d'Eren."));
    }

    @Override
    public List<String> summary() {
        return List.of(
                "<white>Style Haine : +0,5 degat par coup sur le meme porteur (+2,5 au plus)",
                "<white>7 titans chez ses adversaires : une vie prise a un porteur = un titan",
                "<white>Rage (50 a 100) : se remplit avec les coeurs perdus",
                "<white>Se mordre la main : -2 coeurs, +15 % d'ultime",
                "<white>Determination : 5 Rage/s, Resistance et Regeneration",
                "<light_purple>Ultime : Titan, la Rage devient des coeurs, les titans voles leurs pouvoirs");
    }

    // ------------------------------------------------------------- helpers

    static boolean isEren(Player p) {
        if (p == null) return false;
        CfPlayer cf = SNK.plugin().players().get(p);
        return cf != null && cf.character() != null && "eren".equals(cf.character().id());
    }

    static boolean isTitan(Player p) {
        CfPlayer cf = SNK.plugin().players().get(p);
        if (cf.character() == null || !"eren".equals(cf.character().id())) return false;
        Ability ult = cf.character().ability("eren_ult");
        return ult != null && SNK.plugin().abilities().state(p, ult).get("titan", false);
    }

    static AbilityState titansState(Player p) {
        CfPlayer cf = SNK.plugin().players().get(p);
        if (cf.character() == null) return null;
        Ability a = cf.character().ability("eren_titans");
        return a == null ? null : SNK.plugin().abilities().state(p, a);
    }

    /** En Titan, Eren ne parle plus : pas de replique de kill ("eren_titan_kill" n'est pas dans le pack). Son cri de mort reste le sien. */
    @Override
    public String voiceKey(Player p, String moment) {
        return "kill".equals(moment) && isTitan(p) ? "eren_titan_kill" : super.voiceKey(p, moment);
    }

    /** Les titans qu'il lui reste a voler, avec le pseudo de leur porteur. En mode test, des noms de substitution. */
    @Override
    public List<String> sidebarLines(Player p) {
        AbilityState st = titansState(p);
        if (st == null) return List.of();
        List<String> owned = titansOf(p);
        List<String> out = new ArrayList<>();
        out.add("<white>Titans voles : <gold>" + owned.size() + "/" + TITAN_IDS.length);
        boolean test = SNK.plugin().game().isTest();
        List<String> bearers = st.get("bearers", null), names = st.get("names", null);
        List<String> faces = test ? com.kiokouwhite.crossfight.util.Heads.known() : List.of();
        for (int i = 0; i < TITAN_IDS.length; i++) {
            if (owned.contains(TITAN_IDS[i])) continue;
            String name, face;
            if (bearers != null && i < bearers.size()) {
                UUID id = UUID.fromString(bearers.get(i));
                name = names != null && i < names.size() ? names.get(i) : Bukkit.getOfflinePlayer(id).getName();
                // La tete du personnage du porteur, tant qu'il est en ligne, a la place de la puce.
                face = com.kiokouwhite.crossfight.util.Heads.tag(p, Bukkit.getPlayer(id));
            } else if (test) {
                name = "Joueur" + (i + 1);
                face = faces.isEmpty() ? "" : com.kiokouwhite.crossfight.util.Heads.tag(p, faces.get(i % faces.size()));
            } else continue;
            if (name == null) name = "?";
            out.add((face.isEmpty() ? "<gray> • " : " " + face) + "<white>" + name + " <dark_gray>" + TITAN_SHORT[i]);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    static List<String> titansOf(Player p) {
        AbilityState st = titansState(p);
        if (st == null) return new ArrayList<>();
        List<String> l = st.get("titans", null);
        if (l == null) { l = new ArrayList<>(); st.set("titans", l); }
        return l;
    }

    static boolean owns(Player p, String titan) { return titansOf(p).contains(titan); }

    /** Eren vole un titan : sa jauge de Rage grandit, et le Titan, s'il l'est deja, en recoit le pouvoir tout de suite. */
    static void steal(Player p, String id, String from) {
        List<String> owned = titansOf(p);
        if (owned.contains(id)) return;
        owned.add(id);
        String max = String.valueOf((int) ErenMath.rageMax(owned.size()));
        if (from == null) Msg.send(p, "<gold>Pouvoir obtenu : <white>" + TITAN_NAMES[index(id)] + "</white>. <gray>Rage maximale : " + max + ".");
        else Msg.send(p, "<gold>Tu as devore " + from + " et vole le pouvoir du <white>" + TITAN_NAMES[index(id)] + "</white> ! <gray>Rage maximale : " + max + ".");
        if (isTitan(p)) { TitanAssaillant.applyPassives(p); TitanAssaillant.giveTitanItems(p); }
        // La carte du passif s'allume un instant, en haut a gauche.
        com.kiokouwhite.crossfight.hud.PassiveHud.flash(p, "eren_titans");
    }

    /** Mode test : donne un titan (ou tous). Retourne -1 si le joueur n'est pas Eren. */
    public static int grantTitan(Player p, String which) {
        if (!isEren(p)) return -1;
        int n = 0;
        for (String id : TITAN_IDS) {
            if (!which.equals("tous") && !which.equals(id)) continue;
            if (owns(p, id)) continue;
            steal(p, id, null);
            n++;
        }
        if (n > 0) SNK.hear(p, "ability.eren_titan_vole", Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.6f);
        return n;
    }

    static int index(String id) { for (int i = 0; i < TITAN_IDS.length; i++) if (TITAN_IDS[i].equals(id)) return i; return -1; }

    static boolean cdReady(AbilityState st, String key) {
        return SNK.plugin().game().isTest() || System.currentTimeMillis() >= st.get(key, 0L);
    }
    static int cdLeft(AbilityState st, String key) {
        return (int) Math.ceil(Math.max(0, st.get(key, 0L) - System.currentTimeMillis()) / 1000.0);
    }
    static void startCd(Player p, AbilityState st, String key, int seconds) {
        if (SNK.plugin().game().isTest()) return;
        double f = SNK.plugin().players().get(p).cooldownFactor();
        st.set(key, System.currentTimeMillis() + (long) (seconds * f * 1000));
    }

    /** Un son de Minecraft, tant que le pack n'a pas le bruitage de cette capacite. */
    private static void fallback(Location at, String key, Sound sound, float volume, float pitch) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("ability." + key)) at.getWorld().playSound(at, sound, volume, pitch);
    }

    /** L'adversaire que vise le joueur, a {@code range} blocs au plus (avec {@code slack} blocs de marge autour du trait). */
    static LivingEntity aimed(Player p, double range, double slack) {
        Location eye = p.getEyeLocation();
        org.bukkit.util.RayTraceResult r = p.getWorld().rayTrace(eye, eye.getDirection(), range, org.bukkit.FluidCollisionMode.NEVER, true, slack,
                en -> en instanceof LivingEntity le && Effects.isEnemy(p, le));
        return r != null && r.getHitEntity() instanceof LivingEntity le ? le : null;
    }

    /** La taille du joueur (2 ou 2,5 en Titan). */
    static float size(Player p) {
        var scale = p.getAttribute(Attribute.SCALE);
        return scale == null ? 1f : (float) scale.getValue();
    }

    // ---------------------------------------------------------------- la Rage

    static AbilityState rageState(Player p) {
        CfPlayer cf = SNK.plugin().players().get(p);
        if (cf.character() == null || !"eren".equals(cf.character().id())) return null;
        Ability a = cf.character().ability("eren_determination");
        return a == null ? null : SNK.plugin().abilities().state(p, a);
    }

    static double rageMax(Player p) { return ErenMath.rageMax(titansOf(p).size()); }

    static double rage(Player p) {
        AbilityState st = rageState(p);
        return st == null ? 0 : Math.min(st.gauge(), rageMax(p));
    }

    static void addRage(Player p, double amount) {
        AbilityState st = rageState(p);
        if (st == null || amount <= 0 || isTitan(p)) return;
        st.setGauge(Math.min(rageMax(p), st.gauge() + amount));
    }

    // ------------------------------------------------------------ equipement

    /** L'equipement tridimensionnel d'Eren, et l'Acharnement de ses lames : le meme porteur de titan, coup apres coup. */
    static final class Gear extends SNK.OdmGear {
        Gear() {
            super(SNK.Style.HAINE, "Style Haine : chaque coup de ses lames sur le meme porteur de titan ajoute 0,5 degat, +2,5 au plus apres 5 coups. "
                    + "Le compte retombe s'il change de cible ou ne la touche plus pendant 5 secondes.");
        }

        /** Vrai si {@code victim} porte encore un titan a voler. En mode test, tout adversaire en porte un. */
        static boolean bearer(Player eren, LivingEntity victim) {
            if (SNK.plugin().game().isTest()) return true;
            AbilityState ts = titansState(eren);
            List<String> bearers = ts == null ? null : ts.get("bearers", null);
            if (bearers == null) return false;
            String id = victim.getUniqueId().toString();
            for (int i = 0; i < bearers.size() && i < TITAN_IDS.length; i++) if (bearers.get(i).equals(id) && !owns(eren, TITAN_IDS[i])) return true;
            return false;
        }

        @Override public void onDealDamage(Player attacker, LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) {
            if (Effects.isAbilityDamage() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
            if (com.kiokouwhite.crossfight.listener.DamageListener.meleeAttackerOf(e.getDamager()) == null) return;
            if (!com.kiokouwhite.crossfight.ability.AbilityEngine.isWeaponItem(attacker.getInventory().getItemInMainHand())) return;
            if (!bearer(attacker, victim)) { st.set("houndN", 0); return; }
            long now = System.currentTimeMillis();
            String id = victim.getUniqueId().toString();
            boolean same = id.equals(st.get("houndId", "")) && now - st.get("houndAt", 0L) <= ErenMath.HOUND_FORGET_MS;
            int n = Math.min(ErenMath.HOUND_MAX, (same ? st.get("houndN", 0) : 0) + 1);
            st.set("houndId", id);
            st.set("houndN", n);
            st.set("houndAt", now);
            e.setDamage(e.getDamage() + ErenMath.hound(n));
            Msg.actionBar(attacker, "<red>Acharnement <white>+" + String.valueOf(ErenMath.hound(n)).replace('.', ',') + (n >= ErenMath.HOUND_MAX ? " <gray>(maximum)" : ""));
        }

        /** L'Acharnement en cours, dans la barre d'action : ce que le prochain coup ajoute deja. */
        @Override public String barText(Player p, CfPlayer cf, AbilityState st) {
            int n = st.get("houndN", 0);
            if (n <= 0 || System.currentTimeMillis() - st.get("houndAt", 0L) > ErenMath.HOUND_FORGET_MS) return null;
            return "<red>Acharnement <white>+" + String.valueOf(ErenMath.hound(n)).replace('.', ',');
        }
    }

    // ------------------------------------------------------ Se mordre la main

    /** Son geste de transformation : il se mord la main, et la douleur le rapproche du Titan. */
    static final class Morsure extends ActiveAbility {
        Morsure() {
            super("eren_morsure", "Se mordre la main", "Eren sacrifie 2 coeurs et gagne 15 % de charge d'ultime. Ces 2 coeurs remplissent sa Rage comme des coeurs perdus. "
                    + "Impossible quand sa Rage est pleine.", Material.REDSTONE, ErenMath.BITE_COOLDOWN);
        }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (isTitan(p)) { Msg.actionBar(p, "<red>Impossible sous forme de Titan."); return false; }
            boolean eren = isEren(p);
            if (eren && rage(p) >= rageMax(p) - 0.01) { Msg.actionBar(p, "<red>Se mordre la main : ta Rage est deja pleine."); return false; }
            double cost = ErenMath.BITE_HEARTS * 2.0;
            if (p.getHealth() <= cost) { Msg.actionBar(p, "<red>Se mordre la main : pas assez de vie pour sacrifier 2 coeurs."); return false; }
            SNK.selfDamage(p, cost);
            if (eren) addRage(p, ErenMath.rageFor(cost, titansOf(p).size()));
            boolean ready = cf.isUltimateReady();
            cf.addUltimateCharge(ErenMath.BITE_CHARGE);
            if (!ready && cf.isUltimateReady()) {
                Msg.send(p, "<light_purple><bold>Ton Ultime est pret !");
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.5f);
            }
            // Il porte la main a sa bouche et se mord : le sang gicle.
            Puppet bite = Puppet.show(p, "eren", null, "debout");
            if (bite != null) { bite.pose("eren_morsure", 4); bite.endAfter(14, 4); }
            World w = p.getWorld();
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                if (!p.isOnline() || p.isDead()) return;
                Location hand = bite != null && Puppet.of(p) == bite ? bite.hand() : p.getLocation().add(0, 1.5, 0);
                w.spawnParticle(Particle.BLOCK, hand, 14, 0.08, 0.08, 0.08, 0.05, Material.REDSTONE_BLOCK.createBlockData());
                w.spawnParticle(Particle.DUST, hand, 8, 0.1, 0.1, 0.1, 0, new Particle.DustOptions(Color.fromRGB(150, 10, 10), 1.0f));
                fallback(p.getLocation(), id(), Sound.ENTITY_GENERIC_EAT, 1f, 0.6f);
            }, 6L);
            Msg.actionBar(p, "<dark_red>Se mordre la main : <white>+15 % d'ultime");
            return true;
        }
    }

    // ------------------------------------------------------------ Determination

    /** La Rage, depensee pour tenir : Resistance et Regeneration tant qu'elle brule. Sa jauge est la jauge de Rage. */
    static final class Determination extends com.kiokouwhite.crossfight.ability.ToggleAbility {
        Determination() {
            super("eren_determination", "Determination", "Un clic l'allume, un autre l'eteint. Tant qu'elle est allumee, Eren depense 5 de Rage par seconde et gagne Resistance I et Regeneration II. "
                    + "Elle se coupe d'elle-meme quand sa vie est pleine ou que sa Rage est vide.", Material.BLAZE_POWDER, ErenMath.RESOLVE_DRAIN, 0.0);
        }

        static boolean full(Player p) {
            var mh = p.getAttribute(Attribute.MAX_HEALTH);
            return p.getHealth() >= (mh == null ? 20.0 : mh.getValue()) - 0.01;
        }

        @Override public boolean onEnable(Player p, CfPlayer cf, AbilityState st) {
            if (isTitan(p)) { Msg.actionBar(p, "<red>Impossible sous forme de Titan."); return false; }
            if (full(p)) { Msg.actionBar(p, "<red>Determination : ta vie est deja pleine."); return false; }
            Boosts.set(p, "eren_determination", new Boosts.Boost(0, 0, 1, 0));
            // La Regeneration dure autant que la Rage : elle est retiree quand la Determination se coupe.
            int ticks = (int) Math.ceil(st.gauge() / ErenMath.RESOLVE_DRAIN) * 20 + 40;
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(PotionEffectType.REGENERATION, ticks, 1, false, true, true));
            st.set("regen", true);
            fallback(p.getLocation(), id(), Sound.ENTITY_BLAZE_AMBIENT, 0.8f, 0.7f);
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.1, 0), 16, 0.35, 0.5, 0.35, 0, new Particle.DustOptions(Color.fromRGB(200, 40, 30), 1.3f));
            return true;
        }

        @Override public void onDisable(Player p, CfPlayer cf, AbilityState st) {
            Boosts.remove(p, "eren_determination");
            if (st.get("regen", false)) {
                st.set("regen", false);
                var regen = p.getPotionEffect(PotionEffectType.REGENERATION);
                if (regen != null && regen.getAmplifier() == 1) p.removePotionEffect(PotionEffectType.REGENERATION);
            }
        }

        /** Elle se coupe d'elle-meme (vie pleine, transformation). */
        static void stop(Player p, String message) {
            AbilityState st = rageState(p);
            if (st == null || !st.isEnabled()) return;
            CfPlayer cf = SNK.plugin().players().get(p);
            st.setEnabled(false);
            if (cf.character().ability("eren_determination") instanceof Determination d) d.onDisable(p, cf, st);
            if (message != null) Msg.actionBar(p, message);
        }

        @Override public void tickActive(Player p, CfPlayer cf, AbilityState st) {
            if (full(p)) { stop(p, "<gray>Determination : vie pleine, elle se coupe."); return; }
            // La Rage gagnee entre-temps prolonge la Regeneration.
            var regen = p.getPotionEffect(PotionEffectType.REGENERATION);
            if (regen == null || regen.getDuration() < 30) {
                int ticks = (int) Math.ceil(st.gauge() / ErenMath.RESOLVE_DRAIN) * 20 + 40;
                p.addPotionEffect(new org.bukkit.potion.PotionEffect(PotionEffectType.REGENERATION, ticks, 1, false, true, true));
            }
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.1, 0), 5, 0.3, 0.5, 0.3, 0, new Particle.DustOptions(Color.fromRGB(200, 40, 30), 1.1f));
        }

        @Override public String gaugeTitle(Player p, AbilityState st) {
            return "<red>Rage <white>" + (int) Math.floor(Math.min(st.gauge(), rageMax(p)) + 1e-6) + "<gray>/" + (int) rageMax(p) + (st.isEnabled() ? " <aqua>Determination" : "");
        }
        @Override public boolean gaugeShown(Player p, AbilityState st) { return !isEren(p) || !isTitan(p); }
        @Override public double gaugeMax(Player p, AbilityState st) { return isEren(p) ? ErenMath.RAGE_FULL : 100.0; }
    }

    // ------------------------------------------------------- titans primordiaux

    /** La Rage et les titans a voler : qui les porte, et ce qui arrive quand Eren prend une vie a un porteur. */
    static final class TitansPrimordiaux extends PassiveAbility {
        TitansPrimordiaux() {
            super("eren_titans", "Rage des Titans primordiaux", "Au debut de la partie, chacun des 7 titans primordiaux va chez un adversaire, qui n'en sait rien (les pseudos des porteurs sont dans le tableau de droite). "
                    + "Chaque fois qu'Eren prend une vie a l'un d'eux, il lui vole un titan. Sa jauge de Rage va de 50 a 100 selon les titans voles et se remplit avec les coeurs qu'il perd : "
                    + "une barre de vie entiere la remplit. La Rage se depense dans Determination ; a la transformation, ce qu'il en reste devient des coeurs de Titan (1 de Rage = 0,2 coeur).", Material.NETHER_STAR);
        }

        @Override public void onEquip(Player p, CfPlayer cf) {
            AbilityState st = SNK.plugin().abilities().state(p, this);
            // La Rage repart de zero a chaque vie.
            AbilityState rs = rageState(p);
            if (rs != null) { rs.setEnabled(false); rs.setGauge(0); }
            if (SNK.plugin().game().isTest() || st.get("bearers", null) != null) return;
            List<Player> foes = new ArrayList<>();
            for (Player o : Bukkit.getOnlinePlayers()) {
                CfPlayer ocf = SNK.plugin().players().get(o);
                if (o == p || ocf.team() == null || !ocf.isAlive() || SNK.plugin().teams().sameTeam(p, o)) continue;
                foes.add(o);
            }
            if (foes.isEmpty()) return;
            // Un titan par adversaire tant qu'il y en a assez ; sinon certains en portent plusieurs.
            java.util.Collections.shuffle(foes);
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < TITAN_IDS.length; i++) order.add(i);
            java.util.Collections.shuffle(order);
            String[] bearers = new String[TITAN_IDS.length], names = new String[TITAN_IDS.length];
            for (int k = 0; k < order.size(); k++) {
                Player o = foes.get(k % foes.size());
                bearers[order.get(k)] = o.getUniqueId().toString();
                names[order.get(k)] = o.getName();
            }
            st.set("bearers", new ArrayList<>(List.of(bearers)));
            st.set("names", new ArrayList<>(List.of(names)));
            Msg.send(p, "<gold>Les 7 titans primordiaux sont chez tes adversaires : <gray>leurs porteurs sont dans le tableau de droite. Prends-leur une vie pour les voler.");
        }

        /** Les titans que {@code victim} porte et qu'Eren n'a pas encore. */
        static List<String> carried(Player eren, AbilityState st, Player victim) {
            List<String> out = new ArrayList<>();
            List<String> bearers = st.get("bearers", null);
            if (bearers == null) return out;
            String id = victim.getUniqueId().toString();
            for (int i = 0; i < bearers.size() && i < TITAN_IDS.length; i++) if (bearers.get(i).equals(id) && !owns(eren, TITAN_IDS[i])) out.add(TITAN_IDS[i]);
            return out;
        }

        @Override public void onKill(Player killer, Player victim, AbilityState st) {
            if (SNK.plugin().game().isTest()) {
                // En mode test, personne ne porte de titan : toute mort en donne un, au hasard.
                List<String> left = new ArrayList<>();
                for (String id : TITAN_IDS) if (!owns(killer, id)) left.add(id);
                if (left.isEmpty()) return;
                steal(killer, left.get((int) (Math.random() * left.size())), victim.getName());
                SNK.hear(killer, "ability.eren_titan_vole", Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.6f);
                return;
            }
            if (carried(killer, st, victim).isEmpty()) return;
            CfPlayer vcf = SNK.plugin().players().get(victim);
            int before = vcf.lives();
            String name = victim.getName();
            // La vie est retiree deux ticks apres la mort (LivesManager) : une mort qui n'en coute pas ne donne rien.
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                if (vcf.lives() >= before || !killer.isOnline()) return;
                List<String> left = carried(killer, st, victim);
                if (left.isEmpty()) return;
                // Un seul titan par vie prise, meme si ce porteur en a plusieurs.
                steal(killer, left.get((int) (Math.random() * left.size())), name);
                SNK.hear(killer, "ability.eren_titan_vole", Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.6f);
            }, 5L);
        }

        /** Le pantin du Titan, a sa taille, pour ses gestes. Null sans le pack ou sans les poses. */
        static Puppet titanPuppet(Player p) {
            return Puppet.show(p, Puppet.available("eren_titan") ? "eren_titan" : "eren", null, "debout", size(p));
        }

        /**
         * Le Cristal du Titan Feminin : le coup qui devait tuer le Titan l'enferme dans un cristal. Immobile et
         * intouchable pendant 5 secondes, il en sort avec 5 coeurs. Une fois par transformation.
         */
        static void crystal(Player p) {
            int ticks = ErenMath.CRYSTAL_TICKS;
            Effects.root(p, ticks);
            SNK.invincible(p, ticks * 50L + 200);
            p.setFireTicks(0);
            crystallize(p, ticks);
            // Le bruitage du cristal (quatre etages, puis il eclate), s'il est dans le pack.
            if (com.kiokouwhite.crossfight.util.Sounds.has("ability.eren_t_feminin")) com.kiokouwhite.crossfight.util.Sounds.ability(p, "eren_t_feminin");
            else p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 0.6f);
            Msg.send(p, "<aqua>Cristal du Titan Feminin : <gray>intouchable et immobile pendant 5 secondes, puis 5 coeurs.");
            if (SNK.plugin().players().get(p).character().ability("eren_t_feminin") instanceof TitanPassive card) card.card(p, ticks);
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                if (!p.isOnline() || p.isDead() || !isTitan(p)) return;
                var mh = p.getAttribute(Attribute.MAX_HEALTH);
                p.setHealth(Math.min(mh == null ? 20.0 : mh.getValue(), ErenMath.CRYSTAL_HEARTS * 2.0));
                Msg.actionBar(p, "<aqua>Le cristal se brise : 5 coeurs.");
                TitanPassive.checkPlates(p);
            }, ticks);
        }

        /** Un morceau de cristal sur le corps : son pied dans le repere du corps (a l'echelle d'un joueur), sa largeur, sa hauteur. */
        private record Shard(double x, double y, float width, float height) {}

        /** Le cristal gagne le corps de bas en haut : les jambes, le torse, les deux bras, puis la tete. */
        private static final Shard[][] CRYSTAL = {
                {new Shard(0, 0, 0.62f, 0.78f)},
                {new Shard(0, 0.72f, 0.66f, 0.74f)},
                {new Shard(-0.4, 0.72f, 0.32f, 0.74f), new Shard(0.4, 0.72f, 0.32f, 0.74f)},
                {new Shard(0, 1.4f, 0.62f, 0.62f)}};
        /** Ticks entre deux etages de cristal, et ticks que met un etage a pousser. */
        static final int CRYSTAL_EVERY = 9, CRYSTAL_GROW = 7;

        /**
         * Le Titan se cristallise petit a petit : des blocs de cristal poussent sur son corps, des pieds a la tete, le
         * suivent tant que dure l'effet, puis volent en eclats. Lui-meme ne les voit pas (ils lui boucheraient la vue).
         */
        static void crystallize(Player p, int ticks) {
            World w = p.getWorld();
            float size = (float) (p.getAttribute(Attribute.SCALE) == null ? 1 : p.getAttribute(Attribute.SCALE).getValue());
            Player self = com.kiokouwhite.crossfight.util.MannequinPlayer.isProxy(p) ? null : p;
            List<BlockDisplay> shards = new ArrayList<>();
            List<Shard> shapes = new ArrayList<>();
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(230, 240, 255), 1.3f);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    boolean over = !p.isOnline() || p.isDead() || t >= ticks || !isTitan(p);
                    if (over) {
                        for (BlockDisplay d : shards) {
                            if (!d.isValid()) continue;
                            w.spawnParticle(Particle.BLOCK, d.getLocation().add(0, 0.5 * size, 0), 14, 0.3 * size, 0.3 * size, 0.3 * size, Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
                            d.remove();
                        }
                        if (!shards.isEmpty() && SNK.reworked()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 1, 0), "ability.eren_t_feminin_fin");
                        else if (!shards.isEmpty()) w.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
                        cancel();
                        return;
                    }
                    int stage = t / CRYSTAL_EVERY;
                    if (t % CRYSTAL_EVERY == 0 && stage < CRYSTAL.length) {
                        for (Shard sh : CRYSTAL[stage]) {
                            float wd = sh.width() * size, ht = sh.height() * size;
                            BlockDisplay d = w.spawn(at(p, sh, size), BlockDisplay.class, disp -> {
                                disp.setBlock((stage % 2 == 0 ? Material.LIGHT_BLUE_STAINED_GLASS : Material.WHITE_STAINED_GLASS).createBlockData());
                                disp.setTransformation(new Transformation(new Vector3f(-wd / 2, 0, -wd / 2), new Quaternionf(), new Vector3f(wd, 0.02f, wd), new Quaternionf()));
                                disp.setBrightness(new Display.Brightness(15, 15));
                                disp.setTeleportDuration(2);
                                disp.setPersistent(false);
                            });
                            if (self != null) self.hideEntity(SNK.plugin(), d);
                            shards.add(d);
                            shapes.add(sh);
                            // Il pousse jusqu'a sa hauteur en quelques ticks.
                            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                                if (!d.isValid()) return;
                                d.setInterpolationDelay(0);
                                d.setInterpolationDuration(CRYSTAL_GROW);
                                d.setTransformation(new Transformation(new Vector3f(-wd / 2, 0, -wd / 2), new Quaternionf(), new Vector3f(wd, ht, wd), new Quaternionf()));
                            }, 2L);
                        }
                        if (!SNK.reworked()) {
                            w.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.6f + stage * 0.15f);
                            w.playSound(p.getLocation(), Sound.BLOCK_GLASS_PLACE, 0.8f, 0.7f + stage * 0.1f);
                        }
                    }
                    for (int k = 0; k < shards.size(); k++) if (shards.get(k).isValid()) shards.get(k).teleport(at(p, shapes.get(k), size));
                    if (t % 5 == 0) w.spawnParticle(Particle.DUST, p.getLocation().add(0, 0.9 * size, 0), 6, 0.3 * size, 0.5 * size, 0.3 * size, 0, dust);
                    t++;
                }
            }.runTaskTimer(SNK.plugin(), 0L, 1L);
        }

        /** Le pied d'un morceau de cristal dans le monde : il tourne avec le corps du joueur. */
        private static Location at(Player p, Shard sh, float size) {
            double yaw = Math.toRadians(p.getBodyYaw());
            Location at = p.getLocation().add(sh.x() * size * Math.cos(yaw), sh.y() * size, sh.x() * size * Math.sin(yaw));
            at.setYaw(p.getBodyYaw());
            at.setPitch(0);
            return at;
        }

        /** Il leve un enorme rocher au-dessus de sa tete, le broie, et en jette les eclats devant lui. */
        static boolean bestial(Player p) {
            if (!SNK.reworked()) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.6f, 1.4f);
            Puppet pu = titanPuppet(p);
            if (pu == null) { volley(p); return true; }
            pu.pose("eren_titan_poings_leves", 4);
            float size = size(p);
            // Le rocher grossit entre ses mains, au-dessus de sa tete.
            List<BlockDisplay> held = rock(p.getLocation().add(0, 2.05 * size + ROCK_SIZE / 2, 0), 0.2f);
            for (BlockDisplay d : held) grow(d, 6);
            if (!SNK.reworked()) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_STONE_BREAK, 1f, 0.5f);
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                for (BlockDisplay d : held) {
                    d.getWorld().spawnParticle(Particle.BLOCK, d.getLocation(), 30, 0.5, 0.5, 0.5, 0.1, Material.COBBLESTONE.createBlockData());
                    d.remove();
                }
                if (!p.isOnline() || p.isDead()) return;
                if (Puppet.of(p) == pu) pu.pose("eren_titan_lancer", 2);
                volley(p);
            }, 8L);
            pu.endAfter(16, 4);
            return true;
        }

        /** La taille du rocher du Titan Bestial, en blocs. */
        static final float ROCK_SIZE = 2.4f;
        private static final String ROCK_FULL = "crossfight_rock_full";

        /** Un rocher : trois blocs de pierre imbriques de travers, centres sur {@code at}, a {@code scale} fois leur taille. */
        static List<BlockDisplay> rock(Location at, float scale) {
            Location c = at.clone();
            c.setYaw(0);
            c.setPitch(0);
            Object[][] parts = {
                    {Material.COBBLESTONE, 1.0f, new Vector3f(0, 0, 0), new Quaternionf()},
                    {Material.STONE, 0.72f, new Vector3f(0.22f, 0.16f, -0.12f), new Quaternionf().rotationXYZ(0.6f, 0.5f, 0.2f)},
                    {Material.MOSSY_COBBLESTONE, 0.66f, new Vector3f(-0.2f, -0.14f, 0.18f), new Quaternionf().rotationXYZ(-0.4f, 0.9f, 0.5f)}};
            List<BlockDisplay> out = new ArrayList<>();
            for (Object[] part : parts) {
                float full = ROCK_SIZE * (float) part[1];
                Vector3f off = new Vector3f((Vector3f) part[2]).mul(ROCK_SIZE);
                Quaternionf rot = (Quaternionf) part[3];
                out.add(c.getWorld().spawn(c, BlockDisplay.class, d -> {
                    d.setBlock(((Material) part[0]).createBlockData());
                    d.setTransformation(rockShape(off, rot, full * scale, scale));
                    d.setPersistent(false);
                    d.setViewRange(3f);
                    d.setMetadata(ROCK_FULL, new org.bukkit.metadata.FixedMetadataValue(SNK.plugin(), new Object[]{off, rot, full}));
                }));
            }
            return out;
        }

        /** Un bloc du rocher, de cote {@code side}, tourne autour de son centre, decale de {@code off} (a {@code scale} fois). */
        private static Transformation rockShape(Vector3f off, Quaternionf rot, float side, float scale) {
            Vector3f corner = rot.transform(new Vector3f(-side / 2, -side / 2, -side / 2)).add(new Vector3f(off).mul(scale));
            return new Transformation(corner, rot, new Vector3f(side, side, side), new Quaternionf());
        }

        /** Fait grossir un bloc du rocher jusqu'a sa taille en {@code ticks}. */
        private static void grow(BlockDisplay d, int ticks) {
            Object[] full = (Object[]) d.getMetadata(ROCK_FULL).get(0).value();
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                if (!d.isValid()) return;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(ticks);
                d.setTransformation(rockShape((Vector3f) full[0], (Quaternionf) full[1], (float) full[2], 1f));
            }, 2L);
        }

        /** Le nombre d'eclats de la Volee de pierres, leur portee, les blocs parcourus par tick et l'ouverture du cone (en degres). */
        static final int SHARDS = 7;
        static final double SHARD_RANGE = 30.0, SHARD_SPEED = 2.0, SHARD_CONE = 9.0;

        /** La Volee de pierres : un eclat droit devant, six autour, en cone. Chacun s'arrete au premier adversaire ou au premier bloc. */
        static void volley(Player p) {
            Location eye = p.getEyeLocation();
            Vector dir = eye.getDirection().normalize();
            Vector u = dir.clone().crossProduct(new Vector(0, 1, 0));
            if (u.lengthSquared() < 1e-4) u = new Vector(1, 0, 0);
            u.normalize();
            Vector v = u.clone().crossProduct(dir).normalize();
            Location from = eye.clone().add(dir.clone().multiply(0.8));
            if (!SNK.reworked()) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WIND_CHARGE_THROW, 1f, 0.6f);
            shard(p, from, dir.clone());
            for (int k = 0; k < SHARDS - 1; k++) {
                double around = Math.PI * 2 * k / (SHARDS - 1) + (Math.random() - 0.5) * 0.5;
                double open = Math.tan(Math.toRadians(SHARD_CONE * (0.55 + Math.random() * 0.45)));
                shard(p, from, dir.clone().add(u.clone().multiply(Math.cos(around) * open)).add(v.clone().multiply(Math.sin(around) * open)).normalize());
            }
        }

        /** Un eclat de roche : il file tout droit ; 1 coeur au premier adversaire touche (les eclats s'additionnent). */
        static void shard(Player p, Location from, Vector dir) {
            World w = from.getWorld();
            float side = 0.42f;
            Quaternionf tilt = new Quaternionf().rotationXYZ((float) (Math.random() * 3), (float) (Math.random() * 3), (float) (Math.random() * 3));
            BlockDisplay shown = w.spawn(from, BlockDisplay.class, d -> {
                d.setBlock((Math.random() < 0.5 ? Material.COBBLESTONE : Material.STONE).createBlockData());
                d.setTransformation(new Transformation(tilt.transform(new Vector3f(-side / 2, -side / 2, -side / 2)), tilt, new Vector3f(side, side, side), new Quaternionf()));
                d.setTeleportDuration(1);
                d.setPersistent(false);
            });
            new BukkitRunnable() {
                final Location pos = from.clone();
                double done = 0;
                @Override public void run() {
                    if (!p.isOnline() || done >= SHARD_RANGE) { end(); return; }
                    org.bukkit.util.RayTraceResult r = w.rayTrace(pos, dir, SHARD_SPEED, org.bukkit.FluidCollisionMode.NEVER, true, 0.3,
                            en -> en instanceof LivingEntity le && Effects.isEnemy(p, le));
                    if (r != null) {
                        Location at = r.getHitPosition().toLocation(w);
                        w.spawnParticle(Particle.BLOCK, at, 12, 0.15, 0.15, 0.15, 0.05, Material.COBBLESTONE.createBlockData());
                        if (r.getHitEntity() instanceof LivingEntity victim) Effects.sting(victim, 2.0, p);
                        if (SNK.reworked()) com.kiokouwhite.crossfight.util.Sounds.at(at, "ability.eren_t_bestial_impact", 0.6f);
                        else w.playSound(at, Sound.BLOCK_STONE_BREAK, 0.8f, 0.8f);
                        end();
                        return;
                    }
                    pos.add(dir.clone().multiply(SHARD_SPEED));
                    done += SHARD_SPEED;
                    shown.teleport(pos);
                }
                void end() { shown.remove(); cancel(); }
            }.runTaskTimer(SNK.plugin(), 1L, 1L);
        }

        /**
         * La Morsure du Titan Machoire : il bondit sur l'adversaire vise (ou droit devant lui), jusqu'a 20 blocs. S'il en
         * attrape un, sa machoire brise ce qu'il y a de plus dur : le diamant de la cible ne vaut plus que du fer pendant
         * 10 secondes ; une cible qui n'en porte pas prend 3 coeurs. Un bond dans le vide rend la moitie du temps de chargement.
         */
        static boolean machoire(Player p, AbilityState st, TitanPower power) {
            LivingEntity aimed = aimed(p, ErenMath.JAW_RANGE, 1.2);
            Vector straight = p.getEyeLocation().getDirection().normalize();
            Puppet pu = titanPuppet(p);
            if (pu != null) {
                // De vraies griffes au bout de ses deux mains, le temps du bond (l'image "griffes" du pack).
                if (com.kiokouwhite.crossfight.util.Fx.has("griffes")) {
                    ItemStack claws = com.kiokouwhite.crossfight.util.Fx.image("griffes", Color.WHITE);
                    pu.held(claws);
                    pu.second(claws);
                }
                pu.pose("eren_titan_griffe_arme", 3);
                pu.endAfter(24, 3);
            }
            World w = p.getWorld();
            float size = size(p);
            Effects.softFallUntil(p, 5000);
            if (!SNK.reworked()) w.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.7f, 1.5f);
            new BukkitRunnable() {
                int t = 0;
                double done = 0;
                Location last = p.getLocation();
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || p.isDead() || !isTitan(p)) { cancel(); return; }
                    Location body = p.getLocation().add(0, 0.9 * size, 0);
                    done += p.getLocation().distance(last);
                    last = p.getLocation();
                    LivingEntity caught = null;
                    if (aimed != null && !aimed.isDead() && aimed.getWorld() == w && Effects.distanceToBox(body, aimed) < 0.9 * size) caught = aimed;
                    if (caught == null) for (LivingEntity enemy : Effects.enemiesWithin(p, body, 0.9 * size)) { caught = enemy; break; }
                    if (caught != null) { bite(p, caught, power, pu); stop(true); return; }
                    if (done >= ErenMath.JAW_RANGE || t > 16) { stop(false); return; }
                    Vector to = aimed != null && !aimed.isDead() && aimed.getWorld() == w
                            ? aimed.getLocation().add(0, aimed.getHeight() / 2, 0).toVector().subtract(body.toVector()) : straight.clone();
                    if (to.lengthSquared() < 1e-4) to = straight.clone();
                    p.setVelocity(to.normalize().multiply(1.7).add(new Vector(0, 0.05, 0)));
                    w.spawnParticle(Particle.CLOUD, body, 3, 0.3 * size, 0.3 * size, 0.3 * size, 0.01);
                }
                void stop(boolean caught) {
                    if (p.isOnline()) { p.setVelocity(p.getVelocity().multiply(0.2)); Effects.softFallUntil(p, 5000); }
                    if (!caught) {
                        st.reduceCooldown(0.5);
                        Msg.actionBar(p, "<gray>Titan Machoire : dans le vide, la moitie du temps de chargement.");
                    }
                    cancel();
                }
            }.runTaskTimer(SNK.plugin(), 0L, 1L);
            return true;
        }

        /** La machoire se referme sur sa proie. */
        static void bite(Player p, LivingEntity target, TitanPower power, Puppet pu) {
            World w = target.getWorld();
            Location at = target.getLocation().add(0, target.getHeight() / 2, 0);
            if (pu != null && Puppet.of(p) == pu) pu.pose("eren_titan_griffe", 2);
            w.spawnParticle(Particle.CRIT, at, 25, 0.5, 0.5, 0.5, 0.3);
            for (int k = -1; k <= 1; k++) w.spawnParticle(Particle.SWEEP_ATTACK, at.clone().add(0, k * 0.3, 0), 1);
            if (!SNK.reworked()) w.playSound(at, Sound.ENTITY_RAVAGER_ATTACK, 1f, 1.3f);
            if (weaken(target)) {
                w.spawnParticle(Particle.BLOCK, at, 40, 0.4, 0.6, 0.4, 0.1, Material.DIAMOND_BLOCK.createBlockData());
                w.playSound(at, Sound.ITEM_SHIELD_BREAK, 1f, 0.7f);
                Msg.actionBar(p, "<aqua>Titan Machoire : <white>son diamant ne vaut plus que du fer pendant 10 s.");
                Player victim = target instanceof Player pl ? pl : com.kiokouwhite.crossfight.util.MannequinPlayer.of(target);
                if (victim != null) {
                    Msg.send(victim, "<red>La machoire du Titan brise ton armure : <gray>tes pieces en diamant ne valent plus que du fer pendant 10 secondes.");
                    power.explain(victim, ErenMath.JAW_TICKS);
                }
            } else {
                Effects.damage(target, ErenMath.JAW_DAMAGE_HEARTS * 2.0, p);
                Msg.actionBar(p, "<red>Titan Machoire : <white>pas de diamant a briser, 3 coeurs.");
            }
        }

        /** Ceux dont l'armure est affaiblie par la machoire, et jusqu'a quand. */
        private static final java.util.Map<UUID, Long> WEAKENED = new java.util.HashMap<>();

        /** Ce que les pieces en diamant (ou mieux) de {@code e} perdent a ne valoir que du fer : armure, robustesse, resistance au recul. */
        static double[] jawLoss(LivingEntity e) {
            double[] loss = new double[3];
            var gear = e.getEquipment();
            if (gear == null) return loss;
            for (ItemStack piece : gear.getArmorContents()) {
                if (piece == null) continue;
                String m = piece.getType().name();
                loss[0] += ErenMath.armorLost(m);
                loss[1] += ErenMath.toughnessLost(m);
                loss[2] += ErenMath.knockbackLost(m);
            }
            return loss;
        }

        private static void jawModifier(LivingEntity e, Attribute attribute, NamespacedKey key, double loss) {
            var attr = e.getAttribute(attribute);
            if (attr == null) return;
            var current = attr.getModifier(key);
            if (current != null && Math.abs(current.getAmount() + loss) < 1e-9) return;
            if (current != null) attr.removeModifier(key);
            if (loss > 0) attr.addTransientModifier(new org.bukkit.attribute.AttributeModifier(key, -loss, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
        }

        private static void jawApply(LivingEntity e, double[] loss) {
            jawModifier(e, Attribute.ARMOR, JAW_ARMOR, loss[0]);
            jawModifier(e, Attribute.ARMOR_TOUGHNESS, JAW_TOUGHNESS, loss[1]);
            jawModifier(e, Attribute.KNOCKBACK_RESISTANCE, JAW_KNOCKBACK, loss[2]);
        }

        /**
         * Affaiblit l'armure de {@code target} pendant 10 secondes : chaque piece en diamant compte comme la meme en fer
         * (ses points d'armure et sa robustesse en moins, suivis tick par tick si elle change de piece). Rend false si
         * elle n'a rien a affaiblir. La Protection n'a pas a etre touchee : les regles la limitent deja au niveau II.
         */
        static boolean weaken(LivingEntity target) {
            LivingEntity body = com.kiokouwhite.crossfight.util.MannequinPlayer.real(target);
            if (jawLoss(body)[0] <= 0) return false;
            UUID id = body.getUniqueId();
            boolean running = WEAKENED.containsKey(id);
            WEAKENED.put(id, System.currentTimeMillis() + ErenMath.JAW_TICKS * 50L);
            jawApply(body, jawLoss(body));
            if (running) return true;
            new BukkitRunnable() {
                @Override public void run() {
                    Long until = WEAKENED.get(id);
                    boolean over = until == null || System.currentTimeMillis() >= until || !body.isValid() || body.isDead()
                            || (body instanceof Player pl && !pl.isOnline());
                    if (over) {
                        WEAKENED.remove(id);
                        jawApply(body, new double[3]);
                        if (body instanceof Player pl && pl.isOnline() && !pl.isDead()) Msg.actionBar(pl, "<green>Ton armure en diamant tient a nouveau.");
                        cancel();
                        return;
                    }
                    jawApply(body, jawLoss(body));
                }
            }.runTaskTimer(SNK.plugin(), 1L, 1L);
            return true;
        }

        /** Vrai tant que l'armure de cette entite est affaiblie par la machoire. */
        static boolean weakened(Entity e) {
            Long until = WEAKENED.get(e.getUniqueId());
            return until != null && System.currentTimeMillis() < until;
        }

        // ------------------------------------------------------ Marteau d'Armes : les Pieux

        /** Les Pieux : des pointes durcies jaillissent du sol sous l'adversaire vise. 3 coeurs, cloue sur place 1,5 seconde. */
        static boolean pieux(Player p) {
            LivingEntity target = aimed(p, 12.0, 1.0);
            if (target == null) { Msg.actionBar(p, "<red>Pieux : aucun adversaire devant toi a 12 blocs."); return false; }
            Puppet pu = titanPuppet(p);
            if (pu != null) {
                pu.pose("eren_titan_poings_leves", 3);
                Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> { if (Puppet.of(p) == pu) pu.pose("eren_titan_frappe_sol", 2); }, 4L);
                pu.endAfter(18, 4);
            }
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                if (!p.isOnline() || p.isDead() || target.isDead() || !target.isValid()) return;
                spikes(target.getLocation());
                Effects.damage(target, 6.0, p);
                Effects.root(target, 30);
            }, pu == null ? 1L : 6L);
            return true;
        }

        /** Les pointes : cinq colonnes blanches, penchees, qui sortent du sol en trois ticks, tiennent le temps de l'immobilisation, puis rentrent. */
        static void spikes(Location at) {
            World w = at.getWorld();
            Location ground = at.clone();
            ground.setYaw(0);
            ground.setPitch(0);
            w.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.2, 0), 50, 0.6, 0.2, 0.6, ground.clone().add(0, -1, 0).getBlock().getBlockData());
            if (!com.kiokouwhite.crossfight.util.Sounds.has("ability.eren_t_marteau")) {
                w.playSound(ground, Sound.BLOCK_POINTED_DRIPSTONE_LAND, 1f, 0.6f);
                w.playSound(ground, Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 0.5f, 1.4f);
            }
            List<BlockDisplay> made = new ArrayList<>();
            for (int k = 0; k < 5; k++) {
                double a = Math.PI * 2 * k / 5 + Math.random() * 0.6, r = k == 0 ? 0 : 0.45 + Math.random() * 0.25;
                float width = 0.22f + (float) Math.random() * 0.1f, height = 1.7f + (float) Math.random() * 0.9f;
                Quaternionf lean = new Quaternionf().rotationXYZ((float) (Math.sin(a) * 0.28), 0, (float) (-Math.cos(a) * 0.28));
                Vector3f foot = new Vector3f((float) (Math.cos(a) * r), -0.1f, (float) (Math.sin(a) * r));
                Vector3f corner = lean.transform(new Vector3f(-width / 2, 0, -width / 2)).add(foot);
                BlockDisplay d = w.spawn(ground, BlockDisplay.class, disp -> {
                    disp.setBlock(Material.QUARTZ_PILLAR.createBlockData());
                    disp.setTransformation(new Transformation(corner, lean, new Vector3f(width, 0.02f, width), new Quaternionf()));
                    disp.setBrightness(new Display.Brightness(15, 15));
                    disp.setPersistent(false);
                });
                made.add(d);
                Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                    if (!d.isValid()) return;
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(3);
                    d.setTransformation(new Transformation(corner, lean, new Vector3f(width, height, width), new Quaternionf()));
                }, 2L);
                Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                    if (!d.isValid()) return;
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(6);
                    d.setTransformation(new Transformation(corner, lean, new Vector3f(width, 0.02f, width), new Quaternionf()));
                }, 32L);
            }
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> { for (BlockDisplay d : made) d.remove(); }, 40L);
        }

        // ------------------------------------------------------ Marteau d'Armes : la Forge

        /** L'arme de son choix jaillit du sol devant lui ; il l'empoigne et la brandit. */
        static void marteau(Player p, String kind) {
            ItemStack it;
            String name;
            Material look;
            switch (kind) {
                case "hammer" -> {
                    it = Weapons.special(Material.NETHERITE_SWORD, 12.0, "<red><bold>Marteau de guerre", List.of("<gray>12 dmg, repousse fort.", "<gray>Se brise au bout de 4 coups."));
                    // Il a l'allure d'une masse, sans son coup plongeant.
                    var meta = it.getItemMeta();
                    meta.setItemModel(NamespacedKey.minecraft("mace"));
                    it.setItemMeta(meta);
                    setWeapon(it, "hammer", 4);
                    name = "un marteau de guerre";
                    look = Material.MACE;
                }
                case "crossbow" -> {
                    it = Items.unbreakable(Items.of(Material.CROSSBOW, "<red><bold>Arbalete du Marteau d'Armes", List.of("<gray>Clic droit : un carreau de 4 coeurs (un seul tir).")));
                    setWeapon(it, "crossbow", 1);
                    name = "une arbalete";
                    look = Material.CROSSBOW;
                }
                default -> {
                    it = Weapons.special(Material.TRIDENT, 8.0, "<red><bold>Lance du Marteau d'Armes", List.of("<gray>8 dmg. Clic droit : frappe a 5 blocs.", "<gray>Se brise au bout de 5 coups."));
                    setWeapon(it, "spear", 5);
                    name = "une lance";
                    look = Material.TRIDENT;
                }
            }
            Puppet pu = titanPuppet(p);
            if (pu == null) { forge(p, it, name); return; }
            World w = p.getWorld();
            float size = size(p);
            Vector flat = p.getLocation().getDirection().setY(0);
            if (flat.lengthSquared() < 0.01) flat = new Vector(0, 0, 1);
            // L'arme part de sous le sol, juste devant lui, et monte a hauteur de main en trois ticks.
            Location ground = p.getLocation().add(flat.normalize().multiply(0.75 * size));
            Location low = ground.clone().add(0, -1.2 * size, 0), high = ground.clone().add(0, 1.1 * size, 0);
            ItemStack shown = new ItemStack(look);
            org.bukkit.entity.ItemDisplay rising = w.spawn(low, org.bukkit.entity.ItemDisplay.class, d -> {
                d.setItemStack(shown);
                d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.FIXED);
                d.setBillboard(Display.Billboard.VERTICAL);
                // L'image d'une arme pointe en haut a droite : un huitieme de tour la dresse, pointe vers le ciel.
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotationZ((float) Math.toRadians(45)), new Vector3f(1.5f * size, 1.5f * size, 1.5f * size), new Quaternionf()));
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(3);
                d.setPersistent(false);
            });
            pu.pose("eren_titan_saisit", 3);
            if (!SNK.reworked()) {
                w.playSound(ground, Sound.BLOCK_STONE_BREAK, 1f, 0.5f);
                w.playSound(ground, Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 0.5f, 1.4f);
            }
            w.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.2, 0), 50, 0.5, 0.2, 0.5, ground.clone().add(0, -1, 0).getBlock().getBlockData());
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> { if (rising.isValid()) rising.teleport(high); }, 1L);
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                rising.remove();
                if (!p.isOnline() || p.isDead()) return;
                if (Puppet.of(p) == pu) { pu.held(shown); pu.pose("eren_titan_brandit", 3); }
                forge(p, it, name);
            }, 6L);
            pu.endAfter(17, 4);
        }

        /** L'arme du Marteau d'Armes arrive dans la main du Titan. */
        static void forge(Player p, ItemStack it, String name) {
            var left = p.getInventory().addItem(it);
            for (ItemStack rest : left.values()) p.getWorld().dropItem(p.getLocation(), rest);
            if (!SNK.reworked()) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1.2f);
            p.getWorld().spawnParticle(Particle.CRIT, p.getLocation().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.2);
            Msg.actionBar(p, "<gold>Marteau d'Armes : " + name + " !");
        }
    }

    /** Un titan dont le pouvoir est un passif du Titan : rien dans la barre, il agit tant qu'Eren est Titan et l'a vole. */
    static final class TitanPassive extends PassiveAbility {
        final String titan;
        TitanPassive(String titan) {
            super("eren_t_" + titan, TITAN_NAMES[index(titan)], TITAN_DESC[index(titan)], TITAN_ICONS[index(titan)]);
            this.titan = titan;
        }

        /** Pas de case parmi les passifs en haut a gauche : il ne l'a peut-etre pas vole, et ne sert qu'en Titan. */
        @Override public boolean hudPassive() { return false; }

        /** Sa carte en haut a gauche, le temps de son effet (le Cristal). */
        void card(Player p, int ticks) { showFor(p, ticks); }

        @Override public void tick(Player p, CfPlayer cf, AbilityState st) {
            if (!isTitan(p) || !owns(p, titan)) return;
            switch (titan) {
                case "charrette" -> {
                    // Un demi-coeur toutes les 2 secondes.
                    int beat = st.get("beat", 0) + 1;
                    st.set("beat", beat);
                    if (beat % 2 == 0 && !Effects.isRooted(p) && !Determination.full(p)) Effects.heal(p, 1.0);
                }
                case "cuirasse" -> checkPlates(p);
                default -> { }
            }
        }

        /** Les plaques du Titan Cuirasse : elles se brisent sous 5 coeurs, repoussent une minute plus tard, et ne se brisent a nouveau que s'il est remonte au-dessus de 5 coeurs. */
        static void checkPlates(Player p) {
            if (!isTitan(p) || !owns(p, "cuirasse") || p.isDead()) return;
            AbilityState ts = titansState(p);
            if (ts == null) return;
            long until = ts.get("platesUntil", 0L), now = System.currentTimeMillis();
            boolean low = p.getHealth() < ErenMath.PLATES_BREAK * 2.0;
            if (until > 0) {
                if (now < until) return;
                ts.set("platesUntil", 0L);
                ts.set("platesArmed", !low);
                Boosts.set(p, "eren_cuirasse", new Boosts.Boost(0, 0, 2, 0));
                TitanAssaillant.plates(p, false);
                Msg.actionBar(p, "<gray>Titan Cuirasse : <white>les plaques sont de retour, Resistance II.");
                return;
            }
            if (!ts.get("platesArmed", true)) { if (!low) ts.set("platesArmed", true); return; }
            if (!low) return;
            ts.set("platesUntil", now + ErenMath.PLATES_BACK_SECONDS * 1000L);
            ts.set("platesArmed", false);
            Boosts.set(p, "eren_cuirasse", new Boosts.Boost(0, 1, 0, 0));
            TitanAssaillant.shatterPlates(p);
            Msg.actionBar(p, "<red>Titan Cuirasse : <white>les plaques se brisent, Speed I pendant 1 minute.");
        }
    }

    /** Un pouvoir de titan actif : un item donne a la transformation, utilisable sous forme de Titan. */
    static final class TitanPower extends ActiveAbility {
        final String titan;
        TitanPower(String titan) {
            super("eren_t_" + titan, TITAN_NAMES[index(titan)], TITAN_DESC[index(titan)], TITAN_ICONS[index(titan)], TITAN_CD[index(titan)]);
            this.titan = titan;
        }
        @Override public boolean hasItem() { return false; }
        @Override public boolean showInBar(Player p, CfPlayer cf, AbilityState st) { return isTitan(p) && owns(p, titan); }

        /** Sa carte a droite de l'ecran d'un adversaire : ce qui vient de lui arriver (l'armure brisee par la machoire). */
        void explain(Player victim, int ticks) { explainTo(victim, ticks); }

        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (!isTitan(p)) { Msg.actionBar(p, "<red>Les pouvoirs des titans ne s'utilisent que sous forme de Titan."); return false; }
            if (!owns(p, titan)) { Msg.actionBar(p, "<red>Tu n'as pas ce titan."); return false; }
            boolean done = switch (titan) {
                case "bestial" -> TitansPrimordiaux.bestial(p);
                case "machoire" -> TitansPrimordiaux.machoire(p, st, this);
                case "marteau" -> TitansPrimordiaux.pieux(p);
                default -> false;
            };
            // La carte du pouvoir en haut a gauche, un instant.
            if (done) showFor(p, 40);
            return done;
        }
    }

    /** La Forge du Marteau d'Armes : il choisit l'arme qu'il fait jaillir du sol. */
    static final class Forge extends ActiveAbility {
        Forge() {
            super("eren_t_forge", "Forge du Marteau d'Armes", "Avec le Titan Marteau d'Armes seulement. Le Titan forge l'arme de son choix : un marteau (12 degats, repousse fort, 4 coups), "
                    + "une lance (8 degats, frappe a 5 blocs au clic droit, 5 coups) ou une arbalete (un seul carreau de 4 coeurs). Une seule arme a la fois.", Material.NETHERITE_INGOT, 30);
        }
        @Override public boolean hasItem() { return false; }
        @Override public boolean showInBar(Player p, CfPlayer cf, AbilityState st) { return isTitan(p) && owns(p, "marteau"); }

        /** Le clic ouvre le choix ; le temps de chargement ne part que quand l'arme est forgee. */
        @Override public boolean activate(Player p, CfPlayer cf, AbilityState st) {
            if (!isTitan(p)) { Msg.actionBar(p, "<red>Les pouvoirs des titans ne s'utilisent que sous forme de Titan."); return false; }
            if (!owns(p, "marteau")) { Msg.actionBar(p, "<red>Tu n'as pas ce titan."); return false; }
            if (hasTitanWeapon(p)) { Msg.actionBar(p, "<red>Forge : sers-toi d'abord de l'arme que tu as deja."); return false; }
            com.kiokouwhite.crossfight.util.ChoiceMenu.open(p, "Forge du Marteau d'Armes", List.of(
                    option(p, cf, st, Material.MACE, "Marteau de guerre", "hammer", "12 degats, repousse fort.", "Se brise au bout de 4 coups."),
                    option(p, cf, st, Material.TRIDENT, "Lance", "spear", "8 degats. Clic droit : frappe a 5 blocs.", "Se brise au bout de 5 coups."),
                    option(p, cf, st, Material.CROSSBOW, "Arbalete", "crossbow", "Clic droit : un carreau de 4 coeurs.", "Un seul tir.")));
            return false;
        }

        private com.kiokouwhite.crossfight.util.ChoiceMenu.Option option(Player p, CfPlayer cf, AbilityState st, Material icon, String name, String kind, String... lore) {
            return new com.kiokouwhite.crossfight.util.ChoiceMenu.Option(icon, name, List.of(lore), () -> {
                if (!p.isOnline() || p.isDead() || !isTitan(p) || !owns(p, "marteau") || hasTitanWeapon(p) || st.onCooldown()) return;
                st.startCooldown((int) Math.ceil(cooldownSeconds() * cf.cooldownFactor()));
                TitansPrimordiaux.marteau(p, kind);
                com.kiokouwhite.crossfight.util.Sounds.ability(p, "eren_t_marteau");
                showFor(p, 40);
            });
        }
    }

    static void setWeapon(ItemStack it, String kind, int uses) {
        var meta = it.getItemMeta();
        meta.getPersistentDataContainer().set(TITAN_WEAPON, PersistentDataType.STRING, kind);
        meta.getPersistentDataContainer().set(USES, PersistentDataType.INTEGER, uses);
        it.setItemMeta(meta);
    }
    static String weaponKind(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(TITAN_WEAPON, PersistentDataType.STRING);
    }
    static boolean hasTitanWeapon(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (weaponKind(it) != null) return true;
        return false;
    }
    /** Un coup de plus sur une arme du Marteau d'Armes ; la brise quand elle a servi. */
    static void useWeapon(Player p, ItemStack it) {
        var meta = it.getItemMeta();
        int uses = meta.getPersistentDataContainer().getOrDefault(USES, PersistentDataType.INTEGER, 1) - 1;
        if (uses <= 0) {
            p.getInventory().remove(it);
            p.getInventory().setItemInMainHand(null);
            if (SNK.reworked()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 1, 0), "ability.eren_marteau_brise");
            else p.getWorld().playSound(p.getLocation(), Sound.ITEM_SHIELD_BREAK, 1f, 0.8f);
            p.getWorld().spawnParticle(Particle.ITEM, p.getLocation().add(0, 1, 0), 15, 0.3, 0.3, 0.3, 0.1, it.clone());
            Msg.actionBar(p, "<red>L'arme du Marteau d'Armes se brise.");
            return;
        }
        meta.getPersistentDataContainer().set(USES, PersistentDataType.INTEGER, uses);
        it.setItemMeta(meta);
    }

    // ----------------------------------------------------------------- ultime

    /** Forme de Titan, jusqu'a la mort. La Rage devient des coeurs de Titan, les titans voles leurs pouvoirs. */
    static final class TitanAssaillant extends UltimateAbility {
        TitanAssaillant() {
            super("eren_ult", "Titan Assaillant", "Eren se transforme en Titan jusqu'a sa mort : Force I, Speed I, et il regenere 15 % des degats qu'il inflige. "
                    + "La Rage qui lui reste devient des coeurs en plus (1 de Rage = 0,2 coeur) et chaque titan pris y ajoute son pouvoir. "
                    + "Il ne peut plus manger de Pommes Dorees, ni utiliser son equipement, Se mordre la main ou Determination. "
                    + "A la mort du Titan, Eren en sort sans perdre de vie, la Rage a zero.", Material.ROTTEN_FLESH);
        }

        @Override public boolean cast(Player p, CfPlayer cf, AbilityState st) {
            if (st.get("titan", false)) return false;
            if (!metamorphose(p, cf, st)) transform(p, cf, st);
            return true;
        }

        /** La transformation d'un coup (sans le modele articule dans le pack) : l'eclair, et le Titan est la. */
        static void transform(Player p, CfPlayer cf, AbilityState st) {
            becomeTitan(p, cf, st);
            lightning(p);
            if (!SNK.reworked()) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 0.6f);
            Msg.send(p, TITAN_MESSAGE);
        }

        static final String TITAN_MESSAGE = "<dark_red><bold>Tu es le Titan Assaillant.</bold> <gray>Plus de Pommes Dorees, d'equipement ni de Rage, jusqu'a la mort du Titan.";

        /** L'eclair de la transformation : la foudre, son tonnerre, un eclat dore et la vapeur qui jaillit. */
        static void lightning(Player p) {
            World w = p.getWorld();
            Location at = p.getLocation();
            w.strikeLightningEffect(at);
            if (!SNK.reworked()) w.playSound(at, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.8f);
            w.spawnParticle(Particle.CLOUD, at.clone().add(0, 1.5, 0), 120, 1.5, 1.5, 1.5, 0.1);
            w.spawnParticle(Particle.FLASH, at.clone().add(0, 1.5, 0), 1, 0, 0, 0, 0, Color.fromRGB(255, 240, 200));
        }

        // La transformation, en ticks depuis le lancement : la morsure, l'eclair, puis les os, les muscles et la peau.
        static final int BITE = 9, BOLT = 14, BONES = 21, FLESH = 39, SKIN = 57, DONE = 74;
        /** L'ordre dans lequel le Titan se forme : la colonne et les cotes d'abord, puis le crane, les bras, les jambes. */
        static final String[][] GROWTH = {{"body"}, {"head"}, {"arm_r", "arm_l"}, {"leg_r", "leg_l"}};
        static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(255, 196, 40), 1.6f),
                BONE_DUST = new Particle.DustOptions(Color.fromRGB(236, 230, 208), 1.5f),
                FLESH_DUST = new Particle.DustOptions(Color.fromRGB(170, 36, 32), 1.6f);

        /**
         * La transformation, comme dans l'anime : Eren se mord la main, l'eclair dore tombe, et le Titan se forme
         * petit a petit dans la vapeur (le squelette os par os, puis les muscles a vif, puis la peau du Titan
         * Assaillant) avant de rugir. Eren ne bouge pas et ne craint rien pendant ces trois secondes et demie.
         * Rend false si le pack n'a pas les modeles articules : la transformation se fait alors d'un coup.
         */
        static boolean metamorphose(Player p, CfPlayer cf, AbilityState st) {
            if (!Puppet.available("eren_squelette")) return false;
            Puppet bite = Puppet.show(p, "eren", null, "debout");
            if (bite == null) return false;
            // Des maintenant il n'est plus question de relancer l'ultime ni de se servir de l'equipement.
            st.set("titan", true);
            Bukkit.getScheduler().runTask(SNK.plugin(), () -> cf.setUltimateLocked(true));
            Effects.root(p, DONE);
            Effects.invincible(p, DONE * 50L + 300);
            bite.pose("eren_morsure", 5);
            World w = p.getWorld();
            final boolean reworked = SNK.reworked();
            new BukkitRunnable() {
                int t = 0;
                Puppet titan;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || p.isDead() || !st.get("titan", false)) { cancel(); return; }
                    Location at = p.getLocation();
                    if (t == BITE) {
                        // La morsure : le sang gicle de sa main.
                        Location hand = Puppet.of(p) == bite ? bite.hand() : at.clone().add(0, 1.5, 0);
                        w.spawnParticle(Particle.BLOCK, hand, 14, 0.08, 0.08, 0.08, 0.05, Material.REDSTONE_BLOCK.createBlockData());
                        w.spawnParticle(Particle.DUST, hand, 8, 0.1, 0.1, 0.1, 0, new Particle.DustOptions(Color.fromRGB(150, 10, 10), 1.0f));
                        if (!reworked) {
                            w.playSound(at, Sound.ENTITY_GENERIC_EAT, 1f, 0.6f);
                            w.playSound(at, Sound.ENTITY_PLAYER_HURT, 0.8f, 0.8f);
                        }
                    }
                    if (t > BITE && t < BOLT) {
                        // L'etincelle doree qui annonce l'eclair, autour de sa main.
                        Location hand = Puppet.of(p) == bite ? bite.hand() : at.clone().add(0, 1.5, 0);
                        w.spawnParticle(Particle.ELECTRIC_SPARK, hand, 6, 0.25, 0.25, 0.25, 0.12);
                        w.spawnParticle(Particle.DUST, hand, 4, 0.2, 0.2, 0.2, 0, GOLD);
                    }
                    if (t == BOLT) {
                        // L'eclair : Eren devient le Titan (taille, bonus, objets, skin), encore invisible dans la vapeur.
                        becomeTitan(p, cf, st);
                        lightning(p);
                        for (int i = 0; i < 36; i++) {
                            Vector d = new Vector(Math.random() - 0.5, Math.random() * 0.9, Math.random() - 0.5).normalize().multiply(1.2 + Math.random() * 2.6);
                            w.spawnParticle(Particle.DUST, at.clone().add(0, 1.2, 0).add(d), 1, 0, 0, 0, 0, GOLD);
                        }
                        w.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1.8, 0), 90, 1.6, 2.0, 1.6, 0.4);
                        w.spawnParticle(Particle.EXPLOSION, at.clone().add(0, 1.5, 0), 3, 0.8, 0.8, 0.8, 0);
                        w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at.clone().add(0, 1.0, 0), 18, 1.6, 1.0, 1.6, 0.04);
                        if (!reworked) w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.6f);
                        // Le Titan qui se forme, a sa taille (deux fois celle d'Eren, ou deux fois et demie) : aucune partie visible pour l'instant.
                        titan = Puppet.show(p, "eren_squelette", null, "eren_titan_naissance", size(p));
                        if (titan != null) { titan.look(null, null); titan.endAfter(DONE - BOLT, 5); }
                    }
                    if (t > BOLT && t < DONE && t % 2 == 0) {
                        // La vapeur qui l'entoure pendant qu'il se forme.
                        w.spawnParticle(Particle.CLOUD, at.clone().add(0, 2.0, 0), 5, 1.3, 1.9, 1.3, 0.02);
                        if (t % 6 == 0 && !reworked) w.playSound(at, Sound.BLOCK_FIRE_EXTINGUISH, 0.5f, 0.6f);
                    }
                    boolean shown = titan != null && Puppet.of(p) == titan;
                    for (int i = 0; i < GROWTH.length; i++) {
                        if (t == BONES + i * 4) {
                            // Les os sortent de la vapeur, un a un.
                            for (String part : GROWTH[i]) {
                                if (shown) titan.look(part, "eren_squelette");
                                Location c = shown ? titan.center(part) : at.clone().add(0, 2, 0);
                                w.spawnParticle(Particle.DUST, c, 12, 0.35, 0.5, 0.35, 0, BONE_DUST);
                                w.spawnParticle(Particle.CLOUD, c, 6, 0.3, 0.4, 0.3, 0.03);
                            }
                            if (!reworked) {
                                w.playSound(at, Sound.BLOCK_BONE_BLOCK_PLACE, 1f, 0.55f + i * 0.08f);
                                w.playSound(at, Sound.ENTITY_SKELETON_HURT, 0.6f, 0.5f);
                            }
                        }
                        if (t == FLESH + i * 4) {
                            // Les muscles poussent sur les os.
                            for (String part : GROWTH[i]) {
                                if (shown) titan.look(part, "eren_muscles");
                                Location c = shown ? titan.center(part) : at.clone().add(0, 2, 0);
                                w.spawnParticle(Particle.DUST, c, 14, 0.35, 0.5, 0.35, 0, FLESH_DUST);
                                w.spawnParticle(Particle.BLOCK, c, 8, 0.3, 0.45, 0.3, 0.02, Material.NETHER_WART_BLOCK.createBlockData());
                            }
                            if (!reworked) {
                                w.playSound(at, Sound.BLOCK_HONEY_BLOCK_BREAK, 1f, 0.5f);
                                w.playSound(at, Sound.ENTITY_SLIME_SQUISH, 0.7f, 0.5f);
                            }
                        }
                    }
                    if (t == SKIN) {
                        // La peau se referme d'un coup, dans un dernier jet de vapeur ; il se redresse et rugit.
                        if (shown) {
                            if (Puppet.available("eren_titan")) titan.look(null, "eren_titan");
                            titan.pose("eren_titan_rugit", 5);
                        }
                        w.spawnParticle(Particle.CLOUD, at.clone().add(0, 2.0, 0), 90, 1.4, 1.9, 1.4, 0.12);
                        if (!reworked) {
                            w.playSound(at, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 0.6f);
                            w.playSound(at, Sound.ENTITY_RAVAGER_ROAR, 1f, 0.6f);
                        }
                    }
                    if (t > SKIN + 3 && t < DONE - 4 && t % 3 == 0) {
                        // Le rugissement : des ondes qui partent de sa bouche.
                        Location mouth = shown ? titan.center("head") : at.clone().add(0, 3.3, 0);
                        w.spawnParticle(Particle.SONIC_BOOM, mouth, 1, 0, 0, 0, 0);
                    }
                    if (t >= DONE) {
                        Msg.send(p, TITAN_MESSAGE);
                        cancel();
                    }
                }
            }.runTaskTimer(SNK.plugin(), 1L, 1L);
            return true;
        }

        /** Eren devient le Titan : la Rage changee en coeurs, la taille, les bonus, les pouvoirs des titans voles, et le skin du Titan Assaillant. */
        static void becomeTitan(Player p, CfPlayer cf, AbilityState st) {
            // La Rage qui lui reste devient des coeurs de Titan ; la jauge se vide et quitte l'ecran.
            AbilityState rs = rageState(p);
            double rage = rs == null ? 0 : Math.min(rs.gauge(), rageMax(p));
            Determination.stop(p, null);
            if (rs != null) rs.setGauge(0);
            st.set("titan", true);
            st.set("crystalUsed", false);
            Bukkit.getScheduler().runTask(SNK.plugin(), () -> cf.setUltimateLocked(true));
            Boosts.set(p, "eren_titan", new Boosts.Boost(1, 1, 0, 0));
            double bonus = ErenMath.titanHealth(rage);
            var mh = p.getAttribute(Attribute.MAX_HEALTH);
            if (mh != null) {
                mh.removeModifier(TITAN_HEALTH);
                if (bonus > 0) mh.addTransientModifier(new org.bukkit.attribute.AttributeModifier(TITAN_HEALTH, bonus, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
                if (!p.isDead()) p.setHealth(Math.min(mh.getValue(), p.getHealth() + bonus));
            }
            if (bonus > 0) Msg.send(p, "<red>Ta Rage (" + (int) rage + ") devient <white>" + String.valueOf(Math.round(bonus * 5) / 10.0).replace('.', ',') + " coeurs</white> de Titan.");
            AbilityState ts = titansState(p);
            if (ts != null) { ts.set("platesUntil", 0L); ts.set("platesArmed", p.getHealth() >= ErenMath.PLATES_BREAK * 2.0); }
            Boosts.remove(p, "eren_cuirasse");
            applyPassives(p);
            giveTitanItems(p);
            if (Skins.has("eren_titan")) Skins.wear(p, "eren_titan");
            World w = p.getWorld();
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (!p.isOnline() || !st.get("titan", false)) { cancel(); return; }
                    w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 2.0, 0), 2, 0.5, 0.8, 0.5, 0.01);
                    w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, p.getLocation().add(0, 2.5, 0), 1, 0.3, 0.3, 0.3, 0.005);
                    if (t % 12 == 0) {
                        if (SNK.reworked()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 3, 0), "ability.eren_titan_souffle");
                        else w.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_AMBIENT, 0.4f, 0.7f);
                    }
                }
            }.runTaskTimer(SNK.plugin(), 10L, 10L);
        }

        /** La taille du Titan, et celle que lui donne le Titan Colossal. */
        static final double TITAN_SCALE = 2.0, COLOSSAL_SCALE = 2.5;

        /**
         * Les passifs des titans voles, poses sur le Titan : la taille et la Force du Colossal, la vitesse du Charrette,
         * les plaques du Cuirasse. Rappele quand il vole un titan alors qu'il est deja Titan.
         */
        static void applyPassives(Player p) {
            if (!isTitan(p)) return;
            boolean colossal = owns(p, "colossal");
            var scale = p.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(colossal ? COLOSSAL_SCALE : TITAN_SCALE);
            var step = p.getAttribute(Attribute.STEP_HEIGHT);
            if (step != null) step.setBaseValue(colossal ? 1.35 : 1.1);
            SNK.boostIf(p, "eren_colossal", colossal, new Boosts.Boost(1, 0, 0, 0));
            SNK.boostIf(p, "eren_charrette", owns(p, "charrette"), new Boosts.Boost(0, 1, 0, 0));
            if (owns(p, "cuirasse") && Boosts.get(p, "eren_cuirasse") == null) {
                Boosts.set(p, "eren_cuirasse", new Boosts.Boost(0, 0, 2, 0));
                plates(p, false);
            }
        }

        /** Les capacites d'humain qu'Eren n'a plus en Titan : leurs objets quittent la barre. */
        static final java.util.Set<String> HUMAN_ITEMS = java.util.Set.of("snk_odm", "eren_morsure", "eren_determination");

        /**
         * Sous forme de Titan : l'equipement, Se mordre la main et Determination laissent la place a un item par
         * pouvoir actif vole (barre d'abord, puis inventaire) : Bestial, Machoire, et les Pieux et la Forge du Marteau d'Armes.
         */
        static void giveTitanItems(Player p) {
            CfPlayer cf = SNK.plugin().players().get(p);
            if (cf.character() == null) return;
            var inv = p.getInventory();
            var key = com.kiokouwhite.crossfight.ability.AbilityEngine.ABILITY_KEY;
            java.util.Set<String> present = new java.util.HashSet<>();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                String id = Items.tag(it, key);
                if (id == null) continue;
                if (HUMAN_ITEMS.contains(id)) inv.setItem(i, null);
                else present.add(id);
            }
            List<String> wanted = new ArrayList<>();
            for (String titan : TITAN_IDS) {
                if (!owns(p, titan) || PASSIVE_TITANS.contains(titan)) continue;
                wanted.add("eren_t_" + titan);
                if (titan.equals("marteau")) wanted.add("eren_t_forge");
            }
            for (String id : wanted) {
                if (present.contains(id)) continue;
                Ability a = cf.character().ability(id);
                if (a == null) continue;
                ItemStack item = a.createItem();
                int slot = -1;
                for (int i = 1; i <= 7 && slot < 0; i++) if (inv.getItem(i) == null) slot = i;
                for (int i = 9; i < 36 && slot < 0; i++) if (inv.getItem(i) == null) slot = i;
                if (slot >= 0) inv.setItem(slot, item); else inv.addItem(item);
            }
        }

        static void removeTitanItems(Player p) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                String id = Items.tag(it, com.kiokouwhite.crossfight.ability.AbilityEngine.ABILITY_KEY);
                if ((id != null && id.startsWith("eren_t_")) || weaponKind(it) != null) inv.setItem(i, null);
            }
        }

        /** Les plaques du Titan Cuirasse volent en eclats. */
        static void shatterPlates(Player p) {
            List<BlockDisplay> old = PLATES.get(p.getUniqueId());
            float size = size(p);
            if (old != null) for (BlockDisplay d : old) if (d.isValid())
                d.getWorld().spawnParticle(Particle.BLOCK, d.getLocation().add(0, 0.9 * size, 0), 12, 0.3 * size, 0.4 * size, 0.3 * size, 0.05, Material.BONE_BLOCK.createBlockData());
            removePlates(p);
            fallback(p.getLocation(), "eren_t_cuirasse_brise", Sound.ITEM_SHIELD_BREAK, 1f, 0.6f);
        }

        /** Une plaque de la cuirasse dans le repere du corps (a l'echelle d'un joueur) : son centre au sol, son pied, sa largeur, sa hauteur, son epaisseur. */
        private record Plate(float x, float y, float z, float w, float h, float d) {}
        /** Resistance : la cuirasse couvre le torse (poitrine, dos, les deux epaules). */
        private static final Plate[] ON_TORSO = {
                new Plate(0, 0.80f, 0.16f, 0.56f, 0.60f, 0.10f), new Plate(0, 0.80f, -0.16f, 0.56f, 0.60f, 0.10f),
                new Plate(-0.36f, 1.22f, 0, 0.30f, 0.22f, 0.34f), new Plate(0.36f, 1.22f, 0, 0.30f, 0.22f, 0.34f)};
        /** Speed : elle descend sur les jambes (les deux tibias, les deux cuisses). */
        private static final Plate[] ON_LEGS = {
                new Plate(-0.13f, 0.05f, 0.14f, 0.24f, 0.36f, 0.08f), new Plate(0.13f, 0.05f, 0.14f, 0.24f, 0.36f, 0.08f),
                new Plate(-0.13f, 0.42f, 0.14f, 0.24f, 0.32f, 0.08f), new Plate(0.13f, 0.42f, 0.14f, 0.24f, 0.32f, 0.08f)};
        private static final java.util.Map<UUID, List<BlockDisplay>> PLATES = new java.util.HashMap<>();
        /** Ticks que mettent les plaques a glisser du torse aux jambes (ou l'inverse). */
        static final int PLATES_MOVE = 10;

        private static Transformation plateShape(Plate pl, float size, float grown) {
            return new Transformation(new Vector3f(pl.x() - pl.w() / 2 * grown, pl.y(), pl.z() - pl.d() / 2 * grown).mul(size), new Quaternionf(),
                    new Vector3f(pl.w(), pl.h(), pl.d()).mul(size * grown), new Quaternionf());
        }

        /**
         * Les plaques du Titan Cuirasse, sur le torse (Resistance) ou sur les jambes (Speed). Elles suivent le Titan
         * tant qu'il l'est ; quand il intervertit, elles glissent d'un endroit a l'autre. Lui-meme ne les voit pas.
         */
        static void plates(Player p, boolean speed) {
            Plate[] layout = speed ? ON_LEGS : ON_TORSO;
            World w = p.getWorld();
            float size = (float) (p.getAttribute(Attribute.SCALE) == null ? 1 : p.getAttribute(Attribute.SCALE).getValue());
            List<BlockDisplay> have = PLATES.get(p.getUniqueId());
            if (have != null && have.stream().allMatch(BlockDisplay::isValid)) {
                // Le transfert : chaque plaque glisse jusqu'a sa nouvelle place, dans un bruit de metal.
                for (int k = 0; k < have.size(); k++) {
                    BlockDisplay d = have.get(k);
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(PLATES_MOVE);
                    d.setTransformation(plateShape(layout[k], size, 1f));
                }
                if (!SNK.reworked()) {
                    w.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 0.7f);
                    w.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.6f, 1.3f);
                }
                new BukkitRunnable() {
                    int t = 0;
                    @Override public void run() {
                        if (++t > PLATES_MOVE || !p.isOnline()) { cancel(); if (p.isOnline() && !SNK.reworked()) w.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 0.8f); return; }
                        // Des eclats le long du corps, qui suivent les plaques : ils montent ou descendent avec elles.
                        double f = t / (double) PLATES_MOVE, y = (speed ? 1.1 - 0.8 * f : 0.3 + 0.8 * f) * size;
                        w.spawnParticle(Particle.ENCHANTED_HIT, p.getLocation().add(0, y, 0), 6, 0.25 * size, 0.05, 0.25 * size, 0.02);
                    }
                }.runTaskTimer(SNK.plugin(), 0L, 1L);
                return;
            }
            removePlates(p);
            Player self = com.kiokouwhite.crossfight.util.MannequinPlayer.isProxy(p) ? null : p;
            List<BlockDisplay> made = new ArrayList<>();
            for (Plate pl : layout) {
                BlockDisplay d = w.spawn(plateAt(p), BlockDisplay.class, disp -> {
                    disp.setBlock(Material.BONE_BLOCK.createBlockData());
                    disp.setTransformation(plateShape(pl, size, 0.05f));
                    disp.setTeleportDuration(1);
                    disp.setPersistent(false);
                });
                if (self != null) self.hideEntity(SNK.plugin(), d);
                made.add(d);
                // Elles poussent sur lui en quelques ticks.
                Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                    if (!d.isValid()) return;
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(6);
                    d.setTransformation(plateShape(pl, size, 1f));
                }, 2L);
            }
            PLATES.put(p.getUniqueId(), made);
            if (!SNK.reworked()) w.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 0.7f);
            new BukkitRunnable() {
                @Override public void run() {
                    if (PLATES.get(p.getUniqueId()) != made) { cancel(); return; }
                    if (!p.isOnline() || p.isDead() || !isTitan(p) || !owns(p, "cuirasse")) { removePlates(p); cancel(); return; }
                    Location at = plateAt(p);
                    for (BlockDisplay d : made) if (d.isValid()) d.teleport(at);
                }
            }.runTaskTimer(SNK.plugin(), 1L, 1L);
        }

        /** Ou se tiennent les plaques : aux pieds du Titan, tournees comme son corps (leur place sur lui est dans leur forme). */
        private static Location plateAt(Player p) {
            Location at = p.getLocation();
            at.setYaw(p.getBodyYaw());
            at.setPitch(0);
            return at;
        }

        static void removePlates(Player p) {
            List<BlockDisplay> old = PLATES.remove(p.getUniqueId());
            if (old != null) for (BlockDisplay d : old) if (d.isValid()) d.remove();
        }

        static void revert(Player p, CfPlayer cf, AbilityState st) {
            st.set("titan", false);
            Puppet forming = Puppet.of(p);
            if (forming != null) forming.remove();
            // Ceux qu'il portait sur son dos descendent.
            for (Entity rider : new ArrayList<>(p.getPassengers())) if (rider instanceof Player) p.removePassenger(rider);
            if (Skins.has("eren_titan") && p.isOnline()) Skins.apply(p, cf.character() != null && "eren".equals(cf.character().id()) ? cf.character() : null);
            removeTitanItems(p);
            cf.setUltimateLocked(false);
            Boosts.remove(p, "eren_titan");
            Boosts.remove(p, "eren_colossal");
            Boosts.remove(p, "eren_charrette");
            Boosts.remove(p, "eren_cuirasse");
            removePlates(p);
            var mh = p.getAttribute(Attribute.MAX_HEALTH);
            if (mh != null) {
                mh.removeModifier(TITAN_HEALTH);
                if (!p.isDead() && p.getHealth() > mh.getValue()) p.setHealth(mh.getValue());
            }
            AbilityState rs = rageState(p);
            if (rs != null) rs.setGauge(0);
            var scale = p.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(1.0);
            var step = p.getAttribute(Attribute.STEP_HEIGHT);
            if (step != null) step.setBaseValue(0.6);
        }

        /** Vol de vie : 15% des degats infliges. */
        @Override public void onDealDamage(Player attacker, LivingEntity victim, EntityDamageByEntityEvent e, AbilityState st) {
            if (!st.get("titan", false)) return;
            double heal = e.getFinalDamage() * 0.15;
            if (heal > 0) Bukkit.getScheduler().runTask(SNK.plugin(), () -> { if (attacker.isOnline() && !attacker.isDead()) Effects.heal(attacker, heal); });
        }

        /**
         * A la mort du Titan : Eren sort de la nuque sans perdre de vie, la ou le Titan est tombe.
         * Retour a la normale, et l'explosion de chaleur du Colossal si Eren l'a vole.
         */
        @Override public boolean onDeath(Player p, CfPlayer cf, AbilityState st) {
            if (!st.get("titan", false)) return false;
            Location at = p.getLocation().clone();
            boolean colossal = owns(p, "colossal");
            revert(p, cf, st);
            World w = at.getWorld();
            w.spawnParticle(Particle.CLOUD, at.clone().add(0, 1.5, 0), 150, 1.5, 1.5, 1.5, 0.1);
            if (SNK.reworked()) com.kiokouwhite.crossfight.util.Sounds.at(at.clone().add(0, 1, 0), "ability.eren_titan_mort", 2f);
            else w.playSound(at, Sound.ENTITY_ENDER_DRAGON_DEATH, 0.5f, 1.6f);
            SNK.plugin().game().broadcastNear(p, "<dark_red>Le Titan d'Eren s'effondre : <gray>Eren en sort, sans perdre de vie.");
            if (colossal) { blast(p, at); heatZone(p, at); }
            // Deux ticks plus tard : apres la reapparition vanilla declenchee par DeathListener.
            Bukkit.getScheduler().runTaskLater(SNK.plugin(), () -> {
                if (!p.isOnline()) return;
                if (SNK.plugin().game().isTest()) { p.teleport(at); p.setGameMode(org.bukkit.GameMode.SURVIVAL); }
                else SNK.plugin().lives().respawnAt(p, at);
                SNK.invincible(p, 3000L);
                Msg.send(p, "<green>Tu sors de ton Titan : aucune vie perdue.");
            }, 3L);
            return true;
        }

        @Override public void onUnequip(Player p, CfPlayer cf) {
            AbilityState st = SNK.plugin().abilities().state(p, this);
            if (st.get("titan", false)) revert(p, cf, st);
        }

        /** L'explosion de chaleur du Colossal, a la mort du Titan : 3 coeurs et une forte projection a 7 blocs. */
        static void blast(Player eren, Location c) {
            World w = c.getWorld();
            w.spawnParticle(Particle.EXPLOSION_EMITTER, c.clone().add(0, 1.5, 0), 2, 1.0, 0.5, 1.0, 0);
            w.spawnParticle(Particle.FLAME, c.clone().add(0, 1, 0), 160, 0.6, 0.6, 0.6, 0.35);
            w.spawnParticle(Particle.CLOUD, c.clone().add(0, 1, 0), 200, 1.0, 1.0, 1.0, 0.4);
            if (!SNK.reworked()) w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.5f);
            for (LivingEntity enemy : Effects.within(c, 7, le -> Effects.isEnemy(eren, le))) {
                Effects.damage(enemy, 6.0, eren);
                Bukkit.getScheduler().runTask(SNK.plugin(), () -> { if (enemy.isValid() && !enemy.isDead()) Effects.knockbackFrom(enemy, c, 8); });
            }
        }

        /** Puis la zone reste brulante : 7 blocs pendant 5 s, un demi-coeur par seconde et le feu. */
        static void heatZone(Player eren, Location c) {
            World w = c.getWorld();
            final boolean reworked = SNK.reworked();
            if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(c, "ability.eren_chaleur", 1.5f);
            new BukkitRunnable() {
                int t = 0;
                @Override public void run() {
                    t++;
                    if (t > 5) { cancel(); return; }
                    w.spawnParticle(Particle.CLOUD, c.clone().add(0, 1, 0), 120, 3.5, 1.5, 3.5, 0.03);
                    w.spawnParticle(Particle.FLAME, c.clone().add(0, 0.5, 0), 40, 3.5, 0.5, 3.5, 0.01);
                    if (!reworked) w.playSound(c, Sound.BLOCK_FIRE_EXTINGUISH, 1f, 0.5f);
                    for (LivingEntity enemy : Effects.within(c, 7, le -> Effects.isEnemy(eren, le))) {
                        Effects.damage(enemy, 1.0, eren);
                        enemy.setFireTicks(40);
                    }
                }
            }.runTaskTimer(SNK.plugin(), 20L, 20L);
        }
    }

    // ---------------------------------------------------------------- events

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        if (!isTitan(e.getPlayer())) return;
        Material m = e.getItem().getType();
        if (m == Material.GOLDEN_APPLE || m == Material.ENCHANTED_GOLDEN_APPLE) {
            e.setCancelled(true);
            Msg.actionBar(e.getPlayer(), "<red>Un Titan ne mange pas de Pommes Dorees.");
        }
    }

    /** Le joueur touche : un joueur, ou le joueur pilote d'un mannequin en troisieme personne. */
    private static Player hurt(Entity e) {
        return e instanceof Player p ? p : com.kiokouwhite.crossfight.util.MannequinPlayer.of(e);
    }

    /** Le Cristal du Titan Feminin : le coup qui devait tuer le Titan l'enferme dans un cristal, une fois par transformation. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethal(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity body) || !SNK.plugin().game().isRunning()) return;
        EntityDamageEvent.DamageCause cause = e.getCause();
        if (cause == EntityDamageEvent.DamageCause.VOID || cause == EntityDamageEvent.DamageCause.KILL || cause == EntityDamageEvent.DamageCause.SUICIDE) return;
        Player p = hurt(body);
        if (p == null || !isTitan(p) || !owns(p, "feminin") || e.getFinalDamage() < body.getHealth()) return;
        CfPlayer cf = SNK.plugin().players().get(p);
        AbilityState ult = SNK.plugin().abilities().state(p, cf.character().ability("eren_ult"));
        if (ult.get("crystalUsed", false)) return;
        ult.set("crystalUsed", true);
        e.setCancelled(true);
        TitansPrimordiaux.crystal(p);
    }

    /** Les coeurs qu'Eren perd remplissent sa Rage ; ceux que perd son Titan peuvent briser les plaques du Cuirasse. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity body) || !SNK.plugin().game().isRunning()) return;
        Player p = hurt(body);
        if (!isEren(p)) return;
        if (isTitan(p)) {
            if (owns(p, "cuirasse")) Bukkit.getScheduler().runTask(SNK.plugin(), () -> { if (p.isOnline()) TitanPassive.checkPlates(p); });
            return;
        }
        double lost = Math.min(e.getFinalDamage(), body.getHealth());
        // (le rappel de douleur d'un sacrifice, 0,01 point, ne compte pas : Se mordre la main ajoute sa Rage elle-meme)
        if (lost < 0.05) return;
        addRage(p, ErenMath.rageFor(lost, titansOf(p).size()));
    }

    /** La Determination se coupe des que sa vie est pleine, sans attendre la seconde suivante. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRegain(org.bukkit.event.entity.EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof LivingEntity body)) return;
        Player p = hurt(body);
        if (!isEren(p)) return;
        AbilityState rs = rageState(p);
        if (rs == null || !rs.isEnabled()) return;
        Bukkit.getScheduler().runTask(SNK.plugin(), () -> {
            if (p.isOnline() && !p.isDead() && Determination.full(p)) Determination.stop(p, "<gray>Determination : vie pleine, elle se coupe.");
        });
    }

    /** Titan Charrette : un coequipier grimpe sur son dos d'un clic droit (deux au plus) ; s'accroupir le fait descendre. */
    @EventHandler(ignoreCancelled = true)
    public void onMount(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof Player eren)) return;
        Player rider = e.getPlayer();
        if (rider == eren || !SNK.plugin().game().isRunning() || !isTitan(eren) || !owns(eren, "charrette")) return;
        if (!SNK.plugin().teams().sameTeam(rider, eren) || rider.isInsideVehicle() || rider.isSneaking()) return;
        if (SNK.plugin().downs() != null && SNK.plugin().downs().isDown(rider)) return;
        int riders = 0;
        for (Entity pass : eren.getPassengers()) if (pass instanceof Player) riders++;
        if (riders >= 2) { Msg.actionBar(rider, "<red>Le dos du Titan est deja pris."); return; }
        e.setCancelled(true);
        if (!eren.addPassenger(rider)) return;
        Msg.actionBar(rider, "<green>Tu grimpes sur le Titan de " + eren.getName() + ". <gray>Accroupis-toi pour descendre.");
        Msg.actionBar(eren, "<green>" + rider.getName() + " grimpe sur ton dos.");
        fallback(eren.getLocation(), "eren_t_charrette", Sound.ENTITY_HORSE_SADDLE, 1f, 0.8f);
    }

    /** Armes du Marteau d'Armes : l'arbalete tire au clic droit, la lance frappe a 5 blocs. */
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack it = e.getItem();
        String kind = weaponKind(it);
        if (kind == null) return;
        Player p = e.getPlayer();
        if (kind.equals("crossbow")) {
            e.setCancelled(true);
            if (!SNK.plugin().game().isRunning()) return;
            boolean reworked = SNK.reworked();
            Arrow a = Bullets.shoot(p, p.getEyeLocation().getDirection(), 3.0, 0.5, Material.RED_CONCRETE, Color.fromRGB(200, 40, 40), !reworked);
            a.getPersistentDataContainer().set(BOLT, PersistentDataType.BYTE, (byte) 1);
            if (reworked) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 1.4, 0), "ability.eren_marteau_arbalete");
            else p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, 1f, 1f);
            useWeapon(p, it);
        } else if (kind.equals("spear")) {
            e.setCancelled(true);
            if (!SNK.plugin().game().isRunning()) return;
            if (p.hasCooldown(Material.TRIDENT)) return;
            p.setCooldown(Material.TRIDENT, 10);
            World w = p.getWorld();
            Location eye = p.getEyeLocation();
            Vector dir = eye.getDirection();
            LivingEntity hit = null;
            for (double d = 0.5; d <= 5 && hit == null; d += 0.5) {
                Location l = eye.clone().add(dir.clone().multiply(d));
                w.spawnParticle(Particle.CRIT, l, 1, 0.05, 0.05, 0.05, 0);
                if (!l.getBlock().isPassable()) break;
                for (LivingEntity enemy : Effects.enemiesWithin(p, l, 1.0)) { hit = enemy; break; }
            }
            if (SNK.reworked()) com.kiokouwhite.crossfight.util.Sounds.at(p.getLocation().add(0, 1.4, 0), "ability.eren_marteau_lance");
            else w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.3f);
            if (hit != null) {
                Effects.damage(hit, 8.0, p);
                w.spawnParticle(Particle.SWEEP_ATTACK, hit.getLocation().add(0, 1, 0), 1);
                useWeapon(p, it);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMeleeHit(EntityDamageByEntityEvent e) {
        Player p = com.kiokouwhite.crossfight.listener.DamageListener.meleeAttackerOf(e.getDamager());
        if (p == null || !(e.getEntity() instanceof LivingEntity)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        ItemStack it = p.getInventory().getItemInMainHand();
        String kind = weaponKind(it);
        if (kind == null || kind.equals("crossbow")) return;
        // Le marteau de guerre repousse fort.
        if (kind.equals("hammer") && e.getEntity() instanceof LivingEntity hit) {
            Location from = p.getLocation();
            Bukkit.getScheduler().runTask(SNK.plugin(), () -> { if (hit.isValid() && !hit.isDead()) Effects.knockbackFrom(hit, from, 6); });
        }
        useWeapon(p, it);
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Arrow a) || !(a.getShooter() instanceof Player p)) return;
        if (a.getPersistentDataContainer().has(BOLT)) {
            if (e.getHitEntity() instanceof LivingEntity target && Effects.isEnemy(p, target)) Effects.damage(target, 8.0, p);
        }
    }
}
