package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteStatement;
import io.github.raiven4ever.minnow.session.Cursor;
import io.github.raiven4ever.minnow.session.Database;

public final class MobileDatabase implements Database, AutoCloseable {
    private final SQLiteDatabase db;

    public static MobileDatabase temporary() { return new MobileDatabase(SQLiteDatabase.create(null)); }

    private MobileDatabase(SQLiteDatabase db) { this.db = db; }

    static final class Helper extends SQLiteOpenHelper implements Database.Connection {
        private final Schema schema;
        Helper(Context context, String name, int version, Schema schema) {
            super(context, name, null, version);
            this.schema = schema;
        }
        @Override public Database open() { return new MobileDatabase(getWritableDatabase()); }
        @Override public void onCreate(SQLiteDatabase db) { schema.onCreate(new MobileDatabase(db)); }
        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            schema.onUpgrade(new MobileDatabase(db), oldVersion, newVersion);
        }
    }

    @Override public void beginTransaction() { db.beginTransaction(); }
    @Override public void setTransactionSuccessful() { db.setTransactionSuccessful(); }
    @Override public void endTransaction() { db.endTransaction(); }
    @Override public void execSQL(String sql, Object[] args) { db.execSQL(sql, args); }
    @Override public Cursor rawQuery(String sql, String[] args) { return new Rows(db.rawQuery(sql, args)); }
    @Override public Statement compileStatement(String sql) { return new Bound(db.compileStatement(sql)); }
    @Override public void close() { db.close(); }

    private record Rows(android.database.Cursor rows) implements Cursor {
        @Override public boolean moveToNext() { return rows.moveToNext(); }
        @Override public long getLong(int index) { return rows.getLong(index); }
        @Override public double getDouble(int index) { return rows.getDouble(index); }
        @Override public String getString(int index) { return rows.getString(index); }
        @Override public boolean isNull(int index) { return rows.isNull(index); }
        @Override public void close() { rows.close(); }
    }

    private record Bound(SQLiteStatement statement) implements Statement {
        @Override public void bindLong(int index, long value) { statement.bindLong(index, value); }
        @Override public void bindDouble(int index, double value) { statement.bindDouble(index, value); }
        @Override public void bindString(int index, String value) { statement.bindString(index, value); }
        @Override public void executeInsert() { statement.executeInsert(); }
        @Override public void executeUpdateDelete() { statement.executeUpdateDelete(); }
        @Override public void close() { statement.close(); }
    }
}
