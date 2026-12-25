package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.chess.PositionEditor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** Controller-owned cursor. Played moves create new positions, leaving source history intact. */
public final class AnalysisSession {
    private static final int VISIBLE_PLIES = 6;
    private Line line;
    private Optional<Line> beforeTurnChange = Optional.empty();

    public AnalysisSession(Chess position) {
        List<Chess> history = new ArrayList<>();
        for (Chess p = position; p != null; p = p.getPrevious()) history.add(p);
        Collections.reverse(history);
        line = new Line(history);
        last();
    }

    public AnalysisSession(Pgn game) {
        line = new Line(game.getPositions());
    }

    public static AnalysisSession fromBlunder(Survival review) {
        if (review.phase() != Survival.Phase.REVIEW) throw new IllegalStateException("No rejected move");
        Chess board = review.board();
        return new AnalysisSession(board.play(board.resolve(review.attempted())));
    }

    public Chess getPosition() { return line.path.get(line.cursor); }
    public int getIndex() { return line.cursor; }
    public int getLastIndex() { return line.path.size() - 1; }
    public void first() { line.cursor = 0; }
    public void previous() { if (getIndex() > 0) line.cursor--; }
    public void next() { if (getIndex() < getLastIndex()) line.cursor++; }
    public void last() { line.cursor = getLastIndex(); }

    public void play(Chess.Move move) {
        Chess current = getPosition();
        if (!current.legal().contains(move)) throw new IllegalArgumentException("Illegal analysis move");
        line.advance(move, current);
    }

    public void switchTurn() {
        Chess root = PositionEditor.switchTurn(getPosition());
        if (!beforeTurnChange.isPresent()) beforeTurnChange = Optional.of(line);
        line = new Line(Collections.singletonList(root));
    }

    public void restore() {
        if (beforeTurnChange.isPresent()) {
            line = beforeTurnChange.get();
            beforeTurnChange = Optional.empty();
        } else if (line.split >= 0) {
            line.path = line.source;
            line.cursor = Math.min(line.split + 1, getLastIndex());
            line.split = -1;
        }
    }

    public String getReturnLabel() {
        if (!beforeTurnChange.isPresent() && line.split < 0) return "";
        if (line.split < 0 || line.split + 1 >= line.source.size()) return "Restore original line";
        return "Return to " + line.source.get(line.split).san(line.source.get(line.split + 1).getLastMove());
    }

    public String notation() {
        StringBuilder text = new StringBuilder();
        for (int i = Math.max(0, getIndex() - VISIBLE_PLIES); i < getIndex(); i++) {
            Chess before = line.path.get(i);
            if (text.length() > 0) text.append(' ');
            if (before.isWhiteToMove()) text.append(before.getFullmoveNumber()).append(". ");
            else if (text.length() == 0) text.append(before.getFullmoveNumber()).append("... ");
            text.append(before.san(line.path.get(i + 1).getLastMove()));
        }
        return text.toString();
    }

    private static final class Line {
        private final List<Chess> source;
        private List<Chess> path;
        private int cursor;
        private int split = -1;

        Line(List<Chess> source) {
            this.source = source;
            path = source;
        }

        void advance(Chess.Move move, Chess current) {
            int following = cursor + 1;
            if (following < path.size() && move.equals(path.get(following).getLastMove())) {
                cursor++;
                return;
            }
            if (split < 0 || cursor <= split) {
                if (following < source.size() && move.equals(source.get(following).getLastMove())) {
                    path = source;
                    split = -1;
                    cursor++;
                    return;
                }
                if (split < 0) path = new ArrayList<>(source.subList(0, following));
                split = cursor;
            }
            path.subList(following, path.size()).clear();
            path.add(current.play(move));
            cursor++;
        }
    }
}
