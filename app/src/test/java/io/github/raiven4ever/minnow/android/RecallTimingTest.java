package io.github.raiven4ever.minnow.android;

import io.github.raiven4ever.minnow.training.Schedule;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecallTimingTest {
    private static Recall.Card card(long id, Schedule schedule, boolean suspended) {
        return new Recall.Card(id, "", true, "", suspended, schedule, schedule.last());
    }

    private static Recall.Deck deck(Recall.Card... cards) {
        return new Recall.Deck(Arrays.asList(cards), Collections.emptyList(), Collections.emptyMap());
    }

    @Test public void learningUnlocksOnTheSameDeckWithoutReloading() {
        for (Schedule.Grade grade : new Schedule.Grade[]{Schedule.Grade.AGAIN, Schedule.Grade.HARD}) {
            Schedule step = Schedule.fresh().grade(grade, 1234);
            Recall.Card puzzle = card(1, step, false);
            Recall.Deck queue = deck(card(2, Schedule.fresh(), true), puzzle);
            assertEquals(1, queue.learning());
            assertFalse(queue.firstReady(step.due() - 1).isPresent());
            assertEquals(step.due(), queue.nextDue(step.due() - 1));
            assertSame(puzzle, queue.firstReady(step.due()).get());
            assertEquals(0, queue.nextDue(step.due()));
            assertEquals(0, queue.due(step.due()));
        }
    }

    @Test public void newlyDuePuzzleTakesPriorityOverFreshCards() {
        Schedule step = Schedule.fresh().grade(Schedule.Grade.AGAIN, 1000);
        Schedule review = Schedule.fresh().grade(Schedule.Grade.GOOD, 1000);
        Recall.Card learning = card(1, step, false);
        Recall.Card fresh = card(2, Schedule.fresh(), false);
        Recall.Deck queue = deck(card(3, Schedule.fresh().grade(Schedule.Grade.AGAIN, 10), true),
                learning, card(4, review, false), fresh);
        assertSame(fresh, queue.firstReady(1000).get());
        assertEquals(step.due(), queue.nextDue(1000));
        assertSame(learning, queue.firstReady(step.due()).get());
        assertEquals(review.due(), queue.nextDue(step.due()));
        assertEquals(1, queue.due(review.due()));
    }

    @Test public void homeCountsAllPuzzlesAtTheBoundary() {
        TrainingController.Home home = new TrainingController.Home("", 0, Arrays.asList(0L, 200L, 200L, 300L));
        assertEquals(1, home.due(199));
        assertEquals(200, home.nextDue(199));
        assertEquals(3, home.due(200));
        assertEquals(300, home.nextDue(200));
        assertEquals(0, home.nextDue(300));
    }
}
