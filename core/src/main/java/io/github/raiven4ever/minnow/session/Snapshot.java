package io.github.raiven4ever.minnow.session;

import java.util.*;

/** Capture local edits in the same transaction as the last-seen versions. */
final class Snapshot {
    private final Database db;
    final Map<String,SyncRecord> records = new java.util.concurrent.ConcurrentSkipListMap<>();
    final Map<String,Long> ids = new java.util.concurrent.ConcurrentSkipListMap<>();
    private final Map<String,Long> dirty = new java.util.concurrent.ConcurrentSkipListMap<>();

    Snapshot(Database db) {
        this.db = db;
        try (Cursor c = db.rawQuery("SELECT kind,local,stamp FROM sync_dirty", null)) {
            while (c.moveToNext()) dirty.put(c.getString(0) + c.getLong(1), c.getLong(2));
        }
        for (SyncTable table : SyncTable.values()) read(table);
        reconcile();
    }

    private void read(SyncTable table) {
        try (Cursor c = db.rawQuery(table.query(), null)) {
            while (c.moveToNext()) {
                long id = c.getLong(0);
                List<String> values = columns(c, 1, table.fields.size());
                normalize(table, values, c);
                if (table == SyncTable.games && values.get(2) != null && values.get(2).startsWith("library:"))
                    values.set(2, "library:");
                String key = SyncRecord.key(table, values);
                List<List<String>> events = table == SyncTable.cards ? history(id) : Collections.emptyList();
                long stamp = dirty.getOrDefault(table.name() + id, 1L);
                records.put(key, SyncRecord.of(key, stamp, values, events));
                ids.put(key, id);
            }
        }
    }

    // Android CursorWindow and SQLite JDBC use different text conversions for REAL values.
    private static void normalize(SyncTable table, List<String> values, Cursor row) {
        switch (table) {
            case ratings -> decimal(values, row, 1, 1);
            case player -> decimal(values, row, 2, 1);
            case sync_match -> decimal(values, row, 9, 1);
            case exercises -> {
                decimal(values, row, 8, 1);
                decimal(values, row, 14, 1);
            }
            default -> { /* Text and integer fields already have a common representation. */ }
        }
    }

    private static void decimal(List<String> values, Cursor row, int field, int offset) {
        if (!row.isNull(field + offset)) values.set(field, Double.toString(row.getDouble(field + offset)));
    }

    private static List<String> columns(Cursor c, int start, int count) {
        List<String> row = new ArrayList<>(count);
        for (int i = start; i < count + start; i++) row.add(c.isNull(i) ? null : c.getString(i));
        return row;
    }

    private List<List<String>> history(long card) {
        List<List<String>> rows = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT " + SyncTable.HISTORY + " FROM grades WHERE card=? ORDER BY id",
                new String[]{Long.toString(card)})) {
            while (c.moveToNext()) {
                List<String> event = columns(c, 0, 15);
                decimal(event, c, 4, 0);
                decimal(event, c, 5, 0);
                rows.add(event);
            }
        }
        return rows;
    }

    private void reconcile() {
        Set<String> changed = new TreeSet<>(records.keySet());
        try (Cursor c = db.rawQuery("SELECT key,stamp,fingerprint FROM sync_log", null)) {
            while (c.moveToNext()) {
                String key = c.getString(0);
                long time = c.getLong(1);
                SyncRecord current = records.getOrDefault(key, SyncRecord.removed(key, System.currentTimeMillis()));
                if (current.fingerprint().equals(c.getString(2))) {
                    changed.remove(key);
                    records.put(key, current.at(time));
                } else {
                    records.put(key, current.at(Math.max(current.stamp(), time + 1)));
                    changed.add(key);
                }
            }
        }
        for (String key : changed) remember(db, records.get(key));
        db.execSQL("DELETE FROM sync_dirty");
    }

    static void remember(Database db, SyncRecord row) {
        db.execSQL("INSERT OR REPLACE INTO sync_log VALUES(?,?,?)",
                new Object[]{row.key(), row.stamp(), row.fingerprint()});
    }
}
