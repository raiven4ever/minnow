package io.github.raiven4ever.minnow.android;

import android.content.ContentValues;
import android.content.Context;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.Map;
import java.util.function.Consumer;

// Accessed on the single training worker. The first unfinished row owns the active attempt.
final class Store extends SQLiteOpenHelper {
    private static final int ORIGINAL_SCHEMA = 1;
    static final int FILTER_SCHEMA = 6;
    private static final int RECALL_SCHEMA = 5;
    private static final int PRACTICE_SCHEMA = 3;
    private static final int SINGLE_EXERCISE = 1;

    final GameSettings settings;
    final LibraryTraining training = new LibraryTraining(this);

    Store(Context context) { this(context, "minnow.db"); }

    Store(Context context, String database) { this(context, database, new GameSettings(context)); }

    Store(Context context, String database, GameSettings settings) {
        super(context, database, null, FILTER_SCHEMA);
        this.settings = settings;
    }

    @Override public void onCreate(SQLiteDatabase db) {
        LibraryTraining.Schema.createTrainingTables(db);
        LibraryRows.install(db);
        PlayStore.install(db);
        LibraryTraining.Schema.installFilter(db, 0, FILTER_SCHEMA);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion == ORIGINAL_SCHEMA) LibraryRows.migrate(db);
        if (oldVersion < PRACTICE_SCHEMA && newVersion >= PRACTICE_SCHEMA) PlayStore.install(db);
        else if (oldVersion == PRACTICE_SCHEMA) PlayStore.upgradeShortcuts(db);
        if (oldVersion >= PRACTICE_SCHEMA && oldVersion < RECALL_SCHEMA && newVersion >= RECALL_SCHEMA)
            RecallStorage.upgrade(db);
        LibraryTraining.Schema.installFilter(db, oldVersion, newVersion);
    }

    int pending() {
        SQLiteDatabase db = getWritableDatabase();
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
    void transaction(Consumer<SQLiteDatabase> write) {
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
