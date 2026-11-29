package com.kiokouwhite.crossfight.util;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Une paire d'ailes de dragon (membrane translucide rose pale et blanche, aretes argentees)
 * faite de BlockDisplay qui suivent le joueur et battent. Pour Sang Draconique de Corrin.
 */
public final class DragonWings {

    /**
     * Un morceau d'aile, dans le plan de l'aile : centre (u sur le cote, v vers le haut), angle, taille ; sa nature
     * (l'epaule, un os, une griffe ou la membrane) et son rang (le doigt, ou l'intervalle entre deux doigts), qui
     * reglent l'ordre de la pousse.
     */
    private record Part(boolean right, double u, double v, double angle, double length, double width, double thick, Material mat,
                        Kind kind, int rank) {}

    private enum Kind { SHOULDER, BONE, CLAW, MEMBRANE }

    private final Player p;
    private final List<Part> parts = new ArrayList<>();
    private final List<BlockDisplay> displays = new ArrayList<>();
    private BukkitRunnable task;
    private int t;

    /** Ou les ailes s'attachent : distance devant le joueur (negative : dans son dos) et hauteur, en blocs. */
    private final double forward, height;

    /**
     * La pousse (en ticks ; 0 : les ailes sont deja la) : une bosse a chaque epaule, puis l'aile droite perce la peau
     * (PIERCE_RIGHT), puis la gauche (PIERCE_LEFT) ; les os s'allongent doigt apres doigt et la membrane se deplie a la
     * fin. Les ailes ne battent qu'une fois construites. Cale sur le son de Sang Draconique (ability.corrin_sang).
     */
    private final int growTicks;
    private static final int PIERCE_RIGHT = 10, PIERCE_LEFT = 14;

    private DragonWings(Player p, double forward, double height, int growTicks) {
        this.p = p; this.forward = forward; this.height = height; this.growTicks = growTicks;
    }

    /** Fait pousser les ailes dans le dos d'un joueur debout et les anime jusqu'a {@link #remove()} (ou le joueur disparait). */
    public static DragonWings grow(Player p) { return grow(p, -0.3, 1.25); }

    /** Les memes ailes, attachees ailleurs (ex. sur le dos d'un personnage a quatre pattes). */
    public static DragonWings grow(Player p, double forward, double height) { return start(p, forward, height, 0); }

    /**
     * Les ailes qui poussent sous les yeux, en growTicks ticks (25 : la pousse du son de Sang Draconique), puis
     * battent comme {@link #grow(Player)}.
     */
    public static DragonWings sprout(Player p, int growTicks) { return start(p, -0.3, 1.25, Math.max(PIERCE_LEFT + 4, growTicks)); }

