package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind;
import io.github.raiven4ever.minnow.training.Exercises;
import java.util.*;

final class SettingsApi {
    SettingsApi(Bindings sdk) {
        GameSettings settings = sdk.practice.settings;
        sdk.query("grades", a -> map(Arrays.asList(Grade.values()), Grade::name));
        sdk.query("play.settings", a -> settings(settings));
        sdk.query("play.defaultGrades", a -> grades(Exercises.DEFAULT_GRADES));
        sdk.query("play.limitError", a -> {
            Kind kind = Kind.valueOf(a.text(1));
            return kind.valid(a.text(2)) ? null : "Enter a whole number from 1 to " + kind.maximum + ".";
        });
        sdk.command("play.saveSettings", a -> save(settings, a.object(1)));
    }

    private static Object settings(GameSettings settings) {
        var amounts = dict();
        for (Kind k : Kind.values()) amounts.put(k.name(), Integer.toString(settings.amount(k)));
        return dict("automatic", settings.isAutoSave(), "active", settings.getSurvivalLimit().kind().name(),
                "grades", grades(settings.getSurvivalGrades()), "amounts", amounts);
    }

    private static Object grades(Set<Grade> selected) {
        var result = dict();
        for (Grade grade : selected) result.put(grade.name(), true);
        return result;
    }

    private static void save(GameSettings settings, Args a) {
        var selected = EnumSet.noneOf(Grade.class);
        for (Grade grade : Grade.values()) if (a.object("grades").flag(grade)) selected.add(grade);
        var amounts = new EnumMap<Kind,String>(Kind.class);
        for (Kind kind : Kind.values()) amounts.put(kind, a.object("amounts").text(kind));
        settings.save(a.flag("automatic"), selected, Kind.valueOf(a.text("active")), amounts);
    }
}
