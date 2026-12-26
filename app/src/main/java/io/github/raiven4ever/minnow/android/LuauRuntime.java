package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import io.github.raiven4ever.minnow.sdk.FeatureBundle;
import io.github.raiven4ever.minnow.sdk.FeatureHost;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class LuauRuntime implements AutoCloseable {
    private static final String TAG = "MinnowLuau";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final FeatureHost host;
    private final FeatureReload reload;

    public LuauRuntime(Context context, Consumer<FeatureBundle> publish, Consumer<String> failure) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        host = new FeatureHost(worker, main::post, LuauRuntime::interpret, bundle -> {
            publish.accept(bundle);
            Log.i(TAG, "Loaded features");
        }, error -> {
            Log.e(TAG, error);
            failure.accept(error);
        });
        host.load(() -> app.getAssets().open("features.zip"));
        reload = new FeatureReload(app, host);
    }

    private static byte[] interpret(byte[] sdk, byte[] module) {
        System.loadLibrary("minnow");
        return io.github.raiven4ever.minnow.sdk.Interpreter.evaluate(sdk, module);
    }

    @Override public void close() {
        host.close();
        reload.close();
        worker.shutdown();
    }
}
