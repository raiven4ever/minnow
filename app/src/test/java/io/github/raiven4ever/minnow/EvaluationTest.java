package io.github.raiven4ever.minnow;

import static org.junit.Assert.*;
import static io.github.raiven4ever.minnow.Evaluation.Grade.*;

import org.junit.Test;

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

    @Test public void blackPerspectiveAndHistory() {
        Chess start = new Chess();
        Chess after = start.play(start.resolve("e4"));
        Chess.Move e5 = after.resolve("e5"), f6 = after.resolve("f6");
        Evaluation loss = Evaluation.judge(e5,cp(0),f6,cp(-300));
        assertEquals(Blunder,loss.grade());
        double delta = 50 - 100 / (1 + Math.exp(.00368208 * 300));
        assertEquals(103.1668100711649 * Math.exp(-.04354415386753951 * delta)
                - 3.166924740191411 + 1,loss.accuracy(),1e-8);
        assertEquals(Maia.index(start.resolve("e4"),true),Maia.index(e5,false));
        float[] tokens = Maia.encode(after);
        assertEquals(1,tokens[12*96],0); // initial white pawn on e2, padded history
        assertEquals(1,tokens[36*96+7*12+6],0); // e4 becomes opposing e5
        assertEquals(0,tokens[12*96+7*12+6],0);
    }

}
