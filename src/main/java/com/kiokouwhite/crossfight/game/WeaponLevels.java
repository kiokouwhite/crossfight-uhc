package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.ability.Ability;
import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.ability.AbilityType;
import com.kiokouwhite.crossfight.character.fireemblem.Marth;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Mannequins;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Weapons;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Les niveaux des armes des personnages (regle niveaux-armes ; les valeurs : tools/armes_niveaux.txt).
 *
 * L'arme de chaque joueur va du niveau 1 au niveau MAX (5), PER_LEVEL (100) points d'experience par niveau. Elle gagne
 * 10 points tous les 10 coeurs qu'elle inflige, et 10 points a chaque capacite active lancee pendant un combat contre
 * un joueur (un coup donne ou recu depuis moins de COMBAT secondes). Elle part de 6 degats au niveau 1 et atteint au
 * niveau MAX la valeur de TOP, par gains egaux ; les arcs gagnent un niveau de Puissance par niveau. L'arme garde son
 * niveau quand son porteur perd une vie.
 *
 * Cas a part : Corrin (les formes de sa Yato ajoutent leurs degats au niveau : Corrin.yatoBonus), Kura (son couteau gagne 0,5 par kill, sans niveaux : Kura.refreshKnife), Kishi (ses cones s'ajoutent au
 * niveau : Kishi.refreshBlade), les armes passageres des capacites (Weapons.special, a valeur fixe). Les armes de
 * Valorant et d'Armed Blue Gunvolt n'ont pas encore de niveaux.
 */
public final class WeaponLevels implements Listener {

    public static final int MAX = 5, PER_LEVEL = 100;
    private static final long COMBAT = 15_000L;
    private static final NamespacedKey AURA = new NamespacedKey("crossfight", "aura_type");
    private static final Pattern DMG = Pattern.compile("\\d+(\\.\\d+)? dmg");

    /** Par personnage (ou par epee d'Aura, par forme) : les degats de l'arme au niveau MAX. */
    private static final Map<String, Double> TOP = new HashMap<>();
    static {
        Object[] t = {"marth", 11.0, "marth_sainte", 12.0, "corrin", 10.0, "byleth", 11.5, "takumi_temp", 10.0,
                "ruby", 13.25, "yang", 14.0, "weiss", 12.0, "blake", 11.75, "blake_couperet", 13.0,
                "eren", 12.0, "mikasa", 13.5, "livai", 13.5, "armin", 10.0,
                "aura_soin", 11.0, "aura_immunite", 11.5, "aura_laser", 13.5, "aura_chaleur", 13.0, "aura_glue", 12.5,
                "kishi", 13.25, "taka", 12.0,
                "hiro", 13.0, "pinkou", 10.5, "aida", 11.5, "crystal", 13.0,
                "netsu", 12.75, "kaze", 13.75, "hannah", 13.5, "eirika", 13.25,
                "yuki", 15.5, "drifter", 14.25, "shoja", 13.75};
        for (int i = 0; i < t.length; i += 2) TOP.put((String) t[i], (Double) t[i + 1]);
    }

    private final CrossfightPlugin plugin;
    private final Map<UUID, Double> xp = new HashMap<>();
    private final Map<UUID, Long> combat = new HashMap<>(), simulated = new HashMap<>();

