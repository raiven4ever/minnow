package io.github.raiven4ever.minnow.chess;

import org.junit.Test;
import java.util.List;
import static io.github.raiven4ever.minnow.chess.GamePhase.*;
import static org.junit.Assert.assertEquals;

public class GamePhaseTest {
    private static Chess position(String ranks) {
        return Chess.parse(ranks + " w - - 0 1");
    }

    @Test public void exactMixednessBoundary() {
        assertEquals(OPENING, classify(position("rnbqkbnr/pp5p/5p2/3p3P/P1p1pPp1/1P6/2PPP1P1/RNBQKBNR")));
        assertEquals(MIDDLEGAME, classify(position("rnbqkbnr/1p1p3p/p1p5/P3pppP/1P1P2P1/8/2P1PP2/RNBQKBNR")));
    }

    @Test public void materialIgnoresPawnsAndKings() {
        assertEquals(OPENING, classify(position("rnbqkb1r/pppppppp/8/8/8/8/PPPPPPPP/R1BQKB1R")));
        assertEquals(MIDDLEGAME, classify(position("r1bqkb1r/pppppppp/8/8/8/8/PPPPPPPP/R1BQKB1R")));
        assertEquals(MIDDLEGAME, classify(position("r1b1kb1r/pppppppp/8/8/8/8/PPPPPPPP/R3KB1R")));
        assertEquals(ENDGAME, classify(position("r1b1k2r/pppppppp/8/8/8/8/PPPPPPPP/R3KB1R")));
    }

    @Test public void gameBoundariesNeverRegress() {
        var game = new Pgn("[White \"Ann\"]\n[Black \"Ben\"]\n1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O Be7 6. Re1 b5 7. Bb3 d6 8. d4 Qd7 9. Qd3 Bb7 10. Bg5 *");
        var phases = timeline(game.getPositions());
        assertEquals(OPENING, phases.get(0));
        assertEquals(MIDDLEGAME, phases.get(phases.size() - 1));
        Chess sparse = position("rnbqkbnr/pppppppp/8/8/8/8/1NBQBN2/R3K2R");
        Chess ending = position("4k3/8/8/8/8/8/8/R3K3");
        assertEquals(List.of(OPENING, MIDDLEGAME, MIDDLEGAME, ENDGAME, ENDGAME),
                timeline(List.of(new Chess(), sparse, new Chess(), ending, sparse)));
    }
}
