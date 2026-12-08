package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

/**
 * La simulation d'Anna (le service "simulation", au Sanctuaire de Lige-Feu) : une course sans fin, vue de cote. Le
 * coureur avance tout seul ; un clic le fait sauter (un seul saut : il faut retoucher le sol pour ressauter). Il faut
 * sauter par-dessus les flammes et les trous du sol, et passer sans sauter sous les pieges du plafond (une cage, un
 * pilier, des piques dessous). Chaque eclat ramasse donne de l'experience a l'arme
 * du joueur (WeaponLevels.simulated : 100 points au plus toutes les 20 minutes). Un obstacle touche arrete la course ; on
 * la relance d'un clic apres cinq secondes.
 *
 * Avec les images de la course dans le pack (tools/build_runner.py : la police "runner"), tout est dessine : le fond,
 * le sol, Anna qui court, saute et tombe, les flammes, les trous, les pieges du plafond, les pieces qui tournent. Sans elles : des
 * rectangles et des eclats.
 */
final class Runner extends PanelGame {

    /** Un pixel des images, en blocs : le fond fait 320 pixels pour 4,4 blocs. */
    private static final double PX = 4.4 / 320;
    private static final double LEFT = -2.2, RIGHT = 2.2, BOTTOM = -1.13, GROUND = BOTTOM + 16 * PX, RUN_U = -1.5;
    private static final double GRAVITY = 0.02, JUMP = 0.155;
    private static final int OBSTACLES = 5, SHARDS = 6;
    private static final String FONT = "runner";
    /**
     * Les obstacles : {image, largeur et hauteur de l'image en pixels, largeur et hauteur de ce qui touche en pixels}.
     * La flamme est au sol (sept images) ; la cage et le pilier pendent du plafond, des piques dessous : on passe sans
     * sauter ; le trou est dans le sol : on y tombe si l'on ne saute pas.
     */
    private static final int[][] KINDS = {{0xE7A0, 64, 50, 18, 20}, {0xE7B0, 32, 91, 22, 91}, {0xE7B1, 32, 79, 26, 79}, {0xE7B2, 32, 16, 20, 16}};
    /** La chute : celles des neuf images du pack ou on la voit (les autres sont vides : elle clignotait). */
    private static final int[] FALL = {0, 1, 4, 5, 8};
    /**
     * Les plans du tableau, du fond vers le joueur : un fond sombre, la salle, les trous, les obstacles, les pieces, la
     * coureuse, les caches des bords, les textes. Trois centimetres au moins entre deux plans : plus pres, ce qui se
     * recouvre scintille sur certains clients (les plans se disputent le devant).
     */
    private static final double D_BACK = 0.006, D_ROOM = 0.03, D_HOLE = 0.06, D_BLOCK = 0.09, D_COIN = 0.12, D_RUN = 0.15, D_MASK = 0.18, D_TEXT = 0.21;
    private static final int FLAME = 0, CAGE = 1, PILLAR = 2, HOLE = 3;
    /** Le dessous du plafond de briques. */
    private static final double CEILING = BOTTOM + (164 - 16) * PX;
    /** La salle qui defile : 42 tranches de 16 pixels en boucle, dont 24 en cercle (une ou deux, hors du cadre, sont cachees) ; les caches font 0,3 bloc de large (jusqu'au bord de la fenetre). */
    private static final int STRIP = 42, SLICES = 24;
    private static final double SLICE = 16 * PX, MASK = 0.3;

    final Random random;
    final boolean pixel;
    /** Le coureur : sa largeur et sa hauteur (ce qui touche), en blocs. */
    final double bodyW, bodyH;
    final TextDisplay[] blocks = new TextDisplay[OBSTACLES];
    final double[] blockU = new double[OBSTACLES], blockV = new double[OBSTACLES], blockW = new double[OBSTACLES], blockH = new double[OBSTACLES], blockDraw = new double[OBSTACLES];
    final boolean[] blockOn = new boolean[OBSTACLES], blockSeen = new boolean[OBSTACLES];
    final int[] blockKind = new int[OBSTACLES];
    final ItemDisplay[] shards = new ItemDisplay[SHARDS];
    final TextDisplay[] gems = new TextDisplay[SHARDS];
    final double[] shardU = new double[SHARDS], shardV = new double[SHARDS];
    final boolean[] shardOn = new boolean[SHARDS], shardSeen = new boolean[SHARDS];
    final TextDisplay[] slices = new TextDisplay[SLICES];
    final double[] sliceU = new double[SLICES];
    final int[] sliceOf = new int[SLICES];
    final boolean[] sliceShown = new boolean[SLICES];
    TextDisplay runner, status, notice;
    double v = GROUND, vel, speed, untilNext;
    int jumps, picked, ticks, fallen = -1, frame = -1, retryAt, told = -1, sinking = -1;
    boolean sunk;
    /** Apres une chute : le temps a attendre avant de repartir, en ticks. */
    private static final int RETRY = 100;
    boolean running;
    String shown = "";

