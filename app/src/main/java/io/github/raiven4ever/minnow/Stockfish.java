package io.github.raiven4ever.minnow;

import java.io.*;
import java.util.ArrayDeque;
import java.util.concurrent.*;
import java.util.regex.*;

final class Stockfish implements AutoCloseable {
    enum Mode { IMPORT, SURVIVAL }
    static final int SURVIVAL_DEPTH = 16;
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
        this(new ProcessBuilder(executable).redirectErrorStream(true).start());
    }

    Stockfish(Process process) throws IOException {
        this.process = process;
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

    // One token per search. Only the worker reads UCI. A stop is scoped to the
    // interval from go to bestmove, even when a timer races the next search.
    static final class Control {
        private static final long REQUIRED_MS = 15000;
        final int depth;
        private final long speculativeMs;
        private final long requiredMs;
        private Stockfish engine;
        private ScheduledFuture<?> timer;
        private boolean required, cancelled, expired;

        Control(int depth, long speculativeMs) {
            this(depth, speculativeMs, REQUIRED_MS);
        }

        Control(int depth, long speculativeMs, long requiredMs) {
            this.depth = depth;
            this.speculativeMs = speculativeMs;
            this.requiredMs = requiredMs;
        }

        synchronized void require() {
            if (required || cancelled || expired) return;
            required = true;
            if (engine != null) arm();
        }

        synchronized void cancel() {
            if (cancelled || expired) return;
            cancelled = true;
            if (engine != null) WATCHDOG.execute(this::stop);
        }

        private synchronized void stop() {
            if (engine == null) return;
            timer.cancel(false);
            engine.input.println("stop");
            // A wedged engine must not block a submitted move during the drain.
            timer = WATCHDOG.schedule(() -> {
                synchronized (this) {
                    if (engine != null) engine.process.destroy();
                }
            }, 1, TimeUnit.SECONDS);
        }

        private void arm() {
            if (timer != null) timer.cancel(false);
            boolean promoted = required;
            timer = WATCHDOG.schedule(() -> {
                synchronized (this) {
                    if (engine == null || cancelled || required != promoted) return;
                    if (required) expired = true;
                    else cancelled = true;
                    stop();
                }
            }, required ? requiredMs : speculativeMs, TimeUnit.MILLISECONDS);
        }

        synchronized void begin(Stockfish owner, String command) {
            if (cancelled) throw new CancellationException();
            engine = owner;
            engine.input.println(command);
            arm();
        }

        synchronized void finish() {
            engine = null;
            if (timer != null) timer.cancel(false);
        }

        synchronized void check() throws IOException {
            if (cancelled) throw new CancellationException();
            if (expired) throw new IOException("Stockfish timed out at depth " + depth);
        }
    }

    Search search(String root, Chess.Move only, Control control) throws IOException {
        ScheduledFuture<?> timer = timeout();
        try {
            if (control != null) control.check();
            input.println("ucinewgame");
            input.println("isready");
            until("readyok");
            input.println(root);
            String command = control == null ? "go nodes 40000" : "go depth " + control.depth;
            if (only != null) command += " searchmoves " + only.uci();
            if (control != null) control.begin(this, command);
            else input.println(command);
            return result(output, only, control);
        } finally {
            if (control != null) control.finish();
            timer.cancel(false);
        }
    }

    // A node cutoff can leave bestmove pointing at an unfinished iteration.
    // Keep the last exact score paired with its own principal variation.
    static Search result(BufferedReader lines, Chess.Move only, Mode mode) throws IOException {
        return result(lines, only, mode == Mode.IMPORT ? null : new Control(SURVIVAL_DEPTH, 0));
    }

    private static Search result(BufferedReader lines, Chess.Move only, Control control) throws IOException {
        Search last = null;
        String line;
        while ((line = lines.readLine()) != null) {
            if (line.startsWith("bestmove ")) {
                if (control != null) {
                    control.finish();
                    control.check();
                }
                String[] fields = line.split("\\s+");
                if (last == null || fields.length < 2 || !fields[1].matches("[a-h][1-8][a-h][1-8][qrbn]?")
                        || (control != null && !last.move.equals(fields[1]))
                        || (only != null && (!last.move.equals(only.uci()) || !fields[1].equals(only.uci()))))
                    throw new IOException("Missing Stockfish evaluation");
                return last;
            }
            Matcher m = INFO.matcher(line);
            if (m.find() && !line.contains("bound")
                    && (control == null || line.startsWith("info depth " + control.depth + " ")))
                last = new Search(m.group(3), new Evaluation.Score(m.group(1).equals("mate"),
                        Integer.parseInt(m.group(2))));
        }
        throw new IOException("Stockfish stopped or timed out");
    }

    Evaluation evaluate(Chess c, Chess.Move move, Mode mode) throws IOException {
        String root = position(c);
        Search best = search(root, null, required(mode));
        Chess.Move recommended = c.resolve(best.move);
        Search played = recommended.equals(move) ? best : search(root, move, required(mode));
        return Evaluation.judge(recommended, best.score, move, played.score);
    }

    private static Control required(Mode mode) {
        if (mode == Mode.IMPORT) return null;
        Control control = new Control(SURVIVAL_DEPTH, 0);
        control.require();
        return control;
    }

    @Override public void close() {
        process.destroy();
        input.close();
        try { output.close(); } catch (IOException ignored) {}
    }
}
