package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.VariationTree.Node;
import io.github.raiven4ever.minnow.engine.*;
import io.github.raiven4ever.minnow.session.StudyOptions.Role;
import io.github.raiven4ever.minnow.training.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;

/** One engine task at a time. Superseded navigation invalidates both the search and any delayed bot move. */
final class StudySearch {
    private record Result(String line, Chess.Move move) {}

    private final Engines engines;
    private final Bots bots;
    final AnalysisTasks tasks = new AnalysisTasks();
    private final Runnable emit;
    private final Consumer<Chess.Move> submit;
    private final TrainingJobs jobs;
    private Optional<Stockfish.Control> search = Optional.empty();
    private boolean foreground;
    String evaluation = "", error = "";
    String threat = "";
    Optional<Chess.Move> threatMove = Optional.empty();
    StudyReview data;
    int lines = 2;
    boolean enabled = true;
    private List<Node> reviewing = List.of();
    int progress;

    StudySearch(Engines engines, Bots bots, Runnable emit, Consumer<Chess.Move> submit) {
        this.engines = engines;
        this.bots = bots;
        jobs = new TrainingJobs(engines.context, this::failed);
        this.emit = emit;
        this.submit = submit;
    }

    void setForeground(boolean visible, Runnable resume) {
        foreground = visible;
        if (visible) resume.run();
        else cancel();
    }

    void cancel() {
        threat = "";
        threatMove = Optional.empty();
        jobs.invalidate();
        search.ifPresent(Stockfish.Control::cancel);
        search = Optional.empty();
        reviewing = List.of();
    }

    void reset(AnalysisSession initial, Bot analyst) {
        cancel();
        progress = 0;
        data = new StudyReview(engines, initial, getLimit(analyst), Math.max(2, lines));
        error = "";
    }

    boolean isReviewing() { return !reviewing.isEmpty(); }

    void review(AnalysisSession session, StudyOptions settings) {
        cancel();
        if (!foreground || session.getLastIndex() == 0) return;
        error = "";
        prepare(session, settings.analyst().bot());
        reviewing = List.copyOf(session.getPath());
        progress = 0;
        emit.run();
        advance(session, 0);
    }

    private void advance(AnalysisSession session, int index) {
        if (index >= reviewing.size()) {
            reviewing = List.of();
            search = Optional.empty();
            emit.run();
            return;
        }
        Node node = reviewing.get(index);
        StudyReview batch = data;
        Stockfish.Control token = getToken(batch.limit);
        jobs.work(ticket -> {
            if (!node.board.legal().isEmpty()) batch.search(node.board, token);
            return batch.classify(node);
        }, report -> {
            progress = index;
            if (session.getCurrent().equals(node) && batch.get(node.board) != null) evaluation = summary(node.board, batch.get(node.board));
            emit.run();
            advance(session, index + 1);
        });
    }

    private SearchLimit getLimit(Bot bot) {
        return bot.evaluator() ? bot.limit() : bots.selected(Bots.Use.EVALUATION).limit();
    }

    private void prepare(AnalysisSession session, Bot bot) {
        SearchLimit limit = getLimit(bot);
        int requested = Math.max(2, lines);
        if (data == null || !data.limit.equals(limit) || data.count != requested)
            data = new StudyReview(engines, session, limit, requested);
    }

    private Stockfish.Control getToken(SearchLimit limit) {
        var control = Stockfish.Control.study(limit);
        search = Optional.of(control);
        return control;
    }

    void analyze(AnalysisSession session, StudyOptions settings, String message) {
        Node node = session.getCurrent();
        Chess root = node.board;
        if (tasks.continuing(session, message)) {
            evaluation = summary(root, data.get(root));
            emit.run();
            return;
        }
        cancel();
        error = message;
        prepare(session, settings.analyst().bot());
        StudyReview cache = data;
        String outcome = root.outcome();
        Role reply = root.isWhiteToMove() ? settings.white() : settings.black();
        evaluation = outcome == null ? summary(root, cache.get(root)) : outcome;
        if (!enabled || !message.isEmpty()) evaluation = "";
        emit.run();
        if (!tasks.available(message, reply)) return;
        tasks.start(node, cache, settings, reply, outcome);
    }

