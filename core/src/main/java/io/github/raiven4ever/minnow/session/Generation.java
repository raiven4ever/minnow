package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GameLine;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.training.Bot;
import java.util.Map;

record Generation(Bot white, Bot black, Chess start, String key) {
    static final String DEFAULT = "starter-generation";
    static Generation defaults(Store store, Bots bots, GamePhase phase) {
        Object settings = CatalogApi.read(store.workspace, "config/" + phase.name());
        var config = settings instanceof Map<?,?> values ? new Args(values) : new Args(Map.of());
        String specific = config.text("specific");
        String previous = "Remember last".equals(config.text("preference"))
                ? (String) CatalogApi.read(store.workspace, "last/" + phase.name()) : null;
        return create(bots, config, fallback(previous, specific, phase));
    }

    static Chess fallback(String previous, String specific, GamePhase phase) {
        for (String value : new String[]{previous, specific}) {
            if (value == null || value.isBlank()) continue;
            try {
                return GameLine.start(value, phase);
            } catch (IllegalArgumentException invalid) {
                continue;
            }
        }
        return new Chess();
    }

    static Generation create(Bots bots, Args values, Chess board) {
        Bot white = engine(bots, values.text("white"));
        Bot black = engine(bots, values.text("black"));
        String key = standard(white) && standard(black) && board.getPrevious() == null && board.fen().equals(new Chess().fen())
                ? "" : white.encode() + "\n" + black.encode() + "\n" + GameLine.pack(board);
        return new Generation(white, black, board, key);
    }

    private static boolean standard(Bot bot) {
        return bot.maia() && bot.level() == 1800 && Double.compare(bot.budget(), 1) == 0;
    }

    private static Bot engine(Bots bots, String id) {
        Bot profile = id == null ? null : bots.find(id);
        if (profile != null) return profile;
        return bots.require(DEFAULT, Bots.Use.PLAYER);
    }
}
