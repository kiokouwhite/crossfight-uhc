package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.GameRule;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les regles d'une partie, reglables en jeu (/cf regle), et les administrateurs de partie (/cf admin) : des
 * joueurs a qui un operateur a confie le droit de les regler et de lancer ou arreter la partie, sans etre
 * operateurs eux-memes. Tout est garde dans config.yml.
 */
public final class Rules {

    /**
     * Une regle : son nom en jeu, sa cle dans config.yml, sa valeur par defaut, ses bornes, et ce qu'elle regle.
     * Une regle a choix (choices non vide) garde un nom dans config.yml ; sa valeur est alors la place de ce nom dans la liste.
     */
    public record Rule(String name, String path, int def, int min, int max, String unit, String help, boolean toggle, List<String> choices) {
        public boolean choice() { return !choices.isEmpty(); }
    }

    private static final Map<String, Rule> RULES = new LinkedHashMap<>();

    private static void add(String name, String path, int def, int min, int max, String unit, String help) {
        RULES.put(name, new Rule(name, path, def, min, max, unit, help, false, List.of()));
    }

    private static void toggle(String name, String path, boolean def, String help) {
        RULES.put(name, new Rule(name, path, def ? 1 : 0, 0, 1, "", help, true, List.of()));
    }

    private static void choice(String name, String path, List<String> choices, String def, String help) {
        RULES.put(name, new Rule(name, path, choices.indexOf(def), 0, choices.size() - 1, "", help, false, List.copyOf(choices)));
    }

