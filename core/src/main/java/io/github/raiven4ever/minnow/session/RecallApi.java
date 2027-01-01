package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.session.Recall.*;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import io.github.raiven4ever.minnow.training.Schedule;
import java.time.*;
import java.time.format.*;
import java.util.*;

final class RecallApi {
    private static final String BOTTOM = "bottom";
    private final Recall recall;
    private final Bindings sdk;

    RecallApi(Bindings sdk, LibraryApi library) {
        this.sdk = sdk;
        recall = sdk.practice.recall;
        sdk.command("recall.open", a -> recall.open());
        sdk.query("recall.due", a -> ((TrainingController.Home) sdk.state).due(System.currentTimeMillis()));
        sdk.command("recall.refresh", a -> recall.refresh());
        sdk.query("recall.queue", a -> queue(recall.getDeck(), a));
        sdk.query("recall.members", a -> {
            long now = System.currentTimeMillis();
            return map(recall.getDeck().cards(), card -> dict("id", Long.toString(card.id()), "origin", card.origin(),
                    "state", category(card, now)));
        });
        sdk.query("recall.cards", a -> {
            if (a.fields.get("1") == null) return map(recall.getDeck().cards(), this::card);
            var ids = new HashSet<>(a.list(1));
            var cards = recall.getDeck().cards().stream().filter(c -> ids.contains(Long.toString(c.id())))
                    .collect(java.util.stream.Collectors.toList());
            return map(cards, this::card);
        });
        sdk.query("recall.events", a -> events(a.id(1)));
        sdk.query("recall.sessions", a -> sessions(a.n(1)));
        sdk.query("recall.caption", a -> caption(a.id(1), library.data().items()));
        sdk.command("recall.suspend", a -> recall.actions.change(a.id(1), false));
        sdk.command("recall.delete", a -> recall.actions.change(a.id(1), true));
        review(recall.actions);
        enrollment(recall.actions, library);
        new RecallSettingsApi(sdk, recall);
    }

    private static Optional<Set<Long>> scope(Args args) {
        return args.fields.get("1") == null ? Optional.empty() : Optional.of(new HashSet<>(map(args.list(1), value -> Long.valueOf(value.toString()))));
    }

    private static Object queue(Deck deck, Args args) {
        var q = RecallQueue.build(deck, System.currentTimeMillis(), scope(args).orElse(null));
        return dict("fresh", q.fresh(), "due", q.due(), "learning", q.learning(), "hidden", q.hidden(),
                "undo", !deck.events().isEmpty(), "nextDue", q.nextDue(),
                "first", q.first().map(c -> dict("fen", c.fen(), BOTTOM, c.bottom())).orElse(null));
    }

    private static String category(Card card, long now) {
        if (card.suspended()) return "";
        if (card.version() == 0) return "fresh";
        if (card.schedule().learning()) return "learning";
        return card.schedule().due() <= now ? "due" : "";
    }

    private Object card(Card c) {
        var source = recall.getDeck().sources().get(c.id());
        return dict("origin", c.origin(), "id", Long.toString(c.id()), "white", c.fen().contains(" w "), BOTTOM, c.bottom(), "fen", c.fen(),
                "title", source == null ? "Puzzle " + c.id() : source.title(), "new", c.version() == 0,
                "suspended", c.suspended(), "leech", recall.getDeck().leech(c.id()));
    }

    private String caption(long id, List<Library.Item> library) {
        var source = recall.getDeck().sources().get(id);
        if (source != null) for (Card c : recall.getDeck().cards()) if (c.id() == id) return source.caption(c, library);
        return "Puzzle " + id;
    }

    private Object events(long id) {
        var date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault());
        List<Object> rows = new ArrayList<>();
        for (var e : recall.getDeck().events()) if (e.card() == id)
            rows.add(dict("date", date.format(Instant.ofEpochMilli(e.time())), "elapsed", e.elapsed(),
                    "grade", e.grade().charAt(0) + e.grade().substring(1).toLowerCase(Locale.ROOT)));
        return rows;
    }

    private Object sessions(int count) {
        var rows = recall.getDeck().sessions();
        return map(rows.subList(0, Math.min(rows.size(), count)), s -> dict("attempts", s.attempts(),
                "reviews", s.reviews(), "correct", s.correct(), "millis", s.millis()));
    }

    private void review(Actions actions) {
        sdk.command("recall.retrySearch", a -> recall.evaluation.retry());
        sdk.command("recall.scope", a -> recall.evaluation.restrict(scope(a).orElse(null)));
        sdk.command("recall.next", a -> recall.next());
        sdk.command("recall.undo", a -> actions.undo());
        sdk.command("recall.giveUp", a -> actions.giveUp());
        sdk.command("recall.grade", a -> actions.grade(Schedule.Grade.valueOf(a.text(1).toUpperCase(Locale.ROOT))));
        sdk.command("recall.tap", a -> actions.tap(a.n(1)));
        sdk.command("recall.promote", a -> actions.promote(a.n(1)));
        sdk.query("recall.elapsed", a -> recall.getTimerSeconds());
        sdk.query("recall.review", a -> {
            var v = recall.view();
            var options = recall.getDeck().options();
            var context = recall.getDeck().sources().get(v.card().id());
            return dict("position", BoardApi.snapshot(v.position(), v.shown(), context == null ? "" : context.opening()), "card", Long.toString(v.card().id()), "white", v.white(), BOTTOM, v.card().bottom(),
                    "undo", !recall.getDeck().events().isEmpty(), "graded", v.graded(), "correct", v.correct(),
                    "unavailable", v.unavailable(), "pending", v.pending(), "submitted", v.submitted(),
                    "quality", recall.evaluation.getQuality(), "explanation", recall.evaluation.getExplanation(), "response", v.response(), "best", v.best(), "promoting", v.promoting(),
                    "timer", options.enabled(Key.TIMER), "advance", options.number(Key.AUTO));
        });
    }

    private void enrollment(Actions actions, LibraryApi library) {
        sdk.query("recall.selection", a -> dict("items", map(actions.getSelection(), LibraryApi::item), BOTTOM, actions.bottom));
        sdk.command("recall.position", a -> {
            if (sdk.state instanceof TrainingController.Playing s) actions.position(s.session().board(), s.position().white());
            else actions.position(sdk.practice.parent.study.getPosition(), sdk.practice.parent.study.getWhiteAtBottom());
        });
        sdk.command("recall.prepare", a -> actions.prepare(map(LibraryApi.ids(a), library.data()::find), a.flag(2)));
        sdk.command("recall.create", a -> {
            actions.destinations = map(a.list(2), Object::toString);
            actions.sides = Enrollment.Sides.valueOf(a.text(1));
            actions.retry();
        });
        sdk.command("recall.retry", a -> actions.retry());
        sdk.command("recall.cancel", a -> {
            sdk.practice.jobs.invalidate();
            actions.cancel();
        });
        sdk.query("recall.status", a -> {
            var p = actions.getStatus();
            return dict("title", p.title(), "fen", p.fen(),
                    "white", p.fen().contains(" w "), "progress", actions.getProgress());
        });
    }
}
