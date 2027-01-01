package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.engine.SearchLimit;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ReviewSearchTest {
    private final Deque<Runnable> work = new ArrayDeque<>(), main = new ArrayDeque<>();
    private final List<Long> calls = new ArrayList<>();
    private final List<Chess.Move> received = new ArrayList<>();
    private final Chess board = new Chess();
    private final ReviewSearch search = new ReviewSearch(work::add, main::add, (key, cancel) -> {
        calls.add(key.id());
        if (key.id() < 0) throw new java.io.IOException("unavailable");
        return board.resolve(key.id() == 1 ? "e4" : "d4");
    });

    private ReviewSearch.Key key(long id, int depth) {
        return new ReviewSearch.Key(id, 0, board.fen(), Bot.configured("one", "One",
                Bot.Engine.STOCKFISH, 20, SearchLimit.Kind.DEPTH, depth, 1, 16));
    }

    private void deliver() {
        work.remove().run();
        main.remove().run();
    }

    @Test public void activeBeforeBoundedLookaheadAndReuse() {
        var a = key(1, 4);
        var b = key(2, 4);
        search.plan(List.of(a,b,key(3,4),key(4,4)), received::add);
        deliver();
        assertEquals(List.of(1L), calls);
        deliver();
        deliver();
        assertTrue(work.isEmpty());
        search.hold();
        search.plan(List.of(b), received::add);
        assertEquals(List.of(board.resolve("e4"), board.resolve("d4")), received);
        assertEquals(List.of(1L, 2L, 3L), calls);
    }

    @Test public void interruptedAndReconfiguredAnswersCannotLeak() {
        search.plan(List.of(key(1, 4)), received::add);
        work.remove().run();
        search.plan(List.of(key(1, 5)), received::add);
        main.remove().run();
        assertTrue(received.isEmpty());
        deliver();
        assertEquals(1, received.size());
        search.plan(List.of(key(2, 5)), received::add);
        search.stop();
        work.remove().run();
        assertTrue(main.isEmpty());
        search.plan(List.of(key(-1, 4)), received::add);
        deliver();
        assertNull(received.get(1));
    }
}
