package dev.minnow.benchmark;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.math.BigInteger;

/** Signed with the same ephemeral test key as the two otherwise unmodified release APKs. */
public final class Seed extends Instrumentation {
    public void onCreate(Bundle args) {
        try {
            File target = getTargetContext().getDatabasePath("minnow.db");
            Files.createDirectories(target.getParentFile().toPath());
            try (var input = getContext().getAssets().open("minnow.db")) {
                Files.copy(input, target.toPath());
            }
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(target.toPath()));
            Bundle proof = new Bundle();
            proof.putString("fixture_sha256", String.format(java.util.Locale.ROOT, "%064x", new BigInteger(1, digest)));
            finish(android.app.Activity.RESULT_OK, proof);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
