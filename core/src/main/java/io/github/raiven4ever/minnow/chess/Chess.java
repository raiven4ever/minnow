package io.github.raiven4ever.minnow.chess;

import java.util.List;

public final class Chess {
    public static final char EMPTY = '.';
    public static final int CASTLE_DISTANCE = 2;

    String board = "rnbqkbnrpppppppp" + "................................" + "PPPPPPPPRNBQKBNR";
    boolean white = true;
    boolean random;
    public boolean isRandom() { return random; }
    String rights = "KQkq";
    int ep = -1;
    int half, full = 1;
    Chess previous;
    Move last;

    public record Move(int from, int to, char promotion) {
        public String uci() {
            return square(from) + square(to) + (promotion == '.' ? "" : Character.toLowerCase(promotion));
        }

        private void applyPawn(Chess next, char[] squares, int oldEp) {
            int step = next.white ? 8 : -8; // white describes the next player.
            if (to == oldEp) squares[to - step] = EMPTY;
            if (to - from == 2 * step) next.ep = (from + to) / 2;
        }

        private void applyKing(Chess next, char[] squares) {
            next.rights = next.white ? next.rights.replace("k", "").replace("q", "")
                    : next.rights.replace("K", "").replace("Q", "");
            int a = from, b = to;
            if (Math.abs(b - a) == CASTLE_DISTANCE) {
                int rook = a + (b > a ? 3 : -4);
                squares[(a + b) / 2] = squares[rook];
                squares[rook] = EMPTY;
            }
        }

        private static void removeRookRight(Chess next, int square) {
            next.rights = switch (square) {
                case 0 -> next.rights.replace("q", "");
                case 7 -> next.rights.replace("k", "");
                case 56 -> next.rights.replace("Q", "");
                case 63 -> next.rights.replace("K", "");
                default -> next.rights;
            };
        }
    }

    public static String square(int i) {
        return "" + (char) ('a' + i % 8) + (8 - i / 8);
    }

    public boolean isWhiteToMove() { return white; }
    public String getBoard() { return board; }
    public Move getLastMove() { return last; }
    public Chess getPrevious() { return previous; }
    public int getFullmoveNumber() { return full; }

    public static Chess parse(String fen) { return Fen.parse(fen); }
    public String fen() { return Fen.format(this); }
    static boolean backRank(int i) { return i < 8 || i >= 56; }

    public Move resolve(String token) {
        List<Move> moves = legal();
        Notation notation = new Notation(board, ep);
        String clean = token.replace('0', 'O').replaceAll("[+#?!]+$", "");
        for (Move move : moves)
            if (move.uci().equals(token) || notation.format(move, moves).equals(clean)) return move;
        throw new IllegalArgumentException("Illegal move at turn " + full + ": " + token);
    }

    public String san(Move move) {
        Chess after = play(move);
        String suffix = !after.check(after.white) ? "" : after.legal().isEmpty() ? "#" : "+";
        return new Notation(board, ep).format(move, legal()) + suffix;
    }

    public String outcome() { return Adjudication.outcome(this); }

    public boolean check(boolean side) { return new MoveGenerator(this).check(side); }
    public List<Move> legal() { return new MoveGenerator(this).legal(); }

    public Chess play(Move move) {
        Chess next = new Chess();
        next.white = !white;
        next.rights = rights;
        next.random = random;
        int a = move.from(), b = move.to();
        char[] squares = board.toCharArray();
        char piece = squares[a];
        next.last = move;
        next.previous = this;
        next.full = full + (white ? 0 : 1);
        next.half = squares[b] != '.' || Character.toUpperCase(piece) == 'P' ? 0 : half + 1;
        squares[a] = '.';
        squares[b] = move.promotion() == '.' ? piece : move.promotion();
        switch (Character.toUpperCase(piece)) {
            case 'P' -> move.applyPawn(next, squares, ep);
            case 'K' -> {
                if (random) FischerRandom.apply(next, a, b, squares);
                else move.applyKing(next, squares);
            }
            default -> { /* Ordinary move. */ }
        }
        if (random) next.rights = FischerRandom.remove(FischerRandom.remove(next.rights, a), b);
        Move.removeRookRight(next, a);
        Move.removeRookRight(next, b);
        next.board = new String(squares);
        return next;
    }
}
