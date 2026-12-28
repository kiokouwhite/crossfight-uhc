package com.kiokouwhite.crossfight.character.snk;

/**
 * Les chiffres de Livai : ce que coutent et rendent ses sacrifices, et les paliers du Demembrement.
 * Tout est en coeurs, sauf mention contraire (1 coeur = 2 points de vie).
 */
final class LivaiMath {

    private LivaiMath() {}

    /** Le Flux que donne un coeur sacrifie. */
    static final double FLUX_PER_HEART = 1.0;

    /** Un Choix Sans Regret : les coeurs payes au lancer, ceux rendus par un tir a la tete, et les degats de la lame. */
    static final double CHOIX_COST = 3.0;
    static final double CHOIX_REFUND = 1.5;
    static final double CHOIX_DAMAGE = 3.0;

    /** L'Echo d'Acier : les coeurs qu'il coute par seconde. */
    static final double LAME_DRAIN = 0.5;

    /** Le Flux d'un palier du Demembrement, et le nombre de paliers. */
    static final double TIER_FLUX = 3.0;
    static final int MAX_TIER = 4;
    /** La nuque (dernier palier) : des coeurs de degats bruts. */
    static final double NUQUE_DAMAGE = 4.0;

    /** Il reste toujours un demi-coeur a Livai : ses sacrifices ne le tuent pas. */
    static final double FLOOR = 0.5;
    /** L'ultime lui laisse un coeur, lui donne toujours 9 Flux, et le remet a 10 coeurs a la fin. */
    static final double ULT_LEFT = 1.0;
    static final double ULT_FLUX = 9.0;
    static final double ULT_RESTORE = 10.0;

    /** Le palier du Demembrement qu'atteint ce Flux : 0 (rien) a 4 (la nuque). */
    static int tier(double flux) {
        return (int) Math.max(0, Math.min(MAX_TIER, Math.floor((flux + 1e-9) / TIER_FLUX)));
    }

    /** Le Flux que depense le coup : celui du palier atteint, pas plus ; le reste est garde. */
    static double spent(double flux) { return tier(flux) * TIER_FLUX; }

    /** Les coeurs que l'Echo d'Acier prend cette seconde : un demi-coeur, sans descendre sous un demi-coeur. */
    static double drain(double hearts) {
        return Math.max(0, Math.min(LAME_DRAIN, hearts - FLOOR));
    }

    /** Vrai si l'Echo d'Acier se coupe : il ne reste qu'un demi-coeur. */
    static boolean drained(double hearts) { return hearts <= FLOOR + 1e-9; }

    /** Vrai si le point touche est dans la tete : le quart du haut de la boite de collision. */
    static boolean head(double hitY, double minY, double maxY) {
        return hitY >= maxY - (maxY - minY) * 0.25;
    }

    /** Ce que dit le palier, pour la barre d'action. */
    static String tierLabel(int tier) {
        return switch (tier) {
            case 1 -> "yeux";
            case 2 -> "yeux, bras";
            case 3 -> "yeux, bras, jambes";
            case 4 -> "yeux, bras, jambes, nuque";
            default -> "rien";
        };
    }
}
