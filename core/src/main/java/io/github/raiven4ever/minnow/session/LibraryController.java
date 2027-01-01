package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class LibraryController {
    public record Screen(Library.Data data, String message, String input, long match, long opened,
                         boolean busy) implements TrainingController.State {
        public static String preview(boolean game, String raw) {
            try {
                return LibraryEntry.parse(game, Document.checked(raw)).fen();
            } catch (IllegalArgumentException invalid) {
                return "";
            }
        }

        public static String describe(Library.Item item) {
            if (item.deleted() > 0) {
                long days = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - item.deleted());
                return Math.max(0, 30 - days) + " days left";
            }
            if (!item.game()) return Chess.parse(item.fen()).isWhiteToMove() ? "White to move" : "Black to move";
            int moves = item.moves();
            String side = "WHITE".equals(item.side()) ? "White" : "Black";
            String result = item.result().isEmpty() ? "" : " · " + item.result();
            return moves + (moves == 1 ? " move" : " moves") + (item.side().isEmpty() ? "" : " · " + side + result);
        }
    }
    private record Result(Library.Data data, long match, long opened, String input) {}

    private final TrainingController host;
    private final Library storage;
    private final TrainingJobs jobs;
    private final Consumer<TrainingController.State> publish;
    private static final Screen CLOSED = new Screen(Library.Data.EMPTY, "", "", 0, 0, false);
    private Screen state = CLOSED;
    public final Imports imports = new Imports();

    LibraryController(TrainingController host, Store store, Consumer<TrainingController.State> publish) {
        this.host = host;
        jobs = new TrainingJobs(host.context, this::failed);
        storage = new Library(store);
        this.publish = publish;
    }

    private void render(Screen next) {
        state = next;
        publish.accept(next);
    }

    private void failed(Throwable error) {
        String message = error instanceof IllegalArgumentException ? error.getMessage() : "Could not access this item.";
        render(new Screen(state.data, message == null ? "Invalid item" : message, state.input, 0, state.opened, false));
    }

    private void run(TrainingJobs.Task<Result> task) {
        if (jobs.busy()) return;
        render(new Screen(state.data, "", state.input, state.match, state.opened, true));
        jobs.work(task, result -> render(new Screen(result.data, "", result.input, result.match, result.opened, false)));
    }

    boolean active() { return state != CLOSED; }

    boolean resumeScreen() {
        if (state == CLOSED) return false;
        publish.accept(state);
        return true;
    }

    void open(long id) {
        close();
        if (id < 0) {
            imports.linked(-id, false);
            return;
        }
        state = new Screen(CLOSED.data, "", "", 0, id, false);
        Optional<Document> opening = imports.queued;
        imports.queued = Optional.empty();
        run(ticket -> new Result(storage.load(), 0, id, opening.isPresent() ? opening.get().read() : ""));
    }

    void close() {
        jobs.invalidate();
        state = CLOSED;
    }

    public void show(long id) {
        render(new Screen(state.data, "", "", 0, id, false));
    }


    enum ImportMode { CHECK, REUSE, COPY }

    public final class Imports {
        void linked(long id, boolean copy) {
            run(ticket -> {
                var store = host.practice.store;
                var rules = io.github.raiven4ever.minnow.chess.PlayerIdentity.rules(CatalogApi.read(store.workspace, "identities"));
                var item = LinkCache.item(store.getReadableDatabase(), id, rules);
                var data = storage.load();
                if (copy) {
                    long created = storage.add(true, item.raw(), item.title(), "", 0);
                    return new Result(storage.load(), 0, created, "");
                }
                var items = new java.util.ArrayList<>(data.items());
                items.add(item);
                var setups = new java.util.concurrent.ConcurrentHashMap<>(data.setups());
                long personal = storage.match(true, item.raw());
                if (setups.containsKey(personal)) setups.put(item.id(), setups.get(personal));
                return new Result(new Library.Data(items, data.collections(), setups), 0, item.id(), "");
            });
        }

        private boolean requested;
        private Imports() {}
        private Optional<Document> queued = Optional.empty();
        public void start(Document file) {
            queued = Optional.of(file);
            start();
        }

        public void start() { requested = true; }
        public boolean consume() { boolean launch = requested; requested = false; return launch; }

        public void read(Document intent) {
            if (state == CLOSED) return;
            Library.Data data = state.data;
            run(ticket -> new Result(data, 0, 0, intent.read()));
        }

        public void clearInput() {
            render(new Screen(state.data, "", "", state.match, state.opened, state.busy));
        }

        void save(boolean game, String raw, String title, String collection, ImportMode mode, String side) {
            long reuse = mode == ImportMode.REUSE ? state.match : 0;
            if (mode == ImportMode.REUSE && reuse == 0) throw new IllegalArgumentException("Missing duplicate");
            run(ticket -> {
                long match = mode == ImportMode.CHECK ? storage.match(game, raw) : 0;
                long id = match == 0 ? storage.add(game, raw, title, collection, reuse) : 0;
                if (id > 0 && game && side != null && !side.isEmpty()) GameSources.choose(host.practice.store.getWritableDatabase(), id, side);
                return new Result(storage.load(), match, id, "");
            });
        }
    }

    public void analyze(Library.Item item) {
        render(new Screen(state.data, "", "", 0, item.id(), true));
        jobs.work(ticket -> item.game() ? new AnalysisSession(new Pgn(item.raw()))
                : new AnalysisSession(Chess.parse(item.fen())),
                session -> host.attempts.openStudy(session, item.id(), !"BLACK".equals(item.side()), ""));
    }

    void update(Consumer<Library> action, long opened) {
        run(ticket -> {
            action.accept(storage);
            return new Result(storage.load(), 0, opened, "");
        });
    }
}
