package io.github.raiven4ever.minnow;

import android.content.Context;
import android.util.Log;
import android.os.SystemClock;
import java.io.*;
import java.util.List;
import java.util.concurrent.CancellationException;

final class Engines implements AutoCloseable, Analysis.Source {
    private final Context context;
    private Maia maia;
    private Stockfish stockfish;

    Engines(Context context) { this.context = context; }

    private Stockfish engine() throws IOException {
        if (stockfish == null)
            stockfish = new Stockfish(context.getApplicationInfo().nativeLibraryDir + "/libstockfish.so");
        return stockfish;
    }

    private IOException failed(Exception cause) {
        Log.e("Minnow", "Stockfish search failed", cause);
        if (stockfish != null) stockfish.close();
        stockfish = null;
        return new IOException("Stockfish could not analyze this move. Please retry.", cause);
    }

    Evaluation evaluate(Chess board, Chess.Move move, Stockfish.Mode mode) throws IOException {
        try {
            return engine().evaluate(board, move, mode);
        } catch (Exception ex) {
            throw failed(ex);
        }
    }

    @Override public Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control)
            throws IOException {
        long start = SystemClock.elapsedRealtime();
        try {
            Stockfish.Search result = engine().search(root, move, control);
            Log.d("Minnow", "Depth " + control.depth + (move == null ? " best " : " candidate ")
                    + (SystemClock.elapsedRealtime() - start) + " ms");
            return result;
        } catch (CancellationException cancelled) {
            Log.d("Minnow", "Search cancelled");
            throw cancelled;
        } catch (Exception ex) {
            throw failed(ex);
        }
    }

    private Maia model() throws Exception {
        if (maia == null) {
            File model = new File(context.getCacheDir(), "maia3-5m-v020.onnx");
            if (!model.isFile()) {
                File temp = new File(context.getCacheDir(), "maia.tmp");
                try (InputStream in = context.getAssets().open("maia3_5m.onnx");
                     OutputStream out = new FileOutputStream(temp)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                if (!temp.renameTo(model)) throw new IOException("Could not prepare model");
            }
            maia = new Maia(model.getAbsolutePath());
        }
        return maia;
    }

    @Override public synchronized List<Chess.Move> predict(Chess board) throws IOException {
        try {
            long start = SystemClock.elapsedRealtime();
            List<Chess.Move> ranked = model().predict(board);
            Log.d("Minnow", "Maia prediction " + (SystemClock.elapsedRealtime() - start) + " ms");
            return ranked;
        } catch (Exception | LinkageError ex) {
            Log.w("Minnow", "Prediction unavailable", ex);
            closeMaia();
            throw new IOException(ex);
        }
    }

    synchronized Chess.Move reply(Chess board) throws IOException {
        try {
            long start = SystemClock.elapsedRealtime();
            boolean cold = maia == null;
            Chess.Move reply = model().reply(board);
            Log.d("Minnow", "Maia " + (cold ? "cold" : "warm") + " reply in "
                    + (SystemClock.elapsedRealtime() - start) + " ms");
            return reply;
        } catch (Exception | LinkageError ex) {
            Log.e("Minnow", "Maia reply failed", ex);
            closeMaia();
            throw new IOException("Maia could not reply. Your move is saved.", ex);
        }
    }

    private synchronized void closeMaia() {
        if (maia != null) try { maia.close(); } catch (Exception ignored) {}
        maia = null;
    }

    @Override public void close() {
        if (stockfish != null) stockfish.close();
        stockfish = null;
        closeMaia();
    }
}
