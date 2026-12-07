package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Les elements du jeu que le plugin pose dans les lieux : Anna, les bornes, les piliers d'enigmes, les pots du marche,
 * les drapeaux de la montee. Ils restent intouchables quel que soit le reglage des lieux (regle lieux-proteges), qui ne
 * les concerne pas :
 * <ul>
 * <li>eux-memes : des affichages et des zones de clic (Interaction), que rien ne blesse (ni coup, ni explosion, ni
 * feu) et qu'aucun piston ne pousse, et des mannequins (Anna) invulnerables et immobiles, que ni une explosion ni
 * l'eau ne deplacent ;</li>
 * <li>leur place ({@link Guard.Span}) : rien n'entre dans les cases qu'ils occupent, ni bloc ni liquide, que ce soit
 * pose par un joueur ou un distributeur, coule d'a cote, forme (pierre, glace, neige), pousse (arbre, champignon geant,
 * cactus) ou repandu (feu, lianes, herbes de la poudre d'os). Ce qui s'y trouverait malgre tout se casse a la main.
 * Le bloc sous leurs pieds ne se casse pas. Les deux ne sautent pas, ne brulent pas, ne se poussent ni ne se tirent au
 * piston (un piston pousserait Anna) et ne sont pas pris par une creature (un enderman). Le feu de camp pres de l'Anna
 * du Sanctuaire de Lige-Feu (que sa quete rallume) non plus.</li>
 * </ul>
 * Un element est marque ({@link #mark}) a son apparition ; il n'est garde que tant qu'il est la. Les elements sont
 * tenus dans une liste (quelques dizaines) : les evenements frequents (l'eau qui coule, l'herbe qui pousse) la
 * parcourent sans chercher dans le monde.
 */
public final class Fixtures implements Listener {

    /** L'etiquette d'un element du jeu. */
    public static final String TAG = "crossfight_element";

    /** L'etiquette de l'Anna du Sanctuaire de Lige-Feu : le feu de camp pres d'elle est garde. */
    public static final String FIRE = "crossfight_feu";

    /**
     * Jusqu'ou chercher, autour d'un bloc, l'element qui le tiendrait : un pilier fait 2,5 blocs de haut, et le feu de
     * camp de Lige-Feu est a cinq blocs d'Anna au plus.
     */
    private static final double REACH = 6.5;

    /** Les elements du jeu apparus (ceux qui ont disparu sont oublies au passage). */
    private static final Set<Entity> ELEMENTS = new LinkedHashSet<>();

    /** Ce qu'un bloc doit etre pour un element : une case qu'il occupe, le bloc sous ses pieds, ou l'un ou l'autre. */
    private enum Part { CELLS, GROUND, ALL }

    public Fixtures() {
        // (un rechargement du plugin : les elements deja la)
        for (World w : Bukkit.getWorlds()) for (Entity e : w.getEntities()) if (marked(e)) ELEMENTS.add(e);
    }

    /** Marque un element du jeu : sa place est gardee tant qu'il est la. */
    public static <T extends Entity> T mark(T e) {
        e.addScoreboardTag(TAG);
        ELEMENTS.add(e);
        return e;
    }

    public static boolean marked(Entity e) {
        return e.getScoreboardTags().contains(TAG);
    }

    /** La place d'un element : les blocs que touche sa boite ({@link Guard.Span#holds}), et celui sous ses pieds ({@link Guard.Span#under}). */
    private static Guard.Span span(Entity e) {
        BoundingBox b = e.getBoundingBox();
        return Guard.Span.of(b.getMinX(), b.getMinY(), b.getMinZ(), b.getMaxX(), b.getMaxY(), b.getMaxZ(), false);
    }

    /** Les elements du jeu dans cette zone (elargie de ce qu'il faut pour trouver celui qui se tient sur un bord). */
    private static Collection<Entity> around(World w, BoundingBox area) {
        if (ELEMENTS.isEmpty()) return List.of();
        BoundingBox reach = area.clone().expand(REACH);
        List<Entity> out = new ArrayList<>();
        for (Iterator<Entity> it = ELEMENTS.iterator(); it.hasNext(); ) {
            Entity e = it.next();
            if (e.isDead()) { it.remove(); continue; }
            if (!e.isValid() || !e.getWorld().equals(w)) continue;
            if (e.getBoundingBox().overlaps(reach) || reach.contains(e.getLocation().toVector())) out.add(e);
        }
        return out;
    }

    /** Vrai si ce bloc est la place d'un des elements donnes (cette partie-la), ou, avec le sol, le feu de camp de Lige-Feu. */
    private static boolean held(Collection<Entity> elements, Block b, Part part) {
        if (elements.isEmpty()) return false;
        boolean fire = part != Part.CELLS && b.getType() == Material.CAMPFIRE;
        for (Entity e : elements) {
            if (!e.getWorld().equals(b.getWorld())) continue;
            Guard.Span s = span(e);
            if (part != Part.GROUND && s.holds(b.getX(), b.getY(), b.getZ())) return true;
            if (part != Part.CELLS && s.under(b.getX(), b.getY(), b.getZ())) return true;
            if (fire && e.getScoreboardTags().contains(FIRE)) {
                Location l = e.getLocation();
                if (Guard.nearGuide(l.getBlockX(), l.getBlockY(), l.getBlockZ(), b.getX(), b.getY(), b.getZ())) return true;
            }
        }
        return false;
    }

    private static boolean held(Block b, Part part) {
        if (ELEMENTS.isEmpty()) return false;
        return held(around(b.getWorld(), BoundingBox.of(b)), b, part);
    }

    /** Retire d'une liste de blocs (une explosion) ceux qui tiennent un element : on cherche les elements une fois. */
    private static void spare(List<Block> blocks) {
        if (blocks.isEmpty() || ELEMENTS.isEmpty()) return;
        BoundingBox all = BoundingBox.of(blocks.get(0));
        for (Block b : blocks) all.union(BoundingBox.of(b));
        Collection<Entity> elements = around(blocks.get(0).getWorld(), all);
        if (elements.isEmpty()) return;
        blocks.removeIf(b -> held(elements, b, Part.ALL));
    }

    /** Retire d'une pousse (un arbre, la poudre d'os) les blocs qui entreraient dans la place d'un element. */
    private static void prune(List<BlockState> blocks) {
        if (blocks.isEmpty() || ELEMENTS.isEmpty()) return;
        BoundingBox all = BoundingBox.of(blocks.get(0).getBlock());
        for (BlockState b : blocks) all.union(BoundingBox.of(b.getBlock()));
        Collection<Entity> elements = around(blocks.get(0).getWorld(), all);
        if (elements.isEmpty()) return;
        blocks.removeIf(b -> held(elements, b.getBlock(), Part.CELLS));
    }

    /** Vrai si un piston, en deplacant ces blocs (et sa tete), toucherait la place d'un element. */
    private static boolean pushes(Block piston, List<Block> moved, BlockFace dir, boolean head) {
        if (ELEMENTS.isEmpty()) return false;
        List<Block> cells = new ArrayList<>();
        if (head) cells.add(piston.getRelative(dir));
        for (Block b : moved) for (int[] c : Guard.pistonCells(b.getX(), b.getY(), b.getZ(), dir.getModX(), dir.getModY(), dir.getModZ()))
            cells.add(b.getWorld().getBlockAt(c[0], c[1], c[2]));
        if (cells.isEmpty()) return false;
        BoundingBox all = BoundingBox.of(cells.get(0));
        for (Block c : cells) all.union(BoundingBox.of(c));
        Collection<Entity> elements = around(piston.getWorld(), all);
        for (Block c : cells) if (held(elements, c, Part.ALL)) return true;
        return false;
    }

    /** Le bloc sous les pieds d'un element ne se casse pas ; ce qui serait entre dans sa case, si. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!held(e.getBlock(), Part.GROUND)) return;
        e.setCancelled(true);
        Msg.actionBar(e.getPlayer(), "<red>Un élément du jeu se tient ici : ce bloc ne se casse pas.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        boolean taken = held(e.getBlock(), Part.CELLS);
        // (un lit, une porte : toutes les cases qu'ils prennent)
        if (!taken && e instanceof BlockMultiPlaceEvent multi) for (BlockState s : multi.getReplacedBlockStates()) if (held(s.getBlock(), Part.CELLS)) { taken = true; break; }
        if (!taken) return;
        e.setCancelled(true);
        Msg.actionBar(e.getPlayer(), "<red>Un élément du jeu se tient ici : on n'y pose rien.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (!held(e.getBlock(), Part.CELLS)) return;
        e.setCancelled(true);
        Msg.actionBar(e.getPlayer(), "<red>Un élément du jeu se tient ici : on n'y pose rien.");
    }

    /** L'eau ou la lave qui coule d'a cote (un oeuf de dragon qui se teleporte aussi) n'entre pas dans sa place. */
    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (held(e.getToBlock(), Part.CELLS)) e.setCancelled(true);
    }

    /** Ni pierre (lave et eau), ni glace, ni neige, ni ce que forme une creature (bonhomme de neige, Semelles givrantes). */
    @EventHandler(ignoreCancelled = true)
    public void onForm(BlockFormEvent e) {
        if (held(e.getBlock(), Part.CELLS)) e.setCancelled(true);
    }

    /** Ni feu, ni lianes, ni champignons, ni sculk qui s'etendent. */
    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (held(e.getBlock(), Part.CELLS)) e.setCancelled(true);
    }

    /** Ni cactus, ni canne a sucre, ni bambou qui montent, ni citrouille ou pasteque au bout de sa tige. */
    @EventHandler(ignoreCancelled = true)
    public void onGrow(BlockGrowEvent e) {
        if (held(e.getBlock(), Part.CELLS)) e.setCancelled(true);
    }

    /** Un arbre ou un champignon geant pousse, mais sans les blocs qui entreraient dans sa place. */
    @EventHandler(ignoreCancelled = true)
    public void onTree(StructureGrowEvent e) {
        prune(e.getBlocks());
    }

    /** La poudre d'os (herbes et fleurs autour, mousse) : rien dans sa place. */
    @EventHandler(ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent e) {
        prune(e.getBlocks());
    }

    /** Un distributeur ne pose ni bloc ni liquide dans sa place (ni n'y vide un seau). */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (ELEMENTS.isEmpty() || !(e.getBlock().getBlockData() instanceof org.bukkit.block.data.Directional d)) return;
        if (held(e.getBlock().getRelative(d.getFacing()), Part.CELLS)) e.setCancelled(true);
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
        if (held(e.getBlock(), Part.ALL)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonPush(BlockPistonExtendEvent e) {
        if (pushes(e.getBlock(), e.getBlocks(), e.getDirection(), true)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonPull(BlockPistonRetractEvent e) {
        if (pushes(e.getBlock(), e.getBlocks(), e.getDirection(), false)) e.setCancelled(true);
    }

    /** Un enderman qui prend ou pose un bloc, du sable qui tombe sur un pilier, un wither qui creuse... */
    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) {
        if (held(e.getBlock(), Part.ALL)) e.setCancelled(true);
    }
}
