package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.android.Mobile;

import android.content.Context;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.FischerRandom;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.training.PlayerEngine;
import io.github.raiven4ever.minnow.training.*;
import java.io.IOException;
import java.util.Random;

final class PracticeCheck {
    private PracticeCheck() {}

    static void run(Store store, Context context) throws IOException {
        Bots bots = new Bots(new Mobile(context));
        bots.presets.load();
        Bot standard = bots.presets.nearest(Rating.seed(null), false);
        require("maia3-5m-850-t140-p100".equals(standard.id()), "Unexpected 400 match");
        Bot random = bots.presets.nearest(Rating.seed(null), true);
        require(!random.maia(), "Incompatible Chess960 engine");
        play(store, context, random);
        manual(store, standard);
        migrateRecall();
        deck(store, context);
        variation(context);
    }

    private static void migrateRecall() {
        try (var db = io.github.raiven4ever.minnow.android.MobileDatabase.temporary()) {
            db.execSQL("CREATE TABLE grades(id INTEGER PRIMARY KEY, card INTEGER, session INTEGER, grade TEXT, "
                    + "elapsed INTEGER, review INTEGER, stability REAL, difficulty REAL, time INTEGER,due INTEGER,learning INTEGER)");
            db.execSQL("INSERT INTO grades VALUES(1,1,2,'GOOD',500,0,2.4,4.93,1000,172801000,0)");
            db.execSQL("INSERT INTO grades VALUES(2,1,2,'AGAIN',500,1,1,5,172801000,172861000,1)");
            new StoreSchema().onUpgrade(db, 4, 5);
            long count = DatabaseUtils.longForQuery(db, "SELECT count(*) FROM grades WHERE "
                    + "(id=1 AND introduced=1 AND due=172801000 AND abs(stability-2.3065)<0.0001) OR "
                    + "(id=2 AND relearning=1 AND step=0 AND due=172861000)", null);
            require(count == 2, "Recall migration changed due dates or lost learning state");
        }
    }

    private static void settings(DeckStore deck, Recall.Card first) {
        java.util.Map<RecallOptions.Key,String> draft = deck.load().options().edit(System.currentTimeMillis());
        draft.put(RecallOptions.Key.LEECH, "1");
        draft.put(RecallOptions.Key.ACTION, "Suspend");
        draft.put(RecallOptions.Key.CAP, "2");
        deck.save(new RecallOptions(draft, 0));
        deck.grade(first, Schedule.Grade.EASY, 1, 4000);
        Recall.Deck reviewed = deck.load();
        require(reviewed.events().get(0).elapsed() == 2000, "Answer cap ignored");
        draft.put(RecallOptions.Key.RETENTION, "95");
        deck.save(new RecallOptions(draft, 0));
        require(deck.load().cards().equals(reviewed.cards()), "Unexpected reschedule");
        deck.grade(reviewed.cards().get(0), Schedule.Grade.AGAIN, 1, 500);
        require(deck.load().leech(first.id()) && !deck.load().available(), "Leech action failed");
        deck.undo(deck.load().events().get(0));
        require(deck.load().cards().equals(reviewed.cards()), "Undo left leech suspended");
        deck.undo(deck.load().events().get(0));
    }

    private static void play(Store store, Context context, Bot bot) throws IOException {
        PlayStore games = new PlayStore(store, () -> true);
        Chess board = FischerRandom.start(new Random(16));
        Match match = new Match("Fischer Random", "Test", board.fen(), "", bot, false, true, Rating.seed(null), board);
        games.begin(match);
        try (PlayerEngine engine = new PlayerEngine(context.getApplicationInfo().nativeLibraryDir + "/libstockfish.so")) {
            match = games.commit(match, match.advance(engine.play(board, bot)), false).match();
        }
        Match resumed = games.resume().orElseThrow(IllegalStateException::new);
        require(resumed.board().fen().equals(match.board().fen()), "Paused board lost");
        Library library = new Library(store);
        int count = library.load().items().size();
        PlayStore.Update result = games.commit(resumed, resumed, true);
        Library.Item item = result.archive().orElseThrow(IllegalStateException::new);
        require(library.load().items().contains(item), "Finished game missing from Library");
        require(library.match(true, item.raw()) == item.id(), "Saved PGN identity changed");
        require(!games.resume().isPresent(), "Finished game still paused");
        require(games.ratings().get(match.skill()).games() == 1, "Resignation not scored");
        try {
            games.commit(resumed, resumed, true);
        } catch (IllegalStateException expected) {
            require(games.ratings().get(match.skill()).games() == 1, "Double grade");
            require(library.load().items().size() == count + 1, "Double save");
            return;
        }
        throw new IllegalStateException("Double result accepted");
    }

