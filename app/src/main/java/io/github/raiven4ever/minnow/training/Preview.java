package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Preview {
    private Preview() {}

    /** Replay recorded positions without requesting an evaluation or touching training state. */
    public static List<String> frames(String raw) {
        try {
            List<Chess> positions = new Pgn(raw).getPositions();
            List<String> result = new ArrayList<>(positions.size());
            for (Chess board : positions) result.add(board.getBoard());
            return result;
        } catch (IllegalArgumentException invalid) {
            return Collections.emptyList();
        }
    }
}
