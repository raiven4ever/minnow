package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.sdk.*;
import java.awt.EventQueue;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class DesktopFeatures implements AutoCloseable {
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final FeatureHost host;
    private byte[] previous;

    public DesktopFeatures(Consumer<FeatureBundle> publish, Consumer<String> failure) {
        host = new FeatureHost(worker, EventQueue::invokeLater, publish, failure);
        host.load(DesktopFeatures::packaged);
        String workspace = System.getProperty("minnow.workspace");
        if (workspace != null) {
            Path root = Path.of(workspace);
            worker.scheduleWithFixedDelay(() -> refresh(root), 500, 500, TimeUnit.MILLISECONDS);
        }
    }

    static InputStream packaged() throws IOException {
        InputStream stream = DesktopFeatures.class.getResourceAsStream("/features.zip");
        if (stream == null) throw new IOException("Missing application archive");
        return stream;
    }

    private void refresh(Path root) {
        try {
            byte[] current = snapshot(root);
            if (Arrays.equals(previous, current)) return;
            previous = current;
            host.load(() -> new ByteArrayInputStream(current));
        } catch (IOException | UncheckedIOException error) {
            System.err.println("Luau reload: " + error);
        }
    }

    static byte[] snapshot(Path root) throws IOException {
        var result = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(result); var files = Files.walk(root)) {
            zip.setLevel(0);
            for (Path file : files.filter(p -> p.toString().endsWith(".luau")).sorted().limit(129).toList()) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                ZipEntry entry = new ZipEntry(root.relativize(file).toString().replace('\\', '/'));
                entry.setTime(0);
                zip.putNextEntry(entry);
                try (InputStream source = Files.newInputStream(file)) {
                    zip.write(source.readNBytes(65537));
                }
                zip.closeEntry();
            }
        }
        return result.toByteArray();
    }

    @Override public void close() {
        host.close();
        worker.shutdownNow();
    }
}