    Runner(CrossfightPlugin plugin, Player player, Location pillar, Random random) {
        super(plugin, player, pillar, 5.0, 3.2, who -> { });
        this.random = random;
        this.pixel = com.kiokouwhite.crossfight.util.Sounds.has("font." + FONT) && com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(player);
        this.bodyW = pixel ? 15 * PX : 0.24;
        this.bodyH = pixel ? 26 * PX : 0.24;
        hand = false;                                              // on ne vise rien : pas de main sur le tableau
        labelDepth = pixel ? D_TEXT : 0.03;
        backdrop();
        status = label(0, 1.2 - 1 / 32.0, "", 0.7f);          // (un pixel de la fenetre : 1/32 de bloc)
        notice = label(0, 0.25, "", 0.75f);
        label(0, -height / 2 + 0.06, "<yellow>Clic <gray>: sauter   <yellow>Accroupi <gray>: fermer", 0.55f);
        if (pixel) {
            double tall = 164 * PX;
            // La salle : des tranches cote a cote, qui defilent. Deux caches sombres, devant tout le reste, couvrent ce
            // qui depasse du cadre a gauche et a droite (une tranche qui entre ou qui sort, un obstacle, une piece).
            // Derriere les tranches, un fond du noir de la salle : s'il reste un cheveu entre deux d'entre elles, il ne se voit pas.
            // (Des images, pas des fonds de couleur : sur certains clients, un fond de couleur ne cache pas ce qui est derriere.)
            picture(FONT, (char) 0xE7C0, 16, 16, 0, BOTTOM + tall / 2, RIGHT - LEFT + 2 * MASK, tall, D_BACK, Color.WHITE);
            for (int i = 0; i < SLICES; i++) {
                sliceU[i] = LEFT - MASK + (i + 0.5) * SLICE;
                sliceOf[i] = i % STRIP;
                sliceShown[i] = inFrame(sliceU[i], SLICE / 2);
                slices[i] = picture(FONT, (char) (0xE750 + sliceOf[i]), 16, 164, sliceU[i], BOTTOM + tall / 2, SLICE, tall, D_ROOM, sliceShown[i] ? Color.WHITE : NONE);
                slices[i].setTeleportDuration(1);
            }
            // Les caches mordent de quatre centimetres sur le cadre : le bord d'une tranche qui arrive n'est jamais a nu.
            picture(FONT, (char) 0xE7C0, 16, 16, LEFT - MASK / 2 + 0.02, BOTTOM + tall / 2, MASK + 0.04, tall, D_MASK, Color.WHITE);
            picture(FONT, (char) 0xE7C0, 16, 16, RIGHT + MASK / 2 - 0.02, BOTTOM + tall / 2, MASK + 0.04, tall, D_MASK, Color.WHITE);
            for (int i = 0; i < OBSTACLES; i++) { blocks[i] = picture(FONT, (char) 0xE7A0, 64, 50, 0, 0, 64 * PX, 50 * PX, D_BLOCK, NONE); blocks[i].setTeleportDuration(1); }
            for (int i = 0; i < SHARDS; i++) { gems[i] = picture(FONT, (char) 0xE740, 16, 16, 0, 0, 16 * PX, 16 * PX, D_COIN, NONE); gems[i].setTeleportDuration(1); }
            runner = picture(FONT, (char) 0xE710, 32, 32, RUN_U, GROUND + 16 * PX, 32 * PX, 32 * PX, D_RUN, Color.WHITE);
        } else {
            plate(0, 0.0, 4.6, 2.2);
            rect(0, GROUND - 0.05, RIGHT - LEFT, 0.06, 0.03, drawn ? Color.fromARGB(255, 62, 66, 110) : Color.fromARGB(255, 200, 200, 210));
            for (int i = 0; i < OBSTACLES; i++) { blocks[i] = rect(0, 0, 0.2, 0.3, 0.04, NONE); blocks[i].setTeleportDuration(1); }
            for (int i = 0; i < SHARDS; i++) { shards[i] = item(0, 0, 0.2, 0.05, new ItemStack(Material.AIR)); shards[i].setTeleportDuration(1); }
            runner = rect(RUN_U, GROUND + bodyH / 2, bodyW, bodyH, 0.06, drawn ? Color.fromARGB(255, 176, 44, 60) : Color.fromARGB(255, 240, 90, 90));
        }
        runner.setTeleportDuration(1);
        boxes();
        say("<yellow>Clic pour partir");
    }

