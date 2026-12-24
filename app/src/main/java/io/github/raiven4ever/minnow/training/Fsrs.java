package io.github.raiven4ever.minnow.training;

import java.util.Arrays;
import io.github.raiven4ever.minnow.training.Schedule.Grade;

/** FSRS-6 equations and parameters from fsrs-rs v6.6.2 (Anki 26.11). */
public final class Fsrs {
    public static final String DEFAULTS = "0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, "
            + "1.8722, 0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, "
            + "0.5425, 0.0912, 0.0658, 0.1542";
    private static final double[] LOW = {.001,.001,.001,.001,1,.001,.001,.001,0,0,.001,.001,.001,.001,0,0,1,0,0,0,.1};
    private static final double[] HIGH = {100,100,100,100,10,4,4,.75,4.5,.8,3.5,5,.25,.9,4,1,6,2,2,.8,.8};
    private final double[] w;
    private final double factor;
    public record Memory(double stability, double difficulty) {
        public Memory {
            if (stability > 0) {
                stability = Math.min(36500, Math.max(.001, stability));
                difficulty = Math.max(1, Math.min(10, difficulty));
            }
        }
    }

    private Fsrs(double[] weights) {
        w = weights.clone();
        factor = Math.pow(.9, -1 / w[20]) - 1;
    }

    public static Fsrs parse(String text) {
        String[] tokens = (text.isEmpty() ? DEFAULTS : text).split("[,\\s]+");
        if (tokens.length != LOW.length) throw new IllegalArgumentException();
        double[] values = new double[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            double number = Double.parseDouble(tokens[i]);
            if (!(number >= LOW[i] && number <= HIGH[i])) throw new IllegalArgumentException();
            values[i] = number;
        }
        return new Fsrs(values);
    }

    public String parameters() {
        String list = Arrays.toString(w);
        return list.substring(1, list.length() - 1);
    }

    public Fsrs adjusted(int index, double scale) {
        double[] trial = w.clone();
        trial[index] = Math.max(LOW[index], Math.min(HIGH[index], w[index] * scale));
        return new Fsrs(trial);
    }

    public double recall(double days, double stability) {
        return Math.pow(1 + factor * Math.max(0, days) / stability, -w[20]);
    }

    public double interval(double stability, int retention) {
        return stability * (Math.pow(retention / 100.0, -1 / w[20]) - 1) / factor;
    }

    /** Approximate the missing state at a history cutoff from its last scheduled interval. */
    public Memory historical(double days, int retention) {
        double stability = Math.max(.001, Math.min(36500, days / interval(1, retention)));
        double growth = Math.exp(w[8]) * Math.pow(stability, -w[9]) * Math.expm1((1 - retention / 100.0) * w[10]);
        return new Memory(stability, 11 - 1.5 / growth);
    }

    private double initial(int rating) { return w[4] - Math.expm1(w[5] * (rating - 1)); }

    public Memory update(double stability, double difficulty, long days, Grade grade) {
        int rating = grade.ordinal() + 1;
        if (stability == 0) return new Memory(w[rating - 1], initial(rating));
        double changed = difficulty - w[6] * (rating - 3) * (10 - difficulty) / 9;
        double d = changed + w[7] * (initial(4) - changed);
        double s = days <= 0 ? sameDay(stability, rating)
                : later(stability, difficulty, 1 - recall(days, stability), grade);
        return new Memory(s, d);
    }

    private double sameDay(double s, int rating) {
        double growth = Math.exp(w[17] * (rating - 3 + w[18])) * Math.pow(s, -w[19]);
        return s * (rating == 1 ? growth : Math.max(1, growth));
    }

    private double later(double s, double d, double forgotten, Grade grade) {
        if (grade == Grade.AGAIN) {
            double lapse = w[11] * Math.pow(d, -w[12]) * (Math.pow(s + 1, w[13]) - 1)
                    * Math.exp(w[14] * forgotten);
            return Math.min(lapse, s / Math.exp(w[17] * w[18]));
        }
        double multiplier = grade == Grade.HARD ? w[15] : grade == Grade.EASY ? w[16] : 1;
        return s * (1 + Math.exp(w[8]) * (11 - d) * Math.pow(s, -w[9])
                * Math.expm1(w[10] * forgotten) * multiplier);
    }
}
