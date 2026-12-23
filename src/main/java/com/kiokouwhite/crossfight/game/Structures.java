package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.ArenaWorlds;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.GameRule;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Les lieux : de grandes constructions (des maps de la communaute, une ville, une academie...) posees a des endroits
 * tires au sort sur la map de jeu, avant la partie. Un lieu est toujours au centre ; l'arene de Ferox est ailleurs.
 *
 * Un lieu est un dossier de plugins/CrossfightUHC/structures/ : son monde d'origine (le dossier "monde" : la map
 * telle qu'on la telecharge, de n'importe quelle version, le serveur la met a jour en la lisant) et sa fiche
 * (structure.yml : la boite a prendre dans ce monde, la hauteur de son sol, son coeur, son auteur). Ces dossiers ne
 * sont pas dans le depot : ce sont les oeuvres de leurs auteurs.
 *
 * Les lieux s'adaptent a la bordure : a la creation d'une map, la place de chacun est comptee d'apres le rayon de la
 * bordure et le nombre de lieux. Un lieu plus grand que sa part est recadre autour de son coeur : petite bordure,
 * des morceaux de monde ; grande bordure, des lieux entiers.
 *
 * La pose copie le monde d'origine dans la map, chunk par chunk, sans figer le serveur : le terrain est degage
 * au-dessus du niveau du sol, les blocs copies tels quels (sans mise a jour : rien ne tombe ni ne se casse), avec ce
 * que contiennent les panneaux et les bannieres (les coffres arrivent vides) et le decor (cadres, tableaux,
 * porte-armures, affichages ; pas les animaux ni les villageois), puis le dessous est comble jusqu'au terrain.
 * Un lieu pose se casse et se complete comme le reste de la map ; la regle lieux-proteges
 * (structures.proteger-les-lieux, non par defaut) le rend indestructible, son decor compris. Tant que sa pose n'est pas
 * finie, il est garde quoi qu'il arrive. Ce qu'il apporte de precieux ne se ramasse jamais : ses blocs precieux (Guard)
 * ne lachent rien, son decor garni (un cadre qui porte un objet, un porte-armures equipe) ne se pille pas, ses balises ne
 * se reglent pas. Les elements du jeu qu'on y pose (Anna, les piliers...) ont leur propre garde (game/Fixtures.java).
 * L'endroit, la decoupe et l'avancement sont retenus par monde dans config.yml : un lieu n'est pose qu'une fois par
 * map, et une pose interrompue par un arret du serveur reprend au demarrage.
 */
public final class Structures implements Listener {

    /** Chunks de la map traites par tranche. */
    private static final int BATCH = 2;

    /** Un lieu disponible : sa fiche (la boite, le sol et le coeur sont dans les coordonnees de son monde d'origine). */
    public record Sheet(String name, File folder, String world, int x1, int y1, int z1, int x2, int y2, int z2, int ground, int heartX, int heartZ,
                        boolean carve, boolean floating, String title, String author, String source) {
        public int sx() { return x2 - x1 + 1; }
        public int sy() { return y2 - y1 + 1; }
        public int sz() { return z2 - z1 + 1; }
    }

    /** Un lieu pose sur une map : son coin bas, sa taille (celle de sa decoupe). */
    public record Placed(String name, String world, int x, int y, int z, int sx, int sy, int sz) {
        boolean contains(Location l) {
            return l.getWorld().getName().equals(world) && l.getBlockX() >= x && l.getBlockX() < x + sx && l.getBlockZ() >= z && l.getBlockZ() < z + sz
                    && l.getBlockY() >= y && l.getBlockY() < y + sy;
        }
    }

    private final CrossfightPlugin plugin;
    private final List<Placed> placed = new ArrayList<>();
    /** Une pose est en cours : une seule a la fois. */
    private boolean working;
    /** La boite du lieu en cours de pose (rien n'y tombe au sol), ou null. */
    private Placed posing;
    /** Les blocs precieux qu'un joueur a poses dans un lieu : ils sont a lui, et se ramassent. */
    private final Set<Location> planted = new HashSet<>();
    /** Change quand on abandonne ce qui est en cours (une nouvelle map) : les poses lancees avant s'arretent. */
    private int run;

    // Le lieu qu'un admin attend (/cf test <lieu>) : il passe devant les autres et se pose plus vite.
    /** Le nom du lieu attendu, ou null. */
    private String urgent;
    /** Ceux qui l'attendent : appeles avec le lieu pose, ou (lieu null) avec la raison de l'echec. */
    private final Map<java.util.UUID, java.util.function.BiConsumer<Placed, String>> waiting = new java.util.LinkedHashMap<>();
    /** Vrai si le lieu attendu a change de place (il etait hors de la bordure) : Anna et les bornes sont a refaire. */
    private boolean urgentMoved;
    /** Le lieu en cours de pose (des sa lecture), ou null. */
    private String current;
    /** L'avancement de la copie en cours : chunks faits a son debut, faits, a faire, et l'heure de son debut. */
    private int pasteFrom, pasteDone, pasteTotal;
    private long pasteSince;
    /** Change a chaque pose lancee, et quand la lecture d'un lieu est abandonnee pour le lieu attendu : elle s'arrete. */
    private int reading;
    /**
     * Les anciens emplacements des lieux reposes ailleurs (structures.anciennes.<monde>) : leur copie reste sur la map.
     * Aucun lieu n'est pose dessus et leurs blocs precieux ne lachent toujours rien, mais ce ne sont plus des lieux
     * (ni quete, ni faille, ni annonce).
     */
    private final List<Placed> olds = new ArrayList<>();

    public Structures(CrossfightPlugin plugin) {
        this.plugin = plugin;
        folder().mkdirs();
        reload();
    }

    private File folder() { return new File(plugin.getDataFolder(), "structures"); }

    private boolean enabled() { return plugin.getConfig().getBoolean("structures.enabled", true); }

    public boolean working() { return working; }

    /** Abandonne la pose en cours (la map change) : elle reprendra, ou une autre commencera, au prochain scatter. */
    public void abort() {
        run++;
        working = false;
        posing = null;
        current = null;
        pasteTotal = 0;
        planted.clear();
        skipped.clear();
        fail("la map a changé");
    }

