package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.chess.VariationTree.Node;
import java.util.*;

/** A selected branch has its own continuation. Backtracking never truncates its siblings. */
public final class AnalysisSession {
    public final Variations variations = new Variations();

    public final class Variations {
        private Variations() {}

        public void jump(int id) {
            Node target = getTree().find(id);
            if (target != null && target.ply < getPath().size() && target.equals(getPath().get(target.ply))) line.cursor = target.ply;
            else line.select(target);
        }

        public void branch(boolean forward) {
            do {
                if (forward) next(); else previous();
            } while (getIndex() > 0 && getIndex() < getLastIndex() && getCurrent().getChildren().size() == 1);
        }

        public void main() { line.select(getTree().root); }
        public void promote(boolean main) { getTree().promote(getCurrent(), main); }
        public void delete() {
            Node selected = getCurrent();
            if (selected.parent == null) return;
            getTree().delete(selected);
            line.select(selected.parent);
        }

    }

    private Timeline line;
    private Optional<Timeline> beforeTurnChange = Optional.empty();

    private static final class Timeline {
        final VariationTree tree;
        List<Node> path;
        int cursor;

        Timeline(VariationTree tree) {
            this.tree = tree;
            path = tree.line(tree.root);
        }

        void select(Node node) {
            if (node == null) throw new IllegalStateException("This variation was deleted.");
            path = tree.line(node);
            cursor = node.ply;
            for (Node p = node; p != null; p = p.parent) p.setCollapsed(false);
        }

        int split() {
            List<Chess> source = tree.getOriginal();
            for (int i = 1; i < path.size(); i++)
                if (i >= source.size() || !path.get(i).board.equals(source.get(i))) return i;
            return path.size() < source.size() ? path.size() : -1;
        }
    }

    public AnalysisSession(Chess position) {
        List<Chess> history = new ArrayList<>();
        for (Chess p = position; p != null; p = p.getPrevious()) history.add(p);
        Collections.reverse(history);
        line = new Timeline(new VariationTree(history));
        last();
    }

    public AnalysisSession(Pgn game) { line = new Timeline(new VariationTree(game)); }

    public static AnalysisSession fromBlunder(Survival review) {
        if (review.phase() != Survival.Phase.REVIEW) throw new IllegalStateException("No rejected move");
        Chess board = review.board();
        return new AnalysisSession(board.play(board.resolve(review.attempted())));
    }

    public VariationTree getTree() { return line.tree; }
    public List<Node> getPath() { return Collections.unmodifiableList(line.path); }
    public Node getCurrent() { return line.path.get(line.cursor); }
    public Chess getPosition() { return getCurrent().board; }
    public int getIndex() { return line.cursor; }
    public int getLastIndex() { return line.path.size() - 1; }
    public void first() { line.cursor = 0; }
    public void previous() { if (getIndex() > 0) line.cursor--; }
    public void next() { if (getIndex() < getLastIndex()) line.cursor++; }
    public void last() { line.cursor = getLastIndex(); }
    public void play(Chess.Move move) {
        Node node = getTree().add(getCurrent(), move);
        variations.jump(node.id);
    }

    public void switchTurn() {
        Chess root = PositionEditor.switchTurn(getPosition());
        if (beforeTurnChange.isEmpty()) beforeTurnChange = Optional.of(line);
        line = new Timeline(new VariationTree(List.of(root)));
    }

    public void restore() {
        if (beforeTurnChange.isPresent()) {
            line = beforeTurnChange.get();
            beforeTurnChange = Optional.empty();
        } else {
            int split = line.split();
            if (split < 0) return;
            line.path = getTree().restoreRecorded();
            line.cursor = Math.min(split, getLastIndex());
        }
    }

    public String getReturnLabel() {
        if (beforeTurnChange.isPresent()) return "Restore original line";
        int split = line.split();
        if (split < 0) return "";
        List<Chess> source = getTree().getOriginal();
        if (split >= source.size()) return "Restore original line";
        return "Return to " + source.get(split - 1).san(source.get(split).getLastMove());
    }

    public String notation() { return RecentMoves.describe(getPosition()); }
}
