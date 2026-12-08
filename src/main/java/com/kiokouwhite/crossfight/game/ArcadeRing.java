package com.kiokouwhite.crossfight.game;

/**
 * Le plan de la salle des mini-jeux (game/Arcade.java), sans rien du serveur : ou se tient chaque poste, et dans quels
 * mondes un joueur garde sa place dans la salle.
 */
public final class ArcadeRing {

    /** Le rayon du cercle des postes, et la demi-largeur de la salle (ses murs sont a +-HALF). */
    public static final int RADIUS = 15, HALF = 20;

    private ArcadeRing() {}

    /**
     * Les cases (x, z) de {@code n} postes en cercle autour de (0, 0) : le premier droit devant l'arrivee (vers +z), les
     * suivants en tournant, a ecarts egaux (arrondis a la case).
     */
    public static int[][] spots(int n, int radius) {
        int[][] out = new int[n][];
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            out[i] = new int[]{(int) Math.round(Math.sin(a) * radius), (int) Math.round(Math.cos(a) * radius)};
        }
        return out;
    }

    /**
     * Vrai si un joueur de la salle y garde sa place en arrivant dans ce monde : la salle elle-meme, ou le monde des
     * salles noires (la forge et la simulation l'y emmenent, puis le ramenent). Partout ailleurs, il en est sorti.
     */
    public static boolean keeps(String world, String arcade, String rooms) {
        return world != null && (world.equals(arcade) || world.equals(rooms));
    }
}
