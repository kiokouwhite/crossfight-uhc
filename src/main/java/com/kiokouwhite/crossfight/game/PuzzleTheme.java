package com.kiokouwhite.crossfight.game;

import org.bukkit.Color;
import org.bukkit.Material;

import java.util.Map;

/**
 * L'habillage des enigmes d'un Echo. La quete d'un Echo est partout la meme (trois enigmes tirees au hasard), mais
 * chaque lieu dessine ses tableaux a l'allure de son jeu : ses couleurs, et avec le pack ses images (la police
 * "enigme_<lieu>", dessinee par tools/build_enigmes_themes.py : fenetres, cases, cadres, curseur, orbes, bandeaux).
 * Sans le pack, les tableaux sont des rectangles aux couleurs du lieu.
 */
final class PuzzleTheme {

    /** Le lieu, et la police de ses images ("enigme_" + id). */
    final String id;
    /** Sans le pack : le fond de la fenetre, son liseré, les zones ou l'on pose les choses. */
    final Color window, frame, plate;
    /** Les cases : vide, visee, pleine (doree), annulee, la piece qu'on tient, une tuile sombre. */
    final Color empty, pointed, gold, faded, carried, dark;
    /** Le courant (ce qui est actif), la source, ce qui est reussi, ce qui est rate ou eteint, un fil au repos. */
    final Color accent, accent2, good, bad, wire;
    /** Les couleurs des textes (MiniMessage, "#rrggbb") : titre, texte, discret, touche, avertissement, rate, reussi. */
    final String title, text, muted, key, warn, red, green;
    /** Les textes sont-ils ombres (sur un fond sombre) ? */
    final boolean shadow;
    /** Les piliers de la quete : eteints, puis rallumes, et leur lueur. */
    final Material pillar, lit;
    final Color glow, litGlow;

    private PuzzleTheme(String id, int window, int frame, int plate, int empty, int pointed, int gold, int faded, int carried, int dark,
                        int accent, int accent2, int good, int bad, int wire, String title, String text, String muted, String key, String warn,
                        String red, String green, boolean shadow, Material pillar, int glow, Material lit, int litGlow) {
        this.id = id;
        this.window = Color.fromARGB(0xF0000000 | window);
        this.frame = rgb(frame);
        this.plate = rgb(plate);
        this.empty = rgb(empty);
        this.pointed = rgb(pointed);
        this.gold = rgb(gold);
        this.faded = rgb(faded);
        this.carried = rgb(carried);
        this.dark = rgb(dark);
        this.accent = rgb(accent);
        this.accent2 = rgb(accent2);
        this.good = rgb(good);
        this.bad = rgb(bad);
        this.wire = rgb(wire);
        this.title = title;
        this.text = text;
        this.muted = muted;
        this.key = key;
        this.warn = warn;
        this.red = red;
        this.green = green;
        this.shadow = shadow;
        this.pillar = pillar;
        this.glow = rgb(glow);
        this.lit = lit;
        this.litGlow = rgb(litGlow);
    }

    private static Color rgb(int c) { return Color.fromARGB(0xFF000000 | c); }

    /** Les couleurs d'un texte d'enigme, a la place de celles du jeu. */
    String ink(String mini) {
        return mini.replace("<aqua>", "<" + title + ">").replace("<white>", "<" + text + ">").replace("<gray>", "<" + muted + ">")
                .replace("<yellow>", "<" + key + ">").replace("<gold>", "<" + warn + ">").replace("<red>", "<" + red + ">").replace("<green>", "<" + green + ">");
    }

