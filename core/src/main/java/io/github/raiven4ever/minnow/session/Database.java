package io.github.raiven4ever.minnow.session;

import java.util.*;

public interface Database {
    interface Connection extends AutoCloseable {
        Database open();
        @Override void close();
    }

    interface Schema {
        void onCreate(Database db);
        void onUpgrade(Database db, int previous, int current);
    }

    interface Statement extends AutoCloseable {
        void execute(Object... values);
        @Override void close();
    }

    void beginTransaction();
    void setTransactionSuccessful();
    void endTransaction();
    void execSQL(String sql, Object... args);
    default long insertRow(String sql, Object... values) {
        execSQL(sql, values);
        return DatabaseUtils.longForQuery(this, "SELECT last_insert_rowid()", null);
    }
    Cursor rawQuery(String sql, String[] args);
    Statement compileStatement(String sql);

    default int delete(String table, String where, String[] args) {
        execSQL("DELETE FROM " + table + " WHERE " + where, (Object[]) args);
        return (int) DatabaseUtils.longForQuery(this, "SELECT changes()", null);
    }

    default int update(String table, Map<String,Object> row, String where, String[] args) {
        List<Object> bindings = new ArrayList<>(row.values());
        Collections.addAll(bindings, args);
        execSQL("UPDATE " + table + " SET " + String.join("=?,", row.keySet()) + "=? WHERE " + where, bindings.toArray());
        return (int) DatabaseUtils.longForQuery(this, "SELECT changes()", null);
    }

    default long insert(String table, Map<String,Object> row, boolean ignore) {
        String placeholders = String.join(",", Collections.nCopies(row.size(), "?"));
        return insertRow((ignore ? "INSERT OR IGNORE INTO " : "INSERT INTO ") + table + "("
                + String.join(",", row.keySet()) + ") VALUES(" + placeholders + ")", row.values().toArray());
    }
}
