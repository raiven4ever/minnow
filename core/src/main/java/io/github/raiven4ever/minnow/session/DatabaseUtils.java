package io.github.raiven4ever.minnow.session;

final class DatabaseUtils {
    private DatabaseUtils() {}

    static boolean changed(Database db) {
        return longForQuery(db, "SELECT changes()", null) > 0;
    }

    static String sqlEscapeString(String value) { return "'" + value.replace("'", "''") + "'"; }

    static long queryNumEntries(Database db, String table, String condition, String[] args) {
        return longForQuery(db, "SELECT count(*) FROM " + table + " WHERE " + condition, args);
    }

    static long longForQuery(Database db, String sql, String[] args) {
        try (Cursor rows = db.rawQuery(sql, args)) {
            if (!rows.moveToNext()) throw new IllegalStateException("Missing row");
            return rows.getLong(0);
        }
    }

    static String stringForQuery(Database db, String sql, String[] args) {
        try (Cursor rows = db.rawQuery(sql, args)) {
            if (!rows.moveToNext()) throw new IllegalStateException("Missing row");
            return rows.getString(0);
        }
    }
}