    static {
        add("bordure", "world.border-radius", 1000, 50, 10000, "blocs", "Rayon de la bordure au depart");
        add("bordure-finale", "game.border-final-radius", 100, 10, 10000, "blocs", "Rayon de la bordure une fois reduite");
        add("bordure-debut", "game.border-shrink-minute", 60, 0, 600, "min", "Minute ou la bordure commence a se reduire (0 : jamais)");
        add("bordure-duree", "game.border-shrink-minutes", 20, 1, 300, "min", "Temps que met la bordure a se reduire");
        add("pvp", "game.pvp-minute", 0, 0, 600, "min", "Minute ou le PvP s'active (0 : des le depart)");
        add("invincibilite", "game.invincibility-seconds", 30, 0, 600, "s", "Invincibilite au depart");
        add("vies", "game.lives", 3, 1, 10, "", "Vies par joueur");
        add("dispersion", "world.spread-radius", 800, 20, 10000, "blocs", "Rayon dans lequel les equipes sont dispersees au depart");
        add("reapparition", "lives.respawn-radius", 500, 20, 10000, "blocs", "Rayon dans lequel on reapparait apres une mort");
        add("force", "game.strength-damage", 1, 0, 3, "pt", "Points d'attaque par niveau de Force (3 : comme dans Minecraft)");
        add("minerais", "world.ore-multiplier", 5, 1, 10, "x", "Minerais multiplies sous terre (zones pas encore enrichies ; 1 : comme dans Minecraft)");
        toggle("equipes-aleatoires", "game.random-teams", false, "Les equipes sont tirees au sort au lancement (format : /cf setsize)");
        toggle("doublons", "game.duplicates", true, "Deux equipes peuvent avoir la meme licence (et deux solitaires le meme personnage)");
        toggle("regeneration", "game.natural-regeneration", false, "Regeneration naturelle de la vie");
        toggle("jour-permanent", "game.eternal-day", false, "Il fait toujours jour");
        add("blocs-poses", "game.placed-block-seconds", 15, 0, 600, "s", "Les blocs poses par les joueurs se cassent d'eux-memes apres ce delai (0 : jamais)");
        toggle("armures-incassables", "game.unbreakable-armor", true, "Les armures ne s'usent pas");
        toggle("armure-depart", "game.starting-armor", true, "Les joueurs commencent avec une armure en fer complete, Protection II");
        add("pommes-depart", "game.starting-apples", 3, 0, 64, "", "Pommes dorees de chaque joueur au debut de la partie");
        toggle("ameliorations-armure", "game.armor-upgrades", true, "Les armures ne se fabriquent pas : une Amelioration d'armure (8 diamants autour d'un bloc d'or) change une piece en fer portee en diamant ; une seule par joueur, plus une par tir gagne dans le lieu qui en donne le droit");
        toggle("niveaux-armes", "game.weapon-levels", true, "L'arme de chaque personnage gagne de l'experience (10 points tous les 10 coeurs infliges, 10 par capacite active en combat) et monte du niveau 1 au niveau 5");
        toggle("armes-en-fer", "game.iron-weapons", true, "L'arme de chaque personnage fait les degats d'une epee en fer (6)");
        add("annonce-vies", "game.life-report-minutes", 20, 1, 120, "min", "Toutes les N minutes, le bilan des vies perdues s'ecrit dans le ciel (les morts ne sont plus dites dans le chat)");
        toggle("a-terre", "game.downs", true, "En equipe, un coup mortel met a terre au lieu de tuer : un allie releve en 5 s (accroupi a cote), un ennemi acheve, sinon on perd 1 coeur toutes les 2 s");
        choice("combat", "pvp.combat", CombatMode.ids(), "test", "Le combat : test (Combat Test 8c de Mojang : attaque a pleine charge, charge jusqu'a 200 %, portee selon l'arme), 1.7 (1.7.10), 1.8 (1.8.9), moderne (celui de Minecraft aujourd'hui) ou bedrock (celui de Bedrock comme sur The Hive : pas de temps de recharge, degats de Bedrock, ni critiques ni recul de plus en courant, bouclier leve accroupi)");
        toggle("clic-maintenu", "pvp.hold-to-attack", false, "Avec les combats test, 1.7, 1.8 et bedrock : apres un clic sur un ennemi, les coups s'enchainent seuls (en test des que l'attaque est chargee, sinon 6 par seconde) tant qu'il reste dans le viseur");
        toggle("blocage-epee", "pvp.sword-blocking", false, "Avec les combats 1.7 et 1.8 : le clic droit maintenu a l'epee pare la moitie des degats");
        toggle("seau-de-lave", "game.lava-bucket", false, "Les seaux de lave peuvent être vidés");
        toggle("briquet", "game.flint-and-steel", false, "Les briquets (et boules de feu) peuvent allumer un feu");
        toggle("aura-fire-aspect", "game.aura-fire-aspect", false, "Les epees d'Aura peuvent recevoir Aura de feu (Fire Aspect)");
        toggle("roche-en-cobble", "game.rock-to-cobble", true, "Sous terre, toute roche minee qui n'est pas un minerai donne de la pierre taillee, empilable par 99");
        add("lootbox", "game.events.lootbox", 10, 0, 600, "min", "Minute de l'evenement Lootbox");
        add("lootbox-nombre", "game.lootbox-count", 6, 1, 50, "", "Nombre de Lootbox qui apparaissent");
        add("embleme-de-feu", "game.fire-emblem-chance", 10, 0, 100, "%", "Chances que Marth trouve l'Embleme de Feu (sa Falchion devient la Sainte-Falchion) dans une Lootbox qu'il ouvre le premier");
        add("voeu-de-naga", "game.naga-wish-chance", 10, 0, 100, "%", "Chances que le Voeu de Naga s'eveille quand Marth obtient l'Embleme de Feu (les Lootbox peuvent alors contenir une pierre de l'Embleme)");
        add("pierre-de-naga", "game.naga-stone-chance", 25, 0, 100, "%", "Pendant le Voeu de Naga : chances qu'une Lootbox contienne une des cinq pierres de l'Embleme");
        add("grand-terrassement", "game.rumbling-chance", 10, 0, 100, "%", "Chances que le Grand Terrassement se declenche quand un joueur elimine Eren pour de bon");
        add("terrassement-intervalle", "game.rumbling-minutes", 10, 1, 60, "min", "Pendant le Grand Terrassement : minutes entre deux lieux detruits");
        add("triforce", "game.triforce-chance", 10, 0, 100, "%", "Chances, a chaque debut de partie, que le Temple du Temps se dresse pres de la ville du chateau d'Hyrule avec la Triforce dedans");
        add("ennui-de-ryuk", "game.ryuk-chance", 10, 0, 100, "%", "Chances que l'Ennui de Ryuk arrive a sa minute : un Death Note tombe dans un lieu de la map");
        add("ennui-de-ryuk-minute", "game.ryuk-minute", 30, 0, 600, "min", "Minute de l'Ennui de Ryuk");
        add("echos", "structures.nombre-echos", -1, -1, 20, "", "Nombre d'Echos tires au sort a la creation de la map (-1 : d'apres la bordure)");
        add("equipes-par-ancrage", "structures.equipes-par-ancrage", 0, 0, 50, "", "Equipes qui peuvent tenir le privilege d'un meme Ancrage (0 : une equipe sur six et demie)");
        add("joueurs-par-echo", "structures.joueurs-par-echo", 0, 0, 100, "", "Joueurs qui peuvent tenir le privilege d'un meme Echo (0 : trois joueurs sur dix)");
        toggle("lieux-proteges", Structures.PROTECT, false, "Les lieux de la map sont indestructibles : blocs, explosions, feu, seaux et décor (non : on y casse et on y pose comme ailleurs ; leurs blocs précieux ne donnent rien)");
        add("la-fleche", "game.arrow-chance", 10, 0, 100, "%", "Chances que la Fleche tombe dans un lieu de la map a sa minute");
        add("la-fleche-minute", "game.arrow-minute", 35, 0, 600, "min", "Minute de la Fleche");
        add("doigts-de-sukuna", "game.sukuna-chance", 10, 0, 100, "%", "Chances que les doigts de Sukuna tombent sur la map a leur minute");
        add("doigts-de-sukuna-minute", "game.sukuna-minute", 25, 0, 600, "min", "Minute des doigts de Sukuna");
        add("doigts-de-sukuna-nombre", "game.sukuna-fingers", 5, 1, 20, "", "Nombre de doigts de Sukuna qui tombent");
        add("one-for-all", "game.ofa-chance", 10, 0, 100, "%", "Chances qu'un joueur tire au sort recoive le One for All a sa minute");
        add("one-for-all-minute", "game.ofa-minute", 10, 0, 600, "min", "Minute de la Transmission du One for All");
        add("one-for-all-palier", "game.ofa-step-minutes", 5, 1, 120, "min", "One for All : minutes entre deux paliers de 5 % de degats");
        add("one-for-all-braises", "game.ofa-ember-minutes", 5, 1, 120, "min", "One for All : minutes pendant lesquelles le donneur garde ses braises");
        add("ennui-de-ryuk-retour", "game.ryuk-heart-minutes", 20, 1, 120, "min", "Death Note : minutes entre deux coeurs rendus a celui dont le nom a ete ecrit");
        add("regna-ferox", "game.events.regna-ferox", 20, 0, 600, "min", "Minute de l'evenement Regna Ferox");
        add("match-found", "game.events.match-found", 40, 0, 600, "min", "Minute de l'evenement Match Found");
        add("judgement", "game.events.judgement", 50, 0, 600, "min", "Minute de l'evenement Judgement");
        add("omori", "game.events.omori", 30, 0, 600, "min", "Minute de l'evenement Omori");
        toggle("coming-soon", ComingSoon.PATH, false, "Le contenu coming soon (prévu après la 1.0) est jouable : Earth Delta, Armed Blue Gunvolt, "
                + "Forest of Hope, le quartier général, Match Found, Judgement, les doigts de Sukuna, le One for All et la Flèche");
    }

