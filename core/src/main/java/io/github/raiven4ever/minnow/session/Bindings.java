package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.sdk.Interpreter;
import io.github.raiven4ever.minnow.sdk.Wire;
import io.github.raiven4ever.minnow.session.TrainingController.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;

public final class Bindings implements Interpreter.Endpoint {
    private final Map<String, Function<Args,Object>> operations = new ConcurrentHashMap<>();
    final Practice practice;
    State state;
    public Function<String, Document> document = text -> () -> Document.checked(text);
    public BiConsumer<Integer,Object> deliver;

    public Bindings(TrainingController controller, boolean desktop) {
        practice = controller.practice;
        query("desktop", a -> desktop);
        query("initialFen", a -> new Chess().fen());
        query("status", a -> dict("page", route(), "message", message(), "practice", state instanceof Practice.Screen,
                "title", state instanceof Loading l ? l.title() : "",
                "busy", state instanceof Practice.Screen p ? p.busy() : state instanceof LibraryController.Screen s && s.busy()));
        query("home", a -> home((Home) state));
        command("prepare", a -> {
            var done = deliver;
            practice.prepare(a.flag(2), () -> done.accept(a.n(1), null));
        });
        command("go", a -> practice.show(page(a.text(1))));
        command("refresh", a -> controller.home(""));
        new RecallApi(this, new LibraryApi(this));
        new StudyApi(this);
        new EditorApi(this);
        new SurvivalApi(this);
        new SettingsApi(this);
        new PlayApi(this);
        new BotApi(this);
    }

    public void connect(PeerSync peer) {
        query("sync.status", a -> {
            var s = peer.status();
            return dict("paired", s.paired(), "pairing", s.pairing(), "message", s.message(), "code", s.code(),
                    "qr", s.qr(), "last", s.last() == 0 ? "" : java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                            .withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.ofEpochMilli(s.last())));
        });
        command("sync.now", a -> peer.syncNow());
        command("sync.revoke", a -> peer.revoke());
        command("sync.pair", a -> peer.pair(a.text(1)));
        command("sync.confirm", a -> peer.confirm());
        command("sync.cancel", a -> peer.cancel());
    }

    public void query(String name, Function<Args,Object> operation) {
        if (operations.putIfAbsent(name, operation) != null) throw new IllegalArgumentException(name);
    }

    public void command(String name, Consumer<Args> action) {
        query(name, args -> {
            action.accept(args);
            return null;
        });
    }

    @Override public byte[] invoke(String name, byte[] arguments) {
        var operation = operations.get(name);
        if (operation == null) throw new IllegalArgumentException("Unknown SDK operation " + name);
        return Wire.encode(operation.apply(new Args((Map<?, ?>) Wire.decode(arguments))));
    }

    private String route() {
        if (state instanceof Practice.Screen p) return lower(p.page());
        if (state instanceof LibraryController.Screen) return "library";
        if (state instanceof Playing) return "survival";
        if (state instanceof Home) return "home";
        if (state instanceof Choose) return "choose";
        if (state instanceof Importing) return "importing";
        if (state instanceof Failure) return "failure";
        if (state instanceof StudyController.Study) return "study";
        return "loading";
    }

    private String message() {
        if (state instanceof Practice.Screen p) return p.message();
        if (state instanceof LibraryController.Screen l) return l.message();
        return state instanceof Failure f ? f.message() : "";
    }

    private static Object home(Home home) {
        var recent = home.recent();
        return dict("paused", home.pausedTitle(), "positions", home.count(), "message", home.message(),
                "recent", recent == null ? null : dict("standard", recent.isStandard(), "title", recent.title(),
                        "detail", recent.detail(), "start", recent.start()));
    }
}
