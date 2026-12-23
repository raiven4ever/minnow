package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.net.Uri;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class PgnOutput {
    private PgnOutput() {}

    public static void write(Context context, Uri destination, String pgn) throws IOException {
        try (OutputStream output = context.getContentResolver().openOutputStream(destination, "wt")) {
            if (output == null) throw new IOException("Cannot open file.");
            output.write(pgn.getBytes(StandardCharsets.UTF_8));
        }
    }
}
