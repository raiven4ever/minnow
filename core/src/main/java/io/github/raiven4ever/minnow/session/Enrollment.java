package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.AnalysisSession;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.training.PlayerEngine;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Consumer;

final class Enrollment {
    enum Sides {
        WHITE, BLACK, BOTH;
        boolean includes(Chess board) { return this == BOTH || board.isWhiteToMove() == (this == WHITE); }
    }

    private final Practice host;
    private final DeckStore store;
    Enrollment(Practice host, DeckStore store) { this.host = host; this.store = store; }

    private record Source(long id, String title, Chess board) {
        Recall.Progress progress(int ready, int total) {
            return new Recall.Progress(title, board.fen(), ready, total);
        }
    }

    private List<Source> sources(List<Library.Item> items, Sides sides, int ticket) {
        List<Source> sources = new ArrayList<>();
        for (Library.Item item : items) {
            if (!host.jobs.current(ticket)) break;
            for (Chess board : positions(item))
                if ((!item.game() || sides.includes(board)) && board.outcome() == null) sources.add(new Source(item.id(), item.title(), board));
        }
        return sources;
    }

    int add(List<Library.Item> items, Sides sides, String history, int ticket, Consumer<Recall.Progress> publish) throws IOException {
        List<Source> sources = sources(items, sides, ticket);
        if (sources.isEmpty()) throw new IllegalArgumentException("No playable positions in this selection.");
        int count = 0;
        for (int i = 0; i < sources.size(); i++) {
            if (!host.jobs.current(ticket)) return count;
            Source source = sources.get(i);
            int ready = i;
            host.jobs.post(ticket, () -> publish.accept(source.progress(ready, sources.size())));
            if (save(source.board, source.id, history)) count++;
        }
        return count;
    }

    private static List<Chess> positions(Library.Item item) {
        return item.game() ? new Pgn(item.raw()).getPositions() : Collections.singletonList(Chess.parse(item.fen()));
    }

    private boolean save(Chess board, long id, String history) throws IOException {
        String fen = board.fen();
        String key = Mistakes.key(board);
        String context = id == 0 ? history : new AnalysisSession(board).notation();
        if (store.linked(key, id)) {
            host.store.mistakes.finish(key, context);
            return false;
        }
        try (PlayerEngine engine = new PlayerEngine(host.executable("patricia"))) {
            String snapshot = engine.prepare(board, host.bots.selected(Bots.Use.RECALL)).snapshot();
            store.enroll(key, fen, board.isWhiteToMove(), snapshot, id);
            host.store.mistakes.finish(key, context);
            return true;
        }
    }
}
