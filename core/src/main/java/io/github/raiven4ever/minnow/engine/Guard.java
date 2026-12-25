package io.github.raiven4ever.minnow.engine;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

// Keep state changes and watchdog callbacks under the same reentrant lock.
final class Guard {
    private final ReentrantLock lock = new ReentrantLock();

    void run(Runnable action) {
        lock.lock();
        try {
            action.run();
        } finally {
            lock.unlock();
        }
    }

    <T> T get(Supplier<T> query) {
        lock.lock();
        try {
            return query.get();
        } finally {
            lock.unlock();
        }
    }
}
