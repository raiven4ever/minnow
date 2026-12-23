package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

/** Export the played line, starting at the match position even for an opening or a saved game. */
public final class MatchPgn {
    private static final int MAX_NAME = 128;
    private static final int LINE_WIDTH = 78;

    private MatchPgn() {}

    public static String write(Match match, boolean resigned) {
        String score = result(match, resigned);
        String bot = match.bot().name();
        String opponent = bot.substring(0, Math.min(bot.length(), MAX_NAME));
        StringBuilder text = new StringBuilder();
        tag(text, "Event", "Minnow " + match.title());
        tag(text, "Site", "Minnow");
        tag(text, "Date", new SimpleDateFormat("yyyy.MM.dd", Locale.ROOT).format(System.currentTimeMillis()));
        tag(text, "Round", "-");
        tag(text, "White", match.white() ? "You" : opponent);
        tag(text, "Black", match.white() ? opponent : "You");
        tag(text, "Result", score);
        tag(text, match.white() ? "BlackType" : "WhiteType", "program");
        if (match.board().isRandom()) tag(text, "Variant", "Chess960");
        if (!match.start().equals(new Chess().fen())) {
            tag(text, "SetUp", "1");
            tag(text, "FEN", match.start());
        }
        text.append('\n');
        appendMoves(text, match.board());
        return text.append(score).append('\n').toString();
    }

    private static String result(Match match, boolean resigned) {
        if (resigned) return match.white() ? "0-1" : "1-0";
        String outcome = match.board().outcome();
        if (outcome == null) return "*";
        if (outcome.startsWith("Draw")) return "1/2-1/2";
        return match.board().isWhiteToMove() ? "0-1" : "1-0";
    }

    private static void tag(StringBuilder text, String key, String value) {
        String escaped = value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace('\r', ' ').replace('\n', ' ');
        text.append('[').append(key).append(" \"").append(escaped).append("\"]\n");
    }

    private static void appendMoves(StringBuilder text, Chess board) {
        Deque<Chess> path = new ArrayDeque<>();
        for (Chess c = board; c.getPrevious() != null; c = c.getPrevious()) path.push(c);
        int column = 0;
        while (!path.isEmpty()) {
            Chess next = path.pop();
            Chess before = next.getPrevious();
            String number = "";
            if (before.isWhiteToMove()) number = before.getFullmoveNumber() + ". ";
            else if (before.getPrevious() == null) number = before.getFullmoveNumber() + "... ";
            String move = number + before.san(next.getLastMove());
            if (column + move.length() >= LINE_WIDTH) {
                text.setCharAt(text.length() - 1, '\n');
                column = 0;
            }
            text.append(move).append(' ');
            column += move.length() + 1;
        }
    }
}
