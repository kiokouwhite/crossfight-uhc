package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.character.Licence;
import com.kiokouwhite.crossfight.listener.DamageListener;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.team.TeamSize;
import com.kiokouwhite.crossfight.util.ArenaWorlds;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.ChoiceMenu;
import com.kiokouwhite.crossfight.util.Clones;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Mannequins;
import com.kiokouwhite.crossfight.util.Msg;
import com.kiokouwhite.crossfight.util.Skins;
import com.kiokouwhite.crossfight.util.TempBlocks;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Le mode PvP (/cf pvp) : des matchs par manches, en 1v1, 2v2 ou 3v3, hors de toute partie, sur une arene au choix (la
 * fosse de Regna Ferox, une plateforme, la foret du mode test, ou le monde d'origine d'un lieu installe). Chacun prend
 * le personnage qu'il veut, sans licence d'equipe ; un combattant a terre regarde la fin de la manche en spectateur.
 *
 * <p>Le mode a son propre etat de jeu (GameState.PVP), compte comme « en cours » : capacites, degats et recharges
 * marchent comme en partie, sans vies, sans evenements et sans les libertes du mode test. Ceux qui ne sont pas dans une
 * equipe restent au lobby, a l'abri.
 */
public final class PvpMode implements Listener {

    private enum Phase { ATTENTE, PREPARATION, COMBAT, PAUSE }

    /** Une map : son nom de commande, son titre, son icone, et si c'est le monde d'un lieu (qu'on ne doit pas abimer). */
    public record Arena(String id, String title, Material icon, boolean place) { }

    private static final String DUMMY_TAG = "cf_pvp";
    private static final String[] SIDE = {"rouge", "bleu"};
    private static final String[] COLOR = {"<red>", "<blue>"};
    private static final int FEROX_Y = 64, PLATFORM = 26;

    private final CrossfightPlugin plugin;
    private final PvpRules rules;
    private final Team[] sides = new Team[2];
    private final Map<UUID, Character> picks = new HashMap<>();
    /** La licence qu'un hote a attribuee a un joueur : il ne choisit son personnage que dans celle-la. */
    private final Map<UUID, Licence> licences = new HashMap<>();
    private final Set<UUID> fighters = new HashSet<>(), down = new HashSet<>(), watchers = new HashSet<>();
    private final List<LivingEntity> dummies = new ArrayList<>();
    private final int[] score = new int[2];
    private Phase phase = Phase.ATTENTE;
    private int round, clock, dummySide = -1;
    private boolean matchOver;
    private String map = "ferox";
    private World world;
    private final Location[] spawns = new Location[2];
    private Location centre;
    /** Les bornes de la map (x1, z1, x2, z2) : un combattant qui en sort revient a son depart. */
    private int[] bounds;
    /** Les mondes de lieu dont on a coupe la sauvegarde, et ce qu'elle valait avant. */
    private final Map<World, Boolean> saved = new HashMap<>();

    public PvpMode(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.rules = new PvpRules(plugin);
    }

    public PvpRules rules() { return rules; }
    public boolean isOpen() { return plugin.game().state() == GameState.PVP; }
    public boolean inMatch() { return phase != Phase.ATTENTE; }
    public boolean friendlyFire() { return isOpen() && rules.on("tir-allie"); }

    /** Vrai pour un joueur inscrit dans une des deux equipes. */
    public boolean member(Player p) { return side(p) >= 0; }

    private int side(Player p) {
        if (!isOpen()) return -1;
        Team t = plugin.players().get(p).team();
        return t == null ? -1 : t == sides[0] ? 0 : t == sides[1] ? 1 : -1;
    }

    /** Vrai pour un combattant debout dans la manche en cours. */
    public boolean fighting(Player p) {
        return isOpen() && phase == Phase.COMBAT && fighters.contains(p.getUniqueId()) && !down.contains(p.getUniqueId());
    }

    private int size() { return rules.value("format") + 1; }

    // ------------------------------------------------------------------ les maps

    /** Les maps jouables : les trois arenes du plugin, puis les lieux installes sur ce serveur. */
    public List<Arena> arenas() {
        List<Arena> out = new ArrayList<>();
        out.add(new Arena("ferox", "Arene de Regna Ferox", Material.YELLOW_TERRACOTTA, false));
        out.add(new Arena("plateforme", "Plateforme", Material.SMOOTH_STONE, false));
        out.add(new Arena("foret", "Foret d'epiceas", Material.SPRUCE_SAPLING, false));
        try {
            for (Structures.Sheet s : plugin.structures().sheets()) {
                if (ComingSoon.hiddenPlace(s.name()) || plugin.structures().unusable(s) != null) continue;
                // Les lieux a peine ebauches (quelques blocs) ne font pas une map.
                if (s.sx() < 48 || s.z2() - s.z1() + 1 < 48) continue;
                String title = s.title() != null && !s.title().isBlank() ? s.title() : plugin.structures().title(s.name());
                out.add(new Arena(s.name(), title, Material.FILLED_MAP, true));
            }
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Mode PvP : les lieux n'ont pas pu etre listes (" + e.getMessage() + ").");
        }
        return out;
    }

    private Arena arena(String id) {
        for (Arena a : arenas()) if (a.id().equalsIgnoreCase(id)) return a;
        return null;
    }

    /** Prepare la map courante : son monde, les deux departs, ses bornes. Faux si elle ne peut pas servir. */
    private boolean prepare() {
        Arena a = arena(map);
        if (a == null) return false;
        switch (a.id()) {
            case "ferox" -> {
                world = ArenaWorlds.get("crossfight_pvp");
                if (!RegnaFerox.arenaAt(world, 0, FEROX_Y, 0)) RegnaFerox.raiseAt(plugin, world, 0, FEROX_Y, 0);
                spawns[0] = new Location(world, 0.5, FEROX_Y + 1, -19.5, 0, 0);
                spawns[1] = new Location(world, 0.5, FEROX_Y + 1, 20.5, 180, 0);
                bounds = new int[] {-60, -60, 60, 60};
            }
            case "plateforme" -> {
                world = ArenaWorlds.get("crossfight_pvp_plateforme");
                if (world.getBlockAt(0, ArenaWorlds.FLOOR_Y, 0).getType() == Material.AIR) platform(world);
                spawns[0] = new Location(world, -19.5, ArenaWorlds.FLOOR_Y + 1, 0.5, -90, 0);
                spawns[1] = new Location(world, 20.5, ArenaWorlds.FLOOR_Y + 1, 0.5, 90, 0);
                bounds = new int[] {-PLATFORM, -PLATFORM, PLATFORM, PLATFORM};
            }
            case "foret" -> {
                world = TestMode.treeWorld();
                spawns[0] = stand(world, -22, 0, ArenaWorlds.FLOOR_Y, -90);
                spawns[1] = stand(world, 22, 0, ArenaWorlds.FLOOR_Y, 90);
                bounds = new int[] {-46, -46, 46, 46};
            }
            default -> {
                Structures.Sheet s = plugin.structures().sheet(a.id());
                World w = s == null ? null : plugin.structures().source(s);
                if (w == null) return false;
                // Le monde d'origine d'un lieu sert aussi a le poser sur les maps : rien de ce qui s'y passe n'est garde.
                if (!saved.containsKey(w)) { saved.put(w, w.isAutoSave()); w.setAutoSave(false); }
                world = w;
                int d = Math.max(10, Math.min(30, s.sx() / 5));
                spawns[0] = stand(w, s.heartX() - d, s.heartZ(), s.ground(), -90);
                spawns[1] = stand(w, s.heartX() + d, s.heartZ(), s.ground(), 90);
                bounds = new int[] {s.x1() - 4, s.z1() - 4, s.x2() + 4, s.z2() + 4};
            }
        }
        centre = spawns[0].clone().add(spawns[1]).multiply(0.5);
        centre.setY(Math.max(spawns[0].getY(), spawns[1].getY()) + 8);
        return true;
    }

