package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.training.Survival;
import java.io.IOException;
import java.util.List;
import java.util.function.BooleanSupplier;

final class PhasePractice {
    record Menu(List<String> saved, int pending) implements TrainingController.State {}
    record Collection(GamePhase phase, boolean locked, List<PhasePool.Entry> rows, String message, boolean generating)
            implements TrainingController.State {}

    private final Store store;
    private final SelfPlay.Source source;
    private static final int MAX_GAMES = 12;

    PhasePractice(Store store, Engines engines) {
        this.store = store;
        source = SelfPlay.engines(engines);
    }

    Menu menu() { return new Menu(store.phases.saved(), store.pending()); }

    Collection collection(GamePhase phase, String action, String value, BooleanSupplier available) throws IOException {
        var pool = store.pool(phase);
        String message = "";
        try {
            switch (action) {
                case "lock" -> pool.lock(true);
                case "unlock" -> pool.lock(false);
                case "remove" -> pool.remove(value);
                case "add" -> {
                    if (pool.locked()) throw new IllegalArgumentException("Unlock the collection first.");
                    boolean added = new SelfPlay(store, source).admit(pool, Chess.parse(value),
                            PhasePool.Origin.MANUAL, available);
                    message = added ? "Saved as a manual position." : "Choose a playable position in this phase.";
                }
                default -> { /* Open without changing membership. */ }
            }
        } catch (IllegalArgumentException invalid) {
            message = "Check the FEN and game phase. " + invalid.getMessage();
        }
        var entries = pool.entries();
        return new Collection(phase, pool.locked(), entries, message, entries.isEmpty() && "open".equals(action));
    }

    Collection refill(GamePhase phase, BooleanSupplier available) {
        var pool = store.pool(phase);
        try {
            for (int n = 0; n < MAX_GAMES && pool.entries().isEmpty(); n++) generate(phase, available);
        } catch (IOException unavailable) {
            return new Collection(phase, pool.locked(), pool.entries(), "Engine unavailable. Try again later.", false);
        }
        var rows = pool.entries();
        return new Collection(phase, pool.locked(), rows, rows.isEmpty() ? "No suitable position found yet." : "", false);
    }

    private void generate(GamePhase phase, BooleanSupplier available) throws IOException {
        SelfPlay match = new SelfPlay(store, source);
        if (match.contributed(phase, available)) return;
        while (match.step(available, phase)) SelfPlay.require(available);
    }

    Survival start(GamePhase phase, Survival.Color color, BooleanSupplier available) throws IOException {
        boolean white = color.choose();
        Survival game = store.phases.start(phase, color, white);
        if (game != null) return game;
        var pool = store.pool(phase);
        for (int n = 0; n < MAX_GAMES && pool.automatic() < pool.rules.maximum(); n++) {
            generate(phase, available);
            SelfPlay.require(available);
            game = store.phases.start(phase, color, white);
            if (game != null) return game;
        }
        throw new IllegalArgumentException("No eligible position yet. Try again, change the advantage, or add a position in Library.");
    }
}
