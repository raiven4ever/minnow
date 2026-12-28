package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Evaluation;

public record Survival(long id, Chess start, Chess board, long target, long streak, double window,
                String line, String attempted, Evaluation.Grade grade, double accuracy,
                Chess.Move recommendation, String outcome) {
    public enum Phase { PLAYER, OPPONENT, REVIEW, COMPLETE }

    private static final int MIN_WINDOW = 10;

    public static long target(double window) {
        if (!Double.isFinite(window) || window < MIN_WINDOW) throw new IllegalArgumentException("Invalid window");
        if (window == MIN_WINDOW) return 1;
        double n = Math.ceil(Math.log(.5) / Math.log1p(-10 / window));
        if (!Double.isFinite(n) || n >= Long.MAX_VALUE) throw new IllegalArgumentException("Target too large");
        return Math.max(1, (long)n);
    }

    public static Chess replay(Chess start, String line) {
        Chess current = start;
        if (!line.isEmpty()) for (String move : line.split(" ")) current = current.play(current.resolve(move));
        return current;
    }

    public static int parseSize(String text) {
        if (text == null || !text.matches("[0-9]{1,10}")) return 0;
        long size = Long.parseLong(text);
        return size >= MIN_WINDOW && size <= Integer.MAX_VALUE ? (int) size : 0;
    }

    public static Survival begin(long id, Chess start, double window, long target) {
        return new Survival(id, start, start, target, 0, window, "", null, null, 0, null, null);
    }

    public Phase phase() {
        if (outcome != null) return Phase.COMPLETE;
        if (recommendation != null) return Phase.REVIEW;
        return board.isWhiteToMove() == start.isWhiteToMove() ? Phase.PLAYER : Phase.OPPONENT;
    }

    public Survival submit(Chess.Move move, Evaluation evaluation) {
        return submit(move, evaluation, false);
    }

    public Survival submit(Chess.Move move, Evaluation evaluation, boolean frozen) {
        requireMove(move, Phase.PLAYER);
        boolean ok = evaluation.grade().accepted();
        double updated = frozen ? window : Math.max(MIN_WINDOW, window + 1 - (ok ? 0 : window / 10));
        Chess next = ok ? board.play(move) : board;
        long count = ok ? streak + 1 : streak;
        String result = ok ? completion(next, count) : null;
        return new Survival(id, start, next, target, count, updated, ok ? append(move) : line,
                board.san(move), evaluation.grade(), evaluation.accuracy(),
                ok ? null : evaluation.best(), result);
    }

    private String completion(Chess next, long count) {
        String result = next.outcome();
        return count >= target && result == null ? "Target reached" : result;
    }

    private void requireMove(Chess.Move move, Phase expected) {
        if (phase() != expected || !board.legal().contains(move))
            throw new IllegalStateException(expected == Phase.PLAYER ? "Move unavailable" : "Unexpected opponent move");
    }

    public Survival reply(Chess.Move move) {
        requireMove(move, Phase.OPPONENT);
        Chess next = board.play(move);
        return new Survival(id, start, next, target, streak, window, append(move),
                attempted, grade, accuracy, null, next.outcome());
    }

    public Survival restart() {
        if (phase() != Phase.REVIEW) throw new IllegalStateException("Restart unavailable");
        return begin(id, start, window, target);
    }

    private String append(Chess.Move move) {
        return line.isEmpty() ? move.uci() : line + " " + move.uci();
    }
}
