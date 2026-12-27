package dev.minnow.benchmark;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.File;
import java.nio.file.Files;

/** Signed with the same ephemeral test key as the two otherwise unmodified release APKs. */
public final class Seed extends Instrumentation {
    public void onCreate(Bundle args) {
        try {
            File target = getTargetContext().getDatabasePath("minnow.db");
            Files.createDirectories(target.getParentFile().toPath());
            try (var input = getContext().getAssets().open("minnow.db")) {
                Files.copy(input, target.toPath());
            }
            finish(0, new Bundle());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
