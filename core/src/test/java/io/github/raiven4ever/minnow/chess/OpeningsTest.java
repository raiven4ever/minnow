package io.github.raiven4ever.minnow.chess;

import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class OpeningsTest {
    private static final String ALEKHINE = "Alekhine Defense";
    @Test public void completeIndexReplaysAndClassifiesEveryPly() {
        assertEquals(3865, Openings.lines().size());
        int middle = 0;
        for (var line : Openings.lines()) {
            Chess board = line.replay();
            assertEquals(line.moves(), line.fen(), board.fen());
            var phase = GamePhase.OPENING;
            for (Chess p = board; p != null; p = p.getPrevious()) phase = phase.advance(p);
            assertEquals(line.phase(), phase);
            if (phase == GamePhase.MIDDLEGAME) middle++;
            assertFalse(Openings.identify(board).isEmpty());
        }
        assertTrue(middle > 0);
    }

    @Test public void namedEntriesUseShortestMatchingLineWithoutDiscardingAlternatives() {
        var rows = Openings.search("", ALEKHINE, false, 0, 500, Map.of());
        assertEquals(1, rows.stream().filter(row -> row.name().equals(ALEKHINE)).count());
        assertEquals("1. e4 Nf6", rows.get(0).moves());
        for (var row : Openings.lines()) {
            if (row.name().equals(ALEKHINE))
                assertTrue(Openings.identify(Chess.parse(row.fen())).contains(row.name()));
        }
        assertEquals("B03", Openings.search("B03", ALEKHINE, false, 0, 1, Map.of()).get(0).eco());
    }

    @Test public void transpositionAndHistory() {
        var line = Openings.search("Najdorf", "", false, 0, 100, Map.of()).stream()
                .filter(row -> row.name().endsWith("Najdorf Variation")).findFirst().orElseThrow();
        Chess position = new Chess();
        for (String move : "e4 c5 Nf3 d6 d4 cxd4 Nxd4 a6 Nc3 Nf6".split(" ")) position = position.play(position.resolve(move));
        String label = Openings.identify(position);
        assertTrue(label, label.contains("Najdorf"));
        assertEquals(label, Openings.identify(line.replay()));
        assertNotEquals(label, Openings.identify(position.getPrevious()));
        assertEquals(label, Openings.identify(position.play(position.resolve("Nb1"))));
        assertEquals(line, Openings.search("", "", false, 0, 1, Map.of(line.name(), true)).get(0));
        assertTrue(Openings.search("1. e4 c5", "", true, 0, 20, Map.of()).stream()
                .allMatch(row -> row.phase() == GamePhase.OPENING && row.moves().startsWith("1. e4 c5")));
    }
}
