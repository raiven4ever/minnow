package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.*;

public final class Stockfish implements AutoCloseable {
    public enum Mode { IMPORT, SURVIVAL }
    public static final int SURVIVAL_DEPTH = 16;
    private static final Pattern INFO = Pattern.compile(" score (cp|mate) (-?\\d+) .* pv (\\S+)(.*)");
    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "UCI watchdog");
        t.setDaemon(true);
        return t;
    });
    private final Process process;
    private final BufferedReader output;
    private final PrintWriter input;

    public Stockfish(String executable) throws IOException {
        this(new ProcessBuilder(executable).redirectErrorStream(true).start());
    }

    Stockfish(Process process) throws IOException {
        this.process = process;
        input = new PrintWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8), true);
        output = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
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

    public static String position(Chess c) {
        ArrayDeque<String> moves = new ArrayDeque<>();
        while (c.getPrevious() != null) {
            moves.addFirst(c.getLastMove().uci());
            c = c.getPrevious();
        }
        StringBuilder command = new StringBuilder("position fen ").append(c.fen());
        if (!moves.isEmpty()) command.append(" moves");
        for (String move : moves) command.append(' ').append(move);
        return command.toString();
    }

    public record Search(String move, Evaluation.Score score, String pv) {
        private static final int SHOWN_PLIES = 3;
        private static final double CENTIPAWNS = 100;

        public Search(String move, Evaluation.Score score) { this(move, score, move); }

        /** UCI scores are relative to the mover. Display them from White's side. */
        public String summary(Chess root) {
            int value = root.isWhiteToMove() ? score.value() : -score.value();
            String evaluation = score.mate() ? "Mate in " + Math.abs(value)
                    : String.format(Locale.ROOT, "%+.2f", value / CENTIPAWNS);
            StringBuilder text = new StringBuilder(evaluation).append(" ·");
            Chess c = root;
            String[] tokens = pv.trim().split("\\s+", SHOWN_PLIES + 1);
            for (int i = 0; i < Math.min(SHOWN_PLIES, tokens.length); i++) {
                Chess.Move next = c.resolve(tokens[i]);
                if (c.isWhiteToMove()) text.append(' ').append(c.getFullmoveNumber()).append('.');
                else if (i == 0) text.append(' ').append(c.getFullmoveNumber()).append("...");
                text.append(' ').append(c.san(next));
                c = c.play(next);
            }
            return text.toString();
        }
    }

    // One token per search. Only the worker reads UCI. A stop is scoped to the
    // interval from go to bestmove, even when a timer races the next search.
    public static final class Control {
        private static final long REQUIRED_MS = 15000;
        public final int depth;
        private final long speculativeMs;
        private final long requiredMs;
        private final Guard guard = new Guard();
        private Optional<Stockfish> engine = Optional.empty();
        private ScheduledFuture<?> timer;
        private boolean required, cancelled, expired;

        public Control(int depth) {
            this(depth, 0);
            require();
        }

        Control(int depth, long speculativeMs) {
            this(depth, speculativeMs, REQUIRED_MS);
        }

        Control(int depth, long speculativeMs, long requiredMs) {
            this.depth = depth;
            this.speculativeMs = speculativeMs;
            this.requiredMs = requiredMs;
        }

        void require() {
            guard.run(() -> {
                if (required || cancelled || expired) return;
                required = true;
                if (engine.isPresent()) arm();
            });
        }

        public void cancel() {
            guard.run(() -> {
                if (cancelled || expired) return;
                cancelled = true;
                if (engine.isPresent()) WATCHDOG.execute(() -> guard.run(this::stop));
            });
        }

        private void stop() {
            if (!engine.isPresent()) return;
            timer.cancel(false);
            engine.get().input.println("stop");
            // A wedged engine must not block a submitted move during the drain.
            timer = WATCHDOG.schedule(() -> guard.run(() -> engine.ifPresent(e -> e.process.destroy())),
                    1, TimeUnit.SECONDS);
        }

        private void arm() {
            if (timer != null) timer.cancel(false);
            boolean promoted = required;
            timer = WATCHDOG.schedule(() -> guard.run(() -> expire(promoted)),
                    required ? requiredMs : speculativeMs, TimeUnit.MILLISECONDS);
        }

        private void expire(boolean promoted) {
            if (!engine.isPresent() || cancelled || required != promoted) return;
            if (required) expired = true;
            else cancelled = true;
            stop();
        }

        void begin(Stockfish owner, String command) {
            guard.run(() -> {
                if (cancelled) throw new CancellationException();
                engine = Optional.of(owner);
                owner.input.println(command);
                arm();
            });
        }

        void finish() {
            guard.run(() -> {
                engine = Optional.empty();
                if (timer != null) timer.cancel(false);
            });
        }

        void check() throws IOException {
            boolean timedOut = guard.get(() -> {
                if (cancelled) throw new CancellationException();
                return expired;
            });
            if (timedOut) throw new IOException("Stockfish timed out at depth " + depth);
        }
    }

    public Search search(String root, Chess.Move only, Control control) throws IOException {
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
            return SearchOutput.result(output, only, control);
        } finally {
            if (control != null) control.finish();
            timer.cancel(false);
        }
    }

    // A node cutoff can leave bestmove pointing at an unfinished iteration.
    // Keep the last exact score paired with its own principal variation.
    static Search result(BufferedReader lines, Chess.Move only, Mode mode) throws IOException {
        return SearchOutput.result(lines, only, mode == Mode.IMPORT ? null : new Control(SURVIVAL_DEPTH, 0));
    }

    private static final class SearchOutput {
        private static Search result(BufferedReader lines, Chess.Move only, Control control) throws IOException {
            Search last = null;
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                if (line.startsWith("bestmove ")) return validate(line, last, only, control);
                Matcher m = INFO.matcher(line);
                if (m.find() && !line.contains("bound")
                        && (control == null || line.startsWith("info depth " + control.depth + " ")))
                    last = score(m);
            }
            throw new IOException("Stockfish stopped or timed out");
        }

        private static Search score(Matcher info) {
            return new Search(info.group(3), new Evaluation.Score(info.group(1).equals("mate"),
                    Integer.parseInt(info.group(2))), info.group(3) + info.group(4));
        }

        private static Search validate(String line, Search last, Chess.Move only, Control control) throws IOException {
            if (control != null) {
                control.finish();
                control.check();
            }
            String[] fields = line.split("\\s+");
            if (last == null || fields.length < 2 || !fields[1].matches("[a-h][1-8][a-h][1-8][qrbn]?")
                    || !matchesSearch(last.move, fields[1], only, control))
                throw new IOException("Missing Stockfish evaluation");
            return last;
        }

        private static boolean matchesSearch(String pv, String bestMove, Chess.Move only, Control control) {
            if (only != null) return pv.equals(only.uci()) && bestMove.equals(only.uci());
            return control == null || pv.equals(bestMove);
        }
    }

    public Evaluation evaluate(Chess c, Chess.Move move, Mode mode) throws IOException {
        String root = position(c);
        Search best = search(root, null, required(mode));
        Chess.Move recommended = c.resolve(best.move);
        Search played = recommended.equals(move) ? best : search(root, move, required(mode));
        return Evaluation.judge(recommended, best.score, move, played.score);
    }

    private static Control required(Mode mode) {
        if (mode == Mode.IMPORT) return null;
        return new Control(SURVIVAL_DEPTH);
    }

    @Override public void close() {
        process.destroy();
        input.close();
        try {
            output.close();
        } catch (IOException failure) {
            Logger.getLogger(Stockfish.class.getName()).log(Level.WARNING, "Closing UCI output", failure);
        }
    }
}
