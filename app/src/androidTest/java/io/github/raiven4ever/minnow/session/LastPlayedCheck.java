package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.android.Mobile;

import android.content.Context;
import android.content.SharedPreferences;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Match;
import io.github.raiven4ever.minnow.training.ReducedMaterial;
import java.io.IOException;

final class LastPlayedCheck {
    private LastPlayedCheck() {}

    static void run(Context context, SharedPreferences prefs) throws IOException {
        TrainingController controller = new TrainingController(new Mobile(context), ignored -> {},
                new Store(new Mobile(context), null, new GameSettings(Mobile.wrap(prefs))));
        try {
            Practice host = controller.practice;
            host.bots.load();
            PlaySetup setup = host.setup;
            setup.standard(false);
            require(host.settings.lastPlayed() == null, "Preview set the shortcut");
            replay(host, prefs);
            setup.standard(true);
            replay(host, prefs);
            setup.material(ReducedMaterial.PAWNS);
            replay(host, prefs);
            require("Kings and pawns".equals(setup.getOption().title()), "Lost combination name");
            Chess board = new Chess();
            Chess custom = board.play(board.resolve("d4"));
            setup.custom(custom, "After d4", "", PlaySetup.Side.BLACK);
            setup.configure(null, PlaySetup.Side.BLACK, false);
            replay(host, prefs);
            setup.custom(custom, "Queen's Pawn", "5/1/d2d4", PlaySetup.Side.WHITE);
            replay(host, prefs);
        } finally {
            controller.close();
        }
    }

    private static void replay(Practice host, SharedPreferences prefs) {
        Match game = host.setup.newMatch();
        PlayStore games = new PlayStore(host.store, () -> false);
        games.begin(game);
        require(game.title().equals(host.store.training.pausedTitle()), "Wrong paused mode");
        games.commit(game, game, true);
        require(host.store.training.pausedTitle() == null, "Finished game still on Resume");
        host.setup.standard(false);
        PlaySetup.LastPlayed recent = new GameSettings(Mobile.wrap(prefs)).lastPlayed();
        host.setup.reload(games.ratings());
        recent.open(host.setup);
        PlaySetup.Option setup = host.setup.getOption();
        require(setup.skill().equals(game.skill()) && setup.title().equals(game.title()), "Wrong mode");
        require(setup.rated() == game.rated() && (setup.side() == PlaySetup.Side.WHITE) == game.white(), "Wrong setup");
        if (game.board().isRandom()) {
            require(setup.start().isRandom() && !setup.opponent().maia(), "Invalid Chess960 setup");
        } else require(setup.start().fen().equals(game.start()), "Wrong starting board");
        if (game.rated()) require(setup.rating().equals(games.ratings().get(game.skill())), "Stale rating");
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
