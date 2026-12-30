package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.training.PlayerEngine;
import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Optional;

/** Yield the serial engine/database worker between plies. Navigation invalidates queued ticks. */
final class TrainingIdle {
    private static final int RETRY = 60_000, INTERVAL = 350, BURST = 480;
    private final Practice practice;
    private final Store store;
    private final Platform context;
    private final AtomicReference<PlayerEngine> preparing = new AtomicReference<>();
    private final AtomicInteger epoch = new AtomicInteger();
    private final AtomicBoolean visible = new AtomicBoolean();
    private Optional<Runnable> changed = Optional.empty();
    private boolean generate;
    private Optional<SelfPlay> match = Optional.empty();
    private int budget;

    TrainingIdle(Practice practice) {
        this.practice = practice;
        context = practice.parent.context;
        store = practice.store;
    }

    void foreground(boolean shown) {
        if (visible.getAndSet(shown) == shown) return;
        if (!shown) interrupt();
        else if (changed.isPresent()) schedule(epoch.get(), INTERVAL);
    }

    void pause() {
        changed = Optional.empty();
        interrupt();
    }

    private void interrupt() {
        epoch.incrementAndGet();
        Optional.ofNullable(preparing.getAndSet(null)).ifPresent(PlayerEngine::cancel);
    }

    void begin(boolean replenish, Runnable update) {
        pause();
        generate = replenish;
        changed = Optional.of(update);
        if (visible.get()) schedule(epoch.get(), INTERVAL);
    }

    private void schedule(int ticket, int delay) {
        context.postDelayed(() -> {
            if (epoch.get() == ticket && visible.get()) TrainingJobs.WORKER.execute(() -> tick(ticket));
        }, delay);
    }

    private void tick(int ticket) {
        if (epoch.get() != ticket || !visible.get()) return;
        Thread worker = Thread.currentThread();
        int priority = worker.getPriority();
        try {
            worker.setPriority(Thread.MIN_PRIORITY);
            int delay = work(ticket);
            if (ticket == epoch.get()) schedule(ticket, delay);
        } catch (CancellationException interrupted) {
            Platform.debug("Minnow", "Idle work preempted");
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException problem) {
            Platform.error("Minnow", "Training material will retry", problem);
            if (ticket == epoch.get()) schedule(ticket, RETRY);
        } finally {
            worker.setPriority(priority);
        }
    }

    private int work(int ticket) throws IOException {
        Mistakes.Task pending = store.mistakes.next(System.currentTimeMillis());
        if (pending != null) {
            enroll(ticket, pending);
            return INTERVAL;
        }
        if (!generate || !TrainingSettings.allowed(store.queue.options, context)) return RETRY;
        if (budget >= BURST) {
            budget = 0;
            return RETRY;
        }
        return replenish(ticket);
    }

    private int replenish(int ticket) throws IOException {
        if (match.isEmpty()) match = Optional.of(new SelfPlay(store, SelfPlay.engines(practice.engines)));
        if (match.get().contributed(null, () -> ticket == epoch.get())) return INTERVAL;
        if (!store.pool(GamePhase.MIDDLEGAME).needsMaterial() && !store.pool(GamePhase.ENDGAME).needsMaterial())
            return RETRY;
        budget++;
        if (!match.get().step(() -> ticket == epoch.get(), null)) match = Optional.empty();
        return INTERVAL;
    }

    private void enroll(int ticket, Mistakes.Task task) {
        try {
            var deck = new DeckStore(store);
            Chess board = Chess.parse(task.fen());
            if (!deck.linked(task.key(), 0)) {
                String answer = prepare(ticket, board);
                deck.enroll(task.key(), task.fen(), board.isWhiteToMove(), answer, 0);
            }
            store.mistakes.finish(task.key(), "");
        } catch (IOException | IllegalArgumentException | IllegalStateException failure) {
            if (ticket != epoch.get()) return;
            store.mistakes.failed(task, System.currentTimeMillis());
            Platform.error("Minnow", "Recall enrollment deferred", failure);
        }
        context.postDelayed(() -> {
            if (ticket == epoch.get() && changed.isPresent()) changed.get().run();
        }, 0);
    }

    private String prepare(int ticket, Chess board) throws IOException {
        try (PlayerEngine engine = new PlayerEngine(practice.executable("patricia"))) {
            preparing.set(engine);
            SelfPlay.require(() -> ticket == epoch.get());
            return engine.prepare(board, practice.bots.selected(Bots.Use.RECALL)).snapshot();
        } finally {
            preparing.set(null);
        }
    }
}
