package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.session.Document;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

public final class DesktopFiles {
    private DesktopFiles() {}

    public static void copy(String text) {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
    }

    public static String elapsed(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    public static Document document(Path file) {
        return () -> {
            if (java.nio.file.Files.size(file) > Document.LIMIT) throw new IOException("Choose a file under 512 KB.");
            return Document.checked(java.nio.file.Files.readString(file));
        };
    }
}
