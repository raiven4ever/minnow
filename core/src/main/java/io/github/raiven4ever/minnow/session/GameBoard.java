package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.TrainingController.*;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.Optional;
import java.util.function.Consumer;

// Selection, promotion and preview state live for one exercise.
public abstract class GameBoard {
    private final Consumer<State> publish;
    private final StudyBoard input = new StudyBoard();
    Optional<Chess.Move> pending = Optional.empty();
    boolean checking, retry, lastInGame;
    int remaining = -1;
    Survival session;
    Position position;
    String status;

    GameBoard(Survival session, Consumer<State> publish) {
        this.session = session;
        input.orient(session.start().isWhiteToMove());
        this.publish = publish;
    }

    void save(SavedState state) {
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
        if (!input.promoting()) return;
        Chess.Move move = input.promote(session.board(), index);
        if (move == null) emit();
        else submit(move);
    }

    public void tap(int square) {
        if (busy() || pending.isPresent() || session.phase() != Survival.Phase.PLAYER) return;
        Chess.Move move = input.tap(session.board(), square);
        if (move == null) showBoard();
        else submit(move);
    }

    final void showBoard() {
        Chess board = session.board();
        if (pending.isPresent()) {
            input.clear();
            board = board.play(pending.get());
        }
        Chess.Move last = session.line().isEmpty() && !pending.isPresent() ? null : board.getLastMove();
        position = input.snapshot(board, last, session.recommendation());
        emit();
    }

    final void emit() {
        publish.accept(new Playing(session, position, status, pending.isPresent(), input.promoting(), checking, retry, remaining, lastInGame));
    }
}
