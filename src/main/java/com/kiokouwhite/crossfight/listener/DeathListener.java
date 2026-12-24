package com.kiokouwhite.crossfight.listener;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.ability.AbilityEngine;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;

public final class DeathListener implements Listener {

    private final CrossfightPlugin plugin;

    public DeathListener(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!plugin.game().isRunning()) {
            e.setCancelled(true);
            p.setHealth(20);
            return;
        }
        // Mode PvP : personne ne meurt, une vraie mort (/kill, le vide) vaut une mise a terre.
        if (plugin.pvp().isOpen()) {
            e.setCancelled(true);
            p.setHealth(20);
            plugin.pvp().onRealDeath(p);
            return;
        }
        // Les items de capacite et l'arme ne tombent jamais au sol.
        e.getDrops().removeIf(it -> AbilityEngine.isAbilityItem(it) || AbilityEngine.isWeaponItem(it));
        if (plugin.game().isTest()) e.getDrops().clear();
        e.setKeepLevel(false);

        CfPlayer cf = plugin.players().get(p);
        Player killer = p.getKiller();
        // Ni la mort ni le tueur ne sont dits dans le chat : le bilan des vies (game.LifeReport) le dira dans le ciel.
        if (cf.character() != null) com.kiokouwhite.crossfight.util.Sounds.voice(p, cf.character().voiceKey(p, "mort"));
        if (killer != null && killer != p) {
            var kc = plugin.players().get(killer).character();
            if (kc != null) com.kiokouwhite.crossfight.util.Sounds.voiceLater(killer, kc.voiceKey(killer, "kill"), 20L);
            plugin.players().get(killer).addKill();
            plugin.abilities().dispatchKill(killer, p);
            Msg.actionBar(killer, "<red>Tu as tue " + p.getName());
            Msg.send(p, "<gray>Tue par <red>" + killer.getName() + "<gray>.");
        }
        e.deathMessage(null);
        if (cf.team() == null) return;

        // Les capacites qui gerent leur propre mort (dimension de Byleth) doivent voir le joueur
        // la ou il est mort : on les previent maintenant, avant la reapparition.
        boolean handled = plugin.abilities().dispatchDeath(p);
        // Sa depouille, pour l'Oignon de Forest of Hope (game/Pikmin.java) : toute mort qui coute une vie en laisse une,
        // dans son hologramme s'il lui reste une vie, sinon la ou il tombe.
        ItemStack body = handled || plugin.game().isTest() ? null : plugin.pikmin().body(p);
        if (!handled && !plugin.game().isTest() && cf.lives() > 1) {
            // Il garde tout, niveaux compris ; son hologramme lui prendra seulement la moitie de ses pommes dorees et
            // ses objets uniques (apres les autres ecouteurs).
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
            plugin.holograms().expect(p);
            plugin.holograms().bring(p, body);
        } else if (body != null) e.getDrops().add(body);

        // On laisse la mort se produire (drops), puis on gere les vies au tick suivant.
        Bukkit.getScheduler().runTask(plugin, () -> {
            p.spigot().respawn();
            Bukkit.getScheduler().runTask(plugin, () -> plugin.lives().onDeath(p, handled));
        });
    }

    /**
     * En partie, un mort revient au point d'apparition de la map de la partie : sans cela le serveur le renvoie a
     * celui de son monde principal, qui n'est pas la map quand elle vient de /cf regenere, et l'elimine se
     * retrouvait spectateur d'un monde vide. Celui a qui il reste une vie y attend, puis est envoye ailleurs sur la map.
     */
    @EventHandler
    public void onRespawn(org.bukkit.event.player.PlayerRespawnEvent e) {
        if (!plugin.game().isRunning() || plugin.game().isTest()) return;
        org.bukkit.World map = plugin.game().world();
        if (!map.equals(e.getRespawnLocation().getWorld())) e.setRespawnLocation(map.getSpawnLocation());
    }

    @SuppressWarnings("unused")
    private static boolean isEmpty(ItemStack it) {
        return it == null || it.getType().isAir();
    }
}
