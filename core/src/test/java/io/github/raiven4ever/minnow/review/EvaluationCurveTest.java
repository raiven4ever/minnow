package io.github.raiven4ever.minnow.review;

import io.github.raiven4ever.minnow.engine.Evaluation.Score;
import org.junit.Test;
import static org.junit.Assert.*;

public class EvaluationCurveTest {
    @Test public void sameScaleFromBothSeats() {
        assertEquals(.5, EvaluationCurve.whiteChance(new Score(false, 0), true), 0);
        assertEquals(.591, EvaluationCurve.whiteChance(new Score(false, 100), true), .001);
        assertEquals(EvaluationCurve.whiteChance(new Score(false, 300), true),
                EvaluationCurve.whiteChance(new Score(false, -300), false), 0);
        assertEquals(1, EvaluationCurve.whiteChance(new Score(true, -3), false), 0);
        assertEquals(0, EvaluationCurve.whiteChance(new Score(true, 1), false), 0);
    }

    @Test public void cubicControlsStayWithinEachMoveAndBreakAtUnknowns() {
        double[] values = { .5, .54, .87, .9, .1, .1, 1, 0, Double.NaN, .6, Double.NaN };
        var runs = EvaluationCurve.runs(values);
        assertEquals(2, runs.size());
        assertEquals(1, runs.get(1).size());
        assertEquals(9, runs.get(1).get(0).index());
        var curve = runs.get(0);
        assertEquals(8, curve.size());
        for (int i = 1; i < curve.size(); i++) {
            var start = curve.get(i - 1);
            var end = curve.get(i);
            double low = Math.min(start.value(), end.value());
            double high = Math.max(start.value(), end.value());
            assertTrue(start.outgoing() >= low && start.outgoing() <= high);
            assertTrue(end.incoming() >= low && end.incoming() <= high);
            assertEquals(values[i], end.value(), 0);
            assertEquals(end.value() - end.incoming(), end.outgoing() - end.value(), 1e-12);
        }
        assertEquals(.9, curve.get(3).outgoing(), 0);
        assertTrue(EvaluationCurve.runs(new double[]{Double.NaN}).isEmpty());
    }
}
