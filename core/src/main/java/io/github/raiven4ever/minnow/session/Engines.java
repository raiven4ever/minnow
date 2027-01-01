package io.github.raiven4ever.minnow.session;

import ai.onnxruntime.OrtException;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.Analysis;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Maia;
import io.github.raiven4ever.minnow.engine.Stockfish;
import java.io.*;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.locks.ReentrantLock;

final class Engines implements AutoCloseable, Analysis.Source {
    final Platform context;
    private static final String TAG = "Minnow";
    private final ReentrantLock modelLock = new ReentrantLock();
    private Optional<Maia> maia = Optional.empty();
    private final Evaluator evaluator = new Evaluator();

    private final class Evaluator {
        private Optional<Stockfish> stockfish = Optional.empty();

        private Stockfish getEngine() throws IOException {
            if (!stockfish.isPresent())
                stockfish = Optional.of(new Stockfish(context.executable("stockfish")));
            return stockfish.get();
        }

        private IOException failed(Exception cause) {
            Platform.error(TAG, "Stockfish search failed", cause);
            close();
            return new IOException("Stockfish could not analyze this move. Please retry.", cause);
        }

        void close() {
            stockfish.ifPresent(Stockfish::close);
            stockfish = Optional.empty();
        }
    }

    Engines(Platform context) { this.context = context; }

    Evaluation evaluate(Chess board, Chess.Move move, Stockfish.Mode mode) throws IOException {
        try {
            return evaluator.getEngine().evaluate(board, move, mode);
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException ex) {
            throw evaluator.failed(ex);
        }
    }

    @Override public Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control)
            throws IOException {
        long start = Platform.millis();
        try {
            Stockfish.Search result = evaluator.getEngine().search(root, move, control);
            Platform.debug(TAG, control.limit.command() + (move == null ? " best " : " candidate ")
                    + (Platform.millis() - start) + " ms");
            return result;
        } catch (CancellationException cancelled) {
            Platform.debug(TAG, "Search cancelled");
            throw cancelled;
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException ex) {
            throw evaluator.failed(ex);
        }
    }

    io.github.raiven4ever.minnow.engine.PrincipalLines variations(Chess root, int count, Stockfish.Control control)
            throws IOException {
        try {
            return evaluator.getEngine().variations(root, count, control);
        } catch (CancellationException cancelled) {
            throw cancelled;
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException ex) {
            throw evaluator.failed(ex);
        }
    }

    private Maia getModel() throws IOException, OrtException {
        if (!maia.isPresent()) {
            maia = Optional.of(new Maia(context.model()));
        }
        return maia.get();
    }

    @Override public List<Chess.Move> predict(Chess board) throws IOException {
        modelLock.lock();
        try {
            long start = Platform.millis();
            List<Chess.Move> ranked = getModel().predict(board);
            Platform.debug(TAG, "Maia prediction " + (Platform.millis() - start) + " ms");
            return ranked;
        } catch (IOException | OrtException | IllegalArgumentException | IllegalStateException | NoSuchElementException | LinkageError ex) {
            Platform.error(TAG, "Prediction unavailable", ex);
            closeMaia();
            throw new IOException(ex);
        } finally {
            modelLock.unlock();
        }
    }


    Chess.Move move(Chess board, io.github.raiven4ever.minnow.training.Bot bot) throws IOException {
        if (bot.maia()) return reply(board, bot.level(), bot.budget());
        try (var player = new io.github.raiven4ever.minnow.training.PlayerEngine(context.executable(bot.engine().executable))) {
            return player.play(board, bot);
        }
    }

    Chess.Move reply(Chess board, int rating, double temperature) throws IOException {
        modelLock.lock();
        try {
            long start = Platform.millis();
            boolean cold = !maia.isPresent();
            Chess.Move reply = getModel().reply(board, rating, temperature);
            Platform.debug(TAG, "Maia " + (cold ? "cold" : "warm") + " reply in "
                    + (Platform.millis() - start) + " ms");
            return reply;
        } catch (IOException | OrtException | IllegalArgumentException | IllegalStateException | NoSuchElementException | LinkageError ex) {
            Platform.error(TAG, "Maia reply failed", ex);
            closeMaia();
            throw new IOException("Maia could not reply. Your move is saved.", ex);
        } finally {
            modelLock.unlock();
        }
    }

    private void closeMaia() {
        modelLock.lock();
        try {
            Optional<Maia> closing = maia;
            maia = Optional.empty();
            if (closing.isPresent()) closing.get().close();
        } catch (OrtException failure) {
            Platform.error(TAG, "Could not close Maia session", failure);
        } finally {
            modelLock.unlock();
        }
    }

    @Override public void close() {
        evaluator.close();
        closeMaia();
    }
}
