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

    final Preferences workspace;
    final GameSettings settings;
    final SurvivalQueue queue;
    final Mistakes mistakes;
    final PhaseSessions phases = new PhaseSessions(this);
    final LibraryTraining training = new LibraryTraining(this);

    Store(Platform context) { this(context, "minnow.db"); }

    Store(Platform context, String database) { this(context, database, new GameSettings(context)); }

    Store(Platform context, String database, GameSettings settings) {
        connection = context.database(database, StoreSchema.VERSION, new StoreSchema());
        workspace = context.preferences("workspace");
        this.settings = settings;
        queue = new SurvivalQueue(this, context.preferences("survival_queue"));
        mistakes = new Mistakes(this, queue.options);
    }

    PhasePool pool(io.github.raiven4ever.minnow.chess.GamePhase phase) {
        return new PhasePool(getWritableDatabase(), phase, PoolRules.read(queue.options, phase), "");
    }

    int pending() {
        Database db = getWritableDatabase();
        LibraryRows.purge(db, System.currentTimeMillis());
        if (!queue.options.getBoolean("loop", false)) queue.stop();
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

    void add(Pgn pgn, boolean white, Map<Integer,Evaluation> found, String manual) {
        transaction(db -> {
            LibraryEntry entry = LibraryEntry.from(pgn);
            long item = LibraryRows.insert(db, entry, entry.title());
            if (!manual.isEmpty()) GameSources.choose(db, item, manual);
            LibraryTraining.insertTraining(db, item, pgn, white, found, pgn.key(white));
        });
    }

    Survival resume() {
        return training.firstPending("", null);
    }

    void save(Survival s) {
        transaction(db -> {
            // Keep the last adaptive target and effective window intact while frozen.
            boolean frozen = s.practice().independent() || settings.window().frozen();
            db.execSQL("UPDATE exercises SET target=CASE WHEN ? THEN target ELSE ? END,streak=?,line=?,attempted=?,grade=?,accuracy=?,recommendation=?,outcome=?"
                    + " WHERE id=? AND outcome IS NULL", frozen ? 1 : 0, s.target(), s.streak(), s.line(), s.attempted(),
                    s.grade() == null ? null : s.grade().name(), s.accuracy(),
                    s.recommendation() == null ? null : s.recommendation().uci(), s.outcome(), s.id());
            if (DatabaseUtils.longForQuery(db, "SELECT changes()", null) != SINGLE_EXERCISE)
                throw new IllegalStateException("Exercise has already ended");
            if (s.outcome() != null && queue.options.getBoolean("loop", false))
                db.execSQL("INSERT OR IGNORE INTO survival_pass VALUES(?)", s.id());
            if (!frozen) db.execSQL("UPDATE player SET effective=? WHERE id=1", new Object[]{s.window()});
        });
    }
}
