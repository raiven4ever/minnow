package io.github.raiven4ever.minnow.android;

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
        Bots bots = new Bots(context);
        bots.load();
        Bot standard = bots.nearest(Rating.seed(null), false);
        require("maia3-5m-850-t140-p100".equals(standard.id()), "Unexpected 400 match");
        Bot random = bots.nearest(Rating.seed(null), true);
        require(!random.maia(), "Incompatible Chess960 engine");
        play(store, context, random);
        deck(store, context);
        variation(context);
    }

    private static void play(Store store, Context context, Bot bot) throws IOException {
        PlayStore games = new PlayStore(store);
        Chess board = FischerRandom.start(new Random(16));
        Match match = new Match("Fischer Random", "Test", board.fen(), "", bot, false, true, Rating.seed(null), board);
        games.begin(match);
        try (PlayerEngine engine = new PlayerEngine(context.getApplicationInfo().nativeLibraryDir + "/libstockfish.so")) {
            match = games.commit(match, match.advance(engine.play(board, bot)), false);
        }
        Match resumed = games.resume().orElseThrow(IllegalStateException::new);
        require(resumed.board().fen().equals(match.board().fen()), "Paused board lost");
        games.commit(resumed, resumed, true);
        require(games.ratings().get(match.skill()).games() == 1, "Resignation not scored");
        try {
            games.commit(resumed, resumed, true);
        } catch (IllegalStateException expected) {
            require(games.ratings().get(match.skill()).games() == 1, "Double grade");
            return;
        }
        throw new IllegalStateException("Double result accepted");
    }

    private static void deck(Store store, Context context) throws IOException {
        DeckStore deck = new DeckStore(store);
        Chess board = new Chess();
        String fen = board.fen();
        String key = LibraryEntry.parse(false, fen).key();
        try (PlayerEngine engine = new PlayerEngine(context.getApplicationInfo().nativeLibraryDir + "/libpatricia.so")) {
            deck.enroll(key, fen, false, engine.prepare(board).snapshot(), 0);
        }
        Recall.Card first = deck.load().cards().get(0);
        require(!first.bottom() && RecallAnswers.restore(board, first.answer()).isPresent(), "Invalid saved solution");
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
            String saved = engine.prepare(board).snapshot();
            require(RecallAnswers.restore(board, saved).isPresent(), "Invalid PGN card");
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
