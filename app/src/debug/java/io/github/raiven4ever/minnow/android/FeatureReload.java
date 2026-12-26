package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.os.FileObserver;
import io.github.raiven4ever.minnow.sdk.FeatureHost;
import java.io.File;

/** Only atomic replacement inside this debuggable application's private files triggers reload. */
final class FeatureReload implements AutoCloseable {
    private final FileObserver observer;

    FeatureReload(Context context, FeatureHost host) {
        File directory = context.getFilesDir();
        File bundle = new File(directory, "features.zip");
        observer = new FileObserver(directory.getAbsolutePath(), FileObserver.MOVED_TO) {
            @Override public void onEvent(int event, String path) {
                if (bundle.getName().equals(path)) host.load(() -> context.openFileInput(bundle.getName()));
            }
        };
        observer.startWatching();
    }

    @Override public void close() { observer.stopWatching(); }
}
