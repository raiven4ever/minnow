package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import io.github.raiven4ever.minnow.R;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Analysis;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Stockfish;
import io.github.raiven4ever.minnow.training.Exercises;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import io.github.raiven4ever.minnow.training.Survival;
import java.io.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

// Only the main thread owns UI state. Jobs deliver results through the main handler.
public final class TrainingController {
    public interface State {}
    public record Home(String message, int count, Recall.Deck deck, String pausedTitle, PlaySetup.LastPlayed recent) implements State {
        Home(String message, int count, Recall.Deck deck) {
            this(message, count, deck, null, null);
        }

        public long due(long now) { return deck.queue(now).ready(); }
        public long nextDue(long now) { return deck.nextDue(now); }
    }
    public record Loading(String title) implements State {}
    public record Failure(String message) implements State {}
    public record Choose(Pgn game, String saved) implements State {}
    public record Importing(String player, int done, int total) implements State {}
    public record Position(String pieces, boolean white, int selected, long targets,
                    Chess.Move last, Chess.Move arrow) {}
    public enum Action { RESTART, NEXT, LIBRARY, HOME, RETRY_ANALYSIS, RETRY_MAIA }
    public record Playing(Survival session, Position position, String status, boolean grading,
                   boolean promoting, Action action) implements State {
        static String turnStatus(Context context, Survival session) {
            return switch (session.phase()) {
                case PLAYER -> context.getString(
                        session.board().check(session.board().isWhiteToMove()) ? R.string.check : R.string.turn,
                        context.getString(session.board().isWhiteToMove() ? R.string.white : R.string.black));
                case OPPONENT -> context.getString(R.string.maia_thinking);
                case REVIEW -> context.getString(R.string.attempt_ended);
                case COMPLETE -> context.getString(R.string.complete);
            };
        }
    }

    private static final Loading LOADING_SURVIVAL = new Loading("Survival");
    public static final int SLIDE_MS = 310;
    final Context context;
    public final LibraryController library;
    public final StudyController study;
    public final Practice practice;
    public final Navigation navigation = new Navigation();
    private long sourceId;
    private boolean sourceWhite;
    private final Consumer<State> publish;
    private final TrainingJobs jobs = new TrainingJobs(this::failed);
    private final Store store;
    private final Engines engines;
    public final Imports imports = new Imports();
    private Optional<Game> active = Optional.empty();
    private boolean foreground;

    public TrainingController(Context context, Consumer<State> publish) {
        this(context, publish, new Store(context.getApplicationContext()));
    }

    TrainingController(Context context, Consumer<State> publish, Store store) {
        this.context = context.getApplicationContext();
        this.publish = publish;
        this.store = store;
        engines = new Engines(this.context);
        library = new LibraryController(this, store, publish);
        practice = new Practice(this, engines, store, publish);
        study = new StudyController(engines, practice.executable("stockfish"), publish);
    }

    public void open(Bundle saved, Intent intent) {
        if (saved != null && saved.getBoolean("playing")) start(saved);
        else if (saved == null && PgnInput.hasShare(intent)) imports.read(intent);
        else home("");
    }

    public void save(Bundle state) {
        active.filter(game -> game.session.id() > 0).ifPresent(game -> game.save(state));
        state.putLong("libraryId", sourceId);
        state.putBoolean("librarySide", sourceWhite);
    }

    public void setForeground(boolean visible) {
        foreground = visible;
        practice.routes.foreground(visible);
        if (cards.showing) return;
        study.setForeground(visible && !navigation.browsing);
        if (study.active()) return;
        if (visible) active.ifPresent(Game::resumeTurn);
        else active.ifPresent(Game::stopAnalysis);
    }

    public void close() {
        active.ifPresent(Game::stopAnalysis);
        study.close();
        library.close();
        practice.close();
        jobs.close(engines, store);
    }

    void page(State state) {
        cards.showing = false;
        navigation.browsing = false;
        navigation.returnGame = Optional.empty();
        active.ifPresent(Game::stopAnalysis);
        active = Optional.empty();
        study.close();
        library.close();
        practice.close();
        jobs.invalidate();
        publish.accept(state);
    }

