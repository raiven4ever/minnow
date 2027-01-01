package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.GamePractice.Candidate;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameOrderTest {
    private final Candidate first = new Candidate(1, "2026.01.01", "WHITE", 20);
    private final Candidate second = new Candidate(20, "2025.01.02", "BLACK", 10);
    private final Candidate third = new Candidate(-8, "2024.01.03", "", 0);
    private final List<Candidate> games = List.of(second, third, first);

    @Test public void datedOrderAndRelaxation() {
        assertEquals(List.of(first, second, third), GameOrder.order(games, 0, "Latest", 20, new Random(0)));
        assertEquals(List.of(third, second, first), GameOrder.order(games, 10, "Random", 20, new Random(0)));
        assertEquals(List.of(second, first), GameOrder.order(List.of(first, second), 10, "Weighted", 20, new Random(0)));
    }

    @Test public void selectionOdds() {
        assertEquals(Math.log(2), GameOrder.priority(20, 20, 0.7) - GameOrder.priority(0, 20, 0.7), 0.000001);
        var random = new Random(23);
        int newer = 0;
        for (int i = 0; i < 4000; i++) {
            var order = GameOrder.order(List.of(first, second), 0, "Weighted", 1, random);
            if (order.get(0).equals(first)) newer++;
        }
        assertEquals(2.0 / 3, newer / 4000.0, 0.03);
    }
}
