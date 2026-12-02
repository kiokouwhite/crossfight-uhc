package com.kiokouwhite.crossfight.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les accents des textes du jeu. Le code ecrit ses textes sans accents ; ils leur sont rendus au moment d'afficher
 * (Msg.mm), avec le dictionnaire du guide (tools/build_guide.py, ACCENTS, copie dans accents.txt par tools/build_pack.py).
 * Sont laisses tels quels : les balises MiniMessage, une commande et ses deux mots suivants (« /cf demo embleme » doit
 * rester ce que le joueur tape), les mots colles a un chiffre ou a un tiret bas, et les pseudos des joueurs en ligne.
 */
public final class Accents {

    private Accents() {}

    private static final Map<String, String> WORDS = new HashMap<>();
    private static final Map<String, String> CACHE = new LinkedHashMap<>(256, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 4096; }
    };
    /** Le « a » preposition : devant une distance, un article ou « moins », c'est « à ». */
    private static final Pattern A = Pattern.compile("\\b([Aa]) (?=(moins|tous|toutes|tout|l'|la |le |les |\\d+|son |sa |ses |chaque|cote|côté|travers|leur|partir|nouveau|usage|portée|distance|peine|elle|lui|eux|vie|mort|droite|gauche|terre|hauteur|volonté|jamais)\\b)");
    private static final Pattern WORD = Pattern.compile("[A-Za-z]+");

    static {
        try (var in = Accents.class.getResourceAsStream("/accents.txt")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    int eq = line.indexOf('=');
                    if (eq > 0) WORDS.put(line.substring(0, eq), line.substring(eq + 1));
                }
            }
        } catch (Exception ignored) { }
    }

    /** Le texte, ses accents rendus. */
    public static String fix(String text) {
        if (text == null || text.isEmpty() || WORDS.isEmpty()) return text;
        synchronized (CACHE) {
            String done = CACHE.get(text);
            if (done != null) return done;
        }
        StringBuilder out = new StringBuilder(text.length() + 8);
        int i = 0, n = text.length(), skip = 0;
        while (i < n) {
            char c = text.charAt(i);
            if (c == '<') {                                   // une balise : telle quelle
                int end = text.indexOf('>', i);
                if (end < 0) { out.append(text, i, n); break; }
                out.append(text, i, end + 1);
                i = end + 1;
                continue;
            }
            if (!isLetter(c)) {
                // Une commande : elle et ses deux mots suivants restent ce que le joueur tape.
                if (c == '/' && i + 1 < n && isLetter(text.charAt(i + 1))) skip = 3;
                out.append(c);
                i++;
                continue;
            }
            int end = i;
            while (end < n && isLetter(text.charAt(end))) end++;
            String word = text.substring(i, end);
            boolean glued = (i > 0 && isGlue(text.charAt(i - 1))) || (end < n && isGlue(text.charAt(end)));
            if (skip > 0) { skip--; out.append(word); }
            else if (glued || isPlayer(word)) out.append(word);
            else out.append(accent(word));
            i = end;
        }
        String fixed = aRule(out.toString());
        synchronized (CACHE) { CACHE.put(text, fixed); }
        return fixed;
    }

    private static boolean isLetter(char c) { return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'); }
    private static boolean isGlue(char c) { return c == '_' || (c >= '0' && c <= '9') || c > 127; }

    private static boolean isPlayer(String word) {
        for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().equalsIgnoreCase(word)) return true;
        return false;
    }

    private static String accent(String word) {
        String r = WORDS.get(word.toLowerCase(java.util.Locale.ROOT));
        if (r == null) return word;
        if (word.length() > 1 && word.equals(word.toUpperCase(java.util.Locale.ROOT))) return r.toUpperCase(java.util.Locale.FRENCH);
        return java.lang.Character.isUpperCase(word.charAt(0)) ? java.lang.Character.toUpperCase(r.charAt(0)) + r.substring(1) : r;
    }

    /** « a moins de », « a 10 blocs » : hors des balises, le « a » devient « à ». */
    private static String aRule(String text) {
        Matcher m = A.matcher(text);
        if (!m.find()) return text;
        StringBuilder sb = new StringBuilder();
        m.reset();
        while (m.find()) {
            // Pas dans une balise (entre un < et son >).
            int open = text.lastIndexOf('<', m.start()), close = text.lastIndexOf('>', m.start());
            m.appendReplacement(sb, open > close ? Matcher.quoteReplacement(m.group()) : (m.group(1).equals("A") ? "À " : "à "));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
