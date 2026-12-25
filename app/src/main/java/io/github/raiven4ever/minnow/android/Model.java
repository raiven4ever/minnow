package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;

final class Model {
    private Model() {}

    static void install(Context context, File model) throws IOException {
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

}
