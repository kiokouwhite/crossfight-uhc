package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.ArenaWorlds;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La salle des mini-jeux (/cf minijeu) : une salle fermee, dans un monde vide a part, avec un poste par mini-jeu du
 * plugin, en cercle autour de l'arrivee. Un clic droit sur un poste lance son jeu : les quatorze enigmes de la reserve
 * des Echos, le casse-briques, le jeu de tir d'Anna, le tir d'Hyrule, la simulation d'Anna et sa forge.
 * <ul>
 * <li>Reservee aux administrateurs, hors partie (au lobby ou en mode test), comme /cf test &lt;lieu&gt;.</li>
 * <li>Le temps de la visite, les cases vides de la barre du joueur portent un jeton ({@link #token}) : main vide, un
 * clic droit dans le vide n'est pas envoye au serveur, et les tableaux ne le recevraient pas.</li>
 * <li>Rien n'y est gagne : ni experience, ni droit de fabrication, ni materiaux, ni point d'arme, et aucune quete n'avance
 * (la salle ne passe jamais par Quests ; Shooter, Runner et Rhythm demandent {@link #has} avant de donner).</li>
 * <li>Un joueur est dans la salle tant qu'on sait d'ou il vient ({@link #back}) : la commande une seconde fois l'y
 * ramene. S'il part autrement (/cf lobby, /cf test, une partie qui commence), sa place est oubliee.</li>
 * <li>La salle est rebatie en entier a chaque ouverture (blocs et postes), et ses postes sont retires quand le dernier
 * joueur en sort. Rien n'y casse, ne s'y pose ni ne s'y blesse.</li>
 * </ul>
 */
public final class Arcade implements Listener {

    /** Le monde de la salle. */
    public static final String WORLD = "crossfight_minijeux";

    /** Les postes hors de la reserve des enigmes, par nom, avec leur titre. */
    private static final Map<String, String> EXTRAS = new LinkedHashMap<>();
    static {
        EXTRAS.put("briques", "Le casse-briques");
        EXTRAS.put("tir", "Le jeu de tir d'Anna");
        EXTRAS.put("hyrule", "Le tir d'Hyrule");
        EXTRAS.put("simulation", "La simulation d'Anna");
        EXTRAS.put("forge", "La forge d'Anna");
    }

    /** Tous les postes, dans l'ordre du cercle : les enigmes de la reserve, puis les autres jeux. */
    public static List<String> stationIds() {
        List<String> all = new ArrayList<>(Puzzles.KINDS);
        all.addAll(EXTRAS.keySet());
        return all;
    }

    private static String title(String id) {
        String extra = EXTRAS.get(id);
        return extra != null ? extra : Puzzles.title(id);
    }

    private final CrossfightPlugin plugin;
    private final NamespacedKey post;
    private final NamespacedKey token;
    /** D'ou vient chaque joueur de la salle : c'est ce qui fait qu'il y est. */
    private final Map<UUID, Location> back = new HashMap<>();
    /** Les postes caches a un joueur tant que son jeu est ouvert. */
    private final Map<UUID, List<Entity>> hidden = new HashMap<>();
    /** Les postes dresses, par nom : le bloc, la boite de clic, l'etiquette. */
    private final Map<String, List<Entity>> stations = new LinkedHashMap<>();

    public Arcade(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.post = new NamespacedKey(plugin, "minijeu_poste");
        this.token = new NamespacedKey(plugin, "minijeu_jeton");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 5L);
    }

    /** Vrai si ce joueur est dans la salle des mini-jeux (y compris le temps d'une salle noire de forge ou de simulation). */
    public boolean has(Player p) {
        return back.containsKey(p.getUniqueId());
    }

    /** Ou renvoyer un joueur dont le point de retour ne vaut plus rien : la plateforme du lobby (aussi en mode test, comme TestMode.leave). */
    private Location fallback() {
        GameManager g = plugin.game();
        return g.isLobby() || g.isTest() ? g.lobbySpot() : g.world().getSpawnLocation();
    }

    // ------------------------------------------------------------------ le jeton en main

    private boolean isToken(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(token, PersistentDataType.STRING);
    }

    /**
     * Met un jeton dans chaque case vide de la barre : main vide, le client n'envoie rien pour un clic droit dans le
     * vide, et il espace les clics gauches ; les tableaux (Puzzles.onUse) ne repondraient qu'a moitie. Toutes les cases,
     * parce que la forge change la case tenue. Ce que le joueur portait deja n'est pas touche.
     */
    private void giveTokens(Player p) {
        var inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && !it.getType().isAir()) continue;
            inv.setItem(i, com.kiokouwhite.crossfight.util.Items.tag(com.kiokouwhite.crossfight.util.Items.of(Material.PAPER, "<aqua>Jeton de la salle des mini-jeux",
                    List.of("<gray>Clic droit ou gauche : jouer sur le tableau.", "<gray>Repris à la sortie de la salle.")), token, "1"));
        }
    }

    /** Reprend les jetons de ce joueur, ou qu'ils soient dans son inventaire. */
    private void takeTokens(Player p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (isToken(inv.getItem(i))) inv.setItem(i, null);
        if (isToken(p.getItemOnCursor())) p.setItemOnCursor(null);
    }

    // ------------------------------------------------------------------ entrer, sortir

    /** Emmene ce joueur dans la salle (rebatie si elle etait vide). Faux, avec un message, si ce n'est pas possible. */
    public boolean enter(Player p) {
        GameManager game = plugin.game();
        if (has(p)) return true;
        if (!game.isLobby() && !game.isTest()) {
            Msg.send(p, "<red>Une partie est en cours : <white>/cf minijeu<red> attend qu'elle soit finie (<white>/cf stop<red>).");
            return false;
        }
        // Partie finie mais pas encore rangee : les survivants ont encore leur personnage et leurs objets sur la map.
        if (game.state() == GameState.ENDED) {
            Msg.send(p, "<red>La partie vient de finir : reviens d'abord au lobby (<white>/cf lobby<red>).");
            return false;
        }
        // Un testeur a son personnage, ses objets et ses capacites : ils n'ont rien a faire devant les tableaux.
        if (plugin.testMode().isTester(p) || plugin.selection().isPreviewing(p) || plugin.testMode().thirdPerson().isActive(p)) {
            Msg.send(p, "<red>Quitte d'abord le mode test (<white>/cf test<red>).");
            return false;
        }
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
            Msg.send(p, "<red>En spectateur, les postes ne se cliquent pas : reviens d'abord au lobby (<white>/cf lobby<red>).");
            return false;
        }
        // Un tableau ou une forge deja ouverts (/cf enigme, /cf rythme) : fermes d'abord, pour repartir de la vraie place du joueur.
        plugin.quests().puzzles().close(p);
        plugin.rhythm().quit(p);
        World w;
        try {
            w = ArenaWorlds.get(WORLD);
        } catch (RuntimeException ex) {
            Msg.send(p, "<red>La salle des mini-jeux n'a pas pu être créée (voir la console).");
            plugin.getLogger().warning("Salle des mini-jeux : " + ex.getMessage());
            return false;
        }
        w.setAutoSave(false);
        if (back.isEmpty()) build(w);
        UUID id = p.getUniqueId();
        String from = p.getWorld().getName();
        // (reste d'une sortie ratee : on ne revient pas dans la salle elle-meme)
        Location origin = ArcadeRing.keeps(from, WORLD, Rhythm.ROOM_WORLD) ? fallback() : p.getLocation();
        // avant le voyage : le changement de monde est annonce pendant le teleport, et doit deja trouver le joueur dans la salle
        back.put(id, origin);
        if (!p.teleport(new Location(w, 0.5, ArenaWorlds.FLOOR_Y + 1, 0.5, 0f, 0f))) {
            back.remove(id);
            if (back.isEmpty()) teardown();
            Msg.send(p, "<red>Impossible de t'emmener dans la salle des mini-jeux.");
            return false;
        }
        p.setFallDistance(0);
        plugin.hostTools().refresh(p);
        giveTokens(p);
        Msg.send(p, "<white>Salle des mini-jeux : <aqua>" + stations.size() + " postes</aqua> en cercle, un par mini-jeu. <aqua>Clic droit</aqua> sur un poste pour jouer,"
                + " s'accroupir ferme le jeu. <gray>Rien n'est gagné ici (ni expérience, ni récompense, ni quête). <white>/cf minijeu</white> à nouveau pour repartir.");
        return true;
    }

    /** Ramene ce joueur d'ou il venait (ou au lobby si cet endroit n'existe plus). Sans effet s'il n'est pas dans la salle. */
    public void leave(Player p, boolean tell) {
        UUID id = p.getUniqueId();
        if (!back.containsKey(id)) return;
        // une salle noire (simulation, forge) ramene d'abord dans la salle
        if (plugin.quests() != null) plugin.quests().puzzles().close(p);
        if (plugin.rhythm() != null) plugin.rhythm().quit(p);
        show(p);
        // avant le voyage, pour la meme raison qu'a l'entree
        Location to = back.remove(id);
        if (to == null || !to.isWorldLoaded()) to = fallback();
        if (!p.isDead()) {
            p.teleport(to);
            p.setFallDistance(0);
        }
        takeTokens(p);
        plugin.hostTools().refresh(p);
        if (tell) Msg.send(p, "<gray>Tu quittes la salle des mini-jeux.");
        if (back.isEmpty()) teardown();
    }

    /** Une partie commence, ou le plugin s'arrete : tout le monde sort, la salle se vide. */
    public void closeAll() {
        for (UUID id : new ArrayList<>(back.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            Msg.send(p, "<yellow>La salle des mini-jeux ferme.");
            leave(p, false);
        }
        back.clear();
        hidden.clear();
        teardown();
    }

    /**
     * Le joueur est parti de la salle par un autre chemin : on oublie sa place, sans le deplacer. Son tableau et sa
     * forge sont fermes sans retour : parti depuis une salle noire, leur point de retour est dans la salle, et ils l'y
     * rameneraient au tick suivant.
     */
    private void forget(Player p) {
        if (back.remove(p.getUniqueId()) == null) return;
        plugin.quests().puzzles().drop(p);
        plugin.rhythm().drop(p);
        show(p);
        takeTokens(p);
        plugin.hostTools().refresh(p);
        if (back.isEmpty()) teardown();
    }

    /** Remontre a ce joueur les postes qu'on lui cachait. */
    private void show(Player p) {
        List<Entity> gone = hidden.remove(p.getUniqueId());
        if (gone != null) for (Entity x : gone) if (x.isValid()) p.showEntity(plugin, x);
    }

    /**
     * Toutes les cinq ticks : les postes d'un joueur reparaissent quand son jeu est ferme et qu'il est revenu dans la salle ; et
     * personne ne reste dans la salle sans y etre entre par la commande (retour d'un mode test lance depuis la salle,
     * reconnexion apres un arret brutal, salle noire quittee apres un /cf lobby).
     */
    private void tick() {
        World w = Bukkit.getWorld(WORLD);
        if (w == null) return;
        for (UUID id : new ArrayList<>(hidden.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) { hidden.remove(id); continue; }
            if (p.getWorld().equals(w) && !plugin.quests().puzzles().isOpen(p)) show(p);
        }
        for (Player p : new ArrayList<>(w.getPlayers())) {
            if (has(p) || p.isDead()) continue;
            takeTokens(p);
            p.teleport(fallback());
            p.setFallDistance(0);
        }
    }

    // ------------------------------------------------------------------ la salle

    /**
     * Batit la salle, a neuf : une boite de beton noir de 41 x 41, haute de sept blocs, eclairee, et ses postes. Tout ce
     * qui s'y trouvait (blocs, entites) est remplace : la batir deux fois donne la meme salle.
     */
    private void build(World w) {
        int f = ArenaWorlds.FLOOR_Y, half = ArcadeRing.HALF;
        // les postes ne sont pas enregistres avec le monde : leurs chunks restent charges tant que la salle sert
        for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) w.addPluginChunkTicket(cx, cz, plugin);
        for (Entity e : w.getEntities()) if (!(e instanceof Player)) e.remove();
        stations.clear();
        for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
            boolean wall = Math.abs(x) == half || Math.abs(z) == half;
            w.getBlockAt(x, f - 1, z).setType(Material.BEDROCK, false);
            w.getBlockAt(x, f, z).setType(Material.POLISHED_BLACKSTONE, false);
            for (int y = f + 1; y <= f + 7; y++) w.getBlockAt(x, y, z).setType(wall ? Material.BLACK_CONCRETE : Material.AIR, false);
            w.getBlockAt(x, f + 8, z).setType(Material.BLACK_CONCRETE, false);
        }
        // des lumieres invisibles, qu'on traverse : rien ne gene les tableaux
        for (int x = -15; x <= 15; x += 5) for (int z = -15; z <= 15; z += 5) {
            org.bukkit.block.Block lamp = w.getBlockAt(x, f + 5, z);
            lamp.setType(Material.LIGHT, false);
            if (lamp.getBlockData() instanceof org.bukkit.block.data.type.Light light) { light.setLevel(15); lamp.setBlockData(light, false); }
        }
        List<String> ids = stationIds();
        int[][] spots = ArcadeRing.spots(ids.size(), ArcadeRing.RADIUS);
        for (int i = 0; i < ids.size(); i++) {
            w.getBlockAt(spots[i][0], f, spots[i][1]).setType(Material.SEA_LANTERN, false);
            stations.put(ids.get(i), station(new Location(w, spots[i][0] + 0.5, f + 1, spots[i][1] + 0.5), ids.get(i)));
        }
    }

    /** Un poste : le bloc qui brille, sa boite de clic (qui porte le nom du jeu) et son etiquette, vus de tous. */
    private List<Entity> station(Location at, String id) {
        World w = at.getWorld();
        Material block;
        Color glow;
        switch (id) {
            case "briques" -> { block = Material.BRICKS; glow = Color.ORANGE; }
            case "tir" -> { block = Material.REDSTONE_BLOCK; glow = Color.RED; }
            case "hyrule" -> { block = Material.EMERALD_BLOCK; glow = Color.LIME; }
            case "simulation" -> { block = Material.GILDED_BLACKSTONE; glow = Color.YELLOW; }
            case "forge" -> { block = Material.ANVIL; glow = Color.SILVER; }
            default -> { block = Material.CRYING_OBSIDIAN; glow = Color.AQUA; }
        }
        List<Entity> made = new ArrayList<>();
        made.add(w.spawn(at, BlockDisplay.class, d -> {
            Fixtures.mark(d);
            d.setPersistent(false);
            d.setBlock(block.createBlockData());
            d.setGlowing(true);
            d.setGlowColorOverride(glow);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(-0.35f, 0f, -0.35f), new Quaternionf(), new Vector3f(0.7f, 2.4f, 0.7f), new Quaternionf()));
        }));
        made.add(w.spawn(at, Interaction.class, d -> {
            Fixtures.mark(d);
            d.setPersistent(false);
            d.setInteractionWidth(1.1f);
            d.setInteractionHeight(2.5f);
            d.getPersistentDataContainer().set(post, PersistentDataType.STRING, id);
        }));
        made.add(w.spawn(at.clone().add(0, 2.8, 0), TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(0.6f);
            d.text(Msg.mm("<aqua>" + title(id) + "\n<gray>" + id + "\n<white>clic droit"));
        }));
        return made;
    }

    /** La salle ne sert plus : ses postes s'en vont, ses chunks peuvent se decharger. */
    private void teardown() {
        for (List<Entity> l : stations.values()) for (Entity x : l) x.remove();
        stations.clear();
        World w = Bukkit.getWorld(WORLD);
        if (w != null) w.removePluginChunkTickets(plugin);
    }

    // ------------------------------------------------------------------ les postes

    /**
     * Un clic droit sur un poste : son jeu s'ouvre a ce joueur. Tous les postes se cachent pour lui tant qu'il joue :
     * le sien est derriere le tableau, et Puzzles.calm ne cacherait des autres que le bloc qui brille, pas l'etiquette.
     */
    @EventHandler
    public void onStation(PlayerInteractEntityEvent e) {
        String id = e.getRightClicked().getPersistentDataContainer().get(post, PersistentDataType.STRING);
        if (id == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Puzzles puzzles = plugin.quests().puzzles();
        if (!has(p) || puzzles.isOpen(p)) return;                // son jeu est ouvert : le clic est pour lui
        Location at = e.getRightClicked().getLocation();
        if (id.equals("forge")) {
            // la forge s'ouvre par son menu, puis emmene dans sa salle noire : rien a cacher ici
            plugin.rhythm().open(p);
            return;
        }
        // cache avant l'ouverture : le tableau ne le remontrera pas a notre place en se fermant (Puzzles.calm ne prend que ce qui se voit)
        show(p);
        List<Entity> gone = new ArrayList<>();
        for (List<Entity> l : stations.values()) for (Entity x : l) if (x.isValid()) { p.hideEntity(plugin, x); gone.add(x); }
        hidden.put(p.getUniqueId(), gone);
        switch (id) {
            case "briques" -> {
                int[] got = {0};
                puzzles.openBreakout(p, at, () -> got[0], 15, () -> {
                    if (++got[0] >= 15) { puzzles.close(p); Msg.send(p, "<green>Quinze pommes : épreuve réussie. " + FREE); }
                });
            }
            case "tir" -> puzzles.openShooter(p, at, () -> 0);
            // une cible dans la pierre, pas le plan d'amelioration : rien n'est a gagner (le droit de fabrication se donne dans ArmorUpgrades, qu'on ne touche pas)
            case "hyrule" -> puzzles.openGridshot(p, at, new ItemStack(Material.TARGET), who -> Msg.send(who, "<green>La pierre a cédé. " + FREE));
            case "simulation" -> puzzles.openRunner(p, at);
            default -> puzzles.open(p, id, at, null, who -> {
                Msg.send(who, "<green>Énigme résolue : " + title(id) + ". " + FREE);
                who.playSound(who.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.3f);
            });
        }
    }

    private static final String FREE = "<gray>(salle des mini-jeux : sans récompense)";

    // ------------------------------------------------------------------ la salle est gardee

    private static boolean inRoom(Entity e) {
        return e.getWorld().getName().equals(WORLD);
    }

    @EventHandler
    public void onRoomBreak(BlockBreakEvent e) { if (inRoom(e.getPlayer())) e.setCancelled(true); }

    @EventHandler
    public void onRoomPlace(BlockPlaceEvent e) { if (inRoom(e.getPlayer())) e.setCancelled(true); }

    /** (les clics des tableaux passent quand meme : Puzzles ne regarde pas si l'evenement est annule) */
    @EventHandler
    public void onRoomUse(PlayerInteractEvent e) { if (inRoom(e.getPlayer())) e.setCancelled(true); }

    @EventHandler
    public void onRoomHurt(EntityDamageEvent e) { if (inRoom(e.getEntity())) e.setCancelled(true); }

    @EventHandler
    public void onRoomDrop(PlayerDropItemEvent e) { if (inRoom(e.getPlayer())) e.setCancelled(true); }

    @EventHandler
    public void onRoomHunger(FoodLevelChangeEvent e) { if (inRoom(e.getEntity())) e.setCancelled(true); }

    // ------------------------------------------------------------------ qui est dans la salle

    /** Le joueur arrive ailleurs que dans la salle ou une salle noire (/cf lobby, /cf test, une partie) : il n'y est plus. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (has(p) && !ArcadeRing.keeps(p.getWorld().getName(), WORLD, Rhythm.ROOM_WORLD)) forget(p);
    }

    /** Reste d'un arret brutal du serveur : les jetons ne sortent pas de la salle. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!has(e.getPlayer())) takeTokens(e.getPlayer());
    }

    /** Apres Puzzles et Rhythm, qui le ramenent de leur salle noire : il se deconnecte la d'ou il venait, pas dans la salle. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent e) {
        leave(e.getPlayer(), false);
        hidden.remove(e.getPlayer().getUniqueId());
    }
}
