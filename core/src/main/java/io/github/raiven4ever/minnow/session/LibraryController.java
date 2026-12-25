package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.Optional;
import java.util.Collections;
import java.util.List;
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
            int moves = new Pgn(item.raw()).getPositions().size() / 2;
            return moves + (moves == 1 ? " move" : " moves");
        }
    }
    private record Draft(boolean game, String raw, String title, String collection) {}
    private record Result(Library.Data data, long match, long opened, String input) {}

    private final TrainingController host;
    private final Library storage;
    private final TrainingJobs jobs;
    private final Consumer<TrainingController.State> publish;
    private static final Screen CLOSED = new Screen(new Library.Data(Collections.emptyList(), Collections.emptyList()), "", "", 0, 0, false);
    private Screen state = CLOSED;
    public final Imports imports = new Imports();
    private Optional<Draft> draft = Optional.empty();
    public Practice getPractice() { return host.practice; }
    public final Items items = new Items();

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

    boolean resumeScreen() {
        if (state == CLOSED) return false;
        publish.accept(state);
        return true;
    }

    void open(long id) {
        close();
        state = new Screen(CLOSED.data, "", "", 0, id, false);
        Optional<Document> opening = imports.queued;
        imports.queued = Optional.empty();
        run(ticket -> new Result(storage.load(), 0, id, opening.isPresent() ? opening.get().read() : ""));
    }

    void close() {
        jobs.invalidate();
        state = CLOSED;
        draft = Optional.empty();
    }

    public void show(long id) {
        render(new Screen(state.data, "", "", 0, id, false));
    }

    public void home() { host.navigation.leaveLibrary(); }

    public final class Imports {
        private boolean requested;
        private Imports() {}
        private Optional<Document> queued = Optional.empty();
        public void start(Document file) {
            queued = Optional.of(file);
            start();
        }

        public void start() { requested = true; host.navigation.library(); }
        public boolean consume() { boolean launch = requested; requested = false; return launch; }

        public void read(Document intent) {
            if (state == CLOSED) return;
            Library.Data data = state.data;
            run(ticket -> new Result(data, 0, 0, intent.read()));
        }

        public void clearInput() {
            render(new Screen(state.data, "", "", state.match, state.opened, state.busy));
        }

        public void save(boolean game, String raw, String title, String collection, boolean keepBoth) {
            draft = Optional.of(new Draft(game, raw, title, collection));
            run(ticket -> {
                long match = keepBoth ? 0 : storage.match(game, raw);
                if (match != 0) return new Result(storage.load(), match, 0, "");
                long id = storage.add(game, raw, title, collection, 0);
                return new Result(storage.load(), 0, id, "");
            });
        }

        public void reuse(String title, String collection) {
            long match = state.match;
            Draft source = draft.orElse(null);
            if (source == null || match == 0) return;
            run(ticket -> {
                long id = storage.add(source.game, source.raw, title, collection, match);
                return new Result(storage.load(), 0, id, "");
            });
        }

        public void skip() { show(0); }
    }

    public void analyze(Library.Item item) {
        render(new Screen(state.data, "", "", 0, item.id(), true));
        jobs.work(ticket -> item.game() ? new AnalysisSession(new Pgn(item.raw()))
                : new AnalysisSession(Chess.parse(item.fen())),
                session -> host.navigation.openStudy(session, item.id()));
    }

    public void survive(Library.Item item, boolean white) { host.startItem(item, white); }

    public final class Items {
        private Items() {}

        private void update(Runnable action, long opened) {
            run(ticket -> {
                action.run();
                return new Result(storage.load(), 0, opened, "");
            });
        }

        public void create(String name) { update(() -> storage.create(name), 0); }
        public void rename(long id, String name) { update(() -> storage.rename(id, name), id); }
        public void copy(List<Long> ids, String to) {
            update(() -> storage.move(ids, null, to), 0);
        }
        public void move(List<Long> ids, String from, String to) {
            update(() -> storage.move(ids, from, to), 0);
        }
        public void remove(List<Long> ids, String from) {
            update(() -> storage.remove(ids, from), 0);
        }
        public void trash(List<Long> ids) { update(() -> storage.trash(ids), 0); }
        public void restore(List<Long> ids) { update(() -> storage.restore(ids), 0); }
    }
}
