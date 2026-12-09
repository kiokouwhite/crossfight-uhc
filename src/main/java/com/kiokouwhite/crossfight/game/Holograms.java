package com.kiokouwhite.crossfight.game;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.Msg;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * L'hologramme d'un mort a qui il reste une vie : la ou il est tombe, son image reste figee dans son dernier geste
 * (course, marche, coup, accroupi, nage, vol), bleutee et parcourue de parasites. Ce qu'il portait ne tombe pas au sol :
 * c'est l'hologramme qui le garde, et un clic droit l'ouvre comme un coffre. Vide, ou au bout de
 * {@code lives.hologram-seconds}, il s'eteint (ce qui reste tombe alors au sol).
 *
 * Le jeu ne sait pas figer une image d'animation : le geste est rejoue. Un mannequin balance bras et jambes quand il
 * se deplace ; celui-ci avance de quelques centimetres puis revient d'un coup, en boucle : il court sur place, par
 * a-coups. Le coup est un balancement du bras repete. Les poses (accroupi, nage, vol) sont, elles, vraiment figees.
 */
public final class Holograms implements Listener {

    public static final String TAG = "cf_hologramme";
    private static final Color BLUE = Color.fromRGB(0x58, 0xD8, 0xFF);

    private enum Gesture { RUN, WALK, HIT, STILL }

    private final class Holo implements InventoryHolder {
        final Location at;
        final String name;
        final ResolvableProfile profile;
        final Pose pose;
        final Gesture gesture;
        final ItemStack[] worn;          // casque, plastron, jambieres, bottes, main, autre main
        final Inventory loot;
        final long born = tick;
        Mannequin body;
        TextDisplay label;
        int blink;

        Holo(Player p, List<ItemStack> drops, Gesture gesture) {
            this.at = p.getLocation().clone();
            this.at.setPitch(0);
            this.name = p.getName();
            this.profile = ResolvableProfile.resolvableProfile(p.getPlayerProfile());
            Pose now = p.getPose();
            this.pose = now == Pose.SNEAKING || now == Pose.SWIMMING || now == Pose.FALL_FLYING ? now : Pose.STANDING;
            this.gesture = gesture;
            var eq = p.getEquipment();
            boolean hide = plugin.getConfig().getBoolean("visuals.hide-armor", true);
            this.worn = new ItemStack[] {
                    hide ? null : copy(eq.getHelmet()), hide ? null : copy(eq.getChestplate()),
                    hide ? null : copy(eq.getLeggings()), hide ? null : copy(eq.getBoots()),
                    copy(eq.getItemInMainHand()), copy(eq.getItemInOffHand()) };
            // Le butin : a gauche, l'armure qu'il portait, de haut en bas comme dans un inventaire (une vitre grise
            // la ou il n'avait rien) ; une colonne de vitres ; puis le reste.
            this.loot = Bukkit.createInventory(this, 54, Msg.mm("<aqua>Hologramme de " + name));
            List<ItemStack> rest = new ArrayList<>();
            for (ItemStack it : drops) if (it != null && !it.getType().isAir()) rest.add(it);
            ItemStack[] armour = { eq.getHelmet(), eq.getChestplate(), eq.getLeggings(), eq.getBoots() };
            String[] none = { "Pas de casque", "Pas de plastron", "Pas de jambières", "Pas de bottes" };
            for (int i = 0; i < 4; i++) {
                ItemStack piece = null;
                if (armour[i] != null && !armour[i].getType().isAir())
                    for (var it = rest.iterator(); it.hasNext(); ) { ItemStack d = it.next(); if (d.isSimilar(armour[i])) { piece = d; it.remove(); break; } }
                loot.setItem(i * 9, piece != null ? piece : filler(org.bukkit.Material.GRAY_STAINED_GLASS_PANE, "<gray>" + none[i]));
            }
            for (int row = 0; row < 6; row++) {
                if (row >= 4) loot.setItem(row * 9, filler(org.bukkit.Material.LIGHT_BLUE_STAINED_GLASS_PANE, " "));
                loot.setItem(row * 9 + 1, filler(org.bukkit.Material.LIGHT_BLUE_STAINED_GLASS_PANE, row == 0 ? "<aqua>← Son armure" : " "));
            }
            for (ItemStack it : rest) loot.addItem(it);
        }

        @Override public Inventory getInventory() { return loot; }

        boolean empty() {
            for (ItemStack it : loot.getContents()) if (it != null && !it.getType().isAir() && !isFiller(it)) return false;
            return true;
        }

