package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.engine.SearchLimit;
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind;
import java.util.Locale;

/** Identity is independent of label and parameters. Estimates belong only to packaged entries. */
public record Bot(String id, String name, int level, double budget, Double estimate, int preset,
                  Engine engine, Kind kind, int threads, int hash) {
    public enum Engine {
        STOCKFISH("Stockfish 19", "stockfish", 20, 16),
        MAIA("Maia 3", "maia", 2400, 0),
        PATRICIA("Patricia 5.1", "patricia", 21, 32);

        public final String label;
        public final String executable;
        public final int maximum;
        public final int memory;
        Engine(String label, String executable, int maximum, int memory) {
            this.label = label;
            this.executable = executable;
            this.maximum = maximum;
            this.memory = memory;
        }

        public int minimum() {
            return switch (this) {
                case STOCKFISH -> 0;
                case MAIA -> 800;
                case PATRICIA -> 1;
            };
        }
    }

    private static final int LEGACY_FIELDS = 6;
    public static Bot parse(String row) {
        String[] f = row.split("[|]", -1);
        int strength = Integer.parseInt(f[2]);
        double amount = Double.parseDouble(f[3]);
        if (f.length == LEGACY_FIELDS) {
            Engine type = f[0].startsWith("maia3") ? Engine.MAIA : Engine.STOCKFISH;
            return new Bot(f[0], f[1], strength, amount, f[4].isEmpty() ? null : Double.valueOf(f[4]),
                    Integer.parseInt(f[5]), type, Kind.NODES, 1, type.memory);
        }
        return configured(f[0], f[1], Engine.valueOf(f[6]), strength, Kind.valueOf(f[7]), amount,
                Integer.parseInt(f[8]), Integer.parseInt(f[9]));
    }

    public static Bot custom(String name, boolean maia, int level, double budget) {
        Engine type = maia ? Engine.MAIA : Engine.STOCKFISH;
        return configured((maia ? "maia3:" : "sf19:") + name.trim(), name, type, level,
                Kind.NODES, budget, 1, type.memory);
    }

    private static boolean validTemperature(double value) { return value > 0 && value <= 2; }

    private static String checkedName(String label) {
        String name = label.trim();
        if (name.isEmpty() || name.contains("|") || name.contains("\n") || name.contains("\r"))
            throw new IllegalArgumentException("Enter a name without line breaks or |.");
        return name;
    }

    public static Bot configured(String id, String label, Engine type, int strength, Kind mode,
                                 double amount, int threads, int memory) {
        String name = checkedName(label);
        if (strength < type.minimum() || strength > type.maximum)
            throw new IllegalArgumentException("Choose a level from " + type.minimum() + " to " + type.maximum + ".");
        if (type == Engine.MAIA) {
            if (!validTemperature(amount)) throw new IllegalArgumentException("Temperature must be above 0 and at most 2.");
            return new Bot(id, name, strength, amount, null, 0, type, Kind.NODES, 1, 0);
        }
        SearchLimit limit = new SearchLimit(mode, (int) amount, threads, memory);
        if (limit.value() != amount) throw new IllegalArgumentException("Use a whole search limit.");
        return new Bot(id, name, strength, amount, null, 0, type, mode, threads, memory);
    }

    public String encode() {
        String row = id + "|" + name + "|" + level + "|" + budget + "|" + (estimate == null ? "" : estimate) + "|" + preset;
        return estimate != null ? row : row + "|" + engine + "|" + kind + "|" + threads + "|" + hash;
    }

    public boolean maia() { return engine == Engine.MAIA; }
    public boolean evaluator() { return engine == Engine.STOCKFISH && level == engine.maximum; }
    public boolean prepares() { return engine == Engine.PATRICIA && level == engine.maximum && kind == Kind.DEPTH; }

    public SearchLimit limit() {
        if (maia()) throw new IllegalStateException("Maia uses temperature");
        return new SearchLimit(kind, (int) budget, threads, hash);
    }

    public String details() {
        if (maia()) return String.format(Locale.ROOT, "Maia 3 · %d · T %s", level, budget);
        return engine.label + " · Skill " + level + " · " + limit().command();
    }
}
