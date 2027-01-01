package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Evaluation.Score;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SurvivalParityTest {
    private static Score score(String value) {
        boolean mate = value.startsWith("M");
        return new Score(mate, Integer.parseInt(mate ? value.substring(1) : value));
    }

    static List<String> results() {
        var lines = new ArrayList<String>();
        for (boolean white : new boolean[]{true, false}) {
            append(lines, white);
        }
        return lines;
    }

    private static void append(List<String> lines, boolean white) {
        Chess root = new Chess();
        if (!white) root = root.play(root.resolve("e4"));
        var best = root.resolve(white ? "e4" : "e5");
        for (String pair : List.of("0 0", "0 -21", "0 -22", "0 -54", "0 -55", "0 -110", "0 -111",
                "0 -168", "0 -169", "1000 -1000", "M3 1000", "M3 999", "M3 700", "M3 M-2",
                "M3 M5", "M-3 M-1", "-999 M-2", "0 M-1", "40 20", "20 30")) {
            String[] values = pair.split(" ");
            var move = pair.equals("0 0") ? best : root.resolve(white ? "d4" : "c5");
            var evaluation = Evaluation.judge(best, score(values[0]), move, score(values[1]));
            for (String mode : List.of("adaptive", "frozen", "custom")) {
                lines.add(sample(root, white, pair, move, evaluation, mode));
            }
        }
    }

    private static String sample(Chess root, boolean white, String pair, Chess.Move move,
                                 Evaluation evaluation, String mode) {
        boolean custom = mode.equals("custom");
        var practice = new Survival.Practice(white, Survival.Color.RANDOM, null, custom ? 1 : 0);
        var start = Survival.begin(77, root, 100, Survival.target(100), practice);
        var game = start.submit(move, evaluation, mode.equals("frozen"));
        var next = game.phase() == Survival.Phase.REVIEW ? game.restart() :
                game.phase() == Survival.Phase.OPPONENT ? game.reply(game.board().legal().get(0)) : game;
        return String.join("|", white ? "w" : "b", pair, mode, game.grade().name(),
                Double.toHexString(game.accuracy()), game.phase().name(), game.board().fen(),
                game.line(), game.attempted(), game.recommendation() == null ? "-" : game.recommendation().uci(),
                game.streak() + "/" + game.required(), String.valueOf(game.window()), String.valueOf(game.outcome()),
                next.phase().name(), next.line(), next.board().fen());
    }

    @Test public void sameAsRelease0122() throws IOException {
        try (var input = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                getClass().getResourceAsStream("/survival-0.12.2.txt")), StandardCharsets.UTF_8))) {
            assertEquals(input.lines().toList(), results());
        }
    }
}
