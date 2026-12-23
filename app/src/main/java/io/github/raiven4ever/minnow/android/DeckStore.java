package io.github.raiven4ever.minnow.android;

import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import io.github.raiven4ever.minnow.training.Schedule;
import java.util.ArrayList;
import java.util.List;

final class DeckStore {
    private final Store store;
    DeckStore(Store store) { this.store = store; }

    static void install(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE cards(id INTEGER PRIMARY KEY AUTOINCREMENT, identity TEXT UNIQUE, fen TEXT,"
                + " bottom INTEGER, answer TEXT, suspended INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE card_sources(card INTEGER, item INTEGER, PRIMARY KEY(card,item))");
        db.execSQL("CREATE TRIGGER unlink_cards AFTER DELETE ON library BEGIN DELETE FROM card_sources WHERE item=OLD.id; END");
        db.execSQL("CREATE TABLE grades(id INTEGER PRIMARY KEY AUTOINCREMENT, card INTEGER, session INTEGER, "
                + "grade TEXT, elapsed INTEGER, review INTEGER, stability REAL, difficulty REAL, time INTEGER,"
                + "due INTEGER, learning INTEGER)");
        db.execSQL("CREATE INDEX grade_history ON grades(card,id)");
    }

    boolean linked(String key, long source) {
        SQLiteDatabase db = store.getWritableDatabase();
        try (Cursor row = db.rawQuery("SELECT id FROM cards WHERE identity=?", new String[]{key})) {
            if (!row.moveToFirst()) return false;
            link(db, row.getLong(0), source);
            return true;
        }
    }

    private static void link(SQLiteDatabase db, long id, long source) {
        if (source != 0) db.execSQL("INSERT OR IGNORE INTO card_sources VALUES(?,?)", new Object[]{id, source});
    }

    void enroll(String key, String fen, boolean bottom, String answer, long source) {
        store.transaction(db -> {
            db.execSQL("INSERT INTO cards(identity,fen,bottom,answer) VALUES(?,?,?,?)",
                    new Object[]{key, fen, bottom, answer});
            link(db, DatabaseUtils.longForQuery(db, "SELECT last_insert_rowid()", null), source);
        });
    }

    Recall.Deck load() {
        SQLiteDatabase db = store.getReadableDatabase();
        List<Recall.Card> cards = new ArrayList<>();
        String sql = "SELECT c.id,c.fen,c.bottom,c.answer,c.suspended,g.stability,g.difficulty,g.time,g.due,"
                + "g.learning,ifnull(g.id,0) FROM cards c LEFT JOIN grades g ON g.id="
                + "(SELECT max(id) FROM grades WHERE card=c.id) ORDER BY coalesce(g.due,9223372036854775807),c.id";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) cards.add(read(c));
        }
        List<Recall.Event> events = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT * FROM grades ORDER BY id DESC", null)) {
            while (c.moveToNext()) events.add(event(c));
        }
        java.util.Map<Long,Recall.Source> sources = new java.util.concurrent.ConcurrentHashMap<>();
        try (Cursor c = db.rawQuery("SELECT s.card,l.title,l.id FROM card_sources s JOIN library l ON l.id=s.item "
                + "WHERE l.deleted=0 ORDER BY s.item", null)) {
            while (c.moveToNext()) sources.putIfAbsent(c.getLong(0), Recall.Source.read(c));
        }
        return new Recall.Deck(cards, events, System.currentTimeMillis(), sources);
    }

    private static Recall.Card read(Cursor c) {
        Schedule schedule = c.isNull(5) ? Schedule.fresh() :
                new Schedule(c.getDouble(5), c.getDouble(6), c.getLong(7), c.getLong(8), c.getInt(9) != 0);
        return new Recall.Card(c.getLong(0), c.getString(1), c.getInt(2) != 0, c.getString(3),
                c.getInt(4) != 0, schedule, c.getLong(10));
    }

    private static Recall.Event event(Cursor c) {
        return new Recall.Event(c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3),
                c.getLong(4), c.getInt(5) != 0, c.getLong(8), c.getLong(9));
    }

    void grade(Recall.Card card, Schedule.Grade grade, long session, long elapsed) {
        Schedule old = card.schedule();
        Schedule s = old.grade(grade, System.currentTimeMillis());
        store.transaction(db -> {
            String query = "SELECT coalesce(max(id),0) FROM grades WHERE card=?";
            if (DatabaseUtils.longForQuery(db, query, new String[]{String.valueOf(card.id())}) != card.version())
                throw new IllegalStateException("Already reviewed");
            db.execSQL("INSERT INTO grades(card,session,grade,elapsed,review,stability,difficulty,time,due,learning)"
                    + " VALUES(?,?,?,?,?,?,?,?,?,?)", new Object[]{card.id(), session, grade.name(), elapsed,
                    old.last() != 0 && !old.learning(), s.stability(), s.difficulty(), s.last(), s.due(), s.learning()});
        });
    }

    void undo(Recall.Event event) {
        store.getWritableDatabase().delete("grades", "id=? AND id=(SELECT max(id) FROM grades)",
                new String[]{String.valueOf(event.id())});
    }

    void change(long id, boolean delete) {
        store.transaction(db -> {
            if (delete) {
                String[] arg = {String.valueOf(id)};
                db.delete("grades", "card=?", arg);
                db.delete("card_sources", "card=?", arg);
                db.delete("cards", "id=?", arg);
            } else db.execSQL("UPDATE cards SET suspended=1-suspended WHERE id=?", new Object[]{id});
        });
    }
}
