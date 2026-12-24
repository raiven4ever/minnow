package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.engine.Evaluation;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

public final class Exercises {
    private Exercises() {}

    public static final Set<Grade> DEFAULT_GRADES =
            Collections.unmodifiableSet(EnumSet.of(Grade.Mistake, Grade.Blunder));

    public interface Analyzer { Evaluation evaluate(Chess root, Chess.Move move) throws IOException; }
    public interface Progress { void update(int count, int total) throws IOException; }

    // Keys are plies in the original game, so a stored exercise retains its move history.
    public static SortedMap<Integer, Evaluation> analyze(Pgn game, boolean userWhite, Analyzer analyzer,
                                                       Progress progress) throws IOException {
        List<Chess> positions = game.getPositions();
        SortedMap<Integer, Evaluation> exercises = new TreeMap<>();
        int first = positions.get(0).isWhiteToMove() == userWhite ? 0 : 1;
        int total = (positions.size() - first) / 2;
        for (int i = first; i < positions.size() - 1; i += 2) {
            progress.update(i / 2, total);
            exercises.put(i, analyzer.evaluate(positions.get(i), positions.get(i + 1).getLastMove()));
        }
        progress.update(total, total);
        return exercises;
    }
}
