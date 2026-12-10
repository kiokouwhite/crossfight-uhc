package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.game.PikminRules.Kind;
import com.kiokouwhite.crossfight.game.PikminRules.Stage;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.team.Team;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.MannequinPlayer;
import com.kiokouwhite.crossfight.util.Msg;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Les Pikmin de Forest of Hope : on y grossit sa troupe avec la depouille de ses adversaires.
 *
 * La depouille : toute mort qui coute une vie en laisse une (une tete au nom du mort), dans son hologramme s'il lui
 * reste une vie, sinon la ou il tombe (listener/DeathListener.java). Elle ne sert qu'a ses adversaires : donnee a
 * l'Oignon du lieu (sa borne, game/Places.java ; ouvert a tous, sans quete), elle rend de 2 a 5 Pikmin, chacun rouge,
 * jaune ou bleu au hasard. Sans Oignon sur la map, pas de depouille.
 *
 * Le Pikmin : un objet (ils s'empilent par couleur). Un clic droit en lance un. Il s'accroche a l'ennemi qu'il touche
 * (un joueur d'une autre equipe, un mannequin d'entrainement) et le mord une fois par seconde, cinq secondes, puis se
 * detache. Les chiffres : game/PikminRules.java (le rouge mord deux fois plus fort ; le jaune est lance deux fois plus
 * loin et s'accroche a qui il frole ; le bleu mord deux fois moins fort, mais l'eau ne le detache pas). Les morsures
 * sont des degats de capacite (ils ignorent l'armure), sans recul ni invulnerabilite d'apres-coup (Effects.sting), et
 * la mort va a celui qui a lance. L'eau (y entrer, en verser a ses pieds) detache d'un coup les rouges et les jaunes.
 *
 * Detache (ou tombe a cote de sa cible), le Pikmin attend au sol : son maitre le reprend en passant dessus ; un
 * adversaire l'ecrase d'un coup. Il ne compte plus des que son maitre est elimine.
 *
 * Les stades : feuille, bourgeon, fleur ; chacun double la morsure. Les objets s'empilent par couleur et par stade,
 * ils n'ont donc pas chacun leur compte : ce que les Pikmin d'un joueur, d'une couleur et d'un stade infligent a des
 * joueurs s'ajoute dans une reserve commune, et chaque fois qu'elle atteint 10 coeurs (les feuilles) ou 20 coeurs (les
 * bourgeons), l'un d'eux passe au stade suivant : celui qui mord, sinon un autre, ou qu'il soit (accroche, au sol, en
 * l'air, dans le sac). Seul compte ce que la morsure retire vraiment a un joueur ; en mode test et hors partie, a
 * tout ce qu'elle mord.
 *
 * Le sifflet : l'objet d'Anna de Forest of Hope (game/EchoItems.java), a qui a fini la quete du lieu. Un clic droit
 * rappelle ses Pikmin a 32 blocs a la ronde, accroches, au sol ou en l'air : ils volent vers lui, et rien ne les touche
 * en chemin.
 *
 * L'allure : des fleurs du jeu (coquelicot, pissenlit, bleuet), sans rien du pack ; un bourgeon est un peu plus grand,
 * une fleur plus grande encore, et elle brille.
 */
public final class Pikmin implements Listener {

    /** Ce que montre chaque Pikmin : une fleur du jeu. */
    private static final Map<Kind, Material> LOOKS = new EnumMap<>(Map.of(Kind.ROUGE, Material.POPPY, Kind.JAUNE, Material.DANDELION, Kind.BLEU, Material.CORNFLOWER));
    /**
     * L'objet d'un Pikmin : une peau de lapin (elle ne se pose pas, ne fait rien au clic droit, et rien d'autre ne s'en
     * sert ici : son temps de recharge n'est qu'a elle), sous l'image de sa fleur.
     */
    private static final Material BASE = Material.RABBIT_HIDE;
    /** Entre deux lancers, en ticks ; a quelle distance son maitre reprend un Pikmin au sol ; la vitesse du retour au sifflet (blocs par tick). */
    private static final int PACE = 4;
    private static final double PICK = 1.5, HOME = 1.1;
    /** Le sol se cherche d'abord a cette distance sous le Pikmin, puis jusqu'au fond du monde. */
    private static final double NEAR = 8;
    /** L'affichage met deux ticks a rejoindre sa place : on le pose en avance sur la course de sa cible. */
    private static final double LEAD = 1.5;

    /** Un Pikmin en l'air : la boule de neige qui porte son lancer. */
    private record Flying(Snowball ball, UUID owner, Kind kind, Stage stage) {}

    /** Un Pikmin accroche : a qui, depuis quand, et ou sur son corps (un angle autour de lui, une hauteur). */
    private static final class Stuck {
        final UUID owner;
        final Kind kind;
        Stage stage;
        final LivingEntity victim;
        final double angle, height;
        ItemDisplay shown;
        int ticks;
        /** Ou il est (la ou il retombera), et ou etait sa cible au tick d'avant. */
        Location at, last;

        Stuck(UUID owner, Kind kind, Stage stage, LivingEntity victim) {
            this.owner = owner;
            this.kind = kind;
            this.stage = stage;
            this.victim = victim;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            this.angle = r.nextDouble(Math.PI * 2);
            this.height = 0.25 + r.nextDouble(0.55);
        }
    }

    /** Un Pikmin au sol : son image, et la zone de clic qu'un adversaire frappe. */
    private static final class Idle {
        final UUID owner;
        final Kind kind;
        Stage stage;
        final Location at;
        ItemDisplay shown;
        Interaction box;

        Idle(UUID owner, Kind kind, Stage stage, Location at) {
            this.owner = owner;
            this.kind = kind;
            this.stage = stage;
            this.at = at;
        }
    }

    /** Un Pikmin rappele au sifflet : il vole vers son maitre. */
    private static final class Homing {
        final UUID owner;
        final Kind kind;
        Stage stage;
        final Location at;
        ItemDisplay shown;
        int ticks;

        Homing(UUID owner, Kind kind, Stage stage, Location at) {
            this.owner = owner;
            this.kind = kind;
            this.stage = stage;
            this.at = at;
        }
    }

    private final CrossfightPlugin plugin;
    /** Sur l'objet (et la boule de neige) : la couleur du Pikmin, et son stade (rien pour une feuille). Sur la depouille : le mort, et son camp. */
    private final NamespacedKey kindKey, stageKey, bodyKey, sideKey;
    private final Map<UUID, Flying> flying = new HashMap<>();
    private final List<Stuck> stuck = new ArrayList<>();
    private final List<Idle> idle = new ArrayList<>();
    /** Les Pikmin au sol, par zone de clic. */
    private final Map<UUID, Idle> boxes = new HashMap<>();
    private final List<Homing> homing = new ArrayList<>();
    /** Les sortes de Pikmin : une case par couleur et par stade. */
    private static final int STAGES = Stage.values().length, SORTS = Kind.values().length * STAGES;
    /** Les morsures a porter : par victime, puis par maitre, les points de vie dus par chaque sorte de Pikmin. */
    private final Map<UUID, Map<UUID, double[]>> due = new HashMap<>();
    /** Ce que les Pikmin de chaque maitre ont inflige depuis que l'un d'eux a grandi, par sorte (points de vie). */
    private final Map<UUID, double[]> grown = new HashMap<>();
    /** Qui vient de cliquer sur un element du jeu (Anna, une borne, un pilier...), et a quel tick : ce clic n'est pas un lancer. */
    private final Map<UUID, Long> clicked = new HashMap<>();
    private long now;

    public Pikmin(CrossfightPlugin plugin) {
        this.plugin = plugin;
        this.kindKey = new NamespacedKey(plugin, "pikmin");
        this.stageKey = new NamespacedKey(plugin, "pikmin_stade");
        this.bodyKey = new NamespacedKey(plugin, "depouille");
        this.sideKey = new NamespacedKey(plugin, "depouille_camp");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 1L);
    }

    // ------------------------------------------------------------------ les objets

    private static int sort(Kind k, Stage g) {
        return k.ordinal() * STAGES + g.ordinal();
    }

    /** L'objet de ce Pikmin, a feuille : {@code n} d'un coup. */
    public ItemStack item(Kind k, int n) {
        return item(k, Stage.FEUILLE, n);
    }

    /** L'objet de ce Pikmin a ce stade : {@code n} d'un coup (ils s'empilent par couleur et par stade). */
    public ItemStack item(Kind k, Stage g, int n) {
        ItemStack it = new ItemStack(BASE, n);
        it.editMeta(m -> {
            m.displayName(Msg.mm("<!italic><" + k.colour() + ">" + PikminRules.label(k, g)));
            List<Component> lore = new ArrayList<>();
            for (String line : PikminRules.lore(k, g)) lore.add(Msg.mm("<!italic><gray>" + line));
            m.lore(lore);
            m.setItemModel(LOOKS.get(k).getKey());
            if (g == Stage.FLEUR) m.setEnchantmentGlintOverride(true);
            m.getPersistentDataContainer().set(kindKey, PersistentDataType.STRING, k.id());
            if (g != Stage.FEUILLE) m.getPersistentDataContainer().set(stageKey, PersistentDataType.STRING, g.id());
        });
        return it;
    }

    /** La couleur du Pikmin que cet objet est, ou null. */
    public Kind kindOf(ItemStack it) {
        return it == null || it.getType() != BASE ? null : Kind.of(Items.tag(it, kindKey));
    }

    /** Le stade du Pikmin que cet objet est (une feuille s'il n'en porte pas). */
    public Stage stageOf(ItemStack it) {
        return Stage.of(Items.tag(it, stageKey));
    }

    /** Ce que montre un Pikmin lance, accroche ou pose : sa fleur, qui brille au dernier stade. */
    private static ItemStack look(Kind k, Stage g) {
        ItemStack it = new ItemStack(LOOKS.get(k));
        if (g == Stage.FLEUR) it.editMeta(m -> m.setEnchantmentGlintOverride(true));
        return it;
    }

    /** Le camp d'un joueur, pour sa depouille : son equipe, ou lui seul. */
    private String sideOf(Player p) {
        return plugin.quests().teamKey(p);
    }

    /**
     * La depouille de ce joueur, qui vient de mourir : une tete a son nom, pour l'Oignon. Null si aucun lieu de la map ne
     * rend le service des Pikmin (elle ne servirait a rien).
     */
    public ItemStack body(Player dead) {
        if (!plugin.places().serves("pikmin")) return null;
        return body(dead.getName(), dead.getUniqueId().toString(), sideOf(dead), dead);
    }

    private ItemStack body(String name, String who, String side, Player skin) {
        String place = plugin.places().placeWith("pikmin");
        String title = place == null ? null : plugin.structures().title(place);
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        it.editMeta(m -> {
            m.displayName(Msg.mm("<!italic><red>Dépouille de " + name));
            m.lore(List.of(Msg.mm("<!italic><gray>Pour ses adversaires : donnée à l'Oignon"),
                    Msg.mm("<!italic><gray>" + (title == null || title.isBlank() ? "des Pikmin" : EchoWords.of(title)) + ", elle rend de " + PikminRules.MIN + " à " + PikminRules.MAX + " Pikmin.")));
            if (skin != null && m instanceof SkullMeta head) head.setPlayerProfile(skin.getPlayerProfile());
            m.getPersistentDataContainer().set(bodyKey, PersistentDataType.STRING, who);
            m.getPersistentDataContainer().set(sideKey, PersistentDataType.STRING, side);
        });
        return it;
    }

    /** Vrai si cet objet est une depouille. */
    public boolean isBody(ItemStack it) {
        return it != null && it.getType() == Material.PLAYER_HEAD && Items.tag(it, bodyKey) != null;
    }

    /** Vrai si cette depouille est celle d'un adversaire de ce joueur (ni la sienne, ni celle d'un coequipier). */
    private boolean foe(Player p, ItemStack body) {
        return !p.getUniqueId().toString().equals(Items.tag(body, bodyKey)) && !sideOf(p).equals(Items.tag(body, sideKey));
    }

    /** /cf pikmin : de quoi essayer sans tuer personne (cinq Pikmin de chaque couleur, a ce stade, et une depouille d'essai). */
    public void kit(Player p, Stage g) {
        List<ItemStack> all = new ArrayList<>();
        for (Kind k : Kind.values()) all.add(item(k, g, 5));
        all.add(body("un adversaire d'essai", "essai", "essai", null));
        for (ItemStack left : p.getInventory().addItem(all.toArray(ItemStack[]::new)).values()) p.getWorld().dropItem(p.getLocation(), left);
    }

    /** Une depouille ne se pose pas (c'est une tete). */
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (isBody(e.getItemInHand())) e.setCancelled(true);
    }

    /** Ni un Pikmin ni une depouille n'entrent dans une recette (la peau ferait du cuir, la tete un feu d'artifice). */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix()) if (kindOf(it) != null || isBody(it)) { e.getInventory().setResult(null); return; }
    }

    // ------------------------------------------------------------------ l'Oignon

    /**
     * Un clic sur l'Oignon (la borne du lieu) : la depouille d'un adversaire, tenue en main ou la premiere du sac, y
     * devient de 2 a 5 Pikmin (5 si le lieu est renforce, 2 s'il est affaibli).
     */
    public void onion(Player p, String place, Location at) {
        if (place != null && plugin.rumbling().destroyed(place)) {
            Msg.actionBar(p, "<red>L'Oignon ne répond plus : ce lieu est détruit.");
            p.playSound(p.getLocation(), Sound.BLOCK_CHEST_LOCKED, 1f, 1f);
            return;
        }
        var inv = p.getInventory();
        int slot = -1;
        boolean ally = false;
        ItemStack held = inv.getItemInMainHand();
        if (isBody(held)) { if (foe(p, held)) slot = inv.getHeldItemSlot(); else ally = true; }
        for (int i = 0; i < 36 && slot < 0; i++) {
            ItemStack it = inv.getItem(i);
            if (!isBody(it)) continue;
            if (foe(p, it)) slot = i; else ally = true;
        }
        if (slot < 0) {
            Msg.actionBar(p, ally ? "<red>L'Oignon ne veut pas de la dépouille d'un allié." : "<gray>L'Oignon attend la dépouille d'un adversaire.");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.4f);
            return;
        }
        String notice = plugin.placeEvents().notice("pikmin");
        if (notice != null) Msg.send(p, notice);
        ItemStack body = inv.getItem(slot);
        body.setAmount(body.getAmount() - 1);
        inv.setItem(slot, body.getAmount() > 0 ? body : null);
        List<Kind> made = PikminRules.hatch(ThreadLocalRandom.current(), plugin.placeEvents().mood("pikmin"));
        for (Kind k : made) for (ItemStack left : inv.addItem(item(k, 1)).values()) p.getWorld().dropItem(p.getLocation(), left);
        World w = at.getWorld();
        w.playSound(at, Sound.BLOCK_COMPOSTER_READY, 1f, 1.2f);
        w.playSound(at, Sound.ENTITY_CHICKEN_EGG, 0.8f, 1.5f);
        w.spawnParticle(Particle.HAPPY_VILLAGER, at.clone().add(0, 1.2, 0), 14, 0.4, 0.4, 0.4, 0);
        Msg.send(p, "<green>L'Oignon te rend <white>" + PikminRules.summary(made) + "<green>.");
    }

    // ------------------------------------------------------------------ lancer, siffler

    /** Vrai si ce joueur peut se servir de ses Pikmin : en partie, vivant ; hors partie, les admins (pour essayer). */
    private boolean plays(Player p) {
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) return false;
        if (!plugin.game().isRunning()) return p.hasPermission("crossfight.admin");
        CfPlayer cf = plugin.players().get(p);
        return plugin.game().isTest() || cf.isAlive() && !cf.isWaitingRespawn();
    }

    /**
     * Un clic droit sur une entite qu'un autre pan du plugin a pris pour lui (Anna, un pilier, un allie a terre...) : le
     * jeu envoie ensuite le meme clic "dans le vide", qui lancerait un Pikmin sur Anna.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityClick(PlayerInteractEntityEvent e) {
        if (e.isCancelled()) clicked.put(e.getPlayer().getUniqueId(), now);
    }

    /** Un clic droit : avec un Pikmin en main, il part ; avec le sifflet d'Anna, les Pikmin reviennent. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() == null) return;
        Player p = e.getPlayer();
        ItemStack it = p.getInventory().getItem(e.getHand());
        Kind k = kindOf(it);
        boolean whistle = k == null && plugin.echoItems().isEchoOf(it, p, "sifflet");
        if (k == null && !whistle) return;
        Long taken = clicked.get(p.getUniqueId());
        if (taken != null && now - taken <= 1) return;
        // Un coffre, une porte, un etabli : le bloc d'abord, comme pour une boule de neige (accroupi : on lance).
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;
        e.setCancelled(true);
        if (!plays(p)) { Msg.actionBar(p, "<gray>Les Pikmin ne servent que pendant la partie."); return; }
        if (whistle) whistle(p, it);
        else toss(p, e.getHand(), it, k);
    }

    private void toss(Player p, EquipmentSlot hand, ItemStack it, Kind k) {
        if (p.hasCooldown(BASE)) return;
        p.setCooldown(BASE, PACE);
        Stage g = stageOf(it);
        it.setAmount(it.getAmount() - 1);
        p.getInventory().setItem(hand, it.getAmount() > 0 ? it : null);
        Vector dir = p.getEyeLocation().getDirection();
        Snowball ball = p.launchProjectile(Snowball.class, dir.multiply(PikminRules.speed(k)));
        ball.setItem(look(k, g));
        ball.getPersistentDataContainer().set(kindKey, PersistentDataType.STRING, k.id());
        flying.put(ball.getUniqueId(), new Flying(ball, p.getUniqueId(), k, g));
        p.swingHand(hand);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.5f, 1.5f);
    }

    /** Le sifflet : les Pikmin de ce joueur, a 32 blocs a la ronde (accroches, au sol, en l'air), volent vers lui. */
    private void whistle(Player p, ItemStack it) {
        if (p.hasCooldown(it.getType())) return;
        if (!plugin.echoItems().allowed(p, "sifflet")) return;
        p.setCooldown(it.getType(), 20 * PikminRules.WHISTLE_WAIT);
        UUID me = p.getUniqueId();
        World w = p.getWorld();
        Location here = p.getLocation();
        double reach = PikminRules.WHISTLE_RANGE * (double) PikminRules.WHISTLE_RANGE;
        int called = 0;
        for (Iterator<Flying> i = flying.values().iterator(); i.hasNext(); ) {
            Flying f = i.next();
            if (!f.owner().equals(me) || !f.ball().isValid() || f.ball().getWorld() != w || f.ball().getLocation().distanceSquared(here) > reach) continue;
            i.remove();
            call(me, f.kind(), f.stage(), f.ball().getLocation());
            f.ball().remove();
            called++;
        }
        for (Stuck s : List.copyOf(stuck)) {
            if (!s.owner.equals(me) || s.at == null || s.at.getWorld() != w || s.at.distanceSquared(here) > reach) continue;
            stuck.remove(s);
            if (s.shown != null) s.shown.remove();
            call(me, s.kind, s.stage, s.at);
            called++;
        }
        for (Idle i : List.copyOf(idle)) {
            if (!i.owner.equals(me) || i.at.getWorld() != w || i.at.distanceSquared(here) > reach) continue;
            idle.remove(i);
            clear(i);
            call(me, i.kind, i.stage, i.at.clone().add(0, 0.3, 0));
            called++;
        }
        w.playSound(here, Sound.BLOCK_NOTE_BLOCK_FLUTE, 1.2f, 1.78f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 1.2f, 2f); }, 3L);
        w.spawnParticle(Particle.NOTE, p.getEyeLocation().add(0, 0.5, 0), 3, 0.3, 0.2, 0.3, 1);
        Msg.actionBar(p, called == 0 ? "<gray>Aucun de tes Pikmin n'est à portée de sifflet." : "<green>" + called + " Pikmin " + (called > 1 ? "reviennent" : "revient") + " vers toi.");
    }

    private void call(UUID owner, Kind kind, Stage stage, Location from) {
        Homing h = new Homing(owner, kind, stage, from.clone());
        h.shown = show(h.at, kind, stage, 0.5f, Display.Billboard.CENTER);
        homing.add(h);
    }

    // ------------------------------------------------------------------ toucher, s'accrocher

    /** Vrai si ce Pikmin s'accroche a cette entite : un ennemi de son maitre (un joueur, une fois le PvP ouvert). */
    private boolean prey(Player owner, LivingEntity le) {
        if (!Effects.isEnemy(owner, le)) return false;
        return !(le instanceof Player) || plugin.game().isPvpEnabled();
    }

    /** Le lancer touche : un ennemi, il s'y accroche ; un bloc, il retombe a son pied ; tout le reste, il passe au travers. */
    @EventHandler(priority = EventPriority.LOW)
    public void onHit(ProjectileHitEvent e) {
        Flying f = flying.get(e.getEntity().getUniqueId());
        if (f == null) return;
        // Ni recul ni coup : la boule de neige ne fait que porter le lancer.
        e.setCancelled(true);
        Entity hit = e.getHitEntity();
        if (hit != null) {
            Player owner = Bukkit.getPlayer(f.owner());
            if (owner == null || !(hit instanceof LivingEntity le) || !prey(owner, le)) return;
            flying.remove(f.ball().getUniqueId());
            f.ball().remove();
            latch(f.owner(), f.kind(), f.stage(), le);
            return;
        }
        flying.remove(f.ball().getUniqueId());
        Location at = f.ball().getLocation();
        f.ball().remove();
        rest(f.owner(), f.kind(), f.stage(), at, false);
    }

    private void latch(UUID owner, Kind kind, Stage stage, LivingEntity victim) {
        Stuck s = new Stuck(owner, kind, stage, victim);
        s.at = spot(s);
        s.shown = show(s.at, kind, stage, 0.45f, Display.Billboard.CENTER);
        stuck.add(s);
        victim.getWorld().playSound(victim.getLocation(), Sound.ENTITY_BEE_STING, 0.6f, 1.6f);
        if (victim instanceof Player v) warn(v);
    }

    /** Ou se tient un Pikmin accroche : sur le corps de sa cible, a son angle et a sa hauteur ; il tourne avec elle. */
    private static Location spot(Stuck s) {
        LivingEntity v = s.victim;
        Location base = v.getLocation();
        double yaw = Math.toRadians(v.getBodyYaw()) + s.angle, r = v.getWidth() / 2 + 0.05;
        return new Location(base.getWorld(), base.getX() - Math.sin(yaw) * r, base.getY() + v.getHeight() * s.height, base.getZ() + Math.cos(yaw) * r);
    }

    /** L'image d'un Pikmin : sa fleur, a cette taille pour une feuille, un cinquieme de plus par stade. */
    private ItemDisplay show(Location at, Kind kind, Stage stage, float base, Display.Billboard billboard) {
        Location flat = at.clone();
        flat.setYaw(0);
        flat.setPitch(0);
        float size = base * (1 + 0.2f * stage.ordinal());
        return at.getWorld().spawn(flat, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(look(kind, stage));
            d.setBillboard(billboard);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTeleportDuration(2);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf()));
        });
    }

    /** Le recul d'une morsure s'annule. */
    @EventHandler(ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent e) {
        if (Effects.isSting()) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ chaque tick

    private void tick() {
        now++;
        flying();
        stuck();
        homing();
        if (now % 5 == 0) idle();
        if (now % 10 == 0) bite();
        if (now % 20 == 0) warnAll();
    }

    /** En l'air : le jaune s'accroche a l'ennemi qu'il frole ; un lancer parti dans le vide est perdu. */
    private void flying() {
        if (flying.isEmpty()) return;
        for (Iterator<Flying> i = flying.values().iterator(); i.hasNext(); ) {
            Flying f = i.next();
            if (!f.ball().isValid()) { i.remove(); continue; }
            double reach = PikminRules.reach(f.kind());
            if (reach <= 0) continue;
            Player owner = Bukkit.getPlayer(f.owner());
            if (owner == null) continue;
            Vector at = f.ball().getLocation().toVector();
            for (Entity n : f.ball().getNearbyEntities(reach + 1, reach + 1, reach + 1)) {
                if (!(n instanceof LivingEntity le) || !prey(owner, le) || !le.getBoundingBox().expand(reach).contains(at)) continue;
                i.remove();
                f.ball().remove();
                latch(f.owner(), f.kind(), f.stage(), le);
                break;
            }
        }
    }

    /** Vrai si ce maitre ne joue plus : elimine de la partie. Ses Pikmin ne comptent plus. */
    private boolean out(UUID owner) {
        if (!plugin.game().isRunning() || plugin.game().isTest()) return false;
        CfPlayer cf = plugin.players().get(owner);
        return cf != null && cf.team() != null && !cf.isAlive();
    }

    /** Accroches : ils suivent leur cible, la mordent chaque seconde, et lachent au bout de cinq, ou dans l'eau. */
    private void stuck() {
        if (stuck.isEmpty()) return;
        for (Stuck s : List.copyOf(stuck)) {
            LivingEntity v = s.victim;
            if (out(s.owner)) { stuck.remove(s); if (s.shown != null) s.shown.remove(); continue; }
            if (!v.isValid() || v.isDead() || v instanceof Player pl && (!pl.isOnline() || pl.getGameMode() == GameMode.SPECTATOR)) { drop(s); continue; }
            s.ticks++;
            if (PikminRules.washes(s.kind) && v.isInWater()) {
                v.getWorld().spawnParticle(Particle.SPLASH, s.at, 6, 0.1, 0.1, 0.1, 0);
                v.getWorld().playSound(s.at, Sound.ENTITY_GENERIC_SPLASH, 0.3f, 1.7f);
                drop(s);
                continue;
            }
            if (PikminRules.bites(s.ticks)) due.computeIfAbsent(v.getUniqueId(), k -> new HashMap<>()).computeIfAbsent(s.owner, k -> new double[SORTS])[sort(s.kind, s.stage)] += PikminRules.bite(s.kind, s.stage);
            if (PikminRules.lets(s.ticks)) { drop(s); continue; }
            Location to = spot(s), base = v.getLocation();
            // en avance sur sa course (pas sur un saut de plusieurs blocs : une perle, une teleportation)
            if (s.last != null && s.last.getWorld() == base.getWorld() && s.last.distanceSquared(base) < 4)
                to.add((base.getX() - s.last.getX()) * LEAD, (base.getY() - s.last.getY()) * LEAD, (base.getZ() - s.last.getZ()) * LEAD);
            s.last = base;
            s.at = to;
            if (s.shown == null || !s.shown.isValid() || s.shown.getWorld() != to.getWorld()) {
                if (s.shown != null) s.shown.remove();
                s.shown = show(to, s.kind, s.stage, 0.45f, Display.Billboard.CENTER);
            } else s.shown.teleport(to);
        }
    }

    /** Il lache sa cible et retombe a son pied. */
    private void drop(Stuck s) {
        stuck.remove(s);
        if (s.shown != null) s.shown.remove();
        Location from = s.at != null ? s.at : s.victim.getLocation();
        from.getWorld().playSound(from, Sound.ENTITY_CHICKEN_EGG, 0.3f, 1.7f);
        rest(s.owner, s.kind, s.stage, from, true);
    }

    /**
     * Les morsures dues, portees deux fois par seconde : une seule blessure par victime et par maitre. Ce qu'elle retire
     * vraiment a un joueur fait grandir les Pikmin qui l'ont portee, chaque sorte pour sa part.
     */
    private void bite() {
        if (due.isEmpty()) return;
        Map<UUID, Map<UUID, double[]>> all = new HashMap<>(due);
        due.clear();
        for (Map.Entry<UUID, Map<UUID, double[]>> e : all.entrySet()) {
            if (!(Bukkit.getEntity(e.getKey()) instanceof LivingEntity v) || v.isDead()) continue;
            boolean counts = counts(v);
            for (Map.Entry<UUID, double[]> by : e.getValue().entrySet()) {
                double[] owed = by.getValue();
                double sum = 0;
                for (double d : owed) sum += d;
                double dealt = Effects.sting(v, sum, Bukkit.getPlayer(by.getKey()));
                // La vie est un nombre a simple precision : a un millieme pres, toute la morsure est passee.
                if (dealt > sum - 1e-3) dealt = sum;
                if (!counts || dealt <= 0) continue;
                for (Kind k : Kind.values()) for (Stage g : Stage.values())
                    if (owed[sort(k, g)] > 0) credit(by.getKey(), k, g, owed[sort(k, g)] * dealt / sum, v);
            }
        }
    }

    // ------------------------------------------------------------------ grandir

    /** Vrai si mordre cette victime fait grandir : un joueur ; en mode test et hors partie (pour essayer), tout. */
    private boolean counts(LivingEntity v) {
        return !plugin.game().isRunning() || plugin.game().isTest() || MannequinPlayer.real(v) instanceof Player;
    }

    /**
     * Les Pikmin de ce maitre, de cette couleur et de ce stade, viennent d'infliger tant : chaque fois que leur reserve
     * atteint ce qu'il faut (10 coeurs pour des feuilles, 20 pour des bourgeons), l'un d'eux passe au stade suivant.
     */
    private void credit(UUID owner, Kind k, Stage g, double dealt, LivingEntity bitten) {
        double need = PikminRules.grow(g);
        if (need <= 0) return;
        double[] pool = grown.computeIfAbsent(owner, o -> new double[SORTS]);
        int at = sort(k, g);
        pool[at] += dealt;
        for (int n = PikminRules.grown(pool[at], g); n > 0; n--) {
            // Plus aucun Pikmin de cette sorte (le dernier vient d'etre ecrase) : le prochain grandira a sa premiere morsure.
            if (!promote(owner, k, g, bitten)) { pool[at] = need; return; }
            pool[at] = Math.max(0, pool[at] - need);
        }
    }

    /**
     * Un Pikmin de ce maitre, de cette couleur et de ce stade, passe au suivant : un de ceux qui mordent cette victime,
     * sinon un autre accroche, puis le plus proche au sol, un rappele, un lance, enfin un du sac. Faux s'il n'en a aucun.
     */
    private boolean promote(UUID owner, Kind k, Stage g, LivingEntity bitten) {
        Stage up = g.next();
        Player o = Bukkit.getPlayer(owner);
        Location where = null;
        Stuck on = null;
        for (Stuck s : stuck) if (s.owner.equals(owner) && s.kind == k && s.stage == g && (on == null || s.victim == bitten && on.victim != bitten)) on = s;
        Idle down = null;
        if (on == null) for (Idle i : idle) {
            if (!i.owner.equals(owner) || i.kind != k || i.stage != g) continue;
            if (down == null || bitten != null && i.at.getWorld() == bitten.getWorld()
                    && (down.at.getWorld() != bitten.getWorld() || i.at.distanceSquared(bitten.getLocation()) < down.at.distanceSquared(bitten.getLocation()))) down = i;
        }
        if (on != null) {
            on.stage = up;
            if (on.shown != null) { on.shown.remove(); on.shown = null; }      // refait au tick suivant, a sa nouvelle taille
            where = on.at;
        } else if (down != null) {
            down.stage = up;
            build(down);
            where = down.at.clone().add(0, 0.3, 0);
        } else {
            Homing back = null;
            for (Homing h : homing) if (h.owner.equals(owner) && h.kind == k && h.stage == g) { back = h; break; }
            Flying air = null;
            if (back == null) for (Flying f : flying.values()) if (f.owner().equals(owner) && f.kind() == k && f.stage() == g && f.ball().isValid()) { air = f; break; }
            if (back != null) {
                back.stage = up;
                if (back.shown != null) { back.shown.remove(); back.shown = null; }
                where = back.at;
            } else if (air != null) {
                flying.put(air.ball().getUniqueId(), new Flying(air.ball(), owner, k, up));
                air.ball().setItem(look(k, up));
                where = air.ball().getLocation();
            } else {
                if (o == null) return false;
                var inv = o.getInventory();
                int slot = -1;
                for (int i = 0; i <= 40 && slot < 0; i++) {
                    ItemStack it = inv.getItem(i);
                    if (kindOf(it) == k && stageOf(it) == g) slot = i;
                }
                if (slot < 0) return false;
                ItemStack it = inv.getItem(slot);
                it.setAmount(it.getAmount() - 1);
                inv.setItem(slot, it.getAmount() > 0 ? it : null);
                for (ItemStack left : inv.addItem(item(k, up, 1)).values()) o.getWorld().dropItem(o.getLocation(), left);
            }
        }
        if (where != null && where.isChunkLoaded()) {
            where.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, where, 8, 0.2, 0.2, 0.2, 0);
            where.getWorld().playSound(where, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, up == Stage.FLEUR ? 1.6f : 1.2f);
        }
        if (o != null) {
            Msg.send(o, PikminRules.grew(k, g));
            o.playSound(o.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, up == Stage.FLEUR ? 1.5f : 1.1f);
        }
        return true;
    }

    /** Chaque seconde, a qui en porte : combien, et comment s'en defaire. */
    private void warnAll() {
        if (stuck.isEmpty()) return;
        List<UUID> told = new ArrayList<>();
        for (Stuck s : stuck) if (s.victim instanceof Player v && !told.contains(v.getUniqueId())) { told.add(v.getUniqueId()); warn(v); }
    }

    private void warn(Player v) {
        int all = 0, blue = 0;
        for (Stuck s : stuck) if (s.victim == v) { all++; if (!PikminRules.washes(s.kind)) blue++; }
        if (all == 0) return;
        Msg.actionBar(v, "<red>" + all + " Pikmin sur toi ! <gray>" + (blue == all ? "L'eau ne détache pas les bleus : ils lâchent au bout de " + PikminRules.HOLD_TICKS / 20 + " s."
                : blue > 0 ? "L'eau les détache, sauf les bleus." : "L'eau les détache."));
    }

    // ------------------------------------------------------------------ au sol

    /**
     * Le Pikmin se pose au sol sous cet endroit (un peu a cote, {@code scatter}, quand plusieurs lachent ensemble) et y
     * attend son maitre. Sans sol dessous (le vide), il est perdu.
     */
    private void rest(UUID owner, Kind kind, Stage stage, Location from, boolean scatter) {
        if (out(owner)) return;
        Location at = ground(from, scatter);
        if (at == null) return;
        Idle i = new Idle(owner, kind, stage, at);
        idle.add(i);
        build(i);
    }

    private static Location ground(Location from, boolean scatter) {
        World w = from.getWorld();
        Location start = from.clone();
        if (scatter) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            Location aside = from.clone().add(r.nextDouble(-0.5, 0.5), 0, r.nextDouble(-0.5, 0.5));
            if (aside.getBlock().isPassable()) start = aside;
        }
        // pris dans un bloc (au ras d'un mur) : on remonte jusqu'a l'air
        for (int n = 0; n < 3 && !start.getBlock().isPassable(); n++) start.add(0, 1, 0);
        if (start.getY() < w.getMinHeight()) return null;
        // Le rayon du jeu part un millieme de sa longueur plus loin : pose pile sur un bloc, il s'y croirait deja dedans
        // (et rendrait un point sous sa surface). On part donc d'un rien plus haut, et d'abord avec un rayon court.
        start.add(0, 0.02, 0);
        Vector down = new Vector(0, -1, 0);
        RayTraceResult hit = w.rayTraceBlocks(start, down, NEAR, FluidCollisionMode.NEVER, true);
        // Rien dessous de pres (il lache une cible en plein vol) : jusqu'au fond du monde, en repartant un bloc plus haut
        // que la fin du premier rayon, dans le vide deja sonde.
        double deep = start.getY() - (NEAR - 1) - w.getMinHeight();
        if (hit == null && deep > 0) hit = w.rayTraceBlocks(start.clone().subtract(0, NEAR - 1, 0), down, deep, FluidCollisionMode.NEVER, true);
        if (hit == null) return null;
        Location at = hit.getHitPosition().toLocation(w);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    /** Fait (ou refait, apres le dechargement de son troncon) l'image d'un Pikmin au sol et sa zone de clic. */
    private void build(Idle i) {
        clear(i);
        if (!i.at.isChunkLoaded()) return;
        i.shown = show(i.at.clone().add(0, 0.28 + 0.055 * i.stage.ordinal(), 0), i.kind, i.stage, 0.55f, Display.Billboard.VERTICAL);
        i.box = i.at.getWorld().spawn(i.at, Interaction.class, b -> {
            b.setPersistent(false);
            b.setInteractionWidth(0.6f);
            b.setInteractionHeight(0.7f);
            b.setResponsive(true);
        });
        boxes.put(i.box.getUniqueId(), i);
    }

    private void clear(Idle i) {
        if (i.shown != null) { i.shown.remove(); i.shown = null; }
        if (i.box != null) { boxes.remove(i.box.getUniqueId()); i.box.remove(); i.box = null; }
    }

    /** Quatre fois par seconde : son maitre reprend le Pikmin sur lequel il passe ; ceux d'un elimine s'en vont. */
    private void idle() {
        if (idle.isEmpty()) return;
        for (Idle i : List.copyOf(idle)) {
            if (out(i.owner)) { idle.remove(i); fade(i); continue; }
            if (!i.at.isChunkLoaded()) { clear(i); continue; }
            if (i.shown == null || !i.shown.isValid() || i.box == null || !i.box.isValid()) build(i);
            Player o = Bukkit.getPlayer(i.owner);
            if (o == null || !plays(o) || o.getWorld() != i.at.getWorld() || o.getLocation().distanceSquared(i.at) > PICK * PICK) continue;
            if (!o.getInventory().addItem(item(i.kind, i.stage, 1)).isEmpty()) continue;       // plus de place : il attend
            idle.remove(i);
            clear(i);
            o.playSound(o.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.7f);
        }
    }

    private void fade(Idle i) {
        if (i.at.isChunkLoaded()) i.at.getWorld().spawnParticle(Particle.POOF, i.at.clone().add(0, 0.3, 0), 5, 0.1, 0.1, 0.1, 0.01);
        clear(i);
    }

    /** Un coup sur un Pikmin au sol : un adversaire de son maitre l'ecrase ; son maitre et ses coequipiers ne lui font rien. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onSquash(PrePlayerAttackEntityEvent e) {
        Idle i = boxes.get(e.getAttacked().getUniqueId());
        if (i == null) return;
        e.setCancelled(true);
        Player a = e.getPlayer();
        if (a.getGameMode() == GameMode.SPECTATOR || friend(a, i.owner)) return;
        idle.remove(i);
        World w = i.at.getWorld();
        w.playSound(i.at, Sound.BLOCK_SWEET_BERRY_BUSH_BREAK, 0.9f, 1.3f);
        w.spawnParticle(Particle.POOF, i.at.clone().add(0, 0.3, 0), 6, 0.12, 0.12, 0.12, 0.02);
        clear(i);
        Player o = Bukkit.getPlayer(i.owner);
        if (o != null) Msg.actionBar(o, "<red>" + a.getName() + " a écrasé un de tes Pikmin.");
    }

    /** Vrai si ce joueur est le maitre, ou de son equipe. */
    private boolean friend(Player a, UUID owner) {
        if (a.getUniqueId().equals(owner)) return true;
        Team mine = plugin.teams().teamOf(a.getUniqueId()), theirs = plugin.teams().teamOf(owner);
        return mine != null && theirs != null && mine.id() == theirs.id();
    }

    // ------------------------------------------------------------------ le retour au sifflet

    /** Rappeles : ils volent droit vers leur maitre, sans rien pour les toucher, et retournent dans son sac. */
    private void homing() {
        if (homing.isEmpty()) return;
        for (Homing h : List.copyOf(homing)) {
            Player o = Bukkit.getPlayer(h.owner);
            if (o == null || !plays(o) || o.getWorld() != h.at.getWorld()) {
                // son maitre n'est plus la : il se pose ou il est
                homing.remove(h);
                if (h.shown != null) h.shown.remove();
                rest(h.owner, h.kind, h.stage, h.at, false);
                continue;
            }
            Location to = o.getLocation().add(0, 0.9, 0);
            Vector gap = to.toVector().subtract(h.at.toVector());
            double far = gap.length();
            if (far < 1.2 || ++h.ticks > 200) {
                homing.remove(h);
                if (h.shown != null) h.shown.remove();
                for (ItemStack left : o.getInventory().addItem(item(h.kind, h.stage, 1)).values()) o.getWorld().dropItem(o.getLocation(), left);
                o.playSound(o.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.7f);
                continue;
            }
            h.at.add(gap.multiply(Math.min(far, HOME) / far));
            if (h.shown == null || !h.shown.isValid()) { if (h.at.isChunkLoaded()) h.shown = show(h.at, h.kind, h.stage, 0.5f, Display.Billboard.CENTER); }
            else h.shown.teleport(h.at);
        }
    }

    // ------------------------------------------------------------------ partir, finir

    /** Il quitte le serveur : ses Pikmin lances reviennent dans son sac avant qu'il parte. */
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID me = p.getUniqueId();
        List<ItemStack> mine = new ArrayList<>();
        clicked.remove(me);
        for (Iterator<Flying> i = flying.values().iterator(); i.hasNext(); ) {
            Flying f = i.next();
            if (!f.owner().equals(me)) continue;
            i.remove();
            f.ball().remove();
            mine.add(item(f.kind(), f.stage(), 1));
        }
        for (Stuck s : List.copyOf(stuck)) if (s.owner.equals(me)) { stuck.remove(s); if (s.shown != null) s.shown.remove(); mine.add(item(s.kind, s.stage, 1)); }
        for (Idle i : List.copyOf(idle)) if (i.owner.equals(me)) { idle.remove(i); clear(i); mine.add(item(i.kind, i.stage, 1)); }
        for (Homing h : List.copyOf(homing)) if (h.owner.equals(me)) { homing.remove(h); if (h.shown != null) h.shown.remove(); mine.add(item(h.kind, h.stage, 1)); }
        if (out(me)) return;
        for (ItemStack one : mine) for (ItemStack left : p.getInventory().addItem(one).values()) p.getWorld().dropItem(p.getLocation(), left);
    }

    /** Une nouvelle partie, la fin d'une partie, l'arret du plugin : plus aucun Pikmin dehors. */
    public void reset() {
        for (Flying f : flying.values()) f.ball().remove();
        flying.clear();
        for (Stuck s : stuck) if (s.shown != null) s.shown.remove();
        stuck.clear();
        for (Idle i : List.copyOf(idle)) clear(i);
        idle.clear();
        boxes.clear();
        for (Homing h : homing) if (h.shown != null) h.shown.remove();
        homing.clear();
        due.clear();
        grown.clear();
        clicked.clear();
    }
}
