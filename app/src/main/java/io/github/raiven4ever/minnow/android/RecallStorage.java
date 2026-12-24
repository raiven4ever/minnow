package io.github.raiven4ever.minnow.android;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import io.github.raiven4ever.minnow.training.Fsrs;
import io.github.raiven4ever.minnow.training.RecallOptions;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import io.github.raiven4ever.minnow.training.Schedule;
import io.github.raiven4ever.minnow.training.StudyDay;
import java.util.*;

final class RecallStorage {
    private static final String DAY = "day";
    private static final Fsrs.Memory EMPTY = new Fsrs.Memory(0, 0);

    private RecallStorage() {}

    static void install(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE cards(id INTEGER PRIMARY KEY AUTOINCREMENT, identity TEXT UNIQUE, fen TEXT,"
                + " bottom INTEGER, answer TEXT, suspended INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE card_sources(card INTEGER, item INTEGER, PRIMARY KEY(card,item))");
        db.execSQL("CREATE TRIGGER unlink_cards AFTER DELETE ON library BEGIN DELETE FROM card_sources WHERE item=OLD.id; END");
        db.execSQL("CREATE TABLE grades(id INTEGER PRIMARY KEY AUTOINCREMENT, card INTEGER, session INTEGER, "
                + "grade TEXT, elapsed INTEGER, review INTEGER, stability REAL, difficulty REAL, time INTEGER,"
                + "due INTEGER, learning INTEGER)");
        db.execSQL("CREATE INDEX grade_history ON grades(card,id)");
        addSettings(db);
    }

    private static void addSettings(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE recall_options(name TEXT PRIMARY KEY, value TEXT NOT NULL)");
        db.execSQL("ALTER TABLE grades ADD COLUMN step INTEGER DEFAULT -1");
        db.execSQL("ALTER TABLE grades ADD COLUMN relearning INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE grades ADD COLUMN introduced INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE grades ADD COLUMN interday INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE grades ADD COLUMN leech INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE grades ADD COLUMN auto_suspend INTEGER DEFAULT 0");
    }

    static void upgrade(SQLiteDatabase db) {
        addSettings(db);
        db.execSQL("UPDATE grades SET introduced=1 WHERE id IN (SELECT min(id) FROM grades GROUP BY card)");
        db.execSQL("UPDATE grades SET step=0, relearning=EXISTS(SELECT 1 FROM grades p WHERE "
                + "p.card=grades.card AND p.id<=grades.id AND p.review=1) WHERE learning=1");
        replay(db, RecallOptions.defaults(), false);
    }

    static Recall.Card card(Cursor c) {
        Schedule schedule = c.isNull(5) ? Schedule.fresh() :
                new Schedule(c.getDouble(5), c.getDouble(6), c.getLong(7), c.getLong(8), c.getInt(9), c.getInt(11) != 0);
        return new Recall.Card(c.getLong(0), c.getString(1), c.getInt(2) != 0, c.getString(3),
                c.getInt(4) != 0, schedule, c.getLong(10));
    }

    static Recall.Event event(Cursor c) {
        return new Recall.Event(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3),
                c.getLong(4), c.getInt(5) != 0, c.getLong(8), c.getLong(9),
                c.getInt(13) != 0, c.getInt(14) != 0, c.getInt(15) != 0);
    }

    static RecallOptions read(SQLiteDatabase db) {
        Map<Key,String> values = new java.util.concurrent.ConcurrentHashMap<>();
        long day = 0;
        try (Cursor row = db.rawQuery("SELECT name,value FROM recall_options", null)) {
            while (row.moveToNext()) {
                String name = row.getString(0);
                if (DAY.equals(name)) day = row.getLong(1);
                else values.put(Key.valueOf(name), row.getString(1));
            }
        }
        return new RecallOptions(values, day);
    }

    static void save(SQLiteDatabase db, RecallOptions options) {
        RecallOptions old = read(db);
        String put = "INSERT OR REPLACE INTO recall_options VALUES(?,?)";
        db.execSQL(put, new Object[]{DAY, options.overrideDay});
        try (SQLiteStatement statement = db.compileStatement(put)) {
            for (Key key : Key.values()) {
                statement.bindString(1, key.name());
                statement.bindString(2, options.get(key));
                statement.executeInsert();
            }
        }
        if (Arrays.asList(Key.PARAMS, Key.RETENTION, Key.HISTORICAL, Key.CUTOFF, Key.MAX)
                .stream().anyMatch(key -> !options.get(key).equals(old.get(key)))) {
            replay(db, options, options.enabled(Key.RESCHEDULE));
        }
    }

    private static Fsrs.Memory nextMemory(Cursor row, RecallOptions options, Fsrs.Memory before, long gap) {
        long time = row.getLong(3);
        if (time < options.ignoreBefore) {
            double interval = (row.getLong(4) - time) / 86400000.0;
            return options.model.historical(interval, options.number(Key.HISTORICAL));
        }
        return options.model.update(before.stability(), before.difficulty(), gap,
                Schedule.Grade.valueOf(row.getString(2)));
    }

    // Replay in card order so undo still exposes the correct memory for the preceding grade.
    private static void replay(SQLiteDatabase db, RecallOptions options, boolean reschedule) {
        String sql = "SELECT id,card,grade,time,due,learning,"
                + "id=(SELECT max(id) FROM grades p WHERE p.card=g.card) FROM grades g ORDER BY card,id";
        try (Cursor row = db.rawQuery(sql, null);
             SQLiteStatement update = db.compileStatement("UPDATE grades SET stability=?,difficulty=?,due=? WHERE id=?")) {
            long card = -1;
            long previous = 0;
            Fsrs.Memory memory = EMPTY;
            while (row.moveToNext()) {
                long time = row.getLong(3);
                StudyDay day = options.day(time);
                if (card != row.getLong(1)) {
                    card = row.getLong(1);
                    previous = 0;
                    memory = EMPTY;
                }
                long gap = previous == 0 ? 0 : day.daysSince(previous);
                long due = row.getLong(4);
                memory = nextMemory(row, options, memory, gap);
                previous = day.start();
                if (reschedule && row.getInt(5) == 0 && row.getInt(6) != 0) {
                    double interval = options.model.interval(memory.stability(), options.number(Key.RETENTION));
                    due = day.after(Schedule.reviewDays(interval, day, options, card));
                }
                update.bindDouble(1, memory.stability());
                update.bindDouble(2, memory.difficulty());
                update.bindLong(3, due);
                update.bindLong(4, row.getLong(0));
                update.executeUpdateDelete();
            }
        }
    }
}
