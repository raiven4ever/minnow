package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MaiaTest {
    @Test public void blackPromotionIndex() {
        Chess c = Chess.parse("4k3/8/8/8/8/8/p7/4K3 b - - 0 19");
        assertEquals(4099, Maia.index(c.resolve("a1=N"), false));
    }

    @Test public void blackPerspectiveAndHistory() {
        Chess start = new Chess();
        Chess after = start.play(start.resolve("e4"));
        Chess.Move e5 = after.resolve("e5");
        assertEquals(Maia.index(start.resolve("e4"),true),Maia.index(e5,false));
        float[] tokens = Maia.encode(after);
        assertEquals(1,tokens[12*96],0); // initial white pawn on e2, padded history
        assertEquals(1,tokens[36*96+7*12+6],0); // e4 becomes opposing e5
        assertEquals(0,tokens[12*96+7*12+6],0);
    }
}
