package com.kiokouwhite.crossfight.game;

/**
 * Les comptes des ameliorations d'armure (game/ArmorUpgrades.java), sans rien du serveur : combien un joueur peut encore
 * en fabriquer, et combien dure l'attente entre deux tirs d'Hyrule gagnes.
 */
final class UpgradeRights {

    /** L'attente entre deux tirs gagnes, en secondes. */
    static final int WAIT = 20 * 60;

    private UpgradeRights() { }

    /** Combien d'ameliorations restent a fabriquer : une par partie, plus une par tir gagne, moins celles deja faites. */
    static int left(int credits, int crafted) { return Math.max(0, 1 + credits - crafted); }

    /** Les minutes (arrondies vers le haut) que dure encore une attente, au rythme du lieu (2 : renforce, 1/2 : affaibli). */
    static int minutes(double wait, double rate) { return (int) Math.ceil(wait / rate / 60); }
}
