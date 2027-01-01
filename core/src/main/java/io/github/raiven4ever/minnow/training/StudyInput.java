package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import java.util.regex.Pattern;

/** Accept pasted movetext without changing the Library's stricter game import contract. */
public final class StudyInput {
    private static final Pattern WHITE = Pattern.compile("(?m)^\\s*\\[White\\s+\"");
    private static final Pattern BLACK = Pattern.compile("(?m)^\\s*\\[Black\\s+\"");
    private StudyInput() {}

    public static AnalysisSession paste(String text) {
        String game = text.trim().replace("\ufeff", "");
        if (game.isEmpty()) throw new IllegalArgumentException("Paste a PGN or a FEN.");
        if (game.matches("[prnbqkPRNBQK1-8/]+ [wb] .*")) return new AnalysisSession(Chess.parse(game));
        String white = WHITE.matcher(game).find() ? "" : "[White \"White\"]\n";
        String black = BLACK.matcher(game).find() ? "" : "[Black \"Black\"]\n";
        return new AnalysisSession(new Pgn(white + black + game));
    }
}
