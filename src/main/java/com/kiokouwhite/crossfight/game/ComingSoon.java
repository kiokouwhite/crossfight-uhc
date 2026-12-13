package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Licence;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.command.CommandSender;

import java.util.Set;

/**
 * Le contenu « coming soon » : il est dans le plugin, mais pas dans la 1.0, pour qu'elle reste plus petite et finie.
 * Tant que la regle coming-soon est a non (par defaut), il est absent du jeu : ses licences ne se choisissent nulle part
 * (ni en partie, ni en mode test, ni dans le menu des licences des admins), ses lieux ne sont pas poses sur la map, ses
 * evenements ne se lancent pas, et les commandes d'admin qui les visent disent comment les rallumer. A oui, tout
 * revient, pour continuer a le developper et l'essayer. Le site le marque aussi (tools/build_site.py, COMING_SOON) ;
 * il y annonce en plus ce qui n'est pas encore dans le plugin (Jujutsu Kaisen, RPG Maker, Sieun, neuf Echos).
 */
public final class ComingSoon {

    /** La cle de la regle coming-soon dans config.yml (game/Rules.java). */
    public static final String PATH = "game.coming-soon";
    /** Les licences : Earth Delta et Armed Blue Gunvolt. */
    public static final Set<String> LICENCES = Set.of("earth_delta", "gunvolt");
    /** Les lieux : Forest of Hope et le quartier general. */
    public static final Set<String> PLACES = Set.of("forest_of_hope", Headquarters.PLACE);
    /** Les evenements, par le nom de leur regle : Match Found, Judgement, les doigts de Sukuna, la Transmission du One for All, la Fleche. */
    public static final Set<String> EVENTS = Set.of("match-found", "judgement", "doigts-de-sukuna", "one-for-all", "la-fleche");

    private ComingSoon() {}

    /** Vrai si le contenu coming soon est jouable (la regle coming-soon est a oui). */
    public static boolean open() { return CrossfightPlugin.get().getConfig().getBoolean(PATH, false); }

    public static boolean hidden(Licence l) { return l != null && !open() && LICENCES.contains(l.id()); }

    public static boolean hiddenPlace(String place) { return !open() && PLACES.contains(place); }

    public static boolean hiddenEvent(String rule) { return !open() && EVENTS.contains(rule); }

    /** Ce que repond une commande d'admin qui vise ce contenu cache. */
    public static String refusal(String what) {
        return "<gray>" + what + " : coming soon, pas dans la 1.0. <white>/cf regle coming-soon oui <gray>pour l'essayer.";
    }

    /** Si ce personnage est d'une licence cachee, le dit a l'admin et rend vrai. */
    public static boolean refuse(CommandSender to, Character c) {
        if (c == null || !hidden(c.licence())) return false;
        Msg.send(to, refusal(c.name()));
        return true;
    }

    /** Si cet evenement (le nom de sa regle) est cache, le dit a l'admin et rend vrai. */
    public static boolean refuseEvent(CommandSender to, String rule, String title) {
        if (!hiddenEvent(rule)) return false;
        Msg.send(to, refusal(title));
        return true;
    }
}
