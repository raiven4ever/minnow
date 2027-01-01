package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.RecentMoves;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.chess.Openings;
import io.github.raiven4ever.minnow.chess.GameLine;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;

final class Enrollment {
    enum Sides {
        WHITE, BLACK, BOTH;
        boolean includes(Chess board) { return this == BOTH || board.isWhiteToMove() == (this == WHITE); }
    }

    private final Practice host;
    private final DeckStore store;
    Enrollment(Practice host, DeckStore store) { this.host = host; this.store = store; }

    private record Source(long id, Chess board, String destination, String opening) {}

    private List<Source> sources(List<Library.Item> items, Sides sides, int ticket, List<String> destinations, String history) {
        List<Source> sources = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            SelfPlay.require(() -> host.jobs.current(ticket));
            append(sources, items.get(index), sides, destinations.get(index), history);
        }
        return sources;
    }

    private static void append(List<Source> sources, Library.Item item, Sides sides, String deck, String history) {
        String opening = "";
        for (Chess board : positions(item, history)) {
            String name = item.game() ? Openings.at(board) : Openings.identify(board);
            if (!name.isEmpty()) opening = name;
            if ((!item.game() || sides.includes(board)) && board.outcome() == null)
                sources.add(new Source(Math.max(0, item.id()), board, deck, opening));
        }
    }

    int add(List<Library.Item> items, Sides sides, String history, int ticket, List<String> destinations) {
        List<Source> sources = sources(items, sides, ticket, destinations, history);
        if (sources.isEmpty()) throw new IllegalArgumentException("No playable positions in this selection.");
        var total = new java.util.concurrent.atomic.AtomicInteger();
        host.store.transaction(db -> {
            for (Source source : sources) {
                SelfPlay.require(() -> host.jobs.current(ticket));
                Chess board = source.board;
                String context = RecentMoves.describe(board);
                if (store.insert(db, board, source.id, source.destination, context, source.opening)) total.incrementAndGet();
            }
        });
        if (!items.get(0).game()) host.store.mistakes.refresh(sources.get(0).board);
        return total.get();
    }

    private static List<Chess> positions(Library.Item item, String history) {
        if (!history.isEmpty()) return Collections.singletonList(GameLine.unpack(history));
        return item.game() ? new Pgn(item.raw()).getPositions() : Collections.singletonList(Chess.parse(item.fen()));
    }
}
