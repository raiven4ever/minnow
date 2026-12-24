package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.junit.Test;

import static org.junit.Assert.*;

public class StockfishTest {
    private static final SearchLimit DEFAULT = new SearchLimit(SearchLimit.Kind.DEPTH, 16);
    private static final String D4 = "d2d4";

    // The engine withholds bestmove until stopped. Sending another command
    // before the drain is a protocol violation, even if its PV looks valid.
    private static final class Script extends Process {
        final List<String> commands = new ArrayList<>();
        final PipedInputStream output = new PipedInputStream();
        final PipedOutputStream replies = new PipedOutputStream(output);
        final Queue<Runnable> onGo = new ArrayDeque<>();
        boolean waiting;
        String result = "info depth 16 score cp 40 nodes 123 pv d2d4 d7d5\nbestmove d2d4";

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
                    reply(result);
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
        Stockfish.Control control = new Stockfish.Control(DEFAULT);
        script.onGo.add(control::cancel);
        try (Stockfish engine = new Stockfish(script)) {
            assertThrows(CancellationException.class, () -> engine.search(root, board.resolve("e4"), control));
            assertEquals(0, script.output.available());
            Stockfish.Search next = engine.search(root, board.resolve("d4"), new Stockfish.Control(DEFAULT));
            assertEquals(D4, next.move());
            assertEquals(40, next.score().value());
            assertEquals(1, Collections.frequency(script.commands, "stop"));
            assertEquals(2, Collections.frequency(script.commands, "ucinewgame"));
            assertTrue(script.commands.contains("go depth 16 searchmoves d2d4"));
        }
    }

    @Test(timeout=5000) public void studyTimeoutRejectsPartialScoreAndAllowsRestart() throws Exception {
        Script script = new Script();
        script.onGo.add(() -> {});
        String root = Stockfish.position(new Chess());
        try (Stockfish engine = new Stockfish(script)) {
            Stockfish.Control required = new Stockfish.Control(DEFAULT, 20);
            IOException timeout = assertThrows(IOException.class, () -> engine.search(root, null, required));
            assertTrue(timeout.getMessage().contains("timed out"));
            assertTrue(script.commands.contains("stop"));
            assertEquals(0, script.output.available());
        }
        try (Stockfish restarted = new Stockfish(new Script())) {
            assertEquals(D4, restarted.search(root, null, new Stockfish.Control(DEFAULT)).move());
        }
    }

    @Test public void cancelledTurnDoesNotStartSearch() throws Exception {
        Script script = new Script();
        Stockfish.Control control = new Stockfish.Control(DEFAULT);
        control.cancel();
        try (Stockfish engine = new Stockfish(script)) {
            assertThrows(CancellationException.class, () -> engine.search(Stockfish.position(new Chess()), null, control));
            assertFalse(script.commands.contains("go depth 16"));
        }
    }

    private static Stockfish.Control survival(SearchLimit limit) {
        return new Stockfish.Control(limit);
    }

    @Test public void survivalLimitsAndRestrictedMoves() throws Exception {
        Script script = new Script();
        Chess board = new Chess();
        String root = Stockfish.position(board);
        try (Stockfish engine = new Stockfish(script)) {
            script.result = "info depth 8 score cp 20 nodes 99 pv d2d4\nbestmove d2d4";
            for (SearchLimit limit : Arrays.asList(new SearchLimit(SearchLimit.Kind.DEPTH, 8),
                    new SearchLimit(SearchLimit.Kind.TIME, 500), new SearchLimit(SearchLimit.Kind.NODES, 12345))) {
                assertEquals(20, engine.search(root, board.resolve("d4"), survival(limit)).score().value());
            }
            assertTrue(script.commands.contains("go depth 8 searchmoves d2d4"));
            assertTrue(script.commands.contains("go movetime 500 searchmoves d2d4"));
            assertTrue(script.commands.contains("go nodes 12345 searchmoves d2d4"));
        }
    }

    @Test public void cutoffKeepsExactScoreAndRejectsWrongCandidate() throws Exception {
        Script script = new Script();
        Chess board = new Chess();
        String root = Stockfish.position(board);
        script.result = "info depth 7 score cp 12 nodes 99 pv d2d4\n"
                + "info depth 8 score cp 60 lowerbound nodes 121 pv e2e4\nbestmove e2e4";
        try (Stockfish engine = new Stockfish(script)) {
            for (SearchLimit limit : Arrays.asList(new SearchLimit(SearchLimit.Kind.TIME, 200),
                    new SearchLimit(SearchLimit.Kind.NODES, 200))) {
                Stockfish.Search result = engine.search(root, null, survival(limit));
                assertEquals(D4, result.move());
                assertEquals(12, result.score().value());
                assertThrows(IOException.class, () -> engine.search(root, board.resolve("e4"),
                        survival(limit)));
            }
            assertThrows(IOException.class, () -> engine.search(root, null, survival(new SearchLimit(SearchLimit.Kind.DEPTH, 8))));
        }
    }

    @Test public void numericSettingsRejectInvalidLimits() {
        for (SearchLimit.Kind kind : SearchLimit.Kind.values()) {
            assertTrue(kind.valid("1"));
            assertTrue(kind.valid(Integer.toString(kind.maximum)));
            for (String bad : Arrays.asList("", "0", "-1", "0.5", "4294967297", Integer.toString(kind.maximum + 1)))
                assertFalse(kind.valid(bad));
        }
        assertThrows(IllegalArgumentException.class, () -> new SearchLimit(SearchLimit.Kind.TIME, 0));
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
