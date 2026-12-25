package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.PlaySetup.Side;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.training.Match;
import io.github.raiven4ever.minnow.training.Rating;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaySetupTest {
    private static PlaySetup.Option option(Side side, Chess board) {
        return new PlaySetup.Option("Test", "Test", board, Rating.seed(null),
                Bot.custom("Test", false, 4, 2500), side, false, "", false);
    }

    @Test public void fixedColorRespectsThePositionTurn() {
        Chess start = new Chess();
        Chess after = start.play(start.resolve("e4"));
        Random generator = new Random(1);
        assertTrue(option(Side.WHITE, start).newMatch(generator).myTurn());
        assertFalse(option(Side.BLACK, start).newMatch(generator).myTurn());
        assertFalse(option(Side.WHITE, after).newMatch(generator).myTurn());
        assertTrue(option(Side.BLACK, after).newMatch(generator).myTurn());
        assertEquals(new Random(1).nextLong(), generator.nextLong());
    }

    @Test public void randomDrawsOncePerGameAndKeepsColorAfterMoves() {
        PlaySetup.Option setup = option(Side.RANDOM, new Chess());
        Random generator = new Random(1);
        Match first = setup.newMatch(generator);
        assertTrue(first.white());
        Match moved = first.advance(first.board().resolve("d4"));
        assertTrue(moved.white());
        assertFalse(moved.myTurn());
        Match second = setup.newMatch(generator);
        assertFalse(second.white());
        assertFalse(second.myTurn());
        assertEquals(Side.RANDOM, setup.side());
    }
}
