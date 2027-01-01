package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.io.IOException;
import io.github.raiven4ever.minnow.engine.Evaluation;
import static io.github.raiven4ever.minnow.session.PhaseCheck.check;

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

    static void background(Platform host) throws IOException {
        var controller = new TrainingController(host, ignored -> {}, new Store(host, null));
        try {
            enrollment(controller, controller.practice.store);
        } finally {
            controller.close();
        }
    }

    private static void enrollment(TrainingController controller, Store store) throws IOException {
        var root = new Chess();
        var board = root.play(root.resolve("e4"));
        store.mistakes.capture(board, Evaluation.Grade.Mistake, null);
        var deck = new DeckStore(store).load();
        check(deck.cards().size() == 1, "one immediate card");
        var card = deck.cards().get(0);
        check(card.fen().equals(board.fen()) && !card.bottom(), "black to move");
        check(card.origin().equals("OPENING"), "phase destination");
        check(store.mistakes.state(board).equals("added"), "feedback");
        var library = new Library(store);
        var raw = "[White \"A\"]\n[Black \"B\"]\n1. e4 e5 2. Nf3 Nc6 *";
        long id = library.add(true, raw, "test", "", 0);
        var selection = java.util.List.of(library.load().find(id));
        var enroll = new Enrollment(controller.practice, new DeckStore(store));
        check(enroll.add(selection, Enrollment.Sides.BLACK, "", 0, java.util.List.of("GAMES")) == 1, "black only, duplicate");
        check(enroll.add(selection, Enrollment.Sides.WHITE, "", 0, java.util.List.of("GAMES")) == 3, "white only");
        check(enroll.add(selection, Enrollment.Sides.BOTH, "", 0, java.util.List.of("GAMES")) == 0, "both deduped");
        try (var engines = new Engines(controller.context)) {
            var source = SelfPlay.engines(engines);
            check(root.legal().contains(source.move(root, () -> true)), "stochastic Maia move");
            check(!source.evaluate(root).mate(), "Stockfish admission evaluation");
        }
    }

    void run() {
        try {
            opponentFirst();
            enrollBlunder();
        } finally {
            controller.close();
        }
    }

    private void opponentFirst() {
        host.postDelayed(() -> {
            controller.setForeground(true);
            controller.playback.startPhase(GamePhase.OPENING, Survival.Color.BLACK);
        }, 0);
        var first = await(Survival.Phase.PLAYER);
        if (first.position().white() || first.session().board().isWhiteToMove() || first.session().line().isEmpty())
            throw new AssertionError("Opponent did not start as White");
    }

    private void enrollBlunder() {
        Chess before = Survival.replay(new Chess(), "f2f3 e7e5");
        host.postDelayed(() -> controller.attempts.standalone(before), 0);
        await(Survival.Phase.PLAYER);
        host.postDelayed(() -> controller.game().submit(before.resolve("g4")), 0);
        var review = await(Survival.Phase.REVIEW);
        if (!before.fen().equals(review.session().board().fen())) throw new AssertionError("Review changed position");
        var mistakes = controller.practice.store.mistakes;
        if (!"added".equals(mistakes.state(before))) throw new AssertionError("Failed to enroll g4");
        var cards = new DeckStore(controller.practice.store).load().cards();
        if (cards.size() != 1 || !cards.get(0).fen().equals(before.fen())) throw new AssertionError("Wrong puzzle");
    }

    private TrainingController.Playing await(Survival.Phase phase) {
        try {
            while (true) {
                var playing = events.poll(35, TimeUnit.SECONDS);
                if (playing == null) throw new AssertionError("No controller response while waiting for " + phase);
                if (playing.retry()) throw new AssertionError("Engine error during " + phase + " " + playing.status());
                if (playing.session().phase() == phase) return playing;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }
}
