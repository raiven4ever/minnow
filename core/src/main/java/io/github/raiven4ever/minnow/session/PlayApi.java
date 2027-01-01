package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.*;
import java.util.Locale;

final class PlayApi {
    PlayApi(Bindings sdk) {
        var p = sdk.practice;
        sdk.command("play.resume", a -> p.paused.ifPresent(p.game::resume));
        sdk.command("play.source", a -> p.stars.edit(a.id(1), a.flag(2), a.n(3), a.text(4)));
        sdk.query("play.paused", a -> p.paused.isPresent());
        sdk.query("play.combinations", a -> map(java.util.List.of(ReducedMaterial.values()), group -> {
            Chess start = group.start();
            return dict("rank", start.getBoard().substring(56), "group", group.name(),
                    "pieces", group.getPiecesPerSide(), "rating", p.setup.materialRating(group).points(), "fen", start.fen());
        }));
        sdk.query("play.shuffle", a -> p.setup.shuffle());
        sdk.command("play.setup", a -> p.setup.choose(a.text(1), a.text(2), Chess.parse(a.text(3)), side(a.text(4)), a.flag(5)));
        sdk.query("play.option", a -> option(p.setup.getOption()));
        sdk.command("play.configure", a -> p.setup.configure(a.text(1) == null ? null : p.bots.require(a.text(1), Bots.Use.PLAYER), side(a.text(2)), a.flag(3)));
        game(sdk, p.game);
    }

    static PlaySetup.Side side(String value) { return PlaySetup.Side.valueOf(value.toUpperCase(Locale.ROOT)); }

    private static Object option(PlaySetup.Option o) {
        var start = o.start();
        return dict("title", o.title(), "fen", start.fen(), "white", start.isWhiteToMove(), "random", start.isRandom(),
                "established", o.rating().established(), "rating", o.rating().points(), "games", o.rating().games(),
                "pieces", start.getBoard().chars().filter(Character::isUpperCase).count(), "opponent", BotApi.bot(o.opponent()),
                "automatic", o.automatic(), "side", lower(o.side()), "rated", o.rated());
    }

    private static void game(Bindings sdk, PlayGame game) {
        sdk.query("play.game", a -> view(game.getView()));
        sdk.command("play.start", a -> game.start());
        sdk.command("play.tap", a -> game.tap(a.n(1)));
        sdk.command("play.promote", a -> game.promote(a.n(1)));
        sdk.command("play.resign", a -> game.resign());
        sdk.command("play.save", a -> game.save());
    }

    private static Object view(PlayGame.View v) {
        Match m = v.match();
        return dict("position", BoardApi.snapshot(v.position(), m.board()), "title", m.title(), "bot", BotApi.bot(m.bot()), "white", m.board().isWhiteToMove(),
                "myTurn", m.myTurn(), "bottom", v.position().white(), "notation", m.notation(), "rated", m.rated(),
                "promoting", v.promoting(), "castles", map(m.castles(v.position().selected()), square ->
                        dict("square", square, "name", Chess.square(square), "hint", m.castleHint(square))),
                "result", v.result().isEmpty() ? null : dict("outcome", v.result(), "move", v.move(),
                        "hasMoves", !m.moves().isEmpty(), "archive", LibraryApi.item(v.archive()), "rating", m.rated() ? rating(v) : null));
    }

    private static Object rating(PlayGame.View v) {
        var after = v.match().finish("You resigned".equals(v.result()));
        return dict("before", v.match().before().points(), "after", after.points(),
                "established", after.established(), "games", after.games());
    }
}
