package io.github.raiven4ever.minnow;

// Both UCI searches start with the player to move, including when playing Black.
record Evaluation(Chess.Move best, Score optimal, Score played, Grade grade, double accuracy) {
    enum Grade {
        Best("star", 0xff236343), Excellent("check_circle", 0xff236343), Good("check", 0xff446251),
        Inaccuracy("warning", 0xff866000), Mistake("error", 0xffb3480a), Blunder("cancel", 0xffb12630);

        final String symbol;
        final int color;
        Grade(String symbol, int color) {
            this.symbol = symbol;
            this.color = color;
        }
        boolean accepted() { return this == Best || this == Excellent || this == Good; }
    }

    // scalachess 19e9ef9, eval.scala
    record Score(boolean mate, int value) {
        double percent() {
            int cp = mate ? (value > 0 ? 1000 : -1000) : Math.max(-1000, Math.min(1000, value));
            return 100 / (1 + Math.exp(-0.00368208 * cp));
        }
    }

    private static final int BLUNDER_LOSS = 15, MISTAKE_LOSS = 10, INACCURACY_LOSS = 5;

    static Grade ordinary(double loss) {
        if (loss >= BLUNDER_LOSS) return Grade.Blunder;
        if (loss >= MISTAKE_LOSS) return Grade.Mistake;
        if (loss >= INACCURACY_LOSS) return Grade.Inaccuracy;
        return loss <= 2 ? Grade.Excellent : Grade.Good;
    }

    // lila 9755ac6 Advice.scala and AccuracyPercent.scala
    static Evaluation judge(Chess.Move best, Score a, Chess.Move move, Score b) {
        double loss = Math.max(0, a.percent() - b.percent());
        double accuracy = loss == 0 ? 100 : Math.max(0, Math.min(100,
                103.1668100711649 * Math.exp(-0.04354415386753951 * loss) - 3.166924740191411 + 1));
        Grade grade = best.equals(move) ? Grade.Best : classify(a, b, loss);
        return new Evaluation(best, a, b, grade, accuracy);
    }

    private static Grade classify(Score a, Score b, double loss) {
        if (!a.mate) {
            if (!b.mate) return ordinary(loss);
            return b.value <= 0 ? mateError(-a.value) : Grade.Excellent;
        }
        if (a.value > 0 && (!b.mate || b.value <= 0))
            return mateError(b.mate ? 0 : b.value);
        return Grade.Excellent;
    }

    private static Grade mateError(int advantage) {
        return advantage > 999 ? Grade.Inaccuracy : advantage > 700 ? Grade.Mistake : Grade.Blunder;
    }
}
