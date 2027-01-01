package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.chess.VariationTree.Node;
import io.github.raiven4ever.minnow.engine.*;
import io.github.raiven4ever.minnow.review.Coach;
import io.github.raiven4ever.minnow.review.Coach.Line;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Worker-owned evidence for one study and engine profile. Position identities retain repetition history. */
final class StudyReview {
    record Position(int depth, List<Line> lines) {
        Line best() { return lines.get(0); }
    }

    private final Engines engines;
    private final Map<Chess,Position> positions = new ConcurrentHashMap<>();
    private final Map<Chess,Coach.Report> reports = new ConcurrentHashMap<>();
    private final Map<Chess,Integer> estimates = new ConcurrentHashMap<>();
    final SearchLimit limit;
    final int count;
    private final int white, black;

    StudyReview(Engines engines, AnalysisSession session, SearchLimit limit, int count) {
        this.engines = engines;
        this.limit = limit;
        this.count = count;
        white = rating(session.getTree().header("WhiteElo"));
        black = rating(session.getTree().header("BlackElo"));
    }

    private static int rating(String text) {
        return text.matches("[1-9][0-9]{2,3}") ? Integer.parseInt(text) : 1500;
    }

    void clear() {
        positions.clear();
        reports.clear();
        estimates.clear();
    }

    Position get(Chess board) { return positions.get(board); }
    Coach.Report report(Chess board) { return reports.get(board); }

    Position search(Chess board, Stockfish.Control token) throws IOException {
        var previous = get(board);
        if (previous != null) return previous;
        PrincipalLines result = engines.variations(board, count, token);
        List<Line> ranked = new ArrayList<>();
        for (var entry : result.lines()) {
            try {
                ranked.add(Line.verified(board, entry.score(), entry.pv()));
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Engine line contains an illegal move.", invalid);
            }
        }
        Position position = new Position(result.depth(), List.copyOf(ranked));
        positions.put(board, position);
        return position;
    }

    private static Line response(Chess board, Position after) {
        List<Chess.Move> moves = new ArrayList<>();
        moves.add(board.getLastMove());
        if (after == null) {
            if (board.outcome() == null) return null;
            boolean mate = board.legal().isEmpty() && board.check(board.isWhiteToMove());
            return new Line(new Evaluation.Score(mate, mate ? 1 : 0), moves);
        }
        var reply = after.best();
        moves.addAll(reply.moves());
        var score = reply.score();
        int value = -score.value();
        if (score.mate() && value > 0) value++;
        return new Line(new Evaluation.Score(score.mate(), value), moves);
    }

    private Line played(Position before, Chess board) {
        for (Line line : before.lines())
            if (line.first().equals(board.getLastMove())) return line;
        return response(board, get(board));
    }

    Coach.Report classify(Node node) {
        if (node.parent == null) return null;
        Chess root = node.parent.board;
        Position before = get(root);
        if (before == null) return null;
        Coach.Report previous = report(root);
        int context = previous == null ? 0 : 1;
        if (estimates.getOrDefault(node.board, -1) == context) return report(node.board);
        Line played = played(before, node.board);
        if (played == null) return null;
        var runner = before.lines().size() > 1 ? before.lines().get(1) : null;
        var report = Coach.evaluate(root, before.best(), played, runner, root.isWhiteToMove() ? white : black, previous);
        reports.put(node.board, report);
        estimates.put(node.board, context);
        return report;
    }
}
