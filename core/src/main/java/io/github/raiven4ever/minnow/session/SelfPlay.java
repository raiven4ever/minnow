package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.SearchLimit;
import io.github.raiven4ever.minnow.engine.Stockfish;
import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One bounded, resumable game. Each idle step makes at most one engine move. */
final class SelfPlay {
    interface Source {
        Chess.Move move(Chess board, BooleanSupplier available) throws IOException;
        Evaluation.Score evaluate(Chess board) throws IOException;
    }

    static Source engines(Engines engines) {
        return new Source() {
            @Override public Chess.Move move(Chess board, BooleanSupplier available) throws IOException { return engines.reply(board, 1800, 1.0); }
            @Override public Evaluation.Score evaluate(Chess board) throws IOException {
                var limit = new SearchLimit(SearchLimit.Kind.NODES, 12_000);
                return engines.search(Stockfish.position(board), null, Stockfish.Control.study(limit)).score();
            }
        };
    }

    private static final int MAX_PLIES = 240;
    private final Store store;
    private final Source source;
    private Chess board = new Chess();
    private GamePhase current = GamePhase.OPENING;
    private int plies;
    private String recipe = "";
    private java.util.function.Predicate<GamePhase> compatible = phase -> true;

    static SelfPlay configured(Store store, Engines engines, Generation config, java.util.function.Predicate<GamePhase> compatible) {
        var evaluation = engines(engines);
        var match = new SelfPlay(store, new Source() {
            @Override public Chess.Move move(Chess position, BooleanSupplier available) throws IOException {
                var player = position.isWhiteToMove() ? config.white() : config.black();
                if (player.maia()) return engines.move(position, player);
                try (var engine = new io.github.raiven4ever.minnow.training.PlayerEngine(engines.context.executable(player.engine().executable))) {
                    return engine.play(position, player, available);
                }
            }
            @Override public Evaluation.Score evaluate(Chess position) throws IOException { return evaluation.evaluate(position); }
        });
        match.board = config.start();
        match.current = io.github.raiven4ever.minnow.chess.GameLine.phase(match.board);
        match.recipe = config.key();
        match.compatible = compatible;
        return match;
    }

    SelfPlay(Store store, Source source) {
        this.source = source;
        this.store = store;
    }

    boolean step(BooleanSupplier available, GamePhase requested) throws IOException {
        require(available);
        Chess.Move move = source.move(board, available);
        require(available);
        if (move == null || !board.legal().contains(move)) return false;
        Chess next = board.play(move);
        if (next.outcome() != null) return false;
        var phase = current.advance(next);
        if (phase != current && compatible.test(phase)) {
            PhasePool pool = new PhasePool(store.getWritableDatabase(), phase, store.pool(phase).rules, recipe);
            if (requested == phase || pool.needsMaterial())
                admit(pool, next, PhasePool.Origin.GENERATED, available);
        }
        board = next;
        current = phase;
        plies++;
        return plies < MAX_PLIES && phase != GamePhase.ENDGAME && phase != requested;
    }

    boolean admit(PhasePool pool, Chess position, PhasePool.Origin origin, BooleanSupplier available) throws IOException {
        if (position.outcome() != null || GamePhase.classify(position) != pool.phase) return false;
        require(available);
        Evaluation.Score score = source.evaluate(position);
        require(available);
        if (score == null || score.mate() && origin != PhasePool.Origin.MANUAL) return false;
        int cp = position.isWhiteToMove() ? score.value() : -score.value();
        return pool.admit(position, origin, cp);
    }

    static void require(BooleanSupplier available) {
        if (!available.getAsBoolean()) throw new CancellationException();
    }

    boolean contributed(GamePhase requested, BooleanSupplier available) throws IOException {
        var db = store.getWritableDatabase();
        String key, fen, phase;
        String sql = "SELECT identity,phase,fen FROM phase_candidates "
                + (requested == null ? "" : "WHERE phase=? ") + "ORDER BY rowid LIMIT 1";
        try (Cursor c = db.rawQuery(sql, requested == null ? null : new String[]{requested.name()})) {
            if (!c.moveToNext()) return false;
            key = c.getString(0);
            phase = c.getString(1);
            fen = c.getString(2);
        }
        admit(store.pool(GamePhase.valueOf(phase)), Chess.parse(fen), PhasePool.Origin.PLAYER, available);
        db.execSQL("DELETE FROM phase_candidates WHERE identity=?", key);
        return true;
    }
}