    private void failed(Throwable failure) {
        String message = "Could not save or load training data.";
        if (failure instanceof IllegalArgumentException || failure instanceof IOException)
            message = failure.getMessage();
        if (failure instanceof SecurityException || failure instanceof FileNotFoundException)
            message = "Cannot open this file. Choose the PGN again.";
        if (message == null) message = "Could not load training data.";
        if (active.isPresent()) active.get().failed(failure, message);
        else page(new Failure(message));
    }

    public void home(String message) {
        sourceId = 0;
        page(new Home(message, -1, practice.recall.getDeck()));
        jobs.work(ticket -> {
            engines.close();
            int count = store.pending();
            practice.bots.load();
            String paused = store.training.pausedTitle();
            PlaySetup.LastPlayed recent = paused == null && practice.stars.isShowLastPlayed()
                    ? store.settings.lastPlayed() : null;
            Home home = new Home(message, count, new DeckStore(store).load(true), paused, recent);
            return new Dashboard(home, Bookmarks.read(store.getReadableDatabase()));
        }, data -> {
            practice.links = data.links();
            publish.accept(data.home());
        });
    }

    public void start(Bundle saved) {
        page(LOADING_SURVIVAL);
        sourceId = saved == null ? 0 : saved.getLong("libraryId");
        sourceWhite = saved != null && saved.getBoolean("librarySide");
        long id = sourceId;
        boolean white = sourceWhite;
        jobs.work(ticket -> id == 0 ? store.resume() : store.training.resumeItem(id, white), session -> {
            if (session == null) { home(""); return; }
            new Game(session, saved).activate();
        });
    }

    private record Dashboard(Home home, List<Bookmarks.Link> links) {}

    final CardNavigation cards = new CardNavigation();

    final class CardNavigation {
        private boolean showing;

        void pause() {
            showing = true;
            study.setForeground(false);
            active.ifPresent(Game::stopAnalysis);
        }

        void resume() {
            showing = false;
            if (study.active() && !navigation.browsing) study.setForeground(foreground);
            else if (library.resumeScreen()) return;
            else if (active.isPresent()) {
                active.get().showBoard();
                active.get().resumeTurn();
            } else home("");
        }
    }

    public final class Navigation {
        void saved(long id) {
            page(new Loading("Library"));
            library.open(id);
            sourceId = 0;
        }

        void analyze(Chess board, boolean bottom) {
            page(new Loading("Analysis"));
            study.setForeground(foreground);
            study.open(new AnalysisSession(board), bottom, () -> home(""));
        }

        void standalone(Chess board) {
            if (board.outcome() != null) throw new IllegalArgumentException("This position has already ended.");
            page(LOADING_SURVIVAL);
            sourceId = 0;
            new Game(Survival.begin(-1, board, 100, Survival.target(100)), null).activate();
        }
        private Navigation() {}

        private boolean browsing;
        private Optional<Bundle> returnGame = Optional.empty();

        public void library() {
            if (study.active()) {
                browsing = true;
                study.setForeground(false);
            } else {
                Bundle saved = new Bundle();
                save(saved);
                sourceId = 0;
                page(new Loading("Library"));
                if (saved.getBoolean("playing")) returnGame = Optional.of(saved);
            }
            library.open(0);
        }

        void leaveLibrary() {
            if (browsing) {
                library.close();
                browsing = false;
                study.setForeground(foreground);
            } else if (returnGame.isPresent()) start(returnGame.get());
            else home("");
        }

        void openStudy(AnalysisSession line, long id) {
            browsing = false;
            returnGame = Optional.empty();
            study.close();
            study.setForeground(foreground);
            study.open(line, true, () -> library.open(id));
        }

        public void analysis() {
            page(new Loading("Analysis"));
            study.setForeground(foreground);
            study.open(new AnalysisSession(new Chess()), true, () -> home(""));
        }

