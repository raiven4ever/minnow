package io.github.raiven4ever.minnow.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import io.github.raiven4ever.minnow.session.*;
import java.io.*;

public final class Mobile implements Platform {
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

    @Override public String getString(Text key, Object... arguments) {
        return context.getString(MobileText.id(key), arguments);
    }

    @Override public void postDelayed(Runnable action, long delay) { main.postDelayed(action, delay); }

    public static void save(SavedState saved, Bundle bundle) {
        Bundle data = new Bundle();
        saved.save(data::putString);
        bundle.putBundle("training", data);
    }

    public static SavedState restore(Bundle bundle) {
        SavedState result = new SavedState();
        Bundle data = bundle.getBundle("training");
        if (data != null) data.keySet().forEach(key -> result.putString(key, data.getString(key)));
        return result;
    }
}
