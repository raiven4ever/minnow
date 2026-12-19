package io.github.raiven4ever.minnow;

import java.util.*;
import java.util.regex.*;

final class Pgn {
    private static final Pattern TAG = Pattern.compile("\\[([\\w]+)\\s+\"((?:[^\"\\\\]++|\\\\.)*+)\"\\s*]");
    private static final Pattern TOKEN = Pattern.compile("\\s+|\\{[^}]*\\}|;[^\\n\\r]*|\\(|\\)|\\d+\\.+|\\$\\d+|[^\\s{}();$]+");
    final Map<String,String> tags = new LinkedHashMap<>();
    final List<Chess> positions = new ArrayList<>();
    final String raw, white, black, result;

    Pgn(String text) {
        raw = text;
        String data = text.replace("\ufeff", "").trim();
        int start = data.indexOf('[');
        if (start < 0) throw new IllegalArgumentException("Share a PGN with player names, or open a .pgn file.");
        Matcher tagsMatcher = TAG.matcher(data);
        while (start < data.length() && data.charAt(start) == '[') {
            if (!tagsMatcher.region(start, data.length()).lookingAt()) throw invalid();
            String key = tagsMatcher.group(1);
            String value = tagsMatcher.group(2).replace("\\\"", "\"").replace("\\\\", "\\");
            if (tags.put(key, value) != null) throw invalid();
            start = tagsMatcher.end();
            while (start < data.length() && Character.isWhitespace(data.charAt(start))) start++;
        }
        white = name("White");
        black = name("Black");
        if ("1".equals(tags.get("SetUp")) && !tags.containsKey("FEN")) throw invalid();
        Chess c = tags.containsKey("FEN") ? Chess.parse(tags.get("FEN")) : new Chess();
        positions.add(c);
        Matcher tokens = TOKEN.matcher(data);
        int depth = 0;
        String end = null;
        while (start < data.length()) {
            if (!tokens.region(start, data.length()).lookingAt()) throw invalid();
            String token = tokens.group();
            start = tokens.end();
            char first = token.charAt(0);
            if (Character.isWhitespace(first) || first == '{' || first == ';' || first == '$') continue;
            if (first == '(') { depth++; continue; }
            if (first == ')') { if (--depth < 0) throw invalid(); continue; }
            if (depth != 0) continue;
            if (end != null) throw new IllegalArgumentException("Import one game at a time.");
            if (token.matches("1-0|0-1|1/2-1/2|\\*")) { end = token; continue; }
            if (token.matches("\\d+\\.+|\\.{3}|[?!]+|e\\.p\\.")) continue;
            if (token.length() > 20 || positions.size() > 2048) throw invalid();
            c = c.play(c.resolve(token));
            positions.add(c);
        }
        if (depth != 0 || positions.size() < 2) throw invalid();
        result = end == null ? tags.getOrDefault("Result", "*") : end;
    }

    private String name(String side) {
        String name = tags.getOrDefault(side, "").trim();
        if (name.isEmpty() || name.length() > 128) throw invalid();
        return name;
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid PGN. Check the player names and moves.");
    }

    Boolean identify(String saved) {
        boolean w = white.equalsIgnoreCase(saved), b = black.equalsIgnoreCase(saved);
        return w == b ? null : w;
    }

    String key(boolean userWhite) {
        StringBuilder id = new StringBuilder();
        for (String value : new String[]{white, black, tags.getOrDefault("Link", ""),
                tags.getOrDefault("Date", ""), tags.getOrDefault("StartTime", "")})
            id.append(value.length()).append(':').append(value.toLowerCase(Locale.ROOT));
        id.append(userWhite).append(positions.get(0).fen());
        for (int i = 1; i < positions.size(); i++) id.append(' ').append(positions.get(i).last.uci());
        return id.toString();
    }

    interface Analyzer { Evaluation evaluate(Chess root, Chess.Move move) throws Exception; }
    interface Progress { void update(int count, int total) throws Exception; }

    Map<Integer,Evaluation> extract(boolean userWhite, Analyzer analyzer, Progress progress) throws Exception {
        Map<Integer,Evaluation> exercises = new LinkedHashMap<>();
        int first = positions.get(0).white == userWhite ? 0 : 1;
        int total = (positions.size() - first) / 2;
        for (int i = first; i < positions.size() - 1; i += 2) {
            progress.update(i / 2, total);
            Evaluation e = analyzer.evaluate(positions.get(i), positions.get(i+1).last);
            if (e.grade() == Evaluation.Grade.Blunder) exercises.put(i, e);
        }
        progress.update(total, total);
        return exercises;
    }
}
