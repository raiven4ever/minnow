package io.github.raiven4ever.minnow.session;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class Args {
    private final Map<?, ?> fields;
    Args(Map<?, ?> fields) { this.fields = Collections.unmodifiableMap(fields); }
    public String text(Object key) { return (String) fields.get(key.toString()); }
    public boolean flag(Object key) { return Boolean.TRUE.equals(fields.get(key.toString())); }
    public int n(Object key) { return ((Number) fields.get(key.toString())).intValue(); }
    long id(Object key) { return Long.parseLong(text(key)); }
    Args object(Object key) { return new Args((Map<?, ?>) fields.get(key.toString())); }
    public List<?> list(Object key) {
        Object value = fields.get(key.toString());
        if (value instanceof Map<?, ?> map && map.isEmpty()) return Collections.emptyList();
        return (List<?>) value;
    }
    static Map<String, Object> dict(Object... fields) {
        Map<String, Object> map = new ConcurrentHashMap<>(fields.length);
        for (int i = 0; i < fields.length; i += 2)
            if (fields[i+1] != null) map.put(fields[i].toString(), fields[i+1]);
        return map;
    }
    static <T,R> List<R> map(Collection<T> items, Function<T,R> convert) {
        List<R> values = new ArrayList<>(items.size());
        for (T item : items) values.add(convert.apply(item));
        return values;
    }
    static String lower(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }
    static Practice.Page page(String name) { return Practice.Page.valueOf(name.toUpperCase(Locale.ROOT)); }
}
