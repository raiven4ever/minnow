package io.github.raiven4ever.minnow;

public class ChessTest {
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
