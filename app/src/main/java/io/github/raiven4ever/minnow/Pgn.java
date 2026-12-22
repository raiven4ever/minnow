package io.github.raiven4ever.minnow;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;

final class Pgn {
    private static final Pattern TAG = Pattern.compile("\\[([\\w]+)\\s+\"((?:[^\"\\\\]++|\\\\.)*+)\"\\s*]");
    private static final Pattern TOKEN = Pattern.compile("\\s+|\\{[^}]*\\}|;[^\\n\\r]*|\\(|\\)|\\d+\\.+|\\$\\d+|[^\\s{}();$]+");
    private static final char OPEN = '(', CLOSE = ')';
    private static final int MAX_TOKEN = 20, MAX_PLIES = 2048, MAX_NAME = 128;
    private static final int MIN_POSITIONS = 2;
    final SortedMap<String,String> tags = new TreeMap<>();
    final List<Chess> positions = new ArrayList<>();
    final String raw, white, black, result;

    Pgn(String text) {
        raw = text;
        String data = text.replace("\ufeff", "").trim();
        int start = data.indexOf('[');
        if (start < 0) throw new IllegalArgumentException("Share a PGN with player names, or open a .pgn file.");
        start = readTags(data, start);
        white = name("White");
        black = name("Black");
        if ("1".equals(tags.get("SetUp")) && !tags.containsKey("FEN")) throw invalid();
        Chess c = tags.containsKey("FEN") ? Chess.parse(tags.get("FEN")) : new Chess();
        positions.add(c);
        result = readMoves(data, start);
    }

    private int readTags(String data, int start) {
        Matcher tagsMatcher = TAG.matcher(data);
        while (start < data.length() && data.charAt(start) == '[') {
            if (!tagsMatcher.region(start, data.length()).lookingAt()) throw invalid();
            String key = tagsMatcher.group(1);
            String value = tagsMatcher.group(2).replace("\\\"", "\"").replace("\\\\", "\\");
            if (tags.containsKey(key)) throw invalid();
            tags.put(key, value);
            start = tagsMatcher.end();
            while (start < data.length() && Character.isWhitespace(data.charAt(start))) start++;
        }
        return start;
    }

    private String readMoves(String data, int start) {
        String end = null;
        for (String token : mainLine(data, start)) {
            if (end != null) throw new IllegalArgumentException("Import one game at a time.");
            if (token.matches("1-0|0-1|1/2-1/2|\\*")) end = token;
            else if (!token.matches("\\d+\\.+|\\.{3}|[?!]+|e\\.p\\.")) addMove(token);
        }
        if (positions.size() < MIN_POSITIONS) throw invalid();
        return end == null ? tags.getOrDefault("Result", "*") : end;
    }

    private static List<String> mainLine(String data, int start) {
        List<String> line = new ArrayList<>();
        Matcher tokens = TOKEN.matcher(data);
        int depth = 0;
        while (start < data.length()) {
            if (!tokens.region(start, data.length()).lookingAt()) throw invalid();
            String token = tokens.group();
            start = tokens.end();
            char first = token.charAt(0);
            if (isComment(first)) continue;
            depth = variationDepth(depth, first);
            if (depth == 0 && first != CLOSE) line.add(token);
        }
        if (depth != 0) throw invalid();
        return line;
    }

    private static boolean isComment(char first) {
        return Character.isWhitespace(first) || first == '{' || first == ';' || first == '$';
    }

    private static int variationDepth(int depth, char first) {
        if (first == OPEN) return depth + 1;
        if (first != CLOSE) return depth;
        if (depth == 0) throw invalid();
        return depth - 1;
    }

    private void addMove(String token) {
        if (token.length() > MAX_TOKEN || positions.size() > MAX_PLIES) throw invalid();
        Chess c = positions.get(positions.size() - 1);
        positions.add(c.play(c.resolve(token)));
    }

    private String name(String side) {
        String name = tags.getOrDefault(side, "").trim();
        if (name.isEmpty() || name.length() > MAX_NAME) throw invalid();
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

    interface Analyzer { Evaluation evaluate(Chess root, Chess.Move move) throws IOException; }
    interface Progress { void update(int count, int total) throws IOException; }

    Map<Integer,Evaluation> extract(boolean userWhite, Analyzer analyzer, Progress progress) throws IOException {
        SortedMap<Integer,Evaluation> exercises = new TreeMap<>();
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
