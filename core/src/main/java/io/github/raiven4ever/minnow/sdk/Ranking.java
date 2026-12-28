package io.github.raiven4ever.minnow.sdk;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Minimize two caller-supplied scores in order and sample uniformly from exact ties. */
public final class Ranking {
    private Ranking() {}

    public record Score<T>(T key, double primary, double secondary) {
        public Score {
            if (!Double.isFinite(primary) || !Double.isFinite(secondary))
                throw new IllegalArgumentException("Expected finite scores");
        }
    }

    public record Draw<T>(T key, int primaryTies, int finalTies) {}

    public static <T> Draw<T> sampleMinimum(List<Score<T>> scores, Random random) {
        double best = scores.stream().mapToDouble(Score::primary).min().orElseThrow();
        double second = Double.POSITIVE_INFINITY;
        List<T> options = new ArrayList<>();
        int ties = 0;
        for (Score<T> score : scores) {
            if (score.primary != best) continue;
            ties++;
            if (score.secondary < second) {
                second = score.secondary;
                options.clear();
            }
            if (score.secondary == second) options.add(score.key);
        }
        return new Draw<>(options.get(random.nextInt(options.size())), ties, options.size());
    }
}
