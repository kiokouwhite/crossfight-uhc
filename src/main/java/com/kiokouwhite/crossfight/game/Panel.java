package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Un tableau dresse dans le monde, que seul un joueur voit : des rectangles de couleur et des textes (des affichages de
 * texte) dans un plan tourne vers lui. Les positions se donnent en blocs depuis le milieu du tableau : u vers la droite
 * du joueur, v vers le haut. Le viseur est le point ou son regard coupe ce plan.
 */
abstract class Panel {

    /** Le fond d'un texte d'une espace, a l'echelle 1 : sa largeur et sa hauteur en blocs, et son debord vers la droite. */
    private static final double W0 = 0.125, H0 = 0.25, OFF = 0.0125;
    static final Color NONE = Color.fromARGB(0, 0, 0, 0);
    /** Les tailles de tableau qui ont leur fenetre dans le pack (tools/build_enigmes_franuka.py, meme ordre), a 32 points par bloc. */
    private static final double[][] WINDOWS = {{5.0, 3.2}, {3.6, 3.6}, {4.4, 3.5}, {5.0, 3.7}, {5.2, 3.6}};
    /** Les memes, pour les habillages des Echos (tools/build_enigmes_themes.py : SIZES, meme ordre). */
    static final double[][] THEMED_WINDOWS = {{5.0, 3.2}, {3.6, 3.6}, {4.4, 3.5}, {5.0, 3.7}, {5.2, 3.6}};
    /** Ou tombe le bas d'une image de la police, en points de l'image, sous le point ou l'affichage est pose. */
    private static final double DROP = -2;

    /** Avec le pack d'interface : la fenetre et les cases sont des images. Sinon : des rectangles bleu nuit. */
    final boolean drawn;
    /** L'habillage d'un Echo (ses couleurs, et avec le pack ses images), ou null : le tableau ordinaire. */
    final PuzzleTheme theme;
    /** La police des images du tableau : celle de l'habillage, ou celle du pack d'interface. */
    final String font;
    /** Les couleurs du tableau : une case vide, visee, pleine (doree), annulee, la piece qu'on tient, le fond d'une tuile sombre. */
    final Color empty, pointed, gold, faded, carried, dark;
    /** Ce qui est actif (le courant), la source, ce qui est reussi, ce qui est rate ou eteint, un fil au repos. */
    final Color accent, accent2, good, bad, wire;
    private final java.util.Map<java.util.UUID, net.kyori.adventure.text.Component> images = new java.util.HashMap<>();
    private final java.util.Map<java.util.UUID, int[]> sizes = new java.util.HashMap<>();
    /** Avec le pack : les textes sont dans sa police (celle du panneau de quete), pas dans celle du jeu. */
    final boolean lettered;

    final CrossfightPlugin plugin;
    final Player player;
    final Location centre;
    final Vector normal, right;
    final float yaw;
    final double width, height;
    final List<Entity> all = new ArrayList<>();
    /** La main qui suit le viseur (point()) : un tableau ou l'on ne vise rien s'en passe. */
    boolean hand = true;
    /** A quelle distance du fond du tableau se posent les textes (label()). */
    double labelDepth = 0.03;
    double cu, cv;
    boolean aimed;

    /** Le tableau se pose devant ce point (un pilier), tourne vers le joueur, son milieu deux blocs au-dessus du sol. */
    Panel(CrossfightPlugin plugin, Player player, Location pillar, double width, double height) {
        this(plugin, player, pillar, width, height, null);
    }

