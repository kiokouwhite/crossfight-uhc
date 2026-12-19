package com.kiokouwhite.crossfight.hud;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.util.ChoiceMenu;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Les reglages d'affichage du HUD, par joueur (gardes dans ses donnees) : son HUD (celui de Minecraft ou l'un des deux
 * custom HUD, hud/CustomHud), montrer ou non les passifs et la carte d'actif a gauche, les effets des autres a droite,
 * et pour chacun le texte a cote de l'icone, la ligne de l'etat des capacites dans la barre d'action (ex. :
 * Falchion ✓ | Contre 3s, ability/AbilityEngine), la place du temps ecrit sur une capacite en recharge et la taille de
 * l'animation de la capacite de nouveau prete (hud/CooldownIcons).
 * /cf hud ouvre le menu : un clic sur une ligne la choisit ou la bascule, le menu reste ouvert.
 */
public final class HudPrefs {

    private HudPrefs() {}

    public enum Pref {
        ARME("arme", "Arme (en tête, à gauche)", Material.IRON_SWORD, true),
        CAPACITES("capacites", "État des capacités (au-dessus de la barre)", Material.EXPERIENCE_BOTTLE, false),
        PASSIFS("passifs", "Passifs (en haut à gauche)", Material.TOTEM_OF_UNDYING, true),
        PASSIFS_TEXTE("passifs_texte", "Texte des passifs", Material.WRITABLE_BOOK, false),
        ACTIFS("actifs", "Actif en cours (sous les passifs)", Material.CLOCK, true),
        ACTIFS_TEXTE("actifs_texte", "Texte de l'actif", Material.WRITABLE_BOOK, false),
        AUTRES("autres", "Effets des autres (en haut à droite)", Material.SHIELD, true),
        AUTRES_TEXTE("autres_texte", "Texte des effets des autres", Material.WRITABLE_BOOK, false),
        TEXTE_COURT("texte_court", "Textes courts (ex. : Regen. 5 PV, immobilisat. 3 s)", Material.PAPER, false),
        TABLEAU("tableau", "Tableau de droite (scoreboard)", Material.OAK_SIGN, true);

        final String key, label;
        final Material icon;
        final boolean fallback;
        Pref(String key, String label, Material icon, boolean fallback) { this.key = key; this.label = label; this.icon = icon; this.fallback = fallback; }

        private NamespacedKey nsKey() { return new NamespacedKey(CrossfightPlugin.get(), "hud_" + key); }

        public boolean of(Player p) {
            Byte b = p.getPersistentDataContainer().get(nsKey(), PersistentDataType.BYTE);
            return b == null ? fallback : b == 1;
        }

        public void set(Player p, boolean on) {
            p.getPersistentDataContainer().set(nsKey(), PersistentDataType.BYTE, (byte) (on ? 1 : 0));
        }
    }

    /**
     * La place du temps ecrit sur l'icone d'une capacite en recharge : en bas a droite, comme une quantite (le reglage
     * de base), ou au milieu de l'icone.
     */
    public static boolean cooldownCentred(Player p) {
        Byte b = p.getPersistentDataContainer().get(cooldownKey(), PersistentDataType.BYTE);
        return b != null && b == 1;
    }

    public static void setCooldownCentred(Player p, boolean centred) {
        p.getPersistentDataContainer().set(cooldownKey(), PersistentDataType.BYTE, (byte) (centred ? 1 : 0));
    }

    private static NamespacedKey cooldownKey() { return new NamespacedKey(CrossfightPlugin.get(), "hud_recharge_milieu"); }

    /** La taille de la case de nouveau prete (hud/CooldownIcons) : x1,25 (le reglage de base) ou x1,5. */
    public static boolean readyLarge(Player p) {
        Byte b = p.getPersistentDataContainer().get(readyKey(), PersistentDataType.BYTE);
        return b != null && b == 1;
    }

    public static void setReadyLarge(Player p, boolean large) {
        p.getPersistentDataContainer().set(readyKey(), PersistentDataType.BYTE, (byte) (large ? 1 : 0));
    }

    private static NamespacedKey readyKey() { return new NamespacedKey(CrossfightPlugin.get(), "hud_eclat_grand"); }

