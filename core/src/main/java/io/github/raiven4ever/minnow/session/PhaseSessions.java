package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

final class PhaseSessions {
    private final Store store;
    PhaseSessions(Store store) { this.store = store; }

    static void install(Database db) {
        db.execSQL("CREATE TABLE phase_runs(phase TEXT PRIMARY KEY,fen TEXT,white INTEGER,color TEXT,line TEXT,"
                + "streak INTEGER,attempted TEXT,grade TEXT,accuracy REAL,recommendation TEXT)");
    }

    List<String> saved() {
        var result = new ArrayList<String>();
        try (Cursor c = store.getReadableDatabase().rawQuery("SELECT phase FROM phase_runs", null)) {
            while (c.moveToNext()) result.add(c.getString(0));
        }
        return result;
    }

    Survival restore(GamePhase phase) {
        String query = "SELECT fen,white,color,line,streak,attempted,grade,accuracy,recommendation FROM phase_runs WHERE phase=?";
        try (Cursor c = store.getReadableDatabase().rawQuery(query, new String[]{phase.name()})) {
            if (!c.moveToFirst()) return null;
            Chess start = Chess.parse(c.getString(0));
            var practice = new Survival.Practice(c.getInt(1) != 0, Survival.Color.valueOf(c.getString(2)), phase, 0);
            Chess current = Survival.replay(start, c.getString(3));
            store.mistakes.refresh(current);
            return new Survival(-2, start, current, 0, c.getLong(4), GameSettings.DEFAULT_SIZE, c.getString(3),
                    c.getString(5), c.isNull(6) ? null : Evaluation.Grade.valueOf(c.getString(6)), c.getDouble(7),
                    c.isNull(8) ? null : current.resolve(c.getString(8)), null, practice);
        }
    }

    Survival start(GamePhase phase, Survival.Color color, boolean white) {
        Chess board = new Chess();
        if (phase != GamePhase.OPENING) {
            var entry = PhaseSelection.select(store.pool(phase), white, ThreadLocalRandom.current());
            if (entry == null) return null;
            board = Chess.parse(entry.fen());
        }
        return begin(board, new Survival.Practice(white, color, phase, 0));
    }

    Survival begin(Chess board, Survival.Practice practice) {
        Survival game = Survival.begin(-2, board, GameSettings.DEFAULT_SIZE, 0, practice);
        store.mistakes.refresh(board);
        save(game);
        return game;
    }

    void discard(GamePhase phase) {
        store.getWritableDatabase().execSQL("DELETE FROM phase_runs WHERE phase=?", phase.name());
    }

    void save(Survival game) {
        store.transaction(db -> {
            GamePhase phase = game.practice().objective();
            if (phase != GamePhase.OPENING && (game.outcome() != null || game.recommendation() != null))
                store.pool(phase).record(PoolSchema.key(game.start()), game.succeeded());
            if (game.outcome() != null) discard(phase);
            else persist(db, game, phase);
        });
    }

    private static void persist(Database db, Survival game, GamePhase phase) {
        db.execSQL("INSERT OR REPLACE INTO phase_runs VALUES(?,?,?,?,?,?,?,?,?,?)",
                    phase.name(), game.start().fen(), game.practice().white() ? 1 : 0,
                    game.practice().preference().name(), game.line(), game.streak(), game.attempted(),
                    game.grade() == null ? null : game.grade().name(), game.accuracy(),
                    game.recommendation() == null ? null : game.recommendation().uci());
    }

    void capture(Survival previous, Survival next) {
        if (next.line().equals(previous.line()) || next.line().isEmpty()) return;
        GamePhase phase = GamePhase.classify(next.board());
        if (phase.ordinal() <= GamePhase.classify(previous.board()).ordinal() || next.board().outcome() != null) return;
        for (Chess p = previous.board().getPrevious(); p != null; p = p.getPrevious())
            if (GamePhase.classify(p).ordinal() >= phase.ordinal()) return;
        store.getWritableDatabase().execSQL("INSERT OR IGNORE INTO phase_candidates VALUES(?,?,?)",
                PoolSchema.key(next.board()), phase.name(), next.board().fen());
    }
}
