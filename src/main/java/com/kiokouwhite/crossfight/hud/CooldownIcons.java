package com.kiokouwhite.crossfight.hud;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.ability.Ability;
import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.PackHost;
import com.kiokouwhite.crossfight.util.Sounds;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les capacites en recharge, sur leur objet : l'icone grisee et le temps restant ecrit dessus, jusqu'a ce qu'elle
 * resserve (pack complet : tools/build_recharge.py, "recharge.icones").
 *
 * L'objet porte deux nombres dans custom_model_data, que la definition d'objet de son icone lit : 1 (l'icone grise),
 * puis le temps : 1 a 99 en bas a droite, 100 + secondes au milieu (le choix du joueur, /cf hud). Pret, l'objet n'a
 * plus ce composant : il redevient celui que {@link Ability#createItem()} fabrique. Seuls les objets dont le modele
 * est une icone du pack sont touches, et les armes liees a une capacite (la Falchion de Marth, la hache de Kaze) :
 * le pack complet donne a leur objet de Minecraft une copie grise, dans les cases seulement, et les memes nombres
 * ("recharge.arme.<objet>", un par sorte d'objet). Sur une arme, seuls ces deux nombres changent : les mots de
 * custom_model_data qui choisissent son modele (falchion...) restent.
 *
 * Le gris vient et s'en va tout de suite (un cinquieme de seconde au plus) ; le temps, lui, est relu par le moteur des
 * capacites a l'instant ou il ecrit la barre d'action ({@link #refresh}) : l'icone et la barre disent le meme nombre.
 *
 * La case de nouveau prete : quand la recharge finit, l'objet joue une animation d'une image par tick (floats[0] = 2,
 * floats[1] = l'image, plus 100 pour la grande taille) : il grossit en gris, un eclat d'etincelles part avec un son
 * ("ui.prete", pour lui seul), il passe au blanc et reprend ses couleurs, puis revient a sa taille. Deux tailles au
 * choix du joueur (/cf hud : x1,25 ou x1,5). Relancee avant la fin, la capacite reprend tout de suite son gris.
 *
 * Le jar et le pack complet vont ensemble : si le pack servi n'a pas ces fichiers (un pack complet plus ancien), rien
 * n'est ecrit sur les objets. Sans cela l'objet tenu en main replongerait a chaque seconde, pour rien.
 */
public final class CooldownIcons implements Listener {

    /** Le pas de la verification, en ticks : une capacite lancee est grisee, une capacite prete retrouve ses couleurs, sans attendre. */
    private static final long PERIOD = 4L;
    /** Sans nouvelles du moteur des capacites depuis tant de passages (joueur mort, partie finie), les temps sont relus ici. */
    private static final int STALE = 8;
    /** Tous les tant de passages, l'inventaire de qui a une capacite en recharge est relu meme si rien n'a change (objet recree). */
    private static final int RECHECK = 5;
    /** Tous les tant de passages, tous les inventaires sont relus : un objet revenu d'ailleurs (curseur, coffre) avec un vieux nombre. */
    private static final int SWEEP = 25;
    /** Le plus grand temps qui s'ecrit sur une icone. */
    public static final int MAX_SECONDS = 99;
    /** Ajoute au temps quand le joueur le veut au milieu de l'icone. */
    private static final int CENTRED = 100;
    /** Le fichier du pack complet qui dit que les icones grises et leurs nombres y sont. */
    private static final String MARKER = "assets/" + Sounds.NS + "/models/item/recharge/base.json";

    /** Le fichier du pack complet qui liste les objets d'arme qu'il sait montrer gris. */
    private static final String WEAPONS = "assets/" + Sounds.NS + "/recharge/armes.txt";
    /** Le fichier du pack complet qui dit que la case de nouveau prete (ses etincelles) y est. */
    private static final String SPARKLES = "assets/" + Sounds.NS + "/models/item/eclat/derriere_0.json";
    /** Dans les nombres poses sur les objets (shown) : une image de l'animation, plutot qu'un temps de recharge. */
    private static final int ANIM = 1000;
    /** Dans les memes nombres : le temps qu'il reste a une capacite en cours (Ability.itemActive), icone en couleurs. */
    private static final int ACTIVE = 2000;
    /** Dans les memes nombres : les charges + 1 d'une capacite qui les montre (Ability.itemCharges), fois ceci. */
    private static final int CHARGES = 10000;
    private static final String CHARGE_MARKER = "assets/" + Sounds.NS + "/models/item/recharge/c_0.json";
    /** Le fichier du pack complet qui dit que ces temps-la y sont. */
    private static final String DURATIONS = "assets/" + Sounds.NS + "/models/item/recharge/db_1.json";
    /** Les images de l'animation (tools/build_recharge.py : MONTEE + ECLAT + DESCENTE), et celle ou l'eclat part avec son son. */
    private static final int FRAMES = 22, BURST = 5;
    /** Ajoute a l'image pour la grande taille (x1,5). */
    private static final int LARGE = 100;

    /** Le pack servi deja regarde, et ce qu'on y a trouve. */
    private static String checkedPack;
    private static boolean packOk = true, packSparkles = true, packDurations = true, packCharges = true;
    /** Les objets d'arme que le pack servi montre gris (null : pas de pack servi par le plugin, on s'en tient au jar). */
    private static java.util.Set<String> servedWeapons;

    private final CrossfightPlugin plugin;
    private BukkitTask task, animTask;
    private int pass;
    /** Faux tant que le pack servi n'a pas les fichiers de ce jar (relu de temps en temps : le pack peut etre remplace). */
    private boolean on = true;
    /** Ce que chaque joueur a sous les yeux : capacite -> nombre pose sur son objet (absente : prete). */
    private final Map<UUID, Map<String, Integer>> shown = new HashMap<>();
    /** Le passage ou le moteur des capacites a relu pour la derniere fois les temps de chaque joueur. */
    private final Map<UUID, Integer> refreshed = new HashMap<>();
    /** Les animations en cours : capacite -> image montree (plus LARGE pour la grande taille). */
    private final Map<UUID, Map<String, Integer>> anims = new HashMap<>();

    public CooldownIcons(CrossfightPlugin plugin) { this.plugin = plugin; }

    /** Vrai quand le pack complet de ce jar a les icones grises et leurs nombres, et que le pack servi les a aussi. */
    public static boolean available() {
        if (!Sounds.has("recharge.icones")) return false;
        if (!PackHost.active()) return true;
        String pack = PackHost.sha1();
        if (!pack.equals(checkedPack)) {
            checkedPack = pack;
            packOk = PackHost.entry(MARKER) != null;
            packSparkles = PackHost.entry(SPARKLES) != null;
            packDurations = PackHost.entry(DURATIONS) != null;
            packCharges = PackHost.entry(CHARGE_MARKER) != null;
            String list = PackHost.entry(WEAPONS);
            java.util.Set<String> weapons = new java.util.HashSet<>();
            if (list != null) for (String line : list.split("\n")) if (!line.isBlank()) weapons.add(line.strip());
            servedWeapons = weapons;
        }
        return packOk;
    }

    /** Vrai quand le pack complet de ce jar, et le pack servi, ont la case de nouveau prete. */
    public static boolean sparkles() {
        if (!available() || !Sounds.has("recharge.eclat")) return false;
        return !PackHost.active() || packSparkles;
    }

    /** Vrai quand le pack complet de ce jar, et le pack servi, savent ecrire le temps qu'il reste a une capacite en cours. */
    private static boolean durations() {
        if (!available() || !Sounds.has("recharge.durees")) return false;
        return !PackHost.active() || packDurations;
    }

    /** Vrai quand le pack complet de ce jar, et le pack servi, savent ecrire les charges d'une capacite sur son icone. */
    private static boolean charges() {
        if (!durations() || !Sounds.has("recharge.charges")) return false;
        return !PackHost.active() || packCharges;
    }

    /** Vrai si le pack complet de ce jar, et le pack servi, montrent gris cet objet de Minecraft quand il est une arme. */
    private static boolean weaponShown(String item) {
        if (!Sounds.has("recharge.arme." + item)) return false;
        if (!PackHost.active()) return true;
        available();
        return servedWeapons != null && servedWeapons.contains(item);
    }

    public void start() {
        if (!Sounds.has("recharge.icones")) return;
        check();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 20L, PERIOD);
    }

    public void stop() {
        if (task != null) task.cancel();
        if (animTask != null) animTask.cancel();
        task = animTask = null;
        // Les objets repartent en couleurs : un nombre ou une image laisse la ne serait plus jamais efface.
        for (Player p : Bukkit.getOnlinePlayers()) if (shown.containsKey(p.getUniqueId()) || anims.containsKey(p.getUniqueId())) apply(p, Map.of());
        shown.clear();
        refreshed.clear();
        anims.clear();
    }

    /** Relit le pack servi ; previent la console quand il n'est pas celui de ce jar. */
    private void check() {
        boolean now = available();
        if (now == on) return;
        on = now;
        if (!on) plugin.getLogger().warning("Icones de recharge desactivees : le pack complet du dossier du plugin n'a pas les icones grises de ce jar. Remplace-le par le pack complet de cette version.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        shown.remove(e.getPlayer().getUniqueId());
        refreshed.remove(e.getPlayer().getUniqueId());
        if (anims.remove(e.getPlayer().getUniqueId()) != null) apply(e.getPlayer(), Map.of());
    }

    // Hors de l'inventaire de son joueur, plus personne ne tient le nombre a jour : l'objet sort en couleurs (une arme ou
    // une icone ne se jette pas, mais tombe a la mort, ou peut finir dans un coffre).

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        anims.remove(e.getPlayer().getUniqueId());
        for (ItemStack it : e.getDrops()) if (it != null && code(it) > 0) set(it, 0);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top instanceof PlayerInventory || top.getType() == InventoryType.CRAFTING) return;
        for (ItemStack it : top.getContents()) if (it != null && code(it) > 0) set(it, 0);
    }

    /**
     * Appele par le moteur des capacites chaque seconde, juste apres la barre d'action de ce joueur : les temps ecrits
     * sur ses icones sont relus au meme instant que ceux de la barre.
     */
    public void refresh(Player p) {
        if (task == null || !on || !p.isOnline()) return;
        refreshed.put(p.getUniqueId(), pass);
        update(p, true, false, false);
    }

    private void tickAll() {
        pass++;
        boolean recheck = pass % RECHECK == 0, sweep = pass % SWEEP == 0;
        if (sweep) check();
        boolean running = plugin.game().isRunning();
        if ((!running || !on) && shown.isEmpty()) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean stale = pass - refreshed.getOrDefault(p.getUniqueId(), -STALE) >= STALE;
            update(p, !running || stale, recheck, sweep);
        }
    }

    /**
     * Met les icones de ce joueur a jour. {@code numbers} faux : entre deux secondes du moteur, seuls les debuts et les
     * fins de recharge comptent, un temps deja ecrit reste tel quel.
     */
    private void update(Player p, boolean numbers, boolean recheck, boolean sweep) {
        UUID id = p.getUniqueId();
        java.util.Set<String> ready = new java.util.HashSet<>();
        Map<String, Integer> want = on && plugin.game().isRunning() ? wanted(p, ready) : null;
        Map<String, Integer> had = shown.getOrDefault(id, Map.of());
        if (want == null) {
            want = new HashMap<>();
            anims.remove(id);
        }
        if (!numbers) {
            for (Map.Entry<String, Integer> e : want.entrySet()) {
                Integer old = had.get(e.getKey());
                // (sauf si le joueur vient de changer la place du temps : au milieu, ou en bas a droite)
                if (old != null && old < ANIM && old / CENTRED == e.getValue() / CENTRED) e.setValue(old);
            }
        }
        // La case de nouveau prete : un temps ecrit, et la capacite est prete, l'animation part. Relancee entre-temps,
        // la capacite reprend son gris.
        Map<String, Integer> playing = anims.get(id);
        if (sparkles()) {
            for (Map.Entry<String, Integer> e : had.entrySet()) {
                if (e.getValue() >= ANIM || !ready.contains(e.getKey()) || (playing != null && playing.containsKey(e.getKey()))) continue;
                if (!holds(p, e.getKey())) continue;
                if (playing == null) anims.put(id, playing = new HashMap<>());
                playing.put(e.getKey(), HudPrefs.readyLarge(p) ? LARGE : 0);
                if (animTask == null) animTask = Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 1L, 1L);
            }
        }
        if (playing != null) {
            playing.keySet().removeIf(want::containsKey);
            for (Map.Entry<String, Integer> e : playing.entrySet()) want.put(e.getKey(), ANIM + e.getValue());
            if (playing.isEmpty()) anims.remove(id);
        }
        // Rien n'a change : pas d'inventaire a lire (le cas de presque tous les passages).
        if (want.equals(had) && !sweep && (!recheck || want.isEmpty())) return;
        apply(p, want);
        if (want.isEmpty()) shown.remove(p.getUniqueId()); else shown.put(p.getUniqueId(), want);
    }

    /**
     * Le nombre a poser sur l'objet de chaque capacite en recharge de ce joueur ; les capacites pretes vont dans
     * {@code ready}. Null quand ses objets ne sont pas suivis (pas de personnage, troisieme personne).
     */
    private Map<String, Integer> wanted(Player p, java.util.Set<String> ready) {
        CfPlayer cf = plugin.players().get(p);
        Character ch = cf == null ? null : cf.character();
        if (ch == null) return null;
        // En troisieme personne (mode test), l'inventaire du testeur recopie celui du mannequin : on n'y touche pas.
        if (plugin.testMode() != null && plugin.testMode().thirdPerson().isActive(p)) return null;
        List<Ability> abilities = ch.allAbilities(p);
        Map<String, Integer> out = new HashMap<>();
        boolean centred = HudPrefs.cooldownCentred(p);
        boolean durations = durations(), charges = charges();
        for (Ability a : abilities) {
            int wait;
            try {
                // Une capacite a charges : leur nombre en haut a gauche, le temps avant la prochaine en bas a droite,
                // l'icone grise quand il n'en reste plus.
                int n = charges && a.hasItem() ? a.itemCharges(p, cf, plugin.abilities().state(p, a)) : -1;
                if (n >= 0) {
                    com.kiokouwhite.crossfight.ability.AbilityState st = plugin.abilities().state(p, a);
                    int time = n > 0 ? ACTIVE + Math.min(Math.max(0, a.itemReload(p, cf, st)), MAX_SECONDS) : Math.min(Math.max(1, a.itemWait(p, cf, st)), MAX_SECONDS);
                    out.put(a.id(), time + CHARGES * (Math.min(n, 9) + 1));
                    continue;
                }
                // En cours : le temps qu'il lui reste passe avant sa recharge (l'icone des armes n'a pas ce nombre-la).
                int left = durations && a.hasItem() ? a.itemActive(p, cf, plugin.abilities().state(p, a)) : 0;
                if (left > 0) { out.put(a.id(), ACTIVE + Math.min(left, MAX_SECONDS) + (centred ? CENTRED : 0)); continue; }
                wait = a.itemWait(p, cf, plugin.abilities().state(p, a));
            } catch (RuntimeException ex) { continue; }
            if (wait <= 0) { ready.add(a.id()); continue; }
            out.put(a.id(), Math.min(wait, MAX_SECONDS) + (centred ? CENTRED : 0));
        }
        return out;
    }

    /** Une image de plus pour chaque animation en cours ; l'eclat part avec son son. Tourne a chaque tick tant qu'il y en a. */
    private void animate() {
        if (anims.isEmpty() || !on) {
            if (animTask != null) animTask.cancel();
            animTask = null;
            return;
        }
        for (UUID id : new java.util.ArrayList<>(anims.keySet())) {
            Player p = Bukkit.getPlayer(id);
            Map<String, Integer> playing = anims.get(id);
            if (p == null || playing == null) { anims.remove(id); continue; }
            playing.replaceAll((k, frame) -> frame + 1);
            playing.values().removeIf(frame -> frame % LARGE >= FRAMES);
            if (playing.values().stream().anyMatch(frame -> frame % LARGE == BURST)) Sounds.ui(p, "prete");
            if (playing.isEmpty()) anims.remove(id);
            update(p, false, false, false);
        }
    }

    /** Vrai si l'inventaire du joueur a l'objet de cette capacite (icone ou arme que le pack sait animer). */
    private static boolean holds(Player p, String ability) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (!isIcon(it) && !isWeapon(it)) continue;
            if (ability.equals(it.getPersistentDataContainer().get(AbilityEngine.ABILITY_KEY, PersistentDataType.STRING))) return true;
        }
        return false;
    }

    /** Met les objets de capacite de l'inventaire d'accord avec {@code want} ; ne touche qu'a ceux qui different. */
    private void apply(Player p, Map<String, Integer> want) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (!isIcon(it) && !isWeapon(it)) continue;
            String id = it.getPersistentDataContainer().get(AbilityEngine.ABILITY_KEY, PersistentDataType.STRING);
            if (id == null) continue;
            int code = want.getOrDefault(id, 0);
            if (code(it) != code) set(it, code);
        }
    }

    /** Vrai si le modele de cet objet est une icone de capacite du pack complet (items/icone/). */
    private static boolean isIcon(ItemStack it) {
        if (it == null || it.isEmpty()) return false;
        Key model = it.getData(DataComponentTypes.ITEM_MODEL);
        return model != null && model.namespace().equals(Sounds.NS) && model.value().startsWith("icone/");
    }

    /**
     * Vrai si cet objet est l'arme d'un personnage, montree par la definition de son objet de Minecraft (pas un autre
     * modele pose dessus), et que le pack sait la montrer grise.
     */
    private static boolean isWeapon(ItemStack it) {
        if (it == null || it.isEmpty() || !it.getPersistentDataContainer().has(AbilityEngine.WEAPON_KEY, PersistentDataType.STRING)) return false;
        Key model = it.getData(DataComponentTypes.ITEM_MODEL);
        String item = it.getType().getKey().getKey();
        return model != null && model.equals(it.getType().getKey()) && weaponShown(item);
    }

    /** Ce que porte cet objet : 0 (rien, en couleurs), un temps de recharge, ou ANIM + une image de l'animation. */
    private static int code(ItemStack it) {
        CustomModelData data = it.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        if (data == null || data.floats().size() < 2 || data.floats().get(0) < 1f) return 0;
        return Math.round(data.floats().get(1)) + (data.floats().get(0) >= 3f ? ACTIVE : data.floats().get(0) >= 2f ? ANIM : 0)
                + (data.floats().size() >= 3 ? CHARGES * Math.round(data.floats().get(2)) : 0);
    }

    /** Le temps de recharge ecrit sur cet objet (0 : aucun). */
    public static int number(ItemStack it) {
        int code = code(it) % CHARGES;
        return code >= ANIM ? 0 : code;
    }

    /**
     * Pose le temps ou l'image sur l'objet (dans l'inventaire meme : l'objet n'est pas remplace), ou le rend en
     * couleurs. Les mots, drapeaux et couleurs de custom_model_data (le modele d'une arme : "falchion"...) restent tels quels.
     */
    private static void set(ItemStack it, int code) {
        CustomModelData old = it.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        boolean others = old != null && !(old.strings().isEmpty() && old.flags().isEmpty() && old.colors().isEmpty());
        if (code <= 0 && !others) { it.resetData(DataComponentTypes.CUSTOM_MODEL_DATA); return; }
        CustomModelData.Builder data = CustomModelData.customModelData();
        int low = code % CHARGES, n = code / CHARGES;
        if (low >= ACTIVE) data.addFloat(3f).addFloat(low - ACTIVE);
        else if (low >= ANIM) data.addFloat(2f).addFloat(low - ANIM);
        else if (code > 0) data.addFloat(1f).addFloat(low);
        if (n > 0) data.addFloat(n);
        if (others) data.addStrings(old.strings()).addFlags(old.flags()).addColors(old.colors());
        it.setData(DataComponentTypes.CUSTOM_MODEL_DATA, data.build());
    }
}
