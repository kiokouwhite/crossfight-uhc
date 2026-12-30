package com.kiokouwhite.crossfight.util;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Les ailes d'ange de Yuki : deux grandes ailes de plumes blanches, rosees puis rougies vers la pointe (une image du
 * pack, tools/ailes_yuki.py), dans son dos tant qu'elle est en jeu. Une aile par cote, un seul objet affiche chacune
 * (l'aile droite est l'image retournee en miroir) : elles suivent le dos du joueur et ne coutent que deux entites.
 * Au sol, elles sont a demi repliees et respirent ; en l'air, elles battent ; repliees (Insaisissable), elles se
 * serrent dans son dos ; deployees (l'ultime), elles s'ouvrent ; Monstre (son Burst) : elles sont rouges jusqu'a la
 * racine.
 */
public final class AngelWings {

    private static final Map<UUID, AngelWings> ALL = new HashMap<>();

    /** La taille d'une aile, en blocs ; ou elle s'attache dans son image (pixels de 128 : tools/ailes_yuki.py, RACINE). */
    private static final float SIZE = 2.2f, ROOT_U = 6 / 128f, ROOT_V = 58 / 128f;
    /** Ecart des deux racines (entre les omoplates), recul dans le dos, hauteur du dos (debout, accroupi). */
    private static final double ROOT_GAP = 0.13, BACK = 0.2, HEIGHT = 1.42, HEIGHT_SNEAK = 1.12;
    /** Le plan des ailes penche vers l'arriere (degres). */
    private static final float TILT = 18f;

    private final Player p;
    private final Predicate<Player> keep;
    private final ItemDisplay right, left;
    private final BukkitRunnable task;
    private boolean blood, folded, hiddenByPose;
    private long spreadUntil;
    private int t;
    /** L'ouverture (degres de balayage vers l'arriere) et le battement (degres) en cours, qui suivent leur cible. */
    private double sweep = 38, roll = 0;
    /** Ce qui a ete envoye la derniere fois (tres loin au depart : le premier passage envoie tout). */
    private float lastSweep = -1000f, lastRoll = -1000f;
    private boolean lastHidden;
    private Location lastAt;

    private AngelWings(Player p, Predicate<Player> keep) {
        this.p = p;
        this.keep = keep;
        Location at = anchor(body());
        right = spawn(at);
        left = spawn(at);
        task = new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline() || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || !keep.test(p) || !right.isValid() || !left.isValid()) {
                    remove(p);
                    return;
                }
                t++;
                update();
            }
        };
        task.runTaskTimer(CrossfightPlugin.get(), 1L, 1L);
    }

    /** Les ailes du pack sont la (sans le pack, rien : l'objet montrerait une feuille de papier). */
    public static boolean available() { return Sounds.has("model.yuki_aile"); }

    /** Les ailes de ce joueur, creees s'il n'en a pas ; elles restent tant que {@code keep} le permet. */
    public static AngelWings ensure(Player p, Predicate<Player> keep) {
        AngelWings w = ALL.get(p.getUniqueId());
        if (w != null && w.right.isValid()) return w;
        if (w != null) remove(p);
        if (!available()) return null;
        w = new AngelWings(p, keep);
        ALL.put(p.getUniqueId(), w);
        return w;
    }

    public static AngelWings of(Player p) { return ALL.get(p.getUniqueId()); }

    public static void remove(Player p) {
        AngelWings w = ALL.remove(p.getUniqueId());
        if (w == null) return;
        w.task.cancel();
        w.right.remove();
        w.left.remove();
    }

    public static void removeAll() {
        for (UUID id : new java.util.ArrayList<>(ALL.keySet())) {
            AngelWings w = ALL.remove(id);
            w.task.cancel();
            w.right.remove();
            w.left.remove();
        }
    }

    /** Monstre : rouges jusqu'a la racine (ou de nouveau blanches). */
    public void blood(boolean on) {
        if (blood == on) return;
        blood = on;
        right.setItemStack(item());
        left.setItemStack(item());
    }

    /** Repliees dans son dos (Insaisissable) ; cachees aux joueurs que {@code from} designe tant qu'elles le sont. */
    public void fold(boolean on, Predicate<Player> from) {
        folded = on;
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p) continue;
            for (ItemDisplay d : new ItemDisplay[]{right, left}) {
                if (on && from.test(o)) o.hideEntity(CrossfightPlugin.get(), d);
                else o.showEntity(CrossfightPlugin.get(), d);
            }
        }
    }

    /**
     * Les ailes suivent ce point (les pieds d'un pantin qui joue une course a la place de son corps, tourne comme lui)
     * au lieu de son vrai corps, tirees en arriere par la vitesse ; null : elles reviennent sur elle.
     */
    public void pin(Location feet) { pinned = feet == null ? null : feet.clone(); }
    private Location pinned;

    /** Deployees en grand pendant {@code ticks} (l'ultime). */
    public void spread(int ticks) { spreadUntil = System.currentTimeMillis() + ticks * 50L; }

    // ------------------------------------------------------------------ dessin

    private LivingEntity body() { return MannequinPlayer.real((LivingEntity) p); }

    private ItemStack item() {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey(Sounds.NS, blood ? "yuki_aile_sang" : "yuki_aile"));
        it.setItemMeta(meta);
        return it;
    }

    private ItemDisplay spawn(Location at) {
        return at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(item());
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(2);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0, 0, 0), new Quaternionf()));
        });
    }

    /**
     * Des points pris sur les ailes elles-memes, la ou elles sont a cet instant (meme ancrage, meme battement et meme
     * balayage que les images affichees) : la premiere moitie sur l'aile droite, la seconde sur la gauche. L'aile est
     * une bande en biais dans son image, de la racine (en bas a gauche) a la pointe (en haut a droite), plus fine au bout.
     */
    public java.util.List<Location> surface(int perWing) {
        java.util.List<Location> out = new java.util.ArrayList<>();
        Location at = lastAt != null ? lastAt : anchor(body());
        double rad = Math.toRadians(at.getYaw());
        double gx = Math.cos(rad), gz = Math.sin(rad), fx = -Math.sin(rad), fz = Math.cos(rad);   // sa gauche, son avant
        java.util.Random rnd = java.util.concurrent.ThreadLocalRandom.current();
        for (boolean isRight : new boolean[]{true, false}) {
            Transformation tr = transformation(isRight, (float) sweep, (float) roll);
            for (int k = 0; k < perWing; k++) {
                double le = (k + rnd.nextDouble()) / perWing, ecart = (rnd.nextDouble() * 2 - 1) * (0.12 - 0.07 * le);
                // La ligne de l'aile dans l'image (0..1, v vers le bas), et l'ecart en travers d'elle.
                double u = 0.08 + 0.78 * le + ecart * 0.59, v = 0.62 - 0.57 * le + ecart * 0.81;
                Vector3f m = new Vector3f((float) (u - 0.5), (float) (0.5 - v), 0).mul(tr.getScale());
                tr.getLeftRotation().transform(m);
                m.add(tr.getTranslation());
                out.add(at.clone().add(gx * m.x + fx * m.z, m.y, gz * m.x + fz * m.z));
            }
        }
        return out;
    }

    /** Le point du dos ou s'attachent les ailes, tourne comme son corps. */
    private Location anchor(LivingEntity b) {
        Location l = pinned != null ? pinned : b.getLocation();
        float yaw = pinned != null ? pinned.getYaw() : b.getBodyYaw();
        double rad = Math.toRadians(yaw);
        boolean sneak = b instanceof Player pl && pl.isSneaking();
        Location at = l.clone().add(Math.sin(rad) * BACK, sneak ? HEIGHT_SNEAK : HEIGHT, -Math.cos(rad) * BACK);
        at.setYaw(yaw);
        at.setPitch(0);
        return at;
    }

    private void update() {
        LivingEntity b = body();
        Pose pose = b.getPose();
        hiddenByPose = pinned == null && pose != Pose.STANDING && pose != Pose.SNEAKING;
        // La cible : repliees, deployees, en vol (battement vif) ou au repos (battement lent).
        double targetSweep, targetRoll;
        boolean airborne = !b.isOnGround() && Math.abs(b.getVelocity().getY()) > 0.08;
        if (pinned != null) { targetSweep = 58; targetRoll = 22; }
        else if (folded) { targetSweep = 78; targetRoll = -6; }
        else if (System.currentTimeMillis() < spreadUntil) { targetSweep = 6; targetRoll = 6 + 4 * Math.sin(t * 2 * Math.PI / 40); }
        else if (airborne) { targetSweep = 18 + 10 * Math.sin(t * 2 * Math.PI / 12); targetRoll = 16 * Math.sin(t * 2 * Math.PI / 12); }
        else {
            // Au repos elles battent lentement (un battement en une seconde et demie) : les pointes montent haut en se
            // resserrant, puis redescendent en s'ouvrant.
            double beat = Math.sin(t * 2 * Math.PI / 30);
            targetSweep = 34 - 8 * beat;
            targetRoll = 9 + 14 * beat;
        }
        sweep += (targetSweep - sweep) * 0.35;
        roll += (targetRoll - roll) * 0.5;
        Location at = anchor(b);
        if (lastAt == null || !lastAt.getWorld().equals(at.getWorld()) || lastAt.distanceSquared(at) > 1e-4 || Math.abs(lastAt.getYaw() - at.getYaw()) > 0.3f) {
            right.teleport(at);
            left.teleport(at);
            lastAt = at;
        }
        float s = (float) sweep, r = (float) roll;
        if (Math.abs(s - lastSweep) > 0.2f || Math.abs(r - lastRoll) > 0.2f || hiddenByPose != lastHidden) {
            for (boolean isRight : new boolean[]{true, false}) {
                ItemDisplay d = isRight ? right : left;
                d.setInterpolationDelay(0);
                d.setTransformation(hiddenByPose ? new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0, 0, 0), new Quaternionf())
                        : transformation(isRight, s, r));
            }
            lastSweep = s;
            lastRoll = r;
            lastHidden = hiddenByPose;
        }
    }

    /**
     * Une aile dans le repere du corps (+z devant, +x a sa gauche, +y en haut) : l'image (racine a gauche) mise a la
     * taille, retournee en miroir pour l'aile droite, penchee en arriere, battue autour de l'axe du corps et balayee
     * vers l'arriere ; puis decalee pour que sa racine tombe entre les omoplates.
     */
    private static Transformation transformation(boolean isRight, float sweepDeg, float rollDeg) {
        float side = isRight ? -1 : 1;
        Vector3f scale = new Vector3f(SIZE * side, SIZE, SIZE);
        Quaternionf rot = new Quaternionf()
                .rotateY((float) Math.toRadians(side * sweepDeg))
                .rotateZ((float) Math.toRadians(side * rollDeg))
                .rotateX((float) Math.toRadians(-TILT));
        // La racine de l'image, dans le modele (une image d'objet va de -0,5 a 0,5, y vers le haut).
        Vector3f root = new Vector3f(ROOT_U - 0.5f, 0.5f - ROOT_V, 0).mul(scale);
        rot.transform(root);
        Vector3f translation = new Vector3f((float) (side * ROOT_GAP), 0, 0).sub(root);
        // Un objet affiche est tourne d'un demi-tour sur lui-meme avant d'etre transforme : on l'annule d'abord.
        return new Transformation(translation, rot, scale, new Quaternionf().rotationY((float) Math.PI));
    }
}
