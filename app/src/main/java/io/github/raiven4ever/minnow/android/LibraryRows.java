package io.github.raiven4ever.minnow.android;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.LongSparseArray;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.chess.PgnNotes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class LibraryRows {
    private static final long RETENTION_MS = TimeUnit.DAYS.toMillis(30);

    private LibraryRows() {}

    static void install(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE library(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL,"
                + " game INTEGER NOT NULL, raw TEXT NOT NULL, fen TEXT NOT NULL, contentKey TEXT NOT NULL,"
                + " deleted INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX library_match ON library(contentKey,deleted)");
        db.execSQL("CREATE TABLE sources(item INTEGER, raw TEXT NOT NULL)");
        db.execSQL("CREATE INDEX source_item ON sources(item)");
        db.execSQL("CREATE TABLE collections(name TEXT PRIMARY KEY NOT NULL)");
        db.execSQL("CREATE TABLE memberships(item INTEGER, name TEXT NOT NULL, PRIMARY KEY(item,name))");
        db.execSQL("ALTER TABLE games ADD COLUMN item INTEGER");
        db.execSQL("CREATE INDEX game_item ON games(item,white)");
        db.execSQL("CREATE TRIGGER purge_item AFTER DELETE ON library BEGIN "
                + "DELETE FROM exercises WHERE game IN (SELECT id FROM games WHERE item=OLD.id); "
                + "DELETE FROM games WHERE item=OLD.id; "
                + "DELETE FROM sources WHERE item=OLD.id; "
                + "DELETE FROM memberships WHERE item=OLD.id; END");
    }

    static void migrate(SQLiteDatabase db) {
        install(db);
        Object[] link = new Object[2];
        try (Cursor c = db.rawQuery("SELECT id,pgn FROM games ORDER BY id", null)) {
            while (c.moveToNext()) {
                LibraryEntry entry = LibraryEntry.parse(true, c.getString(1));
                link[0] = insert(db, entry, entry.title());
                link[1] = c.getLong(0);
                db.execSQL("UPDATE games SET item=? WHERE id=?", link);
            }
        }
    }

    static long add(SQLiteDatabase db, LibraryEntry entry, String name, String to, long reuseId) {
        db.beginTransaction();
        try {
            long id = reuseId;
            if (id == 0) id = insert(db, entry, name);
            else reuse(db, entry, id);
            if (!to.isEmpty()) {
                db.execSQL("INSERT OR IGNORE INTO collections(name) VALUES(?)", new Object[]{to});
                Library.Membership.copy(db, id, to);
            }
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    static long insert(SQLiteDatabase db, LibraryEntry entry, String title) {
        ContentValues row = new ContentValues();
        row.put("title", title);
        row.put("game", entry.game());
        row.put("raw", entry.raw());
        row.put("fen", entry.fen());
        row.put("contentKey", entry.key());
        long id = db.insertOrThrow("library", null, row);
        source(db, id, entry.raw());
        return id;
    }

    private static void source(SQLiteDatabase db, long id, String raw) {
        db.execSQL("INSERT INTO sources(item,raw) VALUES(?,?)", new Object[]{id, raw});
    }

    static void reuse(SQLiteDatabase db, LibraryEntry entry, long id) {
        String[] params = {Long.toString(id), entry.key()};
        String query = "SELECT raw FROM library WHERE id=? AND contentKey=? AND deleted=0";
        try (Cursor match = db.rawQuery(query, params)) {
            if (!match.moveToFirst()) throw new IllegalArgumentException("Choose a matching library item.");
            String original = match.getString(0);
            if (original.equals(entry.raw())) return;
            source(db, id, entry.raw());
            if (entry.game()) {
                String merged = PgnInput.checked(PgnNotes.merge(original, entry.raw()));
                db.execSQL("UPDATE library SET raw=? WHERE id=?", new Object[]{merged, id});
            }
        }
    }

    static List<Library.Item> list(SQLiteDatabase db, long now) {
        purge(db, now);
        Memberships memberships = new Memberships(db);
        List<Library.Item> items = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id,title,game,raw,fen,deleted FROM library ORDER BY id DESC", null)) {
            while (c.moveToNext()) {
                long id = c.getLong(0);
                items.add(new Library.Item(id, c.getString(1), c.getInt(2) != 0, c.getString(3),
                        c.getString(4), c.getLong(5), memberships.get(id)));
            }
        }
        return items;
    }

    private static final class Memberships {
        private final LongSparseArray<List<String>> names = new LongSparseArray<>();

        Memberships(SQLiteDatabase db) {
            String query = "SELECT item,name FROM memberships ORDER BY item,name COLLATE NOCASE";
            try (Cursor c = db.rawQuery(query, null)) {
                while (c.moveToNext()) append(c.getLong(0), c.getString(1));
            }
        }

        private void append(long item, String name) {
            if (names.get(item) == null) names.append(item, new ArrayList<>());
            names.get(item).add(name);
        }

        List<String> get(long item) { return names.get(item, Collections.emptyList()); }
    }

    static List<String> names(SQLiteDatabase db) {
        List<String> names = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT name FROM collections ORDER BY name COLLATE NOCASE", null)) {
            while (c.moveToNext()) names.add(c.getString(0));
        }
        return names;
    }

    static void purge(SQLiteDatabase db, long now) {
        db.delete("library", "deleted>0 AND deleted<=?", new String[]{Long.toString(now - RETENTION_MS)});
    }
}
