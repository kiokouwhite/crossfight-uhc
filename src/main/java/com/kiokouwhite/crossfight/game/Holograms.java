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
 * L'hologramme d'un mort a qui il reste une vie : la ou il est tombe, son image reste, immobile, dans la pose qu'il
 * avait (debout, accroupi, a la nage, en vol), transparente et parcourue de parasites, comme une projection en panne.
 * Le mort ne perd presque rien : l'hologramme ne garde que la moitie de ses pommes dorees, ses objets uniques
 * (evenements, lootbox, amelioration fabriquee) et, s'il portait une piece amelioree, une amelioration d'armure pour qui
 * est en retard sur lui ; un clic droit l'ouvre comme un coffre. Vide, ou au bout de {@code lives.hologram-seconds}, il s'eteint (ce qui reste tombe alors au sol).
 *
 * La transparence : le jeu ne dessine en transparence qu'une entite invisible de la meme equipe de tableau que celui
 * qui regarde. Le mannequin est donc invisible, et chaque tableau (ScoreboardManager) l'inscrit dans l'equipe de son
 * joueur. Une image seule est presque invisible : plusieurs sont superposees. Mieux : si le pack a la version
 * hologramme du skin qu'il porte (tools/build_holo_skins.py : bleu, translucide, raye ; "holo.<skin>" dans sounds.txt),
 * le mannequin la porte, visible telle quelle, avec un contour bleu, et n'a plus besoin de cette ruse. Les parasites : par instants des tranches horizontales de couleur (bleu, violet) traversent le corps, un double de l'image
 * apparait decale de quelques centimetres, l'image se coupe ou redevient pleine ; la mention se brouille ; une ligne
 * bleue balaie le corps. L'image elle-meme ne bouge pas.
 */
public final class Holograms implements Listener {

    public static final String TAG = "cf_hologramme";
    private static final int LAYERS = 3;

    private static final Color BLUE = Color.fromRGB(0x58, 0xD8, 0xFF);

    private final class Holo implements InventoryHolder {
        final Location at;
        final String name;
        final ResolvableProfile profile;
        final Pose pose;
        final ItemStack[] worn;          // casque, plastron, jambieres, bottes, main, autre main
        final Inventory loot;
        final long born = tick;
        Mannequin body;
        /** Le double : la meme image, cachee, qui apparait decalee de quelques centimetres pendant un parasite. */
        Mannequin ghost;
        final List<TextDisplay> bars = new ArrayList<>();
        /** D'autres images au meme endroit : une seule est presque invisible, leurs transparences s'additionnent. */
        final List<Mannequin> layers = new ArrayList<>();
        /** Vrai si son personnage a un skin d'hologramme dans le pack : l'image est alors bleue et translucide d'elle-meme. */
        final boolean tinted;
        TextDisplay label;
        int blink;

        /** Les pieces d'armure ameliorees (diamant, netherite) qu'il portait : casque, plastron, jambieres, bottes. */
        final boolean[] upgraded = new boolean[4];

        Holo(Player p, List<ItemStack> spoils) {
            this.at = p.getLocation().clone();
            this.at.setPitch(0);
            this.name = p.getName();
            // Le skin qu'il porte (son personnage, ou une forme : le Titan d'Eren) a-t-il sa version hologramme dans le pack ?
            String id = com.kiokouwhite.crossfight.util.Skins.wornBy(p);
            this.tinted = id != null && com.kiokouwhite.crossfight.util.Sounds.has("holo." + id);
            // Le skin bleu du pack remplace l'image du skin ; le reste du profil (modele fin ou large) ne change pas.
            this.profile = !tinted ? ResolvableProfile.resolvableProfile(p.getPlayerProfile())
                    : ResolvableProfile.resolvableProfile().uuid(p.getUniqueId()).name(p.getName())
                            .addProperties(p.getPlayerProfile().getProperties())
                            // Le modele (bras fins ou larges) est redit : la texture bleue a la forme du skin porte.
                            .skinPatch(b -> b.body(net.kyori.adventure.key.Key.key("crossfight", "entity/holo/" + id))
                                    .model(p.getPlayerProfile().getTextures().getSkinModel())).build();
            Pose now = p.getPose();
            this.pose = now == Pose.SNEAKING || now == Pose.SWIMMING || now == Pose.FALL_FLYING ? now : Pose.STANDING;
            var eq = p.getEquipment();
            boolean hide = plugin.getConfig().getBoolean("visuals.hide-armor", true);
            this.worn = new ItemStack[] {
                    hide ? null : copy(eq.getHelmet()), hide ? null : copy(eq.getChestplate()),
                    hide ? null : copy(eq.getLeggings()), hide ? null : copy(eq.getBoots()),
                    copy(eq.getItemInMainHand()), copy(eq.getItemInOffHand()) };
            // Le butin : la moitie de ses pommes dorees, ses objets uniques, et une amelioration d'armure s'il en portait une.
            this.loot = Bukkit.createInventory(this, 18, Msg.mm("<aqua>Hologramme de " + name));
            for (ItemStack it : spoils) if (it != null && !it.getType().isAir()) loot.addItem(it);
            ItemStack[] armour = { eq.getHelmet(), eq.getChestplate(), eq.getLeggings(), eq.getBoots() };
            boolean any = false;
            for (int i = 0; i < 4; i++) { upgraded[i] = better(armour[i]); any |= upgraded[i]; }
            if (any) {
                ItemStack up = ArmorUpgrades.item();
                com.kiokouwhite.crossfight.util.Items.tag(up, TOKEN, "1");
                loot.addItem(up);
            }
        }

