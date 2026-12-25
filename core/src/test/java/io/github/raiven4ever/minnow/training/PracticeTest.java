package io.github.raiven4ever.minnow.training;

import static org.junit.Assert.*;
import io.github.raiven4ever.minnow.chess.Chess;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public class PracticeTest {
    @Test public void scheduleUsesPersonalHistoryAndLearningSteps() {
        RecallOptions options = RecallOptions.defaults();
        long now = options.day(1000000000L).start() + 100000;
        Schedule fresh = Schedule.fresh();
        Schedule first = fresh.grade(Schedule.Grade.GOOD, now, options, 1);
        assertEquals(2.3065, first.stability(), .0001);
        assertEquals(now + TimeUnit.MINUTES.toMillis(10), first.due());
        assertTrue(first.learning());
        Schedule good = first.grade(Schedule.Grade.GOOD, first.due(), options, 1);
        assertFalse(good.learning());
        assertEquals(options.day(now).after(2), good.due());
        Schedule again = good.grade(Schedule.Grade.AGAIN, good.due(), options, 1);
        assertTrue(again.relearning());
        assertEquals(good.due() + 600000, again.due());
        assertTrue(again.stability() < good.stability());
        assertTrue(good.grade(Schedule.Grade.EASY, good.due(), options, 1).stability()
                > good.grade(Schedule.Grade.HARD, good.due(), options, 1).stability());
    }

    @Test public void checkmateAndResignationUseFrozenEstimate() {
        Chess board = new Chess();
        Bot bot = Bot.parse("sf19|Test|20|500|400|0");
        Match match = new Match("Standard", "Standard", board.fen(), "", bot, false, true,
                Rating.seed(null), board);
        for (String token : "f3 e5 g4 Qh4".split(" ")) match = match.advance(match.board().resolve(token));
        assertEquals(480, match.finish(false).points(), .001);
        assertEquals(320, match.finish(true).points(), .001);
        assertNull(Bot.custom("Other", false, 20, 500).estimate());
        assertEquals(bot, Bot.parse(bot.encode()));
    }
}
