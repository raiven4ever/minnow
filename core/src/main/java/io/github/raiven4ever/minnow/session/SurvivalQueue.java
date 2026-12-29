package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Survival;
import java.util.ArrayList;
import java.util.List;

/** Local playback state. Removing an entry never changes its library or exercise records. */
final class SurvivalQueue {
    record Entry(long id, String title, boolean white, int pending, String target) {}
    record Screen(List<Entry> entries, List<String> phases) implements TrainingController.State {}
    record Completion(int remaining, boolean lastInGame) {}

    private static final String RESET = "UPDATE exercises SET target=NULL,streak=0,line='',attempted=NULL,"
            + "grade=NULL,accuracy=NULL,recommendation=NULL,outcome=NULL WHERE outcome IS NOT NULL AND id IN (";
    private static final String VISIBLE = " FROM exercises e JOIN games g ON g.id=e.game "
            + "JOIN library l ON l.id=g.item WHERE l.deleted=0 ";
    private final Store store;
    final Preferences options;

    SurvivalQueue(Store store, Preferences options) {
        this.store = store;
        this.options = options;
    }

    static void install(Database db) {
        db.execSQL("CREATE TABLE survival_removed(game INTEGER PRIMARY KEY)");
        db.execSQL("CREATE TABLE survival_pass(exercise INTEGER PRIMARY KEY)");
        db.execSQL("CREATE TRIGGER forget_survival AFTER DELETE ON games BEGIN "
                + "DELETE FROM survival_removed WHERE game=old.id; END");
        db.execSQL("CREATE TRIGGER forget_pass AFTER DELETE ON exercises BEGIN "
                + "DELETE FROM survival_pass WHERE exercise=old.id; END");
    }

    String order() {
        return options.getBoolean("shuffle", false)
                ? " ORDER BY (e.id=" + Long.parseLong(options.getString("current", "0")) + ") DESC,random()" : " ORDER BY e.id";
    }

    void pin(long id) {
        if (options.getBoolean("shuffle", false)) options.edit().putString("current", Long.toString(id)).apply();
    }

    int stop() {
        return store.getWritableDatabase().delete("survival_pass", "1=1", new String[0]);
    }

    Screen screen() {
        var entries = new ArrayList<Entry>();
        String sql = "SELECT g.id,l.title,g.white,sum(e.outcome IS NULL),g.customTarget "
                + "FROM games g JOIN library l ON l.id=g.item JOIN exercises e ON e.game=g.id "
                + "LEFT JOIN survival_pass p ON p.exercise=e.id WHERE l.deleted=0 " + store.training.filter()
                + "GROUP BY g.id HAVING sum(e.outcome IS NULL)>0 OR count(p.exercise)>0 ORDER BY g.id";
        try (Cursor c = store.getReadableDatabase().rawQuery(sql, null)) {
            while (c.moveToNext()) entries.add(new Entry(c.getLong(0), c.getString(1), c.getInt(2) != 0,
                    c.getInt(3), c.getString(4)));
        }
        return new Screen(entries, store.phases.saved());
    }

    void remove(long game) {
        store.transaction(db -> {
            db.execSQL("INSERT OR IGNORE INTO survival_removed SELECT id FROM games WHERE id=?", game);
            db.execSQL("DELETE FROM survival_pass WHERE exercise IN (SELECT id FROM exercises WHERE game=?)", game);
        });
    }

    // Explicit Library launches may replay a finished game. Restoring or advancing never does.
    Survival open(long item, boolean white) {
        return open(item, white, null);
    }

    Survival open(long item, boolean white, ExerciseSetup setup) {
        store.transaction(db -> {
            if (setup != null) {
                String fen = DatabaseUtils.stringForQuery(db, "SELECT coalesce(max(fen),'') FROM library WHERE id=? AND game=0",
                        new String[]{Long.toString(item)});
                if (!fen.isEmpty()) LibraryTraining.ensurePosition(db, item, fen);
                setup.apply(db, item, white);
            }
            String where = "item=? AND (white=? OR pgn IS NULL)";
            db.execSQL("DELETE FROM survival_removed WHERE game IN (SELECT id FROM games WHERE " + where + ")",
                    item, white ? 1 : 0);
            String game = " AND g.item=? AND g.white=? AND g.pgn IS NOT NULL";
            String visible = VISIBLE + store.training.filter() + game;
            String[] args = {Long.toString(item), white ? "1" : "0"};
            if (DatabaseUtils.longForQuery(db, "SELECT count(*)" + visible + " AND e.outcome IS NULL", args) == 0)
                db.execSQL(RESET + "SELECT e.id" + visible + ")", item, white ? 1 : 0);
        });
        return store.training.resumeItem(item, white);
    }

    Completion completed(long exercise) {
        int remaining = store.pending();
        if (exercise < 0) return new Completion(remaining, true);
        var db = store.getWritableDatabase();
        String sql = "SELECT count(*)" + VISIBLE + store.training.filter()
                + "AND e.outcome IS NULL AND g.id=(SELECT game FROM exercises WHERE id=?)";
        return new Completion(remaining, DatabaseUtils.longForQuery(db, sql, new String[]{Long.toString(exercise)}) == 0);
    }

    Survival replay(long exercise, boolean wholePass) {
        store.transaction(db -> {
            String selection = wholePass ? "AND e.id IN (SELECT exercise FROM survival_pass)"
                    : "AND g.id=(SELECT game FROM exercises WHERE id=?)";
            db.execSQL(RESET + "SELECT e.id" + VISIBLE + store.training.filter() + selection + ")",
                    wholePass ? new Object[0] : new Object[]{exercise});
            if (wholePass) {
                db.execSQL("UPDATE games SET white=(random() & 1) WHERE colorChoice='RANDOM' AND pgn IS NULL "
                        + "AND id IN (SELECT e.game FROM exercises e JOIN survival_pass p ON p.exercise=e.id "
                        + "WHERE e.outcome IS NULL AND e.line='')");
                db.execSQL("DELETE FROM survival_pass");
            }
        });
        options.edit().remove("current").apply();
        return wholePass ? store.resume() : store.training.firstPending(
                "AND g.id=(SELECT game FROM exercises WHERE id=?)", new String[]{Long.toString(exercise)});
    }
}
