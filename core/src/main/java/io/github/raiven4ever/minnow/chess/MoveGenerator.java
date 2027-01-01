package io.github.raiven4ever.minnow.chess;

import io.github.raiven4ever.minnow.chess.Chess.Move;
import java.util.ArrayList;
import java.util.List;

final class MoveGenerator {
    private static final char PAWN = 'P';
    private final Chess position;
    private final String board;
    private final boolean white;

    MoveGenerator(Chess position) {
        this.position = position;
        this.board = position.board;
        this.white = position.white;
    }

    private boolean clear(int a, int b) {
        int step = Integer.compare(b / 8, a / 8) * 8 + Integer.compare(b % 8, a % 8);
        for (int i = a + step; i != b; i += step)
            if (board.charAt(i) != Chess.EMPTY) return false;
        return true;
    }

    // Attack geometry also counts pinned pieces and empty pawn targets.
    boolean attacks(int a, int b) {
        if (a == b) return false;
        int x = Math.abs(b % 8 - a % 8), dy = b / 8 - a / 8, y = Math.abs(dy);
        char piece = board.charAt(a);
        boolean straight = x == 0 || y == 0;
        return switch (Character.toUpperCase(piece)) {
            case 'P' -> x == 1 && dy == (piece == 'P' ? -1 : 1);
            case 'N' -> x * y == 2;
            case 'K' -> Math.max(x, y) == 1;
            case 'B' -> x == y && clear(a, b);
            case 'R' -> straight && clear(a, b);
            case 'Q' -> (straight || x == y) && clear(a, b);
            default -> false;
        };
    }

    boolean check(boolean side) {
        int king = board.indexOf(side ? 'K' : 'k');
        for (int i = 0; i < 64; i++)
            if (Character.isUpperCase(board.charAt(i)) != side && attacks(i, king)) return true;
        return false;
    }

    private boolean candidate(int a, int b) {
        char target = board.charAt(b);
        if (FischerRandom.target(position, a, target))
            return FischerRandom.castle(position, a, b);
        if (target != '.' && Character.isUpperCase(target) == white) return false;
        char piece = Character.toUpperCase(board.charAt(a));
        if (piece == PAWN) return pawnMove(a, b, target);
        if (ordinaryCastle(piece, a, b))
            return castle(a, b);
        return attacks(a, b);
    }

    private boolean ordinaryCastle(char piece, int a, int b) {
        return !position.random && piece == 'K' && a == (white ? 60 : 4) && Math.abs(b - a) == Chess.CASTLE_DISTANCE;
    }

    private boolean pawnMove(int a, int b, char target) {
        int step = white ? -8 : 8;
        if (target != Chess.EMPTY || b == position.ep) return attacks(a, b);
        return b == a + step || (a / 8 == (white ? 6 : 1)
                && b == a + 2 * step && board.charAt(a + step) == Chess.EMPTY);
    }

    private boolean castle(int a, int b) {
        boolean right = b > a;
        char flag = white ? (right ? 'K' : 'Q') : (right ? 'k' : 'q');
        return position.rights.indexOf(flag) >= 0 && clear(a, a + (right ? 3 : -4))
                && !check(white) && !position.play(new Move(a, (a + b) / 2, Chess.EMPTY)).check(white);
    }

    List<Move> legal() {
        List<Move> moves = new ArrayList<>();
        for (int a = 0; a < 64; a++) {
            char piece = board.charAt(a);
            if (piece == '.' || Character.isUpperCase(piece) != white) continue;
            for (int b = 0; b < 64; b++) {
                if (candidate(a, b)) addMoves(moves, a, b, piece);
            }
        }
        return moves;
    }

    private void addMoves(List<Move> moves, int a, int b, char piece) {
        boolean promote = Character.toUpperCase(piece) == 'P' && Chess.backRank(b);
        String options = promote ? (white ? "QRBN" : "qrbn") : ".";
        for (int i = 0; i < options.length(); i++) {
            addIfSafe(moves, a, b, options.charAt(i));
        }
    }

    private void addIfSafe(List<Move> moves, int a, int b, char promotion) {
        Move move = new Move(a, b, promotion);
        if (!position.play(move).check(white)) moves.add(move);
    }
}
