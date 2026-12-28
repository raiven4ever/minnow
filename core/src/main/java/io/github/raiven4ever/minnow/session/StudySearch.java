package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.StudyOptions.Role;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Stockfish;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Consumer;

/** A revision owns its search and any delayed reply on the shared engine worker. */
final class StudySearch {
    private record Result(String line, Chess.Move move) {}

    private final Engines engines;
    private final Runnable emit;
    private final Consumer<Chess.Move> submit;
    private final TrainingJobs jobs;
    private Optional<Stockfish.Control> search = Optional.empty();
    private boolean foreground;
    String evaluation = "", error = "";

    StudySearch(Engines engines, Runnable emit, Consumer<Chess.Move> submit) {
        this.engines = engines;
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
        jobs.invalidate();
        search.ifPresent(Stockfish.Control::cancel);
        search = Optional.empty();
    }

    void analyze(Chess root, StudyOptions settings, String message) {
        cancel();
        error = message;
        if (!message.isEmpty()) {
            evaluation = "";
            emit.run();
            return;
        }
        String outcome = root.outcome();
        evaluation = outcome == null ? "Checking line…" : outcome;
        emit.run();
        if (!foreground || outcome != null) return;
        Role reply = root.isWhiteToMove() ? settings.white() : settings.black();
        Stockfish.Control token = control(settings.analyst());
        search = Optional.of(token);
        jobs.work(ticket -> evaluate(root, settings.analyst(), token), advice -> {
            evaluation = advice.line();
            emit.run();
            if (reply.manual()) return;
            if (reply.equals(settings.analyst())) schedule(advice);
            else {
                Stockfish.Control response = control(reply);
                search = Optional.of(response);
                jobs.work(ticket -> evaluate(root, reply, response), this::schedule);
            }
        });
    }

    private void schedule(Result result) {
        jobs.later(() -> submit.accept(result.move()), TrainingController.SLIDE_MS);
    }

    private static Stockfish.Control control(Role role) {
        return role.bot().maia() ? Stockfish.Control.study(1) : Stockfish.Control.study(role.bot().limit());
    }

    private Result evaluate(Chess root, Role role, Stockfish.Control token) throws IOException {
        Bot bot = role.bot();
        if (bot.evaluator() && !root.isRandom()) {
            Stockfish.Search analysis = engines.search(Stockfish.position(root), null, token);
            return new Result(analysis.summary(root), root.resolve(analysis.move()));
        }
        Chess.Move move = engines.move(root, bot);
        return new Result("Suggested " + root.san(move), move);
    }

    private void failed(Throwable cause) {
        evaluation = "";
        error = cause instanceof IOException && cause.getMessage() != null
                ? cause.getMessage() : "Analysis failed. Try again.";
        emit.run();
    }
}
