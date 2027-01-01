package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.engine.Evaluation;
import java.util.*;

final class CollectionCheck {
    private static final int PAGE_REMAINDER = 20;
    private static final String FILE = "games.pgn";
    private CollectionCheck() {}

    static void run(Platform host) {
        try (var store = new Store(host, null)) {
            var db = store.getWritableDatabase();
            verifyCache(store, db, host);
            Chess board = new Chess();
            store.mistakes.capture(board, Evaluation.Grade.Blunder, GamePhase.MIDDLEGAME);
            store.mistakes.capture(board, Evaluation.Grade.Mistake, GamePhase.OPENING);
            store.mistakes.capture(board.play(board.resolve("e4")), Evaluation.Grade.Blunder, null);
            var deck = new DeckStore(store).load();
            if (deck.cards().size() != 2 || count(db, "SELECT count(*) FROM cards WHERE origin='MIDDLEGAME'") != 1)
                throw new AssertionError("Mode takes precedence and repeated enrollment preserves membership");
            long selected = deck.cards().get(1).id();
            var queue = RecallQueue.build(deck, System.currentTimeMillis(), Set.of(selected));
            if (queue.fresh() != 1 || queue.first().orElseThrow().id() != selected)
                throw new AssertionError("Scoped scheduling");
        }
        migration(host);
    }

    private static long count(Database db, String query) {
        return DatabaseUtils.longForQuery(db, query, null);
    }

    private static LinkCache.Row row(int index, String move) {
        return LinkCache.Row.parse(FILE, "[Link \"https://example.org/" + index + "\"]\n[White \"A\"]\n"
                + "[Black \"B\"]\n\n1. " + move + " 1-0");
    }

    private static void verifyCache(Store store, Database db, Platform host) {
        long id = db.insertRow("INSERT INTO links(name,kind,address,branch,folder,recursive) VALUES('A','Directory','folder','','',1)");
        var link = LinkCache.begin(db, id);
        var batch = new ArrayList<LinkCache.Row>();
        for (int i = 0; i < 1000; i++) batch.add(row(i, "e4"));
        store.transaction(d -> LinkCache.stage(d, batch));
        store.transaction(d -> LinkCache.finish(d, link, Map.of(FILE, "1"), Set.of(), System.currentTimeMillis(), "OK"));
        var browser = new LinkedLibrary(store, new LinkRefresh(host, store));
        var request = new Args(Args.dict("action", "read", "id", Long.toString(id), "filter", "", "query", "", "offset", 980));
        var result = (Map<?,?>) browser.change(request);
        if (((List<?>) result.get("rows")).size() != PAGE_REMAINDER) throw new AssertionError("Bounded late page");
        long first = count(db, "SELECT id FROM link_games WHERE uid='https://example.org/0'");
        db.execSQL("UPDATE link_games SET hidden=1 WHERE id=?", first);
        refresh(store, db, id, first);
    }

    private static void refresh(Store store, Database db, long id, long first) {
        var pending = LinkCache.begin(db, id);
        LinkCache.stage(db, List.of(row(0, "d4")));
        if (!LinkCache.item(db, first, List.of()).raw().contains("e4")) throw new AssertionError("Staging leaked");
        var retry = LinkCache.begin(db, id);
        if (!pending.versions().equals(retry.versions())) throw new AssertionError("Interrupted download lost cache");
        LinkCache.stage(db, List.of(row(0, "c4")));
        store.transaction(d -> LinkCache.finish(d, retry, Map.of(FILE, "2"), Set.of(), System.currentTimeMillis(), "OK"));
        var item = LinkCache.item(db, first, List.of());
        if (item.id() != -first || !item.raw().contains("c4")
                || count(db, "SELECT count(*) FROM link_games WHERE hidden=0 AND present=1") != 0)
            throw new AssertionError("Stable hidden identity after revision and removal");
        verifyCopy(store, db, id, item);
    }

    private static void verifyCopy(Store store, Database db, long id, Library.Item item) {
        long copy = new Library(store).add(true, item.raw(), "Copy", "", 0);
        verifySide(store, db, copy);
        LinkCache.clear(db, id, true);
        if (count(db, "SELECT count(*) FROM library WHERE id=" + copy) == 0) throw new AssertionError("Unlink lost copy");
    }

    private static void verifySide(Store store, Database db, long copy) {
        var library = new Library(store);
        GameSources.choose(db, copy, "BLACK");
        if (!"BLACK".equals(library.load().find(copy).side())
                || !"BLACK".equals(GameSources.list(store, "", "", GamePhase.ENDGAME).get(0).side()))
            throw new AssertionError("Personal side must survive reload and apply to Original");
    }

    private static void migration(Platform host) {
        try (var connection = host.database(null, 9, new Legacy())) {
            Database db = connection.open();
            db.execSQL("INSERT INTO cards(identity,fen,bottom,answer) VALUES('known',?,1,'e2e4')", new Chess().fen());
            db.execSQL("INSERT INTO grades(card,stability,difficulty,due,step) VALUES(1,2.25,4.75,888,3)");
            db.execSQL("INSERT INTO enrollment(identity,fen,history) VALUES('pending',?,'1. e4')", new Chess().play(new Chess().resolve("e4")).fen());
            new StoreSchema().onUpgrade(db, 9, StoreSchema.VERSION);
            if (count(db, "SELECT count(*) FROM cards WHERE answer=''") != 2
                    || count(db, "SELECT count(*) FROM card_context WHERE history='1. e4'") != 1
                    || count(db, "SELECT count(*) FROM grades JOIN cards ON grades.card=cards.id WHERE identity='known' "
                        + "AND stability=2.25 AND difficulty=4.75 AND due=888 AND step=3") != 1)
                throw new AssertionError("Live Recall migration");
        }
    }

    private static final class Legacy implements Database.Schema {
        @Override public void onCreate(Database db) {
            db.execSQL("CREATE TABLE library(id INTEGER PRIMARY KEY)");
            RecallStorage.install(db);
            Mistakes.install(db);
            PoolSchema.install(db);
            StoreSchema.installRuns(db);
        }
        @Override public void onUpgrade(Database db, int previous, int current) { throw new AssertionError(); }
    }
}
