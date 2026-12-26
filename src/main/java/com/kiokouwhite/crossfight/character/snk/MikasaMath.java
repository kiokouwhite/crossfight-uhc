package com.kiokouwhite.crossfight.character.snk;

/**
 * Les paliers de Mikasa, sans rien de Bukkit : ce que ses compteurs (coups, coeurs encaisses, Plaies) lui donnent.
 */
public final class MikasaMath {

    private MikasaMath() {}

    /** Mille Entailles : un palier de Force tous les 10 coups portes au meme adversaire, jusqu'a 30. */
    public static final int HITS_PER_TIER = 10, MAX_HITS = 30;
    /** Plaies Sans Fin : au plus 10 Plaies par adversaire. */
    public static final int MAX_PLAIES = 10;

    public static int forceTier(double hits) {
        return (int) Math.max(0, Math.min(3, Math.floor(hits / HITS_PER_TIER)));
    }

    /** Dix Mille Lames : la vitesse de frappe en plus selon le palier de Mille Entailles contre l'adversaire. */
    public static double lamesBonus(int forceTier) {
        return switch (Math.max(0, Math.min(3, forceTier))) { case 1 -> 0.25; case 2 -> 0.45; case 3 -> 0.70; default -> 0.10; };
    }

    /** Serment de l'Echarpe Rouge : le niveau de Resistance selon les coeurs encaisses (5, 10, 20, 30). */
    public static int resistanceLevel(double hearts) {
        return hearts >= 30 ? 4 : hearts >= 20 ? 3 : hearts >= 10 ? 2 : hearts >= 5 ? 1 : 0;
    }

    /** Les coeurs qu'il faut pour le niveau de Resistance suivant (0 : elle est au maximum). */
    public static int nextResistanceAt(double hearts) {
        return hearts >= 30 ? 0 : hearts >= 20 ? 30 : hearts >= 10 ? 20 : hearts >= 5 ? 10 : 5;
    }

    /** Offrande du Coeur : la Speed donnee au porteur pour 2, 4, 6 ou 8 coeurs sacrifies. */
    public static int offrandeSpeed(int hearts) { return hearts >= 8 ? 3 : hearts >= 6 ? 2 : 1; }

    /** Offrande du Coeur : la Force donnee au porteur. */
    public static int offrandeForce(int hearts) { return hearts >= 8 ? 2 : hearts >= 4 ? 1 : 0; }

    /** Plaies Sans Fin : le palier de Brittleness de la cible (2, 4 et 6 Plaies). */
    public static int plaieBrittleness(int plaies) { return plaies >= 6 ? 3 : plaies >= 4 ? 2 : plaies >= 2 ? 1 : 0; }

    /** Plaies Sans Fin : le niveau de Lenteur de la cible (4 et 6 Plaies). */
    public static int plaieSlowness(int plaies) { return plaies >= 6 ? 2 : plaies >= 4 ? 1 : 0; }

    /** Plaies Sans Fin : Faiblesse I a partir de 8 Plaies. */
    public static boolean plaieWeakness(int plaies) { return plaies >= 8; }

    /** Plaies Sans Fin : a 10 Plaies, les pommes dorees ne regenerent plus la cible. */
    public static boolean plaieNoApple(int plaies) { return plaies >= MAX_PLAIES; }

    /** Dernier Serment : la vitesse de frappe en plus contre un adversaire, selon ses Plaies. */
    public static double sermentBonus(int plaies) {
        return plaies >= 10 ? 0.70 : plaies >= 8 ? 0.55 : plaies >= 6 ? 0.45 : plaies >= 4 ? 0.30 : plaies >= 2 ? 0.20 : 0.10;
    }

    /** Dernier Serment : le niveau de Resistance contre un adversaire, selon ses Plaies. */
    public static int sermentResistance(int plaies) {
        return plaies >= 10 ? 3 : plaies >= 6 ? 2 : plaies >= 2 ? 1 : 0;
    }

    /**
     * Dans les combats sans temps de recharge (1.7, 1.8, bedrock), frapper plus vite veut dire laisser moins
     * d'invulnerabilite a la victime : les ticks de "noDamageTicks" a lui laisser apres un coup (20 sans bonus, elle
     * redevient vulnerable a 10).
     */
    public static int legacyNoDamageTicks(double bonus) {
        return 10 + (int) Math.round(10.0 / (1.0 + Math.max(0, bonus)));
    }
}
