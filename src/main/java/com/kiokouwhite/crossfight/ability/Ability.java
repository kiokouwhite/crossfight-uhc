package com.kiokouwhite.crossfight.ability;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.player.CfPlayer;
import com.kiokouwhite.crossfight.util.Items;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Base de toutes les capacites. Une instance est partagee par tous les joueurs
 * qui possedent la capacite ; l'etat par joueur vit dans {@link AbilityState}.
 */
public abstract class Ability {

    private final String id;
    private final String name;
    private final String description;
    private final AbilityType type;
    private final Material icon;
    /** Capacite portee par l'arme : pas d'item, son texte est dans la description de l'arme. */
    private boolean weaponBound;

    protected Ability(String id, String name, String description, AbilityType type, Material icon) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.type = type;
        this.icon = icon;
    }

    public String id() { return id; }
    public String name() { return name; }
    public String description() { return description; }
    public AbilityType type() { return type; }
    public Material icon() { return icon; }

    /** Appele quand le joueur recoit la capacite (debut de partie, reapparition). */
    public void onEquip(Player player, CfPlayer cf) {}

    /** Appele quand le joueur perd la capacite (fin de partie, mort). */
    public void onUnequip(Player player, CfPlayer cf) {}

    /** Appele une fois par seconde tant que le joueur possede la capacite et est en vie. */
    public void tick(Player player, CfPlayer cf, AbilityState state) {}

    /** Degats infliges par le porteur a un ennemi. Peut modifier ou annuler l'evenement. */
    public void onDealDamage(Player attacker, org.bukkit.entity.LivingEntity victim, EntityDamageByEntityEvent e, AbilityState state) {}

    /** Degats recus par le porteur (toute source). Peut modifier ou annuler l'evenement. */
    public void onDamaged(Player victim, org.bukkit.event.entity.EntityDamageEvent e, AbilityState state) {}

    /** Le porteur vient de tuer un ennemi. */
    public void onKill(Player killer, Player victim, AbilityState state) {}

    /**
     * Le porteur vient de mourir. Retourner true pour que la mort ne coute pas de vie
     * (la capacite prend alors en charge la reapparition).
     */
    public boolean onDeath(Player player, CfPlayer cf, AbilityState state) { return false; }

    /** Marque la capacite comme portee par l'arme. */
    public Ability bindToWeapon() { this.weaponBound = true; return this; }

    /** Texte a afficher dans la barre d'action a la place du statut standard (null = standard). */
    public String barText(Player player, CfPlayer cf, AbilityState state) { return null; }

    /**
     * Secondes avant que cette capacite resserve (0 : prete). Tant que ce n'est pas 0, son objet est grise et ce temps
     * est ecrit dessus (hud/CooldownIcons, pack complet). Une capacite a charges ne compte que quand il n'en reste aucune.
     */
    public int itemWait(Player player, CfPlayer cf, AbilityState state) { return state.cooldownLeftSeconds(); }

    /**
     * Les secondes qu'il reste a cette capacite tant qu'elle est en cours (le clone de Netsu...), ecrites en bleu sur son
     * icone en couleurs a la place du temps de recharge ; 0 : rien en cours.
     */
    public int itemActive(Player player, CfPlayer cf, AbilityState state) { return 0; }

    /**
     * Pour une capacite a charges qui les montre sur son icone (les dashs de Netsu) : le nombre de charges, ecrit en
     * haut a gauche ; -1 : rien. Tant qu'il en reste, l'icone est en couleurs et {@link #itemReload} s'ecrit en bas a droite.
     */
    public int itemCharges(Player player, CfPlayer cf, AbilityState state) { return -1; }

    /** Les secondes avant la prochaine charge d'une capacite qui montre ses charges (0 : elles y sont toutes). */
    public int itemReload(Player player, CfPlayer cf, AbilityState state) { return 0; }

    /** Pour une capacite a charges : 0 tant qu'il en reste, sinon les secondes avant la prochaine (rendue a {@code backAtMillis}). */
    protected static int chargeWait(int charges, long backAtMillis) {
        if (charges > 0) return 0;
        return (int) Math.max(1, Math.ceil((backAtMillis - System.currentTimeMillis()) / 1000.0));
    }
    public boolean isWeaponBound() { return weaponBound; }

    /** Toutes les capacites ont un item d'information, sauf celles portees par l'arme. */
    public boolean hasItem() { return !weaponBound; }

    /** Vrai si l'item garde son usage vanilla (arc a bander...) : le moteur ne l'intercepte pas au clic droit. */
    public boolean vanillaUse() { return false; }

    /** Faux pour un passif qui n'a pas sa case parmi les passifs en haut a gauche de l'ecran (les titans voles d'Eren). */
    public boolean hudPassive() { return true; }

    /** Faux pour cacher la capacite de la barre d'action (pouvoir pas encore obtenu...). */
    public boolean showInBar(Player player, CfPlayer cf, AbilityState state) { return true; }

    /** Lignes de description a ajouter sur l'arme pour une capacite qui lui est liee. */
    public List<String> weaponLore() {
        List<String> lore = new ArrayList<>();
        lore.add("");
        lore.add("<gold>" + name + " <dark_gray>(" + type.label() + ")");
        for (String line : Items.wrap(description)) lore.add("<gray>" + line);
        lore.addAll(extraLore());
        return lore;
    }

    /** Cree l'item d'activation de la capacite. */
    public ItemStack createItem() {
        List<String> lore = new ArrayList<>();
        lore.add("<dark_gray>" + type.label());
        lore.addAll(Items.wrap(description));
        lore.addAll(extraLore());
        // Un item de capacite ne ressemble jamais a une arme (sauf s'il en est une, comme un arc a bander).
        ItemStack item = Items.of(vanillaUse() ? icon : Items.safeIcon(icon), iconGlyph(id) + "<gold>" + name, lore);
        Items.tag(item, AbilityEngine.ABILITY_KEY, id);
        // L'icone de la capacite, quand le pack complet en a une (tools/build_icones.py).
        iconModel(item, id);
        return Items.unbreakable(item);
    }

    /** L'item de la capacite pour ce personnage : une capacite commune peut y prendre une icone a lui. */
    public ItemStack createItem(com.kiokouwhite.crossfight.character.Character owner) { return createItem(); }

    /**
     * Le glyphe de l'icone d'une capacite dans la police du pack (tools/build_icones.py : "fonticone.<id>.<hex>"),
     * pour le mettre devant son nom (au-dessus de la barre d'action, dans l'infobulle) ; vide sans le pack.
     */
    public static String iconGlyph(String id) {
        return GLYPHS.computeIfAbsent(id, k -> {
            String prefix = "fonticone." + k + ".";
            for (String ev : com.kiokouwhite.crossfight.util.Sounds.events())
                if (ev.startsWith(prefix)) return "<font:crossfight:icones>" + (char) Integer.parseInt(ev.substring(prefix.length()), 16) + "</font> ";
            return "";
        });
    }
    private static final java.util.Map<String, String> GLYPHS = new java.util.HashMap<>();

    /** Pose l'icone "icone/<cle>" du pack complet sur l'item, si le pack l'a. */
    protected static void iconModel(ItemStack item, String key) {
        if (!com.kiokouwhite.crossfight.util.Sounds.has("icone." + key)) return;
        var meta = item.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey(com.kiokouwhite.crossfight.util.Sounds.NS, "icone/" + key));
        item.setItemMeta(meta);
    }

    /** Cette capacite agit sur son lanceur pendant {@code ticks} (vol, invisibilite...) : sa carte en haut a gauche, avec le compte a rebours. */
    protected void showFor(Player p, int ticks) { com.kiokouwhite.crossfight.hud.InfluenceHud.self(p, this, ticks); }

    /** Faux quand la carte de cet actif ne doit pas s'afficher en haut a gauche pour l'instant (Vitesse Superieure pendant la Surmultipliee de Neon : c'est la carte de l'Ultime qui compte). */
    public boolean hudShown(Player p) { return true; }

    /** Cette capacite reste armee sans duree (le prochain coup...) : sa carte en haut a gauche, sans compte a rebours, tant que {@code armed} est vrai. */
    protected void showWhile(Player p, java.util.function.BooleanSupplier armed) { com.kiokouwhite.crossfight.hud.InfluenceHud.selfWhile(p, this, armed); }

    /** L'effet annonce par {@link #showFor} s'arrete plus tot que prevu : la carte s'en va. */
    protected void hideFor(Player p) { com.kiokouwhite.crossfight.hud.InfluenceHud.selfEnd(p, this); }

    /** Explique a un adversaire ce qui vient de lui arriver : la carte de cette capacite a droite de son ecran pendant {@code ticks} (le Contre de Marth). */
    protected void explainTo(Player victim, int ticks) {
        com.kiokouwhite.crossfight.hud.InfluenceHud.threat(victim, this, false, ticks);
    }

    /** Lignes de lore supplementaires (temps de chargement, modes...). */
    protected List<String> extraLore() { return List.of(); }

    protected static CrossfightPlugin plugin() { return CrossfightPlugin.get(); }
}
