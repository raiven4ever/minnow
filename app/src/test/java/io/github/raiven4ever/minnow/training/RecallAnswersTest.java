package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Chess.Move;
import io.github.raiven4ever.minnow.engine.Evaluation.Score;
import io.github.raiven4ever.minnow.training.RecallAnswers.Search;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.Test;

import static org.junit.Assert.*;

public class RecallAnswersTest {
    private static Search mate(int n) { return new Search(10, new Score(true, n)); }
    private static Search cp(int n) { return new Search(10, new Score(false, n)); }

    private static Map<Move, Search> scores(Chess position, Search fallback) {
        Map<Move, Search> map = new ConcurrentHashMap<>();
        for (Move move : position.legal()) map.put(move, fallback);
        return map;
    }

    private static RecallAnswers reload(Chess position, Move top, Map<Move, Search> map) {
        String saved = RecallAnswers.freeze(position, top, map).get().snapshot();
        return RecallAnswers.restore(Chess.parse(position.fen()), saved).get();
    }

    @Test public void savedUnderpromotionWinsTieWithoutSearching() {
        Chess position = Chess.parse("4k3/P7/8/8/8/8/8/4K3 w - - 0 1");
        Move knight = position.resolve("a7a8n");
        Move queen = position.resolve("a7a8q");
        Map<Move, Search> map = scores(position, cp(0));
        map.put(knight, cp(100));
        map.put(queen, cp(100));
        String saved = RecallAnswers.freeze(position, knight, map).get().snapshot();
        assertEquals("1:a7a8n,a7a8q:2972983b", saved);
        map.clear();
        RecallAnswers answers = RecallAnswers.restore(Chess.parse(position.fen()), saved).get();
        assertEquals(saved, answers.snapshot());
        assertEquals(knight, answers.getTop());
        assertTrue(answers.accepts(queen));
        assertTrue(answers.accepts(knight));
        assertFalse(answers.accepts(position.resolve("a7a8r")));
    }

    @Test public void invalidOrMismatchedSnapshotIsUnavailable() {
        Chess start = new Chess();
        Move top = start.resolve("e4");
        String saved = RecallAnswers.freeze(start, top, scores(start, cp(0))).get().snapshot();
        Chess other = Chess.parse(start.fen().replace(" 0 1", " 1 1"));
        assertFalse(RecallAnswers.restore(other, saved).isPresent());
        for (String bad : new String[] {null, "", saved.substring(1), "2" + saved.substring(1),
                saved.substring(0, saved.length() - 1), saved.replace("e2e4", "e2e5"),
                saved.replace("e2e4", "e2e4,e2e4"), saved.replace(",a2a3", "")})
            assertFalse(RecallAnswers.restore(start, bad).isPresent());
    }

    @Test public void toleranceForBothColorsAndFrozenResults() {
        Chess start = new Chess();
        for (Chess position : new Chess[] {start, start.play(start.resolve("e4"))}) {
            List<Move> moves = position.legal();
            Map<Move, Search> map = scores(position, mate(-4));
            map.put(moves.get(0), cp(80));
            map.put(moves.get(1), cp(60));
            map.put(moves.get(2), cp(59));
            RecallAnswers answers = reload(position, moves.get(0), map);
            map.clear();
            assertEquals(moves.get(0), answers.getTop());
            assertTrue(answers.accepts(moves.get(0)));
            assertTrue(answers.accepts(moves.get(1)));
            assertFalse(answers.accepts(moves.get(2)));
            assertFalse(answers.accepts(moves.get(3)));
        }
    }

    @Test public void onlyEquallyFastWinsAndLongestDefenses() {
        Chess position = new Chess();
        List<Move> moves = position.legal();
        for (int distance : new int[] {3, -5}) {
            Map<Move, Search> map = scores(position, mate(distance + 1));
            if (distance > 0) map.put(moves.get(3), cp(2000));
            map.put(moves.get(0), mate(distance));
            map.put(moves.get(1), mate(distance));
            RecallAnswers answers = reload(position, moves.get(1), map);
            assertEquals(moves.get(1), answers.getTop());
            assertTrue(answers.accepts(moves.get(0)));
            assertTrue(answers.accepts(moves.get(1)));
            assertFalse(answers.accepts(moves.get(2)));
            assertFalse(answers.accepts(moves.get(3)));
            assertFalse(RecallAnswers.freeze(position, moves.get(2), map).isPresent());
        }
    }

    @Test public void incompleteOrInconsistentSearchIsUngradable() {
        Chess position = new Chess();
        Move top = position.resolve("e4");
        Move other = position.resolve("d4");
        Map<Move, Search> map = scores(position, cp(20));
        map.put(other, cp(21));
        assertFalse(RecallAnswers.freeze(position, top, map).isPresent());
        map.put(other, new Search(9, new Score(false, 10)));
        assertFalse(RecallAnswers.freeze(position, top, map).isPresent());
        map.put(other, mate(0));
        assertFalse(RecallAnswers.freeze(position, top, map).isPresent());
        map.remove(other);
        assertFalse(RecallAnswers.freeze(position, top, map).isPresent());
        map.put(new Move(0, 1, '.'), cp(20));
        assertFalse(RecallAnswers.freeze(position, top, map).isPresent());
        Chess terminal = Chess.parse("4k3/8/8/8/8/8/8/4K3 w - - 0 1");
        assertFalse(RecallAnswers.freeze(terminal, terminal.resolve("Ke2"), scores(terminal, cp(0))).isPresent());
    }
}