    private final CrossfightPlugin plugin;

    public Rules(CrossfightPlugin plugin) {
        this.plugin = plugin;
        // L'ancien interrupteur combat-1.7 a laisse la place a la regle combat.
        if (plugin.getConfig().isSet("pvp.legacy-combat")) { plugin.getConfig().set("pvp.legacy-combat", null); plugin.saveConfig(); }
        // L'ancienne cle structures.protegees (oui, recopiee dans config.yml par les versions d'avant) a laisse la place a
        // la regle lieux-proteges (structures.proteger-les-lieux, non par defaut) : elle n'est plus lue, on la retire.
        if (plugin.getConfig().isSet("structures.protegees")) {
            boolean was = plugin.getConfig().getBoolean("structures.protegees");
            plugin.getConfig().set("structures.protegees", null);
            // Les lieux etaient gardes : le premier administrateur qui se connecte en est prevenu (Structures.onAdminJoin).
            if (was) plugin.getConfig().set(Structures.NOTICE, true);
            plugin.saveConfig();
            plugin.getLogger().info("structures.protegees (" + was + ") est retiree de config.yml : les lieux poses se cassent maintenant comme le reste de la map."
                    + " Pour les proteger comme avant : /cf regle lieux-proteges oui (structures.proteger-les-lieux: true).");
        }
        // Les evenements ponctuels ont change de minute : Lootbox 20 -> 10, Regna Ferox 30 -> 20, Omori 60 -> 30. Une
        // config.yml recopiee par une version d'avant garde les anciennes minutes : elles passent une fois aux nouvelles.
        // Une minute changee a la main (autre que l'ancienne valeur par defaut) n'est pas touchee.
        if (!plugin.getConfig().isSet(MINUTES_A_JOUR)) {
            String[][] moved = {{"lootbox", "20", "10"}, {"regna-ferox", "30", "20"}, {"omori", "60", "30"}};
            List<String> changed = new ArrayList<>();
            for (String[] m : moved) {
                String path = "game.events." + m[0];
                if (plugin.getConfig().isSet(path) && plugin.getConfig().getInt(path) == Integer.parseInt(m[1])) {
                    plugin.getConfig().set(path, Integer.parseInt(m[2]));
                    changed.add(m[0] + " " + m[1] + " -> " + m[2]);
                }
            }
            plugin.getConfig().set(MINUTES_A_JOUR, true);
            plugin.saveConfig();
            if (!changed.isEmpty()) plugin.getLogger().info("Minutes des evenements passees aux nouvelles valeurs par defaut : " + String.join(", ", changed) + ".");
        }
    }

