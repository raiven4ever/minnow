package io.github.raiven4ever.minnow.android;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

// Accessed on the single training worker. The first unfinished row owns the active attempt.
final class Store extends SQLiteOpenHelper {
    private static final int SINGLE_EXERCISE = 1;

    Store(Context context) { super(context, "minnow.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE player(id INTEGER PRIMARY KEY, name TEXT, effective REAL NOT NULL)");
        db.execSQL("INSERT INTO player VALUES(1, NULL, 100)");
        db.execSQL("CREATE TABLE games(id INTEGER PRIMARY KEY, identity TEXT UNIQUE, pgn TEXT,"
                + " white INTEGER, imported INTEGER)");
        db.execSQL("CREATE TABLE exercises(id INTEGER PRIMARY KEY, game INTEGER, ply INTEGER, fen TEXT,"
                + " original TEXT, san TEXT, best TEXT, optimal TEXT, played TEXT, originalAccuracy REAL,"
                + " target INTEGER, streak INTEGER DEFAULT 0, line TEXT DEFAULT '', attempted TEXT,"
                + " grade TEXT, accuracy REAL, recommendation TEXT, outcome TEXT, UNIQUE(game,ply))");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Unknown database version");
    }

    int pending() {
        return (int) DatabaseUtils.queryNumEntries(getReadableDatabase(), "exercises", "outcome IS NULL");
    }

    String name() {
        return DatabaseUtils.stringForQuery(getReadableDatabase(), "SELECT name FROM player WHERE id=1", null);
    }

    void remember(String name) {
        getWritableDatabase().execSQL("UPDATE player SET name=? WHERE id=1", new Object[]{name});
    }

    boolean contains(String key) {
        return DatabaseUtils.queryNumEntries(getReadableDatabase(), "games", "identity=?", new String[]{key}) > 0;
    }

    // SQLiteOpenHelper owns the connection until the controller closes this store.
    private void transaction(Consumer<SQLiteDatabase> write) {
        Transaction.run(getWritableDatabase(), write);
    }

    private static final class Transaction {
        static void run(SQLiteDatabase db, Consumer<SQLiteDatabase> write) {
            db.beginTransaction();
            try {
                write.accept(db);
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }
    }

    void add(Pgn pgn, boolean white, Map<Integer,Evaluation> found) {
        transaction(db -> {
            ContentValues game = new ContentValues();
            game.put("identity", pgn.key(white));
            game.put("pgn", pgn.raw);
            game.put("white", white);
            game.put("imported", System.currentTimeMillis());
            long id = db.insertOrThrow("games", null, game);
            List<Chess> positions = pgn.getPositions();
            ContentValues row = new ContentValues();
            for (Map.Entry<Integer,Evaluation> item : found.entrySet()) {
                int ply = item.getKey();
                Chess root = positions.get(ply);
                Chess.Move move = positions.get(ply + 1).getLastMove();
                Evaluation e = item.getValue();
                row.clear();
                row.put("game", id);
                row.put("ply", ply);
                row.put("fen", root.fen());
                row.put("original", move.uci());
                row.put("san", root.san(move));
                row.put("best", e.best().uci());
                row.put("optimal", e.optimal().toString());
                row.put("played", e.played().toString());
                row.put("originalAccuracy", e.accuracy());
                db.insertOrThrow("exercises", null, row);
            }
        });
    }

    Survival resume() {
        SQLiteDatabase db = getWritableDatabase();
        String query = "SELECT e.id,g.pgn,e.ply,p.effective,e.target,e.streak,e.line,e.attempted,"
                + "e.grade,e.accuracy,e.recommendation FROM exercises e JOIN games g ON g.id=e.game "
                + "JOIN player p ON p.id=1 WHERE e.outcome IS NULL ORDER BY e.id LIMIT 1";
        try (Cursor c = db.rawQuery(query, null)) {
            if (!c.moveToFirst()) return null;
            long id = c.getLong(0);
            Chess start = new Pgn(c.getString(1)).getPositions().get(c.getInt(2));
            double window = Math.max(10, c.getDouble(3));
            if (!Double.isFinite(window)) window = 100;
            if (c.isNull(4)) {
                Survival active = Survival.begin(id, start, window, Survival.target(window));
                save(active);
                return active;
            }
            Chess current = start;
            String line = c.getString(6);
            if (!line.isEmpty()) for (String move : line.split(" ")) current = current.play(current.resolve(move));
            return new Survival(id, start, current, c.getLong(4), c.getLong(5), window,
                    line, c.getString(7), c.isNull(8) ? null : Evaluation.Grade.valueOf(c.getString(8)),
                    c.getDouble(9), c.isNull(10) ? null : current.resolve(c.getString(10)), null);
        }
    }

    void save(Survival s) {
        transaction(db -> {
            ContentValues v = new ContentValues();
            v.put("target", s.target());
            v.put("streak", s.streak());
            v.put("line", s.line());
            v.put("attempted", s.attempted());
            v.put("grade", s.grade() == null ? null : s.grade().name());
            v.put("accuracy", s.accuracy());
            v.put("recommendation", s.recommendation() == null ? null : s.recommendation().uci());
            v.put("outcome", s.outcome());
            int changed = db.update("exercises", v, "id=? AND outcome IS NULL", new String[]{Long.toString(s.id())});
            if (changed != SINGLE_EXERCISE)
                throw new IllegalStateException("Exercise has already ended");
            db.execSQL("UPDATE player SET effective=? WHERE id=1", new Object[]{s.window()});
        });
    }
}
