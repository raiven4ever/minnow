package io.github.raiven4ever.minnow.android;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.List;
import java.util.Map;

final class LibraryTraining {
    private final Store store;

    LibraryTraining(Store store) { this.store = store; }

    static final class Schema {
        private Schema() {}

        static void createTrainingTables(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE player(id INTEGER PRIMARY KEY, name TEXT, effective REAL NOT NULL)");
            db.execSQL("INSERT INTO player VALUES(1, NULL, 100)");
            db.execSQL("CREATE TABLE games(id INTEGER PRIMARY KEY, identity TEXT UNIQUE, pgn TEXT,"
                    + " white INTEGER, imported INTEGER)");
            db.execSQL("CREATE TABLE exercises(id INTEGER PRIMARY KEY, game INTEGER, ply INTEGER, fen TEXT,"
                    + " original TEXT, san TEXT, best TEXT, optimal TEXT, played TEXT, originalAccuracy REAL,"
                    + " target INTEGER, streak INTEGER DEFAULT 0, line TEXT DEFAULT '', attempted TEXT,"
                    + " grade TEXT, accuracy REAL, recommendation TEXT, outcome TEXT, UNIQUE(game,ply))");
        }

        static void installFilter(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion >= Store.FILTER_SCHEMA || newVersion < Store.FILTER_SCHEMA) return;
            db.execSQL("ALTER TABLE exercises ADD COLUMN sourceGrade TEXT");
            db.execSQL("ALTER TABLE games ADD COLUMN classified INTEGER NOT NULL DEFAULT 0");
            // Before schema 6 all game exercises came from blunders. Standalone boards have no source grade.
            db.execSQL("UPDATE exercises SET sourceGrade='Blunder' WHERE game IN (SELECT id FROM games WHERE pgn IS NOT NULL)");
        }
    }

    String filter() {
        String names = store.settings.getSurvivalGrades().stream()
                .map(grade -> DatabaseUtils.sqlEscapeString(grade.name()))
                .collect(java.util.stream.Collectors.joining(","));
        return "AND (e.sourceGrade IS NULL OR e.sourceGrade IN (" + names + ")) ";
    }

    String pausedTitle() {
        try (Cursor row = store.getReadableDatabase().rawQuery("SELECT title FROM match_state WHERE slot=1", null)) {
            return row.moveToFirst() ? row.getString(0) : null;
        }
    }

    boolean trained(long item, boolean white) {
        return DatabaseUtils.queryNumEntries(store.getReadableDatabase(), "games", "item=? AND white=? AND classified=1",
                new String[]{Long.toString(item), white ? "1" : "0"}) > 0;
    }

    void train(long item, Pgn pgn, boolean white, Map<Integer,Evaluation> found) {
        store.transaction(db -> {
            String sql = "SELECT coalesce(min(id),0) FROM games WHERE item=? AND white=? AND pgn IS NOT NULL";
            long existing = DatabaseUtils.longForQuery(db, sql, new String[]{Long.toString(item), white ? "1" : "0"});
            if (existing == 0) {
                insertTraining(db, item, pgn, white, found, "library:" + item + ":" + white);
            } else {
                // Fill in missing plies without resetting saved attempts or completed positions.
                insertMoves(db, existing, pgn, found);
                db.execSQL("UPDATE games SET classified=1 WHERE id=?", new Object[]{existing});
            }
        });
    }

    static void insertTraining(SQLiteDatabase db, long item, Pgn pgn, boolean white,
                               Map<Integer,Evaluation> found, String identity) {
        ContentValues game = new ContentValues();
        game.put("identity", identity);
        game.put("item", item);
        game.put("pgn", pgn.raw);
        game.put("white", white);
        game.put("imported", System.currentTimeMillis());
        game.put("classified", 1);
        long id = db.insertOrThrow("games", null, game);
        insertMoves(db, id, pgn, found);
    }

    private static void insertMoves(SQLiteDatabase db, long id, Pgn pgn, Map<Integer,Evaluation> found) {
        List<Chess> positions = pgn.getPositions();
        ContentValues row = new ContentValues();
        for (Map.Entry<Integer,Evaluation> evaluation : found.entrySet()) {
            int ply = evaluation.getKey();
            Chess root = positions.get(ply);
            Chess.Move move = positions.get(ply + 1).getLastMove();
            Evaluation e = evaluation.getValue();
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
            row.put("sourceGrade", e.grade().name());
            db.insertWithOnConflict("exercises", null, row, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    Survival resumeItem(long item, boolean white) {
        String id = Long.toString(item);
        try (Cursor c = store.getReadableDatabase().rawQuery("SELECT fen FROM library "
                + "WHERE id=? AND game=0 AND deleted=0", new String[]{id})) {
            if (c.moveToFirst()) {
                String fen = c.getString(0);
                store.transaction(db -> ensurePosition(db, item, fen));
                return firstPending("AND g.item=?", new String[]{id});
            }
        }
        return pendingGame(item, white);
    }

    // Advancing must never create a fresh attempt for a completed standalone position.
    Survival pendingGame(long item, boolean white) {
        return firstPending("AND g.item=? AND g.white=? AND g.pgn IS NOT NULL",
                new String[]{Long.toString(item), white ? "1" : "0"});
    }

    Survival firstPending(String selection, String[] args) {
        SQLiteDatabase db = store.getWritableDatabase();
        String query = "SELECT e.id,g.pgn,e.ply,p.effective,e.target,e.streak,e.line,e.attempted,"
                + "e.grade,e.accuracy,e.recommendation,e.fen FROM exercises e JOIN games g ON g.id=e.game "
                + "JOIN library l ON l.id=g.item JOIN player p ON p.id=1 WHERE l.deleted=0 AND e.outcome IS NULL "
                + filter() + selection + " ORDER BY e.id LIMIT 1";
        try (Cursor c = db.rawQuery(query, args)) {
            if (!c.moveToFirst()) return null;
            long id = c.getLong(0);
            Chess start = c.isNull(1) ? Chess.parse(c.getString(11))
                    : new Pgn(c.getString(1)).getPositions().get(c.getInt(2));
            double window = Math.max(10, c.getDouble(3));
            if (!Double.isFinite(window)) window = 100;
            if (c.isNull(4)) {
                Survival active = Survival.begin(id, start, window, Survival.target(window));
                store.save(active);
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

    private static void ensurePosition(SQLiteDatabase db, long item, String fen) {
        String sql = "SELECT count(*) FROM exercises e JOIN games g ON g.id=e.game "
                + "WHERE g.item=? AND e.outcome IS NULL";
        if (DatabaseUtils.longForQuery(db, sql, new String[]{Long.toString(item)}) != 0) return;
        Chess start = Chess.parse(fen);
        if (start.outcome() != null) throw new IllegalArgumentException("This position has already ended.");
        ContentValues game = new ContentValues();
        game.put("item", item);
        game.put("white", start.isWhiteToMove());
        game.put("imported", System.currentTimeMillis());
        long id = db.insertOrThrow("games", null, game);
        ContentValues row = new ContentValues();
        row.put("game", id);
        row.put("ply", 0);
        row.put("fen", fen);
        db.insertOrThrow("exercises", null, row);
    }
}
