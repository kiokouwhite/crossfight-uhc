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
 * Les enigmes des piliers de Central Town qui se jouent sur un tableau dresse dans le monde (PanelGame) : le circuit
 * (des fils a tourner), l'etabli (refaire un objet sur une table de craft), le puzzle (les pieces d'une image a
 * remettre en place). Cette classe tient l'enigme ouverte de chaque joueur et lui passe ses clics, la touche F et les
 * ticks. La tablette (Tablet) a sa propre classe.
 */
public final class Puzzles implements Listener {

    /** Les enigmes, par nom (celui de /cf enigme). */
    public static final List<String> KINDS = List.of("circuit", "etabli", "puzzle");

    private final CrossfightPlugin plugin;
    private final Map<UUID, PanelGame> games = new HashMap<>();

    public Puzzles(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 1L);
    }

    /** Ouvre cette enigme a ce joueur, devant ce pilier ; {@code solved} est appele quand il la resout. */
    public void open(Player p, String kind, Location pillar, Consumer<Player> solved) {
        close(p);
        Random r = new Random();
        PanelGame g = switch (kind) {
            case "etabli" -> new Workbench(plugin, p, pillar, r, solved);
            case "puzzle" -> new Jigsaw(plugin, p, pillar, r, solved);
            default -> new Circuit(plugin, p, pillar, r, solved);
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
     * Ouvre le tir d'Hyrule a ce joueur, sur place : le module d'amelioration ({@code prize}, tel qu'il se montre) est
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
            if (!e.isGlowing() || e instanceof Player || g.all.contains(e)) continue;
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
                if (Bukkit.getCurrentTick() - g.solvedAt > 25) { close(p); g.solved.accept(p); }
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
            Msg.actionBar(e.getPlayer(), g.quit());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        close(e.getPlayer());
    }
}
