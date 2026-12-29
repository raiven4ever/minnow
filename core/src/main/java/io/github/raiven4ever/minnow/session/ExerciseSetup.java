package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.training.Survival;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.math.BigInteger;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Evaluation;

/** Settings belong to one queue entry (game and side, or one saved position). */
record ExerciseSetup(Survival.Color color, String target) {
    static void install(Database db) {
        db.execSQL("ALTER TABLE games ADD COLUMN customTarget TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE games ADD COLUMN colorChoice TEXT");
    }

    static ExerciseSetup parse(String color, String value) {
        if (!value.isEmpty() && !valid(value)) throw new IllegalArgumentException("Enter a positive streak target.");
        return new ExerciseSetup(Survival.Color.valueOf(color), value.isEmpty() ? "" : new BigInteger(value).toString());
    }

    static boolean valid(String value) { return value.matches("0*[1-9][0-9]*"); }

    private static Map<String,String> fields(long key) { return new ConcurrentHashMap<>(); }

    static Map<Long,Map<String,String>> load(Database db) {
        Map<Long,Map<String,String>> result = new ConcurrentHashMap<>();
        try (Cursor c = db.rawQuery("SELECT item,white,customTarget,colorChoice,pgn IS NULL, "
                + "EXISTS(SELECT 1 FROM exercises e WHERE e.game=games.id AND e.outcome IS NULL) "
                + "FROM games ORDER BY id", null)) {
            while (c.moveToNext()) {
                var fields = result.computeIfAbsent(c.getLong(0), ExerciseSetup::fields);
                String side = c.getInt(1) == 1 ? "WHITE" : "BLACK";
                String choice = c.isNull(3) ? side : c.getString(3);
                fields.put("color", choice);
                fields.put("assigned", side);
                if (c.getInt(5) != 0 && "RANDOM".equals(choice)) fields.put("resume", side);
                fields.put(c.getInt(4) == 1 ? "position" : side, c.getString(2));
            }
        }
        result.replaceAll((item, values) -> Map.copyOf(values));
        return result;
    }

    static Survival restore(Cursor c, Chess start, Chess current, double window, long target) {
        boolean white = c.getInt(12) == 1;
        BigInteger custom = c.getString(13).isEmpty() ? BigInteger.ZERO : new BigInteger(c.getString(13));
        var choice = c.isNull(14) ? Survival.Practice.standard(white).preference() : Survival.Color.valueOf(c.getString(14));
        return new Survival(c.getLong(0), start, current, target, c.getLong(5), window,
                c.getString(6), c.getString(7), c.isNull(8) ? null : Evaluation.Grade.valueOf(c.getString(8)),
                c.getDouble(9), c.isNull(10) ? null : current.resolve(c.getString(10)), null,
                new Survival.Practice(white, choice, null, custom));
    }

    void apply(Database db, long item, boolean white) {
        String where = "item=? AND (pgn IS NULL OR white=?)";
        int side = white ? 1 : 0;
        // A different human side cannot inherit a line played from the other perspective.
        db.execSQL("UPDATE exercises SET streak=0,line='',attempted=NULL,grade=NULL,accuracy=NULL,"
                + "recommendation=NULL WHERE outcome IS NULL AND game IN "
                + "(SELECT id FROM games WHERE item=? AND pgn IS NULL AND white<>?)", item, side);
        db.execSQL("UPDATE games SET customTarget=?,colorChoice=?,white=? WHERE " + where,
                target, color.name(), side, item, side);
    }
}
