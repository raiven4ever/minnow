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
            return dict("tool", board.tool() == 0 ? "" : Character.toString(board.tool()), "fen", board.fen(),
                    "white", board.white(), "rights", board.rights(), "problem", draft.problem());
        });
        sdk.command("editor.fresh", a -> e.fresh(new Chess()));
        sdk.command("editor.fromStudy", a -> sdk.practice.routes.edit(sdk.practice.parent.study.getPosition()));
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
        sdk.command("editor.play", a -> e.play(PlayApi.side(a.text(1)), a.flag(2)));
        sdk.command("editor.use", a -> e.use(Character.toUpperCase(a.text(1).charAt(0)) + a.text(1).substring(1), a.text(2)));
    }

    private static Object source(Editor.View v) {
        String variation = v.choices().stream().filter(line -> line.key().equals(v.link().line()))
                .map(Line::name).findFirst().orElse("");
        return dict("opening", v.opening(), "name", v.name(), "last", v.last(), "ply", v.ply(), "move", v.move(),
                "moves", v.moves(), "link", LibraryApi.link(v.link()), "variation", variation,
                "choices", map(v.choices(), l -> dict("key", l.key(), "name", l.name())));
    }
}
