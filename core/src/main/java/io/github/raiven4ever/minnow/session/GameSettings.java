package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.engine.SearchLimit;
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind;
import io.github.raiven4ever.minnow.training.Exercises;
import io.github.raiven4ever.minnow.training.Match;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class GameSettings {
    private static final String AUTO_SAVE = "auto_save";
    private static final String SURVIVAL = "survival_grades";
    private static final String LIMIT = "survival_limit";
    private static final String LAST_SKILL = "last_skill";
    private static final String LAST_TITLE = "last_title";
    private static final String LAST_START = "last_start";
    private static final String LAST_WHITE = "last_white";
    private static final String LAST_RATED = "last_rated";
    private final Preferences preferences;

    GameSettings(Platform context) {
        this(context.preferences("bot_games"));
    }

    GameSettings(Preferences preferences) {
        this.preferences = preferences;
    }

    public Set<Grade> getSurvivalGrades() {
        Set<String> saved = preferences.getStringSet(SURVIVAL, Collections.emptySet());
        EnumSet<Grade> selected = EnumSet.noneOf(Grade.class);
        for (Grade grade : Grade.values()) if (saved.contains(grade.name())) selected.add(grade);
        return selected.isEmpty() ? Exercises.DEFAULT_GRADES : Collections.unmodifiableSet(selected);
    }

    public int amount(Kind kind) {
        int saved = preferences.getInt(LIMIT + kind.name(), kind.initial);
        return kind.accepts(saved) ? saved : kind.initial;
    }

    public SearchLimit getSurvivalLimit() {
        String saved = preferences.getString(LIMIT, Kind.DEPTH.name());
        for (Kind kind : Kind.values()) {
            if (kind.name().equals(saved)) return new SearchLimit(kind, amount(kind));
        }
        return new SearchLimit(Kind.DEPTH, amount(Kind.DEPTH));
    }

    public void save(boolean automatic, Set<Grade> grades, Kind active, Map<Kind, String> values) {
        Preferences.Editor editor = edit(automatic, grades).putString(LIMIT, active.name());
        for (Kind kind : Kind.values()) {
            String text = values.get(kind);
            if (!kind.valid(text)) throw new IllegalArgumentException("Invalid " + kind.name() + " limit");
            editor.putInt(LIMIT + kind.name(), Integer.parseInt(text));
        }
        editor.apply();
    }

    void save(boolean automatic, Set<Grade> grades) {
        edit(automatic, grades).apply();
    }

    private Preferences.Editor edit(boolean automatic, Set<Grade> grades) {
        if (grades.isEmpty()) throw new IllegalArgumentException("Choose at least one move classification.");
        Set<String> names = grades.stream().map(Grade::name).collect(Collectors.toSet());
        return preferences.edit().putString("sync_options", Long.toString(System.currentTimeMillis())).putBoolean(AUTO_SAVE, automatic).putStringSet(SURVIVAL, names);
    }

    void remember(Match match) {
        preferences.edit().putString("sync_recent", Long.toString(System.currentTimeMillis())).putString(LAST_SKILL, match.skill()).putString(LAST_TITLE, match.title())
                .putString(LAST_START, match.start()).putBoolean(LAST_WHITE, match.white())
                .putBoolean(LAST_RATED, match.rated()).apply();
    }

    PlaySetup.LastPlayed lastPlayed() {
        if (!preferences.getAll().containsKey(LAST_SKILL)) return null;
        return new PlaySetup.LastPlayed(preferences.getString(LAST_SKILL, ""), preferences.getString(LAST_TITLE, ""),
                preferences.getString(LAST_START, ""), preferences.getBoolean(LAST_WHITE, true),
                preferences.getBoolean(LAST_RATED, true));
    }

    public boolean isAutoSave() { return preferences.getBoolean(AUTO_SAVE, true); }
}
