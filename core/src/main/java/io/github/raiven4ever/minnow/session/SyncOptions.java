package io.github.raiven4ever.minnow.session;

import java.util.*;

final class SyncOptions {
    private static final String BOTS = "bots";
    private final Platform platform;
    private final Database db;

    SyncOptions(Platform platform, Database db) {
        this.platform = platform;
        this.db = db;
    }

    void collect() {
        capture("home");
        capture("bot_games");
        capture(BOTS);
    }

    private void capture(String name) {
        Preferences prefs = platform.preferences(name);
        for (var entry : prefs.getAll().entrySet()) {
            String field = entry.getKey();
            if (!allowed(name, field)) continue;
            Object data = entry.getValue();
            String value = data instanceof Set<?> ? grades(prefs, field) : data.toString();
            String stamp = BOTS.equals(name) ? platform.preferences("bot_dates").getString(field,"1")
                    : prefs.getString(field.startsWith("last_") ? "sync_recent" : "sync_options","1");
            captureField(name, field, value, stamp);
        }
    }

    private static String grades(Preferences prefs, String field) {
        return String.join(",", new TreeSet<>(prefs.getStringSet(field, Collections.emptySet())));
    }

    private static boolean allowed(String name, String field) {
        return switch (name) {
            case BOTS -> true;
            case "home" -> "manual".equals(field) || "show_last_played".equals(field);
            case "bot_games" -> field.startsWith("last_") || "survival_grades".equals(field) || "auto_save".equals(field);
            default -> false;
        };
    }

    private void captureField(String name, String field, String value, String stamp) {
        try (Cursor row = db.rawQuery("SELECT value FROM sync_preferences WHERE name=? AND field=?",
                new String[]{name,field})) {
            if (row.moveToNext() && value.equals(row.getString(0))) return;
        }
        db.execSQL("INSERT OR REPLACE INTO sync_preferences VALUES(?,?,?)", new Object[]{name,field,value});
        db.execSQL("UPDATE sync_dirty SET stamp=? WHERE kind='sync_preferences' AND local=last_insert_rowid()",
                new Object[]{stamp});
    }

    void publish() {
        try (Cursor row = db.rawQuery("SELECT name,field,value FROM sync_preferences", null)) {
            while (row.moveToNext()) {
                String name = row.getString(0);
                String field = row.getString(1);
                if (!allowed(name, field)) throw new IllegalArgumentException("Unknown preference");
                write(platform.preferences(name).edit(), name, field, row.getString(2));
            }
        }
    }

    private static void write(Preferences.Editor edit, String name, String field, String value) {
        if (BOTS.equals(name)) edit.putString(field, value);
        else switch (field) {
            case "manual", "show_last_played", "auto_save", "last_white", "last_rated" ->
                    edit.putBoolean(field, Boolean.parseBoolean(value));
            case "survival_grades" -> edit.putStringSet(field, new TreeSet<>(Arrays.asList(value.split(","))));
            default -> edit.putString(field, value);
        }
        edit.apply();
    }
}
