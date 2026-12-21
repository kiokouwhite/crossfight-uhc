package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapCursor;
import org.bukkit.map.MapCursorCollection;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.map.MinecraftFont;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.Map;
import java.util.UUID;

/**
 * La carte de la map (/cf map) : un objet de carte qu'on tient en main et qui dit ou est quoi. Toute la map y tient,
 * d'un bord a l'autre de la bordure de depart, le nord en haut. Le fond est le terrain vu de biais depuis le sud, comme
 * une petite maquette posee sur une table, a la maniere du mod Diorama : les reliefs se dressent, les falaises ont un
 * flanc, les arbres et les montagnes jettent leur ombre (le soleil vient de l'ouest), l'eau fonce avec la profondeur, et
 * ce qui n'est pas sur la map reste sous des nuages. Les lieux et l'arene s'y voient tels qu'ils sont batis ; chaque lieu pose est cerne a sa couleur, avec
 * son nom, l'arene de Ferox aussi (le nom est ecrit sous une marque que le pack efface : sans le pack, un point blanc) ; le cadre rouge est la bordure du moment, qui se resserre.
 * Le pointeur blanc est celui qui tient la carte (il tourne avec lui), les marques bleues sont ses coequipiers : la
 * carte est dessinee pour chaque joueur. Les adversaires n'y sont jamais.
 *
 * C'est une seule carte de Minecraft pour tout le serveur (son numero est garde dans config.yml, pour ne pas en
 * creer une a chaque demarrage), dont le dessin est fait ici au lieu d'etre celui du terrain.
 *
 * Pour un admin, la carte sert aussi a se deplacer : un clic droit, carte en main, fait apparaitre une croix rouge
 * dessus. Minecraft n'a pas de curseur sur une carte tenue en main : c'est le regard qui en tient lieu. Tourner la
 * tete a droite pousse la croix vers l'est, baisser les yeux la pousse vers le sud ; un clic teleporte la ou elle est.
 */
public final class WorldMap implements Listener {

    private static final int SIZE = 128, MARGIN = 6;
    /** L'onglet du « N » (le bleu nuit du pack d'interface), la bordure, et l'encre du « N ». */
    private static final Color FRAME = new Color(24, 26, 48), BORDER = new Color(230, 30, 30), INK = new Color(255, 240, 214);

    /** Les couleurs des lieux, dans l'ordre : celle de leur contour sur la carte, et celle de leur ligne dans la legende. */
    private static final Color[] TINTS = {new Color(176, 46, 38), new Color(60, 68, 170), new Color(94, 124, 22), new Color(240, 200, 40), new Color(137, 50, 184),
            new Color(230, 128, 30), new Color(22, 156, 156), new Color(243, 139, 170), new Color(128, 199, 31), new Color(58, 179, 218), new Color(199, 78, 189),
            new Color(131, 84, 50), new Color(240, 240, 240), new Color(90, 90, 90)};
    private static final String[] TINT_TAGS = {"<red>", "<blue>", "<dark_green>", "<yellow>", "<dark_purple>", "<gold>", "<dark_aqua>", "<light_purple>", "<green>",
            "<aqua>", "<light_purple>", "<#835432>", "<white>", "<dark_gray>"};

    /**
     * La visee. La carte tenue a deux mains n'est a plat devant les yeux que le regard baisse : la croix la parcourt
     * de haut en bas entre ces deux inclinaisons (en degres), et d'un bord a l'autre sur le meme angle.
     */
    private static final float LOOK_TOP = 46f, LOOK_BOTTOM = 89f, LOOK_MIDDLE = (LOOK_TOP + LOOK_BOTTOM) / 2;
    /** Positions de marque (deux par pixel de la carte) parcourues par degre de regard. */
    private static final float UNITS = 256f / (LOOK_BOTTOM - LOOK_TOP);
    /** En ticks : le temps avant qu'un clic compte (celui qui ouvre la visee ne la valide pas), et la duree d'une visee. */
    private static final int ARMED = 10, PATIENCE = 20 * 90;

    private final CrossfightPlugin plugin;
    private final NamespacedKey mark;
    private MapView view;

    /** La visee d'un admin : son regard d'avant (rendu a la fin), le lacet qui met la croix au milieu, et la croix. */
    private static final class Aim {
        final float yaw, pitch;
        float zero;
        final int since;
        /** La croix, en position de marque : de -128 (ouest, nord) a 127 (est, sud). */
        int u, v;
        int sent = -100, told = -100;

        Aim(float yaw, float pitch, int since) { this.yaw = yaw; this.pitch = pitch; this.zero = yaw; this.since = since; }
    }

    /** L'hologramme : son lisere lumineux, et le noir autour du disque. */
    private static final Color[] RAINBOW = {new Color(70, 110, 255), new Color(110, 190, 255), new Color(60, 80, 230), new Color(150, 90, 240), new Color(220, 80, 220),
            new Color(255, 70, 80), new Color(235, 50, 60), new Color(200, 70, 200)};
    private static final Color CRUST = new Color(45, 16, 70);
    private static final Color GLOW = new Color(120, 255, 240), VOID = new Color(8, 14, 30);

    private final Map<UUID, Aim> aims = new HashMap<>();
    /** Le tick de la fin de la derniere visee de chacun : un clic maintenu ne la rouvre pas aussitot. */
    private final Map<UUID, Integer> rested = new HashMap<>();
    private BukkitTask tracking;

    public WorldMap(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.mark = new NamespacedKey(plugin, "carte");
    }

    /** La carte du serveur : retrouvee par son numero (ou creee), son dessin remplace par le notre. */
    private MapView view() {
        if (view != null) return view;
        int id = plugin.getConfig().getInt("carte.id", -1);
        @SuppressWarnings("deprecation")
        MapView v = id >= 0 ? Bukkit.getMap(id) : null;
        if (v == null) {
            v = Bukkit.createMap(plugin.game().world());
            plugin.getConfig().set("carte.id", v.getId());
            plugin.saveConfig();
        }
        for (MapRenderer r : new ArrayList<>(v.getRenderers())) v.removeRenderer(r);
        v.setTrackingPosition(false);
        v.setUnlimitedTracking(false);
        v.setLocked(true);
        v.addRenderer(new Painter());
        return view = v;
    }

    /** Au demarrage : les cartes deja distribuees retrouvent leur dessin (il n'est pas garde par le serveur). */
    public void attach() {
        if (plugin.getConfig().getInt("carte.id", -1) >= 0) view();
    }

    private boolean isMap(ItemStack it) {
        return it != null && it.getType() == Material.FILLED_MAP && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(mark, PersistentDataType.BYTE);
    }

    /** Les lieux de la map, dans un ordre stable (celui de leur nom) : chacun garde sa couleur. */
    private List<Structures.Placed> places(World w) {
        List<Structures.Placed> out = new ArrayList<>(plugin.structures().placed(w));
        out.sort(java.util.Comparator.comparing(Structures.Placed::name));
        return out;
    }

