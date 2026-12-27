package com.kiokouwhite.crossfight.util;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Brittleness : un effet negatif qui fait subir +20 % de degats par palier, de n'importe quelle source.
 * Chaque source a sa cle (comme {@link Boosts}) : la reposer la remplace, et les paliers de sources
 * differentes s'additionnent.
 */
public final class Brittleness {

    /** Ce qu'un palier ajoute aux degats subis. */
    public static final double PER_TIER = 0.2;

    private record Entry(int tier, long until) {}

    private static final Map<UUID, Map<String, Entry>> ACTIVE = new HashMap<>();

    private Brittleness() {}

    /** Pose (ou remplace) le palier de cette source sur la cible pendant {@code ticks}. */
    public static void set(LivingEntity target, String source, int tier, int ticks) {
        UUID id = MannequinPlayer.real(target).getUniqueId();
        if (tier <= 0) { remove(target, source); return; }
        ACTIVE.computeIfAbsent(id, u -> new HashMap<>()).put(source, new Entry(tier, System.currentTimeMillis() + ticks * 50L));
    }

    public static void remove(LivingEntity target, String source) {
        UUID id = MannequinPlayer.real(target).getUniqueId();
        Map<String, Entry> m = ACTIVE.get(id);
        if (m != null && m.remove(source) != null && m.isEmpty()) ACTIVE.remove(id);
    }

    /** Le palier total de la cible, toutes sources confondues (0 : aucun). */
    public static int tier(Entity target) {
        Map<String, Entry> m = ACTIVE.get(MannequinPlayer.real(target).getUniqueId());
        if (m == null) return 0;
        long now = System.currentTimeMillis();
        int total = 0;
        for (Iterator<Entry> it = m.values().iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (now >= e.until()) it.remove();
            else total += e.tier();
        }
        if (m.isEmpty()) ACTIVE.remove(MannequinPlayer.real(target).getUniqueId());
        return total;
    }

    /** Multiplicateur a appliquer aux degats recus par la cible. */
    public static double multiplier(Entity target) {
        return ACTIVE.isEmpty() ? 1.0 : multiplierFor(tier(target));
    }

    /** Le multiplicateur d'un palier donne : +20 % par palier. */
    public static double multiplierFor(int tier) { return 1.0 + PER_TIER * Math.max(0, tier); }

    public static void clearAll() { ACTIVE.clear(); }
}
