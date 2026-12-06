package com.kiokouwhite.crossfight.game;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Les mots des objets qu'Anna donne au bout de la quete d'un lieu Echo (game/EchoItems.java) : leur nom, et ce que le
 * jeu en dit, accorde a l'objet (un arc, une arbalete, des elytres) et au nom du lieu (de Mondstadt, du Pueblo). Ce sont
 * les textes du jeu, avec leurs accents et leurs balises MiniMessage. Sans Bukkit : ils se testent (EchoGaugeTest).
 */
public final class EchoWords {

    private EchoWords() {}

    /** Les degats du trident en main (1 + 8 : ceux du jeu) et lance (ceux du jeu) ; le Combat Test le ramene a 7 en main. */
    static final int TRIDENT_MELEE = 9, TRIDENT_THROWN = 8;

    /**
     * Un objet : son nom ("Arc"), "L'arc", "Ton arc", "Cet arc", il ou elle, "un" (Anna en donne un), "un autre arc",
     * "d'arc" (ne donne plus d'arc), "celui-ci", ce qu'il fait quand il part (disparait, s'envolent), s'il est pluriel.
     */
    private record Item(String name, String the, String yours, String that, String pronoun, String one, String another, String none,
                        String thisOne, String vanish, boolean plural) {}

    private static final Map<String, Item> ITEMS = Map.of(
            "arc", new Item("Arc", "L'arc", "Ton arc", "Cet arc", "il", "un", "un autre arc", "d'arc", "celui-ci", "disparaît", false),
            "trident", new Item("Trident", "Le trident", "Ton trident", "Ce trident", "il", "un", "un autre trident", "de trident", "celui-ci", "disparaît", false),
            "elytres", new Item("Élytres", "Les élytres", "Tes élytres", "Ces élytres", "elles", "une paire", "une autre paire d'élytres", "d'élytres", "celles-ci", "s'envolent", true),
            "bouclier", new Item("Bouclier", "Le bouclier", "Ton bouclier", "Ce bouclier", "il", "un", "un autre bouclier", "de bouclier", "celui-ci", "disparaît", false),
            "arbalete", new Item("Arbalète", "L'arbalète", "Ton arbalète", "Cette arbalète", "elle", "une", "une autre arbalète", "d'arbalète", "celle-ci", "disparaît", false),
            "lance", new Item("Lance", "La lance", "Ta lance", "Cette lance", "elle", "une", "une autre lance", "de lance", "celle-ci", "disparaît", false));

    /** Vrai si Anna donne un objet pour ce service (arc, trident, elytres, bouclier, arbalete, lance). */
    public static boolean gives(String use) {
        return use != null && ITEMS.containsKey(use);
    }

    private static Item item(String use) {
        Item it = ITEMS.get(use);
        if (it == null) throw new IllegalArgumentException("pas un objet d'Anna : " + use);
        return it;
    }

    /** Le nom de l'objet : "Arc de Mondstadt", "Bouclier du Village Cocorico". */
    public static String name(String use, String title) {
        return item(use).name() + " " + of(title);
    }

    /** Les deux lignes du privilege, sous le nom : a qui il va, et ce qu'il devient s'il le perd. */
    public static List<String> privilege(String use, String title) {
        Item it = item(use);
        return List.of("Le privilège " + of(title) + " : " + it.pronoun() + " ne " + (it.plural() ? "vont" : "va"),
                "qu'à toi, et " + it.vanish() + " si tu le perds.");
    }

    /** Ce qui suit le niveau d'arme, ligne a ligne ({@code combatTest} : le trident y frappe a 7 en main). */
    public static List<String> scaling(String use, boolean combatTest) {
        int regen = EchoGauge.REGEN_TICKS / 20;
        return switch (use) {
            case "arc" -> List.of("Puissance : +1 par niveau d'arme après le premier.");
            case "arbalete" -> List.of("Perforation : +1 par niveau d'arme après le premier.");
            case "trident" -> List.of("Loyauté III. Dégâts : " + (combatTest ? (int) CombatMath.stats("TRIDENT").damage() : TRIDENT_MELEE)
                    + " (" + TRIDENT_THROWN + " lancé),", "+1 par niveau d'arme après le premier.");
            case "bouclier" -> List.of("Encaisse " + EchoGauge.HITS + " coups (+" + EchoGauge.STEP + " par niveau d'arme",
                    "après le premier) ; un coup revient", "toutes les " + regen + " secondes.");
            case "elytres" -> List.of("Volent " + EchoGauge.SECONDS + " secondes (+" + EchoGauge.STEP + " par niveau d'arme",
                    "après le premier) ; une seconde revient", "toutes les " + regen + " secondes hors vol.");
            default -> List.of();
        };
    }