        public void inspect() {
            active.ifPresent(game -> {
                if (game.session.phase() != Survival.Phase.REVIEW) return;
                jobs.invalidate();
                study.setForeground(foreground);
                study.open(AnalysisSession.fromBlunder(game.session), game.session.start().isWhiteToMove(),
                        game::showBoard);
            });
        }

        public void back(State state) {
            if (state instanceof Practice.Screen) practice.routes.back();
            else if (state instanceof LibraryController.Screen screen) {
                if (screen.opened() != 0) library.show(0);
                else leaveLibrary();
            } else if (study.active()) study.back();
            else if (sourceId != 0) saved(sourceId);
            else home("");
        }

        private void nextPosition() {
            if (sourceId == 0) {
                start(null);
                return;
            }
            long item = sourceId;
            boolean white = sourceWhite;
            page(LOADING_SURVIVAL);
            jobs.work(ticket -> store.training.pendingGame(item, white), next -> {
                if (next == null) start(null);
                else new Game(next, null).activate();
            });
        }
    }

    void startItem(Library.Item item, boolean white) {
        page(LOADING_SURVIVAL);
        sourceId = item.id();
        sourceWhite = white;
        jobs.work(ticket -> {
            if (item.game() && !store.training.trained(item.id(), white)) {
                Pgn pgn = new Pgn(item.raw());
                Map<Integer,Evaluation> found = Exercises.analyze(pgn, white,
                        (c, m) -> engines.evaluate(c, m, Stockfish.Mode.IMPORT),
                        (i, n) -> imports.progress(ticket, item.title(), i, n));
                if (jobs.current(ticket)) store.training.train(item.id(), pgn, white, found);
            }
            return store.training.resumeItem(item.id(), white);
        }, session -> {
            if (session == null) { home("No pending positions match your Survival filter for this side."); return; }
            new Game(session, null).activate();
        });
    }

    public Game game() { return active.orElse(null); }

    public final class Imports {
        private Imports() {}

        private record Import(Pgn game, String saved) {}

        public void read(Intent intent) {
            sourceId = 0;
            page(new Loading("Reading game…"));
            jobs.work(ticket -> new Import(new Pgn(PgnInput.payload(context, intent)), store.name()), data -> {
                Pgn game = data.game();
                Boolean known = game.identify(data.saved());
                if (known != null) {
                    analyze(game, known, false);
                    return;
                }
                publish.accept(new Choose(game, data.saved()));
            });
        }

        private void progress(int ticket, String player, int done, int total) {
            if (!jobs.current(ticket)) throw new CancellationException();
            jobs.post(ticket, () -> publish.accept(new Importing(player, done, total)));
        }

        public void analyze(Pgn pgn, boolean white, boolean remember) {
            String name = white ? pgn.white : pgn.black;
            String player = name + (white ? " · White" : " · Black");
            page(new Importing(player, 0, 0));
            jobs.work(ticket -> {
                if (remember) store.remember(name);
                if (store.contains(pgn.key(white))) return "This game has already been imported.";
                Map<Integer,Evaluation> found = Exercises.analyze(pgn, white,
                        (c, m) -> engines.evaluate(c, m, Stockfish.Mode.IMPORT),
                        (i, n) -> progress(ticket, player, i, n));
                if (jobs.current(ticket)) store.add(pgn, white, found);
                var selected = store.settings.getSurvivalGrades();
                long count = found.values().stream().filter(move -> selected.contains(move.grade())).count();
                return count == 0 ? "No moves match your Survival filter."
                        : count + (count == 1 ? " new position added." : " new positions added.");
            }, TrainingController.this::home);
        }
    }

    interface Change { Survival apply() throws IOException; }

    public final class Game extends GameBoard {
        private Optional<Analysis> analysis = Optional.empty();
        private long slideEnd;

        Game(Survival session, Bundle saved) {
            super(session, TrainingController.this.publish);
            if (saved != null && session.phase() == Survival.Phase.PLAYER
                    && saved.getLong("exercise") == session.id() && session.line().equals(saved.getString("line")))
                pending = Optional.of(session.board().resolve(saved.getString("move")));
        }

        private void activate() {
            active = Optional.of(this);
            render();
            resumeTurn();
        }

