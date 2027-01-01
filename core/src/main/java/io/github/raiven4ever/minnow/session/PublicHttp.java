package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.PublicGames.Response;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

final class PublicHttp {
    private static final String LICHESS = "lichess.org";
    private static final int LIMITED = 429;
    private PublicHttp() {}

    static String read(InputStream input) throws IOException {
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var buffer = new char[8192];
            var text = new StringBuilder();
            for (int count = reader.read(buffer); count >= 0; count = reader.read(buffer)) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                if (text.length() > 32 * 1024 * 1024) throw new IOException("Split PGN files larger than 32 MB.");
                text.append(buffer, 0, count);
            }
            return text.toString();
        }
    }

    static Response request(String address, String tag) throws IOException {
        var target = checked(address);
        var connection = (HttpsURLConnection) target.toURL().openConnection();
        return fetch(target, connection, tag);
    }

    private static URI checked(String address) throws IOException {
        var target = URI.create(address);
        if (!"https".equals(target.getScheme()) || !Set.of("api.github.com", "raw.githubusercontent.com",
                "api.chess.com", LICHESS).contains(target.getHost())) throw new IOException("Unsupported provider.");
        return target;
    }

    private static Response fetch(URI target, HttpsURLConnection connection, String tag) throws IOException {
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(45000);
            connection.setRequestProperty("User-Agent", "Minnow/1 (https://github.com/raiven4ever/minnow)");
            if (LICHESS.equals(target.getHost())) connection.setRequestProperty("Accept", "application/x-ndjson");
            if (!tag.isEmpty()) connection.setRequestProperty("If-None-Match", tag);
            int code = connection.getResponseCode();
            if (code == HttpsURLConnection.HTTP_NOT_MODIFIED) return new Response("", tag, true);
            if (code == LIMITED || code == HttpsURLConnection.HTTP_FORBIDDEN) throw new IOException("Access limited. Wait before refreshing.");
            if (code != HttpsURLConnection.HTTP_OK) throw new IOException("Public source unavailable (HTTP " + code + ").");
            return new Response(read(connection.getInputStream()), Objects.toString(connection.getHeaderField("ETag"), ""), false);
        } finally {
            connection.disconnect();
        }
    }

}
