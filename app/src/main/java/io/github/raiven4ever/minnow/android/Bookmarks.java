package io.github.raiven4ever.minnow.android;

import android.database.Cursor;
import io.github.raiven4ever.minnow.chess.OpeningLines;
import io.github.raiven4ever.minnow.chess.Pgn;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;

public final class Bookmarks {
    public record Link(long item, int ply, boolean opening, boolean favorite, boolean pinned, String title, String line,
                       String fen, boolean game) {
        public String label() {
            if (opening) return fen.contains(" w ") ? "Opening · White to move" : "Opening · Black to move";
            if (game) return "Game · PGN";
            return fen.contains(" w ") ? "Position · White to move" : "Position · Black to move";
        }

        public Link toggle(boolean manual) {
            return new Link(item, ply, opening, manual ? favorite : !favorite, manual ? !pinned : pinned,
                    title, line, fen, game);
        }
    }
    private final Practice host;
    Bookmarks(Practice host) { this.host = host; }

    public boolean isManual() {
        return host.parent.context.getSharedPreferences("home", 0).getBoolean("manual", false);
    }

    public boolean isShowLastPlayed() {
        return host.parent.context.getSharedPreferences("home", 0).getBoolean("show_last_played", true);
    }

    static List<Link> read(SQLiteDatabase db) {
        List<Link> links = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT s.*,l.title,l.fen,l.game,l.raw FROM shortcuts s JOIN library l ON l.id=s.item "
                + "WHERE l.deleted=0 ORDER BY l.title,ply", null)) {
            while (c.moveToNext()) links.add(row(c));
        }
        return links;
    }

    private static Link row(Cursor c) {
        if (c.getInt(2) != 0 && c.getInt(8) != 0) {
            int ply = c.getInt(1);
            Pgn game = new Pgn(c.getString(9));
            for (OpeningLines.Line variation : new OpeningLines(game).getLines()) {
                if (variation.key().equals(c.getString(5)) && ply >= 0 && ply < variation.boards().size())
                    return new Link(c.getLong(0), ply, true, c.getInt(3) != 0, c.getInt(4) != 0,
                            game.opening.isEmpty() ? c.getString(6) : game.opening, variation.key(), variation.boards().get(ply).fen(), true);
            }
        }
        return new Link(c.getLong(0), c.getInt(1), c.getInt(2) != 0, c.getInt(3) != 0,
                c.getInt(4) != 0, c.getString(6), c.getString(5), c.getString(7), c.getInt(8) != 0);
    }

    public List<Link> available() {
        List<Link> all = new ArrayList<>(host.links);
        for (Library.Item item : host.routes.getItems()) {
            if (item.deleted() == 0 && host.links.stream().noneMatch(l -> l.item == item.id() && !l.opening))
                all.add(new Link(item.id(), 0, false, false, false, item.title(), "", item.fen(), item.game()));
        }
        return all;
    }

    public void save(boolean manual, boolean showLastPlayed, List<Link> entries) {
        host.work(() -> {
            host.store.transaction(db -> {
                for (Link l : entries) if (l.favorite || l.pinned || host.links.contains(l))
                    write(db, l, l.favorite, l.pinned);
            });
            return manual;
        }, selected -> {
            host.parent.context.getSharedPreferences("home", 0).edit().putBoolean("manual", selected)
                    .putBoolean("show_last_played", showLastPlayed).apply();
            host.parent.home("");
        });
    }

    private static void write(SQLiteDatabase db, Link link, boolean favorite, boolean pinned) {
        db.execSQL("INSERT OR REPLACE INTO shortcuts VALUES(?,?,?,?,?,?)",
                new Object[]{link.item(),link.ply(),link.opening(),favorite,pinned,link.line()});
    }

    public void change(Link link, boolean favorite, boolean pinned) {
        host.work(() -> {
            SQLiteDatabase db = host.store.getWritableDatabase();
            write(db, link, favorite, pinned);
            return read(db);
        }, links -> { host.links = links; host.emit(); });
    }

    public void edit(long item, boolean opening, int ply, String line) {
        host.work(() -> {
            Library.Item found = host.library.load().items().stream()
                    .filter(entry -> entry.id() == item && entry.deleted() == 0).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("This item is unavailable."));
            return new SetupSource(found, opening, ply, line);
        }, host.editor::begin);
    }

    public record SetupSource(Library.Item item, boolean opening, int ply, String line) {}
}
