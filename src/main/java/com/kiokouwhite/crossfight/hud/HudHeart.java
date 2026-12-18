package com.kiokouwhite.crossfight.hud;

/**
 * La vie basse : a un quart de la vie maximale et moins, le coeur du joueur bat (le battement du Warden de Minecraft,
 * pour lui seul) et la vie du custom HUD 2 blanchit sur ses deux temps (« boum-boum »). Le coeur accelere quand la vie
 * baisse : un coup tous les 17 ticks au quart, tous les 11 a un vingtieme et moins. Un par joueur, avance a chaque tick.
 */
public final class HudHeart {

    /** La vie basse : cette part de la vie maximale, et moins. */
    public static final double LOW = 0.25;
    private static final int SLOW = 17, FAST = 11;

    /** Le prochain coup (-1 : le coeur ne bat pas, le premier coup tombe des que la vie est basse), le dernier. */
    private long next = -1, beat = Long.MIN_VALUE / 2;
    private boolean low;

    /** Le temps entre deux coups, en ticks, pour cette part de la vie maximale. */
    public static int period(double part) {
        double t = (part - 0.05) / (LOW - 0.05);
        return (int) Math.round(FAST + (SLOW - FAST) * Math.max(0, Math.min(1, t)));
    }

    /**
     * La vie blanchit 1 et 2 ticks apres le coup, puis 4 et 5 : le battement du Warden frappe a 50 ms de son debut, puis
     * une seconde fois a 170 ms.
     */
    public static boolean whiteAfter(long sinceBeat) {
        return sinceBeat == 1 || sinceBeat == 2 || sinceBeat == 4 || sinceBeat == 5;
    }

    /** La vie basse ou non (vivant, vie > 0, et au plus un quart de la vie maximale). */
    public static boolean low(double health, double maxHealth) {
        return health > 0 && health <= LOW * Math.max(1, maxHealth);
    }

    /** Avance au tick now : rend vrai si le coeur bat a ce tick (l'appelant joue le son). */
    public boolean step(boolean low, double part, long now) {
        this.low = low;
        if (!low) { next = -1; return false; }
        if (next >= 0 && now < next && now >= beat) return false;
        beat = now;
        next = now + period(part);
        return true;
    }

    /** La vie est chauffee a blanc a ce tick (apres {@link #step}). */
    public boolean white(long now) {
        return low && whiteAfter(now - beat);
    }
}
