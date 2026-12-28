package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.FischerRandom;
import io.github.raiven4ever.minnow.training.*;
import java.util.*;

public final class PlaySetup {
    public enum Side { WHITE, BLACK, RANDOM }

    public record Option(String skill, String title, Chess start, Rating rating, Bot opponent,
                         Side side, boolean rated, boolean automatic) {
        Match newMatch(Random generator) {
            boolean white = switch (side) {
                case WHITE -> true;
                case BLACK -> false;
                case RANDOM -> generator.nextBoolean();
            };
            String fen = start.fen();
            return new Match(skill, title, fen, "", opponent, white, rated, rating, Chess.parse(fen));
        }

    }

    public record LastPlayed(String skill, String title, String start, boolean white, boolean rated) {}

    private final Practice host;
    private final Random generator = new Random();
    private final Map<String,Rating> ratings = new java.util.concurrent.ConcurrentSkipListMap<>();
    private static final String STANDARD_MODE = "Standard";
    private static final String RANDOM = "Fischer Random";
    private Option option;

    PlaySetup(Practice host) { this.host = host; }
    void reload(Map<String,Rating> values) { ratings.clear(); ratings.putAll(values); }
    public Option getOption() {
        if (option != null && !option.automatic()) {
            Bot latest = host.bots.find(option.opponent.id());
            if (latest == null || option.start.isRandom() && latest.maia()) {
                latest = host.bots.presets.nearest(option.rating(), option.start.isRandom());
                option = new Option(option.skill, option.title, option.start, option.rating, latest, option.side, false, true);
            } else if (!latest.equals(option.opponent)) {
                option = new Option(option.skill, option.title, option.start, option.rating, latest, option.side, false, false);
            }
        }
        return option;
    }
    Match newMatch() { return getOption().newMatch(generator); }

    private Rating rating(String skill, boolean randomMode) {
        Rating prior = ratings.get(skill);
        return prior == null ? Rating.seed(ratings.get(randomMode ? RANDOM : STANDARD_MODE)) : prior;
    }

    String shuffle() { return FischerRandom.start(generator).fen(); }

    void custom(Chess board, String title, String line, Side side) {
        String key = line.isEmpty() ? "position:" + board.fen().replaceFirst(" [0-9]+$", "") : "line:" + line;
        choose(key, title, board, side, true);
    }

    void choose(String skill, String title, Chess board, Side side, boolean rated) {
        Rating rating = rating(skill, board.isRandom());
        option = new Option(skill, title, board, rating, host.bots.presets.nearest(rating, board.isRandom()), side, rated, true);
        host.signal(Practice.Change.OPTIONS_UPDATED);
    }

    public void configure(Bot bot, Side side, boolean rated) {
        Bot selected = bot == null ? host.bots.presets.nearest(option.rating, option.start.isRandom()) : bot;
        if (option.start.isRandom() && selected.maia()) throw new IllegalArgumentException("Choose a Chess960 engine.");
        option = new Option(option.skill, option.title, option.start, option.rating, selected,
                side, rated && selected.estimate() != null,
                bot == null || (bot.equals(option.opponent) && option.automatic));
        host.signal(Practice.Change.OPTIONS_UPDATED);
    }

    Rating materialRating(ReducedMaterial group) { return rating("set:" + group, false); }
}
