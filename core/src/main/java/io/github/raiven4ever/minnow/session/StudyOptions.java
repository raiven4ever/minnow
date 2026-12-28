package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Bot;

/** Linked players follow changes to the analyst. Unlink keeps the last applied values. */
public record StudyOptions(Role analyst, Role white, Role black, boolean linkWhite, boolean linkBlack) {
    public record Role(Bot bot) {
        Role resolve(Bots bots, Bots.Use use) {
            return manual() ? this : profile(bots.require(bot.id(), use));
        }
        public boolean manual() { return bot == null; }
        public static Role profile(Bot bot) { return new Role(java.util.Objects.requireNonNull(bot)); }
    }

    public static final Role MANUAL = new Role(null);

    public static StudyOptions initial(Bot analyst) {
        return new StudyOptions(Role.profile(analyst), MANUAL, MANUAL, false, false);
    }

    StudyOptions resolve(Bots bots, boolean random) {
        var use = random ? Bots.Use.RANDOM : Bots.Use.PLAYER;
        return new StudyOptions(analyst.resolve(bots, use), white.resolve(bots, use), black.resolve(bots, use), linkWhite, linkBlack);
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
