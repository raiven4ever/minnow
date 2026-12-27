package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.training.MatchPgn;
import java.util.Collections;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.training.Match;
import io.github.raiven4ever.minnow.training.Rating;
import java.util.Map;
import java.util.Optional;

final class PlayStore {
    private static final int ONE_ROW = 1;
    private final Store store;
    private final java.util.function.BooleanSupplier autoSave;

    PlayStore(Store store, java.util.function.BooleanSupplier autoSave) {
        this.store = store;
        this.autoSave = autoSave;
    }

    static void install(Database db) {
        db.execSQL("CREATE TABLE ratings(skill TEXT PRIMARY KEY, points REAL, games INTEGER)");
        db.execSQL("CREATE TABLE match_state(slot INTEGER PRIMARY KEY, skill TEXT,title TEXT,start TEXT,"
                + " moves TEXT, bot TEXT, white INTEGER, rated INTEGER, points REAL, games INTEGER)");
        shortcuts(db);
        RecallStorage.install(db);
    }

    static void upgradeShortcuts(Database db) {
        db.execSQL("DROP TRIGGER drop_shortcut");
        db.execSQL("ALTER TABLE shortcuts RENAME TO earlier");
        shortcuts(db);
        db.execSQL("INSERT INTO shortcuts SELECT *,'' FROM earlier");
        db.execSQL("DROP TABLE earlier");
    }

    private static void shortcuts(Database db) {
        db.execSQL("CREATE TABLE shortcuts(item INTEGER, ply INTEGER, opening INTEGER, favorite INTEGER,"
                + " pinned INTEGER, line TEXT NOT NULL, PRIMARY KEY(item,ply,opening,line))");
        db.execSQL("CREATE TRIGGER drop_shortcut AFTER DELETE ON library BEGIN "
                + "DELETE FROM shortcuts WHERE item=OLD.id; END");
    }

    Map<String,Rating> ratings() {
        Map<String,Rating> result = new java.util.concurrent.ConcurrentSkipListMap<>();
        try (Cursor c = store.getReadableDatabase().rawQuery("SELECT * FROM ratings", null)) {
            while (c.moveToNext()) result.put(c.getString(0), rating(c, 1));
        }
        return result;
    }

    private static Rating rating(Cursor c, int i) { return new Rating(c.getDouble(i), c.getInt(i + 1)); }

    Optional<Match> resume() {
        try (Cursor c = store.getReadableDatabase().rawQuery("SELECT * FROM match_state", null)) {
            if (!c.moveToFirst()) return Optional.empty();
            Chess board = Chess.parse(c.getString(3));
            String moves = c.getString(4);
            if (!moves.isEmpty()) for (String token : moves.split(" ")) board = board.play(board.resolve(token));
            return Optional.of(new Match(c.getString(1), c.getString(2), c.getString(3), moves,
                    Bot.parse(c.getString(5)), c.getInt(6) != 0, c.getInt(7) != 0, rating(c, 8), board));
        }
    }

    void begin(Match game) {
        store.transaction(db -> {
            db.execSQL("INSERT INTO match_state VALUES(1,?,?,?,?,?,?,?,?,?)", new Object[]{game.skill(),
                    game.title(), game.start(), game.moves(), game.bot().encode(), game.white(), game.rated(),
                    game.before().points(), game.before().games()});
            db.execSQL("INSERT OR REPLACE INTO sync_match SELECT slot,hex(randomblob(16)),skill,title,start,"
                    + "moves,bot,white,rated,points,games,0,'' FROM match_state");
            if (game.rated()) db.execSQL("INSERT OR IGNORE INTO ratings VALUES(?,?,?)",
                    new Object[]{game.skill(), game.before().points(), game.before().games()});
        });
    }

    record Update(Match match, String result, Optional<Library.Item> archive) {}

    Update commit(Match prior, Match next, boolean resign) {
        String result = resign ? "You resigned" : next.board().outcome();
        if (result != null) return finish(prior, next, resign, result);
        store.transaction(db -> {
            String[] match = {prior.skill(), prior.moves()};
            String key = "slot=1 AND skill=? AND moves=?";
            var update = new java.util.LinkedHashMap<String,Object>();
            update.put("moves", next.moves());
            if (db.update("match_state", update, key, match) != ONE_ROW) throw new IllegalStateException();
            db.execSQL("UPDATE sync_match SET moves=?", new Object[]{next.moves()});
        });
        return new Update(next, "", Optional.empty());
    }

    private Update finish(Match prior, Match next, boolean resign, String result) {
        LibraryEntry entry = LibraryEntry.parse(true, MatchPgn.write(next, resign));
        long[] id = new long[1];
        // Commit the game, rating and removal of the resumable match together.
        store.transaction(db -> {
            String[] match = {prior.skill(), prior.moves()};
            if (db.delete("match_state", "slot=1 AND skill=? AND moves=?", match) != ONE_ROW)
                throw new IllegalStateException("Match already finished");
            if (autoSave.getAsBoolean()) {
                id[0] = LibraryRows.insert(db, entry, entry.title());
                db.execSQL("UPDATE library SET uid=(SELECT token FROM sync_match) || ? WHERE id=?",
                        new Object[]{SyncRecord.hash(next.moves() + resign), id[0]});
            }
            db.execSQL("UPDATE sync_match SET moves=?,ended=?,archive=coalesce((SELECT uid FROM library WHERE id=?),'')",
                    new Object[]{next.moves(), resign ? 2 : 1, id[0]});
            if (next.rated()) {
                Rating after = next.finish(resign);
                db.execSQL("UPDATE ratings SET points=?, games=? WHERE skill=?",
                        new Object[]{after.points(), after.games(), next.skill()});
            }
        });
        store.settings.remember(next);
        Library.Item item = new Library.Item(id[0], entry.title(), true, entry.raw(), entry.fen(), 0,
                Collections.emptyList(), LibraryEntry.moveCount(entry.key()));
        return new Update(next, result, Optional.of(item));
    }
}
