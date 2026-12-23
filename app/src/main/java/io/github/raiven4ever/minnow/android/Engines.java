package io.github.raiven4ever.minnow.android;

import ai.onnxruntime.OrtException;
import android.content.Context;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.util.Log;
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
    private final Context context;
    private static final String TAG = "Minnow";
    private final ReentrantLock modelLock = new ReentrantLock();
    private Optional<Maia> maia = Optional.empty();
    private Optional<Stockfish> stockfish = Optional.empty();

    Engines(Context context) { this.context = context; }

    private Stockfish engine() throws IOException {
        if (!stockfish.isPresent())
            stockfish = Optional.of(new Stockfish(context.getApplicationInfo().nativeLibraryDir + "/libstockfish.so"));
        return stockfish.get();
    }

    private IOException failed(Exception cause) {
        Log.e(TAG, "Stockfish search failed", cause);
        stockfish.ifPresent(Stockfish::close);
        stockfish = Optional.empty();
        return new IOException("Stockfish could not analyze this move. Please retry.", cause);
    }

    Evaluation evaluate(Chess board, Chess.Move move, Stockfish.Mode mode) throws IOException {
        try {
            return engine().evaluate(board, move, mode);
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException ex) {
            throw failed(ex);
        }
    }

    @Override public Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control)
            throws IOException {
        long start = SystemClock.elapsedRealtime();
        try {
            Stockfish.Search result = engine().search(root, move, control);
            Log.d(TAG, "Depth " + control.depth + (move == null ? " best " : " candidate ")
                    + (SystemClock.elapsedRealtime() - start) + " ms");
            return result;
        } catch (CancellationException cancelled) {
            Log.d(TAG, "Search cancelled");
            throw cancelled;
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException ex) {
            throw failed(ex);
        }
    }

    private Maia model() throws IOException, OrtException {
        if (!maia.isPresent()) {
            File model = new File(context.getCacheDir(), "maia3-5m-v020.onnx");
            if (!model.isFile()) installModel(model);
            maia = Optional.of(new Maia(model.getAbsolutePath()));
        }
        return maia.get();
    }

    private void installModel(File model) throws IOException {
        AtomicFile target = new AtomicFile(model);
        try (InputStream in = context.getAssets().open("maia3_5m.onnx");
             FileOutputStream out = target.startWrite()) {
            try {
                byte[] buf = new byte[65536];
                for (int n = in.read(buf); n != -1; n = in.read(buf)) out.write(buf, 0, n);
                target.finishWrite(out);
            } catch (IOException failure) {
                target.failWrite(out);
                throw failure;
            }
        }
    }

    @Override public List<Chess.Move> predict(Chess board) throws IOException {
        modelLock.lock();
        try {
            long start = SystemClock.elapsedRealtime();
            List<Chess.Move> ranked = model().predict(board);
            Log.d(TAG, "Maia prediction " + (SystemClock.elapsedRealtime() - start) + " ms");
            return ranked;
        } catch (IOException | OrtException | IllegalArgumentException | IllegalStateException | NoSuchElementException | LinkageError ex) {
            Log.w(TAG, "Prediction unavailable", ex);
            closeMaia();
            throw new IOException(ex);
        } finally {
            modelLock.unlock();
        }
    }


    Chess.Move reply(Chess board, int rating, double temperature) throws IOException {
        modelLock.lock();
        try {
            long start = SystemClock.elapsedRealtime();
            boolean cold = !maia.isPresent();
            Chess.Move reply = model().reply(board, rating, temperature);
            Log.d(TAG, "Maia " + (cold ? "cold" : "warm") + " reply in "
                    + (SystemClock.elapsedRealtime() - start) + " ms");
            return reply;
        } catch (IOException | OrtException | IllegalArgumentException | IllegalStateException | NoSuchElementException | LinkageError ex) {
            Log.e(TAG, "Maia reply failed", ex);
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
            Log.w(TAG, "Could not close Maia session", failure);
        } finally {
            modelLock.unlock();
        }
    }

    @Override public void close() {
        stockfish.ifPresent(Stockfish::close);
        stockfish = Optional.empty();
        closeMaia();
    }
}
