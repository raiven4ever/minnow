package io.github.raiven4ever.minnow.session;

import java.util.*;

/** Apply only data for the fixed schema. No SQL or column names come from a peer. */
final class Replica {
    private final Database db;
    private final Snapshot local;

    Replica(Database db) {
        this.db = db;
        local = new Snapshot(db);
    }

    String export() { return SyncRecord.JSON.toJson(local.records.values()); }

    boolean merge(String json) {
        List<SyncRecord> changes = new ArrayList<>();
        for (SyncRecord row : SyncRecord.JSON.fromJson(json, SyncRecord[].class)) {
            SyncRecord prior = local.records.get(row.key());
            if (!row.deleted() && !SyncRecord.key(row.table(), row.values()).equals(row.key()))
                throw new IllegalArgumentException("Invalid record identity");
            if (row.newer(prior)) changes.add(row);
        }
        changes.sort(Comparator.comparing(SyncRecord::table));
        for (SyncRecord row : changes) apply(row);
        if (!changes.isEmpty()) MatchMerge.reconcileRating(db);
        db.execSQL("DELETE FROM sync_dirty");
        return !changes.isEmpty();
    }

    private void apply(SyncRecord row) {
        Long id = local.ids.get(row.key());
        if (row.deleted()) {
            if (id != null) remove(row.table(), id);
        } else {
            if (row.table() == SyncTable.sync_match) MatchMerge.accept(db, local.records.get(row.key()), row);
            write(row, id);
        }
        Snapshot.remember(db, row);
    }

    private void remove(SyncTable table, long id) {
        String[] arg = {Long.toString(id)};
        if (table == SyncTable.cards) {
            db.delete("grades", "card=?", arg);
            db.delete("card_sources", "card=?", arg);
        }
        db.delete(table.name(), "rowid=?", arg);
    }

    private void write(SyncRecord row, Long id) {
        SyncTable table = row.table();
        Map<String,Object> fields = table.local(db, row.values());
        for (var field : fields.entrySet())
            if (table.parent(field.getKey()) != null && Long.valueOf(0L).equals(field.getValue())) return;
        long saved;
        if (id == null) saved = db.insert(table.name(), fields, false);
        else {
            saved = id;
            db.update(table.name(), fields, "rowid=?", new String[]{Long.toString(id)});
        }
        if (table == SyncTable.cards) replaceGrades(saved, row.history());
    }

    private void replaceGrades(long card, List<List<String>> history) {
        db.delete("grades", "card=?", new String[]{Long.toString(card)});
        Object[] args = new Object[16];
        args[0] = card;
        for (List<String> event : history) {
            if (event.size() != args.length - 1) throw new IllegalArgumentException("Invalid review");
            for (int i = 0; i < event.size(); i++) args[i + 1] = event.get(i);
            db.execSQL("INSERT INTO grades(card," + SyncTable.HISTORY + ") VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", args);
        }
    }
}
