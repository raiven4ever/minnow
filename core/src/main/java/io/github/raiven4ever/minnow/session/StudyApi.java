package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.session.StudyOptions.Role;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.training.AnalysisSession;

final class StudyApi {
    private final Practice practice;

    StudyApi(Bindings sdk) {
        practice = sdk.practice;
        var study = sdk.practice.parent.study;
        new ReviewApi(sdk, study);
        sdk.query("study.fen", a -> study.getPosition().fen());
        sdk.query("study.state", a -> state((StudyController.Study) sdk.state, sdk.practice.parent));
        sdk.command("study.start", a -> sdk.practice.parent.attempts.analyze(new Chess(), true));
        sdk.command("study.paste", a -> study.search.tasks.importGame(a.text(1), study));
        sdk.query("study.book", a -> VariationList.book(study.getPosition()));
        sdk.command("study.bookMove", a -> study.navigate(line -> line.play(line.getPosition().resolve(a.text(1)))));
        sdk.command("study.inspect", a -> sdk.practice.parent.attempts.inspect());
        sdk.command("study.match", a -> {
            var view = practice.game.getView();
            if (view.archive() == null) return;
            practice.work(() -> new AnalysisSession(new Pgn(view.archive().raw())), line -> {
                practice.parent.attempts.openStudy(line, 0, view.match().white(), "match");
                study.review();
            });
        });
        sdk.command("study.answer", a -> {
            var recall = practice.recall;
            if (!recall.view().graded()) return;
            recall.evaluation.search.stop();
            recall.clock(false);
            practice.parent.attempts.openStudy(new AnalysisSession(recall.evaluation.getAnswerPosition()), 0, recall.view().card().bottom(), "recall");
        });
        sdk.query("study.origin", a -> study.origin);
        sdk.command("study.returnMatch", a -> practice.signal(Practice.Change.MATCH_STARTED));
        sdk.command("study.returnRecall", a -> {
            practice.recall.clock(practice.visible);
            practice.recall.evaluation.predict();
            practice.signal(Practice.Change.CARD_DRAWN);
        });
        sdk.command("study.close", a -> study.close());
        sdk.command("study.suspend", a -> sdk.practice.parent.sessions.suspendStudy());
        sdk.command("study.resume", a -> sdk.practice.parent.sessions.resumeStudy());
        sdk.command("study.previous", a -> study.previous());
        sdk.command("study.next", a -> study.next());
        sdk.command("study.first", a -> study.first());
        sdk.command("study.last", a -> study.last());
        sdk.command("study.restore", a -> study.restore());
        sdk.command("study.retry", a -> study.refresh(""));
        sdk.command("study.switchTurn", a -> study.switchTurn());
        sdk.command("study.stopReplies", a -> study.stopReplies());
        sdk.command("study.tap", a -> study.tap(a.n(1)));
        sdk.command("study.promote", a -> study.promote(a.n(1)));
        sdk.command("study.configure", a -> study.configure(read(a.object(1))));
        sdk.query("study.change", a -> options(read(a.object(1)).change(a.flag(2), readRole(a.object(3)), a.flag(4))));
        sdk.query("study.changeAnalyst", a -> options(read(a.object(1)).changeAnalyst(readRole(a.object(2)))));
        sdk.query("study.resolve", a -> options(read(a.object(1))));
        sdk.query("study.profile", a -> role(profile(a.text(1))));
    }

    private static Object state(StudyController.Study s, TrainingController host) {
        var nav = s.navigation();
        return dict("random", host.study.getPosition().isRandom(), "position", BoardApi.snapshot(s.position(), host.study.getPosition()), "bottom", s.position().white(), "white", s.whiteToMove(), "options", options(s.options()),
                "evaluation", s.evaluation(), "notation", s.notation(), "previous", nav.canPrevious(), "next", nav.canNext(),
                "error", s.error(), "blocked", "The side in check must move.".equals(s.error()) && host.study.getPosition().check(s.whiteToMove()),
                "returnLabel", nav.returnLabel(), "promoting", s.promoting(), "survival", host.game() != null);
    }

    private Role profile(String id) {
        return Role.profile(practice.bots.require(id, practice.parent.study.getPosition().isRandom()
                ? Bots.Use.RANDOM : Bots.Use.PLAYER));
    }

    private static Object role(Role role) {
        Bot bot = role.bot();
        return role.manual() ? dict("manual", true, "name", "Human", "id", "")
                : dict("manual", false, "evaluator", bot.evaluator(), "name", bot.name(), "id", bot.id(), "details", bot.details());
    }

    private Role readRole(Args a) {
        return a.flag("manual") ? StudyOptions.MANUAL : profile(a.text("id"));
    }

    private static Object options(StudyOptions o) {
        return dict("analyst", role(o.analyst()), "white", role(o.white()), "black", role(o.black()),
                "linkWhite", o.linkWhite(), "linkBlack", o.linkBlack());
    }

    private StudyOptions read(Args a) {
        return new StudyOptions(readRole(a.object("analyst")), readRole(a.object("white")), readRole(a.object("black")),
                a.flag("linkWhite"), a.flag("linkBlack"));
    }
}
