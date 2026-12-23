package io.github.raiven4ever.minnow.android;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.FischerRandom;
import io.github.raiven4ever.minnow.training.*;
import java.util.*;

public final class PlaySetup {
    public record Option(String skill, String title, Chess start, Rating rating, Bot opponent,
                         boolean white, boolean rated, String reason, boolean automatic) {
        public String placement() {
            return rating.established() ? "Established" : "Provisional · " + rating.games() + "/10";
        }
    }

    public record Row(ReducedMaterial group, Rating rating, String label, float fraction) {}
    private final Practice host;
    private final Random generator = new Random();
    private final Map<String,Rating> ratings = new java.util.concurrent.ConcurrentSkipListMap<>();
    private static final String STANDARD_MODE = "Standard";
    private static final String RANDOM = "Fischer Random";
    private Option option;

    PlaySetup(Practice host) { this.host = host; }
    void reload(Map<String,Rating> values) { ratings.clear(); ratings.putAll(values); }
    public Option getOption() { return option; }

    private Rating rating(String skill, boolean randomMode) {
        Rating prior = ratings.get(skill);
        return prior == null ? Rating.seed(ratings.get(randomMode ? RANDOM : STANDARD_MODE)) : prior;
    }

    public void standard(boolean randomMode) {
        String name = randomMode ? RANDOM : STANDARD_MODE;
        choose(name, name, randomMode ? FischerRandom.start(generator) : new Chess(), "");
    }

    public void custom(Chess board, String title, String line) {
        String key = line.isEmpty() ? "position:" + board.fen().replaceFirst(" [0-9]+$", "") : "line:" + line;
        choose(key, title, board, "");
    }

    private void choose(String skill, String title, Chess board, String reason) {
        Rating rating = rating(skill, board.isRandom());
        option = new Option(skill, title, board, rating, host.bots.nearest(rating, board.isRandom()), true, true, reason, true);
        host.show(reason.isEmpty() ? Practice.Page.MATCH : Practice.Page.WEAKEST);
    }

    public void configure(Bot bot, boolean white, boolean rated) {
        Bot selected = bot == null ? host.bots.nearest(option.rating, option.start.isRandom()) : bot;
        option = new Option(option.skill, option.title, option.start, option.rating, selected,
                white, rated && selected.estimate() != null, option.reason,
                bot == null || (bot.equals(option.opponent) && option.automatic));
        host.show(Practice.Page.MATCH);
    }

    public List<Row> rows() {
        Map<ReducedMaterial,Rating> table = new java.util.concurrent.ConcurrentSkipListMap<>();
        for (ReducedMaterial group : ReducedMaterial.values()) table.put(group, rating("set:" + group, false));
        double scale = table.values().stream().mapToDouble(Rating::points).max().orElse(1);
        List<Row> rows = new ArrayList<>();
        table.forEach((group, value) -> rows.add(new Row(group, value, label(group),
                (float) (value.points() / Math.max(1, scale)))));
        return rows;
    }

    private static String label(ReducedMaterial group) {
        List<String> pieces = new ArrayList<>();
        String rank = group.start().getBoard().substring(56);
        if (rank.contains("Q")) pieces.add("Queens");
        if (rank.contains("N")) pieces.add("Knights");
        if (rank.contains("B")) pieces.add("Bishops");
        if (rank.contains("R")) pieces.add("Rooks");
        return pieces.isEmpty() ? "None" : android.text.TextUtils.join(" + ", pieces);
    }

    public void material(ReducedMaterial selection) {
        Map<ReducedMaterial,Rating> table = new java.util.concurrent.ConcurrentSkipListMap<>();
        for (Row row : rows()) table.put(row.group, row.rating);
        ReducedMaterial group = selection == null ? ReducedMaterial.weakest(table, generator) : selection;
        String name = group == ReducedMaterial.PAWNS ? "Kings and pawns" : label(group);
        String reason = "";
        if (selection == null) {
            List<ReducedMaterial> same = new ArrayList<>();
            table.forEach((key, value) -> { if (value.points() == table.get(group).points()) same.add(key); });
            reason = same.size() == 1 ? "This is your lowest-rated combination."
                    : "Tied for the lowest rating. " + (same.stream().anyMatch(key -> key != group
                    && key.getPiecesPerSide() == group.getPiecesPerSide())
                    ? "Chosen at random among the tied starts with the fewest pieces."
                    : "This start has fewer pieces than the other tied combinations.");
        }
        choose("set:" + group, name, group.start(), reason);
    }
}