    /** La plateforme : un sol de pierre lisse entre des murs invisibles, avec quelques murets pour se couvrir. */
    private static void platform(World w) {
        ArenaWorlds.buildPlatform(w, PLATFORM, Material.SMOOTH_STONE, Material.BARRIER, 24);
        int y = ArenaWorlds.FLOOR_Y;
        int[][] walls = {{-8, -8}, {8, 8}, {-8, 8}, {8, -8}, {0, -15}, {0, 15}};
        for (int[] c : walls) {
            for (int i = -2; i <= 2; i++) for (int h = 1; h <= 3; h++) {
                boolean alongX = c[1] != 0 && c[0] == 0;
                w.getBlockAt(c[0] + (alongX ? i : 0), y + h, c[1] + (alongX ? 0 : i)).setType(h == 3 ? Material.STONE_BRICK_SLAB : Material.STONE_BRICKS, false);
            }
        }
        for (int h = 1; h <= 4; h++) w.getBlockAt(0, y + h, 0).setType(Material.CHISELED_STONE_BRICKS, false);
    }

    /** Un endroit ou tenir debout pres de (x, z) : un bloc plein sous deux blocs libres, cherche autour du sol annonce. */
    private static Location stand(World w, int x, int z, int ground, float yaw) {
        for (int r = 0; r <= 10; r++) {
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                for (int y = ground + 24; y >= ground - 16; y--) {
                    Block b = w.getBlockAt(x + dx, y, z + dz);
                    if (!b.getType().isSolid() || b.getType() == Material.BARRIER) continue;
                    if (b.getRelative(0, 1, 0).isPassable() && b.getRelative(0, 2, 0).isPassable()
                            && !b.getRelative(0, 1, 0).isLiquid() && !b.getRelative(0, 2, 0).isLiquid()) {
                        return new Location(w, x + dx + 0.5, y + 1, z + dz + 0.5, yaw, 0);
                    }
                    break;   // un toit, un arbre : cette colonne ne convient pas, on essaie la suivante
                }
            }
        }
        return new Location(w, x + 0.5, ground + 1, z + 0.5, yaw, 0);
    }

    // ------------------------------------------------------------------ ouvrir, fermer

    /** Ouvre le mode : le serveur quitte le lobby pour l'etat PvP, deux equipes vides attendent leurs joueurs. */
    public void open(CommandSender by) {
        GameManager game = plugin.game();
        if (isOpen()) { Msg.send(by, "<yellow>Le mode PvP est deja ouvert : <white>/cf pvp<yellow>."); return; }
        if (game.state() != GameState.LOBBY) { Msg.send(by, "<red>Le mode PvP s'ouvre depuis le lobby : arrete d'abord la partie ou le mode test (<white>/cf stop<red>)."); return; }
        plugin.arcade().closeAll();
        game.enterPvpState();
        sides[0] = plugin.teams().create(TeamSize.TRIO);
        sides[1] = plugin.teams().create(TeamSize.TRIO);
        phase = Phase.ATTENTE;
        picks.clear(); licences.clear(); fighters.clear(); down.clear(); watchers.clear();
        score[0] = score[1] = 0;
        // La fosse de Ferox se batit par tranches : autant commencer tout de suite.
        if (arena(map) == null) map = "ferox";
        World w = ArenaWorlds.get("crossfight_pvp");
        if (!RegnaFerox.arenaAt(w, 0, FEROX_Y, 0)) RegnaFerox.raiseAt(plugin, w, 0, FEROX_Y, 0);
        for (Player p : Bukkit.getOnlinePlayers()) { p.getInventory().clear(); plugin.scoreboard().refresh(p); }
        Msg.broadcast("<gold>Le mode PvP est ouvert.</gold> <gray>Rejoins une equipe avec <white>/cf pvp rejoindre<gray>, choisis ton personnage avec <white>/cf pvp perso<gray>.");
    }

    /** Ferme le mode : chacun revient au lobby, les equipes sont dissoutes. */
    public void close() {
        if (!isOpen()) return;
        if (inMatch()) endMatch(-2);
        for (Player p : Bukkit.getOnlinePlayers()) if (member(p)) release(p);
        for (UUID u : new ArrayList<>(watchers)) { Player p = Bukkit.getPlayer(u); if (p != null) toLobby(p); }
        watchers.clear(); picks.clear(); licences.clear();
        for (Map.Entry<World, Boolean> e : saved.entrySet()) e.getKey().setAutoSave(e.getValue());
        saved.clear();
        sides[0] = sides[1] = null;
        plugin.game().leavePvpState();
        for (Player p : Bukkit.getOnlinePlayers()) { plugin.hostTools().refresh(p); plugin.scoreboard().refresh(p); }
        Msg.broadcast("<gray>Le mode PvP est ferme : retour au lobby.");
    }

    // ------------------------------------------------------------------ equipes et personnages

    public void join(Player p, String which) { place(p, p, which); }

    /** Met un joueur dans une equipe : lui-meme (/cf pvp rejoindre) ou un hote qui compose les equipes (/cf pvp equipe). */
    private void place(CommandSender by, Player p, String which) {
        boolean self = by == p;
        if (!isOpen()) { Msg.send(by, "<red>Le mode PvP n'est pas ouvert."); return; }
        if (inMatch()) { Msg.send(by, self ? "<red>Un match est en cours : attends sa fin (<white>/cf pvp regarder<red> pour le suivre)." : "<red>Les equipes ne changent pas en cours de match."); return; }
        int s = which == null ? (sides[0].size() <= sides[1].size() ? 0 : 1) : which.startsWith("r") ? 0 : which.startsWith("b") ? 1 : -1;
        if (s < 0) { Msg.send(by, self ? "<yellow>/cf pvp rejoindre [rouge|bleu]" : "<yellow>/cf pvp equipe <joueur> rouge|bleu|aucune"); return; }
        if (side(p) == s) { Msg.send(by, "<gray>" + (self ? "Tu es" : p.getName() + " est") + " deja dans l'equipe " + COLOR[s] + SIDE[s] + "<gray>."); return; }
        if (sides[s].size() >= size()) { Msg.send(by, "<red>L'equipe " + SIDE[s] + " est complete (" + rules.pick("format") + ")."); return; }
        unwatch(p);
        plugin.teams().forceJoin(p, sides[s]);
        plugin.players().get(p).setLives(1);
        for (Player o : Bukkit.getOnlinePlayers()) if (member(o) || o == p || o == by) Msg.send(o, "<white>" + p.getName() + " <gray>rejoint l'equipe " + COLOR[s] + SIDE[s] + (self ? "<gray>." : " <gray>(place par " + by.getName() + ")."));
        if (self && !picks.containsKey(p.getUniqueId())) characterMenu(p);
        refreshAll();
    }

    /** Un hote retire un joueur de son equipe. */
    private void remove(CommandSender by, Player p) {
        if (!member(p)) { Msg.send(by, "<gray>" + p.getName() + " n'est dans aucune equipe."); return; }
        if (inMatch()) { Msg.send(by, "<red>Les equipes ne changent pas en cours de match."); return; }
        Licence kept = licences.get(p.getUniqueId());
        release(p);
        if (kept != null) licences.put(p.getUniqueId(), kept);
        Msg.send(p, "<gray>" + by.getName() + " t'a retire de ton equipe.");
        Msg.send(by, "<gray>" + p.getName() + " n'est plus dans une equipe.");
        refreshAll();
    }

    /** Un hote attribue une licence a un joueur (null : choix libre). Un personnage deja choisi hors d'elle est oublie. */
    private void assign(CommandSender by, Player p, Licence l) {
        if (!isOpen()) { Msg.send(by, "<red>Le mode PvP n'est pas ouvert."); return; }
        if (l == null) {
            licences.remove(p.getUniqueId());
            Msg.send(by, "<gray>" + p.getName() + " choisit librement son personnage.");
            Msg.send(p, "<gray>Tu choisis de nouveau librement ton personnage.");
        } else {
            if (ComingSoon.hidden(l) || l.characters().isEmpty()) { Msg.send(by, "<red>Cette licence n'est pas disponible."); return; }
            licences.put(p.getUniqueId(), l);
            Character c = picks.get(p.getUniqueId());
            if (c != null && c.licence() != l) picks.remove(p.getUniqueId());
            Msg.send(by, "<gray>" + p.getName() + " jouera un personnage de <gold>" + l.name() + "<gray>.");
            Msg.send(p, "<gray>" + by.getName() + " t'attribue la licence <gold>" + l.name() + "<gray> : choisis ton personnage avec <white>/cf pvp perso<gray>.");
        }
        refreshAll();
    }

    /** Un hote attribue directement un personnage a un joueur, quelle que soit sa licence. */
    private void give(CommandSender by, Player p, Character c) {
        if (!isOpen()) { Msg.send(by, "<red>Le mode PvP n'est pas ouvert."); return; }
        if (ComingSoon.hidden(c.licence())) { Msg.send(by, "<red>Ce personnage n'est pas encore disponible."); return; }
        if (phase == Phase.COMBAT || phase == Phase.PREPARATION) { Msg.send(by, "<red>Pas pendant une manche."); return; }
        picks.put(p.getUniqueId(), c);
        if (licences.containsKey(p.getUniqueId())) licences.put(p.getUniqueId(), c.licence());
        Msg.send(by, "<gray>" + p.getName() + " jouera <gold>" + c.name() + "<gray>.");
        Msg.send(p, "<gray>" + by.getName() + " t'attribue <gold><bold>" + c.name() + "</bold></gold> <gray>(" + c.licence().name() + ").");
        refreshAll();
    }

    public void leave(Player p) {
        if (!member(p)) { Msg.send(p, "<gray>Tu n'es dans aucune equipe du mode PvP."); return; }
        boolean was = fighters.remove(p.getUniqueId());
        down.remove(p.getUniqueId());
        release(p);
        Msg.send(p, "<gray>Tu as quitte le mode PvP.");
        if (was) check();
        refreshAll();
    }

    /** Sort un joueur de son equipe et le remet comme au lobby. */
    private void release(Player p) {
        strip(p);
        Skins.restore(p);
        CfPlayer cf = plugin.players().get(p);
        plugin.teams().leave(p);
        cf.resetForNewGame(plugin.getConfig().getInt("game.lives", 3));
        picks.remove(p.getUniqueId());
        licences.remove(p.getUniqueId());
        toLobby(p);
    }

    private void toLobby(Player p) {
        p.setGameMode(GameMode.ADVENTURE);
        p.teleport(plugin.game().lobbySpot());
        p.setFallDistance(0);
        p.setFireTicks(0);
    }

    /** Retire tout ce qu'un match laisse sur un joueur : capacites, effets, objets. */
    private void strip(Player p) {
        CfPlayer cf = plugin.players().get(p);
        plugin.abilities().unequip(p);
        plugin.abilities().clearStates(p);
        com.kiokouwhite.crossfight.ability.Borrowed.clear(p);
        Boosts.clear(p);
        Effects.unroot(p);
        p.setAllowFlight(false);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        Effects.resetMaxHealth(p);
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setSaturation(5f);
        p.setFireTicks(0);
        p.setFallDistance(0);
        cf.setUltimateLocked(false);
        cf.setCooldownFactor(1.0);
        p.getInventory().clear();
    }

    /** Choisit son personnage : n'importe lequel, sans licence d'equipe. Entre deux manches si le reglage le permet. */
    public void pick(Player p, Character c) {
        if (!member(p)) { Msg.send(p, "<red>Rejoins d'abord une equipe : <white>/cf pvp rejoindre<red>."); return; }
        if (ComingSoon.hidden(c.licence())) { Msg.send(p, "<red>Ce personnage n'est pas encore disponible."); return; }
        Licence mine = licences.get(p.getUniqueId());
        if (mine != null && c.licence() != mine) { Msg.send(p, "<red>Ta licence est <gold>" + mine.name() + "<red> : choisis un de ses personnages."); return; }
        if (inMatch() && fighters.contains(p.getUniqueId())) {
            if (!rules.on("changer-perso")) { Msg.send(p, "<red>Le changement de personnage en cours de match est coupe (reglage « changer-perso »)."); return; }
            if (phase == Phase.COMBAT && !down.contains(p.getUniqueId())) { Msg.send(p, "<red>Pas en plein combat : ton choix vaudra a la manche suivante si tu le fais entre deux manches."); return; }
        }
        picks.put(p.getUniqueId(), c);
        Msg.send(p, "<green>Tu joueras <gold><bold>" + c.name() + "</bold></gold> <gray>(" + c.licence().name() + ")" + (inMatch() ? " <gray>a la prochaine manche." : "<gray>."));
        com.kiokouwhite.crossfight.util.Sounds.selection(p, c.id());
        refreshAll();
    }

    private List<Character> pickable() {
        List<Character> out = new ArrayList<>();
        for (Licence l : plugin.characters().licences()) if (!ComingSoon.hidden(l)) out.addAll(l.characters());
        return out;
    }

    // ------------------------------------------------------------------ le match

    public void start(CommandSender by) {
        if (!isOpen()) { Msg.send(by, "<red>Ouvre d'abord le mode : <white>/cf pvp ouvrir<red>."); return; }
        if (inMatch()) { Msg.send(by, "<red>Un match est deja en cours (<white>/cf pvp arreter<red>)."); return; }
        int a = sides[0].onlineMembers().size(), b = sides[1].onlineMembers().size();
        if (a + b == 0) { Msg.send(by, "<red>Personne n'a rejoint d'equipe (<white>/cf pvp rejoindre<red>)."); return; }
        for (int s = 0; s < 2; s++) if (sides[s].onlineMembers().size() > size()) {
            Msg.send(by, "<red>L'equipe " + SIDE[s] + " a trop de joueurs pour du " + rules.pick("format") + ".");
            return;
        }
        dummySide = a == 0 ? 0 : b == 0 ? 1 : -1;
        if (dummySide >= 0 && !rules.on("mannequins")) { Msg.send(by, "<red>L'equipe " + SIDE[dummySide] + " est vide (reglage « mannequins » coupe)."); return; }
        if (!prepare()) { Msg.send(by, "<red>La map « " + map + " » ne peut pas servir : choisis-en une autre (<white>/cf pvp map<red>)."); return; }
        fighters.clear(); down.clear();
        List<Character> all = pickable();
        java.util.Random rnd = new java.util.Random();
        for (int s = 0; s < 2; s++) for (Player p : sides[s].onlineMembers()) {
            fighters.add(p.getUniqueId());
            picks.computeIfAbsent(p.getUniqueId(), u -> {
                Licence l = licences.get(u);
                List<Character> from = l == null ? all : l.characters();
                return from.get(rnd.nextInt(from.size()));
            });
            CfPlayer cf = plugin.players().get(p);
            cf.setKills(0);
            cf.setUltimateCharge(rules.value("ultime-depart"));
        }
        score[0] = score[1] = 0;
        round = 0;
        matchOver = false;
        tell("<gold>Le match commence</gold> <gray>: " + rules.pick("format") + ", " + rules.value("manches") + " manche(s) gagnante(s), sur <white>" + arena(map).title() + "<gray>.");
        nextRound();
    }

    private void nextRound() {
        round++;
        if (round > 1 && rules.on("map-tournante")) rotate();
        if (!prepare()) { tell("<red>La map « " + map + " » ne peut plus servir : le match s'arrete."); endMatch(-2); return; }
        cleanup();
        down.clear();
        for (int s = 0; s < 2; s++) {
            int i = 0;
            for (Player p : sides[s].onlineMembers()) {
                if (!fighters.contains(p.getUniqueId())) continue;
                equip(p, s);
                p.teleport(spread(spawns[s], i++));
                p.setGameMode(GameMode.SURVIVAL);
                Effects.invincible(p, rules.value("preparation") * 1000L + 500L);
            }
        }
        if (dummySide >= 0) for (int i = 0; i < size(); i++) {
            LivingEntity m = Mannequins.spawn(spread(spawns[dummySide], i), true);
            m.addScoreboardTag(DUMMY_TAG);
            dummies.add(m);
        }
        for (UUID u : watchers) { Player p = Bukkit.getPlayer(u); if (p != null && p.getWorld() != world) p.teleport(centre); }
        phase = Phase.PREPARATION;
        clock = rules.value("preparation");
        title("<gold>Manche " + round, COLOR[0] + score[0] + " <gray>- " + COLOR[1] + score[1], 30);
        if (clock <= 0) fight();
        refreshAll();
    }

    /** La map suivante de la liste ; une map inutilisable est sautee. */
    private void rotate() {
        List<Arena> list = arenas();
        int at = 0;
        for (int i = 0; i < list.size(); i++) if (list.get(i).id().equalsIgnoreCase(map)) at = i;
        String before = map;
        for (int i = 1; i <= list.size(); i++) {
            map = list.get((at + i) % list.size()).id();
            if (prepare()) { if (!map.equals(before)) tell("<gray>Map suivante : <white>" + arena(map).title() + "<gray>."); return; }
        }
        map = before;
    }

    /** Les coequipiers ne partent pas les uns sur les autres : un pas et demi d'ecart, de part et d'autre du depart. */
    private static Location spread(Location base, int i) {
        double off = i == 0 ? 0 : (i % 2 == 1 ? 1.5 : -1.5) * ((i + 1) / 2);
        Location l = base.clone();
        // Perpendiculaire au regard : le long de x si l'on regarde vers z, et inversement.
        boolean alongX = Math.abs(Math.abs(base.getYaw()) - 90) > 45;
        l.add(alongX ? off : 0, 0, alongX ? 0 : off);
        Block feet = l.getBlock();
        return feet.isPassable() && feet.getRelative(0, 1, 0).isPassable() && feet.getRelative(0, -1, 0).getType().isSolid() ? l : base.clone();
    }

    /** Remet un combattant a neuf pour la manche : son personnage, son armure, ses pommes. */
    private void equip(Player p, int s) {
        CfPlayer cf = plugin.players().get(p);
        double charge = rules.on("ultime-garde") || round == 1 ? cf.ultimateCharge() : 0;
        strip(p);
        Character c = picks.get(p.getUniqueId());
        sides[s].setLicence(c.licence());
        cf.setLives(1);
        cf.setWaitingRespawn(false);
        cf.setCharacter(c);
        cf.setUltimateCharge(charge);
        cf.setCooldownFactor(rules.value("recharge") / 100.0);
        plugin.abilities().equip(p);
        PlayerInventory inv = p.getInventory();
        String armor = rules.pick("armure");
        int prot = rules.value("protection");
        if (!armor.equals("aucune")) {
            boolean mixed = armor.equals("mixte");
            String outer = mixed || armor.equals("fer") ? "IRON" : armor.equals("cuir") ? "LEATHER" : "DIAMOND";
            String inner = mixed ? "DIAMOND" : outer;
            inv.setHelmet(piece(outer + "_HELMET", prot));
            inv.setChestplate(piece(inner + "_CHESTPLATE", prot));
            inv.setLeggings(piece(inner + "_LEGGINGS", prot));
            inv.setBoots(piece(outer + "_BOOTS", prot));
        }
        int apples = rules.value("pommes");
        if (apples > 0) inv.addItem(new ItemStack(Material.GOLDEN_APPLE, apples));
        if (rules.on("faim")) inv.addItem(new ItemStack(Material.COOKED_BEEF, 16));
    }

    private static ItemStack piece(String material, int prot) {
        ItemStack it = new ItemStack(Material.valueOf(material));
        ItemMeta meta = it.getItemMeta();
        meta.setUnbreakable(true);
        if (prot > 0) meta.addEnchant(Enchantment.PROTECTION, prot, true);
        it.setItemMeta(meta);
        return it;
    }

    private void fight() {
        phase = Phase.COMBAT;
        clock = rules.value("duree");
        title("<red>Combat !", "", 20);
        sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.4f);
    }

    /** Appele chaque seconde par l'horloge de la partie tant que le mode est ouvert. */
    public void tick() {
        switch (phase) {
            case PREPARATION -> {
                if (clock > 0 && clock <= 5) { title("<yellow>" + clock, "", 15); sound(Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f); }
                if (--clock <= 0) fight();
            }
            case COMBAT -> {
                for (Player p : standing()) {
                    Location l = p.getLocation();
                    int s = side(p);
                    if (s < 0) continue;
                    if (l.getY() < world.getMinHeight() - 4) { fall(p, null); continue; }
                    if (p.getWorld() != world || l.getX() < bounds[0] || l.getZ() < bounds[1] || l.getX() > bounds[2] + 1 || l.getZ() > bounds[3] + 1) {
                        p.teleport(spawns[s]);
                        Msg.actionBar(p, "<red>Tu sortais de la map.");
                    }
                    if (rules.on("regeneration") && clock % 4 == 0 && p.getFoodLevel() >= 18) Effects.heal(p, 1);
                }
                if (phase != Phase.COMBAT) return;
                clock--;
                if (clock == 60 || clock == 30 || clock == 10 || (clock > 0 && clock <= 5)) for (Player p : audience()) Msg.actionBar(p, "<yellow>Fin de la manche dans " + clock + " s");
                if (clock <= 0) timeout();
            }
            case PAUSE -> {
                if (--clock > 0) return;
                if (matchOver) endMatch(score[0] > score[1] ? 0 : 1);
                else nextRound();
            }
            default -> { }
        }
        refreshAll();
    }

    private List<Player> standing() {
        List<Player> out = new ArrayList<>();
        for (UUID u : fighters) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && !down.contains(u)) out.add(p);
        }
        return out;
    }

    private int standing(int s) {
        int n = 0;
        for (Player p : standing()) if (side(p) == s) n++;
        if (dummySide == s) { dummies.removeIf(m -> !m.isValid() || m.isDead()); n += dummies.size(); }
        return n;
    }

    private double health(int s) {
        double h = 0;
        for (Player p : standing()) if (side(p) == s) h += p.getHealth() + p.getAbsorptionAmount();
        if (dummySide == s) for (LivingEntity m : dummies) h += m.getHealth();
        return h;
    }

    /** Un combattant tombe : il regarde la suite en spectateur, sans mourir. */
    private void fall(Player p, Player killer) {
        if (!down.add(p.getUniqueId())) return;
        CfPlayer cf = plugin.players().get(p);
        if (cf.character() != null) com.kiokouwhite.crossfight.util.Sounds.voice(p, cf.character().voiceKey(p, "mort"));
        if (killer != null && killer != p) {
            plugin.players().get(killer).addKill();
            plugin.abilities().dispatchKill(killer, p);
        }
        plugin.abilities().unequip(p);
        plugin.abilities().clearStates(p);
        Effects.unroot(p);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setHealth(Math.min(20, p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_DEATH, 1f, 0.8f);
        int s = side(p);
        tell((s >= 0 ? COLOR[s] : "<white>") + p.getName() + " <gray>est a terre" + (killer != null && killer != p ? " <gray>(par <white>" + killer.getName() + "<gray>)." : "."));
        check();
    }

    private void check() {
        if (phase != Phase.COMBAT && phase != Phase.PREPARATION) return;
        int a = standing(0), b = standing(1);
        if (a > 0 && b > 0) return;
        endRound(a == 0 && b == 0 ? -1 : a == 0 ? 1 : 0, false);
    }

    private void timeout() {
        int w = -1;
        if (rules.pick("egalite").equals("vie")) {
            int a = standing(0), b = standing(1);
            double ha = health(0), hb = health(1);
            w = a != b ? (a > b ? 0 : 1) : ha == hb ? -1 : ha > hb ? 0 : 1;
        }
        endRound(w, true);
    }

    private void endRound(int winner, boolean time) {
        phase = Phase.PAUSE;
        clock = 4;
        if (winner >= 0) score[winner]++;
        for (Player p : standing()) Effects.invincible(p, 6000);
        String who = winner < 0 ? "<gray>Manche nulle" : COLOR[winner] + "Manche pour les " + SIDE[winner] + "s";
        title(who, (time ? "<gray>Temps ecoule · " : "") + COLOR[0] + score[0] + " <gray>- " + COLOR[1] + score[1], 60);
        sound(Sound.ENTITY_PLAYER_LEVELUP, 0.8f, winner < 0 ? 0.6f : 1.2f);
        tell(who + "<gray>. Score : " + COLOR[0] + score[0] + " <gray>- " + COLOR[1] + score[1] + "<gray>.");
        if (winner >= 0 && score[winner] >= rules.value("manches")) { matchOver = true; clock = 5; }
        refreshAll();
    }

    /** Fin du match. winner : 0 ou 1, ou -2 quand il est arrete avant la fin. */
    private void endMatch(int winner) {
        if (winner >= 0) {
            title(COLOR[winner] + "Victoire des " + SIDE[winner] + "s", COLOR[0] + score[0] + " <gray>- " + COLOR[1] + score[1], 80);
            sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
            tell("<gold>Victoire des " + COLOR[winner] + SIDE[winner] + "s<gold> " + score[winner] + " a " + score[1 - winner] + ".");
            for (UUID u : fighters) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) tell("<gray>  " + (side(p) >= 0 ? COLOR[side(p)] : "") + p.getName() + " <gray>: " + plugin.players().get(p).kills() + " mise(s) a terre.");
            }
        } else tell("<gray>Le match est arrete.");
        cleanup();
        for (UUID u : new ArrayList<>(fighters)) {
            Player p = Bukkit.getPlayer(u);
            if (p == null) continue;
            strip(p);
            plugin.players().get(p).resetUltimate();
            toLobby(p);
        }
        for (UUID u : new ArrayList<>(watchers)) { Player p = Bukkit.getPlayer(u); if (p != null) toLobby(p); }
        watchers.clear(); fighters.clear(); down.clear();
        dummySide = -1;
        phase = Phase.ATTENTE;
        matchOver = false;
        refreshAll();
    }

    public void stop(CommandSender by) {
        if (!inMatch()) { Msg.send(by, "<gray>Aucun match en cours."); return; }
        endMatch(-2);
    }

    /** Entre deux manches : plus de mannequins, de clones ni de blocs temporaires. */
    private void cleanup() {
        for (LivingEntity m : dummies) if (m.isValid()) m.remove();
        dummies.clear();
        Clones.removeAll();
        TempBlocks.restoreAll();
    }

    // ------------------------------------------------------------------ spectateurs

    public void watch(Player p) {
        if (!isOpen() || !inMatch()) { Msg.send(p, "<red>Aucun match a regarder."); return; }
        if (member(p)) { Msg.send(p, "<red>Tu es dans une equipe."); return; }
        if (!watchers.add(p.getUniqueId())) { unwatch(p); Msg.send(p, "<gray>Retour au lobby."); return; }
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(centre);
        Msg.send(p, "<gray>Tu regardes le match. <white>/cf pvp regarder<gray> pour revenir au lobby.");
    }

    private void unwatch(Player p) {
        if (watchers.remove(p.getUniqueId())) toLobby(p);
    }

    // ------------------------------------------------------------------ messages

    private List<Player> audience() {
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (member(p) || watchers.contains(p.getUniqueId())) out.add(p);
        return out;
    }

    private void tell(String text) { for (Player p : audience()) Msg.send(p, text); }

    private void title(String main, String sub, int stay) {
        Title t = Title.title(Msg.mm(main), Msg.mm(sub), Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(stay * 50L), Duration.ofMillis(300)));
        for (Player p : audience()) p.showTitle(t);
    }

    private void sound(Sound s, float volume, float pitch) { for (Player p : audience()) p.playSound(p.getLocation(), s, volume, pitch); }

    private void refreshAll() { for (Player p : Bukkit.getOnlinePlayers()) plugin.scoreboard().refresh(p); }

    /** Les lignes du tableau de droite tant que le mode est ouvert. */
    public List<String> sidebar(Player p) {
        List<String> l = new ArrayList<>();
        Arena a = arena(map);
        l.add("<white>Mode : <gold>PvP " + rules.pick("format"));
        l.add("<white>Map : <yellow>" + (a == null ? map : a.title()));
        if (inMatch()) {
            l.add("<white>Manche : <yellow>" + round + " <gray>(en " + rules.value("manches") + ")");
            l.add("<white>Score : " + COLOR[0] + score[0] + " <gray>- " + COLOR[1] + score[1]);
            if (phase == Phase.COMBAT) l.add("<white>Temps : <yellow>" + Msg.time(Math.max(0, clock)));
            else l.add("<white>Etat : <yellow>" + (phase == Phase.PREPARATION ? "preparation" : "pause"));
            l.add("<white>Debout : " + COLOR[0] + standing(0) + " <gray>/ " + COLOR[1] + standing(1));
        } else {
            l.add("<white>Etat : <yellow>en attente");
            for (int s = 0; s < 2; s++) l.add(COLOR[s] + cap(SIDE[s]) + " <gray>: <white>" + sides[s].size() + "/" + size());
        }
        int s = side(p);
        if (s >= 0) {
            Character c = picks.get(p.getUniqueId());
            l.add("<white>Ton equipe : " + COLOR[s] + SIDE[s]);
            Licence lic = licences.get(p.getUniqueId());
            if (lic != null) l.add("<white>Licence : <gold>" + lic.name());
            l.add("<white>Personnage : <yellow>" + (c == null ? "au hasard" : c.name()));
        }
        return l;
    }

    private static String cap(String s) { return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }

    // ------------------------------------------------------------------ menus

    /** Le menu du mode (/cf pvp) : s'inscrire, choisir son personnage et, pour un hote, tout regler. */
    public void menu(Player p) {
        boolean host = plugin.hostTools().canHost(p);
        List<ChoiceMenu.Option> o = new ArrayList<>();
        if (!isOpen()) {
            if (!host) { Msg.send(p, "<red>Le mode PvP n'est pas ouvert."); return; }
            o.add(new ChoiceMenu.Option(Material.IRON_SWORD, "<gold>Ouvrir le mode PvP", List.of("<gray>Le serveur quitte le lobby pour le mode PvP."), () -> { open(p); if (isOpen()) menu(p); }));
            ChoiceMenu.open(p, "Mode PvP", o);
            return;
        }
        o.add(new ChoiceMenu.Option(Material.RED_BANNER, "<red>Rejoindre les rouges", List.of("<gray>" + sides[0].size() + "/" + size()), () -> join(p, "rouge")));
        o.add(new ChoiceMenu.Option(Material.BLUE_BANNER, "<blue>Rejoindre les bleus", List.of("<gray>" + sides[1].size() + "/" + size()), () -> join(p, "bleu")));
        Character mine = picks.get(p.getUniqueId());
        o.add(new ChoiceMenu.Option(Material.ARMOR_STAND, "<yellow>Personnage", List.of("<gray>" + (mine == null ? "Au hasard" : mine.name())), () -> characterMenu(p)));
        if (member(p)) o.add(new ChoiceMenu.Option(Material.OAK_DOOR, "<gray>Quitter mon equipe", List.of(), () -> leave(p)));
        else if (inMatch()) o.add(new ChoiceMenu.Option(Material.SPYGLASS, "<gray>Regarder le match", List.of(), () -> watch(p)));
        if (host) {
            Arena a = arena(map);
            o.add(new ChoiceMenu.Option(Material.FILLED_MAP, "<yellow>Map", List.of("<gray>" + (a == null ? map : a.title())), () -> mapMenu(p)));
            o.add(new ChoiceMenu.Option(Material.PLAYER_HEAD, "<yellow>Joueurs", List.of("<gray>Equipe, licence et personnage de chacun"), () -> playersMenu(p)));
            o.add(new ChoiceMenu.Option(Material.COMPARATOR, "<yellow>Reglages", List.of("<gray>Format, manches, armure, recharges..."), () -> rulesMenu(p)));
            if (!inMatch()) o.add(new ChoiceMenu.Option(Material.LIME_CONCRETE, "<green>Lancer le match", List.of("<gray>" + rules.pick("format") + ", " + rules.value("manches") + " manche(s) gagnante(s)"), () -> start(p)));
            else o.add(new ChoiceMenu.Option(Material.ORANGE_CONCRETE, "<gold>Arreter le match", List.of(), () -> stop(p)));
            o.add(new ChoiceMenu.Option(Material.BARRIER, "<red>Fermer le mode PvP", List.of("<gray>Retour au lobby pour tout le monde."), this::close));
        }
        ChoiceMenu.open(p, "Mode PvP", o);
    }

    private void mapMenu(Player p) {
        List<ChoiceMenu.Option> o = new ArrayList<>();
        for (Arena a : arenas()) {
            if (o.size() >= 54) break;
            o.add(new ChoiceMenu.Option(a.icon(), (a.id().equalsIgnoreCase(map) ? "<green>" : "<white>") + a.title(),
                    List.of("<gray>" + (a.place() ? "Lieu : rien n'y est cassable" : "Arene") + " · /cf pvp map " + a.id()), () -> { setMap(p, a.id()); menu(p); }));
        }
        ChoiceMenu.open(p, "Map du mode PvP", o);
    }

    private void rulesMenu(Player p) {
        List<ChoiceMenu.Option> o = new ArrayList<>();
        for (PvpRules.Rule r : PvpRules.all()) {
            o.add(new ChoiceMenu.Option(r.icon(), "<yellow>" + r.name() + " <gray>: <white>" + rules.shown(r),
                    List.of("<gray>" + r.help(), "<dark_gray>Clic : valeur suivante (" + PvpRules.expected(r) + ")"), () -> { change(p, r, null); rulesMenu(p); }));
        }
        o.add(new ChoiceMenu.Option(Material.ARROW, "<gray>Retour", List.of(), () -> menu(p)));
        ChoiceMenu.open(p, "Reglages du mode PvP", o);
    }

    /** Les joueurs en ligne (hote) : un clic ouvre la fiche de l'un d'eux. */
    private void playersMenu(Player host) {
        List<ChoiceMenu.Option> o = new ArrayList<>();
        for (Player t : Bukkit.getOnlinePlayers()) {
            if (o.size() >= 53) break;
            int s = side(t);
            Licence l = licences.get(t.getUniqueId());
            Character c = picks.get(t.getUniqueId());
            o.add(new ChoiceMenu.Option(s == 0 ? Material.RED_CONCRETE : s == 1 ? Material.BLUE_CONCRETE : Material.LIGHT_GRAY_CONCRETE, (s >= 0 ? COLOR[s] : "<white>") + t.getName(),
                    List.of("<gray>Equipe : " + (s >= 0 ? COLOR[s] + SIDE[s] : "<white>aucune"), "<gray>Licence : <white>" + (l == null ? "libre" : l.name()), "<gray>Personnage : <white>" + (c == null ? "au hasard" : c.name())),
                    () -> playerMenu(host, t.getUniqueId())));
        }
        o.add(new ChoiceMenu.Option(Material.ARROW, "<gray>Retour", List.of(), () -> menu(host)));
        ChoiceMenu.open(host, "Joueurs du mode PvP", o);
    }

    /** La fiche d'un joueur (hote) : son equipe, sa licence, son personnage. */
    private void playerMenu(Player host, UUID id) {
        Player t = Bukkit.getPlayer(id);
        if (t == null) { Msg.send(host, "<red>Ce joueur est parti."); playersMenu(host); return; }
        Licence l = licences.get(id);
        Character c = picks.get(id);
        List<ChoiceMenu.Option> o = new ArrayList<>();
        o.add(new ChoiceMenu.Option(Material.RED_BANNER, "<red>Mettre chez les rouges", List.of("<gray>" + sides[0].size() + "/" + size()), () -> { place(host, t, "rouge"); playerMenu(host, id); }));
        o.add(new ChoiceMenu.Option(Material.BLUE_BANNER, "<blue>Mettre chez les bleus", List.of("<gray>" + sides[1].size() + "/" + size()), () -> { place(host, t, "bleu"); playerMenu(host, id); }));
        if (member(t)) o.add(new ChoiceMenu.Option(Material.OAK_DOOR, "<gray>Retirer de son equipe", List.of(), () -> { remove(host, t); playerMenu(host, id); }));
        o.add(new ChoiceMenu.Option(Material.BOOK, "<yellow>Licence", List.of("<gray>" + (l == null ? "Libre" : l.name()), "<dark_gray>Il ne choisira que dans cette licence"), () -> {
            List<ChoiceMenu.Option> in = new ArrayList<>();
            in.add(new ChoiceMenu.Option(Material.BARRIER, "<white>Libre", List.of("<gray>N'importe quel personnage"), () -> { assign(host, t, null); playerMenu(host, id); }));
            for (Licence each : plugin.characters().licences()) {
                if (ComingSoon.hidden(each) || each.characters().isEmpty()) continue;
                in.add(new ChoiceMenu.Option(each.characters().get(0).icon(), "<gold>" + each.name(), List.of("<gray>" + each.characters().size() + " personnage(s)"), () -> { assign(host, t, each); playerMenu(host, id); }));
            }
            ChoiceMenu.open(host, "Licence de " + t.getName(), in);
        }));
        o.add(new ChoiceMenu.Option(Material.ARMOR_STAND, "<yellow>Personnage", List.of("<gray>" + (c == null ? "Au hasard" : c.name()), "<dark_gray>Le lui attribuer directement"), () -> {
            List<ChoiceMenu.Option> in = new ArrayList<>();
            Licence only = licences.get(id);
            for (Licence each : plugin.characters().licences()) {
                if (ComingSoon.hidden(each) || (only != null && each != only)) continue;
                for (Character ch : each.characters()) if (in.size() < 54) in.add(new ChoiceMenu.Option(ch.icon(), "<yellow>" + ch.name(), List.of("<gray>" + each.name()), () -> { give(host, t, ch); playerMenu(host, id); }).withCard(ch.id()));
            }
            ChoiceMenu.open(host, "Personnage de " + t.getName(), in);
        }));
        o.add(new ChoiceMenu.Option(Material.ARROW, "<gray>Retour", List.of(), () -> playersMenu(host)));
        ChoiceMenu.open(host, t.getName(), o);
    }

    /** Le choix du personnage : les licences d'abord, puis leurs personnages ; ceux de sa licence seule si on lui en a attribue une. */
    public void characterMenu(Player p) {
        List<ChoiceMenu.Option> o = new ArrayList<>();
        Licence mine = licences.get(p.getUniqueId());
        if (mine != null) {
            for (Character c : mine.characters()) o.add(new ChoiceMenu.Option(c.icon(), "<yellow>" + c.name(), List.of("<gray>" + mine.name()), () -> pick(p, c)).withCard(c.id()));
            ChoiceMenu.open(p, mine.name(), o);
            return;
        }
        for (Licence l : plugin.characters().licences()) {
            if (ComingSoon.hidden(l) || l.characters().isEmpty()) continue;
            o.add(new ChoiceMenu.Option(l.characters().get(0).icon(), "<gold>" + l.name(), List.of("<gray>" + l.characters().size() + " personnage(s)"), () -> {
                List<ChoiceMenu.Option> in = new ArrayList<>();
                for (Character c : l.characters()) in.add(new ChoiceMenu.Option(c.icon(), "<yellow>" + c.name(), List.of("<gray>" + l.name()), () -> pick(p, c)).withCard(c.id()));
                ChoiceMenu.open(p, l.name(), in);
            }));
        }
        ChoiceMenu.open(p, "Ton personnage", o);
    }

    // ------------------------------------------------------------------ commande

    private void setMap(CommandSender by, String id) {
        Arena a = id.equalsIgnoreCase("hasard") ? arenas().get(new java.util.Random().nextInt(arenas().size())) : arena(id);
        if (a == null) { Msg.send(by, "<red>Map inconnue. <gray>Maps : <white>" + String.join(", ", ids()) + "<gray>, hasard."); return; }
        if (phase == Phase.COMBAT || phase == Phase.PREPARATION) { Msg.send(by, "<red>Pas pendant une manche."); return; }
        map = a.id();
        Msg.send(by, "<gray>Map du mode PvP : <white>" + a.title() + "<gray>.");
        refreshAll();
    }

    private List<String> licenceIds() {
        List<String> out = new ArrayList<>();
        for (Licence l : plugin.characters().licences()) if (!ComingSoon.hidden(l) && !l.characters().isEmpty()) out.add(l.id());
        return out;
    }

    private List<String> ids() {
        List<String> out = new ArrayList<>();
        for (Arena a : arenas()) out.add(a.id());
        return out;
    }

    /** Change un reglage : la valeur donnee, ou la suivante quand il n'y en a pas (menu). */
    private void change(CommandSender by, PvpRules.Rule r, String raw) {
        if (r.name().equals("format") && inMatch()) { Msg.send(by, "<red>Le format ne change pas en cours de match."); return; }
        if (raw == null) rules.next(r);
        else {
            String expected = rules.set(r, raw);
            if (expected != null) { Msg.send(by, "<red>" + r.name() + " : " + expected + "."); return; }
        }
        Msg.send(by, "<gray>" + r.name() + " : <white>" + rules.shown(r) + "<gray>.");
        refreshAll();
    }

    /** /cf pvp ... */
    public void command(CommandSender sender, String[] args) {
        Player sp = sender instanceof Player p ? p : null;
        boolean host = sender.hasPermission("crossfight.admin") || (sp != null && plugin.hostTools().canHost(sp));
        String what = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        String arg = args.length > 2 ? args[2] : null;
        Set<String> hostOnly = Set.of("ouvrir", "fermer", "lancer", "arreter", "map", "regle", "regles", "format", "equipe", "licence", "attribuer", "joueurs");
        if (hostOnly.contains(what) && !host) { Msg.send(sender, "<red>Tu n'as pas la permission."); return; }
        if (sp == null && !hostOnly.contains(what)) { Msg.send(sender, "<yellow>/cf pvp ouvrir|fermer|lancer|arreter|map|regle"); return; }
        switch (what) {
            case "" -> menu(sp);
            case "ouvrir" -> open(sender);
            case "fermer" -> { if (isOpen()) close(); else Msg.send(sender, "<gray>Le mode PvP n'est pas ouvert."); }
            case "rejoindre" -> join(sp, arg == null ? null : arg.toLowerCase(Locale.ROOT));
            case "quitter" -> leave(sp);
            case "regarder" -> watch(sp);
            case "perso" -> {
                if (arg == null) { if (member(sp)) characterMenu(sp); else Msg.send(sp, "<red>Rejoins d'abord une equipe : <white>/cf pvp rejoindre<red>."); return; }
                Character c = plugin.characters().character(arg.toLowerCase(Locale.ROOT));
                if (c == null) Msg.send(sp, "<red>Personnage inconnu."); else pick(sp, c);
            }
            case "joueurs" -> { if (sp != null && isOpen()) playersMenu(sp); else Msg.send(sender, "<yellow>/cf pvp equipe|licence|attribuer <joueur> ..."); }
            case "equipe", "licence", "attribuer" -> {
                Player t = arg == null ? null : Bukkit.getPlayerExact(arg);
                String v = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : null;
                String usage = what.equals("equipe") ? "<yellow>/cf pvp equipe <joueur> rouge|bleu|aucune" : what.equals("licence") ? "<yellow>/cf pvp licence <joueur> <licence>|libre" : "<yellow>/cf pvp attribuer <joueur> <personnage>";
                if (t == null || v == null) { Msg.send(sender, t == null && arg != null ? "<red>Joueur introuvable." : usage); return; }
                if (what.equals("equipe")) {
                    if (v.startsWith("a")) remove(sender, t); else place(sender, t, v);
                } else if (what.equals("licence")) {
                    Licence l = v.equals("libre") ? null : plugin.characters().licence(v);
                    if (l == null && !v.equals("libre")) Msg.send(sender, "<red>Licence inconnue. <gray>" + String.join(", ", licenceIds()) + ", libre.");
                    else assign(sender, t, l);
                } else {
                    Character c = plugin.characters().character(v);
                    if (c == null) Msg.send(sender, "<red>Personnage inconnu."); else give(sender, t, c);
                }
            }
            case "lancer" -> start(sender);
            case "arreter" -> stop(sender);
            case "format" -> { if (arg == null) Msg.send(sender, "<yellow>/cf pvp format 1v1|2v2|3v3"); else change(sender, PvpRules.rule("format"), arg); }
            case "map" -> {
                if (arg == null) {
                    if (sp != null && isOpen()) mapMenu(sp);
                    else Msg.send(sender, "<gray>Maps : <white>" + String.join(", ", ids()) + "<gray>, hasard.");
                } else setMap(sender, arg);
            }
            case "regle", "regles" -> {
                if (arg == null) {
                    if (sp != null) { rulesMenu(sp); return; }
                    for (PvpRules.Rule r : PvpRules.all()) Msg.raw(sender, "<yellow>" + r.name() + " <gray>= <white>" + rules.shown(r) + " <dark_gray>(" + r.help() + ")");
                    return;
                }
                PvpRules.Rule r = PvpRules.rule(arg);
                if (r == null) { Msg.send(sender, "<red>Reglage inconnu. <gray>/cf pvp regle pour la liste."); return; }
                if (args.length < 4) Msg.send(sender, "<yellow>" + r.name() + " <gray>= <white>" + rules.shown(r) + " <dark_gray>(" + r.help() + " " + PvpRules.expected(r) + ")");
                else change(sender, r, args[3]);
            }
            default -> Msg.send(sender, "<yellow>/cf pvp [rejoindre|quitter|perso|regarder" + (host ? "|ouvrir|fermer|lancer|arreter|format|map|regle|joueurs|equipe|licence|attribuer" : "") + "]");
        }
    }

    /** Les completions de /cf pvp (args[0] vaut « pvp »). */
    public List<String> complete(CommandSender sender, String[] args) {
        List<String> out = new ArrayList<>();
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> from = List.of();
        if (args.length == 2) from = List.of("rejoindre", "quitter", "perso", "regarder", "ouvrir", "fermer", "lancer", "arreter", "format", "map", "regle", "joueurs", "equipe", "licence", "attribuer");
        else if (args.length == 3) from = switch (args[1].toLowerCase(Locale.ROOT)) {
            case "rejoindre" -> List.of("rouge", "bleu");
            case "format" -> List.of("1v1", "2v2", "3v3");
            case "map" -> { List<String> m = ids(); m.add("hasard"); yield m; }
            case "regle", "regles" -> { List<String> m = new ArrayList<>(); for (PvpRules.Rule r : PvpRules.all()) m.add(r.name()); yield m; }
            case "perso" -> { List<String> m = new ArrayList<>(); for (Character c : pickable()) m.add(c.id()); yield m; }
            case "equipe", "licence", "attribuer" -> { List<String> m = new ArrayList<>(); for (Player o : Bukkit.getOnlinePlayers()) m.add(o.getName()); yield m; }
            default -> List.of();
        };
        else if (args.length == 4 && args[1].equalsIgnoreCase("equipe")) from = List.of("rouge", "bleu", "aucune");
        else if (args.length == 4 && args[1].equalsIgnoreCase("licence")) { List<String> m = licenceIds(); m.add("libre"); from = m; }
        else if (args.length == 4 && args[1].equalsIgnoreCase("attribuer")) { List<String> m = new ArrayList<>(); for (Character c : pickable()) m.add(c.id()); from = m; }
        else if (args.length == 4 && args[1].toLowerCase(Locale.ROOT).startsWith("regle")) {
            PvpRules.Rule r = PvpRules.rule(args[2]);
            if (r != null) from = r.toggle() ? List.of("oui", "non") : r.choice() ? r.choices() : List.of(String.valueOf(r.def()));
        }
        for (String s : from) if (s.toLowerCase(Locale.ROOT).startsWith(last)) out.add(s);
        return out;
    }

    // ------------------------------------------------------------------ ecouteurs

    /** Hors d'une manche, personne ne prend de degats ; pendant, les reglages « chute » et « degats » s'appliquent. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!isOpen()) return;
        if (e.getEntity().getScoreboardTags().contains(DUMMY_TAG)) { if (phase != Phase.COMBAT) e.setCancelled(true); return; }
        if (!(e.getEntity() instanceof Player p)) return;
        if (!fighting(p)) { e.setCancelled(true); return; }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && !rules.on("chute")) { e.setCancelled(true); return; }
        int pct = rules.value("degats");
        if (pct != 100) e.setDamage(e.getDamage() * pct / 100.0);
    }

    /** Le coup fatal : personne ne meurt, le combattant tombe et passe spectateur. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethal(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !fighting(p)) return;
        if (e.getFinalDamage() < p.getHealth()) return;
        e.setCancelled(true);
        Player killer = e instanceof EntityDamageByEntityEvent by ? DamageListener.attackerOf(by.getDamager()) : p.getKiller();
        fall(p, killer);
    }

    /** Un mannequin du mode tombe pour de bon au coup fatal (ceux du mode test, eux, se relevent). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDummyLethal(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity m) || !m.getScoreboardTags().contains(DUMMY_TAG)) return;
        if (e.getFinalDamage() < m.getHealth()) return;
        e.setCancelled(true);
        m.getWorld().playSound(m.getLocation(), Sound.ENTITY_ZOMBIE_DEATH, 1f, 1f);
        m.getWorld().spawnParticle(org.bukkit.Particle.POOF, m.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.02);
        Player killer = e instanceof EntityDamageByEntityEvent by ? DamageListener.attackerOf(by.getDamager()) : null;
        if (killer != null) plugin.players().get(killer).addKill();
        m.remove();
        dummies.remove(m);
        tell("<gray>Un mannequin est a terre" + (killer != null ? " (par <white>" + killer.getName() + "<gray>)." : "."));
        check();
    }

    /** Une vraie mort (/kill, le vide) : traitee comme une mise a terre. Appele par DeathListener. */
    public void onRealDeath(Player p) {
        if (fighting(p)) fall(p, p.getKiller());
        else if (member(p) && !inMatch()) toLobby(p);
    }

    /** Pendant le compte a rebours, on regarde autour de soi sans bouger. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (phase != Phase.PREPARATION || !isOpen() || !fighters.contains(e.getPlayer().getUniqueId())) return;
        Location from = e.getFrom(), to = e.getTo();
        if (from.getX() == to.getX() && from.getZ() == to.getZ()) return;
        Location stay = from.clone();
        stay.setYaw(to.getYaw());
        stay.setPitch(to.getPitch());
        e.setTo(stay);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { if (member(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { if (member(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) { if (member(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) { if (isOpen() && inMatch() && e.getLocation().getWorld() == world) e.blockList().clear(); }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) { if (isOpen() && inMatch() && e.getBlock().getWorld() == world) e.blockList().clear(); }

    /** La vie ne remonte pas avec la faim (le reglage « regeneration » la remonte lui-meme, dans tous les mondes). */
    @EventHandler(ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent e) {
        if (e.getEntity() instanceof Player p && fighting(p) && e.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && member(p) && !rules.on("faim") && e.getFoodLevel() < p.getFoodLevel()) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (!isOpen()) return;
        watchers.remove(p.getUniqueId());
        if (!member(p)) return;
        boolean was = fighters.remove(p.getUniqueId());
        down.remove(p.getUniqueId());
        release(p);
        if (was) check();
        // Plus personne dans les equipes : le match n'a plus lieu d'etre.
        if (inMatch() && fighters.isEmpty()) endMatch(-2);
    }

    /** Pour les tests : le recapitulatif de l'etat, en une ligne. */
    public String debug() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ouvert", isOpen()); m.put("phase", phase); m.put("manche", round); m.put("score", score[0] + "-" + score[1]);
        m.put("map", map); m.put("combattants", fighters.size()); m.put("a-terre", down.size()); m.put("mannequins", dummies.size());
        return m.toString();
    }
}
