package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.training.Schedule;
import io.github.raiven4ever.minnow.training.Survival;
import java.io.IOException;
import java.util.Random;
import java.util.concurrent.CancellationException;
import static io.github.raiven4ever.minnow.chess.GamePhase.*;
import static io.github.raiven4ever.minnow.session.PhasePool.Origin.*;

final class PhaseCheck {
    private static final String END = "4k3/8/8/8/8/8/8/R3K3 w - - 0 1";
    private static final String OTHER = "4k3/8/8/8/8/8/R7/4K3 w - - 0 1";
    private PhaseCheck() {}

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void run(Platform host) {
        String path = "phase-" + java.util.UUID.randomUUID() + ".db";
        migrate(host, path);
        try (var store = new Store(host, path)) {
            check(store.pending() == 1 && store.resume().streak() == 2, "upgrade preserves attempt");
            pools(store);
            pending(store);
            var game = store.phases.start(OPENING, Survival.Color.RANDOM, false);
            store.phases.save(game.reply(game.board().resolve("e4")));
        }
        try (var store = new Store(host, path)) {
            var resumed = store.phases.restore(OPENING);
            check(!resumed.practice().white() && resumed.phase() == Survival.Phase.PLAYER, "random side across restart");
            check(resumed.line().equals("e2e4"), "phase line persisted");
            var pool = store.pool(ENDGAME);
            check(pool.locked() && pool.entries().size() == 1 && pool.entries().get(0).played() > 0, "history");
            recover(store);
        }
        try (var store = new Store(host, null)) {
            selfPlay(store);
            limits(store, host);
        } catch (IOException failure) { throw new AssertionError(failure); }
    }

    static void background(Platform host) throws IOException {
        var controller = new TrainingController(host, ignored -> {}, new Store(host, null));
        try {
            enrollment(controller, controller.practice.store);
        } finally {
            controller.close();
        }
    }

