package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.VariationTree.Node;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Openings;
import java.util.*;
import static io.github.raiven4ever.minnow.session.Args.dict;

/** Iterate alternative lines without recursion, even on a deep imported study. */
record VariationList(Node start, int depth) {
    private static final int SIDE = 1;

    static List<Object> book(Chess board) {
        List<Object> choices = new ArrayList<>();
        for (var move : board.legal()) {
            String name = Openings.at(board.play(move));
            if (!name.isEmpty()) choices.add(dict("name", name, "san", board.san(move), "uci", move.uci()));
        }
        return choices;
    }

    static List<Object> describe(Node root) {
        List<Object> output = new ArrayList<>();
        Deque<VariationList> pending = new ArrayDeque<>();
        pending.push(new VariationList(root, 0));
        while (!pending.isEmpty()) output.add(pending.pop().line(pending));
        return output;
    }

    private Object line(Deque<VariationList> pending) {
        List<Object> moves = new ArrayList<>();
        Node current = start;
        List<VariationList> branches = new ArrayList<>();
        while (current != null) {
            moves.add(dict("id", current.id, "text", current.label(), "comment", current.getComment()));
            if (start.isCollapsed() || current.getChildren().isEmpty()) break;
            alternatives(current, branches);
            current = current.getChildren().get(0);
        }
        Collections.reverse(branches);
        for (var child : branches) pending.push(child);
        return dict("moves", moves, "depth", depth, "collapsed", start.isCollapsed());
    }

    private void alternatives(Node parent, List<VariationList> branches) {
        var children = parent.getChildren();
        for (int i = SIDE; i < children.size(); i++) branches.add(branch(children.get(i)));
    }

    private VariationList branch(Node node) { return new VariationList(node, depth + 1); }
}
