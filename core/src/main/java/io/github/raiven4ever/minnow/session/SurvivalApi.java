package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.training.Survival;
import io.github.raiven4ever.minnow.session.TrainingController.*;
import io.github.raiven4ever.minnow.training.RecentMoves;

final class SurvivalApi {
    SurvivalApi(Bindings sdk) {
        var host = sdk.practice.parent;
        phases(sdk, host.playback);
        sdk.command("survival.restoreLaunch", a -> host.start(((Launch) sdk.state).saved()));
        sdk.command("survival.readShare", a -> host.imports.read(((Launch) sdk.state).document()));
        sdk.command("survival.queue", a -> host.playback.queue(0));
        sdk.command("survival.remove", a -> host.playback.queue(a.id(1)));
        sdk.command("survival.replay", a -> host.playback.replay(a.flag(1)));
        sdk.command("survival.done", a -> host.playback.done());
        sdk.query("survival.savedPhases", a -> ((SurvivalQueue.Screen) sdk.state).phases());
        sdk.query("survival.entries", a -> map(((SurvivalQueue.Screen) sdk.state).entries(), entry ->
                dict("id", Long.toString(entry.id()), "title", entry.title(), "white", entry.white(),
                        "pending", entry.pending(), "target", entry.target())));
        sdk.command("survival.start", a -> host.start(null));
        sdk.command("survival.import", a -> host.imports.read(sdk.document.apply(a.text(1))));
        sdk.query("survival.players", a -> players((Choose) sdk.state));
        sdk.query("survival.progress", a -> progress((Importing) sdk.state));
        sdk.command("survival.analyze", a -> host.imports.analyze(((Choose) sdk.state).game(), a.flag(1), a.text(2)));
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

    private static void phases(Bindings sdk, TrainingController.Playback playback) {
        sdk.command("training.open", a -> playback.menu(null));
        sdk.command("training.discard", a -> playback.menu(GamePhase.valueOf(a.text(1))));
        sdk.command("training.resume", a -> playback.resume(GamePhase.valueOf(a.text(1)), null));
        sdk.command("training.configured", a -> {
            var deliver = sdk.deliver;
            playback.configured(GamePhase.valueOf(a.text(1)), a.object(2), () -> deliver.accept(a.n(3), null));
        });
        sdk.command("training.opening", a -> playback.opening(a.text(1), Survival.Color.valueOf(a.text(2))));
        sdk.command("training.start", a -> playback.startPhase(GamePhase.valueOf(a.text(1)), Survival.Color.valueOf(a.text(2))));
        sdk.command("training.repeat", a -> playback.repeatPhase(a.flag(1)));
        sdk.query("training.menu", a -> {
            var menu = (PhasePractice.Menu) sdk.state;
            return dict("saved", menu.saved(), "pending", menu.pending());
        });
        sdk.command("training.pool", a -> playback.collection(GamePhase.valueOf(a.text(1)), a.text(2), a.text(3)));
        sdk.query("training.collection", a -> {
            var pool = (PhasePractice.Collection) sdk.state;
            return dict("name", pool.phase().name(), "locked", pool.locked(), "message", pool.message(), "generating", pool.generating(),
                    "entries", map(pool.rows(), row -> dict("key", row.key(), "fen", row.fen(), "origin", lower(row.origin()),
                            "wins", row.wins(), "failures", row.failures(), "score", row.score())));
        });
    }

    private static Object players(Choose s) {
        return dict("raw", s.game().raw, "identified", s.game().identify(s.saved()), "saved", s.saved(), "white", s.game().white, "black", s.game().black);
    }

    private static Object progress(Importing s) {
        return dict("player", s.player(), "done", s.done(), "total", s.total());
    }

    private static Object session(Playing s, Practice practice, long source) {
        var bots = practice.bots;
        var game = s.session();
        var active = practice.parent.game();
        var coach = active == null || game.grade() == null || s.grading() ? null : active.coaching.get();
        return dict("coaching", coach == null ? null : dict("label", coach.label().name(), "text", coach.text()),
                "position", BoardApi.snapshot(s.position(), game.board()), "status", s.status(), "history", RecentMoves.describe(game.board()),
                "id", Long.toString(game.id()), "lastInGame", s.lastInGame(),
                "objective", game.practice().objective() == null ? null : game.practice().objective().name(),
                "recall", practice.store.mistakes.state(game.board()), "success", game.succeeded(),
                "loop", practice.store.queue.options.getBoolean("loop", false),
                "phase", lower(game.phase()), "streak", game.streak(), "target", game.required().toString(),
                "left", game.required().subtract(java.math.BigInteger.valueOf(game.streak())).max(java.math.BigInteger.ZERO).toString(),
                "limit", bots.selected(Bots.Use.EVALUATION).details(), "opponent", bots.opponent(game.board().isRandom()).name(), "grading", s.grading(), "promoting", s.promoting(),
                "grade", game.grade() == null ? null : game.grade().name(), "attempted", game.attempted(),
                "accuracy", game.accuracy(), "outcome", game.outcome(), "remaining", s.remaining(),
                "source", source == 0 ? null : Long.toString(source), "checking", s.checking(), "retry", s.retry(),
                "white", game.board().isWhiteToMove(), "check", game.board().check(game.board().isWhiteToMove()),
                "recommendation", game.recommendation() == null ? null : game.board().san(game.recommendation()));
    }
}