    private static void enrollment(TrainingController controller, Store store) throws IOException {
        var done = new java.util.concurrent.CountDownLatch(1);
        try {
            var root = new Chess();
            var board = root.play(root.resolve("e4"));
            store.mistakes.capture(board, Evaluation.Grade.Mistake);
            controller.idle.foreground(true);
            controller.idle.begin(false, done::countDown);
            check(done.await(45, java.util.concurrent.TimeUnit.SECONDS), "automatic Recall timeout");
            controller.idle.pause();
            var deck = new DeckStore(store).load();
            check(deck.cards().size() == 1, "one automatic Patricia card");
            var card = deck.cards().get(0);
            check(card.fen().equals(board.fen()) && !card.bottom(), "black to move");
            check(io.github.raiven4ever.minnow.training.RecallAnswers.restore(board, card.answer()).isPresent(), "Patricia");
            check(store.mistakes.state(board).equals("added"), "feedback");
            var library = new Library(store);
            var raw = "[White \"A\"]\n[Black \"B\"]\n1. e4 e5 2. Nf3 Nc6 *";
            long id = library.add(true, raw, "test", "", 0);
            var selection = java.util.List.of(library.load().find(id));
            var enroll = new Enrollment(controller.practice, new DeckStore(store));
            check(enroll.add(selection, Enrollment.Sides.BLACK, "", 0, progress -> {}) == 1, "black only, duplicate");
            check(enroll.add(selection, Enrollment.Sides.WHITE, "", 0, progress -> {}) == 3, "white only");
            check(enroll.add(selection, Enrollment.Sides.BOTH, "", 0, progress -> {}) == 0, "both deduped");
            try (var engines = new Engines(controller.context)) {
                var source = SelfPlay.engines(engines);
                check(root.legal().contains(source.move(root)), "stochastic Maia move");
                check(!source.evaluate(root).mate(), "Stockfish admission evaluation");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    private static void migrate(Platform host, String path) {
        try (var connection = host.database(path, 8, new Database.Schema() {
            @Override public void onCreate(Database db) {
                LibraryTraining.Schema.createTrainingTables(db);
                LibraryRows.install(db);
                PlayStore.install(db);
                LibraryTraining.Schema.installFilter(db, 0, 6);
                SyncSchema.install(db);
                SurvivalQueue.install(db);
                db.execSQL("INSERT INTO library(title,game,raw,fen,contentKey) VALUES('Saved',0,?,?,?)", END, END, END);
                db.execSQL("INSERT INTO games(white,item) VALUES(1,1)");
                db.execSQL("INSERT INTO exercises(game,ply,fen,streak) VALUES(1,0,?,2)", END);
            }
            @Override public void onUpgrade(Database db, int previous, int current) { throw new AssertionError(); }
        })) { connection.open(); }
    }

    private static void pools(Store store) {
        var pool = store.pool(ENDGAME);
        var position = Chess.parse(END);
        check(pool.locked() && pool.needsMaterial(), "initial lock");
        try {
            pool.admit(position, MANUAL, 0);
            throw new AssertionError("locked insertion");
        } catch (IllegalArgumentException expected) { check(pool.entries().isEmpty(), "locked"); }
        check(!pool.admit(position, GENERATED, 151), "cap");
        check(pool.admit(position, GENERATED, 10), "automatic");
        check(!pool.admit(Chess.parse(END.replace("0 1", "4 19")), PLAYER, 0), "counter deduplication");
        pool.lock(false);
        check(pool.admit(position, MANUAL, 10), "manual protection");
        check(pool.admit(Chess.parse(OTHER), PLAYER, -15), "player source");
        var random = new Random(1);
        String first = PhaseSelection.select(pool, true, random).key();
        check(!first.equals(PhaseSelection.select(pool, true, random).key()), "recent exclusion");
        pool.remove(PoolSchema.key(position));
        check(pool.entries().size() == 1, "manual removal");
        pool.admit(position, MANUAL, 10);
        pool.lock(true);
        for (var row : pool.entries()) {
            for (int i = 0; i < 3; i++) pool.record(row.key(), true);
        }
        check(pool.entries().size() == 1 && pool.entries().get(0).origin() == MANUAL, "retirement");
        check(PhaseSelection.select(pool, true, random) != null, "small pool relaxation");
    }

    private static void pending(Store store) {
        Chess board = new Chess();
        board = board.play(board.resolve("e4"));
        for (Evaluation.Grade grade : Evaluation.Grade.values())
            check(store.mistakes.accepts(grade) != grade.accepted(), "default enrollment");
        store.queue.options.edit().putBoolean("autoRecallInaccuracy", false).apply();
        check(!store.mistakes.accepts(Evaluation.Grade.Inaccuracy), "independent grade");
        store.queue.options.edit().putBoolean("autoRecall", false).apply();
        store.mistakes.capture(board, Evaluation.Grade.Blunder);
        check(store.mistakes.next(0) == null, "manual only");
        store.queue.options.edit().putBoolean("autoRecall", true).putBoolean("autoRecallInaccuracy", true).apply();
        store.mistakes.capture(board, Evaluation.Grade.Mistake);
        store.mistakes.capture(board, Evaluation.Grade.Blunder);
        var task = store.mistakes.next(0);
        check(task.fen().equals(board.fen()) && task.fen().contains(" b KQkq e3 "), "exact pre-move FEN");
        store.mistakes.failed(task, 0);
        check(store.mistakes.next(1) == null, "retry delay");
    }

    private static void recover(Store store) {
        var task = store.mistakes.next(61_000);
        var deck = new DeckStore(store);
        deck.enroll(task.key(), task.fen(), false, "e7e5", 0);
        store.mistakes.finish(task.key(), "");
        var card = deck.load().cards().get(0);
        deck.grade(card, Schedule.Grade.GOOD, 1, 10);
        var saved = deck.load().cards().get(0);
        store.mistakes.capture(Chess.parse(task.fen()), Evaluation.Grade.Inaccuracy);
        check(store.mistakes.next(Long.MAX_VALUE) == null, "no duplicate task");
        check(saved.equals(deck.load().cards().get(0)), "schedule preserved");
        check(deck.load().sources().get(card.id()).title().contains("e4"), "context preserved");
    }

    private static void limits(Store store, Platform host) {
        var prefs = store.queue.options;
        var edit = prefs.edit().putBoolean("generate", false);
        var small = new PoolRules(1, 1, 0, 1, 1, 150, PoolRules.Advantage.ANY);
        small.save(edit, ENDGAME);
        edit.apply();
        check(!TrainingSettings.allowed(prefs, host), "generation disabled");
        var pool = store.pool(ENDGAME);
        check(pool.rules.equals(small) && store.pool(MIDDLEGAME).rules.equals(PoolRules.DEFAULT), "independent settings");
        check(!pool.admit(Chess.parse(END), GENERATED, 10), "maximum");
        check(!pool.needsMaterial(), "full automatic pool");
        pool.record(pool.entries().get(0).key(), true);
        check(pool.needsMaterial(), "request fresh material on success");
        edit = prefs.edit().putBoolean("generate", true).putBoolean("charging", false);
        PoolRules.DEFAULT.save(edit, ENDGAME);
        edit.apply();
        check(TrainingSettings.allowed(prefs, host), "battery opt-in");
        prefs.edit().putBoolean("charging", true).apply();
        check(TrainingSettings.allowed(prefs, host) == host.charging(), "charging-only");
    }

    private static void selfPlay(Store store) throws IOException {
        var moves = new Random(23);
        var source = new SelfPlay.Source() {
            @Override public Chess.Move move(Chess board) {
                var legal = board.legal();
                return legal.get(moves.nextInt(legal.size()));
            }
            @Override public Evaluation.Score evaluate(Chess board) { return new Evaluation.Score(false, 20); }
        };
        var match = new SelfPlay(store, source);
        try {
            match.step(() -> false, null);
            throw new AssertionError("active training ignored");
        } catch (CancellationException expected) { check(store.pool(MIDDLEGAME).entries().isEmpty(), "cancelled"); }
        while (match.step(() -> true, null)) {
            check(store.pool(MIDDLEGAME).entries().size() <= 1, "first transition only");
        }
        for (GamePhase phase : new GamePhase[]{MIDDLEGAME, ENDGAME}) {
            var pool = store.pool(phase);
            check(pool.entries().size() == 1, "self-play " + phase);
            check(GamePhase.classify(Chess.parse(pool.entries().get(0).fen())) == phase, "admission");
        }
    }
}
