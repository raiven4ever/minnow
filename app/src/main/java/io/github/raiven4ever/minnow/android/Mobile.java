package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import io.github.raiven4ever.minnow.session.*;
import java.io.*;

public final class Mobile implements Platform {
    @Override public DirectorySource directory() { return new MobileTree(context.getContentResolver()); }

    @Override public boolean charging() {
        var battery = context.getSystemService(android.os.BatteryManager.class);
        return battery != null && battery.isCharging();
    }

    @Override public String version() { return io.github.raiven4ever.minnow.BuildConfig.VERSION_NAME; }

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final String prefix;
    public Mobile(Context context) { this(context, ""); }
    public Mobile(Context context, String prefix) {
        this.context = context.getApplicationContext();
        this.prefix = prefix;
    }

    @Override public Database.Connection database(String name, int version, Database.Schema schema) {
        return new MobileDatabase.Helper(context, name, version, schema);
    }

    @Override public Preferences preferences(String name) { return wrap(context.getSharedPreferences(prefix + name, 0)); }
    public static Preferences wrap(SharedPreferences source) { return new MobilePreferences(source); }
    @Override public InputStream asset(String name) throws IOException { return context.getAssets().open(name); }
    @Override public String executable(String engine) {
        return context.getApplicationInfo().nativeLibraryDir + "/lib" + engine + ".so";
    }

    @Override public String model() throws IOException {
        File model = new File(context.getCacheDir(), "maia3-5m-v020.onnx");
        if (!model.isFile()) Model.install(context, model);
        return model.getAbsolutePath();
    }

    @Override public void postDelayed(Runnable action, long delay) { main.postDelayed(action, delay); }
}
