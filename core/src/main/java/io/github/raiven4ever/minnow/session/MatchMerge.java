package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.training.*;
import java.util.List;

final class MatchMerge {
    private static final String OPEN = "0";
    private static final String YES = "1";
    private MatchMerge() {}

    static void accept(Database db, SyncRecord old, SyncRecord latest) {
        List<String> values = latest.values();
        if (old != null && !old.deleted() && diverged(old.values(), values)) archive(db, old);
        db.execSQL("DELETE FROM match_state");
        if (OPEN.equals(values.get(11))) {
            db.execSQL("INSERT INTO match_state VALUES(1,?,?,?,?,?,?,?,?,?)", values.subList(2,11).toArray());
            if (YES.equals(values.get(8))) db.execSQL("INSERT OR REPLACE INTO ratings VALUES(?,?,?)",
                    new Object[]{values.get(2), values.get(9), values.get(10)});
        }
    }

    // A later unfinished line supersedes a result sent by the other device.
    static void reconcileRating(Database db) {
        db.execSQL("UPDATE ratings SET points=(SELECT points FROM sync_match),games=(SELECT games FROM sync_match) "
                + "WHERE skill IN (SELECT skill FROM sync_match WHERE ended=0 AND rated=1)");
    }

    private static boolean diverged(List<String> old, List<String> latest) {
        if (!old.get(1).equals(latest.get(1))) return OPEN.equals(old.get(11));
        if (!OPEN.equals(old.get(11))) return !old.get(5).equals(latest.get(5)) || !old.get(11).equals(latest.get(11));
        return !old.get(5).isEmpty() && !(latest.get(5) + " ").startsWith(old.get(5) + " ");
    }

    private static void archive(Database db, SyncRecord row) {
        List<String> v = row.values();
        if (!v.get(12).isEmpty()) {
            db.execSQL("UPDATE library SET title=title || ' (unrated copy)' WHERE uid=?",
                    new Object[]{v.get(12)});
            return;
        }
        Chess board = Chess.parse(v.get(4));
        if (!v.get(5).isEmpty()) for (String move : v.get(5).split(" ")) board = board.play(board.resolve(move));
        Match game = new Match(v.get(2),v.get(3),v.get(4),v.get(5), Bot.parse(v.get(6)), YES.equals(v.get(7)),
                false, new Rating(Double.parseDouble(v.get(9)), Integer.parseInt(v.get(10))), board);
        LibraryEntry copy = LibraryEntry.parse(true, MatchPgn.write(game, "2".equals(v.get(11))));
        String uid = "fork-" + row.fingerprint();
        if (DatabaseUtils.longForQuery(db, "SELECT count(*) FROM library WHERE uid=?", new String[]{uid}) == 0) {
            long id = LibraryRows.insert(db, copy, copy.title() + " (unrated copy)");
            db.execSQL("UPDATE library SET uid=? WHERE id=?", new Object[]{uid, id});
        }
    }
}
