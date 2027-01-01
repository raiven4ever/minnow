package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class LinkCache {
    private LinkCache() {}
    static void install(Database db) {
        db.execSQL("CREATE TABLE links(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT,kind TEXT,address TEXT,branch TEXT,"
                + "folder TEXT,recursive INTEGER,updated INTEGER DEFAULT 0,status TEXT DEFAULT '',hours INTEGER DEFAULT 24,full INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE link_files(link INTEGER,path TEXT,version TEXT,PRIMARY KEY(link,path))");
        db.execSQL("CREATE TABLE link_games(id INTEGER PRIMARY KEY AUTOINCREMENT,link INTEGER,uid TEXT,path TEXT,raw TEXT,title TEXT,"
                + "fen TEXT,moves INTEGER,stamp TEXT,hidden INTEGER DEFAULT 0,present INTEGER DEFAULT 1,UNIQUE(link,uid))");
        db.execSQL("CREATE INDEX link_browse ON link_games(link,present,hidden,stamp)");
        db.execSQL("CREATE TABLE link_stage(uid TEXT PRIMARY KEY,path TEXT,raw TEXT,title TEXT,fen TEXT,moves INTEGER,stamp TEXT)");
    }

    record Row(String uid, String path, String raw, String title, String fen, int moves, String stamp) {
        static Row parse(String path, String raw) {
            var fields = PlayerIdentity.headers(raw);
            var game = new Pgn(Document.checked(raw));
            var entry = LibraryEntry.from(game);
            String uid = fields.link();
            if (uid.isBlank() && fields.site().startsWith("https://lichess.org/")) uid = fields.site();
            if (uid.isBlank()) uid = path + "\n" + game.key(true) + "\n" + entry.key();
            return new Row(uid, path, raw, entry.title(), entry.fen(), LibraryEntry.moveCount(entry.key()),
                    fields.date() + " " + fields.time());
        }
    }

    record Link(UUID request, long id, PublicGames.Source source, long since, boolean full, Map<String,String> versions) {}

    static Link begin(Database db, long id) {
        var known = new ConcurrentHashMap<String,String>();
        String[] args = { Long.toString(id) };
        db.execSQL("DELETE FROM link_stage");
        try (var c = db.rawQuery("SELECT path,version FROM link_files WHERE link=?", args)) {
            while (c.moveToNext()) known.put(c.getString(0), c.getString(1));
        }
        try (var c = db.rawQuery("SELECT kind,address,branch,folder,recursive,updated,full FROM links WHERE id=?", args)) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("Link removed.");
            var source = new PublicGames.Source(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4) != 0);
            boolean full = System.currentTimeMillis() - c.getLong(6) > java.util.concurrent.TimeUnit.DAYS.toMillis(7);
            return new Link(UUID.randomUUID(), id, source, full ? 0 : Math.max(0, c.getLong(5) - 86_400_000), full, known);
        }
    }

    static void stage(Database db, List<Row> batch) {
        try (var statement = db.compileStatement("INSERT OR REPLACE INTO link_stage VALUES(?,?,?,?,?,?,?)")) {
            for (var row : batch) statement.execute(row.uid, row.path, row.raw, row.title, row.fen, row.moves, row.stamp);
        }
    }

    static void finish(Database db, Link link, Map<String,String> versions, Set<String> keep, long start, String message) {
        long id = link.id;
        for (String path : link.versions.keySet()) {
            if (!keep.contains(path))
                db.execSQL("UPDATE link_games SET present=0 WHERE link=? AND path=?", id, path);
        }
        db.execSQL("DELETE FROM link_files WHERE link=?", id);
        versions.forEach((path, version) -> db.execSQL("INSERT INTO link_files VALUES(?,?,?)", id, path, version));
        db.execSQL("DELETE FROM unsuitable WHERE game IN (SELECT -id FROM link_games WHERE link=? "
                + "AND uid IN (SELECT uid FROM link_stage))", id);
        // Preserve row IDs and visibility across revisions and reappearance, including on old SQLite versions.
        db.execSQL("INSERT OR REPLACE INTO link_games(id,link,uid,path,raw,title,fen,moves,stamp,hidden,present) "
                + "SELECT g.id,?,s.uid,s.path,s.raw,s.title,s.fen,s.moves,s.stamp,coalesce(g.hidden,0),1 "
                + "FROM link_stage s LEFT JOIN link_games g ON g.link=? AND g.uid=s.uid", id, id);
        db.execSQL("DELETE FROM link_stage");
        db.execSQL("UPDATE links SET updated=?,status=?,full=CASE WHEN ?=1 THEN ? ELSE full END WHERE id=?",
                start, message, link.full ? 1 : 0, start, id);
    }

    static void clear(Database db, long id, boolean remove) {
        db.execSQL("DELETE FROM link_files WHERE link=?", id);
        if (remove) {
            db.execSQL("DELETE FROM unsuitable WHERE game IN (SELECT -id FROM link_games WHERE link=?)", id);
            db.execSQL("DELETE FROM link_games WHERE link=?", id);
            db.execSQL("DELETE FROM links WHERE id=?", id);
        } else {
            db.execSQL("UPDATE link_games SET raw='',present=0 WHERE link=?", id);
            db.execSQL("UPDATE links SET updated=0,full=0,status='Cache cleared' WHERE id=?", id);
        }
    }

    static Library.Item item(Database db, long id, List<PlayerIdentity> rules) {
        try (var c = db.rawQuery("SELECT title,raw,fen,moves FROM link_games WHERE id=? AND present=1",
                new String[]{Long.toString(id)})) {
            if (!c.moveToFirst()) throw new IllegalArgumentException("Game no longer cached.");
            return new Library.Item(-id, c.getString(0), true, c.getString(1), c.getString(2), 0, List.of(), c.getInt(3)).personalize(rules);
        }
    }
}
