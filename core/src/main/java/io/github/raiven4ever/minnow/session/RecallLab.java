package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Fsrs;
import io.github.raiven4ever.minnow.training.RecallOptions;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import io.github.raiven4ever.minnow.training.Schedule;
import io.github.raiven4ever.minnow.training.Schedule.Grade;
import io.github.raiven4ever.minnow.training.StudyDay;
import java.util.*;

public final class RecallLab {
    private static final int MIN_REVIEWS = 100;
    private RecallLab() {}

    public enum Task {
        EVALUATE("Evaluate predictions"), OPTIMIZE("Optimize weights"), SIMULATE("Simulate 30 days");
        public final String label;
        Task(String label) { this.label = label; }
    }
    public record Result(String report, String parameters) {}
    private record Observation(long card, long gap, Grade grade, boolean review) {}
    private record Score(int count, double loss, double error) {
        String summary() {
            return String.format(Locale.ROOT, "%d reviews · log loss %.3f · RMSE %.3f. Lower is better.",
                    count, loss / count, Math.sqrt(error / count));
        }
    }

    static Result run(Task task, Recall.Deck deck, RecallOptions options, long now) {
        if (task == Task.SIMULATE) return simulate(deck, options, now);
        List<Observation> data = observations(deck, options);
        Score score = evaluate(data, options.model);
        if (score.count == 0) return new Result("No later-day reviews in this history yet.", "");
        if (task == Task.EVALUATE) return new Result(score.summary(), "");
        if (score.count < MIN_REVIEWS) return new Result("Collect 100 later-day reviews to fit weights.", "");
        return optimize(data, options.model, score);
    }

    private static List<Observation> observations(Recall.Deck deck, RecallOptions options) {
        List<Observation> data = new ArrayList<>();
        Map<Long,Long> last = new java.util.concurrent.ConcurrentHashMap<>();
        for (int i = deck.events().size() - 1; i >= 0; i--) {
            Recall.Event event = deck.events().get(i);
            if (event.time() < options.ignoreBefore) continue;
            StudyDay day = options.day(event.time());
            Long previous = last.put(event.card(), day.start());
            long gap = previous == null ? 0 : day.daysSince(previous);
            data.add(new Observation(event.card(), gap, Grade.valueOf(event.grade()), event.review()));
        }
        return data;
    }

    private static Score evaluate(List<Observation> data, Fsrs model) {
        Map<Long,Fsrs.Memory> memory = new java.util.concurrent.ConcurrentHashMap<>();
        Fsrs.Memory zero = new Fsrs.Memory(0, 0);
        double loss = 0, error = 0;
        int count = 0;
        for (Observation event : data) {
            Fsrs.Memory before = memory.getOrDefault(event.card, zero);
            if (event.review && event.gap > 0) {
                double probability = model.recall(event.gap, before.stability());
                double actual = event.grade == Grade.AGAIN ? 0 : 1;
                double difference = Math.abs(probability - actual);
                loss -= Math.log(Math.max(1e-9, 1 - difference));
                error += difference * difference;
                count++;
            }
            memory.put(event.card, model.update(before.stability(), before.difficulty(), event.gap, event.grade));
        }
        return new Score(count, loss, error);
    }

    // Bounded coordinate search keeps fitting offline and independent of the Android UI.
    private static Result optimize(List<Observation> data, Fsrs initial, Score baseline) {
        Fsrs best = initial;
        Score score = baseline;
        for (double scale : new double[]{1.15, 1.05}) {
            double[] factors = factors(scale);
            for (int i = 0; i < 21; i++) {
                Fsrs base = best;
                for (double factor : factors) {
                    Fsrs trial = base.adjusted(i, factor);
                    Score result = evaluate(data, trial);
                    if (result.loss < score.loss) {
                        best = trial;
                        score = result;
                    }
                }
            }
        }
        return new Result("Fit on your history. " + score.summary() + " Save to apply.", best.parameters());
    }

    private static double[] factors(double scale) { return new double[]{scale, 1 / scale}; }

    private static PriorityQueue<Schedule> scheduled(Recall.Deck deck) {
        PriorityQueue<Schedule> reviews = new PriorityQueue<>(Comparator.comparingLong(Schedule::due));
        for (Recall.Card card : deck.cards()) {
            if (!card.suspended() && card.version() != 0) reviews.add(card.schedule());
        }
        return reviews;
    }

    private static Result simulate(Recall.Deck deck, RecallOptions options, long now) {
        PriorityQueue<Schedule> reviews = scheduled(deck);
        StudyDay start = options.day(now);
        long fresh = deck.fresh();
        int total = 0, peak = 0;
        Random random = new Random(42);
        for (int i = 1; i <= 30; i++) {
            long day = start.after(i);
            int count = 0;
            while (!reviews.isEmpty() && reviews.element().due() <= day && count < options.number(Key.REVIEWS)) {
                reviews.add(simulateReview(reviews.remove(), options, day, random));
                count++;
            }
            int limit = options.number(Key.NEW);
            if (!options.enabled(Key.IGNORE)) limit = Math.min(limit, options.number(Key.REVIEWS) - count);
            int added = (int) Math.min(fresh, limit);
            for (int j = 0; j < added; j++) reviews.add(simulateReview(Schedule.fresh(), options, day, random));
            fresh -= added;
            total += count + added;
            peak = Math.max(peak, count + added);
        }
        return new Result("Next 30 days · about " + total + " puzzles, peak " + peak
                + " per day. Current deck only. Assumes Good on new puzzles and same-day repeats.", "");
    }

    private static Schedule simulateReview(Schedule card, RecallOptions options, long day, Random random) {
        Grade grade = Grade.GOOD;
        if (card.last() != 0) {
            long gap = options.day(day).daysSince(options.day(card.last()).start());
            if (random.nextDouble() > options.model.recall(gap, card.stability())) grade = Grade.AGAIN;
        }
        Schedule next = card.grade(grade, day, options, random.nextLong());
        long tomorrow = options.day(day).end();
        for (int i = 0; i < 100 && next.learning() && next.due() < tomorrow; i++) {
            next = next.grade(Grade.GOOD, next.due(), options, random.nextLong());
        }
        return next;
    }
}
