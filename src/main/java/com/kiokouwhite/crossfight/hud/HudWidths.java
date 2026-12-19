package com.kiokouwhite.crossfight.hud;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * L'avance des caracteres que le plugin ecrit dans la barre d'action (hud_largeurs.txt, ecrit par tools/build_hud.py) :
 * un message montre avec un custom HUD doit etre centre par le plugin, qui a donc besoin de sa largeur a l'ecran.
 * Du Java pur, comme HudLayout.
 */
public final class HudWidths {

    /** L'avance d'un caractere que la table ne connait pas : celle d'une lettre ordinaire. */
    public static final int UNKNOWN = 6;

    private final Map<String, Map<Integer, Integer>> fonts = new HashMap<>();

    public static HudWidths read(BufferedReader in) throws IOException {
        HudWidths widths = new HudWidths();
        for (String line; (line = in.readLine()) != null; ) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] t = line.split("\\s+");
            if (t.length != 3) continue;
            widths.fonts.computeIfAbsent(t[0], k -> new HashMap<>()).put(Integer.parseInt(t[1], 16), Integer.parseInt(t[2]));
        }
        return widths;
    }

    /** L'avance d'un caractere dans une police, ou null si la table ne le connait pas. */
    public Integer advance(String font, int code) {
        Map<Integer, Integer> table = fonts.get(font);
        return table == null ? null : table.get(code);
    }
    /** La largeur d'un texte dans une police, en pixels d'interface ; en gras, chaque caractere avance d'un pixel de plus. */
    public int width(String font, CharSequence text, boolean bold) {
        Map<Integer, Integer> table = fonts.get(font);
        int[] total = {0};
        text.codePoints().forEach(c -> {
            Integer advance = table == null ? null : table.get(c);
            total[0] += (advance == null ? UNKNOWN : advance) + (bold ? 1 : 0);
        });
        return total[0];
    }
}
