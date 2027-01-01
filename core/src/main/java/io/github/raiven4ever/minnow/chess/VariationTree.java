package io.github.raiven4ever.minnow.chess;

import java.util.*;

/** Stable node identities distinguish repetitions and transpositions. Order encodes main lines. */
public final class VariationTree {
    public static final class Node {
        public final int id, ply;
        public final Node parent;
        public final Chess board;
        public final Drawings drawings = new Drawings();
        public final String san;
        private final List<Node> children = new ArrayList<>();
        private final Set<Integer> glyphs = new LinkedHashSet<>();
        private String comment = "";
        private boolean collapsed;

        private Node(int id, Node parent, Chess board) {
            this.id = id;
            this.parent = parent;
            this.board = board;
            ply = parent == null ? 0 : parent.ply + 1;
            san = parent == null ? "" : parent.board.san(board.getLastMove());
        }

        public String label() {
            if (parent == null) return "Start";
            return parent.board.getFullmoveNumber() + (parent.board.isWhiteToMove() ? ". " : "... ") + san;
        }

        public List<Node> getChildren() { return Collections.unmodifiableList(children); }
        public Set<Integer> getGlyphs() { return Collections.unmodifiableSet(glyphs); }
        public String getComment() { return comment; }
        public boolean isCollapsed() { return collapsed; }
        public void setCollapsed(boolean value) { collapsed = value; }
        public void setComment(String value) { comment = value.replace('}', ')').replace('{', '(').trim(); }
        public void glyph(int code) {
            if (code == 0) glyphs.clear();
            else if (code > 0 && code < 256) glyphs.add(code);
        }
        public Node child(Chess.Move move) {
            for (var child : children) if (child.board.getLastMove().equals(move)) return child;
            return null;
        }
    }

    private final Map<Integer,Node> index = new java.util.concurrent.ConcurrentHashMap<>();
    private int serial;
    public final Node root;
    private final List<Chess> original;
    final Map<String,String> tags;
    private String warning = "";

    public VariationTree(List<Chess> history) {
        original = List.copyOf(history);
        tags = new LinkedHashMap<>();
        root = create(null, original.get(0));
        restoreRecorded();
    }

    public VariationTree(Pgn game) {
        this(game.getPositions());
        tags.putAll(game.tags);
        tags.put("Result", game.result);
        warning = VariationPgn.read(this, game);
    }

    public String getWarning() { return warning; }
    public String header(String key) { return tags.getOrDefault(key, ""); }
    public String export(Node through, boolean branches) { return VariationPgn.write(this, through, branches); }
    public List<Chess> getOriginal() { return original; }
    public Node find(int id) { return index.get(id); }

    private Node create(Node parent, Chess board) {
        serial++;
        Node node = new Node(serial, parent, board);
        if (parent != null) parent.children.add(node);
        index.put(node.id, node);
        return node;
    }

    public List<Node> restoreRecorded() {
        List<Node> result = new ArrayList<>();
        Node last = root;
        result.add(last);
        for (int i = 1; i < original.size(); i++) {
            Chess board = original.get(i);
            Node existing = last.child(board.getLastMove());
            last = existing == null ? create(last, board) : existing;
            result.add(last);
        }
        return result;
    }

    public Node add(Node parent, Chess.Move move) {
        if (parent == null || !parent.equals(find(parent.id)) || !parent.board.legal().contains(move))
            throw new IllegalArgumentException("Illegal analysis move");
        Node existing = parent.child(move);
        return existing == null ? create(parent, parent.board.play(move)) : existing;
    }

    public void promote(Node node, boolean main) {
        for (Node n = node; n.parent != null; n = n.parent) {
            List<Node> siblings = n.parent.children;
            int at = siblings.indexOf(n);
            if (at > 0) {
                siblings.remove(at);
                siblings.add(main ? 0 : at - 1, n);
                if (!main) return;
            }
        }
    }

    public void delete(Node node) {
        if (node.parent == null) return;
        node.parent.children.remove(node);
        var pending = new ArrayDeque<Node>();
        pending.push(node);
        while (!pending.isEmpty()) {
            Node next = pending.pop();
            index.remove(next.id);
            pending.addAll(next.children);
        }
    }

    public List<Node> line(Node through) {
        List<Node> path = new ArrayList<>();
        for (Node n = through; n != null; n = n.parent) path.add(n);
        Collections.reverse(path);
        Node last = through;
        while (!last.children.isEmpty()) {
            last = last.children.get(0);
            path.add(last);
        }
        return path;
    }
}
