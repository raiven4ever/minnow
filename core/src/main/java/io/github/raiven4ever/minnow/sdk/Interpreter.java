package io.github.raiven4ever.minnow.sdk;

/** Hosts load the platform library before evaluating the first module. */
public final class Interpreter {
    private Interpreter() {}

    public static native byte[] evaluate(byte[] sdk, byte[] feature);
}
