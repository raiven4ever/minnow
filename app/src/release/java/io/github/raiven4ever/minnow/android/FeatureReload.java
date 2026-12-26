package io.github.raiven4ever.minnow.android;

import android.content.Context;
import io.github.raiven4ever.minnow.sdk.FeatureHost;

/** Releases only load packaged assets. */
final class FeatureReload implements AutoCloseable {
    FeatureReload(Context context, FeatureHost host) {}
    @Override public void close() {}
}
