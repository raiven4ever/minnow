package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import org.junit.Test;

import static io.github.raiven4ever.minnow.engine.Evaluation.Grade.*;
import static org.junit.Assert.*;

public class EvaluationTest {
    private static Evaluation.Score cp(int n) { return new Evaluation.Score(false,n); }
    private static Evaluation.Score mate(int n) { return new Evaluation.Score(true,n); }
    @Test public void judgement() {
        assertEquals(Excellent, Evaluation.ordinary(2));
        assertEquals(Good, Evaluation.ordinary(4.9999999));
        assertEquals(Inaccuracy, Evaluation.ordinary(5));
        assertEquals(Mistake, Evaluation.ordinary(10));
        assertEquals(Blunder, Evaluation.ordinary(15));
        Chess c = new Chess();
        Chess.Move a = c.resolve("d4"), b = c.resolve("e4");
        assertEquals(100,Evaluation.judge(a,cp(5),b,cp(20)).accuracy(),0);
        assertEquals(Excellent,Evaluation.judge(a,mate(1),b,mate(4)).grade());
        assertEquals(Inaccuracy,Evaluation.judge(a,mate(1),b,cp(1000)).grade());
        assertEquals(Mistake,Evaluation.judge(a,mate(1),b,cp(701)).grade());
        assertEquals(Blunder,Evaluation.judge(a,mate(1),b,mate(-1)).grade());
        assertEquals(Mistake,Evaluation.judge(a,cp(-999),b,mate(-1)).grade());
        assertEquals(Blunder,Evaluation.judge(a,cp(-700),b,mate(-1)).grade());
        assertEquals(cp(-2000).percent(),mate(-1).percent(),0);
    }

    @Test public void blackPerspective() {
        Chess start = new Chess();
        Chess after = start.play(start.resolve("e4"));
        Chess.Move e5 = after.resolve("e5"), f6 = after.resolve("f6");
        Evaluation loss = Evaluation.judge(e5,cp(0),f6,cp(-300));
        assertEquals(Blunder,loss.grade());
        double delta = 50 - 100 / (1 + Math.exp(.00368208 * 300));
        assertEquals(103.1668100711649 * Math.exp(-.04354415386753951 * delta)
                - 3.166924740191411 + 1,loss.accuracy(),1e-8);
    }
}
