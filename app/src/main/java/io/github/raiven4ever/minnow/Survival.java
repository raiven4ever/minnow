package io.github.raiven4ever.minnow;

record Survival(long id, Chess start, Chess board, long target, long streak, double window,
                String line, String attempted, Evaluation.Grade grade, double accuracy,
                Chess.Move recommendation, String outcome) {
    enum Phase { PLAYER, OPPONENT, REVIEW, COMPLETE }

    static long target(double window) {
        if (!Double.isFinite(window) || window < 10) throw new IllegalArgumentException("Invalid window");
        if (window == 10) return 1;
        double n = Math.ceil(Math.log(.5) / Math.log1p(-10 / window));
        if (!Double.isFinite(n) || n >= Long.MAX_VALUE) throw new IllegalArgumentException("Target too large");
        return Math.max(1, (long)n);
    }

    static Survival begin(long id, Chess start, double window, long target) {
        return new Survival(id, start, start, target, 0, window, "", null, null, 0, null, null);
    }

    Phase phase() {
        if (outcome != null) return Phase.COMPLETE;
        if (recommendation != null) return Phase.REVIEW;
        return board.white == start.white ? Phase.PLAYER : Phase.OPPONENT;
    }

    Survival submit(Chess.Move move, Evaluation evaluation) {
        if (phase() != Phase.PLAYER || !board.legal().contains(move))
            throw new IllegalStateException("Move unavailable");
        boolean ok = evaluation.grade().accepted();
        double updated = Math.max(10, window + 1 - (ok ? 0 : window / 10));
        Chess next = ok ? board.play(move) : board;
        long count = ok ? streak + 1 : streak;
        String result = ok ? next.outcome() : null;
        if (count >= target && result == null) result = "Target reached";
        return new Survival(id, start, next, target, count, updated, ok ? append(move) : line,
                board.san(move), evaluation.grade(), evaluation.accuracy(),
                ok ? null : evaluation.best(), result);
    }

    Survival reply(Chess.Move move) {
        if (phase() != Phase.OPPONENT || !board.legal().contains(move))
            throw new IllegalStateException("Unexpected Maia move");
        Chess next = board.play(move);
        return new Survival(id, start, next, target, streak, window, append(move),
                attempted, grade, accuracy, null, next.outcome());
    }

    Survival restart() {
        if (phase() != Phase.REVIEW) throw new IllegalStateException("Restart unavailable");
        return begin(id, start, window, target);
    }

    private String append(Chess.Move move) {
        return line.isEmpty() ? move.uci() : line + " " + move.uci();
    }
}