        void stopAnalysis() {
            analysis.ifPresent(Analysis::cancel);
            analysis = Optional.empty();
        }

        void failed(Throwable failure, String message) {
            if (pending.isPresent() && failure instanceof CancellationException) {
                resumeTurn();
                return;
            }
            status = message;
            if (pending.isPresent()) action = Optional.of(Action.RETRY_ANALYSIS);
            else if (session.phase() == Survival.Phase.OPPONENT) action = Optional.of(Action.RETRY_MAIA);
            emit();
        }

        public void perform(Action requested) {
            if (busy() || action.orElse(null) != requested) return;
            switch (requested) {
                case RESTART -> update(session::restart);
                case NEXT -> navigation.nextPosition();
                case LIBRARY -> navigation.saved(sourceId);
                case HOME -> home("");
                case RETRY_ANALYSIS -> submit(pending.get());
                case RETRY_MAIA -> opponent();
            }
        }

        @Override boolean busy() { return jobs.busy(); }

        private void resumeTurn() {
            if (!foreground || busy()) return;
            if (session.phase() == Survival.Phase.PLAYER && !analysis.isPresent()) {
                if (pending.isPresent()) submit(pending.get());
                else {
                    analysis = Optional.of(new Analysis(session.board(), engines, store.settings.getSurvivalLimit()));
                    jobs.prepare(analysis.get());
                }
            } else if (session.phase() == Survival.Phase.OPPONENT) {
                jobs.later(() -> {
                    if (foreground && !busy()) opponent();
                }, Math.max(0, slideEnd - android.os.SystemClock.uptimeMillis()));
            }
        }

        @Override void submit(Chess.Move move) {
            Survival before = session;
            long start = android.os.SystemClock.uptimeMillis();
            boolean retry = pending.isPresent() && analysis.isPresent();
            if (!pending.isPresent()) slideEnd = start + SLIDE_MS;
            if (!analysis.isPresent())
                analysis = Optional.of(new Analysis(before.board(), engines, store.settings.getSurvivalLimit()));
            Analysis turn = analysis.get();
            boolean ready = !retry && turn.submit(move);
            pending = Optional.of(move);
            selected = -1;
            action = Optional.empty();
            status = before.board().san(move);
            showBoard();
            update(() -> {
                Evaluation grade = turn.grade();
                android.util.Log.d("Minnow", "Grade readyAtSubmit=" + ready + " latency="
                        + (android.os.SystemClock.uptimeMillis() - start) + " ms");
                return before.submit(move, grade);
            });
            jobs.later(() -> {
                if (busy() && analysis.isPresent() && pending.isPresent())
                    setStatus(context.getString(R.string.checking, before.board().san(move)));
            }, 250);
        }

        private void opponent() {
            Survival before = session;
            action = Optional.empty();
            setStatus(context.getString(R.string.maia_thinking));
            update(() -> before.reply(engines.reply(before.board(), 2000, 1)));
        }

        private void update(Change change) {
            jobs.work(ticket -> {
                Survival next = change.apply();
                if (jobs.current(ticket) && next.id() > 0) store.save(next);
                return next;
            }, next -> {
                stopAnalysis();
                pending = Optional.empty();
                session = next;
                render();
                resumeTurn();
            });
        }

        private void render() {
            Survival s = session;
            action = Optional.empty();
            status = Playing.turnStatus(context, session);
            if (s.phase() == Survival.Phase.REVIEW) action = Optional.of(Action.RESTART);
            long remaining = slideEnd - android.os.SystemClock.uptimeMillis();
            if (s.phase() == Survival.Phase.REVIEW && remaining > 0 && position != null) {
                emit();
                jobs.later(this::showBoard, remaining);
            } else showBoard();
            if (s.phase() == Survival.Phase.COMPLETE) {
                Action exit = sourceId == 0 ? Action.HOME : Action.LIBRARY;
                jobs.work(ticket -> store.pending(), n -> {
                    action = Optional.of(n > 0 ? Action.NEXT : exit);
                    emit();
                });
            }
        }
    }
}
