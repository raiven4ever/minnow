package io.github.raiven4ever.minnow.sdk;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Only source modules from the application archive can be required. */
public final class FeatureBundle {
    private static final int MODULE_LIMIT = 65536;
    private static final Pattern MODULE = Pattern.compile("(?:[a-zA-Z0-9_-]+/)*[a-zA-Z0-9_-]+\\.luau");
    private final byte[][] modules;

    private FeatureBundle(List<byte[]> modules) {
        this.modules = modules.toArray(new byte[0][]);
    }

    public void writeTo(DataOutputStream out) throws IOException {
        out.writeInt(modules.length / 2);
        for (byte[] bytes : modules) {
            out.writeInt(bytes.length);
            out.write(bytes);
        }
    }

    public Interpreter open() { return new Interpreter(modules); }

    public static FeatureBundle load(InputStream stream) throws IOException {
        List<byte[]> modules = new ArrayList<>();
        byte[] buffer = new byte[MODULE_LIMIT + 1];
        Set<String> names = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (!MODULE.matcher(name).matches()
                        || names.size() >= 128 || !names.add(name))
                    throw new IOException("Unexpected module " + name);
                modules.add(name.substring(0, name.lastIndexOf('.')).getBytes(StandardCharsets.UTF_8));
                modules.add(readModule(zip, buffer, name));
            }
        }
        if (!names.contains("main.luau") || !names.contains("sdk/loader.luau"))
            throw new IOException("Missing application or module loader");
        return new FeatureBundle(modules);
    }

    private static byte[] readModule(InputStream stream, byte[] buffer, String name) throws IOException {
        int size = 0;
        while (size <= MODULE_LIMIT) {
            int n = stream.read(buffer, size, buffer.length - size);
            if (n < 0) return Arrays.copyOf(buffer, size);
            size += n;
        }
        throw new IOException(name + " exceeds 64 KiB");
    }
}
