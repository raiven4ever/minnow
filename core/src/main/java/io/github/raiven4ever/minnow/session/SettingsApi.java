package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.session.Bots.Use;
import io.github.raiven4ever.minnow.training.Exercises;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.*;

final class SettingsApi {
    private static final String SHUFFLE = "shuffle", LOOP = "loop";
    private static final List<Use> ROLES = List.of(Use.EVALUATION, Use.OPPONENT, Use.RECALL);
    private final GameSettings settings;
    private final Bots bots;
    private final Preferences playback;
    private final TrainingSettings training;

    SettingsApi(Bindings sdk) {
        playback = sdk.practice.store.queue.options;
        training = new TrainingSettings(sdk, playback);
        settings = sdk.practice.settings;
        bots = sdk.practice.bots;
        sdk.query("grades", a -> map(Arrays.asList(Grade.values()), Grade::name));
        sdk.query("play.settings", a -> snapshot(sdk.practice.parent.context.version()));
        sdk.query("play.defaultGrades", a -> grades(Exercises.DEFAULT_GRADES));
        sdk.query("play.target", a -> {
            int target = Survival.parseTarget(a.text(1));
            return target == 0 ? null : target;
        });
        sdk.command("play.saveSettings", a -> save(a.object(1)));
    }

    private Object snapshot(String version) {
        var roles = dict();
        for (Use use : ROLES) roles.put(use.name(), bots.selected(use).id());
        var window = settings.window();
        return dict("training", training.fields(), "automatic", settings.isAutoSave(), "version", version, "roles", roles,
                "grades", grades(settings.getSurvivalGrades()),
                SHUFFLE, playback.getBoolean(SHUFFLE, false), LOOP, playback.getBoolean(LOOP, false),
                "frozen", window.frozen(), "target", Integer.toString(window.frozenTarget()));
    }

    private static Object grades(Set<Grade> selected) {
        var result = dict();
        for (Grade grade : selected) result.put(grade.name(), true);
        return result;
    }

    private void save(Args a) {
        var selected = EnumSet.noneOf(Grade.class);
        for (Grade grade : Grade.values()) if (a.object("grades").flag(grade)) selected.add(grade);
        var roles = new EnumMap<Use,String>(Use.class);
        for (Use use : ROLES) roles.put(use, bots.require(a.object("roles").text(use), use).id());
        String target = a.text("target");
        if (!a.flag("frozen") && Survival.parseTarget(target) == 0) target = Integer.toString(settings.window().frozenTarget());
        var changes = training.changes(a.object("training"));
        settings.saveWindow(a.flag("automatic"), selected, a.flag("frozen"), target, roles);
        changes.putBoolean(SHUFFLE, a.flag(SHUFFLE)).putBoolean(LOOP, a.flag(LOOP)).apply();
        training.reconcile();
    }
}