    private void say(String mini) {
        net.kyori.adventure.text.Component text = Msg.mm(mini);
        notice.text(lettered ? text.font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_texte")) : text);
    }

    private void hideShard(int i) {
        shardOn[i] = false;
        if (pixel) paint(gems[i], NONE); else shards[i].setItemStack(new ItemStack(Material.AIR));
    }

    private void start() {
        running = true;
        fallen = -1;
        sinking = -1;
        sunk = false;
        frame = -1;
        v = GROUND; vel = 0; jumps = 0; speed = 0.07; untilNext = 1.2; picked = 0;
        for (int i = 0; i < OBSTACLES; i++) { blockOn[i] = false; paint(blocks[i], NONE); }
        for (int i = 0; i < SHARDS; i++) hideShard(i);
        say("");
    }

    @Override void onClick() {
        if (!running) { if (ticks >= retryAt) start(); return; }
        if (jumps >= 1) return;                                   // un seul saut : il faut retoucher le sol
        jumps++;
        vel = JUMP;
        // Les sons du pack de l'ourson (ability.runner_saut, ability.runner_chute), pour ce joueur seulement ; sinon ceux du jeu.
        if (com.kiokouwhite.crossfight.util.Sounds.has("ability.runner_saut")) player.playSound(player.getLocation(), com.kiokouwhite.crossfight.util.Sounds.NS + ":ability.runner_saut", org.bukkit.SoundCategory.PLAYERS, 0.7f, jumps == 2 ? 1.2f : 1f);
        else player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, jumps == 2 ? 1.8f : 1.4f);
    }

    /**
     * Vrai si une image de cette demi-largeur, centree en u, tient entre les bords de la fenetre (sous les caches). Hors
     * de la, elle est cachee. Une image n'est jamais deplacee d'un coup tant qu'on la voit : le client la ferait glisser
     * a travers tout l'ecran pendant un tick (la position lui arrive avant tout autre reglage). On la cache, on la
     * deplace, et elle ne reparait qu'une fois a sa place, quelques ticks plus tard.
     */
    private static boolean inFrame(double u, double half) {
        return u - half >= LEFT - MASK && u + half <= RIGHT + MASK;
    }

    /** Ce qui arrive par la droite : une flamme, un piege du plafond ou un trou, et des pieces a ramasser. */
    private void spawn() {
        int roll = random.nextInt(100);
        int kind = !pixel ? (roll < 25 ? CAGE : FLAME) : roll < 40 ? FLAME : roll < 60 ? HOLE : roll < 80 ? CAGE : PILLAR;
        boolean flying = kind == CAGE || kind == PILLAR;
        for (int i = 0; i < OBSTACLES; i++) if (!blockOn[i]) {
            blockOn[i] = true;
            blockKind[i] = kind;
            if (pixel) {
                int[] k = KINDS[kind];
                blockW[i] = k[3] * PX;
                blockH[i] = k[4] * PX;
                blockDraw[i] = flying ? CEILING - k[2] * PX : kind == HOLE ? BOTTOM : GROUND;      // le bas de l'image
                blockV[i] = blockDraw[i] + blockH[i] / 2;
            } else {
                blockW[i] = 0.18 + random.nextInt(3) * 0.07;
                blockH[i] = flying ? 0.22 : 0.24 + random.nextInt(3) * 0.1;
                blockV[i] = flying ? GROUND + 0.5 + blockH[i] / 2 : GROUND + blockH[i] / 2;
                blockDraw[i] = blockV[i] - blockH[i] / 2;
                resize(blocks[i], blockW[i], blockH[i]);
            }
            blockU[i] = RIGHT + 0.6;
            blockSeen[i] = false;
            break;
        }
        // Les pieces : au-dessus d'une flamme ou d'un trou (il faut sauter), au ras du sol sous un piege du plafond, puis entre deux.
        int n = 1 + random.nextInt(3);
        for (int k = 0; k < n; k++) for (int i = 0; i < SHARDS; i++) if (!shardOn[i]) {
            shardOn[i] = true;
            shardU[i] = RIGHT + 0.6 + (k == 0 ? 0 : 0.45 + 0.3 * k);
            shardV[i] = k == 0 ? (flying ? GROUND + 0.14 : GROUND + 0.75) : GROUND + 0.14 + random.nextInt(2) * 0.45;
            shardSeen[i] = false;
            break;
        }
        // L'ecart laisse toujours le temps d'un saut ; il se resserre un peu avec la vitesse.
        untilNext = 1.25 + random.nextDouble() * 0.9 + speed * 4;
    }

