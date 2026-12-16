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
import org.bukkit.event.player.PlayerQuitEvent;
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
 * est une icone du pack sont touches : une arme liee a une capacite garde le sien.
 *
 * Le gris vient et s'en va tout de suite (un cinquieme de seconde au plus) ; le temps, lui, est relu par le moteur des
 * capacites a l'instant ou il ecrit la barre d'action ({@link #refresh}) : l'icone et la barre disent le meme nombre.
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

    /** Le pack servi deja regarde, et ce qu'on y a trouve. */
    private static String checkedPack;
    private static boolean packOk = true;

    private final CrossfightPlugin plugin;
    private BukkitTask task;
    private int pass;
    /** Faux tant que le pack servi n'a pas les fichiers de ce jar (relu de temps en temps : le pack peut etre remplace). */
    private boolean on = true;
    /** Ce que chaque joueur a sous les yeux : capacite -> nombre pose sur son objet (absente : prete). */
    private final Map<UUID, Map<String, Integer>> shown = new HashMap<>();
    /** Le passage ou le moteur des capacites a relu pour la derniere fois les temps de chaque joueur. */
    private final Map<UUID, Integer> refreshed = new HashMap<>();

    public CooldownIcons(CrossfightPlugin plugin) { this.plugin = plugin; }

    /** Vrai quand le pack complet de ce jar a les icones grises et leurs nombres, et que le pack servi les a aussi. */
    public static boolean available() {
        if (!Sounds.has("recharge.icones")) return false;
        if (!PackHost.active()) return true;
        String pack = PackHost.sha1();
        if (!pack.equals(checkedPack)) {
            checkedPack = pack;
            packOk = PackHost.entry(MARKER) != null;
        }
        return packOk;
    }

    public void start() {
        if (!Sounds.has("recharge.icones")) return;
        check();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 20L, PERIOD);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        shown.clear();
        refreshed.clear();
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
        Map<String, Integer> want = on && plugin.game().isRunning() ? wanted(p) : Map.of();
        Map<String, Integer> had = shown.getOrDefault(p.getUniqueId(), Map.of());
        if (!numbers) {
            for (Map.Entry<String, Integer> e : want.entrySet()) {
                Integer old = had.get(e.getKey());
                // (sauf si le joueur vient de changer la place du temps : au milieu, ou en bas a droite)
                if (old != null && old / CENTRED == e.getValue() / CENTRED) e.setValue(old);
            }
        }
        // Rien n'a change : pas d'inventaire a lire (le cas de presque tous les passages).
        if (want.equals(had) && !sweep && (!recheck || want.isEmpty())) return;
        apply(p, want);
        if (want.isEmpty()) shown.remove(p.getUniqueId()); else shown.put(p.getUniqueId(), want);
    }

    /** Le nombre a poser sur l'objet de chaque capacite en recharge de ce joueur. */
    private Map<String, Integer> wanted(Player p) {
        CfPlayer cf = plugin.players().get(p);
        Character ch = cf == null ? null : cf.character();
        if (ch == null) return Map.of();
        // En troisieme personne (mode test), l'inventaire du testeur recopie celui du mannequin : on n'y touche pas.
        if (plugin.testMode() != null && plugin.testMode().thirdPerson().isActive(p)) return Map.of();
        List<Ability> abilities = ch.allAbilities(p);
        Map<String, Integer> out = null;
        boolean centred = HudPrefs.cooldownCentred(p);
        for (Ability a : abilities) {
            int wait;
            try { wait = a.itemWait(p, cf, plugin.abilities().state(p, a)); } catch (RuntimeException ex) { wait = 0; }
            if (wait <= 0) continue;
            if (out == null) out = new HashMap<>();
            out.put(a.id(), Math.min(wait, MAX_SECONDS) + (centred ? CENTRED : 0));
        }
        return out == null ? Map.of() : out;
    }

    /** Met les objets de capacite de l'inventaire d'accord avec {@code want} ; ne touche qu'a ceux qui different. */
    private void apply(Player p, Map<String, Integer> want) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (!isIcon(it)) continue;
            String id = it.getPersistentDataContainer().get(AbilityEngine.ABILITY_KEY, PersistentDataType.STRING);
            if (id == null) continue;
            int number = want.getOrDefault(id, 0);
            if (number(it) != number) set(it, number);
        }
    }

    /** Vrai si le modele de cet objet est une icone de capacite du pack complet (items/icone/). */
    private static boolean isIcon(ItemStack it) {
        if (it == null || it.isEmpty()) return false;
        Key model = it.getData(DataComponentTypes.ITEM_MODEL);
        return model != null && model.namespace().equals(Sounds.NS) && model.value().startsWith("icone/");
    }

    /** Le nombre que porte cet objet (0 : aucun, l'icone est en couleurs). */
    public static int number(ItemStack it) {
        CustomModelData data = it.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        if (data == null || data.floats().size() < 2 || data.floats().get(0) < 1f) return 0;
        return Math.round(data.floats().get(1));
    }

    /** Pose le nombre sur l'objet (dans l'inventaire meme : l'objet n'est pas remplace), ou rend l'icone en couleurs. */
    private static void set(ItemStack it, int number) {
        if (number <= 0) it.resetData(DataComponentTypes.CUSTOM_MODEL_DATA);
        else it.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFloat(1f).addFloat(number).build());
    }
}
