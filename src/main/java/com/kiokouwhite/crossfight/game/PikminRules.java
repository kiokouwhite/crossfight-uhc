package com.kiokouwhite.crossfight.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Les chiffres des Pikmin de Forest of Hope (game/Pikmin.java), sans Bukkit : ils se testent (PikminRulesTest).
 *
 * Une depouille d'adversaire donnee a l'Oignon rend de 2 a 5 Pikmin, chacun rouge, jaune ou bleu au hasard. Lance, un
 * Pikmin s'accroche a l'ennemi qu'il touche et le mord une fois par seconde, cinq secondes durant, puis se detache :
 *   rouge  0,2 coeur par morsure (le double)
 *   jaune  0,1 coeur ; lance deux fois plus loin, et il s'accroche a qui il frole
 *   bleu   0,05 coeur (la moitie) ; l'eau ne le detache pas
 * L'eau (y entrer, ou en verser a ses pieds) detache les rouges et les jaunes.
 *
 * Les stades, comme dans Pikmin : feuille, bourgeon, fleur. Chaque stade double la morsure. Les Pikmin d'un joueur,
 * d'une couleur et d'un stade, grandissent ensemble : chaque fois qu'ils ont inflige 10 coeurs (les feuilles) ou
 * 20 coeurs (les bourgeons), l'un d'eux passe au stade suivant.
 */
public final class PikminRules {

    private PikminRules() {}

    /** Les trois Pikmin : leur identifiant (sur l'objet), leur nom, sa couleur dans les textes. */
    public enum Kind {
        ROUGE("rouge", "Pikmin rouge", "red"), JAUNE("jaune", "Pikmin jaune", "yellow"), BLEU("bleu", "Pikmin bleu", "aqua");

        private final String id, label, colour;

        Kind(String id, String label, String colour) { this.id = id; this.label = label; this.colour = colour; }

        public String id() { return id; }
        public String label() { return label; }
        public String colour() { return colour; }

        /** Le Pikmin de cet identifiant ("rouge", "jaune", "bleu"), ou null. */
        public static Kind of(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            return null;
        }
    }

    /**
     * Les trois stades d'un Pikmin, d'apres ce qu'il porte sur la tete : son identifiant (sur l'objet ; la feuille n'en
     * a pas), et ce que son nom ajoute ("Pikmin rouge a bourgeon").
     */
    public enum Stage {
        FEUILLE("feuille", ""), BOURGEON("bourgeon", " à bourgeon"), FLEUR("fleur", " à fleur");

        private final String id, suffix;

        Stage(String id, String suffix) { this.id = id; this.suffix = suffix; }

        public String id() { return id; }
        public String suffix() { return suffix; }

        /** Le stade suivant, ou null pour la fleur. */
        public Stage next() {
            return this == FLEUR ? null : values()[ordinal() + 1];
        }

        /** Par combien ce stade multiplie la morsure : 1, 2, 4. */
        public int factor() {
            return 1 << ordinal();
        }

        /** Le stade de cet identifiant ; la feuille pour un objet qui n'en porte pas. */
        public static Stage of(String id) {
            for (Stage g : values()) if (g.id.equals(id)) return g;
            return FEUILLE;
        }
    }

    /** Ce que rend une depouille : de 2 a 5 Pikmin. */
    public static final int MIN = 2, MAX = 5;
    /** Une morsure ordinaire, en points de vie (2 = 1 coeur) : 0,1 coeur. */
    public static final double BITE = 0.2;
    /**
     * Ce que les Pikmin d'un stade doivent infliger, en points de vie, pour que l'un d'eux passe au suivant : 10 coeurs
     * pour une feuille, 20 pour un bourgeon (qui mord deux fois plus fort : autant de morsures).
     */
    public static final double BUD = 20, FLOWER = 40;
    /** Un Pikmin mord toutes les secondes, et tient cinq secondes. */
    public static final int BITE_TICKS = 20, HOLD_TICKS = 100;
    /** La vitesse d'un lancer ordinaire (blocs par tick) : une vingtaine de blocs au plus loin. */
    public static final double THROW = 0.9;
    /** Le sifflet d'Anna : il rappelle les Pikmin a cette distance (en blocs), et se recharge en tant de secondes. */
    public static final int WHISTLE_RANGE = 32, WHISTLE_WAIT = 5;
    /** La hauteur d'ou part un lancer (les yeux, un peu en dessous), la pesanteur et le frein de l'air d'un objet lance. */
    static final double HAND = 1.52, GRAVITY = 0.03, DRAG = 0.99;

