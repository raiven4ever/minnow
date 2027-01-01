package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.SearchLimit.Kind;
import io.github.raiven4ever.minnow.session.Bots.Use;
import io.github.raiven4ever.minnow.training.*;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

/** Runs on both hosts with an isolated preference namespace and SQLite database. */
public final class SettingsCheck {
    private SettingsCheck() {}

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void enroll(DeckStore deck, String key, String fen, boolean bottom, long source) {
        deck.store.transaction(db -> {
            db.execSQL("INSERT INTO cards(identity,fen,bottom,answer) VALUES(?,?,?,'')", key, fen, bottom ? 1 : 0);
            if (source != 0) deck.linked(key, source);
        });
    }

    public static void seedCards(Platform host) {
        try (var store = new Store(host)) {
            Chess board = new Chess();
            store.mistakes.capture(board, Evaluation.Grade.Blunder, GamePhase.OPENING);
            store.mistakes.capture(board.play(board.resolve("d4")), Evaluation.Grade.Mistake, GamePhase.MIDDLEGAME);
        }
    }

    public static void seedQueue(Platform host) {
        try (var store = new Store(host)) {
            var library = new Library(store);
            long id = library.add(false, new Chess().fen(), "Queued board", "", 0);
            store.queue.open(id, true);
        }
    }

    public static void run(Platform host) {
        host.preferences("bot_games").edit().putBoolean("auto_save", false)
                .putStringSet("survival_grades", Set.of("Blunder"))
                .putString("survival_limit", "TIME").putInt("survival_limitTIME", 350)
                .putInt("survival_limitDEPTH", 12).apply();
        host.preferences("bots").edit().putString("Legacy", "maia3:Legacy|Legacy|1500|1.0||0").apply();
        var bots = new Bots(host);
        check(bots.selected(Use.EVALUATION).kind() == Kind.TIME && bots.selected(Use.EVALUATION).budget() == 350, "legacy search");
        check(bots.require("maia3:Legacy", Use.PLAYER).maia(), "legacy bot");
        check(bots.choices(Use.RANDOM, false).stream().noneMatch(Bot::maia), "Chess960 compatibility");
        check(bots.choices(Use.RECALL, false).stream().allMatch(bot -> !bot.maia()), "Recall compatibility");
        var quick = Bot.configured("quick", "Quick", Bot.Engine.STOCKFISH, 20, Kind.DEPTH, 4, 1, 16);
        bots.save(quick);
        bots.select(Use.ANALYST, quick.id());
        bots.select(Use.EVALUATION, quick.id());
        var study = StudyOptions.initial(quick).change(false, StudyOptions.MANUAL, true);
        var edited = Bot.configured("quick", "Renamed", Bot.Engine.STOCKFISH, 20, Kind.NODES, 2000, 2, 32);
        bots.save(edited);
        var reopened = new Bots(host);
        check(reopened.selected(Use.EVALUATION).equals(edited) && reopened.selected(Use.ANALYST).equals(edited), "shared edit");
        check(study.resolve(reopened, false).black().bot().equals(edited), "linked player");
        check(reopened.conflict("quick", null) != null, "in-use deletion");
        reopened.delete("maia3:Legacy");
        check(new Bots(host).find("maia3:Legacy") == null, "deleted legacy row");
        CollectionCheck.run(host);
        windows(host);
        SurvivalQueueCheck.run(host);
        PhaseCheck.run(host);
    }

    private static void windows(Platform host) {
        var prefs = new GameSettings(host);
        check(!prefs.isAutoSave() && prefs.getSurvivalGrades().equals(Set.of(Evaluation.Grade.Blunder)), "preferences");
        check(prefs.amount(Kind.DEPTH) == 12 && !prefs.window().frozen(), "inactive depth");
        check(Survival.parseTarget("0") == 0 && Survival.parseTarget("2147483648") == 0
                && Survival.parseTarget("1") == 1 && Survival.parseTarget("1.5") == 0, "target range");
        check(prefs.window().frozenTarget() == 7, "default streak");
        host.preferences("bot_games").edit().putInt("window_size", 200).apply();
        check(prefs.window().frozenTarget() == 14, "legacy window conversion");
        check(Survival.target(10) == 1 && Survival.target(100) == 7 && Survival.target(200) == 14, "targets");
        try (var store = new Store(host, null)) {
            var board = new Chess();
            long id = LibraryRows.insert(store.getWritableDatabase(), LibraryEntry.parse(false, board.fen()), "Window");
            Survival first = store.training.resumeItem(id, true);
            var best = new Evaluation(board.resolve("e4"), null, null, Evaluation.Grade.Best, 100);
            var miss = new Evaluation(best.best(), null, null, Evaluation.Grade.Blunder, 0);
            check(first.submit(board.resolve("f3"), miss).window() == 91, "adaptive mistake");
            check(first.submit(best.best(), best).window() == 101, "adaptive growth");
            prefs.saveWindow(false, prefs.getSurvivalGrades(), true, "1", Map.of());
            check(store.training.resumeItem(id, true).submit(best.best(), best, true).outcome() != null, "one move");
            prefs.saveWindow(false, prefs.getSurvivalGrades(), true, "5", Map.of());
            var frozen = store.training.resumeItem(id, true);
            check(new GameSettings(host).window().frozen() && frozen.window() == 100 && frozen.target() == 5, "frozen reload");
            var retry = frozen.submit(board.resolve("f3"), miss, true).restart();
            check(retry.target() == 5 && retry.window() == 100, "frozen retry");
            store.save(retry.submit(best.best(), best, true));
            prefs.saveWindow(false, prefs.getSurvivalGrades(), false, "5", Map.of());
            var resumed = store.training.resumeItem(id, true);
            check(resumed.window() == 100 && resumed.target() == 7 && resumed.streak() == 1, "adaptive resume");
            check(new GameSettings(host).window().frozenTarget() == 5, "remember streak");
        }
    }

    public static void engines(Platform host) throws IOException {
        LiveReviewCheck.run(host);
        PhaseEngineCheck.background(host);
        new PhaseEngineCheck(host).run();
        var bots = new Bots(host);
        var board = new Chess();
        try (var engines = new Engines(host)) {
            for (var role : new Use[]{Use.EVALUATION, Use.OPPONENT, Use.RECALL})
                check(board.legal().contains(engines.move(board, bots.selected(role))), role.name());
        }
        try (var player = new PlayerEngine(host.executable("patricia"))) {
            check(board.legal().contains(player.play(board, bots.require("starter-patricia", Use.RECALL))), "Patricia");
        }
    }
}