    /**
     * La salle defile a la vitesse des obstacles : 24 tranches en cercle. Une tranche qui sort du cadre a gauche est
     * cachee, puis, un tick plus tard au moins, repasse tout a droite (toujours cachee) avec l'image qui suit ; elle ne
     * reparait qu'une fois entree sous le cache de droite.
     */
    private void scroll() {
        if (!pixel) return;
        for (int i = 0; i < SLICES; i++) {
            sliceU[i] -= speed;
            if (sliceU[i] < LEFT - MASK - 0.02 && !sliceShown[i]) {
                sliceU[i] += SLICES * SLICE;
                sliceOf[i] = (sliceOf[i] + SLICES) % STRIP;
            }
            boolean show = inFrame(sliceU[i], SLICE / 2);
            if (show != sliceShown[i]) {
                sliceShown[i] = show;
                if (show) glyph(slices[i], FONT, (char) (0xE750 + sliceOf[i])); else paint(slices[i], NONE);
            }
            slices[i].teleport(spot(sliceU[i], BOTTOM, D_ROOM));
        }
    }

    /** L'image de l'ourson : il court (trois images), saute, ou tombe (neuf images, puis reste a terre). */
    private void pose() {
        if (!pixel || sunk) return;
        int want = fallen >= 0 ? 0xE714 + FALL[Math.min(FALL.length - 1, fallen / 3)] : !running ? 0xE710 : v > GROUND + 0.01 ? 0xE713 : 0xE710 + (ticks / 3) % 3;
        if (want == frame) return;
        frame = want;
        glyph(runner, FONT, (char) want);
    }

