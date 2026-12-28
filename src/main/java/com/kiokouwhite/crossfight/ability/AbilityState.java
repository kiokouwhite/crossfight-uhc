package com.kiokouwhite.crossfight.ability;

import java.util.HashMap;
import java.util.Map;

/**
 * Etat d'une capacite pour un joueur donne : temps de chargement, barre, mode,
 * et un petit sac de donnees libre pour les capacites qui en ont besoin.
 */
public final class AbilityState {

    private long cooldownEndMillis;
    private boolean enabled;
    private double gauge = 100.0;
    private int mode;
    /** Nombre de temps de chargement lances : permet au moteur de savoir qu'une capacite a reussi. */
    private int activations;
    private final Map<String, Object> data = new HashMap<>();

    public boolean onCooldown() { return System.currentTimeMillis() < cooldownEndMillis; }

    public int cooldownLeftSeconds() {
        long left = cooldownEndMillis - System.currentTimeMillis();
        return left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
    }

    public int activations() { return activations; }

    /** /cf cooldown on|off : vrai, les temps de chargement et la charge de l'Ultime comptent partout, mode test compris ;
     *  faux, nulle part ; null (au demarrage du serveur), ils suivent le mode : aucun en mode test. */
    private static Boolean forced;
    public static Boolean forcedCooldowns() { return forced; }
    public static void forceCooldowns(Boolean on) { forced = on; }
    /** Vrai si les capacites sont gratuites : sans temps de chargement, l'Ultime toujours charge. */
    public static boolean free(boolean test) { return forced != null ? !forced : test; }

    public void startCooldown(int seconds) {
        activations++;
        // En mode test, aucune capacite n'a de temps de chargement, sauf si un operateur les a remis (/cf cooldown on).
        var plugin = com.kiokouwhite.crossfight.CrossfightPlugin.get();
        if (free(plugin != null && plugin.game() != null && plugin.game().isTest())) { cooldownEndMillis = 0; return; }
        cooldownEndMillis = System.currentTimeMillis() + seconds * 1000L;
    }
    public void clearCooldown() { cooldownEndMillis = 0; }

    /** Reduit le temps de chargement restant d'un pourcentage (utile pour Tutorat de Byleth). */
    public void reduceCooldown(double fraction) {
        long left = cooldownEndMillis - System.currentTimeMillis();
        if (left > 0) cooldownEndMillis = System.currentTimeMillis() + (long) (left * (1.0 - fraction));
    }

    /**
     * Reduit tout ce qui recharge encore dans cette capacite (le Second Souffle du Bataillon d'Armin) : son temps de
     * chargement, et les temps tenus a part dans le sac de donnees (les cles en "At" : haineAt, regenAt, backAt).
     */
    public void reduceTimers(double fraction) {
        reduceCooldown(fraction);
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Object> en : data.entrySet()) {
            if (!en.getKey().endsWith("At") || !(en.getValue() instanceof Long at) || at <= now) continue;
            en.setValue(now + (long) ((at - now) * (1.0 - fraction)));
        }
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public double gauge() { return gauge; }
    public void setGauge(double gauge) { this.gauge = Math.max(0.0, Math.min(100.0, gauge)); }

    public int mode() { return mode; }
    public void setMode(int mode) { this.mode = mode; }

    @SuppressWarnings("unchecked")
    public <T> T get(String key, T def) {
        Object v = data.get(key);
        return v == null ? def : (T) v;
    }

    public void set(String key, Object value) { data.put(key, value); }
    public void remove(String key) { data.remove(key); }
}
