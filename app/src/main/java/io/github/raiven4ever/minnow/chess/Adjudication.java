package io.github.raiven4ever.minnow.chess;

final class Adjudication {
    private static final int DRAW_PLIES = 100, REPETITIONS = 3;

    private Adjudication() {}

    private static int effectiveEp(Chess position) {
        if (position.ep >= 0) for (Chess.Move m : position.legal())
            if (m.to() == position.ep && Character.toUpperCase(position.board.charAt(m.from())) == 'P') return position.ep;
        return -1;
    }

    static String outcome(Chess c) {
        if (c.legal().isEmpty()) return !c.check(c.white) ? "Draw by stalemate"
                : (c.white ? "Black" : "White") + " wins by checkmate";
        if (c.half >= DRAW_PLIES) return "Draw by fifty-move rule";
        if (repeated(c)) return "Draw by repetition";
        return insufficient(c.board) ? "Draw by insufficient material" : null;
    }

    private static boolean repeated(Chess c) {
        int repeats = 1;
        for (Chess p = c.previous; p != null; p = p.previous) {
            if (p.white == c.white && p.board.equals(c.board) && p.rights.equals(c.rights)
                    && effectiveEp(p) == effectiveEp(c)) repeats++;
            if (repeats == REPETITIONS) return true;
            if (p.half == 0) break;
        }
        return false;
    }

    private static boolean insufficient(String board) {
        int knights = 0, bishops = 0;
        for (int i = 0; i < 64; i++) {
            switch (Character.toUpperCase(board.charAt(i))) {
                case 'Q', 'R', 'P' -> { return false; }
                case 'N' -> knights++;
                case 'B' -> bishops |= 1 << ((i + i / 8) % 2);
                default -> { /* Kings and empty squares add no material. */ }
            }
        }
        return knights + Integer.bitCount(bishops) <= 1;
    }
}