        /** Fait (ou refait, apres le dechargement de son troncon) l'image et sa mention. */
        void build() {
            body = (Mannequin) at.getWorld().spawnEntity(at, EntityType.MANNEQUIN);
            body.addScoreboardTag(TAG);
            body.setProfile(profile);
            body.setDescription(Component.empty());
            body.setImmovable(true);
            body.setGravity(false);
            body.setSilent(true);
            body.setInvulnerable(true);
            body.setPersistent(false);
            body.setCollidable(false);
            body.setGlowing(true);
            if (pose != Pose.STANDING) body.setPose(pose, true);
            var eq = body.getEquipment();
            eq.setHelmet(worn[0]); eq.setChestplate(worn[1]); eq.setLeggings(worn[2]); eq.setBoots(worn[3]);
            eq.setItemInMainHand(worn[4]); eq.setItemInOffHand(worn[5]);
            double top = pose == Pose.STANDING ? 2.25 : pose == Pose.SNEAKING ? 1.95 : 1.1;
            label = (TextDisplay) at.getWorld().spawnEntity(at.clone().add(0, top, 0), EntityType.TEXT_DISPLAY);
            label.addScoreboardTag(TAG);
            label.setPersistent(false);
            label.setBillboard(Display.Billboard.CENTER);
            label.setBackgroundColor(Color.fromARGB(90, 0, 40, 70));
            label.setSeeThrough(false);
            label.text(Msg.mm("<aqua>" + name + "\n<white>Clic droit pour dépouiller l'hologramme"));
        }

