package com.kiokouwhite.crossfight.hud;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.MannequinPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.PackHost;
import com.kiokouwhite.crossfight.util.Sounds;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.persistence.PersistentDataType;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les custom HUD : a la place des coeurs, de la faim, de l'armure, de l'air et de l'experience de Minecraft, un dessin
 * du plugin au-dessus de la barre d'objets. Le joueur choisit dans /cf hud entre le HUD de base (celui de Minecraft),
 * le custom HUD 1 (sa tete au milieu) et le custom HUD 2 (sa tete a gauche dans l'anneau de vie, l'anneau de l'ultime
 * et son orbe a droite).
 *
 * Le dessin est un texte envoye dans la barre d'action, dans une police d'images du pack complet (tools/build_hud.py,
 * hud/HudCompose). Un second petit pack, empile sur le premier pour les seuls joueurs qui ont choisi un custom HUD,
 * rend transparents les coeurs et les barres de Minecraft et redessine la barre d'objets : un par custom HUD (celui
 * du HUD 2 fait pointer la barre d'objets de Minecraft sur celle de sa maquette, dans le pack complet). La barre d'action etant
 * prise, les messages qui y passaient (Msg.sendActionBar) sont ecrits a la suite du dessin, centres par le plugin.
 */
public final class CustomHud {

    public enum Style {
        BASE("HUD de base", "Celui de Minecraft, l'orbe de l'ultime en bas à droite"),
        CUSTOM_1("Custom HUD 1", "Ta tête au milieu, la vie à gauche, la faim à droite"),
        CUSTOM_2("Custom HUD 2", "Ta tête à gauche dans l'anneau de vie, l'ultime à droite");

        public final String label, detail;
        Style(String label, String detail) { this.label = label; this.detail = detail; }
    }

    /** Les identifiants des packs empiles (un par custom HUD) : ils distinguent leurs reponses de celles du pack principal. */
    private static final UUID[] PACK_ID = {null, UUID.nameUUIDFromBytes("crossfight:custom_hud".getBytes(StandardCharsets.UTF_8)),
            UUID.nameUUIDFromBytes("crossfight:custom_hud2".getBytes(StandardCharsets.UTF_8))};
    private static final String[] DEFAULT_PACK_URL = {null, "https://github.com/kiokouwhite/crossfight-uhc/raw/main/dist/CrossfightHud.zip",
            "https://github.com/kiokouwhite/crossfight-uhc/raw/main/dist/CrossfightHud2.zip"};
    private static final String[] PACK_URL_KEY = {null, "hud.pack-url", "hud.pack-url-2"};

    private static final Key DEFAULT = Key.key("minecraft", "default");
    private static final Key ICONS = Key.key("crossfight", "icones");
    /** Les memes polices, dessinees 9 pixels plus haut : au-dessus de l'anneau du custom HUD 1. */
    private static final Key DEFAULT_RAISED = Key.key("crossfight", "custom_hud_texte");
    private static final Key ICONS_RAISED = Key.key("crossfight", "custom_hud_icones");
    private static final Key[] FONT = {null, Key.key("crossfight", "custom_hud1"), Key.key("crossfight", "custom_hud2")};
    /** Renvoi au moins deux fois par seconde : un message du jeu (un lit, un disque) n'efface pas le HUD longtemps. */
    private static final int RESEND = 10;
    /** Un message reste un peu plus de deux secondes, comme dans la barre d'action de Minecraft. */
    private static final int MESSAGE_TICKS = 45;
    /** Pour les essais (packs installes a la main sur le client) : -Dcrossfight.pack=true fait comme s'ils etaient charges. */
    private static final boolean FORCED = Boolean.getBoolean("crossfight.pack");

    private enum Pack { NONE, SENT, LOADED, FAILED }

    private static final class View {
        Style style = Style.BASE;
        Pack pack = Pack.NONE;
        /** Le custom HUD dont le pack est demande ou charge (pack dit ou il en est) ; 0 : aucun. */
        int packN;
        boolean shown, dirty;
        String last = "";
        int lastMode;
        long sentAt, until;
        /** Le message en cours : tel qu'il a ete recu, tel qu'il est montre (et pour quel HUD), et sa largeur a l'ecran. */
        Component raw, message;
        int width, messageMode;
        /** Les braises de la vie : la vie perdue brule, la vie regagnee se rallume (avancees a chaque tick). */
        final HudEmbers embers = new HudEmbers();
        /** Le coeur de la vie basse : il bat quel que soit le HUD, et blanchit la vie du custom HUD 2. */
        final HudHeart heart = new HudHeart();
    }

