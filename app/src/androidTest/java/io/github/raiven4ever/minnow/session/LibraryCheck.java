package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.android.Mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;

import android.database.SQLException;

import android.os.Bundle;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Runs against in-memory databases. Never opens the player's database. */
final class LibraryCheck {
    private static final String ORIGIN = "One";
    private static final String PGN = "[White \"Dana\"]\n[Black \"Lee\"]\n1. f3 e5 2. g4 Qh4# 0-1";
    private static final String FEN = "4k3/8/8/3pP3/8/8/8/R3K3 w Q d6 0 45";

    private LibraryCheck() {}

    static void run(Instrumentation runner) {
        Bundle result = new Bundle();
        Context context = runner.getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences("test_survival_filter", Context.MODE_PRIVATE);
        prefs.edit().clear().apply();
        try (Store store = new Store(new Mobile(context), null, new GameSettings(Mobile.wrap(prefs)))) {
            SurvivalFilterCheck.run(context, prefs);
            prefs.edit().clear().apply();
            new SurvivalCompletionCheck(runner, store.settings).run();
            LastPlayedCheck.run(context, prefs);
            migrate();
            exercise(store);
            PracticeCheck.run(store, runner.getTargetContext());
            result.putString("library", "Migration, membership, duplicate, selected launch, expiry, Survival filters and progression, last played, bot play and Recall passed");
        } catch (IllegalStateException | IllegalArgumentException | SQLException | java.io.IOException failure) {
            result.putString("failure", failure.toString());
            runner.finish(Activity.RESULT_CANCELED, result);
            return;
        }
        runner.finish(Activity.RESULT_OK, result);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    private static void migrate() {
        try (var db = io.github.raiven4ever.minnow.android.MobileDatabase.temporary()) {
            LibraryTraining.Schema.createTrainingTables(db);
            db.execSQL("INSERT INTO games(id,pgn,white) VALUES(14,?,1)", new Object[]{PGN});
            db.execSQL("INSERT INTO exercises(game,ply,target,streak) VALUES(14,2,7,3)");
            new StoreSchema().onUpgrade(db, 1, 2);
            new StoreSchema().onUpgrade(db, 5, 6);
            require(DatabaseUtils.longForQuery(db, "SELECT count(*) FROM exercises WHERE "
                    + "sourceGrade='Blunder' AND target=7 AND streak=3", null) == 1, "Missing migrated blunder");
            String query = "SELECT e.streak FROM exercises e JOIN games g ON e.game=g.id "
                    + "JOIN library l ON l.id=g.item WHERE l.raw=? AND g.id=14";
            require(DatabaseUtils.longForQuery(db, query, new String[]{PGN}) == 3, "Migration lost a game");
        }
    }

    private static void exercise(Store store) {
        AtomicLong now = new AtomicLong(System.currentTimeMillis());
        Library library = new Library(store, now::get);
        long first = library.add(false, FEN, "First", ORIGIN, 0);
        long second = library.add(true, PGN, "Second", "", 0);
        require(store.pending() == 0, "Save-only added an exercise");
        rollback(store, library, first, second);
        library.move(Collections.singletonList(first), null, "Two");
        library.move(Collections.singletonList(first), ORIGIN, "Three");
        library.remove(Collections.singletonList(first), "Two");
        library.rename(first, "Position");
        Library.Item item = library.load().items().get(1);
        require(item.title().equals("Position") && item.collections().size() == 1
                && item.collections().contains("Three"), "Membership changed incorrectly");
        duplicates(library, second);
        Survival attempt = store.training.resumeItem(first, false);
        require(attempt.start().fen().equals(FEN), "Lost saved FEN fields");
        selectedGame(store, library, second, attempt.id());
        library.trash(Collections.singletonList(first));
        require(store.pending() == 0, "Trashed item still pending");
        long boundary = now.get() + TimeUnit.DAYS.toMillis(30);
        now.set(boundary - 1);
        library.restore(Collections.singletonList(first));
        require(store.resume().id() == attempt.id(), "Restore lost history");
        library.trash(Collections.singletonList(first));
        now.addAndGet(TimeUnit.DAYS.toMillis(30));
        library.restore(Collections.singletonList(first));
        require(library.match(false, FEN) == 0 && store.resume() == null, "Expired item survived");
    }

    private static void rollback(Store store, Library library, long first, long second) {
        store.getWritableDatabase().execSQL("CREATE TEMP TRIGGER reject_second BEFORE INSERT ON memberships "
                + "WHEN NEW.name='Aborted' AND EXISTS(SELECT 1 FROM memberships WHERE name='Aborted') "
                + "BEGIN SELECT RAISE(ABORT,'Injected failure'); END");
        try {
            library.move(Arrays.asList(first, second), ORIGIN, "Aborted");
        } catch (SQLException expected) {
            Library.Data result = library.load();
            require(!result.collections().contains("Aborted") && result.items().get(1).collections().contains(ORIGIN),
                    "Failed paste partially changed the Library");
            return;
        }
        throw new IllegalStateException("Could not simulate a failed paste");
    }

    private static void selectedGame(Store store, Library library, long second, long queued) {
        Pgn game = new Pgn(PGN);
        Chess start = game.getPositions().get(2);
        Evaluation loss = Evaluation.judge(start.resolve("e4"), new Evaluation.Score(false, 0),
                start.resolve("g4"), new Evaluation.Score(true, -1));
        store.training.train(second, game, true, Collections.singletonMap(2, loss));
        require(store.training.trained(second, true) && !store.training.trained(second, false), "Lost training side");
        require(store.training.resumeItem(second, false) == null, "Wrong side selected");
        Survival attempt = store.training.resumeItem(second, true);
        require(attempt.start().fen().equals(start.fen()), "Wrong exercise selected");
        require(store.resume().id() == queued, "Selected launch replaced Home queue");
        library.trash(Collections.singletonList(second));
    }

    private static void duplicates(Library library, long existing) {
        String notes = PGN.replace("f3", "f3 {Opening}");
        require(library.match(true, notes) == existing, "Annotation blocked duplicate");
        library.add(true, notes, "", ORIGIN, existing);
        require(library.load().items().get(0).raw().contains("{Opening}"), "Merge lost note");
        require(library.add(true, notes, "", "Two", 0) != existing, "Keep both failed");
    }
}
