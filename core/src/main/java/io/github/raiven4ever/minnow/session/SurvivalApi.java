package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.session.TrainingController.*;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.Locale;

final class SurvivalApi {
    SurvivalApi(Bindings sdk) {
        var host = sdk.practice.parent;
        sdk.command("survival.start", a -> host.start(null));
        sdk.command("survival.import", a -> host.imports.read(sdk.document.apply(a.text(1))));
        sdk.query("survival.players", a -> players((Choose) sdk.state));
        sdk.query("survival.progress", a -> progress((Importing) sdk.state));
        sdk.command("survival.analyze", a -> host.imports.analyze(((Choose) sdk.state).game(), a.flag(1), a.flag(2)));
        sdk.query("survival.session", a -> session((Playing) sdk.state, sdk.practice.settings));
        sdk.command("survival.tap", a -> host.game().tap(a.n(1)));
        sdk.command("survival.promote", a -> host.game().promote(a.n(1)));
        sdk.command("survival.perform", a -> host.game().perform(Action.valueOf(
                a.text(1).replace("retry", "retry_").toUpperCase(Locale.ROOT))));
        sdk.command("survival.leave", a -> host.navigation.leaveSurvival());
    }

    private static Object players(Choose s) {
        return dict("saved", s.saved(), "white", s.game().white, "black", s.game().black);
    }

    private static Object progress(Importing s) {
        return dict("player", s.player(), "done", s.done(), "total", s.total());
    }

    private static String action(Action value) {
        if (value == null) return null;
        return switch (value) {
            case RETRY_ANALYSIS -> "retryAnalysis";
            case RETRY_MAIA -> "retryMaia";
            default -> lower(value);
        };
    }

    private static Object session(Playing s, GameSettings settings) {
        var game = s.session();
        return dict("status", s.status(), "history", new AnalysisSession(game.board()).notation(),
                "phase", lower(game.phase()), "streak", game.streak(), "target", game.target(),
                "limit", settings.getSurvivalLimit().command(), "grading", s.grading(), "promoting", s.promoting(),
                "grade", game.grade() == null ? null : game.grade().name(), "attempted", game.attempted(),
                "accuracy", game.accuracy(), "outcome", game.outcome(), "action", action(s.action()),
                "recommendation", game.recommendation() == null ? null : game.board().san(game.recommendation()));
    }
}