        @Override public Inventory getInventory() { return loot; }

        boolean empty() {
            for (ItemStack it : loot.getContents()) if (it != null && !it.getType().isAir() && !isFiller(it)) return false;
            return true;
        }

        /** Fait (ou refait, apres le dechargement de son troncon) l'image et sa mention. */
        void build() {
            body = image(at);
            body.setGlowing(tinted);
            ghost = image(at);
            if (!tinted) for (int i = 0; i < LAYERS; i++) layers.add(image(at));
            for (Player v : at.getWorld().getPlayers()) v.hideEntity(plugin, ghost);
            double top = pose == Pose.STANDING ? 2.25 : pose == Pose.SNEAKING ? 1.95 : 1.1;
            label = (TextDisplay) at.getWorld().spawnEntity(at.clone().add(0, top, 0), EntityType.TEXT_DISPLAY);
            label.addScoreboardTag(TAG);
            label.setPersistent(false);
            label.setBillboard(Display.Billboard.CENTER);
            label.setBackgroundColor(Color.fromARGB(90, 0, 40, 70));
            label.setSeeThrough(false);
            label.text(text(false));
        }

        private Mannequin image(Location where) {
            Mannequin m = (Mannequin) where.getWorld().spawnEntity(where, EntityType.MANNEQUIN);
            m.addScoreboardTag(TAG);
            m.setProfile(profile);
            m.setDescription(Component.empty());
            m.setImmovable(true);
            m.setGravity(false);
            m.setSilent(true);
            m.setInvulnerable(true);
            m.setPersistent(false);
            m.setCollidable(false);
            m.setInvisible(!tinted);
            if (pose != Pose.STANDING) m.setPose(pose, true);
            var eq = m.getEquipment();
            eq.setHelmet(worn[0]); eq.setChestplate(worn[1]); eq.setLeggings(worn[2]); eq.setBoots(worn[3]);
            eq.setItemInMainHand(worn[4]); eq.setItemInOffHand(worn[5]);
            return m;
        }

