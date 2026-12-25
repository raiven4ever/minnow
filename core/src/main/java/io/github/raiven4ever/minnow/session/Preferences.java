package io.github.raiven4ever.minnow.session;

import java.util.Map;
import java.util.Set;

public interface Preferences {
    Map<String,?> getAll();
    String getString(String key, String fallback);
    boolean getBoolean(String key, boolean fallback);
    int getInt(String key, int fallback);
    Set<String> getStringSet(String key, Set<String> fallback);
    Editor edit();

    interface Editor {
        Editor putString(String key, String value);
        Editor putBoolean(String key, boolean value);
        Editor putInt(String key, int value);
        Editor putStringSet(String key, Set<String> value);
        Editor remove(String key);
        void apply();
    }
}
