package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;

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

    static String key(Chess board) {
        String fen = board.fen();
        return fen.substring(0, fen.lastIndexOf(' ', fen.lastIndexOf(' ') - 1));
    }
}
