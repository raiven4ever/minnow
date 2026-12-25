package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@FunctionalInterface
public interface Document {
    int LIMIT = 512 * 1024;
    String read() throws IOException;

    static String checked(String text) {
        if (text.length() > LIMIT || text.getBytes(StandardCharsets.UTF_8).length > LIMIT)
            throw new IllegalArgumentException("Choose one game or position under 512 KB.");
        return text;
    }
}
