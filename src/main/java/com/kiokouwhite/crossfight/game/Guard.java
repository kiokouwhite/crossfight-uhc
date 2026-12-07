package com.kiokouwhite.crossfight.game;

/**
 * Ce qui est garde, et ou : la logique seule, sans le serveur (testee par GuardTest).
 *
 * Les lieux poses (game/Structures.java) se cassent et se completent comme le reste de la map, sauf si la regle
 * lieux-proteges est sur oui ; un lieu dont la pose n'est pas finie reste garde dans tous les cas. Ce qu'ils apportent
 * de precieux (leurs blocs precieux, leur decor garni) ne se ramasse pas.
 *
 * Les elements du jeu que le plugin pose dans les lieux (game/Fixtures.java : Anna, les bornes, les piliers d'enigmes,
 * les pots du marche) tiennent leur place, quel que soit ce reglage : les blocs que touche leur boite, et le bloc sous
 * leurs pieds ({@link Span}).
 */
public final class Guard {

    private Guard() {}

    /**
     * Un lieu pose est garde : la regle lieux-proteges est sur oui, ou sa pose n'est pas finie et va finir ({@code
     * resumes} : elle est en cours, ou elle reprendra ; pas un lieu que la map ne posera plus, dont le monde ne peut plus
     * servir ou dont la fiche a ete retiree).
     */
    public static boolean shields(boolean rule, boolean finished, boolean resumes) {
        return rule || (!finished && resumes);
    }

    /**
     * Les blocs precieux : ce qu'un lieu en apporte ne se ramasse pas (il ne lache rien, ni casse, ni dans une
     * explosion), comme ses coffres arrivent vides. La netherite et ses debris, les blocs de diamant, d'emeraude, d'or et
     * de fer (bruts compris), le coeur lourd (la masse), les balises, les enclumes, les tables d'enchantement et les
     * boites de Shulker. Pas les minerais : la map en a deja, et plus qu'ailleurs (regle minerais).
     */
    private static final java.util.Set<String> PRECIOUS = java.util.Set.of("NETHERITE_BLOCK", "ANCIENT_DEBRIS", "DIAMOND_BLOCK",
            "EMERALD_BLOCK", "GOLD_BLOCK", "RAW_GOLD_BLOCK", "IRON_BLOCK", "RAW_IRON_BLOCK", "HEAVY_CORE", "BEACON", "ANVIL", "CHIPPED_ANVIL",
            "DAMAGED_ANVIL", "ENCHANTING_TABLE");

    /** Vrai pour un bloc precieux (le nom de sa matiere : NETHERITE_BLOCK...). */
    public static boolean precious(String material) {
        return PRECIOUS.contains(material) || material.endsWith("SHULKER_BOX");
    }

    /**
     * Ce qu'une boite doit mordre sur un bloc pour le tenir : un element d'un bloc de large, debout au milieu de sa case
     * (Anna, une borne de 1,4 bloc, un pilier de 1,1), ne deborde pas sur les cases voisines.
     */
    static final double BITE = 0.25;

    /** Les blocs tenus par un element, bornes comprises : de (x0, y0, z0) a (x1, y1, z1). */
    public record Span(int x0, int y0, int z0, int x1, int y1, int z1) {

        /**
         * Les blocs que touche une boite (ses deux coins), et, avec {@code ground}, la couche juste dessous : ce sur quoi
         * l'element se tient. Une boite sans epaisseur (un affichage) tient le bloc ou elle se trouve.
         */
        public static Span of(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, boolean ground) {
            int x0 = low(minX), y0 = low(minY), z0 = low(minZ);
            int x1 = Math.max(x0, high(maxX)), y1 = Math.max(y0, high(maxY)), z1 = Math.max(z0, high(maxZ));
            return new Span(x0, ground ? y0 - 1 : y0, z0, x1, y1, z1);
        }

        private static int low(double v) { return (int) Math.floor(v + BITE); }

        private static int high(double v) { return (int) Math.ceil(v - BITE) - 1; }

        public boolean holds(int x, int y, int z) {
            return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
        }

        /** Vrai pour un bloc de la couche juste sous la boite (ce sur quoi l'element se tient). */
        public boolean under(int x, int y, int z) {
            return x >= x0 && x <= x1 && y == y0 - 1 && z >= z0 && z <= z1;
        }
    }

    /**
     * Les cases qu'un piston touche en deplacant le bloc (x, y, z) dans la direction (dx, dy, dz) : la sienne, celle ou il
     * arrive, et celle d'ou il vient quand le piston le tire (le sens d'un piston qui se retracte n'est pas le meme
     * d'une version a l'autre : on prend les deux).
     */
    public static int[][] pistonCells(int x, int y, int z, int dx, int dy, int dz) {
        return new int[][]{{x, y, z}, {x + dx, y + dy, z + dz}, {x - dx, y - dy, z - dz}};
    }

    /** Le feu de camp pres d'Anna (Lige-Feu) : la ou la quete le cherche, a cinq blocs d'elle et deux de haut au plus. */
    public static boolean nearGuide(int gx, int gy, int gz, int x, int y, int z) {
        return Math.abs(x - gx) <= 5 && Math.abs(z - gz) <= 5 && Math.abs(y - gy) <= 2;
    }
}
