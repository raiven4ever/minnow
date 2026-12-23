package io.github.raiven4ever.minnow.chess;

import org.junit.Test;

import static org.junit.Assert.*;

public class ChessTest {
    @Test public void perft() { main(new String[0]); }

    @Test public void switchTurnStartsAnIndependentRoot() {
        Chess start = new Chess();
        Chess source = start.play(start.resolve("e4"));
        String fen = source.fen();
        assertTrue(fen.endsWith(" b KQkq e3 0 1"));
        Chess root = PositionEditor.switchTurn(source);
        assertEquals(fen.replace(" b KQkq e3 ", " w KQkq - "), root.fen());
        assertNull(root.getLastMove());
        assertNull(root.getPrevious());
        assertEquals(fen, source.fen());
        assertSame(start, source.getPrevious());
        assertEquals("e2e4", source.getLastMove().uci());
        Chess later = Chess.parse("r3k3/8/8/8/8/8/8/4K2R w Kq - 13 22");
        assertEquals("r3k3/8/8/8/8/8/8/4K2R b Kq - 13 22", PositionEditor.switchTurn(later).fen());
    }

    @Test public void cannotSwitchOutOfCheck() {
        Chess checked = Chess.parse("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1");
        assertThrows(IllegalStateException.class, () -> PositionEditor.switchTurn(checked));
        assertTrue(checked.isWhiteToMove());
    }

    @Test public void invalidFen() {
        assertThrows(IllegalArgumentException.class, () -> Chess.parse("4k3/8/8/8/8/8/8/P3K3 w - - 0 1"));
        assertThrows(IllegalArgumentException.class, () -> Chess.parse("4k3/8/8/8/8/8/8/4K3 w K - 0 1"));
        assertThrows(IllegalArgumentException.class, () -> Chess.parse("4k3/8/8/8/8/8/8/4K3 w - d6 0 1"));
    }

    @Test public void whiteEnPassantAndCastle() {
        Chess c = Chess.parse("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 2");
        assertEquals("4k3/8/3P4/8/8/8/8/4K3 b - - 0 2", c.play(c.resolve("exd6")).fen());
        Chess castle = Chess.parse("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
        assertEquals("r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1", castle.play(castle.resolve("O-O")).fen());
    }

    private static long count(Chess position, int depth) {
        if (depth == 0) return 1;
        long total = 0;
        for (Chess.Move move : position.legal())
            total += count(position.play(move), depth - 1);
        return total;
    }

    private static void verify(Chess position, int depth, long expected) {
        long actual = count(position, depth);
        if (actual != expected) throw new AssertionError(actual + " != " + expected);
        System.out.println("Passed: " + actual);
    }

    public static void main(String[] args) {
        verify(new Chess(), 4, 197281);
        Chess position = new Chess();
        position.board = "r...k..r" + "p.ppqpb." + "bn..pnp." + "...PN..."
                + ".p..P..." + "..N..Q.p" + "PPPBBPPP" + "R...K..R";
        verify(position, 3, 97862);
        position.board = "........" + "..p....." + "...p...." + "KP.....r"
                + ".R...p.k" + "........" + "....P.P." + "........";
        position.rights = "";
        verify(position, 4, 43238);
    }
}
