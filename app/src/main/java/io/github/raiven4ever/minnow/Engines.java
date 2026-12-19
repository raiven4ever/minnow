package io.github.raiven4ever.minnow;

import android.content.Context;
import java.io.*;

final class Engines implements AutoCloseable {
    private final Context context;
    private Maia maia;
    private Stockfish stockfish;

    Engines(Context context) { this.context = context; }

    Evaluation evaluate(Chess board, Chess.Move move, Stockfish.Mode mode) throws IOException {
        try {
            if (stockfish == null)
                stockfish = new Stockfish(context.getApplicationInfo().nativeLibraryDir + "/libstockfish.so");
            return stockfish.evaluate(board, move, mode);
        } catch (Exception ex) {
            if (stockfish != null) stockfish.close();
            stockfish = null;
            throw new IOException("Stockfish could not analyze this move. Please retry.", ex);
        }
    }

    Chess.Move reply(Chess board) throws IOException {
        try {
            long start = android.os.SystemClock.elapsedRealtime();
            boolean cold = maia == null;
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
            Chess.Move reply = maia.reply(board);
            android.util.Log.d("Minnow", "Maia " + (cold ? "cold" : "warm") + " reply in "
                    + (android.os.SystemClock.elapsedRealtime() - start) + " ms");
            return reply;
        } catch (Exception | LinkageError ex) {
            closeMaia();
            throw new IOException("Maia could not reply. Your move is saved.", ex);
        }
    }

    private void closeMaia() {
        if (maia != null) try { maia.close(); } catch (Exception ignored) {}
        maia = null;
    }

    @Override public void close() {
        if (stockfish != null) stockfish.close();
        stockfish = null;
        closeMaia();
    }
}
