package io.github.raiven4ever.minnow.sdk;

import io.github.raiven4ever.minnow.session.RecallQueue;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

/** Stable slots for the platform's queue, countdown and navigation bindings. */
public final class Overview {
    // Preserve access before boot and if a packaged module or native library is unavailable.
    public static final Overview DEFAULT = new Overview(new String[]{
        "overview", "Recall", "Statistics", "Your review queue", "NEW", "LEARNING", "DUE", "held by daily limits",
        "Find one move", "Practise both colors from your side.", "Learning", "Next puzzle in",
        "Daily limit reached", "Adjust today’s limits in Settings to study more.",
        "Nothing due", "Choose a game or position to add puzzles.", "BROWSE", "UNDO", "PRIMARY",
        "Browse puzzles", "History, suspension and deletion", "Undo last grade", "Study now", "Open library"
    });
    public enum Count {
        NEW("New"), LEARNING("Learning"), DUE("Due");
        public final String label;
        Count(String label) { this.label = label; }

        public int value(RecallQueue queue) {
            return switch (this) {
                case NEW -> queue.fresh();
                case LEARNING -> queue.learning();
                case DUE -> queue.due();
            };
        }
    }
    public enum Action { BROWSE, UNDO, PRIMARY }
    public enum State { READY, WAITING, LIMITED, EMPTY }
    public record Message(String title, String detail) {}

    public final String title, statistics, heading, held, undo, study, library;
    public final List<Count> counts;
    public final List<Action> actions;
    public final Message ready, waiting, limited, empty, browse;

    Overview(String[] data) {
        if (data.length != 24 || !"overview".equals(data[0]))
            throw new IllegalArgumentException("Expected overview");
        title = data[1];
        statistics = data[2];
        heading = data[3];
        counts = ordered(Count.class, data, 4);
        held = data[7];
        ready = new Message(data[8], data[9]);
        waiting = new Message(data[10], data[11]);
        limited = new Message(data[12], data[13]);
        empty = new Message(data[14], data[15]);
        actions = ordered(Action.class, data, 16);
        browse = new Message(data[19], data[20]);
        undo = data[21];
        study = data[22];
        library = data[23];
    }

    private static <T extends Enum<T>> List<T> ordered(Class<T> type, String[] data, int start) {
        T[] values = type.getEnumConstants();
        EnumSet<T> required = EnumSet.allOf(type);
        for (int i = 0; i < values.length; i++) {
            T value = Enum.valueOf(type, data[start + i]);
            if (!required.remove(value)) throw new IllegalArgumentException("Duplicate " + value);
            values[i] = value;
        }
        return Collections.unmodifiableList(Arrays.asList(values));
    }

    public static State state(RecallQueue queue) {
        if (queue.first().isPresent()) return State.READY;
        if (queue.learning() > 0) return State.WAITING;
        return queue.hidden() > 0 ? State.LIMITED : State.EMPTY;
    }
}
