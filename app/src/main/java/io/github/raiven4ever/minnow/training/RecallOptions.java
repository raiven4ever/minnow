package io.github.raiven4ever.minnow.training;

import java.util.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.concurrent.ConcurrentHashMap;

public final class RecallOptions {
    private static final String OFF = "Off", ON = "On", MIXED = "Mix";

    public enum Section {
        LIMITS("Daily limits"), LEARNING("Learning"), SCHEDULE("Scheduling"),
        ORDER("Puzzle order"), STUDY("Study preferences"), ADVANCED("Advanced FSRS");

        public final String title;
        Section(String title) { this.title = title; }
    }

    public enum Key {
        NEW(Section.LIMITS, "New puzzles per day", 20, 0, 9999),
        REVIEWS(Section.LIMITS, "Reviews per day", 200, 0, 9999),
        IGNORE(Section.LIMITS, "New puzzles ignore review limit", OFF, OFF, ON),
        NEW_TODAY(Section.LIMITS, "New today only", "", 0, 9999),
        REVIEWS_TODAY(Section.LIMITS, "Reviews today only", "", 0, 9999),

        LEARN(Section.LEARNING, "Learning steps", "1m 10m"),
        RELEARN(Section.LEARNING, "Relearning steps", "10m"),
        LEECH(Section.LEARNING, "Leech threshold in lapses", 8, 1, 999),
        ACTION(Section.LEARNING, "Leech action", "Tag only", "Tag only", "Suspend"),

        RETENTION(Section.SCHEDULE, "Desired retention (%)", 90, 70, 99),
        MAX(Section.SCHEDULE, "Maximum interval (days)", 36500, 1, 36500),
        MON(Section.SCHEDULE, "Monday"), TUE(Section.SCHEDULE, "Tuesday"),
        WED(Section.SCHEDULE, "Wednesday"), THU(Section.SCHEDULE, "Thursday"),
        FRI(Section.SCHEDULE, "Friday"), SAT(Section.SCHEDULE, "Saturday"),
        SUN(Section.SCHEDULE, "Sunday"),

        FRESH(Section.ORDER, "New puzzles", "Oldest first", "Oldest first", "Newest first", "Random"),
        MIX(Section.ORDER, "New and review", MIXED, MIXED, "New first", "Reviews first"),
        INTERDAY(Section.ORDER, "Overnight learning", MIXED, MIXED, "Before reviews", "After reviews"),
        SORT(Section.ORDER, "Review order", "Due, then random", "Due, then random", "Random",
                "Easiest first", "Hardest first", "Shortest interval", "Longest interval",
                "Lowest retrievability", "Highest retrievability"),

        HOUR(Section.STUDY, "Day starts at hour (0–23)", 4, 0, 23),
        AHEAD(Section.STUDY, "Learn ahead (minutes)", 20, 0, 1440),
        CAP(Section.STUDY, "Recorded time limit (seconds)", 60, 1, 9999),
        TIMER(Section.STUDY, "Show timer", OFF, OFF, ON),
        STOP(Section.STUDY, "Stop timer on answer", OFF, OFF, ON),
        AUTO(Section.STUDY, "Advance after grading (seconds, 0 off)", 0, 0, 3600),

        PARAMS(Section.ADVANCED, "FSRS parameters", ""),
        RESCHEDULE(Section.ADVANCED, "Reschedule on model change", OFF, OFF, ON),
        HISTORICAL(Section.ADVANCED, "Historical retention (%)", 90, 70, 99),
        CUTOFF(Section.ADVANCED, "Ignore history before (YYYY-MM-DD)", "");

        public final String label, initial;
        public final Section section;
        public final List<String> choices;
        private final int min, max;

        Key(Section section, String label) {
            this(section, label, "Normal", "Normal", "Reduced", "Minimum");
        }
        Key(Section section, String label, String initial, String... choices) {
            this(section, label, initial, -1, -1, choices);
        }
        Key(Section section, String label, int initial, int min, int max) {
            this(section, label, Integer.toString(initial), min, max);
        }
        Key(Section section, String label, String initial, int min, int max, String... choices) {
            this.section = section;
            this.label = label;
            this.initial = initial;
            this.min = min;
            this.max = max;
            this.choices = Collections.unmodifiableList(Arrays.asList(choices));
        }

