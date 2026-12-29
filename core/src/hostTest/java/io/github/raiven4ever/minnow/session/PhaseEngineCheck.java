package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Exercise the real controller without an Activity, foreground window or user profile. */
final class PhaseEngineCheck {
    private final LinkedBlockingQueue<TrainingController.Playing> events = new LinkedBlockingQueue<>();
    private final TrainingController controller;
    private final Platform host;

    PhaseEngineCheck(Platform host) {
        this.host = host;
        controller = new TrainingController(host, state -> {
            if (state instanceof TrainingController.Playing playing && !playing.grading()) events.add(playing);
        }, new Store(host, null));
    }

    void run() {
        try {
            host.postDelayed(() -> {
                controller.setForeground(true);
                controller.playback.startPhase(GamePhase.OPENING, Survival.Color.BLACK);
            }, 0);
            var first = await(Survival.Phase.PLAYER);
            if (first.position().white() || first.session().board().isWhiteToMove() || first.session().line().isEmpty())
                throw new AssertionError("Opponent did not start as White");
            Chess before = Survival.replay(new Chess(), "f2f3 e7e5");
            host.postDelayed(() -> controller.attempts.standalone(before), 0);
            await(Survival.Phase.PLAYER);
            host.postDelayed(() -> controller.game().submit(before.resolve("g4")), 0);
            var review = await(Survival.Phase.REVIEW);
            if (!before.fen().equals(review.session().board().fen())) throw new AssertionError("Review changed position");
            var mistakes = controller.practice.store.mistakes;
            while ("pending".equals(mistakes.state(before))) await(Survival.Phase.REVIEW);
            if (!"added".equals(mistakes.state(before))) throw new AssertionError("Failed to enroll g4");
            var cards = new DeckStore(controller.practice.store).load().cards();
            if (cards.size() != 1 || !cards.get(0).fen().equals(before.fen())) throw new AssertionError("Wrong puzzle");
        } finally {
            controller.close();
        }
    }

    private TrainingController.Playing await(Survival.Phase phase) {
        try {
            while (true) {
                var playing = events.poll(35, TimeUnit.SECONDS);
                if (playing == null || playing.retry()) throw new AssertionError("Expected turn " + phase);
                if (playing.session().phase() == phase) return playing;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }
}