    /** Le menu de /cf hud : chaque ligne montre son etat et se bascule d'un clic ; le menu se rouvre apres. */
    public static void open(Player p) {
        List<ChoiceMenu.Option> options = new ArrayList<>();
        // Les trois HUD, un seul choisi : celui de Minecraft et les deux custom HUD (avec le pack complet du serveur).
        CustomHud hud = CrossfightPlugin.get().customHud();
        CustomHud.Style current = hud.style(p);
        for (CustomHud.Style style : CustomHud.Style.values()) {
            boolean on = style == current, can = hud.offered(p, style);
            options.add(new ChoiceMenu.Option(on ? Material.LIME_DYE : can ? Material.LIGHT_GRAY_DYE : Material.GRAY_DYE,
                    (on ? "<green>✔ " : "<gray>• ") + "<white>" + style.label,
                    List.of("<gray>" + style.detail, "", on ? "<green>Choisi" : can ? "<gray>Clique pour le choisir" : "<red>Demande le pack complet du serveur"),
                    () -> {
                        // Une demande de pack part vers le joueur : le menu rouvert refermerait son ecran de confirmation.
                        if (hud.choose(p, style)) Msg.send(p, "<gray>" + style.label + " : accepte le petit pack qui s'affiche, il cache la vie et les barres de Minecraft.");
                        else open(p);
                    }));
        }
        for (Pref pref : Pref.values()) {
            boolean on = pref.of(p);
            options.add(new ChoiceMenu.Option(on ? pref.icon : Material.GRAY_DYE,
                    (on ? "<green>✔ " : "<red>✘ ") + "<white>" + pref.label,
                    List.of(on ? "<green>Activé" : "<red>Désactivé", "", "<gray>Clique pour " + (on ? "désactiver" : "activer")),
                    () -> { pref.set(p, !on); open(p); }));
        }
        // Le temps de recharge sur l'icone d'une capacite (avec le pack complet) : deux places, un clic passe de l'une a l'autre.
        if (CooldownIcons.available()) {
            boolean centred = cooldownCentred(p);
            options.add(new ChoiceMenu.Option(Material.COMPASS,
                    "<white>Temps de recharge : <yellow>" + (centred ? "au milieu de l'icône" : "en bas à droite de l'icône"),
                    List.of("<gray>Une capacité en recharge est grisée,", "<gray>le temps restant écrit dessus.", "",
                            "<gray>Clique pour l'écrire " + (centred ? "en bas à droite" : "au milieu")),
                    () -> { setCooldownCentred(p, !centred); open(p); }));
        }
        // La case de nouveau prete (avec le pack complet) : deux tailles, un clic passe de l'une a l'autre.
        if (CooldownIcons.sparkles()) {
            boolean large = readyLarge(p);
            options.add(new ChoiceMenu.Option(Material.NETHER_STAR,
                    "<white>Capacité de nouveau prête : <yellow>grossit ×" + (large ? "1,5" : "1,25"),
                    List.of("<gray>Quand une capacité est de nouveau prête,", "<gray>elle grossit, un éclat part et elle",
                            "<gray>reprend ses couleurs.", "", "<gray>Clique pour passer à ×" + (large ? "1,25" : "1,5")),
                    () -> { setReadyLarge(p, !large); open(p); }));
        }
        options.add(new ChoiceMenu.Option(Material.LIME_DYE, "<white>Tout afficher", List.of("<gray>Icônes et textes partout"), () -> { for (Pref x : Pref.values()) if (x != Pref.TEXTE_COURT) x.set(p, true); open(p); }));
        options.add(new ChoiceMenu.Option(Material.BARRIER, "<white>Icônes seules", List.of("<gray>Les icônes, sans aucun texte"), () -> { for (Pref x : Pref.values()) x.set(p, !x.name().endsWith("_TEXTE") && x != Pref.CAPACITES); open(p); }));
        options.add(new ChoiceMenu.Option(Material.ARROW, "<white>Fermer", List.of(), () -> Msg.send(p, "<gray>HUD : réglages gardés. <white>/cf hud</white> pour les changer.")));
        ChoiceMenu.open(p, "<dark_gray>Affichage du HUD", options);
    }
}
