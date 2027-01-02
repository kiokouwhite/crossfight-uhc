package com.kiokouwhite.crossfight.ability;

import com.kiokouwhite.crossfight.player.CfPlayer;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Capacite activable : on l'allume et on l'eteint. Une barre de 0 a 100 se vide
 * pendant qu'elle est active et se remplit quand elle est eteinte.
 */
public abstract class ToggleAbility extends Ability {

    private final double drainPerSecond;
    private final double regenPerSecond;

    protected ToggleAbility(String id, String name, String description, Material icon,
                            double drainPerSecond, double regenPerSecond) {
        super(id, name, description, AbilityType.TOGGLE, icon);
        this.drainPerSecond = drainPerSecond;
        this.regenPerSecond = regenPerSecond;
    }

    /** Une vraie jauge (qui se vide et se remplit) merite une barre a l'ecran. */
    public boolean hasGauge() { return drainPerSecond > 0 || regenPerSecond > 0; }

    /** Le titre de la barre de jauge pour ce joueur (null : le nom de la capacite et son pourcentage). */
    public String gaugeTitle(Player player, AbilityState state) { return null; }

    /** Faux tant que la barre de jauge n'a pas a etre a l'ecran (la Rage d'Eren sous forme de Titan). */
    public boolean gaugeShown(Player player, AbilityState state) { return true; }

    /** Ce que vaut une barre pleine (100 par defaut ; la Rage d'Eren a un maximum qui grandit). */
    public double gaugeMax(Player player, AbilityState state) { return 100.0; }

    public double drainPerSecond() { return drainPerSecond; }
    public double regenPerSecond() { return regenPerSecond; }

    /** Appele a l'activation. Retourne false pour refuser l'activation. */
    public abstract boolean onEnable(Player player, CfPlayer cf, AbilityState state);

    /** Appele a la desactivation (volontaire, barre vide, mort). */
    public abstract void onDisable(Player player, CfPlayer cf, AbilityState state);

    /** Appele chaque seconde pendant que la capacite est active. */
    public void tickActive(Player player, CfPlayer cf, AbilityState state) {}

    @Override
    protected List<String> extraLore() {
        return List.of("", "<yellow>Clic droit pour activer / desactiver");
    }
}
