package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.MoveFacts;
import io.github.raiven4ever.minnow.engine.Analysis;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.review.Coach;

/** Consumes completed searches only. These observations never choose exercises, moves or grades. */
final class TrainingCoach {
    private TrainingCoach() {}

    static Coach.Report afterDecision(Chess board, Analysis turn, Evaluation score, Chess.Move played) {
        var best = turn.getEvidence(score.best());
        var actual = turn.getEvidence(played);
        if (best == null || actual == null) return null;
        try {
            var a = Coach.Line.verified(board, best.score(), best.pv());
            var b = Coach.Line.verified(board, actual.score(), actual.pv());
            if (!a.first().equals(score.best()) || !b.first().equals(played)) return null;
            return Coach.evaluate(board, a, b, null, 1500, null);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    static String quality(Chess root, Chess.Move answer, boolean evaluator) {
        boolean forced = root.legal().size() == 1;
        if (forced) return Coach.Label.Forced.name();
        if (!evaluator) return "";
        return MoveFacts.inspect(root, answer).opening().isEmpty() ? Coach.Label.Best.name() : Coach.Label.Book.name();
    }

    static String recall(Chess root, Chess.Move best, Chess.Move answer) {
        var facts = MoveFacts.inspect(root, best);
        String advice = root.san(best) + " " + facts.action() + ".";
        String opening = facts.opening().isEmpty() ? "" : " This reaches " + facts.opening() + ".";
        if (answer == null || answer.equals(best)) return advice + opening;
        return root.san(answer) + " " + MoveFacts.inspect(root, answer).action() + ". " + advice + opening;
    }
}
