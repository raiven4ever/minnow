package io.github.raiven4ever.minnow.sdk;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/** Only the newest complete load may publish. Failed loads keep the previous snapshot. */
public final class FeatureHost implements AutoCloseable {
    public interface Source { InputStream open() throws IOException; }

    private final AtomicInteger generation = new AtomicInteger();
    private final ReentrantLock lifecycle = new ReentrantLock();
    private final Executor worker;
    private final Executor main;
    private final FeatureBundle.Interpreter interpreter;
    private final Consumer<FeatureBundle> publish;
    private final Consumer<String> error;

    public FeatureHost(Executor worker, Executor main, FeatureBundle.Interpreter interpreter,
                       Consumer<FeatureBundle> publish, Consumer<String> error) {
        this.worker = worker;
        this.main = main;
        this.interpreter = interpreter;
        this.publish = publish;
        this.error = error;
    }

    public void load(Source source) {
        lifecycle.lock();
        try {
            if (generation.get() >= 0) enqueue(source, generation.incrementAndGet());
        } finally {
            lifecycle.unlock();
        }
    }

    private void enqueue(Source source, int ticket) {
        worker.execute(() -> {
            if (generation.get() != ticket) return;
            try {
                FeatureBundle bundle = FeatureBundle.load(source.open(), interpreter);
                main.execute(() -> {
                    if (generation.get() == ticket) publish.accept(bundle);
                });
            } catch (IOException | LinkageError problem) {
                main.execute(() -> {
                    if (generation.get() == ticket) error.accept(problem.toString());
                });
            }
        });
    }

    @Override public void close() {
        lifecycle.lock();
        try {
            generation.set(-1);
        } finally {
            lifecycle.unlock();
        }
    }
}
