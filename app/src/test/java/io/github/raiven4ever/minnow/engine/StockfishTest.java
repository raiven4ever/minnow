package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.junit.Test;

import static org.junit.Assert.*;

public class StockfishTest {
    // The engine withholds bestmove until stopped. Sending another command
    // before the drain is a protocol violation, even if its PV looks valid.
    private static final class Script extends Process {
        final List<String> commands = new ArrayList<>();
        final PipedInputStream output = new PipedInputStream();
        final PipedOutputStream replies = new PipedOutputStream(output);
        final Queue<Runnable> onGo = new ArrayDeque<>();
        boolean waiting;

        Script() throws IOException {}

        void reply(String message) throws IOException {
            replies.write((message + "\n").getBytes(StandardCharsets.UTF_8));
            replies.flush();
        }

        void command(String line) throws IOException {
            if (line.isEmpty()) return;
            commands.add(line);
            if (waiting) {
                assertEquals("stop", line);
                waiting = false;
                reply("info depth 8 score cp 10 nodes 25 pv e2e4\nbestmove e2e4");
            } else if (line.equals("uci")) reply("uciok");
            else if (line.equals("isready")) reply("readyok");
            else if (line.startsWith("go ")) {
                if (!onGo.isEmpty()) {
                    waiting = true;
                    onGo.remove().run();
                } else {
                    reply("info depth 16 score cp 40 nodes 123 pv d2d4 d7d5\nbestmove d2d4");
                }
            }
        }

        @Override public OutputStream getOutputStream() {
            return new ByteArrayOutputStream() {
                @Override public void flush() throws IOException {
                    String line = toString("UTF-8").trim();
                    reset();
                    command(line);
                }
            };
        }

        @Override public InputStream getInputStream() { return output; }
        @Override public InputStream getErrorStream() { return new ByteArrayInputStream(new byte[0]); }
        @Override public int waitFor() { return 0; }
        @Override public int exitValue() { return 0; }
        @Override public void destroy() {
            try { replies.close(); } catch (IOException ignored) {}
        }
    }

    @Test(timeout=5000) public void stopDrainsBestmoveBeforeNextSearch() throws Exception {
        Script script = new Script();
        Chess board = new Chess();
        String root = Stockfish.position(board);
        Stockfish.Control control = new Stockfish.Control(16, 2000);
        script.onGo.add(control::cancel);
        try (Stockfish engine = new Stockfish(script)) {
            assertThrows(CancellationException.class, () -> engine.search(root, board.resolve("e4"), control));
            assertEquals(0, script.output.available());
            Stockfish.Search next = engine.search(root, board.resolve("d4"), new Stockfish.Control(16, 2000));
            assertEquals("d2d4", next.move());
            assertEquals(40, next.score().value());
            assertEquals(1, Collections.frequency(script.commands, "stop"));
            assertEquals(2, Collections.frequency(script.commands, "ucinewgame"));
            assertTrue(script.commands.contains("go depth 16 searchmoves d2d4"));
        }
    }

    @Test(timeout=5000) public void timeoutRejectsPartialScoreAndAllowsRestart() throws Exception {
        Script script = new Script();
        script.onGo.add(() -> {});
        String root = Stockfish.position(new Chess());
        try (Stockfish engine = new Stockfish(script)) {
            Stockfish.Control required = new Stockfish.Control(16, 5, 20);
            required.require();
            IOException timeout = assertThrows(IOException.class, () -> engine.search(root, null, required));
            assertTrue(timeout.getMessage().contains("timed out"));
            assertTrue(script.commands.contains("stop"));
            assertEquals(0, script.output.available());
        }
        try (Stockfish restarted = new Stockfish(new Script())) {
            assertEquals("d2d4", restarted.search(root, null, new Stockfish.Control(16, 2000)).move());
        }
    }

    @Test(timeout=5000) public void speculativeBudgetEndsNormallyAndReusesEngine() throws Exception {
        Script script = new Script();
        script.onGo.add(() -> {});
        String root = Stockfish.position(new Chess());
        try (Stockfish engine = new Stockfish(script)) {
            assertThrows(CancellationException.class,
                    () -> engine.search(root, null, new Stockfish.Control(16, 10)));
            assertEquals("d2d4", engine.search(root, null, new Stockfish.Control(16, 2000)).move());
        }
    }

    @Test public void importKeepsIndependentNodeLimitedSearch() throws Exception {
        Script script = new Script();
        try (Stockfish engine = new Stockfish(script)) {
            Chess board = new Chess();
            engine.evaluate(board, board.resolve("d4"), Stockfish.Mode.IMPORT);
            assertEquals("go nodes 40000", script.commands.get(script.commands.size() - 1));
        }
    }
}
