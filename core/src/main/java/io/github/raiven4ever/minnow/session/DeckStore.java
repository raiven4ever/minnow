package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Schedule;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.RecallOptions;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import java.util.ArrayList;
import java.util.List;

final class DeckStore {
    final Store store;
    DeckStore(Store store) { this.store = store; }

    boolean linked(String key, long source) {
        Database db = store.getWritableDatabase();
        try (Cursor row = db.rawQuery("SELECT id FROM cards WHERE identity=?", new String[]{key})) {
            if (!row.moveToFirst()) return false;
            link(db, row.getLong(0), source);
            return true;
        }
    }

    private static void link(Database db, long id, long source) {
        if (source != 0) db.execSQL("INSERT OR IGNORE INTO card_sources VALUES(?,?)", new Object[]{id, source});
    }

    boolean insert(Database db, Chess board, long source, String origin, String history, String opening) {
        String key = Mistakes.key(board);
        boolean added = !linked(key, source);
        if (added) {
            db.execSQL("INSERT INTO cards(identity,fen,bottom,answer,origin) VALUES(?,?,?,'',?)",
                    key, board.fen(), board.isWhiteToMove() ? 1 : 0, origin);
            link(db, DatabaseUtils.longForQuery(db, "SELECT last_insert_rowid()", null), source);
        }
        if (!history.isEmpty() || !opening.isEmpty()) db.execSQL("INSERT OR IGNORE INTO card_context VALUES(?,?,?)", key, history, opening);
        return added;
    }

    void save(RecallOptions options) {
        store.transaction(db -> RecallStorage.save(db, options));
    }

    Recall.Deck load() { return load(false); }

    Recall.Deck load(boolean dashboard) {
        Database db = store.getReadableDatabase();
        List<Recall.Card> cards = new ArrayList<>();
        RecallOptions options = RecallStorage.read(db);
        String prefix = dashboard ? "SELECT c.id,'',c.bottom,''," : "SELECT c.id,c.fen,c.bottom,c.origin,";
        String sql = prefix + "c.suspended,g.stability,g.difficulty,g.time,g.due,"
                + "g.step,ifnull(g.id,0),g.relearning FROM cards c LEFT JOIN grades g ON g.id="
                + "(SELECT max(id) FROM grades WHERE card=c.id) ORDER BY coalesce(g.due,9223372036854775807),c.id";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) cards.add(RecallStorage.card(c));
        }
        List<Recall.Event> events = new ArrayList<>();
        String history = dashboard ? " WHERE time>=" + options.day(System.currentTimeMillis()).start() : "";
        try (Cursor c = db.rawQuery("SELECT * FROM grades" + history + " ORDER BY id DESC", null)) {
            while (c.moveToNext()) events.add(RecallStorage.event(c));
        }
        java.util.Map<Long,Recall.Source> sources = new java.util.concurrent.ConcurrentHashMap<>();
        if (dashboard) return new Recall.Deck(cards, events, sources, options);
        try (Cursor c = db.rawQuery("SELECT s.card,l.title,l.id FROM card_sources s JOIN library l ON l.id=s.item "
                + "WHERE l.deleted=0 ORDER BY s.item", null)) {
            while (c.moveToNext()) sources.putIfAbsent(c.getLong(0), Recall.Source.read(c));
        }
        try (Cursor c = db.rawQuery("SELECT c.id,h.history,h.opening FROM cards c JOIN card_context h ON h.identity=c.identity", null)) {
            while (c.moveToNext()) sources.put(c.getLong(0), Recall.Source.context(c, sources.get(c.getLong(0))));
        }
        return new Recall.Deck(cards, events, sources, options);
    }

    void grade(Recall.Card card, Schedule.Grade grade, long session, long elapsed) {
        Schedule old = card.schedule();
        RecallOptions options = RecallStorage.read(store.getReadableDatabase());
        Schedule s = old.grade(grade, System.currentTimeMillis(), options, card.id());
        long capped = Math.min(elapsed, options.number(Key.CAP) * 1000L);
        store.transaction(db -> {
            String query = "SELECT coalesce(max(id),0) FROM grades WHERE card=?";
            if (DatabaseUtils.longForQuery(db, query, new String[]{String.valueOf(card.id())}) != card.version())
                throw new IllegalStateException("Already reviewed");
            boolean review = old.last() != 0 && !old.learning();
            boolean interday = old.learning() && old.last() < options.day(s.last()).start();
            boolean leech = review && grade == Schedule.Grade.AGAIN && leech(db, card.id(), options.number(Key.LEECH));
            boolean suspend = leech && options.index(Key.ACTION) == 1;
            db.execSQL("INSERT INTO grades(card,session,grade,elapsed,review,stability,difficulty,time,due,learning,"
                    + "step,relearning,introduced,interday,leech,auto_suspend) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    new Object[]{card.id(), session, grade.name(), capped, review, s.stability(), s.difficulty(),
                            s.last(), s.due(), s.learning(), s.step(), s.relearning(), old.last() == 0, interday, leech, suspend});
            if (suspend) db.execSQL("UPDATE cards SET suspended=1 WHERE id=?", new Object[]{card.id()});
        });
    }

    private static boolean leech(Database db, long id, int threshold) {
        long lapses = 1 + DatabaseUtils.longForQuery(db,
                "SELECT count(*) FROM grades WHERE card=? AND review=1 AND grade='AGAIN'",
                new String[]{String.valueOf(id)});
        return lapses >= threshold && (lapses - threshold) % Math.max(1, (threshold + 1) / 2) == 0;
    }

    void undo(Recall.Event event) {
        store.transaction(db -> {
            db.execSQL("UPDATE cards SET suspended=0 WHERE id IN (SELECT card FROM grades WHERE id=? "
                    + "AND id=(SELECT max(id) FROM grades) AND auto_suspend=1)", new Object[]{event.id()});
            db.delete("grades", "id=? AND id=(SELECT max(id) FROM grades)", new String[]{String.valueOf(event.id())});
        });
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
