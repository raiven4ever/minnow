package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.chess.PlayerIdentity;
import java.util.ArrayList;
import java.util.List;

final class GameSources {
    private GameSources() {}

    static void choose(Database db, long id, String side) {
        String selected = switch (side) {
            case "WHITE", "BLACK" -> side;
            case "NEITHER" -> "";
            default -> throw new IllegalArgumentException("Choose White, Black or Neither.");
        };
        db.execSQL("INSERT OR REPLACE INTO player_choices VALUES(?,?)", id, selected);
    }

    static java.util.Map<Long,String> choices(Database db) {
        var result = new java.util.concurrent.ConcurrentHashMap<Long,String>();
        try (var c = db.rawQuery("SELECT item,side FROM player_choices", null)) {
            while (c.moveToNext()) result.put(c.getLong(0), c.getString(1));
        }
        return result;
    }

    static List<GamePractice.Candidate> list(Store store, String collection, String link, GamePhase phase) {
        var db = store.getReadableDatabase();
        var identities = PlayerIdentity.rules(CatalogApi.read(store.workspace, "identities"));
        if (link != null && !link.isEmpty()) {
            String query = "SELECT -g.id,g.raw,coalesce(p.played,0),NULL FROM link_games g JOIN links l ON g.link=l.id "
                    + "LEFT JOIN practiced p ON p.game=cast(-g.id AS TEXT) AND p.phase=? "
                    + "WHERE l.id=? AND g.hidden=0 AND g.present=1";
            var result = new ArrayList<GamePractice.Candidate>();
            try (var rows = db.rawQuery(query, new String[]{phase.name(), link})) {
                while (rows.moveToNext()) result.add(candidate(rows, identities));
            }
            return result;
        }
        String sql = "SELECT l.id,l.raw,coalesce(p.played,0),s.side FROM library l LEFT JOIN player_choices s ON s.item=l.id LEFT JOIN practiced p "
                + "ON p.game=cast(l.id AS TEXT) AND p.phase=? WHERE l.deleted=0 AND l.game=1 "
                + "AND (?='' OR l.id IN (SELECT item FROM memberships WHERE name=?))";
        var candidates = new ArrayList<GamePractice.Candidate>();
        try (var c = db.rawQuery(sql, new String[]{phase.name(), collection, collection})) {
            while (c.moveToNext()) candidates.add(candidate(c, identities));
        }
        return candidates;
    }

    private static GamePractice.Candidate candidate(Cursor c, List<PlayerIdentity> identities) {
        var game = PlayerIdentity.headers(c.getString(1));
        String date = game.date().matches("\\d{4}\\.\\d{2}\\.\\d{2}") ? game.date() + game.time() : "";
        return new GamePractice.Candidate(c.getLong(0), date, c.isNull(3) ? PlayerIdentity.identify(game, identities) : c.getString(3), c.getLong(2));
    }

    static java.util.Set<String> exclusions(Database db, GamePhase phase) {
        var keys = new java.util.HashSet<String>();
        try (var rows = db.rawQuery("SELECT criteria FROM unsuitable WHERE phase=?", new String[]{phase.name()})) {
            while (rows.moveToNext()) keys.add(rows.getString(0));
        }
        return keys;
    }

    static String read(Database db, long id) {
        if (id < 0) return DatabaseUtils.stringForQuery(db, "SELECT raw FROM link_games WHERE id=?", new String[]{Long.toString(-id)});
        return DatabaseUtils.stringForQuery(db, "SELECT raw FROM library WHERE id=?", new String[]{Long.toString(id)});
    }
}
