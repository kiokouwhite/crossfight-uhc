package com.kiokouwhite.crossfight.game.enigme;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Les piliers des quetes d'enigmes : Central Town (un Ancrage) a toujours les quatre enigmes du Drifter, une par pilier
 * et dans le meme ordre ; les Echos tirent les leurs au hasard. Quests, Puzzles et config.yml dependent de Bukkit : on
 * les lit comme des textes.
 */
class PillarsTest {

    private static final Path GAME = Path.of("src/main/java/com/kiokouwhite/crossfight/game");

    /** La sorte et le nombre de la quete de ce lieu, lus dans Quests.QUESTS. */
    private static String[] quest(String place) throws IOException {
        String src = Files.readString(GAME.resolve("Quests.java"));
        Matcher m = Pattern.compile("Map\\.entry\\(\"" + place + "\", new Quest\\(.*?, Kind\\.(\\w+), (\\d+),").matcher(src);
        assertTrue(m.find(), place + " : pas de quete");
        return new String[]{m.group(1), m.group(2)};
    }

    /** Les Echos de la config par defaut (structures.echos). */
    private static List<String> echoes() throws IOException {
        Matcher m = Pattern.compile("(?m)^  echos: \\[(.*)]$").matcher(Files.readString(Path.of("src/main/resources/config.yml")));
        assertTrue(m.find(), "structures.echos introuvable");
        return List.of(m.group(1).split(",\\s*"));
    }

    @Test
    void centralTownHasTheDrifterFourInOrder() {
        assertEquals(List.of("tablette", "circuit", "etabli", "puzzle"), Pillars.fixed("central_town"));
        assertNull(Pillars.fixed(null));
        assertNull(Pillars.fixed("forest_of_hope"));
    }

    @Test
    void fixedRiddlesAreDistinctInTheReserveAndOnePerPillar() throws IOException {
        String puzzles = Files.readString(GAME.resolve("Puzzles.java"));
        assertFalse(Pillars.places().isEmpty());
        for (String place : Pillars.places()) {
            List<String> own = Pillars.fixed(place);
            assertEquals(own.size(), new HashSet<>(own).size(), place + " : deux piliers ont la meme enigme");
            for (String kind : own) assertTrue(puzzles.contains("TITLES.put(\"" + kind + "\""), place + " : " + kind + " n'est pas dans la reserve");
            String[] q = quest(place);
            assertEquals("PUZZLE", q[0], place);
            assertEquals(own.size(), Integer.parseInt(q[1]), place + " : autant de piliers que d'enigmes fixes");
        }
    }

    @Test
    void echoesDrawTheirRiddles() throws IOException {
        for (String echo : echoes()) assertNull(Pillars.fixed(echo), echo + " est un Echo : ses enigmes sont tirees au hasard");
    }

    @Test
    void centralTownAndForestOfHopeAreAnchorsWithTheirOwnQuests() throws IOException {
        List<String> echos = echoes();
        assertFalse(echos.contains("central_town"));
        assertFalse(echos.contains("forest_of_hope"));
        assertArrayEquals(new String[]{"PUZZLE", "4"}, quest("central_town"));
        assertArrayEquals(new String[]{"CARRY", "3"}, quest("forest_of_hope"));
    }
}
