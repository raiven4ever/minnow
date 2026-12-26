package io.github.raiven4ever.minnow.sdk;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Only source modules from the application archive can be required. */
public final class FeatureBundle {
    private static final int MODULE_LIMIT = 65536;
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
        Set<String> names = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (!name.matches("(?:[a-zA-Z0-9_-]+/)*[a-zA-Z0-9_-]+\\.luau")
                        || names.size() >= 128 || !names.add(name))
                    throw new IOException("Unexpected module " + name);
                modules.add(name.substring(0, name.lastIndexOf('.')).getBytes(StandardCharsets.UTF_8));
                modules.add(readModule(zip, name));
            }
        }
        if (!names.contains("main.luau") || !names.contains("sdk/loader.luau"))
            throw new IOException("Missing application or module loader");
        return new FeatureBundle(modules);
    }

    private static byte[] readModule(ZipInputStream zip, String name) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int count = zip.read(buffer); count != -1; count = zip.read(buffer)) {
            if (bytes.size() + count > MODULE_LIMIT) throw new IOException(name + " exceeds 64 KiB");
            bytes.write(buffer, 0, count);
        }
        return bytes.toByteArray();
    }
}
