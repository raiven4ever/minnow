package io.github.raiven4ever.minnow.chess;

import io.github.raiven4ever.minnow.chess.VariationTree.Node;
import java.util.*;
import java.util.regex.Pattern;

final class VariationPgn {
    private static final List<String> SYMBOLS = List.of("", "!", "?", "!!", "??", "!?", "?!");
    private static final Pattern IGNORE = Pattern.compile("\\d+\\.+|\\.{3}|e\\.p\\.|1-0|0-1|1/2-1/2|\\*");
    private VariationPgn() {}

    static String read(VariationTree tree, Pgn game) {
        var text = game.raw.replace("\ufeff", "").trim();
        var tokens = Pgn.TOKEN.matcher(text).region(game.movesOffset, text.length());
        Parser parser = new Parser(tree);
        while (tokens.find()) parser.token(tokens.group());
        return parser.damaged ? "An invalid variation was skipped. The original PGN is unchanged." : "";
    }

    private static final class Parser {
        private static final int MAX_NAG_LENGTH = 4;
        private final Deque<Node> resume = new ArrayDeque<>();
        private final VariationTree tree;
        private Node node;
        private int skip;
        private boolean damaged;

        Parser(VariationTree tree) {
            this.tree = tree;
            node = tree.root;
        }

        void token(String t) {
            if (Character.isWhitespace(t.charAt(0))) return;
            if (skip > 0) {
                if (t.equals("(")) skip++;
                if (t.equals(")")) skip--;
                if (skip == 0) node = resume.pop();
                return;
            }
            if (t.equals("(")) {
                resume.push(node);
                if (node.parent != null) node = node.parent;
                else damage();
            } else if (t.equals(")")) node = resume.pop();
            else annotation(t);
        }

        private void damage() { skip = 1; damaged = true; }

        private void annotation(String t) {
            if (t.startsWith("{") || t.startsWith(";")) {
                String body = t.substring(1, t.length() - (t.startsWith("{") ? 1 : 0));
                node.setComment(node.getComment() + " " + node.drawings.read(body));
            } else if (t.startsWith("$")) {
                if (t.length() <= MAX_NAG_LENGTH) node.glyph(Integer.parseInt(t.substring(1)));
            } else if (!IGNORE.matcher(t).matches()) parseMove(t);
        }

        private void parseMove(String t) {
            try {
                if (!t.matches("[?!]+")) node = tree.add(node, node.board.resolve(t));
                int code = SYMBOLS.indexOf(t.replaceFirst("^[^?!]*", ""));
                if (code > 0) node.glyph(code);
            } catch (IllegalArgumentException invalid) {
                if (resume.isEmpty()) throw invalid;
                damage();
            }
        }
    }

    private record Step(Node node, boolean branch, boolean close) {}

    static String write(VariationTree tree, Node through, boolean branches) {
        List<Node> path = tree.line(through);
        var preferred = new java.util.concurrent.ConcurrentHashMap<Node,Node>();
        for (Node node : path) if (node.parent != null) preferred.put(node.parent, node);
        Map<String,String> tags = headers(tree, path);
        return moves(tree, path, tags, preferred, branches);
    }

    private static Map<String,String> headers(VariationTree tree, List<Node> path) {
        Map<String,String> tags = new java.util.concurrent.ConcurrentSkipListMap<>(tree.tags);
        tags.putIfAbsent("White", "White");
        tags.putIfAbsent("Black", "Black");
        Chess root = tree.root.board;
        if (!root.fen().equals(new Chess().fen())) {
            tags.put("SetUp", "1");
            tags.put("FEN", root.fen());
        }
        if (!path.get(path.size() - 1).board.equals(tree.getOriginal().get(tree.getOriginal().size() - 1)))
            tags.put("Result", "*");
        return tags;
    }

    private static String moves(VariationTree tree, List<Node> path, Map<String,String> tags,
                                Map<Node,Node> preferred, boolean branches) {
        StringBuilder pgn = new StringBuilder();
        tags.forEach((key,value) -> pgn.append('[').append(key).append(" \"")
                .append(value.replace("\\", "\\\\").replace("\"", "\\\"")).append("\"]\n"));
        pgn.append('\n');
        notes(pgn, tree.root);
        var stack = new ArrayDeque<Step>();
        if (!tree.root.getChildren().isEmpty()) stack.push(new Step(path.get(1), false, false));
        while (!stack.isEmpty()) {
            Step step = stack.pop();
            if (step.close()) {
                pgn.append(") ");
                continue;
            }
            append(pgn, stack, step, preferred, branches);
        }
        return pgn.append(tags.getOrDefault("Result", "*")).toString();
    }

    private static void append(StringBuilder pgn, Deque<Step> stack, Step step,
                               Map<Node,Node> preferred, boolean branches) {
        Node n = step.node();
        if (step.branch()) {
            pgn.append('(');
            stack.push(new Step(n, false, true));
        }
        pgn.append(n.label()).append(' ');
        notes(pgn, n);
        if (!n.getChildren().isEmpty())
            stack.push(new Step(preferred.getOrDefault(n, n.getChildren().get(0)), false, false));
        if (!branches || step.branch()) return;
        List<Node> siblings = n.parent.getChildren();
        for (int i = siblings.size() - 1; i >= 0; i--)
            if (!siblings.get(i).equals(n)) stack.push(new Step(siblings.get(i), true, false));
    }

    private static void notes(StringBuilder text, Node node) {
        for (int glyph : node.getGlyphs()) text.append('$').append(glyph).append(' ');
        String comment = node.drawings.write(node.getComment());
        if (!comment.isEmpty()) text.append('{').append(comment).append("} ");
    }
}
