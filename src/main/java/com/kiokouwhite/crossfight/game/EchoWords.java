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

    /**
     * Les degats du trident au niveau d'arme 1 : en main (1 + 8, ceux du jeu, et ceux des combats 1.7, 1.8 et Bedrock ;
     * le Combat Test le ramene a 7) et lance (ceux du jeu, dans tous les combats).
     */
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
            "lance", new Item("Lance", "La lance", "Ta lance", "Cette lance", "elle", "une", "une autre lance", "de lance", "celle-ci", "disparaît", false),
            "sifflet", new Item("Sifflet", "Le sifflet", "Ton sifflet", "Ce sifflet", "il", "un", "un autre sifflet", "de sifflet", "celui-ci", "disparaît", false));

    /** Vrai si Anna donne un objet pour ce service (arc, trident, elytres, bouclier, arbalete, lance, sifflet). */
    public static boolean gives(String use) {
        return use != null && ITEMS.containsKey(use);
    }

    /**
     * L'objet qu'Anna donne a qui a fini la quete d'un lieu qui rend ce service : le service lui-meme ("arc", "lance"),
     * ou le sifflet pour l'Oignon des Pikmin (ouvert a tous, lui) ; null si le service ne donne pas d'objet.
     */
    public static String giftOf(String use) {
        return "pikmin".equals(use) ? "sifflet" : gives(use) ? use : null;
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

    /**
     * Ce que le niveau d'arme change, ligne a ligne, avec les chiffres de ce niveau : ce que l'objet fait vraiment.
     * {@code scales} : la regle niveaux-armes est mise (sinon l'objet garde ceux du niveau 1, et le texte ne parle pas de
     * niveau) ; {@code combatTest} : le trident y frappe a 7 en main.
     */
    public static List<String> scaling(String use, int level, boolean scales, boolean combatTest) {
        int lv = scales ? Math.max(1, level) : 1, up = lv - 1, regen = EchoGauge.REGEN_TICKS / 20;
        String at = " au niveau d'arme " + lv;
        return switch (use) {
            case "arc" -> scales ? List.of(enchant("Puissance", up) + at, "(+1 par niveau d'arme après le premier).") : List.of();
            case "arbalete" -> scales ? List.of(enchant("Perforation", up) + at, "(+1 par niveau d'arme après le premier).") : List.of();
            case "trident" -> {
                int melee = (combatTest ? (int) CombatMath.stats("TRIDENT").damage() : TRIDENT_MELEE) + up, thrown = TRIDENT_THROWN + up;
                yield scales ? List.of("Loyauté III. Dégâts" + at + " :", melee + " en main, " + thrown + " lancé",
                        "(+1 par niveau d'arme après le premier).")
                        : List.of("Loyauté III. Dégâts : " + melee + " en main,", thrown + " lancé.");
            }
            case "bouclier" -> {
                int hits = EchoGauge.capacity(EchoGauge.HITS, EchoGauge.STEP, lv);
                yield scales ? List.of("Encaisse " + hits + " coups" + at, "(+" + EchoGauge.STEP + " par niveau d'arme après le premier) ;",
                        "un coup revient toutes les " + regen + " secondes", "sans en encaisser.")
                        : List.of("Encaisse " + hits + " coups ; un coup revient", "toutes les " + regen + " secondes sans en encaisser.");
            }
            case "elytres" -> {
                int seconds = EchoGauge.capacity(EchoGauge.SECONDS, EchoGauge.STEP, lv);
                yield scales ? List.of("Volent " + seconds + " secondes" + at, "(+" + EchoGauge.STEP + " par niveau d'arme après le premier) ;",
                        "une seconde revient toutes les " + regen + " secondes", "hors vol.")
                        : List.of("Volent " + seconds + " secondes ; une seconde revient", "toutes les " + regen + " secondes hors vol.");
            }
            // Le sifflet de Forest of Hope (game/Pikmin.java) : il ne suit pas l'arme.
            case "sifflet" -> List.of("Clic droit : tes Pikmin, à " + PikminRules.WHISTLE_RANGE + " blocs", "à la ronde, reviennent vers toi ;",
                    "rien ne les touche en chemin.");
            default -> List.of();
        };
    }

    /** "Puissance IV", "Pas de Puissance". */
    private static String enchant(String name, int level) {
        return level > 0 ? name + " " + roman(level) : "Pas de " + name;
    }

    /** Le niveau d'un enchantement comme le jeu l'ecrit : I, II, III, IV, V... */
    static String roman(int n) {
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] digits = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < values.length; i++) for (; n >= values[i]; n -= values[i]) b.append(digits[i]);
        return b.toString();
    }

    /** Le bouclier a encore des coups : "Bouclier : 7/10". */
    public static String shieldLeft(int left, int cap) {
        return "<yellow>Bouclier : <white>" + left + "<gray>/" + cap;
    }

    /** Le bouclier est a bout : "Ton bouclier est a bout : un coup revient dans 5 s." (le compte, mis a jour chaque seconde). */
    public static String shieldSpent(int seconds) {
        return "<red>Ton bouclier est à bout : <gray>un coup revient dans " + Math.max(1, seconds) + " s.";
    }

    /** Les elytres sont a bout en plein vol. */
    public static String wingsSpent() {
        return "<red>Tes élytres sont à bout : <gray>une seconde revient toutes les " + EchoGauge.REGEN_TICKS / 20 + " secondes hors vol.";
    }

    /** Il l'a deja (Anna ne lui en redonne pas) : "Tu as deja ton arc." */
    public static String already(String use) {
        return "Tu as déjà " + lower(item(use).yours()) + ".";
    }

    /** Un four n'en veut pas : "Ton arc ne va pas au four." */
    public static String noFurnace(String use) {
        return refused(use, "au four");
    }

    /** Un sac n'en veut pas : "Ton arc ne va pas dans un sac." */
    public static String noBundle(String use) {
        return refused(use, "dans un sac");
    }

    /** Une boite de Shulker n'en veut pas : "Ton arc ne va pas dans une boite de Shulker." */
    public static String noShulker(String use) {
        return refused(use, "dans une boîte de Shulker");
    }

    private static String refused(String use, String where) {
        Item it = item(use);
        return "<red>" + it.yours() + (it.plural() ? " ne vont pas " : " ne va pas ") + where + ".";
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
