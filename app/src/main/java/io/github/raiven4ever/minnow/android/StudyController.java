package io.github.raiven4ever.minnow.android;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.Optional;
import java.util.function.Consumer;

/** Main-thread navigation and optional responders, independent of the Survival attempt. */
public final class StudyController extends StudyNavigation {
    public record Navigation(boolean canPrevious, boolean canNext, String returnLabel) {}
    public record Study(TrainingController.Position position, boolean whiteToMove, boolean promoting,
            String notation, String evaluation, String error, Navigation navigation,
            StudyOptions options) implements TrainingController.State {}

    private final Consumer<TrainingController.State> publish;
    private final StudySearch search;
    private final StudyBoard board = new StudyBoard();
    private Optional<Runnable> exit = Optional.empty();

    StudyController(Engines engines, String executable, Consumer<TrainingController.State> publish) {
        search = new StudySearch(engines, executable, this::emit, this::submit);
        this.publish = publish;
    }

    void open(AnalysisSession initial, boolean whiteAtBottom, Runnable onExit) {
        session = Optional.of(initial);
        exit = Optional.of(onExit);
        board.orient(whiteAtBottom);
        stopReplies();
    }

    void close() {
        search.cancel();
        session = Optional.empty();
        exit = Optional.empty();
    }

    public boolean getWhiteAtBottom() { return board.isWhiteAtBottom(); }


    public void back() {
        exit.ifPresent(returnTo -> {
            close();
            returnTo.run();
        });
    }

    void setForeground(boolean visible) {
        search.setForeground(visible, () -> {
            if (active()) search.analyze(getPosition(), options, search.error);
        });
    }

    public void tap(int square) {
        if (active() && getResponder().manual()) submit(board.tap(getPosition(), square));
    }

    public void promote(int index) {
        if (active() && board.promoting()) submit(board.promote(getPosition(), index));
    }

    private void submit(Chess.Move move) {
        if (move == null) emit();
        else {
            session.get().play(move);
            retry();
        }
    }

    public void configure(StudyOptions settings) {
        options = settings;
        retry();
    }

    public void retry() { refresh(""); }

    @Override void refresh(String error) {
        if (!active()) return;
        board.clear();
        search.analyze(getPosition(), options, error);
    }

    private void emit() {
        AnalysisSession line = session.get();
        Navigation nav = new Navigation(line.getIndex() > 0, line.getIndex() < line.getLastIndex(),
                line.getReturnLabel());
        publish.accept(new Study(board.snapshot(getPosition()), getPosition().isWhiteToMove(), board.promoting(),
                line.notation(), search.evaluation, search.error, nav, options));
    }
}
