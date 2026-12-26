package io.github.raiven4ever.minnow.sdk;

/** A UI-thread confined VM. The JNI layer borrows the endpoint only during dispatch. */
public final class Interpreter implements Machine {
    public interface Endpoint {
        byte[] invoke(String operation, byte[] arguments);
    }

    private long handle;
    private boolean running;

    Interpreter(byte[][] files) {
        handle = create(files);
    }

    public byte[] step(Endpoint sdk, int event, byte[] bytes) {
        if (handle == 0 || running) throw new IllegalStateException("Interpreter is closed or busy");
        running = true;
        try {
            return dispatch(handle, sdk, event, bytes);
        } finally {
            running = false;
        }
    }

    @Override public void close() {
        if (running) throw new IllegalStateException("Interpreter is busy");
        if (handle != 0) destroy(handle);
        handle = 0;
    }

    private static native long create(byte[][] files);
    private static native byte[] dispatch(long handle, Endpoint sdk, int event, byte[] bytes);
    private static native void destroy(long handle);
}
