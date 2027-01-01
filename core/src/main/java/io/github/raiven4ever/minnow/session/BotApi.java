package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind;
import io.github.raiven4ever.minnow.session.Bots.Use;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.training.Bot.Engine;
import java.util.*;

final class BotApi {
    private final Practice practice;
    private final Bots bots;

    BotApi(Bindings sdk) {
        practice = sdk.practice;
        bots = practice.bots;
        sdk.query("bots.list", a -> list(Use.valueOf(a.text(1)), a.text(2), a.flag(3)));
        sdk.query("bots.exists", a -> bots.find(a.text(1)) != null);
        sdk.query("bots.get", a -> bot(bots.require(a.text(1), Use.ALL)));
        sdk.query("bots.draft", a -> draft(bots.require(a.text(1), Use.ALL)));
        sdk.query("bots.error", a -> error(a));
        sdk.query("bots.save", a -> {
            Bot profile = checked(a);
            bots.save(profile);
            rememberLimits(profile, a.object(1).object("limits"));
            practice.parent.study.refreshProfiles();
            return profile.id();
        });
        sdk.query("bots.deleteError", a -> conflict(a.text(1), null));
        sdk.command("bots.delete", a -> {
            String issue = conflict(a.text(1), null);
            if (issue != null) throw new IllegalArgumentException(issue);
            bots.delete(a.text(1));
        });
    }

    private Object list(Use use, String search, boolean calibrated) {
        var choices = bots.choices(use, calibrated);
        String query = search.trim().toLowerCase(Locale.ROOT);
        choices.removeIf(b -> !b.name().toLowerCase(Locale.ROOT).contains(query)
                && !b.details().toLowerCase(Locale.ROOT).contains(query) && !Integer.toString(b.preset()).equals(query));
        return map(choices, BotApi::bot);
    }

    static Object bot(Bot b) {
        return dict("id", b.id(), "name", b.name(), "engine", b.engine().label, "details", b.details(),
                "preset", b.preset(), "estimate", b.estimate());
    }

    private Preferences limits() { return practice.parent.context.preferences("engine_limits"); }

    private void rememberLimits(Bot bot, Args values) {
        if (bot.maia()) return;
        var editor = limits().edit();
        for (Kind kind : Kind.values()) {
            String text = kind == bot.kind() ? Integer.toString(bot.limit().value()) : values.text(kind);
            if (kind.valid(text)) editor.putInt(bot.id() + kind, Integer.parseInt(text));
        }
        editor.apply();
    }

    private Object draft(Bot b) {
        var amounts = dict();
        for (Kind kind : Kind.values()) {
            int initial = b.id().equals("starter-survival") ? practice.settings.amount(kind) : kind.initial;
            amounts.put(kind.name(), Integer.toString(limits().getInt(b.id() + kind, initial)));
        }
        return dict("limits", amounts, "id", b.id(), "name", b.name(), "engine", b.engine().name(), "level", Integer.toString(b.level()),
                "kind", b.kind().name(), "threads", Integer.toString(b.threads()), "hash", Integer.toString(b.hash()),
                "budget", b.maia() ? Double.toString(b.budget()) : Integer.toString((int) b.budget()));
    }

    private String conflict(String id, Bot replacement) {
        String message = bots.conflict(id, replacement);
        if (message != null) return message;
        var study = practice.parent.study;
        if (study.isActive() && referenced(study.options, id) &&
                (replacement == null || study.getPosition().isRandom() && replacement.maia()))
            return "Change this engine in Analysis first.";
        if (practice.paused.filter(m -> m.bot().id().equals(id)
                && (replacement == null || m.board().isRandom() && replacement.maia())).isPresent())
            return "This configuration is used by a paused game.";
        return null;
    }

    private static boolean referenced(StudyOptions options, String id) {
        for (var role : List.of(options.analyst(), options.white(), options.black()))
            if (!role.manual() && role.bot().id().equals(id)) return true;
        return false;
    }

    private Bot checked(Args request) {
        Args a = request.object(1);
        Use use = Use.valueOf(request.text(2));
        String id = a.text("id");
        if (!id.isEmpty()) bots.require(id, Use.ALL);
        Bot b = parse(a, id.isEmpty() ? UUID.randomUUID().toString() : id);
        if (!use.accepts(b)) throw new IllegalArgumentException("This configuration is incompatible with this role.");
        Use.checkRoles(b, request.object(3));
        bots.validate(b);
        String issue = conflict(b.id(), b);
        if (issue != null) throw new IllegalArgumentException(issue);
        return b;
    }

    private static Bot parse(Args a, String id) {
        Engine engine = Engine.valueOf(a.text("engine"));
        String budget = a.text("budget");
        if (!budget.matches("[0-9]+([.][0-9]+)?")) throw new IllegalArgumentException("Enter a positive number.");
        return Bot.configured(id, a.text("name"), engine, Integer.parseInt(a.text("level")), Kind.valueOf(a.text("kind")),
                Double.parseDouble(budget), Integer.parseInt(a.text("threads")), Integer.parseInt(a.text("hash")));
    }

    private String error(Args a) {
        try {
            checked(a);
            return null;
        } catch (NumberFormatException invalid) {
            return "Enter whole numbers for skill, threads and memory.";
        } catch (IllegalArgumentException invalid) {
            return invalid.getMessage();
        }
    }
}
