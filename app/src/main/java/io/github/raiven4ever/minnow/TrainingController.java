package io.github.raiven4ever.minnow;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import java.io.*;
import java.util.Optional;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

// Only the main thread owns UI state. Jobs deliver results through the main handler.
final class TrainingController {
    interface State {}
    record Home(String message, int count) implements State {}
    record Loading(String title) implements State {}
    record Failure(String message) implements State {}
    record Choose(Pgn game, String saved) implements State {}
    record Importing(String player, int done, int total) implements State {}
    record Position(String pieces, boolean white, int selected, long targets,
                    Chess.Move last, Chess.Move arrow) {}
    enum Action { RESTART, NEXT, HOME, RETRY_ANALYSIS, RETRY_MAIA }
    record Playing(Survival session, Position position, String status, boolean grading,
                   boolean promoting, Action action) implements State {
        static String turnStatus(Context context, Survival session) {
            return switch (session.phase()) {
                case PLAYER -> context.getString(
                        session.board().check(session.board().white) ? R.string.check : R.string.turn,
                        context.getString(session.board().white ? R.string.white : R.string.black));
                case OPPONENT -> context.getString(R.string.maia_thinking);
                case REVIEW -> context.getString(R.string.attempt_ended);
                case COMPLETE -> context.getString(R.string.complete);
            };
        }
    }

    static final int SLIDE_MS = 310;
    private final Context context;
    private final Consumer<State> publish;
    private final TrainingJobs jobs = new TrainingJobs(this::failed);
    private final Store store;
    private final Engines engines;
    final Imports imports = new Imports();
    private Optional<Game> active = Optional.empty();
    private boolean foreground;

    TrainingController(Context context, Consumer<State> publish) {
        this.context = context;
        this.publish = publish;
        store = new Store(context);
        engines = new Engines(context);
    }

    void open(Bundle saved, Intent intent) {
        if (saved != null && saved.getBoolean("playing")) start(saved);
        else if (saved == null && PgnInput.hasShare(intent)) imports.read(intent);
        else home("");
    }

    void save(Bundle state) {
        active.ifPresent(game -> game.save(state));
    }

    void setForeground(boolean visible) {
        foreground = visible;
        if (visible) active.ifPresent(Game::resumeTurn);
        else active.ifPresent(Game::stopAnalysis);
    }

    void close() {
        active.ifPresent(Game::stopAnalysis);
        jobs.close(engines, store);
    }

    private void page(State state) {
        active.ifPresent(Game::stopAnalysis);
        active = Optional.empty();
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

    void home(String message) {
        page(new Home(message, -1));
        jobs.work(ticket -> {
            engines.close();
            return store.pending();
        }, n -> publish.accept(new Home(message, n)));
    }

    void start(Bundle saved) {
        page(new Loading("Survival"));
        jobs.work(ticket -> store.resume(), session -> {
            if (session == null) { home(""); return; }
            Game game = new Game(session, saved);
            active = Optional.of(game);
            game.render();
            game.resumeTurn();
        });
    }

    Game game() { return active.orElse(null); }

    final class Imports {
        private record Import(Pgn game, String saved) {}

        void read(Intent intent) {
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

        void analyze(Pgn pgn, boolean white, boolean remember) {
            String name = white ? pgn.white : pgn.black;
            String player = name + (white ? " · White" : " · Black");
            page(new Importing(player, 0, 0));
            jobs.work(ticket -> {
                if (remember) store.remember(name);
                if (store.contains(pgn.key(white))) return "This game has already been imported.";
                Map<Integer,Evaluation> found = pgn.extract(white,
                        (c, m) -> engines.evaluate(c, m, Stockfish.Mode.IMPORT),
                        (i, n) -> progress(ticket, player, i, n));
                if (jobs.current(ticket)) store.add(pgn, white, found);
                return found.isEmpty() ? "No blunders found in this game."
                        : found.size() + (found.size() == 1 ? " new position added." : " new positions added.");
            }, TrainingController.this::home);
        }
    }

    interface Change { Survival apply() throws IOException; }

    final class Game extends GameBoard {
        private Optional<Analysis> analysis = Optional.empty();
        private long slideEnd;

        Game(Survival session, Bundle saved) {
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
            if (pending.isPresent()) action = Optional.of(Action.RETRY_ANALYSIS);
            else if (session.phase() == Survival.Phase.OPPONENT) action = Optional.of(Action.RETRY_MAIA);
            emit();
        }

        void perform(Action requested) {
            if (busy() || action.orElse(null) != requested) return;
            switch (requested) {
                case RESTART -> update(session::restart);
                case NEXT -> start(null);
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
                    analysis = Optional.of(new Analysis(session.board(), engines, Stockfish.SURVIVAL_DEPTH));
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
            if (!analysis.isPresent()) analysis = Optional.of(new Analysis(before.board(), engines, Stockfish.SURVIVAL_DEPTH));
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
            update(() -> before.reply(engines.reply(before.board())));
        }

        private void update(Change change) {
            jobs.work(ticket -> {
                Survival next = change.apply();
                if (jobs.current(ticket)) store.save(next);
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
                jobs.work(ticket -> store.pending(), n -> {
                    action = Optional.of(n > 0 ? Action.NEXT : Action.HOME);
                    emit();
                });
            }
        }
    }
}
