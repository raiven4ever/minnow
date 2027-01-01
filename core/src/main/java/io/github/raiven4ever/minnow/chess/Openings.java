package io.github.raiven4ever.minnow.chess;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class Openings {
    public record Line(String eco, String name, String moves, String fen, GamePhase phase, int plies, String search) {
        public String family() {
            int index = name.indexOf(':');
            return index < 0 ? name : name.substring(0, index);
        }
        public Chess replay() {
            Chess board = new Chess();
            for (String token : moves.split(" +")) {
                if (!token.endsWith(".")) board = board.play(board.resolve(token));
            }
            return board;
        }
    }
    private static final class Index {
        static final Openings BOOK = new Openings();
    }
    private final Map<String, Line> positions = new ConcurrentHashMap<>();
    private final List<Line> catalog;

    private Openings() {
        var resource = Openings.class.getResourceAsStream("/openings.bin");
        try (var in = new DataInputStream(new BufferedInputStream(Objects.requireNonNull(resource)))) {
            int size = in.readInt();
            var rows = new ArrayList<Line>(size);
            for (int i = 0; i < size; i++) {
                rows.add(readLine(in));
            }
            catalog = List.copyOf(rows);
        } catch (IOException failure) {
            throw new IllegalStateException("Could not read bundled openings", failure);
        }
    }

    private Line readLine(DataInputStream in) throws IOException {
        String eco = in.readUTF(), name = in.readUTF(), moves = in.readUTF(), fen = in.readUTF();
        String key = in.readUTF();
        Line line = new Line(eco, name, moves, fen, GamePhase.valueOf(in.readUTF()), in.readInt(), in.readUTF());
        positions.putIfAbsent(key, line);
        return line;
    }

    public static String key(Chess board) {
        String[] parts = board.fen().split(" ");
        if (board.ep >= 0 && board.legal().stream().noneMatch(move ->
                move.to() == board.ep && Character.toUpperCase(board.board.charAt(move.from())) == 'P')) {
            parts[3] = "-";
        }
        return String.join(" ", parts[0], parts[1], parts[2], parts[3]);
    }

    public static String at(Chess board) {
        if (board.isRandom()) return "";
        Line line = Index.BOOK.positions.get(key(board));
        return line == null ? "" : line.eco + " · " + line.name;
    }

    public static String identify(Chess board) {
        if (board == null || board.isRandom()) return "";
        for (Chess cursor = board; cursor != null; cursor = cursor.getPrevious()) {
            String name = at(cursor);
            if (!name.isEmpty()) return name;
        }
        return "";
    }

    public static List<Line> lines() { return Index.BOOK.catalog; }

    public static List<Line> search(String query, String family, boolean early, int offset, int count, Map<?, ?> pins) {
        String term = query.trim().toLowerCase(Locale.ROOT).replaceAll("\\d+\\.+\\s*", "").replaceAll("\\s+", " ");
        boolean first = query.trim().startsWith("1.");
        var unique = new java.util.LinkedHashMap<String, Line>();
        lines().stream().filter(line -> !early || line.phase == GamePhase.OPENING)
                .filter(line -> family.isEmpty() || family.equals(line.family()))
                .filter(line -> first ? line.search.contains((line.name + " " + term).toLowerCase(Locale.ROOT)) : line.search.contains(term))
                .forEach(line -> unique.merge(line.name, line, (a,b) -> a.plies <= b.plies ? a : b));
        var matches = unique.values().stream();
        if (!pins.isEmpty()) matches = matches.sorted(java.util.Comparator.comparing(line -> !pins.containsKey(line.name)));
        return matches.skip(offset).limit(count).collect(java.util.stream.Collectors.toList());
    }
}
