package com.kiokouwhite.crossfight.character.fireemblem;

import com.kiokouwhite.crossfight.CrossfightPlugin;
import com.kiokouwhite.crossfight.character.Licence;
import com.kiokouwhite.crossfight.character.LicenceMechanic;
import com.kiokouwhite.crossfight.team.TeamSize;
import com.kiokouwhite.crossfight.util.Boosts;
import com.kiokouwhite.crossfight.util.Effects;
import com.kiokouwhite.crossfight.util.Msg;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Licence FIRE EMBLEM et sa particularite : le Soutien.
 *
 * Chaque paire d'allies a une jauge de Soutien (0 a 100), commune aux deux. Elle monte de deux facons : de 1 toutes
 * les 30 secondes passees a moins de 100 blocs l'un de l'autre, et des degats infliges a moins de 10 blocs de
 * l'allie (en pourcentage de 20 points de vie). A 100, la paire gagne un niveau (C, B, A, S). Chaque niveau donne
 * a chacun Force, Vitesse ou Resistance 0.5 tant qu'ils sont a moins de 10 blocs l'un de l'autre. Le niveau et la
 * jauge de chaque allie sont ecrits sur sa ligne du tableau de droite (tag).
 */
public final class FireEmblem {

    public static final double SUPPORT_RANGE = 10.0;
    /** La jauge monte de PASSIVE_GAIN toutes les PASSIVE_SECONDS secondes passees a PASSIVE_RANGE blocs ou moins de l'allie. */
    public static final double PASSIVE_RANGE = 100.0, PASSIVE_GAIN = 1.0;
    public static final int PASSIVE_SECONDS = 30;

    /** La mecanique de Soutien de la licence (null si la licence n'est pas chargee). */
    public static Support support() {
        var l = CrossfightPlugin.get().characters().licence("fire_emblem");
        return l != null && l.mechanic() instanceof Support s ? s : null;
    }

    /**
     * Ce que le tableau de droite ecrit apres la vie d'un allie, pour un joueur de Fire Emblem : le niveau de leur
     * Soutien et sa jauge (« C 40/100 », « S » au niveau maximum). Vide pour les autres licences.
     */
    public static String tag(Player viewer, Player ally) {
        var cf = CrossfightPlugin.get().players().get(viewer);
        Support s = support();
        if (s == null || cf == null || cf.character() == null || cf.character().licence() == null || !cf.character().licence().id().equals("fire_emblem")) return "";
        if (drawsBar(viewer)) return "";                    // la barre le dit, sous la ligne de l'allie (bar)
        Pair pair = ally == null ? null : s.pairs.get(Support.key(viewer.getUniqueId(), ally.getUniqueId()));
        int level = pair == null ? 0 : pair.level;
        return " <gold>" + RANKS[level] + (level >= 4 ? "" : " <gray>" + (int) (pair == null ? 0 : pair.progress) + "/100");
    }
    public static final String[] RANKS = {"-", "C", "B", "A", "S"};

    /** Vrai si ce joueur voit la barre de Soutien dessinee (le pack complet charge : tools/build_tableau.py). */
    public static boolean drawsBar(Player viewer) {
        return com.kiokouwhite.crossfight.util.Sounds.has("font.tableau") && com.kiokouwhite.crossfight.util.Sounds.hasPackLoaded(viewer);
    }

    /**
     * Les lignes ecrites sous celle d'un allie, pour un joueur de Fire Emblem qui a le pack : la barre de leur Soutien,
     * remplie selon sa jauge, la lettre du rang dessus ; puis le nombre sur 100 (pas au rang S, ou la barre est pleine).
     * Vide pour les autres licences, ou sans le pack (tag ecrit alors le rang sur la ligne de l'allie).
     */
    public static java.util.List<String> bar(Player viewer, Player ally) {
        var cf = CrossfightPlugin.get().players().get(viewer);
        Support s = support();
        if (s == null || cf == null || cf.character() == null || cf.character().licence() == null || !cf.character().licence().id().equals("fire_emblem")
                || !drawsBar(viewer)) return java.util.List.of();
        Pair pair = ally == null ? null : s.pairs.get(Support.key(viewer.getUniqueId(), ally.getUniqueId()));
        int level = pair == null ? 0 : Math.max(0, Math.min(4, pair.level));
        int progress = level >= 4 ? 100 : (int) Math.max(0, Math.min(100, pair == null ? 0 : pair.progress));
        return gauge(level, progress, level < 4);
    }

    /**
     * Une barre du tableau de droite et, dessous, son nombre sur 100 en petits chiffres (tools/build_tableau.py : une
     * barre par rang et par pas de remplissage, 46 pas ; puis les chiffres et la barre oblique). Le rang : 0 sans
     * lettre, 1 a 4 les rangs de Soutien C, B, A, S, 5 a 8 les niveaux 1 a 4 du Tutorat.
     */
    public static java.util.List<String> gauge(int rank, int progress, boolean number) {
        char glyph = (char) (0xE400 + 64 * rank + Math.round(Math.max(0, Math.min(100, progress)) * 46 / 100f));
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("<white><font:crossfight:tableau>" + glyph + "</font>");
        if (number) {
            StringBuilder digits = new StringBuilder();
            for (char c : (progress + "/100").toCharArray()) digits.append((char) (0xE700 + (c == '/' ? 10 : c - '0')));
            out.add("<gray><font:crossfight:tableau>" + digits + "</font>");
        }
        return out;
    }

    private FireEmblem() {}

