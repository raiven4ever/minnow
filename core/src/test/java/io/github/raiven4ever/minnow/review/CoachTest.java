package io.github.raiven4ever.minnow.review;

import io.github.raiven4ever.minnow.chess.*;
import io.github.raiven4ever.minnow.engine.Evaluation.Score;
import io.github.raiven4ever.minnow.review.Coach.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Synthetic score pairs isolate rule boundaries. The moves and tactical claims use legal chess positions. */
public class CoachTest {
    private static final String QUIET = "4k3/7p/8/8/8/8/PP6/4K3 w - - 0 1";
    private static final String FORK = "3q3k/7p/8/4N3/8/8/P7/4K3 w - - 0 1";
    private static final String SAC = "6k1/5ppp/8/8/2B5/8/7P/6K1 w - - 0 1";

    private static Line line(Chess root, int cp, String moves) {
        return Line.verified(root, new Score(false, cp), moves);
    }

    @Test public void allLabels() {
        Set<Label> observed = EnumSet.noneOf(Label.class);
        Chess root = Chess.parse(QUIET);
        Line best = line(root, 0, "a4");
        Report last = null;
        int[] loss = {0, 10, 40, 80, 180, 400};
        Label[] expected = { Label.Best, Label.Excellent, Label.Good, Label.Inaccuracy, Label.Mistake, Label.Blunder };
        for (int i = 0; i < loss.length; i++) {
            Line played = i == 0 ? best : line(root, -loss[i], "b4 h5");
            last = Coach.evaluate(root, best, played, null, 1500, null);
            assertEquals(expected[i], last.label());
            observed.add(last.label());
            if (i > 0) assertTrue(last.text().contains("a4"));
        }
        var miss = Coach.evaluate(root, line(root, 400, "a4"), line(root, 0, "b4"), null, 1500, last);
        assertEquals(Label.Miss, miss.label());
        observed.add(miss.label());
        var great = Coach.evaluate(root, best, best, line(root, -300, "b4"), 1500, null);
        assertEquals(Label.Great, great.label());
        observed.add(great.label());
        Chess book = new Chess();
        Line e4 = line(book, 25, "e4");
        observed.add(Coach.evaluate(book, e4, e4, null, 1500, null).label());
        Chess forced = Chess.parse("7k/8/6K1/8/8/8/8/7R b - - 0 1");
        Line escape = line(forced, -600, "Kg8");
        observed.add(Coach.evaluate(forced, escape, escape, null, 1500, null).label());
        Chess sac = Chess.parse(SAC);
        Line bishop = line(sac, 42, "Bxf7+ Kxf7");
        var brilliant = Coach.evaluate(sac, bishop, bishop, line(sac, 0, "h3"), 1500, null);
        assertEquals(Label.Brilliant, brilliant.label());
        assertTrue(brilliant.text().contains("taken"));
        observed.add(brilliant.label());
        Chess fork = Chess.parse(FORK);
        var tricky = Coach.evaluate(fork, line(fork, 0, "a4"), line(fork, -50, "Nf7+"), null, 1500, null);
        assertEquals("Fork", tricky.facts().tactic());
        assertEquals(Label.Tricky, tricky.label());
        observed.add(tricky.label());
        assertEquals(EnumSet.allOf(Label.class), observed);
    }

    @Test public void factsAndAlternatives() {
        var position = Chess.parse("4k3/3n4/8/8/2B5/8/8/4K3 w - - 0 1");
        assertEquals("Pin", MoveFacts.inspect(position, position.resolve("Bb5")).tactic());
        var discovered = Chess.parse("4k3/7p/8/8/8/8/4B3/K3R3 w - - 0 1");
        assertEquals("Discovered check", MoveFacts.inspect(discovered, discovered.resolve("Bd3")).tactic());
        var ep = Chess.parse("4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 17");
        assertTrue(MoveFacts.inspect(ep, ep.resolve("dxe3")).action().contains("en passant"));
        var promote = Chess.parse("7k/P7/8/8/8/8/7p/4K3 w - - 0 1");
        assertTrue(MoveFacts.inspect(promote, promote.resolve("a8=N")).action().contains("knight"));
        var castle = Chess.parse("4k3/8/8/8/8/8/8/4K2R w K - 0 1");
        assertTrue(MoveFacts.inspect(castle, castle.resolve("O-O")).action().contains("kingside"));
        var board = new Chess();
        var position2 = board.play(board.resolve("f3"));
        var before = position2.play(position2.resolve("e5"));
        var error = Coach.evaluate(before, line(before, -50, "e4"),
                Line.verified(before, new Score(true, -1), "g4 Qh4#"), null, 1500, null);
        assertEquals(Label.Blunder, error.label());
        assertTrue(error.text().contains("checkmate"));
        assertTrue(error.text().contains("Qh4#"));
        assertTrue(error.text().contains("e4"));
        var after = before.play(before.resolve("g4"));
        assertTrue(MoveFacts.inspect(after, after.resolve("Qh4#")).mate());
        assertThrows(IllegalArgumentException.class, () -> line(before, 10, "e4 Qxe1"));
    }