    /** Il a perdu le privilege du lieu : "Ton arc disparait : tu n'as plus le privilege du lieu qui le donne." */
    public static String lost(String use) {
        Item it = item(use);
        String object = it.plural() ? "les" : it.pronoun().equals("elle") ? "la" : "le";
        return "<red>" + it.yours() + " " + it.vanish() + " : <gray>tu n'as plus le privilège du lieu qui " + object + " donne.";
    }

    /** L'objet d'un autre : "Cet arc n'est pas a toi : il disparait." */
    public static String stray(String use) {
        Item it = item(use);
        return "<red>" + it.that() + (it.plural() ? " ne sont pas" : " n'est pas") + " à toi : <gray>" + it.pronoun() + " " + it.vanish() + ".";
    }

    /** Un deuxieme du meme : "Tu as deja ton arc : celui-ci disparait." */
    public static String extra(String use) {
        Item it = item(use);
        return "<red>Tu as déjà " + lower(it.yours()) + " : <gray>" + it.thisOne() + " " + it.vanish() + ".";
    }

    /** Un d'avant, alors qu'Anna lui en a redonne un depuis : "Anna t'en a donne un autre : celui-ci disparait." */
    public static String replaced(String use) {
        Item it = item(use);
        return "<red>Anna t'en a donné " + it.one().replaceFirst("^(une?)", "$1 autre") + " : <gray>" + it.thisOne() + " " + it.vanish() + ".";
    }

    /** Anna en redonne un : "Tiens, un autre arc. Prends-en soin !" */
    public static String another(String use) {
        return "Tiens, " + item(use).another() + ". Prends-en soin !";
    }

    /** Le lieu ne le donne plus (detruit) : "Mondstadt ne donne plus d'arc a personne." */
    public static String noMore(String use, String title) {
        if ("elytres".equals(use)) return subject(title) + " ne prête plus ses ailes à personne.";
        return subject(title) + " ne donne plus " + item(use).none() + " à personne.";
    }

    /**
     * Personne ne le fabrique : "L'arc ne se fabrique pas : Anna en donne un a qui finit la quete de Mondstadt."
     * ({@code title} : le lieu de la map qui le donne, ou null : "d'un lieu Echo").
     */
    public static String notMade(String use, String title) {
        Item it = item(use);
        return "<red>" + it.the() + (it.plural() ? " ne se fabriquent pas" : " ne se fabrique pas") + " : Anna en donne " + it.one()
                + " à qui finit la quête " + (title == null || title.isBlank() ? "d'un lieu Écho" : of(title)) + ".";
    }

    // ------------------------------------------------------------------ le nom du lieu

    /** Les noms de lieu qui prennent l'article : le Village Cocorico, le Pueblo, le Chateau de... */
    private static final Set<String> MASCULINE = Set.of("Village", "Pueblo", "Château", "Ranch", "Temple", "Sanctuaire", "Royaume", "Quartier", "Monastère");
    private static final Set<String> FEMININE = Set.of("Ville", "Cité", "Forêt", "Tour", "Citadelle", "Île");

    /** Le nom du lieu, avec son article s'il en prend un : "le Pueblo", "le Village Cocorico", "Mondstadt". */
    private static String withArticle(String title) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) return t;
        String first = t.split("[\\s'’]", 2)[0];
        String low = first.toLowerCase(Locale.ROOT);
        if (low.equals("le") || low.equals("la") || low.equals("les") || low.equals("l")) return t;
        if (MASCULINE.contains(first)) return (vowel(t) ? "l'" : "le ") + t;
        if (FEMININE.contains(first)) return (vowel(t) ? "l'" : "la ") + t;
        return t;
    }

    /** "de Mondstadt", "du Village Cocorico", "du Pueblo", "de la Tour", "des Iles", "de l'Arche", "d'Hyrule". */
    public static String of(String title) {
        String t = withArticle(title);
        String low = t.toLowerCase(Locale.ROOT);
        if (low.startsWith("le ")) return "du " + t.substring(3);
        if (low.startsWith("les ")) return "des " + t.substring(4);
        if (low.startsWith("la ")) return "de la " + t.substring(3);
        if (low.startsWith("l'") || low.startsWith("l’")) return "de l'" + t.substring(2);
        return (vowel(t) ? "d'" : "de ") + t;
    }

    /** Le nom du lieu en tete de phrase : "Mondstadt", "Le Pueblo", "Le Village Cocorico". */
    public static String subject(String title) {
        String t = withArticle(title);
        return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private static boolean vowel(String s) {
        return !s.isEmpty() && "AEIOUYHÂÀÉÈÊËÎÏÔÛÙaeiouyhâàéèêëîïôûù".indexOf(s.charAt(0)) >= 0;
    }

    private static String lower(String s) {
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
