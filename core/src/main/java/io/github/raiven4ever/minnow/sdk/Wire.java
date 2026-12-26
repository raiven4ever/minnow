package io.github.raiven4ever.minnow.sdk;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class Wire {
    private static final int MAX_DEPTH = 64;
    private static final int STRING = 'S';
    private Wire() {}

    public static byte[] encode(Object value) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            write(out, value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static void write(DataOutputStream out, Object value) throws IOException {
        if (value == null) out.writeByte('0');
        else if (value instanceof Boolean flag) out.writeByte(flag ? 'T' : 'F');
        else if (value instanceof Number n) {
            out.writeByte('N');
            out.writeDouble(n.doubleValue());
        } else if (value instanceof String text) {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            out.writeByte('S');
            out.writeInt(bytes.length);
            out.write(bytes);
        } else writeTable(out, value);
    }

    private static void writeTable(DataOutputStream out, Object value) throws IOException {
        if (value instanceof Collection<?> list) {
            out.writeByte('A');
            out.writeInt(list.size());
            for (Object item : list) write(out, item);
        } else if (value instanceof Map<?, ?> map) {
            out.writeByte('{');
            for (var entry : map.entrySet()) {
                write(out, entry.getKey().toString());
                write(out, entry.getValue());
            }
            out.writeByte('}');
        } else throw new IllegalArgumentException("Unsupported SDK value " + value.getClass());
    }

    public static Object decode(byte[] bytes) {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            Object result = read(in, in.readByte(), 0);
            if (in.read() != -1) throw new IOException("Trailing input");
            return result;
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid SDK data", e);
        }
    }

    private static Object read(DataInputStream in, int type, int depth) throws IOException {
        return switch (type) {
            case '0' -> null;
            case 'T', 'F' -> type == 'T';
            case 'N' -> in.readDouble();
            case 'S' -> {
                byte[] bytes = new byte[length(in)];
                in.readFully(bytes);
                yield new String(bytes, StandardCharsets.UTF_8);
            }
            case 'A' -> array(in, depth);
            case '{' -> dictionary(in, depth);
            default -> throw new IOException("Bad type");
        };
    }

    private static List<Object> array(DataInputStream in, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("Too many nested tables");
        List<Object> list = new ArrayList<>();
        for (int count = length(in); count > 0; count--) list.add(read(in, in.readByte(), depth + 1));
        return list;
    }

    private static Map<String, Object> dictionary(DataInputStream in, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("Too many nested tables");
        Map<String, Object> map = new ConcurrentHashMap<>();
        for (int tag = in.readByte(); tag != '}'; tag = in.readByte()) {
            if (tag != STRING) throw new IOException("Expected field");
            String key = (String) read(in, tag, depth + 1);
            Object value = read(in, in.readByte(), depth + 1);
            if (value == null || map.put(key, value) != null) throw new IOException("Invalid field");
        }
        return map;
    }

    private static int length(DataInputStream in) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > in.available()) throw new IOException("Invalid length");
        return count;
    }
}
