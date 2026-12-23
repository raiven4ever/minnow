package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

// One instance per player turn. All searches and grading run on the training
// worker. Submission signals the active search directly, ahead of queued work.
public final class Analysis {
    public interface Source {
        Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control) throws IOException;
        List<Chess.Move> predict(Chess board) throws IOException;
    }

    private static final long BUDGET_MS = 8000;
    private static final long SEARCH_MS = 3000;
    private final Chess board;
    private final Source source;
    private final int depth;
    private final Map<Chess.Move, Evaluation.Score> scores = new ConcurrentHashMap<>();
    private Chess.Move best;
    private final Guard guard = new Guard();
    private Optional<Stockfish.Control> active = Optional.empty();
    private Chess.Move candidate;
    private final AtomicReference<Chess.Move> submitted = new AtomicReference<>();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private long deadline;

    public Analysis(Chess board, Source source, int depth) {
        this.board = board;
        this.source = source;
        this.depth = depth;
    }

    public boolean submit(Chess.Move move) {
        return guard.get(() -> {
            if (cancelled.get() || !submitted.compareAndSet(null, move)) throw new IllegalStateException("Turn closed");
            active.ifPresent(control -> {
                if (candidate == null || candidate.equals(move)) control.require();
                else control.cancel();
            });
            return scores.containsKey(move);
        });
    }

    public void cancel() {
        guard.run(() -> {
            cancelled.set(true);
            active.ifPresent(Stockfish.Control::cancel);
        });
    }

    private boolean thinking() {
        return !cancelled.get() && submitted.get() == null && deadline - System.nanoTime() > 0;
    }

    public void start(Executor worker, Executor prediction) {
        deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(BUDGET_MS);
        worker.execute(() -> {
            if (!thinking() || !prepare(null) || !thinking()) return;
            // A cold ONNX session must not delay a required Stockfish search.
            prediction.execute(() -> predict(worker));
        });
    }

    private void predict(Executor worker) {
        if (!thinking()) return;
        try {
            List<Chess.Move> ranked = source.predict(board);
            worker.execute(() -> prepareRanked(ranked));
        } catch (IOException ignored) {
            // Prediction is optional. Keep the unrestricted score.
        }
    }

    private void prepareRanked(List<Chess.Move> ranked) {
        for (Chess.Move move : ranked) {
            if (!thinking()) return;
            if (!move.equals(best) && !prepare(move)) return;
        }
    }

    private boolean prepare(Chess.Move move) {
        try {
            search(move, false);
            return true;
        } catch (IOException | CancellationException ignored) {
            // Submission, budget exhaustion or an engine failure ends speculation.
            // grade() will request any missing score with a fresh time limit.
            return false;
        }
    }

    private Stockfish.Control begin(Chess.Move move, boolean required) {
        return guard.get(() -> {
            if (cancelled.get() || (!required && !thinking())) throw new CancellationException();
            candidate = move;
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            Stockfish.Control control = new Stockfish.Control(depth, required ? 0 : Math.min(SEARCH_MS, remaining));
            active = Optional.of(control);
            if (required) control.require();
            return control;
        });
    }

    private void search(Chess.Move move, boolean required) throws IOException {
        Stockfish.Control control = begin(move, required);
        try {
            Stockfish.Search result = source.search(Stockfish.position(board), move, control);
            Chess.Move resolved;
            try {
                resolved = move == null ? board.resolve(result.move()) : move;
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Stockfish returned an illegal move. Please retry.", invalid);
            }
            guard.run(() -> {
                if (cancelled.get()) throw new CancellationException();
                if (move == null) best = resolved;
                scores.put(resolved, result.score());
            });
        } finally {
            guard.run(() -> active = Optional.empty());
        }
    }

    public Evaluation grade() throws IOException {
        Chess.Move move = submitted.get();
        if (cancelled.get() || move == null) throw new CancellationException();
        if (best == null) search(null, true);
        if (!scores.containsKey(move)) search(move, true);
        if (cancelled.get()) throw new CancellationException();
        return Evaluation.judge(best, scores.get(best), move, scores.get(move));
    }
}
