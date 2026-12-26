package io.github.raiven4ever.minnow.sdk;

import static org.junit.Assert.*;
import io.github.raiven4ever.minnow.session.Recall;
import io.github.raiven4ever.minnow.session.RecallQueue;
import io.github.raiven4ever.minnow.training.Schedule;
import java.util.Optional;
import org.junit.Test;

public class OverviewTest {
    @Test public void readyTakesPrecedenceOverWaitingAndLimits() {
        Recall.Card card = new Recall.Card(1, "", true, "", false, Schedule.fresh(), 0);
        RecallQueue queue = new RecallQueue(3, 2, 1, 6, 5, 0, Optional.of(card));
        assertEquals(Overview.State.READY, Overview.state(queue));
        assertEquals(3, Overview.Count.NEW.value(queue));
        assertEquals(2, Overview.Count.LEARNING.value(queue));
        assertEquals(1, Overview.Count.DUE.value(queue));
        assertEquals(Overview.State.WAITING, state(1, 1));
        assertEquals(Overview.State.LIMITED, state(0, 1));
        assertEquals(Overview.State.EMPTY, state(0, 0));
    }

    private static Overview.State state(int learning, int hidden) {
        return Overview.state(new RecallQueue(0, learning, 0, 0, hidden, 0, Optional.empty()));
    }
}
