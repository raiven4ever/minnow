package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.Optional;
import java.util.function.Consumer;

/** Leaving the current line always pauses automated play on both sides. */
public abstract class StudyNavigation {
    Optional<AnalysisSession> session = Optional.empty();
    StudyOptions options;

    StudyNavigation() {}

    abstract void refresh(String error);

    final StudyBoard board = new StudyBoard();

    boolean isActive() { return session.isPresent(); }

    public Chess getPosition() { return session.get().getPosition(); }
    StudyOptions.Role getResponder() { return getPosition().isWhiteToMove() ? options.white() : options.black(); }

    public void first() { navigate(AnalysisSession::first); }
    public void previous() { navigate(AnalysisSession::previous); }
    public void next() { navigate(AnalysisSession::next); }
    public void last() { navigate(AnalysisSession::last); }
    public void restore() { navigate(AnalysisSession::restore); }
    public void switchTurn() { navigate(AnalysisSession::switchTurn); }
    public void stopReplies() { navigate(line -> {}); }

    void navigate(Consumer<AnalysisSession> action) {
        if (!isActive()) return;
        options = options.stop();
        String error = "";
        try {
            action.accept(session.get());
        } catch (IllegalStateException invalid) {
            error = invalid.getMessage();
        }
        refresh(error);
    }
}
