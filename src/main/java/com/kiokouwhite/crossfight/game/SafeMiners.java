package com.kiokouwhite.crossfight.game;

import java.util.Set;

/**
 * Les chiffres du scenario Safe Miners (game/Scenarios.java), sans rien de Bukkit pour pouvoir les verifier seuls :
 * sous la couche 32 de la map, les degats qui ne viennent pas d'un joueur sont divises par deux.
 */
final class SafeMiners {

    private SafeMiners() { }

    /** La couche : la protection vaut pour qui a les pieds plus bas. */
    static final int LAYER = 32;
    /** Ce qui reste des degats reduits. */
    static final double KEPT = 0.5;
    /** Un joueur frappe par un autre reste en combat ce nombre de ticks (10 s) : rien n'est reduit pour lui d'ici la. */
    static final int COMBAT_TICKS = 200;

    /**
     * Les causes jamais reduites : le vide, les morts decidees (/kill, la bordure de la partie), les degats que le
     * plugin inflige lui-meme, et le poison et le wither, qui peuvent venir d'une capacite.
     */
    private static final Set<String> NEVER = Set.of("VOID", "KILL", "SUICIDE", "WORLD_BORDER", "CUSTOM", "POISON", "WITHER");

    /** Vrai si cette cause de degats (le nom de sa DamageCause) est de celles que le scenario reduit. */
    static boolean reducible(String cause) { return !NEVER.contains(cause); }

    /** Vrai a cette hauteur (celle des pieds). */
    static boolean below(double y) { return y < LAYER; }

    /** Vrai si le dernier coup recu d'un joueur (son tick, ou null) est trop recent pour etre protege. */
    static boolean inCombat(Integer lastHit, int now) { return lastHit != null && now - lastHit < COMBAT_TICKS; }

    /**
     * Ce qui reste des degats (1 : tout). Reduits seulement sur la map, hors des lieux, sous la couche, pour une cause
     * reductible qui ne vient ni d'un joueur ni d'une capacite, et hors combat.
     */
    static double kept(double y, boolean onMap, boolean inPlace, String cause, boolean fromPlayer, boolean ability, Integer lastHit, int now) {
        if (!onMap || inPlace || !below(y) || !reducible(cause) || fromPlayer || ability || inCombat(lastHit, now)) return 1;
        return KEPT;
    }
}
