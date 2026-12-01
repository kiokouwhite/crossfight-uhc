package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.ChoiceMenu;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * L'Ennui de Ryuk, un evenement aleatoire. A la minute "ennui-de-ryuk-minute" (30) de chaque partie, il a
 * "ennui-de-ryuk" % de chances (10) d'arriver : "Un carnet est tombe dans <lieu>", et le Death Note apparait a un
 * endroit tire au sort dans ce lieu (un objet au sol, qui brille et ne disparait pas).
 *
 * Qui le ramasse fait un clic droit avec lui pour ecrire le nom d'un joueur d'une autre equipe, en vie et a moins de
 * RANGE blocs. Ce joueur perd HEARTS coeurs de vie maximale. Il en retrouve un toutes les "ennui-de-ryuk-retour"
 * minutes (20), et les retrouve tous des qu'il perd une vie. Le carnet ne sert qu'une fois : il disparait une fois le
 * nom ecrit.
 */
public final class RyukBoredom implements Listener {

    private static final int HEARTS = 5, RANGE = 100;
    private static final NamespacedKey KEY = new NamespacedKey("crossfight", "death_note");
    private static final NamespacedKey CURSE = new NamespacedKey("crossfight", "death_note_curse");

    private final CrossfightPlugin plugin;
    /** Par joueur maudit : les coeurs qui lui manquent encore, et les secondes ecoulees depuis le dernier coeur rendu. */
    private final Map<UUID, int[]> cursed = new HashMap<>();
    private Item dropped;

