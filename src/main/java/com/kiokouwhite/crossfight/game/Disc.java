package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Le monde de jeu est un bout de monde : un disque de terrain au bord dechiquete, fendu de fissures, pose dans le vide.
 * Il n'y a plus de mur de bordure : le bord du disque EST la bordure. Quand elle se reduit, les fissures avancent vers
 * le centre et le terrain tombe dans le vide ; qui reste dessus tombe avec lui.
 *
 * <p>La bordure du monde de Minecraft garde son role de mesure (son rayon est celui du disque a cet instant, tout le
 * reste du plugin la lit comme avant), mais plus personne ne la voit : chaque joueur en recoit une autre, tres loin.
 *
 * <p>Une map est un disque si son rayon est note dans la config (world.disque-rayon), ce que fait /cf change quand
 * monde.disque est vrai. Les maps d'avant restent des mondes entiers, avec leur mur.
 */
public final class Disc implements Listener {

    /** Au plus pres et au plus loin du centre, le bord du disque, en parts du rayon. */
    public static final double MIN = 0.62, MAX = 0.96;
    /** Le rayon ou tout est sur d'etre du terrain, hors des fissures (en parts du rayon) : la ou poser un lieu. */
    public static final double SAFE = 0.80;

    private static final int TABLE = 4096;
    private static final Map<Long, float[]> SHAPES = new ConcurrentHashMap<>();

    /**
     * Le bord du disque dans cette direction, en parts du rayon : une ligne qui ondule, entaillee de quelques fissures
     * etroites qui rentrent dans le terrain. Le meme pour une meme graine.
     */
    public static double shape(long seed, double angle) {
        float[] t = SHAPES.computeIfAbsent(seed, Disc::table);
        double at = (angle / (2 * Math.PI)) % 1.0;
        if (at < 0) at += 1;
        double f = at * TABLE;
        int i = (int) f % TABLE;
        double part = f - Math.floor(f);
        return t[i] * (1 - part) + t[(i + 1) % TABLE] * part;
    }

    /** Jusqu'ou va le disque au plus loin, en parts du rayon : sa pointe la plus avancee. */
    public static double widest(long seed) {
        float[] t = SHAPES.computeIfAbsent(seed, Disc::table);
        float most = 0;
        for (float v : t) most = Math.max(most, v);
        return most;
    }

    private static float[] table(long seed) {
        Random r = new Random(seed * 7919 + 13);
        int[] waves = {3, 5, 8, 13, 21, 34};
        double[] amp = new double[waves.length], phase = new double[waves.length];
        for (int k = 0; k < waves.length; k++) { amp[k] = 0.006 + r.nextDouble() * 0.008; phase[k] = r.nextDouble() * Math.PI * 2; }
        int cracks = 9 + r.nextInt(4);
        double[] where = new double[cracks], wide = new double[cracks], deep = new double[cracks];
        for (int k = 0; k < cracks; k++) {
            where[k] = (k + 0.2 + r.nextDouble() * 0.6) / cracks * Math.PI * 2;
            wide[k] = 0.02 + r.nextDouble() * 0.035;
            deep[k] = 0.08 + r.nextDouble() * 0.14;
        }
        float[] out = new float[TABLE];
        for (int i = 0; i < TABLE; i++) {
            double a = i * Math.PI * 2 / TABLE, v = 0.90;
            for (int k = 0; k < waves.length; k++) v += amp[k] * Math.sin(a * waves[k] + phase[k]);
            for (int k = 0; k < cracks; k++) {
                double gap = Math.abs(a - where[k]);
                gap = Math.min(gap, Math.PI * 2 - gap);
                if (gap < wide[k]) v -= deep[k] * (1 - gap / wide[k]);
            }
            out[i] = (float) Math.max(MIN, Math.min(MAX, v));
        }
        return out;
    }

    /** Ou en est ce point : moins de 1 sur le disque (0 au centre, 1 au bord), plus de 1 dans le vide. */
    public static double reach(long seed, double radius, double x, double z) {
        return Math.hypot(x, z) / (radius * shape(seed, Math.atan2(z, x)));
    }

