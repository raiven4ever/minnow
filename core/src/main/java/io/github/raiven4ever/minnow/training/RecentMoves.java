package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class RecentMoves {
    private static final int VISIBLE_PLIES = 6;
    private RecentMoves() {}

    public static String describe(Chess board) {
        var history = new ArrayList<Chess>();
        for (Chess p = board; p != null && history.size() <= VISIBLE_PLIES; p = p.getPrevious()) history.add(p);
        Collections.reverse(history);
        return notation(history, history.size() - 1);
    }

    static String notation(List<Chess> positions, int index) {
        StringBuilder text = new StringBuilder();
        for (int i = Math.max(0, index - VISIBLE_PLIES); i < index; i++) {
            Chess before = positions.get(i);
            if (text.length() > 0) text.append(' ');
            if (before.isWhiteToMove()) text.append(before.getFullmoveNumber()).append(". ");
            else if (text.length() == 0) text.append(before.getFullmoveNumber()).append("... ");
            text.append(before.san(positions.get(i + 1).getLastMove()));
        }
        return text.toString();
    }

}
