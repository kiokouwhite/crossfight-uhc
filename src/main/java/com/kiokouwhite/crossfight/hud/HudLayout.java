package com.kiokouwhite.crossfight.hud;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La table des custom HUD (hud.txt, ecrite par tools/build_hud.py) : pour chaque HUD, ou poser chaque image, et quels
 * caracteres de sa police dessinent chaque etat d'une barre. Du Java pur (pas de Bukkit) : HudCompose s'en sert aussi
 * lance a la main, pour l'apercu de tools/hud_apercu.py.
 */
public final class HudLayout {

    /** Une tuile d'image : son bord gauche (en pixels d'interface depuis le milieu de l'ecran), son avance, son caractere. */
    public record Tile(int x, int advance, int code, int variants) { }

    /** Un troncon de barre, de s0 a s1 le long de son trace : un caractere par pixel de remplissage, ou par trait. */
    public record Zone(int s0, int s1, int x, int advance, int code) { }

    /**
     * Une tranche de barre pour les braises (hud/HudEmbers) : les pixels qui se remplissent entre k et k + 1, a poser en
     * x ; dans l'etat i de {@link Bar#states}, le caractere code + i. (ax, ay) et (bx, by) : ses deux bouts, en travers
     * de la jauge ; les etincelles partent d'entre les deux.
     */
    public record Slice(int x, int advance, int code, double ax, double ay, double bx, double by) { }

    public static final class Bar {
        public final int length;
        public final double real;
        public final Map<String, List<Zone>> series = new HashMap<>();
        /** Les etats des tranches, dans l'ordre de leurs caracteres ; slices[k] : la tranche k (null : elle n'a aucun pixel). */
        public List<String> states = List.of();
        public Slice[] slices;
        Bar(int length, double real) { this.length = length; this.real = real; }
    }

    /**
     * Une bande d'etincelles, de y0 a y0 + 8 : le carre d'un pixel dont le coin bas gauche est en (x + o / 2, y0 + q / 2)
     * (q de 0 a 15, o de 0 a 1), de couleur c (0 doree, 1 jaune, 2 orange), vive (a = 0) ou qui s'eteint (a = 1, un ton
     * plus bas), est le caractere code + 32 (2 c + a) + 2 q + o, pose en x.
     */
    public record Sparks(int y0, int advance, int code) { }

    /** Les chiffres du niveau : chaque chiffre en 4 versions decalees d'un quart de pixel ; widths en quarts de pixel. */
    public record Digits(int margin, int advance, int code, int[] widths) { }

    public static final class Hud {
        public final Map<String, List<Tile>> images = new HashMap<>();
        public final Map<String, Bar> bars = new HashMap<>();
        public final List<Sparks> sparks = new ArrayList<>();
        public Digits digits;
    }

    /** Le caractere qui avance de 0, et l'avance la plus grande (dans les deux sens) : space0 + d avance de d. */
    public int space0 = 0xE200, spaceMax = 512;
    private final Map<Integer, Hud> huds = new HashMap<>();

    public Hud hud(int n) { return huds.get(n); }

    public static HudLayout read(BufferedReader in) throws IOException {
        HudLayout layout = new HudLayout();
        Hud hud = null;
        for (String line; (line = in.readLine()) != null; ) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] t = line.split("\\s+");
            switch (t[0]) {
                case "e" -> { layout.space0 = Integer.parseInt(t[1], 16); layout.spaceMax = Integer.parseInt(t[2]); }
                case "h" -> layout.huds.put(Integer.parseInt(t[1]), hud = new Hud());
                case "i" -> need(hud).images.computeIfAbsent(t[1], k -> new ArrayList<>())
                        .add(new Tile(Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4], 16), Integer.parseInt(t[5])));
                case "b" -> need(hud).bars.put(t[1], new Bar(Integer.parseInt(t[2]), Double.parseDouble(t[3])));
                case "z" -> {
                    Bar bar = need(hud).bars.get(t[1]);
                    if (bar == null) throw new IOException("barre inconnue : " + line);
                    bar.series.computeIfAbsent(t[2], k -> new ArrayList<>())
                            .add(new Zone(Integer.parseInt(t[3]), Integer.parseInt(t[4]), Integer.parseInt(t[5]), Integer.parseInt(t[6]), Integer.parseInt(t[7], 16)));
                }
                case "T" -> {
                    Bar bar = need(hud).bars.get(t[1]);
                    if (bar == null) throw new IOException("barre inconnue : " + line);
                    bar.states = List.of(t).subList(2, t.length);
                    bar.slices = new Slice[bar.length];
                }
                case "t" -> {
                    Bar bar = need(hud).bars.get(t[1]);
                    if (bar == null || bar.slices == null) throw new IOException("tranche avant son « T » : " + line);
                    int k = Integer.parseInt(t[2]);
                    if (k >= 0 && k < bar.length)
                        bar.slices[k] = new Slice(Integer.parseInt(t[3]), Integer.parseInt(t[4]), Integer.parseInt(t[5], 16),
                                Double.parseDouble(t[6]), Double.parseDouble(t[7]), Double.parseDouble(t[8]), Double.parseDouble(t[9]));
                }
                case "p" -> need(hud).sparks.add(new Sparks(Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3], 16)));
                case "n" -> {
                    int[] widths = new int[10];
                    for (int c = 0; c < 10; c++) widths[c] = Integer.parseInt(t[4 + c]);
                    need(hud).digits = new Digits(Integer.parseInt(t[1]), Integer.parseInt(t[2]), Integer.parseInt(t[3], 16), widths);
                }
                default -> { }
            }
        }
        return layout;
    }

    private static Hud need(Hud hud) throws IOException {
        if (hud == null) throw new IOException("ligne avant le premier « h »");
        return hud;
    }
}
