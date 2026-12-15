package com.kiokouwhite.crossfight.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

/**
 * Messages du plugin, ecrits en MiniMessage.
 */
public final class Msg {

    public static final String PREFIX = "<dark_gray>[<gradient:#ff4d4d:#ffb84d>Crossfight</gradient>]</dark_gray> ";
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Msg() {}

    /** Le texte MiniMessage en composant, ses accents rendus (util/Accents). */
    public static Component mm(String text) {
        return MM.deserialize(Accents.fix(text));
    }

    public static Component prefixed(String text) {
        return MM.deserialize(PREFIX + Accents.fix(text));
    }

    /** Dernier message de refus (rouge) recu par chaque joueur : une capacite qui echoue en envoie un. */
    private static final java.util.Map<java.util.UUID, Long> LAST_REFUSAL = new java.util.HashMap<>();

    /** Vrai si le joueur a recu un message de refus depuis cet instant. */
    public static boolean refusedSince(org.bukkit.entity.Player p, long sinceMillis) {
        Long t = LAST_REFUSAL.get(p.getUniqueId());
        return t != null && t >= sinceMillis;
    }

    public static void send(CommandSender to, String text) {
        if (to instanceof org.bukkit.entity.Player pl && text.startsWith("<red>")) LAST_REFUSAL.put(pl.getUniqueId(), System.currentTimeMillis());
        to.sendMessage(prefixed(text));
    }

    public static void raw(CommandSender to, String text) {
        to.sendMessage(mm(text));
    }

    public static void broadcast(String text) {
        Bukkit.broadcast(prefixed(text));
    }

    private static final java.util.Map<java.util.UUID, Long> LAST_ACTION_BAR = new java.util.HashMap<>();

    /** Message dans la barre d'action, qui suspend l'affichage des cooldowns pendant 2 secondes. */
    public static void actionBar(org.bukkit.entity.Player p, String text) {
        LAST_ACTION_BAR.put(p.getUniqueId(), System.currentTimeMillis());
        if (text.startsWith("<red>")) LAST_REFUSAL.put(p.getUniqueId(), System.currentTimeMillis());
        sendActionBar(p, mm(text));
    }

    /**
     * Envoie un texte dans la barre d'action. Un custom HUD (hud/CustomHud) y est dessine lui aussi : s'il est a
     * l'ecran de ce joueur, c'est lui qui montre le texte, avec son dessin ; sinon le texte part tel quel.
     */
    public static void sendActionBar(org.bukkit.entity.Player p, Component text) {
        com.kiokouwhite.crossfight.hud.CustomHud hud = com.kiokouwhite.crossfight.CrossfightPlugin.get().customHud();
        if (hud == null || !hud.message(p, text)) p.sendActionBar(text);
    }

    /** True si un message de capacite occupe encore la barre d'action. */
    public static boolean actionBarBusy(org.bukkit.entity.Player p) {
        Long t = LAST_ACTION_BAR.get(p.getUniqueId());
        return t != null && System.currentTimeMillis() - t < 2000;
    }

    /** Formate des secondes en mm:ss ou h:mm:ss. */
    public static String time(int seconds) {
        int h = seconds / 3600;
        int m = (seconds % 3600) / 60;
        int s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%02d:%02d", m, s);
    }
}
