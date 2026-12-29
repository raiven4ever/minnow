package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.android.Mobile;

import android.app.Instrumentation;
import android.content.Context;
import io.github.raiven4ever.minnow.sdk.FeatureBundle;
import java.util.List;
import java.util.Map;
import io.github.raiven4ever.minnow.session.TrainingController.Playing;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Exercises;
import io.github.raiven4ever.minnow.training.Survival;
import java.io.IOException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Drive the completion button through the real controller, with an isolated training queue. */
final class SurvivalCompletionCheck {
    private static final String NEXT_LABEL = "Next position";
    private static final String HOME = "Home";
    private static final String MATE = "Qg7#";
    private static final ExerciseSetup GLOBAL = ExerciseSetup.parse("WHITE", "");
    private static final String FEN = "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1";
    private static final String GAME = "[White \"Dana\"]\n[Black \"Lee\"]\n1. e4 e5 2. Nf3 Nc6 *";
    private final BlockingQueue<Playing> states = new LinkedBlockingQueue<>();
    private final Instrumentation runner;
    private final TrainingController controller;
    private final Store store;
    private final Workspace workspace;
    private Workspace.Frame frame;

    SurvivalCompletionCheck(Instrumentation runner, GameSettings settings) {
        this.runner = runner;
        Context context = runner.getTargetContext();
        store = new Store(new Mobile(context), null, settings);
        controller = new TrainingController(new Mobile(context), this::update, store);
        workspace = new Workspace(new Bindings(controller, false), FeatureBundle::open,
                value -> frame = value, error -> { throw new IllegalStateException(error); });
    }

    private void update(TrainingController.State state) {
        workspace.update(state);
        if (state instanceof Playing p && !p.grading()
                && (p.remaining() >= 0 || p.session().phase() == Survival.Phase.PLAYER)) states.add(p);
    }

    void run() throws IOException {
        try (var archive = runner.getTargetContext().getAssets().open("features.zip")) {
            System.loadLibrary("minnow");
            var bundle = FeatureBundle.load(archive);
            runner.runOnMainSync(() -> workspace.load(bundle));
            Library library = new Library(store);
            long position = library.add(false, FEN, "Mate", "", 0);
            long queued = store.training.resumeItem(position, true).id();
            long game = library.add(true, GAME, "Opening", "", 0);
            Pgn pgn = new Pgn(GAME);
            store.training.train(game, pgn, true, Exercises.analyze(pgn, true, (board, move) ->
                    new Evaluation(move, new Evaluation.Score(false, 0), new Evaluation.Score(false, -500),
                            Evaluation.Grade.Blunder, 0), (i, n) -> {}));
            store.getWritableDatabase().execSQL("UPDATE exercises SET target=1");
            Library.Item opening = item(library, game);
            runner.runOnMainSync(() -> controller.startItem(opening, true, GLOBAL));
            finish("e4", NEXT_LABEL);
            next();
            finish("Nf3", NEXT_LABEL);
            if (button("Play again") <= 0) throw new IllegalStateException("Missing game replay");
            next();
            if (finish(MATE, HOME) != queued || store.pending() != 0)
                throw new IllegalStateException("Next skipped or duplicated an exercise");
            standalone(library, item(library, position));
            runner.runOnMainSync(() -> controller.startItem(opening, true, GLOBAL));
            var replay = await().session();
            if (!replay.start().fen().equals(pgn.getPositions().get(0).fen()) || replay.streak() != 0)
                throw new IllegalStateException("Completed game did not restart from Library");
        } finally {
            runner.runOnMainSync(() -> {
                workspace.close();
                controller.close();
            });
        }
    }

    private void standalone(Library library, Library.Item mate) {
        long other = library.add(false, FEN, "Another mate", "", 0);
        long queued = store.training.resumeItem(other, true).id();
        runner.runOnMainSync(() -> controller.startItem(mate, true, GLOBAL));
        finish(MATE, NEXT_LABEL);
        next();
        if (finish(MATE, HOME) != queued || store.pending() != 0)
            throw new IllegalStateException("Next restarted the completed position");
        runner.runOnMainSync(() -> controller.startItem(mate, true, GLOBAL));
        finish(MATE, "Return to library");
    }

    private static Library.Item item(Library library, long id) {
        return library.load().items().stream().filter(row -> row.id() == id).findFirst().orElseThrow();
    }

    private void next() {
        runner.runOnMainSync(() -> workspace.send(button(NEXT_LABEL), null));
    }

    private long finish(String san, String expected) {
        Survival attempt = await().session();
        var move = attempt.board().resolve(san);
        runner.runOnMainSync(() -> controller.game().submit(move));
        Playing result = await();
        if (result.session().phase() != Survival.Phase.COMPLETE || button(expected) <= 0)
            throw new IllegalStateException("Expected " + expected + " after " + san);
        return attempt.id();
    }

    private int button(String expected) {
        for (Object child : (List<?>) frame.data().get("children")) {
            Map<?, ?> node = (Map<?, ?>) child;
            if ("command".equals(node.get("kind")) && expected.equals(node.get("text")))
                return ((Number) node.get("event")).intValue();
        }
        return 0;
    }

    private Playing await() {
        try {
            Playing state = states.poll(20, TimeUnit.SECONDS);
            if (state == null) throw new IllegalStateException("Timed out waiting for Survival");
            return state;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }
}
