package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.training.PlayerEngine;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Only the owner thread touches the plan and cache. Worker callbacks are tied to one search. */
final class ReviewSearch {
    record Key(long id, long version, String fen, Bot profile) {}
    interface Engine {
        Chess.Move find(Key key, AtomicReference<Runnable> cancel) throws IOException;
    }
    private record Request(Key key, AtomicReference<Runnable> cancel) {}
    private final Executor worker, owner;
    private final Engine engine;
    private final Map<Key, Chess.Move> cache = new ConcurrentHashMap<>();
    private List<Key> order = List.of();
    private Optional<Request> active = Optional.empty();
    private Optional<Consumer<Chess.Move>> callback = Optional.empty();
    static final int LIMIT = 3;

    ReviewSearch(Executor worker, Executor owner, Engine engine) {
        this.worker = worker;
        this.owner = owner;
        this.engine = engine;
    }

    static ReviewSearch create(Practice host) {
        return new ReviewSearch(TrainingJobs.WORKER, run -> host.parent.context.postDelayed(run, 0), (key, cancel) -> {
            var profile = key.profile();
            try (var player = new PlayerEngine(host.executable(profile.engine().executable))) {
                if (!cancel.compareAndSet(null, player::cancel)) throw new IOException("Interrupted");
                return player.play(Chess.parse(key.fen()), profile);
            }
        });
    }

    void plan(List<Key> sequence, Consumer<Chess.Move> ready) {
        order = List.copyOf(sequence.subList(0, Math.min(sequence.size(), LIMIT)));
        cache.keySet().retainAll(order);
        callback = Optional.ofNullable(ready);
        if (ready != null && !order.isEmpty() && cache.containsKey(order.get(0))) {
            callback = Optional.empty();
            ready.accept(cache.get(order.get(0)));
        }
        advance();
    }

    void hold() {
        order = List.of();
        callback = Optional.empty();
        advance();
    }

    void stop() { plan(List.of(), null); }

    private void advance() {
        Key next = order.stream().filter(key -> !cache.containsKey(key)).findFirst().orElse(null);
        if (active.isPresent()) {
            if (active.get().key.equals(next)) return;
            Runnable cancel = active.get().cancel.getAndSet(() -> {});
            if (cancel != null) cancel.run();
            active = Optional.empty();
        }
        if (next == null) return;
        Request request = new Request(next, new AtomicReference<>());
        active = Optional.of(request);
        worker.execute(() -> run(request));
    }

    private void run(Request request) {
        if (request.cancel.get() != null) return;
        try {
            Chess.Move answer = engine.find(request.key, request.cancel);
            owner.execute(() -> complete(request, answer));
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException failure) {
            owner.execute(() -> complete(request, null));
        }
    }

    private void complete(Request request, Chess.Move answer) {
        if (!active.equals(Optional.of(request))) return;
        active = Optional.empty();
        if (answer != null) cache.put(request.key, answer);
        if (request.key.equals(order.get(0)) && callback.isPresent()) {
            var ready = callback.get();
            callback = Optional.empty();
            ready.accept(answer);
        }
        if (answer != null) advance();
    }
}
