package io.github.raiven4ever.minnow.sdk;

/** A frame is rendered after each input. Negative events save and restore the Luau workspace. */
public interface Machine extends AutoCloseable {
    byte[] step(Interpreter.Endpoint sdk, int event, byte[] bytes);
    @Override void close();
}
