package io.github.raiven4ever.minnow;

import java.io.*;
import java.util.ArrayDeque;
import java.util.concurrent.*;
import java.util.regex.*;

final class Stockfish implements AutoCloseable {
    enum Mode { IMPORT, SURVIVAL }
    private static final int DEPTH = 18;
    private static final Pattern INFO = Pattern.compile(" score (cp|mate) (-?\\d+) .* pv (\\S+)");
    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "UCI watchdog");
        t.setDaemon(true);
        return t;
    });
    private final Process process;
    private final BufferedReader output;
    private final PrintWriter input;

    Stockfish(String executable) throws IOException {
        process = new ProcessBuilder(executable).redirectErrorStream(true).start();
        input = new PrintWriter(process.getOutputStream(), true);
        output = new BufferedReader(new InputStreamReader(process.getInputStream()));
        ScheduledFuture<?> timer = timeout();
        try {
            input.println("uci");
            until("uciok");
            input.println("setoption name UCI_LimitStrength value false");
            input.println("setoption name Skill Level value 20");
            input.println("isready");
            until("readyok");
        } catch (IOException e) {
            close();
            throw e;
        } finally {
            timer.cancel(false);
        }
    }

    private ScheduledFuture<?> timeout() {
        return WATCHDOG.schedule(process::destroy, 45, TimeUnit.SECONDS);
    }

    private String read() throws IOException {
        String line = output.readLine();
        if (line == null) throw new IOException("Stockfish stopped or timed out");
        return line;
    }

    private void until(String marker) throws IOException {
        while (!read().equals(marker)) { /* drain UCI options */ }
    }

    static String position(Chess c) {
        ArrayDeque<String> moves = new ArrayDeque<>();
        while (c.previous != null) {
            moves.addFirst(c.last.uci());
            c = c.previous;
        }
        StringBuilder command = new StringBuilder("position fen ").append(c.fen());
        if (!moves.isEmpty()) command.append(" moves");
        for (String move : moves) command.append(' ').append(move);
        return command.toString();
    }

    record Search(String move, Evaluation.Score score) {}

    private Search search(String root, Chess.Move only, Mode mode) throws IOException {
        ScheduledFuture<?> timer = timeout();
        try {
            input.println("ucinewgame");
            input.println("isready");
            until("readyok");
            input.println(root);
            String command = mode == Mode.SURVIVAL ? "go depth " + DEPTH : "go nodes 40000";
            input.println(command + (only == null ? "" : " searchmoves " + only.uci()));
            return result(output, only, mode);
        } finally {
            timer.cancel(false);
        }
    }

    // A node cutoff can leave bestmove pointing at an unfinished iteration.
    // Keep the last exact score paired with its own principal variation.
    static Search result(BufferedReader lines, Chess.Move only, Mode mode) throws IOException {
        Search last = null;
        String line;
        while ((line = lines.readLine()) != null) {
            if (line.startsWith("bestmove ")) {
                String[] fields = line.split("\\s+");
                if (last == null || fields.length < 2 || !fields[1].matches("[a-h][1-8][a-h][1-8][qrbn]?")
                        || (mode == Mode.SURVIVAL && !last.move.equals(fields[1]))
                        || (only != null && (!last.move.equals(only.uci()) || !fields[1].equals(only.uci()))))
                    throw new IOException("Missing Stockfish evaluation");
                return last;
            }
            Matcher m = INFO.matcher(line);
            if (m.find() && !line.contains("bound")
                    && (mode == Mode.IMPORT || line.startsWith("info depth " + DEPTH + " ")))
                last = new Search(m.group(3), new Evaluation.Score(m.group(1).equals("mate"),
                        Integer.parseInt(m.group(2))));
        }
        throw new IOException("Stockfish stopped or timed out");
    }

    Evaluation evaluate(Chess c, Chess.Move move, Mode mode) throws IOException {
        String root = position(c);
        Search best = search(root, null, mode);
        Chess.Move recommended = c.resolve(best.move);
        Search played = recommended.equals(move) ? best : search(root, move, mode);
        return Evaluation.judge(recommended, best.score, move, played.score);
    }

    @Override public void close() {
        process.destroy();
        input.close();
        try { output.close(); } catch (IOException ignored) {}
    }
}
