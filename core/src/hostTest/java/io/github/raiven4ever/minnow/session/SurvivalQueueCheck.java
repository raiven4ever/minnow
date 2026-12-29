package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class SurvivalQueueCheck {
    private SurvivalQueueCheck() {}

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Evaluation grade(Pgn game, int ply) {
        var score = new Evaluation.Score(false, 0);
        return new Evaluation(game.getPositions().get(1 + ply).getLastMove(), score, score, Evaluation.Grade.Blunder, 0);
    }

    static void run(Platform host) {
        try (var store = new Store(host, null)) {
            var queue = store.queue;
            var pgn = new Pgn("[White \"Dana\"]\n[Black \"Lee\"]\n1. e4 e5 2. Nf3 Nc6 *");
            var library = new Library(store);
            long id = library.add(true, pgn.raw, "Opening", "", 0);
            store.training.train(id, pgn, true, Map.of(0, grade(pgn, 0), 2, grade(pgn, 2)));
            store.training.train(id, pgn, false, Map.of(1, grade(pgn, 1)));
            check(store.pending() == 3, "both sides");
            long black = queue.screen().entries().stream().filter(e -> !e.white()).findFirst().orElseThrow().id();
            queue.remove(black);
            check(store.pending() == 2 && library.load().items().size() == 1, "remove side without deleting game");
            store.settings.saveWindow(false, Set.of(Evaluation.Grade.Blunder), true, "1", Map.of());
            var first = queue.open(id, true);
            finish(store, first);
            check(!queue.completed(first.id()).lastInGame(), "premature replay");
            var second = queue.open(id, true);
            check(second.id() != first.id(), "resume before replay");
            finish(store, second);
            check(queue.completed(second.id()).lastInGame() && store.resume() == null, "finished game");
            var fresh = queue.open(id, true);
            check(fresh.streak() == 0 && fresh.line().isEmpty() && store.pending() == 2, "reopen completed game");
            queue.open(id, false);
            check(store.pending() == 3, "requeue removed side");
            queue.options.edit().putBoolean("shuffle", true).putBoolean("loop", true).apply();
            check(host.preferences("survival_queue").getBoolean("loop", false), "persistent loop");
            var ids = new HashSet<Long>();
            for (int i = 0; i < 3; i++) {
                var next = store.resume();
                check(ids.add(next.id()) && store.resume().id() == next.id(), "shuffle and resume");
                finish(store, next);
                queue.completed(next.id());
            }
            check(store.pending() == 0 && queue.screen().entries().size() == 2, "loop boundary");
            queue.remove(black);
            var repeated = queue.replay(0, true);
            check(repeated != null && store.pending() == 2, "repeat only retained side");
            finish(store, repeated);
            var replay = queue.replay(repeated.id(), false);
            check(replay != null && store.pending() == 2, "explicit replay");
            queue.options.edit().putBoolean("shuffle", false).putBoolean("loop", false).apply();
        }
    }

    private static void finish(Store store, Survival attempt) {
        var move = attempt.board().legal().get(0);
        var best = new Evaluation(move, null, null, Evaluation.Grade.Best, 100);
        store.save(attempt.submit(move, best, true));
    }
}
