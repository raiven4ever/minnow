package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.session.Preferences;
import java.io.*;
import java.nio.file.*;
import java.util.*;

final class Settings implements Preferences {
    private final Path file;
    private final Properties values = new Properties();

    Settings(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                values.load(in);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }

    @Override public Map<String,?> getAll() {
        Map<String,String> result = new TreeMap<>();
        values.forEach((key, value) -> result.put(key.toString(), value.toString()));
        return result;
    }
    @Override public String getString(String key, String fallback) { return values.getProperty(key, fallback); }
    @Override public boolean getBoolean(String key, boolean fallback) {
        return Boolean.parseBoolean(getString(key, Boolean.toString(fallback)));
    }
    @Override public int getInt(String key, int fallback) { return Integer.parseInt(getString(key, Integer.toString(fallback))); }
    @Override public Set<String> getStringSet(String key, Set<String> fallback) {
        return values.containsKey(key) ? new TreeSet<>(Arrays.asList(values.getProperty(key).split(","))) : fallback;
    }
    @Override public Editor edit() { return new Edit(); }

    private synchronized void save(Map<String,String> changes) {
        Properties next = new Properties();
        next.putAll(values);
        changes.forEach((key, value) -> {
            if (value == null) next.remove(key);
            else next.put(key, value);
        });
        if (values.equals(next)) return;
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(tmp)) { next.store(out, "Minnow"); }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            values.clear();
            values.putAll(next);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private final class Edit implements Editor {
        private final Map<String,String> changes = new TreeMap<>();
        @Override public Editor putString(String key, String value) { changes.put(key, value); return this; }
        @Override public Editor putBoolean(String key, boolean value) { return putString(key, Boolean.toString(value)); }
        @Override public Editor putInt(String key, int value) { return putString(key, Integer.toString(value)); }
        @Override public Editor putStringSet(String key, Set<String> value) { return putString(key, String.join(",", new TreeSet<>(value))); }
        @Override public Editor remove(String key) { return putString(key, null); }
        @Override public void apply() { save(changes); }
    }
}
