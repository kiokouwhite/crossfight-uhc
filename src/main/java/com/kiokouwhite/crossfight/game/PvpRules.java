package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Les reglages du mode PvP (/cf pvp regle) : a part de ceux de la partie (game/Rules.java), pour qu'un reglage d'essai
 * ne change rien a l'UHC. Ils sont gardes dans config.yml sous « pvp-mode. ».
 */
public final class PvpRules {

    /** Un reglage : un nombre entre min et max (pas de « pas »), un oui/non (toggle) ou un choix dans une liste. */
    public record Rule(String name, Material icon, int def, int min, int max, int step, String unit, String help, boolean toggle, List<String> choices) {
        public boolean choice() { return !choices.isEmpty(); }
    }

    private static final Map<String, Rule> RULES = new LinkedHashMap<>();

    private static void number(String name, Material icon, int def, int min, int max, int step, String unit, String help) {
        RULES.put(name, new Rule(name, icon, def, min, max, step, unit, help, false, List.of()));
    }

    private static void toggle(String name, Material icon, boolean def, String help) {
        RULES.put(name, new Rule(name, icon, def ? 1 : 0, 0, 1, 1, "", help, true, List.of()));
    }

    private static void choice(String name, Material icon, List<String> choices, String def, String help) {
        RULES.put(name, new Rule(name, icon, choices.indexOf(def), 0, choices.size() - 1, 1, "", help, false, choices));
    }

    static {
        choice("format", Material.PLAYER_HEAD, List.of("1v1", "2v2", "3v3"), "3v3", "Le nombre de combattants par equipe.");
        number("manches", Material.GOLD_INGOT, 3, 1, 10, 1, "", "Le nombre de manches a gagner pour remporter le match.");
        number("duree", Material.CLOCK, 180, 30, 900, 30, " s", "La duree d'une manche. Au bout du temps, voir « egalite ».");
        number("preparation", Material.REPEATER, 5, 0, 30, 1, " s", "Le compte a rebours avant chaque manche, sans pouvoir bouger.");
        choice("egalite", Material.COMPARATOR, List.of("vie", "nul"), "vie", "Au bout du temps : « vie » donne la manche a l'equipe la plus en forme, « nul » ne la donne a personne.");
        toggle("map-tournante", Material.COMPASS, false, "Chaque manche se joue sur la map suivante.");
        choice("armure", Material.IRON_CHESTPLATE, List.of("aucune", "cuir", "fer", "mixte", "diamant"), "mixte", "L'armure donnee a chaque manche (« mixte » : celle du mode test).");
        number("protection", Material.ENCHANTED_BOOK, 2, 0, 4, 1, "", "Le niveau de Protection de l'armure.");
        number("pommes", Material.GOLDEN_APPLE, 3, 0, 16, 1, "", "Les pommes dorees donnees a chaque manche.");
        number("degats", Material.IRON_SWORD, 100, 25, 300, 25, " %", "Les degats recus par les combattants.");
        number("recharge", Material.ENDER_EYE, 100, 10, 300, 10, " %", "La duree des recharges des capacites.");
        number("ultime-depart", Material.NETHER_STAR, 0, 0, 100, 25, " %", "La charge de l'ultime au debut du match.");
        toggle("ultime-garde", Material.BEACON, true, "L'ultime garde sa charge d'une manche a l'autre.");
        toggle("regeneration", Material.GLISTERING_MELON_SLICE, false, "La vie remonte toute seule quand on a bien mange.");
        toggle("faim", Material.COOKED_BEEF, false, "La faim baisse pendant les manches.");
        toggle("chute", Material.FEATHER, true, "Les degats de chute.");
        toggle("tir-allie", Material.CROSSBOW, false, "Les armes blessent les coequipiers (pas les capacites).");
        toggle("changer-perso", Material.ARMOR_STAND, true, "On peut changer de personnage entre deux manches.");
        toggle("mannequins", Material.ZOMBIE_HEAD, true, "Une equipe sans joueur est jouee par des mannequins agressifs.");
    }

    private final CrossfightPlugin plugin;

    public PvpRules(CrossfightPlugin plugin) { this.plugin = plugin; }

    public static List<Rule> all() { return new ArrayList<>(RULES.values()); }

    public static Rule rule(String name) { return name == null ? null : RULES.get(name.toLowerCase(Locale.ROOT)); }

    private static String path(Rule r) { return "pvp-mode." + r.name(); }

    public int value(String name) {
        Rule r = rule(name);
        return Math.max(r.min(), Math.min(r.max(), plugin.getConfig().getInt(path(r), r.def())));
    }

    public boolean on(String name) { return value(name) != 0; }

    /** Le choix en cours d'un reglage a liste. */
    public String pick(String name) { return rule(name).choices().get(value(name)); }

    /** La valeur telle qu'on l'affiche : « oui », « 3v3 », « 180 s ». */
    public String shown(Rule r) {
        int v = value(r.name());
        if (r.toggle()) return v != 0 ? "oui" : "non";
        if (r.choice()) return r.choices().get(v);
        return v + r.unit();
    }

    /** Ce qu'on peut ecrire pour ce reglage. */
    public static String expected(Rule r) {
        if (r.toggle()) return "oui|non";
        if (r.choice()) return String.join("|", r.choices());
        return r.min() + " a " + r.max();
    }

    /** Change un reglage. Rend null si c'est fait, sinon ce qui etait attendu. */
    public String set(Rule r, String raw) {
        String s = raw.toLowerCase(Locale.ROOT);
        int v;
        if (r.toggle()) {
            if (List.of("oui", "on", "true", "1").contains(s)) v = 1;
            else if (List.of("non", "off", "false", "0").contains(s)) v = 0;
            else return expected(r);
        } else if (r.choice()) {
            v = r.choices().indexOf(s);
            if (v < 0) return expected(r);
        } else {
            try { v = Integer.parseInt(s); } catch (NumberFormatException e) { return expected(r); }
            if (v < r.min() || v > r.max()) return expected(r);
        }
        store(r, v);
        return null;
    }

    /** La valeur suivante (menu) : oui/non, le choix d'apres, ou un pas de plus ; apres le maximum, le minimum. */
    public void next(Rule r) {
        int v = value(r.name()) + r.step();
        store(r, v > r.max() ? r.min() : v);
    }

    private void store(Rule r, int v) {
        plugin.getConfig().set(path(r), v);
        plugin.saveConfig();
    }
}
