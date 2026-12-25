package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.core.content.IntentCompat;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class PgnInput {
    private static final int LIMIT = 512 * 1024;

    private PgnInput() {}

    public static boolean hasShare(Intent intent) {
        // Android can relaunch a task from the original SEND intent with its extras stripped.
        return Intent.ACTION_SEND.equals(intent.getAction())
                && (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
                && (intent.hasExtra(Intent.EXTRA_TEXT) || intent.hasExtra(Intent.EXTRA_STREAM)
                    || intent.getClipData() != null || intent.getData() != null);
    }

    static String checked(String text) {
        if (text.length() > LIMIT || text.getBytes(StandardCharsets.UTF_8).length > LIMIT)
            throw new IllegalArgumentException("Choose one game or position under 512 KB.");
        return text;
    }

    public static String payload(Context context, Intent intent) throws IOException {
        Uri uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri.class);
        if (uri == null) uri = intent.getData();
        if (uri == null && hasClip(intent)) uri = intent.getClipData().getItemAt(0).getUri();
        return uri == null ? text(intent) : read(context, uri);
    }

    private static boolean hasClip(Intent intent) {
        return intent.getClipData() != null && intent.getClipData().getItemCount() > 0;
    }

    private static String text(Intent intent) throws IOException {
        CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (text == null && hasClip(intent)) text = intent.getClipData().getItemAt(0).getText();
        if (text != null) return checked(text.toString());
        throw new IOException("Share the game as PGN text or a .pgn file.");
    }

    private static String read(Context context, Uri uri) throws IOException {
        if (!"content".equals(uri.getScheme())) throw new IOException("Choose a PGN using the file picker.");
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot read game.");
            return readText(in);
        } catch (SecurityException ex) {
            throw new IOException("Choose the file again to grant access.", ex);
        }
    }

    static String readText(InputStream in) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n != -1; n = in.read(buffer)) {
                if (out.size()+n > LIMIT) throw new IOException("Choose one game under 512 KB.");
                out.write(buffer,0,n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
