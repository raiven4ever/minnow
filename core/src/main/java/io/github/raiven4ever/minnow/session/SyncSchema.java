package io.github.raiven4ever.minnow.session;

final class SyncSchema {
    static final int VERSION = 7;
    private static final String NOW = "CAST((julianday('now')-2440587.5)*86400000 AS INTEGER)";
    private SyncSchema() {}

    static void install(Database db) {
        db.execSQL("CREATE TABLE sync_dirty(kind TEXT, local INTEGER, stamp INTEGER, PRIMARY KEY(kind,local))");
        db.execSQL("CREATE TABLE sync_log(key TEXT PRIMARY KEY, stamp INTEGER, fingerprint TEXT)");
        db.execSQL("CREATE TABLE sync_preferences(name TEXT, field TEXT, value TEXT, PRIMARY KEY(name,field))");
        db.execSQL("CREATE TABLE sync_match(slot INTEGER PRIMARY KEY, token TEXT, skill TEXT,title TEXT,start TEXT,"
                + "moves TEXT,bot TEXT,white INTEGER,rated INTEGER,points REAL,games INTEGER,ended INTEGER,archive TEXT)");
        db.execSQL("INSERT INTO sync_match SELECT slot,hex(randomblob(16)),skill,title,start,moves,bot,white,rated,"
                + "points,games,0,'' FROM match_state");
        identity(db, "library", "hex(randomblob(16))");
        identity(db, "games", "CASE WHEN identity IS NULL THEN hex(randomblob(16)) "
                + "WHEN identity LIKE 'library:%' THEN 'item:' || (SELECT uid FROM library WHERE id=games.item) "
                + "|| ':' || white ELSE 'pgn:' || identity END");
        for (SyncTable table : SyncTable.values()) watch(db, table.name(), table.name(), "rowid");
        watch(db, "grades", "cards", "card");
    }

    private static void identity(Database db, String table, String expression) {
        db.execSQL("ALTER TABLE " + table + " ADD COLUMN uid TEXT");
        db.execSQL("UPDATE " + table + " SET uid=" + expression);
        db.execSQL("CREATE UNIQUE INDEX " + table + "_uid ON " + table + "(uid)");
        db.execSQL("CREATE TRIGGER identify_" + table + " AFTER INSERT ON " + table
                + " WHEN NEW.uid IS NULL BEGIN UPDATE " + table + " SET uid=" + expression + " WHERE id=NEW.id; END");
    }

    private static void watch(Database db, String table, String kind, String field) {
        for (String action : new String[]{"INSERT", "UPDATE", "DELETE"}) {
            String source = "DELETE".equals(action) ? "OLD." : "NEW.";
            db.execSQL("CREATE TRIGGER track_" + table + action + " AFTER " + action + " ON " + table
                    + " BEGIN DELETE FROM sync_dirty WHERE kind='" + kind + "' AND local=" + source + field
                    + "; INSERT INTO sync_dirty VALUES('" + kind + "'," + source + field + "," + NOW + "); END");
        }
    }
}
