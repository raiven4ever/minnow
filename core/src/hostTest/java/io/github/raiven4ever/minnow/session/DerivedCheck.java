package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.*;
import java.io.IOException;
import java.util.Map;
import static io.github.raiven4ever.minnow.chess.GamePhase.*;
import static io.github.raiven4ever.minnow.session.PhaseCheck.check;

final class DerivedCheck {
    private static final String START = "4k3/8/8/8/8/8/8/R3K3 w - - 0 1";
    private DerivedCheck() {}

    private static void defaults(Store store, Bots bots) {
        String middle = "config/MIDDLEGAME";
        String end = "config/ENDGAME";
        String last = "last/ENDGAME";
        Preferences prefs = store.workspace;
        try {
            var board = new Chess();
            String played = GameLine.pack(board.play(board.resolve("e4")));
            prefs.edit().putString(middle, encode(Map.of("specific", played)))
                    .putString(end, encode(Map.of("specific", START, "preference", "Remember last")))
                    .putString(last, encode(played)).apply();
            var mid = Generation.defaults(store, bots, MIDDLEGAME);
            var ending = Generation.defaults(store, bots, ENDGAME);
            check(!mid.key().isEmpty() && mid.key().equals(ending.key()), "compatible generation");
            prefs.edit().remove(last).apply();
            check(Generation.defaults(store, bots, ENDGAME).start().fen().equals(START), "specific preserved");
            check(Generation.defaults(store, bots, MIDDLEGAME).key().equals(mid.key()), "independent phase configuration");
        } finally {
            prefs.edit().remove(middle).remove(end).remove(last).apply();
        }
    }

    private static String encode(Object value) {
        return java.util.Base64.getEncoder().encodeToString(io.github.raiven4ever.minnow.sdk.Wire.encode(value));
    }

    static void run(Platform host) {
        check(Openings.lines().size() == 3865, "offline opening index");
        try (var store = new Store(host, null); var engines = new Engines(host)) {
            var db = store.getWritableDatabase();
            defaults(store, new Bots(host));
            String raw = "[White \"A\"]\n[Black \"B\"]\n[SetUp \"1\"]\n[FEN \"" + START + "\"]\n\n1. Ra2 Kd7 *";
            long id = new Library(store).add(true, raw, "Rook", "Training", 0);
            GameSources.choose(db, id, "BLACK");
            var training = new GamePractice(store, engines);
            var args = Args.dict("color", "ORIGINAL", "collection", "Training", "method", "Latest",
                    "exclude", "10", "strategy", "Phase transition");
            var game = training.start(ENDGAME, new Args(args), () -> true);
            check(!game.practice().white() && game.start().fen().equals(START), "opponent first in losing endgame");
            var line = new Pgn(raw).getPositions();
            var pre = line.get(1);
            db.execSQL("INSERT INTO classifications VALUES(?,?)", GameLine.pack(pre) + ":e8d7", "Blunder");
            args.put("strategy", "Move classification");
            args.put("grades", Map.of("Blunder", true));
            var selected = training.start(ENDGAME, new Args(args), () -> true);
            check(!selected.practice().white() && selected.start().fen().equals(pre.fen()), "exact pre-move board");
            check(GameLine.pack(store.phases.restore(ENDGAME).start()).equals(GameLine.pack(pre)), "restored history");
            check(Generation.fallback("bad", START, ENDGAME).fen().equals(START), "specific fallback");
            check(Generation.fallback(START, START, MIDDLEGAME).fen().equals(new Chess().fen()), "standard fallback");
            check(Generation.fallback(GameLine.pack(pre), START, ENDGAME).fen().equals(pre.fen()), "remember last");
            check(GamePractice.transition(line, MIDDLEGAME) == null, "skip missing phase");
        } catch (IOException failure) { throw new AssertionError(failure); }
    }
}
