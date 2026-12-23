package io.github.raiven4ever.minnow.android;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;

/** All calls are made on the serial database worker. IDs are independent of content keys. */
public final class Library {
    public record Item(long id, String title, boolean game, String raw, String fen, long deleted,
                       List<String> collections) {
        public Item { collections = Collections.unmodifiableList(new ArrayList<>(collections)); }
    }
    public record Data(List<Item> items, List<String> collections) {
        public Data {
            items = Collections.unmodifiableList(new ArrayList<>(items));
            collections = Collections.unmodifiableList(new ArrayList<>(collections));
        }
    }

    private final Store store;
    private final LongSupplier clock;

    Library(Store store) { this(store, System::currentTimeMillis); }

    Library(Store store, LongSupplier clock) {
        this.store = store;
        this.clock = clock;
    }

    Data load() {
        SQLiteDatabase db = store.getWritableDatabase();
        return new Data(LibraryRows.list(db, clock.getAsLong()), LibraryRows.names(db));
    }

    long match(boolean game, String raw) {
        String key = LibraryEntry.parse(game, PgnInput.checked(raw)).key();
        String query = "SELECT id FROM library WHERE contentKey=? AND deleted=0 ORDER BY id LIMIT 1";
        try (Cursor rows = store.getReadableDatabase().rawQuery(query, new String[]{key})) {
            return rows.moveToFirst() ? rows.getLong(0) : 0;
        }
    }

    long add(boolean game, String raw, String title, String collection, long reuseId) {
        LibraryEntry entry = LibraryEntry.parse(game, PgnInput.checked(raw));
        String name = title == null ? "" : title.trim();
        String to = collection == null ? "" : collection.trim();
        return LibraryRows.add(store.getWritableDatabase(), entry, name.isEmpty() ? entry.title() : name, to, reuseId);
    }

    private static String required(String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException("Enter a name.");
        return clean;
    }

    void rename(long id, String title) {
        store.getWritableDatabase().execSQL("UPDATE library SET title=? WHERE id=? AND deleted=0",
                new Object[]{required(title), id});
    }

    void create(String collection) {
        store.getWritableDatabase().execSQL("INSERT OR IGNORE INTO collections(name) VALUES(?)",
                new Object[]{required(collection)});
    }

    void remove(List<Long> ids, String from) {
        String name = required(from);
        store.transaction(db -> ids.forEach(id -> Membership.remove(db, id, name)));
    }

    void move(List<Long> ids, String from, String to) {
        String name = required(to);
        String origin = from == null ? "" : from.trim();
        store.transaction(db -> {
            create(name);
            ids.forEach(id -> {
                Membership.copy(db, id, name);
                if (!origin.isEmpty() && !name.equals(origin)) Membership.remove(db, id, origin);
            });
        });
    }

    void trash(List<Long> ids) {
        long now = clock.getAsLong();
        store.transaction(db -> ids.forEach(id -> db.execSQL("UPDATE library SET deleted=? WHERE id=? AND deleted=0",
                new Object[]{now, id})));
    }

    void restore(List<Long> ids) {
        store.transaction(db -> {
            LibraryRows.purge(db, clock.getAsLong());
            ids.forEach(id -> db.execSQL("UPDATE library SET deleted=0 WHERE id=?", new Object[]{id}));
        });
    }

    static final class Membership {
        static void copy(SQLiteDatabase db, long id, String name) {
            db.execSQL("INSERT OR IGNORE INTO memberships(item,name) "
                    + "SELECT id,? FROM library WHERE id=? AND deleted=0", new Object[]{name, id});
        }

        static void remove(SQLiteDatabase db, long id, String name) {
            db.delete("memberships", "item=? AND name=?", new String[]{Long.toString(id), name});
        }
    }
}
