package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.training.Bot;
import java.util.*;

final class BotApi {
    BotApi(Bindings sdk) {
        Bots bots = sdk.practice.bots;
        sdk.query("bots.saved", a -> {
            var saved = bots.saved();
            if (a.flag(1)) saved.removeIf(Bot::maia);
            return map(saved, BotApi::bot);
        });
        sdk.query("bots.find", a -> {
            var choices = bots.choices(a.flag(1));
            String query = a.text(2).toLowerCase(Locale.ROOT);
            choices.removeIf(b -> !b.name().toLowerCase(Locale.ROOT).contains(query)
                    && !b.details().toLowerCase(Locale.ROOT).contains(query) && !Integer.toString(b.preset()).equals(query));
            return map(choices, BotApi::bot);
        });
        sdk.query("bots.draft", a -> draft(find(bots, a.text(1))));
        sdk.query("bots.valid", a -> valid(a.object(1)));
        sdk.query("bots.save", a -> {
            Bot bot = custom(a.object(1));
            bots.save(bot);
            return bot.id();
        });
    }

    static Bot find(Bots bots, String id) {
        if (id == null) return null;
        return bots.choices(false).stream().filter(b -> id.equals(b.id())).findFirst().orElseThrow(IllegalArgumentException::new);
    }

    static Object bot(Bot b) {
        return dict("id", b.id(), "name", b.name(), "maia", b.maia(), "details", b.details(),
                "preset", b.preset(), "estimate", b.estimate());
    }

    private static Object draft(Bot b) {
        return dict("name", b.name(), "maia", b.maia(), "level", Integer.toString(b.level()),
                "budget", b.maia() ? Double.toString(b.budget()) : Integer.toString((int) b.budget()));
    }

    private static Bot custom(Args a) {
        return Bot.custom(a.text("name"), a.flag("maia"), Integer.parseInt(a.text("level")), Double.parseDouble(a.text("budget")));
    }

    private static boolean valid(Args a) {
        try {
            custom(a);
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
