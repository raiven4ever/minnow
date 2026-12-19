package io.github.raiven4ever.minnow;

import java.util.ArrayList;
import java.util.List;

final class Chess {
    record Move(int from, int to, char promotion) {
        String uci() {
            return square(from) + square(to) + (promotion == '.' ? "" : Character.toLowerCase(promotion));
        }
    }

    static String square(int i) {
        return "" + (char) ('a' + i % 8) + (8 - i / 8);
    }

    int half, full = 1;
    Chess previous;
    Move last;

    static Chess parse(String fen) {
        String[] fields = fen.trim().split("\\s+");
        if (fields.length != 6 || !fields[1].matches("[wb]") ||
                !fields[2].matches("-|K?Q?k?q?")) throw invalid();
        Chess c = new Chess();
        c.white = fields[1].equals("w");
        c.rights = fields[2].replace("-", "");
        StringBuilder b = new StringBuilder();
        String[] rows = fields[0].split("/", -1);
        if (rows.length != 8) throw invalid();
        for (String row : rows) {
            int start = b.length();
            for (char ch : row.toCharArray()) {
                if ("KQRBNPkqrbnp".indexOf(ch) >= 0) b.append(ch);
                else if (ch >= '1' && ch <= '8') b.append("........", 0, ch - '0');
                else throw invalid();
            }
            if (b.length() != start + 8) throw invalid();
        }
        c.board = b.toString();
        for (String pieces : new String[]{"KQRBNP","kqrbnp"}) {
            int total = 0, pawns = 0, kings = 0;
            for (int i = 0; i < 64; i++) {
                int type = pieces.indexOf(b.charAt(i));
                if (type >= 0) total++;
                if (type == 0) kings++;
                if (type == 5) {
                    if (i < 8 || i >= 56) throw invalid();
                    pawns++;
                }
            }
            if (total > 16 || kings != 1 || pawns > 8) throw invalid();
        }
        for (char flag : c.rights.toCharArray()) {
            int base = Character.isUpperCase(flag) ? 56 : 0;
            if (b.charAt(base + 4) != (base == 0 ? 'k' : 'K') ||
                    b.charAt(base + ("Kk".indexOf(flag) >= 0 ? 7 : 0)) != (base == 0 ? 'r' : 'R'))
                throw invalid();
        }
        if (!fields[3].equals("-")) {
            if (!fields[3].matches(c.white ? "[a-h]6" : "[a-h]3")) throw invalid();
            c.ep = (c.white ? 16 : 40) + fields[3].charAt(0) - 'a';
            int step = c.white ? 8 : -8;
            if (b.charAt(c.ep) != '.' || b.charAt(c.ep - step) != '.' ||
                    b.charAt(c.ep + step) != (c.white ? 'p' : 'P')) throw invalid();
        }
        c.half = Integer.parseInt(fields[4]);
        c.full = Integer.parseInt(fields[5]);
        if (c.half < 0 || c.half > 150 || c.full < 1 || c.full > 100000 || c.check(!c.white))
            throw invalid();
        return c;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid starting position");
    }

    String fen() {
        StringBuilder out = new StringBuilder();
        for (int r = 0; r < 64; r += 8) {
            if (r != 0) out.append('/');
            int empty = 0;
            for (int i = r; i < r + 8; i++) {
                char p = board.charAt(i);
                if (p == '.') empty++;
                else {
                    if (empty > 0) out.append(empty);
                    empty = 0;
                    out.append(p);
                }
            }
            if (empty > 0) out.append(empty);
        }
        return out + (white ? " w " : " b ") + (rights.isEmpty() ? "-" : rights)
                + " " + (ep < 0 ? "-" : square(ep)) + " " + half + " " + full;
    }

    Move resolve(String token) {
        List<Move> moves = legal();
        String clean = token.replace('0', 'O').replaceAll("[+#?!]+$", "");
        for (Move move : moves)
            if (move.uci().equals(token) || notation(move, moves).equals(clean)) return move;
        throw new IllegalArgumentException("Illegal move at turn " + full + ": " + token);
    }

    String san(Move move) {
        Chess after = play(move);
        String suffix = !after.check(after.white) ? "" : after.legal().isEmpty() ? "#" : "+";
        return notation(move, legal()) + suffix;
    }

    private String notation(Move move, List<Move> moves) {
        int a = move.from, b = move.to;
        char type = Character.toUpperCase(board.charAt(a));
        if (type == 'K' && Math.abs(a-b) == 2) return b > a ? "O-O" : "O-O-O";
        boolean capture = board.charAt(b) != '.' || (type == 'P' && b == ep);
        String prefix = "";
        if (type == 'P') {
            if (capture) prefix = square(a).substring(0, 1);
        } else {
            prefix += type;
            boolean other = false, file = false, rank = false;
            for (Move m : moves) {
                if (m.to != b || m.from == a || board.charAt(m.from) != board.charAt(a)) continue;
                other = true;
                file |= m.from % 8 == a % 8;
                rank |= m.from / 8 == a / 8;
            }
            if (other) prefix += !file ? square(a).substring(0,1) : !rank ? square(a).substring(1) : square(a);
        }
        return prefix + (capture ? "x" : "") + square(b)
                + (move.promotion == '.' ? "" : "=" + Character.toUpperCase(move.promotion));
    }

