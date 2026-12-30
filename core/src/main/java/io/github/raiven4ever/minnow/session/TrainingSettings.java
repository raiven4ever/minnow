package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.GamePhase;
import java.util.Map;
import static io.github.raiven4ever.minnow.session.Args.dict;

final class TrainingSettings {
    private static final String GENERATE = "generate", CHARGING = "charging", ENROLL = "enroll",
            MIDDLE = "middle", END = "ending";
    private final Preferences options;
    private final Store store;

    TrainingSettings(Bindings sdk, Preferences options) {
        this.options = options;
        store = sdk.practice.store;
        sdk.query("training.validTarget", a -> ExerciseSetup.valid(a.text(1)));
        sdk.query("training.defaults", a -> PoolRules.DEFAULT.fields());
        sdk.query("training.validate", a -> validate(a.object(1)));
    }

    static boolean allowed(Preferences options, Platform context) {
        return options.getBoolean(GENERATE, true) && (!options.getBoolean(CHARGING, true) || context.charging());
    }

    static String validate(Args values) {
        try {
            PoolRules.parse(values.object(MIDDLE));
            PoolRules.parse(values.object(END));
            return "";
        } catch (IllegalArgumentException problem) {
            return problem.getMessage();
        }
    }

    Map<String,Object> fields() {
        var grades = dict();
        for (var grade : Mistakes.GRADES) grades.put(grade.name(), options.getBoolean(Mistakes.ENABLED + grade, true));
        return dict(GENERATE, options.getBoolean(GENERATE, true), CHARGING, options.getBoolean(CHARGING, true),
                ENROLL, grades, Mistakes.ENABLED, options.getBoolean(Mistakes.ENABLED, true),
                MIDDLE, PoolRules.read(options, GamePhase.MIDDLEGAME).fields(),
                END, PoolRules.read(options, GamePhase.ENDGAME).fields());
    }

    void reconcile() {
        TrainingJobs.WORKER.execute(() -> store.transaction(db -> {
            PoolSchema.reconcile(db, GamePhase.MIDDLEGAME, PoolRules.read(options, GamePhase.MIDDLEGAME));
            PoolSchema.reconcile(db, GamePhase.ENDGAME, PoolRules.read(options, GamePhase.ENDGAME));
        }));
    }

    Preferences.Editor changes(Args a) {
        var edit = options.edit().putBoolean(GENERATE, a.flag(GENERATE)).putBoolean(CHARGING, a.flag(CHARGING))
                .putBoolean(Mistakes.ENABLED, a.flag(Mistakes.ENABLED));
        PoolRules.parse(a.object(MIDDLE)).save(edit, GamePhase.MIDDLEGAME);
        PoolRules.parse(a.object(END)).save(edit, GamePhase.ENDGAME);
        for (var grade : Mistakes.GRADES)
            edit.putBoolean(Mistakes.ENABLED + grade, a.object(ENROLL).flag(grade.name()));
        return edit;
    }
}
