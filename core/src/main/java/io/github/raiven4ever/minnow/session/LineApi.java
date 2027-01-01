package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.*;
import java.io.IOException;
import java.util.List;

final class LineApi {
    private final Bindings sdk;
    private List<String> games = List.of();

    LineApi(Bindings sdk) {
        this.sdk = sdk;
        sdk.command("lines.catalog", a -> async(a.n(1), () -> LinkedLibrary.collections(sdk.practice.store.getReadableDatabase())));
        sdk.command("lines.read", a -> async(a.n(1), () -> read(a)));
        sdk.command("lines.game", a -> async(a.n(1), () -> game(a.n(2))));
        sdk.query("lines.start", a -> start(a.text(1), a.text(2)));
        sdk.query("lines.opening", a -> GameLine.pack(Openings.lines().stream()
                .filter(row -> row.moves().equals(a.text(1))).findFirst().orElseThrow().replay()));
    }

    private interface Job { Object run() throws IOException; }
    private void async(int event, Job job) {
        var callback = sdk.deliver;
        TrainingJobs.WORKER.execute(() -> {
            Object result = result(job);
            sdk.practice.parent.context.postDelayed(() -> callback.accept(event, result), 0);
        });
    }

    private static Object result(Job job) {
        try {
            return job.run();
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException | SecurityException invalid) {
            return dict("error", "Could not open the selection. Check the file and game moves.");
        }
    }

    private Object read(Args args) throws IOException {
        String raw = args.flag(3) ? sdk.document.apply(args.text(2)).read() : args.text(2);
        games = GameLine.split(raw);
        if (games.isEmpty()) throw new IllegalArgumentException("No games found.");
        return dict("names", map(games, text -> {
            var tags = PlayerIdentity.headers(text);
            return tags.white() + " vs " + tags.black() + " · " + tags.date();
        }));
    }

    private Object game(int index) {
        var boards = new Pgn(games.get(index - 1)).getPositions();
        return dict("boards", map(boards, board -> dict("fen", board.fen(), "move",
                board.getPrevious() == null ? "" : board.getLastMove().uci())));
    }

    private static Object start(String value, String phase) {
        try {
            Chess position = GameLine.start(value, GamePhase.valueOf(phase));
            return dict("fen", position.fen(), "line", GameLine.pack(position), "name", Openings.identify(position));
        } catch (IllegalArgumentException invalid) {
            return dict("error", invalid.getMessage());
        }
    }
}
