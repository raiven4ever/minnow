package io.github.raiven4ever.minnow.training;

import java.util.Map;
import java.util.Optional;

public record Rating(double points, int games) {
    public enum Result {
        WIN(1), DRAW(0.5), LOSS(0);

        private final double score;
        Result(double score) { this.score = score; }
    }

    public Rating {
        if (!Double.isFinite(points) || points < 0 || games < 0)
            throw new IllegalArgumentException("Invalid rating");
    }

    public static Rating seed(Rating parent) {
        return new Rating(parent != null && parent.established() ? parent.points : 400, 0);
    }

    public boolean established() { return games >= 10; }

    /** Caller records each completed rated game once against its original estimate. */
    public Rating after(double estimatedRating, Result result) {
        if (!Double.isFinite(estimatedRating)) throw new IllegalArgumentException("Missing bot estimate");
        double expected = 1 / (1 + Math.pow(10, (estimatedRating - points) / 400));
        int k = established() ? 32 : 160;
        return new Rating(Math.max(0, points + k * (result.score - expected)), games + 1);
    }

    /** Only exact, compatible configurations belong in this ID to estimatedRating map. */
    public Optional<String> nearest(Map<String, Double> eligible) {
        String best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Map.Entry<String, Double> bot : eligible.entrySet()) {
            Double estimate = bot.getValue();
            if (estimate == null || !Double.isFinite(estimate)) continue;
            double difference = Math.abs(points - estimate);
            if (difference < distance) {
                distance = difference;
                best = bot.getKey();
            }
        }
        return Optional.ofNullable(best);
    }
}
