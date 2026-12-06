package com.kiokouwhite.crossfight.game;

/**
 * Une jauge des objets d'Anna (game/EchoItems.java) : les coups que le bouclier encaisse encore, ou le temps de vol qui
 * reste aux elytres (en ticks). Elle se vide a l'usage et se remplit au repos, d'un gain a chaque periode de repos.
 * Chaque usage remet le compte du repos a zero : le premier gain vient une periode entiere apres le dernier usage (le
 * dernier coup arrete, la fin du vol), puis un a chaque periode. Le bouclier encaisse donc tous ses coups d'affilee
 * dans un combat, sans en regagner entre deux. Les chiffres du jeu sont ici (10 coups, 10 secondes, 2 de plus par
 * niveau d'arme, un gain toutes les 5 secondes). Sans Bukkit : elle se teste (EchoGaugeTest).
 */
public final class EchoGauge {

    /** Les coups que le bouclier d'Anna encaisse au niveau d'arme 1. */
    public static final int HITS = 10;
    /** Les secondes de vol des elytres d'Anna au niveau d'arme 1. */
    public static final int SECONDS = 10;
    /** Ce que chaque niveau d'arme au-dessus du premier ajoute (coups ou secondes). */
    public static final int STEP = 2;
    /** Un coup (ou une seconde de vol) revient toutes les 5 secondes : 100 ticks. */
    public static final int REGEN_TICKS = 100;

    /** La capacite a ce niveau d'arme : la base au niveau 1, et le pas a chaque niveau au-dessus. */
    public static int capacity(int base, int step, int level) {
        return base + step * Math.max(0, level - 1);
    }

    /** Des ticks aux secondes montrees : une seconde entamee compte (5 ticks restants se montrent 1 s). */
    public static int seconds(int ticks) {
        return ticks <= 0 ? 0 : (ticks + 19) / 20;
    }

    /** La durabilite que montre l'objet pour une jauge de cette capacite : la capacite, plus une. */
    public static int maxDamage(int cap) {
        return Math.max(0, cap) + 1;
    }

    /**
     * L'usure que montre l'objet : ce qui manque a la jauge. Vide, l'usure vaut la durabilite moins une : le jeu tient
     * alors l'objet pour pret a casser, et des elytres ainsi usees ne volent plus.
     */
    public static int damage(int cap, int left) {
        return Math.max(0, Math.min(cap, cap - left));
    }

    private final int period, gain;
    private int cap, value, rest;

    /** Une jauge pleine, de capacite {@code cap}, qui regagne {@code gain} toutes les {@code period} ticks de repos. */
    public EchoGauge(int cap, int period, int gain) {
        this.cap = Math.max(0, cap);
        this.value = this.cap;
        this.period = Math.max(1, period);
        this.gain = Math.max(1, gain);
    }

    public int value() { return value; }

    public int cap() { return cap; }

    public boolean empty() { return value <= 0; }

    /**
     * Une nouvelle capacite (le niveau d'arme a change) : la jauge gagne, ou perd, la difference, sans sortir de
     * [0, capacite]. Vrai si la capacite a change.
     */
    public boolean resize(int newCap) {
        newCap = Math.max(0, newCap);
        if (newCap == cap) return false;
        value = Math.max(0, Math.min(newCap, value + newCap - cap));
        cap = newCap;
        if (value >= cap) rest = 0;
        return true;
    }

    /**
     * Retire {@code n}, sans descendre sous zero ; rend ce qui a vraiment ete retire. Le repos repart alors de zero : le
     * prochain gain vient une periode entiere plus tard.
     */
    public int use(int n) {
        int taken = Math.max(0, Math.min(n, value));
        value -= taken;
        if (taken > 0) rest = 0;
        return taken;
    }

    /** {@code ticks} de repos : un gain a chaque periode pleine, jusqu'a la capacite. Vrai si la valeur a change. */
    public boolean rest(int ticks) {
        if (value >= cap) { rest = 0; return false; }
        int before = value;
        rest += Math.max(0, ticks);
        while (rest >= period && value < cap) {
            rest -= period;
            value = Math.min(cap, value + gain);
        }
        if (value >= cap) rest = 0;
        return value != before;
    }

    /** Les ticks de repos avant le prochain gain ; 0 quand la jauge est pleine. */
    public int untilNext() {
        return value >= cap ? 0 : period - rest;
    }
}
