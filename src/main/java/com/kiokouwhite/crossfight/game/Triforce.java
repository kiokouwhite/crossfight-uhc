package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * La Triforce, un evenement aleatoire. Au debut de chaque partie, il a "triforce" % de chances (10) d'arriver : le
 * Temple du Temps se dresse alors a l'est de la ville du chateau d'Hyrule, et la Triforce repose dans sa derniere
 * salle. Les autres parties, le temple n'est pas la : il ne reste que son terre-plein.
 *
 * Personne n'est prevenu au debut. C'est Anna qui le dit, a l'equipe qui finit la quete de la ville (Quests.grant).
 * Des qu'un joueur touche la Triforce, elle se brise en trois : la Force, la Sagesse et le Courage partent chacune dans
 * un lieu different de la map, ce qui est annonce a tous avec le nom des lieux. Chaque fragment flotte dans son lieu ;
 * le premier joueur qui s'en approche le prend, et en a le bienfait tant qu'il le porte :
 *   la Force    Force I, et un niveau d'arme de plus ;
 *   la Sagesse  temps de chargement reduits de 25 %, et les ennemis a moins de 30 blocs brillent ;
 *   le Courage  2 coeurs de vie maximale de plus, et une fois par partie il survit a un coup mortel, avec 3 coeurs.
 * Le bienfait est au porteur seul. S'il meurt, le fragment tombe la ou il est mort : il y flotte, a qui le prendra.
 *
 * Le temple fait partie du lieu "hyrule" : il est copie avec lui. A chaque debut de partie, on le recopie depuis le
 * monde d'origine du lieu (l'evenement a lieu) ou on le vide (il n'a pas lieu), quelques milliers de blocs par tick.
 */
public final class Triforce implements org.bukkit.event.Listener {

    private static final String PLACE = "hyrule";
    /** Le temple, dans le monde d'origine du lieu : sa boite au-dessus du terre-plein, et ou flotte la Triforce. */
    private static final int X1 = 3424, Y1 = 59, Z1 = 870, X2 = 3514, Y2 = 127, Z2 = 922;
    private static final double[] RELIC = {3491.0, 67.0, 896.5};
    private static final int PER_TICK = 12000;
    private static final NamespacedKey KEY = new NamespacedKey("crossfight", "triforce");

    private final CrossfightPlugin plugin;
    private boolean active;
    private String holder;
    private TextDisplay relic;

    /** Un fragment : son nom, sa couleur, ou il flotte, dans quel lieu, son affichage (quand un joueur est pres), qui l'a pris. */
    private static final class Piece {
        final String name, colour, the, of; String place; Location at; TextDisplay display; String holder; java.util.UUID owner;
        Piece(String[] kind, String place, Location at) { this.name = kind[0]; this.colour = kind[1]; this.the = kind[2]; this.of = kind[3]; this.place = place; this.at = at; }
    }
    /** Les trois fragments : leur nom, leur couleur, « la » ou « le », « de la » ou « du ». */
    private static final String[][] PIECES = {{"Force", "<red>", "la", "de la"}, {"Sagesse", "<aqua>", "la", "de la"}, {"Courage", "<green>", "le", "du"}};
    private final java.util.List<Piece> pieces = new java.util.ArrayList<>();
    /** Ce que donne chaque fragment, dit sur l'objet. */
    private static final java.util.Map<String, String> BOONS = java.util.Map.of(
            "Force", "Force I, et un niveau d'arme de plus.",
            "Sagesse", "Temps de chargement réduits de 25 %, les ennemis à 30 blocs brillent.",
            "Courage", "2 cœurs de plus ; une fois par partie, tu survis à un coup mortel.");
    private static final NamespacedKey HEARTS = new NamespacedKey("crossfight", "triforce_courage");
    /** Les joueurs que le Courage a deja sauves dans cette partie. */
    private final java.util.Set<java.util.UUID> saved = new java.util.HashSet<>();

    private Piece held(Player p, String name) {
        for (Piece piece : pieces) if (piece.name.equals(name) && p.getUniqueId().equals(piece.owner)) return piece;
        return null;
    }

    /** Le niveau d'arme que donne la Triforce de la Force a son porteur (WeaponLevels). */
    public int weaponBonus(Player p) { return active && held(p, "Force") != null ? 1 : 0; }

    /** Le bienfait de chaque fragment, pour son porteur ; il s'en va des que le fragment n'est plus a lui. */
    private void boons() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            var cf = plugin.players().get(p);
            boolean force = held(p, "Force") != null, wisdom = held(p, "Sagesse") != null, courage = held(p, "Courage") != null;
            var boost = com.kiokouwhite.crossfight.util.Boosts.get(p, "triforce_force");
            if (force && boost == null) com.kiokouwhite.crossfight.util.Boosts.set(p, "triforce_force", new com.kiokouwhite.crossfight.util.Boosts.Boost(1, 0, 0, 0));
            else if (!force && boost != null) com.kiokouwhite.crossfight.util.Boosts.remove(p, "triforce_force");
            if (cf != null) cf.setBoonCooldown(wisdom ? 0.75 : 1.0);
            if (wisdom && !p.isDead()) for (org.bukkit.entity.LivingEntity e : com.kiokouwhite.crossfight.util.Effects.enemiesWithin(p, 30))
                com.kiokouwhite.crossfight.util.Effects.give(e, org.bukkit.potion.PotionEffectType.GLOWING, 0, 30);
            var health = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            if (health != null) {
                boolean has = health.getModifier(HEARTS) != null;
                if (courage && !has) health.addTransientModifier(new org.bukkit.attribute.AttributeModifier(HEARTS, 4.0, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
                else if (!courage && has) health.removeModifier(HEARTS);
            }
        }
    }

    /** Le Courage : une fois par partie, son porteur survit a un coup mortel, avec 3 coeurs. */
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethal(org.bukkit.event.entity.EntityDamageEvent e) {
        if (!active || !(e.getEntity() instanceof Player p) || held(p, "Courage") == null || saved.contains(p.getUniqueId())) return;
        if (e.getFinalDamage() < p.getHealth()) return;
        saved.add(p.getUniqueId());
        e.setCancelled(true);
        p.setHealth(Math.min(6.0, p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue()));
        p.setFireTicks(0);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 80, 0.5, 0.8, 0.5, 0.4);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 1f, 1.2f);
        Msg.send(p, "<green>La Triforce du Courage te garde en vie. <gray>Elle ne le fera plus de cette partie.");
    }

    /** Le porteur meurt : ses fragments tombent la ou il est mort, et y flottent. */
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.HIGH)
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
        Player p = e.getPlayer();
        e.getDrops().removeIf(it -> Items.tag(it, KEY) != null);
        for (Piece piece : pieces) {
            if (!p.getUniqueId().equals(piece.owner)) continue;
            piece.owner = null;
            piece.holder = null;
            piece.at = p.getLocation().add(0, 1.6, 0);
            Structures.Placed here = plugin.structures().at(p.getLocation());
            piece.place = here == null ? null : here.name();
            for (ItemStack it : p.getInventory().getContents()) if (it != null && piece.name.toLowerCase().equals(Items.tag(it, KEY))) p.getInventory().remove(it);
            for (Player o : Bukkit.getOnlinePlayers()) {
                Msg.send(o, "<gold><bold>" + p.getName() + "</bold> <yellow>est tombé : " + piece.colour + "la Triforce " + piece.of + " " + piece.name + " <yellow>flotte " + spot(piece) + ".");
                o.playSound(o.getLocation(), Sound.BLOCK_BELL_RESONATE, 0.8f, 0.8f);
            }
        }
        boons();
    }

    /** On ne jette pas un fragment : il ne quitte son porteur qu'a sa mort. */
    @org.bukkit.event.EventHandler
    public void onDrop(org.bukkit.event.player.PlayerDropItemEvent e) {
        if (Items.tag(e.getItemDrop().getItemStack(), KEY) != null) { e.setCancelled(true); Msg.actionBar(e.getPlayer(), "<red>Un fragment de la Triforce ne se jette pas."); }
    }

    /** Ou flotte un fragment, en mots : « à <lieu> », ou ses coordonnees hors de tout lieu. */
    private String spot(Piece piece) {
        return piece.place != null ? "<white>à " + plugin.structures().title(piece.place) : "<white>en " + piece.at.getBlockX() + ", " + piece.at.getBlockZ();
    }
    private BukkitRunnable work;

    public Triforce(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 10L);
    }

    public boolean active() { return active; }

    /** Un fragment de la Triforce : un objet qu'on garde sur soi (il ne donne encore rien). */
    public static ItemStack item(String name, String colour, String of) {
        ItemStack it = Items.of(Material.GOLD_NUGGET, colour + "<bold>Triforce " + of + " " + name, List.of("<gray>Un fragment de la relique des Déesses.", "<white>" + BOONS.get(name), "<dark_gray>Il tombe là où tu meurs."));
        Items.tag(it, KEY, name.toLowerCase());
        return it;
    }

    /** Une nouvelle partie : le tirage. Le temple est dresse ou retire selon lui. */
    public void roll() {
        set(ThreadLocalRandom.current().nextInt(100) < plugin.game().rules().value("triforce"));
    }

    /** Fait arriver l'evenement, ou l'arrete (le tirage, et /cf triforce). Faux si la ville n'est pas sur cette map. */
    public boolean set(boolean on) {
        active = on;
        holder = null;
        if (relic != null) { relic.remove(); relic = null; }
        for (Piece piece : pieces) if (piece.display != null) piece.display.remove();
        pieces.clear();
        saved.clear();
        boons();
        World w = plugin.game().world();
        Structures.Placed town = town(w);
        if (town == null) { active = false; return false; }
        temple(w, town, on);
        return true;
    }

    private Structures.Placed town(World w) {
        if (w == null) return null;
        for (Structures.Placed p : plugin.structures().placed(w)) if (p.name().equals(PLACE)) return p;
        return null;
    }

    /** Dresse le temple (une copie de celui du monde d'origine) ou le retire (de l'air), par tranches. */
    private void temple(World w, Structures.Placed town, boolean raise) {
        if (work != null) work.cancel();
        Structures.Sheet sheet = plugin.structures().sheet(PLACE);
        World from = raise && sheet != null ? plugin.structures().source(sheet) : null;
        if (raise && from == null) { plugin.getLogger().warning("Triforce : le monde d'origine de la ville n'est pas lisible, le temple reste comme il est."); return; }
        Location corner = plugin.structures().fromSource(w, town, X1, Y1, Z1);
        int ox = corner.getBlockX(), oy = corner.getBlockY(), oz = corner.getBlockZ();
        // Les chunks du temple restent charges le temps du travail, ici et dans le monde d'origine : sans cela, celui-ci,
        // ou il n'y a personne, les rechargerait a chaque tick.
        java.util.List<Runnable> release = new java.util.ArrayList<>();
        for (int cx = X1 >> 4; cx <= X2 >> 4; cx++) for (int cz = Z1 >> 4; cz <= Z2 >> 4; cz++) {
            int fx = cx, fz = cz;
            if (from != null && from.addPluginChunkTicket(fx, fz, plugin)) release.add(() -> from.removePluginChunkTicket(fx, fz, plugin));
        }
        for (int cx = ox >> 4; cx <= (ox + X2 - X1) >> 4; cx++) for (int cz = oz >> 4; cz <= (oz + Z2 - Z1) >> 4; cz++) {
            int tx = cx, tz = cz;
            if (w.addPluginChunkTicket(tx, tz, plugin)) release.add(() -> w.removePluginChunkTicket(tx, tz, plugin));
        }
        long began = System.currentTimeMillis();
        work = new BukkitRunnable() {
            int x = X1, y = Y1, z = Z1;
            @Override public synchronized void cancel() { release.forEach(Runnable::run); release.clear(); super.cancel(); }
            @Override public void run() {
                for (int n = 0; n < PER_TICK; n++) {
                    org.bukkit.block.Block to = w.getBlockAt(ox + x - X1, oy + y - Y1, oz + z - Z1);
                    if (raise) to.setBlockData(from.getBlockAt(x, y, z).getBlockData(), false);
                    else if (!to.getType().isAir()) to.setType(Material.AIR, false);
                    if (++x > X2) { x = X1; if (++z > Z2) { z = Z1; if (++y > Y2) {
                        cancel(); work = null;
                        plugin.getLogger().info("Triforce : le Temple du Temps est " + (raise ? "dresse" : "retire") + " (" + (System.currentTimeMillis() - began) + " ms).");
                        if (raise && active) show(w, town);
                        return;
                    } } }
                }
            }
        };
        work.runTaskTimer(plugin, 1L, 1L);
    }

    /** La Triforce, dans la derniere salle du temple : trois triangles d'or qui flottent. */
    private void show(World w, Structures.Placed town) {
        if (relic != null) relic.remove();
        Location at = plugin.structures().fromSource(w, town, RELIC[0], RELIC[1], RELIC[2]);
        relic = triangles(at, "<gold><bold>▲\n▲ ▲", 4f);
    }

    private static TextDisplay triangles(Location at, String mini, float scale) {
        return at.getWorld().spawn(at, TextDisplay.class, d -> {
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            d.setShadowed(false);
            d.text(Msg.mm(mini));
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(scale, scale, scale), new org.joml.Quaternionf()));
        });
    }

    /**
     * La Triforce est touchee : elle se brise. Ses trois fragments partent chacun dans un lieu different de la map (hors
     * de la ville, quand il y a assez d'autres lieux), a un endroit tire au sort.
     */
    private void shatter(Player p, Location from) {
        World w = from.getWorld();
        java.util.List<Structures.Placed> places = new java.util.ArrayList<>(plugin.structures().finished(w));
        if (places.size() > PIECES.length) places.removeIf(s -> s.name().equals(PLACE));
        java.util.Collections.shuffle(places);
        from.getWorld().playSound(from, Sound.BLOCK_GLASS_BREAK, 1f, 0.6f);
        from.getWorld().playSound(from, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f);
        from.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, from, 120, 0.8, 0.8, 0.8, 0.5);
        StringBuilder where = new StringBuilder();
        for (int i = 0; i < PIECES.length && !places.isEmpty(); i++) {
            Structures.Placed s = places.get(i % places.size());
            Location at = plugin.places().questSpot(w, s);
            if (at == null) {
                at = new Location(w, s.x() + s.sx() / 2.0, 0, s.z() + s.sz() / 2.0);
                at.setY(w.getHighestBlockYAt(at) + 1);
            }
            pieces.add(new Piece(PIECES[i], s.name(), at.clone().add(0, 1.6, 0)));
            where.append(i == 0 ? "" : i == PIECES.length - 1 ? " et " : ", ").append(PIECES[i][1]).append(PIECES[i][2]).append(" ").append(PIECES[i][0]).append(" <white>à ").append(plugin.structures().title(s.name()));
        }
        for (Player o : Bukkit.getOnlinePlayers()) {
            Msg.send(o, "<gold><bold>Evenement :</bold> <yellow>la Triforce. <white>" + p.getName() + " l'a touchée dans le Temple du Temps, et elle s'est brisée en trois : " + where + "<white>.");
            o.playSound(o.getLocation(), Sound.BLOCK_BELL_RESONATE, 0.8f, 1f);
        }
    }

    /** Ce qu'Anna ajoute a la fin de la quete de la ville, ou null. */
    public String word() {
        if (!active) return null;
        if (holder == null) return "Ah, et tends l'oreille… Le Temple du Temps s'est dressé à l'est de la ville, cette fois. On dit que la Triforce y repose, dans la dernière salle !";
        StringBuilder left = new StringBuilder();
        for (Piece piece : pieces) if (piece.holder == null) left.append(left.length() == 0 ? "" : ", ").append(piece.the).append(" ").append(piece.name).append(" ").append(spot(piece).replaceAll("<[a-z_]+>", ""));
        return "Le Temple du Temps s'est dressé à l'est de la ville, cette fois… mais " + holder + " a touché la Triforce, et elle s'est brisée en trois. "
                + (left.length() == 0 ? "Les trois fragments ont déjà été pris." : "Il reste " + left + ".");
    }

    /** Pour les essais : ou sont les fragments, et qui les a pris. */
    public java.util.List<String> where() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Piece piece : pieces) out.add(piece.colour + piece.name + " <gray>: " + (piece.place == null ? "hors des lieux" : plugin.structures().title(piece.place)) + " <white>" + piece.at.getBlockX() + " " + piece.at.getBlockY() + " " + piece.at.getBlockZ()
                + (piece.holder == null ? "" : " <gray>(pris par " + piece.holder + ")"));
        return out;
    }

    private boolean takes(Player p, Location at, double radius) {
        if (p.isDead() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || !p.getWorld().equals(at.getWorld()) || p.getLocation().distanceSquared(at) > radius * radius) return false;
        var cf = plugin.players().get(p);
        return cf != null && cf.isAlive();
    }

    private void tick() {
        if (!active) return;
        boons();
        // La Triforce entiere, dans le temple : le premier qui la touche la brise.
        if (relic != null && relic.isValid() && holder == null) {
            Location at = relic.getLocation();
            at.getWorld().spawnParticle(Particle.END_ROD, at, 4, 0.6, 0.6, 0.6, 0.01);
            for (Player p : at.getWorld().getPlayers()) {
                if (!takes(p, at, 3)) continue;
                holder = p.getName();
                relic.remove();
                relic = null;
                shatter(p, at);
                break;
            }
        }
        // Les fragments : chacun n'a son affichage que lorsqu'un joueur est pres (le lieu peut ne pas etre charge).
        for (Piece piece : pieces) {
            if (piece.holder != null) continue;
            boolean near = false;
            for (Player p : piece.at.getWorld().getPlayers()) if (p.getLocation().distanceSquared(piece.at) < 64 * 64) { near = true; break; }
            if (!near) { if (piece.display != null) { piece.display.remove(); piece.display = null; } continue; }
            if (piece.display == null || !piece.display.isValid()) { piece.display = triangles(piece.at, piece.colour + "<bold>▲", 4f); piece.display.setGlowing(true); }
            piece.at.getWorld().spawnParticle(Particle.END_ROD, piece.at, 3, 0.4, 0.4, 0.4, 0.01);
            for (Player p : piece.at.getWorld().getPlayers()) {
                if (!takes(p, piece.at, 2.5)) continue;
                piece.holder = p.getName();
                piece.owner = p.getUniqueId();
                piece.display.remove();
                piece.display = null;
                for (ItemStack rest : p.getInventory().addItem(item(piece.name, piece.colour, piece.of)).values()) p.getWorld().dropItem(p.getLocation(), rest);
                piece.at.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, piece.at, 60, 0.6, 0.6, 0.6, 0.3);
                for (Player o : Bukkit.getOnlinePlayers()) {
                    Msg.send(o, "<gold><bold>" + p.getName() + "</bold> <yellow>a pris " + piece.colour + "la Triforce " + piece.of + " " + piece.name + " <yellow>" + spot(piece) + "<yellow>.");
                    o.playSound(o.getLocation(), Sound.BLOCK_BELL_RESONATE, 0.8f, 1.2f);
                }
                Msg.send(p, piece.colour + "Triforce " + piece.of + " " + piece.name + " <gray>: <white>" + BOONS.get(piece.name));
                boons();
                break;
            }
        }
    }
}
