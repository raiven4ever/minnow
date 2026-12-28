package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.*;
import io.github.raiven4ever.minnow.training.*;
import java.nio.file.Path;

public final class EngineSmoke {
    private EngineSmoke() {}

    public static void main(String[] args) throws Exception {
        Path engines = Path.of(args[0]).toAbsolutePath();
        var host = new Windows(java.nio.file.Files.createTempDirectory("settings"), engines);
        try {
            io.github.raiven4ever.minnow.session.SettingsCheck.run(host);
            io.github.raiven4ever.minnow.session.SettingsCheck.engines(host);
        } finally {
            host.shutdown();
        }
        Pgn game = new Pgn("[White \"You\"]\n[Black \"Bot\"]\n\n1. f3 e5 2. g4 Qh4# 0-1");
        Chess start = game.getPositions().get(2);
        try (Stockfish fish = new Stockfish(engines.resolve("stockfish.exe").toString());
             Maia maia = new Maia(engines.resolve("maia3_5m.onnx").toString());
             PlayerEngine patricia = new PlayerEngine(engines.resolve("patricia.exe").toString())) {
            Evaluation error = fish.evaluate(start, start.resolve("g4"), Stockfish.Mode.SURVIVAL);
            if (error.grade() != Evaluation.Grade.Blunder) throw new AssertionError("Expected blunder on g4");
            Evaluation best = fish.evaluate(start, error.best(), Stockfish.Mode.SURVIVAL);
            Survival attempt = Survival.begin(1, start, 100, 7).submit(error.best(), best);
            Chess.Move reply = maia.reply(attempt.board());
            if (!attempt.board().legal().contains(reply)) throw new AssertionError("Illegal Maia reply");
            if (patricia.prepare(start).snapshot().isEmpty()) throw new AssertionError("No Recall solution");
            System.out.println("Stockfish graded g4 as a blunder. Maia replied " + reply.uci() + ". Patricia prepared Recall.");
        }
    }
}
