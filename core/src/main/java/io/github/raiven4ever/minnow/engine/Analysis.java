package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

// One instance per player turn. All searches and grading run on the training
// worker. Submission signals the active search directly, ahead of queued work.
public final class Analysis {
    public interface Source {
        Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control) throws IOException;
        List<Chess.Move> predict(Chess board) throws IOException;
    }

    private final Chess board;
    private final Source source;
    private final SearchLimit limit;
    private final Map<Chess.Move, Evaluation.Score> scores = new ConcurrentHashMap<>();
    private final Map<Chess.Move, Stockfish.Search> evidence = new ConcurrentHashMap<>();
    private Chess.Move best;

    public Stockfish.Search getEvidence(Chess.Move move) { return evidence.get(move); }

    private final Guard guard = new Guard();
    private Optional<Stockfish.Control> active = Optional.empty();
    private Chess.Move candidate;
    private final AtomicReference<Chess.Move> submitted = new AtomicReference<>();
    private final AtomicBoolean cancelled = new AtomicBoolean();

    public Analysis(Chess board, Source source, int depth) {
        this(board, source, new SearchLimit(SearchLimit.Kind.DEPTH, depth));
    }

    public Analysis(Chess board, Source source, SearchLimit limit) {
        this.board = board;
        this.source = source;
        this.limit = limit;
    }

    public boolean submit(Chess.Move move) {
        return guard.get(() -> {
            if (cancelled.get() || !submitted.compareAndSet(null, move)) throw new IllegalStateException("Turn closed");
            if (candidate != null && !candidate.equals(move)) active.ifPresent(Stockfish.Control::cancel);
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
        return !cancelled.get() && submitted.get() == null;
    }

    public void start(Executor worker, Executor prediction) {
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
            // Submission, cancellation or an engine failure ends speculation.
            // grade() will request any missing score using the same search limit.
            return false;
        }
    }

    private Stockfish.Control begin(Chess.Move move, boolean required) {
        return guard.get(() -> {
            if (cancelled.get() || (!required && !thinking())) throw new CancellationException();
            candidate = move;
            Stockfish.Control control = new Stockfish.Control(limit);
            active = Optional.of(control);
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
                evidence.put(resolved, result);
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
