package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Sounds;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Le logo d'un lieu, a l'entree d'un joueur (game/Places.java, zones) : il apparait en titre, anime selon le style du
 * lieu (des tirs d'encre, ou un logo qui se monte piece par piece : le feutre, l'erable, la pousse, le carillon, la braise, la floraison, le soleil), reste affiche, puis
 * s'efface. Les images sont dans la police crossfight:logo_&lt;lieu&gt; du pack complet, une par tick a partir de U+E000
 * (tools/build_logo_lieu.py) ; leur calendrier (style, nombre d'images, tenue, fondu, image de chaque son) est lu dans
 * logos.txt, ecrit par le meme outil : rien a garder egal a la main, sauf l'ordre des sons d'un style (ici et dans
 * l'outil). Un lieu sans logo, ou un joueur sans le pack, garde le titre ordinaire.
 */
final class PlaceLogo {

    /** Le calendrier d'un logo : son style, images de la police, ticks de tenue de la derniere, ticks de fondu, image de chaque son. */
    private record Anim(String style, int cols, int rows, int images, int hold, int fade, int[] shots) {
        /** Le rang du son qui se joue a cette image, ou -1. */
        int shot(int frame) {
            for (int i = 0; i < shots.length; i++) if (shots[i] == frame) return i;
            return -1;
        }
    }

    /** Ou etait un joueur la derniere fois qu'on l'a vu dans un lieu, et a quel tick. */
    private record Stay(String place, int tick) { }

    /**
     * Le logo ne rejoue pas pour qui longe la limite : il faut avoir ete vu hors du lieu pendant plus de cinq secondes
     * (la presence est relevee chaque seconde).
     */
    private static final int AWAY_TICKS = 100;
    /** La hauteur du bruit d'encre de chaque tir, a tour de role. */
    private static final float[] PITCHES = {1.0f, 1.3f, 0.85f, 1.15f, 1.45f, 0.95f, 1.25f};
    /** Le feutre : la note de chacune des dix lettres qui se posent, une gamme a cinq notes qui monte. */
    private static final float[] NOTES = {0.5f, 0.561f, 0.63f, 0.749f, 0.841f, 1.0f, 1.122f, 1.26f, 1.498f, 1.682f};
    /**
     * L'erable : la note de chaque lettre qui se pose, en demi-tons au-dessus du fa diese grave d'un bloc musical. Une
     * gamme japonaise a cinq notes (re, mi, fa, la, si bemol) qui monte sur le premier mot, reprend plus bas sur le
     * second et finit sur le re.
     */
    private static final int[] MAPLE_NOTES = {3, 4, 8, 10, 11, 15, 10, 11, 15, 16, 20};
    /**
     * La pousse : la note de chaque lettre qui se pose, en demi-tons au-dessus du fa diese grave d'un bloc musical. Une
     * gamme a cinq notes (sol, la, si, re, mi) qui monte sur FOREST, rebondit sur OF et finit HOPE sur le sol.
     */
    private static final int[] SPROUT_NOTES = {1, 3, 5, 8, 10, 13, 8, 10, 13, 15, 17, 13};
    /**
     * Le carillon : la note de chaque lettre d'or qui tombe dans son moule, en demi-tons au-dessus du fa diese grave d'un
     * bloc musical. Une gamme a cinq notes (fa diese, sol diese, la diese, do diese, re diese) qui monte.
     */
    private static final int[] CHIME_LETTERS = {7, 9, 12, 14, 16, 19};
    /** Le carillon : la cloche de chaque mot de « VILLE DU CHATEAU DE » qui se pose, un accord qui monte. */
    private static final int[] CHIME_WORDS = {0, 4, 7, 12};
    /**
     * La braise : la note de chaque rose qui eclot, en demi-tons au-dessus de la premiere. Une gamme mineure a cinq
     * notes (la, do, re, mi, sol) qui monte.
     */
    private static final int[] EMBER_ROSES = {0, 3, 5, 7, 10};
    /**
     * La floraison : la note de chaque lettre de « Blossoming » qui se pose, en demi-tons au-dessus du fa diese grave
     * d'un bloc musical. Une gamme a cinq notes (sol, la, si, re, mi) qui monte sur deux octaves.
     */
    private static final int[] BLOSSOM_TOP = {1, 3, 5, 8, 10, 13, 15, 17, 20, 22};
    /** La floraison : la note de chaque lettre de « arcadia » qui bondit, sur la meme gamme, qui sautille en montant. */
    private static final int[] BLOSSOM_BOTTOM = {8, 10, 13, 10, 15, 17, 20};
    /**
     * La floraison : la voix de chaque Pikmin qui atterrit, dans l'ordre de FL_PIKMIN dans l'outil (rouge, jaune, bleu,
     * bleu du bas, blanc, violet, glace, rose de gauche, rose de droite, roche) : le blanc le plus aigu, le violet le
     * plus grave.
     */
    private static final float[] BLOSSOM_VOICES = {1.2f, 1.5f, 1.3f, 1.25f, 1.7f, 0.85f, 1.4f, 1.6f, 1.65f, 1.0f};

    private final CrossfightPlugin plugin;
    private final Map<String, Anim> anims = new HashMap<>();
    private final Map<UUID, Stay> stays = new HashMap<>();
    /** Ceux dont le logo est en train de se dessiner. */
    private final Set<UUID> playing = new HashSet<>();

    PlaceLogo(CrossfightPlugin plugin) {
        this.plugin = plugin;
        try (var in = plugin.getResource("logos.txt")) {
            if (in != null) for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] p = line.trim().split("\\s+");
                if (p.length < 7 || p[0].startsWith("#")) continue;
                int[] shots = new int[p.length - 7];
                for (int i = 7; i < p.length; i++) shots[i - 7] = Integer.parseInt(p[i]);
                Anim a = new Anim(p[1], Integer.parseInt(p[2]), Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5]), Integer.parseInt(p[6]), shots);
                if (a.images() > 0) anims.put(p[0], a);
            }
        } catch (Exception ex) { plugin.getLogger().warning("logos.txt illisible : " + ex); }
    }

    /**
     * A appeler chaque fois qu'un joueur est vu dans un lieu. Rend vrai s'il y etait deja il y a peu (moins de
     * AWAY_TICKS) : il n'en est pas vraiment sorti, son logo ne rejoue pas.
     */
    boolean seen(Player p, String place) {
        int now = Bukkit.getCurrentTick();
        Stay before = stays.put(p.getUniqueId(), new Stay(place, now));
        return before != null && before.place().equals(place) && now - before.tick() <= AWAY_TICKS;
    }

    /** Vrai si ce lieu a un logo que ce joueur peut voir (le pack complet le porte, et il l'a charge). */
    boolean has(Player p, String place) {
        return anims.containsKey(place) && Sounds.has("font.logo_" + place) && Sounds.completePack() && Sounds.hasPackLoaded(p);
    }

    /** Joue le logo du lieu a ce joueur, seul a l'ecran (rien dessous). Rien si un logo ou l'Embleme de Feu se joue deja chez lui. */
    void play(Player p, String place) {
        final Anim a = anims.get(place);
        final UUID id = p.getUniqueId();
        // L'animation de l'Embleme de Feu (game/Lootbox.java) ecrit elle aussi le titre a chaque tick : elle passe devant.
        if (a == null || plugin.lootbox().eveilEnCours(p) || !playing.add(id)) return;
        final Key font = Key.key("crossfight", "logo_" + place);
        // Chaque image reste 1,5 s si la suivante tarde : la suivante la remplace de toute facon, sans clignoter.
        final Title.Times step = Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ZERO);
        // La derniere image (le logo entier) : le client la tient puis l'efface lui-meme, par les durees du titre.
        final Title.Times last = Title.Times.times(Duration.ZERO, Duration.ofMillis(50L * a.hold()), Duration.ofMillis(50L * a.fade()));
        new BukkitRunnable() {
            int f = 0;

            @Override public void run() {
                if (!p.isOnline() || p.isDead()) {
                    playing.remove(id);
                    if (p.isOnline()) p.clearTitle();
                    cancel();
                    return;
                }
                // Un son du calendrier, pour lui seul.
                int shot = a.shot(f);
                if (shot >= 0 && a.style().equals("feutre")) {
                    felt(p, shot);
                } else if (shot >= 0 && a.style().equals("erable")) {
                    maple(p, shot, a.shots().length);
                } else if (shot >= 0 && a.style().equals("pousse")) {
                    sprout(p, shot, a.shots().length);
                } else if (shot >= 0 && a.style().equals("carillon")) {
                    chime(p, shot, a.shots().length);
                } else if (shot >= 0 && a.style().equals("braise")) {
                    ember(p, shot);
                } else if (shot >= 0 && a.style().equals("floraison")) {
                    blossom(p, shot, a.shots().length);
                } else if (shot >= 0 && a.style().equals("soleil")) {
                    sun(p, shot);
                } else if (shot >= 0) {
                    // L'encre : un tir frappe, a une hauteur qui change d'un tir a l'autre.
                    float pitch = PITCHES[shot % PITCHES.length];
                    p.playSound(p, Sound.BLOCK_SLIME_BLOCK_PLACE, 0.7f, pitch);
                    if (shot % 2 == 0) p.playSound(p, Sound.ITEM_BUCKET_EMPTY, 0.3f, Math.min(2f, pitch + 0.5f));
                    else p.playSound(p, Sound.ENTITY_SLIME_SQUISH_SMALL, 0.5f, pitch);
                }
                boolean end = f == a.images() - 1;
                // Sans ombre : celle du titre doublerait chaque tache d'une copie sombre decalee.
                // Le logo est decoupe en tuiles, un caractere chacune : un rang, le retour au debut (U+F001), le rang suivant.
                // U+F000 recule de 1 apres chaque tuile : l'espace que le jeu met entre deux caracteres.
                StringBuilder text = new StringBuilder();
                int code = 0xE000 + f * a.cols() * a.rows();
                for (int r = 0; r < a.rows(); r++) {
                    if (r > 0) text.append('\uF001');
                    for (int c = 0; c < a.cols(); c++) text.append((char) code++).append('\uF000');
                }
                p.showTitle(Title.title(Component.text(text.toString()).font(font).color(NamedTextColor.WHITE)
                        .shadowColor(ShadowColor.none()), Component.empty(), end ? last : step));
                f++;
                if (end) { playing.remove(id); cancel(); }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /**
     * Le son d'une piece du tableau de feutre, pour ce joueur seul. Le rang est celui de P_SONS dans
     * tools/build_logo_lieu.py : la plaque, le chateau, les dix lettres, le parchemin, les breloques, la bulle, le mot,
     * l'envol de l'oiseau, les confettis, l'oiseau pose.
     */
    private static void felt(Player p, int shot) {
        if (shot >= 2 && shot < 2 + NOTES.length) {
            // Une lettre se pose : une note de xylophone, et le feutre qui touche la plaque.
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_XYLOPHONE, 0.6f, NOTES[shot - 2]);
            p.playSound(p, Sound.BLOCK_WOOL_PLACE, 0.35f, 1.4f);
            return;
        }
        switch (shot) {
            case 0 -> p.playSound(p, Sound.BLOCK_WOOL_PLACE, 0.9f, 0.8f);
            case 1 -> p.playSound(p, Sound.BLOCK_SAND_PLACE, 0.7f, 0.9f);
            case 12 -> p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 0.9f);
            case 13 -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.2f);
            case 14 -> p.playSound(p, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 0.8f, 1.2f);
            case 15 -> p.playSound(p, Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.7f, 1.2f);
            case 16 -> p.playSound(p, Sound.ENTITY_PARROT_FLY, 0.7f, 1.3f);
            case 17 -> p.playSound(p, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.3f, 1.6f);
            case 18 -> p.playSound(p, Sound.ENTITY_PARROT_AMBIENT, 0.7f, 1.4f);
            default -> { }
        }
    }

    /**
     * Le son d'une piece du logo a l'erable, pour ce joueur seul. Le rang est celui des sons du style dans
     * tools/build_logo_lieu.py (images_erable) : la cible, la plaque, les fleurs, chaque lettre qui se pose, le tir de
     * la fleche, son arrivee et la bourrasque, deux bruissements de feuilles, le panneau qui se pose sur la fleche, un
     * troisieme bruissement, l'eclat. Le nombre de lettres se deduit du nombre de sons : trois pieces avant elles,
     * sept sons apres.
     */
    private static void maple(Player p, int shot, int shots) {
        int letters = Math.max(0, shots - 10);
        if (shot >= 3 && shot < 3 + letters) {
            // Une lettre se pose : une corde pincee, et le bois qu'elle touche.
            int note = MAPLE_NOTES[(shot - 3) % MAPLE_NOTES.length];
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_HARP, 0.6f, (float) Math.pow(2, (note - 12) / 12.0));
            p.playSound(p, Sound.BLOCK_BAMBOO_WOOD_PLACE, 0.3f, 1.4f);
            return;
        }
        switch (shot < 3 ? shot : shot - letters) {
            case 0 -> { p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.7f, 0.6f); p.playSound(p, Sound.BLOCK_BAMBOO_WOOD_PLACE, 0.8f, 0.7f); }
            case 1 -> p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 0.9f);
            case 2 -> p.playSound(p, Sound.BLOCK_FLOWERING_AZALEA_PLACE, 0.8f, 1.2f);
            case 3 -> p.playSound(p, Sound.ENTITY_ARROW_SHOOT, 0.8f, 0.9f);
            case 4 -> { p.playSound(p, Sound.ENTITY_ARROW_HIT, 0.7f, 0.8f); p.playSound(p, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.25f, 1.6f); }
            case 5 -> p.playSound(p, Sound.BLOCK_CHERRY_LEAVES_PLACE, 0.6f, 1.0f);
            case 6 -> p.playSound(p, Sound.BLOCK_CHERRY_LEAVES_PLACE, 0.6f, 1.15f);
            // Le panneau se pose : le bois d'une enseigne qu'on accroche, et un coup sec sur la pierre.
            case 7 -> { p.playSound(p, Sound.BLOCK_HANGING_SIGN_PLACE, 0.8f, 1.1f); p.playSound(p, Sound.BLOCK_STONE_HIT, 0.5f, 1.3f); }
            case 8 -> p.playSound(p, Sound.BLOCK_CHERRY_LEAVES_PLACE, 0.6f, 1.3f);
            case 9 -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.3f);
            default -> { }
        }
    }

    /**
     * Le son d'une piece du logo qui pousse (Forest of Hope), pour ce joueur seul. Le rang est celui des sons du style
     * dans tools/build_logo_lieu.py (images_pousse) : la plaque, l'arbre de gauche, ceux de droite, l'Oignon qui se pose,
     * chaque lettre qui se pose, les Pikmin cueillis (bleu, jaune, rouge), la bulle, le mot, l'eclat. Le nombre de
     * lettres se deduit du nombre de sons : quatre pieces avant elles, six sons apres.
     */
    private static void sprout(Player p, int shot, int shots) {
        int letters = Math.max(0, shots - 10);
        if (shot >= 4 && shot < 4 + letters) {
            // Une lettre se pose : une note de flute, et la mousse qu'elle touche.
            int note = SPROUT_NOTES[(shot - 4) % SPROUT_NOTES.length];
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_FLUTE, 0.6f, (float) Math.pow(2, (note - 12) / 12.0));
            p.playSound(p, Sound.BLOCK_MOSS_CARPET_PLACE, 0.35f, 1.3f);
            return;
        }
        switch (shot < 4 ? shot : shot - letters) {
            case 0 -> p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 0.9f);
            // Un arbre pousse : la poudre d'os, et son feuillage.
            case 1 -> { p.playSound(p, Sound.ITEM_BONE_MEAL_USE, 0.8f, 1.0f); p.playSound(p, Sound.BLOCK_AZALEA_LEAVES_PLACE, 0.6f, 0.9f); }
            case 2 -> { p.playSound(p, Sound.ITEM_BONE_MEAL_USE, 0.8f, 1.2f); p.playSound(p, Sound.BLOCK_AZALEA_LEAVES_PLACE, 0.6f, 1.05f); }
            // L'Oignon se pose : un atterrissage sourd.
            case 3 -> { p.playSound(p, Sound.ENTITY_BREEZE_LAND, 0.8f, 0.7f); p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.6f); }
            // Un Pikmin est cueilli : la terre qui le lache, et sa petite voix (la plus aigue pour le jaune).
            case 4 -> pluck(p, 1.2f);
            case 5 -> pluck(p, 1.5f);
            case 6 -> pluck(p, 1.3f);
            case 7 -> p.playSound(p, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 0.8f, 1.2f);
            // Le mot « snowballing » s'ecrit : une boule de neige lancee, la neige poudreuse.
            case 8 -> { p.playSound(p, Sound.ENTITY_SNOWBALL_THROW, 0.6f, 1.2f); p.playSound(p, Sound.BLOCK_POWDER_SNOW_PLACE, 0.6f, 1.3f); }
            case 9 -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.3f);
            default -> { }
        }
    }

    /**
     * Le son d'une piece du logo au carillon (la Ville du chateau d'Hyrule), pour ce joueur seul. Le rang est celui des
     * sons du style dans tools/build_logo_lieu.py (images_carillon) : le moule du titre, la vague, chaque lettre d'or
     * qui tombe dans son moule, les deux clochers, le dome, les quatre mots de « VILLE DU CHATEAU DE », le sous-titre,
     * le drapeau, le reflet sur l'or, l'eclat. Le nombre de lettres se deduit du nombre de sons : deux pieces avant
     * elles, onze sons apres.
     */
    private static void chime(Player p, int shot, int shots) {
        int letters = Math.max(0, shots - 13);
        if (shot >= 2 && shot < 2 + letters) {
            // Une lettre d'or tombe dans son moule : une note de metal, et le cliquetis du metal qui se pose.
            int note = CHIME_LETTERS[(shot - 2) % CHIME_LETTERS.length];
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.6f, (float) Math.pow(2, (note - 12) / 12.0));
            p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.35f, 1.3f);
            return;
        }
        int k = shot < 2 ? shot : shot - letters;
        if (k >= 5 && k < 5 + CHIME_WORDS.length) {
            // Un mot se pose : une cloche du carillon ; la grosse cloche sonne avec le premier.
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BELL, 0.5f, (float) Math.pow(2, (CHIME_WORDS[k - 5] - 12) / 12.0));
            if (k == 5) p.playSound(p, Sound.BLOCK_BELL_USE, 0.4f, 1.0f);
            return;
        }
        switch (k) {
            case 0 -> p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 0.9f);
            case 1 -> p.playSound(p, Sound.ITEM_BUCKET_EMPTY, 0.7f, 0.9f);
            // Les clochers puis le dome montent : la pierre, de plus en plus haut.
            case 2 -> p.playSound(p, Sound.BLOCK_DEEPSLATE_BRICKS_PLACE, 0.8f, 0.8f);
            case 3 -> p.playSound(p, Sound.BLOCK_DEEPSLATE_BRICKS_PLACE, 0.8f, 0.95f);
            case 4 -> p.playSound(p, Sound.BLOCK_DEEPSLATE_BRICKS_PLACE, 0.7f, 1.1f);
            // Le sous-titre (« amelioration d'armures ») se deroule : un coup d'epee balaye.
            case 9 -> p.playSound(p, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.5f, 1.2f);
            case 10 -> p.playSound(p, Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.8f, 1.2f);
            case 11 -> p.playSound(p, Sound.ITEM_ARMOR_EQUIP_GOLD, 0.8f, 1.0f);
            case 12 -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.3f);
            default -> { }
        }
    }

    /**
     * Le son d'une piece du logo a la braise (le Sanctuaire de Lige-Feu), pour ce joueur seul. Le rang est celui des
     * sons du style dans tools/build_logo_lieu.py (images_braise) : le titre qui surgit en cendre, le chateau qui monte,
     * les ailes, les deux lignes qui se rallument, les deux chaines tirees, les guirlandes, les cinq roses, les
     * chauves-souris, la toile, le cercle de runes, l'eclat rouge sur la fleche.
     */
    private static void ember(Player p, int shot) {
        if (shot >= 8 && shot < 8 + EMBER_ROSES.length) {
            // Une rose eclot : la fleur qui s'ouvre, une note plus haut que la precedente.
            p.playSound(p, Sound.BLOCK_FLOWERING_AZALEA_PLACE, 0.8f, (float) (0.8 * Math.pow(2, EMBER_ROSES[shot - 8] / 12.0)));
            return;
        }
        switch (shot) {
            // Le titre surgit eteint : de la cendre, un feu qui vient de mourir.
            case 0 -> { p.playSound(p, Sound.BLOCK_SOUL_SAND_PLACE, 0.8f, 0.8f); p.playSound(p, Sound.BLOCK_FIRE_EXTINGUISH, 0.25f, 0.7f); }
            // Le chateau monte : la pierre, et un tonnerre lointain.
            case 1 -> { p.playSound(p, Sound.BLOCK_DEEPSLATE_BRICKS_PLACE, 0.8f, 0.7f); p.playSound(p, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.25f, 0.6f); }
            case 2 -> p.playSound(p, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.5f, 1.1f);
            // Chaque ligne du titre se rallume : le briquet, la flamme qui part, le feu qui crepite.
            case 3, 4 -> {
                p.playSound(p, Sound.ITEM_FLINTANDSTEEL_USE, 0.8f, 1.0f);
                p.playSound(p, Sound.ITEM_FIRECHARGE_USE, 0.5f, shot == 3 ? 0.9f : 1.05f);
                p.playSound(p, Sound.BLOCK_CAMPFIRE_CRACKLE, 0.8f, 1.0f);
            }
            case 5 -> p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.8f, 0.9f);
            case 6 -> p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.05f);
            case 7 -> p.playSound(p, Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.7f, 1.1f);
            case 13 -> p.playSound(p, Sound.ENTITY_BAT_TAKEOFF, 0.7f, 1.0f);
            case 14 -> p.playSound(p, Sound.BLOCK_COBWEB_PLACE, 0.8f, 1.0f);
            case 15 -> p.playSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.7f, 1.0f);
            case 16 -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.1f);
            default -> { }
        }
    }

    /**
     * Le son d'une piece du logo en fleurs (Blossoming Arcadia), pour ce joueur seul. Le rang est celui des sons du
     * style dans tools/build_logo_lieu.py (images_floraison) : le contour, chaque lettre de « Blossoming » qui se pose,
     * chaque lettre de « arcadia » qui bondit, chaque Pikmin qui atterrit (dans l'ordre de FL_PIKMIN), la bulle, le
     * mot, l'eclat. Le nombre de Pikmin se deduit du nombre de sons : dix-huit pieces avant eux, trois sons apres.
     */
    private static void blossom(Player p, int shot, int shots) {
        int top = BLOSSOM_TOP.length, bottom = BLOSSOM_BOTTOM.length;
        int pikmin = Math.max(0, shots - 1 - top - bottom - 3);
        if (shot >= 1 && shot <= top) {
            // Une lettre de « Blossoming » se pose : une note de carillon, et les petales qu'elle touche.
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.5f, (float) Math.pow(2, (BLOSSOM_TOP[shot - 1] - 12) / 12.0));
            p.playSound(p, Sound.BLOCK_PINK_PETALS_PLACE, 0.4f, 1.3f);
            return;
        }
        if (shot > top && shot <= top + bottom) {
            // Une lettre de « arcadia » bondit : une note de banjo, et le petit saut d'un lapin.
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BANJO, 0.5f, (float) Math.pow(2, (BLOSSOM_BOTTOM[shot - 1 - top] - 12) / 12.0));
            p.playSound(p, Sound.ENTITY_RABBIT_JUMP, 0.5f, 1.2f);
            return;
        }
        int k = shot - 1 - top - bottom;
        if (shot > 0 && k < pikmin) {
            // Un Pikmin atterrit sur ce qui est dessous : un bruit sourd (de la pierre pour le Pikmin roche), et sa voix.
            boolean rock = k == BLOSSOM_VOICES.length - 1;
            p.playSound(p, rock ? Sound.BLOCK_STONE_PLACE : Sound.BLOCK_MOSS_PLACE, 0.7f, rock ? 0.9f : 1.2f);
            p.playSound(p, Sound.ENTITY_ALLAY_ITEM_GIVEN, 0.45f, BLOSSOM_VOICES[k % BLOSSOM_VOICES.length]);
            return;
        }
        switch (shot == 0 ? -1 : k - pikmin) {
            // Le contour surgit : une page tournee, et les feuilles de cerisier d'ou tombent les petales.
            case -1 -> { p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 0.9f); p.playSound(p, Sound.BLOCK_CHERRY_LEAVES_PLACE, 0.6f, 1.2f); }
            case 0 -> p.playSound(p, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 0.8f, 1.2f);
            // Le mot « Pommes Dorees » s'ecrit : de l'experience ramassee, de l'or.
            case 1 -> { p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.5f, 1.2f); p.playSound(p, Sound.ITEM_ARMOR_EQUIP_GOLD, 0.6f, 1.2f); }
            case 2 -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.3f);
            default -> { }
        }
    }

    /**
     * Le soleil : la note de chaque signe de « SUN-SPECKLED » puis de chaque lettre de « TERRACE », en demi-tons
     * au-dessus du fa diese grave d'un bloc musical. Une gamme majeure a cinq notes (do, re, mi, sol, la) qui monte
     * sur le bandeau, puis redescend d'une octave et remonte sur le titre.
     */
    private static final int[] SUN_TOP = {6, 8, 10, 13, 15, 18, 20, 22, 18, 20, 22, 24};
    private static final int[] SUN_BOTTOM = {6, 10, 13, 15, 18, 15, 18};
    /** La voix de chaque Pikmin cueilli : le bleu, le jaune, le rouge. */
    private static final float[] SUN_VOICES = {1.2f, 1.5f, 1.35f};

    /**
     * Le son d'une piece du logo au soleil (Sun-Speckled Terrace), pour ce joueur seul. Le rang est celui des sons du
     * style dans tools/build_logo_lieu.py (images_soleil) : le decor, les arbres, le bandeau, la plaque, chaque signe
     * du bandeau, chaque lettre de « TERRACE » qui se pose, chaque pomme de pin qui atterrit, chaque Pikmin cueilli,
     * la feuille qui se pose, la bulle, le mot, l'eclat.
     */
    private static void sun(Player p, int shot) {
        int top = SUN_TOP.length, bottom = SUN_BOTTOM.length;
        if (shot >= 4 && shot < 4 + top) {
            // Un signe eclot sur le bandeau : une note claire, de plus en plus haute.
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.35f, (float) Math.pow(2, (SUN_TOP[shot - 4] - 12) / 12.0));
            return;
        }
        int k = shot - 4 - top;
        if (k >= 0 && k < bottom) {
            // Une lettre de « TERRACE » se pose : une note de guitare, et le bois de la terrasse.
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_GUITAR, 0.6f, (float) Math.pow(2, (SUN_BOTTOM[k] - 12) / 12.0));
            p.playSound(p, Sound.BLOCK_WOOD_PLACE, 0.5f, 1.2f);
            return;
        }
        k -= bottom;
        if (k >= 0 && k < 3) {
            // Une pomme de pin atterrit : un petit coup de bois, plus grave pour la grosse (la derniere).
            p.playSound(p, Sound.BLOCK_BAMBOO_WOOD_PLACE, 0.7f, k == 2 ? 0.8f : 1.3f);
            return;
        }
        k -= 3;
        if (k >= 0 && k < SUN_VOICES.length) {
            pluck(p, SUN_VOICES[k]);
            return;
        }
        switch (shot < 4 ? shot : 4 + k - SUN_VOICES.length) {
            // Le decor surgit : une page tournee, et l'herbe.
            case 0 -> { p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 0.9f); p.playSound(p, Sound.BLOCK_GRASS_PLACE, 0.6f, 1.1f); }
            case 1 -> { p.playSound(p, Sound.ITEM_BONE_MEAL_USE, 0.7f, 1.0f); p.playSound(p, Sound.BLOCK_AZALEA_LEAVES_PLACE, 0.6f, 1.1f); }
            case 2 -> p.playSound(p, Sound.BLOCK_WOOL_PLACE, 0.8f, 1.2f);
            case 3 -> p.playSound(p, Sound.BLOCK_WOOD_PLACE, 0.8f, 0.9f);
            case 4 -> p.playSound(p, Sound.BLOCK_BIG_DRIPLEAF_PLACE, 0.7f, 1.3f);
            case 5 -> p.playSound(p, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 0.8f, 1.2f);
            // Le mot « xp » s'ecrit : de l'experience ramassee.
            case 6 -> p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.1f);
            case 7 -> p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.3f);
            default -> { }
        }
    }

    /** Un Pikmin cueilli : la terre qui le lache, puis sa voix, a cette hauteur. */
    private static void pluck(Player p, float voice) {
        p.playSound(p, Sound.BLOCK_ROOTED_DIRT_BREAK, 0.8f, 1.2f);
        p.playSound(p, Sound.ENTITY_ALLAY_ITEM_GIVEN, 0.5f, voice);
    }
}
