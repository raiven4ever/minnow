package io.github.raiven4ever.minnow;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

// Owns one activity's training session. All state transitions run on the main thread.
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
                   boolean promoting, Action action) implements State {}

    static final int SLIDE_MS = 310;
    private final Context context;
    private final Consumer<State> publish;
    private final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final ExecutorService PREDICTION = Executors.newSingleThreadExecutor();
    private static final int LIMIT = 512 * 1024;
    private final Store store;
    private final Engines engines;
    private volatile int generation;
    private boolean busy;
    private Survival session;
    private Analysis analysis;
    private Chess.Move pending;
    private boolean foreground;
    private long slideEnd;
    private Position position;
    private int selected = -1;
    private Chess.Move promotion;
    private String status;
    private Action action;

    TrainingController(Context context, Consumer<State> publish) {
        this.context = context;
        this.publish = publish;
        store = new Store(context);
        engines = new Engines(context);
    }

    void open(Bundle saved, Intent intent) {
        if (saved != null && saved.getBoolean("playing")) start(saved);
        else if (saved == null && hasShare(intent)) read(intent);
        else home();
    }

    private static boolean hasShare(Intent intent) {
        // Android can relaunch a task from the original SEND intent with its extras stripped.
        return Intent.ACTION_SEND.equals(intent.getAction())
                && (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
                && (intent.hasExtra(Intent.EXTRA_TEXT) || intent.hasExtra(Intent.EXTRA_STREAM)
                    || intent.getClipData() != null || intent.getData() != null);
    }

    void share(Intent intent) {
        if (hasShare(intent)) read(intent);
    }

    void save(Bundle state) {
        state.putBoolean("playing", session != null && session.outcome() == null);
        if (pending != null) {
            state.putLong("exercise", session.id());
            state.putString("line", session.line());
            state.putString("move", pending.uci());
        }
    }

    void resume() {
        foreground = true;
        resumeTurn();
    }

    void pause() {
        foreground = false;
        stopAnalysis();
    }

    private void stopAnalysis() {
        if (analysis != null) analysis.cancel();
        analysis = null;
    }

    void close() {
        stopAnalysis();
        generation++;
        WORK.execute(() -> { engines.close(); store.close(); });
        main.removeCallbacksAndMessages(null);
    }

    private void page(State state) {
        stopAnalysis();
        pending = promotion = null;
        slideEnd = 0;
        generation++;
        busy = false;
        session = null;
        selected = -1;
        position = null;
        publish.accept(state);
    }

    interface Task<T> { T run(int ticket) throws Exception; }

    private <T> void work(Task<T> task, Consumer<T> done) {
        busy = true;
        int ticket = ++generation;
        WORK.execute(() -> {
            if (ticket != generation) return;
            try {
                T value = task.run(ticket);
                main.post(() -> {
                    if (ticket != generation) return;
                    busy = false;
                    done.accept(value);
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (ticket != generation) return;
                    busy = false;
                    String message = e instanceof IllegalArgumentException || e instanceof IOException
                            ? e.getMessage() : "Could not save or load training data.";
                    if (e instanceof SecurityException || e instanceof FileNotFoundException)
                        message = "Cannot open this file. Choose the PGN again.";
                    if (session != null) {
                        if (pending != null && e instanceof CancellationException) {
                            resumeTurn();
                            return;
                        }
                        status = message;
                        action = pending != null ? Action.RETRY_ANALYSIS :
                                session.phase() == Survival.Phase.OPPONENT ? Action.RETRY_MAIA : action;
                        emit();
                    } else {
                        page(new Failure(message));
                    }
                });
            }
        });
    }

    void home() { home(""); }

    private void home(String message) {
        page(new Home(message, -1));
        work(ticket -> {
            engines.close();
            return store.pending();
        }, n -> publish.accept(new Home(message, n)));
    }

    private String payload(Intent intent) throws IOException {
        Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (uri == null) uri = intent.getData();
        if (uri == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0)
            uri = intent.getClipData().getItemAt(0).getUri();
        if (uri == null) {
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (text == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0)
                text = intent.getClipData().getItemAt(0).getText();
            if (text != null && text.length() <= LIMIT) return text.toString();
            throw new IOException("Share the game as PGN text or a .pgn file.");
        }
        if (!"content".equals(uri.getScheme())) throw new IOException("Choose a PGN using the file picker.");
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("Cannot read game.");
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (out.size()+n > LIMIT) throw new IOException("Choose one game under 512 KB.");
                out.write(buffer,0,n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (SecurityException ex) { throw new IOException("Choose the file again to grant access."); }
    }

    private record Import(Pgn game, String saved) {}

    void read(Intent intent) {
        page(new Loading("Reading game…"));
        work(ticket -> new Import(new Pgn(payload(intent)), store.name()), data -> {
            Pgn game = data.game();
            Boolean known = game.identify(data.saved());
            if (known != null) {
                analyze(game, known, false);
                return;
            }
            publish.accept(new Choose(game, data.saved()));
        });
    }

    void analyze(Pgn pgn, boolean white, boolean remember) {
        String name = white ? pgn.white : pgn.black;
        String player = name + (white ? " · White" : " · Black");
        page(new Importing(player, 0, 0));
        work(ticket -> {
            if (remember) store.remember(name);
            if (store.contains(pgn.key(white))) return "This game has already been imported.";
            Map<Integer,Evaluation> found = pgn.extract(white, (c,m) -> engines.evaluate(c,m,Stockfish.Mode.IMPORT), (i,n) -> {
                if (ticket != generation) throw new CancellationException();
                main.post(() -> {
                    if (ticket != generation) return;
                    publish.accept(new Importing(player, i, n));
                });
            });
            if (ticket == generation) store.add(pgn, white, found);
            return found.isEmpty() ? "No blunders found in this game."
                    : found.size() + (found.size() == 1 ? " new position added." : " new positions added.");
        }, this::home);
    }

    void start() { start(null); }

    private void start(Bundle saved) {
        page(new Loading("Survival"));
        work(ticket -> store.resume(), active -> {
            if (active == null) { home(""); return; }
            session = active;
            if (saved != null && active.phase() == Survival.Phase.PLAYER
                    && saved.getLong("exercise") == active.id() && active.line().equals(saved.getString("line")))
                pending = active.board().resolve(saved.getString("move"));
            render();
            resumeTurn();
        });
    }

    void perform(Action requested) {
        if (busy || action != requested || session == null) return;
        switch (requested) {
            case RESTART -> update(session::restart);
            case NEXT -> start();
            case HOME -> home();
            case RETRY_ANALYSIS -> submit(pending);
            case RETRY_MAIA -> opponent();
        }
    }

    void promote(int index) {
        Chess.Move move = promotion;
        if (move == null) return;
        promotion = null;
        if (index < 0) emit();
        else {
            String pieces = session.board().white ? "QRBN" : "qrbn";
            submit(new Chess.Move(move.from(), move.to(), pieces.charAt(index)));
        }
    }

    void tap(int square) {
        if (busy || pending != null || session == null || session.phase() != Survival.Phase.PLAYER) return;
        Chess c = session.board();
        for (Chess.Move m : c.legal()) {
            if (m.from() != selected || m.to() != square) continue;
            if (m.promotion() == '.') submit(m);
            else {
                promotion = m;
                emit();
            }
            return;
        }
        char piece = c.board.charAt(square);
        selected = square != selected && piece != '.' && Character.isUpperCase(piece) == c.white ? square : -1;
        showBoard();
    }

    private void resumeTurn() {
        if (!foreground || busy || session == null) return;
        if (session.phase() == Survival.Phase.PLAYER && analysis == null) {
            if (pending != null) submit(pending);
            else {
                analysis = new Analysis(session.board(), engines, Stockfish.SURVIVAL_DEPTH);
                analysis.start(WORK, PREDICTION);
            }
        } else if (session.phase() == Survival.Phase.OPPONENT) {
            int ticket = generation;
            main.postDelayed(() -> {
                if (ticket == generation && foreground && !busy) opponent();
            }, Math.max(0, slideEnd - android.os.SystemClock.uptimeMillis()));
        }
    }

    private void submit(Chess.Move move) {
        Survival before = session;
        long start = android.os.SystemClock.uptimeMillis();
        boolean retry = pending != null && analysis != null;
        if (pending == null) slideEnd = start + SLIDE_MS;
        if (analysis == null) analysis = new Analysis(before.board(), engines, Stockfish.SURVIVAL_DEPTH);
        Analysis turn = analysis;
        boolean ready = !retry && turn.submit(move);
        pending = move;
        selected = -1;
        action = null;
        status = before.board().san(move);
        showBoard();
        update(() -> {
            Evaluation grade = turn.grade();
            android.util.Log.d("Minnow", "Grade readyAtSubmit=" + ready + " latency="
                    + (android.os.SystemClock.uptimeMillis() - start) + " ms");
            return before.submit(move, grade);
        });
        int ticket = generation;
        main.postDelayed(() -> {
            if (ticket == generation && busy && analysis == turn && pending != null)
                setStatus(context.getString(R.string.checking, before.board().san(move)));
        }, 250);
    }

    private void opponent() {
        Survival before = session;
        action = null;
        setStatus(context.getString(R.string.maia_thinking));
        update(() -> before.reply(engines.reply(before.board())));
    }

    private void update(Callable<Survival> change) {
        work(ticket -> {
            Survival next = change.call();
            if (ticket == generation) store.save(next);
            return next;
        }, next -> {
            stopAnalysis();
            pending = null;
            session = next;
            render();
            resumeTurn();
        });
    }

    private void showBoard() {
        Chess c = session.board();
        if (pending != null) c = c.play(pending);
        long targets = 0;
        if (selected >= 0) for (Chess.Move m : c.legal())
            if (m.from() == selected) targets |= 1L << m.to();
        Chess.Move last = c == session.start() ? null : c.last;
        position = new Position(c.board, session.start().white, selected, targets, last, session.recommendation());
        emit();
    }

    private void setStatus(String text) {
        status = text;
        emit();
    }

    private void emit() {
        publish.accept(new Playing(session, position, status, pending != null, promotion != null, action));
    }

    private void render() {
        Survival s = session;
        action = null;
        status = switch (s.phase()) {
            case PLAYER -> context.getString(
                    s.board().check(s.board().white) ? R.string.check : R.string.turn,
                    context.getString(s.board().white ? R.string.white : R.string.black));
            case OPPONENT -> context.getString(R.string.maia_thinking);
            case REVIEW -> context.getString(R.string.attempt_ended);
            case COMPLETE -> context.getString(R.string.complete);
        };
        if (s.phase() == Survival.Phase.REVIEW) action = Action.RESTART;
        long remaining = slideEnd - android.os.SystemClock.uptimeMillis();
        if (s.phase() == Survival.Phase.REVIEW && remaining > 0 && position != null) {
            emit();
            main.postDelayed(() -> { if (session == s) showBoard(); }, remaining);
        } else showBoard();
        if (s.phase() == Survival.Phase.COMPLETE) {
            work(ticket -> store.pending(), n -> {
                action = n > 0 ? Action.NEXT : Action.HOME;
                emit();
            });
        }
    }
}
