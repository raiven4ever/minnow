package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.EnumSet;
import java.util.Set;

/** Durable work, independent of a screen ticket or an engine lifetime. */
final class Mistakes {
    static final String ENABLED = "autoRecall";
    static final Set<Grade> GRADES = java.util.Collections.unmodifiableSet(
            EnumSet.of(Grade.Inaccuracy, Grade.Mistake, Grade.Blunder));
    private static final String PENDING = "pending";
    private final Store store;
    private final Preferences options;
    private final java.util.Map<String,String> status = new java.util.concurrent.ConcurrentHashMap<>();
    record Task(String key, String fen) {}

    Mistakes(Store store, Preferences options) {
        this.store = store;
        this.options = options;
    }

    static void install(Database db) {
        db.execSQL("CREATE TABLE enrollment(identity TEXT PRIMARY KEY,fen TEXT,history TEXT,failed INTEGER DEFAULT 0,"
                + "retry INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE card_context(identity TEXT PRIMARY KEY,history TEXT)");
        db.execSQL("CREATE TRIGGER forget_context AFTER DELETE ON cards BEGIN "
                + "DELETE FROM card_context WHERE identity=old.identity; END");
    }

    static String key(Chess board) { return LibraryEntry.parse(false, board.fen()).key(); }

    boolean accepts(Grade grade) {
        return GRADES.contains(grade) && options.getBoolean(ENABLED, true)
                && options.getBoolean(ENABLED + grade, true);
    }

    void capture(Chess before, Grade grade) {
        if (!accepts(grade) || before.outcome() != null) return;
        String identity = key(before);
        if (known(identity)) return;
        store.getWritableDatabase().execSQL("INSERT OR IGNORE INTO enrollment(identity,fen,history) VALUES(?,?,?)",
                identity, before.fen(), new AnalysisSession(before).notation());
        status.putIfAbsent(identity, PENDING);
    }

    void refresh(Chess board) {
        String identity = key(board);
        if (known(identity)) return;
        try (Cursor c = store.getReadableDatabase().rawQuery("SELECT failed FROM enrollment WHERE identity=?",
                new String[]{identity})) {
            if (c.moveToNext()) status.put(identity, c.getInt(0) == 0 ? PENDING : "failed");
            else status.remove(identity);
        }
    }

    private boolean known(String identity) {
        if (!new DeckStore(store).linked(identity, 0)) return false;
        status.put(identity, "added");
        return true;
    }

    String state(Chess board) { return status.getOrDefault(key(board), ""); }

    Task next(long now) {
        String query = "SELECT identity,fen FROM enrollment WHERE retry<=? ORDER BY retry,rowid LIMIT 1";
        try (Cursor c = store.getReadableDatabase().rawQuery(query, new String[]{Long.toString(now)})) {
            return c.moveToNext() ? new Task(c.getString(0), c.getString(1)) : null;
        }
    }

    void failed(Task task, long now) {
        store.getWritableDatabase().execSQL("UPDATE enrollment SET failed=1,retry=? WHERE identity=?",
                now + 60_000, task.key());
        status.put(task.key(), "failed");
    }

    void finish(String identity, String history) {
        store.transaction(db -> {
            db.execSQL("INSERT OR IGNORE INTO card_context SELECT identity,history FROM enrollment "
                    + "WHERE identity=? AND history<>''", identity);
            if (!history.isEmpty()) db.execSQL("INSERT OR IGNORE INTO card_context VALUES(?,?)", identity, history);
            db.execSQL("DELETE FROM enrollment WHERE identity=?", identity);
        });
        status.put(identity, "added");
    }
}
