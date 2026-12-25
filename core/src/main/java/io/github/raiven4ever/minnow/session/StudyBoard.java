package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import java.util.Optional;

/** Free play follows the current turn. The seat stays fixed across turn edits. */
final class StudyBoard {
    private int selected = -1;
    private Optional<Chess.Move> promotion = Optional.empty();
    private boolean whiteAtBottom;

    void orient(boolean white) {
        whiteAtBottom = white;
        clear();
    }

    boolean isWhiteAtBottom() { return whiteAtBottom; }

    void clear() {
        selected = -1;
        promotion = Optional.empty();
    }

    boolean promoting() { return promotion.isPresent(); }

    Chess.Move tap(Chess position, int square) {
        if (promoting()) return null;
        for (Chess.Move move : position.legal()) {
            if (move.from() == selected && move.to() == square) {
                if (move.promotion() == Chess.EMPTY) return move;
                promotion = Optional.of(move);
                return null;
            }
        }
        char piece = position.getBoard().charAt(square);
        boolean own = piece != Chess.EMPTY && Character.isUpperCase(piece) == position.isWhiteToMove();
        selected = selected == square || !own ? -1 : square;
        return null;
    }

    Chess.Move promote(Chess position, int index) {
        Chess.Move move = promotion.orElse(null);
        promotion = Optional.empty();
        if (move == null || index < 0) return null;
        String pieces = position.isWhiteToMove() ? "QRBN" : "qrbn";
        return new Chess.Move(move.from(), move.to(), pieces.charAt(index));
    }

    TrainingController.Position snapshot(Chess position) {
        return snapshot(position, null);
    }

    TrainingController.Position snapshot(Chess position, Chess.Move arrow) {
        long targets = 0;
        if (selected >= 0) for (Chess.Move move : position.legal())
            if (move.from() == selected) targets |= 1L << move.to();
        return new TrainingController.Position(position.getBoard(), whiteAtBottom, selected,
                targets, position.getLastMove(), arrow);
    }
}
