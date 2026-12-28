package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.Optional;
import java.util.function.Consumer;

/** Analysis timeline and optional responders, independent of the Survival attempt. */
public final class StudyController extends StudyNavigation {
    public record Navigation(boolean canPrevious, boolean canNext, String returnLabel) {}
    public record Study(TrainingController.Position position, boolean whiteToMove, boolean promoting,
            String notation, String evaluation, String error, Navigation navigation,
            StudyOptions options) implements TrainingController.State {}

    private final Consumer<TrainingController.State> publish;
    private final StudySearch search;
    private final Bots bots;
    private final StudyBoard board = new StudyBoard();

    StudyController(Engines engines, Bots bots, Consumer<TrainingController.State> publish) {
        this.bots = bots;
        search = new StudySearch(engines, this::emit, this::submit);
        this.publish = publish;
    }

    void open(AnalysisSession initial, boolean whiteAtBottom) {
        session = Optional.of(initial);
        board.orient(whiteAtBottom);
        var analyst = bots.selected(Bots.Use.ANALYST);
        if (getPosition().isRandom() && analyst.maia()) analyst = bots.selected(Bots.Use.EVALUATION);
        options = StudyOptions.initial(analyst);
        stopReplies();
    }

    void close() {
        search.cancel();
        session = Optional.empty();
    }

    public boolean getWhiteAtBottom() { return board.isWhiteAtBottom(); }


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
        bots.select(Bots.Use.ANALYST, settings.analyst().bot().id());
        options = settings;
        retry();
    }

    void refreshProfiles() {
        if (!active()) return;
        StudyOptions next = options.resolve(bots, getPosition().isRandom());
        if (!next.equals(options)) {
            options = next;
            retry();
        }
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