        void tick(long age) {
            if (!at.isChunkLoaded()) return;
            if (body == null || !body.isValid()) { clear(); build(); }
            var rnd = ThreadLocalRandom.current();
            // Le geste : avancer un peu puis revenir d'un coup fait balancer bras et jambes, sur place.
            Location to = at.clone();
            if (gesture == Gesture.RUN || gesture == Gesture.WALK) {
                int period = gesture == Gesture.RUN ? 5 : 8;
                double reach = gesture == Gesture.RUN ? 0.45 : 0.3;
                Vector dir = at.getDirection().setY(0);
                if (dir.lengthSquared() > 1e-6) to.add(dir.normalize().multiply(reach * (age % period) / period));
            } else if (gesture == Gesture.HIT && age % 9 == 0) body.swingMainHand();
            // Les parasites : un saut de cote de temps en temps, et l'image qui s'eteint un instant (son contour reste).
            if (rnd.nextInt(14) == 0) to.add(rnd.nextDouble(-0.12, 0.12), 0, rnd.nextDouble(-0.12, 0.12));
            if (blink > 0) { if (--blink == 0) body.setInvisible(false); }
            else if (rnd.nextInt(45) == 0) { body.setInvisible(true); blink = 1 + rnd.nextInt(3); }
            body.teleport(to);
            // Le bleu : une ligne de balayage qui monte le long du corps, et quelques etincelles.
            if (age % 2 == 0) {
                double h = pose == Pose.STANDING ? 1.9 : pose == Pose.SNEAKING ? 1.6 : 0.7;
                double y = (age % 40) / 40.0 * h;
                var dust = new Particle.DustOptions(BLUE, 0.7f);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    at.getWorld().spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * 0.45, y, Math.sin(a) * 0.45), 1, 0, 0, 0, 0, dust);
                }
            }
            if (rnd.nextInt(12) == 0) at.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1, 0), 3, 0.3, 0.6, 0.3, 0.02);
            if (age % 80 == 0) at.getWorld().playSound(at, Sound.BLOCK_BEACON_AMBIENT, 0.35f, 2f);
        }

        void clear() {
            if (body != null) body.remove();
            if (label != null) label.remove();
            body = null;
            label = null;
        }
    }

    private final CrossfightPlugin plugin;
    private final List<Holo> holos = new ArrayList<>();
    /** Les morts dont il faut garder le butin, notes par DeathListener (a qui il reste une vie). */
    private final Set<UUID> expected = new HashSet<>();
    /** Ou etait chaque joueur il y a quelques ticks : pour savoir s'il marchait quand il est mort. */
    private final Map<UUID, Location> lastSeen = new HashMap<>();
    private long tick;

    public Holograms(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private static ItemStack copy(ItemStack it) { return it == null ? null : it.clone(); }

    private static final org.bukkit.NamespacedKey FILLER = new org.bukkit.NamespacedKey("crossfight", "holo_vitre");

    /** Une vitre de decor du butin : on ne peut pas la prendre. */
    private static ItemStack filler(org.bukkit.Material m, String name) {
        ItemStack it = com.kiokouwhite.crossfight.util.Items.of(m, name, List.of());
        com.kiokouwhite.crossfight.util.Items.tag(it, FILLER, "1");
        return it;
    }

    private static boolean isFiller(ItemStack it) { return com.kiokouwhite.crossfight.util.Items.tag(it, FILLER) != null; }

    @EventHandler(ignoreCancelled = true)
    public void onLootClick(org.bukkit.event.inventory.InventoryClickEvent e) {
        if (e.getInventory().getHolder() instanceof Holo && (isFiller(e.getCurrentItem()) || isFiller(e.getCursor()))) e.setCancelled(true);
    }

    /** DeathListener : ce mort n'en est pas a sa derniere vie, son butin ira a son hologramme. */
    public void expect(Player p) { expected.add(p.getUniqueId()); }

    /** Les entrees (uuid) a inscrire dans l'equipe bleue des tableaux : c'est elle qui colore le contour. */
    public List<String> entries() {
        List<String> out = new ArrayList<>();
        for (Holo h : holos) if (h.body != null) out.add(h.body.getUniqueId().toString());
        return out;
    }

    /** Apres tous les autres : la liste de ce qui tombe est alors definitive (objets de capacite retires...). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        if (!expected.remove(p.getUniqueId())) return;
        if (!plugin.getConfig().getBoolean("lives.hologram", true)) return;
        Location at = p.getLocation();
        // Dans le vide, personne ne pourrait le depouiller : le butin tombe comme avant.
        if (at.getY() < at.getWorld().getMinHeight()) return;
        Location before = lastSeen.get(p.getUniqueId());
        double moved = before == null || before.getWorld() != at.getWorld() ? 0
                : Math.hypot(before.getX() - at.getX(), before.getZ() - at.getZ());
        Gesture g = p.isSprinting() ? Gesture.RUN : moved > 0.4 ? Gesture.WALK
                : p.getAttackCooldown() < 1f ? Gesture.HIT : Gesture.STILL;
        Holo h = new Holo(p, new ArrayList<>(e.getDrops()), g);
        e.getDrops().clear();
        h.build();
        holos.add(h);
        at.getWorld().playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.8f);
    }

    /**
     * /cf hologramme [course|marche|coup|fixe] : l'hologramme de ce joueur, deux blocs devant lui, avec une copie de ce
     * qu'il porte (il ne perd rien). Pour le voir sans mourir ; sa pose du moment (accroupi, nage, vol) est reprise.
     */
    public void demo(Player p, String gesture) {
        Gesture g = switch (gesture) { case "marche" -> Gesture.WALK; case "coup" -> Gesture.HIT; case "fixe" -> Gesture.STILL; default -> Gesture.RUN; };
        List<ItemStack> copy = new ArrayList<>();
        for (ItemStack it : p.getInventory().getContents()) if (it != null && !it.getType().isAir()) copy.add(it.clone());
        Holo h = new Holo(p, copy, g);
        Vector front = p.getLocation().getDirection().setY(0);
        if (front.lengthSquared() > 1e-6) h.at.add(front.normalize().multiply(2));
        h.at.setYaw(p.getLocation().getYaw() + 90);
        h.build();
        holos.add(h);
        h.at.getWorld().playSound(h.at, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.8f);
    }

    private void tick() {
        tick++;
        if (tick % 5 == 0) {
            lastSeen.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
            for (Player p : Bukkit.getOnlinePlayers()) lastSeen.put(p.getUniqueId(), p.getLocation());
        }
        if (holos.isEmpty()) return;
        long life = 20L * plugin.getConfig().getInt("lives.hologram-seconds", 300);
        for (Holo h : List.copyOf(holos)) {
            long age = tick - h.born;
            if (age > life) end(h); else h.tick(age);
        }
    }

    /** Eteint l'hologramme ; ce qu'il gardait encore tombe au sol. */
    private void end(Holo h) {
        holos.remove(h);
        for (var v : List.copyOf(h.loot.getViewers())) v.closeInventory();
        if (h.at.isChunkLoaded()) {
            for (ItemStack it : h.loot.getContents()) if (it != null && !it.getType().isAir() && !isFiller(it)) h.at.getWorld().dropItemNaturally(h.at, it);
            h.at.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, h.at.clone().add(0, 1, 0), 30, 0.3, 0.7, 0.3, 0.1);
            h.at.getWorld().playSound(h.at, Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.8f);
        }
        h.loot.clear();
        h.clear();
    }

    /** Fin de partie, arret du plugin : tout s'eteint, sans rien laisser. */
    public void removeAll() {
        for (Holo h : List.copyOf(holos)) {
            for (var v : List.copyOf(h.loot.getViewers())) v.closeInventory();
            h.clear();
        }
        holos.clear();
        expected.clear();
    }

    private Holo of(org.bukkit.entity.Entity e) {
        if (!e.getScoreboardTags().contains(TAG)) return null;
        for (Holo h : holos) if (h.body != null && h.body.getUniqueId().equals(e.getUniqueId())) return h;
        return null;
    }

    @EventHandler
    public void onClick(PlayerInteractEntityEvent e) {
        Holo h = of(e.getRightClicked());
        if (h == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND || e.getPlayer().getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        e.getPlayer().openInventory(h.loot);
        e.getPlayer().playSound(h.at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.6f);
    }

    /** Depouille : l'hologramme s'eteint des que plus personne ne le regarde. */
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holo h) || !holos.contains(h)) return;
        Bukkit.getScheduler().runTask(plugin, () -> { if (holos.contains(h) && h.empty() && h.loot.getViewers().isEmpty()) end(h); });
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity().getScoreboardTags().contains(TAG)) e.setCancelled(true);
    }
}
