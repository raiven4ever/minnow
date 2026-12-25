package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.engine.Stockfish;

/** Linked players follow changes to the analyst. Unlink keeps the last applied values. */
public record StudyOptions(Role analyst, Role white, Role black, boolean linkWhite, boolean linkBlack) {
    public record Role(String name, int depth, Bot bot) {
        public boolean manual() { return depth == 0 && bot == null; }
        public static Role stockfish(int depth) { return new Role("Stockfish", depth, null); }
        public static Role profile(Bot bot) { return new Role(bot.name(), 0, bot); }
    }

    public static final Role MANUAL = new Role("Manual", 0, null);
    public static final Role MINNOW = Role.profile(Bot.custom("Minnow", true, 2000, 1));

    public static StudyOptions initial() {
        return new StudyOptions(Role.stockfish(Stockfish.SURVIVAL_DEPTH), MANUAL, MANUAL, false, false);
    }

    public StudyOptions stop() { return new StudyOptions(analyst, MANUAL, MANUAL, false, false); }

    public StudyOptions changeAnalyst(Role next) {
        if (next.manual()) throw new IllegalArgumentException("Select an analyst");
        return new StudyOptions(next, linkWhite ? next : white, linkBlack ? next : black, linkWhite, linkBlack);
    }

    public StudyOptions change(boolean light, Role role, boolean link) {
        Role chosen = link ? analyst : role;
        return light ? new StudyOptions(analyst, chosen, black, link, linkBlack)
                : new StudyOptions(analyst, white, chosen, linkWhite, link);
    }
}
