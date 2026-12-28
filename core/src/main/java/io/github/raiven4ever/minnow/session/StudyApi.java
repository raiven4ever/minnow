package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.session.StudyOptions.Role;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.chess.Chess;
import java.util.*;

final class StudyApi {
    StudyApi(Bindings sdk) {
        var study = sdk.practice.parent.study;
        sdk.query("study.fen", a -> study.getPosition().fen());
        sdk.query("study.state", a -> state((StudyController.Study) sdk.state, sdk.practice.parent));
        sdk.command("study.start", a -> sdk.practice.parent.attempts.analyze(new Chess(), true));
        sdk.command("study.inspect", a -> sdk.practice.parent.attempts.inspect());
        sdk.command("study.close", a -> study.close());
        sdk.command("study.suspend", a -> sdk.practice.parent.sessions.suspendStudy());
        sdk.command("study.resume", a -> sdk.practice.parent.sessions.resumeStudy());
        sdk.command("study.previous", a -> study.previous());
        sdk.command("study.next", a -> study.next());
        sdk.command("study.first", a -> study.first());
        sdk.command("study.last", a -> study.last());
        sdk.command("study.restore", a -> study.restore());
        sdk.command("study.retry", a -> study.retry());
        sdk.command("study.switchTurn", a -> study.switchTurn());
        sdk.command("study.stopReplies", a -> study.stopReplies());
        sdk.command("study.tap", a -> study.tap(a.n(1)));
        sdk.command("study.promote", a -> study.promote(a.n(1)));
        sdk.command("study.configure", a -> study.configure(read(a.object(1))));
        sdk.query("study.change", a -> options(read(a.object(1)).change(a.flag(2), readRole(a.object(3)), a.flag(4))));
        sdk.query("study.changeAnalyst", a -> options(read(a.object(1)).changeAnalyst(readRole(a.object(2)))));
        sdk.query("study.stockfish", a -> role(Role.stockfish(a.n(1))));
        sdk.query("study.roles", a -> roles(a.flag(1), a.n(2)));
        sdk.query("study.profile", a -> role(Role.profile(BotApi.find(sdk.practice.bots, a.text(1)))));
    }

    private static Object state(StudyController.Study s, TrainingController host) {
        var nav = s.navigation();
        return dict("position", BoardApi.snapshot(s.position()), "bottom", s.position().white(), "white", s.whiteToMove(), "options", options(s.options()),
                "evaluation", s.evaluation(), "notation", s.notation(), "previous", nav.canPrevious(), "next", nav.canNext(),
                "error", s.error(), "blocked", "The side in check must move.".equals(s.error()) && host.study.getPosition().check(s.whiteToMove()),
                "returnLabel", nav.returnLabel(), "promoting", s.promoting(), "survival", host.game() != null);
    }

    private static Object roles(boolean analyst, int depth) {
        List<Role> roles = new ArrayList<>();
        if (!analyst) roles.add(StudyOptions.MANUAL);
        roles.add(Role.stockfish(depth > 0 ? depth : 16));
        roles.add(StudyOptions.MINNOW);
        return map(roles, StudyApi::role);
    }

    private static Object role(Role r) {
        Bot bot = r.bot();
        return dict("id", bot == null ? r.name() : bot.encode(), "name", r.name(), "depth", r.depth(),
                "manual", r.manual(), "details", bot == null ? null : bot.details());
    }

    private static Role readRole(Args a) {
        if (a.flag("manual")) return StudyOptions.MANUAL;
        return a.n("depth") > 0 ? Role.stockfish(a.n("depth")) : Role.profile(Bot.parse(a.text("id")));
    }

    private static Object options(StudyOptions o) {
        return dict("analyst", role(o.analyst()), "white", role(o.white()), "black", role(o.black()),
                "linkWhite", o.linkWhite(), "linkBlack", o.linkBlack());
    }

    private static StudyOptions read(Args a) {
        return new StudyOptions(readRole(a.object("analyst")), readRole(a.object("white")), readRole(a.object("black")),
                a.flag("linkWhite"), a.flag("linkBlack"));
    }
}
