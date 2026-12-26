package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tableau lateral : temps, equipe, personnage, vies, ultime.
 */
public final class ScoreboardManager {

    private final CrossfightPlugin plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private BukkitTask task;
    /** L'avance des caracteres du tableau et la largeur du logo (tableau_largeurs.txt, tools/build_tableau.py) ; null : largeur fixe. */
    private final com.kiokouwhite.crossfight.hud.HudWidths widths;
    /** Par joueur, le nombre d'espaces des traits a la derniere mise a jour : la largeur de son tableau. */
    private final Map<UUID, Integer> dashes = new HashMap<>();

    public ScoreboardManager(CrossfightPlugin plugin) {
        this.plugin = plugin;
        com.kiokouwhite.crossfight.hud.HudWidths read = null;
        try (java.io.InputStream in = plugin.getResource("tableau_largeurs.txt")) {
            if (in != null) read = com.kiokouwhite.crossfight.hud.HudWidths.read(new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception ex) { plugin.getLogger().warning("tableau_largeurs.txt illisible : " + ex); }
        widths = read;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        boards.clear();
    }

    public void remove(Player p) {
        boards.remove(p.getUniqueId());
        dashes.remove(p.getUniqueId());
    }

    /** Met a jour le tableau d'un joueur tout de suite (il vient d'entrer dans l'ecran de selection, ou d'en sortir). */
    public void refresh(Player p) {
        if (task != null && p.isOnline()) update(p);
    }

    private void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) update(p);
    }

    private void update(Player p) {
        Scoreboard board = boards.computeIfAbsent(p.getUniqueId(), u -> Bukkit.getScoreboardManager().getNewScoreboard());
        Objective old = board.getObjective("cf");
        if (old != null) old.unregister();
        List<String> lines = buildLines(p);
        // Le logo descend dans le gris du tableau : des lignes vides lui gardent sa place.
        if (showsLogo(p)) for (int i = 0; i < LOGO_LINES; i++) lines.add(0, "");
        // Le jeu ne montre que 15 lignes : au-dela, le trait du haut laisse sa place pour que celui du bas reste a l'ecran.
        // (et s'il en reste trop, le trait du bas part aussi : les lignes centrees tiennent la largeur du tableau sans eux)
        if (lines.size() > 15) {
            for (int i = 0; i < lines.size() - 1; i++) if (lines.get(i).contains("<st>")) { lines.remove(i); break; }
        }
        if (lines.size() > 15 && centres(p) && lines.get(lines.size() - 1).contains("<st>")) lines.remove(lines.size() - 1);
        Objective obj = board.registerNewObjective("cf", Criteria.DUMMY, title(p));
        // Pendant le choix du personnage, le tableau laisse l'ecran aux cartes (la barre du haut donne le temps). Un joueur
        // peut aussi le cacher (/cf scoreboard hide, ou /cf hud) : le tableau reste a jour (les pseudos colores), sans s'afficher.
        boolean visible = com.kiokouwhite.crossfight.hud.HudPrefs.Pref.TABLEAU.of(p);
        if (visible && (plugin.selection() == null || !plugin.selection().isViewing(p))) obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        nameTags(p, board);
        // Le texte est justifie a droite : chaque ligne s'ecrit dans la colonne du score, que le jeu aligne a droite
        // (un format de nombre fixe par ligne), et son entree, faite de codes de couleur seuls, n'affiche rien.
        int score = lines.size();
        Map<String, String> icons = icons(p);
        // Avec le pack complet, les lignes sont centrees dans le tableau au lieu d'etre justifiees a droite (centred).
        boolean centre = centres(p);
        boolean panel = showsLogo(p) && showsPanel(p) && plugin.places().questPanel(p) != null;
        int width = Math.max(SEPARATOR_WIDTH, panel ? PANEL_WIDTH + 1 : 0);
        // Le tableau a la largeur de son texte : ses traits sont raccourcis a la mesure de la ligne la plus large.
        String separator = null;
        if (centre && widths != null) {
            int n = fit(p, lines, icons, panel);
            width = SEPARATOR_GAP + 4 * n;
            separator = "<dark_gray><st>" + " ".repeat(n);
        }
        for (String line : lines) {
            if (separator != null && line.contains("<st>")) line = separator;
            String entry = "\u00A7" + Integer.toHexString(score / 16) + "\u00A7" + Integer.toHexString(score % 16);
            org.bukkit.scoreboard.Score sc = obj.getScore(entry);
            sc.setScore(score--);
            net.kyori.adventure.text.Component text = Msg.mm(centre && !line.contains("<st>") ? flip(line, icons).strip() : flip(line, icons));
            sc.numberFormat(io.papermc.paper.scoreboard.numbers.NumberFormat.fixed(centre ? centred(text, width) : text));
        }
        if (p.getScoreboard() != board) p.setScoreboard(board);
    }

    // Le jeu aligne les lignes du tableau a droite. Pour les centrer sans connaitre la largeur des lettres, chaque ligne
    // est ecrite entre deux copies d'elle-meme dans les polices tableau_demi et tableau_demi2 (tools/build_tableau.py),
    // ou chaque caractere recule de la moitie de sa largeur : la ligne n'avance plus et se trouve centree sur son point
    // de depart. Un dernier deplacement, de la moitie de la largeur du tableau, amene ce point au milieu.
    private static final net.kyori.adventure.key.Key HALF = net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "tableau_demi"),
            HALF_2 = net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "tableau_demi2");
    /** La largeur que les traits donnent au tableau : 40 espaces de 4 pixels, et les 7 du « : » que le jeu compte entre le nom et le score. */
    private static final int SEPARATOR_GAP = 7, SEPARATOR_WIDTH = 40 * 4 + SEPARATOR_GAP;
    /** Ce que les polices de centrage connaissent : la police du jeu (tools/build_police.py), les tetes, la barre de Soutien et ses chiffres. */
    private static final java.util.regex.Pattern CENTRABLE = java.util.regex.Pattern.compile(
            "[ !\"#%'()*+,\\-./0-9:;<=>?A-Z\\[\\]_a-z|«°·»×àâäçèéêëîïôùûüœ–—’•…✔✕❤ÀÂÇÈÉÊËÎÏÔÙÛ\uE200-\uE2FF\uE400-\uE70A]+");

    private boolean centres(Player p) {
        return com.kiokouwhite.crossfight.util.Sounds.has("font.tableau_demi") && com.kiokouwhite.crossfight.util.Sounds.has("font.quete")
                && com.kiokouwhite.crossfight.util.Sounds.has("font.police_texte") && com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(p);
    }

    /** Le vide laisse de chaque cote de la ligne la plus large, en pixels d'interface. */
    private static final int SIDE = 4;

    /**
     * Le nombre d'espaces des traits pour que le tableau ait la largeur de sa ligne la plus large (et au moins celle du
     * logo, ou du panneau de quete), plus SIDE de chaque cote. Le jeu aligne le tableau sur le bord droit de l'ecran :
     * pour que son bord gauche ne tremble pas quand une ligne perd un caractere (« 100% » devient « 95% »), il ne
     * retrecit que d'au moins deux espaces a la fois ; il s'elargit tout de suite.
     */
    private int fit(Player p, List<String> lines, Map<String, String> icons, boolean panel) {
        int content = 0;
        for (String line : lines) {
            if (line.contains("<st>")) continue;
            content = Math.max(content, measure(Msg.mm(flip(line, icons).strip()), false));
        }
        int need = content + 2 * SIDE;
        if (showsLogo(p)) {
            Integer logo = widths.advance("logo", 0);
            need = Math.max(need, (logo == null ? LOGO_WIDTH : logo) + 2 * SIDE);
        }
        if (panel) need = Math.max(need, PANEL_WIDTH + 1);
        int n = Math.max(1, (need - SEPARATOR_GAP + 3) / 4);
        Integer before = dashes.get(p.getUniqueId());
        if (before != null && n == before - 1) n = before;
        dashes.put(p.getUniqueId(), n);
        return n;
    }

    /** La largeur d'une ligne a l'ecran, en pixels d'interface (un caractere en gras avance d'un pixel de plus). */
    private int measure(net.kyori.adventure.text.Component c, boolean bold) {
        var state = c.style().decoration(net.kyori.adventure.text.format.TextDecoration.BOLD);
        if (state != net.kyori.adventure.text.format.TextDecoration.State.NOT_SET) bold = state == net.kyori.adventure.text.format.TextDecoration.State.TRUE;
        int w = c instanceof net.kyori.adventure.text.TextComponent t ? widths.width("tableau", t.content(), bold) : 0;
        for (net.kyori.adventure.text.Component child : c.children()) w += measure(child, bold);
        return w;
    }

    /**
     * Cette ligne, centree dans un tableau large de {@code width} pixels ; telle quelle si elle est vide, barree, ou ecrite
     * avec un signe inconnu. Elle avance d'abord du reste de la largeur : chaque ligne centree donne ainsi au tableau
     * toute sa largeur, meme quand les traits n'y sont plus.
     */
    private static net.kyori.adventure.text.Component centred(net.kyori.adventure.text.Component line, int width) {
        int half = (width + 5) / 2;
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(line);
        if (plain.isBlank() || !CENTRABLE.matcher(plain).matches()) return line;
        var white = net.kyori.adventure.text.format.NamedTextColor.WHITE;
        // (dans un composant vide : sinon la ligne heriterait de la police de la premiere copie)
        return net.kyori.adventure.text.Component.empty()
                .append(net.kyori.adventure.text.Component.text(shift(width - SEPARATOR_GAP - half)).font(QUEST_FONT).color(white))
                .append(net.kyori.adventure.text.Component.text(plain).font(HALF).color(white))
                .append(line)
                .append(net.kyori.adventure.text.Component.text(plain).font(HALF_2).color(white))
                .append(net.kyori.adventure.text.Component.text(shift(half)).font(QUEST_FONT).color(white));
    }

    /** Le logo dans la police "crossfight:logo" du pack (tools/build_logo.js) : ses deux moities, recollees. */
    private static final net.kyori.adventure.text.Component LOGO = net.kyori.adventure.text.Component.text("\uE000\uE002\uE001")
            .font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "logo")).color(net.kyori.adventure.text.format.NamedTextColor.WHITE);

    /**
     * Le titre du tableau : le logo Crossfight UHC pour qui a charge le pack, le nom en lettres sinon.
     * scoreboard.logo dans config.yml : auto (selon le pack), toujours (le pack est installe a la main), jamais.
     */
    private net.kyori.adventure.text.Component title(Player p) {
        if (!showsLogo(p)) return Msg.mm("<gradient:#ff4d4d:#ffb84d><bold>CROSSFIGHT UHC");
        String[] quest = showsPanel(p) ? plugin.places().questPanel(p) : null;
        return quest == null ? LOGO : panel(quest);
    }

    /**
     * Une ligne « Nom : valeur » s'ecrit la valeur d'abord, puis son nom au bord droit du tableau (« 00:06 : Temps ») ;
     * les autres lignes (les allies, les traits) restent telles quelles.
     */
    private static String flip(String line, Map<String, String> icons) {
        int at = line.indexOf(" : ");
        if (!line.startsWith("<white>") || at < 0 || at + 3 >= line.length()) return line;
        String label = line.substring("<white>".length(), at), icon = icons.get(label);
        // Une petite icone a la place du nom, quand le pack en a une : la tete du personnage.
        // Le temps et les vies se passent de nom : la valeur suffit.
        if (label.equals("Vies") || label.equals("Temps")) return line.substring(at + 3);
        if (icon != null && !icon.isEmpty()) return line.substring(at + 3) + " " + icon.stripTrailing();
        return line.substring(at + 3) + " <white>: " + label;
    }

    /** Les icones qui remplacent un nom de ligne, pour ce joueur (vides sans le pack complet). */
    private Map<String, String> icons(Player p) {
        Map<String, String> out = new HashMap<>();
        if (!com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(p)) return out;
        CfPlayer cf = plugin.players().get(p);
        if (cf != null && cf.character() != null) out.put("Perso", com.kiokouwhite.crossfight.util.Heads.tag(p, cf.character().id()));
        return out;
    }

    // Le panneau de quete (tools/build_quete_panneau.py) : un parchemin dessine au-dessus du tableau, avec le nom de la
    // quete et son etat ecrits dessus. C'est un caractere du titre : on recule avant de le dessiner pour le centrer sur le
    // logo, on recule encore pour ecrire chaque ligne, puis on revient ou l'on etait, pour que le titre garde sa largeur.
    private static final net.kyori.adventure.key.Key QUEST_FONT = net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete"),
            QUEST_FONT_2 = net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete2"),
            // les memes caracteres, sans image : chacun recule de sa largeur (les lettres peuvent donc etre de largeurs inegales)
            QUEST_BACK = net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_recul");
    private static final int PANEL_WIDTH = 172, LOGO_WIDTH = 53, LETTER = 7, MARGIN = 12;

    private boolean showsPanel(Player p) {
        return com.kiokouwhite.crossfight.util.Sounds.has("font.quete");
    }

    /** Un deplacement du curseur, en pixels (les caracteres d'espace de la police du panneau : puissances de deux). */
    private static String shift(int pixels) {
        StringBuilder b = new StringBuilder();
        int n = Math.abs(pixels);
        for (int k = 8; k >= 0; k--) if ((n & (1 << k)) != 0) b.append((char) ((pixels < 0 ? 0xE101 : 0xE111) + k));
        return b.toString();
    }

    /** Ce que la police du panneau sait ecrire : les caracteres simples, sans accent, et pas plus que la largeur du parchemin. */
    private static String plain(String text) {
        // (les lettres que la police du panneau connait : tools/build_quete_panneau.py, ACCENTS)
        String t = text.replaceAll("[^\\x20-\\x7EéèêëàâçùûîïôœÉÈÊÀÇ’…]", "");
        int max = 22;                    // le plus long nom de quete ; les lettres n'ont plus toutes la meme largeur
        return t.length() > max ? t.substring(0, max) : t;
    }

    private net.kyori.adventure.text.Component panel(String[] quest) {
        String name = plain(quest[0]), state = plain(quest[1]);
        // Le titre garde la largeur du panneau : le tableau s'elargit donc a sa mesure, et le panneau, centre comme tout
        // titre, tient dans l'ecran. Le logo est ensuite dessine au milieu de cette largeur.
        int side = (PANEL_WIDTH + 1 - LOGO_WIDTH) / 2;
        var white = net.kyori.adventure.text.format.NamedTextColor.WHITE;
        // Avec les polices de centrage (quete_demi : chaque lettre recule de la moitie de sa largeur ; quete_demi2 : elle
        // avance d'autant), chaque ligne est ecrite au milieu du panneau ; sinon, contre sa marge gauche.
        boolean centred = com.kiokouwhite.crossfight.util.Sounds.has("font.quete_demi");
        int from = centred ? PANEL_WIDTH / 2 : MARGIN;
        var half = net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_demi");
        var half2 = net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_demi2");
        var out = net.kyori.adventure.text.Component.text("\uE100" + shift(-(PANEL_WIDTH + 1) + from)).font(QUEST_FONT).color(white);
        Object[][] lines = {{name, QUEST_FONT, net.kyori.adventure.text.format.TextColor.fromHexString("#4a2c0a")}, {state, QUEST_FONT_2, net.kyori.adventure.text.format.TextColor.fromHexString(quest[2])}};
        for (Object[] line : lines) {
            String text = (String) line[0];
            if (centred) out = out.append(net.kyori.adventure.text.Component.text(text).font(half).color(white));
            out = out.append(net.kyori.adventure.text.Component.text(text).font((net.kyori.adventure.key.Key) line[1]).color((net.kyori.adventure.text.format.TextColor) line[2]))
                    .append(net.kyori.adventure.text.Component.text(text).font(QUEST_BACK).color(white));
            if (centred) out = out.append(net.kyori.adventure.text.Component.text(text).font(half2).color(white));
        }
        return out.append(gauge(quest, from))
                .append(net.kyori.adventure.text.Component.text(shift(-from + side)).font(QUEST_FONT).color(white))
                .append(LOGO)
                .append(net.kyori.adventure.text.Component.text(shift(PANEL_WIDTH + 1 - side - LOGO_WIDTH)).font(QUEST_FONT).color(white));
    }

    /** La jauge du panneau (avec le pack d'interface : police quete_jauge) : a 14 points du bord, large de 144 ; on y va, on la dessine, on revient. */
    private static final int GAUGE_X = 14, GAUGE_WIDTH = PANEL_WIDTH - 2 * GAUGE_X;

    private net.kyori.adventure.text.Component gauge(String[] quest, int from) {
        if (quest.length < 4 || !com.kiokouwhite.crossfight.util.Sounds.has("font.quete_jauge")) return net.kyori.adventure.text.Component.empty();
        int tenths;
        try { tenths = Math.max(0, Math.min(10, Integer.parseInt(quest[3]))); } catch (NumberFormatException e) { tenths = 0; }
        var white = net.kyori.adventure.text.format.NamedTextColor.WHITE;
        return net.kyori.adventure.text.Component.text(shift(GAUGE_X - from)).font(QUEST_FONT).color(white)
                .append(net.kyori.adventure.text.Component.text(String.valueOf((char) (0xE200 + tenths))).font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_jauge")).color(white))
                .append(net.kyori.adventure.text.Component.text(shift(-(GAUGE_WIDTH + 1) - (GAUGE_X - from))).font(QUEST_FONT).color(white));
    }

    /** Lignes vides sous le titre, pour la hauteur du logo (30 pixels : la ligne du titre et trois autres de 9). */
    private static final int LOGO_LINES = 3;

    private boolean showsLogo(Player p) {
        String mode = plugin.getConfig().getString("scoreboard.logo", "auto").toLowerCase(java.util.Locale.ROOT);
        return com.kiokouwhite.crossfight.util.Sounds.has("font.logo") && !mode.equals("jamais") && !mode.equals("false")
                && (mode.equals("toujours") || mode.equals("true") || com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(p));
    }

    private String unique(String line, List<String> all, int idx) {
        String plain = net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(Msg.mm(line));
        StringBuilder sb = new StringBuilder(plain);
        for (int i = 0; i < idx; i++) sb.append("§r");
        return sb.toString();
    }

    private static double maxHealth(Player p) {
        var attr = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        return attr == null ? 20.0 : attr.getValue();
    }

    /** Une ligne d'allie : son nom et sa vie en pourcentage de sa vie maximale, ou "mort". */
    private static String allyLine(String head, String name, double health, double max, boolean alive) {
        return allyLine(head, name, health, max, alive, false);
    }

    /** La meme, pour un allie a terre (game.Downs) : en rouge, avec ce qu'il lui reste avant de mourir. */
    private static String allyLine(String head, String name, double health, double max, boolean alive, boolean down) {
        // Avec sa tete, plus besoin de puce devant le nom.
        String lead = head.isEmpty() ? "<gray> \u2022 " : " " + head;
        if (!alive) return lead + "<gray>" + name + " <dark_gray>mort";
        // Arrondi vers le haut : un allie encore en vie n'est jamais a 0 %.
        int percent = max <= 0 ? 0 : (int) Math.min(100, Math.ceil(health * 100.0 / max));
        if (down) return lead + "<red>" + name + " <dark_red>A TERRE <white>" + percent + "%";
        return lead + "<green>" + name + " <red>\u2764 <white>" + percent + "%";
    }

    /**
     * Devant le pseudo de chaque joueur (au-dessus de sa tete et dans la liste des joueurs), la tete de son
     * personnage : une equipe de tableau par personnage, sur le tableau de celui qui regarde, dont le prefixe est
     * le glyphe. Un joueur sans personnage, ou dont la tete n'est pas dans le pack, quitte son equipe.
     */
    private void nameTags(Player viewer, Scoreboard board) {
        for (Player q : Bukkit.getOnlinePlayers()) face(viewer, board, q.getName(), characterId(q), q);
        // Le mannequin du mode test en troisieme personne a la tete de son personnage devant son nom, comme un joueur
        // (une entite qui n'est pas un joueur est inscrite dans une equipe par son uuid).
        for (Player q : com.kiokouwhite.crossfight.util.MannequinPlayer.all()) {
            var body = com.kiokouwhite.crossfight.util.MannequinPlayer.body(q);
            if (body != null) face(viewer, board, body.getUniqueId().toString(), characterId(q), body instanceof org.bukkit.entity.LivingEntity le ? le : null);
        }
        // L'adversaire de demonstration (/cf demo) : la tete du personnage dont il porte le skin, devant son faux pseudo.
        for (var e : com.kiokouwhite.crossfight.game.DemoAdversaire.tetes().entrySet()) face(viewer, board, e.getKey(), e.getValue(), null);
        // Les mannequins du mode test : la tete du personnage qui leur a ete attribue, devant leur pseudo.
        for (var e : com.kiokouwhite.crossfight.util.Mannequins.faces(viewer.getWorld()).entrySet()) {
            org.bukkit.entity.Entity body = null;
            try { body = Bukkit.getEntity(java.util.UUID.fromString(e.getKey())); } catch (IllegalArgumentException ignored) { }
            face(viewer, board, e.getKey(), e.getValue(), body instanceof org.bukkit.entity.LivingEntity le ? le : null);
        }
        // Les creatures a abattre pour une quete brillent en rouge (sans equipe, le contour est blanc et se voit mal).
        org.bukkit.scoreboard.Team prey = board.getTeam("cf_proie");
        if (prey == null) { prey = board.registerNewTeam("cf_proie"); prey.color(net.kyori.adventure.text.format.NamedTextColor.RED); }
        for (String entry : plugin.quests().prey(viewer.getWorld())) if (!prey.hasEntry(entry)) prey.addEntry(entry);
        // Les hologrammes des morts (game.Holograms) sont transparents : le jeu dessine ainsi une entite invisible de
        // l'equipe de celui qui regarde. Chaque tableau les inscrit donc dans l'equipe de son joueur (celle de sa tete,
        // ou une equipe a lui s'il n'en a pas).
        List<String> holos = plugin.holograms().entries();
        if (!holos.isEmpty()) {
            org.bukkit.scoreboard.Team mine = board.getEntryTeam(viewer.getName());
            if (mine == null) {
                mine = board.getTeam("cf_moi");
                if (mine == null) mine = board.registerNewTeam("cf_moi");
                mine.addEntry(viewer.getName());
            }
            if (!mine.canSeeFriendlyInvisibles()) mine.setCanSeeFriendlyInvisibles(true);
            for (String entry : holos) if (!mine.hasEntry(entry)) mine.addEntry(entry);
        }
        // Ceux qui portent un skin bleu du pack n'ont pas besoin de cette ruse : une equipe bleue colore leur contour.
        List<String> blue = plugin.holograms().tintedEntries();
        if (!blue.isEmpty()) {
            org.bukkit.scoreboard.Team holo = board.getTeam("cf_holo");
            if (holo == null) { holo = board.registerNewTeam("cf_holo"); holo.color(net.kyori.adventure.text.format.NamedTextColor.AQUA); }
            for (String entry : blue) if (!holo.hasEntry(entry)) holo.addEntry(entry);
        }
    }

    private String characterId(Player q) {
        CfPlayer qcf = plugin.players().get(q);
        return qcf == null || qcf.character() == null ? null : qcf.character().id();
    }

    /**
     * Autour du nom de cette entree (un pseudo, ou l'uuid d'une entite), pour ce joueur : devant, la tete du personnage ;
     * derriere, les icones de ses effets (EffectTags). Chaque entree a sa propre equipe de tableau, puisque les effets
     * different d'un joueur a l'autre ; sans tete ni effet, elle la quitte.
     */
    private void face(Player viewer, Scoreboard board, String entry, String id, org.bukkit.entity.LivingEntity target) {
        net.kyori.adventure.text.Component face = com.kiokouwhite.crossfight.util.Heads.prefix(viewer, id);
        net.kyori.adventure.text.Component effects = com.kiokouwhite.crossfight.util.EffectTags.suffix(viewer, target);
        org.bukkit.scoreboard.Team now = board.getEntryTeam(entry);
        boolean bare = face == null && effects.equals(net.kyori.adventure.text.Component.empty());
        if (bare) {
            if (now != null && now.getName().startsWith("tete_")) now.removeEntry(entry);
            return;
        }
        String name = "tete_" + Integer.toHexString(entry.hashCode());
        org.bukkit.scoreboard.Team team = now != null && now.getName().equals(name) ? now : board.getTeam(name);
        if (team == null) team = board.registerNewTeam(name);
        if (team != now) team.addEntry(entry);
        net.kyori.adventure.text.Component front = face == null ? net.kyori.adventure.text.Component.empty() : face;
        if (!front.equals(team.prefix())) team.prefix(front);
        if (!effects.equals(team.suffix())) team.suffix(effects);
    }

    /** Mode test : l'instant ou chaque testeur a vu son tableau pour la premiere fois (le « Temps » affiche). */
    private final java.util.Map<java.util.UUID, Long> TEST_SINCE = new java.util.HashMap<>();

    private List<String> buildLines(Player p) {
        CfPlayer cf = plugin.players().get(p);
        GameManager game = plugin.game();
        List<String> lines = new ArrayList<>();
        lines.add("<dark_gray><st>" + " ".repeat(40));
        // Dans un lieu : sa quete, tout en haut.
        // (sans le pack, qui dessine le panneau de quete au-dessus du tableau, elle s'ecrit ici)
        if (!showsLogo(p) || !showsPanel(p)) lines.addAll(plugin.places().questOf(p));
        switch (game.state()) {
            case LOBBY, ENDED -> {
                lines.add("<white>Etat : <yellow>Lobby");
                lines.add("<white>Joueurs : <yellow>" + Bukkit.getOnlinePlayers().size());
                int formed = 0;
                for (Team each : plugin.teams().all()) if (each.size() > 0) formed++;
                lines.add("<white>Equipes : <yellow>" + formed);
                Team t = cf.team();
                lines.add("<white>Ton equipe : " + (t == null ? "<gray>aucune" : t.coloredName() + " <gray>" + t.kind().shortLabel() + " " + t.size() + "/" + t.capacity()));
            }
            case PVP -> lines.addAll(plugin.pvp().sidebar(p));
            case TEST -> {
                // Le mode test montre le tableau d'une vraie partie (sans « Mode test ») : le temps depuis l'entree en mode
                // test, le personnage, les vies, puis les allies.
                long since = TEST_SINCE.computeIfAbsent(p.getUniqueId(), u -> System.currentTimeMillis());
                lines.add("<white>Temps : <yellow>" + Msg.time((int) ((System.currentTimeMillis() - since) / 1000)));
                Team t = cf.team();
                lines.add("<white>Perso : <gold>" + (cf.character() == null ? "<gray>/cf change" : cf.character().name()));
                if (cf.character() != null) lines.addAll(cf.character().sidebarLines(p));
                int max = plugin.getConfig().getInt("game.lives", 3), lives = cf.lives() <= 0 ? max : Math.min(max, cf.lives());
                lines.add("<white>Vies : <red>" + "❤".repeat(lives) + "<dark_gray>" + "❤".repeat(max - lives));
                if (!plugin.effectHud().showsUltimate(p)) lines.add("<white>Ultime : <light_purple>" + (int) cf.ultimateCharge() + "%");   // sinon l'orbe le dit
                // Les allies : les autres testeurs de son equipe (/cf ally), sinon deux noms d'essai (une equipe de trois).
                List<String> allies = new ArrayList<>();
                if (t != null) for (Player ally : t.onlineMembers()) {
                    if (ally == p) continue;
                    allies.add(allyLine(com.kiokouwhite.crossfight.util.Heads.tag(p, ally), ally.getName(), ally.getHealth(), maxHealth(ally), !ally.isDead(), plugin.downs().isDown(ally))
                            + com.kiokouwhite.crossfight.character.fireemblem.FireEmblem.tag(p, ally));
                    allies.addAll(com.kiokouwhite.crossfight.character.fireemblem.FireEmblem.bar(p, ally));
                }
                if (allies.isEmpty()) {
                    List<String> faces = com.kiokouwhite.crossfight.util.Heads.known();
                    for (int i = 1; i <= 2; i++) {
                        allies.add(allyLine(faces.isEmpty() ? "" : com.kiokouwhite.crossfight.util.Heads.tag(p, faces.get((i - 1) % faces.size())), "Allie" + i, 20.0, 20.0, true)
                                + com.kiokouwhite.crossfight.character.fireemblem.FireEmblem.tag(p, null));
                        allies.addAll(com.kiokouwhite.crossfight.character.fireemblem.FireEmblem.bar(p, null));
                    }
                }
                lines.addAll(allies);
            }
            case SELECTING, STARTING -> {
                lines.add("<white>Etat : <yellow>Preparation");
                Team t = cf.team();
                lines.add("<white>Equipe : " + (t == null ? "<gray>spectateur" : t.coloredName()));
                if (t != null && t.licence() != null) lines.add("<white>Licence : <gold>" + t.licence().name());
                lines.add("<white>Perso : <gold>" + (cf.character() == null ? "<gray>a choisir" : cf.character().name()));
            }
            case RUNNING -> {
                lines.add("<white>Temps : <yellow>" + Msg.time(game.elapsedSeconds()));
                Team t = cf.team();
                if (t != null) {
                    lines.add("<white>Perso : <gold>" + (cf.character() == null ? "<gray>aucun" : cf.character().name()));
                    if (cf.character() != null) lines.addAll(cf.character().sidebarLines(p));
                    lines.add("<white>Vies : <red>" + "❤".repeat(Math.max(0, cf.lives())) + "<dark_gray>" + "❤".repeat(Math.max(0, plugin.getConfig().getInt("game.lives", 3) - cf.lives())));
                    if (!plugin.effectHud().showsUltimate(p)) lines.add("<white>Ultime : <light_purple>" + (int) cf.ultimateCharge() + "%");
                    // Chaque allie sur sa ligne, avec sa vie en coeurs (mise a jour chaque seconde, comme le reste du tableau).
                    List<String> allies = new ArrayList<>();
                    for (Player ally : t.onlineMembers()) {
                        if (ally == p) continue;
                        CfPlayer acf = plugin.players().get(ally);
                        allies.add(allyLine(com.kiokouwhite.crossfight.util.Heads.tag(p, ally), ally.getName(), ally.getHealth(), maxHealth(ally), acf.isAlive() && !ally.isDead(), plugin.downs().isDown(ally))
                                + com.kiokouwhite.crossfight.character.fireemblem.FireEmblem.tag(p, ally));
                        allies.addAll(com.kiokouwhite.crossfight.character.fireemblem.FireEmblem.bar(p, ally));
                    }
                    lines.addAll(allies);
                } else {
                    lines.add("<gray>Spectateur");
                }
            }
        }
        // Tout en bas : ce que Byleth a enseigne a ce joueur (Tutorat), tant que la partie se joue.
        if (game.state() == GameState.RUNNING || game.state() == GameState.TEST) lines.addAll(com.kiokouwhite.crossfight.character.fireemblem.Byleth.tutoratLines(p));
        lines.add("<dark_gray><st>" + " ".repeat(40));
        return lines;
    }
}
