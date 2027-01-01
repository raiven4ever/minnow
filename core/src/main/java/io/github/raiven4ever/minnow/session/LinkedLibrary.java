package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.PlayerIdentity;
import java.util.*;

final class LinkedLibrary {
    static final String PREFIX = "Linked · ";
    private static final int SIZE = 24;
    private final Store store;
    private final Database db;
    private final LinkRefresh refresh;

    LinkedLibrary(Store store, LinkRefresh refresh) {
        this.store = store;
        this.db = store.getWritableDatabase();
        this.refresh = refresh;
    }

    static Object collections(Database db) {
        var names = new ArrayList<>(LibraryRows.names(db));
        var keys = new java.util.concurrent.ConcurrentHashMap<String,String>();
        try (var rows = db.rawQuery("SELECT id,name FROM links ORDER BY name COLLATE NOCASE", null)) {
            while (rows.moveToNext()) {
                String title = PREFIX + rows.getString(1);
                if (names.contains(title)) title = String.format(Locale.ROOT, "%s (%d)", title, rows.getLong(0));
                names.add(title);
                keys.put(title, Long.toString(rows.getLong(0)));
            }
        }
        return dict("names", names, "keys", keys);
    }

    private List<Object> links() {
        List<Object> result = new ArrayList<>();
        try (var c = db.rawQuery("SELECT l.id,l.name,l.kind,l.address,l.updated,l.status,l.hours,count(g.id) "
                + "FROM links l LEFT JOIN link_games g ON g.link=l.id AND g.present=1 AND g.hidden=0 "
                + "GROUP BY l.id ORDER BY l.name COLLATE NOCASE", null)) {
            while (c.moveToNext()) {
                long id = c.getLong(0);
                result.add(dict("id", Long.toString(id), "name", c.getString(1), "kind", c.getString(2),
                        "address", c.getString(3), "updated", c.getLong(4), "status", c.getString(5),
                        "hours", c.getInt(6), "count", c.getInt(7), "busy", refresh.current() == id));
            }
        }
        return result;
    }

    private long create(Args a) {
        String address = a.text("address").trim();
        if (address.isBlank()) throw new IllegalArgumentException("Choose a directory or enter a public source.");
        return db.insertRow("INSERT INTO links(name,kind,address,branch,folder,recursive) VALUES(?,?,?,?,?,?)",
                name(a), a.text("kind"), address, a.text("branch"), a.text("folder"), a.flag("recursive") ? 1 : 0);
    }

    private String name(Args a) {
        String name = a.text("name").trim();
        if (name.isEmpty() || DatabaseUtils.queryNumEntries(db, "links", "name=? COLLATE NOCASE AND id<>?",
                new String[]{name, a.text("id")}) != 0) throw new IllegalArgumentException("Choose a unique local name.");
        return name;
    }

    Object change(Args a) {
        long id = a.id("id");
        String action = a.text("action");
        id = switch (action) {
            case "create" -> create(a);
            case "clear" -> clear(id, false);
            case "remove" -> clear(id, true);
            default -> id;
        };
        update(a, action, id);
        return dict("links", links(), "id", Long.toString(id), "busy", refresh.current() != 0,
                "rows", id == 0 ? List.of() : page(id, a));
    }

    private long clear(long id, boolean remove) {
        if (refresh.current() == id) refresh.cancel();
        store.transaction(d -> LinkCache.clear(d, id, remove));
        return remove ? 0 : id;
    }

    private void update(Args a, String action, long id) {
        switch (action) {
            case "create", "refresh" -> refresh.start(id);
            case "cancel" -> refresh.cancel();
            case "rename" -> db.execSQL("UPDATE links SET name=? WHERE id=?", name(a), id);
            case "frequency" -> db.execSQL("UPDATE links SET hours=? WHERE id=?", a.n("hours"), id);
            case "hide" -> db.execSQL("UPDATE link_games SET hidden=1-hidden WHERE link=? AND id=?", id, a.id("game"));
            case "auto" -> automatic();
            default -> { /* Read cached status. */ }
        }
    }

    private void automatic() {
        if (refresh.current() != 0) return;
        try (var c = db.rawQuery("SELECT id,kind FROM links WHERE hours>0 AND updated+hours*3600000<? ORDER BY updated",
                new String[]{Long.toString(System.currentTimeMillis())})) {
            while (c.moveToNext()) {
                if (refresh.available(c.getString(1))) {
                    refresh.start(c.getLong(0));
                    return;
                }
            }
        }
    }

    private List<Object> page(long id, Args a) {
        var rules = PlayerIdentity.rules(CatalogApi.read(store.workspace, "identities"));
        String order = "Name".equals(a.text("order")) ? "title COLLATE NOCASE,id" : "stamp DESC,id DESC";
        String filter = a.text("filter");
        int offset = a.n("offset");
        String query = "SELECT id,title,raw,stamp,fen,moves FROM link_games WHERE link=? AND present=1 AND hidden=? "
                + "AND instr(lower(title),lower(?))>0 ORDER BY " + order
                + (filter.isEmpty() ? " LIMIT " + (SIZE + 1) + " OFFSET " + Math.max(0, offset) : "");
        String[] args = {Long.toString(id), a.flag("hidden") ? "1" : "0", a.text("query")};
        try (var c = db.rawQuery(query, args)) {
            return collect(c, rules, filter, filter.isEmpty() ? 0 : offset);
        }
    }

    private static List<Object> collect(Cursor c, List<PlayerIdentity> rules, String filter, int offset) {
        var rows = new ArrayList<Object>();
        while (c.moveToNext() && rows.size() <= SIZE) {
            var tags = PlayerIdentity.headers(c.getString(2));
            String side = PlayerIdentity.identify(tags, rules);
            String outcome = tags.resultFor(side);
            if (!filter.isEmpty() && !filter.equals(side) && !filter.equals(outcome)) continue;
            if (offset > 0) {
                offset--;
                continue;
            }
            rows.add(dict("id", Long.toString(c.getLong(0)), "title", c.getString(1),
                    "fen", c.getString(4), "raw", c.getString(2), "game", true,
                    "description", c.getInt(5) + (c.getInt(5) == 1 ? " move" : " moves")
                            + " · " + (c.getString(3) + " " + side + " " + outcome).trim()));
        }
        return rows;
    }
}