    @Test public void tacticalExplanationsNeedBoardEvidence() {
        var skewer = Chess.parse("4q3/4k3/8/8/8/8/P7/R5K1 w - - 0 1");
        var rook = line(skewer, 300, "Re1+");
        var report = Coach.evaluate(skewer, rook, rook, null, 1500, null);
        assertEquals("Skewer", report.facts().tactic());
        assertTrue(report.text().contains("queen on e8"));
        var escape = Chess.parse("4k3/8/8/8/8/8/1r6/1N4K1 w - - 0 1");
        assertTrue(MoveFacts.inspect(escape, escape.resolve("Nc3")).action().contains("out of attack"));
        var hanging = Chess.parse("4k3/8/8/8/8/8/1r6/1N4K1 w - - 0 1");
        var loss = Coach.evaluate(hanging, line(hanging, -175, "Nc3"), line(hanging, -550, "Kh1 Rxb1+"), null, 1500, null);
        assertTrue(loss.text(), loss.text().contains("knight on b1"));
        assertTrue(loss.text().contains("recapture"));
        var guard = Chess.parse("4k3/8/8/8/8/2R5/1r6/1N4K1 w - - 0 1");
        assertTrue(MoveFacts.inspect(guard, guard.resolve("Rc1")).action().contains("knight"));
        var center = new Chess();
        assertTrue(MoveFacts.inspect(center, center.resolve("e4")).action().contains("d5"));
    }

    @Test public void concreteContinuationsAndDraws() {
        var root = Chess.parse("4k3/7p/8/8/8/8/q6P/R3K3 w - - 0 1");
        var win = line(root, 500, "Rxa2 h5");
        var gain = Coach.evaluate(root, win, win, null, 1500, null);
        assertTrue(gain.text(), gain.text().contains("gain 9 points"));
        assertTrue(gain.text().contains("Rxa2 h5"));
        var stale = Chess.parse("7k/5K2/8/6Q1/8/8/8/8 w - - 0 1");
        var drawn = line(stale, 0, "Qg6");
        assertTrue(Coach.evaluate(stale, drawn, drawn, null, 1500, null).text().contains("stalemate"));
        assertThrows(IllegalArgumentException.class, () -> line(stale, 0, "Qg6 Kh7"));
        assertThrows(IllegalArgumentException.class, () -> new Line(new Score(false, 0), List.of()));
        var start = new Chess();
        var forcedMate = Line.verified(start, new Score(true, -2), "f3 e5 g4 Qh4#");
        var report = Coach.evaluate(start, line(start, 30, "e4"), forcedMate, null, 1500, null);
        assertTrue(report.text(), report.text().contains("One mating line"));
        assertTrue(report.text().contains("Qh4#"));
    }

    @Test public void criticalAndSacrificeExplanationsRequireAlternativeEvidence() {
        var root = Chess.parse(SAC);
        var bishop = line(root, 42, "Bxf7+ Kxf7");
        var single = Coach.evaluate(root, bishop, bishop, null, 1500, null);
        assertNotEquals(Label.Brilliant, single.label());
        assertTrue(single.text(), single.text().contains("lose 2 points"));
        var quiet = Chess.parse(QUIET);
        var choice = line(quiet, 0, "a4");
        var only = Coach.evaluate(quiet, choice, choice, line(quiet, -300, "b4"), 1500, null);
        assertTrue(only.text().contains("b4"));
        assertTrue(only.text().contains("-3.00"));
        var prior = Coach.evaluate(quiet, choice, line(quiet, -400, "b4"), null, 1500, null);
        var missed = Coach.evaluate(quiet, line(quiet, 400, "a4"), line(quiet, 0, "b4"), null, 1500, prior);
        assertTrue(missed.text().contains("advantage"));
    }

    @Test public void limitsAndRating() {
        assertEquals(Label.Best, Coach.ordinary(0));
        assertEquals(Label.Excellent, Coach.ordinary(.02));
        assertEquals(Label.Good, Coach.ordinary(.05));
        assertEquals(Label.Inaccuracy, Coach.ordinary(.10));
        assertEquals(Label.Mistake, Coach.ordinary(.20));
        assertEquals(Label.Blunder, Coach.ordinary(.20001));
        var cp = new Score(false, 100);
        assertTrue(Coach.expected(cp, 2300) > Coach.expected(cp, 800));
        assertEquals(1, Coach.expected(new Score(true, 5), 1200), 0);
        assertEquals(0, Coach.expected(new Score(true, -2), 1200), 0);
    }
}
