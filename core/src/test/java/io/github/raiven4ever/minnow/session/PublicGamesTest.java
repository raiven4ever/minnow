package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.PublicGames.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PublicGamesTest implements PublicGames.Sink {
    private final List<String> saved = new ArrayList<>();
    private final List<String> unchanged = new ArrayList<>();
    private final Map<String,String> known = new java.util.concurrent.ConcurrentHashMap<>();
    private static final String ARCHIVE = "https://api.chess.com/pub/player/player/games/2025/01";
    private static final String PGN = "[White \"A\"]\n\n1. e4 {a\n[comment]\n} e5 1-0\n\n[White \"B\"]\n\n1. d4 d5 0-1";
    private static final Source REPO = new Source("GitHub", "https://github.com/user/games", "games/new", "set", true);

    @Override public void keep(String path) { unchanged.add(path); }

    @Override public void replace(String path, String version, List<String> games, boolean incremental) {
        saved.addAll(games);
        known.put(path, version);
        assertEquals("history".equals(path), incremental);
    }

    private PublicGames provider(Http http) {
        return new PublicGames(http, (path, recursive) -> List.of(), known, this);
    }

    @Test public void directorySkipsUnchangedFiles() throws IOException {
        DirectorySource source = (path, recursive) -> {
            assertTrue(recursive);
            return List.of(new DirectorySource.File("group/sample.pgn", "1",
                    () -> new ByteArrayInputStream(PGN.getBytes(StandardCharsets.UTF_8))));
        };
        var games = new PublicGames((url, tag) -> { throw new AssertionError(url); }, source, known, this);
        var folder = new Source("Directory", "folder", "", "", true);
        games.refresh(folder, 0);
        games.refresh(folder, 0);
        assertEquals(2, saved.size());
        assertEquals(List.of("group/sample.pgn"), unchanged);
    }

    @Test public void repositoryPinsRevisionAndChecksDirectory() throws IOException {
        var games = provider((url, tag) -> {
            if (url.endsWith("/commits/games%2Fnew")) return response("{\"sha\":\"revision\"}");
            if (url.endsWith("/git/trees/revision?recursive=1")) return response("""
                    {"truncated":false,"tree":[{"type":"blob","sha":"1","path":"set/a b.PGN"},
                        {"type":"blob","sha":"2","path":"other/c.pgn"}]}
                    """);
            assertEquals("https://raw.githubusercontent.com/user/games/revision/set/a%20b.PGN", url);
            return response(PGN);
        });
        games.refresh(REPO, 0);
        games.refresh(REPO, 0);
        assertEquals(2, saved.size());
        assertEquals(List.of("set/a b.PGN"), unchanged);
        assertThrows(IOException.class, () -> provider((url, tag) -> response("{}")).refresh(REPO, 0));
        assertThrows(IOException.class, () -> provider((url, tag) -> { throw new IOException("private"); }).refresh(REPO, 0));
    }

    private static Response response(String body) { return new Response(body, "version", false); }

    @Test public void conditionalArchive() throws IOException {
        var source = new Source("Chess.com", "Player", "", "", false);
        var games = provider((url, tag) -> {
            if (url.endsWith("/archives")) return response("{\"archives\":[\"" + ARCHIVE + "\"]}");
            assertEquals(ARCHIVE + "/pgn", url);
            return tag.isEmpty() ? response(PGN) : new Response("", tag, true);
        });
        games.refresh(source, 0);
        games.refresh(source, 0);
        assertEquals(List.of(ARCHIVE), unchanged);
        assertEquals(2, saved.size());
    }

    @Test public void publicHistoryPagesByTimestamp() throws IOException {
        String line = "{\"createdAt\":500,\"variant\":\"standard\",\"pgn\":\"1. e4 e5 1-0\"}\n";
        var games = provider((url, tag) -> {
            assertTrue(url.contains("since=120&until="));
            return response(url.endsWith("until=499") ? line.replace("500", "400") : line.repeat(100));
        });
        games.refresh(new Source("Lichess", "Someone", "", "", false), 120);
        assertEquals(101, saved.size());
    }
}