    /** Marque d'une config.yml dont les minutes d'evenements sont passees aux nouvelles valeurs par defaut (une fois). */
    static final String MINUTES_A_JOUR = "game.events.minutes-a-jour";

    public static List<Rule> all() { return new ArrayList<>(RULES.values()); }

    public static Rule rule(String name) { return RULES.get(name.toLowerCase(java.util.Locale.ROOT)); }

    public int value(Rule r) {
        if (r.choice()) {
            Object raw = plugin.getConfig().get(r.path());
            int i = raw == null ? -1 : r.choices().indexOf(choiceName(r, String.valueOf(raw)));
            return i < 0 ? r.def() : i;
        }
        return r.toggle() ? (plugin.getConfig().getBoolean(r.path(), r.def() == 1) ? 1 : 0) : plugin.getConfig().getInt(r.path(), r.def());
    }

    public int value(String name) { return value(RULES.get(name)); }

    public boolean on(String name) { return value(name) == 1; }

    /** Le combat de la partie (regle combat). */
    public CombatMode combat() {
        Rule r = RULES.get("combat");
        return CombatMode.of(r.choices().get(value(r)));
    }

    /** Le nom d'un choix tel que la regle le range ("1.7.10" donne "1.7", "1.8.9" donne "1.8"). */
    private static String choiceName(Rule r, String raw) {
        String x = raw.trim().toLowerCase(java.util.Locale.ROOT);
        return x.equals("1.7.10") ? "1.7" : x.equals("1.8.9") ? "1.8" : x;
    }