    /** Un nombre au hasard entre 0 et 1, toujours le meme pour cette colonne. */
    private static double hash(long seed, int x, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 32;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    /** Un bruit lisse entre 0 et 1 (mailles de {@code cell} blocs) : les ilots qui flottent pres du bord. */
    private static double noise(long seed, double x, double z, int cell) {
        double fx = x / cell, fz = z / cell;
        int x0 = (int) Math.floor(fx), z0 = (int) Math.floor(fz);
        double tx = fx - x0, tz = fz - z0;
        tx = tx * tx * (3 - 2 * tx); tz = tz * tz * (3 - 2 * tz);
        double a = hash(seed, x0, z0), b = hash(seed, x0 + 1, z0), c = hash(seed, x0, z0 + 1), d = hash(seed, x0 + 1, z0 + 1);
        return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz;
    }

    /** Le dessous du disque sous cette colonne : epais au milieu, mince au bord, comme une ile arrachee. */
    private static int under(long seed, double reach, int x, int z, int min) {
        return (int) (min + 108 * Math.pow(Math.min(1, reach), 4) + hash(seed + 5, x, z) * 4);
    }

    // ------------------------------------------------------------------ la creation du monde

    /**
     * Le terrain de Minecraft, taille en disque : hors du disque, rien n'est cree ; au bord, les colonnes dehors sont
     * videes, et le dessous du disque est creuse. Quelques ilots flottent juste apres le bord.
     */
    public static final class Generator extends ChunkGenerator {
        private final int radius;

        public Generator(int radius) { this.radius = radius; }

        private boolean touches(int cx, int cz) {
            double nx = Math.max(cx * 16, Math.min(0, cx * 16 + 15)), nz = Math.max(cz * 16, Math.min(0, cz * 16 + 15));
            return Math.hypot(nx, nz) <= radius * MAX * 1.1 + 2;
        }

        @Override public boolean shouldGenerateNoise(WorldInfo w, Random r, int cx, int cz) { return touches(cx, cz); }
        @Override public boolean shouldGenerateSurface(WorldInfo w, Random r, int cx, int cz) { return touches(cx, cz); }
        @Override public boolean shouldGenerateCaves(WorldInfo w, Random r, int cx, int cz) { return touches(cx, cz); }
        @Override public boolean shouldGenerateDecorations(WorldInfo w, Random r, int cx, int cz) { return touches(cx, cz); }
        @Override public boolean shouldGenerateMobs(WorldInfo w, Random r, int cx, int cz) { return touches(cx, cz); }
        @Override public boolean shouldGenerateStructures(WorldInfo w, Random r, int cx, int cz) { return touches(cx, cz); }

        @Override
        public void generateCaves(WorldInfo w, Random r, int cx, int cz, ChunkData data) {
            if (!touches(cx, cz)) return;
            long seed = w.getSeed();
            int min = data.getMinHeight(), max = data.getMaxHeight();
            for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                int x = cx * 16 + dx, z = cz * 16 + dz;
                double reach = reach(seed, radius, x + 0.5, z + 0.5);
                if (reach < 1) {
                    int under = under(seed, reach, x, z, min);
                    if (under > min) data.setRegion(dx, min, dz, dx + 1, under, dz + 1, Material.AIR);
                } else if (reach < 1.1 && noise(seed, x, z, 14) > 0.70 + (reach - 1) * 1.2 && data.getType(dx, 62, dz) != Material.WATER) {
                    // Un ilot : un morceau du bord reste en l'air, plus mince encore.
                    data.setRegion(dx, min, dz, dx + 1, 50 + (int) (hash(seed + 9, x, z) * 6), dz + 1, Material.AIR);
                } else {
                    data.setRegion(dx, min, dz, dx + 1, max, dz + 1, Material.AIR);
                }
            }
        }
    }

    // ------------------------------------------------------------------ le disque de la map