    /** La legende de la carte : un lieu par ligne (a sa couleur), l'arene, puis les deux lignes qui disent quoi est quoi. */
    private List<String> legend(List<Structures.Placed> places) {
        Location arena = plugin.ferox().centre();
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < places.size(); i++) {
            Structures.Placed pl = places.get(i);
            String use = plugin.places().label(pl.name());
            lines.add(TINT_TAGS[i % TINT_TAGS.length] + "■ <white>" + plugin.structures().title(pl.name()) + " <gray>" + (pl.x() + pl.sx() / 2) + ", " + (pl.z() + pl.sz() / 2)
                    + (use != null ? " <dark_gray>- <yellow>" + use : ""));
        }
        lines.add("<#96603a>● <white>Arene de Ferox <gray>" + arena.getBlockX() + ", " + arena.getBlockZ());
        lines.add("<gray>Pointeur blanc : toi. Marques bleues : ton equipe.");
        lines.add("<gray>Cadre rouge : la bordure.");
        return lines;
    }

    /** L'objet carte de ce joueur, avec sa legende. */
    private ItemStack item(Player p, List<String> lines) {
        ItemStack map = new ItemStack(Material.FILLED_MAP);
        MapMeta meta = (MapMeta) map.getItemMeta();
        meta.setMapView(view());
        meta.displayName(Msg.mm("<gold>Carte de la map").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String l : lines) lore.add(Msg.mm(l).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        if (admin(p)) lore.add(Msg.mm("<yellow>Admin : clic droit pour viser, clic pour s'y teleporter.").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.lore(lore);
        // Dans l'inventaire : son icone du pack complet, quand il en a une (tools/build_icones.py : "carte"). En main, c'est toujours la carte.
        if (com.kiokouwhite.crossfight.util.Sounds.has("icone.carte")) meta.setItemModel(new NamespacedKey(com.kiokouwhite.crossfight.util.Sounds.NS, "icone/carte"));
        meta.getPersistentDataContainer().set(mark, PersistentDataType.BYTE, (byte) 1);
        map.setItemMeta(meta);
        return map;
    }

    /**
     * Pose la carte dans cette case de l'inventaire, sans rien dire (en mode test, /cf change la met a cote du sac a dos
     * d'equipe). Une carte deja dans l'inventaire est retiree ; ce qui occupait la case passe ailleurs, ou tombe a ses pieds.
     */
    public void put(Player p, int slot) {
        ItemStack map = item(p, legend(places(plugin.game().world())));
        var inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (isMap(inv.getItem(i))) inv.setItem(i, null);
        ItemStack there = inv.getItem(slot);
        inv.setItem(slot, map);
        if (there != null && !there.getType().isAir())
            for (ItemStack left : inv.addItem(there).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }

    /** Met la carte dans la main du joueur (ce qu'il tenait passe ailleurs dans son inventaire), et lui dit ce qu'on y voit. */
    public void give(Player p) {
        World w = plugin.game().world();
        List<Structures.Placed> places = places(w);
        List<String> lines = legend(places);
        ItemStack map = item(p, lines);

        var inv = p.getInventory();
        // Une carte deja dans l'inventaire est remplacee (sa legende est a jour).
        for (int i = 0; i < inv.getSize(); i++) if (isMap(inv.getItem(i))) inv.setItem(i, null);
        ItemStack held = inv.getItemInMainHand();
        if (!held.getType().isAir()) {
            int free = inv.firstEmpty();
            if (free < 0) { Msg.send(p, "<red>Ton inventaire est plein : libere une place pour la carte."); return; }
            inv.setItem(free, held);
        }
        inv.setItemInMainHand(map);
        Msg.send(p, "<gold>La carte est dans ta main. <gray>Le nord est en haut ; elle couvre toute la map, d'un bord a l'autre de la bordure.");
        for (String l : lines.subList(0, lines.size() - 2)) Msg.send(p, l);
        if (places.isEmpty()) {
            // Une carte sans lieux : on le dit, et a un admin pourquoi (les lieux ne viennent pas avec le plugin).
            Msg.send(p, "<gray>Aucun lieu n'est pose sur cette map.");
            String advice = admin(p) ? plugin.structures().advice(w) : null;
            if (advice != null) Msg.send(p, "<yellow>Admin : <gray>" + advice);
        }
        Msg.send(p, "<white>Clic droit<gray> avec la carte : un curseur suit ton regard, passe-le sur un lieu pour voir son nom.");
        if (admin(p)) Msg.send(p, "<yellow>Admin : <white>clic<gray> pendant que le curseur est la pour te teleporter a l'endroit vise.");
    }

    // ------------------------------------------------------------------------------------------------- la visee

    private boolean admin(Player p) {
        return p.hasPermission("crossfight.admin");
    }

    private boolean holds(Player p) {
        return isMap(p.getInventory().getItemInMainHand()) || isMap(p.getInventory().getItemInOffHand());
    }

    private double scale() {
        return span() / (2.0 * Math.max(50, plugin.game().rules().value("bordure")));
    }

    /** La largeur que prend la bordure sur la carte, en pixels : l'hologramme remplit la carte, la pointe la plus avancee de ce disque-ci touche le bord. */
    private double span() {
        if (!plugin.disc().on()) return SIZE - 2.0 * MARGIN;
        World w = plugin.game().world();
        return (SIZE - 2.0) / (w == null ? Disc.MAX : Disc.widest(w.getSeed()));
    }

    /** Le cercle de fissure d'un lieu : ses demi-axes sur la carte, autour de son cadre. */
    private static double[] ring(double[] f) {
        return new double[]{f[2] * 1.04 + 0.5, f[3] * 1.04 + 0.5};
    }

    /** Le rayon du cercle de fissure dans cette direction, en parts de ses demi-axes : il ondule et se brise, jamais deux fois pareil d'un lieu a l'autre. */
    private static double crack(int place, double angle) {
        Random r = new Random(place * 7349L + 17);
        double v = 1;
        int[] waves = {2, 3, 5, 8};
        for (int k = 0; k < waves.length; k++) v += (0.03 + r.nextDouble() * 0.04) * Math.sin(angle * waves[k] + r.nextDouble() * Math.PI * 2);
        // Des eclats : le trait saute d'un cran a intervalles inegaux.
        int parts = 9 + r.nextInt(5);
        double at = ((angle / (2 * Math.PI)) % 1.0 + 1.0) % 1.0 * parts;
        double[] jump = new double[parts];
        for (int k = 0; k < parts; k++) jump[k] = (r.nextDouble() - 0.5) * 0.14;
        return v + jump[(int) at % parts];
    }

    /** Ou est la croix dans le monde : {x, z}, jamais au-dela de la bordure de depart. */
    private int[] pointed(Aim aim) {
        int border = Math.max(50, plugin.game().rules().value("bordure"));
        double scale = scale();
        // La carte est vue de biais : c'est le relief dessine sous la croix qui dit ou elle est.
        Picture pic = picture();
        double[] at = pic != null ? pic.world((aim.u + 128) / 2, (aim.v + 128) / 2, scale) : new double[]{aim.u / (2 * scale), aim.v / (2 * scale)};
        return new int[]{(int) Math.max(-border + 1, Math.min(border - 1, Math.round(at[0]))),
                (int) Math.max(-border + 1, Math.min(border - 1, Math.round(at[1])))};
    }

    /** Ce qu'il y a a cet endroit de la map : le titre d'un lieu, l'arene, ou rien. */
    private String nameAt(World w, int x, int z) {
        for (Structures.Placed pl : places(w)) if (x >= pl.x() && x < pl.x() + pl.sx() && z >= pl.z() && z < pl.z() + pl.sz()) return plugin.structures().title(pl.name());
        Location arena = plugin.ferox().centre();
        return Math.hypot(x - arena.getX(), z - arena.getZ()) <= 92 ? "Arene de Ferox" : null;
    }

    /** Un clic droit avec la carte ouvre le curseur (tout le monde) ; ensuite, n'importe quel clic le valide ou le ferme. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL) return;
        Player p = e.getPlayer();
        Aim aim = aims.get(p.getUniqueId());
        if (aim != null) {
            e.setCancelled(true);
            // Jeter la carte fait aussi un geste du bras : sans elle, ce n'est pas un clic sur la carte.
            if (holds(p) && Bukkit.getCurrentTick() - aim.since >= ARMED) jump(p, aim);
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isMap(e.getItem()) || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        if (Bukkit.getCurrentTick() - rested.getOrDefault(p.getUniqueId(), -100) < ARMED) { e.setCancelled(true); return; }
        // Une porte, un coffre, un levier : le clic est pour eux.
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable()) return;
        e.setCancelled(true);
        aim(p);
    }

    /** Pendant la visee, un coup donne a ce qui passe devant est un clic comme un autre. */
    @EventHandler(priority = EventPriority.LOW)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        Aim aim = aims.get(p.getUniqueId());
        if (aim == null) return;
        e.setCancelled(true);
        if (holds(p) && Bukkit.getCurrentTick() - aim.since >= ARMED) jump(p, aim);
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        if (!e.isSneaking()) return;
        Aim aim = aims.remove(e.getPlayer().getUniqueId());
        if (aim != null) drop(e.getPlayer(), aim, "<gray>Curseur ferme.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        aims.remove(e.getPlayer().getUniqueId());
        rested.remove(e.getPlayer().getUniqueId());
    }

    private void aim(Player p) {
        Location at = p.getLocation();
        Aim aim = new Aim(at.getYaw(), at.getPitch(), Bukkit.getCurrentTick());
        aims.put(p.getUniqueId(), aim);
        // Le regard baisse sur la carte : elle se leve en entier, la croix en son milieu.
        if (at.getPitch() < LOOK_TOP + 3 || at.getPitch() > LOOK_BOTTOM - 3) p.setRotation(at.getYaw(), LOOK_MIDDLE);
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
        Msg.send(p, admin(p) ? "<gold>Curseur sur la carte. <gray>Il suit ton regard : passe-le sur un lieu pour voir son nom, <white>clic<gray> pour t'y teleporter, <white>accroupi<gray> pour fermer."
                : "<gold>Curseur sur la carte. <gray>Il suit ton regard : passe-le sur un lieu pour voir son nom. <white>Clic<gray> ou <white>accroupi<gray> pour fermer.");
        if (tracking == null) tracking = Bukkit.getScheduler().runTaskTimer(plugin, this::track, 1L, 1L);
    }

    /** A chaque tick : la croix suit le regard de ceux qui visent ; la carte leur est renvoyee des qu'elle bouge. */
    private void track() {
        int now = Bukkit.getCurrentTick();
        for (var it = aims.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Player p = Bukkit.getPlayer(entry.getKey());
            Aim aim = entry.getValue();
            if (p == null) { it.remove(); continue; }
            String end = !holds(p) ? "<gray>Curseur ferme : la carte n'est plus dans ta main." : now - aim.since > PATIENCE ? "<gray>Curseur ferme." : null;
            if (end != null) { it.remove(); drop(p, aim, end); continue; }
            Location at = p.getLocation();
            // Le lacet, ramene entre -180 et 180 autour de celui qui met la croix au milieu. Pousser la croix contre
            // un bord deplace ce milieu : des qu'on revient, elle repart (comme une souris au bord de l'ecran).
            float turn = at.getYaw() - aim.zero;
            turn -= 360f * Math.round(turn / 360f);
            float edge = 127.4f / UNITS;
            if (turn > edge) { aim.zero += turn - edge; turn = edge; }
            if (turn < -edge) { aim.zero += turn + edge; turn = -edge; }
            int u = Math.max(-128, Math.min(127, Math.round(turn * UNITS)));
            int v = Math.max(-128, Math.min(127, Math.round((at.getPitch() - LOOK_MIDDLE) * UNITS)));
            boolean moved = u != aim.u || v != aim.v;
            aim.u = u;
            aim.v = v;
            if (moved || now - aim.sent >= 20) { aim.sent = now; p.sendMap(view()); }
            if ((moved && now - aim.told >= 2) || now - aim.told >= 20) { aim.told = now; tell(p, aim); }
        }
        if (aims.isEmpty() && tracking != null) { tracking.cancel(); tracking = null; }
    }

    /** Dans la barre d'action : ou pointe la croix, et ce qu'il y a la. */
    private void tell(Player p, Aim aim) {
        World w = plugin.game().world();
        int[] at = pointed(aim);
        String name = nameAt(w, at[0], at[1]);
        boolean out = !w.getWorldBorder().isInside(new Location(w, at[0] + 0.5, 64, at[1] + 0.5));
        if (!admin(p) && plugin.headquarters().seesAll(p)) {
            Player near = nearest(p, aim);
            Msg.actionBar(p, near == null ? "<gray>Vise la marque rouge d'un joueur" : "<red>" + near.getName() + " <gray>- clic : ouvrir sa fiche");
            return;
        }
        Hover over = hovered(aim);
        if (over != null) name = over.name;
        if (!admin(p)) { Msg.actionBar(p, name != null ? "<gold>" + name : "<gray>Passe le curseur sur un lieu"); return; }
        Msg.actionBar(p, "<white>x " + at[0] + "  z " + at[1] + (name != null ? " <gray>- <gold>" + name : "") + (out ? " <gray>- <red>hors de la bordure" : "")
                + " <gray>- clic : s'y teleporter");
    }

    /** Un lieu sous le curseur : son nom, et ou l'ecrire (en position de marque, sous son cadre). */
    private record Hover(String name, int u, int v) {}

    /** Le cadre d'un lieu sur la carte, en pixels : {milieu x, milieu y, demi-largeur, demi-hauteur}. Jamais minuscule. */
    private static double[] frame(Picture pic, double x, double z, double sx, double sz, double scale) {
        // Pose au niveau du terrain autour du lieu (le plus bas de ses quatre coins), pas sur ses toits : le cadre
        // d'une tour ou d'une ile volante ne grimpe pas avec elle.
        double[] c = pic.at(x + sx / 2, z + sz / 2, scale, pic.ground);
        double flat = (OFFSET + (SIZE / 2.0 + (z + sz / 2) * scale) * SUB * TILT) / SUB, lift = Double.MAX_VALUE;
        for (int k = 0; k < 4; k++) {
            double cx = x + (k % 2) * sx, cz = z + (k / 2) * sz;
            lift = Math.min(lift, (OFFSET + (SIZE / 2.0 + cz * scale) * SUB * TILT) / SUB - pic.at(cx, cz, scale, pic.ground)[1]);
        }
        return new double[]{c[0], flat - Math.max(0, lift), Math.max(3.5, sx * scale / 2 + 1.5), Math.max(3, sz * scale * TILT / 2 + 1.5)};
    }

    /** Les cadres de la carte : chaque lieu pose, puis l'arene de Ferox en dernier. */
    private List<double[]> frames(Picture pic, List<Structures.Placed> places, double scale) {
        List<double[]> all = new ArrayList<>();
        for (Structures.Placed pl : places) all.add(frame(pic, pl.x(), pl.z(), pl.sx(), pl.sz(), scale));
        Location arena = plugin.ferox().centre();
        all.add(frame(pic, arena.getX() - 60, arena.getZ() - 60, 120, 120, scale));
        return all;
    }

    /** Le lieu dont le cadre est sous le curseur (le plus proche de son milieu s'il y en a plusieurs), ou null. */
    private Hover hovered(Aim aim) {
        Picture pic = picture();
        List<Structures.Placed> places = places(plugin.game().world());
        List<double[]> all = frames(pic, places, scale());
        double px = (aim.u + 128) / 2.0, py = (aim.v + 128) / 2.0, low = Double.MAX_VALUE;
        Hover best = null;
        for (int i = 0; i < all.size(); i++) {
            double[] f = all.get(i);
            double[] axes = ring(f);
            double far = Math.hypot(px - f[0], py - f[1]);
            if (Math.hypot((px - f[0]) / (axes[0] + 1.5), (py - f[1]) / (axes[1] + 1.5)) > 1) continue;
            if (far >= low) continue;
            low = far;
            String name = i < places.size() ? plugin.structures().title(places.get(i).name()) : "Arene de Ferox";
            best = new Hover(name, (int) Math.max(-128, Math.min(127, Math.round(f[0] * 2 - 128))), (int) Math.max(-128, Math.min(118, Math.round((f[1] + axes[1] * 1.1) * 2 - 128 + 3))));
        }
        return best;
    }

    /** Le joueur dont la marque est la plus proche de la croix (a douze positions au plus), ou null. */
    private Player nearest(Player p, Aim aim) {
        double scale = scale();
        Picture pic = picture();
        Player best = null;
        double low = 12;
        for (Player t : plugin.headquarters().targets(p)) {
            byte[] at = mark(pic, t.getLocation().getX(), t.getLocation().getZ(), scale);
            double far = Math.hypot(at[0] - aim.u, at[1] - aim.v);
            if (far < low) { low = far; best = t; }
        }
        return best;
    }

    /** La visee s'arrete sans teleportation : le regard d'avant est rendu, la croix quitte la carte. */
    private void drop(Player p, Aim aim, String why) {
        rested.put(p.getUniqueId(), Bukkit.getCurrentTick());
        p.setRotation(aim.yaw, aim.pitch);
        p.sendMap(view());
        Msg.actionBar(p, why);
    }

    /** Le clic : teleporte la ou est la croix, au sol de l'endroit (ou tout pres, s'il n'y en a pas ou s'il est dangereux). */
    private void jump(Player p, Aim aim) {
        aims.remove(p.getUniqueId());
        rested.put(p.getUniqueId(), Bukkit.getCurrentTick());
        // Au quartier general, la croix designe un joueur : sa fiche s'ouvre (un admin, lui, se teleporte).
        if (!admin(p) && plugin.headquarters().seesAll(p)) {
            Player near = nearest(p, aim);
            drop(p, aim, near == null ? "<gray>Aucun joueur sous la croix." : "<gold>" + near.getName());
            if (near != null) plugin.headquarters().open(p, near);
            return;
        }
        if (!admin(p)) { drop(p, aim, "<gray>Curseur ferme."); return; }
        World w = plugin.game().world();
        int[] at = pointed(aim);
        String name = nameAt(w, at[0], at[1]);
        Msg.actionBar(p, "<gray>Teleportation...");
        w.getChunkAtAsync(at[0] >> 4, at[1] >> 4).thenAccept(chunk -> {
            if (!p.isOnline()) return;
            Block ground = landing(w, at[0], at[1], p.getGameMode() == org.bukkit.GameMode.SURVIVAL || p.getGameMode() == org.bukkit.GameMode.ADVENTURE);
            if (ground == null) {
                drop(p, aim, "<gray>Pas de sol sur ou se poser a cet endroit.");
                return;
            }
            Location to = new Location(w, ground.getX() + 0.5, ground.getY() + 1, ground.getZ() + 0.5, aim.yaw, aim.pitch);
            p.setFallDistance(0);
            p.teleport(to);
            p.sendMap(view());
            p.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.3f);
            Msg.send(p, "<green>Teleporte" + (name != null ? " a <gold>" + name + "<green>" : "") + " : <white>" + to.getBlockX() + ", " + to.getBlockY() + ", " + to.getBlockZ() + "<green>.");
        });
    }

    /**
     * Le bloc sur lequel se poser, a cet endroit ou a quelques blocs de la : celui de {@link #stand}, sauf s'il n'y en
     * a pas (une faille jusqu'au vide) ou s'il blesse un joueur en survie (lave, magma, feu, cactus).
     */
    private Block landing(World w, int x, int z, boolean fragile) {
        for (int r = 0; r <= 8; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            Block b = stand(w, x + dx, z + dz);
            if (b == null) continue;
            if (fragile && (HARMFUL.contains(b.getType()) || HARMFUL.contains(b.getRelative(BlockFace.UP).getType()))) continue;
            return b;
        }
        return null;
    }

    /**
     * Le bloc qui porte, dans cette colonne. En pleine nature, le plus haut. Dans un lieu ou dans l'arene, le plus
     * haut est souvent un toit, un dome, le haut d'une tour : c'est le premier endroit ou l'on tient debout a partir
     * du niveau du sol du lieu (sa rue, son rez-de-chaussee) ; sur de l'eau, on se pose a sa surface.
     */
    /** Le bloc qui porte, dans cette colonne (voir {@link #stand}) : pour qui doit poser quelque chose au sol d'un lieu. */
    public Block standAt(World w, int x, int z) { return stand(w, x, z); }

    private Block stand(World w, int x, int z) {
        int top = w.getHighestBlockYAt(x, z);
        if (top < w.getMinHeight()) return null;
        Integer floor = floorAt(w, x, z);
        if (floor != null) for (int y = Math.max(w.getMinHeight(), floor - 2); y <= top; y++) {
            Block b = w.getBlockAt(x, y, z);
            if ((b.isLiquid() || !b.isPassable()) && free(b.getRelative(BlockFace.UP)) && free(b.getRelative(BlockFace.UP, 2))) return b;
        }
        Block b = w.getBlockAt(x, top, z);
        return b.getType().isAir() ? null : b;
    }

    private boolean free(Block b) {
        return b.isPassable() && !b.isLiquid();
    }

    /** Le niveau du sol de ce qui est bati a cet endroit : celui du lieu, celui de la fosse de l'arene ; null en pleine nature. */
    private Integer floorAt(World w, int x, int z) {
        for (Structures.Placed pl : places(w)) if (x >= pl.x() && x < pl.x() + pl.sx() && z >= pl.z() && z < pl.z() + pl.sz()) return plugin.structures().level(pl);
        Location arena = plugin.ferox().centre();
        return Math.hypot(x - arena.getX(), z - arena.getZ()) <= 92 ? arena.getBlockY() : null;
    }

    private static final java.util.Set<Material> HARMFUL = java.util.Set.of(Material.LAVA, Material.MAGMA_BLOCK, Material.FIRE, Material.SOUL_FIRE, Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE, Material.CACTUS, Material.SWEET_BERRY_BUSH, Material.POWDER_SNOW, Material.WITHER_ROSE, Material.POINTED_DRIPSTONE);

    // ------------------------------------------------------------------------------------------------- le terrain

    /**
     * La maquette, facon Diorama : la map vue de biais depuis le sud, comme un petit modele pose sur une table. Le
     * releve est quatre fois plus fin que la carte (4 x 4 colonnes par pixel) ; la maquette est dessinee a cette
     * taille, puis chaque pixel de la carte prend la moyenne de ce qu'il couvre.
     */
    private static final int SUB = 4, GRID = SIZE * SUB;
    /** L'ecrasement de la profondeur (le sinus de l'angle de vue), le relief d'ensemble (en sous-pixels par bloc, exagere), le niveau de la mer. */
    private static final double TILT = 0.90, RELIEF = 0.72, SEA = 63;
    /** La ligne de sol du milieu de la map, en sous-pixels : la maquette descend un peu pour laisser voir les sommets du fond. */
    private static final double OFFSET = (GRID - GRID * TILT) / 2 + 3 * SUB;
    /** Le soleil : de l'ouest, un peu du nord, assez bas pour que les arbres et les falaises jettent leur ombre. */
    private static final double SUN_X = -Math.cos(Math.toRadians(20)), SUN_Z = -Math.sin(Math.toRadians(20)), SUN_SLOPE = Math.tan(Math.toRadians(35));
    /** La lumiere dans l'ombre, sur les flancs tournes vers le sud, et la saturation (Diorama a des couleurs vives). */
    private static final double SHADE = 0.45, SIDE = 0.74, SATURATION = 1.25;

    /**
     * Les couleurs des blocs, facon Diorama (choisies a l'oeil sur les images du mod) : l'herbe olive, les feuillages
     * vert sombre, le sable, la neige... Les autres blocs gardent leur couleur de carte de Minecraft.
     */
    private static final Map<Material, Integer> DIORAMA = Map.ofEntries(
            Map.entry(Material.GRASS_BLOCK, 0x5c8016), Map.entry(Material.MOSS_BLOCK, 0x54701e),
            Map.entry(Material.OAK_LEAVES, 0x285a0e), Map.entry(Material.DARK_OAK_LEAVES, 0x224e0c), Map.entry(Material.JUNGLE_LEAVES, 0x2c620e),
            Map.entry(Material.ACACIA_LEAVES, 0x3c6412), Map.entry(Material.MANGROVE_LEAVES, 0x306010), Map.entry(Material.BIRCH_LEAVES, 0x547622),
            Map.entry(Material.SPRUCE_LEAVES, 0x264626), Map.entry(Material.AZALEA_LEAVES, 0x466a1e), Map.entry(Material.FLOWERING_AZALEA_LEAVES, 0x60683c),
            Map.entry(Material.CHERRY_LEAVES, 0xe8a8c8), Map.entry(Material.PALE_OAK_LEAVES, 0x808878),
            Map.entry(Material.SAND, 0xd6c898), Map.entry(Material.DIRT_PATH, 0xac8222), Map.entry(Material.PODZOL, 0x60421e),
            Map.entry(Material.COARSE_DIRT, 0x705036), Map.entry(Material.DIRT, 0x785432), Map.entry(Material.MUD, 0x403832),
            Map.entry(Material.SNOW, 0xf0f4fc), Map.entry(Material.SNOW_BLOCK, 0xf0f4fc), Map.entry(Material.POWDER_SNOW, 0xecf0fa),
            Map.entry(Material.STONE, 0x7c7c7c), Map.entry(Material.GRAVEL, 0x807a76), Map.entry(Material.ICE, 0x96ace8), Map.entry(Material.PACKED_ICE, 0x8ca4e4));
    /** L'eau, de la plus claire (un bloc de fond, le sable se devine) a la plus profonde : un bleu un peu violet. */
    private static final int[] WATER = {0x767cd2, 0x5c70ce, 0x4060c4, 0x3250b0, 0x284096};
    /** Le brouillard de ce qui n'est pas sur la map (ou pas encore releve) : des nuages blancs, un peu lavande dans leurs creux. */
    private static final double[] CLOUD = {250, 252, 255}, CLOUD_DEEP = {215, 219, 237};

    private static int colour(Block b) {
        Integer c = DIORAMA.get(b.getType());
        return c != null ? c : b.getBlockData().getMapColor().asRGB();
    }

    private static final byte HERBE = 1, BOIS = 2, EAU = 3, SABLE = 4, NEIGE = 5, ROCHE = 6, TERRE = 7, AUTRE = 8;
    private static final byte[] SOLS = {HERBE, SABLE, NEIGE, ROCHE, TERRE, AUTRE};
    private static final java.util.Set<Material> ROCHES = java.util.Set.of(Material.STONE, Material.GRAVEL, Material.ANDESITE, Material.GRANITE, Material.DIORITE,
            Material.DEEPSLATE, Material.TUFF, Material.CALCITE, Material.DRIPSTONE_BLOCK, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE);
    private static final java.util.Set<Material> TERRES = java.util.Set.of(Material.DIRT, Material.COARSE_DIRT, Material.PODZOL, Material.DIRT_PATH, Material.MUD,
            Material.FARMLAND, Material.ROOTED_DIRT, Material.CLAY);

    private static byte kind(Material m) {
        if (org.bukkit.Tag.LEAVES.isTagged(m)) return BOIS;
        if (m == Material.GRASS_BLOCK || m == Material.MOSS_BLOCK || m == Material.PALE_MOSS_BLOCK) return HERBE;
        if (m == Material.SAND || m == Material.RED_SAND || m == Material.SANDSTONE || m == Material.RED_SANDSTONE) return SABLE;
        if (m == Material.SNOW || m == Material.SNOW_BLOCK || m == Material.POWDER_SNOW || m == Material.ICE || m == Material.PACKED_ICE || m == Material.BLUE_ICE) return NEIGE;
        if (ROCHES.contains(m) || m.name().endsWith("_ORE")) return ROCHE;
        if (TERRES.contains(m)) return TERRE;
        return AUTRE;
    }

    /** Les couleurs que peut montrer une carte de Minecraft. */
    private static final List<Color> PALETTE = palette();

    @SuppressWarnings({"deprecation", "removal"})
    private static List<Color> palette() {
        List<Color> out = new ArrayList<>();
        for (int i = 4; i < 256; i++) {
            try { Color c = org.bukkit.map.MapPalette.getColor((byte) i); if (c.getAlpha() > 0) out.add(c); } catch (RuntimeException e) { break; }
        }
        return out;
    }

    /** L'ecart entre deux couleurs, comme le compte la palette des cartes. */
    private static double gap(double r, double g, double b, Color c) {
        double rm = (r + c.getRed()) / 2, dr = r - c.getRed(), dg = g - c.getGreen(), db = b - c.getBlue();
        return (2 + rm / 256) * dr * dr + 4 * dg * dg + (2 + (255 - rm) / 256) * db * db;
    }

    /** Les tons d'une boule d'arbre : clair, moyen, ombre, contour. */
    private static final double[] TONES = {1.55, 1.1, 0.85, 0.6};

    /** Quatre couleurs de la palette bien distinctes pour ce feuillage, de la plus claire au contour. */
    private static Color[] tones(double r, double g, double b) {
        Color[] out = new Color[4];
        java.util.Set<Color> taken = new java.util.HashSet<>();
        double ceiling = 1e9;
        for (int t = 0; t < 4; t++) {
            double cr = r * TONES[t], cg = g * TONES[t], cb = b * TONES[t], grey = (cr + cg + cb) / 3;
            cr = Math.max(0, Math.min(255, grey + (cr - grey) * SATURATION)); cg = Math.max(0, Math.min(255, grey + (cg - grey) * SATURATION)); cb = Math.max(0, Math.min(255, grey + (cb - grey) * SATURATION));
            Color best = null;
            double least = Double.MAX_VALUE;
            for (Color c : PALETTE) {
                double light = 0.3 * c.getRed() + 0.59 * c.getGreen() + 0.11 * c.getBlue();
                if (taken.contains(c) || light >= ceiling - 10) continue;
                double d = gap(cr, cg, cb, c);
                if (d < least) { least = d; best = c; }
            }
            if (best == null) best = t > 0 ? out[t - 1] : new Color(clamp(cr), clamp(cg), clamp(cb));
            taken.add(best);
            ceiling = 0.3 * best.getRed() + 0.59 * best.getGreen() + 0.11 * best.getBlue();
            out[t] = best;
        }
        return out;
    }

    /** Un flou doux sur une image de la taille de la carte. */
    private static double[] blur(double[] a, double sigma) {
        int reach = (int) Math.ceil(sigma * 3);
        double[] k = new double[reach * 2 + 1];
        double sum = 0;
        for (int i = -reach; i <= reach; i++) sum += k[i + reach] = Math.exp(-i * i / (2 * sigma * sigma));
        for (int i = 0; i < k.length; i++) k[i] /= sum;
        double[] mid = new double[a.length], out = new double[a.length];
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            double v = 0;
            for (int i = -reach; i <= reach; i++) v += k[i + reach] * a[y * SIZE + Math.max(0, Math.min(SIZE - 1, x + i))];
            mid[y * SIZE + x] = v;
        }
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            double v = 0;
            for (int i = -reach; i <= reach; i++) v += k[i + reach] * mid[Math.max(0, Math.min(SIZE - 1, y + i)) * SIZE + x];
            out[y * SIZE + x] = v;
        }
        return out;
    }

    private static int water(int depth) {
        return WATER[depth <= 1 ? 0 : depth <= 3 ? 1 : depth <= 6 ? 2 : depth <= 10 ? 3 : 4];
    }

    /** Les nuages : un bruit doux, toujours le meme. */
    private static final float[] CLOUDS = clouds();

    private static float[] clouds() {
        float[] out = new float[GRID * GRID];
        java.util.Random rng = new java.util.Random(7);
        double amp = 1, total = 0;
        for (int o = 0; o < 4; o++) {
            int k = 4 << o;
            double[][] knots = new double[k + 2][k + 2];
            for (double[] row : knots) for (int i = 0; i < row.length; i++) row[i] = rng.nextDouble();
            for (int gz = 0; gz < GRID; gz++) {
                double cz = gz * (double) k / GRID;
                int az = (int) cz;
                double tz = smooth(cz - az);
                for (int gx = 0; gx < GRID; gx++) {
                    double cx = gx * (double) k / GRID;
                    int ax = (int) cx;
                    double tx = smooth(cx - ax);
                    double top = knots[az][ax] * (1 - tx) + knots[az][ax + 1] * tx, bottom = knots[az + 1][ax] * (1 - tx) + knots[az + 1][ax + 1] * tx;
                    out[gz * GRID + gx] += (float) (amp * (top * (1 - tz) + bottom * tz));
                }
            }
            total += amp;
            amp /= 2;
        }
        for (int i = 0; i < out.length; i++) out[i] /= (float) total;
        return out;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    /** Ce que la carte montre a un moment : ses pixels, et de quoi y placer les marques et y viser. */
    private static final class Picture {
        final int version;
        final Color[] px = new Color[SIZE * SIZE];
        /** Pour chaque pixel : la colonne relevee qu'on voit en son milieu, ou -1 (le brouillard). */
        final int[] pick = new int[SIZE * SIZE];
        /** Vrai pour un pixel ou rien n'est encore releve. */
        final boolean[] empty = new boolean[SIZE * SIZE];
        /** Pour chaque colonne relevee : de combien de sous-pixels elle est dessinee plus haut que son sol a plat ; et son relief lisse seul (sans arbres ni murs). */
        final float[] lift = new float[GRID * GRID], ground = new float[GRID * GRID];

        Picture(int version) { this.version = version; }

        /** Ou est cet endroit du monde sur la carte : {x, y} en pixels, sur le relief (ou sur le relief lisse seul, pour la bordure). */
        double[] at(double x, double z, double scale) { return at(x, z, scale, lift); }

        double[] at(double x, double z, double scale, float[] over) {
            double gx = (SIZE / 2.0 + x * scale) * SUB, gz = (SIZE / 2.0 + z * scale) * SUB;
            int ix = (int) Math.max(0, Math.min(GRID - 1, Math.floor(gx))), iz = (int) Math.max(0, Math.min(GRID - 1, Math.floor(gz)));
            return new double[]{gx / SUB, (OFFSET + gz * TILT - over[iz * GRID + ix]) / SUB};
        }

        /** L'endroit du monde que montre ce pixel : {x, z}. */
        double[] world(int px, int py, double scale) {
            int seen = pick[Math.max(0, Math.min(SIZE - 1, py)) * SIZE + Math.max(0, Math.min(SIZE - 1, px))];
            double gx, gz;
            if (seen >= 0) { gx = seen % GRID + 0.5; gz = seen / GRID + 0.5; }
            else { gx = (px + 0.5) * SUB; gz = ((py + 0.5) * SUB - OFFSET) / TILT; }
            return new double[]{(gx / SUB - SIZE / 2.0) / scale, (gz / SUB - SIZE / 2.0) / scale};
        }
    }

    /**
     * Le terrain, releve une fois par map et par bordure de depart, troncon apres troncon sans bloquer le serveur, le
     * centre d'abord : pour chaque colonne, la hauteur et la couleur du bloc du dessus (facon Diorama), celle de son
     * flanc (la terre sous l'herbe) et la profondeur de l'eau. La maquette est redessinee a part, a mesure qu'il arrive.
     */
    private final class Terrain {
        final UUID world;
        final int border;
        final double scale;
        /** Les lieux poses au dernier releve : un lieu de plus, et les troncons des lieux sont releves de nouveau. */
        int built;
        final short[] height = new short[GRID * GRID];
        final int[] top = new int[GRID * GRID], side = new int[GRID * GRID];
        final byte[] depth = new byte[GRID * GRID];
        /** La nature de chaque colonne : 1 herbe, 2 bois, 3 eau, 4 sable, 5 neige, 6 roche, 7 terre, 8 le reste. */
        final byte[] kind = new byte[GRID * GRID];
        /** Les troncons a relever, avec les colonnes que chacun porte. */
        final java.util.ArrayDeque<long[]> queue = new java.util.ArrayDeque<>();
        final Map<Long, int[]> columns = new HashMap<>();
        int flying, arrived, total;
        BukkitTask task;
        /** Le dessin d'a present, et s'il faut le refaire (de nouvelles colonnes sont arrivees). */
        volatile Picture picture;
        boolean dirty, drawing;
        int versions;

        Terrain(World w, int border, int built) {
            this.world = w.getUID();
            this.border = border;
            this.built = built;
            this.scale = span() / (2.0 * border);
            java.util.Arrays.fill(height, Short.MIN_VALUE);
            Map<Long, List<Integer>> lists = new HashMap<>();
            for (int gz = 0; gz < GRID; gz++) for (int gx = 0; gx < GRID; gx++) {
                double bx = ((gx + 0.5) / SUB - SIZE / 2.0) / scale, bz = ((gz + 0.5) / SUB - SIZE / 2.0) / scale;
                if (Math.abs(bx) > border || Math.abs(bz) > border) continue;
                long key = (((long) Math.floorDiv((int) Math.floor(bx), 16)) << 32) ^ (Math.floorDiv((int) Math.floor(bz), 16) & 0xffffffffL);
                lists.computeIfAbsent(key, k -> new ArrayList<>()).add(gz * GRID + gx);
            }
            for (var e : lists.entrySet()) columns.put(e.getKey(), e.getValue().stream().mapToInt(Integer::intValue).toArray());
            List<long[]> order = new ArrayList<>();
            for (long key : columns.keySet()) order.add(new long[]{key, (int) (key >> 32), (int) key});
            order.sort(java.util.Comparator.comparingLong(c -> c[1] * c[1] + c[2] * c[2]));
            queue.addAll(order);
            total = order.size();
            picture = draw(++versions);
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::feed, 1L, 2L);
        }

        /** Demande les troncons suivants, sans en avoir trop en route a la fois. */
        private void feed() {
            World w = Bukkit.getWorld(world);
            if (w == null || queue.isEmpty()) { if (flying == 0 || w == null) { task.cancel(); queue.clear(); } return; }
            int[] lobby = plugin.game().lobbyBox(w);
            while (flying < 24 && !queue.isEmpty()) {
                long[] c = queue.poll();
                flying++;
                w.getChunkAtAsync((int) c[1], (int) c[2]).whenComplete((chunk, error) -> {
                    flying--;
                    arrived++;
                    // Le dessin est refait par paliers (un seizieme du releve), pas a chaque troncon.
                    if (arrived >= total || arrived % Math.max(1, total / 16) == 0) dirty = true;
                    if (chunk == null) return;
                    for (int at : columns.get(c[0])) survey(w, at, lobby);
                });
            }
        }

        private void survey(World w, int at, int[] lobby) {
            int gx = at % GRID, gz = at / GRID;
            int x = (int) Math.floor(((gx + 0.5) / SUB - SIZE / 2.0) / scale), z = (int) Math.floor(((gz + 0.5) / SUB - SIZE / 2.0) / scale);
            Block b = w.getHighestBlockAt(x, z, org.bukkit.HeightMap.WORLD_SURFACE);
            int floor = w.getMinHeight();
            // La plateforme du lobby, dans le ciel, n'est pas sur la carte : c'est le sol dessous qu'on dessine.
            if (lobby != null && Math.abs(x - lobby[0]) <= lobby[2] && Math.abs(z - lobby[1]) <= lobby[2] && b.getY() >= lobby[3] - 1) {
                b = w.getBlockAt(x, lobby[3] - 2, z);
                while (b.getY() > floor && b.getType().isAir()) b = b.getRelative(BlockFace.DOWN);
            }
            // Les herbes, les fleurs et ce qui n'a pas de couleur de carte ne cachent pas le sol.
            while (b.getY() > floor && !b.isLiquid() && (b.isPassable() && b.getType() != Material.SNOW || b.getBlockData().getMapColor().asRGB() == 0)) b = b.getRelative(BlockFace.DOWN);
            // Le vide autour d'un monde en disque : rien a relever.
            if (b.getY() <= floor && b.getType().isAir()) { height[at] = Short.MIN_VALUE; return; }
            int deep = 0;
            if (b.getType() == Material.WATER) {
                Block under = b;
                while (deep < 12 && under.getY() > floor && under.getType() == Material.WATER) { under = under.getRelative(BlockFace.DOWN); deep++; }
            }
            height[at] = (short) b.getY();
            depth[at] = (byte) deep;
            top[at] = deep > 0 ? water(deep) : colour(b);
            kind[at] = deep > 0 ? EAU : kind(b.getType());
            // Le flanc : ce qu'il y a sous le dessus (la terre sous l'herbe, la pierre sous la neige).
            Block under = b.getRelative(BlockFace.DOWN);
            if (under.getType().isAir() || under.isLiquid()) under = under.getRelative(BlockFace.DOWN);
            int below = under.getType().isAir() || under.isLiquid() ? 0 : colour(under);
            side[at] = deep > 0 || below == 0 ? top[at] : below;
        }

        /** Un lieu vient d'etre pose : seuls les troncons que couvrent les lieux sont a refaire, le reste du terrain n'a pas change. */
        void again(World w, List<Structures.Placed> places, int built) {
            this.built = built;
            java.util.Set<Long> waiting = new java.util.HashSet<>();
            for (long[] c : queue) waiting.add(c[0]);
            for (long key : columns.keySet()) {
                int cx = (int) (key >> 32), cz = (int) key;
                for (Structures.Placed pl : places) {
                    if (cx * 16 + 15 < pl.x() || cx * 16 > pl.x() + pl.sx() || cz * 16 + 15 < pl.z() || cz * 16 > pl.z() + pl.sz()) continue;
                    if (waiting.add(key)) { queue.add(new long[]{key, cx, cz}); total++; }
                    break;
                }
            }
            if (task.isCancelled() && !queue.isEmpty()) task = Bukkit.getScheduler().runTaskTimer(plugin, this::feed, 1L, 2L);
        }

        /** Le dessin a montrer : celui d'a present ; s'il est en retard sur le releve, un nouveau se fait a cote. */
        Picture picture() {
            if (dirty && !drawing) {
                dirty = false;
                drawing = true;
                int version = ++versions;
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    try { picture = draw(version); }
                    finally { Bukkit.getScheduler().runTask(plugin, () -> drawing = false); }
                });
            }
            return picture;
        }

        /** La maquette : la lumiere et les ombres a l'echelle des colonnes, puis la vue de biais, ramenee a la taille de la carte. */
        private Picture draw(int version) {
            Picture pic = new Picture(version);
            int n = GRID * GRID;
            short[] h = height.clone();
            int[] tops = top.clone(), sides = side.clone();
            byte[] deep = depth.clone(), kinds = kind.clone();
            boolean[] known = new boolean[n];
            for (int i = 0; i < n; i++) known[i] = h[i] != Short.MIN_VALUE;
            double step = 1 / (scale * SUB);

            // Le relief d'ensemble : la hauteur mediane de chaque pixel, puis lissee entre les pixels.
            double[] middle = new double[SIZE * SIZE];
            int[] some = new int[SUB * SUB];
            for (int py = 0; py < SIZE; py++) for (int px = 0; px < SIZE; px++) {
                int k = 0;
                for (int dy = 0; dy < SUB; dy++) for (int dx = 0; dx < SUB; dx++) {
                    int i = (py * SUB + dy) * GRID + px * SUB + dx;
                    if (known[i]) some[k++] = h[i];
                }
                if (k == 0) { middle[py * SIZE + px] = SEA; continue; }
                java.util.Arrays.sort(some, 0, k);
                middle[py * SIZE + px] = k % 2 == 1 ? some[k / 2] : (some[k / 2 - 1] + some[k / 2]) / 2.0;
            }
            double[] ground = new double[n];
            for (int gz = 0; gz < GRID; gz++) {
                double cz = (gz + 0.5) / SUB - 0.5;
                int z0 = (int) Math.max(0, Math.min(SIZE - 1, Math.floor(cz))), z1 = Math.min(SIZE - 1, z0 + 1);
                double tz = Math.max(0, Math.min(1, cz - z0));
                for (int gx = 0; gx < GRID; gx++) {
                    double cx = (gx + 0.5) / SUB - 0.5;
                    int x0 = (int) Math.max(0, Math.min(SIZE - 1, Math.floor(cx))), x1 = Math.min(SIZE - 1, x0 + 1);
                    double tx = Math.max(0, Math.min(1, cx - x0));
                    double north = middle[z0 * SIZE + x0] * (1 - tx) + middle[z0 * SIZE + x1] * tx, south = middle[z1 * SIZE + x0] * (1 - tx) + middle[z1 * SIZE + x1] * tx;
                    ground[gz * GRID + gx] = north * (1 - tz) + south * tz;
                }
            }
            // La hauteur dessinee : le relief d'ensemble exagere, le detail (arbres, murs, lieux) a sa vraie taille. Sous la
            // mer, on ne descend guere : un ravin au bord de la map ne passe pas sous la maquette.
            double real = scale * SUB * Math.sqrt(1 - TILT * TILT);
            for (int i = 0; i < n; i++) {
                ground[i] = Math.max(ground[i], SEA - 3);
                pic.ground[i] = (float) ((ground[i] - SEA) * RELIEF);
                if (known[i]) pic.lift[i] = (float) (pic.ground[i] + Math.max(-6, h[i] - ground[i]) * real);
            }

            // La lumiere du dessus : a l'ombre si un relief cache le soleil ; un peu plus claire sur les pentes qui lui font face.
            float[] lit = new float[n * 3];
            float[] lightOf = new float[n];
            for (int gz = 0; gz < GRID; gz++) for (int gx = 0; gx < GRID; gx++) {
                int i = gz * GRID + gx;
                if (!known[i]) continue;
                boolean shadow = false;
                for (int d = 1; d < 40 && !shadow; d++) {
                    int sz = gz + (int) Math.round(d * SUN_Z), sx = gx + (int) Math.round(d * SUN_X);
                    if (sz < 0 || sx < 0 || sz >= GRID || sx >= GRID) break;
                    int j = sz * GRID + sx;
                    if (known[j] && h[j] - d * step * SUN_SLOPE > h[i] + 0.6) shadow = true;
                }
                double light;
                if (shadow) light = SHADE * (deep[i] > 0 ? 1.25 : 1);
                else {
                    int j = gz > 0 && gx > 0 ? i - GRID - 1 : i;
                    light = known[j] ? Math.max(0.88, Math.min(1.08, 1 + 0.025 * (h[i] - h[j]))) : 1;
                }
                int c = tops[i];
                lightOf[i] = (float) light;
                lit[i * 3] = (float) (((c >> 16) & 255) * light);
                lit[i * 3 + 1] = (float) (((c >> 8) & 255) * light);
                lit[i * 3 + 2] = (float) ((c & 255) * light);
            }

            // Le fond : les nuages.
            float[] img = new float[n * 3];
            for (int i = 0; i < n; i++) {
                double t = Math.max(0, Math.min(1, (CLOUDS[i] - 0.3) * 2.2));
                for (int c = 0; c < 3; c++) img[i * 3 + c] = (float) (CLOUD_DEEP[c] + (CLOUD[c] - CLOUD_DEEP[c]) * t);
            }
            float[] fog = img.clone();
            // La maquette, du nord au sud : chaque colonne est un petit pilier, son dessus eclaire, son flanc sud dans
            // une demi-ombre ; le devant cache le fond.
            int[] seen = new int[n];
            java.util.Arrays.fill(seen, -1);
            boolean[] flank = new boolean[n];
            for (int gz = 0; gz < GRID; gz++) {
                double base = OFFSET + gz * TILT;
                for (int gx = 0; gx < GRID; gx++) {
                    int i = gz * GRID + gx;
                    if (!known[i]) continue;
                    double ytop = base - pic.lift[i];
                    int y0 = (int) Math.floor(ytop), y1 = Math.max(y0, (int) Math.floor(ytop + TILT));
                    boolean last = gz + 1 >= GRID || !known[i + GRID];
                    // Le flanc descend jusqu'ou la rangee suivante le cachera ; au bord sud, jusqu'au sol de la rangee.
                    int yb = last ? (int) Math.floor(base + TILT - (ground[i] - SEA) * RELIEF) + 1
                            : (int) Math.floor(base + TILT - Math.min(pic.lift[i + GRID], pic.lift[i]) + 2);
                    for (int y = Math.max(0, y0); y <= y1 && y < GRID; y++) {
                        int o = y * GRID + gx;
                        img[o * 3] = lit[i * 3]; img[o * 3 + 1] = lit[i * 3 + 1]; img[o * 3 + 2] = lit[i * 3 + 2];
                        seen[o] = i;
                        flank[o] = false;
                    }
                    int c = sides[i];
                    double k = deep[i] > 0 ? 0.7 : SIDE;
                    float r = (float) (((c >> 16) & 255) * k), g = (float) (((c >> 8) & 255) * k), bl = (float) ((c & 255) * k);
                    for (int y = Math.max(0, y1 + 1); y <= yb && y < GRID; y++) {
                        int o = y * GRID + gx;
                        img[o * 3] = r; img[o * 3 + 1] = g; img[o * 3 + 2] = bl;
                        seen[o] = i;
                        flank[o] = true;
                    }
                }
            }
            // ------------------------------------------------ ramenee a la taille de la carte, lisible
            // Chaque pixel prend la nature qui domine sous lui, plutot qu'une moyenne de tout : des pres unis, des
            // rivieres nettes, et les bois en boules d'arbres au contour doux.
            int P = SIZE * SIZE, M = SUB * SUB;
            double[][] cover = new double[9][P], rawR = new double[9][P], rawG = new double[9][P], rawB = new double[9][P], rawN = new double[9][P];
            double[] flankSoil = new double[P], light = new double[P], soil = new double[P];
            int[] fogs = new int[P];
            double[] some2 = new double[M];
            for (int py = 0; py < SIZE; py++) for (int px = 0; px < SIZE; px++) {
                int q = py * SIZE + px, k = 0, all = 0;
                double sumAll = 0, lum = 0;
                for (int dy = 0; dy < SUB; dy++) for (int dx = 0; dx < SUB; dx++) {
                    int o = (py * SUB + dy) * GRID + px * SUB + dx, i = seen[o];
                    if (i < 0) { fogs[q]++; lum += 1; continue; }
                    int kd = kinds[i];
                    cover[kd][q] += 1.0 / M;
                    lum += flank[o] ? SIDE : lightOf[i];
                    if (flank[o]) { if (kd != BOIS && kd != EAU) flankSoil[q] += 1.0 / M; }
                    else {
                        int c = tops[i];
                        rawR[kd][q] += ((c >> 16) & 255) / (double) M; rawG[kd][q] += ((c >> 8) & 255) / (double) M; rawB[kd][q] += (c & 255) / (double) M; rawN[kd][q] += 1.0 / M;
                    }
                    if (kd != BOIS) some2[k++] = h[i];
                    sumAll += h[i]; all++;
                }
                light[q] = lum / M;
                if (k > 0) { java.util.Arrays.sort(some2, 0, k); soil[q] = some2[k / 2]; }
                else soil[q] = all > 0 ? sumAll / all : SEA;
                pic.pick[q] = seen[(py * SUB + SUB / 2) * GRID + px * SUB + SUB / 2];
            }
            double[] wood = blur(cover[BOIS], 0.9), wet = blur(cover[EAU], 0.5);
            double[][] wide = new double[9][];
            for (byte kd : SOLS) wide[kd] = blur(cover[kd], 1.0);
            int[] zone = new int[P];
            for (int q = 0; q < P; q++) {
                if (fogs[q] > M / 2) { zone[q] = -1; pic.empty[q] = true; continue; }
                if (wet[q] > 0.42) { zone[q] = EAU; continue; }
                if (wood[q] > 0.5) { zone[q] = BOIS; continue; }
                byte best = HERBE;
                for (byte kd : SOLS) if (wide[kd][q] > wide[best][q]) best = kd;
                zone[q] = best;
            }
            double[] lum = blur(light, 0.8), level = blur(soil, 0.7), steep = blur(flankSoil, 0.6);
            for (int q = 0; q < P; q++) lum[q] = Math.round(lum[q] * 8) / 8.0;
            // Les couleurs de chaque nature, prises sur place et adoucies : la neige reste neige, la savane reste jaune.
            double[] out = new double[P * 3];
            for (int kd = 1; kd <= 8; kd++) {
                if (kd == BOIS) continue;
                double sigma = kd == EAU ? 1.2 : kd == AUTRE ? 0.6 : 2.0;
                double[] r = blur(rawR[kd], sigma), g = blur(rawG[kd], sigma), bl = blur(rawB[kd], sigma), w = blur(rawN[kd], sigma);
                for (int q = 0; q < P; q++) {
                    if (zone[q] != kd) continue;
                    double l = kd == EAU ? Math.max(0, Math.min(1.1, lum[q] + 0.1)) : lum[q], ww = Math.max(w[q], 1e-6);
                    out[q * 3] = r[q] / ww * l; out[q * 3 + 1] = g[q] / ww * l; out[q * 3 + 2] = bl[q] / ww * l;
                }
            }
            double[] factor = new double[P];
            java.util.Arrays.fill(factor, 1);
            int[][] around = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
            for (int py = 0; py < SIZE; py++) for (int px = 0; px < SIZE; px++) {
                int q = py * SIZE + px, z = zone[q];
                if (z < 0) continue;
                boolean dry = z != BOIS && z != EAU;
                // Les courbes de niveau : un trait doux sur chaque marche du terrain, cote haut.
                if (dry && py + 1 < SIZE && zone[q + SIZE] >= 0) {
                    double mine = Math.floor(level[q] / 8);
                    for (int[] d : around) {
                        int nx = px + d[1], ny = py + d[0];
                        if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) continue;
                        if (mine > Math.floor(level[ny * SIZE + nx] / 8)) { factor[q] = 0.84; break; }
                    }
                }
                boolean north = py > 0 && zone[q - SIZE] >= 0 && zone[q - SIZE] != EAU, south = py + 1 < SIZE && zone[q + SIZE] >= 0 && zone[q + SIZE] != EAU;
                boolean west = px > 0 && zone[q - 1] >= 0 && zone[q - 1] != EAU, east = px + 1 < SIZE && zone[q + 1] >= 0 && zone[q + 1] != EAU;
                if (z == EAU) {
                    // Les rives : l'eau s'eclaircit contre la terre, et s'assombrit sous la berge au nord.
                    if (south || west || east) factor[q] = 1.15;
                    if (north) factor[q] = 0.8;
                } else if (dry) {
                    boolean shore = (py > 0 && zone[q - SIZE] == EAU) || (py + 1 < SIZE && zone[q + SIZE] == EAU) || (px > 0 && zone[q - 1] == EAU) || (px + 1 < SIZE && zone[q + 1] == EAU);
                    if (shore) factor[q] = Math.min(factor[q], 0.82);
                    // Les flancs des collines : un ton plus sombre, pour que le relief se dresse.
                    factor[q] *= 1 - 0.35 * Math.max(0, Math.min(1, steep[q] * 1.6));
                }
            }
            for (int q = 0; q < P; q++) for (int c = 0; c < 3; c++) out[q * 3 + c] *= factor[q];
            // Les bois : des boules d'arbres serrees, eclairees du nord-ouest, leur contour dans leur propre couleur.
            double[] leafW = blur(rawN[BOIS], 1.5), leafR = blur(rawR[BOIS], 1.5), leafG = blur(rawG[BOIS], 1.5), leafB = blur(rawB[BOIS], 1.5);
            double[] leaf = new double[P * 3];
            for (int q = 0; q < P; q++) {
                double w = leafW[q];
                if (w < 1e-4) { leaf[q * 3] = 0x28; leaf[q * 3 + 1] = 0x5a; leaf[q * 3 + 2] = 0x0e; }
                else { leaf[q * 3] = leafR[q] / w; leaf[q * 3 + 1] = leafG[q] / w; leaf[q * 3 + 2] = leafB[q] / w; }
                if (zone[q] == BOIS) {
                    double l = Math.max(0.75, Math.min(1.05, lum[q])) * TONES[3];
                    for (int c = 0; c < 3; c++) out[q * 3 + c] = leaf[q * 3 + c] * l;
                }
            }
            int[][] shape = {{0, 1, 0}, {0, 2, 0}, {1, 0, 0}, {1, 1, 0}, {1, 2, 1}, {1, 3, 3}, {2, 0, 1}, {2, 1, 1}, {2, 2, 2}, {2, 3, 3}, {3, 1, 3}, {3, 2, 3}};
            int[][] cast = {{3, 3}, {4, 2}, {4, 3}, {3, 4}, {2, 4}};
            java.util.Random rng = new java.util.Random(3);
            List<int[]> balls = new ArrayList<>();
            for (int y0 = -2, row = 0; y0 < SIZE; y0 += 3, row++) for (int x0 = -2; x0 < SIZE; x0 += 3) {
                int y = y0 + rng.nextInt(3) - 1, x = x0 + rng.nextInt(3) - 1 + (row % 2);
                int cy = Math.max(0, Math.min(SIZE - 1, y + 1)), cx = Math.max(0, Math.min(SIZE - 1, x + 1));
                if (zone[cy * SIZE + cx] == BOIS) balls.add(new int[]{y, x, cy * SIZE + cx});
            }
            for (int[] ball : balls) for (int[] d : cast) {
                int yy = ball[0] + d[0], xx = ball[1] + d[1];
                if (yy < 0 || xx < 0 || yy >= SIZE || xx >= SIZE) continue;
                int z = zone[yy * SIZE + xx];
                if (z >= 0 && z != EAU && z != BOIS) for (int c = 0; c < 3; c++) out[(yy * SIZE + xx) * 3 + c] *= 0.7;
            }
            Color[] fixed = new Color[P];
            Map<Integer, Color[]> palettes = new HashMap<>();
            for (int[] ball : balls) {
                int q0 = ball[2];
                double l = Math.max(0.75, Math.min(1.05, lum[q0]));
                double r = leaf[q0 * 3] * l, g = leaf[q0 * 3 + 1] * l, bl = leaf[q0 * 3 + 2] * l;
                Color[] four = palettes.computeIfAbsent(((int) (r / 6) << 16) | ((int) (g / 6) << 8) | (int) (bl / 6), key -> tones(r, g, bl));
                for (int[] d : shape) {
                    int yy = ball[0] + d[0], xx = ball[1] + d[1];
                    if (yy < 0 || xx < 0 || yy >= SIZE || xx >= SIZE) continue;
                    int z = zone[yy * SIZE + xx];
                    if (z >= 0 && z != EAU) fixed[yy * SIZE + xx] = four[d[2]];
                }
            }
            for (int q = 0; q < P; q++) {
                if (zone[q] < 0) {
                    double r = 0, g = 0, bl = 0;
                    int px = q % SIZE, py = q / SIZE;
                    for (int dy = 0; dy < SUB; dy++) for (int dx = 0; dx < SUB; dx++) {
                        int o = (py * SUB + dy) * GRID + px * SUB + dx;
                        r += fog[o * 3]; g += fog[o * 3 + 1]; bl += fog[o * 3 + 2];
                    }
                    pic.px[q] = new Color(clamp(r / M), clamp(g / M), clamp(bl / M));
                } else if (fixed[q] != null) pic.px[q] = fixed[q];
                else {
                    double r = out[q * 3], g = out[q * 3 + 1], bl = out[q * 3 + 2], grey = (r + g + bl) / 3;
                    pic.px[q] = new Color(clamp(grey + (r - grey) * SATURATION), clamp(grey + (g - grey) * SATURATION), clamp(grey + (bl - grey) * SATURATION));
                }
            }
            return pic;
        }
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    private Terrain terrain;

    private Terrain terrain(World w, int border, List<Structures.Placed> places) {
        int built = places.hashCode();
        if (terrain != null && terrain.world.equals(w.getUID()) && terrain.border == border && terrain.built != built) terrain.again(w, places, built);
        if (terrain == null || !terrain.world.equals(w.getUID()) || terrain.border != border) {
            if (terrain != null && terrain.task != null) terrain.task.cancel();
            terrain = new Terrain(w, border, built);
        }
        return terrain;
    }

    /** Oublie le terrain releve (une map regeneree, des lieux poses) : il le sera de nouveau au prochain regard. */
    public void refresh() {
        if (terrain != null && terrain.task != null) terrain.task.cancel();
        terrain = null;
    }

    /** Le dessin de la carte d'a present (pour la visee et les marques), ou null si personne ne l'a encore regardee. */
    private Picture picture() {
        return terrain != null ? terrain.picture : null;
    }

    /** Dessine la carte pour chaque joueur qui la tient : le fond quand il change, les marques a chaque fois. */
    private final class Painter extends MapRenderer {
        /** Par joueur : ce que montrait le fond la derniere fois qu'on l'a dessine. */
        private final Map<UUID, Long> drawn = new HashMap<>();

        Painter() { super(true); }

        @Override
        public void render(MapView map, MapCanvas canvas, Player p) {
            World w = plugin.game().world();
            int border = Math.max(50, plugin.game().rules().value("bordure"));
            double scale = span() / (2.0 * border);
            List<Structures.Placed> places = places(w);
            Location arena = plugin.ferox().centre();
            Location middle = w.getWorldBorder().getCenter();
            double now = Math.min(w.getWorldBorder().getSize() / 2, border * 1.05);
            Terrain ground = terrain(w, border, places);
            Picture pic = ground.picture();
            long stamp = 31L * border + w.getName().hashCode();
            stamp = stamp * 31 + pic.version;
            for (Structures.Placed pl : places) stamp = stamp * 31 + pl.hashCode();
            stamp = stamp * 31 + arena.getBlockX() * 7919L + arena.getBlockZ();
            stamp = stamp * 31 + Math.round(now * scale * SUB) * 977L + Math.round(middle.getX() * scale) * 131L + Math.round(middle.getZ() * scale);
            if (!Long.valueOf(stamp).equals(drawn.put(p.getUniqueId(), stamp))) paint(canvas, pic, scale, places, middle, now);

            MapCursorCollection cursors = canvas.getCursors();
            while (cursors.size() > 0) cursors.removeCursor(cursors.getCursor(0));
            // Les noms des lieux ne sont plus ecrits : seul celui du lieu que le curseur survole apparait, sous son cadre.
            Aim aim = aims.get(p.getUniqueId());
            Hover over = aim != null ? hovered(aim) : null;
            if (over != null) cursors.addCursor(new MapCursor((byte) over.u, (byte) over.v, (byte) 8, MapCursor.Type.PLAYER_OFF_MAP, true, Component.text(over.name)));
            if (!p.getWorld().equals(w)) {
                if (aim != null) cursors.addCursor(new MapCursor((byte) aim.u, (byte) aim.v, (byte) 8, MapCursor.Type.RED_X, true));
                return;
            }
            // Les coequipiers, puis le joueur par-dessus.
            Team team = plugin.teams().teamOf(p);
            if (team != null) for (Player mate : team.onlineMembers()) {
                if (mate.equals(p) || !mate.getWorld().equals(w) || mate.isDead()) continue;
                byte[] at = mark(pic, mate.getLocation().getX(), mate.getLocation().getZ(), scale);
                cursors.addCursor(new MapCursor(at[0], at[1], (byte) 8, MapCursor.Type.BLUE_MARKER, true, Component.text(mate.getName())));
            }
            // Au quartier general, pour l'equipe qui le tient : tous les autres joueurs en vie, en rouge, avec leur nom.
            if (plugin.headquarters().seesAll(p)) for (Player t : plugin.headquarters().targets(p)) {
                byte[] at = mark(pic, t.getLocation().getX(), t.getLocation().getZ(), scale);
                cursors.addCursor(new MapCursor(at[0], at[1], (byte) 8, MapCursor.Type.RED_MARKER, true, Component.text(t.getName())));
            }
            float yaw = p.getLocation().getYaw();
            yaw += yaw < 0 ? -8 : 8;
            byte[] me = mark(pic, p.getLocation().getX(), p.getLocation().getZ(), scale);
            cursors.addCursor(new MapCursor(me[0], me[1], (byte) ((int) (yaw * 16 / 360) & 15), MapCursor.Type.PLAYER, true));
            // La croix de visee d'un admin, par-dessus tout le reste.
            if (aim != null) cursors.addCursor(new MapCursor((byte) aim.u, (byte) aim.v, (byte) 8, MapCursor.Type.RED_X, true));
        }

        private void dot(MapCanvas canvas, int x, int y, Color c) {
            if (x >= 0 && y >= 0 && x < SIZE && y < SIZE) canvas.setPixelColor(x, y, c);
        }

        private void dot(MapCanvas canvas, Picture pic, double x, double z, double scale, Color c) {
            double[] at = pic.at(x, z, scale, pic.ground);
            dot(canvas, (int) Math.floor(at[0]), (int) Math.floor(at[1]), c);
        }

        /**
         * L'hologramme : le disque de monde tel qu'il est a cet instant (ce qui s'est effondre n'y est plus), projete
         * dans le vide (hors du disque, la carte est transparente : on voit le monde a travers), raye de lignes de balayage, son bord souligne d'un lisere lumineux, sa tranche en dessous.
         */
        private void hologram(MapCanvas canvas, Picture pic, double scale, double now) {
            long seed = plugin.game().world().getSeed();
            boolean[] in = new boolean[SIZE * SIZE];
            double[] reach = new double[SIZE * SIZE];
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                double[] at = pic.world(x, y, scale);
                reach[y * SIZE + x] = Disc.reach(seed, now, at[0], at[1]);
                in[y * SIZE + x] = reach[y * SIZE + x] < 1;
            }
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                int q = y * SIZE + x;
                Color c;
                if (in[q]) {
                    boolean rim = x == 0 || y == 0 || x == SIZE - 1 || y == SIZE - 1 || !in[q - 1] || !in[q + 1] || !in[q - SIZE] || !in[q + SIZE];
                    double line = y % 2 == 0 ? 1 : 0.84;
                    // Pas encore releve : le disque est la, vide, en attendant.
                    if (pic.empty[q] || pic.pick[q] < 0) c = new Color(clamp(14 * line), clamp(52 * line), clamp(70 * line));
                    else {
                        Color t = pic.px[q];
                        c = new Color(clamp(t.getRed() * 0.82 * line), clamp((t.getGreen() * 0.82 + 28) * line), clamp((t.getBlue() * 0.82 + 40) * line));
                    }
                    // Le lisere : une lueur fine qui se fond dans le terrain selon la distance au bord (mesuree
                    // en fractions de pixel, d'apres la pente), au lieu d'un trait en marches d'escalier.
                    double gx = (reach[x < SIZE - 1 ? q + 1 : q] - reach[x > 0 ? q - 1 : q]) / (x > 0 && x < SIZE - 1 ? 2 : 1);
                    double gy = (reach[y < SIZE - 1 ? q + SIZE : q] - reach[y > 0 ? q - SIZE : q]) / (y > 0 && y < SIZE - 1 ? 2 : 1);
                    double slope = Math.hypot(gx, gy), far = slope > 1e-6 ? (1 - reach[q]) / slope : 9;
                    double glow = rim ? Math.max(0.5, Math.min(1, 1.2 - far * 0.55)) : Math.max(0, 0.75 - far * 0.5);
                    if (glow > 0) c = new Color(clamp(c.getRed() + (GLOW.getRed() - c.getRed()) * glow), clamp(c.getGreen() + (GLOW.getGreen() - c.getGreen()) * glow), clamp(c.getBlue() + (GLOW.getBlue() - c.getBlue()) * glow));
                } else {
                    c = null;
                    for (int d = 1; d <= 4 && y - d >= 0; d++) if (in[q - d * SIZE]) { c = new Color(20, 70 - d * 10, 90 - d * 12); break; }
                }
                canvas.setPixelColor(x, y, c);
            }
        }

        private Picture riftOf;
        private int riftCount, riftWeb;
        private byte[] riftMask;

        /** Ou passent les failles des lieux sur la carte : 1 le verre, 2 la croute d'obsidienne qui le borde. Refait quand le releve ou les lieux changent. */
        private byte[] rifts(Picture pic, List<Structures.Placed> places, double scale) {
            if (riftMask != null && riftOf == pic && riftCount == places.size() && riftWeb == plugin.structures().webStamp()) return riftMask;
            World w = plugin.game().world();
            byte[] mask = new byte[SIZE * SIZE];
            // Par le monde, pas par les pixels : chaque colonne de faille est projetee sur le relief, le tour reste continu.
            double thick = 1.0 / scale, step = 0.5 / scale;
            // La toile de fissures entre les lieux et la faille du bord du monde : un trait fin, sans ourlet.
            for (double[] dot : plugin.structures().fissureDots(w, step)) {
                double[] at = pic.at(dot[0], dot[1], scale, pic.ground);
                int px = (int) Math.round(at[0]), py = (int) Math.round(at[1]);
                if (px >= 0 && py >= 0 && px < SIZE && py < SIZE) mask[py * SIZE + px] = 3;
            }
            int reach = (int) Math.ceil(Math.max(60, thick)) + 2;
            for (Structures.Placed pl : places) for (double wx = pl.x() - reach; wx < pl.x() + pl.sx() + reach; wx += step) for (double wz = pl.z() - reach; wz < pl.z() + pl.sz() + reach; wz += step) {
                if (!plugin.structures().riftOnMap(w, pl, (int) Math.floor(wx), (int) Math.floor(wz), thick)) continue;
                double[] at = pic.at(wx, wz, scale, pic.ground);
                int px = (int) Math.round(at[0]), py = (int) Math.round(at[1]);
                if (px >= 0 && py >= 0 && px < SIZE && py < SIZE) mask[py * SIZE + px] = 1;
            }
            // La croute d'obsidienne : un ourlet sombre de part et d'autre du verre.
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                int q = y * SIZE + x;
                if (mask[q] == 0 && ((x > 0 && mask[q - 1] == 1) || (x < SIZE - 1 && mask[q + 1] == 1) || (y > 0 && mask[q - SIZE] == 1) || (y < SIZE - 1 && mask[q + SIZE] == 1))) mask[q] = 2;
            }
            riftOf = pic; riftCount = places.size(); riftWeb = plugin.structures().webStamp(); riftMask = mask;
            return mask;
        }

        private void paint(MapCanvas canvas, Picture pic, double scale, List<Structures.Placed> places, Location middle, double now) {
            boolean holo = plugin.disc().on();
            if (holo) hologram(canvas, pic, scale, now);
            else for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) canvas.setPixelColor(x, y, pic.px[y * SIZE + x]);
            // Les lieux : leur vraie faille (structures.dechirure), telle qu'elle fend le monde autour d'eux, avec ses
            // passages : un trait de verre de toutes les couleurs, ourle d'obsidienne du cote du monde. Sur la carte
            // elle est epaissie, sinon elle ferait moins d'un pixel.
            byte[] rift = rifts(pic, places, scale);
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                int q = y * SIZE + x;
                if (rift[q] == 0) continue;
                // Ce qui s'est effondre n'a plus de faille.
                if (holo) { double[] at = pic.world(x, y, scale); if (Disc.reach(plugin.game().world().getSeed(), now, at[0], at[1]) >= 1) continue; }
                if (rift[q] == 1 || rift[q] == 3) dot(canvas, x, y, RAINBOW[Math.floorMod((x * 7 + y * 13 + (x / 2) * (y / 2 + 3)) * 31, RAINBOW.length)]);
                else if (rift[q] == 2) dot(canvas, x, y, CRUST);
            }
            // L'arene de Ferox n'a pas de faille : un cercle blanc qui ondule et se brise, ourle de sombre.
            List<double[]> all = frames(pic, places, scale);
            for (int i = places.size(); i < all.size(); i++) {
                double[] f = all.get(i);
                boolean ring = i >= places.size();
                Color edge = new Color(10, 14, 26), core = ring ? Color.WHITE : TINTS[i % TINTS.length];
                double[] axes = ring(f);
                int steps = (int) Math.ceil((axes[0] + axes[1]) * 6);
                // D'abord l'ourlet sombre (un pixel plus loin), puis le trait par-dessus.
                for (int pass = 0; pass < 2; pass++) for (int s = 0; s < steps; s++) {
                    double a = s * Math.PI * 2 / steps, part = crack(i, a), out = pass == 0 ? 1 : 0;
                    dot(canvas, (int) Math.round(f[0] + Math.cos(a) * (axes[0] * part + out)), (int) Math.round(f[1] + Math.sin(a) * (axes[1] * part + out)), pass == 0 ? edge : core);
                }
                // Les lezardes : de courts traits qui partent du cercle vers l'exterieur, un peu de travers.
                Random r = new Random(i * 9151L + 5);
                for (int k = 0, n = 3 + r.nextInt(3); k < n; k++) {
                    double a = (k + r.nextDouble()) / n * Math.PI * 2, bend = (r.nextDouble() - 0.5) * 0.5, part = crack(i, a);
                    int len = 2 + r.nextInt(3);
                    for (int d = 1; d <= len; d++) {
                        double b = a + bend * d / len * 0.35;
                        dot(canvas, (int) Math.round(f[0] + Math.cos(b) * (axes[0] * part + 1 + d)), (int) Math.round(f[1] + Math.sin(b) * (axes[1] * part + 1 + d)), core);
                    }
                }
            }
            // La bordure du moment : un cadre rouge, pose sur le relief (lisse : il ne grimpe pas a chaque arbre).
            double step = 1 / (scale * SUB);
            if (!holo) for (double t = -now; t <= now; t += step) {
                dot(canvas, pic, middle.getX() + t, middle.getZ() - now, scale, BORDER);
                dot(canvas, pic, middle.getX() + t, middle.getZ() + now, scale, BORDER);
                dot(canvas, pic, middle.getX() - now, middle.getZ() + t, scale, BORDER);
                dot(canvas, pic, middle.getX() + now, middle.getZ() + t, scale, BORDER);
            }
            // Le nord, en haut.
            if (!holo) for (int x = SIZE / 2 - 4; x <= SIZE / 2 + 4; x++) for (int y = 0; y < 9; y++) dot(canvas, x, y, FRAME);
            canvas.drawText(SIZE / 2 - 2, holo ? 2 : 0, MinecraftFont.Font, "§" + org.bukkit.map.MapPalette.matchColor(holo ? GLOW : INK) + ";N");
        }
    }

    /** Une marque sur la carte, pour cet endroit du monde : {u, v} de -128 a 127, deux par pixel, sur le relief. */
    private static byte[] mark(Picture pic, double x, double z, double scale) {
        double px, py;
        if (pic != null) { double[] at = pic.at(x, z, scale); px = at[0]; py = at[1]; }
        else { px = SIZE / 2.0 + x * scale; py = (OFFSET + (SIZE / 2.0 + z * scale) * SUB * TILT) / SUB; }
        return new byte[]{(byte) Math.max(-128, Math.min(127, Math.round(px * 2 - 128))), (byte) Math.max(-128, Math.min(127, Math.round(py * 2 - 128)))};
    }
}