    /** Le nom d'un lieu tel qu'on l'annonce : son titre, ou "beacon_academy" -> "Beacon academy". */
    public String title(String name) {
        // un nom donne dans la configuration (structures.noms), ou celui que le plugin donne a ce lieu
        String own = plugin.getConfig().getString("structures.noms." + name, name.equals(Headquarters.PLACE) ? "Quartier général" : null);
        if (own != null && !own.isBlank()) return own;
        Sheet s = sheet(name);
        if (s != null && !s.title().isEmpty()) return s.title();
        String t = name.replace('_', ' ');
        return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    /** Les lieux entierement poses sur cette map. */
    public List<Placed> finished(World w) {
        List<Placed> out = new ArrayList<>();
        for (Placed p : placed(w)) if (plugin.getConfig().getBoolean(key(w, p.name()) + ".finie", false)) out.add(p);
        return out;
    }

    // ------------------------------------------------------------------ Ancrages et Echos

    /**
     * Les deux sortes de lieux. Un Ancrage porte une mecanique centrale du jeu : il est sur toutes les maps, et son
     * privilege se tient par equipes. Un Echo donne un avantage dont on peut se passer : seuls quelques-uns, tires au
     * sort, sont sur chaque map, et sa quete comme son privilege sont a chaque joueur. Les Echos sont ceux que nomme
     * structures.echos ; tout autre lieu est un Ancrage.
     */
    public boolean echo(String name) {
        // Forest of Hope etait un Echo avant de porter les Pikmin : une liste d'avant le nomme encore, sans que personne l'ait choisi.
        if ("forest_of_hope".equals(name) && !plugin.getConfig().getBoolean("structures.forest-of-hope-en-echo", false)) return false;
        return plugin.getConfig().getStringList("structures.echos").contains(name);
    }

    /** Combien d'Echos une map recoit : la regle "echos", ou (-1) un nombre compte d'apres le rayon de la bordure. */
    public int echoCount() {
        int fixed = plugin.game().rules().value("echos");
        if (fixed >= 0) return fixed;
        int border = plugin.game().rules().value("bordure");
        return border < 650 ? 0 : border < 775 ? 1 : border < 925 ? 2 : border < 1125 ? 3 : border < 1325 ? 4 : border < 1500 ? 5 : 6;
    }

    /**
     * Les Echos de cette map, tires au sort une fois pour toutes a sa creation (structures.tirage.<monde>), parmi ceux
     * qui ont un dossier et une quete. Un Echo deja pose sur la map (une map d'avant le tirage) y reste.
     */
    public List<String> drawn(World w) {
        String path = "structures.tirage." + w.getName();
        if (plugin.getConfig().isList(path)) return plugin.getConfig().getStringList(path);
        List<String> pool = new ArrayList<>();
        for (Sheet s : sheets()) if (echo(s.name()) && !ComingSoon.hiddenPlace(s.name()) && Quests.QUESTS.containsKey(s.name()) && unusable(s) == null) pool.add(s.name());
        Collections.shuffle(pool);
        List<String> out = new ArrayList<>(pool.subList(0, Math.min(pool.size(), echoCount())));
        Collections.sort(out);
        plugin.getConfig().set(path, out);
        plugin.saveConfig();
        List<String> titles = new ArrayList<>();
        for (String n : out) titles.add(title(n));
        plugin.getLogger().info("Echos de la map " + w.getName() + " : " + (out.isEmpty() ? "aucun" : String.join(", ", titles)) + ".");
        return out;
    }

    /**
     * Vrai si ce lieu a sa place sur cette map : un Ancrage, un Echo tire au sort, ou un lieu qui y est deja. Un lieu
     * coming soon (game/ComingSoon.java) n'en a pas : il n'est pas dans la 1.0, il n'est donc pas pose.
     */
    public boolean inPlay(World w, String name) {
        if (ComingSoon.hiddenPlace(name)) return false;
        return !echo(name) || find(w, name) != null || drawn(w).contains(name);
    }

    /** Les lieux de cette map : les Ancrages et les Echos tires au sort. */
    public List<Sheet> sheets(World w) {
        List<Sheet> out = sheets();
        out.removeIf(s -> !inPlay(w, s.name()));
        return out;
    }

    /**
     * Combien peuvent garder le privilege de ce lieu (0 : autant qu'on veut). Un Ancrage : des equipes, la regle
     * "equipes-par-ancrage", ou (0) une equipe sur six et demie, une au moins. Un Echo : des joueurs, la regle
     * "joueurs-par-echo", ou (0) trois joueurs sur dix, deux au moins. Equipes et joueurs sont ceux de la partie.
     */
    public int seats(String name) {
        int teams = 0, players = 0;
        for (com.kiokouwhite.crossfight.team.Team t : plugin.teams().all()) if (!t.members().isEmpty()) { teams++; players += t.members().size(); }
        if (echo(name)) {
            int fixed = plugin.game().rules().value("joueurs-par-echo");
            return fixed > 0 ? fixed : Math.max(2, (int) Math.round(players * 0.3));
        }
        int fixed = plugin.game().rules().value("equipes-par-ancrage");
        return fixed > 0 ? fixed : Math.max(1, (int) Math.round(teams / 6.5));
    }

    // ------------------------------------------------------------------ les fiches

    /** Les lieux disponibles sur ce serveur (un dossier et sa fiche chacun). */
    public List<Sheet> sheets() {
        List<Sheet> out = new ArrayList<>();
        Set<String> names = new java.util.TreeSet<>();
        File[] dirs = folder().listFiles(File::isDirectory);
        if (dirs == null) return out;
        for (File d : dirs) {
            if (holds(d)) { names.add(d.getName()); continue; }
            File[] inner = d.listFiles(File::isDirectory);
            if (inner != null) for (File e : inner) if (holds(e)) names.add(e.getName());
        }
        for (String name : names) {
            Sheet s = sheet(name);
            if (s != null) out.add(s);
        }
        return out;
    }

    /**
     * Le dossier d'un lieu : structures/&lt;nom&gt;. Une archive decompressee "dans un dossier a son nom" laisse souvent
     * un dossier de trop (structures/jouki/jouki/...) : un lieu range un cran plus bas est trouve aussi.
     */
    public File home(String name) {
        File direct = new File(folder(), name);
        if (holds(direct)) return direct;
        File[] dirs = folder().listFiles(File::isDirectory);
        if (dirs != null) for (File d : dirs) {
            File inner = new File(d, name);
            if (holds(inner)) return inner;
        }
        return direct;
    }

    /** Vrai si ce dossier est celui d'un lieu : il a sa fiche, ou au moins son monde. */
    private static boolean holds(File dir) {
        return new File(dir, "structure.yml").isFile() || new File(dir, "monde/level.dat").isFile();
    }

    /** Pour un admin : pourquoi cette map n'a aucun lieu, et quoi faire (en MiniMessage). Null si elle en a. */
    public String advice(World w) {
        if (!placed(w).isEmpty()) return null;
        if (!enabled()) return "les lieux sont desactives (<white>structures.enabled<gray> dans config.yml).";
        int count = sheets().size();
        if (count == 0) return "aucun lieu n'est installe sur ce serveur. Ils ne sont pas dans le plugin : decompresse leurs archives dans "
                + "<white>plugins/CrossfightUHC/structures/<gray> (un dossier par lieu, avec <white>structure.yml<gray> et <white>monde/<gray>), puis <white>/cf structure disperser<gray>.";
        if (working) return "la pose des lieux commence : ils apparaissent sur la carte un par un.";
        return count + " lieu(x) installe(s), aucun pose sur cette map : <white>/cf structure disperser<gray> les pose (<white>/cf structure liste<gray> pour le detail).";
    }

    /**
     * Les fiches deja lues : {la fiche, la date de son fichier, l'heure ou on l'a regardee}. La carte demande le titre
     * de chaque lieu a chaque tick : le fichier n'est relu que s'il a change, et regarde toutes les deux secondes au plus.
     */
    private final Map<String, Object[]> read = new HashMap<>();

    public Sheet sheet(String name) {
        long now = System.currentTimeMillis();
        Object[] known = read.get(name);
        if (known != null && now - (long) known[2] < 2000) return (Sheet) known[0];
        File index = new File(home(name), "structure.yml");
        long stamp = name.matches("[a-z0-9_]+") && index.isFile() ? index.lastModified() : -1;
        if (known != null && (long) known[1] == stamp) { known[2] = now; return (Sheet) known[0]; }
        Sheet s = stamp < 0 ? null : load(name);
        read.put(name, new Object[]{s, stamp, now});
        return s;
    }

    /** Vrai si ce lieu est une ile volante, posee au-dessus d'un gouffre (pose: gouffre dans sa fiche). */
    public boolean floating(Placed p) {
        Sheet s = sheet(p.name());
        return s != null && s.floating();
    }

    /** La hauteur du terrain au bord du gouffre d'une ile volante. */
    public int rim(Placed p) {
        return plugin.getConfig().getInt("structures.posees." + p.world() + "." + p.name() + ".bord", 64);
    }

    /** Le niveau du sol d'un lieu pose, la ou l'on marche (le bas de sa boite, si sa fiche n'est plus la). */
    public int level(Placed p) {
        String path = "structures.posees." + p.world() + "." + p.name() + ".niveau";
        if (plugin.getConfig().isInt(path)) return plugin.getConfig().getInt(path);
        Sheet s = sheet(p.name());
        return s != null ? p.y() + (s.ground() - s.y1()) : p.y();
    }

    private Sheet load(String name) {
        File dir = home(name);
        File index = new File(dir, "structure.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(index);
        List<Integer> b = y.getIntegerList("boite");
        if (b.size() != 6) return null;
        int x1 = Math.min(b.get(0), b.get(3)), y1 = Math.min(b.get(1), b.get(4)), z1 = Math.min(b.get(2), b.get(5));
        int x2 = Math.max(b.get(0), b.get(3)), y2 = Math.max(b.get(1), b.get(4)), z2 = Math.max(b.get(2), b.get(5));
        List<Integer> heart = y.getIntegerList("coeur");
        return new Sheet(name, dir, worldName(name), x1, y1, z1, x2, y2, z2, y.getInt("sol", y1),
                heart.size() == 2 ? heart.get(0) : (x1 + x2) / 2, heart.size() == 2 ? heart.get(1) : (z1 + z2) / 2,
                y.getString("sous-sol", "garde").equals("creuse"), y.getString("pose", "").equals("gouffre"), y.getString("titre", ""), y.getString("auteur", ""), y.getString("source", ""));
    }

    /**
     * Depuis Paper 26, chaque monde vit dans world/dimensions/<espace>/<nom>. Le monde d'origine d'un lieu y est
     * range sous la cle crossfight:lieu_<nom> (son nom pour le serveur en decoule).
     */
    public static org.bukkit.NamespacedKey worldKey(String name) {
        return new org.bukkit.NamespacedKey("crossfight", "lieu_" + name);
    }

    public static String worldName(String name) {
        return worldKey(name).asString();
    }

    /** Le dossier ou le serveur range un monde de cette cle. */
    public static File dimension(org.bukkit.NamespacedKey key) {
        return Bukkit.getServer().getLevelDirectory().resolve("dimensions").resolve(key.getNamespace()).resolve(key.getKey()).toFile();
    }

    /**
     * Les regions d'un lieu a importer, ou null s'il n'y a rien de neuf : son dossier monde/ (tel qu'on le decompresse),
     * ou bien la ou un Paper 26 l'a deja deplace de lui-meme (world/dimensions/minecraft/plugins/...), avant cette version.
     */
    private static File pending(String name, File dir) {
        File mine = new File(dir, "monde");
        if (new File(mine, "region").isDirectory()) return mine;
        String rel = Bukkit.getWorldContainer().getAbsoluteFile().toPath().normalize().relativize(mine.getAbsoluteFile().toPath().normalize())
                .toString().replace('\\', '/').toLowerCase(java.util.Locale.ROOT);
        File moved = Bukkit.getServer().getLevelDirectory().resolve("dimensions").resolve("minecraft").resolve(rel).toFile();
        return new File(moved, "region").isDirectory() ? moved : null;
    }

    /**
     * Range le monde d'un lieu la ou Paper 26 le cherche : ses dossiers region et entities sont deplaces (pas copies,
     * pour ne pas doubler la place prise) dans world/dimensions/crossfight/lieu_<nom>, en remplacant l'ancien. Le
     * level.dat reste dans monde/, pour savoir de quelle version vient le monde. Rend faux si le deplacement echoue.
     */
    private boolean install(String name, File dir) {
        File from = pending(name, dir);
        if (from == null) return true;
        File to = dimension(worldKey(name));
        try {
            for (String sub : List.of("region", "entities", "poi")) {
                File src = new File(from, sub), dst = new File(to, sub);
                if (!src.isDirectory()) continue;
                if (dst.exists()) erase(dst);
                java.nio.file.Files.createDirectories(to.toPath());
                java.nio.file.Files.move(src.toPath(), dst.toPath());
            }
            plugin.getLogger().info("Lieu " + name + " : son monde est range dans " + to.getPath() + ".");
            return true;
        } catch (IOException ex) {
            plugin.getLogger().warning("Lieu " + name + " : son monde n'a pas pu etre range dans " + to.getPath() + " : " + ex);
            return false;
        }
    }

    private static void erase(File dir) throws IOException {
        try (var files = java.nio.file.Files.walk(dir.toPath())) {
            for (var p : files.sorted(java.util.Comparator.reverseOrder()).toList()) java.nio.file.Files.delete(p);
        }
    }

    /**
     * Pourquoi ce dossier de monde ne doit pas etre charge, ou null s'il peut l'etre. Paper arrete le serveur plutot
     * que de lire un chunk enregistre par une version de Minecraft plus recente que la sienne : un monde venu d'une
     * version plus recente est refuse ici, avant. (tools/lieu.py sait le ramener a la version du serveur.)
     */
    @SuppressWarnings("deprecation")
    public String refusal(File worldDir) {
        int made = dataVersion(new File(worldDir, "level.dat")), ours = Bukkit.getUnsafe().getDataVersion();
        return made > ours ? "il vient d'une version de Minecraft plus recente que ce serveur (donnees " + made + " > " + ours
                + ") ; a preparer avec tools/lieu.py --serveur " + ours : null;
    }

    /** Le numero de version des donnees d'un monde, lu dans son level.dat (-1 si on ne le trouve pas). */
    private static int dataVersion(File levelDat) {
        final byte[] mark = {3, 0, 11, 'D', 'a', 't', 'a', 'V', 'e', 'r', 's', 'i', 'o', 'n'};
        try (var in = new java.util.zip.GZIPInputStream(new java.io.FileInputStream(levelDat))) {
            byte[] all = in.readAllBytes();
            int best = -1;
            search:
            for (int i = 0; i + mark.length + 4 <= all.length; i++) {
                for (int k = 0; k < mark.length; k++) if (all[i + k] != mark[k]) continue search;
                int at = i + mark.length;
                best = Math.max(best, ((all[at] & 255) << 24) | ((all[at + 1] & 255) << 16) | ((all[at + 2] & 255) << 8) | (all[at + 3] & 255));
            }
            return best;
        } catch (IOException | RuntimeException ex) {
            return -1;
        }
    }

    /**
     * Copie un cadre ou un tableau. Depuis Minecraft 26, l'instantane d'une entite accrochee ne garde aucune de ses
     * donnees propres : ni le bloc auquel elle est accrochee (block_pos), ni son sens, ni l'objet et la rotation d'un
     * cadre, ni le motif d'un tableau. Le bloc est remis dans ses donnees, decale comme le reste du lieu ; le reste est
     * remis avant d'ajouter la copie au monde. Sans cela, un cadre arrive tourne vers le bas et vide, et tombe au sol.
     */
    private static Entity copyHanging(Hanging h, Location to, int dx, int dy, int dz) {
        int[] b = blockPos(h);
        // Le jeu refuse aussi un bloc d'accroche a plus de 16 blocs de la position : on donne les deux.
        String pos = "block_pos:[I;" + (b[0] + dx) + "," + (b[1] + dy) + "," + (b[2] + dz) + "],Pos:[" + to.getX() + "d," + to.getY() + "d," + to.getZ() + "d]";
        String data = h.createSnapshot().getAsString();
        data = data.replaceAll("(?<![A-Za-z_.])(block_pos|Pos):\\s*\\[[^\\]]*\\],?", "").replaceAll(",\\s*}$", "}");
        data = data.substring(0, data.lastIndexOf('}')) + (data.trim().equals("{}") ? "" : ",") + pos + "}";
        // Cree sans etre pose : poser a une position (createEntity(Location)) recalcule le bloc d'accroche depuis le
        // centre, ce qui decale d'un bloc un tableau de largeur ou de hauteur paire.
        Entity made = Bukkit.getEntityFactory().createEntitySnapshot(data).createEntity(to.getWorld());
        if (made instanceof org.bukkit.entity.Painting copy && h instanceof org.bukkit.entity.Painting from) copy.setArt(from.getArt(), true);
        if (made instanceof Hanging copy) copy.setFacingDirection(h.getFacing(), true);
        if (made instanceof org.bukkit.entity.ItemFrame copy && h instanceof org.bukkit.entity.ItemFrame from) {
            copy.setItem(from.getItem(), false);
            copy.setRotation(from.getRotation());
            copy.setItemDropChance(from.getItemDropChance());
            copy.setVisible(from.isVisible());
            copy.setFixed(from.isFixed());
        }
        return to.getWorld().addEntity(made);
    }

    /** Le bloc d'accroche d'un cadre ou d'un tableau, retrouve depuis son centre comme le fait le jeu. */
    static int[] blockPos(Hanging h) {
        Location c = h.getLocation();
        org.bukkit.block.BlockFace f = h.getFacing();
        double x = c.getX() + f.getModX() * 0.46875, y = c.getY(), z = c.getZ() + f.getModZ() * 0.46875;
        if (h instanceof org.bukkit.entity.Painting p && f.getModY() == 0) {
            double w = p.getArt().getBlockWidth() % 2 == 0 ? 0.5 : 0, hgt = p.getArt().getBlockHeight() % 2 == 0 ? 0.5 : 0;
            // Le cote "anti-horaire" de la face, vers lequel le jeu decale un tableau de largeur paire.
            org.bukkit.block.BlockFace ccw = switch (f) { case NORTH -> org.bukkit.block.BlockFace.WEST; case WEST -> org.bukkit.block.BlockFace.SOUTH;
                case SOUTH -> org.bukkit.block.BlockFace.EAST; default -> org.bukkit.block.BlockFace.NORTH; };
            x -= ccw.getModX() * w; z -= ccw.getModZ() * w; y -= hgt;
        } else if (f.getModY() != 0) {
            y += f.getModY() * 0.46875;
        }
        return new int[]{(int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)};
    }

    /** Pourquoi le monde d'origine de ce lieu ne peut pas servir (absent, ou trop recent pour le serveur), ou null. */
    public String unusable(Sheet s) {
        return unusable(s.name(), s.folder());
    }

    public String unusable(String name, File dir) {
        if (Bukkit.getWorld(worldKey(name)) != null) return null;
        File level = new File(dir, "monde");
        String no = new File(level, "level.dat").isFile() ? refusal(level) : null;
        if (no != null) return no;
        if (pending(name, dir) != null || new File(dimension(worldKey(name)), "region").isDirectory()) return null;
        return "il est introuvable (ni " + new File(dir, "monde/region").getPath() + ", ni " + dimension(worldKey(name)).getPath() + ")";
    }

    /** Charge le monde d'origine d'un lieu (ou le rend, s'il l'est deja) : rien n'y vit, rien n'y pousse. */
    public World source(Sheet s) {
        return source(s.name(), s.folder());
    }

    public World source(String name, File dir) {
        World w = Bukkit.getWorld(worldKey(name));
        if (w != null) return w;
        String no = unusable(name, dir);
        if (no != null) { plugin.getLogger().warning("Lieu " + name + " : son monde n'est pas charge, " + no + "."); return null; }
        if (!install(name, dir)) return null;
        w = WorldCreator.ofKey(worldKey(name)).generator(new ArenaWorlds.VoidGenerator())
                .keepSpawnLoaded(net.kyori.adventure.util.TriState.FALSE).createWorld();
        if (w == null) return null;
        w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        w.setGameRule(GameRule.DO_FIRE_TICK, false);
        w.setGameRule(GameRule.RANDOM_TICK_SPEED, 0);
        w.setGameRule(GameRule.MOB_GRIEFING, false);
        return w;
    }

    /** Ecrit (ou reecrit) la fiche d'un lieu dont le monde est deja dans son dossier. */
    public boolean define(String name, int x1, int y1, int z1, int x2, int y2, int z2, int ground, int heartX, int heartZ, boolean carve, String title) {
        File dir = home(name);
        if (!name.matches("[a-z0-9_]+") || !new File(dir, "monde/level.dat").isFile()) return false;
        File index = new File(dir, "structure.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(index);
        y.set("boite", List.of(x1, y1, z1, x2, y2, z2));
        y.set("sol", ground);
        y.set("coeur", List.of(heartX, heartZ));
        y.set("sous-sol", carve ? "creuse" : "garde");
        if (!title.isEmpty()) y.set("titre", title);
        try { y.save(index); } catch (IOException ex) { plugin.getLogger().warning("Fiche de " + name + " non ecrite : " + ex); return false; }
        read.remove(name);
        return true;
    }

    /** Les lieux poses sur les maps (lus dans config.yml). */
    private void reload() {
        placed.clear();
        olds.clear();
        var former = plugin.getConfig().getConfigurationSection("structures.anciennes");
        if (former != null) for (String world : former.getKeys(false)) for (String line : former.getStringList(world)) {
            String[] v = line.trim().split("\\s+");
            if (v.length != 7) continue;
            try {
                olds.add(new Placed(v[0], world, Integer.parseInt(v[1]), Integer.parseInt(v[2]), Integer.parseInt(v[3]), Integer.parseInt(v[4]), Integer.parseInt(v[5]), Integer.parseInt(v[6])));
            } catch (NumberFormatException ignored) { }
        }
        var worlds = plugin.getConfig().getConfigurationSection("structures.posees");
        if (worlds == null) return;
        for (String world : worlds.getKeys(false)) {
            var names = worlds.getConfigurationSection(world);
            if (names == null) continue;
            for (String name : names.getKeys(false)) {
                List<Integer> v = names.getIntegerList(name + ".boite");
                if (v.size() == 6) placed.add(new Placed(name, world, v.get(0), v.get(1), v.get(2), v.get(3), v.get(4), v.get(5)));
            }
        }
    }

    public List<Placed> placed(World w) {
        List<Placed> out = new ArrayList<>();
        for (Placed p : placed) if (p.world().equals(w.getName())) out.add(p);
        return out;
    }

    private Placed find(World w, String name) {
        for (Placed p : placed) if (p.world().equals(w.getName()) && p.name().equals(name)) return p;
        return null;
    }

    private String key(World w, String name) { return "structures.posees." + w.getName() + "." + name; }

    /** Ce lieu est repose ailleurs : son ancien emplacement est retenu (le decor y reste). L'appelant enregistre config.yml. */
    private void retire(Placed old) {
        olds.add(old);
        List<String> lines = new ArrayList<>(plugin.getConfig().getStringList("structures.anciennes." + old.world()));
        lines.add(old.name() + " " + old.x() + " " + old.y() + " " + old.z() + " " + old.sx() + " " + old.sy() + " " + old.sz());
        plugin.getConfig().set("structures.anciennes." + old.world(), lines);
    }

    /** Les anciens emplacements des lieux reposes ailleurs sur cette map. */
    private List<Placed> olds(World w) {
        List<Placed> out = new ArrayList<>();
        for (Placed p : olds) if (p.world().equals(w.getName())) out.add(p);
        return out;
    }

    // ------------------------------------------------------------------ la part de chaque lieu

    /**
     * Le plus grand cote qu'un lieu peut occuper sur cette map : structures.taille-max si elle est reglee, sinon une
     * part comptee d'apres la bordure. Les lieux se partagent trois dixiemes de la surface de la map (au-dela, ils
     * ne trouveraient plus tous une place sans se toucher), a parts egales ; un multiple de 16, 64 au moins.
     */
    public int share(World w) {
        int fixed = plugin.getConfig().getInt("structures.taille-max", 0);
        if (fixed > 0) return Math.max(32, fixed);
        int border = plugin.game().rules().value("bordure"), margin = plugin.getConfig().getInt("structures.marge", 60);
        int count = Math.max(1, sheets(w).size());
        // Un disque a moins de place qu'un carre : la part se compte sur le carre qui tient dans son rayon sur.
        double room = plugin.disc().on() ? 2.0 * border * Disc.SAFE / Math.sqrt(2) * 1.15 : 2.0 * border;
        double side = (room - 2 * margin) * Math.sqrt(0.30 / count);
        return Math.max(64, (int) side / 16 * 16);
    }

    /** La decoupe d'un lieu : le rectangle de son monde d'origine qui sera pose, de cote {@code max} au plus, autour de son coeur. */
    private static int[] cut(Sheet s, int max) {
        int wide = Math.min(s.sx(), max), deep = Math.min(s.sz(), max);
        int x = Math.max(s.x1(), Math.min(s.x2() - wide + 1, s.heartX() - wide / 2));
        int z = Math.max(s.z1(), Math.min(s.z2() - deep + 1, s.heartZ() - deep / 2));
        return new int[]{x, z, wide, deep};
    }

    // ------------------------------------------------------------------ la pose

    /** Sous le niveau du terrain, on ne copie pas le lieu plus bas que cela : le reste est le sol de la map. */
    private static final int DEPTH = Socle.DEPTH;

    /**
     * Pose un lieu, recadre a {@code max} blocs de cote au plus, son coin (x, z) aligne sur les chunks. Sa decoupe est
     * d'abord lue en entier dans son monde d'origine : de la vient le socle (game/Socle.java), c'est-a-dire quelle
     * hauteur du lieu se pose au niveau du terrain (la hauteur mediane du terrain sous lui), ce qui est comble
     * dessous, et ce qu'on ne pose pas. Reprend la ou elle s'etait arretee si la pose avait ete interrompue.
     * {@code done} est appele a la fin. Rend faux si la pose n'a pas pu commencer ({@code done} n'est alors pas appele).
     */
    public boolean place(CommandSender to, Sheet s, World w, int atX, int atZ, int max, Runnable done) {
        if (working) { Msg.send(to, "<red>Une pose est deja en cours."); return false; }
        final World from = source(s);
        if (from == null) {
            String no = unusable(s);
            Msg.send(to, "<red>Le monde de " + s.name() + " n'a pas pu etre charge" + (no != null ? " : " + no : "") + ".");
            return false;
        }
        working = true;
        current = s.name();
        pasteTotal = 0;
        final int mine = run, reader = ++reading;
        final int x0 = Math.floorDiv(atX, 16) * 16, z0 = Math.floorDiv(atZ, 16) * 16;
        final Placed before = find(w, s.name());
        final List<Integer> saved = plugin.getConfig().getIntegerList(key(w, s.name()) + ".decoupe");
        final boolean resume = before != null && before.x() == x0 && before.z() == z0 && saved.size() == 2;
        final int[] cut = resume ? new int[]{saved.get(0), saved.get(1), before.sx(), before.sz()} : cut(s, max);
        // Le contour : une tache irreguliere pour un lieu recadre, a peine arrondie pour un lieu pose en entier.
        final int rag = resume ? shape(w, before) : !plugin.getConfig().getBoolean("structures.contour", true) || s.floating() ? 0 : cut[2] < s.sx() || cut[3] < s.sz() ? 2 : 3;
        ragged.put(w.getName() + "/" + s.name(), rag);
        final Placed outline = new Placed(s.name(), w.getName(), x0, 0, z0, cut[2], s.sy(), cut[3]);
        final int minY = Math.max(s.y1(), from.getMinHeight()), maxY = Math.min(s.y2(), from.getMaxHeight() - 1);
        Msg.send(to, "<gray>Lecture de <white>" + s.name() + "</white> : " + cut[2] + " x " + (maxY - minY + 1) + " x " + cut[3] + " blocs...");
        if (maxY < minY) { working = false; current = null; Msg.send(to, "<red>Le lieu " + s.name() + " est hors de son monde d'origine."); return false; }
        Socle.kinds();
        Socle.scan(plugin, from, cut[0], cut[1], cut[2], cut[3], minY, maxY, () -> mine == run && reader == reading, volume -> {
            final boolean[] inside = new boolean[cut[2] * cut[3]];
            for (int z = 0; z < cut[3]; z++) for (int x = 0; x < cut[2]; x++) inside[z * cut[2] + x] = within(w, outline, x0 + x, z0 + z);
            // La decision se calcule hors du fil du serveur : elle parcourt tout le volume.
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                final Socle.Decision dec;
                try {
                    // Une ile volante (pose: gouffre) n'a pas de socle : elle est posee entiere, au-dessus d'un gouffre.
                    dec = s.floating() ? Socle.floating(volume, inside) : Socle.decide(volume, inside, s.ground() - minY);
                    Socle.dump(s.name(), volume, inside, dec, cut[0], cut[1], minY, s.ground() - minY);
                } catch (Throwable ex) {
                    plugin.getLogger().log(java.util.logging.Level.SEVERE, "Lieu " + s.name() + " : socle non calcule", ex);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (mine != run || reader != reading) return;
                        working = false;
                        current = null;
                        skipped.add(s.name());
                        Msg.send(to, "<red>Le lieu " + s.name() + " n'a pas pu etre lu (voir la console).");
                        if (s.name().equals(urgent)) fail("il n'a pas pu être lu (voir la console)");
                        if (done != null) done.run();
                        // Une pose lancee a la main (sans suite) : le lieu qu'un admin attend ne reste pas en plan.
                        else if (urgent != null) scatter(w);
                    });
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (mine != run || reader != reading) return;
                    // Une pose ne reprend la ou elle s'etait arretee que si le socle retient le meme sol qu'alors ; sinon
                    // (pose commencee par une ancienne version) elle recommence, au meme endroit.
                    if (resume && plugin.getConfig().getInt(key(w, s.name()) + ".sol", Integer.MIN_VALUE) == minY + dec.sol) {
                        // Une pose reprise garde le niveau deja retenu.
                        int level = plugin.getConfig().getInt(key(w, s.name()) + ".niveau", before.y() + (s.ground() - s.y1()));
                        paste(to, s, from, w, before, cut[0], cut[1], plugin.getConfig().getInt(key(w, s.name()) + ".avancement", 0), level, minY, volume.h, dec, done);
                        return;
                    }
                    place(to, s, from, w, x0, z0, cut, rag, minY, volume.h, dec, mine, reader, done);
                });
            });
        });
        return true;
    }

    /** La suite de la pose, une fois le socle decide : le niveau du terrain, la boite, puis la copie. */
    private void place(CommandSender to, Sheet s, World from, World w, int x0, int z0, int[] cut, int rag, int minY, int height, Socle.Decision dec, int mine, int reader, Runnable done) {
        // Le niveau du terrain : la mediane de vingt-cinq hauteurs prises sous le lieu, chunks charges sans attendre.
        List<int[]> points = new ArrayList<>();
        for (int i = 0; i < 5; i++) for (int j = 0; j < 5; j++) points.add(new int[]{x0 + (int) ((i + 0.5) * cut[2] / 5.0), z0 + (int) ((j + 0.5) * cut[3] / 5.0)});
        List<CompletableFuture<?>> loads = new ArrayList<>();
        for (int[] p : points) loads.add(w.getChunkAtAsync(p[0] >> 4, p[1] >> 4));
        CompletableFuture.allOf(loads.toArray(new CompletableFuture[0])).whenComplete((v, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (mine != run || reader != reading) return;
            List<Integer> heights = new ArrayList<>();
            for (int[] p : points) heights.add(w.getHighestBlockYAt(p[0], p[1], HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1);
            Collections.sort(heights);
            // La hauteur du lieu (dans son monde) qui vient au niveau du terrain : celle que dit le socle.
            int sol = minY + dec.sol;
            int under = Math.min(sol - s.y1(), DEPTH), over = s.y2() - sol + 1;
            // Sureleve (structures.surelevation, 10 blocs par defaut) : le lieu depasse du terrain, hors du monde. Pas une ile volante.
            final int lift = s.floating() ? 0 : Math.max(0, plugin.getConfig().getInt("structures.surelevation", 10));
            int level = Math.max(w.getMinHeight() + under + 2, Math.min(w.getMaxHeight() - over - 2, heights.get(heights.size() / 2) + lift));
            Placed box = new Placed(s.name(), w.getName(), x0, level - (sol - s.y1()), z0, cut[2], s.sy(), cut[3]);
            // Repose ailleurs : l'ancienne copie reste sur la map, son emplacement est retenu (rien d'autre n'y sera pose).
            Placed old = find(w, s.name());
            if (old != null && (old.x() != box.x() || old.z() != box.z())) retire(old);
            placed.removeIf(p -> p.world().equals(w.getName()) && p.name().equals(s.name()));
            placed.add(box);
            plugin.getConfig().set(key(w, s.name()) + ".boite", List.of(box.x(), box.y(), box.z(), box.sx(), box.sy(), box.sz()));
            plugin.getConfig().set(key(w, s.name()) + ".decoupe", List.of(cut[0], cut[1]));
            plugin.getConfig().set(key(w, s.name()) + ".niveau", level);
            plugin.getConfig().set(key(w, s.name()) + ".surelevation", lift);
            // (une ile volante : la hauteur du terrain au bord de son gouffre)
            plugin.getConfig().set(key(w, s.name()) + ".bord", s.floating() ? heights.get(heights.size() / 2) : null);
            plugin.getConfig().set(key(w, s.name()) + ".sol", sol);
            plugin.getConfig().set(key(w, s.name()) + ".avancement", 0);
            plugin.getConfig().set(key(w, s.name()) + ".contour", rag);
            plugin.getConfig().set(key(w, s.name()) + ".finie", false);
            // Son decor garni est marque a la copie (DECOR) : pas besoin de le chercher apres coup (decorOfOldPlaces).
            plugin.getConfig().set(key(w, s.name()) + ".decor-marque", true);
            plugin.saveConfig();
            paste(to, s, from, w, box, cut[0], cut[1], 0, level, minY, height, dec, done);
        }));
    }

    /** La roche du socle : de la pierre, veinee d'andesite et de pierre taillee, toujours la meme au meme endroit. */
    private static Material rock(int x, int y, int z) {
        int h = Math.floorMod((x * 73856093) ^ (y * 19349663) ^ (z * 83492791), 12);
        return h < 2 ? Material.ANDESITE : h == 2 ? Material.COBBLESTONE : Material.STONE;
    }

    /** Le bloc d'un sol repris par le socle (un slab double redevient un bloc plein). */
    private static BlockData floor(short id) {
        BlockData data = Material.values()[id & (Socle.DOUBLE - 1)].createBlockData();
        if ((id & Socle.DOUBLE) != 0 && data instanceof org.bukkit.block.data.type.Slab slab) slab.setType(org.bukkit.block.data.type.Slab.Type.DOUBLE);
        return data;
    }

    /**
     * Copie le lieu dans la map, chunk par chunk, a partir du {@code start}-ieme. ({@code srcX}, {@code srcZ}) est le
     * coin, dans le monde d'origine, de la decoupe posee.
     */
    private void paste(CommandSender to, Sheet s, World from, World w, Placed box, int srcX, int srcZ, int start, int level, int volY, int volH, Socle.Decision dec, Runnable done) {
        final int cx0 = box.x() >> 4, cz0 = box.z() >> 4, nx = ((box.x() + box.sx() - 1) >> 4) - cx0 + 1, nz = ((box.z() + box.sz() - 1) >> 4) - cz0 + 1;
        final int mine = run;
        final boolean whole = box.sx() == s.sx() && box.sz() == s.sz();
        posing = box;
        pasteFrom = pasteDone = start;
        pasteTotal = nx * nz;
        pasteSince = System.currentTimeMillis();
        Msg.send(to, "<yellow>Pose de <white>" + s.name() + "</white> en " + box.x() + " " + level + " " + box.z() + " : " + box.sx() + " x " + box.sz() + " blocs"
                + (whole ? "" : " (recadre, sur " + s.sx() + " x " + s.sz() + ")") + ", " + (nx * nz) + " chunks. <gray>Socle : " + dec.note + ".");
        new Object() {
            int column = start, waited = 0;
            /** Les chunks du monde d'origine gardes charges (avec leurs entites) tant qu'on en a besoin. */
            final Map<Long, Chunk> held = new HashMap<>();
            /** Les blocs que le lieu pose sous le niveau du sol, dans le chunk en cours : le comblement n'y touche pas. */
            final Set<Long> own = new HashSet<>();

            void next() {
                if (!plugin.isEnabled() || mine != run) { release(Integer.MAX_VALUE); return; }
                if (column >= nx * nz) { finish(); return; }
                // Un admin attend un autre lieu (/cf test <lieu>) : cette pose lui cede la place. Son avancement est note,
                // elle reprendra la ou elle en est, apres lui.
                if (urgent != null && !urgent.equals(s.name())) {
                    plugin.getConfig().set(key(w, s.name()) + ".avancement", column);
                    plugin.saveConfig();
                    release(Integer.MAX_VALUE);
                    working = false;
                    posing = null;
                    current = null;
                    pasteTotal = 0;
                    Msg.send(to, "<gray>Pose de <white>" + s.name() + "</white> mise en pause : <white>" + urgent + "</white> passe devant.");
                    scatter(w);
                    return;
                }
                // Le lieu attendu va plus vite : plus de chunks par tranche (structures.tranche-test).
                final int batch = Rush.batch(s.name().equals(urgent), BATCH, plugin.getConfig().getInt("structures.tranche-test", Rush.FAST));
                final int first = column, last = Math.min(nx * nz, column + batch);
                List<CompletableFuture<Chunk>> sources = new ArrayList<>();
                List<CompletableFuture<?>> loads = new ArrayList<>();
                for (int c = first; c < last; c++) {
                    int tx = (cx0 + c / nz) << 4, tz = (cz0 + c % nz) << 4;
                    loads.add(w.getChunkAtAsync(tx >> 4, tz >> 4));
                    int ax = srcX + Math.max(tx, box.x()) - box.x(), bx = srcX + Math.min(tx + 15, box.x() + box.sx() - 1) - box.x();
                    int az = srcZ + Math.max(tz, box.z()) - box.z(), bz = srcZ + Math.min(tz + 15, box.z() + box.sz() - 1) - box.z();
                    for (int sx = ax >> 4; sx <= bx >> 4; sx++) for (int sz = az >> 4; sz <= bz >> 4; sz++) {
                        CompletableFuture<Chunk> f = from.getChunkAtAsync(sx, sz);
                        sources.add(f);
                        loads.add(f);
                    }
                }
                CompletableFuture.allOf(loads.toArray(new CompletableFuture[0])).whenComplete((v, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!plugin.isEnabled() || mine != run) { release(Integer.MAX_VALUE); return; }
                    // Les chunks d'origine restent charges, et l'on attend leurs entites (le decor) : deux secondes au plus.
                    boolean ready = true;
                    for (CompletableFuture<Chunk> f : sources) {
                        Chunk c = f.getNow(null);
                        if (c == null) continue;
                        if (held.putIfAbsent(Chunk.getChunkKey(c.getX(), c.getZ()), c) == null) c.addPluginChunkTicket(plugin);
                        if (!c.isEntitiesLoaded()) ready = false;
                    }
                    if (!ready && waited++ < 20) { Bukkit.getScheduler().runTaskLater(plugin, this::next, 2L); return; }
                    waited = 0;
                    Map<Long, ChunkSnapshot> snapshots = new HashMap<>();
                    for (int c = first; c < last; c++) chunk(cx0 + c / nz, cz0 + c % nz, snapshots);
                    column = last;
                    pasteDone = column;
                    if (column % 32 < batch || column == nx * nz) { plugin.getConfig().set(key(w, s.name()) + ".avancement", column); plugin.saveConfig(); }
                    release((srcX + (((cx0 + column / nz) << 4) - box.x()) >> 4) - 2);
                    Bukkit.getScheduler().runTaskLater(plugin, this::next, 1L);
                }));
            }

            /** Relache les chunks d'origine dont on n'a plus besoin (ceux a l'ouest de {@code before}). */
            void release(int before) {
                held.values().removeIf(c -> {
                    if (c.getX() >= before) return false;
                    c.removePluginChunkTicket(plugin);
                    return true;
                });
            }

            /** Vrai si cette colonne de la boite n'est pas posee : hors du contour du lieu, ou ecartee par le socle. */
            boolean out(int x, int z) {
                return !within(w, box, x, z) || dec.skip[(z - box.z()) * box.sx() + (x - box.x())];
            }

            /** Un chunk de la map : la part du lieu qui y tombe. */
            void chunk(int tcx, int tcz, Map<Long, ChunkSnapshot> snapshots) {
                final int xa = Math.max(tcx << 4, box.x()), xb = Math.min((tcx << 4) + 15, box.x() + box.sx() - 1);
                final int za = Math.max(tcz << 4, box.z()), zb = Math.min((tcz << 4) + 15, box.z() + box.sz() - 1);
                final int dx = box.x() - srcX, dy = box.y() - s.y1(), dz = box.z() - srcZ;
                // 1. Le decor d'une pose precedente au meme endroit (une pose interrompue, puis reprise) est retire ; le
                // terrain est degage au-dessus du niveau du sol : buttes, arbres.
                // Les poissons et les calmars de l'eau que le lieu recouvre aussi : pris dans ses blocs, ils mourraient en
                // laissant leur poisson cru au sol.
                for (Entity e : w.getNearbyEntities(new BoundingBox(xa, w.getMinHeight(), za, xb + 1, box.y() + box.sy(), zb + 1)))
                    if ((decor(e) && e.getY() >= box.y()) || e instanceof org.bukkit.entity.WaterMob) e.remove();
                for (int x = xa; x <= xb; x++) for (int z = za; z <= zb; z++) {
                    if (out(x, z)) continue;
                    // (la surface du monde, herbes et feuilles mortes comprises : sinon elles restent en l'air ; et une case
                    // de plus, pour ce qui est pose sur le plus haut bloc)
                    int top = Math.min(w.getMaxHeight() - 1, w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE) + 1);
                    for (int y = level; y <= top; y++) { Block b = w.getBlockAt(x, y, z); if (!b.getType().isAir()) b.setType(Material.AIR, false); }
                }
                // 2. Les blocs, copies tels quels, sans mise a jour. Au-dessus du niveau, tout le lieu, vide compris. Sous
                // le niveau, ce que le lieu laisse vide ne remplace rien, sauf la ou le socle dit de creuser (un creux a
                // ciel ouvert). Les cases que le socle donne au sol (le vide sous le lieu) ne sont pas copiees.
                own.clear();
                final int minY = Math.max(s.y1(), from.getMinHeight()), maxY = Math.min(s.y2(), from.getMaxHeight() - 1);
                final int cells = box.sx() * box.sz();
                for (int x = xa; x <= xb; x++) for (int z = za; z <= zb; z++) {
                    if (out(x, z)) continue;
                    final int sx = x - dx, sz = z - dz, n = (z - box.z()) * box.sx() + (x - box.x());
                    final int dig = s.carve() ? Integer.MIN_VALUE : dec.dig[n] + volY + dy, cap = dec.capY[n] < 0 ? Integer.MIN_VALUE : dec.capY[n] + volY + dy;
                    ChunkSnapshot snap = snapshots.computeIfAbsent(Chunk.getChunkKey(sx >> 4, sz >> 4), k -> from.getChunkAt(sx >> 4, sz >> 4).getChunkSnapshot(false, false, false, false));
                    for (int y = minY; y <= maxY; y++) {
                        int ty = y + dy;
                        // Plus bas que douze blocs sous le niveau, c'est le sol de la map : on n'y copie rien.
                        // (sauf le fond d'un creux, juste dessous).
                        if ((ty < level - DEPTH && ty != dig - 1) || ty <= w.getMinHeight() || ty >= w.getMaxHeight()) continue;
                        // Au-dessus du niveau, une tranche de seize blocs entierement vide est sautee d'un coup.
                        if (ty >= level && (y & 15) == 0 && y + 15 <= maxY && (cap < ty || cap > ty + 15) && snap.isSectionEmpty((y - from.getMinHeight()) >> 4)) { y += 15; continue; }
                        if (ty == cap) {
                            w.getBlockAt(x, ty, z).setBlockData(floor(dec.capId[n]), false);
                            if (ty < level) own.add(pack(x, ty, z));
                            continue;
                        }
                        if (dec.fill.get((y - volY) * cells + n)) continue;
                        BlockData data = snap.getBlockData(sx & 15, y, sz & 15);
                        // Les barrieres invisibles d'une map (ses murs de jeu) ne sont pas copiees : elles comptent pour du vide.
                        if (data.getMaterial().isAir() || data.getMaterial() == Material.BARRIER) {
                            if (ty < level && ty >= dig) {
                                Block b = w.getBlockAt(x, ty, z);
                                if (!b.getType().isAir()) b.setType(Material.AIR, false);
                                own.add(pack(x, ty, z));
                            }
                            continue;
                        }
                        // Des feuilles qui se disent loin de tout tronc (distance 7, non persistantes : l'etat par defaut,
                        // celui de milliers de feuilles de Central Town) tomberaient une a une, en batons et en azalees,
                        // une fois le lieu pose. Elles restent.
                        if (data instanceof org.bukkit.block.data.type.Leaves leaves && !leaves.isPersistent() && leaves.getDistance() >= leaves.getMaximumDistance())
                            leaves.setPersistent(true);
                        w.getBlockAt(x, ty, z).setBlockData(data, false);
                        if (ty < level) own.add(pack(x, ty, z));
                    }
                }
                // 3. Ce que contiennent les blocs (panneaux, bannieres, tetes...) ; les coffres arrivent vides. Puis le decor.
                Set<Long> seen = new HashSet<>();
                for (int sx = (xa - dx) >> 4; sx <= (xb - dx) >> 4; sx++) for (int sz = (za - dz) >> 4; sz <= (zb - dz) >> 4; sz++) {
                    if (!seen.add(Chunk.getChunkKey(sx, sz))) continue;
                    Chunk c = from.getChunkAt(sx, sz);
                    for (BlockState st : c.getTileEntities(b -> b.getX() + dx >= xa && b.getX() + dx <= xb && b.getZ() + dz >= za && b.getZ() + dz <= zb
                            && b.getY() >= minY && b.getY() <= maxY && b.getY() + dy >= level - DEPTH && !out(b.getX() + dx, b.getZ() + dz)
                            && !dec.fill.get((b.getY() - volY) * cells + (b.getZ() + dz - box.z()) * box.sx() + (b.getX() + dx - box.x())), false)) {
                        try {
                            BlockState copy = st.copy(new Location(w, st.getX() + dx, st.getY() + dy, st.getZ() + dz));
                            if (copy instanceof Container box2) box2.getSnapshotInventory().clear();
                            // Un bloc de commande arrive sans sa commande : celles d'une map n'ont rien a faire dans une partie.
                            if (copy instanceof org.bukkit.block.CommandBlock order) order.setCommand("");
                            // Un generateur arrive vide : la cage reste, mais aucun monstre n'en sort (le village de RE4 en
                            // cache neuf, de zombies, de noyes et de momies).
                            if (copy instanceof org.bukkit.block.CreatureSpawner cage) cage.setSpawnedType(null);
                            copy.update(true, false);
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Lieu " + s.name() + " : bloc non copie en " + st.getX() + " " + st.getY() + " " + st.getZ() + " : " + ex);
                        }
                    }
                    for (Entity e : c.getEntities()) {
                        Location l = e.getLocation();
                        if (!decor(e) || l.getBlockX() + dx < xa || l.getBlockX() + dx > xb || l.getBlockZ() + dz < za || l.getBlockZ() + dz > zb
                                || l.getBlockY() < minY || l.getBlockY() > maxY || l.getBlockY() + dy < level - DEPTH || out(l.getBlockX() + dx, l.getBlockZ() + dz)) continue;
                        // Pas de decor dans ce que le socle donne au sol, ni dans le terrain de la map sous le niveau.
                        final int en = (l.getBlockZ() + dz - box.z()) * box.sx() + (l.getBlockX() + dx - box.x());
                        if (dec.fill.get((l.getBlockY() - volY) * cells + en)) continue;
                        if (l.getBlockY() + dy < level && !s.carve() && l.getBlockY() - volY < dec.dig[en]) continue;
                        try {
                            Location to = new Location(w, l.getX() + dx, l.getY() + dy, l.getZ() + dz, l.getYaw(), l.getPitch());
                            Entity copy = e instanceof Hanging h ? copyHanging(h, to, dx, dy, dz) : e.copy(to);
                            if (copy != null && garnished(copy)) copy.addScoreboardTag(DECOR);
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Lieu " + s.name() + " : decor non copie (" + e.getType() + ") : " + ex);
                        }
                    }
                }
                // 4. Le dessous est comble jusqu'au terrain. On descend depuis le niveau du sol : ce que le lieu a pose ou
                // creuse reste tel quel, les vides sont remplis (de l'herbe a l'air libre, de la terre, puis de la pierre) ;
                // une fois sous le lieu, on s'arrete au premier bloc du terrain.
                final int deep = Math.max(w.getMinHeight() + 1, level - DEPTH);
                for (int x = xa; x <= xb; x++) for (int z = za; z <= zb; z++) {
                    if (out(x, z)) continue;
                    int filled = 0;
                    for (int y = level - 1; y > w.getMinHeight() && filled < 96; y--) {
                        Block b = w.getBlockAt(x, y, z);
                        if (own.contains(pack(x, y, z))) continue;
                        if (!fillable(b.getType())) {
                            if (y >= deep) continue;
                            break;
                        }
                        boolean open = filled == 0 && w.getBlockAt(x, y + 1, z).getType().isAir();
                        b.setType(open ? Material.GRASS_BLOCK : filled < 3 ? Material.DIRT : Material.STONE, false);
                        filled++;
                    }
                }
                // 5. Le socle : au-dessus du niveau, le vide sous le lieu devient de la terre (sous ce qu'il porte), puis
                // de la roche (game/Socle.java).
                final int bottom = Math.max(0, level - dy - volY);
                for (int x = xa; x <= xb; x++) for (int z = za; z <= zb; z++) {
                    if (out(x, z)) continue;
                    final int n = (z - box.z()) * box.sx() + (x - box.x());
                    int depth = 0;
                    for (int vy = volH - 1; vy >= bottom; vy--) {
                        if (!dec.fill.get(vy * cells + n) || vy == dec.capY[n]) { depth = 0; continue; }
                        int ty = vy + volY + dy;
                        if (ty <= w.getMinHeight() || ty >= w.getMaxHeight()) continue;
                        Block b = w.getBlockAt(x, ty, z);
                        if (b.getType().isAir()) b.setType(depth < 3 ? Material.DIRT : rock(x, ty, z), false);
                        depth++;
                    }
                }
            }

            void finish() {
                release(Integer.MAX_VALUE);
                plugin.getConfig().set(key(w, s.name()) + ".finie", true);
                plugin.saveConfig();
                working = false;
                posing = null;
                current = null;
                pasteTotal = 0;
                // Le monde d'origine n'a plus a rester en memoire (sauf si quelqu'un le visite).
                if (from.getPlayers().isEmpty()) Bukkit.unloadWorld(from, true);
                Msg.send(to, "<green>Lieu <white>" + s.name() + "</white> posé en <white>" + (box.x() + box.sx() / 2) + " " + level + " " + (box.z() + box.sz() / 2) + "</white>.");
                // Ceux qui l'attendaient (/cf test <lieu>) y sont emmenes ; la faille se creuse autour pendant ce temps.
                if (s.name().equals(urgent)) arrived(box);
                tear(w, box);
                if (done != null) done.run();
                // Une pose lancee a la main (sans suite) : le lieu qu'un admin attend est pose apres elle.
                else if (urgent != null) scatter(w);
            }
        }.next();
    }

    /** Le decor qu'on copie : cadres, tableaux, porte-armures, affichages. Pas d'animaux ni de villageois. */
    private static boolean decor(Entity e) {
        return e instanceof Hanging || e instanceof ArmorStand || e instanceof Display;
    }

    /**
     * L'etiquette du decor garni d'un lieu, mise a la copie : un cadre qui porte un objet, un porte-armures qui porte
     * quelque chose (armure, arme, bouclier...). Il ne se pille pas, quel que soit le reglage (des armures de diamant et
     * de netherite a Laputa, des epees, des arcs, des arbaletes et des boucliers ailleurs, que le jeu ne laisse pas
     * fabriquer ou qui sont les recompenses des Echos).
     */
    public static final String DECOR = "crossfight_decor";

    /** Vrai pour un cadre qui porte un objet, ou un porte-armures qui porte quelque chose. */
    private static boolean garnished(Entity e) {
        if (e instanceof ItemFrame f) return !f.getItem().isEmpty();
        if (e instanceof ArmorStand a) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
                if (!a.getEquipment().getItem(slot).isEmpty()) return true;
        }
        return false;
    }

    /** Vrai pour le decor garni d'un lieu : il ne se pille pas, ne se casse pas et ne tombe pas. */
    private static boolean loot(Entity e) {
        return e.getScoreboardTags().contains(DECOR);
    }

    /**
     * Le monde a l'air dechire : autour d'un lieu pose, le sol se fend. Une faille irreguliere (large de 2 a 9 blocs,
     * profonde de 12 a 40) court le long de son bord, comme si ce bout de monde avait ete arrache d'ailleurs et
     * enfonce ici de force ; elle s'interrompt par endroits, pour qu'on puisse passer, et des eclats de terrain y
     * restent suspendus. Elle ne touche ni aux autres lieux ni a l'arene (structures.dechirure).
     */
    private void tear(World w, Placed box) {
        tear(w, box, true);
    }

    /** Ce qui luit au fond des failles : une lumiere par lieu, celle du monde d'ou il vient. */
    private static final Material[] GLOWS = {Material.PEARLESCENT_FROGLIGHT, Material.SEA_LANTERN, Material.VERDANT_FROGLIGHT, Material.OCHRE_FROGLIGHT, Material.SHROOMLIGHT};

    private static Material glow(Placed box) {
        return GLOWS[Math.floorMod(box.name().hashCode(), GLOWS.length)];
    }

    /**
     * Par lieu pose ("monde/nom"), la forme de son contour, decidee a sa pose (structures.contour) : 0, le rectangle
     * de sa boite (les lieux d'avant) ; 1, le rectangle aux coins arrondis et au bord ondule (premiere version) ;
     * 2, une tache arrondie et irreguliere, pour un lieu recadre ; 3, la meme en plus sage, pour un lieu pose en entier.
     */
    private final Map<String, Integer> ragged = new HashMap<>();

    private int shape(World w, Placed box) {
        return ragged.computeIfAbsent(w.getName() + "/" + box.name(), k -> {
            String path = key(w, box.name()) + ".contour";
            return plugin.getConfig().isBoolean(path) ? (plugin.getConfig().getBoolean(path) ? 1 : 0) : plugin.getConfig().getInt(path, 0);
        });
    }

    /**
     * Ou est cette colonne par rapport au contour d'un lieu : positif dedans (en blocs depuis le bord), negatif ou nul
     * dehors. Un lieu n'est pas pose en rectangle : son contour est une tache arrondie inscrite dans sa boite, dont le
     * rayon change sans cesse le long du tour (de grandes ondulations, et de plus petites par-dessus) : un bout de
     * monde arrache, pas decoupe a la regle. Un lieu pose en entier garde presque tout : une boite aux coins tres
     * arrondis, au bord a peine rentre.
     */
    private double edge(World w, Placed box, int x, int z) {
        int kind = shape(w, box);
        int ax = Math.min(x - box.x(), box.x() + box.sx() - 1 - x), az = Math.min(z - box.z(), box.z() + box.sz() - 1 - z);
        double in = Math.min(ax, az) + 1;
        double seed = (w.getSeed() ^ box.name().hashCode()) % 1000 / 7.0;
        if (kind == 0) return in;
        if (kind == 1) {
            final double round = 56;
            if (ax < round && az < round && ax >= 0 && az >= 0) in = Math.min(in, round - Math.hypot(round - ax, round - az));
            double wave = 12 + 7 * Math.sin(x * 0.047 + seed) + 5 * Math.sin(z * 0.039 + seed * 1.7) + 3 * Math.sin((x + z) * 0.11 + seed * 3);
            return in - Math.max(1, wave);
        }
        // La tache : la distance au centre, mesuree dans la boite (1 a son bord), comparee au rayon du contour dans
        // cette direction. La puissance arrondit plus ou moins les coins : 2,4 fait presque une ellipse, 3,2 un rectangle tres arrondi.
        double a = box.sx() / 2.0, b = box.sz() / 2.0, dx = x + 0.5 - (box.x() + a), dz = z + 0.5 - (box.z() + b);
        double power = kind == 2 ? 2.4 : 3.2;
        double rho = Math.pow(Math.pow(Math.abs(dx) / a, power) + Math.pow(Math.abs(dz) / b, power), 1 / power);
        double angle = Math.atan2(dz, dx);
        double wave = 0.45 * Math.sin(2 * angle + seed) + 0.3 * Math.sin(3 * angle + seed * 1.7) + 0.2 * Math.sin(5 * angle + seed * 2.9)
                + 0.12 * Math.sin(9 * angle + seed * 4.3) + 0.08 * Math.sin(17 * angle + seed * 5.1);
        // Le rayon : de 0,66 a 1 pour un lieu recadre, de 0,88 a 1 pour un lieu entier.
        double radius = kind == 2 ? 0.83 + 0.17 * Math.max(-1, Math.min(1, wave)) : 0.94 + 0.06 * Math.max(-1, Math.min(1, wave));
        double length = Math.hypot(dx, dz);
        return rho < 1e-6 ? Math.min(a, b) : (radius - rho) * length / rho;
    }

    /** Vrai si cette colonne de la boite fait partie du lieu (dans son contour). */
    private boolean within(World w, Placed box, int x, int z) {
        return shape(w, box) == 0 || edge(w, box, x, z) > 0;
    }

    /**
     * La faille d'un lieu dans cette colonne : ou l'on est dans sa largeur, de 0 (son milieu) a 1 (son bord), ou -1 si
     * elle n'y passe pas. Elle longe le contour du lieu, large de 27 a 54 blocs, sans interruption.
     */
    private double rift(World w, Placed box, int x, int z) {
        return rift(w, box, x, z, 0);
    }

    /** Vrai si la faille de ce lieu passe par cette colonne, la faille etant epaissie a au moins tant de blocs : pour la carte, ou un pixel couvre des dizaines de blocs. */
    public boolean riftOnMap(World w, Placed box, int x, int z, double thick) {
        return plugin.getConfig().getBoolean("structures.dechirure", true) && rift(w, box, x, z, thick) >= 0;
    }

    private double rift(World w, Placed box, int x, int z, double thick) {
        double[] band = band(w, box, x, z, thick);
        return band == null ? -1 : Math.min(1, Math.abs(band[0] - band[1] / 2) / (band[1] / 2));
    }

    /** La faille d'un lieu dans cette colonne : {a combien de blocs du contour du lieu, la largeur de la faille ici}, ou null si elle n'y passe pas. */
    private double[] band(World w, Placed box, int x, int z, double thick) {
        int reach = (int) Math.max(REACH, Math.ceil(thick) + 1);
        if (x < box.x() - reach || z < box.z() - reach || x >= box.x() + box.sx() + reach || z >= box.z() + box.sz() + reach) return null;
        double e = edge(w, box, x, z);
        if (e > 0) return null;
        double d = 1 - e;
        if (d > reach - 1) return null;
        double seed = (w.getSeed() ^ box.name().hashCode()) % 1000 / 7.0;
        double t = x * 0.9 + z * 1.1;
        // Pas de passage : la faille fait le tour complet du lieu.
        double width = Math.max(thick, 27 + 27 * (0.5 + 0.5 * Math.sin(t * 0.023 + seed * 3)));
        if (d > width) return null;
        Location arena = plugin.ferox().centre();
        if (Math.hypot(x - arena.getX(), z - arena.getZ()) < 110) return null;
        return new double[]{d, width};
    }

    /** Jusqu'ou la faille s'ecarte du bord d'un lieu, en blocs. */
    private static final int REACH = 60;
    /** Le verre de la faille : une faille spatio-temporelle, du bleu au rouge en passant par le violet (les voisins dans la liste se suivent en degrade). */
    private static final Material[] GLASS = {Material.BLUE_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS, Material.CYAN_STAINED_GLASS, Material.BLUE_STAINED_GLASS,
            Material.PURPLE_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS, Material.RED_STAINED_GLASS, Material.RED_STAINED_GLASS, Material.MAGENTA_STAINED_GLASS,
            Material.PURPLE_STAINED_GLASS};
    private static final Material[] CRUST = {Material.OBSIDIAN, Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.BLACKSTONE, Material.CRYING_OBSIDIAN};
    /** Tous les verres qu'une faille a pu avoir (ceux d'avant aussi, de toutes les couleurs) : ils restent proteges et sont refaits. */
    private static final Set<Material> GLASS_SET = Set.of(Material.MAGENTA_STAINED_GLASS, Material.PURPLE_STAINED_GLASS, Material.BLUE_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS,
            Material.CYAN_STAINED_GLASS, Material.LIME_STAINED_GLASS, Material.YELLOW_STAINED_GLASS, Material.ORANGE_STAINED_GLASS, Material.RED_STAINED_GLASS,
            Material.PINK_STAINED_GLASS, Material.WHITE_STAINED_GLASS, Material.GREEN_STAINED_GLASS, Material.BLACK_STAINED_GLASS);

    /**
     * Fend le monde autour d'un lieu (structures.dechirure) : le lieu a ete arrache a son monde et enfonce dans celui-ci,
     * et par la dechirure on voit le coeur du monde. Une large faille au bord d'obsidienne ; dedans, un lit de verre de
     * toutes les couleurs, en creux, eclaire par-dessous (structures.lueur) ; par endroits, au milieu, le verre manque
     * et c'est le vide, un puits de cinquante blocs. {@code fresh} faux : le lieu a deja une faille d'avant (plus
     * etroite, creusee profond) ; la nouvelle est batie par-dessus, d'apres la hauteur du terrain alentour.
     */
    private void tear(World w, Placed box, boolean fresh) {
        tear(w, box, fresh, null);
    }

    private void tear(World w, Placed box, boolean fresh, Runnable after) {
        if (!plugin.getConfig().getBoolean("structures.dechirure", true)) { if (after != null) after.run(); return; }
        final boolean shine = plugin.getConfig().getBoolean("structures.lueur", true);
        final Material light = glow(box);
        final double seed = (w.getSeed() ^ box.name().hashCode()) % 1000 / 7.0;
        // La version de la faille deja en place (7 et plus : deja a fleur de terrain).
        final int was = plugin.getConfig().getInt(key(w, box.name()) + ".lueur", 0);
        final List<int[]> columns = new ArrayList<>();
        for (int x = box.x() - REACH; x < box.x() + box.sx() + REACH; x++) for (int z = box.z() - REACH; z < box.z() + box.sz() + REACH; z++) {
            double[] band = band(w, box, x, z, 0);
            if (band != null) columns.add(new int[]{x, z, (int) (Math.min(1, Math.abs(band[0] - band[1] / 2) / (band[1] / 2)) * 1000), (int) (band[1] - band[0])});
        }
        // Un lieu sureleve (structures.surelevation, retenu a sa pose) : sa faille est un plateau a sa hauteur, qui
        // descend en marches vers le terrain sur son bord exterieur, et repose sur un mur de croute.
        final int lift = plugin.getConfig().getInt(key(w, box.name()) + ".surelevation", 0);
        final int flat = plugin.getConfig().getInt(key(w, box.name()) + ".niveau", 0) - 1;
        final int mine = run;
        new BukkitRunnable() {
            int i = 0;
            final Random r = new Random(w.getSeed() ^ box.name().hashCode());
            @Override public void run() {
                if (mine != run) { cancel(); return; }
                // Peu de colonnes par tick : chacune peut demander au serveur de charger un chunk.
                for (int n = 0; n < (fresh ? 90 : 30) && i < columns.size(); n++, i++) {
                    int[] col = columns.get(i);
                    int x = col[0], z = col[1];
                    double c = col[2] / 1000.0;
                    settle(w, x, z);
                    int top = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                    // Une colonne deja creusee par l'ancienne faille : on repart de la hauteur du terrain alentour.
                    int around = fresh ? top : rim(w, box, x, z);
                    int s = top < around - 8 ? around : top;
                    // Refaite par-dessus une faille d'avant, plus etroite et en creux : son verre remonte a fleur de terrain.
                    if (!fresh && was < 7 && s == top && GLASS_SET.contains(w.getBlockAt(x, top, z).getType())) s = top + 2;
                    final int ground = s;
                    if (lift > 0) s = ground + Integer.signum(flat - ground) * Math.min(Math.abs(flat - ground), (col[3] + 2) / 2);
                    Location at = new Location(w, x, s, z);
                    if (s <= w.getMinHeight() + 8 || held(at)) continue;
                    // Ce qui depasse (arbres, herbes) est retire.
                    // (Jusqu'au dernier bloc qui n'est pas de l'air : la neige posee sur un arbre ne reste pas en l'air.)
                    for (int y = w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE); y > s; y--) { at.setY(y); if (held(at)) break; w.getBlockAt(x, y, z).setType(Material.AIR, false); }
                    if (c > 0.8) {
                        // Le bord : une croute d'obsidienne, qui pleure par endroits.
                        for (int y = s; y >= Math.min(s, ground + 1); y--) { at.setY(y); if (held(at)) break; w.getBlockAt(x, y, z).setType(CRUST[r.nextInt(CRUST.length)], false); }
                        continue;
                    }
                    double in = 1 - c / 0.8;
                    // Pas de trou dans le verre : la faille est pleine d'un bord a l'autre.
                    int bottom = s - 3 - (int) Math.round(3 * in);
                    for (int y = s; y > bottom; y--) {
                        at.setY(y);
                        if (held(at)) break;
                        Block b = w.getBlockAt(x, y, z);
                        if (!b.getType().isAir()) b.setType(Material.AIR, false);
                    }
                    // Le lit de verre : une lumiere au fond, du verre par-dessus, a fleur de terrain (jamais en creux :
                    // la faille se voit de loin, du sol comme du ciel). Les couleurs vont par taches de quelques blocs.
                    w.getBlockAt(x, bottom, z).setType(shine ? light : Material.OBSIDIAN, false);
                    int surface = s;
                    int tone = Math.floorMod((int) Math.floor(3 * Math.sin(x * 0.11 + seed) + 3 * Math.sin(z * 0.09 + seed * 2) + (x + z) * 0.05) + r.nextInt(2), GLASS.length);
                    int high = Math.max(bottom + 1, surface);
                    // Sous une faille surelevee : un mur de croute jusqu'au terrain.
                    for (int y = bottom - 1; y > ground; y--) { at.setY(y); if (held(at)) break; w.getBlockAt(x, y, z).setType(CRUST[r.nextInt(CRUST.length)], false); }
                    for (int y = bottom + 1; y <= high; y++) w.getBlockAt(x, y, z).setType(GLASS[tone], false);
                    // Une lumiere invisible juste au-dessus du verre : il brille de jour comme de nuit, et la neige ne s'y pose pas.
                    if (shine) w.getBlockAt(x, high + 1, z).setType(Material.LIGHT, false);
                }
                if (i >= columns.size()) {
                    cancel();
                    plugin.getConfig().set(key(w, box.name()) + ".lueur", 13);
                    plugin.saveConfig();
                    if (after != null) after.run();
                }
            }
        }.runTaskTimer(plugin, 20L, 1L);
    }

    /** La hauteur du bord d'une faille deja creusee : celle du terrain juste au-dela, du cote oppose au lieu. */
    private static int rim(World w, Placed box, int x, int z) {
        int ox = x < box.x() ? -1 : x >= box.x() + box.sx() ? 1 : 0, oz = z < box.z() ? -1 : z >= box.z() + box.sz() ? 1 : 0;
        int dx = Math.max(box.x() - x, x - (box.x() + box.sx() - 1)), dz = Math.max(box.z() - z, z - (box.z() + box.sz() - 1));
        // Vingt blocs au-dela du lieu : plus loin que la faille la plus large.
        return w.getHighestBlockYAt(x + ox * (REACH + 2 - Math.max(dx, 0)), z + oz * (REACH + 2 - Math.max(dz, 0)), HeightMap.MOTION_BLOCKING_NO_LEAVES);
    }

    /** Les lieux deja poses dont la faille ne luit pas encore (une map d'avant la lueur) : son fond est eclaire. */
    public void shine(World w) {
        if (!enabled()) return;
        // L'une apres l'autre : refaire une faille charge des chunks, et le serveur ne doit pas en patir.
        for (Placed p : finished(w)) if (plugin.getConfig().getInt(key(w, p.name()) + ".lueur", 0) < 13) { tear(w, p, false, () -> shine(w)); return; }
        // Tous les lieux sont la : les fissures qui les relient, et la faille du bord du monde.
        if (!working) weave(w);
    }

    // ------------------------------------------------------------------ la toile de fissures et la faille du bord

    /** La version de la toile (a monter quand son trace ou son aspect change : elle est refaite). */
    private static final int WEB = 4;
    /** Les troncons de la toile : {x1, z1, x2, z2, demi-largeur}, ranges par mailles de 32 blocs. Refaits quand les lieux changent. */
    private List<double[]> webLines;
    private Map<Long, List<double[]>> webGrid;
    /** Les croisees : la ou une fissure de la toile rejoint la faille d'un lieu ou celle du bord ({x, z}), par mailles de 32 blocs. La fissure s'y evase. */
    private Map<Long, List<double[]>> webFlares;
    /** Sur combien de blocs une fissure s'evase avant une croisee, et jusqu'a combien de fois sa largeur. */
    private static final double FLARE = 30, FLARE_GAIN = 0.4;
    /**
     * Les conges des croisees : les colonnes du raccord arrondi entre le bord d'une fissure et celui de la grande faille
     * qu'elle rejoint (colonne -> a combien de blocs de l'arc du raccord, vers l'interieur). La fissure s'ouvre en pavillon.
     */
    private Map<Long, Double> webFillets;
    /** Le rayon du raccord arrondi d'une croisee, en blocs. */
    private static final double FILLET = 16;
    private String webOf;

    /** Change quand le trace de la toile change : la carte s'y fie pour se redessiner. */
    public int webStamp() { return webOf == null ? 0 : webOf.hashCode(); }

    /**
     * Le trace de la toile (structures.toile) : chaque lieu est relie a ses voisins directs (deux lieux sont voisins
     * si aucun autre ne se trouve entre eux), et ceux qui n'ont personne plus loin dans leur direction, au bord du
     * monde. Des fissures fines (4 a 8 blocs) qui zigzaguent ; le meme trace pour une meme map et les memes lieux.
     */
    private List<double[]> web(World w) {
        List<Placed> all = finished(w);
        String id = w.getName() + "/" + all.size() + "/" + plugin.disc().born();
        if (webLines != null && id.equals(webOf)) return webLines;
        List<double[]> lines = new ArrayList<>();
        Map<Long, List<double[]>> grid = new HashMap<>(), flares = new HashMap<>();
        Map<Long, Double> fillets = new HashMap<>();
        if (plugin.getConfig().getBoolean("structures.toile", true)) {
            all.sort(java.util.Comparator.comparing(Placed::name));
            int n = all.size();
            double[] cx = new double[n], cz = new double[n];
            for (int i = 0; i < n; i++) { cx[i] = all.get(i).x() + all.get(i).sx() / 2.0; cz[i] = all.get(i).z() + all.get(i).sz() / 2.0; }
            for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) {
                double mx = (cx[a] + cx[b]) / 2, mz = (cz[a] + cz[b]) / 2, half = Math.hypot(cx[a] - cx[b], cz[a] - cz[b]) / 2;
                boolean free = true;
                for (int c = 0; c < n && free; c++) if (c != a && c != b && Math.hypot(cx[c] - mx, cz[c] - mz) <= half) free = false;
                if (free) trace(w, lines, flares, fillets, new Random(w.getSeed() ^ (all.get(a).name() + "/" + all.get(b).name()).hashCode()), cx[a], cz[a], cx[b], cz[b]);
            }
            int born = plugin.disc().born();
            if (born > 0) for (int a = 0; a < n; a++) {
                double far = Math.hypot(cx[a], cz[a]), angle = Math.atan2(cz[a], cx[a]);
                if (far < born * 0.25) continue;
                boolean last = true;
                for (int c = 0; c < n && last; c++) {
                    if (c == a || Math.hypot(cx[c], cz[c]) <= far) continue;
                    double turn = Math.abs(Math.atan2(cz[c], cx[c]) - angle);
                    if (Math.min(turn, Math.PI * 2 - turn) < 0.45) last = false;
                }
                double end = born * Disc.shape(w.getSeed(), angle);
                if (last) trace(w, lines, flares, fillets, new Random(w.getSeed() ^ (all.get(a).name() + "/bord").hashCode()), cx[a], cz[a], Math.cos(angle) * end, Math.sin(angle) * end);
            }
            for (double[] l : lines) {
                int x0 = (int) Math.floor((Math.min(l[0], l[2]) - 22) / 32), x1 = (int) Math.floor((Math.max(l[0], l[2]) + 22) / 32);
                int z0 = (int) Math.floor((Math.min(l[1], l[3]) - 22) / 32), z1 = (int) Math.floor((Math.max(l[1], l[3]) + 22) / 32);
                for (int gx = x0; gx <= x1; gx++) for (int gz = z0; gz <= z1; gz++) grid.computeIfAbsent(((long) gx << 32) ^ (gz & 0xFFFFFFFFL), k -> new ArrayList<>()).add(l);
            }
        }
        webLines = lines; webGrid = grid; webFlares = flares; webFillets = fillets; webOf = id;
        return lines;
    }

    /**
     * Trace une fissure ({@link #crack}) et releve ses croisees : les points ou elle entre dans la faille d'un lieu ou
     * dans celle du bord, ou en sort. Pres d'eux la fissure s'evase, comme une vraie fissure a sa base.
     */
    private void trace(World w, List<double[]> lines, Map<Long, List<double[]>> flares, Map<Long, Double> fillets, Random r, double x1, double z1, double x2, double z2) {
        int from = lines.size();
        crack(lines, r, x1, z1, x2, z2);
        Boolean was = null;
        for (int i = from; i < lines.size(); i++) {
            double[] l = lines.get(i);
            double len = Math.hypot(l[2] - l[0], l[3] - l[1]);
            for (double t = 0; t < len; t += 1.5) {
                double x = l[0] + (l[2] - l[0]) * t / len, z = l[1] + (l[3] - l[1]) * t / len;
                boolean in = walled(w, (int) Math.floor(x), (int) Math.floor(z));
                if (was != null && was != in) {
                    double[] at = {x, z};
                    int reach = (int) FLARE + 22;
                    for (int gx = (int) Math.floor((x - reach) / 32); gx <= (int) Math.floor((x + reach) / 32); gx++)
                        for (int gz = (int) Math.floor((z - reach) / 32); gz <= (int) Math.floor((z + reach) / 32); gz++)
                            flares.computeIfAbsent(((long) gx << 32) ^ (gz & 0xFFFFFFFFL), k -> new ArrayList<>()).add(at);
                    fillet(w, lines, from, fillets, x, z);
                }
                was = in;
            }
        }
    }

    /**
     * Le raccord arrondi d'une croisee, autour du point ou la fissure (les troncons a partir de {@code from}) entre dans
     * une grande faille : entre le bord de la fissure et celui de la faille, un conge de rayon {@link #FILLET}, comme le
     * pied evase d'une vraie fissure. Une colonne a {@code a} blocs du bord de la fissure et {@code b} blocs de la faille
     * en fait partie si elle est hors du cercle de ce rayon tangent aux deux bords.
     */
    private void fillet(World w, List<double[]> lines, int from, Map<Long, Double> fillets, double cx, double cz) {
        int span = (int) FILLET + 12, x0 = (int) Math.floor(cx) - span, z0 = (int) Math.floor(cz) - span, n = span * 2 + 1;
        boolean[] wall = new boolean[n * n];
        List<int[]> walls = new ArrayList<>();
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) if (wall[i * n + j] = walled(w, x0 + i, z0 + j)) walls.add(new int[]{i, j});
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            int x = x0 + i, z = z0 + j;
            // A combien de blocs du bord du verre de la fissure (0 : dedans ou sur sa croute).
            double a = Double.MAX_VALUE;
            for (int k = from; k < lines.size(); k++) {
                double[] l = lines.get(k);
                double dx = l[2] - l[0], dz = l[3] - l[1], len = dx * dx + dz * dz;
                double t = len < 1e-9 ? 0 : Math.max(0, Math.min(1, ((x + 0.5 - l[0]) * dx + (z + 0.5 - l[1]) * dz) / len));
                a = Math.min(a, Math.hypot(x + 0.5 - l[0] - dx * t, z + 0.5 - l[1] - dz * t) - (l[4] * (1 + FLARE_GAIN) - 1.5));
            }
            a = Math.max(0, a);
            if (a >= FILLET) continue;
            double b = 0;
            if (!wall[i * n + j]) {
                double best = FILLET * FILLET;
                for (int[] o : walls) { double d = (o[0] - i) * (o[0] - i) + (o[1] - j) * (o[1] - j); if (d < best) best = d; }
                b = Math.sqrt(best) - 0.5;
                if (b >= FILLET) continue;
            }
            double deep = Math.hypot(FILLET - a, FILLET - b) - FILLET;
            if (deep > 0) fillets.merge(((long) x << 32) ^ (z & 0xFFFFFFFFL), deep, Math::max);
        }
    }

    /** Vrai si cette colonne est dans un lieu, dans sa faille ou dans la faille du bord : une fissure de la toile s'y jette. */
    private boolean walled(World w, int x, int z) {
        if (rimOn() && rimAt(w.getSeed(), plugin.disc().born(), x, z) >= 0) return true;
        for (Placed p : placed) {
            if (!p.world().equals(w.getName()) || x < p.x() - REACH || z < p.z() - REACH || x >= p.x() + p.sx() + REACH || z >= p.z() + p.sz() + REACH) continue;
            if (edge(w, p, x, z) > 0 || band(w, p, x, z, 0) != null) return true;
        }
        return false;
    }

    /** Vrai si cette colonne est la croute exterieure de la faille d'un lieu (son bord du cote des terres). */
    private boolean outerCrust(World w, int x, int z) {
        for (Placed p : placed) {
            if (!p.world().equals(w.getName())) continue;
            double[] b = band(w, p, x, z, 0);
            if (b != null && b[0] > b[1] * 0.9) return true;
        }
        return false;
    }

    /** Une fissure d'un point a l'autre : la ligne est brisee quatre fois de suite en son milieu, chaque moitie a son tour. */
    private static void crack(List<double[]> out, Random r, double x1, double z1, double x2, double z2) {
        List<double[]> pts = new ArrayList<>(List.of(new double[]{x1, z1}, new double[]{x2, z2}));
        for (int depth = 0; depth < 4; depth++) {
            List<double[]> next = new ArrayList<>();
            for (int i = 0; i + 1 < pts.size(); i++) {
                double[] a = pts.get(i), b = pts.get(i + 1);
                double len = Math.hypot(b[0] - a[0], b[1] - a[1]), off = (r.nextDouble() * 2 - 1) * 0.16 * len;
                next.add(a);
                next.add(len < 1 ? a : new double[]{(a[0] + b[0]) / 2 - (b[1] - a[1]) / len * off, (a[1] + b[1]) / 2 + (b[0] - a[0]) / len * off});
            }
            next.add(pts.get(pts.size() - 1));
            pts = next;
        }
        double half = 2 + r.nextDouble();
        for (int i = 0; i + 1 < pts.size(); i++) {
            half = Math.max(2, Math.min(4, half + r.nextDouble() - 0.5));
            out.add(new double[]{pts.get(i)[0], pts.get(i)[1], pts.get(i + 1)[0], pts.get(i + 1)[1], half});
        }
    }

    /** Vrai si cette colonne appartient a un lieu ou a sa faille, a l'arene de Ferox, ou n'est pas sur le disque : la toile n'y passe pas. */
    private boolean taken(World w, int x, int z) {
        if (plugin.disc().on() && Disc.reach(w.getSeed(), plugin.disc().born(), x, z) >= 1) return true;
        Location arena = plugin.ferox().centre();
        if (Math.hypot(x - arena.getX(), z - arena.getZ()) < 110) return true;
        for (Placed p : placed) {
            if (!p.world().equals(w.getName()) || x < p.x() - REACH || z < p.z() - REACH || x >= p.x() + p.sx() + REACH || z >= p.z() + p.sz() + REACH) continue;
            if (edge(w, p, x, z) > 0 || band(w, p, x, z, 0) != null) return true;
        }
        return false;
    }

    /** La toile dans cette colonne : de 0 (le milieu d'une fissure) a 1 (son bord), ou -1 si aucune n'y passe. Sans regarder les lieux ({@link #taken}). */
    private double webAt(World w, int x, int z) {
        double[] c = webCol(w, x, z);
        return c == null ? -1 : c[0];
    }

    /** La toile dans cette colonne : {de 0 (le milieu) a 1 (le bord), la demi-largeur de la fissure ici, evasement compris}, ou null. */
    private double[] webCol(World w, int x, int z) {
        web(w);
        return webCol(webGrid, webFlares, webFillets, x, z);
    }

    /** Vrai si cette colonne est au bord d'une fissure de la toile (sa croute), d'apres {@link #webCol}. */
    private static boolean webCrust(double[] c) {
        return (1 - c[0]) * c[1] < Math.min(1.5, Math.max(0.8, 0.38 * c[1]));
    }

    private static double[] webCol(Map<Long, List<double[]>> grid, Map<Long, List<double[]>> flares, Map<Long, Double> fillets, int x, int z) {
        double[] c = webLine(grid, flares, x, z);
        if (c != null && !webCrust(c)) return c;
        // Le raccord arrondi d'une croisee : du verre, borde de croute le long de son arc.
        Double deep = fillets.get(((long) x << 32) ^ (z & 0xFFFFFFFFL));
        return deep == null ? c : new double[]{deep < 1.3 ? 1 : 0, 4};
    }

    private static double[] webLine(Map<Long, List<double[]>> grid, Map<Long, List<double[]>> flares, int x, int z) {
        long cell = ((long) Math.floorDiv(x, 32) << 32) ^ (Math.floorDiv(z, 32) & 0xFFFFFFFFL);
        List<double[]> near = grid.get(cell);
        if (near == null) return null;
        // Pres d'une croisee, la fissure s'evase : large a sa base, elle s'affine en s'eloignant.
        double wide = 1;
        List<double[]> ends = flares.get(cell);
        if (ends != null) {
            double far = FLARE;
            for (double[] e : ends) far = Math.min(far, Math.hypot(x + 0.5 - e[0], z + 0.5 - e[1]));
            wide = 1 + FLARE_GAIN * Math.pow(1 - far / FLARE, 1.6);
        }
        double best = -1, half = 0;
        for (double[] l : near) {
            double dx = l[2] - l[0], dz = l[3] - l[1], len = dx * dx + dz * dz, h = l[4] * wide;
            double t = len < 1e-9 ? 0 : Math.max(0, Math.min(1, ((x + 0.5 - l[0]) * dx + (z + 0.5 - l[1]) * dz) / len));
            double d = Math.hypot(x + 0.5 - l[0] - dx * t, z + 0.5 - l[1] - dz * t);
            if (d < h && (best < 0 || d / h < best)) { best = d / h; half = h; }
        }
        return best < 0 ? null : new double[]{best, half};
    }

    /**
     * La faille du bord du monde (structures.faille-du-bord, sur un disque) dans cette colonne : de 0 (au bord du vide)
     * a 1 (sa croute, du cote des terres), ou -1 hors d'elle. Une bande de 10 a 20 blocs qui suit tout le bord de
     * depart du disque, entailles comprises ; quand le bord s'effondre, elle tombe avec lui.
     */
    public static double rimAt(long seed, int born, int x, int z) {
        double far = Math.hypot(x, z);
        if (born <= 0 || far < born * Disc.MIN - 24 || Disc.reach(seed, born, x, z) >= 1) return -1;
        double wide = 15 + 5 * Math.sin(Math.atan2(z, x) * 9 + seed % 7);
        for (int k = 1; k <= 6; k++) for (int a = 0; a < 8; a++) {
            double px = x + Math.cos(a * Math.PI / 4) * wide * k / 6, pz = z + Math.sin(a * Math.PI / 4) * wide * k / 6;
            if (Disc.reach(seed, born, px, pz) >= 1) return k / 6.0;
        }
        return -1;
    }

    private boolean rimOn() { return plugin.disc().on() && plugin.getConfig().getBoolean("structures.faille-du-bord", true); }

    /** Vrai si une fissure de la toile ou la faille du bord passe par cette colonne. */
    private boolean fissure(World w, int x, int z) {
        if (!plugin.getConfig().getBoolean("structures.dechirure", true) || !w.equals(plugin.game().world())) return false;
        if (rimOn() && rimAt(w.getSeed(), plugin.disc().born(), x, z) >= 0) return true;
        return webAt(w, x, z) >= 0 && !taken(w, x, z);
    }

    /** Pour la carte : des points de la toile et de la faille du bord, tous les {@code step} blocs ({x, z}). */
    public List<double[]> fissureDots(World w, double step) {
        List<double[]> out = new ArrayList<>();
        if (!enabled() || !plugin.getConfig().getBoolean("structures.dechirure", true)) return out;
        for (double[] l : web(w)) {
            double len = Math.hypot(l[2] - l[0], l[3] - l[1]);
            for (double t = 0; t <= len; t += step) {
                double x = l[0] + (l[2] - l[0]) * t / Math.max(len, 1e-9), z = l[1] + (l[3] - l[1]) * t / Math.max(len, 1e-9);
                if (!taken(w, (int) Math.floor(x), (int) Math.floor(z))) out.add(new double[]{x, z});
            }
        }
        if (rimOn()) {
            int born = plugin.disc().born();
            double turn = step / born;
            for (double a = 0; a < Math.PI * 2; a += turn) {
                // Aux entailles, le bord plonge vers le centre : les points suivent leurs flancs.
                double r0 = born * Disc.shape(w.getSeed(), a), r1 = born * Disc.shape(w.getSeed(), a + turn);
                for (double r = Math.min(r0, r1); r <= Math.max(r0, r1); r += step) out.add(new double[]{Math.cos(a) * (r - 9), Math.sin(a) * (r - 9)});
            }
        }
        return out;
    }

    private boolean weaving;
    private long settled = Long.MIN_VALUE;

    /** Les ruches, les coffres d'un troncon tout juste charge prennent leur place avant qu'on remplace leur bloc (sinon le serveur s'en plaint). */
    private void settle(World w, int x, int z) {
        long key = org.bukkit.Chunk.getChunkKey(x >> 4, z >> 4);
        if (key == settled) return;
        settled = key;
        w.getChunkAt(x >> 4, z >> 4).getTileEntities();
    }

    /** Pose la toile et la faille du bord si elles ne le sont pas encore pour ces lieux (structures.toiles.<monde>). */
    private void weave(World w) {
        if (weaving || !plugin.getConfig().getBoolean("structures.dechirure", true) || !w.equals(plugin.game().world())) return;
        final String mark = "structures.toiles." + w.getName();
        final int want = finished(w).size() * 100 + WEB;
        if (plugin.getConfig().getInt(mark, 0) == want) return;
        weaving = true;
        final long seed = w.getSeed();
        final int born = rimOn() ? plugin.disc().born() : 0;
        final List<double[]> lines = new ArrayList<>(web(w));
        final Map<Long, List<double[]>> grid = webGrid, flares = webFlares;
        final Map<Long, Double> fillets = webFillets;
        final int mine = run;
        // Le releve des colonnes se fait a part (des millions de points a regarder) ; la pose, elle, dans le monde.
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            final List<int[]> columns = new ArrayList<>();
            Set<Long> seen = new HashSet<>();
            for (double[] l : lines) {
                // La boite du troncon, elargie de son evasement possible.
                double m = l[4] * (1 + FLARE_GAIN);
                int x0 = (int) Math.floor(Math.min(l[0], l[2]) - m), x1 = (int) Math.ceil(Math.max(l[0], l[2]) + m);
                int z0 = (int) Math.floor(Math.min(l[1], l[3]) - m), z1 = (int) Math.ceil(Math.max(l[1], l[3]) + m);
                for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
                    if (!seen.contains(((long) x << 32) ^ (z & 0xFFFFFFFFL)) && webCol(grid, flares, fillets, x, z) != null && seen.add(((long) x << 32) ^ (z & 0xFFFFFFFFL))) columns.add(new int[]{x, z, 0});
            }
            for (long k : fillets.keySet()) if (seen.add(k)) columns.add(new int[]{(int) (k >> 32), (int) k, 0});
            // Le bord, chunk par chunk, pour que la pose ne saute pas d'un bout du monde a l'autre.
            if (born > 0) for (int cx = -born / 16 - 1; cx <= born / 16; cx++) for (int cz = -born / 16 - 1; cz <= born / 16; cz++) {
                double fx = Math.max(Math.abs(cx * 16), Math.abs(cx * 16 + 15)), fz = Math.max(Math.abs(cz * 16), Math.abs(cz * 16 + 15));
                if (Math.hypot(fx, fz) < born * Disc.MIN - 24) continue;
                for (int x = cx * 16; x < cx * 16 + 16; x++) for (int z = cz * 16; z < cz * 16 + 16; z++) {
                    double c = rimAt(seed, born, x, z);
                    if (c >= 0) columns.add(new int[]{x, z, 1, (int) (c * 1000)});
                }
            }
            Bukkit.getScheduler().runTask(plugin, () -> lay(w, columns, mine, mark, want));
        });
    }

    /** Pose les colonnes relevees par {@link #weave}, peu a la fois : du verre a fleur de terrain, borde de croute, eclaire par-dessous. */
    private void lay(World w, List<int[]> columns, int mine, String mark, int want) {
        final boolean shine = plugin.getConfig().getBoolean("structures.lueur", true);
        final double seed = w.getSeed() % 1000 / 7.0;
        new BukkitRunnable() {
            int i = 0;
            final Random r = new Random(w.getSeed() ^ 0x70117E);
            @Override public void run() {
                if (mine != Structures.this.run) { weaving = false; cancel(); return; }
                for (int n = 0; n < 90 && i < columns.size(); n++, i++) {
                    int[] col = columns.get(i);
                    int x = col[0], z = col[1];
                    double c;
                    double[] web = webCol(w, x, z);
                    // Le coeur d'une fissure de la toile (pas sa croute) : la ou il rejoint une grande faille, il en traverse la croute.
                    boolean core = web != null && !webCrust(web), crust;
                    if (col[2] == 1) { c = col[3] / 1000.0; crust = c > 0.9 && !core; }
                    else {
                        if (web == null) continue;
                        c = web[0];
                        crust = webCrust(web);
                        // La faille du bord et celles des lieux passent devant la toile, sauf leur croute du cote des terres :
                        // le verre de la fissure la traverse, et les deux failles se rejoignent sans trait noir.
                        double rim = rimOn() ? rimAt(w.getSeed(), plugin.disc().born(), x, z) : -1;
                        if (rim >= 0) { if (!core || rim <= 0.9) continue; }
                        else if (taken(w, x, z)) { if (!core || !outerCrust(w, x, z)) continue; }
                    }
                    settle(w, x, z);
                    int s = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                    Location at = new Location(w, x, s, z);
                    if (s <= w.getMinHeight() + 8 || held(at)) continue;
                    for (int y = w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE); y > s; y--) { at.setY(y); if (held(at)) break; w.getBlockAt(x, y, z).setType(Material.AIR, false); }
                    // La croute : le bord de la fissure (des deux cotes), ou le cote des terres pour la faille du bord.
                    if (crust) { w.getBlockAt(x, s, z).setType(CRUST[r.nextInt(CRUST.length)], false); continue; }
                    int bottom = s - 3;
                    w.getBlockAt(x, bottom, z).setType(shine ? Material.SEA_LANTERN : Material.OBSIDIAN, false);
                    int tone = Math.floorMod((int) Math.floor(3 * Math.sin(x * 0.11 + seed) + 3 * Math.sin(z * 0.09 + seed * 2) + (x + z) * 0.05) + r.nextInt(2), GLASS.length);
                    for (int y = bottom + 1; y <= s; y++) w.getBlockAt(x, y, z).setType(GLASS[tone], false);
                    if (shine) w.getBlockAt(x, s + 1, z).setType(Material.LIGHT, false);
                }
                if (i >= columns.size()) {
                    cancel();
                    weaving = false;
                    plugin.getConfig().set(mark, want);
                    plugin.saveConfig();
                }
            }
        }.runTaskTimer(plugin, 20L, 1L);
    }

    /** Le lieu dont la faille passe par cette colonne, ou null. */
    private Placed riftOf(World w, int x, int z) {
        for (Placed p : placed) if (p.world().equals(w.getName()) && rift(w, p, x, z) >= 0) return p;
        return null;
    }

    /**
     * Le coeur du monde bat dans les failles (toutes les 5 ticks, pres des joueurs) : des etincelles en montent, le verre
     * change de couleur par vagues (un changement montre au joueur seulement : les blocs, eux, ne bougent pas), et un
     * battement sourd s'entend toutes les deux secondes.
     */
    public void sparkle() {
        if (!enabled() || !plugin.getConfig().getBoolean("structures.lueur", true) || !plugin.getConfig().getBoolean("structures.dechirure", true)) return;
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        beat++;
        // La couleur de la vague du moment : elle fait le tour des verres en une minute.
        int wave = beat / 6;
        for (org.bukkit.entity.Player pl : Bukkit.getOnlinePlayers()) {
            World w = pl.getWorld();
            Location at = pl.getLocation();
            Map<Location, BlockData> change = new HashMap<>();
            double closest = Double.MAX_VALUE;
            for (int n = 0; n < 260; n++) {
                int x = at.getBlockX() + r.nextInt(-40, 41), z = at.getBlockZ() + r.nextInt(-40, 41);
                if (!w.isChunkLoaded(x >> 4, z >> 4) || (riftOf(w, x, z) == null && !fissure(w, x, z))) continue;
                int y = w.getHighestBlockYAt(x, z);
                if (w.getBlockAt(x, y, z).getType() == Material.LIGHT) y--;
                if (!GLASS_SET.contains(w.getBlockAt(x, y, z).getType())) continue;
                closest = Math.min(closest, at.distanceSquared(new Location(w, x, y, z)));
                // Un bloc sur trois prend la couleur de la vague, les autres une couleur voisine.
                change.put(new Location(w, x, y, z), GLASS[Math.floorMod(wave + (x + z) / 5 + r.nextInt(3), GLASS.length)].createBlockData());
                if (n % 3 == 0) pl.spawnParticle(org.bukkit.Particle.END_ROD, x + r.nextDouble(), y + 1.1, z + r.nextDouble(), 0, 0, 1, 0, 0.05 + r.nextDouble() * 0.2);
                // De temps en temps, un trait de lumiere jaillit de la faille.
                if (r.nextInt(60) == 0) for (int k = 0; k < 24; k++) pl.spawnParticle(org.bukkit.Particle.END_ROD, x + 0.5, y + 1 + k * 0.7, z + 0.5, 0, 0, 1, 0, 0.3);
            }
            if (!change.isEmpty()) pl.sendMultiBlockChange(change);
            if (beat % 8 == 0 && closest < 28 * 28) pl.playSound(pl.getLocation(), org.bukkit.Sound.ENTITY_WARDEN_HEARTBEAT, org.bukkit.SoundCategory.AMBIENT, (float) Math.max(0.15, 1 - Math.sqrt(closest) / 28), 0.6f);
        }
    }

    private int beat;

    private static final Set<Material> GLOW_SET = Set.of(GLOWS);

    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** Ce que le comblement remplace sous un lieu : l'air, l'eau, la lave, les plantes, les feuilles. */
    private static boolean fillable(Material m) {
        return m.isAir() || m == Material.WATER || m == Material.LAVA || !m.isSolid() || org.bukkit.Tag.LEAVES.isTagged(m);
    }

    // ------------------------------------------------------------------ le tirage des emplacements

    /**
     * Pose sur la map, l'un apres l'autre, les lieux qui n'y sont pas encore (ou dont la pose a ete interrompue).
     * Celui du centre (structures.centre) d'abord, au milieu de la map ; les autres a un endroit tire au sort : dans
     * la bordure, loin de l'arene et des autres lieux, de preference hors de l'eau. Chacun est recadre a la part que
     * la bordure lui laisse ({@link #share}).
     */
    public void scatter(World w) {
        if (!enabled() || working) return;
        // Le lieu qu'un admin attend passe devant les autres ; s'il ne peut pas etre pose, on le lui dit et la suite continue.
        if (urgent != null) {
            Sheet s = sheet(urgent);
            String no = s == null ? "sa fiche a disparu" : hurry(w, s, () -> scatter(w));
            if (no == null) return;
            fail(no);
        }
        String middle = plugin.getConfig().getString("structures.centre", "jouki");
        List<Sheet> all = sheets(w);
        all.sort(java.util.Comparator.comparing(s -> !s.name().equals(middle)));
        final int max = share(w);
        for (Sheet s : all) {
            Placed before = find(w, s.name());
            if (before != null && plugin.getConfig().getBoolean(key(w, s.name()) + ".finie", false)) continue;
            // Un lieu dont le monde ne peut pas servir est passe, et dit une fois : les autres sont poses.
            if (skipped.contains(s.name())) continue;
            String no = unusable(s);
            if (no != null) {
                skipped.add(s.name());
                plugin.getLogger().warning("Lieu " + s.name() + " : il n'est pas pose, son monde ne peut pas servir (" + no + ").");
                continue;
            }
            // Une ile volante n'est jamais recadree : coupee, elle montrerait des pans droits en plein ciel.
            final int room = s.floating() ? Math.max(max, Math.max(s.sx(), s.sz())) : max;
            int[] cut = cut(s, room);
            int[] at = before != null ? new int[]{before.x(), before.z()} : s.name().equals(middle) ? new int[]{-cut[2] / 2, -cut[3] / 2} : spot(w, s.name(), cut[2], cut[3], plugin.getConfig().getInt("structures.marge", 60), List.of());
            if (at == null) { plugin.getLogger().warning("Lieu " + s.name() + " : aucun emplacement libre sur cette map (" + cut[2] + " x " + cut[3] + " blocs)."); continue; }
            if (place(Bukkit.getConsoleSender(), s, w, at[0], at[1], room, () -> scatter(w))) {
                // Les admins en ligne suivent la pose : les lieux arrivent l'un apres l'autre, une minute chacun environ.
                int done = finished(w).size();
                for (org.bukkit.entity.Player pl : Bukkit.getOnlinePlayers()) if (pl.hasPermission("crossfight.admin"))
                    Msg.send(pl, "<gray>Lieux : pose de <white>" + title(s.name()) + "<gray> (" + (done + 1) + " sur " + all.size() + "). Ils arrivent l'un apres l'autre, une minute chacun environ.");
                return;
            }
            skipped.add(s.name());
        }
        // Plus rien a poser : les fissures relient les lieux.
        shine(w);
    }

    /** Les lieux qui n'ont pas pu etre poses depuis le demarrage : {@link #scatter} ne les retente pas a chaque passage. */
    private final Set<String> skipped = new HashSet<>();

    /** On retentera tout au prochain {@link #scatter} (un dossier a ete corrige, la map a change). */
    public void retry() {
        skipped.clear();
    }

    /** Un emplacement libre pour un lieu de cette taille (son coin, aligne sur les chunks), ou null. */
    private int[] spot(World w, String name, int wide, int deep, int margin, List<Placed> reserved) {
        int border = plugin.game().rules().value("bordure");
        int keepOut = plugin.getConfig().getInt("structures.arene", 160);
        Random r = new Random(w.getSeed() * 31 + name.hashCode());
        int low = -border + margin, highX = border - margin - wide, highZ = border - margin - deep;
        if (highX < low || highZ < low) return null;
        Location arena = plugin.ferox().centre();
        int[] wet = null;
        for (int attempt = 0; attempt < 6000; attempt++) {
            int x = Math.floorDiv(low + r.nextInt(highX - low + 1), 16) * 16, z = Math.floorDiv(low + r.nextInt(highZ - low + 1), 16) * 16;
            // Loin de l'arene de Ferox : le rectangle du lieu ne touche pas le disque garde autour d'elle.
            double nearX = Math.max(x, Math.min(arena.getX(), x + wide)), nearZ = Math.max(z, Math.min(arena.getZ(), z + deep));
            if (Math.hypot(nearX - arena.getX(), nearZ - arena.getZ()) < keepOut) continue;
            // Sur un disque : le lieu tient tout entier sur le terrain, loin des fissures du bord.
            if (!plugin.disc().holds(border, x, z, wide, deep)) continue;
            boolean free = true;
            // Pris : les autres lieux, les emplacements reserves, et les anciennes copies (meme celles de ce lieu).
            List<Placed> taken = placed(w);
            taken.removeIf(p -> p.name().equals(name));
            taken.addAll(reserved);
            taken.addAll(olds(w));
            for (Placed p : taken) {
                if (x < p.x() + p.sx() + margin && x + wide + margin > p.x() && z < p.z() + p.sz() + margin && z + deep + margin > p.z()) { free = false; break; }
            }
            if (!free) continue;
            // Hors de l'eau, si possible : le biome, lu sans generer le terrain.
            int water = 0;
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
                String biome = w.getBiome(x + (int) ((i + 0.5) * wide / 3.0), 64, z + (int) ((j + 0.5) * deep / 3.0)).getKey().getKey();
                if (biome.contains("ocean") || biome.contains("river")) water++;
            }
            if (water <= 1) return new int[]{x, z};
            if (wet == null) wet = new int[]{x, z};
        }
        return wet;
    }

    // ------------------------------------------------------------------ un seul lieu, tout de suite (/cf test <lieu>)

    /**
     * Ce que {@link #rush} a fait : {@code error} (la demande est refusee, et pourquoi), sinon {@code there} (le lieu
     * etait deja pose : on y est emmene tout de suite), sinon la pose est lancee ou deja en cours ; {@code paused} est
     * alors le lieu dont la pose lui cede la place (ou null), {@code moved} vrai s'il etait pose hors de la bordure et
     * qu'il est repose dedans, {@code extra} vrai si c'est un Echo que le tirage n'avait pas donne a cette map.
     */
    public record Rushed(String error, boolean there, String paused, boolean moved, boolean extra) { }

    /** Vrai si ce lieu pose est dans la bordure de la map (son centre) : on peut s'y rendre. */
    public boolean reachable(Placed p) {
        return Rush.inside(plugin.game().rules().value("bordure"), p.x(), p.z(), p.sx(), p.sz());
    }

    /**
     * Un admin veut essayer ce lieu maintenant. S'il est deja pose sur la map (et dans la bordure), {@code ready} est
     * appele tout de suite avec lui. Sinon lui seul est pose, a l'endroit ou le tirage l'aurait mis, devant la pose
     * en cours s'il y en a une (elle lui cede la place et reprend apres) et plus vite que les autres ; {@code ready}
     * est appele quand il est pret (avec lui), ou s'il ne peut pas l'etre (lieu null, et la raison). Un lieu pose hors de
     * la bordure (pose avec une bordure plus grande) est repose dedans. Un seul lieu est attendu a la fois.
     */
    public Rushed rush(World w, String name, java.util.UUID who, java.util.function.BiConsumer<Placed, String> ready) {
        Sheet s = sheet(name);
        if (s == null) return new Rushed("ce lieu n'a pas de fiche sur ce serveur", false, null, false, false);
        Placed before = find(w, name);
        if (before != null && done(w, before) && reachable(before)) {
            ready.accept(before, null);
            return new Rushed(null, true, null, false, false);
        }
        if (!enabled()) return new Rushed("les lieux sont désactivés (structures.enabled dans config.yml)", false, null, false, false);
        if (urgent != null && !urgent.equals(name))
            return new Rushed("la pose de " + title(urgent) + " est déjà attendue : une seule à la fois, réessaie quand elle est finie", false, null, false, false);
        String no = unusable(s);
        if (no != null) return new Rushed("son monde ne peut pas servir : " + no, false, null, false, false);
        boolean extra = echo(name) && before == null && !drawn(w).contains(name);
        boolean moved = before != null && !reachable(before);
        skipped.remove(name);
        waiting.put(who, ready);
        if (name.equals(urgent)) return new Rushed(null, false, null, urgentMoved || moved, extra);
        urgent = name;
        urgentMoved = false;
        String paused = null;
        Runnable then = null;
        if (working && !name.equals(current) && pasteTotal <= 0) {
            // Un autre lieu en est encore a sa lecture (rien n'est pose) : elle est abandonnee, il sera relu apres.
            reading++;
            working = false;
            paused = current;
            current = null;
            then = () -> scatter(w);
        }
        // Une pose est en cours : si c'est une autre, elle cedera la place a son prochain chunk.
        if (working) return new Rushed(null, false, name.equals(current) || current == null ? null : current, moved, extra);
        // Rien n'est en cours : ce lieu seulement, sans relancer la pose de ceux qui manquent.
        String failed = hurry(w, s, then);
        if (failed != null) {
            urgent = null;
            waiting.clear();
            if (then != null) then.run();
            return new Rushed(failed, false, null, false, false);
        }
        return new Rushed(null, false, paused, moved, extra);
    }

    /**
     * Lance la pose du lieu attendu : la ou il est deja (une pose a reprendre), sinon la ou le tirage le met, dans la
     * bordure. Rend null si elle est lancee, sinon pourquoi elle ne l'est pas.
     */
    private String hurry(World w, Sheet s, Runnable done) {
        String no = unusable(s);
        if (no != null) return "son monde ne peut pas servir : " + no;
        String middle = plugin.getConfig().getString("structures.centre", "jouki");
        final int max = share(w), margin = plugin.getConfig().getInt("structures.marge", 60);
        final int room = s.floating() ? Math.max(max, Math.max(s.sx(), s.sz())) : max;
        int[] cut = cut(s, room);
        Placed before = find(w, s.name());
        boolean keep = before != null && reachable(before);
        int[] at;
        if (keep) at = new int[]{before.x(), before.z()};
        else if (s.name().equals(middle)) {
            at = new int[]{-cut[2] / 2, -cut[3] / 2};
            // Le lieu du centre va au milieu de la map : pas par-dessus un autre lieu, ni une ancienne copie.
            List<Placed> taken = placed(w);
            taken.removeIf(p -> p.name().equals(s.name()));
            taken.addAll(olds(w));
            for (Placed p : taken)
                if (at[0] < p.x() + p.sx() && at[0] + cut[2] > p.x() && at[1] < p.z() + p.sz() && at[1] + cut[3] > p.z())
                    return "le milieu de la map, où il se pose, est déjà pris par " + title(p.name()) + " (/cf regenere pour une map neuve)";
        } else {
            // Le milieu de la map reste au lieu du centre, s'il n'y est pas encore ; l'ancienne copie de ce lieu reste ou elle est.
            List<Placed> reserved = new ArrayList<>();
            Sheet m = sheet(middle);
            if (m != null && find(w, middle) == null) {
                int[] c = cut(m, m.floating() ? Math.max(max, Math.max(m.sx(), m.sz())) : max);
                reserved.add(new Placed(middle, w.getName(), -c[2] / 2, 0, -c[3] / 2, c[2], m.sy(), c[3]));
            }
            if (before != null) reserved.add(before);
            at = spot(w, s.name(), cut[2], cut[3], margin, reserved);
            // La map est pleine : plus pres des autres lieux et de la bordure, mais toujours dedans, sans rien toucher,
            // et assez loin pour que les failles ne se rejoignent pas.
            if (at == null) at = spot(w, s.name(), cut[2], cut[3], Math.min(margin, Math.max(margin / 3, REACH + 10)), reserved);
        }
        if (at == null) return "aucun emplacement libre dans la bordure pour ses " + cut[2] + " x " + cut[3] + " blocs (agrandis-la : /cf regle bordure, ou /cf regenere pour une map neuve)";
        boolean moving = before != null && !keep;
        if (!place(Bukkit.getConsoleSender(), s, w, at[0], at[1], room, done)) return "son monde n'a pas pu être chargé (voir la console)";
        if (moving) urgentMoved = true;
        return null;
    }

    /** Le lieu attendu est pose : ceux qui l'attendaient sont prevenus. */
    private void arrived(Placed box) {
        urgent = null;
        // Repose ailleurs : Anna, ses bulles et les bornes de l'ancien endroit sont oubliees.
        // (pas en pleine partie : cela effacerait aussi les quetes en cours des joueurs)
        if (urgentMoved && (plugin.game().isLobby() || plugin.game().isTest())) plugin.places().reset();
        urgentMoved = false;
        List<java.util.function.BiConsumer<Placed, String>> all = new ArrayList<>(waiting.values());
        waiting.clear();
        for (var ready : all) ready.accept(box, null);
    }

    /** Le lieu attendu ne sera pas pose : ceux qui l'attendaient sont prevenus, et plus rien ne passe devant. */
    private void fail(String reason) {
        urgent = null;
        urgentMoved = false;
        List<java.util.function.BiConsumer<Placed, String>> all = new ArrayList<>(waiting.values());
        waiting.clear();
        for (var ready : all) ready.accept(null, reason);
    }

    /** Ce joueur n'attend plus de lieu (il s'est deconnecte) ; la pose, elle, continue. */
    public void forget(java.util.UUID who) {
        waiting.remove(who);
    }

    /**
     * L'avancement de la pose de ce lieu : {pourcentage, secondes restantes (-1 : on ne sait pas encore)}. Null s'il
     * n'est pas en train d'etre copie (sa lecture n'est pas finie, ou une autre pose doit d'abord lui ceder la place).
     */
    public int[] progress(String name) {
        if (!working || !name.equals(current) || pasteTotal <= 0) return null;
        return new int[]{Rush.percent(pasteDone, pasteTotal), Rush.eta(pasteFrom, pasteDone, pasteTotal, System.currentTimeMillis() - pasteSince)};
    }

    // ------------------------------------------------------------------ la protection

    /**
     * Retire les barrieres invisibles des lieux deja poses sur cette map (les murs de jeu de leur map d'origine), chunk
     * par chunk, sans figer le serveur. Dit a la fin combien il en a retire.
     */
    public void unbar(CommandSender to, World w) {
        final List<int[]> chunks = new ArrayList<>();
        for (Placed p : finished(w)) for (int cx = p.x() >> 4; cx <= (p.x() + p.sx() - 1) >> 4; cx++) for (int cz = p.z() >> 4; cz <= (p.z() + p.sz() - 1) >> 4; cz++) chunks.add(new int[]{cx, cz});
        Msg.send(to, "<gray>Recherche des barrieres invisibles dans " + chunks.size() + " chunks...");
        final BlockData barrier = Material.BARRIER.createBlockData();
        new Object() {
            int i = 0, removed = 0;

            void next() {
                if (!plugin.isEnabled()) return;
                if (i >= chunks.size()) { Msg.send(to, "<green>" + removed + " barriere(s) invisible(s) retiree(s) des lieux."); return; }
                int[] c = chunks.get(i++);
                w.getChunkAtAsync(c[0], c[1]).thenAccept(chunk -> Bukkit.getScheduler().runTask(plugin, () -> {
                    ChunkSnapshot snap = chunk.getChunkSnapshot(false, false, false, false);
                    if (snap.contains(barrier)) for (int y = w.getMinHeight(); y < w.getMaxHeight(); y++) {
                        if (snap.isSectionEmpty((y - w.getMinHeight()) >> 4)) { y |= 15; continue; }
                        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (snap.getBlockType(x, y, z) == Material.BARRIER) { chunk.getBlock(x, y, z).setType(Material.AIR, false); removed++; }
                    }
                    next();
                }));
            }
        }.next();
    }

    /**
     * Un endroit de la map d'origine d'un lieu (ses coordonnees la-bas), la ou il se trouve une fois le lieu pose. Ne
     * depend ni de l'endroit ou le lieu est pose, ni de la facon dont il est decoupe.
     */
    public Location fromSource(World w, Placed p, double sx, double sy, double sz) {
        Sheet s = sheet(p.name());
        List<Integer> cut = plugin.getConfig().getIntegerList(key(w, p.name()) + ".decoupe");
        int cx = cut.size() == 2 ? cut.get(0) : s != null ? s.x1() : 0, cz = cut.size() == 2 ? cut.get(1) : s != null ? s.z1() : 0;
        int sol = plugin.getConfig().getInt(key(w, p.name()) + ".sol", s != null ? s.ground() : 0);
        return new Location(w, p.x() + (sx - cx), level(p) + (sy - sol), p.z() + (sz - cz));
    }

    /** L'inverse : les coordonnees, dans la map d'origine du lieu, d'un endroit de la map de jeu. */
    public double[] toSource(Placed p, Location l) {
        Sheet s = sheet(p.name());
        List<Integer> cut = plugin.getConfig().getIntegerList(key(l.getWorld(), p.name()) + ".decoupe");
        int cx = cut.size() == 2 ? cut.get(0) : s != null ? s.x1() : 0, cz = cut.size() == 2 ? cut.get(1) : s != null ? s.z1() : 0;
        int sol = plugin.getConfig().getInt(key(l.getWorld(), p.name()) + ".sol", s != null ? s.ground() : 0);
        return new double[]{l.getX() - p.x() + cx, l.getY() - level(p) + sol, l.getZ() - p.z() + cz};
    }

    /** Le lieu pose dans lequel se trouve cet endroit (a l'interieur de son contour), ou null. */
    public Placed at(Location l) {
        for (Placed p : finished(l.getWorld())) {
            if (l.getX() >= p.x() && l.getX() < p.x() + p.sx() && l.getZ() >= p.z() && l.getZ() < p.z() + p.sz() && within(l.getWorld(), p, l.getBlockX(), l.getBlockZ())) return p;
        }
        return null;
    }

    /** Vrai si ce bloc est dans un lieu pose, a l'interieur de son contour : la faille n'y creuse pas. */
    private boolean held(Location l) {
        for (Placed p : placed) if (p.contains(l) && within(l.getWorld(), p, l.getBlockX(), l.getBlockZ())) return true;
        return false;
    }

    /** La cle de la regle lieux-proteges : avec oui, les lieux poses se gardent comme avant (non par defaut). */
    public static final String PROTECT = "structures.proteger-les-lieux";

    /**
     * Mise a jour d'un serveur qui gardait ses lieux (l'ancienne cle structures.protegees, game/Rules.java) : le premier
     * administrateur qui se connecte est prevenu que les lieux se cassent maintenant.
     */
    public static final String NOTICE = "structures.annonce-lieux-libres";

    /**
     * Les boites gardees de ce monde : tous ses lieux avec la regle lieux-proteges, sinon ceux dont la pose n'est pas
     * finie et va finir : un lieu en cours de pose ne se casse pas.
     */
    private List<Placed> shielded(World w) {
        boolean rule = plugin.getConfig().getBoolean(PROTECT, false);
        List<Placed> out = new ArrayList<>();
        for (Placed p : placed) if (p.world().equals(w.getName()) && shields(rule, w, p)) out.add(p);
        return out;
    }

    private boolean shields(boolean rule, World w, Placed p) {
        if (rule) return true;
        boolean finished = done(w, p);
        return Guard.shields(false, finished, !finished && resumes(w, p));
    }

    /** Vrai si la pose de ce lieu est finie. */
    private boolean done(World w, Placed p) {
        return plugin.getConfig().getBoolean(key(w, p.name()) + ".finie", false);
    }

    /**
     * Vrai si la pose (pas finie) de ce lieu va finir : elle est en cours, ou elle reprendra au prochain passage du
     * tirage (les lieux sont actifs, c'est la map de jeu, sa fiche est la et son monde n'a pas ete ecarte). Un lieu que la
     * map ne posera plus n'est pas garde pour de bon.
     */
    private boolean resumes(World w, Placed p) {
        Placed now = posing;
        if (working && now != null && now.world().equals(p.world()) && now.name().equals(p.name())) return true;
        return enabled() && w.equals(plugin.game().world()) && !skipped.contains(p.name()) && sheet(p.name()) != null;
    }

    private static boolean inside(List<Placed> boxes, Location l) {
        for (Placed p : boxes) if (p.contains(l)) return true;
        return false;
    }

    /** Le lieu garde ou se trouve cet endroit (sa boite entiere), ou null. */
    private Placed guardOf(Location l) {
        if (placed.isEmpty()) return null;
        boolean rule = plugin.getConfig().getBoolean(PROTECT, false);
        for (Placed p : placed) if (p.contains(l) && shields(rule, l.getWorld(), p)) return p;
        return null;
    }

    private boolean guarded(Location l) {
        return guardOf(l) != null;
    }

    /** Vrai si cet endroit est dans la boite d'un lieu pose (fini ou non). */
    private boolean inPlace(Location l) {
        for (Placed p : placed) if (p.contains(l)) return true;
        // L'ancienne copie d'un lieu repose ailleurs : ses blocs precieux ne lachent toujours rien.
        for (Placed p : olds) if (p.contains(l)) return true;
        return false;
    }

    /** Vrai si ce bloc est le fond lumineux d'une faille (sa lumiere ou son verre) : il ne se ramasse pas, quel que soit le reglage. */
    private boolean riftGlow(Block b) {
        return (GLOW_SET.contains(b.getType()) || GLASS_SET.contains(b.getType())) && (riftOf(b.getWorld(), b.getX(), b.getZ()) != null || fissure(b.getWorld(), b.getX(), b.getZ()));
    }

    /**
     * Vrai pour un bloc precieux qu'un lieu a apporte (Guard.precious : netherite, blocs de diamant, d'or, de fer,
     * balises, enclumes...) : il ne lache rien. Pas celui qu'un joueur y a pose.
     */
    private boolean treasure(Block b) {
        return Guard.precious(b.getType().name()) && !placed.isEmpty() && inPlace(b.getLocation()) && !planted.contains(b.getLocation());
    }

    /**
     * Un lieu pose se casse, se complete, explose et brule comme le reste de la map ; avec la regle lieux-proteges, ou
     * tant que sa pose n'est pas finie, non. Le fond lumineux des failles ne se ramasse jamais. Les elements du jeu
     * poses dans les lieux (Anna, les piliers...) ont leur propre garde : game/Fixtures.java.
     */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Placed p = guardOf(e.getBlock().getLocation());
        if (p != null) {
            e.setCancelled(true);
            boolean rule = plugin.getConfig().getBoolean(PROTECT, false);
            Msg.actionBar(e.getPlayer(), rule ? "<red>Ce lieu est indestructible." : "<red>Ce lieu se pose encore : il ne se casse pas avant la fin de sa pose.");
        }
        else if (riftGlow(e.getBlock())) e.setCancelled(true);
    }

    /** Un bloc precieux du lieu se casse, mais ne lache rien (ni objet ni experience). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreakTreasure(BlockBreakEvent e) {
        if (!treasure(e.getBlock())) return;
        e.setDropItems(false);
        e.setExpToDrop(0);
        Msg.actionBar(e.getPlayer(), "<gold>Ce bloc précieux fait partie du lieu : il ne donne rien.");
    }

    /** Ce qu'un joueur pose (ou casse) lui-meme reste a lui. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBroken(BlockBreakEvent e) {
        if (!planted.isEmpty()) planted.remove(e.getBlock().getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (guarded(e.getBlock().getLocation())) { e.setCancelled(true); return; }
        // Une lumiere ou un verre de couleur pose dans une faille serait pris pour son fond, qui ne se ramasse pas.
        Material m = e.getBlockPlaced().getType();
        if ((GLOW_SET.contains(m) || GLASS_SET.contains(m)) && (riftOf(e.getBlock().getWorld(), e.getBlock().getX(), e.getBlock().getZ()) != null || fissure(e.getBlock().getWorld(), e.getBlock().getX(), e.getBlock().getZ()))) {
            e.setCancelled(true);
            Msg.actionBar(e.getPlayer(), "<red>Ce bloc ne se pose pas dans la faille : on le prendrait pour son fond.");
        }
    }

    /** Un bloc precieux qu'un joueur pose dans un lieu reste a lui : il le reprend en le cassant. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlanted(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (Guard.precious(b.getType().name()) && inPlace(b.getLocation())) planted.add(b.getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        spare(e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        spare(e.blockList());
    }

    /** Retire d'une explosion les blocs des lieux gardes et le fond lumineux des failles. */
    private void spare(List<Block> blocks) {
        if (blocks.isEmpty()) return;
        List<Placed> boxes = shielded(blocks.get(0).getWorld());
        blocks.removeIf(b -> inside(boxes, b.getLocation()) || riftGlow(b));
    }

    /** Une explosion emporte les blocs precieux d'un lieu sans qu'ils lachent rien (une fois l'explosion decidee). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplodeTreasure(EntityExplodeEvent e) {
        strip(e.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplodeTreasure(BlockExplodeEvent e) {
        strip(e.blockList());
    }

    private void strip(List<Block> blocks) {
        if (blocks.isEmpty() || placed.isEmpty()) return;
        blocks.removeIf(b -> {
            if (!treasure(b)) return false;
            b.setType(Material.AIR);
            return true;
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (guarded(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (guarded(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketFillEvent e) {
        if (guarded(e.getBlock().getLocation())) e.setCancelled(true);
    }

    /**
     * Un piston ne deplace ni un lieu garde, ni un bloc precieux d'un lieu (pousse hors de sa boite, il se casserait
     * ailleurs et lacherait ce qu'il vaut).
     */
    @EventHandler(ignoreCancelled = true)
    public void onPistonPush(BlockPistonExtendEvent e) {
        if (moves(e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonPull(BlockPistonRetractEvent e) {
        if (moves(e.getBlocks(), e.getDirection())) e.setCancelled(true);
    }

    private boolean moves(List<Block> blocks, org.bukkit.block.BlockFace dir) {
        if (placed.isEmpty()) return false;
        for (Block b : blocks) {
            if (treasure(b) || guarded(b.getLocation())) return true;
            if (guarded(b.getRelative(dir).getLocation()) || guarded(b.getRelative(dir.getOppositeFace()).getLocation())) return true;
        }
        return false;
    }

    /**
     * Une creature ne prend rien a un lieu garde (un enderman), et un bloc precieux d'un lieu ne tombe pas (une enclume
     * qui tomberait hors de sa boite) ni ne se fait creuser (un wither).
     */
    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) {
        if (placed.isEmpty()) return;
        if (treasure(e.getBlock()) || guarded(e.getBlock().getLocation())) e.setCancelled(true);
    }

    /**
     * Une balise d'un lieu ne se regle pas, quel que soit le reglage : son faisceau reste, mais sa pyramide (le village de
     * RE4 en a quatre, de fer, sur trois etages) donnerait Force ou Resistance, a quarante blocs, a qui paierait un
     * lingot. Celle qu'un joueur pose lui-meme se regle.
     */
    @EventHandler(ignoreCancelled = true)
    public void onBeacon(org.bukkit.event.player.PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK || b == null || b.getType() != Material.BEACON) return;
        if (!treasure(b) && !guarded(b.getLocation())) return;
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        Msg.actionBar(e.getPlayer(), "<red>Cette balise fait partie du lieu : elle ne se règle pas.");
    }

    /**
     * Le decor d'un lieu garde ne tombe pas et ne se pille pas : un cadre ne se decroche pas (ni tout seul, quand son
     * mur n'est pas encore pose, ni sous les coups), on ne prend pas ce que portent les cadres et les porte-armures.
     * Pendant la pose, c'est ce qui retient les cadres dont le mur arrive avec le chunk suivant. Le decor garni d'un lieu
     * (DECOR) est garde de meme, quel que soit le reglage.
     * Dans un lieu qui n'est pas garde, un tableau, un cadre vide ou un porte-armures nu se decroche ou se casse sous les
     * coups ou dans une explosion, mais pas tout seul : celui dont le mur n'a pas ete pose (au bord du lieu, la ou le
     * socle l'a ecarte) reste accroche, au lieu de tomber quand un joueur passe.
     */
    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(org.bukkit.event.hanging.HangingBreakEvent e) {
        if (loot(e.getEntity()) || guarded(e.getEntity().getLocation())) e.setCancelled(true);
        else if (e.getCause() == org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.PHYSICS && inPlace(e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecorHit(org.bukkit.event.entity.EntityDamageEvent e) {
        if (decor(e.getEntity()) && (loot(e.getEntity()) || guarded(e.getEntity().getLocation()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onStand(org.bukkit.event.player.PlayerArmorStandManipulateEvent e) {
        if (loot(e.getRightClicked()) || guarded(e.getRightClicked().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFrame(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof Hanging && (loot(e.getRightClicked()) || guarded(e.getRightClicked().getLocation()))) e.setCancelled(true);
    }

    /** La clef, dans un chunk, qui dit que le decor garni des lieux d'avant (poses sans DECOR) y a ete marque. */
    private NamespacedKey decorDone;

    /**
     * Les lieux poses par une version d'avant n'ont pas leur decor garni marque : il l'est une fois, au premier
     * chargement de chacun de leurs chunks. (Ces versions gardaient les lieux : un joueur n'a pas pu y garnir un cadre ou
     * un porte-armures.)
     */
    @EventHandler
    public void decorOfOldPlaces(org.bukkit.event.world.EntitiesLoadEvent e) {
        if (placed.isEmpty() || e.getEntities().isEmpty()) return;
        Chunk c = e.getChunk();
        World w = c.getWorld();
        int x0 = c.getX() << 4, z0 = c.getZ() << 4;
        List<Placed> old = new ArrayList<>();
        for (Placed p : placed)
            if (p.world().equals(w.getName()) && p.x() < x0 + 16 && p.x() + p.sx() > x0 && p.z() < z0 + 16 && p.z() + p.sz() > z0
                    && !plugin.getConfig().getBoolean(key(w, p.name()) + ".decor-marque", false) && done(w, p)) old.add(p);
        if (old.isEmpty()) return;
        if (decorDone == null) decorDone = new NamespacedKey(plugin, "decor_lieux");
        if (c.getPersistentDataContainer().has(decorDone, PersistentDataType.BYTE)) return;
        for (Entity en : e.getEntities()) if ((en instanceof ArmorStand || en instanceof ItemFrame) && garnished(en) && inside(old, en.getLocation())) en.addScoreboardTag(DECOR);
        c.getPersistentDataContainer().set(decorDone, PersistentDataType.BYTE, (byte) 1);
    }

    /** Le premier administrateur qui se connecte apres la mise a jour apprend que les lieux ne sont plus gardes. */
    @EventHandler
    public void onAdminJoin(org.bukkit.event.player.PlayerJoinEvent e) {
        if (!plugin.getConfig().getBoolean(NOTICE, false) || !e.getPlayer().hasPermission("crossfight.admin")) return;
        org.bukkit.entity.Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !plugin.getConfig().getBoolean(NOTICE, false)) return;
            plugin.getConfig().set(NOTICE, null);
            plugin.saveConfig();
            if (plugin.getConfig().getBoolean(PROTECT, false)) return;
            Msg.send(p, "<yellow>Mise à jour : les lieux posés se cassent maintenant comme le reste de la map (l'ancienne clé <white>structures.protegees</white> a été retirée de config.yml)."
                    + " Leurs blocs précieux ne donnent rien, et leur décor garni ne se pille pas. Pour les protéger comme avant : <white>/cf regle lieux-proteges oui</white>.");
        }, 60L);
    }

    /**
     * Pendant qu'un lieu se pose, rien ne tombe au sol dans sa boite (un objet qui se detacherait malgre tout), quel que
     * soit le reglage. Les autres lieux, eux, n'y sont pour rien : ce qu'un joueur y fait tomber reste.
     */
    @EventHandler(ignoreCancelled = true)
    public void onDrop(org.bukkit.event.entity.ItemSpawnEvent e) {
        Placed box = posing;
        if (working && box != null && box.contains(e.getLocation())) e.setCancelled(true);
    }
}
