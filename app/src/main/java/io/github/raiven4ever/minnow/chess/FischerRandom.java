package io.github.raiven4ever.minnow.chess;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import static io.github.raiven4ever.minnow.chess.Chess.EMPTY;

/** Shredder-FEN rook files and UCI_Chess960 king-to-rook moves. */
public final class FischerRandom {
    private FischerRandom() {}

    public static Chess start(Random random) {
        char[] rank = new char[8];
        Arrays.fill(rank, EMPTY);
        rank[random.nextInt(4) * 2] = 'B';
        rank[random.nextInt(4) * 2 + 1] = 'B';
        for (char piece : "QNN".toCharArray()) {
            int index;
            do { index = random.nextInt(8); } while (rank[index] != EMPTY);
            rank[index] = piece;
        }
        int next = 0;
        for (int i = 0; i < rank.length; i++)
            if (rank[i] == EMPTY) {
                rank[i] = "RKR".charAt(next);
                next++;
            }
        String row = new String(rank);
        String files = "" + (char) ('A' + row.lastIndexOf('R')) + (char) ('A' + row.indexOf('R'));
        return Chess.parse(row.toLowerCase(Locale.ROOT) + "/pppppppp/8/8/8/8/PPPPPPPP/" + row
                + " w " + files + files.toLowerCase(Locale.ROOT) + " - 0 1");
    }

    static boolean valid(Chess c, char flag) {
        boolean light = Character.isUpperCase(flag);
        int base = light ? 56 : 0;
        int king = c.board.indexOf(light ? 'K' : 'k');
        int rook = base + Character.toUpperCase(flag) - 'A';
        return king / 8 == base / 8 && c.board.charAt(rook) == (light ? 'R' : 'r');
    }

    static String remove(String rights, int square) {
        if (!Chess.backRank(square)) return rights;
        char flag = (char) ((square < 8 ? 'a' : 'A') + square % 8);
        return rights.replace(String.valueOf(flag), "");
    }

    static boolean target(Chess c, int square, char target) {
        return c.random && c.board.charAt(square) == (c.white ? 'K' : 'k') && target == (c.white ? 'R' : 'r');
    }

    static boolean castle(Chess c, int king, int rook) {
        int base = c.white ? 56 : 0;
        if (king / 8 != base / 8 || rook / 8 != base / 8 || remove(c.rights, rook).equals(c.rights)) return false;
        int end = base + (rook > king ? 6 : 2);
        int tower = base + (rook > king ? 5 : 3);
        char[] cells = c.board.toCharArray();
        cells[king] = EMPTY;
        cells[rook] = EMPTY;
        if (!clear(cells, king, end) || !clear(cells, rook, tower)) return false;
        return safePath(c, king, rook, end, cells);
    }

    private static boolean safePath(Chess c, int king, int rook, int end, char[] cells) {
        if (c.check(c.white)) return false;
        cells[rook] = c.board.charAt(rook);
        Chess test = new Chess();
        for (int i = king; i != end; i += Integer.compare(end, king)) {
            cells[i] = c.board.charAt(king);
            test.board = String.valueOf(cells);
            if (test.check(c.white)) return false;
            cells[i] = EMPTY;
        }
        return true; // MoveGenerator also checks the final position including the relocated rook.
    }

    private static boolean clear(char[] cells, int from, int to) {
        for (int i = Math.min(from, to); i <= Math.max(from, to); i++)
            if (cells[i] != EMPTY) return false;
        return true;
    }

    static void apply(Chess next, int from, int to, char[] cells) {
        next.rights = next.rights.replaceAll(next.white ? "[a-h]" : "[A-H]", "");
        if (next.previous.board.charAt(to) == (next.white ? 'r' : 'R')) {
            next.half = next.previous.half + 1;
            cells[to] = EMPTY;
            int base = from / 8 * 8;
            cells[base + (to > from ? 6 : 2)] = next.white ? 'k' : 'K';
            cells[base + (to > from ? 5 : 3)] = next.white ? 'r' : 'R';
        }
    }
}
