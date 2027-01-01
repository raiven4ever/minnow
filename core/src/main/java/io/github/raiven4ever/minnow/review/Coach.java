package io.github.raiven4ever.minnow.review;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.engine.Evaluation.Score;
import java.util.*;

/** Read-only coaching. No grade in this class is a training decision. */
public final class Coach {
    public enum Label {
        Brilliant("!!"), Great("!"), Tricky("!?"), Best(""), Excellent(""), Good(""), Book(""), Forced(""),
        Inaccuracy("?!"), Mistake("?"), Miss(""), Blunder("??");
        public final String glyph;
        Label(String glyph) { this.glyph = glyph; }
        public boolean error() { return this == Inaccuracy || this == Mistake || this == Miss || this == Blunder; }
    }

    /** Scores have the mover's perspective. Both lines start at the same pre-move position. */
    public record Line(Score score, List<Chess.Move> moves) {
        public Line {
            moves = List.copyOf(moves);
            if (moves.isEmpty()) throw new IllegalArgumentException("Empty engine line");
        }
        public Chess.Move first() { return moves.get(0); }

        public String notation(Chess board, int count) {
            StringJoiner result = new StringJoiner(" ");
            for (int i = 0; i < Math.min(count, moves.size()); i++) {
                var move = moves.get(i);
                result.add(board.san(move));
                board = board.play(move);
            }
            return result.toString();
        }

        public static Line verified(Chess root, Score score, String pv) {
            List<Chess.Move> moves = new ArrayList<>();
            Chess board = root;
            for (String token : pv.trim().split("\\s+")) {
                Chess.Move move = board.resolve(token);
                moves.add(move);
                board = board.play(move);
            }
            return new Line(score, moves);
        }
    }

    public record Report(Label label, String text, double loss, double accuracy, Line best, Line played,
                         MoveFacts facts, boolean critical, double expected, double actual) {}

    private Coach() {}

    public static double expected(Score score, int rating) {
        if (score.mate()) return score.value() > 0 ? 1 : 0;
        double slope = 0.00368208 * Math.max(.65, Math.min(1.4, 1 + (rating - 1500) / 3000.0));
        return 1 / (1 + Math.exp(-slope * score.value()));
    }

    private static final double EXCELLENT = .02, GOOD = .05, INACCURACY = .10, MISTAKE = .20;

    public static Label ordinary(double loss) {
        if (loss <= 0) return Label.Best;
        if (loss <= EXCELLENT) return Label.Excellent;
        if (loss <= GOOD) return Label.Good;
        if (loss <= INACCURACY) return Label.Inaccuracy;
        if (loss <= MISTAKE) return Label.Mistake;
        return Label.Blunder;
    }

    public static Report evaluate(Chess root, Line best, Line played, Line runner, int elo, Report prior) {
        int rating = elo > 0 ? elo : 1500;
        boolean top = best.first().equals(played.first());
        double optimal = expected(best.score(), rating);
        double actual = top ? optimal : expected(played.score(), rating);
        double loss = Math.max(0, optimal - actual);
        var facts = MoveFacts.inspect(root, played.first());
        var alternative = top ? facts : MoveFacts.inspect(root, best.first());
        var decision = new Decision(facts, alternative, top, rating, optimal, actual, loss, prior);
        Label label = decision.classify(root, runner);
        double accuracy = Math.max(0, Math.min(100, 103.1668100711649 * Math.exp(-4.354415386753951 * loss) - 3.1668100711649));
        String text = new Explanation(root, best, played, facts, alternative).describe(label, runner, loss);
        return new Report(label, text, loss, accuracy, best, played, facts, label.error() || label == Label.Great
                || label == Label.Brilliant || label == Label.Tricky || facts.mate(), optimal, actual);
    }

    private record Decision(MoveFacts move, MoveFacts best, boolean top, int rating, double optimal,
                            double actual, double loss, Report prior) {
        private static final int FORCED_MOVES = 1;
        private static final double WINNING = .70, LOST_CHANCE = .60, CLEAR_WIN = .90, VIABLE = .45;
        private static final double CONTESTED = .75, HOLD = .40;

        Label classify(Chess root, Line runner) {
            if (root.legal().size() == FORCED_MOVES) return Label.Forced;
            if (book()) return Label.Book;
            if (runner != null) {
                double second = expected(runner.score(), rating);
                if (brilliant(second)) return Label.Brilliant;
                if (great(second)) return Label.Great;
            }
            if (miss()) return Label.Miss;
            Label base = ordinary(loss);
            return tricky(base) ? Label.Tricky : base;
        }

        private boolean book() {
            return !move.opening().isEmpty() && loss <= GOOD && !move.mate();
        }

        private boolean brilliant(double second) {
            int sacrifice = rating < 1200 ? 1 : 2;
            return loss <= EXCELLENT && move.offered() >= sacrifice && actual >= VIABLE && second < CLEAR_WIN
                    && !move.recapture() && !move.mate();
        }

        private boolean great(double second) {
            double gap = rating < 1200 ? .10 : .15;
            return top && optimal - second >= gap && optimal >= HOLD && second < CONTESTED;
        }

        private boolean miss() {
            return prior != null && prior.loss() >= INACCURACY && optimal >= WINNING
                    && actual < LOST_CHANCE && loss >= INACCURACY;
        }

        private boolean tricky(Label base) {
            int sacrifice = rating < 1400 ? 1 : 2;
            boolean trap = move.offered() >= sacrifice && best.offered() == 0;
            boolean tactic = Set.of("Fork", "Pin", "Skewer", "Discovered check").contains(move.tactic());
            return (base == Label.Good || base == Label.Inaccuracy) && !move.retreat() && !move.recapture()
                    && (trap || tactic && !move.tactic().equals(best.tactic()));
        }
    }

    public static String score(Score score, boolean white) {
        int value = white ? score.value() : -score.value();
        if (score.mate()) return (value > 0 ? "White" : "Black") + " mates in " + Math.abs(value);
        return String.format(Locale.ROOT, "%+.2f", value / 100.0);
    }
}
