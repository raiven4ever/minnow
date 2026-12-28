package io.github.raiven4ever.minnow.chess;

/** Logical paths between snapshots. The renderer owns timing and interpolation. */
public record BoardMotion(int from, int to, int victim, int rookFrom, int rookTo) {
    private static final char EMPTY = '.', KING = 'K';

    public static BoardMotion plan(String old, String next, Chess.Move move) {
        if (move == null || old.equals(next)) return null;
        int a = move.from(), b = move.to();
        char piece = Character.toUpperCase(old.charAt(a));
        if (piece == EMPTY) return null;
        if (piece == KING) {
            BoardMotion castle = castle(old, a, b);
            if (castle != null && castle.matches(old, next)) return castle;
        }
        boolean ep = piece == 'P' && a % 8 != b % 8 && old.charAt(b) == EMPTY;
        return new BoardMotion(a, b, ep ? a / 8 * 8 + b % 8 : b, -1, -1);
    }

    private static BoardMotion castle(String old, int a, int b) {
        int rank = a / 8 * 8;
        char rook = old.charAt(a) == KING ? 'R' : 'r';
        boolean random = old.charAt(b) == rook;
        if (!random && Math.abs(a - b) != Chess.CASTLE_DISTANCE) return null;
        int start = random ? b : rank + (b > a ? 7 : 0);
        if (old.charAt(start) != rook) return null;
        return new BoardMotion(a, rank + (b > a ? 6 : 2), -1, start, rank + (b > a ? 5 : 3));
    }

    private boolean matches(String old, String next) {
        return next.charAt(rookTo) == old.charAt(rookFrom) && next.charAt(to) == old.charAt(from);
    }
}