    public static Licence create() {
        Licence l = new Licence("fire_emblem", "FIRE EMBLEM", TeamSize.TRIO,
                "Soutien entre allies : la jauge monte avec le temps passe a moins de 100 blocs et les degats infliges a moins de 10 blocs ; chaque niveau (C a S) donne Force, Vitesse ou Resistance 0.5 a moins de 10 blocs.");
        l.mechanic(new Support());
        Takumi takumi = new Takumi();
        Byleth byleth = new Byleth();
        Corrin corrin = new Corrin();
        l.add(new Marth());
        l.add(corrin);
        l.add(takumi);
        l.add(byleth);
        l.listener(takumi);
        l.listener(byleth);
        l.listener(corrin);
        return l;
    }

    /** Etat d'une paire d'allies. */
    static final class Pair {
        int level;              // 0 a 4
        double progress;        // 0 a 100
        int near;               // secondes passees a portee depuis le dernier gain passif
        final double[] force = {0}, speed = {0}, resistance = {0};
    }

    public static final class Support implements LicenceMechanic {

        private final Map<String, Pair> pairs = new HashMap<>();

        private static String key(UUID a, UUID b) {
            return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
        }

        Pair pair(Player a, Player b) {
            return pairs.computeIfAbsent(key(a.getUniqueId(), b.getUniqueId()), k -> new Pair());
        }

        public int level(Player a, Player b) {
            Pair p = pairs.get(key(a.getUniqueId(), b.getUniqueId()));
            return p == null ? 0 : p.level;
        }

        @Override
        public void reset() {
            pairs.clear();
            Corrin.resetAll();
        }

        @Override
        public void tick(Player p) {
            // Applique ou retire les bonus de chaque paire selon la distance.
            for (Player other : p.getWorld().getPlayers()) {
                if (!CrossfightPlugin.get().teams().sameTeam(p, other) || other == p) continue;
                // La jauge qui monte avec le temps passe ensemble : comptee une fois par paire (par celui des deux dont
                // l'identifiant est le plus petit), une seconde a la fois.
                if (p.getUniqueId().compareTo(other.getUniqueId()) < 0 && Effects.isAlly(p, other) && !other.isDead()
                        && other.getLocation().distanceSquared(p.getLocation()) <= PASSIVE_RANGE * PASSIVE_RANGE) {
                    Pair together = pair(p, other);
                    if (together.level < 4 && ++together.near >= PASSIVE_SECONDS) {
                        together.near = 0;
                        gain(together, PASSIVE_GAIN, p, other);
                    }
                }
                Pair pair = pairs.get(key(p.getUniqueId(), other.getUniqueId()));
                String source = "support:" + other.getUniqueId();
                if (pair == null || pair.level == 0) {
                    Boosts.remove(p, source);
                    continue;
                }
                boolean near = Effects.isAlly(p, other)
                        && other.getLocation().distanceSquared(p.getLocation()) <= SUPPORT_RANGE * SUPPORT_RANGE;
                if (near) {
                    Boosts.Boost cur = Boosts.get(p, source);
                    if (cur == null || cur.force != pair.force[0] || cur.speed != pair.speed[0] || cur.resistance != pair.resistance[0]) {
                        Boosts.set(p, source, new Boosts.Boost(pair.force[0], pair.speed[0], pair.resistance[0], 0));
                    }
                } else {
                    Boosts.remove(p, source);
                }
            }
        }

        @Override
        public void onDealDamage(Player attacker, org.bukkit.entity.LivingEntity victim, EntityDamageByEntityEvent e) {
            double percent = e.getFinalDamage() / 20.0 * 100.0;
            if (percent <= 0) return;
            for (Player ally : Effects.allyPlayersWithin(attacker, SUPPORT_RANGE)) {
                gain(pair(attacker, ally), percent, attacker, ally);
            }
        }

        /** Ajoute amount a la jauge de la paire ; a 100, elle gagne un niveau et un bonus tire au sort. */
        private void gain(Pair pair, double amount, Player a, Player b) {
            if (pair.level >= 4) return;
            pair.progress += amount;
            while (pair.progress >= 100 && pair.level < 4) {
                pair.progress -= 100;
                pair.level++;
                rollBonus(pair, a, b);
            }
            if (pair.level >= 4) pair.progress = 0;
        }

        private void rollBonus(Pair pair, Player a, Player b) {
            int roll = ThreadLocalRandom.current().nextInt(3);
            String stat;
            switch (roll) {
                case 0 -> { pair.force[0] += 0.5; stat = "<red>Force 0.5"; }
                case 1 -> { pair.speed[0] += 0.5; stat = "<aqua>Vitesse 0.5"; }
                default -> { pair.resistance[0] += 0.5; stat = "<gray>Resistance 0.5"; }
            }
            String rank = RANKS[pair.level];
            for (Player p : new Player[]{a, b}) {
                Player other = p == a ? b : a;
                Msg.send(p, "<gold>Soutien <bold>" + rank + "</bold> atteint avec <yellow>" + other.getName()
                        + "</yellow> : " + stat + " <gray>a moins de 10 blocs.");
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
            }
        }

        /** Resume des soutiens d'un joueur pour l'affichage. */
        public String summary(Player p) {
            StringBuilder sb = new StringBuilder();
            for (Player other : p.getWorld().getPlayers()) {
                if (other == p || !CrossfightPlugin.get().teams().sameTeam(p, other)) continue;
                Pair pair = pairs.get(key(p.getUniqueId(), other.getUniqueId()));
                if (pair == null) continue;
                sb.append(other.getName()).append(" ").append(RANKS[pair.level])
                        .append(" (").append((int) pair.progress).append("%) ");
            }
            return sb.toString().trim();
        }
    }
}
