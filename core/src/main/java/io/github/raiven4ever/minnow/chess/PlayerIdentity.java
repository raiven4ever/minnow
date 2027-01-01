package io.github.raiven4ever.minnow.chess;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

public record PlayerIdentity(String by, String site, String event, String player, String aliases) {
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}\\u0085]+");

    public static PlayerIdentity.Headers headers(String raw) {
        var fields = new TreeMap<String,String>();
        java.util.regex.Matcher tags = Pgn.TAG.matcher(raw);
        int start = 0;
        while (start < raw.length()) {
            if (Character.isWhitespace(raw.charAt(start)) || raw.charAt(start) == '\ufeff') {
                start++;
                continue;
            }
            if (!tags.region(start, raw.length()).lookingAt()) break;
            fields.put(tags.group(1), tags.group(2).replace("\\\"", "\"").replace("\\\\", "\\"));
            start = tags.end();
        }
        return new PlayerIdentity.Headers(fields.getOrDefault("Site", ""), fields.getOrDefault("Event", ""),
                fields.getOrDefault("White", ""), fields.getOrDefault("Black", ""), fields.getOrDefault("Result", ""),
                fields.getOrDefault("UTCDate", fields.getOrDefault("Date", "")),
                fields.getOrDefault("UTCTime", fields.getOrDefault("StartTime", "")), fields.getOrDefault("Link", ""));
    }

    public record Headers(String site, String event, String white, String black, String result,
                          String date, String time, String link) {
        public String resultFor(String side) {
            if (side.isEmpty()) return "";
            return switch (result) {
                case "1-0" -> "WHITE".equals(side) ? "Win" : "Loss";
                case "0-1" -> "BLACK".equals(side) ? "Win" : "Loss";
                case "1/2-1/2" -> "Draw";
                default -> "";
            };
        }
    }

    public static List<PlayerIdentity> rules(Object data) {
        var rules = new ArrayList<PlayerIdentity>();
        if (data instanceof List<?> entries)
            for (Object row : entries) if (row instanceof Map<?,?> map) rules.add(read(map));
        return List.copyOf(rules);
    }

    private static PlayerIdentity read(Map<?,?> row) {
        return new PlayerIdentity((String) row.get("by"), (String) row.get("site"),
                (String) row.get("event"), (String) row.get("player"), (String) row.get("aliases"));
    }

    private static String fold(String text) {
        return SPACES.matcher(text).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }

    private static String domain(String value) {
        if (!value.contains(".") || value.contains(" ")) return "";
        try {
            URI uri = URI.create(value.contains("://") ? value : "https://" + value);
            String host = uri.getHost();
            if (host == null || uri.getUserInfo() != null) return "";
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (IllegalArgumentException invalid) {
            return "";
        }
    }

    private boolean matchesSite(String text) {
        String expected = fold(site);
        String actual = fold(text);
        if (expected.isEmpty()) return false;
        if (expected.equals(actual)) return true;
        String suffix = domain(expected);
        String host = domain(actual);
        return !suffix.isEmpty() && (host.equals(suffix) || host.endsWith("." + suffix));
    }

    private boolean matches(Headers game) {
        if (!"Event".equals(by) && !matchesSite(game.site)) return false;
        return "Site".equals(by) || !fold(event).isEmpty() && fold(event).equals(fold(game.event));
    }

    private boolean accepts(String name) {
        String key = fold(name);
        if (key.isEmpty() || "?".equals(key)) return false;
        if (key.equals(fold(player))) return true;
        for (String alias : aliases.split("[;\\n]")) if (fold(alias).equals(key)) return true;
        return false;
    }

    private boolean applies(Headers game, int score, int specificity) {
        return score >= specificity && matches(game);
    }

    public static String identify(Headers game, List<PlayerIdentity> rules) {
        int specificity = 0;
        boolean white = false, black = false;
        for (PlayerIdentity rule : rules) {
            int score = "Both".equals(rule.by) ? 2 : 1;
            if (!rule.applies(game, score, specificity)) continue;
            boolean w = rule.accepts(game.white), b = rule.accepts(game.black);
            if (!w && !b) continue;
            if (score > specificity) {
                white = false;
                black = false;
                specificity = score;
            }
            white |= w;
            black |= b;
        }
        return white == black ? "" : white ? "WHITE" : "BLACK";
    }
}
