package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.sdk.*;
import io.github.raiven4ever.minnow.session.TrainingController.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.*;

/** Owns one interpreter on the UI thread. Controller updates during a call are read by the ensuing render. */
public final class Workspace implements AutoCloseable {
    public interface Factory { Machine open(FeatureBundle archive) throws IOException; }
    public record Frame(Map<?,?> data, Position position, long wake) {
        public Frame { data = Collections.unmodifiableMap(data); }
    }
    private final Bindings sdk;
    private final Factory factory;
    private final Consumer<Frame> publish;
    private final Consumer<String> error;
    private Optional<Machine> active = Optional.empty();
    private Optional<FeatureBundle> pending = Optional.empty();
    private boolean running;

    public Workspace(Bindings sdk, Factory factory, Consumer<Frame> publish, Consumer<String> error) {
        this.sdk = sdk;
        this.factory = factory;
        this.publish = publish;
        this.error = error;
    }

    public void update(State state) {
        sdk.state = state;
        if (!running) send(0, null);
    }

    public void load(FeatureBundle bundle) {
        if (sdk.state == null || running || sdk.practice.jobs.busy()) {
            pending = Optional.of(bundle);
            return;
        }
        pending = Optional.empty();
        try {
            install(factory.open(bundle));
        } catch (IOException | IllegalArgumentException | UncheckedIOException | IllegalStateException | LinkageError failure) {
            error.accept(failure.toString());
        }
    }

    private void install(Machine candidate) {
        var previous = sdk.deliver;
        sdk.deliver = (event, value) -> { if (active.filter(candidate::equals).isPresent()) send(event, value); };
        try {
            byte[] empty = Wire.encode(null);
            byte[] snapshot = active.map(old -> old.step(sdk, -1, empty)).orElse(empty);
            Frame first = step(candidate, active.isPresent() ? -2 : 0, snapshot);
            active.ifPresent(Machine::close);
            active = Optional.of(candidate);
            publish.accept(first);
        } finally {
            if (!active.filter(candidate::equals).isPresent()) {
                sdk.deliver = previous;
                candidate.close();
            }
        }
    }

    public void send(int event, Object value) {
        try {
            active.ifPresent(machine -> publish.accept(step(machine, event, Wire.encode(value))));
            pending.ifPresent(this::load);
        } catch (IllegalArgumentException | UncheckedIOException | IllegalStateException failure) {
            error.accept(failure.toString());
        }
    }

    private Frame step(Machine machine, int event, byte[] data) {
        running = true;
        try {
            var frame = (Map<?,?>) Wire.decode(machine.step(sdk, event, data));
            var board = frame.get("board") instanceof Map<?,?> b ? position((String) b.get("value")) : null;
            return new Frame(frame, board, wake());
        } finally {
            running = false;
        }
    }

    private long wake() {
        long now = System.currentTimeMillis();
        if (sdk.state instanceof Home home) return home.nextDue(now);
        if (sdk.state instanceof Practice.Screen p && p.page() == Practice.Page.DECK)
            return sdk.practice.recall.getDeck().nextDue(now);
        return 0;
    }

    private Position position(String source) {
        return switch (source) {
            case "survival" -> ((Playing) sdk.state).position();
            case "study" -> ((StudyController.Study) sdk.state).position();
            case "review" -> sdk.practice.recall.view().position();
            case "game" -> sdk.practice.game.getView().position();
            case "editor" -> {
                var editor = sdk.practice.editor.draft.view();
                yield new Position(editor.board(), editor.bottom(), editor.selected(), 0, null, null);
            }
            case "initial" -> new Position(new Chess().getBoard(), true, -1, 0, null, null);
            default -> throw new IllegalArgumentException(source);
        };
    }

    @Override public void close() {
        active.ifPresent(Machine::close);
        active = Optional.empty();
        pending = Optional.empty();
    }
}
