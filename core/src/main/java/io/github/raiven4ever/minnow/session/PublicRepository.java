package io.github.raiven4ever.minnow.session;

import com.google.gson.JsonObject;
import io.github.raiven4ever.minnow.chess.GameLine;
import io.github.raiven4ever.minnow.session.PublicGames.*;
import static io.github.raiven4ever.minnow.session.PublicGames.field;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

record PublicRepository(Http http, Map<String,String> known, Sink sink) {
    private JsonObject json(String url) throws IOException {
        return com.google.gson.JsonParser.parseString(http.get(url, "").body()).getAsJsonObject();
    }

    private static String encode(String text) throws IOException {
        return URLEncoder.encode(text, StandardCharsets.UTF_8.name()).replace("+", "%20");
    }

    void refresh(Source source) throws IOException {
        String repo = source.address().trim().replaceFirst("/$", "").replaceFirst("\\.git$", "");
        if (!repo.matches("https://github\\.com/[\\w.-]+/[\\w.-]+"))
            throw new IllegalArgumentException("Enter a public https://github.com/owner/repository URL.");
        String path = repo.substring("https://github.com/".length());
        String api = "https://api.github.com/repos/" + path;
        String ref = source.branch().isBlank() ? field(json(api), "default_branch").getAsString() : source.branch().trim();
        String folder = source.folder().trim().replaceAll("^/+|/+$", "");
        String commit = field(json(api + "/commits/" + encode(ref)), "sha").getAsString();
        String tree = api + "/git/trees/" + commit;
        JsonObject root = json(tree + "?recursive=1");
        String raw = "https://raw.githubusercontent.com/" + path + "/" + commit + "/";
        if (field(root, "truncated").getAsBoolean()) descend(api, tree, "", folder, raw);
        else entries(api, root, "", folder, false, raw);
    }

    private void descend(String api, String tree, String prefix, String folder, String raw) throws IOException {
        entries(api, json(tree), prefix, folder, true, raw);
    }

    private void entries(String api, JsonObject root, String prefix, String folder, boolean recursive, String raw) throws IOException {
        for (var child : field(root, "tree").getAsJsonArray()) {
            var node = child.getAsJsonObject();
            String path = prefix + field(node, "path").getAsString();
            String sha = field(node, "sha").getAsString();
            String type = field(node, "type").getAsString();
            if (recursive && "tree".equals(type)) descend(api, api + "/git/trees/" + sha, path + "/", folder, raw);
            if (!"blob".equals(type) || !path.toLowerCase(Locale.ROOT).endsWith(".pgn")) continue;
            if (!folder.isEmpty() && !path.startsWith(folder + "/")) continue;
            if (sha.equals(known.get(path))) sink.keep(path);
            else {
                String encoded = encode(path).replace("%2F", "/");
                String text = http.get(raw + encoded, "").body();
                sink.replace(path, sha, GameLine.split(text), false);
            }
        }
    }

}
