package com.kiokouwhite.crossfight.hud;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Ecrit un custom HUD : le texte a envoyer dans la barre d'action, dans la police du HUD (crossfight:custom_hud1 ou 2),
 * pour un etat du joueur. Chaque image est un caractere ; entre deux, une espace (positive ou negative) amene le curseur
 * au bord gauche de la suivante, et la derniere le ramene a zero : le texte a une largeur nulle, le client le fait donc
 * partir du milieu de l'ecran, et toutes les positions de la table (hud.txt) se comptent depuis ce milieu.
 * Du Java pur : {@link #main} ecrit des etats d'essai pour tools/hud_apercu.py, qui les dessine comme le client.
 */
public final class HudCompose {

    /**
     * Ce que le HUD montre. air : -1 hors de l'eau, sinon la part d'air restante (0 a 1). charge : l'ultime, de 0 a 100.
     * glow : la lueur de l'ultime pret est allumee (elle clignote).
     */
    public record State(String character, double health, double maxHealth, double absorption, int food, double armor,
                        double air, double xp, int level, double charge, boolean ready, boolean glow) { }

    private final HudLayout layout;
    private final HudLayout.Hud hud;
    /** Les braises de la vie de ce joueur (null : la vie sans animation). */
    private final HudEmbers embers;
    private final StringBuilder out = new StringBuilder(192);
    private int cursor;

    private HudCompose(HudLayout layout, HudLayout.Hud hud, HudEmbers embers) {
        this.layout = layout;
        this.hud = hud;
        this.embers = embers != null && embers.drawing(hud) ? embers : null;
    }

    /** Le texte du custom HUD n (1 ou 2) pour cet etat ; vide si la table ne le connait pas. */
    public static String compose(HudLayout layout, int n, State s) {
        return compose(layout, n, s, null);
    }

    /** Le meme, avec les braises de la vie (avancees d'un tick par {@link HudEmbers#step} avant). */
    public static String compose(HudLayout layout, int n, State s, HudEmbers embers) {
        HudLayout.Hud hud = layout.hud(n);
        if (hud == null) return "";
        HudCompose c = new HudCompose(layout, hud, embers);
        if (n == 1) c.first(s); else c.second(s);
        c.move(0);
        return c.out.toString();
    }

    /** Des espaces de la police du HUD qui avancent de d pixels en tout (d negatif : elles reculent). */
    public static String spaces(HudLayout layout, int d) {
        StringBuilder sb = new StringBuilder(2);
        while (d != 0) {
            int step = Math.max(-layout.spaceMax, Math.min(layout.spaceMax, d));
            sb.append((char) (layout.space0 + step));
            d -= step;
        }
        return sb.toString();
    }

    // ---- le custom HUD 1 : la tete au milieu, la vie a gauche, la faim a droite ----

    private void first(State s) {
        image("fond", 0);
        health(s);
        bar("faim", "faim", s.food() / 20.0);
        image("dessus", 0);
        head(s.character());
        if (s.armor() > 0) { image("armure", 0); bar("armure", "armure", s.armor() / 20.0); }
        if (s.air() >= 0) { image("air", 0); bar("air", "air", s.air()); }
        bar("xp", "xp", s.xp());
        level(s.level());
        sparks();
    }

    // ---- le custom HUD 2 : la tete a gauche dans l'anneau de vie, l'anneau de l'ultime et son orbe a droite ----

    private void second(State s) {
        if (s.ready() && s.glow()) image("lueur", 0);
        image("fond", 0);
        health(s);
        bar("faim", "faim", s.food() / 20.0);
        bar("ult", "ult", s.ready() ? 1 : s.charge() / 100.0);
        head(s.character());
        if (s.armor() > 0) { image("armure", 0); bar("armure", "armure", s.armor() / 20.0); }
        image("orbe", s.ready() ? 20 : Math.max(0, Math.min(19, (int) (s.charge() / 5))));
        if (s.air() >= 0) {
            // L'air se range au-dessus de l'armure, ou a sa place quand il n'y en a pas.
            String air = s.armor() > 0 ? "air4" : "air0";
            image(air, 0);
            bar(air, air, s.air());
        }
        bar("xp", "xp", s.xp());
        level(s.level());
        sparks();
        // Le haut de la tete qui depasse de l'anneau passe par-dessus tout le reste.
        image("tete_haut." + s.character(), 0);
    }

    // ---- les pieces ----

    private void move(int x) {
        out.append(spaces(layout, x - cursor));
        cursor = x;
    }

    private void glyph(int x, int advance, int code) {
        move(x);
        out.appendCodePoint(code);
        cursor += advance;
    }

    private void image(String name, int variant) {
        List<HudLayout.Tile> tiles = hud.images.get(name);
        if (tiles == null) return;
        for (HudLayout.Tile t : tiles) glyph(t.x(), t.advance(), t.code() + Math.max(0, Math.min(t.variants() - 1, variant)));
    }

    private void head(String character) {
        String name = "tete." + character;
        image(hud.images.containsKey(name) ? name : "tete.defaut", 0);
    }

    /** Le remplissage d'une barre, en pixels de son trace : rien a zero, tout a un, et jamais l'un des deux entre. */
    static int fill(HudLayout.Bar bar, double part) {
        if (!(part > 0)) return 0;
        if (part >= 1) return bar.length;
        return Math.max(1, Math.min(bar.length - 1, (int) Math.round(part * bar.real)));
    }

    private void bar(String name, String series, double part) {
        HudLayout.Bar bar = hud.bars.get(name);
        if (bar == null) return;
        int f = fill(bar, part);
        filled(bar, series, f);
        cap(bar, "f_" + series, f);
    }

    /** Les troncons pleins, puis celui ou le remplissage s'arrete. */
    private void filled(HudLayout.Bar bar, String series, int f) {
        List<HudLayout.Zone> zones = bar.series.get(series);
        if (zones == null || f <= 0) return;
        for (HudLayout.Zone z : zones) {
            if (f <= z.s0()) continue;
            glyph(z.x(), z.advance(), z.code() + Math.min(f, z.s1()) - z.s0() - 1);
        }
    }

    /**
     * Le bout clair du remplissage, la ou il s'arrete : une seule image, celle du troncon qui contient f (les series
     * « f_... » de la table ; une barre qui n'en a pas n'a pas de bout clair).
     */
    private void cap(HudLayout.Bar bar, String series, int f) {
        List<HudLayout.Zone> zones = bar.series.get(series);
        if (zones == null || f <= 0) return;
        for (HudLayout.Zone z : zones) {
            if (f > z.s0() && f <= z.s1()) { glyph(z.x(), z.advance(), z.code() + f - z.s0() - 1); return; }
        }
    }

    private void mark(HudLayout.Bar bar, String series, int at) {
        List<HudLayout.Zone> zones = bar.series.get(series);
        if (zones == null) return;
        for (HudLayout.Zone z : zones) {
            if (at >= z.s0() && at < z.s1()) { glyph(z.x(), z.advance(), z.code() + at - z.s0()); return; }
        }
    }

    /**
     * La vie : chauffee a blanc sous un quart, son eclat la ou elle s'arrete, et un trait entre deux coeurs (tous les
     * deux points de vie ; moins de traits quand les coeurs sont trop nombreux pour les separer). Le trait qui ferme un
     * coeur plein porte lui aussi un eclat. L'absorption se pose en dernier, en dore sur la moitie exterieure, avec
     * ses propres traits. Avec les braises, le remplissage s'arrete a la vie pleine d'un seul tenant ; chaque tranche
     * au-dela qui brule, se rallume ou reste pleine a son image, sous les traits.
     */
    private void health(State s) {
        HudLayout.Bar bar = hud.bars.get("vie");
        if (bar == null) return;
        double max = Math.max(1, s.maxHealth());
        double part = s.health() / max;
        int f = embers == null ? fill(bar, part) : embers.prefix();
        // La vie basse se voit sur la vie montree : tant que la perte n'a pas fini de bruler sous le quart, elle reste rouge.
        boolean low = part <= 0.25 && f <= fill(bar, 0.25);
        filled(bar, low ? "bas" : "vie", f);
        cap(bar, low ? "f_bas" : "f_vie", f);
        if (embers != null) {
            for (int k = f; k < bar.length; k++) {
                int look = embers.look(k);
                if (look == HudEmbers.EMPTY) continue;
                if (look == HudEmbers.FULL) look = low ? HudEmbers.PLAIN_LOW : HudEmbers.PLAIN;
                else if (look == HudEmbers.BACK && low) look = HudEmbers.BACK_LOW;
                int code = embers.code(k, look);
                if (code >= 0) glyph(bar.slices[k].x(), bar.slices[k].advance(), code);
            }
        }
        double heart = bar.real * 2 / max;
        int step = Math.max(1, (int) Math.ceil(4 / heart));
        for (int k = step; k * 2 < max; k += step) {
            int at = (int) Math.round(k * heart);
            if (at <= 0 || at >= bar.length) continue;
            mark(bar, at <= f ? (low ? "t_bas" : "t_vie") : "t_vide", at);
        }
        if (s.absorption() <= 0) return;
        int gold = fill(bar, s.absorption() / max);
        filled(bar, "or", gold);
        for (int k = step; k * 2 < max; k += step) {
            int at = (int) Math.round(k * heart);
            if (at > 0 && at < bar.length && at <= gold) mark(bar, "t_or", at);
        }
    }

    /** Les etincelles des braises. */
    private void sparks() {
        if (embers == null) return;
        for (int i = 0; i < embers.sparkCount(); i++) glyph(embers.sparkGlyph(i, 0), embers.sparkGlyph(i, 1), embers.sparkGlyph(i, 2));
    }

    /** Le niveau d'experience, centre sur le milieu de l'ecran, au quart de pixel pres. */
    private void level(int level) {
        HudLayout.Digits d = hud.digits;
        if (d == null || level <= 0) return;
        String text = Integer.toString(level);
        int total = 0;
        for (int i = 0; i < text.length(); i++) total += d.widths()[text.charAt(i) - '0'];
        int pen = -(total / 2);
        for (int i = 0; i < text.length(); i++) {
            int c = text.charAt(i) - '0';
            int x = Math.floorDiv(pen, 4), k = pen - 4 * x;
            glyph(x - d.margin(), d.advance(), d.code() + 10 * k + c);
            pen += d.widths()[c];
        }
    }

    // ---- l'essai a la main ----

    /**
     * java -cp build/classes/java/main com.kiokouwhite.crossfight.hud.HudCompose src/main/resources/hud.txt
     * src/main/resources/hud_largeurs.txt : ecrit, pour quelques etats, une ligne « nom, police, points de code » que
     * tools/hud_apercu.py dessine comme le client. Avec « braises » en troisieme argument : les images des braises,
     * une par tick (tools/hud_braises.py en fait un GIF).
     */
    public static void main(String[] args) throws Exception {
        HudLayout layout;
        try (BufferedReader in = Files.newBufferedReader(Path.of(args[0]), StandardCharsets.UTF_8)) { layout = HudLayout.read(in); }
        HudWidths widths;
        try (BufferedReader in = Files.newBufferedReader(Path.of(args[1]), StandardCharsets.UTF_8)) { widths = HudWidths.read(in); }
        List<String[]> lines = new ArrayList<>();
        if (args.length > 2 && args[2].equals("braises")) {
            embers(layout, lines);
            print(lines);
            return;
        }
        for (int n = 1; n <= 2; n++) {
            String font = "crossfight:custom_hud" + n, tag = "hud" + n + "_";
            State model = new State("ruby", 15, 20, 0, 16, 12, -1, 0.62, 30, 80, false, false);
            lines.add(new String[]{tag + "modele", font, compose(layout, n, model)});
            lines.add(new String[]{tag + "plein", font, compose(layout, n, new State("ruby", 20, 20, 0, 20, 20, -1, 1, 100, 100, true, true))});
            lines.add(new String[]{tag + "pret_sans_lueur", font, compose(layout, n, new State("ruby", 20, 20, 0, 20, 0, -1, 0, 0, 100, true, false))});
            lines.add(new String[]{tag + "vide", font, compose(layout, n, new State("ruby", 0, 20, 0, 0, 0, -1, 0, 0, 0, false, false))});
            lines.add(new String[]{tag + "bas", font, compose(layout, n, new State("ruby", 5, 20, 0, 6, 20, 0.6, 0.1, 7, 35, false, false))});
            lines.add(new String[]{tag + "absorption", font, compose(layout, n, new State("ruby", 20, 20, 8, 20, 7, -1, 0.33, 1, 55, false, false))});
            lines.add(new String[]{tag + "eau_sans_armure", font, compose(layout, n, new State("ruby", 13, 20, 0, 17, 0, 0.3, 0.5, 12, 5, false, false))});
            lines.add(new String[]{tag + "seize_coeurs", font, compose(layout, n, new State("ruby", 23, 32, 0, 11, 3, -1, 0.9, 45, 99, false, false))});
            lines.add(new String[]{tag + "soixante_coeurs", font, compose(layout, n, new State("ruby", 77, 120, 0, 20, 0, -1, 0, 0, 0, false, false))});
            lines.add(new String[]{tag + "un_point", font, compose(layout, n, new State("ruby", 0.4, 20, 0, 1, 1, 0.01, 0.004, 3, 1, false, false))});
            for (String name : new TreeSet<>(layout.hud(n).images.keySet())) {
                if (!name.startsWith("tete.")) continue;
                String id = name.substring(5);
                lines.add(new String[]{tag + "tete_" + id, font, compose(layout, n, new State(id, 15, 20, 0, 16, 12, -1, 0.62, 30, 80, false, false))});
            }
            // Un message par-dessus le HUD, centre par le plugin : la police du texte hausse pour le HUD 1. Le second
            // porte les signes que la police du jeu ne redessine pas (tools/build_hud.py les dessine pour le texte hausse).
            String[][] messages = {{"message", "Dash pret - Contre 12 s"},
                    {"message_signes", "Crescent \u25cf\u25cf\u25cf 2 \u2665 \u221e \u258c\u258c\u258c \ud83d\udde1 \u276f \u25c9 \u276e \u27b6\u27b6"}};
            for (String[] m : messages) {
                int w = widths.width("minecraft:default", m[1], false), h = w / 2;
                lines.add(new String[]{tag + m[0], font, compose(layout, n, model) + spaces(layout, -h),
                        n == 1 ? "crossfight:custom_hud_texte" : "minecraft:default", m[1], font, spaces(layout, h - w)});
            }
        }
        print(lines);
    }

    /**
     * Les braises, image par image (un tick chacune) : des coups, une regeneration par demi-coeurs, une potion de soin
     * (« braise »), puis des changements qui se chevauchent et la vie basse (« melange »).
     */
    private static void embers(HudLayout layout, List<String[]> lines) {
        double[][][] scenes = {
                {{10, 15}, {50, 9}, {92, 10}, {117, 11}, {142, 12}, {170, 20}, {215, -1}},
                {{5, 12}, {11, 17}, {30, 20}, {34, 6}, {40, 4}, {60, 3}, {66, 9}, {70, 5}, {110, 20}, {150, -1}}};
        String[] names = {"braise", "melange"};
        for (int n = 1; n <= 2; n++) {
            String font = "crossfight:custom_hud" + n;
            for (int i = 0; i < scenes.length; i++) {
                HudEmbers e = new HudEmbers(4);
                double h = 20;
                int next = 0;
                for (int t = 0; ; t++) {
                    while (next < scenes[i].length && scenes[i][next][0] == t) h = scenes[i][next++][1];
                    if (h < 0) break;
                    State st = new State("ruby", h, 20, 0, 16, 12, -1, 0.62, 30, 80, false, false);
                    e.step(layout.hud(n), h, 20, t);
                    lines.add(new String[]{String.format("hud%d_%s_%03d", n, names[i], t), font, compose(layout, n, st, e)});
                }
            }
        }
    }

    private static void print(List<String[]> lines) {
        StringBuilder sb = new StringBuilder();
        for (String[] line : lines) {
            sb.append(line[0]);
            for (int i = 1; i < line.length; i += 2) {
                sb.append('\t').append(line[i]).append('\t');
                int[] codes = line[i + 1].codePoints().toArray();
                for (int j = 0; j < codes.length; j++) sb.append(j > 0 ? "," : "").append(Integer.toHexString(codes[j]));
            }
            sb.append('\n');
        }
        System.out.print(sb);
    }
}
