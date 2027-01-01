package io.github.raiven4ever.minnow.review;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Stockfish;
import io.github.raiven4ever.minnow.engine.Evaluation;
import java.io.IOException;
import java.util.List;

/** Offline comparison against the reviewed positions cited in docs/ANALYSIS_RESEARCH.md. */
public final class ReviewCalibration {
    private record Sample(String fen, String move, int rating, String reference) {}
    private static final String MOBILE = "4r1k1/pp1q2pp/2p2p2/2Pp1Nn1/3P4/P2QP1P1/2P4P/R5K1 w - - 0 25";
    private static final List<Sample> SAMPLES = List.of(
            new Sample("6k1/p4pbp/6p1/3RN3/8/6P1/P3PPKP/2r5 b - - 0 26", "Rc2", 1751, "Blunder"),
            new Sample(MOBILE, "Rf1", 1500, "Mistake"),
            new Sample(MOBILE, "Nd6", 1500, "Best"));

    private ReviewCalibration() {}

    private static Coach.Report analyze(Stockfish engine, Sample sample, int depth) throws IOException {
        Chess root = Chess.parse(sample.fen);
        var move = root.resolve(sample.move);
        var result = engine.variations(root, 2, Stockfish.Control.study(depth));
        var first = result.best();
        var best = Coach.Line.verified(root, first.score(), first.pv());
        var second = result.lines().get(1);
        var runner = Coach.Line.verified(root, second.score(), second.pv());
        var played = best.first().equals(move) ? best : runner.first().equals(move) ? runner : null;
        if (played == null) {
            var next = engine.variations(root.play(move), 2, Stockfish.Control.study(depth)).best();
            var score = new Evaluation.Score(next.score().mate(), -next.score().value()
                    + (next.score().mate() && next.score().value() < 0 ? 1 : 0));
            played = Coach.Line.verified(root, score, move.uci() + " " + next.pv());
        }
        return Coach.evaluate(root, best, played, runner, sample.rating, null);
    }

    public static void main(String[] args) throws IOException {
        int matches = 0;
        int depth = Integer.parseInt(args[1]);
        try (var engine = new Stockfish(args[0])) {
            for (Sample sample : SAMPLES) {
                var report = analyze(engine, sample, depth);
                var root = Chess.parse(sample.fen);
                System.out.println("Played: " + report.played().notation(root, 10));
                System.out.println("Best: " + report.best().notation(root, 10));
                if (report.label().name().equals(sample.reference)) matches++;
                System.out.println(sample.move + " " + sample.reference + " -> " + report.label() + " "
                        + report.loss() + " " + report.text());
            }
        }
        System.out.println(matches + "/" + SAMPLES.size());
        double loss = Coach.expected(new Evaluation.Score(false, -51), 1500)
                - Coach.expected(new Evaluation.Score(false, -168), 1500);
        System.out.println("Rf1 with displayed scores: " + Coach.ordinary(loss) + " " + loss);
    }
}
