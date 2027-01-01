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
    private final Engines engines;
    private final Bots bots;
    private static final String GAMES = "From games";
    private static final int MAX_GAMES = 12;

    PhasePractice(Store store, Engines engines) {
        this.store = store;
        this.engines = engines;
        this.bots = new Bots(engines.context);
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
        var entries = pool.entries(false);
        return new Collection(phase, pool.locked(), entries, message, entries.isEmpty() && "open".equals(action));
    }

    Collection refill(GamePhase phase, BooleanSupplier available) {
        var pool = store.pool(phase);
        try {
            for (int n = 0; n < MAX_GAMES && pool.entries(false).isEmpty(); n++) generate(phase, available);
        } catch (IOException unavailable) {
            return new Collection(phase, pool.locked(), pool.entries(false), "Engine unavailable. Try again later.", false);
        }
        var rows = pool.entries(false);
        return new Collection(phase, pool.locked(), rows, rows.isEmpty() ? "No suitable position found yet." : "", false);
    }

    private void generate(GamePhase phase, BooleanSupplier available) throws IOException {
        generate(phase, Generation.defaults(store, bots, phase), available);
    }

    private void generate(GamePhase phase, Generation config, BooleanSupplier available) throws IOException {
        var match = SelfPlay.configured(store, engines, config,
                other -> other == phase || Generation.defaults(store, bots, other).key().equals(config.key()));
        if (config.key().isEmpty() && match.contributed(phase, available)) return;
        while (match.step(available, phase)) SelfPlay.require(available);
    }

    Survival configured(GamePhase phase, Args values, BooleanSupplier available) throws IOException {
        if (GAMES.equals(values.text("source"))) return new GamePractice(store, engines).start(phase, values, available);
        var start = io.github.raiven4ever.minnow.chess.GameLine.start(values.text("position"), phase);
        var config = Generation.create(bots, values, start);
        var color = Survival.Color.valueOf(values.text("color"));
        var practice = new Survival.Practice(color.choose(), color, phase, 0);
        var limits = store.pool(phase).rules;
        var rules = new PoolRules(limits.minimum(), limits.maximum(), limits.recent(), limits.retirement(),
                limits.fresh(), limits.cap(), PoolRules.Advantage.valueOf(values.text("advantage")));
        var pool = new PhasePool(store.getWritableDatabase(), phase, rules, config.key());
        if (io.github.raiven4ever.minnow.chess.GameLine.phase(start) == phase) {
            validate(start, rules, practice.white());
            return store.phases.begin(start, practice);
        }
        return fromPool(phase, config, pool, practice, available);
    }

    private Survival fromPool(GamePhase phase, Generation config, PhasePool pool, Survival.Practice practice,
                              BooleanSupplier available) throws IOException {
        var db = store.getWritableDatabase();
        PoolSchema.prioritize(db, phase, pool.rules, config.key());
        for (int n = 0; n <= MAX_GAMES; n++) {
            var pick = PhaseSelection.select(pool, practice.white(), java.util.concurrent.ThreadLocalRandom.current());
            if (pick != null) return store.phases.managed(pick, practice);
            if (n == MAX_GAMES) break;
            if (pool.automatic() >= pool.rules.maximum() && !PoolSchema.reserve(db, phase, config.key())) break;
            generate(phase, config, available);
        }
        throw new IllegalArgumentException("No compatible position. Adjust the advantage, population limit or starting position.");
    }

    private void validate(Chess start, PoolRules rules, boolean white) throws IOException {
        var score = source.evaluate(start);
        if (score.mate() || !rules.accepts(start.isWhiteToMove() ? score.value() : -score.value(), white))
            throw new IllegalArgumentException("This position does not match the starting advantage or evaluation limit.");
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
