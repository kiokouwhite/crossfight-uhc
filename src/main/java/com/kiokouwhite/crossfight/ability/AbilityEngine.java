package com.kiokouwhite.crossfight.ability;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.character.Character;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Items;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Coeur du systeme de capacites : donne les items, ecoute les clics, fait
 * avancer les temps de chargement et les barres, et affiche l'etat au joueur.
 */
public final class AbilityEngine implements Listener {

    public static final NamespacedKey ABILITY_KEY = new NamespacedKey("crossfight", "ability");
    public static final NamespacedKey WEAPON_KEY = new NamespacedKey("crossfight", "weapon");

    private final CrossfightPlugin plugin;
    /** Etat par joueur puis par identifiant de capacite. */
    private final Map<UUID, Map<String, AbilityState>> states = new HashMap<>();
    private BukkitTask tickTask;
    /** Barres de jauge affichees : joueur -> id de capacite -> barre. */
    private final Map<UUID, Map<String, net.kyori.adventure.bossbar.BossBar>> gaugeBars = new HashMap<>();

    public AbilityEngine(CrossfightPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) tickTask.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) { unequip(p); clearGaugeBars(p); }
        states.clear();
    }

    // ------------------------------------------------------------------ etat

    public AbilityState state(Player p, Ability ability) {
        return states.computeIfAbsent(p.getUniqueId(), u -> new HashMap<>())
                .computeIfAbsent(ability.id(), k -> new AbilityState());
    }

    public void clearStates(Player p) {
        states.remove(p.getUniqueId());
    }

    /** Efface les temps de chargement en cours de tout le monde (/cf cooldown off) et remet les icones en couleurs. */
    public void clearAllCooldowns() {
        for (var perPlayer : states.values()) for (AbilityState st : perPlayer.values()) st.clearCooldown();
        if (plugin.cooldownIcons() != null) for (Player p : Bukkit.getOnlinePlayers()) plugin.cooldownIcons().refresh(p);
    }

    // ---------------------------------------------------------------- jauges

    /** Met a jour (ou cree) la barre de jauge d'une capacite activable. */
    private void updateGaugeBar(Player p, ToggleAbility t, AbilityState st) {
        Map<String, net.kyori.adventure.bossbar.BossBar> bars = gaugeBars.computeIfAbsent(p.getUniqueId(), u -> new HashMap<>());
        if (!t.gaugeShown(p, st)) {
            net.kyori.adventure.bossbar.BossBar hidden = bars.remove(t.id());
            if (hidden != null) p.hideBossBar(hidden);
            return;
        }
        float progress = (float) Math.max(0.0, Math.min(1.0, st.gauge() / Math.max(1.0, t.gaugeMax(p, st))));
        String custom = t.gaugeTitle(p, st);
        net.kyori.adventure.text.Component title = Msg.mm(custom != null ? custom : (st.isEnabled() ? "<aqua>" : "<gray>") + t.name()
                + (st.isEnabled() ? " <white>(actif)" : "") + " <dark_gray>" + (int) st.gauge() + "%");
        net.kyori.adventure.bossbar.BossBar.Color color = st.isEnabled() ? net.kyori.adventure.bossbar.BossBar.Color.BLUE : net.kyori.adventure.bossbar.BossBar.Color.WHITE;
        net.kyori.adventure.bossbar.BossBar bar = bars.get(t.id());
        if (bar == null) {
            bar = net.kyori.adventure.bossbar.BossBar.bossBar(title, progress, color, net.kyori.adventure.bossbar.BossBar.Overlay.NOTCHED_10);
            bars.put(t.id(), bar);
            p.showBossBar(bar);
        } else {
            bar.name(title);
            bar.progress(progress);
            bar.color(color);
        }
    }

    /** Retire toutes les barres de jauge d'un joueur. */
    public void clearGaugeBars(Player p) {
        Map<String, net.kyori.adventure.bossbar.BossBar> bars = gaugeBars.remove(p.getUniqueId());
        if (bars != null) for (var bar : bars.values()) p.hideBossBar(bar);
    }

    // ------------------------------------------------------------ equipement

    /** Donne au joueur son arme et ses items de capacite, et declenche les passifs. */
    public void equip(Player p) {
        CfPlayer cf = plugin.players().get(p);
        Character ch = cf.character();
        if (ch == null) return;

        PlayerInventory inv = p.getInventory();
        ItemStack weapon = ch.createWeapon();
        if (weapon != null) {
            decorateWeapon(weapon, ch);
            inv.setItem(0, weapon);
        }
        int slot = 1;
        for (Ability a : ch.abilities()) {
            if (!a.hasItem()) continue;
            if (slot == 8) slot = 9; // le slot 8 est reserve a l'ultime
            inv.setItem(slot++, a.createItem(ch));
        }
        if (ch.ultimate() != null) {
            inv.setItem(8, ch.ultimate().createItem());
        }
        for (Ability a : ch.allAbilities(p)) {
            a.onEquip(p, cf);
        }
        if (ch.licence() != null && ch.licence().mechanic() != null) ch.licence().mechanic().onEquip(p);
        Boosts.apply(p);
        plugin.legacyCombat().apply(p);
    }

    /** Tague l'arme et y ajoute la description des capacites qui lui sont liees. */
    public static ItemStack decorateWeapon(ItemStack weapon, Character ch) {
        Items.tag(weapon, WEAPON_KEY, ch.id());
        // La premiere capacite non passive portee par l'arme repond au clic droit sur celle-ci.
        for (Ability a : ch.allAbilities()) {
            if (a.isWeaponBound() && a.type() != AbilityType.PASSIVE) { Items.tag(weapon, ABILITY_KEY, a.id()); break; }
        }
        var meta = weapon.getItemMeta();
        List<net.kyori.adventure.text.Component> lore = meta.lore() == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(meta.lore());
        for (Ability a : ch.allAbilities()) {
            if (!a.isWeaponBound()) continue;
            for (String line : a.weaponLore()) lore.add(Msg.mm("<!italic>" + line));
        }
        meta.lore(lore);
        weapon.setItemMeta(meta);
        return weapon;
    }

    /** Retire les items de capacite et appelle les hooks de fin. */
    public void unequip(Player p) {
        CfPlayer cf = plugin.players().get(p);
        Character ch = cf.character();
        if (ch != null) {
            for (Ability a : ch.allAbilities(p)) {
                AbilityState st = state(p, a);
                if (a instanceof ToggleAbility t && st.isEnabled()) {
                    st.setEnabled(false);
                    t.onDisable(p, cf, st);
                }
                a.onUnequip(p, cf);
            }
            if (ch.licence() != null && ch.licence().mechanic() != null) ch.licence().mechanic().onUnequip(p);
        }
        removeAbilityItems(p.getInventory());
        com.kiokouwhite.crossfight.util.Stealth.revealAll(p);
        clearGaugeBars(p);
    }

    // ------------------------------------------------------------ dispatch

    /** Degats joueur contre joueur : previent les capacites de l'attaquant puis de la victime. */
    public void dispatchDamage(Player attacker, org.bukkit.entity.LivingEntity victim, org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        CfPlayer acf = plugin.players().get(attacker);
        if (acf.character() != null) {
            for (Ability a : acf.character().allAbilities(attacker)) {
                try { a.onDealDamage(attacker, victim, e, state(attacker, a)); }
                catch (Exception ex) { plugin.getLogger().warning("onDealDamage " + a.id() + " : " + ex); }
            }
        }
    }

    /** Degats recus par un joueur, toute source. */
    public void dispatchDamaged(Player victim, org.bukkit.event.entity.EntityDamageEvent e) {
        CfPlayer vcf = plugin.players().get(victim);
        if (vcf.character() != null) {
            for (Ability a : vcf.character().allAbilities(victim)) {
                try { a.onDamaged(victim, e, state(victim, a)); }
                catch (Exception ex) { plugin.getLogger().warning("onDamaged " + a.id() + " : " + ex); }
            }
        }
    }

    public void dispatchKill(Player killer, Player victim) {
        CfPlayer kcf = plugin.players().get(killer);
        if (kcf.character() != null) {
            for (Ability a : kcf.character().allAbilities(killer)) {
                try { a.onKill(killer, victim, state(killer, a)); }
                catch (Exception ex) { plugin.getLogger().warning("onKill " + a.id() + " : " + ex); }
            }
            var lic = kcf.character().licence();
            if (lic != null && lic.mechanic() != null) lic.mechanic().onKill(killer, victim);
        }
    }

    /** Retourne true si une capacite prend la mort en charge (pas de perte de vie). */
    public boolean dispatchDeath(Player p) {
        CfPlayer cf = plugin.players().get(p);
        boolean handled = false;
        if (cf.character() != null) {
            for (Ability a : cf.character().allAbilities(p)) {
                try { if (a.onDeath(p, cf, state(p, a))) handled = true; }
                catch (Exception ex) { plugin.getLogger().warning("onDeath " + a.id() + " : " + ex); }
            }
            var lic = cf.character().licence();
            if (lic != null && lic.mechanic() != null) lic.mechanic().onDeath(p);
        }
        return handled;
    }

    /** Tick des particularites de licence, appele chaque seconde par la partie. */
    public void tickMechanics() {
        for (Player p : actors()) {
            CfPlayer cf = plugin.players().get(p);
            Character ch = cf.character();
            if (ch == null || ch.licence() == null || ch.licence().mechanic() == null) continue;
            if (cf.isWaitingRespawn() || !cf.isAlive()) continue;
            try { ch.licence().mechanic().tick(p); }
            catch (Exception ex) { plugin.getLogger().warning("tick licence " + ch.licence().id() + " : " + ex); }
        }
    }

    public static void removeAbilityItems(PlayerInventory inv) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (isAbilityItem(it) || isWeaponItem(it)) inv.setItem(i, null);
        }
    }

    public static boolean isAbilityItem(ItemStack it) {
        return Items.tag(it, ABILITY_KEY) != null;
    }

    /** Vrai si le clic droit de cet objet lance une capacite de ce joueur : il ne sert alors a rien d'autre (parade de l'epee...). */
    public boolean rightClickTaken(Player p, ItemStack it) {
        String id = Items.tag(it, ABILITY_KEY);
        if (id == null) return false;
        if (!isWeaponItem(it)) return true;
        CfPlayer cf = plugin.players().get(p);
        Ability a = cf == null || cf.character() == null ? null : cf.character().ability(p, id);
        return a != null && a.type() != AbilityType.PASSIVE;
    }

    public static boolean isWeaponItem(ItemStack it) {
        return Items.tag(it, WEAPON_KEY) != null;
    }

    // ------------------------------------------------------------------ tick

    /**
     * Ceux dont les capacites tournent : les joueurs en ligne, et les joueurs pilotes des mannequins du
     * mode test en troisieme personne.
     */
    private List<Player> actors() {
        List<Player> out = new java.util.ArrayList<>(Bukkit.getOnlinePlayers());
        out.addAll(com.kiokouwhite.crossfight.util.MannequinPlayer.all());
        return out;
    }

    private void tickAll() {
        if (!plugin.game().isRunning()) return;
        boolean hideArmor = plugin.getConfig().getBoolean("visuals.hide-armor", true);
        for (Player p : actors()) {
            CfPlayer cf = plugin.players().get(p);
            Character ch = cf.character();
            if (ch == null || cf.isWaitingRespawn() || !cf.isAlive()) continue;
            boolean pilot = com.kiokouwhite.crossfight.util.MannequinPlayer.isProxy(p);
            if (!pilot) com.kiokouwhite.crossfight.util.Revived.tick(p);
            // L'armure n'est jamais visible sur les joueurs : chacun garde l'apparence de son personnage.
            if (!pilot && hideArmor && !com.kiokouwhite.crossfight.util.Stealth.isArmorHidden(p)) com.kiokouwhite.crossfight.util.Stealth.hideArmorOnly(p);
            StringBuilder bar = new StringBuilder();
            for (Ability a : ch.allAbilities(p)) {
                AbilityState st = state(p, a);
                try {
                    a.tick(p, cf, st);
                    if (a instanceof ToggleAbility t) {
                        tickToggle(p, cf, t, st);
                        if (t.hasGauge()) updateGaugeBar(p, t, st);
                    }
                } catch (Exception ex) {
                    plugin.getLogger().warning("Erreur dans la capacite " + a.id() + " : " + ex);
                }
                appendBar(bar, a, st, cf);
            }
            // Pas de barre de capacites sur l'ecran de selection (un testeur qui l'essaie a deja un personnage).
            // Le joueur peut cacher cette ligne (/cf hud) ; pour un mannequin pilote, c'est le reglage de son testeur.
            java.util.UUID viewerId = pilot ? com.kiokouwhite.crossfight.util.MannequinPlayer.controllerId(p) : p.getUniqueId();
            Player viewer = viewerId == null ? null : Bukkit.getPlayer(viewerId);
            boolean shown = viewer == null || com.kiokouwhite.crossfight.hud.HudPrefs.Pref.CAPACITES.of(viewer);
            if (shown && !bar.isEmpty() && !Msg.actionBarBusy(p) && !plugin.selection().isViewing(p)) Msg.sendActionBar(p, Msg.mm(bar.toString()));
            // Le temps de recharge ecrit sur les icones (hud/CooldownIcons) : relu ici, il dit le meme nombre que la barre.
            if (!pilot && plugin.cooldownIcons() != null) plugin.cooldownIcons().refresh(p);
        }
    }

    private void tickToggle(Player p, CfPlayer cf, ToggleAbility t, AbilityState st) {
        if (st.isEnabled()) {
            st.setGauge(st.gauge() - t.drainPerSecond());
            t.tickActive(p, cf, st);
            if (st.gauge() <= 0) {
                st.setEnabled(false);
                t.onDisable(p, cf, st);
                Msg.send(p, "<red>" + t.name() + " s'est desactivee, barre vide.");
                // Sa replique de jauge vide, si le pack en a une ("<capacite>_vide" : Neon, « il faut que je recharge »).
                com.kiokouwhite.crossfight.util.Sounds.voice(p, t.id() + "_vide");
            }
        } else {
            st.setGauge(st.gauge() + t.regenPerSecond());
        }
    }

    private void appendBar(StringBuilder bar, Ability a, AbilityState st, CfPlayer cf) {
        String piece;
        Player owner = cf.bukkit();
        if (owner != null && !a.showInBar(owner, cf, st)) return;
        // L'icone de la capacite devant son nom (celle de son objet), pour qui a charge le pack complet. En blanc :
        // un glyphe prend la couleur du texte qui l'entoure.
        String glyph = owner != null && com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(owner) ? Ability.iconGlyph(a.id()) : "";
        String icon = glyph.isEmpty() ? "" : "<white>" + glyph + "</white>";
        String custom = owner == null ? null : a.barText(owner, cf, st);
        if (custom != null) {
            if (!bar.isEmpty()) bar.append(" <dark_gray>| ");
            bar.append(icon).append(custom);
            return;
        }
        switch (a.type()) {
            case ACTIVE -> piece = st.onCooldown()
                    ? "<gray>" + a.name() + " <red>" + st.cooldownLeftSeconds() + "s"
                    : "<green>" + a.name() + " ✔";
            case TOGGLE -> {
                if (((ToggleAbility) a).hasGauge()) return; // affichee par sa barre de jauge
                piece = (st.isEnabled() ? "<aqua>" : "<gray>") + a.name() + (st.isEnabled() ? " <white>actif" : "");
            }
            case SWITCH -> piece = "<yellow>" + a.name() + " <white>[" + ((SwitchAbility) a).modeName(st.mode()) + "]";
            case ULTIMATE -> {
                // avec l'orbe de l'ultime a l'ecran, la barre n'a plus a dire ou il en est
                if (owner != null && plugin.effectHud() != null && plugin.effectHud().showsUltimate(owner)) return;
                piece = cf.isUltimateLocked()
                    ? "<dark_purple>Ultime en cours"
                    : cf.isUltimateReady()
                    ? "<light_purple><bold>ULTIME PRET</bold>"
                    : "<light_purple>Ultime " + (int) cf.ultimateCharge() + "%";
            }
            default -> { return; }
        }
        if (!bar.isEmpty()) bar.append(" <dark_gray>| ");
        bar.append(icon).append(piece);
    }

    // ----------------------------------------------------------- activation

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        // En troisieme personne, ce sont les capacites du mannequin que le testeur declenche (game.ThirdPerson).
        if (plugin.testMode() != null && plugin.testMode().thirdPerson().isActive(e.getPlayer())) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        String id = Items.tag(item, ABILITY_KEY);
        if (id == null) return;
        // Clic droit sur un coffre, une porte... : on laisse faire sauf si le joueur est accroupi.
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && isInteractable(e.getClickedBlock().getType()) && !e.getPlayer().isSneaking()) {
            return;
        }
        // L'arme garde son usage normal (arc, etc.) : on n'annule que pour les items purs de capacite,
        // sauf si la capacite de l'arme gere elle-meme le clic.
        CfPlayer cfEarly = plugin.players().get(e.getPlayer());
        Ability early = cfEarly.character() == null ? null : cfEarly.character().ability(e.getPlayer(), id);
        // Certains items de capacite se bandent / s'utilisent comme en vanilla (arc) : la capacite ecoute ses propres events.
        if (early != null && early.vanillaUse() && plugin.game().isRunning()) return;
        if (!isWeaponItem(item) || (early != null && early.type() != AbilityType.PASSIVE)) e.setCancelled(true);

        Player p = e.getPlayer();
        if (!plugin.game().isRunning()) {
            Msg.send(p, "<red>La partie n'a pas commence.");
            return;
        }
        CfPlayer cf = plugin.players().get(p);
        Character ch = cf.character();
        if (ch == null) return;
        Ability a = ch.ability(p, id);
        if (a == null) return;
        use(p, cf, a);
    }

    /** Blocs dont le clic droit a un usage (coffres, portes, tables...). */
    public static boolean isInteractable(org.bukkit.Material m) {
        String n = m.name();
        return n.contains("CHEST") || n.contains("DOOR") || n.contains("GATE") || n.contains("BUTTON") || n.contains("LEVER")
                || n.contains("FURNACE") || n.contains("TABLE") || n.contains("ANVIL") || n.contains("BARREL") || n.contains("SHULKER")
                || n.contains("BED") || n.contains("SIGN") || n.contains("TRAPDOOR") || n.contains("HOPPER") || n.contains("DISPENSER")
                || n.contains("DROPPER") || n.contains("REPEATER") || n.contains("COMPARATOR") || n.contains("GRINDSTONE")
                || n.contains("LOOM") || n.contains("STONECUTTER") || n.contains("LECTERN") || n.contains("BREWING")
                || n.contains("BEACON") || n.contains("CAMPFIRE") || n.contains("NOTE_BLOCK") || n.contains("JUKEBOX")
                || n.contains("CAULDRON") || n.contains("COMPOSTER") || n.contains("BELL") || n.contains("CRAFTER");
    }

    public void use(Player p, CfPlayer cf, Ability a) {
        // Le HUD sait ainsi laquelle sert, quand plusieurs capacites partagent une classe (Enfermement et Etouffement d'Arlo...).
        com.kiokouwhite.crossfight.hud.InfluenceHud.using(a);
        try { useNow(p, cf, a); } finally { com.kiokouwhite.crossfight.hud.InfluenceHud.using(null); }
    }

    private void useNow(Player p, CfPlayer cf, Ability a) {
        AbilityState st = state(p, a);
        // A terre (game.Downs) : aucune capacite.
        if (plugin.downs() != null && plugin.downs().isDown(p) && a.type() != AbilityType.PASSIVE) {
            Msg.actionBar(p, "<red>A terre : pas de capacite.");
            return;
        }
        if (cf.isSilenced() && a.type() != AbilityType.PASSIVE) {
            Msg.actionBar(p, "<red>Capacites annulees : encore " + cf.silencedLeftSeconds() + "s");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
            return;
        }
        long usedAt = System.currentTimeMillis();
        if (a instanceof CustomUse custom && custom.onUse(p, cf, st, p.isSneaking())) {
            // Une capacite a usage particulier a reussi si elle n'a envoye aucun message de refus (rouge).
            if (!Msg.refusedSince(p, usedAt)) {
                String key = custom.useSoundKey() != null ? custom.useSoundKey() : a.id();
                String sound = custom.useSoundKey(p, st);
                if (sound == null) com.kiokouwhite.crossfight.util.Sounds.ability(p, key);
                else if (!sound.isEmpty()) com.kiokouwhite.crossfight.util.Sounds.ability(p, sound, key);
                plugin.weaponLevels().onAbility(p, a);
            }
            return;
        }
        switch (a) {
            case ActiveAbility active -> {
                if (st.onCooldown()) {
                    Msg.actionBar(p, "<red>" + a.name() + " : encore " + st.cooldownLeftSeconds() + "s");
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
                    return;
                }
                boolean ok = active.activate(p, cf, st);
                if (ok) {
                    st.startCooldown((int) Math.ceil(active.cooldownSeconds() * cf.cooldownFactor()));
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
                    // Le son part avec le geste : tout de suite, ou apres l'elan que prend l'animation.
                    if (active.soundDelayTicks() <= 0) com.kiokouwhite.crossfight.util.Sounds.ability(p, a.id());
                    else org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) com.kiokouwhite.crossfight.util.Sounds.ability(p, a.id()); }, active.soundDelayTicks());
                    plugin.weaponLevels().onAbility(p, a);
                }
            }
            case ToggleAbility toggle -> {
                if (st.isEnabled()) {
                    st.setEnabled(false);
                    toggle.onDisable(p, cf, st);
                    Msg.actionBar(p, "<gray>" + a.name() + " desactivee");
                } else {
                    if (st.gauge() < 5) {
                        Msg.actionBar(p, "<red>" + a.name() + " : barre trop faible");
                        return;
                    }
                    if (toggle.onEnable(p, cf, st)) {
                        st.setEnabled(true);
                        Msg.actionBar(p, "<aqua>" + a.name() + " activee");
                        com.kiokouwhite.crossfight.util.Sounds.ability(p, a.id());
                        plugin.weaponLevels().onAbility(p, a);
                    }
                }
            }
            case SwitchAbility sw -> {
                int old = st.mode();
                int next = Math.floorMod(old + (p.isSneaking() ? -1 : 1), sw.modes().size());
                st.setMode(next);
                sw.onSwitch(p, cf, st, old, next);
                Msg.actionBar(p, "<yellow>" + a.name() + " : <white>" + sw.modeName(next));
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
                com.kiokouwhite.crossfight.util.Sounds.ability(p, a.id());
            }
            case PassiveAbility passive -> {
                Msg.actionBar(p, "<gray>" + a.name() + " est un passif : toujours actif.");
            }
            case UltimateAbility ult -> {
                // En mode test, l'Ultime est toujours charge (sauf apres /cf cooldown on ; /cf cooldown off : partout).
                boolean free = AbilityState.free(plugin.game().isTest());
                if (free) cf.setUltimateCharge(100);
                if (!cf.isUltimateReady()) {
                    if (plugin.effectHud() != null && plugin.effectHud().showsUltimate(p)) p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
                    else Msg.actionBar(p, "<light_purple>Ultime a " + (int) cf.ultimateCharge() + "%");
                    return;
                }
                if (ult.cast(p, cf, st)) {
                    if (free) cf.setUltimateCharge(100); else cf.resetUltimate();
                    if (!com.kiokouwhite.crossfight.util.Sounds.ultimate(p.getLocation())) p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.6f);
                    com.kiokouwhite.crossfight.util.Sounds.ability(p, a.id());
                    plugin.game().broadcastNear(p, "<light_purple>" + p.getName() + " utilise <bold>" + ult.name() + "</bold> !");
                }
            }
            default -> { }
        }
    }

    // --------------------------------------------------------- protections

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        ItemStack it = e.getItemDrop().getItemStack();
        if (isAbilityItem(it) || isWeaponItem(it)) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (isAbilityItem(e.getOffHandItem())) e.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        ItemStack current = e.getCurrentItem();
        ItemStack cursor = e.getCursor();
        boolean involved = isAbilityItem(current) || isAbilityItem(cursor) || isWeaponItem(current) || isWeaponItem(cursor);
        if (!involved) return;
        // Interdit de sortir un item de capacite de son propre inventaire (coffre, etc.)
        if (e.getClickedInventory() != null && e.getClickedInventory() != e.getWhoClicked().getInventory()) {
            e.setCancelled(true);
        } else if (e.isShiftClick() && e.getView().getTopInventory().getSize() > 5) {
            e.setCancelled(true);
        }
    }

    public List<Ability> abilitiesOf(Player p) {
        Character ch = plugin.players().get(p).character();
        return ch == null ? List.of() : ch.allAbilities(p);
    }
}
