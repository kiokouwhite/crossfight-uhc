package com.kiokouwhite.crossfight.hud;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Les braises de la jauge de vie des custom HUD : la vie perdue brule depuis son bout (blanc, jaune, orange, braise qui
 * rougeoie, puis cendre qui s'efface) en crachant des etincelles ; la vie regagnee se rallume depuis le bout de la vie
 * restante (une lueur court devant, la tranche s'embrase, chauffe a blanc, puis reprend la couleur de la vie) en
 * etincelles dorees.
 *
 * La jauge est coupee en tranches d'un pixel d'interface le long de son trace (tools/build_hud.py, Sortie.braises) ;
 * chaque tranche a une image par etat. Un joueur a son propre etat, avance d'un tick a chaque tick du serveur
 * ({@link #step}) : le hasard (le scintillement des braises, les etincelles) n'y entre qu'a ce moment, la composition
 * du texte (HudCompose) ne fait que le lire. Du Java pur : HudCompose.main s'en sert pour l'apercu anime.
 */
public final class HudEmbers {

    /** Ce que montre une tranche : pleine (le tube de la vie), vide (le canal), ou l'un des etats ci-dessous. */
    public static final int FULL = -2, EMPTY = -1;
    public static final int WHITE = 0, YELLOW = 1, ORANGE = 2, EMBER = 3, DARK = 4, FLAME = 5, ASH = 6, ASH_FADING = 7,
            ASH_FADED = 8, GLOW = 9, BRIGHT = 10, BACK = 11, BACK_LOW = 12, PLAIN = 13, PLAIN_LOW = 14;
    /** Le nom de chacun de ces etats dans la table (BRAISES dans tools/build_hud.py). */
    static final String[] NAMES = {"blanc", "jaune", "orange", "braise", "sombre", "flamme", "cendre", "cendre1", "cendre2",
            "lueur", "vive", "retour", "retour_bas", "plein", "plein_bas"};

    /** La vie perdue brule en 14 ticks, depuis son bout ; la vie regagnee se rallume en 4 a 14 ticks. */
    private static final double BURN = 14, KINDLE_MIN = 4, KINDLE_MAX = 14;
    /** Plus de 2 secondes sans dessin (HUD cache, mort) : on repart de l'etat du moment, sans animation. */
    private static final int GAP = 40;
    /** L'absorption glisse en place en 7 ticks (la part du chemin faite a chaque tick). */
    private static final double[] SLIDE = {0.12, 0.3, 0.5, 0.68, 0.82, 0.93, 1};
    /** Le reflet des crans dores : tous les 50 ticks, il les parcourt en 11 ticks. */
    private static final int SHINE_EVERY = 50, SHINE_SWEEP = 11;
    private static final byte NONE = 0, BURNING = 1, KINDLING = 2;

    /** Un changement de la vie : les tranches qui brulent (ou se rallument) ensemble. */
    private static final class Zone {
        final boolean loss;
        final long t0;
        final double d;
        /** Le regain : le tick ou sa derniere tranche s'allume, et cette tranche ; done une fois sa gerbe partie. */
        double end;
        int last = -1;
        boolean done;

        Zone(boolean loss, long t0, double d) { this.loss = loss; this.t0 = t0; this.d = d; this.end = t0; }
    }

    /** Une etincelle : sa position (pixels d'interface depuis le milieu du bas de l'ecran, y vers le haut). */
    private static final class Spark {
        double x, y, vx, vy, g, drag;
        int life, age;
        boolean golden;
    }

    private final SplittableRandom random;
    private HudLayout.Hud hud;
    private HudLayout.Bar bar;
    /** Pour chaque etat, sa colonne dans la table ; null : la table n'a pas de braises (le HUD se dessine sans). */
    private int[] column;
    private double max, health;
    /** La jauge partage sa longueur avec l'absorption (custom HUD 2) : total, la vie maximale plus l'absorption montree. */
    private boolean shares;
    private double total, shown, absFrom, absTo;
    private long absAt, shineAt;
    private long now;
    private int fill, prefix;
    private byte[] kind = new byte[0];
    private double[] start = new double[0];
    private Zone[] owner = new Zone[0];
    private int[] look = new int[0];
    private final List<Zone> zones = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    /** Les etincelles a dessiner ce tick : x, avance, caractere. */
    private int[] sparkGlyphs = new int[0];
    private int sparkCount;

    public HudEmbers() { this(new SplittableRandom()); }

    /** Pour l'apercu : le meme hasard a chaque essai. */
    public HudEmbers(long seed) { this(new SplittableRandom(seed)); }

    private HudEmbers(SplittableRandom random) { this.random = random; }

    // ---- ce que lit HudCompose ----

    /** Vrai si les braises sont a dessiner sur ce HUD. */
    boolean drawing(HudLayout.Hud hud) { return hud == this.hud && column != null; }

    /** La vie pleine d'un seul tenant depuis le debut de la jauge, en tranches : la ou s'arrete le remplissage. */
    int prefix() { return prefix; }

    /** Ce que montre la tranche k : FULL, EMPTY ou un etat. */
    int look(int k) { return k >= 0 && k < look.length ? look[k] : EMPTY; }

    /** L'absorption montree (elle glisse vers celle du joueur) ; 0 sur une jauge qui ne la partage pas. */
    double absorption() { return shown; }

    /** Le reflet des crans dores : ou il en est de son passage (0 a 1), ou -1 entre deux passages. */
    double shine() {
        if (shown <= 0 || shown != absTo || now < shineAt) return -1;
        long c = (now - shineAt) % SHINE_EVERY;
        return c < SHINE_SWEEP ? c / (double) (SHINE_SWEEP - 1) : -1;
    }

    /** Le caractere de la tranche k dans cet etat ; -1 si elle n'en a pas. */
    int code(int k, int state) {
        HudLayout.Slice s = k >= 0 && k < bar.slices.length ? bar.slices[k] : null;
        return s == null ? -1 : s.code() + column[state];
    }

    int sparkCount() { return sparkCount; }

    /** L'etincelle i a dessiner : x, avance, caractere. */
    int sparkGlyph(int i, int field) { return sparkGlyphs[3 * i + field]; }

    // ---- un tick ----

    /** Avance d'un tick : hud, le custom HUD a l'ecran ; now, le tick du serveur (un de plus a chaque appel). */
    public void step(HudLayout.Hud hud, double health, double maxHealth, long now) {
        step(hud, health, maxHealth, 0, now);
    }

    /**
     * Le meme, avec l'absorption du joueur : sur une jauge qui la partage (custom HUD 2, series « a_vie »), ses crans
     * dores viennent a la suite de ceux de la vie, la jauge garde sa longueur et les crans se resserrent. L'absorption
     * montree y glisse en 7 ticks ; pendant ce temps les tranches qui brulent ou se rallument suivent la vie qu'elles
     * montrent.
     */
    public void step(HudLayout.Hud hud, double health, double maxHealth, double absorption, long now) {
        HudLayout.Bar bar = hud == null ? null : hud.bars.get("vie");
        if (bar == null) { this.hud = null; return; }
        double max = Math.max(1, maxHealth);
        boolean fresh = hud != this.hud || bar != this.bar || max != this.max || now - this.now > GAP || now <= this.now;
        double target = bar.series.containsKey("a_vie") ? Math.max(0, absorption) : 0;
        if (fresh) {
            shown = absFrom = absTo = target;
            absAt = now - SLIDE.length;
            shineAt = now;
        } else if (target != absTo) {
            absFrom = shown;
            absTo = target;
            absAt = now;
            if (absFrom <= 0) shineAt = now + SLIDE.length;     // l'or arrive : un premier reflet des qu'il est en place
        }
        long i = now - absAt;
        shown = i >= SLIDE.length ? absTo : absFrom + (absTo - absFrom) * SLIDE[(int) Math.max(0, i)];
        double total = max + shown;
        int f = HudCompose.fill(bar, health / total);
        if (fresh) reset(hud, bar, max, total, f);
        else {
            if (total != this.total) rescale(total);
            if (f != fill) change(f, health);
        }
        this.health = health;
        this.now = now;
        if (column == null) return;
        int n = bar.length;
        for (int k = 0; k < n; k++) {
            look[k] = switch (kind[k]) {
                case BURNING -> burning(k);
                case KINDLING -> kindling(k);
                default -> k < fill ? FULL : EMPTY;
            };
        }
        prefix = 0;
        while (prefix < n && look[prefix] == FULL) prefix++;
        spawn();
        move();
    }

    private void reset(HudLayout.Hud hud, HudLayout.Bar bar, double max, double total, int f) {
        this.hud = hud;
        this.bar = bar;
        this.max = max;
        this.total = total;
        fill = f;
        int n = bar.length;
        kind = new byte[n];
        start = new double[n];
        owner = new Zone[n];
        look = new int[n];
        zones.clear();
        sparks.clear();
        sparkCount = 0;
        column = null;
        if (bar.slices == null || hud.sparks.isEmpty()) return;
        int[] c = new int[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            c[i] = bar.states.indexOf(NAMES[i]);
            if (c[i] < 0) return;
        }
        column = c;
    }

    /**
     * La jauge change d'echelle (l'absorption glisse) : chaque tranche reprend l'etat de celle qui montrait la meme vie,
     * et la vie d'avant est recomptee a la nouvelle echelle (ce n'est ni une perte ni un regain).
     */
    private void rescale(double total) {
        int n = bar.length;
        double k = total / this.total;
        byte[] kind2 = new byte[n];
        double[] start2 = new double[n];
        Zone[] owner2 = new Zone[n];
        for (int j = 0; j < n; j++) {
            int o = (int) Math.floor((j + 0.5) * k);
            if (o < 0 || o >= n) continue;
            kind2[j] = kind[o];
            start2[j] = start[o];
            owner2[j] = owner[o];
        }
        kind = kind2;
        start = start2;
        owner = owner2;
        for (Zone z : zones) if (z.last >= 0) z.last = Math.max(0, Math.min(n - 1, (int) Math.floor((z.last + 0.5) / k)));
        this.total = total;
        fill = HudCompose.fill(bar, health / total);
    }

    /** La vie passe de fill a to tranches. */
    private void change(int to, double newHealth) {
        int from = fill;
        if (to < from) {
            // La perte brule depuis le bout de l'ancienne vie : la tranche k prend feu au bout de 14 x (part a bruler
            // avant elle)^1,25 ticks.
            Zone z = new Zone(true, now, BURN);
            for (int k = to; k < from; k++) {
                if (kind[k] == KINDLING) {
                    double a = now - start[k];
                    if (a < 0) clear(k);                    // pas encore rallumee : elle reste eteinte
                    else set(k, BURNING, now - 3, z);       // en train de se rallumer : elle refroidit depuis l'orange
                } else if (kind[k] == NONE) {
                    set(k, BURNING, now + BURN * Math.pow((from - (k + 0.5)) / (from - to), 1.25), z);
                }
            }
            zones.add(z);
        } else {
            // Le regain se rallume depuis le bout de la vie restante, d'autant plus vite qu'il est petit.
            double d = Math.min(KINDLE_MAX, Math.max(KINDLE_MIN, 3.5 * (newHealth - health) / 2));
            Zone z = new Zone(false, now, d);
            for (int k = from; k < to; k++) {
                if (kind[k] == BURNING && now < start[k]) { clear(k); continue; }    // pas encore brulee : elle reste pleine
                double t = now + d * Math.pow(((k + 0.5) - from) / (to - from), 0.8);
                set(k, KINDLING, t, z);
                z.end = Math.max(z.end, t);
                z.last = k;
            }
            if (z.last < 0) z.done = true;
            zones.add(z);
        }
        fill = to;
    }

    private void set(int k, byte what, double at, Zone z) { kind[k] = what; start[k] = at; owner[k] = z; }

    private void clear(int k) { kind[k] = NONE; owner[k] = null; }

    private int burning(int k) {
        double a = now - start[k];
        if (a < 0) return FULL;
        if (a < 1) return WHITE;
        if (a < 3) return YELLOW;
        if (a < 6) return ORANGE;
        if (a < 11) return random.nextDouble() < 0.15 ? ORANGE : EMBER;
        if (a < 17) return random.nextDouble() < 0.08 ? FLAME : DARK;
        if (a < 25) return a < 17 + 8 / 3.0 ? ASH : a < 17 + 16 / 3.0 ? ASH_FADING : ASH_FADED;     // la cendre s'eteint
        clear(k);
        return EMPTY;
    }

    private int kindling(int k) {
        double a = now - start[k];
        if (a < -2) return EMPTY;
        if (a < 0) return random.nextDouble() < 0.3 ? BRIGHT : GLOW;
        if (a < 1) return EMBER;
        if (a < 2) return ORANGE;
        if (a < 3) return YELLOW;
        if (a < 4) return WHITE;
        if (a < 5) return YELLOW;
        if (a < 6.5) return BACK;
        clear(k);
        return FULL;
    }

    // ---- les etincelles ----

    private void spawn() {
        List<Integer> front = new ArrayList<>(), mine = new ArrayList<>();
        for (Iterator<Zone> it = zones.iterator(); it.hasNext(); ) {
            Zone z = it.next();
            double dt = now - z.t0;
            front.clear();
            mine.clear();
            for (int k = 0; k < owner.length; k++) {
                if (owner[k] != z) continue;
                mine.add(k);
                double a = now - start[k];
                if (z.loss ? a >= 0 && a < 1 : a >= 1 && a < 2) front.add(k);
            }
            if (z.loss) {
                // Le front qui brule crache deux etincelles par tick ; ensuite, les braises en lachent une de temps en temps.
                if (dt <= z.d && !front.isEmpty()) {
                    for (int i = 0; i < 2; i++) spark(front.get(random.nextInt(front.size())), false, 1, 0);
                } else if (dt > z.d && dt < 32 && !mine.isEmpty() && random.nextDouble() < 0.25) {
                    ember(mine.get(random.nextInt(mine.size())));
                }
                if (mine.isEmpty() && dt >= 32) it.remove();
            } else {
                // La tranche qui s'embrase lache des etincelles dorees ; une gerbe au bout, une fois tout rallume.
                if (!front.isEmpty() && random.nextDouble() < 0.8) spark(front.get(random.nextInt(front.size())), true, 0.8, 0);
                if (!z.done && now >= z.end + 3) {
                    z.done = true;
                    // (pas de gerbe si un coup a repris le bout avant qu'il ne soit rallume)
                    if (owner[z.last] == z) for (int i = 0; i < 4; i++) spark(z.last, true, 1, 1);
                }
                if (z.done && mine.isEmpty()) it.remove();
            }
        }
    }

    private Spark at(int k) {
        HudLayout.Slice s = bar.slices[k];
        if (s == null) return null;
        double u = random.nextDouble();
        Spark p = new Spark();
        p.x = s.ax() + (s.bx() - s.ax()) * u + random.nextDouble(-0.25, 0.25);
        p.y = s.ay() + (s.by() - s.ay()) * u + random.nextDouble(-0.25, 0.25);
        sparks.add(p);
        return p;
    }

    private void spark(int k, boolean golden, double strength, double lift) {
        Spark p = at(k);
        if (p == null) return;
        p.y += lift;
        p.vx = random.nextDouble(-0.4, 0.4);
        p.vy = random.nextDouble(0.5, 1.1) * strength;
        p.g = 0.03;
        p.drag = 0.95;
        p.life = random.nextInt(6, 15);
        p.golden = golden;
    }

    private void ember(int k) {
        Spark p = at(k);
        if (p == null) return;
        p.vx = random.nextDouble(-0.2, 0.2);
        p.vy = random.nextDouble(0.3, 0.6);
        p.drag = 0.97;
        p.life = random.nextInt(5, 11);
    }

    /** Fait voler les etincelles d'un tick, et range celles qui restent a dessiner (au demi-pixel pres). */
    private void move() {
        if (sparkGlyphs.length < 3 * sparks.size()) sparkGlyphs = new int[3 * sparks.size() + 24];
        sparkCount = 0;
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark p = it.next();
            if (++p.age > p.life) { it.remove(); continue; }
            p.vx *= p.drag;
            p.vy = p.vy * p.drag - p.g;
            p.x += p.vx;
            p.y += p.vy;
            int color = p.golden ? (p.age % 2 == 0 ? 0 : 1) : (p.age % 2 == 0 ? 1 : 2);
            int alpha = p.age < 0.7 * p.life ? 0 : 1;          // ses derniers ticks : un ton plus bas
            int left = (int) Math.round(2 * (p.x - 0.5)), bottom = (int) Math.round(2 * (p.y - 0.5));
            int x = Math.floorDiv(left, 2), o = left - 2 * x;
            for (HudLayout.Sparks b : hud.sparks) {
                int q = bottom - 2 * b.y0();
                if (q < 0 || q >= 16) continue;
                sparkGlyphs[3 * sparkCount] = x;
                sparkGlyphs[3 * sparkCount + 1] = b.advance();
                sparkGlyphs[3 * sparkCount + 2] = b.code() + 32 * (2 * color + alpha) + 2 * q + o;
                sparkCount++;
                break;
            }
        }
    }
}
