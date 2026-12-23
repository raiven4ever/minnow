package io.github.raiven4ever.minnow.android;

import android.os.Handler;
import android.os.Looper;
import io.github.raiven4ever.minnow.engine.Analysis;
import java.io.IOException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

// The serial worker owns Stockfish and the database. Only the current generation
// may publish callbacks, even when a page changes during a running search.
final class TrainingJobs {
    interface Task<T> { T run(int ticket) throws IOException; }
    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private static final Executor PREDICTION = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger generation = new AtomicInteger();
    private final Consumer<Throwable> failed;
    private final AtomicBoolean running = new AtomicBoolean();

    TrainingJobs(Consumer<Throwable> failed) {
        this.failed = failed;
    }

    boolean busy() { return running.get(); }

    boolean current(int ticket) { return generation.get() == ticket; }

    void invalidate() {
        generation.incrementAndGet();
        main.removeCallbacksAndMessages(null);
        running.set(false);
    }

    void close(Engines engines, Store store) {
        invalidate();
        WORKER.execute(() -> { engines.close(); store.close(); });
    }

    void prepare(Analysis analysis) {
        analysis.start(WORKER, PREDICTION);
    }

    void later(Runnable action, long delay) {
        int ticket = generation.get();
        main.postDelayed(() -> {
            if (current(ticket)) action.run();
        }, delay);
    }

    void post(int ticket, Runnable action) {
        main.post(() -> {
            if (current(ticket)) action.run();
        });
    }

    <T> void work(Task<T> task, Consumer<T> done) {
        running.set(true);
        int ticket = generation.incrementAndGet();
        FutureTask<T> future = new FutureTask<>(() -> task.run(ticket));
        WORKER.execute(() -> {
            if (!current(ticket)) return;
            future.run();
            post(ticket, () -> deliver(future, done));
        });
    }

    // Only completed tasks are posted, so get() never blocks the main thread.
    private <T> void deliver(FutureTask<T> future, Consumer<T> done) {
        running.set(false);
        try {
            done.accept(future.get());
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Error fatal) throw fatal;
            failed.accept(cause);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            failed.accept(interrupted);
        }
    }
}
