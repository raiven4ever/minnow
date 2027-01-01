package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.chess.VariationTree.Node;
import io.github.raiven4ever.minnow.review.Coach;
import io.github.raiven4ever.minnow.review.EvaluationCurve;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import java.util.*;

final class ReviewApi {
    private static final String TEXT = "text";
    private static final String LABEL = "label";
    private final StudyController study;

    ReviewApi(Bindings sdk, StudyController study) {
        this.study = study;
        annotations(sdk);
        sdk.query("study.timeline", a -> timeline());
        sdk.query("study.summary", a -> summary());
        sdk.command("study.jump", a -> study.navigate(line -> line.variations.jump(a.n(1))));
        sdk.command("study.branch", a -> study.navigate(line -> line.variations.branch(a.flag(1))));
        sdk.command("study.main", a -> study.navigate(line -> line.variations.main()));
        sdk.command("study.promoteLine", a -> study.navigate(line -> line.variations.promote(a.flag(1))));
        sdk.command("study.deleteLine", a -> study.navigate(line -> line.variations.delete()));
        sdk.command("study.comment", a -> session().getCurrent().setComment(a.text(1)));
        sdk.command("study.glyph", a -> {
            session().getCurrent().glyph(0);
            session().getCurrent().glyph(a.n(1));
        });
        sdk.command("study.flip", a -> {
            study.board.orient(!study.board.isWhiteAtBottom());
            study.emit();
        });
        sdk.command("study.engine", a -> {
            study.search.cancel();
            study.search.enabled = a.flag(1);
            study.stopReplies();
        });
        sdk.command("study.lineCount", a -> {
            study.search.cancel();
            study.search.lines = Math.max(1, Math.min(5, a.n(1)));
            study.stopReplies();
        });
        sdk.command("study.review", a -> study.review());
        sdk.command("study.stopReview", a -> { study.search.cancel(); study.stopReplies(); });
        sdk.query("study.pgn", a -> session().getTree().export(session().getCurrent(), a.flag(1)));
        sdk.command("study.addLine", a -> study.navigate(line -> {
            var p = study.search.data.get(line.getPosition());
            if (p == null || a.n(1) < 1 || a.n(1) > p.lines().size()) return;
            var moves = p.lines().get(a.n(1) - 1).moves();
            int start = line.getIndex();
            for (var move : moves) line.play(move);
            while (line.getIndex() > start + 1) line.previous();
        }));
    }

    private void annotations(Bindings sdk) {
        sdk.command("study.draw", a -> session().getCurrent().drawings.toggle(
                new Drawings.Shape(a.n(1), a.n(2), a.text(3))));
        sdk.command("study.threats", a -> {
            study.options = study.options.stop();
            study.board.clear();
            if (study.search.threat.isEmpty()) study.search.tasks.threats(study.getPosition());
            else study.refresh("");
        });
        sdk.query("study.tree", a -> VariationList.describe(session().getTree().root));
        sdk.command("study.collapse", a -> {
            Node node = session().getTree().find(a.n(1));
            if (node != null) node.setCollapsed(!node.isCollapsed());
        });
    }

    private AnalysisSession session() { return study.session.orElseThrow(); }

    private static Double value(Coach.Report report, boolean white) {
        if (report == null) return null;
        return EvaluationCurve.whiteChance(report.played().score(), white);
    }

    private List<Object> rows(StudyReview data) {
        List<Object> rows = new ArrayList<>();
        for (Node node : session().getPath()) {
            if (node.parent == null) continue;
            var review = data == null ? null : data.report(node.board);
            boolean white = node.parent.board.isWhiteToMove();
            rows.add(dict("id", node.id, TEXT, node.label(), "san", node.san, "white", white,
                    "fork", node.parent.getChildren().size() > 1, "noted", !node.getComment().isEmpty(),
                    "glyph", node.getGlyphs().stream().findFirst().orElse(0),
                    LABEL, review == null ? "" : review.label().name(),
                    "critical", review != null && review.critical(),
                    "value", value(review, white)));
        }
        return rows;
    }

    private Object timeline() {
        var line = session();
        Node current = line.getCurrent();
        var search = study.search;
        var data = search.data;
        var position = data == null ? null : data.get(current.board);
        var report = data == null ? null : data.report(current.board);
        List<Object> lines = new ArrayList<>();
        if (position != null && search.enabled) {
            for (var suggestion : position.lines()) {
                if (lines.size() >= search.lines) break;
                lines.add(dict("score", Coach.score(suggestion.score(), current.board.isWhiteToMove()),
                        TEXT, suggestion.notation(current.board, 6), "move", path(suggestion.first())));
            }
        }
        return dict("rows", rows(data), "index", line.getIndex(), "id", current.id, "root", line.getTree().root.id,
                "branches", map(current.getChildren(), n -> dict("id", n.id, TEXT, n.label())),
                "threat", search.threat, "threatMove", search.threatMove.map(ReviewApi::path).orElse(null),
                "marks", map(current.drawings.getShapes(), s -> dict("from", s.from(), "to", s.to(), "color", s.color())),
                "comment", current.getComment(), "warning", line.getTree().getWarning(),
                "engine", search.enabled, "count", search.lines, "depth", position == null ? 0 : position.depth(),
                "lines", lines, "running", search.isReviewing(), "progress", search.progress,
                "report", report == null ? null : report(current.parent.board, report));
    }

    private static Object path(Chess.Move move) {
        return dict("from", move.from(), "to", move.to(), "uci", move.uci());
    }

    static Object report(Chess root, Coach.Report report) {
        boolean white = root.isWhiteToMove();
        return dict(LABEL, report.label().name(), "glyph", report.label().glyph, "error", report.label().error(),
                "score", Coach.score(report.played().score(), white), TEXT, report.text(),
                "fen", root.fen(), "best", map(report.best().moves(), ReviewApi::path),
                "played", map(report.played().moves(), ReviewApi::path),
                "targets", report.facts().targets(), "critical", report.critical());
    }

    private static final class Side {
        private int count, total;
        private final DoubleSummaryStatistics decisions = new DoubleSummaryStatistics();
        private final Map<String,Integer> counts = new java.util.concurrent.ConcurrentHashMap<>();

        void add(Coach.Report report) {
            total++;
            if (report == null) return;
            count++;
            counts.merge(report.label().name(), 1, Integer::sum);
            if (report.label() != Coach.Label.Forced) decisions.accept(report.accuracy());
        }

        Object snapshot() {
            return dict("counts", counts, "done", count, "total", total, "accuracy",
                    count == total && decisions.getCount() > 0 ? String.format(Locale.ROOT, "%.1f", decisions.getAverage()) : "—");
        }
    }

    private Object summary() {
        Side white = new Side(), black = new Side();
        for (Node node : session().getPath()) {
            if (node.parent == null) continue;
            Side side = node.parent.board.isWhiteToMove() ? white : black;
            side.add(study.search.data == null ? null : study.search.data.report(node.board));
        }
        return dict("white", white.snapshot(), "black", black.snapshot(),
                "whiteName", session().getTree().header("White"), "blackName", session().getTree().header("Black"));
    }
}
