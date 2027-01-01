package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.android.Mobile;

import android.content.Context;
import android.content.SharedPreferences;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Analysis;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.engine.SearchLimit;
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind;
import io.github.raiven4ever.minnow.engine.Stockfish;
import io.github.raiven4ever.minnow.training.Exercises;
import io.github.raiven4ever.minnow.training.Survival;
import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class SurvivalFilterCheck {
    private static final String GAME = "[White \"Dana\"]\n[Black \"Lee\"]\n"
            + "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O Be7 6. Re1 b5 *";
    private SurvivalFilterCheck() {}

    static void run(Context context, SharedPreferences prefs) throws IOException {
        GameSettings settings = new GameSettings(Mobile.wrap(prefs));
        checkLimits(context, prefs, settings);
        Pgn game = new Pgn(GAME);
        try (Store store = new Store(new Mobile(context), null, settings)) {
            Map<Integer, Evaluation> moves = Exercises.analyze(game, true, (board, move) ->
                    new Evaluation(move, new Evaluation.Score(false, 0), new Evaluation.Score(false, 0),
                            Grade.values()[board.getFullmoveNumber() - 1], 100), (i, n) -> {});
            store.add(game, true, moves, "");
            require(store.pending() == 2, "Expected only Mistake and Blunder");
            Survival first = store.resume();
            require(first.start().fen().equals(game.getPositions().get(8).fen()), "Expected Mistake first");
            GameSettings observer = new GameSettings(Mobile.wrap(prefs));
            for (Grade grade : Grade.values()) {
                settings.save(false, EnumSet.of(grade));
                require(observer.getSurvivalGrades().equals(EnumSet.of(grade)), "Selection lost");
                require(store.pending() == 1, "Expected one matching position");
                require(store.resume().start().fen().equals(game.getPositions().get(2 * grade.ordinal()).fen()),
                        "Wrong classification " + grade);
            }
            settings.save(true, EnumSet.allOf(Grade.class));
            require(store.pending() == 6, "All moves should be visible");
            settings.save(true, Exercises.DEFAULT_GRADES);
            require(store.resume().id() == first.id(), "Attempt lost after changing filter");
            checkLibrary(store, game, moves);
        }
    }

    private static void checkLimits(Context context, SharedPreferences prefs, GameSettings settings) throws IOException {
        require(settings.getSurvivalLimit().equals(new SearchLimit(Kind.DEPTH, 16)), "Expected depth 16");
        Map<Kind, String> values = new ConcurrentHashMap<>();
        values.put(Kind.TIME, "250");
        values.put(Kind.DEPTH, "8");
        values.put(Kind.NODES, "10000");
        Chess board = new Chess();
        GameSettings saved = new GameSettings(Mobile.wrap(prefs));
        try (Engines engines = new Engines(new Mobile(context))) {
            for (Kind active : Kind.values()) {
                var editor = prefs.edit().putString("survival_limit", active.name());
                values.forEach((kind, value) -> editor.putInt("survival_limit" + kind, Integer.parseInt(value)));
                editor.apply();
                require(saved.getSurvivalLimit().kind() == active, "Wrong limit mode");
                for (Kind kind : Kind.values())
                    require(saved.amount(kind) == Integer.parseInt(values.get(kind)), "Lost " + kind);
                checkGrade(board, engines, saved.getSurvivalLimit());
            }
            new QueueCheck(engines).verify(board);
        }
    }

    // Run real searches beyond both former cutoffs (3 s/search and 8 s/turn).
    private static final class QueueCheck implements Analysis.Source {
        private static final int SEARCH_MS = 3200;
        private static final int CANDIDATES = 2;
        private final Engines engines;
        private String best;
        private int completed;

        QueueCheck(Engines engines) { this.engines = engines; }

        @Override public Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control)
                throws IOException {
            Stockfish.Search result = engines.search(root, move, control);
            if (move == null) best = result.move();
            else completed++;
            return result;
        }

        @Override public List<Chess.Move> predict(Chess board) {
            List<Chess.Move> legal = board.legal();
            legal.remove(board.resolve(best));
            return legal.subList(0, CANDIDATES);
        }

        void verify(Chess board) throws IOException {
            Analysis turn = new Analysis(board, this, new SearchLimit(Kind.TIME, SEARCH_MS));
            turn.start(Runnable::run, Runnable::run);
            require(completed == CANDIDATES, "Stopped before the end of the prediction queue");
            require(turn.submit(predict(board).get(CANDIDATES - 1)), "Last candidate was not cached");
            turn.grade();
            require(completed == CANDIDATES, "Repeated a completed search");
        }
    }

    private static void checkGrade(Chess board, Engines engines, SearchLimit limit) throws IOException {
        Analysis turn = new Analysis(board, engines, limit);
        turn.submit(board.resolve("a3"));
        require(turn.grade().played() != null, "No score for " + limit);
    }

    private static void checkLibrary(Store store, Pgn game, Map<Integer,Evaluation> moves) {
        Library library = new Library(store);
        long item = library.add(true, GAME, "Legacy", "", 0);
        store.training.train(item, game, true, java.util.Collections.singletonMap(10, moves.get(10)));
        Survival original = store.training.resumeItem(item, true);
        store.getWritableDatabase().execSQL("UPDATE games SET classified=0 WHERE item=?", new Object[]{item});
        require(!store.training.trained(item, true), "Older games need classification");
        store.settings.save(false, EnumSet.of(Grade.Good));
        require(store.training.resumeItem(item, true) == null, "Hidden exercise returned");
        store.training.train(item, game, true, moves);
        require(store.training.trained(item, true), "Missing classification flag");
        require(store.training.resumeItem(item, true).start().fen().equals(game.getPositions().get(4).fen()),
                "Newly classified move missing");
        store.settings.save(true, EnumSet.of(Grade.Blunder));
        require(store.training.resumeItem(item, true).id() == original.id(), "Existing attempt was replaced");
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
