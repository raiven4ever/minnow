package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.sdk.Interpreter;
import io.github.raiven4ever.minnow.sdk.Wire;
import io.github.raiven4ever.minnow.sdk.Ranking;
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
        query("sampleMinimum", a -> {
            var scores = map(a.list(1), row -> {
                var values = new Args((Map<?, ?>) row);
                return new Ranking.Score<>(values.n("key"), values.number("primary"), values.number("secondary"));
            });
            var draw = Ranking.sampleMinimum(scores, java.util.concurrent.ThreadLocalRandom.current());
            return dict("key", draw.key(), "primaryTies", draw.primaryTies(), "finalTies", draw.finalTies());
        });
        query("sessions", a -> controller.sessions.facts());
        query("desktop", a -> desktop);
        query("initialFen", a -> new Chess().fen());
        query("status", a -> dict("tag", stateTag(), "message", message(), "practice", state instanceof Practice.Screen,
                "title", state instanceof Loading l ? l.title() : "",
                "busy", state instanceof Practice.Screen p ? p.busy() : state instanceof LibraryController.Screen s && s.busy()));
        query("home", a -> home((Home) state));
        command("prepare", a -> {
            var done = deliver;
            practice.prepare(a.flag(2), () -> done.accept(a.n(1), null));
        });
        command("acknowledge", a -> practice.signal(Practice.Change.NONE));
        query("launch", a -> {
            var launch = (Launch) state;
            var saved = launch.saved();
            return dict("restored", saved != null, "playing", saved != null && saved.getBoolean("playing"),
                    "shared", launch.document() != null);
        });
        command("refresh", a -> controller.home(Objects.requireNonNullElse(a.text(1), "")));
        new CatalogApi(this, controller.context.preferences("workspace"));
        new LinkApi(this);
        new LineApi(this);
        new BoardApi(this);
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

    private static final Map<Class<?>, String> TAGS = Map.of(
            LibraryController.Screen.class, "catalog", Playing.class, "attempt", Launch.class, "launch",
            Finished.class, "finished", Home.class, "dashboard", Choose.class, "pgn",
            Importing.class, "import_progress", Failure.class, "failure", StudyController.Study.class, "analysis",
            Loading.class, "loading");

    private String stateTag() {
        if (state instanceof PhasePractice.Menu) return "training";
        if (state instanceof PhasePractice.Collection) return "pool";
        if (state instanceof SurvivalQueue.Screen) return "queue";
        return state instanceof Practice.Screen p ? p.change() : TAGS.get(state.getClass());
    }

    private String message() {
        if (state instanceof Practice.Screen p) return p.message();
        if (state instanceof Finished f) return f.message();
        if (state instanceof LibraryController.Screen l) return l.message();
        return state instanceof Failure f ? f.message() : "";
    }

    private static Object home(Home home) {
        var recent = home.recent();
        return dict("nextDue", home.nextDue(System.currentTimeMillis()), "paused", home.pausedTitle(), "positions", home.count(), "message", home.message(),
                "recent", recent == null ? null : dict("skill", recent.skill(), "title", recent.title(),
                        "rated", recent.rated(), "white", recent.white(), "start", recent.start()));
    }
}
