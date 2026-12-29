package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.session.TrainingController.*;
import io.github.raiven4ever.minnow.training.AnalysisSession;

final class SurvivalApi {
    SurvivalApi(Bindings sdk) {
        var host = sdk.practice.parent;
        sdk.command("survival.restoreLaunch", a -> host.start(((Launch) sdk.state).saved()));
        sdk.command("survival.readShare", a -> host.imports.read(((Launch) sdk.state).document()));
        sdk.command("survival.queue", a -> host.playback.queue(0));
        sdk.command("survival.remove", a -> host.playback.queue(a.id(1)));
        sdk.command("survival.replay", a -> host.playback.replay(a.flag(1)));
        sdk.command("survival.done", a -> host.playback.done());
        sdk.query("survival.entries", a -> map(((SurvivalQueue.Screen) sdk.state).entries(), entry ->
                dict("id", Long.toString(entry.id()), "title", entry.title(), "white", entry.white(),
                        "pending", entry.pending())));
        sdk.command("survival.start", a -> host.start(null));
        sdk.command("survival.import", a -> host.imports.read(sdk.document.apply(a.text(1))));
        sdk.query("survival.players", a -> players((Choose) sdk.state));
        sdk.query("survival.progress", a -> progress((Importing) sdk.state));
        sdk.command("survival.analyze", a -> host.imports.analyze(((Choose) sdk.state).game(), a.flag(1), a.flag(2)));
        sdk.query("survival.session", a -> session((Playing) sdk.state, sdk.practice, host.sourceId));
        sdk.command("survival.tap", a -> host.game().tap(a.n(1)));
        sdk.command("survival.promote", a -> host.game().promote(a.n(1)));
        sdk.command("survival.restart", a -> host.game().restart());
        sdk.command("survival.next", a -> host.attempts.nextPosition());
        sdk.command("survival.suspend", a -> host.sessions.suspendGame());
        sdk.command("survival.restore", a -> host.sessions.restore());
        sdk.command("survival.resume", a -> host.sessions.resumeGame());
        sdk.command("survival.retry", a -> host.game().retryTurn());
    }

    private static Object players(Choose s) {
        return dict("identified", s.game().identify(s.saved()), "saved", s.saved(), "white", s.game().white, "black", s.game().black);
    }

    private static Object progress(Importing s) {
        return dict("player", s.player(), "done", s.done(), "total", s.total());
    }

    private static Object session(Playing s, Practice practice, long source) {
        var bots = practice.bots;
        var game = s.session();
        return dict("position", BoardApi.snapshot(s.position()), "status", s.status(), "history", new AnalysisSession(game.board()).notation(),
                "id", Long.toString(game.id()), "lastInGame", s.lastInGame(),
                "loop", practice.store.queue.options.getBoolean("loop", false),
                "phase", lower(game.phase()), "streak", game.streak(), "target", game.target(),
                "limit", bots.selected(Bots.Use.EVALUATION).details(), "opponent", bots.opponent(game.board().isRandom()).name(), "grading", s.grading(), "promoting", s.promoting(),
                "grade", game.grade() == null ? null : game.grade().name(), "attempted", game.attempted(),
                "accuracy", game.accuracy(), "outcome", game.outcome(), "remaining", s.remaining(),
                "source", source == 0 ? null : Long.toString(source), "checking", s.checking(), "retry", s.retry(),
                "white", game.board().isWhiteToMove(), "check", game.board().check(game.board().isWhiteToMove()),
                "recommendation", game.recommendation() == null ? null : game.board().san(game.recommendation()));
    }
}
