package com.kiokouwhite.crossfight.game.enigme;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Le pendu (inspire d'Omori) : un mot cache, une devinette pour le trouver, et un clavier. Chaque lettre essayee qui n'est
 * pas dans le mot avance le dessin du pendu ; a la sixieme, la partie est perdue et un autre mot est tire. Le mot est
 * ecrit sans accent.
 */
public final class Hangman {

    /** Un mot (en capitales, sans accent) et sa devinette. */
    public record Word(String word, String clue) { }

    public static final int MISSES = 6;

    public static final List<Word> WORDS = List.of(
            new Word("PASTEQUE", "Verte dehors, rouge dedans, pleine de pépins."),
            new Word("PARAPLUIE", "Il s'ouvre quand le ciel pleure."),
            new Word("BALANCOIRE", "Elle va et vient sans jamais partir."),
            new Word("LUCIOLE", "Une petite lanterne qui vole la nuit."),
            new Word("VIOLON", "On le cale sous le menton pour qu'il chante."),
            new Word("TOURNESOL", "Il suit le soleil toute la journée."),
            new Word("CAUCHEMAR", "Le rêve dont on se réveille en sursaut."),
            new Word("ESCALIER", "Il monte et descend sans jamais bouger."),
            new Word("BOUSSOLE", "Elle montre le nord, où que tu ailles."),
            new Word("HORLOGE", "Elle a des aiguilles mais ne coud jamais."),
            new Word("MIROIR", "Il te rend ton visage, à l'envers."),
            new Word("ARROSOIR", "Il donne à boire aux fleurs."),
            new Word("BOUGIE", "Plus elle brille, plus elle fond."),
            new Word("COQUILLAGE", "Colle-le à ton oreille : tu entendras la mer."),
            new Word("EPOUVANTAIL", "Il garde le champ sans jamais bouger."),
            new Word("PELUCHE", "Un ami tout doux qui dort avec toi."),
            new Word("TELESCOPE", "Il rapproche les étoiles."),
            new Word("CARNET", "On y dessine et on y cache ses secrets."),
            new Word("OREILLER", "Il garde tes rêves pendant la nuit."),
            new Word("LANTERNE", "On la porte pour ne pas avoir peur du noir."),
            new Word("MONTGOLFIERE", "Elle monte au ciel avec une flamme."),
            new Word("ARCENCIEL", "Sept couleurs après la pluie (en un seul mot)."),
            new Word("CERFVOLANT", "Il danse au bout d'un fil (en un seul mot)."),
            new Word("TOBOGGAN", "On y monte par l'échelle, on en descend sur les fesses."),
            new Word("CHAMALLOW", "Une douceur qu'on grille au bout d'un bâton."),
            new Word("GRENIER", "Tout en haut de la maison, là où dorment les vieilles choses."),
            new Word("SOUVENIR", "Ce qui reste quand le moment est passé."),
            new Word("ESCARGOT", "Il porte sa maison sur son dos."),
            new Word("PAPILLON", "Il était chenille avant."),
            new Word("PIANO", "Des touches noires et blanches."),
            new Word("GUIRLANDE", "Elle clignote dans le sapin."),
            new Word("BIBERON", "Le premier verre du bébé."),
            new Word("ETOILE", "On fait un vœu quand elle file."),
            new Word("FANTOME", "Un drap blanc qui fait « hou »."),
            new Word("TAUPE", "Elle creuse des tunnels et voit très mal."),
            new Word("ECHARPE", "Elle te tient chaud au cou."),
            new Word("SABLIER", "Le temps y coule grain par grain."),
            new Word("BOULANGERIE", "On y sent le pain chaud dès le matin."));

    public final String word, clue;
    /** Les lettres essayees, dans l'ordre. */
    public final Set<Character> tried = new LinkedHashSet<>();
    public int misses;

    public Hangman(Word w) {
        this.word = w.word();
        this.clue = w.clue();
    }

    /** Un mot tire au hasard, autre que {@code not} (qui peut etre null). */
    public static Hangman draw(Random r, String not) {
        Word w;
        do w = WORDS.get(r.nextInt(WORDS.size())); while (w.word().equals(not) && WORDS.size() > 1);
        return new Hangman(w);
    }

    /** On essaie une lettre : vrai si elle est dans le mot. Une lettre deja essayee ne compte pas deux fois. */
    public boolean guess(char c) {
        c = Character.toUpperCase(c);
        if (!tried.add(c)) return word.indexOf(c) >= 0;
        boolean in = word.indexOf(c) >= 0;
        if (!in) misses++;
        return in;
    }

    public boolean solved() {
        for (char c : word.toCharArray()) if (!tried.contains(c)) return false;
        return true;
    }

    public boolean lost() { return misses >= MISSES; }

    /** Le mot tel qu'on le voit : les lettres trouvees, des tirets ailleurs. */
    public String shown() {
        StringBuilder b = new StringBuilder();
        for (char c : word.toCharArray()) b.append(tried.contains(c) ? c : '_');
        return b.toString();
    }
}
