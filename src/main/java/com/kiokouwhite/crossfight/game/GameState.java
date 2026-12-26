package com.kiokouwhite.crossfight.game;

public enum GameState {
    /** En attente dans le lobby, equipes modifiables. */
    LOBBY,
    /** Licences tirees, les joueurs choisissent leur personnage. */
    SELECTING,
    /** Compte a rebours avant teleportation. */
    STARTING,
    /** La partie est en cours. */
    RUNNING,
    /** La partie est terminee. */
    ENDED,
    /** Mode test : monde plat, personnages a volonte. */
    TEST,
    /** Mode PvP (/cf pvp) : des matchs par manches hors de toute partie (game/PvpMode.java). */
    PVP
}
