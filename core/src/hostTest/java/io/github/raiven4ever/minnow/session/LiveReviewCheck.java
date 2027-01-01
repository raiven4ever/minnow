package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Schedule;
import java.util.concurrent.*;
import static io.github.raiven4ever.minnow.session.PhaseCheck.check;

/** Submit a move before the engine can return to the UI thread. */
final class LiveReviewCheck {
    private LiveReviewCheck() {}

    static void run(Platform host) {
        play(host, "Qh4", true);
        play(host, "a6", false);
    }

    private static void play(Platform host, String san, boolean correct) {
        var board = new Pgn("[White \"A\"]\n[Black \"B\"]\n1. f3 e5 2. g4 *").getPositions().get(3);
        var events = new LinkedBlockingQueue<Practice.Screen>();
        var controller = new TrainingController(host, state -> {
            if (state instanceof Practice.Screen screen && !screen.busy()) events.add(screen);
        }, new Store(host, null));
        var recall = controller.practice.recall;
        try {
            controller.practice.store.mistakes.capture(board, Evaluation.Grade.Blunder, null);
            host.postDelayed(() -> {
                controller.setForeground(true);
                recall.open();
            }, 0);
            await(events, "deck_loaded");
            var move = board.resolve(san);
            host.postDelayed(() -> {
                recall.next();
                recall.actions.tap(move.from());
                recall.actions.tap(move.to());
            }, 0);
            feedback(events, recall, correct);
            if (correct) {
                host.postDelayed(() -> recall.actions.grade(Schedule.Grade.GOOD), 0);
                await(events, "card_drawn");
            }
            check(recall.getDeck().events().size() == 1, "single scheduled review");
            check(recall.getDeck().events().get(0).grade().equals(correct ? "GOOD" : "AGAIN"), "exact grading");
        } finally {
            controller.close();
        }
    }

    private static void feedback(BlockingQueue<Practice.Screen> events, Recall recall, boolean correct) {
        Recall.View view;
        do {
            await(events, "card_drawn");
            view = recall.view();
            check(!view.unavailable(), "live engine failed");
        } while (view.response().isEmpty() || !correct && !view.graded());
        check(view.correct() == correct && view.best().startsWith("Qh4"), "exact engine answer");
        events.clear();
    }

    private static void await(BlockingQueue<Practice.Screen> events, String change) {
        try {
            var screen = events.poll(60, TimeUnit.SECONDS);
            check(screen != null && screen.change().equals(change) && screen.message().isEmpty(), "Recall " + screen);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }
}
