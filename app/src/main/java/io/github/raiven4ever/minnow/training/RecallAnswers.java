package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Chess.Move;
import io.github.raiven4ever.minnow.engine.Evaluation.Score;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.CRC32;

public final class RecallAnswers {
    private static final int TOLERANCE_CP = 20;
    private static final String VERSION = "1";

    /** Scores use the root player's perspective for every legal move. */
    public record Search(int depth, Score score) {
        private boolean valid(int requiredDepth) {
            return depth == requiredDepth && score != null && (!score.mate() || score.value() != 0);
        }
    }

    private final String fen;
    private final Move top;
    private final Set<Move> accepted = new HashSet<>();

    private RecallAnswers(Chess position, Move top) {
        fen = position.fen();
        this.top = top;
    }

    public Move getTop() { return top; }
    public boolean accepts(Move move) { return accepted.contains(move); }

    /** Version, top UCI move first, sorted alternatives, checksum bound to the stored card FEN. */
    public String snapshot() {
        StringBuilder data = new StringBuilder(VERSION).append(':').append(top.uci());
        accepted.stream().filter(move -> !move.equals(top)).map(Move::uci).sorted()
                .forEachOrdered(uci -> data.append(',').append(uci));
        CRC32 checksum = new CRC32();
        checksum.update((fen + ":" + data).getBytes(StandardCharsets.UTF_8));
        return data.append(':').append(Long.toHexString(checksum.getValue())).toString();
    }

    /** Review reads only persisted answers. Missing or invalid data cannot be graded. */
    public static Optional<RecallAnswers> restore(Chess position, String snapshot) {
        if (snapshot == null || position.outcome() != null) return Optional.empty();
        String[] fields = snapshot.split(":", -1);
        if (fields.length != 3 || !VERSION.equals(fields[0])) return Optional.empty();
        Map<String, Move> legal = position.legal().stream().collect(Collectors.toMap(Move::uci, move -> move));
        String[] moves = fields[1].split(",", -1);
        RecallAnswers answers = new RecallAnswers(position, legal.get(moves[0]));
        for (String uci : moves) {
            Move move = legal.get(uci);
            if (move == null || !answers.accepted.add(move)) return Optional.empty();
        }
        return answers.snapshot().equals(snapshot) ? Optional.of(answers) : Optional.empty();
    }

    /** Card creation only. Persist the snapshot before making this card available to review. */
    public static Optional<RecallAnswers> freeze(Chess position, Move top, Map<Move, Search> searches) {
        if (position.outcome() != null || top == null) return Optional.empty();
        Search best = searches.get(top);
        if (best == null || best.depth <= 0 || !best.valid(best.depth))
            return Optional.empty();
        RecallAnswers answers = new RecallAnswers(position, top);
        if (!answers.collect(position.legal(), best, searches)) return Optional.empty();
        return Optional.of(answers);
    }

    private boolean collect(List<Move> moves, Search best, Map<Move, Search> searches) {
        if (moves.size() != searches.size()) return false;
        for (Move move : moves) {
            Search candidate = searches.get(move);
            if (candidate == null || !candidate.valid(best.depth)) return false;
            long loss = loss(best.score, candidate.score);
            if (loss < 0) return false;
            if (loss <= TOLERANCE_CP) accepted.add(move);
        }
        return true;
    }

    // Negative means the reported top move was beaten. Different mate distances never tie.
    private static long loss(Score best, Score other) {
        if (!best.mate() && !other.mate()) return (long) best.value() - other.value();
        int bestKind = best.mate() ? Integer.signum(best.value()) : 0;
        int otherKind = other.mate() ? Integer.signum(other.value()) : 0;
        int order = bestKind == otherKind ? Integer.compare(other.value(), best.value())
                : Integer.compare(bestKind, otherKind);
        return order == 0 ? 0 : order > 0 ? Long.MAX_VALUE : -1;
    }
}
