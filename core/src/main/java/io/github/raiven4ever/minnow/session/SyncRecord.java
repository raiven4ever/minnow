package io.github.raiven4ever.minnow.session;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

record SyncRecord(String key, long stamp, List<String> values, List<List<String>> history) {
    static final Gson JSON = new Gson();

    static SyncRecord of(String key, long stamp, List<String> values, List<List<String>> events) {
        return new SyncRecord(key, stamp, values, events);
    }

    static String hash(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return String.format(Locale.ROOT, "%064x", new java.math.BigInteger(1, bytes));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    static String key(SyncTable table, List<String> row) {
        return table.name() + "/" + hash(JSON.toJson(row.subList(0, table.keys)));
    }

    SyncTable table() { return SyncTable.valueOf(key.substring(0, key.indexOf('/'))); }
    String fingerprint() { return deleted() ? "" : hash(JSON.toJson(values) + JSON.toJson(history)); }
    boolean deleted() { return values.isEmpty(); }

    boolean newer(SyncRecord prior) {
        if (prior == null || stamp != prior.stamp) return prior == null || stamp > prior.stamp;
        return fingerprint().compareTo(prior.fingerprint()) > 0;
    }

    SyncRecord at(long time) { return new SyncRecord(key, time, values, history); }

    static SyncRecord removed(String key, long stamp) {
        return new SyncRecord(key, stamp, Collections.emptyList(), Collections.emptyList());
    }
}
