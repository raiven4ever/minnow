package io.github.raiven4ever.minnow;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

// One instance per player turn. All searches and grading run on the training
// worker. Submission signals the active search directly, ahead of queued work.
final class Analysis {
    interface Source {
        Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control) throws IOException;
        List<Chess.Move> predict(Chess board) throws IOException;
    }

    private static final long BUDGET_MS = 8000;
    private static final long SEARCH_MS = 3000;
    private final Chess board;
    private final Source source;
    private final int depth;
    private final Map<Chess.Move, Evaluation.Score> scores = new HashMap<>();
    private Chess.Move best;
    private Stockfish.Control active;
    private Chess.Move candidate;
    private volatile Chess.Move submitted;
    private volatile boolean cancelled;
    private long deadline;

    Analysis(Chess board, Source source, int depth) {
        this.board = board;
        this.source = source;
        this.depth = depth;
    }

    synchronized boolean submit(Chess.Move move) {
        if (cancelled || submitted != null) throw new IllegalStateException("Turn closed");
        submitted = move;
        if (active != null) {
            if (candidate == null || candidate.equals(move)) active.require();
            else active.cancel();
        }
        return scores.containsKey(move);
    }

    synchronized void cancel() {
        cancelled = true;
        if (active != null) active.cancel();
    }

    private long remaining() {
        return TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
    }

    private boolean thinking() {
        return !cancelled && submitted == null && remaining() > 0;
    }

    void start(Executor worker, Executor prediction) {
        deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(BUDGET_MS);
        worker.execute(() -> {
            if (!thinking() || !prepare(null) || !thinking()) return;
            // A cold ONNX session must not delay a required Stockfish search.
            prediction.execute(() -> {
                if (!thinking()) return;
                try {
                    List<Chess.Move> ranked = source.predict(board);
                    worker.execute(() -> {
                        for (Chess.Move move : ranked) {
                            if (!thinking()) return;
                            if (!move.equals(best) && !prepare(move)) return;
                        }
                    });
                } catch (IOException ignored) {
                    // Prediction is optional. Keep the unrestricted score.
                }
            });
        });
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

    private void search(Chess.Move move, boolean required) throws IOException {
        Stockfish.Control control;
        synchronized (this) {
            if (cancelled || (!required && !thinking())) throw new CancellationException();
            candidate = move;
            control = new Stockfish.Control(depth, required ? 0 : Math.min(SEARCH_MS, remaining()));
            active = control;
            if (required) control.require();
        }
        try {
            Stockfish.Search result = source.search(Stockfish.position(board), move, control);
            Chess.Move resolved;
            try {
                resolved = move == null ? board.resolve(result.move()) : move;
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Stockfish returned an illegal move. Please retry.", invalid);
            }
            synchronized (this) {
                if (cancelled) throw new CancellationException();
                if (move == null) best = resolved;
                scores.put(resolved, result.score());
            }
        } finally {
            synchronized (this) { active = null; }
        }
    }

    Evaluation grade() throws IOException {
        Chess.Move move = submitted;
        if (cancelled || move == null) throw new CancellationException();
        if (best == null) search(null, true);
        if (!scores.containsKey(move)) search(move, true);
        if (cancelled) throw new CancellationException();
        return Evaluation.judge(best, scores.get(best), move, scores.get(move));
    }
}
