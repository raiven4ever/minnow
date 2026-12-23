package io.github.raiven4ever.minnow.training;

import java.util.concurrent.TimeUnit;

/** FSRS v4 with its published default weights and 90% desired retention. */
public record Schedule(double stability, double difficulty, long last, long due, boolean learning) {
    public enum Grade { AGAIN, HARD, GOOD, EASY }
    private static final double DAY = TimeUnit.DAYS.toMillis(1);

    public static Schedule fresh() { return new Schedule(0, 0, 0, 0, false); }

    public Schedule grade(Grade grade, long now) {
        int g = grade.ordinal() + 1;
        double d = last == 0 ? 4.93 - .94 * (g - 3) : .01 * 4.93 + .99 * (difficulty - .86 * (g - 3));
        double s = last == 0 ? initial(grade) : updated(grade, Math.max(0, now - last) / DAY);
        boolean learn = grade == Grade.AGAIN || (grade == Grade.HARD && (learning || last == 0));
        long delay = learn ? TimeUnit.MINUTES.toMillis(grade == Grade.AGAIN ? 1 : 10)
                : TimeUnit.DAYS.toMillis(Math.max(1, Math.round(s)));
        return new Schedule(s, Math.max(1, Math.min(10, d)), now, now + delay, learn);
    }

    private static double initial(Grade grade) {
        return switch (grade) {
            case AGAIN -> .4;
            case HARD -> .6;
            case GOOD -> 2.4;
            case EASY -> 5.8;
        };
    }

    private double updated(Grade grade, double elapsed) {
        double forgotten = 1 - 1 / (1 + elapsed / (9 * stability));
        if (grade == Grade.AGAIN) {
            double lapse = 2.18 * Math.pow(difficulty, -.05) * (Math.pow(stability + 1, .34) - 1)
                    * Math.exp(1.26 * forgotten);
            return Math.max(.1, Math.min(stability, lapse));
        }
        double factor = grade == Grade.HARD ? .29 : grade == Grade.EASY ? 2.61 : 1;
        double growth = Math.exp(1.49) * (11 - difficulty) * Math.pow(stability, -.14)
                * Math.expm1(.94 * forgotten) * factor;
        return stability * (1 + growth);
    }
}
