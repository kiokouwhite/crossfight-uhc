package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;

/**
 * Planification des evenements de la partie (lootbox, Regna Ferox, Match Found,
 * Judgement, Omori). Les Lootbox (game/Lootbox.java), Regna Ferox (game/RegnaFerox.java) et Omori (game/Omori.java) sont en place ; les autres sont
 * encore seulement annonces, leur logique sera branchee ici au fur et a mesure.
 */
public final class GameEvents {

    private final CrossfightPlugin plugin;

    public GameEvents(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    private int minuteOf(String key, int def) {
        return plugin.getConfig().getInt("game.events." + key, def);
    }

    public void onMinute(int minute) {
        plugin.ryuk().onMinute(minute);
        // Les evenements coming soon (game/ComingSoon.java) ne se lancent pas dans la 1.0.
        if (!ComingSoon.hiddenEvent("doigts-de-sukuna")) plugin.sukuna().onMinute(minute);
        if (!ComingSoon.hiddenEvent("la-fleche")) plugin.standArrow().onMinute(minute);
        if (!ComingSoon.hiddenEvent("one-for-all")) plugin.oneForAll().onMinute(minute);
        if (minute == minuteOf("lootbox", 10)) {
            plugin.lootbox().wave();
        }
        if (minute == minuteOf("regna-ferox", 20)) {
            plugin.ferox().ask();
        }
        if (minute == minuteOf("match-found", 40) && !ComingSoon.hiddenEvent("match-found")) {
            // L'evenement aura lieu dans l'un des lieux prevus pour lui (game.events.match-found-lieux), s'il est sur la map.
            java.util.List<String> wanted = plugin.getConfig().getStringList("game.events.match-found-lieux");
            if (wanted.isEmpty()) wanted = java.util.List.of("glitch", "lotus");
            java.util.List<Structures.Placed> here = new java.util.ArrayList<>();
            for (Structures.Placed p : plugin.structures().finished(plugin.game().world())) if (wanted.contains(p.name())) here.add(p);
            String where = "";
            if (!here.isEmpty()) {
                Structures.Placed p = here.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(here.size()));
                where = " <white>a " + plugin.structures().title(p.name()) + " <gray>(" + (p.x() + p.sx() / 2) + ", " + (p.z() + p.sz() / 2) + ")";
            }
            Msg.broadcast("<gold><bold>Evenement :</bold> Match Found !" + where + " <dark_gray>(a venir)");
        }
        if (minute == minuteOf("judgement", 50) && !ComingSoon.hiddenEvent("judgement")) {
            Msg.broadcast("<dark_red><bold>Evenement :</bold> l'antre de Judgement s'ouvre au centre de la map. <dark_gray>(a venir)");
        }
        if (minute == minuteOf("omori", 30)) {
            plugin.omori().open();
        }
    }
}