    private final CrossfightPlugin plugin;
    private final NamespacedKey key;
    private final Map<UUID, View> views = new HashMap<>();
    private HudLayout layout;
    private HudWidths widths = new HudWidths();
    private final byte[][] packHash = new byte[3][];
    private final boolean[] packInJar = new boolean[3];
    /** L'empreinte de hud.txt, et le dernier pack complet compare a elle. */
    private String layoutHash = "", checkedPack;
    private boolean tableOk = true;
    private long tick;
    private boolean warned;

    public CustomHud(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "hud_style");
        try (InputStream in = plugin.getResource("hud.txt")) {
            if (in != null) {
                byte[] table = in.readAllBytes();
                layout = HudLayout.read(new BufferedReader(new InputStreamReader(new ByteArrayInputStream(table), StandardCharsets.UTF_8)));
                layoutHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(table));
            }
        } catch (Exception ex) { plugin.getLogger().warning("hud.txt illisible : " + ex); }
        try (InputStream in = plugin.getResource("hud_largeurs.txt")) {
            if (in != null) widths = HudWidths.read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (Exception ex) { plugin.getLogger().warning("hud_largeurs.txt illisible : " + ex); }
        for (int n = 1; n <= 2; n++) {
            String name = n == 1 ? "hud_pack" : "hud" + n + "_pack";
            try (InputStream zip = plugin.getResource(name + ".zip"); InputStream sha = plugin.getResource(name + ".sha1")) {
                String hash = sha == null ? "" : new String(sha.readAllBytes(), StandardCharsets.UTF_8).trim();
                if (hash.matches("[0-9a-f]{40}")) {
                    packHash[n] = HexFormat.of().parseHex(hash);
                    if (zip != null) { PackHost.hud(n, zip.readAllBytes(), hash); packInJar[n] = true; }
                }
            } catch (Exception ex) { plugin.getLogger().warning("Pack du custom HUD " + n + " illisible : " + ex); }
        }
    }

    /** Le custom HUD dont c'est le pack empile (1 ou 2), ou 0 : un autre pack. */
    public static int packNumber(UUID id) {
        for (int n = 1; n <= 2; n++) if (PACK_ID[n].equals(id)) return n;
        return 0;
    }

    public void start() {
        refresh();
        Bukkit.getScheduler().runTaskTimer(plugin, this::update, 20L, 1L);
    }

    // ---- le choix du joueur ----

    private View view(Player p) {
        return views.computeIfAbsent(p.getUniqueId(), id -> {
            View v = new View();
            Byte stored = p.getPersistentDataContainer().get(key, PersistentDataType.BYTE);
            if (stored != null && stored >= 0 && stored < Style.values().length) v.style = Style.values()[stored];
            return v;
        });
    }

    public Style style(Player p) { return view(p).style; }

    /** Vrai si le serveur peut montrer ce custom HUD : la table, sa police dans le pack complet, et le pack empile. */
    private boolean available(int n) { return n >= 1 && n <= 2 && available[n]; }

    /** Revu une fois par seconde, pas a chaque question : savoir quel pack le serveur envoie demande de lire un fichier. */
    private final boolean[] available = new boolean[3];

    private void refresh() {
        boolean table = tableMatches();
        for (int n = 1; n <= 2; n++)
            available[n] = table && layout != null && layout.hud(n) != null && packHash[n] != null && Sounds.has("font.custom_hud" + n) && Sounds.completePack();
    }

    /**
     * Vrai si le pack complet distribue par le plugin porte les images de la table de ce jar : tools/build_hud.py y
     * depose l'empreinte de hud.txt. Un jar mis a jour avant le pack poserait les images de travers : mieux vaut alors
     * le HUD de base. Un pack heberge ailleurs (resource-pack.url) ne peut pas etre verifie.
     */
    private boolean tableMatches() {
        if (!PackHost.active()) return true;
        String pack = PackHost.sha1();
        if (!pack.equals(checkedPack)) {
            checkedPack = pack;
            String stamp = PackHost.entry("assets/crossfight/custom_hud.txt");
            tableOk = stamp != null && stamp.trim().equals(layoutHash);
            if (!tableOk && layout != null)
                plugin.getLogger().warning("Custom HUD desactives : le pack complet du dossier du plugin n'a pas les images de ce jar. Remplace-le par le pack complet de cette version.");
        }
        return tableOk;
    }

    /** Vrai si ce joueur peut choisir ce style maintenant (le HUD de base, toujours). */
    public boolean offered(Player p, Style style) {
        return style == Style.BASE || available(style.ordinal()) && Sounds.hasPackLoaded(p);
    }

    /**
     * Le joueur choisit son HUD (menu de /cf hud). Rend vrai si une demande de pack part vers lui : un menu rouvert
     * par-dessus son ecran de confirmation le refermerait.
     */
    public boolean choose(Player p, Style style) {
        View v = view(p);
        if (style != Style.BASE && !available(style.ordinal())) {
            Msg.send(p, "<red>Les custom HUD demandent le pack complet du serveur, qui n'est pas installé ici.");
            return false;
        }
        if (style != Style.BASE && !Sounds.hasPackLoaded(p)) {
            Msg.send(p, "<red>Les custom HUD demandent le pack du serveur : accepte-le d'abord. <gray>/cf pack pour le redemander.");
            return false;
        }
        v.style = style;
        v.dirty = true;
        p.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) style.ordinal());
        if (style == Style.BASE) {
            remove(p, v);
            return false;
        }
        int n = style.ordinal();
        if (FORCED || v.packN == n && (v.pack == Pack.LOADED || v.pack == Pack.SENT)) return false;
        // Le pack de l'autre custom HUD part, celui-ci le remplace (le client recharge une fois pour les deux).
        remove(p, v);
        return offer(p, v, n);
    }

    // ---- le pack empile ----

    private String packUrl(Player p, int n) {
        if (PackHost.active() && packInJar[n]) return PackHost.hudUrl(p, n);
        String url = plugin.getConfig().getString(PACK_URL_KEY[n], DEFAULT_PACK_URL[n]);
        return url == null ? "" : url.trim();
    }

    private boolean offer(Player p, View v, int n) {
        String url = packUrl(p, n);
        v.packN = n;
        if (url.isEmpty() || packHash[n] == null) { v.pack = Pack.FAILED; return false; }
        try {
            p.addResourcePack(PACK_ID[n], url, packHash[n], "Crossfight UHC : le custom HUD " + n + " (il remplace la vie, la faim et l'armure de Minecraft).", false);
            v.pack = Pack.SENT;
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("Pack du custom HUD " + n + " non envoye : " + ex);
            v.pack = Pack.FAILED;
            return false;
        }
    }

    /** Retire le pack empile de ce joueur, s'il en a un. */
    private void remove(Player p, View v) {
        int n = v.packN;
        Pack was = v.pack;
        v.pack = Pack.NONE;
        v.packN = 0;
        if (n > 0 && was != Pack.NONE) try { p.removeResourcePack(PACK_ID[n]); } catch (Exception ignored) { }
    }

    /** Le pack principal vient d'etre (re)envoye : le client oublie les packs empiles, celui du HUD repart avec lui. */
    public void mainPackSent(Player p) {
        View v = view(p);
        v.pack = Pack.NONE;
        v.packN = 0;
        if (!FORCED && v.style != Style.BASE && available(v.style.ordinal())) offer(p, v, v.style.ordinal());
    }

    /** Le pack principal est charge : le pack du HUD part s'il n'est pas deja la (premiere demande refusee ou perdue). */
    public void mainPackLoaded(Player p) {
        View v = view(p);
        if (!FORCED && v.style != Style.BASE && (v.pack == Pack.NONE || v.pack == Pack.FAILED) && available(v.style.ordinal())) {
            remove(p, v);
            offer(p, v, v.style.ordinal());
        }
    }

    /**
     * La reponse du client pour le pack du custom HUD n (listener/ConnectionListener). Celle d'un pack qui n'est plus
     * le sien (l'autre custom HUD, que son choix vient de retirer) ne compte pas.
     */
    public void packStatus(Player p, int n, PlayerResourcePackStatusEvent.Status status) {
        View v = view(p);
        if (n != v.packN) return;
        switch (status) {
            case SUCCESSFULLY_LOADED -> { v.pack = Pack.LOADED; v.dirty = true; }
            // Retire par le serveur. Si une nouvelle demande est deja partie (pack principal renvoye), elle seule compte.
            case DISCARDED -> { if (v.pack == Pack.LOADED) v.pack = Pack.NONE; }
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> {
                boolean asked = v.pack == Pack.SENT;
                v.pack = Pack.FAILED;
                if (asked && v.style != Style.BASE)
                    Msg.send(p, "<yellow>Le pack du custom HUD n'a pas été chargé : tu gardes le HUD de base. <gray>/cf hud pour réessayer.");
            }
            default -> { }
        }
    }

    public void forget(Player p) { views.remove(p.getUniqueId()); }

    // ---- l'affichage ----

    /** 0 : ce joueur voit le HUD de Minecraft ; 1 ou 2 : le custom HUD qu'il a a l'ecran en ce moment. */
    public int mode(Player p) {
        View v = views.get(p.getUniqueId());
        return v == null ? 0 : mode(p, v);
    }

    private int mode(Player p, View v) {
        int n = v.style.ordinal();
        if (v.style == Style.BASE || (v.pack != Pack.LOADED || v.packN != n) && !FORCED) return 0;
        if (!available(n) || !Sounds.hasPackLoaded(p)) return 0;
        // Ni mort ni sur l'ecran de selection ; en creatif et en spectateur, Minecraft ne montre pas de coeurs non plus.
        if (p.isDead() || plugin.selection().isViewing(p)) return 0;
        GameMode mode = p.getGameMode();
        return mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE ? n : 0;
    }

    private void update() {
        if (tick++ % 20 == 0) refresh();
        for (Player p : Bukkit.getOnlinePlayers()) {
            try { updateOne(p); }
            catch (Exception ex) { if (!warned) { warned = true; plugin.getLogger().warning("Custom HUD de " + p.getName() + " : " + ex); } }
        }
    }

    private void updateOne(Player p) {
        View v = view(p);
        // Le pack du HUD sans le pack principal (refuse, ou en echec), ou sans le custom HUD choisi (le pack complet du
        // serveur vient d'etre change) : les coeurs seraient caches sans rien a la place.
        if (tick % 20 == 0 && v.pack == Pack.LOADED
                && (!Sounds.hasPackLoaded(p) && !Sounds.packPending(p) || v.style != Style.BASE && !available(v.style.ordinal()))) {
            remove(p, v);
        }
        heartbeat(p, v);
        int n = mode(p, v);
        if (n == 0) {
            if (v.shown) {
                v.shown = false;
                v.last = "";
                v.raw = v.message = null;
                p.sendActionBar(Component.empty());
            }
            return;
        }
        v.embers.step(layout.hud(n), p.getHealth(), value(p, Attribute.MAX_HEALTH, 20), p.getAbsorptionAmount(), tick);
        show(p, v, n);
    }

    /**
     * La vie basse (un quart de la vie maximale et moins) : le coeur bat, de plus en plus vite quand elle baisse. Le
     * battement du Warden de Minecraft, joue par son nom et pour ce joueur seul, avec tous les HUD ; en vie, en survie
     * ou en aventure, hors de l'ecran de selection.
     */
    private void heartbeat(Player p, View v) {
        GameMode gm = p.getGameMode();
        double max = value(p, Attribute.MAX_HEALTH, 20);
        boolean low = !p.isDead() && (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) && !plugin.selection().isViewing(p)
                && HudHeart.low(p.getHealth(), max);
        if (v.heart.step(low, p.getHealth() / Math.max(1, max), tick))
            p.playSound(p, Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.PLAYERS, 1f, 1f);
    }

    private void show(Player p, View v, int n) {
        if (v.raw != null && tick >= v.until) { v.raw = v.message = null; v.dirty = true; }
        // Le custom HUD 1 a son anneau au milieu : le message passe au-dessus, dans les polices haussees.
        if (v.raw != null && (v.message == null || v.messageMode != n)) {
            v.message = n == 1 ? raised(v.raw, DEFAULT) : v.raw;
            v.messageMode = n;
        }
        String hud = HudCompose.compose(layout, n, state(p), v.embers, v.heart.white(tick));
        if (!v.dirty && v.shown && n == v.lastMode && hud.equals(v.last) && tick - v.sentAt < RESEND) return;
        v.dirty = false;
        v.shown = true;
        v.lastMode = n;
        v.last = hud;
        v.sentAt = tick;
        Component drawn = Component.text(hud).font(FONT[n]).color(NamedTextColor.WHITE).shadowColor(ShadowColor.none());
        if (v.message != null) {
            // Le dessin a une largeur nulle : le message part d'une demi-largeur a gauche du milieu, puis le curseur
            // revient a zero, pour que le client ne decale rien en centrant le tout.
            int half = v.width / 2;
            drawn = Component.empty().append(drawn)
                    .append(Component.text(HudCompose.spaces(layout, -half)).font(FONT[n]))
                    .append(v.message)
                    .append(Component.text(HudCompose.spaces(layout, half - v.width)).font(FONT[n]));
        }
        p.sendActionBar(drawn);
    }

    private HudCompose.State state(Player p) {
        CfPlayer cf = plugin.players().get(p);
        Character ch = cf == null ? null : cf.character();
        int maxAir = Math.max(1, p.getMaximumAir());
        double air = p.getRemainingAir() < maxAir ? Math.max(0, p.getRemainingAir()) / (double) maxAir : -1;
        return new HudCompose.State(ch == null ? "" : ch.id(), p.getHealth(), value(p, Attribute.MAX_HEALTH, 20), p.getAbsorptionAmount(),
                p.getFoodLevel(), armorProgress(p), air, p.getExp(), p.getLevel(),
                ch == null ? 0 : cf.ultimateCharge(), ch != null && cf.isUltimateReady(), tick / 10 % 2 == 0);
    }

    /**
     * Ou en est l'armure du joueur, pour la jauge des custom HUD : chaque piece portee compte un cran quand elle est en
     * diamant (ou mieux), un de plus quand elle porte alors Protection II. 0 : l'armure de depart (du fer) ; 8 : le
     * maximum d'une partie. -1 : aucune piece portee.
     */
    static double armorProgress(Player p) {
        int worn = 0, steps = 0;
        for (ItemStack piece : p.getInventory().getArmorContents()) {
            if (piece == null || piece.getType().isAir()) continue;
            worn++;
            String type = piece.getType().name();
            if (!type.startsWith("DIAMOND_") && !type.startsWith("NETHERITE_")) continue;
            steps++;
            if (piece.getEnchantmentLevel(Enchantment.PROTECTION) >= 2) steps++;
        }
        return worn == 0 ? -1 : steps;
    }

    private static double value(Player p, Attribute attribute, double fallback) {
        AttributeInstance instance = p.getAttribute(attribute);
        return instance == null ? fallback : instance.getValue();
    }

    // ---- les messages de la barre d'action ----

    /**
     * Un message pour la barre d'action de ce joueur. Rend vrai si un custom HUD est a son ecran : le message est alors
     * montre avec le dessin (l'appelant n'envoie rien) ; faux, l'appelant l'envoie lui-meme.
     */
    public boolean message(Player p, Component c) {
        // Le mannequin du mode test en troisieme personne : c'est son joueur qui voit la barre d'action.
        Player real = p;
        if (MannequinPlayer.isProxy(p)) {
            UUID controller = MannequinPlayer.controllerId(p);
            real = controller == null ? null : Bukkit.getPlayer(controller);
        }
        View v = real == null ? null : views.get(real.getUniqueId());
        if (v == null) return false;
        int n = mode(real, v);
        if (n == 0) return false;
        if (!c.equals(v.raw)) {
            v.raw = c;
            v.message = null;
            v.width = width(c, DEFAULT, false);
            v.dirty = true;
        }
        v.until = tick + MESSAGE_TICKS;
        show(real, v, n);
        return true;
    }

    /** La largeur du message a l'ecran : la police et le gras s'heritent du parent, comme le client les applique. */
    private int width(Component c, Key font, boolean bold) {
        Key own = c.style().font();
        if (own != null) font = own;
        TextDecoration.State state = c.style().decoration(TextDecoration.BOLD);
        if (state != TextDecoration.State.NOT_SET) bold = state == TextDecoration.State.TRUE;
        int w = c instanceof TextComponent text ? widths.width(font.asString(), text.content(), bold) : 0;
        for (Component child : c.children()) w += width(child, font, bold);
        return w;
    }

    /** Le meme message dans les polices haussees : il passe au-dessus de l'anneau du custom HUD 1. */
    private Component raised(Component c, Key font) {
        Key own = c.style().font();
        if (own != null) font = own;
        List<Component> children = new ArrayList<>(c.children().size());
        for (Component child : c.children()) children.add(raised(child, font));
        Key drawn = font.equals(DEFAULT) ? DEFAULT_RAISED : font.equals(ICONS) ? ICONS_RAISED : font;
        return c.font(drawn).children(children);
    }
}
