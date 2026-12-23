package io.github.raiven4ever.minnow.chess;

/** Piece placement can be incomplete until a destination asks for a validated board. */
public final class BoardDraft {
    private final Chess draft = new Chess();
    private int selected = -1;
    private char tool;
    private boolean bottom = true;

    public record View(String board, boolean white, boolean bottom, String rights, String fen, int selected, char tool) {}

    public View view() {
        return new View(draft.board, draft.white, bottom, draft.rights, draft.fen(), selected, tool);
    }

    public void load(Chess source) {
        draft.board = source.board;
        draft.white = source.white;
        draft.rights = source.rights;
        draft.ep = source.ep;
        draft.half = source.half;
        draft.full = source.full;
        select((char) 0);
    }

    public void flip() { bottom = !bottom; }
    public void select(char piece) { tool = piece; selected = -1; }
    public void turn() { draft.white = !draft.white; draft.ep = -1; }
    public void clear() {
        load(new Chess());
        draft.board = draft.board.replaceAll("[a-zA-Z]", ".");
        draft.rights = "";
    }

    public void toggle(char flag) {
        StringBuilder result = new StringBuilder();
        for (char right : "KQkq".toCharArray())
            if ((draft.rights.indexOf(right) >= 0) != (right == flag)) result.append(right);
        draft.rights = result.toString();
    }

    public void tap(int square) {
        char[] board = draft.board.toCharArray();
        if (tool != 0) board[square] = tool;
        else if (selected < 0) {
            if (board[square] != Chess.EMPTY) selected = square;
            return;
        } else {
            char piece = board[selected];
            board[selected] = Chess.EMPTY;
            board[square] = piece;
            selected = -1;
        }
        draft.ep = -1;
        draft.board = new String(board);
    }

    public String problem() {
        if (draft.board.indexOf('k') < 0) return "Add a black king to continue.";
        if (draft.board.indexOf('K') < 0) return "Add a white king to continue.";
        try { validate(); return ""; }
        catch (IllegalArgumentException invalid) { return invalid.getMessage(); }
    }

    public Chess validate() {
        for (char king : "Kk".toCharArray())
            if (draft.board.indexOf(king) < 0 || draft.board.indexOf(king) != draft.board.lastIndexOf(king))
                throw new IllegalArgumentException("Place exactly one king of each color.");
        if (draft.check(!draft.white)) throw new IllegalArgumentException("The side in check must move.");
        try {
            return Chess.parse(draft.fen());
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Check castling rooks, piece counts and pawns on the first or last rank.", invalid);
        }
    }
}