    final class AnalysisTasks {
        void threats(Chess board) {
            cancel();
            if (!foreground || board.outcome() != null) return;
            if (board.check(board.isWhiteToMove())) {
                threat = "Respond to check first.";
                emit.run();
                return;
            }
            var passed = io.github.raiven4ever.minnow.chess.PositionEditor.switchTurn(board);
            var cache = data;
            var control = getToken(cache.limit);
            threat = "Checking the opponent’s threats…";
            emit.run();
            jobs.work(ticket -> cache.search(passed, control), position -> {
                var line = position.best();
                threat = "If you pass: " + summary(passed, position);
                threatMove = Optional.of(line.first());
                emit.run();
            });
        }

        void importGame(String text, StudyController study) {
            cancel();
            evaluation = "Reading game…";
            error = "";
            emit.run();
            jobs.work(ticket -> StudyInput.paste(text), line -> study.open(line, study.getWhiteAtBottom()));
        }

        boolean available(String message, Role reply) {
            return foreground && message.isEmpty() && (enabled || !reply.manual());
        }

        boolean continuing(AnalysisSession session, String message) {
            return isReviewing() && session.getPath().equals(reviewing) && message.isEmpty();
        }

        void start(Node node, StudyReview cache, StudyOptions settings, Role reply, String outcome) {
            Chess root = node.board;
            Bot analyst = settings.analyst().bot();
            if (outcome != null) {
                if (node.parent != null) previous(node, cache);
                return;
            }
            Stockfish.Control control = getToken(cache.limit);
            jobs.work(ticket -> {
                if (!analyst.evaluator()) return suggestion(root, analyst);
                var position = cache.search(root, control);
                cache.classify(node);
                return new Result(summary(root, position), position.best().first());
            }, advice -> deliver(node, cache, settings, reply, advice));
        }

        private void deliver(Node node, StudyReview cache, StudyOptions settings, Role reply, Result advice) {
            evaluation = enabled ? advice.line() : "";
            emit.run();
            if (reply.manual()) {
                if (node.parent != null && cache.report(node.board) == null) previous(node, cache);
            } else if (reply.equals(settings.analyst())) schedule(advice);
            else respond(node.board, reply);
        }

        private void previous(Node node, StudyReview cache) {
            if (cache.report(node.board) != null) return;
            Stockfish.Control control = getToken(cache.limit);
            jobs.work(ticket -> {
                if (!node.parent.board.legal().isEmpty()) cache.search(node.parent.board, control);
                return cache.classify(node);
            }, result -> emit.run());
        }

        private void respond(Chess root, Role reply) {
            Bot bot = reply.bot();
            Stockfish.Control control = getToken(bot.maia() ? data.limit : bot.limit());
            jobs.work(ticket -> {
                if (!bot.evaluator() || root.isRandom()) return suggestion(root, bot);
                Stockfish.Search analysis = engines.search(Stockfish.position(root), null, control);
                return new Result(analysis.summary(root), root.resolve(analysis.move()));
            }, this::schedule);
        }

        private Result suggestion(Chess root, Bot bot) throws IOException {
            Chess.Move move = engines.move(root, bot);
            return new Result("Suggested " + root.san(move), move);
        }

        private void schedule(Result result) {
            jobs.later(() -> submit.accept(result.move()), TrainingController.SLIDE_MS);
        }

    }

    private static String summary(Chess board, StudyReview.Position position) {
        if (position == null) return "Checking line…";
        var line = position.best();
        return io.github.raiven4ever.minnow.review.Coach.score(line.score(), board.isWhiteToMove())
                + " · " + line.notation(board, 3);
    }

    private void failed(Throwable cause) {
        reviewing = List.of();
        threat = "";
        evaluation = "";
        error = (cause instanceof IOException || cause instanceof IllegalArgumentException) && cause.getMessage() != null
                ? cause.getMessage() : "Analysis failed. Try again.";
        emit.run();
    }
}
