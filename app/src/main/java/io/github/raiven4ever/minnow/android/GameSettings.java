package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.SharedPreferences;

public final class GameSettings {
    private static final String AUTO_SAVE = "auto_save";
    private final SharedPreferences preferences;

    GameSettings(Context context) {
        preferences = context.getSharedPreferences("bot_games", Context.MODE_PRIVATE);
    }

    public boolean isAutoSave() { return preferences.getBoolean(AUTO_SAVE, true); }
    public void setAutoSave(boolean enabled) { preferences.edit().putBoolean(AUTO_SAVE, enabled).apply(); }
}
