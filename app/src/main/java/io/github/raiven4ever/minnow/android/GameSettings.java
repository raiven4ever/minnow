package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.SharedPreferences;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.training.Exercises;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

public final class GameSettings {
    private static final String AUTO_SAVE = "auto_save";
    private static final String SURVIVAL = "survival_grades";
    private final SharedPreferences preferences;

    GameSettings(Context context) {
        this(context.getSharedPreferences("bot_games", Context.MODE_PRIVATE));
    }

    GameSettings(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    public Set<Grade> getSurvivalGrades() {
        Set<String> saved = preferences.getStringSet(SURVIVAL, Collections.emptySet());
        EnumSet<Grade> selected = EnumSet.noneOf(Grade.class);
        for (Grade grade : Grade.values()) if (saved.contains(grade.name())) selected.add(grade);
        return selected.isEmpty() ? Exercises.DEFAULT_GRADES : Collections.unmodifiableSet(selected);
    }

    public void save(boolean automatic, Set<Grade> grades) {
        if (grades.isEmpty()) throw new IllegalArgumentException("Choose at least one move classification.");
        Set<String> names = grades.stream().map(Grade::name).collect(Collectors.toSet());
        preferences.edit().putBoolean(AUTO_SAVE, automatic).putStringSet(SURVIVAL, names).apply();
    }

    public boolean isAutoSave() { return preferences.getBoolean(AUTO_SAVE, true); }
}
