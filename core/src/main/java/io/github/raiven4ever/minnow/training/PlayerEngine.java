package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Stockfish;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/** Dedicated UCI process per match or preparation job. Never changes Survival search options. */
public final class PlayerEngine implements AutoCloseable {
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread timer = new Thread(task, "Player engine timeout");
        timer.setDaemon(true);
        return timer;
    });
    private static final int INITIAL_DEPTH = 6, MAX_DEPTH = 10;
    private static final Pattern SCORE = Pattern.compile(" depth (\\d+) .*?score (cp|mate) (-?\\d+) .*?pv (\\S+)");
    private final Process process;
    private final BufferedReader lines;
    private final PrintWriter commands;

    public PlayerEngine(String path) throws IOException {
        process = new ProcessBuilder(path).redirectErrorStream(true).start();
        lines = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        commands = new PrintWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8), true);
        commands.println("uci");
        commands.println("ucinewgame");
    }

    public Chess.Move play(Chess board, Bot bot) throws IOException {
        commands.println("setoption name UCI_Chess960 value " + board.isRandom());
        commands.println("setoption name Skill Level value " + bot.level());
        return board.resolve(run(Stockfish.position(board), "nodes " + (int) bot.budget(), line -> {}));
    }

    public RecallAnswers prepare(Chess board) throws IOException {
        commands.println("setoption name MultiPV value " + board.legal().size());
        // MultiPV can return a later line above bestmove. Never combine depths or override Patricia.
        for (int depth = INITIAL_DEPTH; depth <= MAX_DEPTH; depth++) {
            Optional<RecallAnswers> result = search(board, depth);
            if (result.isPresent()) return result.get();
        }
        throw new IOException("Patricia returned incomplete or conflicting scores. Retry preparation.");
    }

    private Optional<RecallAnswers> search(Chess board, int depth) throws IOException {
        Map<Chess.Move, RecallAnswers.Search> scores = new ConcurrentHashMap<>();
        String best = run("position fen " + board.fen(), "depth " + depth, line -> {
            Matcher m = SCORE.matcher(line);
            if (!line.contains("bound") && m.find() && Integer.parseInt(m.group(1)) == depth) {
                Evaluation.Score score = new Evaluation.Score("mate".equals(m.group(2)), Integer.parseInt(m.group(3)));
                scores.put(board.resolve(m.group(4)), new RecallAnswers.Search(depth, score));
            }
        });
        return RecallAnswers.freeze(board, board.resolve(best), scores);
    }

    private String run(String root, String limit, java.util.function.Consumer<String> observe) throws IOException {
        ScheduledFuture<?> timer = TIMER.schedule(process::destroy, 45, TimeUnit.SECONDS);
        try {
            commands.println("isready");
            while (!"readyok".equals(read())) { /* drain options */ }
            commands.println(root);
            commands.println("go " + limit);
            for (;;) {
                String line = read();
                if (line.startsWith("bestmove ")) return line.split("\\s+")[1];
                observe.accept(line);
            }
        } finally {
            timer.cancel(false);
        }
    }

    private String read() throws IOException {
        String line = lines.readLine();
        if (line == null) throw new IOException("Engine stopped or timed out.");
        return line;
    }

    @Override public void close() throws IOException {
        process.destroy();
        commands.close();
        lines.close();
    }
}
