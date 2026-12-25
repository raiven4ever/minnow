package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.Map;
import java.util.function.Consumer;

// Accessed on the single training worker. The first unfinished row owns the active attempt.
final class Store implements AutoCloseable {
    private static final int SINGLE_EXERCISE = 1;

    private final Database.Connection connection;
    Database getWritableDatabase() { return connection.open(); }
    Database getReadableDatabase() { return connection.open(); }
    @Override public void close() { connection.close(); }

    final GameSettings settings;
    final LibraryTraining training = new LibraryTraining(this);

    Store(Platform context) { this(context, "minnow.db"); }

    Store(Platform context, String database) { this(context, database, new GameSettings(context)); }

    Store(Platform context, String database, GameSettings settings) {
        connection = context.database(database, SyncSchema.VERSION, new StoreSchema());
        this.settings = settings;
    }

    int pending() {
        Database db = getWritableDatabase();
        LibraryRows.purge(db, System.currentTimeMillis());
        return (int) DatabaseUtils.longForQuery(db, "SELECT count(*) FROM exercises e "
                + "JOIN games g ON e.game=g.id JOIN library l ON g.item=l.id "
                + "WHERE l.deleted=0 AND e.outcome IS NULL " + training.filter(), null);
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
    void transaction(Consumer<Database> write) {
        Transaction.run(getWritableDatabase(), write);
    }

    private static final class Transaction {
        static void run(Database db, Consumer<Database> write) {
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
            LibraryEntry entry = LibraryEntry.from(pgn);
            long item = LibraryRows.insert(db, entry, entry.title());
            LibraryTraining.insertTraining(db, item, pgn, white, found, pgn.key(white));
        });
    }

    Survival resume() {
        return training.firstPending("", null);
    }

    void save(Survival s) {
        transaction(db -> {
            var v = new java.util.LinkedHashMap<String,Object>();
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