    private static DragonWings start(Player p, double forward, double height, int growTicks) {
        DragonWings w = new DragonWings(p, forward, height, growTicks);
        w.build();
        w.spawn();
        w.task = new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline() || p.isDead()) { w.remove(); return; }
                w.t++;
                w.update();
            }
        };
        w.task.runTaskTimer(CrossfightPlugin.get(), 1L, 1L);
        return w;
    }

    public void remove() {
        if (task != null) { task.cancel(); task = null; }
        for (BlockDisplay d : displays) if (d.isValid()) d.remove();
        displays.clear();
    }

    /**
     * Les ailes se brisent en eau : elles se figent, se gorgent d'eau (bleues) et gonflent pendant 3 ticks, puis
     * eclatent en gouttes et en eclats ; l'eau qui en reste tombe avec le joueur (voir {@link Fall}). Cale sur le son
     * ability.corrin_sang_brise (l'eclat a 0,15 s).
     */
    public Fall shatter() {
        if (task != null) { task.cancel(); task = null; }
        Fall fall = new Fall(p);
        new BukkitRunnable() {
            int k = 0;
            @Override public void run() {
                if (!p.isOnline() || displays.isEmpty()) { remove(); fall.remove(); cancel(); return; }
                Frame fr = frame();
                if (k < 3) {
                    k++;
                    for (int i = 0; i < parts.size() && i < displays.size(); i++) {
                        BlockDisplay d = displays.get(i);
                        if (!d.isValid()) continue;
                        Part part = parts.get(i);
                        if (k == 1) d.setBlock((part.kind == Kind.MEMBRANE ? Material.LIGHT_BLUE_STAINED_GLASS
                                : Material.BLUE_STAINED_GLASS).createBlockData());
                        d.teleport(position(fr, part, 1));
                        d.setInterpolationDelay(0);
                        d.setTransformation(transformation(fr, part, 1 + 0.08 * k));
                    }
                    return;
                }
                World w = p.getWorld();
                List<Location> where = new ArrayList<>();
                for (Part part : parts) {
                    Location at = position(fr, part, 1);
                    where.add(at);
                    w.spawnParticle(Particle.SPLASH, at, 5, 0.15, 0.15, 0.15, 0);
                    w.spawnParticle(Particle.FALLING_WATER, at, 2, 0.2, 0.2, 0.2, 0);
                    if (part.kind == Kind.MEMBRANE) {
                        w.spawnParticle(Particle.BLOCK, at, 3, 0.15, 0.15, 0.15, 0, Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
                    }
                }
                w.spawnParticle(Particle.BUBBLE_POP, fr.origin, 30, 1.2, 0.8, 1.2, 0.05);
                remove();
                fall.start(where);
                cancel();
            }
        }.runTaskTimer(CrossfightPlugin.get(), 0L, 1L);
        return fall;
    }

    /**
     * L'eau des ailes brisees, qui tombe avec le joueur : des masses d'eau (verre bleu) parties d'ou etaient les ailes,
     * qui le suivent en se resserrant autour de lui et en ruisselant, jusqu'a {@link #land()}.
     */
    public static final class Fall {
        private final Player p;
        private final List<BlockDisplay> drops = new ArrayList<>();
        private final List<Vector> offsets = new ArrayList<>();
        private BukkitRunnable task;
        private boolean over;

        private Fall(Player p) { this.p = p; }

        private void start(List<Location> from) {
            if (over || from.isEmpty()) return;
            World w = p.getWorld();
            java.util.Random r = new java.util.Random();
            for (int i = 0; i < 16; i++) {
                Location at = from.get(r.nextInt(from.size())).clone();
                float s = 0.16f + r.nextFloat() * 0.32f;
                Material m = i % 3 == 0 ? Material.BLUE_STAINED_GLASS : Material.LIGHT_BLUE_STAINED_GLASS;
                drops.add(w.spawn(at, BlockDisplay.class, disp -> {
                    disp.setBlock(m.createBlockData());
                    disp.setTransformation(new Transformation(new Vector3f(-s / 2, -s / 2, -s / 2), new Quaternionf(),
                            new Vector3f(s, s, s), new Quaternionf()));
                    disp.setBrightness(new Display.Brightness(15, 15));
                    disp.setTeleportDuration(2);
                    disp.setPersistent(false);
                    disp.setViewRange(2f);
                }));
                // Ou chaque masse tombe, par rapport au joueur : autour et au-dessus de lui, puis de plus en plus pres.
                offsets.add(new Vector((r.nextDouble() - 0.5) * 2.4, 0.8 + r.nextDouble() * 1.8, (r.nextDouble() - 0.5) * 2.4));
            }
            task = new BukkitRunnable() {
                int k = 0;
                @Override public void run() {
                    if (!p.isOnline() || ++k > 240) { remove(); return; }
                    Location base = p.getLocation();
                    for (int i = 0; i < drops.size(); i++) {
                        BlockDisplay d = drops.get(i);
                        if (!d.isValid()) continue;
                        Vector off = offsets.get(i);
                        off.setX(off.getX() * 0.985).setZ(off.getZ() * 0.985).setY(Math.max(0.3, off.getY() * 0.97));
                        Location target = base.clone().add(off).add(0, 0.06 * Math.sin((k + i * 3) * 0.6), 0);
                        Location cur = d.getLocation();
                        d.teleport(cur.add(target.toVector().subtract(cur.toVector()).multiply(0.4)));
                        if ((k + i) % 3 == 0) w.spawnParticle(Particle.FALLING_WATER, d.getLocation(), 1, 0.05, 0.05, 0.05, 0);
                    }
                    w.spawnParticle(Particle.FALLING_WATER, base.clone().add(0, 1.4, 0), 4, 0.9, 0.8, 0.9, 0);
                    if (k % 4 == 0) w.spawnParticle(Particle.SPLASH, base.clone().add(0, 1.0, 0), 6, 0.6, 0.6, 0.6, 0);
                }
            };
            task.runTaskTimer(CrossfightPlugin.get(), 1L, 1L);
        }

        /** L'eau touche le sol avec le joueur : chaque masse s'ecrase en eclaboussures. */
        public void land() {
            World w = p.getWorld();
            for (BlockDisplay d : drops) {
                if (d.isValid()) w.spawnParticle(Particle.SPLASH, d.getLocation(), 14, 0.2, 0.1, 0.2, 0);
            }
            remove();
        }

        public void remove() {
            over = true;
            if (task != null) { task.cancel(); task = null; }
            for (BlockDisplay d : drops) if (d.isValid()) d.remove();
            drops.clear();
        }
    }

    public boolean alive() { return task != null; }

    // -------------------------------------------------------------- geometrie

    /** Cinq "doigts" par aile (angle en degres depuis l'horizontale, longueur en blocs), comme une aile de chauve-souris. */
    private static final double[][] FINGERS = { {62, 4.0}, {40, 3.6}, {20, 3.0}, {2, 2.3}, {-14, 1.6} };

    private void build() {
        for (boolean right : new boolean[]{true, false}) {
            for (int rank = 0; rank < FINGERS.length; rank++) {
                double a = Math.toRadians(FINGERS[rank][0]), len = FINGERS[rank][1];
                parts.add(new Part(right, Math.cos(a) * len / 2, Math.sin(a) * len / 2, a, len, 0.07, 0.07, Material.IRON_BLOCK, Kind.BONE, rank));
                parts.add(new Part(right, Math.cos(a) * len, Math.sin(a) * len, a, 0.16, 0.12, 0.12, Material.IRON_BLOCK, Kind.CLAW, rank)); // la griffe au bout
            }
            for (int i = 0; i < FINGERS.length - 1; i++) {
                double a0 = Math.toRadians(FINGERS[i][0]), a1 = Math.toRadians(FINGERS[i + 1][0]);
                double mid = (a0 + a1) / 2, gap = Math.abs(a0 - a1);
                double max = Math.min(FINGERS[i][1], FINGERS[i + 1][1]) - 0.15;
                for (double r = 0.4; r <= max; r += 0.5) {
                    double chord = 2 * r * Math.sin(gap / 2) + 0.1;
                    Material m = r < 1.3 ? Material.PINK_STAINED_GLASS : Material.WHITE_STAINED_GLASS;
                    parts.add(new Part(right, Math.cos(mid) * r, Math.sin(mid) * r, mid, 0.55, chord, 0.03, m, Kind.MEMBRANE, i));
                }
            }
            // L'epaule : un petit bloc argente a la racine.
            parts.add(new Part(right, 0.15, 0.1, 0, 0.3, 0.25, 0.25, Material.IRON_BLOCK, Kind.SHOULDER, 0));
        }
    }

    private void spawn() {
        World w = p.getWorld();
        Frame fr = frame();
        for (Part part : parts) {
            double[] g = growth(part);
            Location at = position(fr, part, g[0]);
            BlockDisplay d = w.spawn(at, BlockDisplay.class, disp -> {
                disp.setBlock(part.mat.createBlockData());
                disp.setTransformation(transformation(fr, part, g[1]));
                disp.setBrightness(new Display.Brightness(15, 15));
                disp.setTeleportDuration(1);
                disp.setInterpolationDuration(1);
                disp.setPersistent(false);
                disp.setViewRange(2f);
            });
            displays.add(d);
        }
    }

    private void update() {
        Frame fr = frame();
        for (int i = 0; i < parts.size() && i < displays.size(); i++) {
            BlockDisplay d = displays.get(i);
            if (!d.isValid()) continue;
            Part part = parts.get(i);
            double[] g = growth(part);
            d.teleport(position(fr, part, g[0]));
            d.setInterpolationDelay(0);
            d.setTransformation(transformation(fr, part, g[1]));
        }
        World w = p.getWorld();
        // Ca grossit sous la peau : quelques gouttes sombres aux epaules, de plus en plus, jusqu'a la percee.
        if (growTicks > 0 && t >= 3 && t < PIERCE_LEFT) {
            for (boolean right : new boolean[]{true, false}) {
                if (t >= (right ? PIERCE_RIGHT : PIERCE_LEFT)) continue;
                Location at = fr.origin.clone().add(world(fr, right, 0.15, 0.1));
                w.spawnParticle(Particle.DUST, at, 1 + t / 4, 0.06, 0.06, 0.06, 0, new Particle.DustOptions(Color.fromRGB(90, 10, 25), 0.7f));
            }
        }
        // La peau percee, a l'epaule de l'aile qui sort (sur le dechirement du son).
        if (growTicks > 0 && (t == PIERCE_RIGHT || t == PIERCE_LEFT)) {
            Location at = fr.origin.clone().add(world(fr, t == PIERCE_RIGHT, 0.15, 0.1));
            w.spawnParticle(Particle.DUST, at, 14, 0.12, 0.12, 0.12, 0, new Particle.DustOptions(Color.fromRGB(140, 10, 30), 1.3f));
            w.spawnParticle(Particle.SPLASH, at, 10, 0.1, 0.1, 0.1, 0);
        }
        // Eclaboussures d'eau le long des ailes.
        for (int k = 0; k < 3; k++) {
            Part part = parts.get((int) (Math.random() * parts.size()));
            w.spawnParticle(Particle.SPLASH, position(fr, part, growth(part)[0]), 2, 0.15, 0.15, 0.15, 0);
        }
        if (t % 9 == 0) w.spawnParticle(Particle.BUBBLE_POP, fr.origin, 4, 0.8, 0.4, 0.8, 0);
    }

    /** Le repere des ailes a cet instant : origine dans le dos, axes cote/haut (incline en arriere) et battement. */
    private record Frame(Location origin, Vector side, Vector up, Vector normal, double flap) {}

    private Frame frame() {
        Location base = p.getLocation();
        double yaw = Math.toRadians(base.getYaw());
        Vector forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        Vector side = new Vector(Math.cos(yaw), 0, Math.sin(yaw)); // la droite du joueur
        Vector upWorld = new Vector(0, 1, 0);
        // Le plan de l'aile est incline vers l'arriere de 32 degres.
        double tilt = Math.toRadians(32);
        Vector up = upWorld.clone().multiply(Math.cos(tilt)).add(forward.clone().multiply(-Math.sin(tilt)));
        Vector normal = side.clone().crossProduct(up).normalize();
        Location origin = base.clone().add(0, height, 0).add(forward.clone().multiply(this.forward));
        // Les morceaux sont orientes en coordonnees du monde : leur entite ne doit pas, en plus, tourner
        // avec le regard du joueur (sinon toute l'aile part de travers des qu'il tourne la tete).
        origin.setYaw(0);
        origin.setPitch(0);
        // Battement : plus ample et plus rapide en vol, lent en plane ; pendant la pousse, les ailes ne battent pas,
        // puis le battement s'installe en un demi-battement.
        double period = p.isFlying() ? 16.0 : 36.0, amp = p.isFlying() ? 0.32 : 0.14;
        int tf = t - growTicks;
        double flap = tf < 0 ? 0 : amp * Math.min(1, tf / (period / 2)) * Math.sin(tf * 2 * Math.PI / period);
        return new Frame(origin, side, up, normal, flap);
    }

    /** Point du plan (u, v) une fois battu, en coordonnees monde. */
    private Vector world(Frame fr, boolean right, double u, double v) {
        // Le battement tourne toute l'aile dans son plan autour de l'epaule.
        double cu = u * Math.cos(fr.flap) - v * Math.sin(fr.flap), cv = u * Math.sin(fr.flap) + v * Math.cos(fr.flap);
        return fr.side.clone().multiply(right ? cu : -cu).add(fr.up.clone().multiply(cv));
    }

    /**
     * Ou en est la pousse d'un morceau : {facteur de position, facteur de taille}, de 0 (pas encore sorti) a 1. L'epaule
     * enfle jusqu'a la percee ; chaque doigt sort ensuite de l'epaule (sa griffe en premier) un peu apres le precedent,
     * et s'allonge ; la membrane se deplie a la fin, entre des doigts deja longs.
     */
    private double[] growth(Part part) {
        if (growTicks <= 0 || t >= growTicks) return new double[]{1, 1};
        int pierce = part.right ? PIERCE_RIGHT : PIERCE_LEFT;
        return switch (part.kind) {
            case SHOULDER -> new double[]{1, smooth((double) t / pierce)};
            case BONE -> { double g = bone(pierce, part.rank); yield new double[]{g, g}; }
            case CLAW -> { double g = bone(pierce, part.rank); yield new double[]{g, t < pierce + part.rank * 1.2 ? 0 : 1}; }
            case MEMBRANE -> {
                double e = Math.min(bone(pierce, part.rank), bone(pierce, part.rank + 1));
                yield new double[]{e, e * smooth((t - (growTicks - 7)) / 6.0)};
            }
        };
    }

    /** L'allongement d'un doigt : il sort a la percee (un peu plus tard pour chaque doigt) et finit deux ticks avant l'envol. */
    private double bone(int pierce, int rank) {
        double start = pierce + rank * 1.2;
        return smooth((t - start) / (growTicks - 2 - start));
    }

    private static double smooth(double x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    private Location position(Frame fr, Part part, double grown) {
        Vector off = world(fr, part.right, part.u * grown, part.v * grown);
        return fr.origin.clone().add(off);
    }

    private Transformation transformation(Frame fr, Part part, double grown) {
        double a = part.angle + fr.flap;
        Vector dir = fr.side.clone().multiply(part.right ? Math.cos(a) : -Math.cos(a)).add(fr.up.clone().multiply(Math.sin(a))).normalize();
        Vector n = fr.normal;
        // Troisieme axe : longueur x epaisseur, dans cet ordre, pour un repere direct (dans l'autre sens la
        // matrice est un miroir, pas une rotation, et l'orientation obtenue n'a aucun sens).
        Vector bin = dir.clone().crossProduct(n).normalize();
        Matrix3f m = new Matrix3f(
                (float) dir.getX(), (float) dir.getY(), (float) dir.getZ(),
                (float) n.getX(), (float) n.getY(), (float) n.getZ(),
                (float) bin.getX(), (float) bin.getY(), (float) bin.getZ());
        Quaternionf rot = new Quaternionf().setFromNormalized(m);
        Vector3f scale = new Vector3f((float) (part.length * grown), (float) (part.thick * Math.min(1, grown * 3)),
                (float) (part.width * grown));
        Vector3f half = new Vector3f(scale).mul(0.5f);
        rot.transform(half);
        return new Transformation(half.negate(), rot, scale, new Quaternionf());
    }
}