    private final CrossfightPlugin plugin;
    private final NamespacedKey carvedKey;
    /** Les troncons dont le bord doit tomber, dans l'ordre ou ils l'ont demande. */
    private final ArrayDeque<Long> queue = new ArrayDeque<>();
    private final Set<Long> queued = new HashSet<>();
    /** Un troncon qui vient d'arriver n'est pas touche tout de suite : ses coffres et ses cages finissent d'abord de se poser. */
    private final Map<Long, Integer> fresh = new java.util.HashMap<>();
    private WorldBorder far;
    private int ticks;

    public Disc(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.carvedKey = new NamespacedKey(plugin, "disque");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
    }

    /** Le rayon avec lequel cette map a ete creee en disque, ou 0 : c'est un monde entier, a l'ancienne. */
    public int born() {
        return plugin.getConfig().getInt("world.disque-rayon", 0);
    }

    public boolean on() { return born() > 0; }

    /** Le rayon du disque a cet instant : celui de la bordure, jamais plus que celui de sa creation. */
    public double radius() {
        return Math.min(born(), plugin.game().world().getWorldBorder().getSize() / 2);
    }

    /** Vrai si ce point de la map est sur le disque (toujours vrai dans un monde entier). */
    public boolean inside(double x, double z) {
        return !on() || reach(plugin.game().world().getSeed(), radius(), x, z) < 1;
    }

    /** Vrai si ce rectangle tient sur le disque de depart, loin des fissures : on peut y poser un lieu. */
    public boolean holds(int border, int x, int z, int wide, int deep) {
        if (!on()) return true;
        double far = Math.max(Math.hypot(x, z), Math.max(Math.hypot(x + wide, z), Math.max(Math.hypot(x, z + deep), Math.hypot(x + wide, z + deep))));
        return far <= Math.min(border, born()) * SAFE;
    }

    /** Le generateur de la map courante (a donner a chaque chargement du monde), ou null pour un monde entier. */
    public ChunkGenerator generator() {
        return on() ? new Generator(born()) : null;
    }

    // ------------------------------------------------------------------ plus de mur : la bordure de chacun est au loin

    /** Cache le mur de la bordure a ce joueur (dans un disque), ou lui rend la vraie (dans un monde entier). */
    public void veil(Player p) {
        if (!on() || !p.getWorld().equals(plugin.game().world())) {
            if (p.getWorldBorder() != null) p.setWorldBorder(null);
            return;
        }
        if (far == null) {
            far = Bukkit.createWorldBorder();
            far.setCenter(0, 0);
            far.setSize(5.9e7);
            far.setWarningDistance(0);
        }
        p.setWorldBorder(far);
    }

    public void veilAll() {
        for (Player p : Bukkit.getOnlinePlayers()) veil(p);
    }

