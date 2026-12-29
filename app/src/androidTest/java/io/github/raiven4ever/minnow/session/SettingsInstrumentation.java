package io.github.raiven4ever.minnow.session;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import io.github.raiven4ever.minnow.android.Mobile;
import java.io.IOException;
import java.util.UUID;

public final class SettingsInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle arguments) { start(); }

    @Override public void onStart() {
        var result = new Bundle();
        var host = new Mobile(getTargetContext(), UUID.randomUUID().toString());
        try {
            SettingsCheck.run(host);
            SettingsCheck.engines(host);
            new SurvivalCompletionCheck(this, new GameSettings(host)).run();
            result.putString("verified", "Settings, Survival replay, SQLite, Stockfish, Maia, Patricia on " + host.version());
            finish(Activity.RESULT_OK, result);
        } catch (AssertionError | IllegalArgumentException | IllegalStateException | IOException failure) {
            result.putString("failure", android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