    /** Les choix d'une regle a choix, pour un message : "test, 1.7, 1.8, moderne ou bedrock". */
    public static String choicesText(Rule r) {
        List<String> c = r.choices();
        return c.size() == 1 ? c.get(0) : String.join(", ", c.subList(0, c.size() - 1)) + " ou " + c.get(c.size() - 1);
    }

    /** La valeur telle qu'on la lit : "oui", "non", "30 min", "1000 blocs", "test"... */
    public String shown(Rule r) {
        int v = value(r);
        if (r.choice()) return r.choices().get(v);
        return r.toggle() ? (v == 1 ? "oui" : "non") : v + (r.unit().isEmpty() ? "" : " " + r.unit());
    }

    /**
     * Regle une valeur ("oui"/"non" pour un interrupteur, un des choix pour une regle a choix, un nombre sinon). Rend null
     * si c'est fait, sinon ce qui ne va pas. Ce qui peut l'etre est applique tout de suite (bordure, regeneration, jour).
     */
    public String set(Rule r, String raw) {
        int v;
        if (r.choice()) {
            v = r.choices().indexOf(choiceName(r, raw));
            if (v < 0) return choicesText(r);
            plugin.getConfig().set(r.path(), r.choices().get(v));
        } else if (r.toggle()) {
            String x = raw.toLowerCase(java.util.Locale.ROOT);
            if (List.of("oui", "on", "true", "1", "vrai").contains(x)) v = 1;
            else if (List.of("non", "off", "false", "0", "faux").contains(x)) v = 0;
            else return "oui ou non";
            plugin.getConfig().set(r.path(), v == 1);
        } else {
            try { v = Integer.parseInt(raw); } catch (NumberFormatException ex) { return "un nombre entre " + r.min() + " et " + r.max(); }
            if (v < r.min() || v > r.max()) return "un nombre entre " + r.min() + " et " + r.max();
            plugin.getConfig().set(r.path(), v);
        }
        plugin.saveConfig();
        apply(plugin.game().world());
        return null;
    }

    /** Applique au monde ce qui se regle hors partie comme en partie : la regeneration et le cycle du jour. */
    public void apply(World w) {
        w.setGameRule(GameRule.NATURAL_REGENERATION, on("regeneration"));
        w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, !on("jour-permanent"));
        if (on("jour-permanent")) w.setTime(6000);
        // La bordure suit son rayon de depart tant qu'elle n'a pas commence a se reduire.
        if (!plugin.game().isRunning() || !plugin.game().borderShrinking()) w.getWorldBorder().setSize(value("bordure") * 2.0);
        // La Force suit sa regle tout de suite, pour ceux qui en ont deja.
        for (var p : org.bukkit.Bukkit.getOnlinePlayers()) com.kiokouwhite.crossfight.util.Boosts.apply(p);
        if (plugin.ores() != null) plugin.ores().boostLoaded();
    }

    // ------------------------------------------------------------ administrateurs de partie

    /** Vrai si ce joueur a recu les droits d'administrateur de partie. */
    public boolean isHost(UUID id) {
        return plugin.getConfig().isSet("admins." + id);
    }

    public Map<UUID, String> hosts() {
        Map<UUID, String> out = new LinkedHashMap<>();
        var section = plugin.getConfig().getConfigurationSection("admins");
        if (section != null) for (String k : section.getKeys(false)) {
            try { out.put(UUID.fromString(k), section.getString(k, "?")); } catch (IllegalArgumentException ignored) { }
        }
        return out;
    }

    public void setHost(UUID id, String name, boolean host) {
        plugin.getConfig().set("admins." + id, host ? name : null);
        plugin.saveConfig();
    }
}
