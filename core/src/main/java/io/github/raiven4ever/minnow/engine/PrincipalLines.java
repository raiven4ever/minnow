package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

/** One complete, exact UCI iteration. A partially updated rank cannot replace an older set. */
public record PrincipalLines(int depth, List<Stockfish.Search> lines) {
    private static final Pattern ROW = Pattern.compile("^info depth (\\d+) .*?multipv (\\d+) score (cp|mate) (-?\\d+) .*?pv (.+)$");

    public PrincipalLines {
        lines = List.copyOf(lines);
        if (lines.isEmpty()) throw new IllegalArgumentException("No analysis");
    }

    public Stockfish.Search best() { return lines.get(0); }

    static PrincipalLines read(BufferedReader reader, int count, Stockfish.Control token) throws IOException {
        Iteration iteration = new Iteration(count);
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            if (line.startsWith("bestmove ")) {
                token.finish();
                token.check();
                return iteration.result();
            }
            iteration.accept(line);
        }
        throw new IOException("Engine stopped during analysis.");
    }

    private static final class Iteration {
        private static final int FIRST = 1;
        private final int count;
        private final List<Stockfish.Search> batch = new ArrayList<>();
        private int depth = -1;
        private PrincipalLines complete;

        Iteration(int count) { this.count = count; }

        PrincipalLines result() throws IOException {
            if (complete == null) throw new IOException("No complete engine lines. Increase the search limit.");
            return complete;
        }

        void accept(String line) {
            var row = ROW.matcher(line);
            if (!row.matches()) return;
            int current = Integer.parseInt(row.group(1)), rank = Integer.parseInt(row.group(2));
            if (rank == FIRST) {
                batch.clear();
                depth = current;
            }
            if (current != depth || rank != batch.size() + 1 || line.contains("bound")) return;
            String pv = row.group(5).trim();
            String first = pv.split(" ", 2)[0];
            if (batch.stream().anyMatch(s -> s.move().equals(first))) return;
            batch.add(new Stockfish.Search(first, new Evaluation.Score(row.group(3).equals("mate"),
                    Integer.parseInt(row.group(4))), pv));
            if (batch.size() == count) complete = new PrincipalLines(depth, batch);
        }
    }

    public List<Chess.Move> moves(Chess root, int index) {
        List<Chess.Move> result = new ArrayList<>();
        Chess board = root;
        for (String token : lines.get(index).pv().trim().split("\\s+")) {
            Chess.Move move = board.resolve(token);
            result.add(move);
            board = board.play(move);
        }
        return List.copyOf(result);
    }
}
