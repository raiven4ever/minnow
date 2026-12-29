package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.chess.GamePhase;
import java.util.concurrent.ThreadLocalRandom;
import java.math.BigInteger;

public record Survival(long id, Chess start, Chess board, long target, long streak, double window,
                String line, String attempted, Evaluation.Grade grade, double accuracy,
                Chess.Move recommendation, String outcome, Practice practice) {
    public enum Color {
        WHITE, RANDOM, BLACK;

        public boolean choose() {
            return this == RANDOM ? ThreadLocalRandom.current().nextBoolean() : this == WHITE;
        }
    }

    /** The actual player is assigned once, even when the preference is Random. */
    public record Practice(boolean white, Color preference, GamePhase objective, BigInteger custom) {
        public Practice(boolean white, Color preference, GamePhase objective, int custom) {
            this(white, preference, objective, BigInteger.valueOf(custom));
        }

        public Practice {
            if (custom.signum() < 0 || objective != null && custom.signum() != 0) throw new IllegalArgumentException("Invalid streak");
        }

        public static Practice standard(boolean white) {
            return new Practice(white, white ? Color.WHITE : Color.BLACK, null, 0);
        }

        public boolean independent() { return objective != null || custom.signum() > 0; }
    }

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

    public static int parseTarget(String text) {
        if (text == null || !text.matches("[0-9]{1,10}")) return 0;
        long size = Long.parseLong(text);
        return size >= 1 && size <= Integer.MAX_VALUE ? (int) size : 0;
    }

    public static Survival begin(long id, Chess start, double window, long target) {
        return begin(id, start, window, target, Practice.standard(start.isWhiteToMove()));
    }

    public static Survival begin(long id, Chess start, double window, long target, Practice practice) {
        return new Survival(id, start, start, target, 0, window, "", null, null, 0, null, null, practice);
    }

    public BigInteger required() {
        return practice.custom().signum() > 0 ? practice.custom() : BigInteger.valueOf(target);
    }

    public Phase phase() {
        if (outcome != null) return Phase.COMPLETE;
        if (recommendation != null) return Phase.REVIEW;
        return board.isWhiteToMove() == practice.white() ? Phase.PLAYER : Phase.OPPONENT;
    }

    public Survival submit(Chess.Move move, Evaluation evaluation) {
        return submit(move, evaluation, false);
    }

    public Survival submit(Chess.Move move, Evaluation evaluation, boolean frozen) {
        requireMove(move, Phase.PLAYER);
        boolean ok = evaluation.grade().accepted();
        double updated = frozen || practice.independent() ? window : Math.max(MIN_WINDOW, window + 1 - (ok ? 0 : window / 10));
        Chess next = ok ? board.play(move) : board;
        long count = ok ? streak + 1 : streak;
        String result = ok ? completion(next, count) : null;
        return new Survival(id, start, next, target, count, updated, ok ? append(move) : line,
                board.san(move), evaluation.grade(), evaluation.accuracy(),
                ok ? null : evaluation.best(), result, practice);
    }

    private String completion(Chess next, long count) {
        String result = next.outcome();
        if (result != null) return result;
        if (practice.objective() == null) return required().compareTo(BigInteger.valueOf(count)) <= 0 ? "Target reached" : null;
        if (GamePhase.classify(next).ordinal() <= practice.objective().ordinal()) return null;
        return practice.objective() == GamePhase.OPENING ? "Middlegame reached" : "Endgame reached";
    }

    public boolean succeeded() {
        if (outcome == null) return false;
        return !outcome.startsWith(practice.white() ? "Black wins" : "White wins");
    }

    private void requireMove(Chess.Move move, Phase expected) {
        if (phase() != expected || !board.legal().contains(move))
            throw new IllegalStateException(expected == Phase.PLAYER ? "Move unavailable" : "Unexpected opponent move");
    }

    public Survival reply(Chess.Move move) {
        requireMove(move, Phase.OPPONENT);
        Chess next = board.play(move);
        return new Survival(id, start, next, target, streak, window, append(move),
                attempted, grade, accuracy, null,
                practice.objective() == null ? next.outcome() : completion(next, streak), practice);
    }

    public Survival restart() {
        if (phase() != Phase.REVIEW) throw new IllegalStateException("Restart unavailable");
        return begin(id, start, window, target, practice);
    }

    private String append(Chess.Move move) {
        return line.isEmpty() ? move.uci() : line + " " + move.uci();
    }
}
