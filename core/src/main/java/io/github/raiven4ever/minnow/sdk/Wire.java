package io.github.raiven4ever.minnow.sdk;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.nio.ByteBuffer;
import java.nio.BufferUnderflowException;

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

    public static Object decode(byte[] data) {
        ByteBuffer in = ByteBuffer.wrap(data);
        try {
            Object result = read(in, 0);
            if (in.hasRemaining()) throw new IllegalArgumentException("Trailing SDK data");
            return result;
        } catch (BufferUnderflowException e) {
            throw new IllegalArgumentException("Truncated SDK data", e);
        }
    }

    private static Object read(ByteBuffer in, int depth) {
        byte tag = in.get();
        return switch (tag) {
            case '0' -> null;
            case 'T', 'F' -> tag == 'T';
            case 'N' -> in.getDouble();
            case 'S' -> text(in);
            case 'A' -> array(in, depth);
            case '{' -> dictionary(in, depth);
            default -> throw new IllegalArgumentException("Bad type");
        };
    }

    private static List<Object> array(ByteBuffer in, int depth) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("Too many nested tables");
        int count = length(in);
        List<Object> list = new ArrayList<>(Math.min(count, 1024));
        for (int i = 0; i < count; i++) list.add(read(in, depth + 1));
        return list;
    }

    private static Map<String, Object> dictionary(ByteBuffer in, int depth) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("Too many nested tables");
        Map<String, Object> map = new ConcurrentHashMap<>();
        for (byte tag = in.get(); tag != '}'; tag = in.get()) {
            if (tag != STRING) throw new IllegalArgumentException("Expected field");
            String key = text(in);
            Object value = read(in, depth + 1);
            if (value == null || map.put(key, value) != null) throw new IllegalArgumentException("Invalid field");
        }
        return map;
    }

    private static String text(ByteBuffer in) {
        int size = length(in);
        String value = new String(in.array(), in.position(), size, StandardCharsets.UTF_8);
        in.position(in.position() + size);
        return value;
    }

    private static int length(ByteBuffer in) {
        int count = in.getInt();
        if (count < 0 || count > in.remaining()) throw new IllegalArgumentException("Invalid length");
        return count;
    }
}
