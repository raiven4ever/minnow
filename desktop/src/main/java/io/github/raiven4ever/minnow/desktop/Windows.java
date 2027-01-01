package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.session.*;
import java.awt.EventQueue;
import java.io.*;
import java.nio.file.*;
import java.util.Map;
import java.util.concurrent.*;

public final class Windows implements Platform {
    @Override public DirectorySource directory() {
        return (folder, recursive) -> {
            Path root = Path.of(folder);
            if (!Files.isDirectory(root)) throw new IOException("Choose an accessible directory.");
            try (var paths = Files.walk(root, recursive ? Integer.MAX_VALUE : 1)) {
                return paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                        && path.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".pgn"))
                        .map(path -> new DirectorySource.File(root.relativize(path).toString(),
                                path.toFile().lastModified() + "/" + path.toFile().length(), () -> Files.newInputStream(path)))
                        .toList();
            }
        };
    }

    private interface Power extends com.sun.jna.win32.StdCallLibrary {
        Power API = com.sun.jna.Native.load("kernel32", Power.class);
        int GetSystemPowerStatus(byte[] status);
    }

    @Override public boolean charging() {
        byte[] status = new byte[12];
        return Power.API.GetSystemPowerStatus(status) != 0 && status[0] == 1;
    }

    @Override public String version() { return System.getProperty("minnow.version", "Development"); }

    private final Path folder;
    private final Path engines;
    private final Map<String,Preferences> files = new ConcurrentHashMap<>();
    private final ScheduledExecutorService timers = Executors.newSingleThreadScheduledExecutor();

    public Windows(Path folder, Path engines) throws IOException {
        this.folder = Files.createDirectories(folder);
        this.engines = engines;
    }

    public static Windows open() throws IOException {
        String root = System.getenv().getOrDefault("LOCALAPPDATA", System.getProperty("user.home"));
        return new Windows(profile(Path.of(root)), Path.of(System.getProperty("minnow.engines","engines")).toAbsolutePath());
    }

    static Path profile(Path local) {
        Path legacy = local.resolve("Minnow");
        Path data = local.resolve("MinnowData");
        // Unpackaged users may still have a pre-MSI database.
        return Files.exists(legacy.resolve("minnow.db")) && !Files.exists(data.resolve("minnow.db")) ? legacy : data;
    }

    @Override public Database.Connection database(String name, int version, Database.Schema schema) {
        return new Sqlite("jdbc:sqlite:" + (name == null ? ":memory:" : folder.resolve(name)), version, schema);
    }

    @Override public Preferences preferences(String name) {
        return files.computeIfAbsent(name, key -> new Settings(folder.resolve(key + ".properties")));
    }
    @Override public InputStream asset(String name) throws IOException {
        InputStream stream = Windows.class.getResourceAsStream("/" + name);
        if (stream == null) throw new FileNotFoundException(name);
        return stream;
    }
    @Override public String executable(String engine) {
        if (!"patricia".equals(engine) && !"stockfish".equals(engine)) throw new IllegalArgumentException("Unknown engine");
        return engines.resolve(engine + ".exe").toString();
    }
    @Override public String model() { return engines.resolve("maia3_5m.onnx").toString(); }
    @Override public void postDelayed(Runnable action, long delay) {
        if (delay == 0) EventQueue.invokeLater(action);
        else timers.schedule(() -> EventQueue.invokeLater(action), delay, TimeUnit.MILLISECONDS);
    }
    public void shutdown() { timers.shutdownNow(); }
}
