package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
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
    public record Playing(Survival session, Position position, String status, boolean grading,
                          boolean promoting, boolean checking, boolean retry, int remaining, boolean lastInGame) implements State {}

    private static final Loading LOADING_SURVIVAL = new Loading("Survival");
    public static final int SLIDE_MS = 310;
    final Platform context;
    public final LibraryController library;
    public final StudyController study;
    public final Practice practice;
    public final SyncData sync;
    final Sessions sessions = new Sessions();
    long sourceId;
    private boolean sourceWhite;
    private final Consumer<State> publish;
    private final TrainingJobs jobs;
    private final Store store;
    private final Engines engines;
    private final PhasePractice phases;
    final TrainingIdle idle;
    final LinkRefresh refresh;
    public final Imports imports = new Imports();
    private Optional<Game> active = Optional.empty();
    private boolean foreground;

    public TrainingController(Platform context, Consumer<State> publish) {
        this(context, publish, new Store(context));
    }

    TrainingController(Platform context, Consumer<State> publish, Store store) {
        this.context = context;
        jobs = new TrainingJobs(context, this::failed);
        this.publish = publish;
        this.store = store;
        sync = new SyncData(store, context);
        engines = new Engines(this.context);
        phases = new PhasePractice(store, engines);
        library = new LibraryController(this, store, publish);
        practice = new Practice(this, engines, store, publish);
        idle = new TrainingIdle(practice);
        refresh = new LinkRefresh(context, store);
        study = new StudyController(engines, practice.bots, publish);
    }

    record Launch(SavedState saved, Document document) implements State {}
    record Finished(String message) implements State {}

    public void open(SavedState saved, Document intent) {
        publish.accept(new Launch(saved, intent));
    }

    public void save(SavedState state) {
        active.filter(game -> game.session.id() != -1).ifPresent(game -> {
            game.save(state);
            if (game.session.practice().objective() != null)
                state.putString("objective", game.session.practice().objective().name());
        });
        state.putLong("libraryId", sourceId);
        state.putBoolean("librarySide", sourceWhite);
    }

    public void setForeground(boolean visible) {
        foreground = visible;
        idle.foreground(visible);
        practice.foreground(visible);
        if (sessions.showingCards) return;
        study.setForeground(visible && !sessions.suspended);
        if (study.isActive()) return;
        if (visible) active.ifPresent(Game::resumeTurn);
        else active.ifPresent(Game::stopAnalysis);
    }

    public void close() {
        refresh.cancel();
        idle.pause();
        active.ifPresent(Game::stopAnalysis);
        study.close();
        library.close();
        practice.close();
        jobs.close(engines, store);
    }

    void page(State state) {
        idle.pause();
        sessions.showingCards = false;
        sessions.suspended = false;
        sessions.snapshot = Optional.empty();
        sessions.studyItem = 0;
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
            practice.bots.presets.load();
            String paused = store.training.pausedTitle();
            PlaySetup.LastPlayed recent = store.settings.lastPlayed();
            Home home = new Home(message, count, new DeckStore(store).load(true), paused, recent);
            return new Dashboard(home, Bookmarks.read(store.getReadableDatabase()));
        }, data -> {
            practice.links = data.links();
            idle.begin();
            publish.accept(data.home());
        });
    }

    public void start(SavedState saved) {
        page(LOADING_SURVIVAL);
        if (saved != null && saved.getString("objective") != null) {
            playback.resume(GamePhase.valueOf(saved.getString("objective")), saved);
            return;
        }
        sourceId = saved == null ? 0 : saved.getLong("libraryId");
        sourceWhite = saved != null && saved.getBoolean("librarySide");
        long id = sourceId;
        boolean white = sourceWhite;
        jobs.work(ticket -> id == 0 ? store.resume() : store.training.firstPending("AND g.item=? AND (g.pgn IS NULL OR g.white=?)",
                new String[]{Long.toString(id), white ? "1" : "0"}), session -> {
            if (session == null) { publish.accept(new Finished("")); return; }
            new Game(session, saved).activate();
        });
    }

    private record Dashboard(Home home, List<Bookmarks.Link> links) {}

    final class Sessions {
        private boolean showingCards;
        private boolean suspended;
        private long studyItem;
        private Optional<SavedState> snapshot = Optional.empty();

        Object facts() {
            return Args.dict("study", study.isActive(), "suspended", suspended,
                    "item", studyItem == 0 ? null : Long.toString(studyItem),
                    "playing", active.isPresent(), "saved", snapshot.isPresent(), "library", library.active());
        }

        void pause() {
            idle.pause();
            showingCards = true;
            study.setForeground(false);
            active.ifPresent(Game::stopAnalysis);
        }

        void finishBatch() { showingCards = false; }

        void suspendGame() {
            SavedState saved = new SavedState();
            save(saved);
            sourceId = 0;
            page(new Loading("Library"));
            if (saved.getBoolean("playing")) snapshot = Optional.of(saved);
        }

        void restore() { start(snapshot.orElseThrow()); }

        void resumeGame() {
            Game game = active.orElseThrow();
            game.showBoard();
            if (game.session.phase() == Survival.Phase.REVIEW) idle.pause();
            else game.resumeTurn();
        }

        void suspendStudy() {
            suspended = true;
            study.setForeground(false);
        }

        void resumeStudy() {
            suspended = false;
            study.setForeground(foreground);
        }
    }

    final Playback playback = new Playback();

    final class Playback {
        void menu(GamePhase discard) {
            page(LOADING_SURVIVAL);
            jobs.work(ticket -> {
                if (discard != null) store.phases.discard(discard);
                return phases.menu();
            }, publish::accept);
        }

        void collection(GamePhase phase, String action, String value) {
            page(new Loading("Training collection"));
            jobs.work(ticket -> phases.collection(phase, action, value, () -> jobs.current(ticket)), screen -> {
                publish.accept(screen);
                if (screen.generating())
                    jobs.work(ticket -> phases.refill(phase, () -> jobs.current(ticket)), publish::accept);
            });
        }

        void configured(GamePhase phase, Args values, Runnable started) {
            sourceId = 0;
            page(new Loading("Finding a training position"));
            jobs.work(ticket -> phases.configured(phase, values, () -> jobs.current(ticket)), next -> {
                started.run();
                new Game(next, null).activate();
            });
        }

        void opening(String moves, Survival.Color preference) {
            sourceId = 0;
            page(LOADING_SURVIVAL);
            jobs.work(ticket -> {
                var line = io.github.raiven4ever.minnow.chess.Openings.lines().stream()
                        .filter(row -> row.moves().equals(moves) && row.phase() == GamePhase.OPENING)
                        .findFirst().orElseThrow();
                return store.phases.begin(line.replay(), new Survival.Practice(preference.choose(), preference, GamePhase.OPENING, 0));
            }, next -> new Game(next, null).activate());
        }

        void startPhase(GamePhase phase, Survival.Color preference) {
            sourceId = 0;
            page(new Loading(phase == GamePhase.OPENING ? "Opening" : "Finding a position · Maia self-play"));
            jobs.work(ticket -> phases.start(phase, preference, () -> jobs.current(ticket)), next -> new Game(next, null).activate());
        }

        void resume(GamePhase phase, SavedState saved) {
            sourceId = 0;
            page(LOADING_SURVIVAL);
            jobs.work(ticket -> store.phases.restore(phase), next -> {
                if (next == null) menu(null);
                else new Game(next, saved).activate();
            });
        }

        void repeatPhase(boolean fresh) {
            Survival current = active.orElseThrow().session;
            var config = current.practice();
            if (fresh && config.objective() == GamePhase.OPENING) {
                page(LOADING_SURVIVAL);
                var next = new Survival.Practice(config.preference().choose(), config.preference(), GamePhase.OPENING, 0);
                jobs.work(ticket -> store.phases.begin(current.start(), next), game -> new Game(game, null).activate());
            } else if (fresh) startPhase(config.objective(), config.preference());
            else {
                page(LOADING_SURVIVAL);
                jobs.work(ticket -> store.phases.begin(current.start(), config), next -> new Game(next, null).activate());
            }
        }

        void queue(long remove) {
            page(LOADING_SURVIVAL);
            jobs.work(ticket -> {
                if (remove > 0) store.queue.remove(remove);
                return store.queue.screen();
            }, publish::accept);
        }

        void replay(boolean wholePass) {
            if (active.isPresent() && active.get().session.id() < 0) {
                attempts.standalone(active.get().session.start());
                return;
            }
            long exercise = active.map(game -> game.session.id()).orElse(0L);
            if (wholePass) sourceId = 0;
            page(LOADING_SURVIVAL);
            jobs.work(ticket -> store.queue.replay(exercise, wholePass), next -> {
                if (next == null) home("No positions match your Survival filter.");
                else new Game(next, null).activate();
            });
        }

        void done() {
            if (active.isPresent() && active.get().session.practice().objective() != null) {
                menu(active.get().session.practice().objective());
                return;
            }
            page(LOADING_SURVIVAL);
            jobs.work(ticket -> store.queue.stop(),
                    ignored -> home(""));
        }
    }

    final Attempts attempts = new Attempts();

    final class Attempts {
        void analyze(Chess board, boolean bottom) {
            page(new Loading("Analysis"));
            study.setForeground(foreground);
            study.open(new AnalysisSession(board), bottom);
        }

        void standalone(Chess board) {
            if (board.outcome() != null) throw new IllegalArgumentException("This position has already ended.");
            page(LOADING_SURVIVAL);
            sourceId = 0;
            var mode = store.settings.window();
            double window = GameSettings.DEFAULT_SIZE;
            new Game(Survival.begin(-1, board, window, mode.target(window)), null).activate();
        }

        void openStudy(AnalysisSession line, long id, boolean white, String origin) {
            sessions.suspended = false;
            sessions.snapshot = Optional.empty();
            sessions.studyItem = id;
            study.close();
            study.origin = origin;
            study.setForeground(foreground);
            study.open(line, white);
        }

        public void inspect() {
            active.ifPresent(game -> {
                if (game.session.phase() != Survival.Phase.REVIEW) return;
                jobs.invalidate();
                study.setForeground(foreground);
                idle.pause();
                study.open(AnalysisSession.fromBlunder(game.session), game.session.practice().white());
            });
        }

        void nextPosition() {
            if (jobs.busy() || active.isEmpty() || active.get().remaining <= 0) return;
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

    private record Opened(long id, Survival session) {}

    void startItem(Library.Item item, boolean white, ExerciseSetup setup) {
        page(LOADING_SURVIVAL);
        sourceId = item.id();
        sourceWhite = white;
        jobs.work(ticket -> {
            long trainingId = item.id();
            if (trainingId < 0) {
                var personal = new Library(store);
                trainingId = personal.match(true, item.raw());
                if (trainingId == 0) trainingId = personal.add(true, item.raw(), item.title(), "", 0);
            }
            if (item.game() && !store.training.trained(trainingId, white)) {
                Pgn pgn = new Pgn(item.raw());
                Map<Integer,Evaluation> found = Exercises.analyze(pgn, white,
                        (c, m) -> engines.evaluate(c, m, Stockfish.Mode.IMPORT),
                        (i, n) -> imports.progress(ticket, item.title(), i, n));
                if (jobs.current(ticket)) store.training.train(trainingId, pgn, white, found);
            }
            return new Opened(trainingId, store.queue.open(trainingId, white, setup));
        }, opened -> {
            sourceId = opened.id();
            Survival session = opened.session();
            if (session == null) { publish.accept(new Finished("No pending positions match your Survival filter for this side.")); return; }
            new Game(session, null).activate();
        });
    }

    public Game game() { return active.orElse(null); }

    public final class Imports {
        private Imports() {}

        public void read(Document intent) {
            sourceId = 0;
            page(new Loading("Reading game…"));
            jobs.work(ticket -> new Choose(new Pgn(intent.read()), store.name()), publish::accept);
        }

        private void progress(int ticket, String player, int done, int total) {
            if (!jobs.current(ticket)) throw new CancellationException();
            jobs.post(ticket, () -> publish.accept(new Importing(player, done, total)));
        }

        public void analyze(Pgn pgn, boolean white, String manual) {
            String name = white ? pgn.white : pgn.black;
            String player = name + (white ? " · White" : " · Black");
            page(new Importing(player, 0, 0));
            jobs.work(ticket -> {
                if (store.contains(pgn.key(white))) return "This game has already been imported.";
                Map<Integer,Evaluation> found = Exercises.analyze(pgn, white,
                        (c, m) -> engines.evaluate(c, m, Stockfish.Mode.IMPORT),
                        (i, n) -> progress(ticket, player, i, n));
                if (jobs.current(ticket)) store.add(pgn, white, found, manual);
                var selected = store.settings.getSurvivalGrades();
                long count = found.values().stream().filter(move -> selected.contains(move.grade())).count();
                return count == 0 ? "No moves match your Survival filter."
                        : count + (count == 1 ? " new position added." : " new positions added.");
            }, message -> publish.accept(new Finished(message)));
        }
    }

    interface Change { Survival apply() throws IOException; }

    public final class Game extends GameBoard {
        private Optional<Analysis> analysis = Optional.empty();
        private final java.util.concurrent.atomic.AtomicLong slideEnd = new java.util.concurrent.atomic.AtomicLong();
        final java.util.concurrent.atomic.AtomicReference<io.github.raiven4ever.minnow.review.Coach.Report> coaching =
                new java.util.concurrent.atomic.AtomicReference<>();

        Game(Survival session, SavedState saved) {
            super(session, TrainingController.this.publish);
            if (saved != null && session.phase() == Survival.Phase.PLAYER
                    && saved.getLong("exercise") == session.id() && session.line().equals(saved.getString("line")))
                pending = Optional.of(session.board().resolve(saved.getString("move")));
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
            checking = false;
            retry = pending.isPresent() || session.phase() == Survival.Phase.OPPONENT;
            emit();
        }

        void retryTurn() {
            if (!retry || busy()) return;
            if (pending.isPresent()) submit(pending.get());
            else opponent();
        }

        void restart() {
            if (!busy() && session.phase() == Survival.Phase.REVIEW) update(session::restart);
        }

        @Override boolean busy() { return jobs.busy(); }

        private void resumeTurn() {
            if (!foreground || busy()) return;
            if (session.phase() == Survival.Phase.PLAYER && !analysis.isPresent()) {
                if (pending.isPresent()) submit(pending.get());
                else {
                    analysis = Optional.of(new Analysis(session.board(), engines, practice.bots.selected(Bots.Use.EVALUATION).limit()));
                    jobs.prepare(analysis.get());
                }
            } else if (session.phase() == Survival.Phase.OPPONENT) {
                jobs.later(() -> {
                    if (foreground && !busy()) opponent();
                }, Math.max(0, slideEnd.get() - Platform.millis()));
            }
        }

        @Override void submit(Chess.Move move) {
            Survival before = session;
            long start = Platform.millis();
            boolean resubmitting = pending.isPresent() && analysis.isPresent();
            if (!pending.isPresent()) slideEnd.set(start + SLIDE_MS);
            if (!analysis.isPresent())
                analysis = Optional.of(new Analysis(before.board(), engines, practice.bots.selected(Bots.Use.EVALUATION).limit()));
            Analysis turn = analysis.get();
            boolean ready = !resubmitting && turn.submit(move);
            pending = Optional.of(move);
            retry = false;
            checking = false;
            status = before.board().san(move);
            showBoard();
            update(() -> {
                Evaluation grade = turn.grade();
                Platform.debug("Minnow", "Grade readyAtSubmit=" + ready + " latency="
                        + (Platform.millis() - start) + " ms");
                store.mistakes.capture(before.board(), grade.grade(), before.practice().objective());
                Survival result = before.submit(move, grade, store.settings.window().frozen());
                coaching.set(TrainingCoach.afterDecision(before.board(), turn, grade, move));
                return result;
            });
            jobs.later(() -> {
                if (busy() && analysis.isPresent() && pending.isPresent()) {
                    checking = true;
                    emit();
                }
            }, 250);
        }

        private void opponent() {
            Survival before = session;
            retry = false;
            status = "";
            emit();
            var bot = practice.bots.opponent(before.board().isRandom());
            update(() -> before.reply(engines.move(before.board(), bot)));
        }

        private void update(Change change) {
            idle.pause();
            Survival previous = session;
            jobs.work(ticket -> {
                Survival next = change.apply();
                if (jobs.current(ticket)) {
                    if (next.id() > 0) store.save(next);
                    if (next.practice().objective() != null) store.phases.save(next);
                    store.phases.capture(previous, next);
                    store.mistakes.refresh(next.board());
                }
                return next;
            }, next -> {
                stopAnalysis();
                pending = Optional.empty();
                session = next;
                activate();
            });
        }

        private void activate() {
            active = Optional.of(this);
            Survival s = session;
            status = "";
            checking = false;
            retry = false;
            remaining = -1;
            long slideDelay = slideEnd.get() - Platform.millis();
            if (s.phase() == Survival.Phase.REVIEW && slideDelay > 0 && position != null) {
                emit();
                jobs.later(this::showBoard, slideDelay);
            } else showBoard();
            if (s.phase() == Survival.Phase.COMPLETE) {
                jobs.work(ticket -> store.queue.completed(s.id()), result -> {
                    remaining = result.remaining();
                    lastInGame = result.lastInGame();
                    emit();
                });
            } else if (s.phase() != Survival.Phase.REVIEW) resumeTurn();
        }
    }
}
