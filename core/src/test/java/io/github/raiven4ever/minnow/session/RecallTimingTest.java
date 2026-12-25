package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Schedule;
import io.github.raiven4ever.minnow.training.RecallOptions;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecallTimingTest {
    private static final RecallOptions EXACT = new RecallOptions(Collections.singletonMap(Key.AHEAD, "0"), 0);

    private static Recall.Card card(long id, Schedule schedule, boolean suspended) {
        return new Recall.Card(id, "", true, "", suspended, schedule, schedule.last());
    }

    private static Recall.Deck deck(Recall.Card... cards) {
        return new Recall.Deck(Arrays.asList(cards), Collections.emptyList(), Collections.emptyMap(), EXACT);
    }

    @Test public void learningUnlocksOnTheSameDeckWithoutReloading() {
        for (Schedule.Grade grade : new Schedule.Grade[]{Schedule.Grade.AGAIN, Schedule.Grade.HARD}) {
            Schedule step = Schedule.fresh().grade(grade, 1234, EXACT, 1);
            Recall.Card puzzle = card(1, step, false);
            Recall.Deck queue = deck(card(2, Schedule.fresh(), true), puzzle);
            assertEquals(1, queue.queue(step.due()).learning());
            assertFalse(queue.queue(step.due() - 1).first().isPresent());
            assertEquals(step.due(), queue.nextDue(step.due() - 1));
            assertSame(puzzle, queue.queue(step.due()).first().get());
            assertEquals(0, queue.nextDue(step.due()));
            assertEquals(0, queue.queue(step.due()).due());
        }
    }

    @Test public void newlyDuePuzzleTakesPriorityOverFreshCards() {
        Schedule step = Schedule.fresh().grade(Schedule.Grade.AGAIN, 1000, EXACT, 1);
        Schedule review = Schedule.fresh().grade(Schedule.Grade.EASY, 1000, EXACT, 1);
        Recall.Card learning = card(1, step, false);
        Recall.Card fresh = card(2, Schedule.fresh(), false);
        Recall.Deck queue = deck(card(3, Schedule.fresh().grade(Schedule.Grade.AGAIN, 10, EXACT, 1), true),
                learning, card(4, review, false), fresh);
        assertSame(fresh, queue.queue(1000).first().get());
        assertEquals(step.due(), queue.nextDue(1000));
        assertSame(learning, queue.queue(step.due()).first().get());
        assertEquals(EXACT.day(step.due()).end(), queue.nextDue(step.due()));
        assertEquals(1, queue.queue(review.due()).due());
    }

    @Test public void homeCountsAllPuzzlesAtTheBoundary() {
        TrainingController.Home home = new TrainingController.Home("", 0, deck(
                card(1, Schedule.fresh(), false), card(2, new Schedule(1, 2, 1, 200, -1, false), false),
                card(3, new Schedule(1, 2, 1, 200, -1, false), false),
                card(4, new Schedule(1, 2, 1, 300, -1, false), false)));
        assertEquals(1, home.due(199));
        assertEquals(200, home.nextDue(199));
        assertEquals(3, home.due(200));
        assertEquals(300, home.nextDue(200));
        assertEquals(0, home.nextDue(300));
    }
}
