package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;

final class PoolSchema {
    private PoolSchema() {}

    static void install(Database db) {
        db.execSQL("CREATE TABLE phase_pools(phase TEXT PRIMARY KEY,locked INTEGER DEFAULT 1,requested INTEGER DEFAULT 0)");
        db.execSQL("INSERT INTO phase_pools(phase) VALUES('MIDDLEGAME'),('ENDGAME')");
        db.execSQL("CREATE TABLE phase_positions(identity TEXT PRIMARY KEY,phase TEXT,fen TEXT,origin TEXT,cp INTEGER,"
                + "active INTEGER DEFAULT 1,played INTEGER DEFAULT 0,wins INTEGER DEFAULT 0,failures INTEGER DEFAULT 0)");
        db.execSQL("CREATE INDEX phase_play ON phase_positions(phase,active,played)");
        db.execSQL("CREATE TABLE phase_candidates(identity TEXT PRIMARY KEY,phase TEXT,fen TEXT)");
    }

    // Park surplus automatic rows when limits shrink. Manual and removed rows stay untouched.
    static void reconcile(Database db, GamePhase phase, PoolRules rules) {
        db.execSQL("UPDATE phase_positions SET active=0 WHERE phase=? AND origin<>'MANUAL' AND wins>=?",
                phase.name(), rules.retirement());
        db.execSQL("UPDATE phase_positions SET active=CASE WHEN identity IN "
                + "(SELECT identity FROM phase_positions WHERE phase=? AND active<>0 AND origin<>'MANUAL' "
                + "AND abs(cp)<=? ORDER BY played DESC,rowid DESC LIMIT ?) THEN 1 ELSE 2 END "
                + "WHERE phase=? AND active<>0 AND origin<>'MANUAL'", phase.name(), rules.cap(),
                rules.maximum(), phase.name());
    }

    // Reuse compatible material first. Never evict manual positions or reactivate retired rows.
    static void prioritize(Database db, GamePhase phase, PoolRules rules, String recipe) {
        db.execSQL("UPDATE phase_positions SET active=CASE WHEN identity IN "
                + "(SELECT identity FROM phase_positions WHERE phase=? AND active<>0 AND origin<>'MANUAL' "
                + "AND abs(cp)<=? ORDER BY recipe=? DESC,active=1 DESC,played DESC,rowid DESC LIMIT ?) THEN 1 ELSE 2 END "
                + "WHERE phase=? AND active<>0 AND origin<>'MANUAL'", phase.name(), rules.cap(), recipe,
                rules.maximum(), phase.name());
    }

    static boolean reserve(Database db, GamePhase phase, String recipe) {
        db.execSQL("UPDATE phase_positions SET active=2 WHERE identity=(SELECT identity FROM phase_positions "
                + "WHERE phase=? AND active=1 AND origin='GENERATED' AND recipe<>? ORDER BY played,rowid LIMIT 1)",
                phase.name(), recipe);
        return DatabaseUtils.changed(db);
    }

    static String key(Chess board) {
        String fen = board.fen();
        return fen.substring(0, fen.lastIndexOf(' ', fen.lastIndexOf(' ') - 1));
    }
}