    public WeaponLevels(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (on()) for (Player p : Bukkit.getOnlinePlayers()) refresh(p); }, 60L, 10L);
    }

    private boolean on() { return plugin.game().rules().on("niveaux-armes"); }

    /** Une nouvelle partie : toutes les armes repartent du niveau 1. */
    public void reset() { xp.clear(); combat.clear(); simulated.clear(); simulatedPoints.clear(); }

    /** La simulation d'Anna donne au plus SIMULATED points par periode : 20 minutes (10 quand le lieu est renforce, 40 affaibli). */
    public static final int SIMULATED = 100;
    private final Map<UUID, Double> simulatedPoints = new HashMap<>();

    private long simulationDelay() {
        int mood = plugin.placeEvents().mood("simulation");
        return (mood > 0 ? 10 : mood < 0 ? 40 : 20) * 60_000L;
    }

    /** La periode de ce joueur est finie (ou le mode test) : son compte repart de zero. */
    private void simulationTurn(Player p) {
        Long at = simulated.get(p.getUniqueId());
        if (at != null && (plugin.game().isTest() ? simulatedPoints.getOrDefault(p.getUniqueId(), 0.0) >= SIMULATED : System.currentTimeMillis() - at >= simulationDelay())) {
            simulated.remove(p.getUniqueId());
            simulatedPoints.remove(p.getUniqueId());
        }
    }

    /** Les points que ce joueur a gagnes dans la simulation pendant sa periode en cours. */
    public int simulationPoints(Player p) {
        simulationTurn(p);
        return (int) Math.floor(simulatedPoints.getOrDefault(p.getUniqueId(), 0.0));
    }

    /** Combien de temps ce joueur doit encore attendre avant de regagner des points dans la simulation (0 : il peut). */
    public long simulationWait(Player p) {
        simulationTurn(p);
        Long at = simulated.get(p.getUniqueId());
        if (at == null || simulatedPoints.getOrDefault(p.getUniqueId(), 0.0) < SIMULATED) return 0;
        return Math.max(0, at + simulationDelay() - System.currentTimeMillis());
    }

    /**
     * De l'experience gagnee dans la simulation d'Anna : au plus SIMULATED points par periode de 20 minutes, qui
     * commence au premier point gagne. Rend ce qui a ete gagne.
     */
    public double simulated(Player p, double points) {
        if (!on() || level(p) >= max(p)) return 0;
        simulationTurn(p);
        double got = Math.max(0, Math.min(points, SIMULATED - simulatedPoints.getOrDefault(p.getUniqueId(), 0.0)));
        if (got <= 0) return 0;
        simulated.putIfAbsent(p.getUniqueId(), System.currentTimeMillis());
        simulatedPoints.merge(p.getUniqueId(), got, Double::sum);
        add(p, got);
        return got;
    }

    /** Le niveau le plus haut de l'arme de ce joueur : MAX, sauf a VALORANT (2 niveaux par palier de sa categorie). */
    public int max(Player p) {
        CfPlayer cf = plugin.players().get(p);
        if (cf != null && cf.character() != null && cf.character().licence() != null && "valorant".equals(cf.character().licence().id()))
            return com.kiokouwhite.crossfight.character.valorant.Melee.maxLevel(p);
        return MAX;
    }

    public int level(Player p) {
        // La Triforce de la Force donne un niveau de plus a l'arme de son porteur, tant qu'il la porte.
        return Math.min(max(p), 1 + (int) (xp.getOrDefault(p.getUniqueId(), 0.0) / PER_LEVEL) + plugin.triforce().weaponBonus(p));
    }

    /** Les points gagnes dans le niveau en cours. */
    public int progress(Player p) {
        return level(p) >= max(p) ? PER_LEVEL : (int) (xp.getOrDefault(p.getUniqueId(), 0.0) % PER_LEVEL);
    }

    /** Les degats, au niveau de ce joueur, d'une arme qui vaut top au niveau MAX (6 au niveau 1). */
    public double damage(Player p, double top) {
        if (!on()) return Weapons.IRON;
        return Weapons.IRON + (top - Weapons.IRON) * (level(p) - 1) / (MAX - 1);
    }

    public void add(Player p, double points) {
        if (!on() || points <= 0) return;
        int before = level(p);
        xp.merge(p.getUniqueId(), points, Double::sum);
        int now = level(p);
        if (now > before) {
            Msg.send(p, "<gold>Ton arme passe au <bold>niveau " + now + "</bold>" + (now >= max(p) ? " <yellow>(le maximum)." : "."));
            p.playSound(p, Sound.BLOCK_ANVIL_USE, 0.8f, 1.3f);
            p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
            refresh(p);
        }
    }

    /** Pour les essais : fixe le niveau de l'arme. */
    public void setLevel(Player p, int level) {
        xp.put(p.getUniqueId(), (double) (Math.max(1, Math.min(max(p), level)) - 1) * PER_LEVEL);
        refresh(p);
    }

    /** La valeur au niveau MAX de cette arme pour ce joueur, ou null si elle n'a pas de niveaux. */
    private Double top(Player p, String character, String tag, ItemStack it) {
        if ("takumi_temp".equals(tag)) return TOP.get("takumi_temp");
        String aura = Items.tag(it, AURA);
        if (aura != null) return TOP.get("aura_" + aura);
        if (character == null || "kura".equals(character) || "kishi".equals(character)) return null;
        if ("marth".equals(character) && Marth.isHoly(p)) return TOP.get("marth_sainte");
        if ("blake".equals(character) && it.getType() == Material.NETHERITE_SWORD) return TOP.get("blake_couperet");
        return TOP.get(character);
    }

    /** Met les armes de ce joueur a leur niveau : leurs degats (ou leur Puissance), et la ligne "Niveau" de leur fiche. */
    public void refresh(Player p) {
        CfPlayer cf = plugin.players().get(p);
        if (cf == null || cf.character() == null) return;
        String id = cf.character().id();
        int level = level(p);
        // « Niveau 2/5 (30/100) ». Pendant un combat, la fiche garde ses points d'avant : la reecrire a chaque coup ferait
        // sauter l'arme dans la main. Elle se met a jour trois secondes apres le dernier coup.
        String line = "Niveau " + level + "/" + max(p) + (level >= max(p) ? "" : " (" + progress(p) + "/" + PER_LEVEL + ")");
        Long hit = combat.get(p.getUniqueId());
        boolean lazy = hit != null && System.currentTimeMillis() - hit < 3000;
        ItemStack[] items = p.getInventory().getContents();
        for (int i = 0; i < items.length; i++) {
            ItemStack it = items[i];
            String tag = it == null ? null : Items.tag(it, AbilityEngine.WEAPON_KEY);
            if (tag == null || Weapons.isFixed(it)) continue;
            boolean changed = false;
            if (it.getType() == Material.BOW && ("takumi".equals(id) || "hano".equals(id))) {
                // Un niveau de Puissance par niveau d'arme : Takumi de I a V, Hano de l'arc nu a IV.
                int power = "takumi".equals(id) ? level : level - 1;
                if (it.getEnchantmentLevel(Enchantment.POWER) != power) { Weapons.setPower(it, power); changed = true; }
            } else {
                Double top = top(p, id, tag, it);
                // La lame de Kishi a un niveau, mais ses degats sont poses par Kishi.refreshBlade (les cones s'y ajoutent).
                if (top == null && !"kishi".equals(id)) continue;
                if (Weapons.damageOf(it) < 2) continue;
                double want = top == null ? Weapons.damageOf(it) : damage(p, top);
                // La Yato de Corrin : ce que sa forme ajoute (sa voie, ses eliminations) vient en plus de son niveau.
                if ("corrin".equals(tag)) want += com.kiokouwhite.crossfight.character.fireemblem.Corrin.yatoBonus(p);
                if (Math.abs(Weapons.damageOf(it) - want) > 1e-6) { Weapons.setDamage(it, want); changed = true; }
            }
            if (label(it, line, lazy) || changed) p.getInventory().setItem(i, it);
        }
    }

    /** La fiche de l'arme dit ses degats et son niveau. Vrai si elle a change. */
    private static boolean label(ItemStack it, String line, boolean lazy) {
        ItemMeta meta = it.getItemMeta();
        String sameLevel = line.split(" \\(")[0];
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        var plain = PlainTextComponentSerializer.plainText();
        String shown = String.valueOf(Weapons.damageOf(it)).replaceAll("\\.0$", "");
        boolean has = false, changed = false;
        for (int i = 0; i < lore.size(); i++) {
            String s = plain.serialize(lore.get(i));
            if (s.startsWith("Niveau ")) {
                if (s.equals(line) || (lazy && s.split(" \\(")[0].equals(sameLevel))) has = true; else { lore.remove(i--); changed = true; }
            } else if (Weapons.damageOf(it) >= 2 && DMG.matcher(s).find() && !s.contains(shown + " dmg")) {
                lore.set(i, lore.get(i).replaceText(TextReplacementConfig.builder().match(DMG).replacement(shown + " dmg").once().build()));
                changed = true;
            }
        }
        if (!has) { lore.add(Msg.mm("<!italic><gold>" + line)); changed = true; }
        if (changed) { meta.lore(lore); it.setItemMeta(meta); }
        return changed;
    }

    /** Une capacite active vient d'etre lancee : 10 points si son porteur est en combat contre un joueur. */
    public void onAbility(Player p, Ability a) {
        if (a.type() == AbilityType.PASSIVE || a.type() == AbilityType.ULTIMATE) return;
        Long at = combat.get(p.getUniqueId());
        if (at != null && System.currentTimeMillis() - at < COMBAT) add(p, 10);
    }

    private boolean fights(Entity e) {
        // En mode test, un mannequin tient lieu de joueur adverse.
        return e instanceof Player || (plugin.game().isTest() && Mannequins.isMannequin(e));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!on() || !(e.getEntity() instanceof LivingEntity victim)) return;
        Player p = e.getDamager() instanceof Player pl ? pl
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sh ? sh : null;
        if (p == null || p == victim) {
            // Un coup recu d'un joueur met aussi en combat.
            return;
        }
        if (!fights(victim)) return;
        long now = System.currentTimeMillis();
        combat.put(p.getUniqueId(), now);
        if (victim instanceof Player v) combat.put(v.getUniqueId(), now);
        CfPlayer cf = plugin.players().get(p);
        if (cf == null || cf.character() == null) return;
        boolean melee = e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK && AbilityEngine.isWeaponItem(p.getInventory().getItemInMainHand());
        boolean arrow = e.getDamager() instanceof Projectile && ("takumi".equals(cf.character().id()) || "hano".equals(cf.character().id()));
        // 10 points tous les 10 coeurs : un demi-point par point de degats.
        if (melee || arrow) add(p, e.getFinalDamage() * 0.5);
    }
}
