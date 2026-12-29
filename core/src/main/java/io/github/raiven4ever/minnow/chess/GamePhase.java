package io.github.raiven4ever.minnow.chess;

import java.util.ArrayList;
import java.util.List;

/** Lichess scalachess Divider criteria. Chess numbers its squares from a8. */
public enum GamePhase {
    OPENING, MIDDLEGAME, ENDGAME;

    private static final int END_MATERIAL = 6, MID_MATERIAL = 10, HOME = 4, MIXED = 150;
    private static final int PAIR = 2, SINGLE = 1;

    public static GamePhase classify(Chess position) {
        String board = position.getBoard();
        int material = 0;
        long white = 0, black = 0;
        for (int square = 0; square < board.length(); square++) {
            char piece = board.charAt(square);
            if (piece == Chess.EMPTY) continue;
            if (Character.isUpperCase(piece)) white |= 1L << square;
            else black |= 1L << square;
            if ("QRBNqrbn".indexOf(piece) >= 0) material++;
        }
        return phase(material, white, black);
    }

    private static GamePhase phase(int material, long white, long black) {
        if (material <= END_MATERIAL) return ENDGAME;
        if (material <= MID_MATERIAL || Long.bitCount(white >>> 56) < HOME || Long.bitCount(black & 255) < HOME
                || mixedness(white, black) > MIXED) return MIDDLEGAME;
        return OPENING;
    }

    public GamePhase advance(Chess position) {
        GamePhase next = classify(position);
        return next.ordinal() > ordinal() ? next : this;
    }

    public static List<GamePhase> timeline(List<Chess> positions) {
        var result = new ArrayList<GamePhase>(positions.size());
        GamePhase current = OPENING;
        for (Chess position : positions) {
            current = current.advance(position);
            result.add(current);
        }
        return List.copyOf(result);
    }

    private static int mixedness(long white, long black) {
        int total = 0;
        for (int row = 0; row < 7; row++) {
            for (int file = 0; file < 7; file++) {
                long region = 0x303L << (8 * row + file);
                total += score(7 - row, Long.bitCount(region & white), Long.bitCount(region & black));
            }
        }
        return total;
    }

    // Reflect black-majority squares so the distance is always from the majority home rank.
    static int score(int rank, int white, int black) {
        if (black > white) return score(8 - rank, black, white);
        if (black == PAIR) return 7;
        if (black == SINGLE) return white == 1 ? 5 + Math.abs(4 - rank) : rank + white + 1;
        return unmixed(rank, white);
    }

    private static int unmixed(int rank, int white) {
        return switch (white) {
            case 0 -> 0;
            case 1 -> 9 - rank;
            case 2 -> rank <= 2 ? 0 : rank;
            default -> rank == 1 ? 0 : rank + 2;
        };
    }
}
