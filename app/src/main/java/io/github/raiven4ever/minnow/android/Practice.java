package io.github.raiven4ever.minnow.android;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Match;
import io.github.raiven4ever.minnow.training.Rating;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;

public final class Practice {
    public enum Page { SHORTCUTS, BOTS, FAVORITES, LINE, WEAKEST, MODES, OPENINGS, CUSTOM, MATERIAL, EDITOR, MATCH, GAME, DECK, REVIEW, ADD, PREPARE, HISTORY, STATS }
    public record Screen(Page page, long revision, boolean busy, String message) implements TrainingController.State {}
    private record Data(Library.Data items, List<Bookmarks.Link> links, Map<String,Rating> ratings,
                        Optional<Match> paused) {}
    interface Task<T> { T run() throws IOException; }

    final Store store;
    final Engines engines;
    final Library library;
    final PlayStore games;
    final TrainingController parent;
    final TrainingJobs jobs = new TrainingJobs(this::failed);
    private final Consumer<TrainingController.State> publish;
    public final Bots bots;
    public final GameSettings settings;
    public final PlaySetup setup = new PlaySetup(this);
    public final PlayGame game = new PlayGame(this);
    public final Editor editor = new Editor(this);
    public final Bookmarks stars = new Bookmarks(this);
    public final Routes routes = new Routes();
    public final Recall recall;
    List<Bookmarks.Link> links = Collections.emptyList();
    private Optional<Match> paused = Optional.empty();
    private Library.Data libraryData = new Library.Data(Collections.emptyList(), Collections.emptyList());
    private Page page = Page.MODES;
    private long revision;
    boolean visible;
    private String message = "";

    Practice(TrainingController parent, Engines engines, Store store, Consumer<TrainingController.State> publish) {
        this.parent = parent;
        this.publish = publish;
        this.engines = engines;
        this.store = store;
        settings = store.settings;
        games = new PlayStore(store, settings::isAutoSave);
        bots = new Bots(parent.context);
        library = new Library(store);
        recall = new Recall(this);
    }

    String executable(String engine) { return parent.context.getApplicationInfo().nativeLibraryDir + "/lib" + engine + ".so"; }

    <T> void work(Task<T> task, Consumer<T> done) {
        if (jobs.busy()) return;
        message = "";
        jobs.work(ticket -> task.run(), done);
        emit();
    }

    private void failed(Throwable problem) {
        android.util.Log.e("Minnow", "Practice operation failed", problem);
        error(problem instanceof IllegalArgumentException || problem instanceof IOException
                ? problem.getMessage() : "Could not finish. Try again.");
    }

    void error(String text) { message = text == null ? "Operation failed" : text; emit(); }
    void emit() { revision++; publish.accept(new Screen(page, revision, jobs.busy(), message)); }
    public void show(Page next) { page = next; message = ""; emit(); }

    public void item(long id) { parent.navigation.saved(id); }
    void study(Chess board, boolean bottom) { parent.navigation.analyze(board, bottom); }
    void survive(Chess board) { parent.navigation.standalone(board); }

    void close() {
        jobs.invalidate();
        page = Page.MODES;
        game.session.release();
    }

    public final class Routes {
        private Routes() {}

        void foreground(boolean shown) {
            visible = shown;
            if (page == Page.REVIEW) recall.clock(shown);
            if (shown && page == Page.GAME) game.reply();
        }

        public void open(Page next) { load(next, () -> show(next)); }


        public void replay(PlaySetup.LastPlayed last) {
            load(Page.MODES, () -> {
                if (paused.isPresent()) resume();
                else last.open(setup);
            });
        }

        public void source(long id, boolean opening, int ply, String line) {
            load(Page.CUSTOM, () -> stars.edit(id, opening, ply, line));
        }

        public void edit(Chess board) { load(Page.CUSTOM, () -> editor.fresh(board)); }

        private void load(Page next, Runnable ready) {
            parent.page(new TrainingController.Loading("Minnow"));
            page = Page.MODES;
            work(() -> {
                bots.load();
                return new Data(library.load(), Bookmarks.read(store.getReadableDatabase()), games.ratings(), games.resume());
            }, data -> {
                links = data.links;
                libraryData = data.items;
                paused = data.paused;
                setup.reload(data.ratings);
                if (next == Page.EDITOR) editor.fresh(new Chess());
                else if (next == Page.GAME) resume();
                else if (next == Page.MATCH) setup.standard(false);
                else if (next == Page.DECK) recall.open();
                else ready.run();
            });
        }

        public List<Library.Item> getItems() { return libraryData.items(); }
        public List<Bookmarks.Link> getLinks() { return Collections.unmodifiableList(links); }
        public boolean isPaused() { return paused.isPresent(); }
        public void library() { parent.navigation.library(); }
        public void resume() { paused.ifPresent(game::resume); }
        private void leave() {
            if (page == Page.ADD || page == Page.PREPARE) {
                jobs.invalidate();
                page = Page.MODES;
                recall.actions.cancel();
            } else if (page == Page.BOTS) show(Page.MATCH);
            else if (page == Page.FAVORITES) show(Page.OPENINGS);
            else if (page == Page.HISTORY || page == Page.REVIEW || page == Page.STATS) recall.refresh();
            else parent.home("");
        }

        public void back() {
            switch (page) {
                case WEAKEST -> show(Page.MATERIAL);
                case LINE -> show(editor.view().opening() ? Page.OPENINGS : Page.CUSTOM);
                case MATCH, CUSTOM, MATERIAL, OPENINGS -> show(Page.MODES);
                case EDITOR -> show(Page.CUSTOM);
                default -> leave();
            }
        }
    }
}
