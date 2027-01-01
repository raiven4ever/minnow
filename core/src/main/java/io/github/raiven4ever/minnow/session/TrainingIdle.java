package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.GamePhase;
import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Optional;

/** Yield the serial engine/database worker between plies. Navigation invalidates queued ticks. */
final class TrainingIdle {
    private static final int RETRY = 60_000, INTERVAL = 350, BURST = 480;
    private final Practice practice;
    private final Store store;
    private final Platform context;
    private final AtomicInteger epoch = new AtomicInteger();
    private final AtomicBoolean visible = new AtomicBoolean();
    private final AtomicBoolean enabled = new AtomicBoolean();
    private Optional<SelfPlay> match = Optional.empty();
    private int budget;
    private int matchTicket;
    private GamePhase target = GamePhase.MIDDLEGAME;

    TrainingIdle(Practice practice) {
        this.practice = practice;
        context = practice.parent.context;
        store = practice.store;
    }

    void foreground(boolean shown) {
        if (visible.getAndSet(shown) == shown) return;
        if (!shown) interrupt();
        else if (enabled.get()) schedule(epoch.get(), INTERVAL);
    }

    void pause() {
        enabled.set(false);
        interrupt();
    }

    private void interrupt() {
        epoch.incrementAndGet();
    }

    void begin() {
        pause();
        enabled.set(true);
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
        if (!enabled.get()) return RETRY;
        if (budget >= BURST) {
            budget = 0;
            return RETRY;
        }
        return replenish(ticket);
    }

    private boolean allowed(GamePhase phase) {
        Object saved = CatalogApi.read(store.workspace, "config/" + phase.name());
        if (!(saved instanceof java.util.Map<?,?> config)) return TrainingSettings.allowed(store.queue.options, context);
        return !Boolean.FALSE.equals(config.get("generate")) && (Boolean.FALSE.equals(config.get("charging")) || context.charging());
    }

    private Optional<SelfPlay> prepare(GamePhase phase, int ticket) throws IOException {
        if (!allowed(phase)) return Optional.empty();
        var config = Generation.defaults(store, practice.bots, phase);
        var pool = new PhasePool(store.getWritableDatabase(), phase, store.pool(phase).rules, config.key());
        if (!pool.needsMaterial()) return Optional.empty();
        var game = SelfPlay.configured(store, practice.engines, config,
                target -> allowed(target) && Generation.defaults(store, practice.bots, target).key().equals(config.key()));
        if (config.key().isEmpty() && game.contributed(phase, () -> ticket == epoch.get())) return Optional.empty();
        if (io.github.raiven4ever.minnow.chess.GameLine.phase(config.start()) == phase) {
            game.admit(pool, config.start(), PhasePool.Origin.GENERATED, () -> ticket == epoch.get());
            return Optional.empty();
        }
        target = phase;
        return Optional.of(game);
    }

    private int replenish(int ticket) throws IOException {
        if (matchTicket != ticket || !allowed(target)) {
            match = Optional.empty();
            matchTicket = ticket;
        }
        if (match.isEmpty()) {
            match = prepare(GamePhase.MIDDLEGAME, ticket);
            if (match.isEmpty()) match = prepare(GamePhase.ENDGAME, ticket);
        }
        if (match.isEmpty()) return RETRY;
        budget++;
        if (!match.get().step(() -> ticket == epoch.get(), null)) match = Optional.empty();
        return INTERVAL;
    }
}
