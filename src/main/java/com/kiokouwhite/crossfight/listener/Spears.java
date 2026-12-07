package com.kiokouwhite.crossfight.listener;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Les deux coups de la lance (26.3), que les combats traitent a part :
 *  - le coup d'estoc (clic gauche) touche tout ce qui est sur sa ligne, jusqu'a 4,5 blocs : le jeu envoie un evenement
 *    d'attaque par cible, dans le meme tick ; c'est un seul coup (une seule charge, un seul coup de la reserve) ;
 *  - la charge (clic droit tenu) frappe ce qu'elle percute, selon la vitesse : ce ne sont pas des coups (ni charge
 *    d'attaque, ni reserve, ni degats d'arme), elle garde les degats du jeu.
 */
final class Spears {

    private Spears() { }

    /** Vrai si le joueur charge avec une lance (clic droit tenu). */
    static boolean charging(Player p) {
        return p.hasActiveItem() && p.getActiveItem().hasData(DataComponentTypes.KINETIC_WEAPON);
    }

    /** Vrai si cet objet frappe d'estoc (une lance). */
    static boolean piercing(ItemStack it) {
        return it != null && !it.isEmpty() && it.hasData(DataComponentTypes.PIERCING_WEAPON);
    }
}