    private int effectiveEp() {
        if (ep >= 0) for (Move m : legal())
            if (m.to == ep && Character.toUpperCase(board.charAt(m.from)) == 'P') return ep;
        return -1;
    }

    String outcome() {
        if (legal().isEmpty()) return !check(white) ? "Draw by stalemate"
                : (white ? "Black" : "White") + " wins by checkmate";
        if (half >= 100) return "Draw by fifty-move rule";
        int repeats = 1;
        for (Chess p = previous; p != null; p = p.previous) {
            if (p.white == white && p.board.equals(board) && p.rights.equals(rights)
                    && p.effectiveEp() == effectiveEp() && ++repeats == 3) return "Draw by repetition";
            if (p.half == 0) break;
        }
        int knights = 0, bishops = 0;
        for (int i = 0; i < 64; i++) {
            switch (Character.toUpperCase(board.charAt(i))) {
                case 'Q', 'R', 'P' -> { return null; }
                case 'N' -> knights++;
                case 'B' -> bishops |= 1 << ((i + i / 8) % 2);
            }
        }
        return knights + Integer.bitCount(bishops) <= 1 ? "Draw by insufficient material" : null;
    }

    String board = "rnbqkbnrpppppppp" + "................................" + "PPPPPPPPRNBQKBNR";
    boolean white = true;
    String rights = "KQkq";
    int ep = -1;

    private boolean clear(int a, int b) {
        int step = Integer.compare(b / 8, a / 8) * 8 + Integer.compare(b % 8, a % 8);
        for (int i = a + step; i != b; i += step)
            if (board.charAt(i) != '.') return false;
        return true;
    }

    // Attack geometry also counts pinned pieces and empty pawn targets.
    private boolean attacks(int a, int b) {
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
        if (target != '.' && Character.isUpperCase(target) == white) return false;
        char piece = Character.toUpperCase(board.charAt(a));
        if (piece == 'P') {
            int step = white ? -8 : 8;
            if (target != '.' || b == ep) return attacks(a, b);
            return b == a + step || (a / 8 == (white ? 6 : 1)
                    && b == a + 2 * step && board.charAt(a + step) == '.');
        }
        if (piece == 'K' && a == (white ? 60 : 4) && Math.abs(b - a) == 2) {
            boolean right = b > a;
            char flag = white ? (right ? 'K' : 'Q') : (right ? 'k' : 'q');
            return rights.indexOf(flag) >= 0 && clear(a, a + (right ? 3 : -4))
                    && !check(white) && !play(new Move(a, (a + b) / 2, '.')).check(white);
        }
        return attacks(a, b);
    }

    List<Move> legal() {
        List<Move> moves = new ArrayList<>();
        for (int a = 0; a < 64; a++) {
            char piece = board.charAt(a);
            if (piece == '.' || Character.isUpperCase(piece) != white) continue;
            for (int b = 0; b < 64; b++) {
                if (!candidate(a, b)) continue;
                boolean promote = Character.toUpperCase(piece) == 'P' && (b < 8 || b >= 56);
                String options = promote ? (white ? "QRBN" : "qrbn") : ".";
                for (int i = 0; i < options.length(); i++) {
                    Move move = new Move(a, b, options.charAt(i));
                    if (!play(move).check(white)) moves.add(move);
                }
            }
        }
        return moves;
    }

    Chess play(Move move) {
        Chess next = new Chess();
        next.white = !white;
        next.rights = rights;
        int a = move.from(), b = move.to();
        char[] squares = board.toCharArray();
        char piece = squares[a];
        next.last = move;
        next.previous = this;
        next.full = full + (white ? 0 : 1);
        next.half = squares[b] != '.' || Character.toUpperCase(piece) == 'P' ? 0 : half + 1;
        squares[a] = '.';
        squares[b] = move.promotion() == '.' ? piece : move.promotion();
        if (Character.toUpperCase(piece) == 'P') {
            if (b == ep) squares[b + (white ? 8 : -8)] = '.';
            if (Math.abs(b - a) == 16) next.ep = (a + b) / 2;
        }
        if (Character.toUpperCase(piece) == 'K') {
            next.rights = white ? rights.replace("K", "").replace("Q", "")
                    : rights.replace("k", "").replace("q", "");
            if (Math.abs(b - a) == 2) {
                int rook = a + (b > a ? 3 : -4);
                squares[(a + b) / 2] = squares[rook];
                squares[rook] = '.';
            }
        }
        if (a == 0 || b == 0) next.rights = next.rights.replace("q", "");
        if (a == 7 || b == 7) next.rights = next.rights.replace("k", "");
        if (a == 56 || b == 56) next.rights = next.rights.replace("Q", "");
        if (a == 63 || b == 63) next.rights = next.rights.replace("K", "");
        next.board = new String(squares);
        return next;
    }
}
