package io.github.raiven4ever.minnow.training;

import java.util.Locale;

/** A null estimate is intentionally unrated. Only the packaged registry supplies estimates. */
public record Bot(String id, String name, int level, double budget, Double estimate, int preset) {
    public static Bot parse(String row) {
        String[] f = row.split("\\|");
        return new Bot(f[0], f[1], Integer.parseInt(f[2]), Double.parseDouble(f[3]),
                f[4].isEmpty() ? null : Double.valueOf(f[4]), Integer.parseInt(f[5]));
    }

    public static Bot custom(String name, boolean maia, int level, double budget) {
        String clean = name.trim();
        if (clean.isEmpty() || clean.contains("|") || clean.contains("\n"))
            throw new IllegalArgumentException("Enter a bot name without separators.");
        if (!Double.isFinite(budget) || budget <= 0) throw new IllegalArgumentException("Invalid budget");
        validate(maia, level, budget);
        return new Bot((maia ? "maia3:" : "sf19:") + clean, clean, level, budget, null, 0);
    }

    private static void validate(boolean maia, int level, double budget) {
        if (maia) validateMaia(level, budget);
        else if (level < 0 || level > 20 || budget > 40000 || budget != Math.rint(budget)) {
            throw new IllegalArgumentException("Check Stockfish settings");
        }
    }

    private static void validateMaia(int level, double budget) {
        if (level < 800 || level > 2400 || budget > 2) throw new IllegalArgumentException("Check Maia settings");
    }

    public String encode() {
        return id + "|" + name + "|" + level + "|" + budget + "|" + (estimate == null ? "" : estimate) + "|" + preset;
    }

    public boolean maia() { return id.startsWith("maia3"); }
    public String details() {
        return maia() ? String.format(Locale.ROOT, "Maia 3 · %d · T %.1f", level, budget)
                : "Stockfish 19 · Skill " + level + " · " + (int) budget + " nodes";
    }
}
