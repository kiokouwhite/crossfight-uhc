package com.kiokouwhite.crossfight.game;

/** Ou l'on peut faire apparaitre quelqu'un au hasard : jamais hors de la bordure. */
final class Spread {

    private Spread() { }

    /** Le rayon demande, ramene a l'interieur de la bordure (de ce diametre), avec une marge de 10 blocs quand elle tient. */
    static int insideBorder(int radius, double borderSize) {
        int half = (int) Math.min(Integer.MAX_VALUE / 4, borderSize / 2);
        return Math.max(1, Math.min(radius, half > 20 ? half - 10 : half));
    }
}
