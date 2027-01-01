package io.github.raiven4ever.minnow.session;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.raiven4ever.minnow.chess.GameLine;
import java.io.*;
import java.util.*;

/** Unauthenticated, serial reads from a fixed set of public endpoints. */
final class PublicGames {
    record Source(String type, String address, String branch, String folder, boolean recursive) {}
    record Response(String body, String etag, boolean unchanged) {}
    interface Http { Response get(String url, String etag) throws IOException; }
    interface Sink {
        void keep(String path);
        void replace(String path, String version, List<String> games, boolean incremental);
    }
    private final Http http;
    private final DirectorySource directory;
    private final Map<String,String> known;
    private final Sink sink;
    private static final String STANDARD = "standard";
    private static final int PAGE = 100;
    private static final String CHESS_API = "https://api.chess.com/pub/player/";

    PublicGames(Http http, DirectorySource directory, Map<String,String> known, Sink sink) {
        this.http = http;
        this.directory = directory;
        this.known = known;
        this.sink = sink;
    }

    void refresh(Source source, long since) throws IOException {
        String address = source.address.trim();
        switch (source.type) {
            case "Directory" -> local(source);
            case "GitHub" -> new PublicRepository(http, known, sink).refresh(source);
            case "Chess.com" -> chess(username(address));
            case "Lichess" -> lichess(username(address), since);
            default -> throw new IllegalArgumentException("Select a source.");
        }
    }

    static com.google.gson.JsonElement field(JsonObject value, String key) throws IOException {
        if (!value.has(key) || value.get(key).isJsonNull()) throw new IOException("Incomplete provider response.");
        return value.get(key);
    }

    private static String username(String name) {
        if (!name.matches("[A-Za-z0-9_-]{1,64}")) throw new IllegalArgumentException("Check the public username.");
        return name.toLowerCase(Locale.ROOT);
    }

    private void local(Source source) throws IOException {
        for (var file : directory.files(source.address, source.recursive)) {
            if (!file.version().isEmpty() && file.version().equals(known.get(file.path()))) sink.keep(file.path());
            else sink.replace(file.path(), file.version(), GameLine.split(PublicHttp.read(file.reader().open())), false);
        }
    }

    private JsonObject json(String url) throws IOException {
        return JsonParser.parseString(http.get(url, "").body).getAsJsonObject();
    }

    private void chess(String user) throws IOException {
        String root = CHESS_API + user + "/games/";
        for (var entry : field(json(root + "archives"), "archives").getAsJsonArray()) {
            String url = entry.getAsString();
            if (!url.startsWith(root) || !url.substring(root.length()).matches("\\d{4}/\\d{2}"))
                throw new IOException("Unexpected archive URL.");
            var response = http.get(url + "/pgn", known.getOrDefault(url, ""));
            if (response.unchanged) sink.keep(url);
            else sink.replace(url, response.etag, GameLine.split(response.body), false);
        }
    }

    private void lichess(String user, long since) throws IOException {
        String root = "https://lichess.org/api/games/user/" + user + "?pgnInJson=true&max=" + PAGE + "&since=" + since;
        long until = System.currentTimeMillis();
        List<String> lines = new ArrayList<>();
        do {
            var response = http.get(root + "&until=" + until, "");
            lines.clear();
            long next = until;
            int count = 0;
            for (String row : response.body.split("\n")) {
                if (row.isBlank()) continue;
                var game = JsonParser.parseString(row).getAsJsonObject();
                next = Math.min(next, field(game, "createdAt").getAsLong() - 1);
                if (STANDARD.equals(field(game, "variant").getAsString())) lines.add(field(game, "pgn").getAsString());
                count++;
            }
            sink.replace("history", "", List.copyOf(lines), since > 0);
            if (count < PAGE) return;
            if (next >= until) throw new IOException("Overlapping history pages. Retry later.");
            until = next;
        } while (until > since);
    }
}
