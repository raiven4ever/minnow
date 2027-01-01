package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.chess.LibraryEntry;
import io.github.raiven4ever.minnow.engine.Evaluation.Grade;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.EnumSet;
import java.util.Set;

/** Enroll synchronously on the database worker before a graded move advances. */
final class Mistakes {
    static final String ENABLED = "autoRecall";
    static final Set<Grade> GRADES = java.util.Collections.unmodifiableSet(
            EnumSet.of(Grade.Inaccuracy, Grade.Mistake, Grade.Blunder));
    private final Store store;
    private final Preferences options;
    private final java.util.Map<String,String> status = new java.util.concurrent.ConcurrentHashMap<>();

    Mistakes(Store store, Preferences options) {
        this.store = store;
        this.options = options;
    }

    static void install(Database db) {
        db.execSQL("CREATE TABLE enrollment(identity TEXT PRIMARY KEY,fen TEXT,history TEXT,failed INTEGER DEFAULT 0,"
                + "retry INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE card_context(identity TEXT PRIMARY KEY,history TEXT)");
        db.execSQL("CREATE TRIGGER forget_context AFTER DELETE ON cards BEGIN "
                + "DELETE FROM card_context WHERE identity=old.identity; END");
    }

    static String key(Chess board) { return LibraryEntry.parse(false, board.fen()).key(); }

    boolean accepts(Grade grade) {
        return GRADES.contains(grade) && options.getBoolean(ENABLED, true)
                && options.getBoolean(ENABLED + grade, true);
    }

    static void live(Database db) {
        db.execSQL("ALTER TABLE cards ADD COLUMN origin TEXT DEFAULT ''");
        db.execSQL("UPDATE cards SET answer='' WHERE answer<>''");
        db.execSQL("INSERT OR IGNORE INTO cards(identity,fen,bottom,answer) "
                + "SELECT identity,fen,instr(fen,' w ')>0,'' FROM enrollment");
        db.execSQL("INSERT OR IGNORE INTO card_context SELECT identity,history FROM enrollment WHERE history<>''");
        db.execSQL("DROP TABLE enrollment");
        db.execSQL("ALTER TABLE card_context ADD COLUMN opening TEXT DEFAULT ''");
    }

    void capture(Chess before, Grade grade, GamePhase mode) {
        if (!accepts(grade) || before.outcome() != null) return;
        String origin = (mode == null ? GamePhase.classify(before) : mode).name();
        var deck = new DeckStore(store);
        store.transaction(db -> deck.insert(db, before, 0, origin, new AnalysisSession(before).notation(),
                io.github.raiven4ever.minnow.chess.Openings.identify(before)));
        status.put(key(before), "added");
    }

    void refresh(Chess board) {
        String identity = key(board);
        if (new DeckStore(store).linked(identity, 0)) status.put(identity, "added");
        else status.remove(identity);
    }

    String state(Chess board) { return status.getOrDefault(key(board), ""); }
}
