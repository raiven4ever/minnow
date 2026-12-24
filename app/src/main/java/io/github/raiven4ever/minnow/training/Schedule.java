package io.github.raiven4ever.minnow.training;

import static io.github.raiven4ever.minnow.training.RecallOptions.Key.*;
import java.util.List;
import java.util.Random;

public record Schedule(double stability, double difficulty, long last, long due, int step, boolean relearning) {
    private static final double FUZZ_START = 2.5;
    public enum Grade { AGAIN, HARD, GOOD, EASY }

    public static Schedule fresh() { return new Schedule(0, 0, 0, 0, -1, false); }
    public boolean learning() { return step >= 0; }

    public Schedule grade(Grade grade, long now, RecallOptions options, long seed) {
        StudyDay today = options.day(now);
        long days = last == 0 ? 0 : today.daysSince(options.day(last).start());
        Fsrs.Memory memory = options.model.update(stability, difficulty, days, grade);
        boolean lapse = relearning || (last != 0 && !learning());
        List<Integer> steps = lapse ? options.relearning : options.learning;
        int next = nextStep(grade, steps.size());
        double interval = options.model.interval(memory.stability(), options.number(RETENTION));
        if (next >= 0) {
            long seconds = delay(steps, next, grade);
            return learningAt(memory, now, today, seconds, next, lapse);
        }
        if (steps.isEmpty() && shortTerm(grade, interval)) {
            return learningAt(memory, now, today, Math.max(1, Math.round(interval * 86400)), 0, lapse);
        }
        int length = passingReview(grade) ? passingDays(grade, days, today, options, seed)
                : reviewDays(interval, today, options, seed);
        long target = today.after(length);
        return new Schedule(memory.stability(), memory.difficulty(), now, target, -1, false);
    }

    private boolean passingReview(Grade grade) { return last != 0 && !learning() && grade != Grade.AGAIN; }

    // Review buttons must stay ordered, even if two fuzzy intervals overlap.
    private int passingDays(Grade grade, long days, StudyDay today, RecallOptions options, long seed) {
        long previous = options.day(due).daysSince(options.day(last).start());
        int length = 0;
        for (int rating = Grade.HARD.ordinal(); rating <= grade.ordinal(); rating++) {
            Fsrs.Memory next = options.model.update(stability, difficulty, days, Grade.values()[rating]);
            double target = options.model.interval(next.stability(), options.number(RETENTION));
            int candidate = reviewDays(target, today, options, seed);
            if (Math.round(target) > previous) candidate = Math.max(candidate, (int) previous + 1);
            else if (Math.round(target + fuzz(target)) >= previous) candidate = Math.max(candidate, (int) previous);
            length = Math.max(length + 1, candidate);
        }
        return Math.min(options.number(MAX), length);
    }

    private boolean shortTerm(Grade grade, double interval) {
        return interval < .5 && grade != Grade.EASY && (learning() || last == 0 || grade == Grade.AGAIN);
    }

    private static Schedule learningAt(Fsrs.Memory memory, long now, StudyDay day, long seconds, int step, boolean lapse) {
        long due = now + seconds * 1000;
        if (due >= day.end()) due = day.after(Math.max(1, (int) (seconds / 86400)));
        return new Schedule(memory.stability(), memory.difficulty(), now, due, step, lapse);
    }

    private int nextStep(Grade grade, int size) {
        if (size == 0 || grade == Grade.EASY) return -1;
        if (grade == Grade.AGAIN) return 0;
        if (last != 0 && !learning()) return -1;
        int index = Math.max(0, Math.min(step, size - 1));
        if (grade == Grade.HARD) return index;
        return index + 1 < size ? index + 1 : -1;
    }

    private static long delay(List<Integer> steps, int index, Grade grade) {
        long seconds = steps.get(index);
        if (index != 0 || grade != Grade.HARD) return seconds;
        return steps.size() > 1 ? (seconds + steps.get(1)) / 2 : seconds + Math.min(86400, seconds / 2);
    }

    private static double fuzz(double target) {
        if (target < FUZZ_START) return 0;
        return 1 + .15 * (Math.min(target, 7) - FUZZ_START)
                + .1 * Math.max(0, Math.min(target, 20) - 7) + .05 * Math.max(0, target - 20);
    }

    // Anki's interval fuzz bands, with lower selection weights on easy days.
    public static int reviewDays(double interval, StudyDay day, RecallOptions options, long seed) {
        int maximum = options.number(MAX);
        double target = Math.min(interval, maximum);
        if (target < FUZZ_START) return Math.max(1, (int) Math.round(target));
        double delta = fuzz(target);
        int low = Math.max(1, (int) Math.round(target - delta));
        int high = Math.min(maximum, (int) Math.round(target + delta));
        Random random = new Random(seed * 1000003L + day.start());
        double total = 0;
        int chosen = low;
        for (int i = low; i <= high; i++) {
            double weight = switch (options.ease((day.weekday() + i) % 7)) {
                case 1 -> .5;
                case 2 -> .05;
                default -> 1;
            };
            total += weight;
            if (random.nextDouble() * total < weight) chosen = i;
        }
        return chosen;
    }
}
