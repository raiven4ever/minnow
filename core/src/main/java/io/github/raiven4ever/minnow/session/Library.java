package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.LibraryEntry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/** All calls are made on the serial database worker. IDs are independent of content keys. */
public final class Library {
    public record Item(long id, String title, boolean game, String raw, String fen, long deleted,
                       List<String> collections, int moves) {
        public Item { collections = Collections.unmodifiableList(new ArrayList<>(collections)); }

        boolean matches(String kind, String folder) {
            if (deleted > 0) return "trash".equals(kind);
            return switch (kind) {
                case "folder" -> collections.contains(folder);
                case "games" -> game;
                case "positions" -> !game;
                case "all" -> true;
                case "trash" -> false;
                default -> throw new IllegalArgumentException(kind);
            };
        }
    }
    public record Data(List<Item> items, List<String> collections, Map<Long,Map<String,String>> setups) {
        public Data(List<Item> items, List<String> collections) { this(items, collections, Map.of()); }
        static final Data EMPTY = new Data(Collections.emptyList(), Collections.emptyList());

        private static final String NAME = "Name";
        List<String> query(String kind, String order, String folder) {
            var result = items.stream().filter(row -> row.matches(kind, folder));
            if (NAME.equals(order)) result = result.sorted(Comparator.comparing(Item::title, String.CASE_INSENSITIVE_ORDER));
            return result.map(row -> Long.toString(row.id())).collect(java.util.stream.Collectors.toList());
        }

        Item find(long id) {
            // LibraryRows loads newest first.
            int low = 0, high = items.size() - 1;
            while (low <= high) {
                int mid = (low + high) >>> 1;
                Item row = items.get(mid);
                if (row.id() == id) return row;
                if (row.id() > id) low = mid + 1;
                else high = mid - 1;
            }
            return null;
        }

        public Data {
            setups = Collections.unmodifiableMap(new java.util.concurrent.ConcurrentHashMap<>(setups));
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
        Database db = store.getWritableDatabase();
        return new Data(LibraryRows.list(db, clock.getAsLong()), LibraryRows.names(db), ExerciseSetup.load(db));
    }

    long match(boolean game, String raw) {
        String key = LibraryEntry.parse(game, Document.checked(raw)).key();
        String query = "SELECT id FROM library WHERE contentKey=? AND deleted=0 ORDER BY id LIMIT 1";
        try (Cursor rows = store.getReadableDatabase().rawQuery(query, new String[]{key})) {
            return rows.moveToFirst() ? rows.getLong(0) : 0;
        }
    }

    long add(boolean game, String raw, String title, String collection, long reuseId) {
        LibraryEntry entry = LibraryEntry.parse(game, Document.checked(raw));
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
        static void copy(Database db, long id, String name) {
            db.execSQL("INSERT OR IGNORE INTO memberships(item,name) "
                    + "SELECT id,? FROM library WHERE id=? AND deleted=0", new Object[]{name, id});
        }

        static void remove(Database db, long id, String name) {
            db.delete("memberships", "item=? AND name=?", new String[]{Long.toString(id), name});
        }
    }
}
