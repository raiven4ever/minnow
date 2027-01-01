package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.engine.Stockfish;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** Dedicated UCI process per match or live evaluation. Never changes Survival search options. */
public final class PlayerEngine implements AutoCloseable {
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread timer = new Thread(task, "Player engine timeout");
        timer.setDaemon(true);
        return timer;
    });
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
        configure(board, bot);
        return board.resolve(run(Stockfish.position(board), bot.limit().command()));
    }

    public Chess.Move play(Chess board, Bot bot, java.util.function.BooleanSupplier available) throws IOException {
        ScheduledFuture<?> watch = TIMER.scheduleWithFixedDelay(() -> {
            if (!available.getAsBoolean()) cancel();
        }, 100, 100, TimeUnit.MILLISECONDS);
        try {
            return play(board, bot);
        } catch (IOException stopped) {
            if (!available.getAsBoolean()) throw new CancellationException();
            throw stopped;
        } finally {
            watch.cancel(false);
        }
    }

    private void configure(Chess board, Bot bot) {
        var limit = bot.limit();
        commands.println("setoption name UCI_Chess960 value " + board.isRandom());
        commands.println("setoption name Threads value " + limit.threads());
        commands.println("setoption name Hash value " + limit.hash());
        String skill = bot.engine() == Bot.Engine.PATRICIA ? "Skill_Level" : "Skill Level";
        commands.println("setoption name " + skill + " value " + bot.level());
    }

    private String run(String root, String limit) throws IOException {
        ScheduledFuture<?> timer = TIMER.schedule(process::destroy, limit.startsWith("movetime ") ? 75 : 45, TimeUnit.SECONDS);
        try {
            commands.println("isready");
            while (!"readyok".equals(read())) { /* drain options */ }
            commands.println(root);
            commands.println("go " + limit);
            for (;;) {
                String line = read();
                if (line.startsWith("bestmove ")) return line.split("\\s+")[1];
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

    public void cancel() { process.destroy(); }

    @Override public void close() throws IOException {
        process.destroy();
        commands.close();
        lines.close();
    }
}
