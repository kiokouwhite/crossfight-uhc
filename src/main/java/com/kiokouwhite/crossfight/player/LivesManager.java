package com.kiokouwhite.crossfight.player;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

import java.util.UUID;

/**
 * Systeme de vies : 3 vies par joueur, reapparition aleatoire ou attente de
 * la mort de l'equipe, commande /vivre.
 */
public final class LivesManager {

    private final CrossfightPlugin plugin;

    public LivesManager(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Appele apres la reapparition d'un joueur mort en partie.
     * @param handled true si une capacite a pris la mort en charge (pas de perte de vie).
     */
    public void onDeath(Player p, boolean handled) {
        if (plugin.game().isTest()) {
            // En mode test, la mort est relevee pour le bilan (/cf annonce) sans couter de vie.
            if (!handled) plugin.lifeReport().lifeLost(p);
            plugin.testMode().onDeath(p, handled);
            return;
        }
        CfPlayer cf = plugin.players().get(p);
        Team team = cf.team();
        if (handled) {
            // Une capacite prend la mort en charge (ex : Byleth dans sa dimension).
            return;
        }
        cf.addLife(-1);
        plugin.ryuk().onLifeLost(p);
        plugin.sukuna().onLifeLost(p);
        plugin.oneForAll().onLifeLost(p);
        plugin.lifeReport().lifeLost(p);
        plugin.abilities().unequip(p);

        // Rien dans le chat pour les autres : le bilan des vies le dira dans le ciel (game.LifeReport).
        if (cf.lives() <= 0) {
            Msg.send(p, "<red>Tu as perdu ta derniere vie.");
            plugin.rumbling().onEliminated(p, p.getKiller());
            p.setGameMode(GameMode.SPECTATOR);
            cf.setWaitingRespawn(false);
            if (team != null && plugin.teams().checkElimination(team)) {
                plugin.lifeReport().teamEliminated(team);
                for (var l : plugin.characters().licences()) if (l.mechanic() != null) l.mechanic().onTeamEliminated(team);
            }
            plugin.game().checkWin();
            return;
        }

        Msg.send(p, "<red>Tu es mort. <gray>Il te reste <red>" + cf.lives() + "</red> vie(s).");
        p.setGameMode(GameMode.SPECTATOR);
        cf.setWaitingRespawn(true);

        Component choice = Msg.prefixed("<yellow>Que veux-tu faire ?")
                .append(Component.newline())
                .append(Msg.mm("  <green><bold>[Reapparaitre maintenant]</bold></green> <gray>ailleurs sur la map")
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/vivre"))
                        .hoverEvent(Msg.mm("<green>Clique pour reapparaitre")))
                .append(Component.newline())
                .append(Msg.mm("  <aqua><bold>[Attendre]</bold></aqua> <gray>tu reapparaitras avec ton equipe, ou en tapant <white>/vivre"));
        p.sendMessage(choice);

        // Si toute l'equipe est morte, tout le monde reapparait ensemble.
        if (team != null && allDownOrWaiting(team)) {
            Msg.send(p, "<gray>Toute ton equipe est tombee : reapparition collective.");
            Bukkit.getScheduler().runTaskLater(plugin, () -> respawnTeam(team), 60L);
        }
    }

    /**
     * Une vie perdue sans mourir (l'equipe battue a Regna Ferox...) : le joueur continue s'il lui en reste,
     * sinon il est elimine comme a sa derniere mort.
     */
    public void loseLife(Player p, String why) {
        CfPlayer cf = plugin.players().get(p);
        Team team = cf.team();
        if (!cf.isAlive()) return;
        cf.addLife(-1);
        plugin.ryuk().onLifeLost(p);
        plugin.sukuna().onLifeLost(p);
        plugin.oneForAll().onLifeLost(p);
        plugin.lifeReport().lifeLost(p);
        if (cf.lives() > 0) {
            Msg.send(p, "<red>Tu perds une vie (" + why + "). <gray>Il t'en reste <red>" + cf.lives() + "</red>.");
            return;
        }
        Msg.send(p, "<red>Tu as perdu ta derniere vie (" + why + ").");
        plugin.abilities().unequip(p);
        p.setGameMode(GameMode.SPECTATOR);
        cf.setWaitingRespawn(false);
        if (team != null && plugin.teams().checkElimination(team)) {
            plugin.lifeReport().teamEliminated(team);
            for (var l : plugin.characters().licences()) if (l.mechanic() != null) l.mechanic().onTeamEliminated(team);
        }
        plugin.game().checkWin();
    }

    private boolean allDownOrWaiting(Team team) {
        for (UUID u : team.members()) {
            CfPlayer cf = plugin.players().get(u);
            if (cf == null) continue;
            if (cf.isAlive() && !cf.isWaitingRespawn() && cf.isOnline()) return false;
        }
        return true;
    }

    private void respawnTeam(Team team) {
        if (!plugin.game().isRunning()) return;
        Location loc = plugin.game().randomGroundLocation(plugin.getConfig().getInt("lives.respawn-radius", 500));
        for (Player p : team.onlineMembers()) {
            CfPlayer cf = plugin.players().get(p);
            if (cf.isWaitingRespawn() && cf.isAlive()) respawnAt(p, loc);
        }
    }

    /** /vivre : reapparition volontaire. */
    public boolean respawnNow(Player p) {
        CfPlayer cf = plugin.players().get(p);
        if (!plugin.game().isRunning() || !cf.isWaitingRespawn() || !cf.isAlive()) return false;
        Location loc = plugin.game().randomGroundLocation(plugin.getConfig().getInt("lives.respawn-radius", 500));
        respawnAt(p, loc);
        return true;
    }

    public void respawnAt(Player p, Location loc) {
        CfPlayer cf = plugin.players().get(p);
        cf.setWaitingRespawn(false);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.teleport(loc);
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(Math.min(20.0, p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
        p.setFoodLevel(20);
        p.setSaturation(10);
        p.setFireTicks(0);
        p.addPotionEffect(new PotionEffect(org.bukkit.potion.PotionEffectType.RESISTANCE, 20 * 10, 4, false, false));
        // Il a garde son inventaire : ce qui occupe les cases ou vont l'arme et les capacites est mis de cote, puis rendu.
        java.util.List<org.bukkit.inventory.ItemStack> aside = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            org.bukkit.inventory.ItemStack it = p.getInventory().getItem(i);
            if (it != null && !it.getType().isAir()) { aside.add(it); p.getInventory().setItem(i, null); }
        }
        plugin.abilities().equip(p);
        for (org.bukkit.inventory.ItemStack rest : p.getInventory().addItem(aside.toArray(new org.bukkit.inventory.ItemStack[0])).values())
            p.getWorld().dropItemNaturally(p.getLocation(), rest);
        p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.2f);
        Msg.send(p, "<green>Tu reapparais ! Il te reste <red>" + cf.lives() + "</red> vie(s).");
    }
}
