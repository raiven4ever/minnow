package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.android.Mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Analysis;
import io.github.raiven4ever.minnow.engine.Evaluation;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

// Opt-in Android benchmark. Exercises the real engines without touching training data.
public final class AnalysisBenchmark extends Instrumentation {
    private static final String[] POSITIONS = {
            "r3k2r/1pbpp2p/3q1bp1/p7/2P2P2/1KNPQ3/1P2N1PP/3R1B1R w kq a6 0 20",
            "e4 e5 Nf3 Nc6 Bc4 Bc5",
            "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be3",
            "d4 Nf6 c4 e6 Nc3 Bb4 e3 O-O Bd3 d5 Nf3 c5 O-O Nc6 a3 Bxc3 bxc3 dxc4 Bxc4 Qc7",
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "e4 e6 d4 d5 e5 c5 c3 Nc6 Nf3 Qb6 a3 c4 Nbd2 Na5 Be2 Bd7 O-O",
            "8/5pk1/6pp/3R4/8/5P2/5KPP/4r3 w - - 0 39",
            "8/2p5/1p2k3/p3p1p1/P3P1P1/2P1K3/1P6/8 b - - 0 45",
            "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O h3 Nb8 d4 Nbd7",
            "d4 d5 c4 c6 Nf3 Nf6 Nc3 dxc4 a4 Bf5 e3 e6 Bxc4 Bb4 O-O O-O Qe2"
    };
    // First seeded Maia sample at 1600 from each desktop benchmark position.
    private static final String[] MOVES = {
            "b3c2", "e1g1", "e7e6", "f1e1", "e2a6", "f7f5", "f2e1", "c7c5", "c1g5", "f5g6"
    };

    private boolean library;
    private String invitation = "";

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        if (arguments != null) invitation = arguments.getString("pairing", "");
        library = arguments != null && Boolean.parseBoolean(arguments.getString("library"));
        start();
    }

    private static final int[] DEPTHS = {14, 16, 18};
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService prediction = Executors.newSingleThreadExecutor();

    private static Chess position(String line) {
        if (line.contains("/")) return Chess.parse(line);
        Chess c = new Chess();
        for (String san : line.split(" ")) c = c.play(c.resolve(san));
        return c;
    }

    @Override public void onStart() {
        if (!invitation.isEmpty()) {
            DeviceCheck.run(this, invitation);
            return;
        }
        if (library) {
            LibraryCheck.run(this);
            return;
        }
        Bundle result = new Bundle();
        int failures = 0;
        try (Engines engines = new Engines(new Mobile(getTargetContext()))) {
            for (int i = 0; i < POSITIONS.length; i++) {
                Chess c = position(POSITIONS[i]);
                Chess.Move move = c.resolve(MOVES[i]);
                for (int depth : DEPTHS) {
                    Log.i("Minnow", "Trial position=" + i + " depth=" + depth);
                    try {
                        runTrial(c, move, engines, depth);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        finish(Activity.RESULT_CANCELED, result);
                        return;
                    } catch (ExecutionException | TimeoutException | IllegalStateException failure) {
                        failures++;
                        Log.e("Minnow", "Trial failed", failure);
                    }
                }
            }
        } finally {
            prediction.shutdown();
            worker.shutdown();
        }
        result.putInt("failures", failures);
        finish(failures == 0 ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }

    private void runTrial(Chess c, Chess.Move move, Engines engines, int depth)
            throws InterruptedException, ExecutionException, TimeoutException {
        Analysis turn = new Analysis(c, engines, depth);
        try {
            turn.start(worker, prediction);
            SystemClock.sleep(2000);
            long start = SystemClock.elapsedRealtime();
            boolean ready = turn.submit(move);
            Evaluation evaluation = worker.submit(turn::grade).get(45, TimeUnit.SECONDS);
            long wait = SystemClock.elapsedRealtime() - start;
            Log.i("Minnow", "Result depth=" + depth + " ready=" + ready
                    + " ms=" + wait + " grade=" + evaluation.grade());
        } finally {
            turn.cancel();
        }
    }
}