    /** Les habillages, par lieu. */
    private static final Map<String, PuzzleTheme> THEMES = Map.of(
            // Central Town (Hyper Light Drifter) : nuit indigo, magenta et cyan au neon
            "central_town", new PuzzleTheme("central_town", 0x1B1430, 0x27E0D8, 0x2A2148,
                    0x33285A, 0x5A4A9A, 0xFF4F8B, 0x6B3A5A, 0xFF9AD0, 0x241C40,
                    0x27E0D8, 0xFF4F8B, 0x7DFFB0, 0x8A2A55, 0x6C62A8,
                    "#27e0d8", "#f3e9dc", "#9b8fc4", "#ff7ab0", "#ffd36e", "#ff5a7a", "#7dffb0", true,
                    Material.CRYING_OBSIDIAN, 0xFF4F8B, Material.PEARLESCENT_FROGLIGHT, 0x27E0D8),
            // Pearl (Valorant) : ardoise bleu nuit, blanc casse, rouge vif et turquoise
            "pearl", new PuzzleTheme("pearl", 0x0F1923, 0xECE8E1, 0x1B2733,
                    0x22303D, 0x3D5163, 0xFF4655, 0x6B3A40, 0xFF8A94, 0x17222C,
                    0xFF4655, 0x49D8C8, 0x4DE3B0, 0x7A2A33, 0x5D6F80,
                    "#ff4655", "#ece8e1", "#8b98a5", "#49d8c8", "#f5c86b", "#ff4655", "#4de3b0", true,
                    Material.POLISHED_DEEPSLATE, 0xFF4655, Material.SEA_LANTERN, 0x49D8C8),
            // Beacon (RWBY) : noir, rouge rose, blanc et or
            "beacon", new PuzzleTheme("beacon", 0x121012, 0xB3122E, 0x1E1A1D,
                    0x2A2328, 0x4A3A44, 0xE8C547, 0x5A2A30, 0xFF6B7D, 0x1A1518,
                    0xE0263F, 0xF2F2F2, 0xE8C547, 0x5C1622, 0x6A5A64,
                    "#e0263f", "#f2f2f2", "#a8999f", "#e8c547", "#e8c547", "#ff4d5e", "#9fd36b", true,
                    Material.POLISHED_BLACKSTONE_BRICKS, 0xE0263F, Material.SHROOMLIGHT, 0xE8C547),
            // Forest of Hope (Pikmin) : creme, vert feuille, fleurs rouges, jaunes et bleues
            "forest_of_hope", new PuzzleTheme("forest_of_hope", 0xF4EFD8, 0x4F8A32, 0xE3DCB8,
                    0xCFE3A8, 0xF6F9E6, 0xF2B632, 0xA3A07A, 0xFF8A3D, 0x6B8F4A,
                    0xE8452C, 0x2F7FD8, 0xF2C84B, 0x8C6A45, 0x8FB36A,
                    "#2f6b1f", "#3b2f1e", "#6f6450", "#c2561b", "#b8860b", "#b8321f", "#2f7f2f", false,
                    Material.MOSSY_COBBLESTONE, 0x7BC043, Material.OCHRE_FROGLIGHT, 0xF2C84B),
            // Laputa (le chateau dans le ciel) : ciel pale, pierre usee, mousse et cristal bleu
            "laputa", new PuzzleTheme("laputa", 0xCFE6F2, 0x8E897A, 0xB9D6E6,
                    0xA9C3CF, 0xE8F6FF, 0x4FD7FF, 0x8AA0A8, 0x9BE9FF, 0x6D8794,
                    0x2EC5FF, 0x5D7D3A, 0x4FD7FF, 0x7A6F60, 0x8A9AA5,
                    "#1f6f8b", "#1f3340", "#5a6b75", "#b0761e", "#b0761e", "#b03a2e", "#2b8a5a", false,
                    Material.MOSSY_STONE_BRICKS, 0x8FD8FF, Material.SEA_LANTERN, 0x4FD7FF),
            // Mondstadt (Genshin Impact) : murs blancs, toits bleu ardoise, filets d'or, et le vent vert d'eau
            "mondstadt", new PuzzleTheme("mondstadt", 0xF4F0E4, 0x3E6A8A, 0xE6DFC9,
                    0xD6CFBB, 0xF7F3E8, 0xD9B45A, 0xA39C8A, 0x8FE3CC, 0x5D6F80,
                    0x3FC4A0, 0x3E6A8A, 0x4FC9A8, 0x8A6A55, 0x9AA6AE,
                    "#2e6f8e", "#2b3548", "#6b7380", "#2e8f78", "#a8741a", "#b03a2e", "#2b8a5a", false,
                    Material.CHISELED_STONE_BRICKS, 0x7FD8C0, Material.VERDANT_FROGLIGHT, 0x4FC9A8),
            // Chromapolis : asphalte de nuit, encre orange fluo, violette et vert citron
            "chromapolis", new PuzzleTheme("chromapolis", 0x1E1A2A, 0xFF7A1A, 0x2A2438,
                    0x352E46, 0x5B4E78, 0xC6F23A, 0x5A3A4A, 0xFFB066, 0x241F31,
                    0xFF7A1A, 0x8A3CF0, 0xC6F23A, 0x6A2A3A, 0x5E5570,
                    "#ff8a2a", "#f4f1ea", "#9d93b3", "#c6f23a", "#ffd23a", "#ff4d6a", "#c6f23a", true,
                    Material.BLACK_CONCRETE, 0xFF7A1A, Material.PEARLESCENT_FROGLIGHT, 0xC6F23A),
            // Le Village Cocorico (Zelda) : charpente de bois brun, crepi creme, tuiles rouge brique, lanternes
            "cocorico", new PuzzleTheme("cocorico", 0xF2E6CC, 0x8A5A34, 0xEADBB8,
                    0xDCCBA6, 0xF8F0DE, 0xE09A3A, 0xA8977E, 0xF0B070, 0x6B4A30,
                    0xC8502E, 0x2E6E8E, 0x5E9A3A, 0x8A3A2A, 0xA8987E,
                    "#9a3a1e", "#3a2a1e", "#7a6a58", "#b0601e", "#a8741a", "#b03a2e", "#3f7f2a", false,
                    Material.STRIPPED_SPRUCE_LOG, 0xE07A3A, Material.SHROOMLIGHT, 0xFFC860),
            // Le Pueblo (Resident Evil 4) : planches clouees, bois sombre, fer rouille, flamme de lanterne et rouge sang
            "pueblo", new PuzzleTheme("pueblo", 0x1C1712, 0x6B4A2E, 0x2A221A,
                    0x352B21, 0x5A4A38, 0xC8A24A, 0x4A3A30, 0xE0B070, 0x241D16,
                    0xE0A040, 0xB02A1E, 0x8FB04A, 0x6A2018, 0x5A4E40,
                    "#e0a040", "#eadfc8", "#9a8b74", "#d8b25a", "#e0a040", "#d8402e", "#9fc25a", true,
                    Material.DARK_OAK_LOG, 0xB02A1E, Material.SHROOMLIGHT, 0xE0A040));

    /** L'habillage des enigmes de ce lieu, ou null (les tableaux ordinaires). */
    static PuzzleTheme of(String place) {
        return place == null ? null : THEMES.get(place);
    }

    /** Les lieux qui ont un habillage. */
    static java.util.Set<String> places() { return THEMES.keySet(); }
}
