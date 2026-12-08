package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Les tableaux dresses dans le monde (PanelGame) : les enigmes des Echos, le casse-briques d'Arcadia, le jeu de tir de
 * Terrace, la simulation de Firelink, le tir d'Hyrule. Cette classe tient le tableau ouvert de chaque joueur et lui passe
 * ses clics, la touche F et les ticks.
 *
 * La reserve des enigmes des Echos : les quatre du Drifter (Central Town : la tablette, le circuit, l'etabli, le
 * puzzle), et dix autres, chacune inspiree d'un jeu : les jouets (Mario vs. Donkey Kong), le poeme (Silent Hill), qui
 * est-ce ? (les avatars a composer soi-meme), la guerre d'encre (Splatoon), les charmes (Hollow Knight), le reflet
 * (Pocket Mirror), le pendu (Omori), les menteurs (Ib), le reve qui boucle (Yume Nikki) et les poupees (Mad Father).
 * Leur logique, sans Bukkit et testee, est dans game.enigme. La quete d'un Echo en tire trois au hasard ; le lieu ne
 * change que leur habillage (PuzzleTheme).
 */
public final class Puzzles implements Listener {

    /** La reserve des enigmes, par nom (celui de /cf enigme), et le titre de chacune (au-dessus de son pilier). */
    private static final java.util.LinkedHashMap<String, String> TITLES = new java.util.LinkedHashMap<>();
    static {
        TITLES.put("tablette", "La tablette");
        TITLES.put("circuit", "Le circuit");
        TITLES.put("etabli", "L'établi");
        TITLES.put("puzzle", "Le puzzle");
        TITLES.put("jouets", "Les jouets");
        TITLES.put("poeme", "Le poème");
        TITLES.put("portrait", "Qui est-ce ?");
        TITLES.put("encre", "La guerre d'encre");
        TITLES.put("charmes", "Les charmes");
        TITLES.put("reflet", "Le reflet");
        TITLES.put("pendu", "Le pendu");
        TITLES.put("menteurs", "Les menteurs");
        TITLES.put("reve", "Le rêve qui boucle");
        TITLES.put("poupees", "Les poupées");
    }
    public static final List<String> KINDS = List.copyOf(TITLES.keySet());

    /** Le titre d'une enigme de la reserve. */
    public static String title(String kind) { return TITLES.getOrDefault(kind, kind); }

    /** {@code n} enigmes differentes, tirees au hasard dans la reserve. */
    public static List<String> draw(int n, Random r) {
        List<String> all = new ArrayList<>(KINDS);
        java.util.Collections.shuffle(all, r);
        return new ArrayList<>(all.subList(0, Math.min(n, all.size())));
    }

    /** Les lieux qui ont un habillage d'enigmes (ceux de /cf enigme <nom> <lieu>). */
    public static java.util.Set<String> themed() { return PuzzleTheme.places(); }

    private final CrossfightPlugin plugin;
    private final Map<UUID, PanelGame> games = new HashMap<>();

