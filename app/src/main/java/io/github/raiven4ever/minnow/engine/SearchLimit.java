package io.github.raiven4ever.minnow.engine;

/** One UCI stopping condition per Stockfish search. */
public record SearchLimit(Kind kind, int value) {
    public enum Kind {
        TIME("movetime", 1000, 60_000),
        DEPTH("depth", Stockfish.SURVIVAL_DEPTH, 30),
        NODES("nodes", 40_000, 100_000_000);

        private final String token;
        public final int initial;
        public final int maximum;

        Kind(String token, int initial, int maximum) {
            this.token = token;
            this.initial = initial;
            this.maximum = maximum;
        }

        public boolean valid(String text) {
            if (text == null || !text.matches("[0-9]{1,9}")) return false;
            return accepts(Integer.parseInt(text));
        }

        public boolean accepts(int amount) {
            return amount > 0 && amount <= maximum;
        }
    }

    public SearchLimit {
        if (!kind.accepts(value)) throw new IllegalArgumentException("Invalid search limit");
    }

    public String command() { return kind.token + " " + value; }
}
