package io.github.raiven4ever.minnow.chess;

import java.util.List;

/** Same study position across sources, independent of display name, seat and move numbering. */
public record LibraryEntry(boolean game, String title, String raw, String fen, String key) {
    public static LibraryEntry parse(boolean game, String source) {
        if (game) return from(new Pgn(source));
        String fen = Chess.parse(source).fen();
        return new LibraryEntry(false, "Saved position", source, fen, "F " + position(fen));
    }

    public static LibraryEntry from(Pgn pgn) {
        List<Chess> line = pgn.getPositions();
        String root = line.get(0).fen();
        String variant = pgn.variant;
        StringBuilder key = new StringBuilder("G ").append(variant.length()).append(':').append(variant)
                .append(' ').append(position(root));
        for (int i = 1; i < line.size(); i++) key.append(' ').append(line.get(i).getLastMove().uci());
        return new LibraryEntry(true, pgn.white + " vs " + pgn.black, pgn.raw, root, key.toString());
    }

    /** Canonical games end with one UCI token per ply after the numeric halfmove clock. */
    public static int moveCount(String key) {
        if (!key.startsWith("G ")) return 0;
        int plies = 0;
        for (int i = key.lastIndexOf(' '); i > 0 && Character.isLetter(key.charAt(i + 1));
                i = key.lastIndexOf(' ', i - 1)) plies++;
        return (plies + 1) / 2;
    }

    private static String position(String fen) {
        return fen.substring(0, fen.lastIndexOf(' '));
    }
}
