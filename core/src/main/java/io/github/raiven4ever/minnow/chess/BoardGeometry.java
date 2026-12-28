package io.github.raiven4ever.minnow.chess;

/** Coordinates are always indexed from a8, including on a rotated board. */
public final class BoardGeometry {
    private static final int SQUARE_LENGTH = 2;
    private BoardGeometry() {}

    public static String placement(String fen) { return Fen.placement(fen); }

    public static int display(int square, boolean bottom) {
        if (square < 0 || square >= 64) throw new IllegalArgumentException("Invalid square");
        return bottom ? square : 63 - square;
    }

    public static int hit(float x, float y, float size, boolean bottom) {
        if (!(x >= 0 && y >= 0 && x < size && y < size)) return -1;
        return display((int)(y * 8 / size) * 8 + (int)(x * 8 / size), bottom);
    }

    private static boolean aligned(int dx, int dy) {
        return dx == 0 || dy == 0 || dx == dy || dx * dy == 2;
    }

    public static int snap(int start, int end) {
        if (end < 0 || start == end) return end;
        int best = end;
        int distance = Integer.MAX_VALUE;
        for (int i = 0; i < 64; i++) {
            int dx = Math.abs(i % 8 - start % 8);
            int dy = Math.abs(i / 8 - start / 8);
            if (i == start || !aligned(dx, dy)) continue;
            int x = i % 8 - end % 8;
            int y = i / 8 - end / 8;
            if (x * x + y * y < distance) {
                distance = x * x + y * y;
                best = i;
            }
        }
        return best;
    }

    public static int index(String square) {
        if (square.length() != SQUARE_LENGTH) return -1;
        int file = square.charAt(0) - 'a';
        int rank = '8' - square.charAt(1);
        return file < 0 || file > 7 || rank < 0 || rank > 7 ? -1 : rank * 8 + file;
    }

    public static String replace(String pieces, int index, String piece) {
        if (pieces.length() != 64 || piece.length() != 1 || ".KQRBNPkqrbnp".indexOf(piece.charAt(0)) < 0)
            throw new IllegalArgumentException("Invalid placement");
        return new StringBuilder(pieces).replace(display(index, true), index + 1, piece).toString();
    }
}
