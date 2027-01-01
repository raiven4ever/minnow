package io.github.raiven4ever.minnow.chess;

import static io.github.raiven4ever.minnow.chess.MoveFacts.*;

/** Compare attack geometry. Do not infer a forced win from an attack or a pin. */
final class PositionChanges {
    private static final int WIDTH = 8, SIZE = 64, MINOR = 3;
    private static final int[] CENTER = {27, 28, 35, 36};
    private PositionChanges() {}

    static String describe(Chess root, Chess.Move move) {
        Chess next = root.play(move);
        var before = new MoveGenerator(root);
        var after = new MoveGenerator(next);
        String piece = name(root.board.charAt(move.from()));
        if (attacked(root, before, move.from()) && !attacked(next, after, move.to()))
            return "moves the " + piece + " out of attack";
        String support = defends(root, next, before, after, move);
        if (!support.isEmpty()) return support;
        for (int center : CENTER) {
            if (after.attacks(move.to(), center) && !before.attacks(move.from(), center))
                return "adds control of " + Chess.square(center) + " with the " + piece;
        }
        return "moves the " + piece + " to " + Chess.square(move.to());
    }

    private static boolean attacked(Chess board, MoveGenerator geometry, int at) {
        boolean white = Character.isUpperCase(board.board.charAt(at));
        for (int i = 0; i < SIZE; i++) {
            if (Character.isUpperCase(board.board.charAt(i)) != white && geometry.attacks(i, at)) return true;
        }
        return false;
    }

    private static String defends(Chess root, Chess next, MoveGenerator before, MoveGenerator after, Chess.Move move) {
        int best = -1, priority = 0;
        for (int i = 0; i < SIZE; i++) {
            char piece = next.board.charAt(i);
            if (Character.isUpperCase(piece) != root.white || value(piece) <= priority) continue;
            if (after.attacks(move.to(), i) && !before.attacks(move.from(), i) && attacked(next, after, i)) {
                best = i;
                priority = value(piece);
            }
        }
        return best < 0 ? "" : "guards " + target(next, best) + " under attack";
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && x < WIDTH && y >= 0 && y < WIDTH;
    }

    static int skewer(Chess after, int from, int king) {
        if ("BRQ".indexOf(Character.toUpperCase(after.board.charAt(from))) < 0
                || !new MoveGenerator(after).attacks(from, king)) return -1;
        int dx = Integer.compare(king % WIDTH, from % WIDTH);
        int dy = Integer.compare(king / WIDTH, from / WIDTH);
        int x = king % WIDTH + dx, y = king / WIDTH + dy;
        while (inside(x, y)) {
            int square = y * WIDTH + x;
            char piece = after.board.charAt(square);
            if (piece != Chess.EMPTY) return Character.isUpperCase(piece) == after.white && value(piece) >= MINOR ? square : -1;
            x += dx;
            y += dy;
        }
        return -1;
    }
}