    public Puzzles(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 1L);
    }

    /**
     * Ouvre cette enigme a ce joueur, devant ce pilier, habillee comme les enigmes de ce lieu ({@code place} null ou sans
     * habillage : le tableau ordinaire) ; {@code solved} est appele quand il la resout.
     */
    public void open(Player p, String kind, Location pillar, String place, Consumer<Player> solved) {
        close(p);
        Random r = new Random();
        PuzzleTheme t = PuzzleTheme.of(place);
        PanelGame g = switch (kind) {
            case "tablette" -> new Tablet(plugin, p, pillar, r, t, solved);
            case "etabli" -> new Workbench(plugin, p, pillar, r, t, solved);
            case "puzzle" -> new Jigsaw(plugin, p, pillar, r, t, solved);
            case "jouets" -> new Toys(plugin, p, pillar, r, t, solved);
            case "poeme" -> new Bells(plugin, p, pillar, r, t, solved);
            case "portrait" -> new WhoIsIt(plugin, p, pillar, r, t, solved);
            case "encre" -> new Ink(plugin, p, pillar, r, t, solved);
            case "charmes" -> new CharmBoard(plugin, p, pillar, r, t, solved);
            case "reflet" -> new Mirror(plugin, p, pillar, r, t, solved);
            case "pendu" -> new Gallows(plugin, p, pillar, r, t, solved);
            case "menteurs" -> new Gallery(plugin, p, pillar, r, t, solved);
            case "reve" -> new Dream(plugin, p, pillar, r, t, solved);
            case "poupees" -> new Dolls(plugin, p, pillar, r, t, solved);
            default -> new Circuit(plugin, p, pillar, r, t, solved);
        };
        games.put(p.getUniqueId(), g);
        calm(p, g);
        Msg.actionBar(p, g.hint());
    }

    /** Ouvre le casse-briques d'Arcadia a ce joueur : {@code total} dit ou en est son equipe, {@code caught} est appele a chaque pomme rattrapee. */
    public void openBreakout(Player p, Location pillar, java.util.function.IntSupplier total, int goal, Runnable caught) {
        close(p);
        PanelGame g = new Breakout(plugin, p, pillar, new Random(), total, goal, caught);
        games.put(p.getUniqueId(), g);
        calm(p, g);
        Msg.actionBar(p, g.hint());
    }

    /** Ouvre le jeu de tir d'Anna (Terrace) a ce joueur, devant ce pilier ; {@code mood} dit si l'experience est doublee (1) ou divisee par deux (-1). */
    public void openShooter(Player p, Location pillar, java.util.function.IntSupplier mood) {
        close(p);
        PanelGame g = new Shooter(plugin, p, pillar, new Random(), mood);
        games.put(p.getUniqueId(), g);
        calm(p, g);
        Msg.actionBar(p, g.hint());
    }

    /**
     * Ouvre le tir d'Hyrule a ce joueur, sur place : le plan d'amelioration ({@code prize}, l'objet montre) est
     * pris dans la pierre ; {@code solved} est appele quand la pierre cede. Le tableau flotte devant le joueur, a hauteur
     * de ses yeux, dans le sens de son regard. Si Anna ({@code npc}) se tient derriere, il se pose devant elle ; si elle
     * est trop pres pour cela, elle s'efface pour lui le temps du tir.
     */
    public void openGridshot(Player p, Location npc, org.bukkit.inventory.ItemStack prize, Consumer<Player> solved) {
        close(p);
        Location eye = p.getEyeLocation();
        org.bukkit.util.Vector dir = eye.getDirection().setY(0);
        if (dir.lengthSquared() < 1e-4) dir = npc.toVector().subtract(eye.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-4) dir = new org.bukkit.util.Vector(0, 0, 1);
        dir.normalize();
        org.bukkit.util.Vector to = npc.toVector().subtract(eye.toVector()).setY(0);
        double along = to.dot(dir), aside = Math.abs(to.dot(new org.bukkit.util.Vector(-dir.getZ(), 0, dir.getX())));
        // Anna est-elle dans le champ du tableau ? Alors il se pose devant elle, ou elle s'efface.
        boolean behind = along > 0 && aside < along * Gridshot.SIZE * 2.2 + 0.5;
        double d = Gridshot.room(eye, dir);
        if (behind && along - 0.45 >= Gridshot.NEAR) d = Math.min(d, along - 0.45);
        PanelGame g = new Gridshot(plugin, p, Gridshot.pillar(eye, dir, d), d, new Random(), prize, solved);
        games.put(p.getUniqueId(), g);
        calm(p, g);
        if (behind && along - 0.45 < d) for (org.bukkit.entity.Entity e : npc.getWorld().getNearbyEntities(npc, 0.4, 0.4, 0.4)) {
            if (!(e instanceof org.bukkit.entity.Mannequin) || g.all.contains(e)) continue;
            p.hideEntity(plugin, e);
            hidden.get(p.getUniqueId()).add(e);
        }
        Msg.actionBar(p, g.hint());
    }

    /** Les salles de la simulation : dans le monde des salles de forge (Rhythm, qui les protege), loin de ses enclumes. */
    private static final int ROOM_FLOOR = 100, ROOM_GAP = 64, ROOM_Z = 1000;
    private final Map<UUID, Location> origins = new HashMap<>();
    private final Map<UUID, Integer> rooms = new HashMap<>();
    private final java.util.Set<Integer> built = new java.util.HashSet<>();

    /** La salle d'un numero : une boite fermee de beton noir ; le sol s'abaisse devant le joueur, sous le tableau. */
    private Location room(org.bukkit.World w, int slot) {
        int cx = slot * ROOM_GAP;
        if (built.add(slot)) {
            for (int x = cx - 6; x <= cx + 6; x++) for (int y = ROOM_FLOOR - 3; y <= ROOM_FLOOR + 9; y++) for (int z = ROOM_Z - 3; z <= ROOM_Z + 10; z++) {
                boolean wall = x == cx - 6 || x == cx + 6 || y == ROOM_FLOOR + 9 || z == ROOM_Z - 3 || z == ROOM_Z + 10;
                boolean floor = y <= (z >= ROOM_Z + 3 ? ROOM_FLOOR - 3 : ROOM_FLOOR - 1);
                w.getBlockAt(x, y, z).setType(wall || floor ? org.bukkit.Material.BLACK_CONCRETE : org.bukkit.Material.AIR, false);
            }
        }
        return new Location(w, cx + 0.5, ROOM_FLOOR, ROOM_Z + 0.5, 0f, 0f);
    }

    /**
     * Ouvre la simulation d'Anna (la course) a ce joueur. Comme a la forge, il est emmene dans une salle noire, seul
     * devant le tableau, et revient d'ou il venait quand il le ferme. Sans le monde des salles, elle s'ouvre sur place,
     * devant ce pilier.
     */
    public void openRunner(Player p, Location pillar) {
        // Sur place, plus haut que les autres tableaux : au Sanctuaire, Anna est dans une fosse, et le bas du tableau s'enfoncait dans ses marches.
        openInRoom(p, pillar.clone().add(0, 1.2, 0), at -> new Runner(plugin, p, at, new Random()));
    }

    /**
     * Un tableau qui se joue dans une salle noire (la simulation) : le joueur y est emmene, seul devant le tableau
     * (dresse par {@code make} devant le point qu'on lui donne), et revient d'ou il venait quand il le ferme. Sans le
     * monde des salles, le tableau se dresse sur place, devant {@code pillar}.
     */
    private void openInRoom(Player p, Location pillar, java.util.function.Function<Location, PanelGame> make) {
        close(p);
        org.bukkit.World w = plugin.rhythm().rooms();
        if (w == null) {
            PanelGame g = make.apply(pillar);
            games.put(p.getUniqueId(), g);
            calm(p, g);
            Msg.actionBar(p, g.hint());
            return;
        }
        UUID id = p.getUniqueId();
        origins.put(id, p.getLocation());
        int slot = 0;
        while (rooms.containsValue(slot)) slot++;
        rooms.put(id, slot);
        Location seat = room(w, slot);
        p.teleport(seat);
        p.playSound(seat, org.bukkit.Sound.BLOCK_PORTAL_TRAVEL, 0.25f, 1.6f);
        // Le tableau se dresse une fois le joueur arrive (il ne le verrait pas d'un autre monde).
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !p.getWorld().equals(w) || !origins.containsKey(id) || games.containsKey(id)) return;
            PanelGame g = make.apply(seat.clone().add(0, 0, 4.2));
            games.put(id, g);
            Msg.actionBar(p, g.hint());
        }, 10L);
    }

    /** Le joueur quitte sa salle de simulation : il retourne d'ou il venait. */
    private void leave(Player p) {
        UUID id = p.getUniqueId();
        rooms.remove(id);
        Location back = origins.remove(id);
        if (back == null || p.isDead()) return;
        if (back.getWorld() == null || Bukkit.getWorld(back.getWorld().getUID()) == null) back = Bukkit.getWorlds().get(0).getSpawnLocation();
        p.teleport(back);
    }

    public boolean isOpen(Player p) {
        return games.containsKey(p.getUniqueId());
    }

    public void close(Player p) {
        PanelGame g = games.remove(p.getUniqueId());
        if (g != null) g.remove();
        restore(p);
        leave(p);
        // Une enigme resolue le reste, meme fermee avant la fin de son dernier effet (joueur parti, accroupi, trop loin).
        if (g != null && g.solvedAt >= 0) g.solved.accept(p);
    }

    /**
     * Ferme le tableau de ce joueur sans le ramener d'ou il venait : il est deja parti ailleurs (salle des mini-jeux
     * quittee par /cf lobby ou /cf test depuis la salle noire de la simulation), et son point de retour ne vaut plus.
     */
    public void drop(Player p) {
        UUID id = p.getUniqueId();
        PanelGame g = games.remove(id);
        if (g != null) g.remove();
        restore(p);
        rooms.remove(id);
        origins.remove(id);
    }

    /** Par joueur : ce qu'on lui cache tant que son tableau est ouvert (les entites qui brillent, les feux de camp allumes). */
    private final Map<UUID, List<org.bukkit.entity.Entity>> hidden = new HashMap<>();
    private final Map<UUID, List<Location>> doused = new HashMap<>();

    /**
     * Un tableau s'ouvre : rien ne doit passer devant. Pour ce joueur seulement, les entites qui brillent autour de lui
     * (leur contour se voit a travers le tableau) disparaissent, sauf les joueurs, et les feux de camp proches
     * s'eteignent (leur fumee monte devant le tableau). Tout revient a la fermeture. Les bulles de dialogue : Places.
     */
    private void calm(Player p, PanelGame g) {
        List<org.bukkit.entity.Entity> gone = new ArrayList<>();
        for (org.bukkit.entity.Entity e : p.getNearbyEntities(48, 48, 48)) {
            // seulement ce qu'il voit : restore() remontre ce qu'on a cache ici (pas les piliers des autres joueurs)
            if (!e.isGlowing() || e instanceof Player || g.all.contains(e) || !p.canSee(e)) continue;
            p.hideEntity(plugin, e);
            gone.add(e);
        }
        hidden.put(p.getUniqueId(), gone);
        List<Location> fires = new ArrayList<>();
        org.bukkit.block.Block c = g.centre.getBlock();
        for (int dx = -8; dx <= 8; dx++) for (int dy = -5; dy <= 3; dy++) for (int dz = -8; dz <= 8; dz++) {
            org.bukkit.block.Block b = c.getRelative(dx, dy, dz);
            if (!(b.getBlockData() instanceof org.bukkit.block.data.type.Campfire fire) || !fire.isLit()) continue;
            org.bukkit.block.data.type.Campfire out = (org.bukkit.block.data.type.Campfire) fire.clone();
            out.setLit(false);
            p.sendBlockChange(b.getLocation(), out);
            fires.add(b.getLocation());
        }
        doused.put(p.getUniqueId(), fires);
    }

    private void restore(Player p) {
        List<org.bukkit.entity.Entity> gone = hidden.remove(p.getUniqueId());
        if (gone != null) for (org.bukkit.entity.Entity e : gone) if (e.isValid()) p.showEntity(plugin, e);
        List<Location> fires = doused.remove(p.getUniqueId());
        if (fires != null && p.isOnline()) for (Location l : fires) if (l.getWorld().equals(p.getWorld())) p.sendBlockChange(l, l.getBlock().getBlockData());
    }

    public void reset() {
        for (PanelGame g : games.values()) g.remove();
        for (UUID u : new ArrayList<>(hidden.keySet())) { Player p = Bukkit.getPlayer(u); if (p != null) restore(p); }
        for (UUID u : new ArrayList<>(origins.keySet())) { Player p = Bukkit.getPlayer(u); if (p != null) leave(p); }
        origins.clear();
        rooms.clear();
        games.clear();
    }

    private void tick() {
        for (PanelGame g : new ArrayList<>(games.values())) {
            Player p = g.player;
            if (g.lost()) { close(p); continue; }
            if (g.solvedAt >= 0) {
                if (Bukkit.getCurrentTick() - g.solvedAt > 25) close(p);
                continue;
            }
            g.tick();
        }
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        PanelGame g = games.get(e.getPlayer().getUniqueId());
        if (g != null) g.click();
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        PanelGame g = games.get(e.getPlayer().getUniqueId());
        if (g == null) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)) g.click();
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
    public void onUseEntity(PlayerInteractEntityEvent e) {
        PanelGame g = games.get(e.getPlayer().getUniqueId());
        if (g == null) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND && !g.strike(e.getRightClicked())) g.click();
    }

    @EventHandler
    public void onAttack(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        PanelGame g = games.get(e.getPlayer().getUniqueId());
        if (g == null) return;
        e.setCancelled(true);
        // le tir d'Hyrule sait quelle cible est touchee ; pour les autres, le coup de bras qui suit fait le clic
        g.strike(e.getAttacked());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        PanelGame g = games.get(e.getPlayer().getUniqueId());
        if (g == null) return;
        e.setCancelled(true);
        g.rotate();
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        PanelGame g = games.get(e.getPlayer().getUniqueId());
        if (e.isSneaking() && g != null) {
            close(e.getPlayer());
            if (g.solvedAt < 0) Msg.actionBar(e.getPlayer(), g.quit());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        close(e.getPlayer());
    }
}
