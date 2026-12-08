package com.kiokouwhite.crossfight.game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Les calculs de « /cf test <lieu> » (la pose d'un seul lieu, tout de suite, pour l'essayer : game/Structures.java,
 * rush) : quel lieu l'admin a nomme, si un lieu deja pose est dans la bordure, combien de chunks par tranche, et ce
 * qu'il reste a attendre. Rien ici ne touche au serveur.
 */
public final class Rush {

    private Rush() { }

    /** Chunks de la map traites par tranche pour le lieu qu'un admin attend, si la configuration ne dit rien. */
    public static final int FAST = 6;

    /** Les sous-modes de /cf test, et leurs autres noms : un debut de mot qui en designe un aussi ne designe pas un lieu. */
    public static final List<String> MODES = List.of("duo", "third-person", "duo-third-person", "selection", "arbre", "omori", "enigme");
    public static final List<String> ALIASES = List.of("arbres", "foret", "3p", "duo-3p");

    /** Lettres qu'il faut au moins pour designer un lieu par le debut de son nom : une faute de frappe ne pose rien. */
    public static final int PREFIX = 3;

    /**
     * Le lieu que designe ce mot parmi ceux du serveur : son nom exact, sinon le seul dont le nom commence ainsi
     * (« mond » pour mondstadt ; trois lettres au moins, et aucun mode de test ne commence pareil), sinon null. Les
     * tirets valent des soulignes, la casse ne compte pas.
     */
    public static String resolve(String word, Collection<String> names) {
        if (word == null) return null;
        String w = word.toLowerCase(Locale.ROOT).replace('-', '_');
        if (w.isEmpty()) return null;
        if (names.contains(w)) return w;
        if (w.length() < PREFIX) return null;
        for (String mode : MODES) if (mode.replace('-', '_').startsWith(w)) return null;
        for (String mode : ALIASES) if (mode.replace('-', '_').startsWith(w)) return null;
        String found = null;
        for (String n : names) {
            if (!n.startsWith(w)) continue;
            if (found != null) return null;
            found = n;
        }
        return found;
    }

    /** Les lieux que propose la completion pour ce debut de mot, dans l'ordre alphabetique. */
    public static List<String> complete(String start, Collection<String> names) {
        String w = start == null ? "" : start.toLowerCase(Locale.ROOT).replace('-', '_');
        List<String> out = new ArrayList<>();
        for (String n : names) if (n.startsWith(w)) out.add(n);
        out.sort(null);
        return out;
    }

    /**
     * Vrai si un lieu pose (son coin, sa taille) est dans une bordure de ce rayon, centree sur l'origine : son centre y
     * est. Un lieu pose avec une bordure plus grande, puis laisse dehors, ne se visite pas : on y meurt.
     */
    public static boolean inside(int border, int x, int z, int sx, int sz) {
        int cx = x + sx / 2, cz = z + sz / 2;
        return Math.abs(cx) <= border && Math.abs(cz) <= border;
    }

    /** Chunks par tranche : {@code fast} pour le lieu attendu (borne de 1 a 16), {@code normal} pour les autres. */
    public static int batch(boolean urgent, int normal, int fast) {
        return urgent ? Math.max(normal, Math.min(16, fast)) : normal;
    }

    /** L'avancement d'une pose, de 0 a 100 (100 seulement quand tout est fait). */
    public static int percent(int done, int total) {
        if (total <= 0 || done >= total) return 100;
        return Math.max(0, Math.min(99, (int) (100L * done / total)));
    }

    /**
     * Les secondes qu'il reste, d'apres le temps mis pour les chunks faits depuis le debut ({@code from} : ceux qui
     * l'etaient deja, a la reprise d'une pose). -1 tant que rien n'a ete fait : on ne sait pas encore.
     */
    public static int eta(int from, int done, int total, long elapsedMs) {
        if (done >= total) return 0;
        int made = done - from;
        if (made <= 0 || elapsedMs <= 0) return -1;
        return (int) Math.ceil(elapsedMs / 1000.0 * (total - done) / made);
    }

    /** « encore 12 s », « encore 1 min 05 », ou rien si l'on ne sait pas. */
    public static String left(int seconds) {
        if (seconds < 0) return "";
        if (seconds < 60) return "encore " + Math.max(1, seconds) + " s";
        return "encore " + seconds / 60 + " min " + String.format(Locale.ROOT, "%02d", seconds % 60);
    }
}
