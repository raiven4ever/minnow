package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import io.github.raiven4ever.minnow.training.Schedule.Grade;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class FsrsTest {
    private static final RecallOptions DEFAULTS = RecallOptions.defaults();

    @Test public void initialStatesMatchFsrsRs662InferenceExample() {
        double[] stability = {.212, 1.2931, 2.3065, 8.2956};
        double[] difficulty = {6.4133, 5.1121707, 2.118104, 1};
        for (Grade grade : Grade.values()) {
            Fsrs.Memory memory = DEFAULTS.model.update(0, 0, 0, grade);
            assertEquals(stability[grade.ordinal()], memory.stability(), 1e-5);
            assertEquals(difficulty[grade.ordinal()], memory.difficulty(), 1e-5);
            assertEquals(.9, DEFAULTS.model.recall(memory.stability(), memory.stability()), 1e-6);
        }
    }

    @Test public void retentionAndIntervalsStayConsistent() {
        Fsrs model = DEFAULTS.model;
        for (int target = 70; target < 100; target++) {
            assertEquals(target / 100.0, model.recall(model.interval(15, target), 15), 1e-6);
        }
        assertTrue(model.interval(15, 95) < model.interval(15, 90));
        assertEquals(1, Schedule.reviewDays(30, DEFAULTS.day(1), new RecallOptions(
                Collections.singletonMap(Key.MAX, "1"), 0), 1));
    }

    @Test public void reviewButtonsStayOrderedAcrossFuzzAndDifferentRetentions() {
        long now = DEFAULTS.day(1700000000000L).start();
        Schedule previous = new Schedule(5, 9, now - 86400000L, now, -1, false);
        for (int seed = 0; seed < 40; seed++) {
            long hard = previous.grade(Grade.HARD, now, DEFAULTS, seed).due();
            long good = previous.grade(Grade.GOOD, now, DEFAULTS, seed).due();
            long easy = previous.grade(Grade.EASY, now, DEFAULTS, seed).due();
            assertTrue(hard < good && good < easy);
        }
    }

    @Test public void rejectInvalidFieldsBeforeSaving() {
        assertFalse(Key.LEARN.error("0m").isEmpty());
        assertFalse(Key.REVIEWS.error("-1").isEmpty());
        assertFalse(Key.PARAMS.error(Fsrs.DEFAULTS.replace("0.212", "NaN")).isEmpty());
        assertFalse(Key.CUTOFF.error("2026-02-29").isEmpty());
        assertTrue(Key.NEW_TODAY.error("").isEmpty());
        assertTrue(Key.NEW.error("0").isEmpty());
        assertTrue(Key.LEARN.error("").isEmpty());
    }
}