    /** Pareil, habille aux couleurs (et avec le pack, aux images) d'un Echo ; {@code theme} null : le tableau ordinaire. */
    Panel(CrossfightPlugin plugin, Player player, Location pillar, double width, double height, PuzzleTheme theme) {
        this.plugin = plugin;
        this.player = player;
        this.width = width;
        this.height = height;
        this.theme = theme;
        boolean pack = com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(player);
        this.font = theme != null ? "enigme_" + theme.id : "enigme";
        this.drawn = com.kiokouwhite.crossfight.util.Sounds.has("font." + font) && pack;
        // un habillage ecrit dans la police du jeu ; le tableau ordinaire, dans celle du panneau de quete (pack complet)
        this.lettered = theme == null && com.kiokouwhite.crossfight.util.Sounds.has("font.quete_texte") && pack;
        if (theme != null) {
            this.empty = theme.empty;
            this.pointed = theme.pointed;
            this.gold = theme.gold;
            this.faded = theme.faded;
            this.carried = theme.carried;
            this.dark = theme.dark;
            this.accent = theme.accent;
            this.accent2 = theme.accent2;
            this.good = theme.good;
            this.bad = theme.bad;
            this.wire = theme.wire;
        } else {
            this.empty = drawn ? Color.fromARGB(255, 226, 180, 158) : Color.fromARGB(255, 34, 40, 76);
            this.pointed = drawn ? Color.fromARGB(255, 255, 236, 214) : Color.fromARGB(255, 70, 80, 130);
            this.gold = drawn ? Color.fromARGB(255, 250, 184, 48) : Color.fromARGB(255, 246, 190, 60);
            this.faded = drawn ? Color.fromARGB(255, 150, 112, 96) : Color.fromARGB(255, 110, 92, 58);
            this.carried = drawn ? Color.fromARGB(255, 255, 132, 44) : Color.fromARGB(200, 255, 140, 40);
            this.dark = drawn ? Color.fromARGB(255, 84, 90, 140) : Color.fromARGB(255, 34, 40, 76);
            this.accent = Color.fromARGB(255, 255, 176, 56);
            this.accent2 = Color.fromARGB(255, 255, 140, 30);
            this.good = Color.fromARGB(255, 110, 240, 120);
            this.bad = Color.fromARGB(255, 200, 50, 60);
            this.wire = drawn ? Color.fromARGB(255, 206, 212, 242) : Color.fromARGB(255, 120, 130, 165);
        }
        Vector to = player.getLocation().toVector().subtract(pillar.toVector()).setY(0);
        if (to.lengthSquared() < 0.01) to = new Vector(0, 0, 1);
        this.normal = to.normalize();
        this.right = new Vector(normal.getZ(), 0, -normal.getX());
        this.centre = pillar.clone().add(normal.clone().multiply(0.7)).add(0, 2.0, 0);
        this.yaw = new Location(pillar.getWorld(), 0, 0, 0).setDirection(normal).getYaw();
    }

    Location spot(double u, double v, double depth) {
        Location l = centre.clone().add(right.clone().multiply(u)).add(0, v, 0).add(normal.clone().multiply(depth));
        l.setYaw(yaw);
        l.setPitch(0);
        return l;
    }

