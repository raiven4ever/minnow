package io.github.raiven4ever.minnow.android;

import android.os.Bundle;
import io.github.raiven4ever.minnow.android.TrainingController.*;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.Optional;
import java.util.function.Consumer;

// Selection, promotion and preview state live for one exercise.
public abstract class GameBoard {
    private final Consumer<State> publish;
    private Optional<Chess.Move> promotion = Optional.empty();
    Optional<Chess.Move> pending = Optional.empty();
    Optional<Action> action = Optional.empty();
    Survival session;
    Position position;
    int selected = -1;
    String status;

    GameBoard(Survival session, Consumer<State> publish) {
        this.session = session;
        this.publish = publish;
    }

    void save(Bundle state) {
        state.putBoolean("playing", session.outcome() == null);
        pending.ifPresent(move -> {
            state.putLong("exercise", session.id());
            state.putString("line", session.line());
            state.putString("move", move.uci());
        });
    }

    abstract void submit(Chess.Move move);
    abstract boolean busy();

    public void promote(int index) {
        Chess.Move move = promotion.orElse(null);
        if (move == null) return;
        promotion = Optional.empty();
        if (index < 0) emit();
        else {
            String pieces = session.board().isWhiteToMove() ? "QRBN" : "qrbn";
            submit(new Chess.Move(move.from(), move.to(), pieces.charAt(index)));
        }
    }

    public void tap(int square) {
        if (busy() || pending.isPresent() || session.phase() != Survival.Phase.PLAYER) return;
        Chess c = session.board();
        Chess.Move move = findMove(c, square);
        if (move == null) select(c, square);
        else if (move.promotion() == Chess.EMPTY) submit(move);
        else {
            promotion = Optional.of(move);
            emit();
        }
    }

    private Chess.Move findMove(Chess c, int square) {
        for (Chess.Move m : c.legal())
            if (m.from() == selected && m.to() == square) return m;
        return null;
    }

    private void select(Chess c, int square) {
        char piece = c.getBoard().charAt(square);
        selected = square != selected && piece != '.' && Character.isUpperCase(piece) == c.isWhiteToMove() ? square : -1;
        showBoard();
    }

    final void showBoard() {
        Chess c = session.board();
        if (pending.isPresent()) c = c.play(pending.get());
        long targets = 0;
        if (selected >= 0) for (Chess.Move m : c.legal())
            if (m.from() == selected) targets |= 1L << m.to();
        Chess.Move last = session.line().isEmpty() && !pending.isPresent() ? null : c.getLastMove();
        position = new Position(c.getBoard(), session.start().isWhiteToMove(), selected, targets, last, session.recommendation());
        emit();
    }

    final void setStatus(String text) {
        status = text;
        emit();
    }

    final void emit() {
        publish.accept(new Playing(session, position, status, pending.isPresent(), promotion.isPresent(), action.orElse(null)));
    }
}
