package com.kiokouwhite.crossfight.util;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Les effets d'un joueur, a ecrire a droite de son nom : une icone par effet (Force, Vitesse, Resistance...), avec son
 * niveau en chiffres romains des le niveau II. Les icones sont dans la police "crossfight:effets" du pack complet
 * (tools/build_effets.py, dans le meme ordre) : sans elle, ou pour qui n'a pas charge le pack, rien n'est ecrit.
 *
 * Le niveau compte l'effet de potion et les bonus fractionnaires (Boosts) : Force I par potion et Force 1 par une
 * capacite font Force II. Un bonus de moins d'un niveau entier compte pour I.
 */
public final class EffectTags {

    private EffectTags() {}

    private static final PotionEffectType[] ORDER = {PotionEffectType.STRENGTH, PotionEffectType.SPEED, PotionEffectType.RESISTANCE, PotionEffectType.REGENERATION,
            PotionEffectType.ABSORPTION, PotionEffectType.POISON, PotionEffectType.SLOWNESS, PotionEffectType.WEAKNESS, PotionEffectType.WITHER, PotionEffectType.GLOWING};
    private static final Key FONT = Key.key(Sounds.NS, "effets");

    /** Les icones des effets de {@code target}, pour {@code viewer} : precedees d'une espace, ou vides. */
    public static Component suffix(Player viewer, LivingEntity target) {
        if (target == null || !Sounds.has("font.effets") || !Sounds.hasPackLoaded(viewer)) return Component.empty();
        StringBuilder icons = new StringBuilder();
        for (int rank = 0; rank < ORDER.length; rank++) {
            PotionEffect fx = target.getPotionEffect(ORDER[rank]);
            double level = fx == null ? 0 : fx.getAmplifier() + 1;
            if (rank == 0) level += Boosts.totalForce(target);
            else if (rank == 1) level += Boosts.totalSpeed(target);
            else if (rank == 2) level += Boosts.totalResistance(target);
            if (level <= 0) continue;
            int shown = Math.max(1, Math.min(5, (int) Math.floor(level + 1e-6)));
            icons.append((char) (0xE300 + 8 * rank + shown - 1));
        }
        if (icons.length() == 0) return Component.empty();
        return Component.text(" ").append(Component.text(icons.toString()).font(FONT).color(NamedTextColor.WHITE));
    }
}
