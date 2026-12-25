package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchPgnTest {
    private static Match play(Chess board, boolean white, String moves) {
        Match game = new Match("test", "Test", board.fen(), "", Bot.custom("Ace \"A\" \\ bot", false, 4, 2500),
                white, false, Rating.seed(null), board);
        if (!moves.isEmpty()) {
            for (String move : moves.split(" ")) game = game.advance(game.board().resolve(move));
        }
        return game;
    }

    private static Pgn replay(Match match, boolean resign) {
        Pgn pgn = new Pgn(MatchPgn.write(match, resign));
        AnalysisSession line = new AnalysisSession(pgn);
        assertEquals(match.start(), line.getPosition().fen());
        line.last();
        assertEquals(match.board().fen(), line.getPosition().fen());
        return pgn;
    }

    @Test public void entireGameSurvivesBeyondVisibleNotation() {
        Match game = play(new Chess(), false, "e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6");
        Pgn saved = replay(game, true);
        assertEquals(game.bot().name(), saved.white);
        assertEquals("You", saved.black);
        assertEquals("1-0", saved.result);
        assertTrue(saved.raw.contains("1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. O-O Nf6 1-0"));
        assertFalse(saved.raw.contains("[SetUp"));
    }

    @Test public void mateAndDraw() {
        Pgn mate = replay(play(new Chess(), true, "f3 e5 g4 Qh4#"), false);
        assertTrue(mate.raw.contains("2. g4 Qh4# 0-1"));
        assertEquals("0-1", mate.result);
        Pgn draw = replay(play(new Chess(), true, "Nf3 Nf6 Ng1 Ng8 Nf3 Nf6 Ng1 Ng8"), false);
        assertEquals("1/2-1/2", draw.result);
    }

    @Test public void nonstandardStartsAndCastling() {
        Pgn ep = replay(play(Chess.parse("4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 17"), true, "dxe3"), true);
        assertTrue(ep.raw.contains("17... dxe3 0-1"));
        Pgn castle = replay(play(Chess.parse("k7/8/8/8/8/8/8/6KR w H - 0 1"), false, "O-O"), true);
        assertTrue(castle.raw.contains("[Variant \"Chess960\"]"));
        assertTrue(castle.raw.contains("1. O-O 1-0"));
    }

    @Test public void resigningBeforeFirstMoveStillHasAResult() {
        Pgn saved = replay(play(new Chess(), true, ""), true);
        assertEquals("0-1", saved.result);
        assertEquals(1, saved.getPositions().size());
        assertThrows(IllegalArgumentException.class, () -> new Pgn("[White \"W\"] [Black \"B\"] *"));
    }
}