    public RyukBoredom(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 20L);
    }

    /** Une nouvelle partie : plus de carnet, plus de malediction. */
    public void reset() {
        if (dropped != null) dropped.remove();
        dropped = null;
        for (UUID id : new ArrayList<>(cursed.keySet())) { Player p = Bukkit.getPlayer(id); if (p != null) apply(p, 0); }
        cursed.clear();
    }

    /** La minute de l'evenement : il arrive peut-etre. */
    public void onMinute(int minute) {
        if (minute != plugin.game().rules().value("ennui-de-ryuk-minute")) return;
        if (ThreadLocalRandom.current().nextInt(100) < plugin.game().rules().value("ennui-de-ryuk")) drop();
    }

    public static ItemStack note() {
        ItemStack it = Items.of(Material.WRITABLE_BOOK, "<dark_gray><bold>Death Note",
                List.of("<gray>Clic droit : écrire le nom d'un joueur à moins de " + RANGE + " blocs.",
                        "<gray>Il perd " + HEARTS + " cœurs de vie maximale.", "<dark_gray>Le carnet ne sert qu'une fois."));
        var meta = it.getItemMeta();
        meta.setMaxStackSize(1);
        it.setItemMeta(meta);
        return Items.tag(it, KEY, "1");
    }

    private static boolean isNote(ItemStack it) { return it != null && Items.tag(it, KEY) != null; }

    /** Le carnet tombe dans un lieu tire au sort ; faux s'il n'y a aucun lieu sur la map. */
    public boolean drop() {
        World w = plugin.game().world();
        List<Structures.Placed> places = new ArrayList<>(plugin.structures().finished(w));
        if (places.isEmpty()) return false;
        Structures.Placed p = places.get(ThreadLocalRandom.current().nextInt(places.size()));
        Location at = plugin.places().questSpot(w, p);
        if (at == null) {
            at = new Location(w, p.x() + p.sx() / 2.0, 0, p.z() + p.sz() / 2.0);
            at.setY(w.getHighestBlockYAt(at) + 1);
        }
        if (dropped != null) dropped.remove();
        dropped = w.dropItem(at.clone().add(0, 0.5, 0), note(), i -> {
            i.setUnlimitedLifetime(true);
            i.setGlowing(true);
            i.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            i.setInvulnerable(true);
        });
        Msg.broadcast("<dark_gray><bold>Evenement :</bold> <gray>l'Ennui de Ryuk. <white>Un carnet est tombé dans " + plugin.structures().title(p.name()) + ".");
        for (Player q : Bukkit.getOnlinePlayers()) q.playSound(q, Sound.ENTITY_WITHER_AMBIENT, 0.6f, 0.6f);
        return true;
    }

    /** La vie maximale du joueur, diminuee de ce nombre de coeurs (0 : la malediction est levee). */
    private void apply(Player p, int hearts) {
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        max.removeModifier(CURSE);
        if (hearts > 0) max.addModifier(new AttributeModifier(CURSE, -2.0 * hearts, AttributeModifier.Operation.ADD_NUMBER));
        if (p.getHealth() > max.getValue()) p.setHealth(max.getValue());
    }

    /** Le joueur vient de perdre une vie : il retrouve toute sa vie maximale. */
    public void onLifeLost(Player p) {
        if (cursed.remove(p.getUniqueId()) == null) return;
        apply(p, 0);
        Msg.send(p, "<gray>La malédiction du Death Note est levée : tu retrouves toute ta vie.");
    }

    private void tick() {
        if (cursed.isEmpty() || !plugin.game().isRunning()) return;
        int every = Math.max(1, plugin.game().rules().value("ennui-de-ryuk-retour")) * 60;
        for (var e : new ArrayList<>(cursed.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            int[] s = e.getValue();
            if (++s[1] < every) continue;
            s[1] = 0;
            s[0]--;
            apply(p, s[0]);
            if (s[0] <= 0) { cursed.remove(e.getKey()); Msg.send(p, "<gray>La malédiction du Death Note est levée."); }
            else Msg.send(p, "<gray>Tu retrouves un cœur. Il t'en manque encore <red>" + s[0] + "</red>.");
        }
    }

    /** Ecrit le nom de ce joueur. */
    public void write(Player writer, Player target) {
        cursed.put(target.getUniqueId(), new int[]{HEARTS, 0});
        apply(target, HEARTS);
        target.playSound(target, Sound.ENTITY_WITHER_SPAWN, 0.7f, 0.5f);
        target.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<dark_red>Death Note"), Msg.mm("<gray>Ton nom a été écrit : tu perds " + HEARTS + " cœurs.")));
        Msg.send(target, "<dark_red>Ton nom a été écrit dans le Death Note. <gray>Tu perds " + HEARTS + " cœurs de vie maximale : tu en retrouves un toutes les "
                + plugin.game().rules().value("ennui-de-ryuk-retour") + " minutes, et tous si tu perds une vie.");
        Msg.send(writer, "<dark_gray>Tu as écrit le nom de <white>" + target.getName() + "<dark_gray>. Le carnet se referme pour de bon.");
        writer.playSound(writer, Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.6f);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        if (!isNote(e.getItem())) return;
        e.setCancelled(true);     // on n'ouvre pas le livre : on choisit un nom
        Player p = e.getPlayer();
        CfPlayer me = plugin.players().get(p);
        List<ChoiceMenu.Option> options = new ArrayList<>();
        for (Player q : p.getWorld().getPlayers()) {
            if (q == p || q.getGameMode() == org.bukkit.GameMode.SPECTATOR || q.isDead()) continue;
            CfPlayer cf = plugin.players().get(q);
            if (cf == null || !cf.isAlive() || (me != null && me.team() != null && me.team() == cf.team())) continue;
            double d = q.getLocation().distance(p.getLocation());
            if (d > RANGE || cursed.containsKey(q.getUniqueId())) continue;
            options.add(new ChoiceMenu.Option(Material.PLAYER_HEAD, q.getName(), List.of("<gray>À " + (int) d + " blocs", "<red>Il perd " + HEARTS + " cœurs de vie maximale"), () -> {
                // Le carnet doit toujours etre en main, et la cible toujours a portee.
                ItemStack held = p.getInventory().getItemInMainHand();
                if (!isNote(held) || !q.isOnline() || q.getWorld() != p.getWorld() || q.getLocation().distance(p.getLocation()) > RANGE) {
                    Msg.actionBar(p, "<red>" + q.getName() + " n'est plus à portée.");
                    return;
                }
                held.setAmount(held.getAmount() - 1);
                write(p, q);
            }));
        }
        if (options.isEmpty()) { Msg.actionBar(p, "<red>Aucun joueur adverse à moins de " + RANGE + " blocs."); return; }
        ChoiceMenu.open(p, "<dark_gray>Quel nom écrire ?", options);
    }
}
