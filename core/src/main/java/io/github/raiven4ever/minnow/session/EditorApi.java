package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.OpeningLines.Line;

final class EditorApi {
    EditorApi(Bindings sdk) {
        Editor e = sdk.practice.editor;
        var draft = e.draft;
        sdk.query("editor.source", a -> source(e.view()));
        sdk.query("editor.board", a -> {
            var board = draft.view();
            return dict("position", dict("pieces", board.board(), "bottom", board.bottom(), "selected", board.selected()),
                    "tool", board.tool() == 0 ? "" : Character.toString(board.tool()), "fen", board.fen(),
                    "white", board.white(), "rights", board.rights(), "problem", draft.problem());
        });
        sdk.command("editor.fresh", a -> e.reset(java.util.Collections.singletonList(a.text(1) == null ? new Chess() : Chess.parse(a.text(1)))));
        sdk.command("editor.load", a -> e.load(a.text(1)));
        sdk.command("editor.tap", a -> draft.tap(a.n(1)));
        sdk.command("editor.tool", a -> draft.select(a.text(1).isEmpty() ? 0 : a.text(1).charAt(0)));
        sdk.command("editor.flip", a -> draft.flip());
        sdk.command("editor.clear", a -> draft.clear());
        sdk.command("editor.reset", a -> draft.load(new Chess()));
        sdk.command("editor.turn", a -> draft.turn());
        sdk.command("editor.toggle", a -> draft.toggle(a.text(1).charAt(0)));
        sdk.command("editor.jump", a -> e.jump(a.n(1)));
        sdk.command("editor.select", a -> e.select(e.view().choices().stream().filter(l -> l.key().equals(a.text(1)))
                .findFirst().orElseThrow(IllegalArgumentException::new)));
        var attempts = sdk.practice.parent.attempts;
        sdk.command("editor.edit", a -> e.edit());
        sdk.query("editor.play", a -> e.validated(board -> e.prepare(board, PlayApi.side(a.text(1)))));
        sdk.command("editor.analyze", a -> e.validated(board -> attempts.analyze(board, draft.view().bottom())));
        sdk.command("editor.survive", a -> e.validated(attempts::standalone));
        sdk.command("editor.save", a -> {
            var done = sdk.deliver;
            e.validated(board -> e.save(board, a.text(1), a.flag(2), id -> done.accept(a.n(3), id.toString())));
        });
    }

    private static Object source(Editor.View v) {
        String variation = v.choices().stream().filter(line -> line.key().equals(v.link().line()))
                .map(Line::name).findFirst().orElse("");
        return dict("opening", v.opening(), "name", v.name(), "last", v.last(), "ply", v.ply(), "move", v.move(),
                "moves", v.moves(), "link", LibraryApi.link(v.link()), "variation", variation,
                "choices", map(v.choices(), l -> dict("key", l.key(), "name", l.name())));
    }
}
