package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** One fetch at a time. Only short staging writes and the final swap run on the store worker. */
final class LinkRefresh {
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private final AtomicReference<LinkCache.Link> active = new AtomicReference<>();
    private final Store store;
    private final Platform host;
    private final AtomicReference<Optional<Future<?>>> running = new AtomicReference<>(Optional.empty());
    private final Map<String,Long> retryAfter = new ConcurrentHashMap<>();

    LinkRefresh(Platform host, Store store) { this.host = host; this.store = store; }

    void cancel() {
        active.set(null);
        running.getAndSet(Optional.empty()).ifPresent(job -> job.cancel(true));
    }

    long current() { return Optional.ofNullable(active.get()).map(LinkCache.Link::id).orElse(0L); }

    boolean available(String kind) {
        return System.currentTimeMillis() >= retryAfter.getOrDefault(kind, 0L);
    }

    void start(long id) {
        if (current() != 0) return;
        long start = System.currentTimeMillis();
        var link = LinkCache.begin(store.getWritableDatabase(), id);
        if (!available(link.source().type())) throw new IllegalArgumentException("Please wait a minute before refreshing this source.");
        active.set(link);
        running.set(Optional.of(NETWORK.submit(() -> refresh(link, start))));
    }

    private void failed(LinkCache.Link link, String reason) {
        if (!link.equals(active.get())) return;
        retryAfter.put(link.source().type(), System.currentTimeMillis() + 60_000);
        TrainingJobs.WORKER.execute(() -> {
            if (link.equals(active.get())) store.getWritableDatabase().execSQL("UPDATE links SET status=? WHERE id=?",
                    reason + " Cached games retained.", link.id());
        });
    }

    private void refresh(LinkCache.Link link, long start) {
        var sink = new Staging(link);
        try {
            var reader = new PublicGames(PublicHttp::request, host.directory(), link.versions(), sink);
            reader.refresh(link.source(), link.since());
            sink.complete(start);
        } catch (IOException | IllegalArgumentException failure) {
            failed(link, failure.getMessage());
        } catch (IllegalStateException | SecurityException | com.google.gson.JsonParseException |
                java.io.UncheckedIOException | UnsupportedOperationException failure) {
            failed(link, "Could not read this source.");
        } finally {
            TrainingJobs.WORKER.execute(() -> active.compareAndSet(link, null));
        }
    }

    private final class Staging implements PublicGames.Sink {
        private final LinkCache.Link link;
        private final Map<String,String> versions = new ConcurrentHashMap<>();
        private final Set<String> retained = new HashSet<>();
        private static final int BATCH = 64;
        private final AtomicInteger skipped = new AtomicInteger();
        private final AtomicInteger parsed = new AtomicInteger();
        Staging(LinkCache.Link link) { this.link = link; }

        @Override public void keep(String path) {
            versions.put(path, link.versions().get(path));
            retained.add(path);
        }

        @Override public void replace(String path, String version, List<String> games, boolean incremental) {
            if (incremental) retained.add(path);
            versions.put(path, version);
            List<LinkCache.Row> batch = new ArrayList<>();
            for (String raw : games) {
                check();
                try {
                    batch.add(LinkCache.Row.parse(path, raw));
                    parsed.incrementAndGet();
                } catch (IllegalArgumentException unsupported) {
                    skipped.incrementAndGet();
                }
                if (batch.size() == BATCH) flush(batch);
            }
            if (!batch.isEmpty()) flush(batch);
        }

        private void check() {
            SelfPlay.require(() -> link.equals(active.get()) && !Thread.currentThread().isInterrupted());
        }

        private void flush(List<LinkCache.Row> batch) {
            write(db -> LinkCache.stage(db, batch));
            batch.clear();
        }

        private void write(java.util.function.Consumer<Database> action) {
            check();
            var future = new FutureTask<Void>(() -> {
                check();
                store.transaction(action);
                return null;
            });
            TrainingJobs.WORKER.execute(future);
            try {
                future.get();
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
                throw new CancellationException();
            } catch (ExecutionException failure) {
                throw new IllegalStateException(failure.getCause());
            }
        }

        void complete(long start) {
            if (skipped.get() > 0 && parsed.get() == 0) throw new IllegalArgumentException("No valid games in the update.");
            String message = skipped.get() == 0 ? "Up to date" : "Skipped " + skipped + " unsupported games";
            write(db -> LinkCache.finish(db, link, versions, retained, start, message));
        }
    }
}
