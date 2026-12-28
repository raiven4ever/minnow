package io.github.raiven4ever.minnow.desktop;

import io.github.raiven4ever.minnow.sdk.*;
import io.github.raiven4ever.minnow.session.Workspace;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.zip.ZipInputStream;

/** One private binary stream per workspace. Only the packaged SDK transport is run by Lute directly. */
public final class Lute implements Machine {
    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(job -> {
        Thread thread = new Thread(job, "Luau timeout");
        thread.setDaemon(true);
        return thread;
    });
    private static Path runner;
    private final Process process;
    private final DataInputStream input;
    private final DataOutputStream output;

    private static synchronized Path install() throws IOException {
        if (runner != null) return runner;
        Path dir = Files.createTempDirectory("Minnow-");
        dir.toFile().deleteOnExit();
        Path exe = dir.resolve("lute.exe");
        try (var stream = Lute.class.getResourceAsStream("/lute.exe")) {
            if (stream == null) throw new IOException("Missing Lute runtime");
            Files.copy(stream, exe);
        }
        exe.toFile().deleteOnExit();
        Path workspace = Files.createDirectory(dir.resolve("luau"));
        workspace.toFile().deleteOnExit();
        Path script = workspace.resolve("stdio.luau");
        try (var zip = new ZipInputStream(DesktopFeatures.packaged())) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals("sdk/stdio.luau")) {
                    Files.copy(zip, script);
                    script.toFile().deleteOnExit();
                    runner = exe;
                    return exe;
                }
            }
        }
        throw new IOException("Missing transport");
    }

    private static Process start() throws IOException {
        Path executable = install();
        return new ProcessBuilder(executable.toString(), "luau/stdio.luau")
                .directory(executable.getParent().toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
    }

    /** Start the transport while Compose initializes. The workspace still supplies every module. */
    public static final class Launcher implements Workspace.Factory, AutoCloseable {
        private CompletableFuture<Process> pending = CompletableFuture.supplyAsync(() -> {
            try {
                return start();
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        });

        @Override public synchronized Lute open(FeatureBundle bundle) throws IOException {
            var first = pending;
            pending = null;
            try {
                return first == null ? new Lute(bundle) : new Lute(bundle, first.join());
            } catch (CompletionException failure) {
                throw new IOException("Cannot start Lute", failure.getCause());
            }
        }

        @Override public synchronized void close() {
            if (pending != null) pending.thenAccept(Process::destroyForcibly);
            pending = null;
        }
    }

    public Lute(FeatureBundle bundle) throws IOException {
        this(bundle, start());
    }

    private Lute(FeatureBundle bundle, Process child) throws IOException {
        process = child;
        input = new DataInputStream(new BufferedInputStream(process.getInputStream()));
        output = new DataOutputStream(new BufferedOutputStream(process.getOutputStream()));
        try {
            bundle.writeTo(output);
        } catch (IOException failure) {
            close();
            throw failure;
        }
    }

    private byte[] packet() throws IOException {
        int size = input.readInt();
        if (size < 0 || size > 32 * 1024 * 1024) throw new IOException("Invalid Luau response size");
        byte[] data = new byte[size];
        input.readFully(data);
        return data;
    }

    @Override public byte[] step(Interpreter.Endpoint sdk, int event, byte[] bytes) {
        var timeout = WATCHDOG.schedule(process::destroyForcibly, 5, TimeUnit.SECONDS);
        try {
            output.writeInt(event);
            byte[] payload = bytes;
            while (true) {
                output.writeInt(payload.length);
                output.write(payload);
                output.flush();
                String method = new String(packet(), StandardCharsets.UTF_8);
                byte[] result = packet();
                if (method.isEmpty()) return result;
                payload = sdk.invoke(method, result);
            }
        } catch (IOException problem) {
            throw new UncheckedIOException("Luau session ended", problem);
        } finally {
            timeout.cancel(false);
        }
    }

    @Override public void close() { process.destroyForcibly(); }
}