        /** Un panneau de couleur tourne vers celui qui regarde, et avance vers lui d'un demi-bloc (devant l'image). */
        private TextDisplay panel(Location where, Color colour, float wide, float tall) {
            TextDisplay d = (TextDisplay) where.getWorld().spawnEntity(where, EntityType.TEXT_DISPLAY);
            d.addScoreboardTag(TAG);
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.VERTICAL);
            d.text(Component.text("      "));
            d.setBackgroundColor(colour);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0f, 0f, 0.5f), new org.joml.Quaternionf(),
                    new org.joml.Vector3f(wide, tall, 1f), new org.joml.Quaternionf()));
            return d;
        }

        /** Une barre horizontale de couleur, fine et large, a une hauteur du corps : une tranche de l'image qui decroche. */
        private void bar(ThreadLocalRandom rnd, double height) {
            double side = rnd.nextDouble(-0.35, 0.35);
            Vector across = new Vector(-Math.sin(Math.toRadians(at.getYaw() + 90)), 0, Math.cos(Math.toRadians(at.getYaw() + 90))).multiply(side);
            int[] tint = rnd.nextInt(5) == 0 ? new int[]{0xC0, 0x70, 0xFF} : rnd.nextInt(5) == 0 ? new int[]{0xE0, 0xF8, 0xFF} : new int[]{0x40, 0xB8, 0xFF};
            TextDisplay d = panel(at.clone().add(across).add(0, rnd.nextDouble(0.05, height), 0),
                    Color.fromARGB(rnd.nextInt(120, 210), tint[0], tint[1], tint[2]), rnd.nextFloat(1.2f, 4.5f), rnd.nextFloat(0.15f, 0.9f));
            bars.add(d);
        }

        void tick(long age) {
            if (!at.isChunkLoaded()) return;
            if (body == null || !body.isValid()) { clear(); build(); }
            var rnd = ThreadLocalRandom.current();
            // Les parasites, sans jamais deplacer l'image : quelques ticks ou la projection decroche, puis elle revient.
            // Des tranches horizontales de couleur traversent le corps, son double apparait decale (l'image bave), et
            // parfois elle se coupe ou redevient pleine un instant.
            double h = pose == Pose.STANDING ? 1.9 : pose == Pose.SNEAKING ? 1.6 : 0.7;
            for (Player v : at.getWorld().getPlayers()) if (blink == 0 && v.canSee(ghost)) v.hideEntity(plugin, ghost);
            if (blink > 0) {
                if (--blink == 0) {
                    body.setInvisible(!tinted);
                    for (Player v : at.getWorld().getPlayers()) { v.showEntity(plugin, body); for (Mannequin m : layers) v.showEntity(plugin, m); v.hideEntity(plugin, ghost); }
                    for (TextDisplay d : bars) d.remove();
                    bars.clear();
                    label.text(text(false));
                } else { bar(rnd, h); if (rnd.nextBoolean()) bar(rnd, h); }
            } else if (rnd.nextInt(6) == 0) {
                blink = 3 + rnd.nextInt(6);
                int kind = rnd.nextInt(10);
                if (kind == 0) body.setInvisible(false);                                                        // image pleine
                else if (kind <= 2) for (Player v : at.getWorld().getPlayers()) { v.hideEntity(plugin, body); for (Mannequin m : layers) v.hideEntity(plugin, m); }     // coupure
                if (kind >= 2) {                                                                                // l'image bave
                    Location off = at.clone().add(rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.06, 0.06), rnd.nextDouble(-0.3, 0.3));
                    ghost.teleport(off);
                    for (Player v : at.getWorld().getPlayers()) v.showEntity(plugin, ghost);
                }
                for (int i = 4 + rnd.nextInt(5); i > 0; i--) bar(rnd, h);
                label.text(text(true));
                at.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, rnd.nextDouble(0.2, 1.7), 0), 6, 0.3, 0.05, 0.3, 0.03);
                if (rnd.nextInt(3) == 0) at.getWorld().playSound(at, Sound.BLOCK_REDSTONE_TORCH_BURNOUT, 0.25f, 1.9f);
            }
            // Le bleu : une ligne de balayage qui monte le long du corps, et quelques etincelles.
            if (age % 2 == 0) {
                double y = (age % 40) / 40.0 * h;
                var dust = new Particle.DustOptions(BLUE, 1.1f);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    at.getWorld().spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * 0.45, y, Math.sin(a) * 0.45), 1, 0, 0, 0, 0, dust);
                }
            }
            if (rnd.nextInt(4) == 0) at.getWorld().spawnParticle(Particle.DUST, at.clone().add(0, 1, 0), 4, 0.35, 0.8, 0.35, 0, new Particle.DustOptions(BLUE, 0.6f));
            if (rnd.nextInt(8) == 0) at.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1, 0), 3, 0.3, 0.6, 0.3, 0.02);
            if (age % 80 == 0) at.getWorld().playSound(at, Sound.BLOCK_BEACON_AMBIENT, 0.35f, 2f);
        }

        /** La mention ; brouillee, quelques lettres sont remplacees par des signes. */
        Component text(boolean scrambled) {
            String line = "Clic droit pour dépouiller l'hologramme";
            if (scrambled) {
                var rnd = ThreadLocalRandom.current();
                StringBuilder b = new StringBuilder(line);
                for (int i = 0; i < 6; i++) { int k = rnd.nextInt(b.length()); if (b.charAt(k) != ' ') b.setCharAt(k, "#%&/01_▒".charAt(rnd.nextInt(8))); }
                line = b.toString();
            }
            if (empty()) line = scrambled ? "Ri#n à d_pou1ller" : "Rien à dépouiller";
            return Msg.mm("<aqua>" + name + "\n<white>").append(Component.text(line));
        }

        void clear() {
            if (body != null) body.remove();
            if (ghost != null) ghost.remove();
            for (TextDisplay d : bars) d.remove();
            bars.clear();
            ghost = null;
            for (Mannequin m : layers) m.remove();
            layers.clear();
            if (label != null) label.remove();
            body = null;
            label = null;
        }
    }

    private final CrossfightPlugin plugin;
    private final List<Holo> holos = new ArrayList<>();
    /** Les morts dont il faut garder le butin, notes par DeathListener (a qui il reste une vie). */
    private final Set<UUID> expected = new HashSet<>();
    /** Ce qu'on ajoute au butin de l'hologramme d'un mort attendu (bring). */
    private final Map<UUID, List<ItemStack>> brought = new HashMap<>();
    private long tick;

    public Holograms(CrossfightPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private static ItemStack copy(ItemStack it) { return it == null ? null : it.clone(); }

    /** L'amelioration d'armure d'un hologramme : seul peut la prendre celui dont l'armure est en retard sur celle du mort. */
    private static final org.bukkit.NamespacedKey TOKEN = new org.bukkit.NamespacedKey("crossfight", "holo_amelioration");

    private static boolean isToken(ItemStack it) { return com.kiokouwhite.crossfight.util.Items.tag(it, TOKEN) != null; }

    /** Une piece d'armure amelioree : en diamant ou en netherite. */
    private static boolean better(ItemStack it) {
        if (it == null) return false;
        String m = it.getType().name();
        return (m.startsWith("DIAMOND_") || m.startsWith("NETHERITE_")) && it.getType().getEquipmentSlot() != EquipmentSlot.HAND;
    }

    /** Ce qu'on peut prendre a un mort : ses objets uniques (evenements, lootbox, amelioration d'armure fabriquee). */
    private static boolean unique(ItemStack it) {
        return RyukBoredom.isNote(it) || SukunaFingers.isFinger(it) || StandArrow.isArrow(it) || Lootbox.isLoot(it) || ArmorUpgrades.isUpgrade(it);
    }

    /**
     * Retire de l'inventaire du mort (ou copie, pour /cf hologramme) ce que son hologramme gardera : la moitie de ses
     * pommes dorees (arrondie en dessous) et ses objets uniques. Tout le reste lui reste.
     */
    private static List<ItemStack> spoils(Player p, boolean take) {
        List<ItemStack> out = new ArrayList<>();
        var inv = p.getInventory();
        for (org.bukkit.Material apple : new org.bukkit.Material[]{org.bukkit.Material.GOLDEN_APPLE, org.bukkit.Material.ENCHANTED_GOLDEN_APPLE}) {
            int total = 0;
            for (ItemStack it : inv.getContents()) if (it != null && it.getType() == apple && !unique(it)) total += it.getAmount();
            int half = total / 2, left = half;
            for (int i = 0; i < inv.getSize() && left > 0 && take; i++) {
                ItemStack it = inv.getItem(i);
                if (it == null || it.getType() != apple || unique(it)) continue;
                int n = Math.min(left, it.getAmount());
                left -= n;
                if (n == it.getAmount()) inv.setItem(i, null); else { it.setAmount(it.getAmount() - n); inv.setItem(i, it); }
            }
            for (int n = half; n > 0; n -= 64) out.add(new ItemStack(apple, Math.min(64, n)));
        }
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || !unique(it)) continue;
            out.add(it.clone());
            if (take) inv.setItem(i, null);
        }
        return out;
    }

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
        if (!(e.getInventory().getHolder() instanceof Holo h)) return;
        if (isFiller(e.getCurrentItem()) || isFiller(e.getCursor())) { e.setCancelled(true); return; }
        // L'amelioration d'armure : pour qui porte, a la meme place, une piece moins bonne que celle du mort.
        if (isToken(e.getCurrentItem()) && e.getWhoClicked() instanceof Player who) {
            ItemStack[] mine = { who.getInventory().getHelmet(), who.getInventory().getChestplate(), who.getInventory().getLeggings(), who.getInventory().getBoots() };
            boolean behind = false;
            for (int i = 0; i < 4; i++) behind |= h.upgraded[i] && !better(mine[i]);
            if (!behind) {
                e.setCancelled(true);
                Msg.actionBar(who, "<red>Ton armure vaut déjà la sienne : cette amélioration n'est pas pour toi.");
            }
        }
    }

    /** DeathListener : ce mort n'en est pas a sa derniere vie, son butin ira a son hologramme. */
    public void expect(Player p) { expected.add(p.getUniqueId()); brought.remove(p.getUniqueId()); }

    /**
     * Un objet de plus pour l'hologramme de ce mort attendu (sa depouille, pour l'Oignon de Forest of Hope :
     * game/Pikmin.java). Sans hologramme (regle coupee), il tombe la ou le joueur est mort.
     */
    public void bring(Player p, ItemStack it) {
        if (it != null && !it.getType().isAir()) brought.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>()).add(it);
    }

    /**
     * Les entrees (uuid) que chaque tableau inscrit dans l'equipe de son joueur : les images au skin d'origine, que le
     * jeu ne dessine en transparence que pour un coequipier.
     */
    public List<String> entries() {
        List<String> out = new ArrayList<>();
        for (Holo h : holos) {
            if (h.tinted || h.body == null) continue;
            out.add(h.body.getUniqueId().toString());
            if (h.ghost != null) out.add(h.ghost.getUniqueId().toString());
            for (Mannequin m : h.layers) out.add(m.getUniqueId().toString());
        }
        return out;
    }

    /** Les images au skin bleu du pack : chaque tableau les inscrit dans une equipe bleue, qui colore leur contour. */
    public List<String> tintedEntries() {
        List<String> out = new ArrayList<>();
        for (Holo h : holos) {
            if (!h.tinted || h.body == null) continue;
            out.add(h.body.getUniqueId().toString());
            if (h.ghost != null) out.add(h.ghost.getUniqueId().toString());
        }
        return out;
    }

    /** Le mort garde tout (DeathListener), sauf ce que son hologramme lui prend : voir spoils. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getPlayer();
        List<ItemStack> more = brought.remove(p.getUniqueId());
        if (!expected.remove(p.getUniqueId())) return;
        Location at = p.getLocation();
        // Dans le vide, personne ne pourrait le depouiller : le butin tombe comme avant.
        if (!plugin.getConfig().getBoolean("lives.hologram", true) || at.getY() < at.getWorld().getMinHeight()) {
            if (more != null) for (ItemStack it : more) at.getWorld().dropItemNaturally(at, it);
            return;
        }
        Holo h = new Holo(p, spoils(p, true));
        if (more != null) for (ItemStack it : more) h.loot.addItem(it);
        h.build();
        holos.add(h);
        at.getWorld().playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.8f);
    }

    /**
     * /cf hologramme : l'hologramme de ce joueur, deux blocs devant lui, avec une copie de ce qu'on lui prendrait (il ne
     * perd rien). Pour le voir sans mourir ; sa pose du moment (accroupi, nage, vol) est reprise.
     */
    public void demo(Player p) {
        Holo h = new Holo(p, spoils(p, false));
        Vector front = p.getLocation().getDirection().setY(0);
        if (front.lengthSquared() > 1e-6) h.at.add(front.normalize().multiply(2));
        h.at.setYaw(p.getLocation().getYaw() + 90);
        h.build();
        holos.add(h);
        h.at.getWorld().playSound(h.at, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.8f);
    }

    private void tick() {
        tick++;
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
            for (ItemStack it : h.loot.getContents()) if (it != null && !it.getType().isAir() && !isFiller(it) && !isToken(it)) h.at.getWorld().dropItemNaturally(h.at, it);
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
        brought.clear();
    }

    private Holo of(org.bukkit.entity.Entity e) {
        if (!e.getScoreboardTags().contains(TAG)) return null;
        for (Holo h : holos) {
            if (h.body != null && h.body.getUniqueId().equals(e.getUniqueId())) return h;
            if (h.ghost != null && h.ghost.getUniqueId().equals(e.getUniqueId())) return h;
            for (Mannequin m : h.layers) if (m.getUniqueId().equals(e.getUniqueId())) return h;
        }
        return null;
    }

    @EventHandler
    public void onClick(PlayerInteractEntityEvent e) {
        Holo h = of(e.getRightClicked());
        if (h == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND || e.getPlayer().getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        if (h.empty()) { Msg.actionBar(e.getPlayer(), "<gray>Cet hologramme n'a rien à dépouiller."); return; }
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
