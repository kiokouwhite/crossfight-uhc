package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les quetes des lieux. Chaque lieu a une quete, donnee par son personnage (game/Places.java) : un clic droit sur lui
 * la lance pour l'equipe du joueur. Une quete finie debloque le service du lieu pour toute l'equipe, jusqu'a la fin de
 * la partie. Chaque equipe fait la sienne : rien n'est partage entre equipes, mais rien n'empeche de venir gener.
 *
 * Les Echos ont tous la meme quete : trois enigmes tirees au hasard dans la reserve (Puzzles), chacune derriere un
 * pilier ; le lieu ne change que leur habillage (PuzzleTheme). Leur quete et leur privilege sont a chaque joueur. Les
 * Ancrages ont chacun la leur, menee par l'equipe : Central Town a quatre piliers, chacun avec la meme enigme a chaque
 * partie (enigme.Pillars) ; Forest of Hope, trois pieces de vaisseau a rapporter.
 *
 * Les sortes de quetes :
 *   - enigmes : des piliers autour du personnage, chacun ouvre une enigme (les Echos, Central Town) ;
 *   - ramasser : des objets lumineux apparaissent dans le lieu, il faut passer dessus ;
 *   - porter : pareil, mais un seul objet a la fois, qui ralentit son porteur, a rapporter au personnage (pieces du vaisseau) ;
 *   - vaincre : des monstres a tuer (l'entrainement), ou un Titan qui ne craint que les coups dans le dos ou d'en haut ;
 *   - atteindre : rejoindre le point le plus haut du lieu (l'ascension, la pagode).
 * Hors partie, un admin peut tout essayer : /cf quete.
 */
public final class Quests implements Listener {

    public enum Kind { COLLECT, CARRY, KILL, TITAN, REACH, CLIMB, PUZZLE, FISH, BREAKOUT, OFFER, POTS }

    /** Une quete : son nom, qui la donne, ce qu'il dit, sa sorte, combien (objets, monstres), l'objet montre. */
    public record Quest(String title, String giver, String says, Kind kind, int count, Material icon, String thing, String thanks) {}

    // Le personnage est partout le meme : Anna, la marchande, venue faire des affaires par la Fissure Temporelle.
    public static final Map<String, Quest> QUESTS = Map.ofEntries(
            Map.entry("garreg_mach", new Quest("La partie de pêche", "Anna", "Bonjour, Héros ! Je suis Anna, et la Fissure Temporelle m'a déposée en plein monastère. Les élèves ne m'ouvriront leur bibliothèque que contre un bon repas… Prends cette canne, vise l'eau de l'étang et pêche-moi dix poissons : quand ça mord, ferre vite, puis arrête le cercle au cœur de la cible !", Kind.FISH, 10, Material.COD, "poissons", "Quelle pêche, Héros ! Les élèves se régalent et m'ont ouvert leur bibliothèque : reviens me parler, pose l'objet de ton choix, et je l'enchante au niveau que tu veux : 1, 2 ou 5 niveaux. Protection pour l'armure, Puissance pour l'arc, Efficacité pour les outils… C'est pour ton équipe, jusqu'à la fin de la partie !")),
            Map.entry("shiganshina", new Quest("La chasse au Titan", "Anna", "Bonjour, Héros ! Je suis Anna. J'allais rouvrir la forge du quartier, mais un Titan s'est installé devant la porte… Il faudra cent coups pour l'abattre, et il ne se laissera pas faire : esquive sa charge et ses pierres, détourne les yeux quand il te fixe, et fuis quand il te court après. Débarrasse-m'en, et la forge est à toi !", Kind.TITAN, 100, Material.IRON_SWORD, "coups", "Tu l'as terrassé ! La forge du quartier rouvre, et ici on forge en musique : reviens me parler, choisis un air et frappe le métal en rythme. Neuf airs, du plus facile au plus difficile ; mieux tu frappes, plus tu forges de fer, d'or et de diamants. De quoi t'équiper sans descendre à la mine !")),
            Map.entry("pearl", new Quest("Les trois énigmes", "Anna", "Bonjour, Héros ! Je suis Anna, et je profite de la Fissure Temporelle pour faire des affaires. En arrivant, j'ai réveillé trois piliers, et chacun garde une énigme. Clique sur un pilier pour l'ouvrir : résous-les toutes les trois, et je te promets une belle récompense !", Kind.PUZZLE, 3, Material.HEART_OF_THE_SEA, "énigmes", "Les trois piliers brillent, merci, Héros ! Comme promis, voici ta récompense : fais un clic droit sur moi et choisis une potion, c'est offert. Force, Vitesse, Poison, Faiblesse ou Lenteur : une toutes les 10 minutes, jusqu'à la fin de la partie !")),
            Map.entry("central_town", new Quest("Les quatre piliers", "Anna", "Bonjour, Héros ! Je suis Anna. Mon étal est prêt, mais la ville dort : ses quatre piliers se sont éteints autour de moi. Chacun cache une énigme différente : une tablette de pièces dorées, un circuit à rebrancher, un objet à refaire sur une table de craft, et un puzzle à reformer. Résous-la, et il se rallumera. Rallume-les tous les quatre, et ma boutique t'ouvre ses portes !", Kind.PUZZLE, 4, Material.AMETHYST_SHARD, "piliers", "Les quatre piliers brillent, la ville se réveille ! Ma boutique est ouverte : reparle-moi, et tu trouveras quatre objets de lootbox à acheter en diamants. L'étalage change toutes les dix minutes, jusqu'à la fin de la partie !")),
            Map.entry("arcadia", new Quest("La récolte", "Anna", "Bonjour, Héros ! Je suis Anna. Les pommes de ces jardins sont prises dans un mur de briques… Parle-moi pour jouer au casse-briques : casse les briques, rattrape les pommes qui en tombent. Quinze pommes, et tu ne manqueras plus jamais de vivres !", Kind.BREAKOUT, 15, Material.APPLE, "pommes", "Quelle belle récolte ! Reparle-moi toutes les dix minutes : ma roulette t'offrira de trois à dix pommes dorées, jusqu'à la fin de la partie !")),
            Map.entry("terrace", new Quest("L'ascension", "Anna", "Bonjour, Héros ! Je suis Anna. On dit que, de là-haut, on apprend plus en un regard qu'en mille combats. Je n'ai pas le pied assez sûr… J'ai planté des drapeaux tout le long de la montée : passe par chacun d'eux, puis atteins celui du sommet. Un seul d'entre vous suffit.", Kind.CLIMB, 5, Material.RED_BANNER, "drapeaux", "Tu l'as fait ! De là-haut, j'ai rapporté une vieille machine : reparle-moi quand tu veux pour y jouer. Ton vaisseau tire tout seul, vise pour le déplacer : chaque vaisseau ennemi abattu te donne de l'expérience, autant de fois que tu veux, jusqu'à la fin de la partie !")),
            Map.entry("beacon", new Quest("Les trois énigmes", "Anna", "Bonjour, Héros ! Je suis Anna. Les caisses de ravitaillement de l'académie restent fermées tant que ses trois piliers dorment, et chacun garde une énigme. Clique sur un pilier pour l'ouvrir : résous-les toutes les trois, et la prochaine livraison tombera ici même !", Kind.PUZZLE, 3, Material.GOLDEN_HORSE_ARMOR, "énigmes", "Les trois piliers brillent, bravo ! Les caisses de ravitaillement sont rouvertes : à chaque vague, une caisse tombera ici même, à l'académie !")),
            Map.entry("forest_of_hope", new Quest("Les pièces du vaisseau", "Anna", "Bonjour, Héros ! Je suis Anna. Mon vaisseau s'est disloqué en traversant la Fissure, et trois de ses pièces sont tombées dans la forêt. Elles sont lourdes : rapporte-les-moi une par une, et les trésors de ce bois seront à toi !", Kind.CARRY, 3, Material.NETHERITE_SCRAP, "pièces", "Mon vaisseau est sauvé, merci ! En échange, les trésors de ce bois sont à ton équipe : cinq pièces y sont cachées, trouve-les pour gagner tes récompenses !")),
            Map.entry("mondstadt", new Quest("Les trois énigmes", "Anna", "Bonjour, Héros ! Je suis Anna. Le vent m'a portée jusqu'à cette cité, mais ses archers ne confient leur savoir qu'aux esprits vifs : trois piliers se sont éteints autour de moi, et chacun garde une énigme. Clique sur un pilier pour l'ouvrir : résous-les toutes les trois, et tu sauras fabriquer un arc !", Kind.PUZZLE, 3, Material.BOW, "énigmes", "Les trois piliers brillent, et le vent se lève ! Les archers de la cité t'ont appris leur art : tu peux maintenant fabriquer des arcs à l'établi, jusqu'à la fin de la partie.")),
            Map.entry("chromapolis", new Quest("Les trois énigmes", "Anna", "Bonjour, Héros ! Je suis Anna. Dans cette ville, tout se dit en couleurs, et ses artisans ne montrent comment forger un trident qu'aux esprits vifs : trois piliers se sont éteints autour de moi, et chacun garde une énigme. Clique sur un pilier pour l'ouvrir : résous-les toutes les trois, et tu sauras fabriquer un trident !", Kind.PUZZLE, 3, Material.TRIDENT, "énigmes", "Les trois piliers brillent de toutes leurs couleurs ! Les artisans de la ville t'ont confié leur secret : tu peux maintenant fabriquer des tridents à l'établi, jusqu'à la fin de la partie. Trois diamants en haut, puis deux lingots de fer l'un sous l'autre, au milieu.")),
            Map.entry("laputa", new Quest("Les trois énigmes", "Anna", "Bonjour, Héros ! Je suis Anna. L'île flotte au-dessus du gouffre, et ses gardiens ne prêtent leurs ailes qu'aux esprits vifs : trois piliers se sont éteints autour de moi, et chacun garde une énigme. Clique sur un pilier pour l'ouvrir : résous-les toutes les trois, et tu auras des élytres !", Kind.PUZZLE, 3, Material.ELYTRA, "énigmes", "Les trois piliers brillent, et le vent se lève ! Voici tes élytres, rien qu'à toi jusqu'à la fin de la partie : si tu n'en as plus, reparle-moi. Mais si quelqu'un te prend ta place, elles s'envolent !")),
            Map.entry("hyrule", new Quest("Les pots du marché", "Anna", "Bonjour, Héros ! Je suis Anna. Le forgeron du château ne travaille que pour qui paie comptant. Les marchands de la ville cachent leurs rubis dans des pots, posés un peu partout dans les rues : casse-les ! Il y en a des vides, mais rapporte-m'en dix et il travaillera pour ton équipe !", Kind.POTS, 10, Material.EMERALD, "rubis", "Dix rubis, le compte y est ! Le forgeron est payé, et il a taillé pour chacun de vous un module d'amélioration… resté pris dans la pierre. Reparle-moi et dégage-le à coups de tir : plus tu touches de cibles, plus vite la pierre cède. Le module se charge ensuite vingt minutes dans ton inventaire, puis devient une Amélioration d'armure. Garde la ville : si une autre équipe te la prend, tu auras cinq minutes pour la reprendre !")),
            Map.entry("firelink", new Quest("Les éclats de titanite", "Anna", "Bonjour, Héros ! Je suis Anna. La forge de ce sanctuaire est froide, et il me faut de la titanite pour la rallumer. Des carcasses rôdent autour de moi, et chacune en porte un éclat : abats-les toutes les cinq, puis va allumer le feu de camp. Je m'occupe du reste !", Kind.KILL, 5, Material.PRISMARINE_SHARD, "éclats", "Le feu brûle, la forge chante ! Reparle-moi quand tu veux : je te plonge dans ma simulation, une course où ton arme gagne de l'expérience à chaque pièce ramassée. Cent points au plus toutes les vingt minutes, jusqu'à la fin de la partie !")),
            Map.entry("jouki", new Quest("Quartier général", "Anna", "Bonjour, Héros ! Je suis Anna. Ce quartier général est à louer : 5 diamants, 10 pommes dorées ou 20 niveaux, et il est à ton équipe. D'ici, ta carte montre tous les joueurs, tu ouvres leur fiche et tu les traques à la boussole. Une seule équipe le tient à la fois !", Kind.OFFER, 1, Material.FILLED_MAP, "", "")));

    /** Ou en est une equipe dans la quete d'un lieu. */
    private static final class Run {
        final String team, place;
        int done;
        boolean finished;
        /** La quete est faite, mais le lieu est complet : l'equipe doit encore choisir qui en perd le privilege. */
        boolean pending;
        final List<Entity> things = new ArrayList<>();          // les monstres
        TitanBoss boss;                                          // le Titan de Shiganshina
        /** Les objets a ramasser (ou le repere du sommet) : ou ils sont, et ce qui les montre quand un joueur est pres. */
        final Map<Location, Entity> spots = new java.util.LinkedHashMap<>();
        Location target, home;
        /** La montee : les drapeaux dans leur ordre (le numero d'un drapeau est son rang ici, plus un). */
        final List<Location> order = new ArrayList<>();
        int wait;
        UUID carrier;
        Location carriedFrom;
        /** Le bord de l'etang (peche) : les cases d'eau qui touchent la berge. Cherche une fois, pres d'Anna. */
        List<Location> shore;
        /** Les pots du marche : ceux qui cachent un rubis (les autres sont vides). */
        final java.util.Set<Location> full = new java.util.HashSet<>();
        /** Les enigmes des piliers : la i-ieme est celle du pilier i (tirees au hasard pour un Echo, fixes a Central Town). */
        final List<String> riddles = new ArrayList<>();
        /** Ou se dresse chaque pilier, et ceux qui sont rallumes (leur enigme est resolue). */
        final List<Location> pillars = new ArrayList<>();
        final java.util.Set<Integer> lit = new java.util.HashSet<>();
        Run(String team, String place) { this.team = team; this.place = place; }
    }

    private final CrossfightPlugin plugin;
    private final NamespacedKey mark, pillar, rod;
    /** Les pecheurs : ou en est la prise de chacun. */
    private final Map<UUID, Catch> catches = new HashMap<>();
    private final Puzzles puzzles;
    public Puzzles puzzles() { return puzzles; }
    /** Le pilier que chaque joueur ne voit plus, le temps de son epreuve. */
    private final Map<UUID, List<Entity>> hiddenPillars = new HashMap<>();
    /** Le pilier dont chaque joueur a ouvert l'enigme (son etiquette "equipe/lieu/numero"), le temps de son epreuve. */
    private final Map<UUID, String> solving = new HashMap<>();
    /** Par equipe (ou par joueur sans equipe) puis par lieu. */
    private final Map<String, Map<String, Run>> runs = new HashMap<>();

    public Quests(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.mark = new NamespacedKey(plugin, "quete_cible");
        this.pillar = new NamespacedKey(plugin, "quete_pilier");
        this.puzzles = new Puzzles(plugin);
        Bukkit.getPluginManager().registerEvents(puzzles, plugin);
        this.rod = new NamespacedKey(plugin, "quete_canne");
        Bukkit.getScheduler().runTaskTimer(plugin, this::fish, 100L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::bosses, 100L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 5L);
    }

    public boolean on() { return plugin.getConfig().getBoolean("structures.quetes", true); }

    /** L'equipe d'un joueur, pour les quetes : son equipe, ou lui seul s'il n'en a pas (essais hors partie). */
    /** La cle de l'equipe d'un joueur ("e3"), ou la sienne s'il est seul. */
    public String teamKey(Player p) { return teamOf(p); }

    /** Le nom d'une equipe, d'apres sa cle, pour les annonces. */
    public String teamLabel(String team) { return teamName(team); }

    private String teamOf(Player p) {
        Team t = plugin.teams().teamOf(p);
        return t != null ? "e" + t.id() : p.getUniqueId().toString();
    }

    /**
     * Qui mene la quete d'un lieu : l'equipe du joueur pour un Ancrage, le joueur seul pour un Echo (sa quete et son
     * privilege sont a lui, pas a son equipe).
     */
    private String keyOf(Player p, String place) {
        return place != null && plugin.structures().echo(place) ? p.getUniqueId().toString() : teamOf(p);
    }

    /** Les joueurs en ligne que designe cette cle : les membres d'une equipe, ou le joueur seul. */
    private List<Player> members(String team) {
        List<Player> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) if (teamOf(p).equals(team) || p.getUniqueId().toString().equals(team)) out.add(p);
        return out;
    }

    private Run run(Player p, String place) {
        Map<String, Run> m = runs.get(keyOf(p, place));
        return m == null ? null : m.get(place);
    }

    /** Vrai si l'equipe de ce joueur peut se servir de ce lieu : pas de quete, quetes coupees, ou quete finie. */
    public boolean unlocked(Player p, String place) {
        // Le Grand Terrassement : qui a terrasse Eren a l'avantage de tous les lieux ; un lieu detruit n'en donne plus a personne d'autre.
        if (plugin.rumbling().allAccess(p)) return true;
        if (plugin.rumbling().destroyed(place)) return false;
        if (!on() || !QUESTS.containsKey(place)) return true;
        Run r = run(p, place);
        return r != null && r.finished && !r.pending;
    }

    /** Qui tient le privilege d'un lieu pour ce joueur : son equipe (un Ancrage), ou lui seul (un Echo). */
    public String holderKey(Player p, String place) { return keyOf(p, place); }

    /**
     * Vrai si celui que designe cette cle (holderKey) tient encore ce lieu : quete finie, et personne ne l'en a ecarte.
     * Sans quete pour ce lieu, ou quetes coupees : toujours ; lieu detruit (le Grand Terrassement) : jamais.
     */
    public boolean held(String key, String place) {
        if (plugin.rumbling().destroyed(place)) return false;
        if (!on() || !QUESTS.containsKey(place)) return true;
        Map<String, Run> m = runs.get(key);
        Run r = m == null ? null : m.get(place);
        return r != null && r.finished && !r.pending;
    }

    /** Vrai si une equipe au moins a fini la quete de ce lieu (pour ce qui profite a tous, comme la caisse garantie). */
    public boolean anyUnlocked(String place) {
        if (plugin.rumbling().destroyed(place)) return false;
        if (!on() || !QUESTS.containsKey(place)) return true;
        for (Map<String, Run> m : runs.values()) { Run r = m.get(place); if (r != null && r.finished && !r.pending) return true; }
        return false;
    }

    /** Pour le panneau de quete : le nom de la quete, ou elle en est, et la couleur de cet etat ; null s'il n'y a rien a montrer. */
    public String[] panel(Player p, String place) {
        Quest q = QUESTS.get(place);
        if (q == null || !on()) return null;
        Run r = run(p, place);
        if (q.kind() == Kind.OFFER) { String[] st = plugin.headquarters().state(p); return new String[]{q.title(), st[0], st[1], plugin.headquarters().owns(p) ? "10" : "0"}; }
        // (le quatrieme : ou en est la quete, en dixiemes, pour la jauge du panneau)
        if (r == null) return new String[]{q.title(), "parle à Anna", "#7a4a12", "0"};
        if (r.finished && r.pending) return new String[]{q.title(), "choisis qui part", "#a02020", "10"};
        if (r.finished) return new String[]{q.title(), "terminée", "#2e6b1f", "10"};
        int tenths = q.kind() == Kind.REACH || q.count() <= 0 ? 0 : Math.max(0, Math.min(10, (int) Math.round(10.0 * r.done / q.count())));
        return new String[]{q.title(), q.kind() == Kind.REACH ? "en cours" : r.done + " / " + q.count() + " " + q.thing(), "#7a4a12", String.valueOf(tenths)};
    }

    /** Vrai si l'equipe de ce joueur a fini la quete de ce lieu. */
    public boolean finished(Player p, String place) {
        Run r = run(p, place);
        return r != null && r.finished;
    }

    /** Les lignes du tableau de bord pour un joueur dans ce lieu. */
    public List<String> lines(Player p, String place) {
        Quest q = QUESTS.get(place);
        if (q == null || !on()) return List.of();
        Run r = run(p, place);
        String state = r == null ? "<gray>parle au personnage" : r.finished ? "<green>terminée" : q.kind() == Kind.REACH ? "<yellow>en cours" : "<yellow>" + r.done + " / " + q.count() + " " + q.thing();
        return List.of("<yellow><bold>!</bold> <white>Quête", "<gold>" + q.title(), state, "");
    }

    // ------------------------------------------------------------------ parler au personnage

    /** Un clic sur le personnage du lieu : il lance la quete, dit ou elle en est, ou recoit ce qu'on lui rapporte. */
    public void talk(Player p, String place, Location npc) {
        Quest q = QUESTS.get(place);
        if (q == null) return;
        if (!plugin.game().isRunning() && !p.hasPermission("crossfight.admin")) { Msg.send(p, "<yellow>" + q.giver() + " <gray>: <white>Revenez pendant la partie."); return; }
        // le quartier general : pas de quete, une offre
        if (q.kind() == Kind.OFFER) { plugin.headquarters().talk(p); return; }
        Run r = run(p, place);
        if (r != null && r.finished && r.pending) { openEject(p, r); return; }
        if (r != null && r.finished) {
            // La quete faite, Anna tient boutique la ou le lieu offre des potions ou des enchantements.
            if ("potions".equals(plugin.places().useOf(place))) plugin.places().openBrews(p);
            else if ("enchantement".equals(plugin.places().useOf(place))) plugin.places().openEnchants(p);
            else if ("rythme".equals(plugin.places().useOf(place))) plugin.rhythm().open(p);
            else if ("marchand".equals(plugin.places().useOf(place))) plugin.places().openShop(p);
            else if ("nourriture".equals(plugin.places().useOf(place))) plugin.places().openWheel(p);
            else if ("simulation".equals(plugin.places().useOf(place))) puzzles.openRunner(p, npc != null ? npc : r.home);
            else if ("experience".equals(plugin.places().useOf(place))) puzzles.openShooter(p, npc != null ? npc : r.home, () -> plugin.placeEvents().mood("experience"));
            else if ("amelioration".equals(plugin.places().useOf(place))) plugin.armorUpgrades().forge(p, npc != null ? npc : r.home, place);
            // Les elytres : une autre paire a qui n'en a plus (perdues, jetees, ou mortes avec lui) ; plus rien si le lieu
            // ne les donne plus (detruit par le Grand Terrassement) : elles s'envoleraient aussitot.
            else if ("elytres".equals(plugin.places().useOf(place)) && !plugin.places().hasWings(p)) {
                if (plugin.places().wingsAllowed(p)) plugin.places().giveWings(p, place, q.giver());
                else Msg.send(p, "<yellow>" + q.giver() + " <gray>: <white>" + placeName(place) + " ne prête plus ses ailes à personne.");
            }
            else Msg.send(p, "<yellow>" + q.giver() + " <gray>: <white>" + q.thanks());
            return;
        }
        if (r == null) { start(p, place, npc); r = run(p, place); if (r == null || q.kind() != Kind.BREAKOUT) return; }
        if (q.kind() == Kind.BREAKOUT) { breakout(p, r, q, npc); return; }
        if (q.kind() == Kind.CARRY && p.getUniqueId().equals(r.carrier)) { deliver(r, q, p); return; }
        if (q.kind() == Kind.FISH) giveRod(p);
        Msg.send(p, "<yellow>" + q.giver() + " <gray>: <white>" + q.says());
    }

    /** Lance la quete d'un lieu pour l'equipe de ce joueur. */
    public boolean start(Player p, String place, Location npc) {
        Quest q = QUESTS.get(place);
        Structures.Placed box = placed(p.getWorld(), place);
        if (q == null || box == null) return false;
        Run r = new Run(keyOf(p, place), place);
        r.home = npc != null ? npc.clone() : p.getLocation();
        runs.computeIfAbsent(r.team, k -> new HashMap<>()).put(place, r);
        contest(r, q);
        World w = p.getWorld();
        switch (q.kind()) {
            case COLLECT, CARRY -> {
                for (int i = 0; i < q.count(); i++) {
                    Location at = null;
                    // Les modules : un par quart du lieu. Le reste : au hasard.
                    for (int tries = 0; tries < 40 && at == null; tries++) {
                        Location c = plugin.places().questSpot(w, box);
                        if (c == null) continue;
                        boolean east = c.getX() >= r.home.getX(), south = c.getZ() >= r.home.getZ();
                        if (q.count() != 4 || tries > 30 || (east ? 1 : 0) + (south ? 2 : 0) == i) at = c;
                    }
                    if (at != null) r.spots.put(at, null);
                }
                if (r.spots.isEmpty()) { finish(r, q); return true; }
            }
            case POTS -> {
                // Des pots dans les rues (a trois blocs au plus de la hauteur de la place d'Anna : jamais sur les toits),
                // a six blocs au moins l'un de l'autre et d'Anna ; dix cachent un rubis.
                List<Location> pots = new ArrayList<>();
                for (int tries = 0; tries < POTS * 40 && pots.size() < POTS; tries++) {
                    Location c = plugin.places().questSpot(w, box);
                    if (c == null || c.distanceSquared(r.home) < 36 || Math.abs(c.getY() - r.home.getY()) > 3) continue;
                    if (pots.stream().noneMatch(o -> o.distanceSquared(c) < 36)) pots.add(c);
                }
                for (Location c : pots) r.spots.put(c, null);
                java.util.Collections.shuffle(pots);
                r.full.addAll(pots.subList(0, Math.min(q.count(), pots.size())));
                if (r.full.isEmpty()) { finish(r, q); return true; }
            }
            case KILL -> {
                if ("firelink".equals(place)) {
                    Location fire = campfire(r.home, 5);
                    if (fire != null && fire.getBlock().getBlockData() instanceof org.bukkit.block.data.type.Campfire c) { c.setLit(false); fire.getBlock().setBlockData(c, false); }
                }
                for (int i = 0; i < q.count(); i++) {
                    double a = Math.PI * 2 * i / q.count();
                    Location at = r.home.clone().add(Math.cos(a) * 5, 0.2, Math.sin(a) * 5);
                    // Jamais dans un mur : on monte jusqu'a trouver deux blocs libres (Anna peut se tenir dans un creux).
                    for (int up = 0; up < 4 && !(at.getBlock().isPassable() && at.clone().add(0, 1, 0).getBlock().isPassable()); up++) at.add(0, 1, 0);
                    r.things.add(w.spawn(at, Husk.class, h -> {
                        h.setPersistent(false);
                        h.setRemoveWhenFarAway(false);
                        h.setAdult();
                        h.setGlowing(true);
                        h.setTarget(p);
                        h.getPersistentDataContainer().set(mark, PersistentDataType.STRING, r.team + "/" + place);
                        if (h.getEquipment() != null) { h.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET)); h.getEquipment().setItemInMainHand(new ItemStack(Material.STONE_SWORD)); }
                    }));
                }
                scatter(r.things, r.home);
            }
            case TITAN -> {
                Location at = r.home.clone().add(8, 0.2, 0);
                r.boss = new TitanBoss(titan(at, r));
                r.things.add(r.boss.giant);
            }
            case FISH -> { for (Player m : members(r.team)) giveRod(m); }
            case PUZZLE -> {
                // Des piliers eteints autour du personnage (a cinq blocs, de part et d'autre de lui et dans son dos, jamais
                // juste devant lui) : chacun ouvre une enigme, habillee aux couleurs du lieu. Celles d'un Echo sont tirees
                // au hasard dans la reserve ; Central Town a les siennes, toujours les memes (enigme.Pillars).
                List<String> own = com.kiokouwhite.crossfight.game.enigme.Pillars.fixed(place);
                r.riddles.addAll(own != null ? own : Puzzles.draw(q.count(), new java.util.Random()));
                double yaw = Math.toRadians(r.home.getYaw());
                // Au bord du gouffre d'une ile volante, le sol du lieu est tout en bas (sous la terre, des grottes) : on
                // cherche le sol pres de la hauteur d'Anna, qui se tient a la surface.
                boolean floating = plugin.structures().floating(box);
                for (int i = 0; i < q.count(); i++) {
                    // (trois piliers : a 60, 180 et 300 degres de son regard ; quatre : a 45, 135, 225 et 315)
                    double a = yaw + Math.toRadians(180.0 / q.count() + 360.0 * i / q.count());
                    int dx = (int) Math.round(-Math.sin(a) * 5), dz = (int) Math.round(Math.cos(a) * 5);
                    int x = r.home.getBlockX() + dx, z = r.home.getBlockZ() + dz;
                    org.bukkit.block.Block b = floating ? groundNear(w, x, r.home.getBlockY(), z) : plugin.worldMap().standAt(w, x, z);
                    // Trop haut ou trop bas (un toit, une cave) : le sol de cette colonne le plus proche de la hauteur d'Anna,
                    // a quatre blocs pres.
                    if (!floating && (b == null || Math.abs(b.getY() + 1 - r.home.getBlockY()) > 4)) b = groundNear(w, x, r.home.getBlockY(), z);
                    r.pillars.add(b == null ? r.home.clone().add(dx, 0, dz) : new Location(w, b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5));
                    raise(r, i);
                }
            }
            case CLIMB -> {
                // La montee : un drapeau au sommet (le plus haut bloc du lieu), et les autres a des hauteurs regulieres
                // entre Anna et lui, chacun sur le sol le plus proche de sa hauteur, pres de la ligne qui mene au sommet.
                int best = Integer.MIN_VALUE, bx = 0, bz = 0;
                List<int[]> ground = new ArrayList<>();
                for (int x = box.x() + 1; x < box.x() + box.sx(); x += 2) for (int z = box.z() + 1; z < box.z() + box.sz(); z += 2) {
                    if (plugin.structures().at(new Location(w, x, 0, z)) == null) continue;
                    int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                    if (!w.getBlockAt(x, y, z).getType().isSolid() || !w.getBlockAt(x, y + 1, z).isPassable() || !w.getBlockAt(x, y + 2, z).isPassable()) continue;
                    ground.add(new int[]{x, y, z});
                    if (y > best) { best = y; bx = x; bz = z; }
                }
                r.target = new Location(w, bx + 0.5, best + 1, bz + 0.5);
                int from = r.home.getBlockY(), flags = q.count() - 1;
                List<Location> chosen = new ArrayList<>();
                for (int k = 1; k <= flags; k++) {
                    // Le premier drapeau est plante a cote d'Anna, a sa hauteur ; les suivants montent.
                    if (k == 1) {
                        // (cherche autour d'elle, a sa hauteur : elle peut se tenir sous un toit, loin du sol a ciel ouvert)
                        Location near = null;
                        double least = Double.MAX_VALUE;
                        int hx = r.home.getBlockX(), hz = r.home.getBlockZ();
                        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) for (int dy = -2; dy <= 2; dy++) {
                            double far = Math.hypot(dx, dz);
                            if (far < 2 || far > 5) continue;
                            org.bukkit.block.Block b = w.getBlockAt(hx + dx, from + dy, hz + dz);
                            if (!b.getRelative(0, -1, 0).getType().isSolid() || !b.isPassable() || b.isLiquid() || !b.getRelative(0, 1, 0).isPassable() || !b.getRelative(0, 2, 0).isPassable()) continue;
                            // (tout pres d'elle, et loin de celui qui lui parle : il ne doit pas le valider sans bouger)
                            // (et sur son cote : ni devant elle, ou il la cacherait, ni dans son dos)
                            double yaw = Math.toRadians(r.home.getYaw()), ahead = (-Math.sin(yaw) * dx + Math.cos(yaw) * dz) / far;
                            double cost = Math.abs(far - 2.5) + 2 * Math.abs(dy) + 4 * Math.abs(ahead) - 0.3 * Math.hypot(hx + dx + 0.5 - p.getLocation().getX(), hz + dz + 0.5 - p.getLocation().getZ());
                            if (cost < least) { least = cost; near = b.getLocation().add(0.5, 0, 0.5); }
                        }
                        if (near != null) { chosen.add(near); continue; }
                    }
                    double want = from + (best + 1 - from) * (double) (k - 1) / flags, t = (double) (k - 1) / flags;
                    double lx = r.home.getX() + (r.target.getX() - r.home.getX()) * t, lz = r.home.getZ() + (r.target.getZ() - r.home.getZ()) * t;
                    int[] pick = null;
                    // (a douze blocs d'Anna au moins : le premier drapeau est le seul a cote d'elle ; a defaut, n'importe ou)
                    for (int away = 12; away >= 0 && pick == null; away -= 12) {
                        double low = Double.MAX_VALUE;
                        for (int[] g : ground) {
                            boolean close = Math.hypot(r.home.getX() - g[0], r.home.getZ() - g[2]) < away;
                            for (Location c : chosen) if (Math.hypot(c.getX() - g[0], c.getZ() - g[2]) < 6) { close = true; break; }
                            if (close || Math.hypot(r.target.getX() - g[0], r.target.getZ() - g[2]) < 6) continue;
                            double cost = Math.abs(g[1] + 1 - want) + 0.08 * Math.hypot(g[0] - lx, g[2] - lz);
                            if (cost < low) { low = cost; pick = g; }
                        }
                    }
                    if (pick != null) chosen.add(new Location(w, pick[0] + 0.5, pick[1] + 1, pick[2] + 0.5));
                }
                for (Location c : chosen) r.spots.put(c, null);
                r.spots.put(r.target.clone(), null);
                r.order.addAll(r.spots.keySet());
            }
            case REACH -> {
                // Le sommet : le plus haut bloc du lieu, cherche de quatre en quatre.
                int best = Integer.MIN_VALUE, bx = 0, bz = 0;
                for (int x = box.x() + 2; x < box.x() + box.sx(); x += 4) for (int z = box.z() + 2; z < box.z() + box.sz(); z += 4) {
                    if (plugin.structures().at(new Location(w, x, 0, z)) == null) continue;
                    int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                    if (y > best) { best = y; bx = x; bz = z; }
                }
                r.target = new Location(w, bx + 0.5, best + 1, bz + 0.5);
                r.spots.put(r.target.clone(), null);
            }
        }
        for (Player m : members(r.team)) {
            Msg.send(m, "<yellow>" + q.giver() + " <gray>: <white>" + q.says());
            m.playSound(m.getLocation(), Sound.UI_TOAST_IN, 1f, 1f);
        }
        return true;
    }

    /**
     * Un objet lumineux qui tourne, visible a travers les murs (une piece du vaisseau...). Seule l'equipe de la quete le
     * voit : chaque equipe a les siens, et ne voit pas ceux des autres, qu'elle ne pourrait pas ramasser.
     */
    private Entity item(Run r, Location at, Material icon) {
        Entity e = itemSeul(at, icon);
        e.setVisibleByDefault(false);
        for (Player m : members(r.team)) m.showEntity(plugin, e);
        return e;
    }

    /** Une piece d'un drapeau : un bloc etire, pose a `from` (depuis le pied du mat), tourne de `turn` degres autour de l'axe du regard. */
    private static void piece(Entity root, Material m, float x, float y, float z, float sx, float sy, float sz, float turn, boolean glow) {
        root.addPassenger(root.getWorld().spawn(root.getLocation(), org.bukkit.entity.BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(m.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(8f);
            if (glow) { d.setGlowing(true); d.setGlowColorOverride(org.bukkit.Color.RED); }
            d.setTransformation(new Transformation(new Vector3f(x, y, z), new Quaternionf().rotateZ((float) Math.toRadians(turn)), new Vector3f(sx, sy, sz), new Quaternionf()));
        }));
    }

    /**
     * Un drapeau de la montee : un mat sur son socle, une traverse tenue par deux haubans, une banniere rouge a
     * losange et ses pompons, tourne vers `toward` (Anna). Le contour de la banniere brille en rouge a travers les
     * murs, et son numero flotte au-dessus, lisible de partout. Tout suit le mat (ses passagers) et part avec lui.
     */
    private Entity flag(Location at, int number, Location toward) {
        Location foot = at.clone();
        if (toward != null && toward.getWorld() == at.getWorld()) foot.setYaw((float) Math.toDegrees(Math.atan2(-(toward.getX() - at.getX()), toward.getZ() - at.getZ())));
        foot.setPitch(0);
        Entity root = at.getWorld().spawn(foot, org.bukkit.entity.BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(Material.DARK_OAK_PLANKS.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(8f);
            d.setTransformation(new Transformation(new Vector3f(-0.05f, 0f, -0.05f), new Quaternionf(), new Vector3f(0.1f, 3.0f, 0.1f), new Quaternionf()));   // le mat
        });
        piece(root, Material.DARK_OAK_PLANKS, -0.28f, 0f, -0.28f, 0.56f, 0.1f, 0.56f, 0, false);                // le socle
        piece(root, Material.DARK_OAK_PLANKS, -0.17f, 0.1f, -0.17f, 0.34f, 0.1f, 0.34f, 0, false);
        piece(root, Material.POLISHED_BLACKSTONE, -0.55f, 2.52f, 0.05f, 1.1f, 0.05f, 0.05f, 0, false);          // la traverse
        piece(root, Material.POLISHED_BLACKSTONE, -0.52f, 2.55f, 0.02f, 0.66f, 0.04f, 0.04f, 39f, false);       // les haubans
        piece(root, Material.POLISHED_BLACKSTONE, 0f, 2.97f, 0.02f, 0.66f, 0.04f, 0.04f, -39f, false);
        piece(root, Material.RED_CONCRETE, -0.48f, 0.82f, 0.08f, 0.96f, 1.7f, 0.04f, 0, true);                  // la banniere
        piece(root, Material.RED_WOOL, 0f, 1.67f - 0.34f, 0.115f, 0.48f, 0.48f, 0.012f, 45f, false);            // son losange
        piece(root, Material.RED_CONCRETE_POWDER, 0f, 1.67f - 0.17f, 0.125f, 0.24f, 0.24f, 0.012f, 45f, false);
        for (int k = 0; k < 5; k++) piece(root, Material.POLISHED_BLACKSTONE, -0.44f + k * 0.21f, 0.74f, 0.08f, 0.04f, 0.08f, 0.04f, 0, false);   // les pompons
        root.addPassenger(at.getWorld().spawn(foot, org.bukkit.entity.TextDisplay.class, d -> {
            d.setPersistent(false);
            d.text(Msg.mm("<red><bold>" + number));
            d.setBillboard(Display.Billboard.CENTER);
            d.setSeeThrough(true);
            d.setShadowed(true);
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(8f);
            d.setTransformation(new Transformation(new Vector3f(0f, 3.25f, 0f), new Quaternionf(), new Vector3f(3f, 3f, 3f), new Quaternionf()));
        }));
        return root;
    }

    /** Retire un objet de quete et ce qui l'accompagne (le mat de lumiere d'un drapeau). */
    private static void retirer(Entity e) {
        for (Entity passager : e.getPassengers()) passager.remove();
        e.remove();
    }

    /** Combien de pots sont poses dans les rues pour la quete du marche. */
    private static final int POTS = 25;

    /**
     * Un objet du pack prive fait d'un modele composite (tools/build_zelda.py : le pot et le rubis de Zelda). Chaque
     * calque y porte sa propre rotation d'affichage, que seul le contexte FIXED applique.
     */
    private static ItemStack zelda(String name) {
        ItemStack it = new ItemStack(Material.PAPER);
        var meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey(com.kiokouwhite.crossfight.util.Sounds.NS, name));
        it.setItemMeta(meta);
        return it;
    }

    /**
     * Un pot du marche : le pot d'Ocarina of Time avec le pack (un pot decore sans), pose au sol, et une zone de clic
     * (Interaction) qui le couvre, pour le casser d'un coup (ou d'un clic droit). Seule l'equipe de la quete le voit :
     * chaque equipe a ses pots.
     */
    private Entity pot(Location at, Run r) {
        List<Player> team = members(r.team);
        boolean zelda = com.kiokouwhite.crossfight.util.Sounds.has("model.zelda_pot");
        ItemDisplay root = at.getWorld().spawn(at.clone(), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setItemStack(zelda ? zelda("zelda_pot") : new ItemStack(Material.DECORATED_POT));
            if (zelda) d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setViewRange(1f);
            d.setTransformation(new Transformation(new Vector3f(0f, 0.5f, 0f), new Quaternionf(), new Vector3f(1f, 1f, 1f), new Quaternionf()));
        });
        root.addPassenger(at.getWorld().spawn(at.clone(), org.bukkit.entity.Interaction.class, i -> {
            i.setPersistent(false);
            i.setVisibleByDefault(false);
            i.setInteractionWidth(0.95f);
            i.setInteractionHeight(1.0f);
            i.getPersistentDataContainer().set(mark, PersistentDataType.STRING, "pot/" + r.team + "/" + r.place);
        }));
        for (Player m : team) { m.showEntity(plugin, root); for (Entity x : root.getPassengers()) m.showEntity(plugin, x); }
        return root;
    }

    /** Un coup sur un pot du marche : il se brise, et l'on voit s'il cachait un rubis. */
    private boolean smash(Player p, Entity hit) {
        String tag = hit instanceof org.bukkit.entity.Interaction ? hit.getPersistentDataContainer().get(mark, PersistentDataType.STRING) : null;
        if (tag == null || !tag.startsWith("pot/")) return false;
        String[] t = tag.split("/", 3);
        Map<String, Run> m = runs.get(t[1]);
        Run r = m == null ? null : m.get(t[2]);
        if (r == null || r.finished || !members(r.team).contains(p)) return true;
        Location at = null;
        for (Map.Entry<Location, Entity> e : r.spots.entrySet()) if (e.getValue() != null && e.getValue().getPassengers().contains(hit)) { at = e.getKey(); break; }
        if (at == null) return true;
        Quest q = QUESTS.get(r.place);
        retirer(r.spots.remove(at));
        World w = at.getWorld();
        Location mid = at.clone().add(0, 0.5, 0);
        w.spawnParticle(Particle.BLOCK, mid, 30, 0.25, 0.3, 0.25, Material.TERRACOTTA.createBlockData());
        w.playSound(mid, Sound.BLOCK_DECORATED_POT_SHATTER, 1f, 1f);
        if (r.full.remove(at)) {
            // Un rubis : il jaillit du pot, flotte un instant au-dessus puis disparait. Avec le pack, celui de Zelda,
            // qui tourne sur lui-meme ; sans, une emeraude toujours de face.
            boolean zelda = com.kiokouwhite.crossfight.util.Sounds.has("model.zelda_rubis");
            ItemDisplay ruby = w.spawn(mid, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setItemStack(zelda ? zelda("zelda_rubis") : new ItemStack(Material.EMERALD));
                if (zelda) d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                else d.setBillboard(Display.Billboard.VERTICAL);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setGlowing(true);
                d.setGlowColorOverride(org.bukkit.Color.LIME);
                d.setInterpolationDuration(16);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf()));
            });
            if (zelda) {
                // Monte en 16 ticks en ralentissant, en tournant d'un tour toutes les 24 ticks, par pas de 4 ticks.
                Bukkit.getScheduler().runTaskTimer(plugin, task -> {
                    if (!ruby.isValid()) { task.cancel(); return; }
                    int age = ruby.getTicksLived() + 4;
                    if (age > 40) { ruby.remove(); task.cancel(); return; }
                    double up = Math.min(1.0, age / 16.0);
                    float rise = (float) (1.2 * (1 - (1 - up) * (1 - up)));
                    float size = (float) (0.7 + 0.2 * up);
                    ruby.setInterpolationDelay(0);
                    ruby.setInterpolationDuration(4);
                    ruby.setTransformation(new Transformation(new Vector3f(0f, rise, 0f), new Quaternionf().rotationY((float) Math.toRadians(age * 15.0)),
                            new Vector3f(size, size, size), new Quaternionf()));
                }, 2L, 4L);
            } else {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    ruby.setInterpolationDelay(0);
                    ruby.setTransformation(new Transformation(new Vector3f(0f, 1.2f, 0f), new Quaternionf(), new Vector3f(0.9f, 0.9f, 0.9f), new Quaternionf()));
                }, 2L);
                Bukkit.getScheduler().runTaskLater(plugin, ruby::remove, 40L);
            }
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.8f);
            r.done++;
            tell(r, q);
            if (r.done >= q.count() || r.full.isEmpty()) finish(r, q);
        } else {
            Msg.actionBar(p, "<gray>Ce pot était vide.");
        }
        return true;
    }

    @EventHandler
    public void onPotHit(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        if (smash(e.getPlayer(), e.getAttacked())) e.setCancelled(true);
    }

    @EventHandler
    public void onPotClick(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        if (e.getRightClicked() instanceof org.bukkit.entity.Interaction && e.getRightClicked().getPersistentDataContainer().has(mark, PersistentDataType.STRING)) {
            e.setCancelled(true);
            if (e.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) smash(e.getPlayer(), e.getRightClicked());
        }
    }

    private Entity itemSeul(Location at, Material icon) {
        return at.getWorld().spawn(at.clone().add(0, 0.6, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(new ItemStack(icon));
            d.setBillboard(Display.Billboard.VERTICAL);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setGlowing(true);
            d.setGlowColorOverride(org.bukkit.Color.YELLOW);
            d.setViewRange(8f);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.1f, 1.1f, 1.1f), new Quaternionf()));
        });
    }

    private Structures.Placed placed(World w, String place) {
        for (Structures.Placed p : plugin.structures().finished(w)) if (p.name().equals(place)) return p;
        return null;
    }

    // ------------------------------------------------------------------ le deroulement

    private int beat;

    private void tick() {
        // une epreuve fermee (resolue ou non) : son pilier reparait
        hiddenPillars.entrySet().removeIf(e -> {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && puzzles.isOpen(p)) return false;
            if (p != null) for (Entity x : e.getValue()) if (x.isValid()) p.showEntity(plugin, x);
            solving.remove(e.getKey());
            return true;
        });
        beat++;
        for (Map<String, Run> m : runs.values()) for (Run r : new ArrayList<>(m.values())) {
            if (r.finished) continue;
            Quest q = QUESTS.get(r.place);
            List<Player> team = members(r.team);
            switch (q.kind()) {
                case COLLECT, CARRY, CLIMB -> {
                    Player carrier = r.carrier == null ? null : Bukkit.getPlayer(r.carrier);
                    if (r.carrier != null && (carrier == null || carrier.isDead() || carrier.getGameMode() == GameMode.SPECTATOR
                            || !carrier.getWorld().equals(r.home.getWorld()) || !members(r.team).contains(carrier))) {
                        // Le porteur est tombe, parti (deconnecte, dans un autre monde) ou n'est plus de l'equipe : la
                        // piece retourne ou elle etait.
                        r.spots.put(r.carriedFrom, null);
                        r.carrier = null;
                        if (carrier != null && !carrier.isDead()) Msg.actionBar(carrier, "<red>La pièce du vaisseau est retombée là où tu l'as trouvée.");
                        carrier = null;
                    }
                    if (carrier != null) {
                        carrier.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 1, true, false, true));
                        if (beat % 4 == 0) Msg.actionBar(carrier, "<gold>Tu portes une pièce du vaisseau : rapporte-la à " + q.giver() + ".");
                        if (carrier.getLocation().distanceSquared(r.home) < 16) deliver(r, q, carrier);
                        // Les autres pieces restent montrees (a un equipier reconnecte, la ou le bois s'est recharge) ; on
                        // n'en ramasse simplement pas d'autre.
                        if (!r.finished) show(r, q);
                        continue;
                    }
                    show(r, q);
                    for (Location at : new ArrayList<>(r.spots.keySet())) {
                        for (Player p : team) {
                            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || !p.getWorld().equals(at.getWorld()) || p.getLocation().distanceSquared(at) > (q.kind() == Kind.CLIMB ? 2.6 : 4)) continue;   // un drapeau : il faut le toucher (le premier est a cote d'Anna)
                            // La montee : les drapeaux se passent dans l'ordre de leur numero.
                            if (q.kind() == Kind.CLIMB && !at.equals(r.spots.keySet().iterator().next())) {
                                if (beat % 4 == 0) Msg.actionBar(p, "<yellow>Passe d'abord par le drapeau n° " + (r.order.indexOf(r.spots.keySet().iterator().next()) + 1) + ".");
                                continue;
                            }
                            Entity e = r.spots.remove(at);
                            if (e != null) retirer(e);
                            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.2f);
                            if (q.kind() == Kind.CARRY) { r.carrier = p.getUniqueId(); r.carriedFrom = at; }
                            else { r.done++; tell(r, q); if (r.done >= q.count() || r.spots.isEmpty()) finish(r, q); }
                            break;
                        }
                        if (r.finished || r.carrier != null) break;
                    }
                }
                case KILL -> {
                    r.things.removeIf(e -> !e.isValid());
                    int now = q.count() - r.things.size();
                    if (now != r.done) { r.done = now; tell(r, q); }
                    if (r.things.isEmpty() && !"firelink".equals(r.place)) finish(r, q);
                    else if (r.things.isEmpty()) bonfire(r, q, team);
                }
                case TITAN -> {
                    // Le Titan vit tick par tick (bosses()) ; ici, on ne fait que le remettre s'il a disparu (monde decharge).
                    if (r.boss != null && !r.boss.giant.isValid()) {
                        boolean near = false;
                        for (Player p : team) if (p.getWorld().equals(r.home.getWorld()) && p.getLocation().distanceSquared(r.home) < 60 * 60) { near = true; break; }
                        if (near) {
                            int left = r.boss.hitsLeft();
                            r.boss.remove();
                            r.things.clear();
                            r.boss = new TitanBoss(titan(r.home.clone().add(8, 0.2, 0), r));
                            r.things.add(r.boss.giant);
                            for (int k = TitanBoss.HITS; k > left; k--) r.boss.spare();
                        }
                    }
                }
                case PUZZLE -> {
                    // Les piliers ne sont pas sauvegardes avec le monde : si le lieu s'est decharge (plus personne autour),
                    // ils ont disparu. On les redresse, chacun dans son etat, des qu'un membre de l'equipe revient.
                    if (beat % 4 != 0) break;
                    showPillars(r, team);
                    for (int i = 0; i < r.pillars.size(); i++) {
                        Location at = r.pillars.get(i);
                        if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4) || standing(r, at, r.lit.contains(i))) continue;
                        boolean near = false;
                        for (Player p : team) if (p.getWorld().equals(at.getWorld()) && p.getLocation().distanceSquared(at) < 48 * 48) { near = true; break; }
                        if (!near) continue;
                        topple(r, at);
                        raise(r, i);
                    }
                }
                case POTS -> show(r, q);
                case FISH -> shore(r, team);
                case REACH -> {
                    show(r, q);
                    if (beat % 8 == 0) r.target.getWorld().spawnParticle(Particle.END_ROD, r.target.clone().add(0, 1, 0), 6, 0.3, 1.2, 0.3, 0.01);
                    for (Player p : team) if (!p.isDead() && p.getGameMode() != GameMode.SPECTATOR && p.getWorld().equals(r.target.getWorld()) && p.getLocation().distanceSquared(r.target) < 16) { finish(r, q); break; }
                }
            }
        }
    }

    /**
     * Le bord de l'etang brille pour l'equipe qui a la quete de peche : des etincelles le long de la berge, visibles
     * d'elle seule. L'etang est l'eau la plus proche d'Anna (a 48 blocs au plus), suivie de proche en proche.
     */
    private void shore(Run r, List<Player> team) {
        World w = r.home.getWorld();
        if (r.shore == null) {
            boolean near = false;
            for (Player p : team) if (p.getWorld().equals(w) && p.getLocation().distanceSquared(r.home) < 48 * 48) { near = true; break; }
            if (!near) return;
            r.shore = new ArrayList<>();
            // L'eau a ciel ouvert la plus proche d'Anna.
            org.bukkit.block.Block start = null;
            int hx = r.home.getBlockX(), hy = r.home.getBlockY(), hz = r.home.getBlockZ();
            double best = Double.MAX_VALUE;
            for (int dx = -48; dx <= 48; dx++) for (int dz = -48; dz <= 48; dz++) {
                if (dx * dx + dz * dz >= best || !w.isChunkLoaded((hx + dx) >> 4, (hz + dz) >> 4)) continue;
                for (int dy = 6; dy >= -12; dy--) {
                    org.bukkit.block.Block b = w.getBlockAt(hx + dx, hy + dy, hz + dz);
                    if (b.getType() == Material.WATER && b.getRelative(0, 1, 0).getType().isAir()) { start = b; best = dx * dx + dz * dz; break; }
                }
            }
            if (start == null) return;
            // De proche en proche, a la surface : tout l'etang, et son bord.
            java.util.ArrayDeque<org.bukkit.block.Block> todo = new java.util.ArrayDeque<>(List.of(start));
            java.util.Set<Long> seen = new java.util.HashSet<>(List.of(((long) start.getX() << 32) ^ (start.getZ() & 0xffffffffL)));
            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            while (!todo.isEmpty() && seen.size() < 6000) {
                org.bukkit.block.Block b = todo.poll();
                boolean edge = false;
                for (int[] d : sides) {
                    int x = b.getX() + d[0], z = b.getZ() + d[1];
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    org.bukkit.block.Block n = w.getBlockAt(x, b.getY(), z);
                    if (n.getType() != Material.WATER) { edge = true; continue; }
                    if (n.getRelative(0, 1, 0).getType().isAir() && seen.add(((long) x << 32) ^ (z & 0xffffffffL))) todo.add(n);
                }
                if (edge) r.shore.add(b.getLocation().add(0.5, 1.15, 0.5));
            }
        }
        if (beat % 2 != 0 || r.shore.isEmpty()) return;
        var random = java.util.concurrent.ThreadLocalRandom.current();
        for (Player p : team) {
            if (!p.getWorld().equals(w)) continue;
            for (Location at : r.shore) if (random.nextInt(3) == 0 && p.getLocation().distanceSquared(at) < 64 * 64)
                p.spawnParticle(Particle.END_ROD, at.getX() + random.nextDouble(-0.4, 0.4), at.getY(), at.getZ() + random.nextDouble(-0.4, 0.4), 1, 0, 0, 0, 0.005);
        }
    }

    /** Les objets d'une quete ne sont montres que pres d'un joueur : ailleurs, le monde n'est pas charge et ils disparaitraient. */
    private void show(Run r, Quest q) {
        if (beat % 4 != 0) return;
        for (Map.Entry<Location, Entity> e : r.spots.entrySet()) {
            Location at = e.getKey();
            boolean near = false;
            if (at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) for (Player p : at.getWorld().getPlayers()) if (p.getLocation().distanceSquared(at) < 96 * 96) { near = true; break; }
            // La montee : seul le prochain drapeau est plante ; le suivant n'apparait qu'une fois celui-ci passe.
            if (q.kind() == Kind.CLIMB && !at.equals(r.spots.keySet().iterator().next())) near = false;
            Entity shown = e.getValue();
            if (shown != null && (!near || !shown.isValid())) { retirer(shown); e.setValue(null); shown = null; }
            if (near && shown == null) e.setValue(q.kind() == Kind.CLIMB ? flag(at, r.order.indexOf(at) + 1, r.home) : q.kind() == Kind.POTS ? pot(at, r) : item(r, at, q.icon()));
            // Ce qui n'est montre qu'a l'equipe (les pots, les objets) : un equipier qui s'est reconnecte ne le voit plus.
            else if (shown != null && !shown.isVisibleByDefault()) for (Player m : members(r.team)) {
                if (m.canSee(shown) || puzzles.isOpen(m)) continue;
                m.showEntity(plugin, shown);
                for (Entity x : shown.getPassengers()) m.showEntity(plugin, x);
            }
            if (q.kind() == Kind.POTS) continue;          // les pots se cherchent a l'oeil : pas de tintement
            // Un tintement, toutes les deux secondes, pour qui est a portee d'oreille (32 blocs). Le son est joue tout
            // pres du joueur, dans la direction de l'objet : on l'entend fort, et l'on sait d'ou il vient ; plus on est
            // pres, plus il est fort.
            if (near && beat % 8 == 0) for (Player p : members(r.team)) {
                if (!p.getWorld().equals(at.getWorld())) continue;
                double far = p.getLocation().distance(at);
                if (far > 32) continue;
                Location from = far < 2 ? at : p.getEyeLocation().add(at.toVector().subtract(p.getEyeLocation().toVector()).normalize().multiply(2));
                float loud = (float) Math.max(0.45, 1.0 - far / 40.0);
                p.playSound(from, Sound.BLOCK_AMETHYST_BLOCK_CHIME, org.bukkit.SoundCategory.MASTER, loud, 1.4f);
                p.playSound(from, Sound.BLOCK_NOTE_BLOCK_BELL, org.bukkit.SoundCategory.MASTER, loud, 1.6f);
            }
        }
    }

    private void clear(Run r) {
        if (r.boss != null) { r.boss.remove(); r.boss = null; }
        r.things.forEach(Entity::remove);
        r.things.clear();
        for (Entity e : r.spots.values()) if (e != null) retirer(e);
        r.spots.clear();
    }

    private void deliver(Run r, Quest q, Player p) {
        r.carrier = null;
        r.done++;
        p.removePotionEffect(PotionEffectType.SLOWNESS);
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.6f, 1.4f);
        tell(r, q);
        if (r.done >= q.count() || r.spots.isEmpty()) finish(r, q);
    }

    private void tell(Run r, Quest q) {
        for (Player m : members(r.team)) Msg.actionBar(m, "<gold>" + q.title() + " <white>" + r.done + " / " + q.count());
    }

    /**
     * Le Sanctuaire de Lige-Feu : les cinq eclats reunis, il reste a allumer le feu de camp, pose eteint pres d'Anna.
     * Un membre de l'equipe qui s'en approche l'allume, et la quete est faite.
     */
    private void bonfire(Run r, Quest q, java.util.Collection<Player> team) {
        if (r.target == null) {
            // Le feu de camp du lieu, devant lequel Anna se tient : c'est lui qu'on rallume. Sinon, on en pose un pres d'elle.
            Location at = campfire(r.home, 5);
            for (int dx = 2; dx <= 4 && at == null; dx++) for (int[] d : new int[][]{{dx, 0}, {-dx, 0}, {0, dx}, {0, -dx}}) {
                org.bukkit.block.Block b = r.home.getBlock().getRelative(d[0], 0, d[1]);
                for (int dy = 1; dy >= -1 && at == null; dy--) {
                    org.bukkit.block.Block c = b.getRelative(0, dy, 0);
                    if (c.getType().isAir() && c.getRelative(0, -1, 0).getType().isSolid()) at = c.getLocation();
                }
                if (at != null) break;
            }
            if (at == null) at = r.home.getBlock().getLocation();
            org.bukkit.block.data.type.Campfire fire = (org.bukkit.block.data.type.Campfire) Material.CAMPFIRE.createBlockData();
            if (at.getBlock().getBlockData() instanceof org.bukkit.block.data.type.Campfire own) fire = own;
            fire.setLit(false);
            at.getBlock().setBlockData(fire, false);
            r.target = at.clone().add(0.5, 0, 0.5);
            for (Player m : team) Msg.send(m, "<yellow>" + q.giver() + " <gray>: <white>Les cinq éclats sont là ! Va allumer le feu de camp, juste à côté de moi.");
            r.wait = beat + 12;                                   // trois secondes : le temps de voir le feu eteint
            return;
        }
        if (beat % 8 == 0) r.target.getWorld().spawnParticle(Particle.END_ROD, r.target.clone().add(0, 0.8, 0), 5, 0.3, 0.5, 0.3, 0.01);
        for (Player m : team) {
            if (beat < r.wait || !m.getWorld().equals(r.target.getWorld()) || m.getLocation().distanceSquared(r.target) > 2.5 * 2.5) continue;
            if (r.target.getBlock().getBlockData() instanceof org.bukkit.block.data.type.Campfire fire) { fire.setLit(true); r.target.getBlock().setBlockData(fire, false); }
            r.target.getWorld().playSound(r.target, Sound.ITEM_FIRECHARGE_USE, 1f, 0.8f);
            r.target.getWorld().spawnParticle(Particle.FLAME, r.target.clone().add(0, 0.6, 0), 30, 0.3, 0.4, 0.3, 0.03);
            r.target = null;
            finish(r, q);
            return;
        }
    }

    /** Le feu de camp le plus proche de ce point, a moins de `radius` blocs, ou null. */
    private static Location campfire(Location around, int radius) {
        Location best = null;
        for (int dx = -radius; dx <= radius; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -radius; dz <= radius; dz++) {
            org.bukkit.block.Block b = around.getBlock().getRelative(dx, dy, dz);
            if (b.getType() != Material.CAMPFIRE) continue;
            if (best == null || b.getLocation().distanceSquared(around) < best.distanceSquared(around)) best = b.getLocation();
        }
        return best;
    }

    private static boolean standable(org.bukkit.block.Block b) {
        return b.isPassable() && !b.isLiquid() && b.getRelative(0, 1, 0).isPassable() && b.getRelative(0, -1, 0).getType().isSolid();
    }

    /**
     * Le bloc qui porte, dans cette colonne, au plus pres de la hauteur {@code feet} (celle des pieds d'Anna) : un bloc dur
     * sous deux blocs libres, quatre blocs plus haut ou plus bas au plus. Null s'il n'y en a pas.
     */
    private static org.bukkit.block.Block groundNear(World w, int x, int feet, int z) {
        for (int d = 0; d <= 4; d++) for (int s : d == 0 ? new int[]{0} : new int[]{d, -d}) {
            org.bukkit.block.Block b = w.getBlockAt(x, feet - 1 + s, z);
            if (b.isPassable() || b.isLiquid()) continue;
            org.bukkit.block.Block up = b.getRelative(0, 1, 0), up2 = b.getRelative(0, 2, 0);
            if (up.isPassable() && !up.isLiquid() && up2.isPassable() && !up2.isLiquid()) return b;
        }
        return null;
    }

    /**
     * Les endroits du lieu ou l'on peut aller a pied depuis le personnage, de 12 a 40 blocs de lui : on part de ses pieds
     * et l'on avance de case en case, en montant ou en descendant d'un bloc au plus (jamais dans une cavite fermee).
     */
    private static List<Location> reachable(Location home) {
        List<Location> out = new ArrayList<>();
        org.bukkit.block.Block start = home.getBlock();
        for (int up = 0; up < 3 && !standable(start); up++) start = start.getRelative(0, 1, 0);
        if (!standable(start)) return out;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<org.bukkit.block.Block> queue = new java.util.ArrayDeque<>();
        queue.add(start);
        seen.add(start.getBlockKey());
        while (!queue.isEmpty() && seen.size() < 60000) {
            org.bukkit.block.Block b = queue.poll();
            double d = b.getLocation().distanceSquared(start.getLocation());
            if (d > 40 * 40) continue;
            if (d >= 12 * 12) out.add(b.getLocation().add(0.5, 0.1, 0.5));
            for (int[] s : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int dy = 1; dy >= -1; dy--) {
                org.bukkit.block.Block n = b.getRelative(s[0], dy, s[1]);
                if (!standable(n) || !seen.add(n.getBlockKey())) continue;
                queue.add(n);
                break;
            }
        }
        return out;
    }

    /** Eparpille les carcasses dans le lieu, loin les unes des autres quand c'est possible. Sans endroit ou aller, elles restent pres du personnage. */
    private void scatter(List<Entity> husks, Location home) {
        List<Location> spots = reachable(home);
        java.util.Collections.shuffle(spots);
        List<Location> taken = new ArrayList<>();
        for (Entity h : husks) {
            Location best = null;
            for (int gap = 20; gap >= 0 && best == null; gap -= 5) for (Location c : spots) {
                boolean free = true;
                for (Location o : taken) if (o.distanceSquared(c) < gap * gap) { free = false; break; }
                if (free) { best = c; break; }
            }
            if (best == null) continue;
            taken.add(best);
            h.teleport(best);
        }
    }

    /** Les creatures a abattre des quetes en cours dans ce monde (les carcasses), par leur uuid : pour leur contour rouge. */
    public List<String> prey(World w) {
        List<String> out = new ArrayList<>();
        for (Map<String, Run> byPlace : runs.values()) for (Run r : byPlace.values()) {
            if (r.finished) continue;
            for (Entity e : r.things) if (e instanceof Husk && e.isValid() && e.getWorld().equals(w)) out.add(e.getUniqueId().toString());
        }
        return out;
    }

    private void finish(Run r, Quest q) {
        r.finished = true;
        if ("firelink".equals(r.place) && r.home != null) {
            // Le feu de camp du Sanctuaire brule de nouveau, meme quand la quete est terminee par commande.
            Location fire = campfire(r.home, 5);
            if (fire != null && fire.getBlock().getBlockData() instanceof org.bukkit.block.data.type.Campfire c && !c.isLit()) { c.setLit(true); fire.getBlock().setBlockData(c, false); }
        }
        clear(r);
        if (q.kind() == Kind.FISH) for (Player m : members(r.team)) { takeRod(m); Catch c = catches.remove(m.getUniqueId()); if (c != null) drop(m, c); }
        // Le lieu est-il complet ? Alors l'equipe doit d'abord choisir qui en perd le privilege.
        int cap = cap(r.place);
        r.pending = true;                                  // le temps de compter : holders() ne compte pas une equipe en attente
        r.pending = cap > 0 && holders(r.place).size() >= cap;
        for (Player m : members(r.team)) {
            m.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<green><bold>Quête terminée"), Msg.mm("<white>" + q.title())));
            m.playSound(m.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        if (r.pending) {
            for (Player m : members(r.team)) {
                Msg.send(m, "<gold>" + placeName(r.place) + " <yellow>est complet : choisis " + (solo(r.place) ? "le joueur" : "l'équipe") + " qui perd son privilège. <gray>(reparle à " + q.giver() + " si tu fermes le menu)");
                openEject(m, r);
            }
            return;
        }
        grant(r, q, null);
    }

    // ------------------------------------------------------------------ les places d'un lieu

    /** Combien d'equipes peuvent garder le privilege d'un meme lieu (0 : autant qu'on veut). */
    private int cap(String place) { return plugin.structures().seats(place); }

    /** Vrai si les places de ce lieu se comptent en joueurs (un Echo), et non en equipes (un Ancrage). */
    private boolean solo(String place) { return plugin.structures().echo(place); }

    /** Les equipes qui ont le privilege de ce lieu. */
    private List<String> holders(String place) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, Run>> e : runs.entrySet()) { Run r = e.getValue().get(place); if (r != null && r.finished && !r.pending) out.add(e.getKey()); }
        return out;
    }

    /** Le nom d'une equipe, pour les annonces : "Equipe 3" en couleur, ou le nom du joueur seul. */
    private String teamName(String team) {
        if (team.startsWith("e")) {
            try { Team t = plugin.teams().get(Integer.parseInt(team.substring(1))); if (t != null) return t.coloredName(); } catch (NumberFormatException ignored) { }
        }
        try { String name = Bukkit.getOfflinePlayer(UUID.fromString(team)).getName(); if (name != null) return "<white>" + name; } catch (IllegalArgumentException ignored) { }
        return "<white>une équipe";
    }

    private String placeName(String place) {
        String title = plugin.structures().title(place);
        return title == null || title.isBlank() ? place : title;
    }

    /** Ce qu'on dit des places d'un lieu : "1 place libre sur 2", "complet (2 équipes)". */
    private String seats(String place) {
        int cap = cap(place), taken = holders(place).size();
        boolean solo = solo(place);
        if (cap == 0) return "<gray>" + taken + (solo ? (taken > 1 ? " joueurs ont" : " joueur a") : (taken > 1 ? " équipes ont" : " équipe a")) + " ce privilège";
        int left = Math.max(0, cap - taken);
        return left == 0 ? "<red>complet <gray>(" + cap + (solo ? (cap > 1 ? " joueurs)" : " joueur)") : (cap > 1 ? " équipes)" : " équipe)")) : "<green>" + left + (left > 1 ? " places libres" : " place libre") + " <gray>sur " + cap;
    }

    /** Une equipe se lance dans la quete d'un lieu : on lui dit ce qu'il reste de places ; s'il est complet, ceux qui le tiennent sont prevenus. */
    private void contest(Run r, Quest q) {
        int cap = cap(r.place);
        if (cap == 0) return;
        List<String> held = holders(r.place);
        for (Player m : members(r.team)) Msg.send(m, "<gold>" + placeName(r.place) + " <gray>: " + seats(r.place) + "<gray>.");
        if (held.size() < cap) return;
        for (Player m : members(r.team)) {
            Msg.send(m, "<red>Ce lieu est complet. <yellow>" + (solo(r.place) ? "Les joueurs qui le tiennent sont avertis de ta quête : si tu la termines, tu choisiras lequel perd son privilège." : "Les équipes qui le tiennent sont averties de ta quête : si tu la termines, tu choisiras laquelle perd son privilège.") + "");
            m.playSound(m.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.7f);
        }
        for (String team : held) for (Player m : members(team)) {
            m.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<red><bold>Privilège menacé"), Msg.mm("<white>" + placeName(r.place))));
            Msg.send(m, teamName(r.team) + " <red>tente la quête de <gold>" + placeName(r.place) + "<red> : " + (solo(r.place) ? "s'il la termine, tu peux perdre ton privilège" : "si elle la termine, ton équipe peut perdre son privilège") + ". Défends-le !");
            m.playSound(m.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.7f);
        }
    }

    /** L'equipe gagne le privilege du lieu (apres avoir ecarte `ejected`, s'il etait complet), et tout le monde l'apprend. */
    private void grant(Run r, Quest q, String ejected) {
        r.pending = false;
        String use = plugin.places().label(r.place);
        // La ville du chateau d'Hyrule : si la Triforce est la cette partie, Anna le dit a qui finit sa quete.
        String rumour = "hyrule".equals(r.place) ? plugin.triforce().word() : null;
        for (Player m : members(r.team)) {
            Msg.send(m, "<yellow>" + q.giver() + " <gray>: <white>" + q.thanks());
            if (rumour != null) { Msg.send(m, "<yellow>" + q.giver() + " <gray>: <gold>" + rumour); m.playSound(m.getLocation(), Sound.BLOCK_BELL_RESONATE, 0.7f, 1.3f); }
            Msg.send(m, use == null ? "<green>Quête terminée : <white>" + q.title() + "<green>." : "<green>Quête terminée : <white>" + q.title() + "<green>. <gold>" + use + " <green>est débloqué pour " + (solo(r.place) ? "toi" : "ton équipe") + " jusqu'à la fin de la partie.");
            // Les elytres (Laputa) : Anna les donne tout de suite.
            if ("elytres".equals(plugin.places().useOf(r.place)) && !plugin.places().hasWings(m) && plugin.places().wingsAllowed(m)) plugin.places().giveWings(m, r.place, null);
        }
        // L'annonce a tous les autres.
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (members(r.team).contains(other)) continue;
            Msg.send(other, teamName(r.team) + " <yellow>a terminé la quête de <gold>" + placeName(r.place) + (use == null ? "" : " <gray>(" + use + ")")
                    + (ejected == null ? "" : " <yellow>et en a écarté " + teamName(ejected)) + "<yellow>. " + seats(r.place) + "<gray>.");
            other.playSound(other.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
        }
        if (cap(r.place) > 0 && holders(r.place).size() >= cap(r.place)) for (Player m : members(r.team))
            Msg.send(m, "<gray>Ce lieu est maintenant complet : " + (solo(r.place) ? "un joueur qui terminera sa quête pourra t'écarter" : "une équipe qui terminera sa quête pourra écarter la tienne") + ". Tu seras averti si quelqu'un s'y lance.");
    }

    /** Le menu qui demande quelle equipe perd son privilege : une tete par equipe qui tient le lieu. */
    private final class Eject implements org.bukkit.inventory.InventoryHolder {
        final org.bukkit.inventory.Inventory inv;
        final Run run;
        final List<String> teams = new ArrayList<>();

        Eject(Run run, Player p) {
            this.run = run;
            inv = Bukkit.createInventory(this, 54, Places.dressed(p, '\uE005', solo(run.place) ? "Quel joueur perd son privilège ?" : "Quelle équipe perd son privilège ?"));
            for (String team : holders(run.place)) {
                if (teams.size() >= 7) break;
                ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                org.bukkit.inventory.meta.SkullMeta meta = (org.bukkit.inventory.meta.SkullMeta) head.getItemMeta();
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                UUID first = null;
                if (team.startsWith("e")) {
                    try {
                        Team t = plugin.teams().get(Integer.parseInt(team.substring(1)));
                        if (t != null) for (UUID id : t.members()) {
                            if (first == null) first = id;
                            String n = Bukkit.getOfflinePlayer(id).getName();
                            lore.add(Msg.mm("<gray>" + (n == null ? "?" : n)).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                        }
                    } catch (NumberFormatException ignored) { }
                } else {
                    try { first = UUID.fromString(team); } catch (IllegalArgumentException ignored) { }
                }
                if (first != null) meta.setOwningPlayer(Bukkit.getOfflinePlayer(first));
                meta.displayName(Msg.mm(teamName(team)).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                lore.add(Msg.mm(solo(run.place) ? "<red>Clic : il perd le privilège de ce lieu" : "<red>Clic : elle perd le privilège de ce lieu").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                meta.lore(lore);
                head.setItemMeta(meta);
                inv.setItem(19 + teams.size(), head);
                teams.add(team);
            }
        }

        @Override public org.bukkit.inventory.Inventory getInventory() { return inv; }
    }

    private void closeEject(String team) {
        for (Player m : members(team)) if (m.getOpenInventory().getTopInventory().getHolder() instanceof Eject) m.closeInventory();
    }

    private void openEject(Player p, Run r) {
        // Entre-temps, une place a pu se liberer : alors il n'y a plus personne a ecarter.
        if (cap(r.place) == 0 || holders(r.place).size() < cap(r.place)) { closeEject(r.team); grant(r, QUESTS.get(r.place), null); return; }
        p.openInventory(new Eject(r, p).inv);
    }

    @EventHandler
    public void onEject(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Eject menu)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != menu.inv || e.getSlot() < 19 || e.getSlot() - 19 >= menu.teams.size() || !(e.getWhoClicked() instanceof Player p)) return;
        Run r = menu.run;
        if (!r.pending) { p.closeInventory(); return; }                    // un equipier a deja choisi
        String out = menu.teams.get(e.getSlot() - 19);
        Map<String, Run> theirs = runs.get(out);
        Run lost = theirs == null ? null : theirs.get(r.place);
        boolean ejected = lost != null && lost.finished && !lost.pending;
        if (ejected) {
            // L'equipe ecartee repart de zero : elle peut refaire la quete pour reprendre sa place.
            clear(lost);
            theirs.remove(r.place);
            String use = plugin.places().label(r.place);
            for (Player m : members(out)) {
                m.closeInventory();                                         // le menu d'Anna, s'il etait ouvert
                m.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<red><bold>Privilège perdu"), Msg.mm("<white>" + placeName(r.place))));
                Msg.send(m, teamName(r.team) + " <red>a terminé la quête de <gold>" + placeName(r.place) + " <red>et " + (solo(r.place) ? "t'a écarté" : "a écarté ton équipe") + (use == null ? "" : " : <gold>" + use + " <red>ne t'est plus ouvert") + ". <yellow>Refais la quête pour reprendre ta place.");
                m.playSound(m.getLocation(), Sound.ENTITY_WITHER_HURT, 0.8f, 0.8f);
            }
        }
        closeEject(r.team);
        grant(r, QUESTS.get(r.place), ejected ? out : null);
    }

    // ------------------------------------------------------------------ les monstres des quetes

    // ------------------------------------------------------------------ la peche (Garreg Mach)

    /**
     * Une prise en cours. Quatre temps : la ligne est a l'eau (WAIT) ; ca mord, il faut ferrer vite (BITE) ; le jeu des
     * cercles, manche apres manche (RING), avec une courte pause entre deux (PAUSE). On ne rate jamais un poisson : mal
     * jouer le fatigue seulement moins vite.
     */
    private static final class Catch {
        static final int WAIT = 0, BITE = 1, RING = 2, PAUSE = 3;
        final String place;
        Location water;
        org.bukkit.entity.FishHook hook;
        int air;
        int state = WAIT, timer, stamina, max, combo;
        String fish;
        net.kyori.adventure.bossbar.BossBar bar;
        Catch(String place) { this.place = place; }
    }

    private static final String[] FISHES = {"une carpe", "une truite", "un gardon", "une perche", "un brochet", "une anguille", "un silure"};
    /** Le cercle se resserre en vingt-huit images, une par tick ; son rayon a l'image i : 62 - 2 i. */
    private static final int FRAMES = 28;
    /** Le rayon exterieur de chaque zone de la cible (tools/build_peche.py a les memes). */
    private static final int GOOD = 40, GREAT = 27, PERFECT = 16;

    private boolean isRod(ItemStack it) {
        return it != null && it.getType() == Material.FISHING_ROD && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(rod, PersistentDataType.BYTE);
    }

    private void giveRod(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (isRod(it)) return;
        ItemStack it = new ItemStack(Material.FISHING_ROD);
        var meta = it.getItemMeta();
        meta.displayName(Msg.mm("<aqua>Canne d'Anna").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.lore(List.of(Msg.mm("<gray>Clic droit en visant l'eau : lancer la ligne.").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false),
                Msg.mm("<gray>Quand ça mord, clic droit ; puis arrête le cercle au cœur de la cible.").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)));
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(rod, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        p.getInventory().addItem(it).values().forEach(x -> p.getWorld().dropItem(p.getLocation(), x));
    }

    private void takeRod(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (isRod(it)) p.getInventory().remove(it);
    }

    private static boolean packed(Player p) {
        return com.kiokouwhite.crossfight.util.Sounds.has("font.peche") && com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(p);
    }

    private static void title(Player p, net.kyori.adventure.text.Component text, int ticks) {
        p.showTitle(net.kyori.adventure.title.Title.title(text, net.kyori.adventure.text.Component.empty(),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(ticks * 50L), java.time.Duration.ofMillis(100))));
    }

    /** La prise s'arrete (poisson pris, joueur parti...) : sa barre disparait. */
    private void drop(Player p, Catch c) {
        if (p != null && c.bar != null) p.hideBossBar(c.bar);
        if (p != null) p.clearTitle();
        if (c.hook != null && c.hook.isValid()) c.hook.remove();
    }

    /**
     * La canne d'Anna lance une vraie ligne : le bouchon part, tombe a l'eau et y reste. Mais ce n'est pas la peche du jeu :
     * rien ne mord tout seul, et tant qu'une prise est en cours, le clic droit qui remonterait la ligne sert a ferrer ou
     * a arreter le cercle.
     */
    @EventHandler
    public void onCast(org.bukkit.event.player.PlayerFishEvent e) {
        Player p = e.getPlayer();
        if (!isRod(p.getInventory().getItemInMainHand()) && !isRod(p.getInventory().getItemInOffHand())) return;
        Catch c = catches.get(p.getUniqueId());
        if (e.getState() == org.bukkit.event.player.PlayerFishEvent.State.FISHING) {
            // Lancer.
            Structures.Placed here = plugin.structures().at(p.getLocation());
            Run r = here == null ? null : run(p, here.name());
            if (r == null || r.finished || QUESTS.get(r.place).kind() != Kind.FISH) { e.setCancelled(true); Msg.actionBar(p, "<gray>Cette canne ne sert que pour la quête d'Anna, au monastère."); return; }
            if (c != null) { catches.remove(p.getUniqueId()); c.hook = null; drop(p, c); }
            var random = java.util.concurrent.ThreadLocalRandom.current();
            c = new Catch(r.place);
            c.hook = e.getHook();
            c.hook.setMaxWaitTime(2_000_000);
            c.hook.setMinWaitTime(1_000_000);
            c.water = c.hook.getLocation();
            c.timer = 30 + random.nextInt(50);
            c.max = c.stamina = 8 + random.nextInt(5);
            c.fish = FISHES[random.nextInt(FISHES.length)];
            catches.put(p.getUniqueId(), c);
            return;
        }
        if (c == null) return;                       // une ligne sans prise (reste d'avant) : elle se remonte normalement
        if (e.getState() == org.bukkit.event.player.PlayerFishEvent.State.BITE || e.getState() == org.bukkit.event.player.PlayerFishEvent.State.LURED) { e.setCancelled(true); return; }
        if (c.state == Catch.WAIT) {
            // Rien n'a encore mordu : le joueur remonte sa ligne, pour la relancer ailleurs.
            catches.remove(p.getUniqueId());
            c.hook = null;
            drop(p, c);
            return;
        }
        e.setCancelled(true);                        // la ligne reste a l'eau : ce clic est un coup du jeu
        Run r = run(p, c.place);
        if (r == null || r.finished) return;
        switch (c.state) {
            case Catch.BITE -> {
                // Ferre : le combat commence. Un ferrage eclair (moins d'une demi-seconde) entame deja le poisson.
                boolean quick = c.timer > 30;
                c.bar = net.kyori.adventure.bossbar.BossBar.bossBar(Msg.mm("<aqua>" + java.lang.Character.toUpperCase(c.fish.charAt(c.fish.indexOf(' ') + 1)) + c.fish.substring(c.fish.indexOf(' ') + 2) + " <gray>- sa résistance"),
                        1f, net.kyori.adventure.bossbar.BossBar.Color.BLUE, net.kyori.adventure.bossbar.BossBar.Overlay.NOTCHED_10);
                p.showBossBar(c.bar);
                p.playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1f, 1.2f);
                if (quick) hit(p, r, c, 2, "<aqua><bold>FERRAGE ÉCLAIR !", 1.6f);
                else { c.state = Catch.PAUSE; c.timer = 10; title(p, Msg.mm("<aqua>Ferré !"), 10); }
            }
            case Catch.RING -> {
                // Arreter le cercle : plus il est pres du centre, plus le poisson fatigue.
                int radius = 62 - 2 * Math.min(FRAMES - 1, c.timer);
                if (radius <= PERFECT) { c.combo++; hit(p, r, c, 4 + Math.min(2, c.combo / 2), "<gold><bold>PARFAIT !", 1.9f); }
                else if (radius <= GREAT) { c.combo = 0; hit(p, r, c, 3, "<yellow><bold>TRÈS BIEN !", 1.5f); }
                else if (radius <= GOOD) { c.combo = 0; hit(p, r, c, 2, "<green><bold>BIEN", 1.2f); }
                else { c.combo = 0; hit(p, r, c, 1, "<gray>Trop tôt…", 0.7f); }
            }
            default -> { }
        }
    }

    /** Un coup porte au poisson : sa barre baisse, la note s'affiche, et le poisson est pris quand elle est vide. */
    private void hit(Player p, Run r, Catch c, int strength, String note, float pitch) {
        c.stamina -= strength;
        if (c.bar != null) c.bar.progress(Math.max(0f, c.stamina / (float) c.max));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, pitch);
        c.water.getWorld().spawnParticle(Particle.SPLASH, c.water, 10 + strength * 6, 0.3, 0.1, 0.3, 0.1);
        if (c.stamina > 0) {
            title(p, Msg.mm(note), 12);
            c.state = Catch.PAUSE;
            c.timer = 14;
            return;
        }
        catches.remove(p.getUniqueId());
        drop(p, c);
        r.done++;
        Quest q = QUESTS.get(r.place);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 0.7f, 1.4f);
        title(p, Msg.mm(note), 14);
        Msg.send(p, "<aqua>Tu as pris " + c.fish + " ! <gray>(" + r.done + " / " + q.count() + ")");
        tell(r, q);
        if (r.done >= q.count()) finish(r, q);
    }

    /** A chaque tick : l'attente de la touche, la touche, le cercle qui se resserre. */
    private void fish() {
        var random = java.util.concurrent.ThreadLocalRandom.current();
        for (var e : new ArrayList<>(catches.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            Catch c = e.getValue();
            if (p == null || p.isDead() || c.hook == null || !c.hook.isValid()) { drop(p, c); catches.remove(e.getKey()); continue; }
            c.water = c.hook.getLocation();
            Run r = run(p, c.place);
            if (r == null || r.finished) { drop(p, c); catches.remove(e.getKey()); continue; }
            switch (c.state) {
                case Catch.WAIT -> {
                    if (c.hook.getState() != org.bukkit.entity.FishHook.HookState.BOBBING) {
                        // Le bouchon vole encore, ou il est tombe ailleurs que dans l'eau.
                        if (++c.air > 60 || c.hook.isOnGround()) { Msg.actionBar(p, "<red>Lance ta ligne dans l'eau de l'étang."); drop(p, c); catches.remove(e.getKey()); }
                        break;
                    }
                    if (--c.timer > 0) { if (c.timer % 20 == 0) Msg.actionBar(p, "<gray>La ligne est à l'eau…"); break; }
                    c.hook.setVelocity(new org.bukkit.util.Vector(0, -0.25, 0));
                    c.state = Catch.BITE;
                    c.timer = 40;
                    p.playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_SPLASH, 1f, 1f);
                    c.water.getWorld().spawnParticle(Particle.SPLASH, c.water, 25, 0.3, 0.1, 0.3, 0.1);
                    title(p, Msg.mm("<yellow><bold>ÇA MORD !"), 40);
                    Msg.actionBar(p, "<yellow>Clic droit, vite !");
                }
                case Catch.BITE -> {
                    if (--c.timer > 0) break;
                    // Pas ferre a temps : il lache l'appat, et reviendra.
                    c.state = Catch.WAIT;
                    c.timer = 20 + random.nextInt(40);
                    p.clearTitle();
                    Msg.actionBar(p, "<gray>Il a lâché l'appât… il va revenir.");
                }
                case Catch.PAUSE -> { if (--c.timer <= 0) { c.state = Catch.RING; c.timer = 0; } }
                case Catch.RING -> {
                    int frame = c.timer;
                    if (frame >= FRAMES) { c.combo = 0; hit(p, r, c, 1, "<gray>Trop tard…", 0.7f); break; }
                    int radius = 62 - 2 * frame;
                    if (packed(p)) {
                        // Avec le pack : la cible et le cercle qui se resserre, au milieu de l'ecran (tools/build_peche.py).
                        title(p, net.kyori.adventure.text.Component.text(String.valueOf((char) (0xE200 + frame))).font(net.kyori.adventure.key.Key.key(com.kiokouwhite.crossfight.util.Sounds.NS, "peche"))
                                .color(net.kyori.adventure.text.format.NamedTextColor.WHITE), 5);
                        if (c.timer == 0) Msg.actionBar(p, "<white>Clic droit quand le cercle est au centre de la cible.");
                    } else {
                        String zone = radius <= PERFECT ? "<gold><bold>PARFAIT" : radius <= GREAT ? "<yellow>TRÈS BIEN" : radius <= GOOD ? "<green>BIEN" : "<gray>attends…";
                        Msg.actionBar(p, "<white>❯" + " ".repeat(radius / 5) + "◉" + " ".repeat(radius / 5) + "❮  " + zone);
                    }
                    c.timer++;
                }
                default -> { }
            }
        }
    }

    /** Pour les essais (/cf tablette) : une tablette a trois blocs et demi devant le joueur, sans quete. */
    public void tryTablet(Player p) { tryPuzzle(p, "tablette", null); }

    /** Le casse-briques d'Arcadia : il se dresse devant Anna ; chaque pomme rattrapee compte pour l'equipe, la quinzieme finit la quete. */
    private void breakout(Player p, Run r, Quest q, Location npc) {
        if (puzzles.isOpen(p)) return;
        Msg.send(p, "<yellow>" + q.giver() + " <gray>: <white>" + q.says());
        puzzles.openBreakout(p, npc != null ? npc : r.home, () -> r.done, q.count(), () -> {
            if (r.finished) return;
            r.done++;
            tell(r, q);
            if (r.done >= q.count()) {
                for (Player m : members(r.team)) puzzles.close(m);
                finish(r, q);
            }
        });
    }

    /**
     * Pour les essais (/cf enigme <nom> [lieu]) : une enigme a trois blocs et demi devant le joueur, sans quete, habillee
     * comme les enigmes de ce lieu ({@code place} null : le tableau ordinaire).
     */
    public void tryPuzzle(Player p, String kind, String place) {
        if (kind.equals("tir")) {
            Vector ahead = p.getLocation().getDirection().setY(0);
            if (ahead.lengthSquared() < 0.01) ahead = new Vector(0, 0, 1);
            puzzles.openShooter(p, p.getLocation().add(ahead.normalize().multiply(4.2)), () -> plugin.placeEvents().mood("experience"));
            return;
        }
        if (kind.equals("briques")) {
            Vector ahead = p.getLocation().getDirection().setY(0);
            if (ahead.lengthSquared() < 0.01) ahead = new Vector(0, 0, 1);
            int[] got = {0};
            puzzles.openBreakout(p, p.getLocation().add(ahead.normalize().multiply(4.2)), () -> got[0], 15, () -> { if (++got[0] >= 15) { puzzles.close(p); Msg.send(p, "<green>Quinze pommes : épreuve réussie."); } });
            return;
        }
        Vector look = p.getLocation().getDirection().setY(0);
        if (look.lengthSquared() < 0.01) look = new Vector(0, 0, 1);
        puzzles.open(p, kind, p.getLocation().add(look.normalize().multiply(4.2)), place, who -> Msg.send(who, "<green>Énigme résolue."));
    }

    /** Les piliers d'essai de /cf test enigme : pour chaque testeur, le lieu de l'habillage et, par enigme, son pilier. */
    private final Map<UUID, String> testPlace = new HashMap<>();
    private final Map<UUID, Map<String, List<Entity>>> testPillars = new HashMap<>();

    /** Vrai si ce joueur a ses piliers d'essai dresses. */
    public boolean hasTestPillars(Player p) { return testPillars.containsKey(p.getUniqueId()); }

    /**
     * /cf test enigme [lieu] : un pilier par enigme de la reserve, en cercle autour du joueur (lui seul les voit). Un clic
     * ouvre l'enigme, habillee comme dans le lieu ; resolue, le pilier se rallume et reste cliquable.
     */
    public void raiseTestPillars(Player p, String place) {
        clearTestPillars(p);
        Location home = p.getLocation();
        World w = home.getWorld();
        int n = Puzzles.KINDS.size();
        double radius = 9, yaw = Math.toRadians(home.getYaw());
        Map<String, List<Entity>> mine = new java.util.LinkedHashMap<>();
        testPillars.put(p.getUniqueId(), mine);
        if (place != null) testPlace.put(p.getUniqueId(), place);
        for (int i = 0; i < n; i++) {
            double a = yaw + 2 * Math.PI * i / n;
            int dx = (int) Math.round(-Math.sin(a) * radius), dz = (int) Math.round(Math.cos(a) * radius);
            org.bukkit.block.Block b = plugin.worldMap().standAt(w, home.getBlockX() + dx, home.getBlockZ() + dz);
            Location at = b == null || Math.abs(b.getY() + 1 - home.getBlockY()) > 4
                    ? new Location(w, home.getBlockX() + dx + 0.5, home.getBlockY(), home.getBlockZ() + dz + 0.5)
                    : new Location(w, b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5);
            String kind = Puzzles.KINDS.get(i);
            mine.put(kind, testPillar(p, at, kind, false));
        }
        Msg.send(p, "<white>" + n + " piliers autour de toi, un par énigme : <aqua>clic droit</aqua> pour l'ouvrir."
                + (place != null ? " <gray>Habillage : " + place + "." : "")
                + " <gray><white>/cf test enigme</white> à nouveau pour les retirer.");
    }

    /** Retire les piliers d'essai de ce joueur. */
    public void clearTestPillars(Player p) {
        testPlace.remove(p.getUniqueId());
        Map<String, List<Entity>> mine = testPillars.remove(p.getUniqueId());
        if (mine != null) for (List<Entity> l : mine.values()) for (Entity x : l) x.remove();
    }

    /** Un pilier d'essai : le bloc (eteint ou rallume), sa boite de clic et son etiquette, vus du seul testeur. */
    private List<Entity> testPillar(Player p, Location at, String kind, boolean on) {
        World w = at.getWorld();
        PuzzleTheme theme = PuzzleTheme.of(testPlace.get(p.getUniqueId()));
        Material block = on ? (theme != null ? theme.lit : Material.SEA_LANTERN) : (theme != null ? theme.pillar : Material.CRYING_OBSIDIAN);
        org.bukkit.Color glow = on ? (theme != null ? theme.litGlow : org.bukkit.Color.YELLOW) : (theme != null ? theme.glow : org.bukkit.Color.AQUA);
        List<Entity> made = new ArrayList<>();
        made.add(w.spawn(at, org.bukkit.entity.BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setBlock(block.createBlockData());
            d.setGlowing(true);
            d.setGlowColorOverride(glow);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(-0.35f, 0f, -0.35f), new Quaternionf(), new Vector3f(0.7f, 2.4f, 0.7f), new Quaternionf()));
        }));
        made.add(w.spawn(at, org.bukkit.entity.Interaction.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setInteractionWidth(1.1f);
            d.setInteractionHeight(2.5f);
            d.getPersistentDataContainer().set(pillar, PersistentDataType.STRING, "test/" + p.getUniqueId() + "/" + kind);
        }));
        made.add(w.spawn(at.clone().add(0, 2.8, 0), org.bukkit.entity.TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(0.4f);
            d.text(Msg.mm((on ? "<green>" : "<aqua>") + Puzzles.title(kind) + "\n<gray>" + kind + "\n<white>clic droit"));
        }));
        for (Entity x : made) p.showEntity(plugin, x);
        return made;
    }

    @EventHandler
    public void onTestQuit(org.bukkit.event.player.PlayerQuitEvent e) { clearTestPillars(e.getPlayer()); }

    /**
     * Le porteur d'une piece du vaisseau meurt, se deconnecte ou change de monde : la piece retombe tout de suite la ou
     * il l'a trouvee. (Le tick le voit aussi, mais trop tard pour une mort : le joueur reapparait aussitot, et une mort
     * prise en charge par une capacite ou par le mode test le laisse en survie.)
     */
    private void dropCarried(Player p, boolean tell) {
        for (Map<String, Run> m : runs.values()) for (Run r : m.values()) {
            if (r.finished || !p.getUniqueId().equals(r.carrier)) continue;
            r.spots.put(r.carriedFrom, null);
            r.carrier = null;
            if (tell) Msg.actionBar(p, "<red>La pièce du vaisseau est retombée là où tu l'as trouvée.");
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onCarrierDeath(org.bukkit.event.entity.PlayerDeathEvent e) { dropCarried(e.getPlayer(), true); }

    @EventHandler
    public void onCarrierQuit(org.bukkit.event.player.PlayerQuitEvent e) { dropCarried(e.getPlayer(), false); }

    @EventHandler
    public void onCarrierWorld(org.bukkit.event.player.PlayerChangedWorldEvent e) { dropCarried(e.getPlayer(), true); }

    /** Un clic sur un pilier d'essai : son enigme s'ouvre ; les piliers d'essai se cachent tant qu'elle est ouverte. */
    private void onTestPillar(Player p, Entity clicked, String tag) {
        String[] t = tag.split("/");
        Map<String, List<Entity>> mine = testPillars.get(p.getUniqueId());
        if (t.length < 3 || mine == null || !t[1].equals(p.getUniqueId().toString())) return;
        String kind = t[2];
        Location at = clicked.getLocation();
        List<Entity> gone = new ArrayList<>();
        for (List<Entity> l : mine.values()) for (Entity x : l) { p.hideEntity(plugin, x); gone.add(x); }
        hiddenPillars.put(p.getUniqueId(), gone);
        puzzles.open(p, kind, at, testPlace.get(p.getUniqueId()), who -> {
            Msg.send(who, "<green>Énigme résolue : " + Puzzles.title(kind) + ".");
            Map<String, List<Entity>> now = testPillars.get(who.getUniqueId());
            List<Entity> old = now == null ? null : now.get(kind);
            if (old == null) return;
            for (Entity x : old) x.remove();
            List<Entity> lit = testPillar(who, at, kind, true);
            // l'enigme est encore ouverte un instant : le pilier rallume reparait avec les autres a sa fermeture
            for (Entity x : lit) who.hideEntity(plugin, x);
            List<Entity> hidden = hiddenPillars.get(who.getUniqueId());
            if (hidden != null) hidden.addAll(lit);
            else for (Entity x : lit) who.showEntity(plugin, x);
            now.put(kind, lit);
            at.getWorld().playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.3f);
        });
    }

    /** L'enigme du pilier i : celle tiree (ou fixee) au lancement de la quete. */
    private static String riddle(Run r, int i) {
        return i < r.riddles.size() ? r.riddles.get(i) : Puzzles.KINDS.get(i % Puzzles.KINDS.size());
    }

    /**
     * Dresse le pilier i d'une quete d'enigmes, dans son etat : eteint, avec son enigme (le bloc, sa boite de clic et son
     * etiquette), ou rallume. Rien de tout ca n'est sauvegarde avec le monde : si le lieu se decharge, tick() le redresse
     * au retour. Seuls ceux qui menent la quete le voient : le joueur pour un Echo, son equipe pour un Ancrage.
     */
    private void raise(Run r, int i) {
        Location at = r.pillars.get(i);
        World w = at.getWorld();
        PuzzleTheme theme = PuzzleTheme.of(r.place);
        boolean on = r.lit.contains(i);
        Material block = on ? (theme != null ? theme.lit : Material.SEA_LANTERN) : (theme != null ? theme.pillar : Material.CRYING_OBSIDIAN);
        org.bukkit.Color glow = on ? (theme != null ? theme.litGlow : org.bukkit.Color.YELLOW) : (theme != null ? theme.glow : org.bukkit.Color.AQUA);
        // Seuls ceux qui menent la quete (le joueur pour un Echo, l'equipe pour un Ancrage) voient ses piliers : chacun a
        // les siens, aux memes endroits.
        org.bukkit.entity.BlockDisplay column = w.spawn(at, org.bukkit.entity.BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setVisibleByDefault(false);
            d.setBlock(block.createBlockData());
            d.setGlowing(true);
            d.setGlowColorOverride(glow);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(-0.35f, 0f, -0.35f), new Quaternionf(), new Vector3f(0.7f, 2.4f, 0.7f), new Quaternionf()));
        });
        List<Entity> made = new ArrayList<>(List.of(column));
        // rallume, il ne demande plus rien : il sort de ce qui reste a faire (r.things, que montre /cf quete montrer)
        if (on) r.spots.put(at, column);
        else {
            String tag = r.team + "/" + r.place + "/" + i;
            made.add(w.spawn(at, org.bukkit.entity.Interaction.class, d -> {
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.setInteractionWidth(1.1f);
                d.setInteractionHeight(2.5f);
                d.getPersistentDataContainer().set(pillar, PersistentDataType.STRING, tag);
            }));
            made.add(w.spawn(at.clone().add(0, 2.8, 0), org.bukkit.entity.TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(0.4f);
                d.text(Msg.mm("<aqua>" + Puzzles.title(riddle(r, i)) + "\n<white>clic droit"));
            }));
            r.things.addAll(made);
        }
        for (Player m : members(r.team)) for (Entity x : made) m.showEntity(plugin, x);
    }

    /** Remontre ses piliers a celui qui ne les voit plus (il s'est reconnecte), sauf pendant une de ses epreuves. */
    private void showPillars(Run r, List<Player> team) {
        for (Player m : team) {
            if (puzzles.isOpen(m)) continue;
            for (Entity x : r.things) if (x.isValid() && !m.canSee(x)) m.showEntity(plugin, x);
            for (Entity x : r.spots.values()) if (x != null && x.isValid() && !m.canSee(x)) m.showEntity(plugin, x);
        }
    }

    /** Retire ce qui se dresse a l'endroit d'un pilier (eteint ou rallume). */
    private void topple(Run r, Location at) {
        for (Entity x : new ArrayList<>(r.things)) if (x.getLocation().getBlockX() == at.getBlockX() && x.getLocation().getBlockZ() == at.getBlockZ()) { r.things.remove(x); x.remove(); }
        Entity old = r.spots.remove(at);
        if (old != null) old.remove();
    }

    /** Vrai si le pilier dresse la est tout entier dans le monde (ses entites n'ont pas disparu avec le lieu). */
    private boolean standing(Run r, Location at, boolean on) {
        if (on) { Entity e = r.spots.get(at); return e != null && e.isValid(); }
        int alive = 0;
        for (Entity x : r.things) if (x.getLocation().getBlockX() == at.getBlockX() && x.getLocation().getBlockZ() == at.getBlockZ()) {
            if (!x.isValid()) return false;
            alive++;
        }
        return alive > 0;
    }

    /** Un clic sur un pilier : son enigme se dresse devant lui, pour celui (ou l'equipe) a qui il appartient. */
    @EventHandler
    public void onPillar(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        String tag = e.getRightClicked().getPersistentDataContainer().get(pillar, PersistentDataType.STRING);
        if (tag == null) return;
        e.setCancelled(true);
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (puzzles.isOpen(p)) return; // son casse-tete est ouvert : le clic est pour lui
        if (tag.startsWith("test/")) { onTestPillar(p, e.getRightClicked(), tag); return; }
        String[] t = tag.split("/");
        Run r = run(p, t[1]);
        if (r == null || r.finished || !r.team.equals(t[0])) { Msg.actionBar(p, "<gray>Ce pilier attend une autre équipe : parle à Anna pour avoir les tiens."); return; }
        // Les piliers d'un Ancrage sont a toute l'equipe : un equipier deja penche sur cette enigme la garde pour lui.
        for (Map.Entry<UUID, String> s : solving.entrySet()) {
            Player other = s.getKey().equals(p.getUniqueId()) || !s.getValue().equals(tag) ? null : Bukkit.getPlayer(s.getKey());
            if (other != null && puzzles.isOpen(other)) { Msg.actionBar(p, "<gray>" + other.getName() + " résout déjà l'énigme de ce pilier."); return; }
        }
        final Entity clicked = e.getRightClicked();
        // chaque pilier a son enigme, tiree (ou fixee) au lancement de la quete
        int index = t.length > 2 && t[2].matches("\\d+") ? Integer.parseInt(t[2]) : 0;
        String kind = riddle(r, index);
        java.util.function.BiConsumer<Location, java.util.function.Consumer<Player>> puzzle = (at, done) -> puzzles.open(p, kind, at, r.place, done);
        // tant que son epreuve est ouverte, le joueur ne voit plus ce pilier (ni sa lueur, ni son etiquette) : rien ne gene le tableau
        List<Entity> gone = new ArrayList<>();
        for (Entity x : r.things) if (x.getLocation().getBlockX() == clicked.getLocation().getBlockX() && x.getLocation().getBlockZ() == clicked.getLocation().getBlockZ()) { p.hideEntity(plugin, x); gone.add(x); }
        hiddenPillars.put(p.getUniqueId(), gone);
        solving.put(p.getUniqueId(), tag);
        puzzle.accept(clicked.getLocation(), who -> {
            solving.remove(who.getUniqueId());
            if (r.finished || r.lit.contains(index)) return;
            // Le pilier se rallume : il n'a plus rien a demander.
            Location at = clicked.getLocation();
            r.lit.add(index);
            if (index < r.pillars.size()) {
                topple(r, r.pillars.get(index));
                raise(r, index);
            }
            r.done++;
            at.getWorld().playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.3f);
            tell(r, QUESTS.get(r.place));
            if (r.done >= QUESTS.get(r.place).count()) finish(r, QUESTS.get(r.place));
        });
    }

    /** Le corps du Titan : un mannequin a l'image d'un joueur, au skin "titan_quete" (skins.txt), six fois et demie plus grand. */
    private LivingEntity titan(Location at, Run r) {
        return at.getWorld().spawn(at, org.bukkit.entity.Mannequin.class, v -> {
            v.setPersistent(false);
            v.setImmovable(true);
            v.setSilent(true);
            v.setGlowing(true);
            v.setCollidable(false);
            var skin = com.kiokouwhite.crossfight.util.Skins.profile("titan_quete");
            if (skin != null) v.setProfile(skin);
            var scale = v.getAttribute(Attribute.SCALE);
            if (scale == null) { v.registerAttribute(Attribute.SCALE); scale = v.getAttribute(Attribute.SCALE); }
            if (scale != null) scale.setBaseValue(6.5);
            v.customName(Msg.mm("<red>Titan"));
            v.setCustomNameVisible(true);
            v.setDescription(net.kyori.adventure.text.Component.empty());
            v.getPersistentDataContainer().set(mark, PersistentDataType.STRING, r.team + "/" + r.place);
        });
    }

    /** Chaque tick : la vie des Titans (leurs attaques, leur barre). */
    private void bosses() {
        for (Map<String, Run> m : runs.values()) for (Run r : m.values())
            if (r.boss != null && !r.finished && r.boss.giant.isValid()) r.boss.tick(members(r.team));
    }

    /** Le Titan ne prend pas de degats : chaque coup d'un joueur de l'equipe qui a la quete compte pour un, et le centieme le tue. */
    @EventHandler(ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof org.bukkit.entity.Mannequin g) || !g.getPersistentDataContainer().has(mark, PersistentDataType.STRING)) return;
        e.setCancelled(true);
        Entity by = e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : e.getDamager();
        if (!(by instanceof Player p)) return;
        String[] owner = g.getPersistentDataContainer().get(mark, PersistentDataType.STRING).split("/", 2);
        Map<String, Run> m = runs.get(owner[0]);
        Run r = m == null || owner.length < 2 ? null : m.get(owner[1]);
        if (r == null || r.boss == null || r.finished) return;
        if (!members(r.team).contains(p)) { Msg.actionBar(p, "<red>Ce Titan est la quête d'une autre équipe."); return; }
        boolean dead = r.boss.hit(p);
        r.done = TitanBoss.HITS - r.boss.hitsLeft();
        if (dead) finish(r, QUESTS.get(r.place));
    }

    /** Aucun autre degat ne l'atteint (chute, feu, explosion...). */
    @EventHandler(ignoreCancelled = true)
    public void onTitanHurt(org.bukkit.event.entity.EntityDamageEvent e) {
        if (e instanceof EntityDamageByEntityEvent) return;
        if (e.getEntity() instanceof org.bukkit.entity.Mannequin g && g.getPersistentDataContainer().has(mark, PersistentDataType.STRING)) e.setCancelled(true);
    }

    /** Les monstres d'une quete ne laissent rien. */
    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        LivingEntity l = e.getEntity();
        if (!l.getPersistentDataContainer().has(mark, PersistentDataType.STRING)) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    // ------------------------------------------------------------------ les essais (/cf quete)

    /**
     * Montre a ce joueur ce qu'il reste a trouver dans la quete d'un lieu : les coordonnees dans le chat, et une colonne
     * de lumiere sur chaque objet pendant une minute. Rend le nombre d'objets, ou -1 si la quete n'est pas en cours.
     */
    public int reveal(Player p, String place) {
        Run r = run(p, place);
        if (r == null || r.finished) return -1;
        List<Location> at = new ArrayList<>();
        if (QUESTS.get(r.place).kind() == Kind.PUZZLE) {
            // les piliers encore eteints (chacun est fait de trois entites, et les rallumes sont dans spots)
            for (int i = 0; i < r.pillars.size(); i++) if (!r.lit.contains(i)) at.add(r.pillars.get(i));
        } else {
            at.addAll(r.spots.keySet());
            for (Entity e : r.things) if (e.isValid()) at.add(e.getLocation());
        }
        for (Location l : at) Msg.raw(p, "<gray>- <white>" + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ() + " <gray>(a " + (int) l.distance(p.getLocation()) + " blocs) <click:run_command:'/tp " + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ() + "'><yellow>[y aller]</click>");
        new org.bukkit.scheduler.BukkitRunnable() {
            int n = 0;
            @Override public void run() {
                if (n++ >= 120 || !p.isOnline()) { cancel(); return; }
                for (Location l : at) for (int y = 0; y < 40; y += 2) p.spawnParticle(Particle.END_ROD, l.clone().add(0, y, 0), 1, 0, 0, 0, 0, null, true);
            }
        }.runTaskTimer(plugin, 0L, 10L);
        return at.size();
    }

    /** Termine d'office la quete d'un lieu pour l'equipe de ce joueur. */
    public boolean force(Player p, String place) {
        Quest q = QUESTS.get(place);
        if (q == null) return false;
        Run r = run(p, place);
        if (r == null) { r = new Run(keyOf(p, place), place); r.home = p.getLocation(); runs.computeIfAbsent(r.team, k -> new HashMap<>()).put(place, r); }
        if (!r.finished) finish(r, q);
        return true;
    }

    /** Oublie la quete d'un lieu (ou toutes, si place est null) pour l'equipe de ce joueur. */
    public void forget(Player p, String place) {
        // Les quetes de son equipe (Ancrages) et les siennes (Echos).
        for (String key : new java.util.LinkedHashSet<>(List.of(teamOf(p), p.getUniqueId().toString()))) forget(p, place, runs.get(key));
    }

    private void forget(Player p, String place, Map<String, Run> m) {
        if (m == null) return;
        for (Run r : new ArrayList<>(m.values())) if (place == null || r.place.equals(place)) { clear(r); m.remove(r.place); if (QUESTS.get(r.place).kind() == Kind.FISH) { takeRod(p); Catch c = catches.remove(p.getUniqueId()); if (c != null) drop(p, c); } }
    }

    /** Ou en est ce joueur, lieu par lieu. */
    public String state(Player p, String place) {
        Run r = run(p, place);
        return r == null ? "<gray>pas commencée" : r.finished && r.pending ? "<red>terminée, une équipe à écarter" : r.finished ? "<green>terminée" : "<yellow>en cours (" + r.done + " / " + QUESTS.get(place).count() + ")";
    }

    /** Une partie commence, ou la map change : tout repart de zero. */
    public void reset() {
        plugin.rhythm().reset();
        puzzles.reset();
        for (Map<String, Run> m : runs.values()) for (Run r : m.values()) clear(r);
        runs.clear();
        for (var e : catches.entrySet()) drop(Bukkit.getPlayer(e.getKey()), e.getValue());
        catches.clear();
        for (Player p : Bukkit.getOnlinePlayers()) takeRod(p);
    }
}
