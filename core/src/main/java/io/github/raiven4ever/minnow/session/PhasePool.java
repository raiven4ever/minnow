package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GameLine;
import io.github.raiven4ever.minnow.chess.GamePhase;
import java.util.ArrayList;
import java.util.List;

/** Local managed Library membership. Inactive rows retain selection and retirement history. */
final class PhasePool {
    enum Origin { GENERATED, PLAYER, MANUAL }
    record Entry(String key, String fen, Origin origin, int score, long played, int wins, int failures) {
        static Entry read(Cursor c) {
            return new Entry(c.getString(0), c.getString(1), Origin.valueOf(c.getString(2)), c.getInt(3),
                    c.getLong(4), c.getInt(5), c.getInt(6));
        }

        int weight(int age) {
            return (played == 0 ? 12 : 1 + Math.min(age, 8)) + Math.min(failures, 4) * 3;
        }
    }

    private static final String ACTIVE = " FROM phase_positions WHERE phase=? AND active=1 ";
    private final Database db;
    final GamePhase phase;
    final PoolRules rules;
    private final String[] args;
    private final String recipe;


    PhasePool(Database db, GamePhase phase, PoolRules rules, String recipe) {
        this.recipe = recipe;
        if (phase == GamePhase.OPENING) throw new IllegalArgumentException("Opening uses the starting board.");
        this.db = db;
        this.phase = phase;
        this.rules = rules;
        args = new String[]{phase.name()};
    }

    boolean locked() {
        return DatabaseUtils.longForQuery(db, "SELECT locked FROM phase_pools WHERE phase=?", args) != 0;
    }

    void lock(boolean value) {
        db.execSQL("UPDATE phase_pools SET locked=? WHERE phase=?", value ? 1 : 0, phase.name());
    }

    private void requireUnlocked() {
        if (locked()) throw new IllegalArgumentException("Unlock this collection first.");
    }

    void remove(String identity) {
        requireUnlocked();
        db.execSQL("UPDATE phase_positions SET active=0 WHERE phase=? AND identity=?", phase.name(), identity);
    }

    int automatic() {
        return (int) DatabaseUtils.longForQuery(db, "SELECT count(*)" + ACTIVE + "AND origin<>'MANUAL'", args);
    }

    boolean needsMaterial() {
        long count = DatabaseUtils.longForQuery(db, "SELECT count(*)" + ACTIVE + "AND recipe=?", new String[]{phase.name(), recipe});
        long requested = DatabaseUtils.longForQuery(db, "SELECT requested FROM phase_pools WHERE phase=?", args);
        return (count < rules.minimum() || requested > 0) && automatic() < rules.maximum();
    }

    boolean admit(Chess board, Origin origin, int cp) {
        if (origin == Origin.MANUAL) requireUnlocked();
        if (GamePhase.classify(board) != phase || board.outcome() != null) return false;
        String identity = PoolSchema.key(board);
        if (origin == Origin.MANUAL) {
            db.execSQL("UPDATE phase_positions SET active=1,origin='MANUAL',recipe='',fen=?,cp=?,history=NULL WHERE identity=?",
                    board.fen(), cp, identity);
            if (DatabaseUtils.changed(db)) return true;
        } else if (automatic() >= rules.maximum() || Math.abs(cp) > rules.cap()) return false;
        db.execSQL("INSERT OR IGNORE INTO phase_positions(identity,phase,fen,origin,cp,recipe,history) VALUES(?,?,?,?,?,?,?)",
                identity, phase.name(), board.fen(), origin.name(), cp, recipe, GameLine.pack(board));
        if (!DatabaseUtils.changed(db)) return false;
        db.execSQL("UPDATE phase_pools SET requested=max(0,requested-1) WHERE phase=?", phase.name());
        return true;
    }


    List<Entry> entries(boolean matching) {
        var rows = new ArrayList<Entry>();
        String column = matching ? "coalesce(history,fen)" : "fen";
        String sql = "SELECT identity," + column + ",origin,cp,played,wins,failures" + ACTIVE
                + (matching ? "AND recipe=? " : "") + "ORDER BY played DESC,identity";
        try (Cursor c = db.rawQuery(sql, matching ? new String[]{phase.name(), recipe} : args)) {
            while (c.moveToNext()) rows.add(Entry.read(c));
        }
        return rows;
    }

    void markPlayed(Entry chosen) {
        db.execSQL("UPDATE phase_positions SET played=(SELECT max(played)+1 FROM phase_positions) WHERE identity=?",
                chosen.key());
    }

    void record(String identity, boolean success) {
        if (!success) {
            db.execSQL("UPDATE phase_positions SET failures=failures+1 WHERE identity=?", identity);
            return;
        }
        db.execSQL("UPDATE phase_positions SET wins=wins+1, active=CASE WHEN origin<>'MANUAL' AND wins+1>=? "
                + "THEN 0 ELSE active END WHERE identity=?", rules.retirement(), identity);
        db.execSQL("UPDATE phase_pools SET requested=min(?,requested+?) WHERE phase=?",
                rules.maximum(), rules.fresh(), phase.name());
    }
}
