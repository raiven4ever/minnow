package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.session.LibraryController.Screen;
import java.util.*;

final class LibraryApi {
    private static final String FEN = "fen";
    private final Bindings sdk;
    LibraryApi(Bindings sdk) {
        this.sdk = sdk;
        var library = sdk.practice.parent.library;
        var practice = sdk.practice;
        sdk.command("library.load", a -> library.open(0));
        sdk.command("library.open", a -> {
            practice.parent.page(new TrainingController.Loading("Library"));
            library.open(a.id(1));
        });
        sdk.command("library.close", a -> library.close());
        sdk.command("library.resume", a -> library.resumeScreen());
        sdk.command("library.closeItem", a -> library.show(0));
        sdk.command("library.show", a -> library.show(a.id(1)));
        sdk.query("library.current", a -> item(data().find(screen().opened())));
        sdk.query("library.query", a -> String.join(",", data().query(a.text(1), a.text(2), a.text(3), a.text(4), a.text(5))));
        sdk.query("library.fetch", a -> map(ids(a), id -> item(data().find(id))));
        sdk.query("library.folders", a -> map(screen().data().collections(), name -> dict("name", name,
                "count", data().items().stream().filter(i -> i.deleted() == 0 && i.collections().contains(name)).count())));
        sdk.query("library.trashCount", a -> data().items().stream().filter(i -> i.deleted() > 0).count());
        sdk.command("library.analyze", a -> library.analyze(data().find(a.id(1))));
        sdk.query("library.setup", a -> data().setups().getOrDefault(a.id(1), Map.of()));
        sdk.command("library.survive", a -> {
            var setup = ExerciseSetup.parse(a.text(2), a.text(3));
            long id = a.id(1);
            String resume = data().setups().getOrDefault(id, Map.of()).get("resume");
            boolean white = resume != null && "RANDOM".equals(a.text(2)) ? "WHITE".equals(resume) : setup.color().choose();
            practice.parent.startItem(data().find(id), white, setup);
        });
        imports(library.imports);
        actions(library);
        bookmarks(practice.stars);
    }

    private Screen screen() { return (Screen) sdk.state; }
    Library.Data data() {
        return sdk.state instanceof Screen s ? s.data() : sdk.practice.catalog;
    }

    static Object item(Library.Item item) {
        return item == null ? null : dict("id", Long.toString(item.id()), "title", item.title(),
                "side", item.side(), "result", item.result(), "deleted", item.deleted() > 0, "game", item.game(), "collections", item.collections(),
                "raw", item.raw(), FEN, item.fen(), "description", Screen.describe(item));
    }

    private void imports(LibraryController.Imports imports) {
        sdk.command("library.queueImport", a -> {
            if (a.text(1) == null) imports.start();
            else imports.start(sdk.document.apply(a.text(1)));
        });
        sdk.query("library.importRequested", a -> imports.consume());
        sdk.query("library.input", a -> screen().input().isEmpty() ? null : screen().input());
        sdk.command("library.read", a -> imports.read(sdk.document.apply(a.text(1))));
        sdk.command("library.clearInput", a -> imports.clearInput());
        sdk.query("library.incomplete", a -> a.text(1).trim().split("\\s+").length < 6);
        sdk.query("library.preview", a -> {
            String fen = Screen.preview(a.flag(1), a.text(2));
            return fen.isEmpty() ? null : dict(FEN, fen, "white", Chess.parse(fen).isWhiteToMove());
        });
        sdk.command("library.save", a -> imports.save(a.flag(1), a.text(2), a.text(3), a.text(4),
                LibraryController.ImportMode.valueOf(a.text(5).toUpperCase(Locale.ROOT)), a.text(6)));
        sdk.query("library.duplicate", a -> item(data().find(screen().match())));
    }

    private void actions(LibraryController library) {
        sdk.command("library.create", a -> library.update(db -> db.create(a.text(1)), 0));
        sdk.command("library.rename", a -> library.update(db -> db.rename(a.id(1), a.text(2)), a.id(1)));
        sdk.command("library.move", a -> library.update(db -> db.move(ids(a), a.text(2), a.text(3)), 0));
        sdk.command("library.remove", a -> library.update(db -> db.remove(ids(a), a.text(2)), 0));
        sdk.command("library.trash", a -> library.update(db -> db.trash(ids(a)), 0));
        sdk.command("library.restore", a -> library.update(db -> db.restore(ids(a)), 0));
    }

    static List<Long> ids(Args a) { return map(a.list(1), id -> Long.valueOf((String) id)); }

    private void bookmarks(Bookmarks stars) {
        sdk.query("library.preferences", a -> dict("manual", stars.isManual(), "recent", stars.isShowLastPlayed()));
        sdk.query("library.bookmarks", a -> map(sdk.practice.links, LibraryApi::link));
        sdk.query("library.available", a -> map(stars.available(), LibraryApi::link));
        sdk.command("library.mark", a -> stars.change(link(a.object(1)), a.flag(2), a.flag(3)));
        sdk.command("library.saveBookmarks", a -> {
            var saved = sdk.deliver;
            stars.save(a.object(1).flag("manual"), a.object(1).flag("recent"),
                    map(a.list(2), value -> link(new Args((Map<?, ?>) value))), () -> saved.accept(a.n(3), null));
        });
    }

    static Object link(Bookmarks.Link b) {
        return dict("item", Long.toString(b.item()), "ply", b.ply(), "opening", b.opening(), "favorite", b.favorite(),
                "pinned", b.pinned(), "title", b.title(), "line", b.line(), FEN, b.fen(), "game", b.game(), "label", b.label());
    }
    private static Bookmarks.Link link(Args b) {
        return new Bookmarks.Link(b.id("item"), b.n("ply"), b.flag("opening"), b.flag("favorite"), b.flag("pinned"),
                b.text("title"), b.text("line"), b.text(FEN), b.flag("game"));
    }
}
