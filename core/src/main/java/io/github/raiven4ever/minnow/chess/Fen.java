package io.github.raiven4ever.minnow.chess;

final class Fen {
    private static final int WIDTH = 8, FIELD_COUNT = 6, MAX_PIECES = 16, PAWN_INDEX = 5;
    private static final int MAX_HALF = 150, MAX_FULL = 100_000;

    private Fen() {}

    static String placement(String fen) {
        int end = fen.indexOf(' ');
        return Placement.parse(end < 0 ? fen : fen.substring(0, end));
    }

    static Chess parse(String fen) {
        String[] fields = fen.trim().split("\\s+");
        if (fields.length != FIELD_COUNT || !fields[1].matches("[wb]") ||
                !fields[2].matches("-|K?Q?k?q?|[A-Ha-h]{1,4}")) throw invalid();
        Chess c = new Chess();
        c.white = fields[1].equals("w");
        c.rights = fields[2].replace("-", "");
        c.board = Placement.parse(fields[0]);
        Placement.checkPieces(c.board, "KQRBNP");
        Placement.checkPieces(c.board, "kqrbnp");
        checkRights(c);
        if (!fields[3].equals("-")) c.ep = enPassant(c, fields[3]);
        c.half = Integer.parseInt(fields[4]);
        c.full = Integer.parseInt(fields[5]);
        validateCounters(c);
        return c;
    }

    private static void checkRights(Chess c) {
        c.random = c.rights.matches("[A-Ha-h]+");
        for (char flag : c.rights.toCharArray()) {
            if (!c.random) checkRook(c.board, flag);
            else if (!FischerRandom.valid(c, flag)) throw invalid();
        }
    }

    private static void validateCounters(Chess c) {
        if (c.half < 0 || c.half > MAX_HALF || c.full < 1 || c.full > MAX_FULL || c.check(!c.white))
            throw invalid();
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid starting position");
    }

    private static void checkRook(String board, char flag) {
        boolean white = Character.isUpperCase(flag);
        int base = white ? 56 : 0;
        int rook = base + ("Kk".indexOf(flag) >= 0 ? 7 : 0);
        if (board.charAt(base + 4) != (white ? 'K' : 'k') || board.charAt(rook) != (white ? 'R' : 'r'))
            throw invalid();
    }

    private static int epSquare(boolean white, String field) {
        if (!field.matches(white ? "[a-h]6" : "[a-h]3")) throw invalid();
        return (white ? 16 : 40) + field.charAt(0) - 'a';
    }

    private static int enPassant(Chess c, String field) {
        int ep = epSquare(c.white, field);
        int step = c.white ? WIDTH : -WIDTH;
        if (c.board.charAt(ep) != '.' || c.board.charAt(ep - step) != '.' ||
                c.board.charAt(ep + step) != (c.white ? 'p' : 'P')) throw invalid();
        return ep;
    }

    private static final class Placement {
        private static void checkPieces(String board, String side) {
            int total = 0, pawns = 0;
            checkKing(board, side.charAt(0));
            for (int i = 0; i < board.length(); i++) {
                char piece = board.charAt(i);
                if (side.indexOf(piece) >= 0) total++;
                if (piece == side.charAt(PAWN_INDEX)) {
                    if (Chess.backRank(i)) throw invalid();
                    pawns++;
                }
            }
            if (total > MAX_PIECES || pawns > WIDTH) throw invalid();
        }

        private static void checkKing(String board, char king) {
            if (board.indexOf(king) < 0 || board.indexOf(king) != board.lastIndexOf(king)) throw invalid();
        }

        private static String parse(String field) {
            String[] rows = field.split("/", -1);
            if (rows.length != WIDTH) throw invalid();
            StringBuilder board = new StringBuilder();
            for (String row : rows) {
                int start = board.length();
                for (char ch : row.toCharArray()) appendSquare(board, ch);
                if (board.length() != start + WIDTH) throw invalid();
            }
            return board.toString();
        }

        private static void appendSquare(StringBuilder board, char ch) {
            if ("KQRBNPkqrbnp".indexOf(ch) >= 0) board.append(ch);
            else if (ch >= '1' && ch <= '8') board.append("........", 0, ch - '0');
            else throw invalid();
        }
    }

    private static void appendRank(StringBuilder out, String board, int rank) {
        int empty = 0;
        for (int i = rank; i < rank + WIDTH; i++) {
            char piece = board.charAt(i);
            if (piece == Chess.EMPTY) {
                empty++;
            } else {
                if (empty > 0) out.append(empty);
                empty = 0;
                out.append(piece);
            }
        }
        if (empty > 0) out.append(empty);
    }

    static String format(Chess c) {
        StringBuilder out = new StringBuilder();
        for (int rank = 0; rank < c.board.length(); rank += WIDTH) {
            if (rank != 0) out.append('/');
            appendRank(out, c.board, rank);
        }
        return out + (c.white ? " w " : " b ") + (c.rights.isEmpty() ? "-" : c.rights)
                + " " + (c.ep < 0 ? "-" : Chess.square(c.ep)) + " " + c.half + " " + c.full;
    }
}