    @Override void onTick() {
        ticks++;
        if (fallen >= 0 && fallen < 18) fallen++;
        if (sinking >= 0) {
            // Elle tombe dans le trou : huit ticks de chute, puis elle a disparu et la course est finie.
            v -= 0.035;
            if (++sinking >= 8) { sinking = -1; sunk = true; paint(runner, NONE); crash(); }
        }
        if (running) {
            vel -= GRAVITY;
            v += vel;
            if (v <= GROUND) { v = GROUND; vel = 0; jumps = 0; }
            untilNext -= speed;
            if (untilNext <= 0) spawn();
            speed = Math.min(0.115, speed + 0.00002);
            scroll();
            for (int i = 0; i < OBSTACLES; i++) {
                if (!blockOn[i]) continue;
                blockU[i] -= speed;
                // Rien ne depasse du cadre : un obstacle est cache tant qu'il ne tient pas entre les bords de la fenetre (avec
                // les images, il entre et sort en glissant sous les caches). Cache, il avance quand meme : il est a sa place
                // depuis plusieurs ticks quand il apparait. (La flamme : sa partie pleine, 40 pixels sur 64.)
                double half = (pixel ? Math.min(40, KINDS[blockKind[i]][1]) * PX : blockW[i]) / 2;
                boolean framed = pixel ? inFrame(blockU[i], half) : blockU[i] <= RIGHT - half && blockU[i] >= LEFT + half;
                if (blockSeen[i] && !framed) { blockOn[i] = false; paint(blocks[i], NONE); continue; }
                if (!blockSeen[i] && framed) {
                    blockSeen[i] = true;
                    if (pixel) { int[] k = KINDS[blockKind[i]]; image(blocks[i], FONT, (char) k[0], k[1], k[2], k[1] * PX, k[2] * PX); }
                    else paint(blocks[i], blockKind[i] == CAGE ? carried : dark);
                }
                // Le trou est dans le sol, derriere tout le reste ; la flamme danse.
                blocks[i].teleport(spot(blockU[i], blockDraw[i], blockKind[i] == HOLE && pixel ? D_HOLE : D_BLOCK));
                if (!blockSeen[i]) continue;
                if (pixel && blockKind[i] == FLAME && ticks % 2 == 0) glyph(blocks[i], FONT, (char) (0xE7A0 + (ticks / 2 + i) % 7));
                if (pixel && blockKind[i] == HOLE) {
                    // On y tombe si l'on a les pieds au sol au-dessus de lui.
                    if (v <= GROUND + 0.001 && Math.abs(blockU[i] - RUN_U) < blockW[i] / 2) { sink(); break; }
                    continue;
                }
                if (Math.abs(blockU[i] - RUN_U) < (blockW[i] + bodyW) / 2 - 0.03 && Math.abs(blockV[i] - (v + bodyH / 2)) < (blockH[i] + bodyH) / 2 - 0.03) { crash(); break; }
            }
            for (int i = 0; i < SHARDS; i++) {
                if (!shardOn[i]) continue;
                shardU[i] -= speed;
                boolean framed = pixel ? inFrame(shardU[i], 8 * PX) : shardU[i] <= RIGHT - 0.1 && shardU[i] >= LEFT + 0.1;
                if (shardSeen[i] && !framed) { hideShard(i); continue; }
                if (!shardSeen[i] && framed) {
                    shardSeen[i] = true;
                    if (pixel) paint(gems[i], Color.WHITE); else shards[i].setItemStack(new ItemStack(Material.PRISMARINE_SHARD));
                }
                if (pixel) {
                    gems[i].teleport(spot(shardU[i], shardV[i] - 8 * PX, D_COIN));
                    if (ticks % 3 == 0 && shardSeen[i]) glyph(gems[i], FONT, (char) (0xE740 + (ticks / 3 + i) % 6));
                } else shards[i].teleport(spot(shardU[i], shardV[i], D_COIN));
                if (Math.abs(shardU[i] - RUN_U) < bodyW / 2 + 0.12 && Math.abs(shardV[i] - (v + bodyH / 2)) < bodyH / 2 + 0.14) {
                    hideShard(i);
                    picked++;
                    // dans la salle des mini-jeux, l'eclat ne donne rien a l'arme : juste le son de l'eclat ramasse
                    boolean free = plugin.arcade().has(player);
                    double got = free ? 1 : plugin.weaponLevels().simulated(player, 1);
                    player.playSound(player.getLocation(), got > 0 ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, got > 0 ? 1.3f : 0.7f);
                }
            }
        }
        pose();
        waiting();
        // L'ourson a deux pixels vides sous ses pieds.
        runner.teleport(spot(RUN_U, pixel ? v - 2 * PX : v, D_RUN));
        WeaponLevels wl = plugin.weaponLevels();
        long wait = wl.simulationWait(player);
        String ink = drawn ? "<#3e426e>" : "<white>", red = drawn ? "<#b02c3c>" : "<gold>";
        String line = wl.level(player) >= wl.max(player) ? ink + "Arme au niveau maximum"
                : ink + "Exp " + red + wl.simulationPoints(player) + ink + "/" + WeaponLevels.SIMULATED + (wait > 0 ? "   retour dans " + Msg.time((int) Math.ceil(wait / 1000.0)) : "");
        if (!line.equals(shown)) {
            shown = line;
            net.kyori.adventure.text.Component text = Msg.mm(line);
            status.text(lettered ? text.font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "quete_texte")) : text);
        }
    }

    /** Elle tombe dans un trou : la course s'arrete, elle s'enfonce (onTick), puis c'est la chute comme les autres. */
    private void sink() {
        running = false;
        sinking = 0;
        vel = 0;
    }

    private void crash() {
        running = false;
        fallen = 0;
        if (com.kiokouwhite.crossfight.util.Sounds.has("ability.runner_chute")) player.playSound(player.getLocation(), com.kiokouwhite.crossfight.util.Sounds.NS + ":ability.runner_chute", org.bukkit.SoundCategory.PLAYERS, 0.8f, 1f);
        else player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.7f, 0.7f);
        retryAt = ticks + RETRY;
        told = -1;
        waiting();
    }

    /** Apres une chute : ce qu'on a ramasse, et le compte a rebours avant de pouvoir repartir (cinq secondes). */
    private void waiting() {
        if (running || retryAt == 0) return;
        int left = Math.max(0, (retryAt - ticks + 19) / 20);
        if (left == told) return;
        told = left;
        String ink = pixel ? "<white>" : drawn ? "<#3e426e>" : "<white>";
        say((pixel ? "<yellow>" : drawn ? "<#b02c3c>" : "<red>") + picked + (pixel ? " pièce" : " éclat") + (picked > 1 ? "s" : "") + ink
                + (left > 0 ? " : nouvel essai dans " + left + " s" : " : clic pour repartir"));
    }

    @Override String hint() { return "<aqua>La simulation d'Anna : clique pour sauter, ramasse les pièces, évite les obstacles."; }
}
