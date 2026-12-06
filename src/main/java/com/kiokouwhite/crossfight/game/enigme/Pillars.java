package com.kiokouwhite.crossfight.game.enigme;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les enigmes des piliers d'une quete d'enigmes. Un Echo tire les siennes au hasard dans la reserve, a chaque quete
 * (Puzzles.draw). Un Ancrage peut avoir les siennes, toujours les memes : Central Town a les quatre du Drifter, une par
 * pilier, dans cet ordre (la tablette, le circuit, l'etabli, le puzzle).
 */
public final class Pillars {

    private Pillars() { }

    /** Les lieux dont chaque pilier ouvre toujours la meme enigme : la i-ieme est celle du pilier i. */
    private static final Map<String, List<String>> FIXED = Map.of(
            "central_town", List.of("tablette", "circuit", "etabli", "puzzle"));

    /** Les enigmes fixes des piliers de ce lieu (celle du pilier i est la i-ieme), ou null : il les tire au hasard. */
    public static List<String> fixed(String place) {
        return place == null ? null : FIXED.get(place);
    }

    /** Les lieux qui ont des enigmes fixes. */
    public static Set<String> places() {
        return FIXED.keySet();
    }
}
