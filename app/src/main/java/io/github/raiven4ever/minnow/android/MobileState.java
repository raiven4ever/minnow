package io.github.raiven4ever.minnow.android;

import android.os.Bundle;
import io.github.raiven4ever.minnow.session.SavedState;

public final class MobileState {
    private MobileState() {}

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
