package io.github.raiven4ever.minnow.session;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

public final class SavedState {
    private final Map<String,String> values = new ConcurrentHashMap<>();

    public void putString(String key, String value) { values.put(key, value); }
    public void putBoolean(String key, boolean value) { putString(key, Boolean.toString(value)); }
    public void putLong(String key, long value) { putString(key, Long.toString(value)); }
    public long getLong(String key) { return Long.parseLong(values.getOrDefault(key,"0")); }
    public boolean getBoolean(String key) { return Boolean.parseBoolean(values.get(key)); }
    public String getString(String key) { return values.get(key); }
    public void save(java.util.function.BiConsumer<String,String> writer) { values.forEach(writer); }
}
