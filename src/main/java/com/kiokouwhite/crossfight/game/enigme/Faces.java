package com.kiokouwhite.crossfight.game.enigme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Qui est-ce ? (inspire des petits avatars a composer soi-meme) : douze visages, faits de quelques traits (la couleur des
 * cheveux, ce qu'on porte sur la tete, des lunettes ou non, la bouche), et un temoignage de quelques lignes. Un seul
 * visage leur obeit a toutes ; on clique celui-la. Un mauvais choix et tout change : d'autres visages, un autre
 * temoignage (on ne peut pas essayer les douze). Chaque temoignage est tire au hasard : ses lignes sont choisies pour ne
 * laisser qu'un visage, et aucune n'est de trop. La peau n'est pas un trait : le tableau (WhoIsIt) la tire au hasard pour
 * chaque visage, elle n'est jamais un indice.
 */
public final class Faces {

    public static final String[] HAIRS = {"noirs", "bruns", "blonds", "roux"};
    public static final int HATS = 3, MOUTHS = 3, COUNT = 12;
    /** Ce qu'on porte sur la tete : rien, une casquette, un noeud. La bouche : un sourire, fermee, ouverte. */
    public static final int BARE = 0, CAP = 1, BOW = 2, SMILE = 0, FLAT = 1, OPEN = 2;

    /** Un visage. */
    public record Face(int hair, int hat, boolean glasses, int mouth) { }

    /** Une ligne du temoignage : ce qu'elle dit, et ce qu'elle veut dire. */
    public record Clue(String text, Predicate<Face> test) { }

    public final List<Face> faces = new ArrayList<>();
    /** Le bon visage (son rang dans faces). */
    public int answer;
    public final List<Clue> clues = new ArrayList<>();

    private Faces() { }

    /** Les visages qui obeissent a tout le temoignage. */
    public List<Integer> matches() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < faces.size(); i++) if (fits(faces.get(i), clues)) out.add(i);
        return out;
    }

    static boolean fits(Face f, List<Clue> clues) {
        for (Clue c : clues) if (!c.test().test(f)) return false;
        return true;
    }

    /** Toutes les lignes de temoignage vraies pour ce visage. */
    static List<Clue> truths(Face f) {
        List<Clue> out = new ArrayList<>();
        for (int h = 0; h < HAIRS.length; h++) {
            int hair = h;
            if (f.hair() == h) out.add(new Clue("Des cheveux " + HAIRS[h] + ".", x -> x.hair() == hair));
            else out.add(new Clue("Pas de cheveux " + HAIRS[h] + ".", x -> x.hair() != hair));
            for (int k = h + 1; k < HAIRS.length; k++) {
                int other = k;
                if (f.hair() == h || f.hair() == k) out.add(new Clue("Des cheveux " + HAIRS[h] + " ou " + HAIRS[k] + ".", x -> x.hair() == hair || x.hair() == other));
            }
        }
        switch (f.hat()) {
            case BARE -> out.add(new Clue("Rien sur la tête.", x -> x.hat() == BARE));
            case CAP -> out.add(new Clue("Une casquette.", x -> x.hat() == CAP));
            default -> out.add(new Clue("Un nœud dans les cheveux.", x -> x.hat() == BOW));
        }
        if (f.hat() != BARE) out.add(new Clue("Quelque chose sur la tête.", x -> x.hat() != BARE));
        if (f.hat() != CAP) out.add(new Clue("Pas de casquette.", x -> x.hat() != CAP));
        if (f.hat() != BOW) out.add(new Clue("Pas de nœud.", x -> x.hat() != BOW));
        if (f.glasses()) out.add(new Clue("Des lunettes.", Face::glasses));
        else out.add(new Clue("Pas de lunettes.", x -> !x.glasses()));
        switch (f.mouth()) {
            case SMILE -> out.add(new Clue("Un sourire.", x -> x.mouth() == SMILE));
            case FLAT -> out.add(new Clue("La bouche droite, sans sourire.", x -> x.mouth() == FLAT));
            default -> out.add(new Clue("La bouche ouverte.", x -> x.mouth() == OPEN));
        }
        if (f.mouth() != SMILE) out.add(new Clue("Pas de sourire.", x -> x.mouth() != SMILE));
        if (f.mouth() != OPEN) out.add(new Clue("La bouche fermée.", x -> x.mouth() != OPEN));
        return out;
    }

    public static Faces generate(Random r) {
        for (int tries = 0; tries < 2000; tries++) {
            Faces f = attempt(r);
            if (f != null) return f;
        }
        throw new IllegalStateException("aucun temoignage");
    }

    private static Faces attempt(Random r) {
        Faces f = new Faces();
        // le bon visage, puis des visages qui lui ressemblent (un ou deux traits de difference) et d'autres au hasard
        Face target = new Face(r.nextInt(HAIRS.length), r.nextInt(HATS), r.nextBoolean(), r.nextInt(MOUTHS));
        Set<Face> seen = new HashSet<>(List.of(target));
        f.faces.add(target);
        while (f.faces.size() < COUNT) {
            Face x = f.faces.size() < 8 ? near(target, r) : new Face(r.nextInt(HAIRS.length), r.nextInt(HATS), r.nextBoolean(), r.nextInt(MOUTHS));
            if (seen.add(x)) f.faces.add(x);
        }
        Collections.shuffle(f.faces, r);
        f.answer = f.faces.indexOf(target);
        // des lignes vraies, gardees si elles ecartent encore quelqu'un, jusqu'a ce qu'il ne reste que le bon visage
        List<Clue> truths = truths(target);
        Collections.shuffle(truths, r);
        int left = COUNT;
        for (Clue c : truths) {
            f.clues.add(c);
            int n = f.matches().size();
            if (n == left) { f.clues.remove(f.clues.size() - 1); continue; }
            left = n;
            if (left == 1) break;
        }
        if (left != 1) return null;
        for (int i = f.clues.size() - 1; i >= 0; i--) {
            Clue c = f.clues.remove(i);
            if (f.matches().size() != 1) f.clues.add(i, c);
        }
        if (f.clues.size() < 3 || f.clues.size() > 4) return null;
        return f;
    }

    /** Un visage qui ne differe de celui-ci que par un ou deux traits. */
    private static Face near(Face t, Random r) {
        int hair = t.hair(), hat = t.hat(), mouth = t.mouth();
        boolean glasses = t.glasses();
        for (int k = 1 + r.nextInt(2); k > 0; k--) {
            switch (r.nextInt(4)) {
                case 0 -> hair = (hair + 1 + r.nextInt(HAIRS.length - 1)) % HAIRS.length;
                case 1 -> hat = (hat + 1 + r.nextInt(HATS - 1)) % HATS;
                case 2 -> glasses = !glasses;
                default -> mouth = (mouth + 1 + r.nextInt(MOUTHS - 1)) % MOUTHS;
            }
        }
        return new Face(hair, hat, glasses, mouth);
    }
}
