package io.github.raiven4ever.minnow.chess;

public final class PositionEditor {
    private PositionEditor() {}

    /** Start a hypothetical line. The original position retains its history. */
    public static Chess switchTurn(Chess source) {
        if (source.check(source.white)) throw new IllegalStateException("The side in check must move.");
        Chess root = new Chess();
        root.board = source.board;
        root.random = source.random;
        root.white = !source.white;
        root.rights = source.rights;
        root.half = source.half;
        root.full = source.full;
        return root;
    }
}
