package io.github.raiven4ever.minnow.chess;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Lossless initial board plus moves. A bare FEN is the zero-ply representation. */
public final class GameLine {
    private GameLine() {}

    public static String pack(Chess position) {
        var moves = new ArrayDeque<String>();
        Chess cursor = position;
        while (cursor.getPrevious() != null) {
            moves.addFirst(cursor.getLastMove().uci());
            cursor = cursor.getPrevious();
        }
        return cursor.fen() + (moves.isEmpty() ? "" : "|" + String.join(" ", moves));
    }

    public static Chess unpack(String value) {
        if (value == null || value.isBlank()) return new Chess();
        int separator = value.indexOf('|');
        if (separator < 0) return Chess.parse(value);
        Chess board = Chess.parse(value.substring(0, separator));
        for (String move : value.substring(separator + 1).split(" ")) board = board.play(board.resolve(move));
        return board;
    }

    public static GamePhase phase(Chess board) {
        GamePhase result = GamePhase.OPENING;
        for (Chess cursor = board; cursor != null; cursor = cursor.getPrevious()) result = result.advance(cursor);
        return result;
    }

    public static Chess start(String value, GamePhase target) {
        var board = unpack(value);
        if (board.outcome() != null) throw new IllegalArgumentException("Select a position where play can continue.");
        if (phase(board).ordinal() > target.ordinal()) throw new IllegalArgumentException("This position has passed the requested phase.");
        return board;
    }

    public static List<String> split(String raw) {
        var result = new ArrayList<String>();
        int start = 0;
        boolean moves = false, comment = false;
        String text = raw.replace("\ufeff", "");
        for (int offset = 0; offset < text.length();) {
            int end = text.indexOf('\n', offset);
            if (end < 0) end = text.length();
            String line = text.substring(offset, end).trim();
            if (header(line, comment)) {
                if (moves) {
                    result.add(text.substring(start, offset).trim());
                    start = offset;
                    moves = false;
                }
            } else if (content(line)) {
                moves = moves || startsMoves(line, comment);
                comment = commentState(line, comment);
            }
            offset = end + 1;
        }
        if (moves) result.add(text.substring(start).trim());
        return result;
    }

    private static boolean header(String line, boolean comment) {
        return !comment && line.startsWith("[");
    }

    private static boolean startsMoves(String line, boolean comment) {
        return !comment && !line.startsWith("{");
    }

    private static boolean content(String line) {
        return !line.isEmpty() && !line.startsWith("%") && !line.startsWith(";");
    }

    private static boolean commentState(String line, boolean open) {
        boolean comment = open;
        for (int i = 0; i < line.length(); i++) {
            char next = line.charAt(i);
            if (!comment && next == ';') break;
            comment = switch (next) {
                case '{' -> true;
                case '}' -> false;
                default -> comment;
            };
        }
        return comment;
    }
}
