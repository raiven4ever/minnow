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
        sdk.command("library.browse", a -> sdk.practice.parent.navigation.library());
        sdk.command("library.open", a -> practice.item(a.id(1)));
        sdk.command("library.leave", a -> library.home());
        sdk.command("library.closeItem", a -> library.show(0));
        sdk.command("library.show", a -> library.show(a.id(1)));
        sdk.query("library.current", a -> item(find(screen().opened())));
        sdk.query("library.items", a -> map(items(), LibraryApi::item));
        sdk.query("library.folders", a -> map(screen().data().collections(), name -> dict("name", name,
                "count", items().stream().filter(i -> i.deleted() == 0 && i.collections().contains(name)).count())));
        sdk.query("library.trashCount", a -> items().stream().filter(i -> i.deleted() > 0).count());
        sdk.query("library.description", a -> Screen.describe(find(a.id(1))));
        sdk.command("library.analyze", a -> library.analyze(find(a.id(1))));
        sdk.command("library.survive", a -> library.survive(find(a.id(1)), a.flag(2)));
        imports(library.imports);
        actions(library.items);
        bookmarks(practice.stars);
    }

    private Screen screen() { return (Screen) sdk.state; }
    List<Library.Item> items() {
        return sdk.state instanceof Screen s ? s.data().items() : sdk.practice.routes.getItems();
    }
    Library.Item find(long id) {
        return items().stream().filter(item -> item.id() == id).findFirst().orElse(null);
    }

    static Object item(Library.Item item) {
        return item == null ? null : dict("id", Long.toString(item.id()), "title", item.title(),
                "deleted", item.deleted() > 0, "game", item.game(), "collections", item.collections(),
                "raw", item.raw(), FEN, item.fen());
    }

    private void imports(LibraryController.Imports imports) {
        sdk.command("library.newImport", a -> {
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
        sdk.command("library.save", a -> imports.save(a.flag(1), a.text(2), a.text(3), a.text(4), a.flag(5)));
        sdk.query("library.duplicate", a -> item(find(screen().match())));
        sdk.command("library.reuse", a -> imports.reuse(a.text(1), a.text(2)));
        sdk.command("library.skip", a -> imports.skip());
    }

    private void actions(LibraryController.Items items) {
        sdk.command("library.create", a -> items.create(a.text(1)));
        sdk.command("library.rename", a -> items.rename(a.id(1), a.text(2)));
        sdk.command("library.copy", a -> items.copy(ids(a), a.text(2)));
        sdk.command("library.move", a -> items.move(ids(a), a.text(2), a.text(3)));
        sdk.command("library.remove", a -> items.remove(ids(a), a.text(2)));
        sdk.command("library.trash", a -> items.trash(ids(a)));
        sdk.command("library.restore", a -> items.restore(ids(a)));
    }

    private static List<Long> ids(Args a) { return map(a.list(1), id -> Long.valueOf((String) id)); }

    private void bookmarks(Bookmarks stars) {
        sdk.query("library.preferences", a -> dict("manual", stars.isManual(), "recent", stars.isShowLastPlayed()));
        sdk.query("library.bookmarks", a -> map(sdk.practice.links, LibraryApi::link));
        sdk.query("library.available", a -> map(stars.available(), LibraryApi::link));
        sdk.command("library.mark", a -> stars.change(link(a.object(1)), a.flag(2), a.flag(3)));
        sdk.command("library.saveBookmarks", a -> stars.save(a.object(1).flag("manual"), a.object(1).flag("recent"),
                map(a.list(2), value -> link(new Args((Map<?, ?>) value)))));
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