        private static long cutoff(String value) {
            if (value.isEmpty()) return 0;
            if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException();
            try {
                return LocalDate.parse(value).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
            } catch (DateTimeException invalid) {
                throw new IllegalArgumentException(invalid);
            }
        }

        private static int secondsPerUnit(char unit) {
            return switch (unit) {
                case 'm' -> 60;
                case 'h' -> 3600;
                case 'd' -> 86400;
                default -> 1;
            };
        }

        private static List<Integer> steps(String value) {
            List<Integer> result = new ArrayList<>();
            if (!value.isEmpty()) for (String token : value.split("\\s+")) {
                if (!token.matches("[1-9][0-9]{0,4}[smhd]")) throw new IllegalArgumentException();
                int multiplier = secondsPerUnit(token.charAt(token.length() - 1));
                long seconds = Long.parseLong(token.substring(0, token.length() - 1)) * multiplier;
                if (seconds > 30 * 86400 || result.size() >= 99) throw new IllegalArgumentException();
                result.add((int) seconds);
            }
            return Collections.unmodifiableList(result);
        }

        private void range(String value) {
            int number = Integer.parseInt(value);
            if (number < min || number > max) throw new IllegalArgumentException();
        }

        private void validate(String value) {
            if (min >= 0) range(value);
            else if (this == PARAMS) Fsrs.parse(value);
            else if (this == CUTOFF) cutoff(value);
            else if (choices.isEmpty()) steps(value);
            else if (!choices.contains(value)) throw new IllegalArgumentException();
        }

        public String error(String input) {
            String value = input.trim();
            if (value.equals(initial)) return "";
            try {
                validate(value);
                return "";
            } catch (IllegalArgumentException bad) {
                return min >= 0 ? "Enter " + min + "–" + max : "Check " + label;
            }
        }
    }

    private final Map<Key,String> values;
    public final long overrideDay;
    public final Fsrs model;
    public final List<Integer> learning, relearning;
    public final long ignoreBefore;

    public RecallOptions(Map<Key,String> input, long overrideDay) {
        Map<Key,String> copy = new ConcurrentHashMap<>();
        for (Key key : Key.values()) {
            String value = input.getOrDefault(key, key.initial).trim();
            String error = key.error(value);
            if (!error.isEmpty()) throw new IllegalArgumentException(error);
            copy.put(key, value);
        }
        values = Collections.unmodifiableMap(copy);
        this.overrideDay = overrideDay;
        model = Fsrs.parse(get(Key.PARAMS));
        learning = Key.steps(get(Key.LEARN));
        relearning = Key.steps(get(Key.RELEARN));
        ignoreBefore = Key.cutoff(get(Key.CUTOFF));
    }

    public static RecallOptions defaults() { return new RecallOptions(Collections.emptyMap(), 0); }
    public String get(Key key) { return values.get(key); }
    public int number(Key key) { return Integer.parseInt(get(key)); }
    public boolean enabled(Key key) { return ON.equals(get(key)); }
    public int index(Key key) { return key.choices.indexOf(get(key)); }
    public StudyDay day(long now) { return StudyDay.at(now, number(Key.HOUR)); }
    public int ease(int weekday) { return index(Key.values()[Key.MON.ordinal() + weekday]); }

    public Map<Key,String> edit(long now) {
        Map<Key,String> result = new ConcurrentHashMap<>(values);
        if (day(now).start() != overrideDay) {
            result.put(Key.NEW_TODAY, "");
            result.put(Key.REVIEWS_TODAY, "");
        }
        return result;
    }

    public int limit(Key regular, Key today, StudyDay day) {
        return number(day.start() == overrideDay && !get(today).isEmpty() ? today : regular);
    }
}
