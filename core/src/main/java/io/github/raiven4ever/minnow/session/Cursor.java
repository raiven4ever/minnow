package io.github.raiven4ever.minnow.session;

public interface Cursor extends AutoCloseable {
    boolean moveToNext();
    default boolean moveToFirst() { return moveToNext(); }
    String getString(int index);
    long getLong(int index);
    default int getInt(int index) { return (int) getLong(index); }
    double getDouble(int index);
    boolean isNull(int index);
    @Override void close();
}
