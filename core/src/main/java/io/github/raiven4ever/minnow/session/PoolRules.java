package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.GamePhase;
import java.math.BigDecimal;

record PoolRules(int minimum, int maximum, int recent, int retirement, int fresh, int cap, Advantage advantage) {
    enum Advantage { BALANCED, WINNING, LOSING, ANY }
    static final PoolRules DEFAULT = new PoolRules(20, 100, 10, 3, 1, 150, Advantage.BALANCED);
    private static final int EVEN = 50;
    private static final String MIN = "minimum", MAX = "maximum", RECENT = "recent", RETIRE = "retire",
            FRESH = "fresh", CAP = "cap", ADVANTAGE = "advantage";

    PoolRules {
        if (minimum < 0 || maximum < 1 || minimum > maximum)
            throw new IllegalArgumentException("Minimum must be between zero and the positive maximum.");
        if (recent < 0 || retirement < 1 || fresh < 0 || fresh > maximum)
            throw new IllegalArgumentException("Choose nonnegative counts, at least one success, and a refill no larger than the maximum.");
        if (cap < 0 || cap <= EVEN && (advantage == Advantage.WINNING || advantage == Advantage.LOSING))
            throw new IllegalArgumentException("Winning or losing requires a limit greater than 0.50 pawns.");
    }

    boolean accepts(int whiteScore, boolean white) {
        int relative = white ? whiteScore : -whiteScore;
        return Math.abs(relative) <= cap && switch (advantage) {
            case ANY -> true;
            case BALANCED -> Math.abs(relative) <= EVEN;
            case WINNING -> relative > EVEN;
            case LOSING -> relative < -EVEN;
        };
    }

    static PoolRules parse(Args fields) {
        if (!fields.text(CAP).matches("[0-9]+([.][0-9]{1,2})?"))
            throw new IllegalArgumentException("Enter a nonnegative pawn limit with up to two decimals.");
        try {
            return new PoolRules(Integer.parseInt(fields.text(MIN)), Integer.parseInt(fields.text(MAX)),
                    Integer.parseInt(fields.text(RECENT)), Integer.parseInt(fields.text(RETIRE)),
                    Integer.parseInt(fields.text(FRESH)), new BigDecimal(fields.text(CAP)).movePointRight(2).intValueExact(),
                    Advantage.valueOf(fields.text(ADVANTAGE)));
        } catch (NumberFormatException | ArithmeticException invalid) {
            throw new IllegalArgumentException("Enter whole counts and a pawn limit with up to two decimals.", invalid);
        }
    }

    Object fields() {
        return Args.dict(MIN, Integer.toString(minimum), MAX, Integer.toString(maximum), RECENT, Integer.toString(recent),
                RETIRE, Integer.toString(retirement), FRESH, Integer.toString(fresh), CAP, BigDecimal.valueOf(cap, 2).toPlainString(),
                ADVANTAGE, advantage.name());
    }

    static PoolRules read(Preferences prefs, GamePhase phase) {
        String key = phase.name();
        return new PoolRules(prefs.getInt(key + MIN, DEFAULT.minimum), prefs.getInt(key + MAX, DEFAULT.maximum),
                prefs.getInt(key + RECENT, DEFAULT.recent), prefs.getInt(key + RETIRE, DEFAULT.retirement),
                prefs.getInt(key + FRESH, DEFAULT.fresh), prefs.getInt(key + CAP, DEFAULT.cap),
                Advantage.valueOf(prefs.getString(key + ADVANTAGE, DEFAULT.advantage.name())));
    }

    void save(Preferences.Editor editor, GamePhase phase) {
        String key = phase.name();
        editor.putInt(key + MIN, minimum).putInt(key + MAX, maximum).putInt(key + RECENT, recent)
                .putInt(key + RETIRE, retirement).putInt(key + FRESH, fresh).putInt(key + CAP, cap)
                .putString(key + ADVANTAGE, advantage.name());
    }
}
