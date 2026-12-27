package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Match;
import io.github.raiven4ever.minnow.training.Rating;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;

public final class Practice {
    public enum Page { SHORTCUTS, BOTS, FAVORITES, LINE, WEAKEST, MODES, OPENINGS, CUSTOM, MATERIAL, EDITOR, MATCH, GAME, DECK, REVIEW, ADD, PREPARE, HISTORY, STATS }
    public record Screen(Page page, boolean busy, String message) implements TrainingController.State {}
    private record Data(Library.Data items, List<Bookmarks.Link> links, Map<String,Rating> ratings,
                        Optional<Match> paused) {}
    interface Task<T> { T run() throws IOException; }

    final Store store;
    final Engines engines;
    final Library library;
    final PlayStore games;
    final TrainingController parent;
    final TrainingJobs jobs;
    private final Consumer<TrainingController.State> publish;
    public final Bots bots;
    public final GameSettings settings;
    public final PlaySetup setup = new PlaySetup(this);
    public final PlayGame game = new PlayGame(this);
    public final Editor editor = new Editor(this);
    public final Bookmarks stars = new Bookmarks(this);
    public final Recall recall;
    List<Bookmarks.Link> links = Collections.emptyList();
    Optional<Match> paused = Optional.empty();
    Library.Data catalog = Library.Data.EMPTY;
    private Page page = Page.MODES;
    boolean visible;
    private String message = "";

    Practice(TrainingController parent, Engines engines, Store store, Consumer<TrainingController.State> publish) {
        this.parent = parent;
        jobs = new TrainingJobs(parent.context, this::failed);
        this.publish = publish;
        this.engines = engines;
        this.store = store;
        settings = store.settings;
        games = new PlayStore(store, settings::isAutoSave);
        bots = new Bots(parent.context);
        library = new Library(store);
        recall = new Recall(this);
    }

    String executable(String engine) { return parent.context.executable(engine); }

    <T> void work(Task<T> task, Consumer<T> done) {
        if (jobs.busy()) return;
        message = "";
        jobs.work(ticket -> task.run(), done);
        emit();
    }

    private void failed(Throwable problem) {
        Platform.error("Minnow", "Practice operation failed", problem);
        error(problem instanceof IllegalArgumentException || problem instanceof IOException
                ? problem.getMessage() : "Could not finish. Try again.");
    }

    void error(String text) { message = text == null ? "Operation failed" : text; emit(); }
    void emit() { publish.accept(new Screen(page, jobs.busy(), message)); }
    public void show(Page next) { page = next; message = ""; emit(); }

    void close() {
        jobs.invalidate();
        page = Page.MODES;
        game.session.release();
    }

    void foreground(boolean shown) {
        visible = shown;
        if (page == Page.REVIEW) recall.clock(shown);
        if (shown && page == Page.GAME) game.reply();
    }

    void prepare(boolean includeLibrary, Runnable ready) {
        parent.page(new TrainingController.Loading("Minnow"));
        work(() -> {
            bots.load();
            return new Data(includeLibrary ? library.load() : Library.Data.EMPTY,
                    Bookmarks.read(store.getReadableDatabase()), games.ratings(), games.resume());
        }, data -> {
            links = data.links;
            catalog = data.items;
            paused = data.paused;
            setup.reload(data.ratings);
            ready.run();
        });
    }
}
