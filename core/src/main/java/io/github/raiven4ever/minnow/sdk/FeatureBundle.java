package io.github.raiven4ever.minnow.sdk;

import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import io.github.raiven4ever.minnow.training.RecallOptions.Section;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Immutable descriptions only. Bindings never carry callbacks or live application state. */
public final class FeatureBundle {
    public interface Interpreter {
        byte[] evaluate(byte[] sdk, byte[] module);
    }

    public record Fields(String hint, List<Key> keys) {
        public Fields {
            keys = Collections.unmodifiableList(new ArrayList<>(keys));
        }
    }

    private static final String OVERVIEW_PATH = "features/recall/overview.luau";
    private static final int MODULE_LIMIT = 65536;
    private static final byte SUCCESS = '0';
    private final Map<Section, Fields> sections = new ConcurrentHashMap<>();
    private final Map<String, List<Screens.Part>> screens = new ConcurrentHashMap<>();
    private Overview screen;

    public List<Screens.Part> parts(String name) { return Objects.requireNonNull(screens.get(name), name); }

    private FeatureBundle() {}

    public Overview overview() { return screen; }

    public Fields fields(Section section) { return sections.get(section); }

    public static FeatureBundle load(InputStream stream, Interpreter interpreter) throws IOException {
        Map<String, byte[]> files = read(stream);
        byte[] sdk = files.remove("sdk/UI.luau");
        if (sdk == null) throw new IOException("Expected sdk/UI.luau");
        FeatureBundle result = new FeatureBundle();
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            String path = file.getKey();
            try {
                result.register(path, decode(interpreter.evaluate(sdk, file.getValue())));
            } catch (IllegalArgumentException problem) {
                throw new IOException(path + " — " + problem.getMessage(), problem);
            }
        }
        if (result.screen == null || !result.sections.keySet().containsAll(EnumSet.allOf(Section.class))
                || !result.screens.keySet().containsAll(Screens.names()))
            throw new IOException("Missing screen or Recall section");
        return result;
    }

    private static String[] decode(byte[] bytes) {
        if (bytes.length == 0) throw new IllegalArgumentException("Missing interpreter response");
        String output = new String(bytes, 1, bytes.length - 1, StandardCharsets.UTF_8);
        if (bytes[0] != SUCCESS) throw new IllegalArgumentException(output);
        String[] tokens = output.split("\n", -1);
        for (String token : tokens) {
            validateText(token);
        }
        return tokens;
    }

    private static void validateText(String token) {
        if (token.length() > 512 || token.chars().allMatch(Character::isWhitespace)
                || token.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid field or text");
    }

    private void register(String path, String[] tokens) {
        if (OVERVIEW_PATH.equals(path)) {
            screen = new Overview(tokens);
            return;
        }
        if (path.startsWith("features/") && "screen".equals(tokens[0])) {
            String name = path.substring("features/".length(), path.length() - ".luau".length());
            screens.put(name, Screens.parse(name, tokens));
            return;
        }
        registerFields(path, tokens);
    }

    private void registerFields(String path, String[] tokens) {
        if (!path.startsWith("features/recall/settings/") || tokens.length < 4 || !"section".equals(tokens[0]))
            throw new IllegalArgumentException("Expected a settings section");
        Section section = Section.valueOf(tokens[1]);
        Fields fields = new Fields(tokens[2], orderedFields(section, tokens));
        if (sections.put(section, fields) != null)
            throw new IllegalArgumentException("Duplicate section " + section);
    }

    private static List<Key> orderedFields(Section section, String[] tokens) {
        List<Key> keys = new ArrayList<>();
        EnumSet<Key> required = EnumSet.noneOf(Key.class);
        for (Key field : Key.values()) if (field.section == section) required.add(field);
        for (int i = 3; i < tokens.length; i++) {
            Key key = Key.valueOf(tokens[i]);
            if (!required.remove(key)) throw new IllegalArgumentException("Unexpected or repeated field " + key);
            keys.add(key);
        }
        if (!required.isEmpty()) throw new IllegalArgumentException("Missing fields " + required);
        return keys;
    }

    private static Map<String, byte[]> read(InputStream stream) throws IOException {
        Map<String, byte[]> files = new ConcurrentHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (!name.endsWith(".luau") || files.size() >= 128 || files.containsKey(name))
                    throw new IOException("Unexpected module " + name);
                files.put(name, readModule(zip, name));
            }
        }
        return files;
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
