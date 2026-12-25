package io.github.raiven4ever.minnow.android;

import android.content.SharedPreferences;
import io.github.raiven4ever.minnow.session.Preferences;
import java.util.Map;
import java.util.Set;

record MobilePreferences(SharedPreferences source) implements Preferences {
    @Override public Map<String,?> getAll() { return source.getAll(); }
    @Override public boolean getBoolean(String key, boolean fallback) { return source.getBoolean(key, fallback); }
    @Override public int getInt(String key, int fallback) { return source.getInt(key, fallback); }
    @Override public String getString(String key, String fallback) { return source.getString(key, fallback); }
    @Override public Set<String> getStringSet(String key, Set<String> fallback) { return source.getStringSet(key, fallback); }
    @Override public Editor edit() { return new Edit(source.edit()); }

    private record Edit(SharedPreferences.Editor target) implements Editor {
        @Override public Editor putString(String key, String value) { target.putString(key, value); return this; }
        @Override public Editor putBoolean(String key, boolean value) { target.putBoolean(key, value); return this; }
        @Override public Editor putInt(String key, int value) { target.putInt(key, value); return this; }
        @Override public Editor putStringSet(String key, Set<String> value) { target.putStringSet(key, value); return this; }
        @Override public Editor remove(String key) { target.remove(key); return this; }
        @Override public void apply() { target.apply(); }
    }
}
