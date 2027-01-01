package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.*;
import io.github.raiven4ever.minnow.training.*;
import java.nio.file.Path;
import io.github.raiven4ever.minnow.sdk.FeatureBundle;
import io.github.raiven4ever.minnow.session.*;
import java.awt.EventQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class EngineSmoke {
    private EngineSmoke() {}

    private static void verifyHome(Windows host) throws Exception {
        var active = new AtomicReference<Workspace>();
        var controller = new TrainingController(host, state -> active.get().update(state));
        var home = new CompletableFuture<Void>();
        var bundle = FeatureBundle.load(DesktopFeatures.packaged());
        try (var launcher = new Lute.Launcher();
             var runtime = new Workspace(new Bindings(controller, true), launcher, frame -> {
                 if (frame.data().toString().contains("Play Standard")) home.complete(null);
             }, message -> home.completeExceptionally(new IllegalStateException(message)))) {
            active.set(runtime);
            EventQueue.invokeAndWait(() -> {
                runtime.update(new TrainingController.Home("", 3, controller.practice.recall.getDeck(), null, null));
                runtime.load(bundle);
            });
            home.get(30, TimeUnit.SECONDS);
            System.out.println("Packaged Lute rendered Home offscreen.");
        } finally {
            controller.close();
        }
    }

    public static void main(String[] args) {
        // The desktop controller owns a process-wide training worker. End this
        // standalone test JVM after the checks, just as the desktop host exits.
        int status = 1;
        try {
            verify(args);
            status = 0;
        } catch (Exception | AssertionError failure) {
            failure.printStackTrace();
        }
        System.exit(status);
    }

    private static void verify(String[] args) throws Exception {
        Path engines = Path.of(args[0]).toAbsolutePath();
        var host = new Windows(java.nio.file.Files.createTempDirectory("settings"), engines);
        try {
            verifyHome(host);
            SettingsCheck.run(host);
            SettingsCheck.engines(host);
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
            var profile = io.github.raiven4ever.minnow.training.Bot.configured("test", "Patricia",
                    io.github.raiven4ever.minnow.training.Bot.Engine.PATRICIA, 21,
                    io.github.raiven4ever.minnow.engine.SearchLimit.Kind.DEPTH, 6, 1, 32);
            if (!start.legal().contains(patricia.play(start, profile))) throw new AssertionError("No Recall solution");
            System.out.println("Stockfish graded g4 as a blunder. Maia replied " + reply.uci() + ". Patricia evaluated a live position.");
        }
    }
}
