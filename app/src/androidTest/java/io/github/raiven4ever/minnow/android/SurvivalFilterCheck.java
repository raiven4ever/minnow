package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.SharedPreferences;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.training.Exercises;
import io.github.raiven4ever.minnow.training.Survival;
import java.io.IOException;
import java.util.EnumSet;
import java.util.Map;

final class SurvivalFilterCheck {
    private static final String GAME = "[White \"Dana\"]\n[Black \"Lee\"]\n"
            + "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. O-O Be7 6. Re1 b5 *";
    private SurvivalFilterCheck() {}

    static void run(Context context, SharedPreferences prefs) throws IOException {
        GameSettings settings = new GameSettings(prefs);
        Pgn game = new Pgn(GAME);
        try (Store store = new Store(context, null, settings)) {
            Map<Integer, Evaluation> moves = Exercises.analyze(game, true, (board, move) ->
                    new Evaluation(move, new Evaluation.Score(false, 0), new Evaluation.Score(false, 0),
                            Grade.values()[board.getFullmoveNumber() - 1], 100), (i, n) -> {});
            store.add(game, true, moves);
            require(store.pending() == 2, "Expected only Mistake and Blunder");
            Survival first = store.resume();
            require(first.start().fen().equals(game.getPositions().get(8).fen()), "Expected Mistake first");
            GameSettings observer = new GameSettings(prefs);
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