    /** Un rectangle de couleur de a x b blocs, centre en (u, v). */
    TextDisplay rect(double u, double v, double a, double b, double depth, Color color) {
        float sx = (float) (a / W0), sy = (float) (b / H0);
        TextDisplay d = centre.getWorld().spawn(spot(u, v - b / 2, depth), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(1f);
            t.text(net.kyori.adventure.text.Component.text(" "));
            t.setBackgroundColor(color);
            t.setTransformation(new Transformation(new Vector3f((float) (-OFF * sx), 0, 0), new Quaternionf(), new Vector3f(sx, sy, 1), new Quaternionf()));
        });
        player.showEntity(plugin, d);
        all.add(d);
        return d;
    }

    /** Une image de la police "enigme" (w x h points), etiree a a x b blocs, centree en (u, v), teintee. */
    TextDisplay picture(String font, char glyph, int w, int h, double u, double v, double a, double b, double depth, Color tint) {
        float sx = (float) (a / (w / 40.0)), sy = (float) (b / (h / 40.0));
        TextDisplay d = centre.getWorld().spawn(spot(u, v - b / 2, depth), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(1f);
            t.setBackgroundColor(NONE);
            t.setShadowed(false);
            t.setTransformation(new Transformation(new Vector3f((float) (-OFF * sx), (float) (DROP / 40.0 * sy), 0), new Quaternionf(), new Vector3f(sx, sy, 1), new Quaternionf()));
        });
        sizes.put(d.getUniqueId(), new int[]{w, h});
        images.put(d.getUniqueId(), net.kyori.adventure.text.Component.text(String.valueOf(glyph)).font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, font)));
        paint(d, tint);
        player.showEntity(plugin, d);
        all.add(d);
        return d;
    }

    /** Change l'image d'un affichage fait par picture() pour une autre de la meme taille : rien d'autre ne bouge. */
    void glyph(TextDisplay d, String font, char glyph) {
        images.put(d.getUniqueId(), net.kyori.adventure.text.Component.text(String.valueOf(glyph)).font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, font)));
        paint(d, Color.WHITE);
    }

    /** Change l'image d'un affichage fait par picture() : une autre image de cette police (w x h points), a x b blocs. */
    void image(TextDisplay d, String font, char glyph, int w, int h, double a, double b) {
        sizes.put(d.getUniqueId(), new int[]{w, h});
        images.put(d.getUniqueId(), net.kyori.adventure.text.Component.text(String.valueOf(glyph)).font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, font)));
        resize(d, a, b);
        paint(d, Color.WHITE);
    }

    /** Change la taille d'un rectangle ou d'une image : a x b blocs. (Il reste pose par le milieu de son bas.) */
    void resize(TextDisplay d, double a, double b) {
        int[] px = sizes.get(d.getUniqueId());
        float sx = (float) (a / (px == null ? W0 : px[0] / 40.0)), sy = (float) (b / (px == null ? H0 : px[1] / 40.0));
        d.setTransformation(new Transformation(new Vector3f((float) (-OFF * sx), px == null ? 0 : (float) (DROP / 40.0 * sy), 0), new Quaternionf(), new Vector3f(sx, sy, 1), new Quaternionf()));
    }

    private static final double[][] PLATES = {{4.7, 2.65}};
    /**
     * Les panneaux qui ne sont pas carres des habillages des Echos, en blocs (tools/build_enigmes_themes.py : PLATES, meme
     * ordre) : les jouets, l'encre, les poupees, les cloches, Qui est-ce ?
     */
    static final double[][] THEMED_PLATES = {{3.32, 2.24}, {3.02, 2.18}, {3.14, 2.26}, {4.6, 1.02}, {4.9, 0.7}};

    /** Les largeurs des bandeaux de titre du pack, en points (tools/build_enigmes_franuka.py : BANNERS). */
    private static final int[] BANNERS = {64, 96, 128, 160, 192};
    /** Ceux des habillages des Echos, un de plus pour les longs titres (tools/build_enigmes_themes.py : BANNERS). */
    static final int[] THEMED_BANNERS = {64, 96, 128, 160, 192, 224};
    private TextDisplay pointer;

    /** Un titre : son texte, et avec le pack un bandeau dessous, a sa largeur. */
    void header(double u, double v, String mini, float scale) {
        if (drawn) {
            String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(Msg.mm(mini));
            int[] banners = theme != null ? THEMED_BANNERS : BANNERS;
            // assez large pour le texte et les ornements des deux bouts, sans deborder du cadre de la fenetre
            double need = textWidth(plain) * scale / 40 + 0.36, room = width - 0.26;
            int k = 0;
            while (k < banners.length - 1 && banners[k] * 0.75 / 40 < need && banners[k + 1] * 0.75 / 40 <= room) k++;
            // le bandeau reste dans la fenetre, en deca de son cadre (le texte, lui, ne bouge pas)
            double half = banners[k] * 0.75 / 80, edge = width / 2 - 0.13;
            double at = half >= edge ? 0 : Math.max(-edge + half, Math.min(edge - half, u));
            picture(font, (char) (0xE620 + k), banners[k], 16, at, v + 0.11 * scale / 0.7, banners[k] * 0.75 / 40, 0.3, 0.012, Color.WHITE);
        }
        label(u, v, mini, scale);
    }

    /** La largeur d'un texte dans la police du jeu, en points de police (40 par bloc a l'echelle 1). */
    static int textWidth(String plain) {
        int w = 0;
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            w += ".,:;!|'i".indexOf(c) >= 0 ? 2 : "l`".indexOf(c) >= 0 ? 3 : " It[]".indexOf(c) >= 0 ? 4 : "fk()<>{}\"*".indexOf(c) >= 0 ? 5 : 6;
        }
        return w;
    }

    /** Avec le pack : une main qui suit le viseur sur le tableau (son doigt est a l'endroit vise). A appeler apres aim(). */
    void point() {
        if (!drawn || !hand) return;
        if (pointer == null) {
            pointer = picture(font, '\uE612', 16, 16, 0, 0, 0.3, 0.3, 0.09, Color.WHITE);
            pointer.setTeleportDuration(1);
        }
        if (aimed) pointer.teleport(spot(cu + 0.04, cv - 0.15 - 0.13, 0.09));
    }

    /** Un orbe du pack (0 : la source, 1 : une lampe eteinte, 2 : une lampe allumee), de `size` blocs, centre en (u, v). */
    TextDisplay orb(int kind, double u, double v, double size, double depth) {
        return picture(font, (char) (0xE613 + kind), 48, 48, u, v, size, size, depth, Color.WHITE);
    }

    /** Change l'image d'un orbe. */
    void orb(TextDisplay d, int kind) {
        images.put(d.getUniqueId(), net.kyori.adventure.text.Component.text(String.valueOf((char) (0xE613 + kind))).font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, font)));
        paint(d, Color.WHITE);
    }

    /** Le fond du tableau : la fenetre du pack (ou de l'habillage), ou un rectangle (bleu nuit, ou aux couleurs du lieu). */
    void backdrop() {
        double[][] sizes = theme != null ? THEMED_WINDOWS : WINDOWS;
        if (drawn) for (int k = 0; k < sizes.length; k++) if (sizes[k][0] == width && sizes[k][1] == height) {
            picture(font, (char) (0xE600 + k), (int) Math.round(width * 32), (int) Math.round(height * 32), 0, 0, width, height, 0, Color.WHITE);
            return;
        }
        if (theme == null) { rect(0, 0, width, height, 0, Color.fromARGB(235, 12, 14, 36)); return; }
        // sans le pack : le fond du lieu, cerne d'un liseré de sa couleur
        rect(0, 0, width, height, 0, theme.window);
        double t = 0.035;
        rect(0, height / 2 - t / 2, width, t, 0.004, theme.frame);
        rect(0, -height / 2 + t / 2, width, t, 0.004, theme.frame);
        rect(-width / 2 + t / 2, 0, t, height, 0.004, theme.frame);
        rect(width / 2 - t / 2, 0, t, height, 0.004, theme.frame);
    }

    /** Une case de a x b blocs, centree en (u, v) : celle du pack, teintee, ou un rectangle de cette couleur. */
    TextDisplay tile(double u, double v, double a, double b, double depth, Color color) {
        return drawn ? picture(font, '\uE610', 16, 16, u, v, a, b, depth, color) : rect(u, v, a, b, depth, color);
    }

    /** Un panneau clair de a x b blocs, centre en (u, v), ou l'on pose les choses : le cadre du pack, ou rien (un fond, pour un habillage). */
    void plate(double u, double v, double a, double b) {
        if (!drawn) {
            if (theme != null) rect(u, v, a, b, 0.008, theme.plate);
            return;
        }
        // un cadre qui n'est pas carre a sa propre image, a ses proportions (tools/build_enigmes_franuka.py et _themes.py : PLATES)
        double[][] plates = theme != null ? THEMED_PLATES : PLATES;
        for (int k = 0; k < plates.length; k++) if (Math.abs(plates[k][0] - a) < 0.01 && Math.abs(plates[k][1] - b) < 0.01) {
            picture(font, (char) (0xE630 + k), (int) Math.round(a * 32), (int) Math.round(b * 32), u, v, a, b, 0.01, Color.WHITE);
            return;
        }
        picture(font, '\uE611', 64, 64, u, v, a, b, 0.01, Color.WHITE);
    }

    /**
     * Cette couleur comme posee en transparence ({@code t} : son opacite) sur le fond des cases, mais opaque : le jeu ne
     * trie pas les affichages, et un rectangle transparent troue ceux qui sont derriere lui.
     */
    Color over(Color c, double t) {
        Color base = theme != null ? theme.plate : empty;
        return Color.fromARGB(255, (int) Math.round(c.getRed() * t + base.getRed() * (1 - t)), (int) Math.round(c.getGreen() * t + base.getGreen() * (1 - t)),
                (int) Math.round(c.getBlue() * t + base.getBlue() * (1 - t)));
    }

    /**
     * La couleur d'un mur vu de haut : celle de dark et wire qui tranche le plus sur une case vide (dans un habillage
     * sombre, dark se confond avec le sol ; dans un clair, c'est wire).
     */
    Color solid() {
        return Math.abs(luma(wire) - luma(empty)) > Math.abs(luma(dark) - luma(empty)) ? wire : dark;
    }

    static double luma(Color c) { return 0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue(); }

    /**
     * Une case vide posee a meme la fenetre (pas sur un panneau) : dans un habillage, celle de dark et wire qui tranche le
     * plus sur son fond (dans un habillage sombre, dark s'y perd) ; sinon dark.
     */
    Color onWindow() {
        if (theme == null) return dark;
        return Math.abs(luma(wire) - luma(theme.window)) > Math.abs(luma(dark) - luma(theme.window)) ? wire : dark;
    }

    /** Cette couleur en MiniMessage ("<#rrggbb>"), pour un texte. */
    static String hex(int rgb) { return String.format("<#%06x>", rgb & 0xFFFFFF); }

    static String hex(Color c) { return hex(c.asRGB()); }

    /** Deplace un rectangle fait par rect() (de hauteur b) : son milieu en (u, v). */
    void move(TextDisplay d, double u, double v, double b, double depth) { d.teleport(spot(u, v - b / 2, depth)); }

    /** Change la couleur d'un rectangle ou d'une case (NONE : on ne le voit plus). */
    void paint(TextDisplay d, Color color) {
        net.kyori.adventure.text.Component image = images.get(d.getUniqueId());
        if (image == null) { d.setBackgroundColor(color); return; }
        d.text(color.getAlpha() == 0 ? net.kyori.adventure.text.Component.empty() : image.color(net.kyori.adventure.text.format.TextColor.color(color.getRed(), color.getGreen(), color.getBlue())));
        d.setTextOpacity((byte) Math.max(26, color.getAlpha()));
    }

    /** Les couleurs des textes, sur la fenetre claire du pack : sombres, sans ombre. Avec un habillage : les siennes. */
    String inked(String mini) {
        if (theme != null) return theme.ink(mini);
        if (!drawn) return mini;
        return mini.replace("<aqua>", "<#3e426e>").replace("<white>", "<#3e426e>").replace("<gray>", "<#5c3a40>").replace("<yellow>", "<#7a3410>").replace("<gold>", "<#c06a10>")
                .replace("<red>", "<#b02c3c>").replace("<green>", "<#28783c>");
    }

    TextDisplay label(double u, double v, String mini, float scale) {
        // sur la fenetre du pack, la ligne du bas remonte au-dessus de son cadre (plus fin, celui d'un habillage)
        double up = drawn && v < -height / 2 + 0.2 ? (theme != null ? 0.1 : 0.2) : 0;
        // la police du pack n'a que les lettres (ni fleche, ni carre plein, ni signe) : les autres textes gardent celle du jeu ; ses lettres sont plus grosses, on les reduit
        boolean own = lettered && lettable(mini);
        float size = own ? scale * 0.82f : scale;
        TextDisplay d = centre.getWorld().spawn(spot(u, v + up, labelDepth), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(1f);
            t.setLineWidth(400);
            net.kyori.adventure.text.Component text = Msg.mm(inked(mini));
            t.text(own ? text.font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_texte")) : text);
            t.setBackgroundColor(NONE);
            t.setShadowed(theme != null ? theme.shadow : !drawn);
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, 1), new Quaternionf()));
        });
        player.showEntity(plugin, d);
        all.add(d);
        return d;
    }

    /** Les lettres de la police du panneau de quete hors de l'ASCII (tools/build_quete_panneau.py). */
    private static final String LETTERS = "\u00e9\u00e8\u00ea\u00eb\u00e0\u00e2\u00e7\u00f9\u00fb\u00ee\u00ef\u00f4\u0153\u00c9\u00c8\u00ca\u00c0\u00c7\u2019\u2026";

    /** Vrai si la police du panneau de quete a toutes les lettres de ce texte. */
    static boolean lettable(String mini) {
        for (int i = 0; i < mini.length(); i++) {
            char c = mini.charAt(i);
            if ((c < 0x20 || c > 0x7E) && c != '\n' && LETTERS.indexOf(c) < 0) return false;
        }
        return true;
    }

    /** Ce texte coupe en lignes d'au plus {@code width} caracteres (aux espaces). */
    static String wrap(String text, int width) {
        StringBuilder out = new StringBuilder();
        int line = 0;
        for (String word : text.split(" ")) {
            if (line > 0 && line + 1 + word.length() > width) { out.append('\n'); line = 0; }
            else if (line > 0) { out.append(' '); line++; }
            out.append(word);
            line += word.length();
        }
        return out.toString();
    }

    /** Change le texte d'un affichage fait par label() (memes couleurs, meme police). */
    void say(TextDisplay d, String mini) {
        boolean own = lettered && lettable(mini);
        net.kyori.adventure.text.Component text = Msg.mm(inked(mini));
        d.text(own ? text.font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_texte")) : text);
    }

    /**
     * Une barre de a x b blocs, centree en (u, v), tournee de {@code degrees} dans le plan du tableau (sens inverse des
     * aiguilles) : un trait penche, un miroir.
     */
    TextDisplay bar(double u, double v, double a, double b, double degrees, double depth, Color color) {
        float sx = (float) (a / W0), sy = (float) (b / H0);
        float th = (float) Math.toRadians(degrees);
        // le fond du texte, a l'echelle, a son milieu en (OFF * sx, H0 * sy / 2) : on le tourne autour de ce milieu
        double cx = OFF * sx, cy = H0 * sy / 2;
        double rx = cx * Math.cos(th) - cy * Math.sin(th), ry = cx * Math.sin(th) + cy * Math.cos(th);
        TextDisplay d = centre.getWorld().spawn(spot(u, v - b / 2, depth), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(1f);
            t.text(net.kyori.adventure.text.Component.text(" "));
            t.setBackgroundColor(color);
            t.setTransformation(new Transformation(new Vector3f((float) (-rx), (float) (cy - ry), 0), new Quaternionf().rotateZ(th), new Vector3f(sx, sy, 1), new Quaternionf()));
        });
        player.showEntity(plugin, d);
        all.add(d);
        return d;
    }

    /** Tourne une barre faite par bar() (a x b blocs) d'un autre angle. */
    void tilt(TextDisplay d, double a, double b, double degrees) {
        float sx = (float) (a / W0), sy = (float) (b / H0);
        float th = (float) Math.toRadians(degrees);
        double cx = OFF * sx, cy = H0 * sy / 2;
        double rx = cx * Math.cos(th) - cy * Math.sin(th), ry = cx * Math.sin(th) + cy * Math.cos(th);
        d.setTransformation(new Transformation(new Vector3f((float) (-rx), (float) (cy - ry), 0), new Quaternionf().rotateZ(th), new Vector3f(sx, sy, 1), new Quaternionf()));
    }

    /** Un objet du jeu montre a plat, comme dans un inventaire, de `size` blocs de cote, centre en (u, v). */
    org.bukkit.entity.ItemDisplay item(double u, double v, double size, double depth, org.bukkit.inventory.ItemStack stack) {
        org.bukkit.entity.ItemDisplay d = centre.getWorld().spawn(spot(u, v, depth), org.bukkit.entity.ItemDisplay.class, t -> {
            t.setPersistent(false);
            t.setVisibleByDefault(false);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setViewRange(1f);
            t.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.GUI);
            t.setItemStack(stack);
            // un demi-tour : sans lui, on voit l'objet de dos (sombre, et a l'envers)
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateY((float) Math.PI), new Vector3f((float) size, (float) size, 0.01f), new Quaternionf()));
        });
        player.showEntity(plugin, d);
        all.add(d);
        return d;
    }

    /** De quoi recevoir les clics droits (a main nue, le jeu n'en envoie pas dans le vide) : une rangee de boites devant le tableau. */
    void boxes() {
        for (double u = -width / 2 + 0.25; u < width / 2; u += 0.5) {
            Interaction box = centre.getWorld().spawn(spot(u, -height / 2, 0.1), Interaction.class, t -> {
                t.setPersistent(false);
                t.setVisibleByDefault(false);
                t.setInteractionWidth(0.5f);
                t.setInteractionHeight((float) height);
                t.setResponsive(false);
            });
            player.showEntity(plugin, box);
            all.add(box);
        }
    }

    /** Ou le regard coupe le tableau. */
    void aim() {
        Location eye = player.getEyeLocation();
        Vector d = eye.getDirection();
        double facing = d.dot(normal);
        aimed = false;
        if (facing > -0.05) return;
        double t = centre.toVector().subtract(eye.toVector()).dot(normal) / facing;
        if (t < 0 || t > 12) return;
        Vector hit = eye.toVector().add(d.multiply(t)).subtract(centre.toVector());
        cu = hit.dot(right);
        cv = hit.getY();
        aimed = Math.abs(cu) < width / 2 + 0.5 && Math.abs(cv) < height / 2 + 0.5;
    }

    /** Vrai si le joueur n'est plus en etat de s'en servir (parti, mort, trop loin). */
    boolean lost() {
        return !player.isOnline() || player.isDead() || !player.getWorld().equals(centre.getWorld()) || player.getLocation().distanceSquared(centre) > 81;
    }

    void remove() {
        all.forEach(Entity::remove);
        all.clear();
    }

    /** Efface tout le tableau, pour le redessiner (une enigme qui change de donnee). */
    void wipe() {
        remove();
        images.clear();
        sizes.clear();
        pointer = null;
    }
}
