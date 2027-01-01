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
    final StudySearch search;
    String origin = "";
    private final Bots bots;
    StudyController(Engines engines, Bots bots, Consumer<TrainingController.State> publish) {
        this.bots = bots;
        search = new StudySearch(engines, bots, this::emit, this::submit);
        this.publish = publish;
    }

    void open(AnalysisSession initial, boolean whiteAtBottom) {
        search.cancel();
        session = Optional.of(initial);
        board.orient(whiteAtBottom);
        var analyst = bots.selected(Bots.Use.ANALYST);
        if (getPosition().isRandom() && analyst.maia()) analyst = bots.selected(Bots.Use.EVALUATION);
        options = StudyOptions.initial(analyst);
        search.reset(initial, analyst);
        stopReplies();
    }

    void close() {
        origin = "";
        search.cancel();
        if (search.data != null) search.data.clear();
        session = Optional.empty();
    }

    public boolean getWhiteAtBottom() { return board.isWhiteAtBottom(); }


    void setForeground(boolean visible) {
        search.setForeground(visible, () -> {
            if (isActive()) search.analyze(session.get(), options, search.error);
        });
    }

    public void tap(int square) {
        if (isActive() && getResponder().manual()) submit(board.tap(getPosition(), square));
    }

    public void promote(int index) {
        if (isActive() && board.promoting()) submit(board.promote(getPosition(), index));
    }

    private void submit(Chess.Move move) {
        if (move == null) emit();
        else {
            session.get().play(move);
            refresh("");
        }
    }

    public void configure(StudyOptions settings) {
        bots.select(Bots.Use.ANALYST, settings.analyst().bot().id());
        options = settings;
        refresh("");
    }

    void refreshProfiles() {
        if (!isActive()) return;
        StudyOptions next = options.resolve(bots, getPosition().isRandom());
        if (!next.equals(options)) {
            options = next;
            refresh("");
        }
    }

    @Override void refresh(String error) {
        if (!isActive()) return;
        board.clear();
        search.analyze(session.get(), options, error);
    }

    void review() {
        options = options.stop();
        board.clear();
        search.review(session.orElseThrow(), options);
    }

    void emit() {
        AnalysisSession line = session.get();
        Navigation nav = new Navigation(line.getIndex() > 0, line.getIndex() < line.getLastIndex(),
                line.getReturnLabel());
        publish.accept(new Study(board.snapshot(getPosition()), getPosition().isWhiteToMove(), board.promoting(),
                line.notation(), search.evaluation, search.error, nav, options));
    }
}