    /** Combien de Pikmin rend une depouille : de 2 a 5 ; toujours 5 si le lieu est renforce, 2 s'il est affaibli. */
    public static int count(Random r, int mood) {
        if (mood > 0) return MAX;
        if (mood < 0) return MIN;
        return MIN + r.nextInt(MAX - MIN + 1);
    }

    /** Les Pikmin d'une depouille : chacun rouge, jaune ou bleu au hasard. */
    public static List<Kind> hatch(Random r, int mood) {
        List<Kind> out = new ArrayList<>();
        Kind[] all = Kind.values();
        for (int n = count(r, mood); n > 0; n--) out.add(all[r.nextInt(all.length)]);
        return out;
    }

    /** Une morsure de ce Pikmin, en points de vie : le double pour le rouge, la moitie pour le bleu. */
    public static double bite(Kind k) {
        return switch (k) {
            case ROUGE -> 2 * BITE;
            case JAUNE -> BITE;
            case BLEU -> BITE / 2;
        };
    }

    /** Pareil a ce stade : le double pour un bourgeon, le quadruple pour une fleur. */
    public static double bite(Kind k, Stage g) {
        return bite(k) * g.factor();
    }

    /** Ce que les Pikmin de ce stade doivent infliger (points de vie) pour que l'un d'eux grandisse ; 0 pour la fleur. */
    public static double grow(Stage g) {
        return switch (g) {
            case FEUILLE -> BUD;
            case BOURGEON -> FLOWER;
            case FLEUR -> 0;
        };
    }

    /**
     * Combien de Pikmin de ce stade grandissent quand leur reserve (ce qu'ils ont inflige depuis la derniere fois, en
     * points de vie) en est la. Une morsure de 0,1 point cent fois de suite ne fait pas tout a fait 10 : on arrondit.
     */
    public static int grown(double pool, Stage g) {
        double need = grow(g);
        return need <= 0 ? 0 : (int) Math.floor((pool + 1e-6) / need);
    }

    /** Vrai si l'eau detache ce Pikmin (pas le bleu). */
    public static boolean washes(Kind k) {
        return k != Kind.BLEU;
    }

    /** Vrai si le Pikmin accroche depuis ce nombre de ticks mord a ce tick-ci : a 20, 40, 60, 80 et 100. */
    public static boolean bites(int ticks) {
        return ticks > 0 && ticks <= HOLD_TICKS && ticks % BITE_TICKS == 0;
    }

    /** Vrai s'il se detache de lui-meme : cinq secondes ont passe. */
    public static boolean lets(int ticks) {
        return ticks >= HOLD_TICKS;
    }

    /** Ce que fait un Pikmin laisse cinq secondes sur sa cible, en points de vie. */
    public static double total(Kind k) {
        return bite(k) * (HOLD_TICKS / BITE_TICKS);
    }

    /** Pareil a ce stade. */
    public static double total(Kind k, Stage g) {
        return total(k) * g.factor();
    }

    /** La vitesse du lancer de ce Pikmin : celle qui double la portee pour le jaune. */
    public static double speed(Kind k) {
        return speed(k, THROW);
    }

    /** Pareil, pour un lancer ordinaire de cette vitesse. */
    public static double speed(Kind k, double base) {
        return k == Kind.JAUNE ? twice(base) : base;
    }

    /**
     * Jusqu'ou le Pikmin accroche au-dela de sa cible, en blocs : le jaune s'accroche a qui il frole (trois quarts de
     * bloc autour du corps) ; les autres doivent le toucher.
     */
    public static double reach(Kind k) {
        return k == Kind.JAUNE ? 0.75 : 0;
    }

    /**
     * Ou retombe, sur un sol plat, un objet lance a cette vitesse et a cet angle au-dessus de l'horizon (en degres) : la
     * distance en blocs. Le jeu, a chaque tick : la pesanteur, le frein de l'air, puis le deplacement.
     */
    public static double range(double speed, double degrees) {
        double a = Math.toRadians(degrees), vx = speed * Math.cos(a), vy = speed * Math.sin(a), x = 0, y = HAND;
        for (int t = 0; t < 4000 && y > 0; t++) {
            vy -= GRAVITY;
            vx *= DRAG;
            vy *= DRAG;
            x += vx;
            y += vy;
        }
        return x;
    }

