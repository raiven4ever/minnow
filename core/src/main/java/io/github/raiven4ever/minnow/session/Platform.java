package io.github.raiven4ever.minnow.session;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public interface Platform {
    enum Text {
        white("White"), black("Black"), turn("%s · Your move"), check("%s in check · Your move"),
        maia_thinking("Maia is thinking…"), checking("Checking %s…"), attempt_ended("Attempt ended"),
        complete("Exercise complete");

        private final String text;
        Text(String text) { this.text = text; }
    }

    default String getString(Text key, Object... args) { return String.format(Locale.ROOT, key.text, args); }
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
