package com.kiokouwhite.crossfight.util;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Menu generique a options (choix de voie, categorie de Tutorat, pardon d'Omori...).
 */
public final class ChoiceMenu implements Listener {

    /**
     * model : une icone du pack complet ("icone/<model>") a la place de l'objet, quand le pack l'a (null : l'objet).
     * card : le personnage dont la carte illustree represente ce choix (un menu d'un ou deux choix qui ont tous leur
     * carte devient un menu a cartes, voir openCards ; null : pas de carte).
     */
    public record Option(Material icon, String name, List<String> lore, Runnable action, String model, String card) {
        public Option(Material icon, String name, List<String> lore, Runnable action) { this(icon, name, lore, action, null, null); }
        public Option(Material icon, String name, List<String> lore, Runnable action, String model) { this(icon, name, lore, action, model, null); }
        public Option withCard(String characterId) { return new Option(icon, name, lore, action, model, characterId); }
    }

    private static final class Holder implements InventoryHolder {
        Inventory inv;
        List<Option> options;
        Consumer<Player> onCancel;
        /** Celui pour qui le menu est ouvert (un joueur pilote voit le sien s'afficher chez son testeur). */
        Player owner;
        boolean done;
        /** Un menu en roue : pour chaque case du coffre, le choix qu'elle porte (-1 : aucun). Null : un menu en rangees. */
        int[] wheel;
        @Override public Inventory getInventory() { return inv; }
    }

    /** Les rangees du coffre d'un menu en roue, et le caractere de son image dans la police "choix". */
    private static final int WHEEL_ROWS = 5;
    private static final char WHEEL_IMAGE = '\uE030';

    /** Le choix (0, 1, 2) que porte une case de la roue, ou -1 : la roue est centree sur la case du milieu, coupee en trois parts. */
    private static int wheelSector(int slot) {
        int dx = (slot % 9 - 4) * 18, dy = (slot / 9 - 2) * 18;
        double d = Math.hypot(dx, dy);
        if (d < 1 || d > 41) return -1;
        double a = Math.toDegrees(Math.atan2(-dy, dx));
        if (a < 0) a += 360;
        // En haut (de 30 a 150 degres) le premier choix, en bas a gauche le deuxieme, en bas a droite le troisieme.
        return a > 30 && a < 150 ? 0 : a >= 150 && a < 270 ? 1 : 2;
    }

    /**
     * Un menu a trois choix presente en roue : un rond coupe en trois parts, une par choix, avec son icone
     * (tools/build_menu_choix.py dessine la roue ; l'ordre des choix est celui de ses parts : en haut, en bas a
     * gauche, en bas a droite). Chaque part est cliquable sur toute sa surface. Sans le pack complet charge, ou
     * avec un autre nombre de choix, c'est le menu en rangees.
     */
    public static void openWheel(Player p, String title, List<Option> options, Consumer<Player> onCancel) {
        if (options.size() != 3 || !Sounds.has("font.choix") || !Sounds.hasPackLoaded(p)) {
            Bukkit.getLogger().info("[Crossfight] Roue remplacee par le menu en rangees pour " + p.getName() + " : habillage dans le plugin = "
                    + Sounds.has("font.choix") + ", pack charge chez le joueur = " + Sounds.hasPackLoaded(p));
            open(p, title, options, onCancel);
            return;
        }
        Holder holder = new Holder();
        holder.options = options;
        holder.onCancel = onCancel;
        holder.owner = p;
        holder.wheel = new int[WHEEL_ROWS * 9];
        // Pas de titre ecrit : la roue parle d'elle-meme (le titre ne sert qu'au menu en rangees, sans le pack).
        Inventory inv = Bukkit.createInventory(holder, WHEEL_ROWS * 9, net.kyori.adventure.text.Component.text("\uE100" + WHEEL_IMAGE)
                .font(net.kyori.adventure.key.Key.key(Sounds.NS, "choix")).color(net.kyori.adventure.text.format.NamedTextColor.WHITE));
        holder.inv = inv;
        for (int slot = 0; slot < holder.wheel.length; slot++) {
            int k = holder.wheel[slot] = wheelSector(slot);
            if (k < 0) continue;
            Option o = options.get(k);
            List<String> lore = new ArrayList<>(o.lore());
            lore.add("");
            lore.add("<green>Clique pour choisir");
            // Un objet invisible : l'icone est dans l'image de la roue, la case ne porte que le nom et le clic.
            var item = Items.of(org.bukkit.Material.PAPER, "<gold><bold>" + o.name(), lore);
            var meta = item.getItemMeta();
            meta.setItemModel(new org.bukkit.NamespacedKey(Sounds.NS, "hidden"));
            item.setItemMeta(meta);
            inv.setItem(slot, item);
        }
        p.openInventory(inv);
        if (autoPick) {
            Option first = options.get(0);
            Bukkit.getScheduler().runTaskLater(com.kiokouwhite.crossfight.CrossfightPlugin.get(), () -> {
                if (holder.done) return;
                holder.done = true;
                for (Player viewer : new ArrayList<>(Bukkit.getOnlinePlayers()))
                    if (viewer.getOpenInventory().getTopInventory().getHolder() == holder) viewer.closeInventory();
                first.action().run();
            }, 30L);
        }
    }

    public static void open(Player p, String title, List<Option> options, Consumer<Player> onCancel) { open(p, title, options, onCancel, true, false); }

    /** Comme open, le titre centre sur la fenetre du pack d'interface et un pixel plus haut, les icones sans case dessous (le Tutorat de Byleth). */
    public static void openCentered(Player p, String title, List<Option> options, Consumer<Player> onCancel) { open(p, title, options, onCancel, true, true); }

    /** Comme open, mais sans titre ecrit sur la fenetre du pack d'interface (le titre reste sur le coffre de Minecraft, sans le pack). */
    public static void openUntitled(Player p, String title, List<Option> options) { open(p, title, options, null, false, false); }

    private static void open(Player p, String title, List<Option> options, Consumer<Player> onCancel, boolean written, boolean centered) {
        if (written && openCards(p, title, options, onCancel)) return;
        Holder holder = new Holder();
        holder.options = options;
        holder.onCancel = onCancel;
        holder.owner = p;
        int size = options.size() <= 5 ? 9 : Math.min(54, ((Math.min(options.size(), 54) + 8) / 9) * 9);
        if (options.size() > 54) options = options.subList(0, 54);
        Inventory inv = Bukkit.createInventory(holder, size, dressed(p, title, options.size(), size / 9, written, centered));
        holder.inv = inv;
        // Centre les options sur la premiere ligne si elles sont peu nombreuses.
        int n = options.size();
        int start = n <= 5 ? (9 - (n * 2 - 1)) / 2 : 0;
        int step = n <= 5 ? 2 : 1;
        for (int i = 0; i < n; i++) {
            Option o = options.get(i);
            List<String> lore = new ArrayList<>(o.lore());
            lore.add("");
            lore.add("<green>Clique pour choisir");
            var item = Items.of(o.icon(), "<gold><bold>" + o.name(), lore);
            if (o.model() != null && Sounds.has("icone." + o.model())) {
                var meta = item.getItemMeta();
                meta.setItemModel(new org.bukkit.NamespacedKey(Sounds.NS, "icone/" + o.model()));
                item.setItemMeta(meta);
            }
            inv.setItem(start + i * step, item);
        }
        p.openInventory(inv);
        if (autoPick && !options.isEmpty()) {
            // Tournage des videos du guide : le menu reste un instant a l'ecran, puis le premier choix est pris.
            Option first = options.get(0);
            Bukkit.getScheduler().runTaskLater(com.kiokouwhite.crossfight.CrossfightPlugin.get(), () -> {
                if (holder.done) return;
                holder.done = true;
                for (Player viewer : new ArrayList<>(Bukkit.getOnlinePlayers()))
                    if (viewer.getOpenInventory().getTopInventory().getHolder() == holder) viewer.closeInventory();
                first.action().run();
            }, 30L);
        }
    }

    /** Les rangees du coffre d'un menu a cartes. */
    private static final int CARDS_ROWS = 6;

    /**
     * Un menu d'un ou deux choix qui ont chacun leur carte de personnage (Option.card) : les cartes illustrees de
     * l'ecran de selection, cote a cote sous le titre (tools/build_menu_choix.py dessine la fenetre et ses places,
     * tools/build_selection.py les cartes, dans la police "carte_<personnage>"). Chaque carte se clique sur toute sa
     * moitie du coffre. Faux (rien n'est ouvert) sans le pack complet ou sans la carte d'un des personnages.
     */
    private static boolean openCards(Player p, String title, List<Option> options, Consumer<Player> onCancel) {
        int n = options.size();
        if (n < 1 || n > 2 || !Sounds.has("font.choix_cartes") || !Sounds.hasPackLoaded(p)) return false;
        for (Option o : options) if (o.card() == null || !Sounds.has("font.carte_" + o.card())) return false;
        Holder holder = new Holder();
        holder.options = options;
        holder.onCancel = onCancel;
        holder.owner = p;
        holder.wheel = new int[CARDS_ROWS * 9];
        var choix = net.kyori.adventure.key.Key.key(Sounds.NS, "choix_cartes");
        var white = net.kyori.adventure.text.format.NamedTextColor.WHITE;
        // La fenetre, puis chaque carte a sa place (les espaces de la police choix_cartes y menent), puis le titre.
        net.kyori.adventure.text.Component head = net.kyori.adventure.text.Component.text("\uE100" + (n == 2 ? "\uE031" : "\uE032") + "\uE101" + (n == 2 ? "\uE102" : "\uE105")).font(choix).color(white);
        for (int i = 0; i < n; i++) {
            // La carte en deux moities (le haut, un recul d'une carte, le bas : tools/build_selection.py, menu_card).
            head = head.append(net.kyori.adventure.text.Component.text("\uE000\uE002\uE001").font(net.kyori.adventure.key.Key.key(Sounds.NS, "carte_" + options.get(i).card())).color(white));
            String next = n == 1 ? "\uE106" : i == 0 ? "\uE103" : "\uE104";
            head = head.append(net.kyori.adventure.text.Component.text(next).font(choix).color(white));
        }
        // Le titre, centre sur le coffre : il part de x = 8, le milieu est a 88 (les espaces U+E110 a U+E117 valent 1 a 128).
        // Chaque lettre de la police de titre porte son blanc a droite : le dessin paraitrait deux pixels trop a gauche.
        Title t = fitTitle(title);
        int shift = t.width() < 0 ? 0 : (int) Math.round(80 - t.width() / 2 + 2 * t.scale());
        if (shift > 0) {
            StringBuilder sp = new StringBuilder();
            for (int k = 0; k < 8; k++) if ((shift & (1 << k)) != 0) sp.append((char) (0xE110 + k));
            head = head.append(net.kyori.adventure.text.Component.text(sp.toString()).font(choix).color(white));
        }
        Inventory inv = Bukkit.createInventory(holder, CARDS_ROWS * 9, head.append(t.text()));
        holder.inv = inv;
        for (int slot = 0; slot < holder.wheel.length; slot++) {
            int col = slot % 9;
            // Deux cartes : les quatre colonnes de gauche pour la premiere, les quatre de droite pour la seconde.
            int k = holder.wheel[slot] = n == 1 ? 0 : col <= 3 ? 0 : col >= 5 ? 1 : -1;
            if (k < 0) continue;
            Option o = options.get(k);
            List<String> lore = new ArrayList<>(o.lore());
            lore.add("");
            lore.add("<green>Clique pour choisir");
            // Un objet invisible : la carte est dans l'image du menu, la case ne porte que le nom et le clic.
            var item = Items.of(Material.PAPER, "<gold><bold>" + o.name(), lore);
            var meta = item.getItemMeta();
            meta.setItemModel(new org.bukkit.NamespacedKey(Sounds.NS, "hidden"));
            item.setItemMeta(meta);
            inv.setItem(slot, item);
        }
        p.openInventory(inv);
        if (autoPick) {
            Option first = options.get(0);
            Bukkit.getScheduler().runTaskLater(CrossfightPlugin.get(), () -> {
                if (holder.done) return;
                holder.done = true;
                for (Player viewer : new ArrayList<>(Bukkit.getOnlinePlayers()))
                    if (viewer.getOpenInventory().getTopInventory().getHolder() == holder) viewer.closeInventory();
                first.action().run();
            }, 30L);
        }
        return true;
    }

    /** La couleur du titre sur la fenetre du pack d'interface (le brun de ses textes). */
    private static final net.kyori.adventure.text.format.TextColor INK = net.kyori.adventure.text.format.TextColor.color(0x3E426E);

    /**
     * Le titre du menu. Avec le pack complet charge, l'image du pack d'interface qui habille le coffre
     * (tools/build_menu_choix.py : une image par forme de menu, dans la police "choix") puis le titre, en clair,
     * dans la couleur du pack ; sinon le titre tel quel, sur le coffre de Minecraft.
     */
    private static net.kyori.adventure.text.Component dressed(Player p, String title, int choices, int rows, boolean written, boolean centered) {
        net.kyori.adventure.text.Component plain = Msg.mm(title);
        if (!Sounds.has("font.choix") || !Sounds.hasPackLoaded(p)) return plain;
        char image = (char) (choices <= 5 ? 0xE010 + Math.max(1, choices) - 1 : 0xE020 + Math.max(1, Math.min(6, rows)) - 1);
        if (!written) return net.kyori.adventure.text.Component.text("\uE100" + image)
                .font(net.kyori.adventure.key.Key.key(Sounds.NS, "choix")).color(net.kyori.adventure.text.format.NamedTextColor.WHITE);
        net.kyori.adventure.text.Component head = net.kyori.adventure.text.Component.text("\uE100" + image + "\uE101")
                .font(net.kyori.adventure.key.Key.key(Sounds.NS, centered && choices <= 5 && Sounds.has("font.choix_nu") ? "choix_nu" : "choix")).color(net.kyori.adventure.text.format.NamedTextColor.WHITE);
        if (!centered || !Sounds.has("font.choix_cartes")) return head.append(fittedTitle(title));
        // Centre sur le coffre, comme le titre d'un menu a cartes (openCards) : il part de x = 8, le milieu est a 88.
        Title t = fitTitle(title, true);
        int shift = t.width() < 0 ? 0 : (int) Math.round(80 - t.width() / 2 + 2 * t.scale());
        if (shift > 0) {
            StringBuilder sp = new StringBuilder();
            for (int k = 0; k < 8; k++) if ((shift & (1 << k)) != 0) sp.append((char) (0xE110 + k));
            head = head.append(net.kyori.adventure.text.Component.text(sp.toString())
                    .font(net.kyori.adventure.key.Key.key(Sounds.NS, "choix_cartes")).color(net.kyori.adventure.text.format.NamedTextColor.WHITE));
        }
        return head.append(t.text());
    }

    /**
     * Le titre ecrit sur la fenetre du pack d'interface, dans la police de titre du pack (tools/build_selection.py),
     * sinon celle de Minecraft. Trop large pour le cadre, il passe dans la meme police en plus petit, puis il est coupe.
     */
    private static net.kyori.adventure.text.Component fittedTitle(String title) { return fitTitle(title).text(); }

    /** Un titre pret a ecrire, sa largeur en pixels d'interface (-1 : inconnue, dans la police de Minecraft) et sa taille
     *  par rapport a la police de titre normale. */
    private record Title(net.kyori.adventure.text.Component text, double width, double scale) {}

    private static Title fitTitle(String title) { return fitTitle(title, false); }

    /** raised : dans la variante de la police un pixel plus haut ("_haut", tools/build_selection.py), quand le pack l'a. */
    private static Title fitTitle(String title, boolean raised) {
        String text = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(Msg.mm(title));
        String font = Sounds.has("font.hud_titre") ? "hud_titre" : null;
        double scale = 1.0;
        if (font != null) {
            if (titleWidth(text) > TITLE_MAX && Sounds.has("font.hud_titre_petit")) { font = "hud_titre_petit"; scale = 14.0 / 17.0; }
            if (titleWidth(text) * scale > TITLE_MAX && Sounds.has("font.hud_titre_mini")) { font = "hud_titre_mini"; scale = 11.5 / 17.0; }
            if (titleWidth(text) * scale > TITLE_MAX) {
                String cut = text;
                while (cut.length() > 1 && (titleWidth(cut) + 3 * 6.9) * scale > TITLE_MAX) cut = cut.substring(0, cut.length() - 1);
                text = cut.stripTrailing() + "...";
            }
        }
        if (raised && font != null && Sounds.has("font." + font + "_haut")) font += "_haut";
        return new Title(net.kyori.adventure.text.Component.text(text)
                .font(font != null ? net.kyori.adventure.key.Key.key(Sounds.NS, font) : net.kyori.adventure.key.Key.key("minecraft", "default")).color(INK),
                font != null ? titleWidth(text) * scale : -1, scale);
    }

    /** La largeur que peut prendre un titre sur la fenetre du pack d'interface (en pixels d'interface) : du debut du titre
     *  au bord interieur du cadre, avec une marge. */
    static final double TITLE_MAX = 164;

    /**
     * La largeur d'un titre dans la police de titre du pack d'interface, a sa taille normale (17), en pixels
     * d'interface : une police en capitales, mesuree une fois (tools/build_selection.py, hud_titre) ; une lettre fait
     * de 7,8 a 11,8 pixels, l'espace 5,9.
     */
    static double titleWidth(String s) {
        double w = 0;
        for (char c : s.toUpperCase(java.util.Locale.ROOT).toCharArray()) {
            w += switch (c) {
                case ' ' -> 5.9;
                case ':', '!', '.', ',', '\'' -> 6.9;
                case 'I', '1', '(', ')' -> 7.8;
                case 'S', '2', '3', '?' -> 8.8;
                case 'M', 'W', 'X', 'Y' -> 11.8;
                case 'B', 'E', 'F', 'O', 'P', 'Z', '0', '5', '6', '7', '8', '9', '-', '\u00C9', '\u00C8', '\u00CA', '\u00CB' -> 9.8;
                default -> 10.8;
            };
        }
        return w;
    }

    /**
     * Le titre d'un coffre de {@code rows} rangees pleines habille de la fenetre du pack d'interface (le sac a dos
     * d'equipe...) : son image, puis le titre ecrit dessus ; sans le pack complet, le titre seul sur le coffre de Minecraft.
     */
    public static net.kyori.adventure.text.Component window(Player p, String title, int rows) { return dressed(p, title, 9, rows, true, false); }

    /** Vrai pendant le tournage des videos (/cf tournage) : chaque menu choisit tout seul sa premiere option. */
    public static boolean autoPick;

    public static void open(Player p, String title, List<Option> options) {
        open(p, title, options, null);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack it = e.getCurrentItem();
        if (it == null || it.getType().isAir()) return;
        int n = h.options.size();
        int idx;
        if (h.wheel != null) {
            idx = e.getRawSlot() >= 0 && e.getRawSlot() < h.wheel.length ? h.wheel[e.getRawSlot()] : -1;
            if (idx < 0) return;
        } else {
            int start = n <= 5 ? (9 - (n * 2 - 1)) / 2 : 0;
            int step = n <= 5 ? 2 : 1;
            idx = (e.getRawSlot() - start) / step;
            if (idx < 0 || idx >= n || (e.getRawSlot() - start) % step != 0) return;
        }
        h.done = true;
        p.closeInventory();
        Bukkit.getScheduler().runTask(CrossfightPlugin.get(), h.options.get(idx).action());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        if (!h.done && h.onCancel != null && e.getPlayer() instanceof Player p) {
            h.done = true;
            Player owner = h.owner != null ? h.owner : p;
            Bukkit.getScheduler().runTask(CrossfightPlugin.get(), () -> h.onCancel.accept(owner));
        }
    }
}
