package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.session.Cursor;
import io.github.raiven4ever.minnow.session.Database;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

final class Sqlite implements Database.Connection, Database {
    private final String url;
    private final int version;
    private final Schema schema;
    private java.sql.Connection handle;
    private boolean success;

    Sqlite(String url, int version, Schema schema) {
        this.url = url;
        this.version = version;
        this.schema = schema;
    }

    @Override public Database open() {
        if (handle == null) {
            handle = sql(() -> DriverManager.getConnection(url));
            try {
                upgrade();
            } catch (RuntimeException failure) {
                close();
                throw failure;
            }
        }
        return this;
    }

    private void upgrade() {
        beginTransaction();
        try (Cursor row = rawQuery("PRAGMA user_version", null)) {
            if (!row.moveToNext()) throw new IllegalStateException("Missing schema version");
            int old = row.getInt(0);
            if (old > version) throw new IllegalStateException("Newer Minnow required");
            if (old == 0) schema.onCreate(this);
            else if (old < version) schema.onUpgrade(this, old, version);
            execSQL("PRAGMA user_version=" + version);
            setTransactionSuccessful();
        } finally {
            endTransaction();
        }
    }

    @Override public void beginTransaction() { success = false; execSQL("BEGIN IMMEDIATE"); }
    @Override public void setTransactionSuccessful() { success = true; }
    @Override public void endTransaction() { execSQL(success ? "COMMIT" : "ROLLBACK"); }

    @Override public void close() {
        if (handle != null) sql(() -> { handle.close(); return null; });
        handle = null;
    }

    @Override public void execSQL(String query, Object[] values) {
        sql(() -> {
            try (PreparedStatement statement = handle.prepareStatement(query)) {
                bind(statement, values);
                return statement.execute();
            }
        });
    }

    @Override public Cursor rawQuery(String query, String[] values) {
        return sql(() -> {
            try (PreparedStatement statement = handle.prepareStatement(query)) {
                bind(statement, values);
                try (ResultSet rows = statement.executeQuery()) {
                    return new Rows(rows);
                }
            }
        });
    }

    private static void bind(PreparedStatement statement, Object[] values) throws SQLException {
        if (values == null) return;
        for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
    }

    @Override public Statement compileStatement(String query) {
        return new Bound(sql(() -> handle.prepareStatement(query)));
    }

    private interface Action<T> { T run() throws SQLException; }
    private static <T> T sql(Action<T> action) {
        try {
            return action.run();
        } catch (SQLException failure) {
            throw new IllegalStateException("SQLite operation failed", failure);
        }
    }

    private record Bound(PreparedStatement statement) implements Database.Statement {
        @Override public void bindLong(int i, long value) { bind(i, value); }
        @Override public void bindDouble(int i, double value) { bind(i, value); }
        @Override public void bindString(int i, String value) { bind(i, value); }
        private void bind(int index, Object value) { sql(() -> { statement.setObject(index, value); return null; }); }
        @Override public void executeInsert() { sql(statement::executeUpdate); }
        @Override public void executeUpdateDelete() { sql(statement::executeUpdate); }
        @Override public void close() { sql(() -> { statement.close(); return null; }); }
    }

    private static final class Rows implements Cursor {
        private final List<String[]> data = new ArrayList<>();
        private int current = -1;
        Rows(ResultSet source) throws SQLException {
            int count = source.getMetaData().getColumnCount();
            while (source.next()) {
                String[] values = new String[count];
                for (int i = 0; i < count; i++) values[i] = source.getString(i + 1);
                data.add(values);
            }
        }
        @Override public boolean moveToNext() { return ++current < data.size(); }
        @Override public boolean isNull(int i) { return getString(i) == null; }
        @Override public String getString(int i) { return data.get(current)[i]; }
        @Override public double getDouble(int i) { return isNull(i) ? 0 : Double.parseDouble(getString(i)); }
        @Override public long getLong(int i) { return isNull(i) ? 0 : Long.parseLong(getString(i)); }
        @Override public void close() { data.clear(); }
    }
}