    /** La portee d'un lancer : le plus loin qu'il retombe, au meilleur angle. */
    public static double range(double speed) {
        double best = 0;
        for (int d = 0; d <= 60; d++) best = Math.max(best, range(speed, d));
        return best;
    }

    /** La vitesse qui double la portee d'un lancer (pas le double de la vitesse : la portee croit plus vite qu'elle). */
    public static double twice(double speed) {
        double want = 2 * range(speed), lo = speed, hi = 4 * speed;
        for (int i = 0; i < 50; i++) {
            double mid = (lo + hi) / 2;
            if (range(mid) < want) lo = mid; else hi = mid;
        }
        return (lo + hi) / 2;
    }

    // ------------------------------------------------------------------ les textes

    /** "0,2 cœur" : les points de vie en cœurs, comme on les lit dans le jeu. */
    public static String hearts(double health) {
        double h = health / 2;
        String s = h == Math.rint(h) ? String.valueOf((long) h) : String.valueOf(Math.round(h * 100) / 100.0).replace('.', ',');
        return s + (h >= 2 ? " cœurs" : " cœur");
    }

    /** "Pikmin rouge", "Pikmin rouge à bourgeon", "Pikmin rouge à fleur". */
    public static String label(Kind k, Stage g) {
        return k.label() + g.suffix();
    }

    /** "Pikmin rouges à bourgeon" : ceux d'une couleur et d'un stade, au pluriel (la feuille se dit ici). */
    public static String plural(Kind k, Stage g) {
        return k.label() + "s" + (g == Stage.FEUILLE ? " à feuille" : g.suffix());
    }

    /** Ce que l'objet dit d'un Pikmin a feuille, ligne a ligne. */
    public static List<String> lore(Kind k) {
        return lore(k, Stage.FEUILLE);
    }

    /** Ce que l'objet dit de ce Pikmin a ce stade, ligne a ligne. */
    public static List<String> lore(Kind k, Stage g) {
        List<String> out = new ArrayList<>();
        out.add("Clic droit : le lancer. Il s'accroche");
        out.add("à l'ennemi touché " + HOLD_TICKS / 20 + " secondes et le mord");
        out.add("de " + hearts(bite(k, g)) + " par seconde.");
        switch (k) {
            case ROUGE -> out.add("Rouge : il mord deux fois plus fort.");
            case JAUNE -> { out.add("Jaune : lancé deux fois plus loin,"); out.add("il s'accroche à qui il frôle."); }
            case BLEU -> { out.add("Bleu : l'eau ne le détache pas,"); out.add("mais il mord deux fois moins fort."); }
        }
        switch (g) {
            case FEUILLE -> {
                out.add("Feuille. Quand tes " + k.label() + "s");
                out.add("à feuille ont infligé " + hearts(BUD) + " à des");
                out.add("joueurs, l'un d'eux bourgeonne :");
                out.add("sa morsure double.");
            }
            case BOURGEON -> {
                out.add("Bourgeon : sa morsure est doublée.");
                out.add("Quand tes " + plural(k, g));
                out.add("ont infligé " + hearts(FLOWER) + " à des joueurs,");
                out.add("l'un d'eux fleurit : elle double encore.");
            }
            case FLEUR -> out.add("Fleur : sa morsure est quadruplée.");
        }
        return out;
    }

    /** Ce que son maitre lit quand un de ses Pikmin de ce stade grandit (balises MiniMessage). */
    public static String grew(Kind k, Stage from) {
        return "<green>Un de tes <" + k.colour() + ">" + plural(k, from) + "<green> "
                + (from == Stage.FEUILLE ? "bourgeonne : sa morsure double." : "fleurit : sa morsure double encore.");
    }

    /** "3 Pikmin rouges", "1 Pikmin bleu" : le compte d'une couleur. */
    public static String counted(Kind k, int n) {
        return n + " " + k.label() + (n > 1 ? "s" : "");
    }

    /** Ce qui sort de l'Oignon, en une phrase : "2 Pikmin rouges, 1 Pikmin jaune et 1 Pikmin bleu". */
    public static String summary(List<Kind> made) {
        List<String> parts = new ArrayList<>();
        for (Kind k : Kind.values()) {
            int n = 0;
            for (Kind m : made) if (m == k) n++;
            if (n > 0) parts.add("<" + k.colour() + ">" + counted(k, n) + "<white>");
        }
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " et " + parts.get(parts.size() - 1);
    }
}
