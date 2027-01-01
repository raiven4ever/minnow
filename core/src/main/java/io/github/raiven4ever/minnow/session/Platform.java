package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

interface PowerSource {
    default boolean charging() { return false; }
    default DirectorySource directory() {
        return (root, recursive) -> { throw new IOException("Directory access unavailable."); };
    }
}

public interface Platform extends PowerSource {
    default String version() { return "Development"; }
    Database.Connection database(String name, int version, Database.Schema schema);
    Preferences preferences(String name);
    InputStream asset(String name) throws IOException;
    String executable(String engine);
    String model() throws IOException;
    void postDelayed(Runnable action, long delay);

    static long millis() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()); }
    static void debug(String tag, String text) { Logger.getLogger(tag).fine(text); }
    static void error(String tag, String text, Throwable failure) { Logger.getLogger(tag).log(Level.WARNING, text, failure); }
}
