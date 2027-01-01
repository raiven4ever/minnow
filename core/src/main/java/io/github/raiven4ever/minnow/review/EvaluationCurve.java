package io.github.raiven4ever.minnow.review;

import io.github.raiven4ever.minnow.engine.Evaluation.Score;
import java.util.*;

/** Fixed, White-relative win chances independent of the two players' rating adjustments. */
public final class EvaluationCurve {
    private static final double SLOPE = 0.00368208;
    private EvaluationCurve() {}

    public static double whiteChance(Score score, boolean whiteMover) {
        double cp = whiteMover ? score.value() : -(double) score.value();
        if (score.mate()) return cp > 0 ? 1 : 0;
        return 1 / (1 + Math.exp(-SLOPE * cp));
    }

    /** SVG cubic control heights at x ± 1/3 ply. Flat extrema prevent spurious threats or mates. */
    public record Knot(int index, double value, double incoming, double outgoing) {}

    public static List<List<Knot>> runs(double[] values) {
        List<List<Knot>> result = new ArrayList<>();
        int start = 0;
        for (int i = 0; i <= values.length; i++) {
            if (i < values.length && Double.isFinite(values[i])) continue;
            if (i > start) result.add(segment(values, start, i));
            start = i + 1;
        }
        return List.copyOf(result);
    }

    private static List<Knot> segment(double[] values, int start, int end) {
        List<Knot> line = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            double y = values[i];
            double left = i == start ? 0 : y - values[i - 1];
            double right = i + 1 == end ? 0 : values[i + 1] - y;
            line.add(knot(i, y, left, right));
        }
        return List.copyOf(line);
    }

    private static Knot knot(int index, double y, double left, double right) {
        double tangent = left * right <= 0 ? 0 : 2 * left * right / (left + right);
        return new Knot(index, y, y - tangent / 3, y + tangent / 3);
    }
}
