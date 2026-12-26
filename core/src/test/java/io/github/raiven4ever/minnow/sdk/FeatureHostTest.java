package io.github.raiven4ever.minnow.sdk;

import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;

public class FeatureHostTest {
    private static final String MAIN = "main.luau";
    private final Queue<Runnable> worker = new ArrayDeque<>();
    private final Queue<Runnable> main = new ArrayDeque<>();
    private final List<FeatureBundle> shown = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();

    private FeatureHost host() { return new FeatureHost(worker::add, main::add, shown::add, errors::add); }

    private static InputStream archive(String entry, int size) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("sdk/loader.luau"));
            zip.write(1);
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(new byte[size]);
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }

    private void load(FeatureHost host, String entry) {
        host.load(() -> archive(entry, 1));
        worker.remove().run();
        main.remove().run();
    }

    @Test public void invalidBundleCannotReplaceLastGoodAndNextLoadRecovers() {
        try (var host = host()) {
            load(host, MAIN);
            FeatureBundle good = shown.get(0);
            load(host, "../main.luau");
            assertEquals(1, shown.size());
            assertSame(good, shown.get(0));
            assertTrue(errors.get(0).contains("../main"));
            load(host, MAIN);
            assertEquals(2, shown.size());
        }
    }

    @Test public void newerGenerationAndCloseDiscardQueuedResults() {
        Runnable afterClose;
        try (var active = host()) {
            afterClose = () -> active.load(() -> archive(MAIN, 1));
            afterClose.run();
            worker.remove().run();
            active.load(() -> archive("missing.luau", 1));
            main.remove().run();
            assertTrue(shown.isEmpty());
            worker.remove().run();
        }
        main.remove().run();
        assertTrue(errors.isEmpty());
        afterClose.run();
        assertTrue(worker.isEmpty());
    }

    @Test public void nativeLoadFailureAndCorruptArchiveRecover() {
        try (var host = host()) {
            host.load(() -> { throw new UnsatisfiedLinkError("unavailable"); });
            worker.remove().run();
            main.remove().run();
            assertTrue(errors.get(0).contains("unavailable"));
            assertTrue(shown.isEmpty());
            load(host, MAIN);
            assertEquals(1, shown.size());
        }
        assertThrows(IOException.class, () -> FeatureBundle.load(new ByteArrayInputStream(new byte[0])));
        assertThrows(IOException.class, () -> FeatureBundle.load(archive(MAIN, 65537)));
        assertThrows(IOException.class, () -> FeatureBundle.load(archive("features/main.luau", 1)));
    }
}