    @EventHandler public void onJoin(PlayerJoinEvent e) { Bukkit.getScheduler().runTaskLater(plugin, () -> { if (e.getPlayer().isOnline()) veil(e.getPlayer()); }, 5L); }
    @EventHandler public void onWorld(PlayerChangedWorldEvent e) { veil(e.getPlayer()); }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) { Bukkit.getScheduler().runTaskLater(plugin, () -> { if (e.getPlayer().isOnline()) veil(e.getPlayer()); }, 2L); }

    // ------------------------------------------------------------------ le bord qui tombe

    /** Combien de colonnes peuvent tomber par tick : au-dela, la suite attend le tick d'apres. */
    private int budget() { return Math.max(20, plugin.getConfig().getInt("monde.effondrement-par-tick", 160)); }

    @EventHandler
    public void onLoad(ChunkLoadEvent e) {
        if (!on() || !e.getWorld().equals(plugin.game().world())) return;
        fresh.put(Chunk.getChunkKey(e.getChunk().getX(), e.getChunk().getZ()), Bukkit.getCurrentTick());
        consider(e.getChunk(), radius());
    }

    /** Ce troncon a-t-il du terrain a faire tomber ? Si oui, il prend sa place dans la file. */
    private void consider(Chunk c, double radius) {
        int born = born();
        if (radius >= born - 1) return;
        double done = c.getPersistentDataContainer().getOrDefault(carvedKey, PersistentDataType.DOUBLE, (double) born);
        if (done <= radius + 1) return;
        int x0 = c.getX() * 16, z0 = c.getZ() * 16;
        double farX = Math.max(Math.abs(x0), Math.abs(x0 + 15)), farZ = Math.max(Math.abs(z0), Math.abs(z0 + 15));
        if (Math.hypot(farX, farZ) < radius * MIN) return;
        double nearX = Math.max(x0, Math.min(0, x0 + 15)), nearZ = Math.max(z0, Math.min(0, z0 + 15));
        if (Math.hypot(nearX, nearZ) > done * MAX * 1.1 + 2) return;
        long key = Chunk.getChunkKey(c.getX(), c.getZ());
        if (queued.add(key)) queue.add(key);
    }

    private void tick() {
        if (!on()) return;
        World w = plugin.game().world();
        double radius = radius();
        if (radius >= born() - 1) { queue.clear(); queued.clear(); return; }
        if (++ticks % 20 == 0) for (Chunk c : w.getLoadedChunks()) consider(c, radius);
        int left = budget();
        java.util.List<Long> later = new java.util.ArrayList<>();
        while (left > 0 && !queue.isEmpty()) {
            long key = queue.poll();
            queued.remove(key);
            int cx = (int) key, cz = (int) (key >> 32);
            if (!w.isChunkLoaded(cx, cz)) continue;
            Integer since = fresh.get(key);
            if (since != null && Bukkit.getCurrentTick() - since < 40) { later.add(key); continue; }
            fresh.remove(key);
            left -= fall(w, w.getChunkAt(cx, cz), radius);
        }
        for (long key : later) if (queued.add(key)) queue.add(key);
        if (ticks % 200 == 0) fresh.values().removeIf(t -> Bukkit.getCurrentTick() - t > 200);
    }

    /** Fait tomber de ce troncon tout ce qui n'est plus sur le disque. Rend le nombre de colonnes videes. */
    private int fall(World w, Chunk c, double radius) {
        long seed = w.getSeed();
        // Les coffres, les cages a monstres en attente prennent leur place avant qu'on retire leur bloc.
        c.getTileEntities();
        int born = born(), min = w.getMinHeight(), count = 0;
        Location loud = null;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
            int x = c.getX() * 16 + dx, z = c.getZ() * 16 + dz;
            if (reach(seed, radius, x + 0.5, z + 0.5) < 1) continue;
            int top = w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
            if (top <= min) continue;
            // Sous le disque il n'y a deja rien : inutile de descendre plus bas que son dessous d'origine.
            int floor = Math.max(min, under(seed, reach(seed, born, x + 0.5, z + 0.5), x, z, min) - 6);
            Block highest = w.getBlockAt(x, top, z);
            boolean seen = r.nextInt(6) == 0 && near(highest.getLocation(), 56);
            if (seen && highest.getType().isSolid()) {
                FallingBlock f = w.spawn(highest.getLocation().add(0.5, 0, 0.5), FallingBlock.class, fb -> {
                    fb.setBlockData(highest.getBlockData());
                    fb.setDropItem(false);
                    fb.setCancelDrop(true);
                    fb.setHurtEntities(false);
                });
                f.setVelocity(new org.bukkit.util.Vector(r.nextDouble(-0.05, 0.05), -0.1, r.nextDouble(-0.05, 0.05)));
                if (loud == null) loud = highest.getLocation();
            }
            for (int y = top; y >= floor; y--) {
                Block b = c.getBlock(dx, y, dz);
                if (!b.getType().isAir()) b.setType(Material.AIR, false);
            }
            count++;
        }
        c.getPersistentDataContainer().set(carvedKey, PersistentDataType.DOUBLE, radius);
        if (loud != null) w.playSound(loud, Sound.BLOCK_DEEPSLATE_BREAK, 2.5f, 0.5f);
        return Math.max(1, count);
    }

    private static boolean near(Location at, double reach) {
        for (Player p : at.getWorld().getPlayers()) if (p.getLocation().distanceSquared(at) < reach * reach) return true;
        return false;
    }
}