    private static void manual(Store store, Bot bot) {
        PlayStore games = new PlayStore(store, () -> false);
        Library library = new Library(store);
        int count = library.load().items().size();
        Chess board = new Chess();
        Match match = new Match("Standard", "Standard", board.fen(), "", bot, true, false, Rating.seed(null), board);
        games.begin(match);
        for (String move : new String[]{"f3", "e5", "g4"}) {
            match = games.commit(match, match.advance(match.board().resolve(move)), false).match();
        }
        PlayStore.Update end = games.commit(match, match.advance(match.board().resolve("Qh4")), false);
        Library.Item item = end.archive().orElseThrow(IllegalStateException::new);
        require(item.id() == 0 && library.load().items().size() == count, "Unexpected automatic save");
        require(item.raw().contains("Qh4# 0-1"), "Missing final bot move");
        library.add(true, item.raw(), item.title(), "", 0);
        require(library.load().items().size() == count + 1, "Manual save failed");
        require(new DeckStore(store).load().cards().isEmpty(), "Unexpected puzzles");
    }

    private static void deck(Store store, Context context) throws IOException {
        DeckStore deck = new DeckStore(store);
        Chess board = new Chess();
        String fen = board.fen();
        String key = LibraryEntry.parse(false, fen).key();
        SettingsCheck.enroll(deck, key, fen, false, 0);
        Recall.Card first = deck.load().cards().get(0);
        require(!first.bottom() && first.fen().equals(fen), "Invalid saved position");
        verifyCard(context, board);
        deck.grade(first, Schedule.Grade.GOOD, 42, 500);
        Recall.Deck before = deck.load();
        Library library = new Library(store);
        long id = library.add(false, fen, "Deck isolation", "", 0);
        library.add(true, "[White \"A\"] [Black \"B\"] 1. e4 e5 *", "Game", "", 0);
        require(deck.linked(key, id), "Duplicate not linked");
        Recall.Deck after = deck.load();
        require(before.cards().equals(after.cards()) && before.events().equals(after.events()), "Import changed Recall");
        deck.undo(after.events().get(0));
        require(deck.load().fresh() == 1 && deck.load().events().isEmpty(), "Undo failed");
        settings(deck, first);
        deck.change(first.id(), false);
        require(!deck.load().available(), "Suspension failed");
        deck.change(first.id(), true);
        require(deck.load().cards().isEmpty(), "Deletion failed");
    }

    private static void variation(Context context) throws IOException {
        Chess board = new Chess();
        for (String move : new String[]{"e4", "e5", "Bc4"}) {
            board = board.play(board.resolve(move));
            verifyCard(context, board);
        }
    }

    private static void verifyCard(Context context, Chess board) throws IOException {
        try (PlayerEngine engine = new PlayerEngine(context.getApplicationInfo().nativeLibraryDir + "/libpatricia.so")) {
            var profile = io.github.raiven4ever.minnow.training.Bot.configured("test", "Patricia",
                    io.github.raiven4ever.minnow.training.Bot.Engine.PATRICIA, 21,
                    io.github.raiven4ever.minnow.engine.SearchLimit.Kind.DEPTH, 6, 1, 32);
            require(board.legal().contains(engine.play(board, profile)), "Invalid live answer");
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
