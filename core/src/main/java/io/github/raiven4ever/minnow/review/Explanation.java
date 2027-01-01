package io.github.raiven4ever.minnow.review;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.review.Coach.*;

/** Prefer a concrete consequence over a score. A PV is an example, not proof of a forced sequence. */
record Explanation(Chess root, Line best, Line played, MoveFacts facts, MoveFacts alternative) {
    private static final int HORIZON = 8, WITH_REPLY = 2;

    String describe(Label label, Line runner, double loss) {
        String move = root.san(played.first());
        String action = move + " " + facts.action() + ".";
        if (label == Label.Forced) return move + " is the only legal move. It " + facts.action() + ".";
        if (label == Label.Book) return action + " This reaches " + facts.opening() + ".";
        if (facts.mate()) return action;
        String reply = consequence(move, loss);
        if (!reply.isEmpty()) return reply;
        String reason = special(label, runner);
        if (reason.isEmpty()) reason = continuation(played);
        return action + reason + (loss > 0 ? comparison() : "");
    }

    private String special(Label label, Line runner) {
        if (label == Label.Brilliant || label == Label.Tricky && facts.offered() > 0)
            return " The piece on " + Chess.square(played.first().to()) + " can be taken for a material gain."
                    + " The engine still evaluates the position at " + evaluation(played) + ".";
        if (label == Label.Miss) return " This gives up the advantage after your opponent’s error.";
        if (label == Label.Great && runner != null)
            return " The next choice, " + root.san(runner.first()) + ", scores " + evaluation(runner)
                    + " instead of " + evaluation(best) + "." + continuation(runner);
        return "";
    }

    private String evaluation(Line line) {
        return Coach.score(line.score(), root.isWhiteToMove());
    }

    private String comparison() {
        String better = " " + root.san(best.first()) + " " + alternative.action();
        if (alternative.mate()) return better + ".";
        return better + " (" + evaluation(best) + " instead of " + evaluation(played) + ").";
    }

    private String consequence(String move, double loss) {
        if (loss <= 0 || played.moves().size() < WITH_REPLY) return "";
        Chess after = root.play(played.first());
        var reply = played.moves().get(1);
        String san = after.san(reply);
        if (san.endsWith("#")) return mate(move, san);
        return response(move, after, reply, san);
    }

    private String mate(String move, String san) {
        String mate = move + " allows immediate checkmate with " + san + ".";
        Chess instead = root.play(best.first());
        if (instead.legal().stream().anyMatch(m -> instead.san(m).endsWith("#"))) return mate + comparison();
        return mate + " " + root.san(best.first()) + " " + alternative.action() + " and avoids mate in one.";
    }

    private String response(String move, Chess after, Chess.Move reply, String san) {
        if (san.contains("x") && after.play(reply).legal().stream().noneMatch(m -> m.to() == reply.to())) {
            return move + " allows " + san + ", which " + MoveFacts.capture(after, reply)
                    + ". You can’t recapture on " + Chess.square(reply.to()) + "." + comparison();
        }
        var response = MoveFacts.inspect(after, reply);
        if (!response.tactic().isEmpty()) {
            String effect = response.tactic().equals("Check") ? " with check" : ", which " + response.action();
            return move + " allows " + san + effect + "." + continuation(played) + comparison();
        }
        if (alternative.tactic().equals("Attack") && facts.tactic().isEmpty())
            return "After " + move + ", your opponent can play " + san + "." + comparison();
        return "";
    }

    private String continuation(Line line) {
        if (line.moves().size() < WITH_REPLY) return "";
        Chess board = root;
        int count = Math.min(HORIZON, line.moves().size());
        for (int i = 0; i < count; i++) board = board.play(line.moves().get(i));
        int swing = MoveFacts.material(board, root.isWhiteToMove()) - MoveFacts.material(root, root.isWhiteToMove());
        if (board.check(board.isWhiteToMove()) && board.legal().isEmpty())
            return " One mating line is " + line.notation(root, count) + ".";
        if (swing == 0) return "";
        int amount = Math.abs(swing);
        return " After " + line.notation(root, count) + " you " + (swing > 0 ? "gain " : "lose ")
                + amount + (amount == 1 ? " point" : " points") + " of material in this line.";
    }
}
