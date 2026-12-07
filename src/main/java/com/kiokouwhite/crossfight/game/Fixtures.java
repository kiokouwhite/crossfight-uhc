package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Les elements du jeu que le plugin pose dans les lieux : Anna, les bornes, les piliers d'enigmes, les pots du marche.
 * Ils restent intouchables quel que soit le reglage des lieux (regle lieux-proteges), qui ne les concerne pas :
 * <ul>
 * <li>eux-memes : des affichages et des zones de clic (Interaction), que rien ne blesse (ni coup, ni explosion, ni
 * feu) et qu'aucun piston ne pousse, et des mannequins (Anna) invulnerables et immobiles, que ni une explosion ni
 * l'eau ne deplacent ;</li>
 * <li>leur place : les blocs ou ils se tiennent et celui sous leurs pieds ({@link Guard.Span}) ne se cassent pas, ne
 * sautent pas, ne brulent pas, ne se poussent ni ne se tirent au piston (un piston pousserait Anna), ne sont pas pris
 * par une creature (un enderman), et l'on n'y pose ni bloc ni liquide. Le feu de camp pres d'Anna (le Sanctuaire de
 * Lige-Feu, que sa quete rallume) non plus.</li>
 * </ul>
 * Un element est marque ({@link #mark}) a son apparition ; il n'est garde que tant qu'il est la.
 */
public final class Fixtures implements Listener {

    /** L'etiquette d'un element du jeu. */
    public static final String TAG = "crossfight_element";

    /**
     * Jusqu'ou chercher, autour d'un bloc, l'element qui le tiendrait : un pilier fait 2,5 blocs de haut, et le feu de
     * camp de Lige-Feu est a cinq blocs d'Anna au plus.
     */
    private static final double REACH = 6.5;

    /** Marque un element du jeu : sa place est gardee tant qu'il est la. */
    public static <T extends Entity> T mark(T e) {
        e.addScoreboardTag(TAG);
        return e;
    }

    public static boolean marked(Entity e) {
        return e.getScoreboardTags().contains(TAG);
    }

    /** La place d'un element : les blocs que touche sa boite, et ({@code ground}) celui sous ses pieds. */
    private static Guard.Span span(Entity e, boolean ground) {
        BoundingBox b = e.getBoundingBox();
        return Guard.Span.of(b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ(), ground);
    }

    /** Les elements du jeu dans cette zone (elargie de ce qu'il faut pour trouver celui qui se tient sur un bord). */
    private static Collection<Entity> around(World w, BoundingBox area) {
        return w.getNearbyEntities(area.clone().expand(REACH), Fixtures::marked);
    }

    /** Vrai si ce bloc tient un des elements donnes : sa place ({@code ground} : sous ses pieds compris), ou le feu de camp d'Anna. */
    private static boolean held(Collection<Entity> elements, Block b, boolean ground) {
        if (elements.isEmpty()) return false;
        boolean fire = ground && Tag.CAMPFIRES.isTagged(b.getType());
        for (Entity e : elements) {
            if (!e.getWorld().equals(b.getWorld())) continue;
            if (span(e, ground).holds(b.getX(), b.getY(), b.getZ())) return true;
            if (fire && e instanceof Mannequin) {
                Location l = e.getLocation();
                if (Guard.nearGuide(l.getBlockX(), l.getBlockY(), l.getBlockZ(), b.getX(), b.getY(), b.getZ())) return true;
            }
        }
        return false;
    }

    private static boolean held(Block b, boolean ground) {
        return held(around(b.getWorld(), BoundingBox.of(b)), b, ground);
    }

    /** Retire d'une liste de blocs (une explosion) ceux qui tiennent un element : on cherche les elements une fois. */
    private static void spare(List<Block> blocks) {
        if (blocks.isEmpty()) return;
        BoundingBox all = BoundingBox.of(blocks.get(0));
        for (Block b : blocks) all.union(BoundingBox.of(b));
        Collection<Entity> elements = around(blocks.get(0).getWorld(), all);
        if (elements.isEmpty()) return;
        blocks.removeIf(b -> held(elements, b, true));
    }

    /** Vrai si un piston, en deplacant ces blocs (et sa tete), toucherait la place d'un element. */
    private static boolean pushes(Block piston, List<Block> moved, BlockFace dir, boolean head) {
        List<Block> cells = new ArrayList<>();
        if (head) cells.add(piston.getRelative(dir));
        for (Block b : moved) for (int[] c : Guard.pistonCells(b.getX(), b.getY(), b.getZ(), dir.getModX(), dir.getModY(), dir.getModZ()))
            cells.add(b.getWorld().getBlockAt(c[0], c[1], c[2]));
        if (cells.isEmpty()) return false;
        BoundingBox all = BoundingBox.of(cells.get(0));
        for (Block c : cells) all.union(BoundingBox.of(c));
        Collection<Entity> elements = around(piston.getWorld(), all);
        for (Block c : cells) if (held(elements, c, true)) return true;
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!held(e.getBlock(), true)) return;
        e.setCancelled(true);
        Msg.actionBar(e.getPlayer(), "<red>Un élément du jeu se tient ici : ce bloc ne se casse pas.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        boolean taken = held(e.getBlock(), false);
        // (un lit, une porte : toutes les cases qu'ils prennent)
        if (!taken && e instanceof BlockMultiPlaceEvent multi) for (BlockState s : multi.getReplacedBlockStates()) if (held(s.getBlock(), false)) { taken = true; break; }
        if (!taken) return;
        e.setCancelled(true);
        Msg.actionBar(e.getPlayer(), "<red>Un élément du jeu se tient ici : on n'y pose rien.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (!held(e.getBlock(), false)) return;
        e.setCancelled(true);
        Msg.actionBar(e.getPlayer(), "<red>Un élément du jeu se tient ici : on n'y pose rien.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        spare(e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        spare(e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (held(e.getBlock(), true)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonPush(BlockPistonExtendEvent e) {
        if (pushes(e.getBlock(), e.getBlocks(), e.getDirection(), true)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonPull(BlockPistonRetractEvent e) {
        if (pushes(e.getBlock(), e.getBlocks(), e.getDirection(), false)) e.setCancelled(true);
    }

    /** Un enderman qui prend un bloc, du sable qui tombe sur un pilier, un wither qui creuse... */
    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) {
        if (held(e.getBlock(), true)) e.setCancelled(true);
    }
}
