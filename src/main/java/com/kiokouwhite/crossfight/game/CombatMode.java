package com.kiokouwhite.crossfight.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Le combat de la partie (regle combat), qu'un administrateur change a tout moment :
 *  - test : le Combat Test 8c de Mojang (attaque chargee jusqu'a 200 %, portee selon l'arme, boucliers qui
 *    n'arretent que 5 degats...) ; c'est le combat par defaut ;
 *  - 1.7 : le combat de la 1.7.10 ;
 *  - 1.8 : le combat de la 1.8.9 ;
 *  - moderne : le combat de Minecraft aujourd'hui, sans retouche.
 */
public enum CombatMode {
    TEST("test"), V17("1.7"), V18("1.8"), MODERNE("moderne");

    private final String id;

    CombatMode(String id) { this.id = id; }

    public String id() { return id; }

    /** Le combat d'avant la 1.9 (1.7 ou 1.8) : pas de temps de recharge, recul et degats d'epoque. */
    public boolean legacy() { return this == V17 || this == V18; }

    public static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (CombatMode m : values()) out.add(m.id);
        return out;
    }

    /** Le combat pour ce nom ("1.7.10" et "1.8.9" comptent aussi) ; le Combat Test si le nom est inconnu. */
    public static CombatMode of(String id) {
        String x = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        if (x.equals("1.7.10")) return V17;
        if (x.equals("1.8.9")) return V18;
        for (CombatMode m : values()) if (m.id.equals(x)) return m;
        return TEST;
    }
}
