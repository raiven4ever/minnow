package io.github.raiven4ever.minnow.session;

import java.util.List;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;
import static io.github.raiven4ever.minnow.session.PoolRules.Advantage.*;

public class PhaseSelectionTest {
    @Test public void relativeAdvantage() {
        var winning = new PoolRules(1, 10, 3, 1, 1, 150, WINNING);
        var losing = new PoolRules(1, 10, 3, 1, 1, 150, LOSING);
        assertTrue(winning.accepts(-120, false));
        assertTrue(losing.accepts(-120, true));
        assertFalse(winning.accepts(-120, true));
        assertFalse(losing.accepts(151, false));
        assertTrue(PoolRules.DEFAULT.accepts(50, false));
        assertFalse(PoolRules.DEFAULT.accepts(51, false));
        assertTrue(new PoolRules(0, 3, 0, 2, 0, 150, ANY).accepts(-140, true));
    }

    @Test public void noContradictions() {
        assertThrows(IllegalArgumentException.class, () -> new PoolRules(5, 4, 3, 1, 0, 150, ANY));
        assertThrows(IllegalArgumentException.class, () -> new PoolRules(0, 4, 3, 0, 0, 150, ANY));
        assertThrows(IllegalArgumentException.class, () -> new PoolRules(0, 4, 3, 3, 0, 50, WINNING));
        assertThrows(IllegalArgumentException.class, () -> ExerciseSetup.parse("WHITE", "0"));
        assertThrows(IllegalArgumentException.class, () -> ExerciseSetup.parse("BLACK", "-7"));
        assertFalse(ExerciseSetup.valid("1.5"));
    }

    @Test public void unseenFailedAndOlderPositionsReceiveMoreWeight() {
        var origin = PhasePool.Origin.GENERATED;
        var seen = new PhasePool.Entry("seen", "", origin, 0, 3, 1, 0);
        var older = new PhasePool.Entry("older", "", origin, 0, 2, 1, 0);
        var failed = new PhasePool.Entry("failed", "", origin, 0, 1, 0, 2);
        var unseen = new PhasePool.Entry("unseen", "", origin, 0, 0, 0, 0);
        var rows = List.of(seen, older, failed, unseen);
        var random = new Random(234);
        int[] count = new int[4];
        for (int i = 0; i < 10000; i++) count[rows.indexOf(PhaseSelection.weighted(rows, 0, random))]++;
        assertTrue(count[0] > 0 && count[0] < count[1] && count[1] < count[2] && count[2] < count[3]);
    }
}
