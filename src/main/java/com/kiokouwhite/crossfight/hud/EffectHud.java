package com.kiokouwhite.crossfight.hud;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.ClientSlots;
import com.kiokouwhite.crossfight.util.Effects;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ce que le joueur voit en plus sur son ecran : un son quand il recoit un nouveau bonus ou malus
 * (hud.effets: false le coupe), et l'orbe de son ultime en bas a droite.
 *
 * L'orbe est le "camera_overlay" d'un objet porte, que le jeu dessine en plein ecran (comme la vue a travers
 * une citrouille). Le joueur, et lui seul, voit un objet invisible dans sa case de bottes : ses vraies bottes
 * ne bougent pas et protegent toujours. Rien en mode creatif ou spectateur (le client y ecrit lui-meme son
 * inventaire).
 */
public final class EffectHud implements Listener {

    static final int HEAD = 5, CHEST = 6, LEGS = 7, FEET = 8, OFFHAND = 45;

    private final CrossfightPlugin plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private int tick;

    private static final class State {
        Set<String> bonus = Set.of(), malus = Set.of();
        String ultImage, passiveImage, influence0, influence1, active2;
        boolean offhandShown;
        boolean shown;
        final Map<String, Long> lastSound = new HashMap<>();
    }

    public EffectHud(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::update, 20L, 1L);
        for (Player p : Bukkit.getOnlinePlayers()) ClientSlots.relay(p);
    }

    private boolean enabled() { return plugin.getConfig().getBoolean("hud.effets", true); }

    private void update() {
        tick++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            try { updateOne(p); }
            catch (Exception ex) { if (!warned) { warned = true; plugin.getLogger().warning("HUD de " + p.getName() + " : " + ex); } }
        }
    }

    private boolean warned;

    private void updateOne(Player p) {
        {
            State st = states.computeIfAbsent(p.getUniqueId(), k -> new State());
            // Rien pendant le choix du personnage : l'ecran est aux cartes.
            boolean active = enabled() && plugin.game().isRunning() && !p.isDead() && !plugin.selection().isViewing(p)
                    && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
            Set<String> bonus = active ? bonuses(p) : Set.of();
            Set<String> malus = active ? maluses(p) : Set.of();
            // Un son pour chaque effet qui vient d'apparaitre (pas plus d'une fois toutes les 2 s par effet).
            long now = System.currentTimeMillis();
            boolean newBonus = false, newMalus = false;
            for (String b : bonus) if (!st.bonus.contains(b) && now - st.lastSound.getOrDefault(b, 0L) > 2000) { newBonus = true; st.lastSound.put(b, now); }
            for (String m : malus) if (!st.malus.contains(m) && now - st.lastSound.getOrDefault(m, 0L) > 2000) { newMalus = true; st.lastSound.put(m, now); }
            if (newBonus) {
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.7f, 1.7f);
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.5f);
            }
            if (newMalus) {
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.PLAYERS, 0.8f, 1.3f);
                p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_HURT, SoundCategory.PLAYERS, 0.35f, 1.6f);
            }
            st.bonus = bonus;
            st.malus = malus;
            st.ultImage = active ? ultimate(p) : null;
            boolean pack = active && com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(p);
            st.passiveImage = pack ? PassiveHud.image(p) : null;
            // Fige dans le temps : il ne voit plus rien, un ecran gris a la place de ses passifs (blind).
            if (pack && blinded(p)) st.passiveImage = "overlay_ult/temps/arret";
            List<String> inf = pack ? InfluenceHud.images(p) : List.of();
            st.influence0 = inf.size() > 0 ? inf.get(0) : null;
            // Quatre images au plus (les cases d'armure) : la carte d'un actif a gauche passe avant la seconde ligne de droite.
            String self = pack ? InfluenceHud.selfImage(p) : null;
            st.influence1 = self != null ? self : inf.size() > 1 ? inf.get(1) : null;
            // Une cinquieme image, portee par la main gauche quand elle est vide : le second actif en cours.
            st.active2 = pack && self != null && p.getInventory().getItemInOffHand().getType().isAir() ? InfluenceHud.selfImage2(p) : null;
            // Le voile de la Nuee de Papillons (veil) : sous les autres images, donc dans la case des bottes quand l'orbe
            // n'y est pas (custom HUD 2), sinon dans la main gauche si elle est vide et libre.
            String veil = pack ? veilImage(p) : null;
            if (veil != null) {
                // Un ecran entier (voile, ecran craque, espace froid) prend la premiere case libre : les bottes sans
                // l'orbe (custom HUD 2), la main gauche vide et sans petite carte, puis une case de carte inoccupee.
                // Toutes prises : il passe avant la petite carte du second actif (un dash des Ailes Ephemeres ne doit
                // pas eteindre le voile de la Nuee), et l'ecran craque avant l'orbe si la main gauche tient un objet.
                boolean must = veil.startsWith("overlay_ult/craque/") || veil.startsWith("overlay_ult/faille/"), freeHand = p.getInventory().getItemInOffHand().getType().isAir();
                if (st.ultImage == null) st.ultImage = veil;
                else if (freeHand && st.active2 == null) st.active2 = veil;
                else if (st.influence0 == null) st.influence0 = veil;
                else if (st.influence1 == null) st.influence1 = veil;
                else if (st.passiveImage == null) st.passiveImage = veil;
                else if (freeHand) st.active2 = veil;
                else if (must) st.ultImage = veil;
            }
            if (st.active2 == null && st.offhandShown) {
                st.offhandShown = false;
                ClientSlots.pin(p, new int[]{OFFHAND}, new ItemStack[]{null});
                ClientSlots.show(p, OFFHAND, p.getInventory().getItemInOffHand());
            }
            if (st.ultImage == null && st.passiveImage == null && st.influence0 == null && st.influence1 == null) {
                // Plus d'image : les cases ne sont plus tenues, le vrai contenu repasse.
                ClientSlots.unpinAll(p);
                if (st.shown) { st.shown = false; p.updateInventory(); }
                return;
            }
            // Renvoye a chaque tick : un clic dans l'inventaire ou une mise a jour du serveur efface l'objet.
            send(p, st);
        }
    }

    private void send(Player p, State st) {
        // Les cases qui portent une image sont tenues (util/ClientSlots) : un renvoi de la vraie armure par le serveur
        // (clic droit refuse, inventaire renvoye a la fin d'une animation...) ne les efface plus entre deux ticks.
        ClientSlots.pin(p, new int[]{HEAD, CHEST, LEGS, FEET, OFFHAND}, new ItemStack[]{
                st.passiveImage == null ? null : overlayItem(EquipmentSlot.HEAD, st.passiveImage, p.getInventory().getHelmet()),
                st.influence0 == null ? null : overlayItem(EquipmentSlot.CHEST, st.influence0, p.getInventory().getChestplate()),
                st.influence1 == null ? null : overlayItem(EquipmentSlot.LEGS, st.influence1, p.getInventory().getLeggings()),
                st.ultImage == null ? null : overlayItem(EquipmentSlot.FEET, st.ultImage, p.getInventory().getBoots()),
                st.active2 == null ? null : overlayItem(EquipmentSlot.OFF_HAND, st.active2)});
        st.shown = ClientSlots.show(p, new int[]{HEAD, CHEST, LEGS, FEET}, new ItemStack[]{
                st.passiveImage == null ? p.getInventory().getHelmet() : overlayItem(EquipmentSlot.HEAD, st.passiveImage, p.getInventory().getHelmet()),
                st.influence0 == null ? p.getInventory().getChestplate() : overlayItem(EquipmentSlot.CHEST, st.influence0, p.getInventory().getChestplate()),
                st.influence1 == null ? p.getInventory().getLeggings() : overlayItem(EquipmentSlot.LEGS, st.influence1, p.getInventory().getLeggings()),
                st.ultImage == null ? p.getInventory().getBoots() : overlayItem(EquipmentSlot.FEET, st.ultImage, p.getInventory().getBoots())});
        if (st.active2 != null && st.shown) {
            ClientSlots.show(p, OFFHAND, overlayItem(EquipmentSlot.OFF_HAND, st.active2));
            st.offhandShown = true;
        }
    }

    /** Ce que le joueur doit voir dans sa case de casque (5 : ses passifs) ou de bottes (8 : l'orbe de l'ultime), ou null (sa vraie piece). */
    public ItemStack shownIn(Player p, int slot) {
        State st = states.get(p.getUniqueId());
        if (st == null) return null;
        if (slot == FEET && st.ultImage != null) return overlayItem(EquipmentSlot.FEET, st.ultImage, p.getInventory().getBoots());
        if (slot == HEAD && st.passiveImage != null) return overlayItem(EquipmentSlot.HEAD, st.passiveImage, p.getInventory().getHelmet());
        if (slot == CHEST && st.influence0 != null) return overlayItem(EquipmentSlot.CHEST, st.influence0, p.getInventory().getChestplate());
        if (slot == LEGS && st.influence1 != null) return overlayItem(EquipmentSlot.LEGS, st.influence1, p.getInventory().getLeggings());
        if (slot == OFFHAND && st.active2 != null) return overlayItem(EquipmentSlot.OFF_HAND, st.active2);
        return null;
    }

    /**
     * L'orbe de l'ultime, en bas a droite de l'ecran (avec le pack d'interface : tools/build_ultime_franuka.py) : il se
     * remplit par vingtiemes avec la charge ; plein, il brille (deux images qui alternent). Porte par la case des bottes.
     * Null sans le pack, ou si le joueur n'a pas de personnage.
     */
    private String ultimate(Player p) {
        // Le custom HUD 2 a son anneau d'ultime et son orbe : pas de second orbe dans le coin.
        if (!showsUltimate(p) || plugin.customHud().mode(p) == 2) return null;
        CfPlayer cf = plugin.players().get(p);
        if (cf == null || cf.character() == null) return null;
        // L'avancement de l'arme (les kills de la Yato) : un petit badge sur la carte de l'arme, porte par l'image de l'orbe.
        String variant = cf.character().hudOrbVariant(p);
        String folder = !variant.isEmpty() && com.kiokouwhite.crossfight.util.Sounds.has("overlay." + variant) ? "overlay_ult/" + variant + "/" : "overlay_ult/";
        if (cf.isUltimateReady()) return folder + "ult_pret_" + (tick / 10 % 2);
        return String.format(folder + "ult_%02d", Math.max(0, Math.min(19, (int) (cf.ultimateCharge() / 5))));
    }

    /** Vrai si ce joueur a l'orbe de l'ultime a l'ecran (le pack d'interface charge, hud.ultime) : la charge n'a alors plus a etre ecrite ailleurs. */
    public boolean showsUltimate(Player p) {
        if (plugin.customHud() != null && plugin.customHud().mode(p) == 2) return true;
        return plugin.getConfig().getBoolean("hud.ultime", true) && com.kiokouwhite.crossfight.util.Sounds.has("overlay.ultime") && com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(p);
    }

    /** Les joueurs dont la vue est coupee (figes dans le temps), et jusqu'a quand. */
    private static final Map<UUID, Long> BLIND = new HashMap<>();

    /**
     * Coupe la vue d'un joueur pendant {@code ticks} : un ecran gris opaque en plein ecran (l'image "overlay.temps" du
     * pack complet). Rend false si le joueur ne peut pas la voir (pas de pack) : a l'appelant de l'aveugler autrement.
     */
    public static boolean blind(Player p, int ticks) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("overlay.temps") || !com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(p)) return false;
        BLIND.merge(p.getUniqueId(), System.currentTimeMillis() + ticks * 50L, Math::max);
        return true;
    }

    private static boolean blinded(Player p) {
        Long until = BLIND.get(p.getUniqueId());
        if (until == null) return false;
        if (until > System.currentTimeMillis()) return true;
        BLIND.remove(p.getUniqueId());
        return false;
    }

    /** Les joueurs qui regardent le monde a travers le voile de la Nuee de Papillons, et jusqu'a quand. */
    /** Le voile de chaque joueur : {pose a, jusqu'a, retire a (0 : pas encore)}, en millisecondes. */
    private static final Map<UUID, long[]> VEIL = new HashMap<>();
    /** Une image du voile dure tant (2 ticks) ; son apparition et sa disparition en comptent huit chacune. */
    private static final long VEIL_FRAME = 100L;
    private static final int VEIL_TURN = 36, VEIL_FADE = 8;

    /**
     * Pose le voile de la Nuee de Papillons sur l'ecran d'un joueur pendant {@code ticks} (0 : le retire) : des lignes
     * de balayage, une teinte froide et des papillons qui battent des ailes, douze images de plein ecran qui tournent
     * ("overlay.nuee" du pack complet, tools/build_voile_nuee.py). L'ecran s'allume (entree_0..7) et s'eteint
     * (sortie_0..7), qu'il soit retire ou arrive a son terme. Sans le pack, rien.
     */
    public static void veil(Player p, int ticks) {
        long now = System.currentTimeMillis();
        if (ticks > 0) { VEIL.put(p.getUniqueId(), new long[]{now, now + ticks * 50L, 0}); return; }
        long[] v = VEIL.get(p.getUniqueId());
        if (v != null && v[2] == 0) v[2] = now;
    }

    /** L'ecran craque de chaque joueur : {pose a, jusqu'a, retire a (0 : pas encore)}, en millisecondes. */
    private static final Map<UUID, long[]> CRACK = new HashMap<>();
    private static final int CRACK_IN = 4, CRACK_OUT = 3;

    /**
     * Fend l'ecran d'un joueur pendant {@code ticks} (0 : le referme) : le clone de Netsu vient de mourir, et l'ecran
     * du voile a travers lequel elle regardait se brise ("overlay.craque" du pack complet,
     * tools/build_craque_netsu.py) : entree_0..3, puis plein, puis sortie_0..2. La consigne du clic droit et les
     * secondes sont sur la carte de la capacite, en haut a gauche. Sans le pack, rien.
     */
    public static void crack(Player p, int ticks) {
        long now = System.currentTimeMillis();
        if (ticks > 0) {
            if (com.kiokouwhite.crossfight.util.Sounds.has("overlay.craque")) CRACK.put(p.getUniqueId(), new long[]{now, now + ticks * 50L, 0});
            return;
        }
        long[] c = CRACK.get(p.getUniqueId());
        if (c != null && c[2] == 0) c[2] = now;
    }

    private static String crackImage(Player p) {
        long[] c = CRACK.get(p.getUniqueId());
        if (c == null) return null;
        long now = System.currentTimeMillis();
        if (c[2] == 0 && now >= c[1]) c[2] = now;
        if (c[2] > 0) {
            long f = (now - c[2]) / VEIL_FRAME;
            if (f >= CRACK_OUT) { CRACK.remove(p.getUniqueId()); return null; }
            return "overlay_ult/craque/sortie_" + f;
        }
        long f = (now - c[0]) / VEIL_FRAME;
        if (f < CRACK_IN) return "overlay_ult/craque/entree_" + f;
        return "overlay_ult/craque/plein";
    }

    /** L'ecran des Ailes Ephemeres : quand le dash de chaque joueur est parti (millisecondes). */
    private static final Map<UUID, Long> RUSH = new HashMap<>();
    private static final int RUSH_FRAMES = 6;

    /**
     * L'espace qui se tord et file sur l'ecran d'un joueur, le temps d'un dash : six images de plein ecran, deux ticks
     * chacune ("overlay.ailes" du pack complet, tools/build_vitesse_ailes.py), a la place du voile s'il est la.
     */
    public static void rush(Player p) {
        if (com.kiokouwhite.crossfight.util.Sounds.has("overlay.ailes")) RUSH.put(p.getUniqueId(), System.currentTimeMillis());
    }

    /** L'image du voile a montrer a ce joueur maintenant, ou null. */
    /** Vision Trigonometrique : {debut, dernier rappel} pour chaque joueur pris dans l'espace calcule de Netsu. */
    private static final Map<UUID, long[]> COLD = new HashMap<>();
    private static final int COLD_FADE = 4;

    /**
     * Le monde devient noir et froid sur l'ecran de ce joueur ("overlay.vision" du pack complet,
     * tools/build_vision_netsu.py). A rappeler tant qu'il est dans l'espace : sans rappel pendant 0,4 seconde,
     * l'ecran s'eclaircit (sortie_0..3) et revient a la normale.
     */
    public static void cold(Player p) { cold(p, false); }

    /**
     * {@code white} : l'espace est encore en train de s'etirer, l'ecran est blanc ("overlay.vision_blanc") ; au premier
     * rappel sans lui, il bascule au noir en quatre images. Sans ces images dans le pack, l'ecran est noir d'emblee.
     */
    public static void cold(Player p, boolean white) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("overlay.vision")) return;
        white &= com.kiokouwhite.crossfight.util.Sounds.has("overlay.vision_blanc");
        long now = System.currentTimeMillis();
        long[] c = COLD.get(p.getUniqueId());
        // {debut, dernier rappel, debut du noir (0 : encore blanc), 1 si l'entree a ete blanche}
        if (c == null || now - c[1] > 400 + COLD_FADE * VEIL_FRAME) COLD.put(p.getUniqueId(), c = new long[]{now, now, white ? 0 : now, white ? 1 : 0});
        else c[1] = now;
        if (!white && c[2] == 0) c[2] = now;
    }

    private static String coldImage(Player p) {
        long[] c = COLD.get(p.getUniqueId());
        if (c == null) return null;
        long now = System.currentTimeMillis();
        if (now - c[1] > 400) {
            int f = (int) ((now - c[1] - 400) / VEIL_FRAME);
            if (f >= COLD_FADE) { COLD.remove(p.getUniqueId()); return null; }
            return "overlay_ult/vision/sortie_" + f;
        }
        if (c[3] == 1) {
            if (c[2] == 0) { int f = (int) ((now - c[0]) / VEIL_FRAME); return f < COLD_FADE ? "overlay_ult/vision_blanc/entree_" + f : "overlay_ult/vision_blanc/blanc"; }
            int f = (int) ((now - c[2]) / VEIL_FRAME);
            return f < COLD_FADE ? "overlay_ult/vision_blanc/bascule_" + f : "overlay_ult/vision/froid";
        }
        int f = (int) ((now - c[0]) / VEIL_FRAME);
        return f < COLD_FADE ? "overlay_ult/vision/entree_" + f : "overlay_ult/vision/froid";
    }

    private static String veilImage(Player p) {
        String veil = veilOrRush(p);
        return veil != null ? veil : coldImage(p);
    }

    /** La faille de la reapparition : quand elle a commence a s'ouvrir sur l'ecran de chaque joueur (millisecondes). */
    private static final Map<UUID, Long> RIFT = new HashMap<>();
    private static final int RIFT_FRAMES = 14;

    /**
     * La faille s'ouvre sur l'ecran de Netsu quand elle revient de la Nuee de Papillons : quatorze images de plein ecran,
     * deux ticks chacune ("overlay.faille" du pack complet, tools/build_faille_netsu.py). Sans le pack, rien.
     */
    public static void rift(Player p) {
        if (com.kiokouwhite.crossfight.util.Sounds.has("overlay.faille")) RIFT.put(p.getUniqueId(), System.currentTimeMillis());
    }

    private static String veilOrRush(Player p) {
        Long rift = RIFT.get(p.getUniqueId());
        if (rift != null) {
            long f = (System.currentTimeMillis() - rift) / VEIL_FRAME;
            if (f < RIFT_FRAMES) return "overlay_ult/faille/ouvre_" + f;
            RIFT.remove(p.getUniqueId());
        }
        Long rush = RUSH.get(p.getUniqueId());
        if (rush != null) {
            long f = (System.currentTimeMillis() - rush) / VEIL_FRAME;
            if (f < RUSH_FRAMES) return "overlay_ult/ailes/vitesse_" + f;
            RUSH.remove(p.getUniqueId());
        }
        String crack = crackImage(p);
        if (crack != null) return crack;
        long[] v = VEIL.get(p.getUniqueId());
        if (v == null) return null;
        if (!com.kiokouwhite.crossfight.util.Sounds.has("overlay.nuee")) { VEIL.remove(p.getUniqueId()); return null; }
        long now = System.currentTimeMillis();
        if (v[2] == 0 && now >= v[1]) v[2] = now;
        if (v[2] > 0) {
            long f = (now - v[2]) / VEIL_FRAME;
            if (f >= VEIL_FADE) { VEIL.remove(p.getUniqueId()); return null; }
            return "overlay_ult/nuee/sortie_" + f;
        }
        long f = (now - v[0]) / VEIL_FRAME;
        return f < VEIL_FADE ? "overlay_ult/nuee/entree_" + f : "overlay_ult/nuee/voile_" + (now / VEIL_FRAME % VEIL_TURN);
    }

    private final Map<String, ItemStack> items = new HashMap<>();

    /**
     * L'image portee par une case d'armure. Si le joueur y porte une vraie piece, c'est une copie de cette piece qui
     * porte l'image : dans son inventaire il voit toujours son armure (icone, nom, enchantements), pas une case vide.
     */
    private ItemStack overlayItem(EquipmentSlot slot, String image, ItemStack real) {
        if (real == null || real.getType().isAir()) return overlayItem(slot, image);
        ItemStack it = real.clone();
        Equippable worn = it.getData(DataComponentTypes.EQUIPPABLE);
        it.setData(DataComponentTypes.EQUIPPABLE, (worn == null ? Equippable.equippable(slot) : worn.toBuilder()).cameraOverlay(Key.key("crossfight", image)).build());
        return it;
    }

    private ItemStack overlayItem(EquipmentSlot slot, String image) {
        return items.computeIfAbsent(slot + ":" + image, k -> {
            ItemStack it = ItemStack.of(Material.PAPER);
            it.setData(DataComponentTypes.ITEM_MODEL, Key.key("crossfight", "hidden"));
            it.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(slot).cameraOverlay(Key.key("crossfight", image)).build());
            it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
            return it;
        }).clone();
    }

    // ------------------------------------------------------------ ce que le joueur subit

    private static boolean has(Player p, PotionEffectType type) {
        PotionEffect e = p.getPotionEffect(type);
        // Un effet sans icone est technique (l'invisibilite d'un pantin d'animation...) : on l'ignore,
        // sauf si c'est nous qui avons cache son icone (hud.icones-minecraft).
        return e != null && (e.hasIcon() || HIDDEN.contains(p.getUniqueId() + ":" + type.getKey()));
    }

    Set<String> bonuses(Player p) {
        Set<String> out = new LinkedHashSet<>();
        if (has(p, PotionEffectType.SPEED) || Boosts.totalSpeed(p) > 0) out.add("vitesse");
        if (has(p, PotionEffectType.STRENGTH) || Boosts.totalForce(p) > 0 || Boosts.totalWeapon(p) > 0) out.add("force");
        if (has(p, PotionEffectType.RESISTANCE) || has(p, PotionEffectType.FIRE_RESISTANCE) || Boosts.totalResistance(p) > 0) out.add("resistance");
        if (has(p, PotionEffectType.REGENERATION)) out.add("regeneration");
        if (has(p, PotionEffectType.INVISIBILITY)) out.add("invisibilite");
        if (has(p, PotionEffectType.ABSORPTION)) out.add("absorption");
        if (has(p, PotionEffectType.JUMP_BOOST) || has(p, PotionEffectType.SLOW_FALLING)) out.add("saut");
        return out;
    }

    Set<String> maluses(Player p) {
        Set<String> out = new LinkedHashSet<>();
        if (has(p, PotionEffectType.SLOWNESS) || Boosts.totalSpeed(p) < 0) out.add("lenteur");
        if (has(p, PotionEffectType.WEAKNESS) || has(p, PotionEffectType.MINING_FATIGUE) || Boosts.totalForce(p) < 0 || Boosts.totalResistance(p) < 0) out.add("faiblesse");
        if (has(p, PotionEffectType.POISON) || has(p, PotionEffectType.HUNGER) || has(p, PotionEffectType.NAUSEA)) out.add("poison");
        if (has(p, PotionEffectType.BLINDNESS) || has(p, PotionEffectType.DARKNESS)) out.add("cecite");
        if (has(p, PotionEffectType.WITHER)) out.add("wither");
        if (p.getFireTicks() > 0 && !p.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)) out.add("feu");
        CfPlayer cf = CrossfightPlugin.get().players().get(p);
        if (Effects.isRooted(p) || (cf != null && cf.isSilenced()) || has(p, PotionEffectType.LEVITATION) || p.getFreezeTicks() > 0) out.add("entrave");
        return out;
    }

    /**
     * Les icones d'effet de Minecraft en haut a droite de l'ecran (hud.icones-minecraft) : cachees par defaut.
     * Tout effet recu avec son icone est remis au tick suivant, identique mais sans icone ; il reste liste dans
     * l'inventaire. (Pas dans l'evenement meme : il peut venir du tic des effets, qui parcourt la liste.)
     */
    @EventHandler(ignoreCancelled = true, priority = org.bukkit.event.EventPriority.MONITOR)
    public void onEffect(org.bukkit.event.entity.EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p) || hiding) return;
        PotionEffect fx = e.getNewEffect();
        // Ce qu'une capacite d'un autre joueur fait sur lui (en haut a droite de l'ecran).
        if (fx == null) InfluenceHud.potionGone(p, e.getModifiedType());
        else if (e.getCause() == org.bukkit.event.entity.EntityPotionEffectEvent.Cause.PLUGIN) InfluenceHud.potion(p, fx);
        String key = p.getUniqueId() + ":" + (fx != null ? fx.getType() : e.getModifiedType()).getKey();
        // Un effet sans icone donne par un autre que nous est technique (l'invisibilite d'un pantin...).
        if (fx == null || !fx.hasIcon()) { HIDDEN.remove(key); return; }
        if (plugin.getConfig().getBoolean("hud.icones-minecraft", false)) return;
        Bukkit.getScheduler().runTask(plugin, () -> hideIcon(p, fx.getType()));
    }

    /** Les effets dont nous avons cache l'icone : de vrais bonus ou malus, a compter comme tels. */
    private static final Set<String> HIDDEN = new java.util.HashSet<>();
    private static boolean hiding;

    /** Remet l'effet en cours de ce type sans son icone. */
    private static void hideIcon(Player p, PotionEffectType type) {
        if (!p.isOnline()) return;
        PotionEffect cur = p.getPotionEffect(type);
        if (cur == null || !cur.hasIcon()) return;
        hiding = true;
        try { p.addPotionEffect(new PotionEffect(type, cur.getDuration(), cur.getAmplifier(), cur.isAmbient(), cur.hasParticles(), false)); }
        finally { hiding = false; }
        HIDDEN.add(p.getUniqueId() + ":" + type.getKey());
    }

    /** A l'arrivee, les effets deja portes perdent leur icone aussi. */
    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent e) {
        ClientSlots.relay(e.getPlayer());
        if (plugin.getConfig().getBoolean("hud.icones-minecraft", false)) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> { for (PotionEffect fx : p.getActivePotionEffects()) hideIcon(p, fx.getType()); });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        states.remove(e.getPlayer().getUniqueId());
        ClientSlots.unpinAll(e.getPlayer());
        PassiveHud.forget(e.getPlayer());
        InfluenceHud.forget(e.getPlayer());
    }
}
