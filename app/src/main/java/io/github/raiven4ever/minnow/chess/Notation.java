package io.github.raiven4ever.minnow.chess;

import io.github.raiven4ever.minnow.chess.Chess.Move;
import java.util.List;

import static io.github.raiven4ever.minnow.chess.Chess.*;

record Notation(String board, int ep) {
    String format(Move move, List<Move> moves) {
        int a = move.from(), b = move.to();
        char type = Character.toUpperCase(board.charAt(a));
        if (type == 'K' && castle(a,b)) return b > a ? "O-O" : "O-O-O";
        boolean capture = board.charAt(b) != '.' || (type == 'P' && b == ep);
        String prefix = type == 'P' ? (capture ? square(a).substring(0, 1) : "")
                : type + disambiguate(move, moves);
        return prefix + (capture ? "x" : "") + square(b)
                + (move.promotion() == EMPTY ? "" : "=" + Character.toUpperCase(move.promotion()));
    }

    private boolean castle(int a, int b) {
        return Math.abs(a-b) == CASTLE_DISTANCE || board.charAt(b) == (Character.isUpperCase(board.charAt(a)) ? 'R' : 'r');
    }

    private String disambiguate(Move move, List<Move> moves) {
        int a = move.from();
        boolean other = false, file = false, rank = false;
        for (Move m : moves) {
            if (m.to() != move.to() || m.from() == a || board.charAt(m.from()) != board.charAt(a)) continue;
            other = true;
            file |= m.from() % 8 == a % 8;
            rank |= m.from() / 8 == a / 8;
        }
        if (!other) return "";
        if (!file) return square(a).substring(0, 1);
        return rank ? square(a) : square(a).substring(1);
    }
}
