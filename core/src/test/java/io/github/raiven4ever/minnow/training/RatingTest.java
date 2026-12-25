package io.github.raiven4ever.minnow.training;

import java.util.concurrent.ConcurrentHashMap;
import org.junit.Test;

import static io.github.raiven4ever.minnow.training.Rating.Result.*;
import static org.junit.Assert.*;

public class RatingTest {
    @Test public void inheritOnlyEstablishedPoints() {
        Rating fresh = new Rating(400, 0);
        assertEquals(fresh, Rating.seed(null));
        assertEquals(fresh, Rating.seed(new Rating(812, 9)));
        Rating parent = new Rating(812.45, 10);
        Rating specialty = Rating.seed(parent);
        assertEquals(new Rating(812.45, 0), specialty);
        assertEquals(new Rating(892.45, 1), specialty.after(parent.points(), WIN));
        assertEquals(new Rating(812.45, 10), parent);
    }

    @Test public void placementEndsAfterTenthResult() {
        Rating nine = new Rating(400, 9);
        assertFalse(nine.established());
        assertEquals(new Rating(320, 10), nine.after(400, LOSS));
        assertEquals(new Rating(400, 10), nine.after(400, DRAW));
        Rating ten = nine.after(400, WIN);
        assertEquals(new Rating(480, 10), ten);
        assertTrue(ten.established());
        assertEquals(new Rating(496, 11), ten.after(480, WIN));
        assertEquals(new Rating(464, 11), ten.after(480, LOSS));
        assertEquals(0, new Rating(12, 1).after(12, LOSS).points(), 0);
    }

    @Test public void retainPrecisionAndUseOnlyFiniteEstimates() {
        Rating rating = Rating.seed(null).after(800, DRAW);
        double expected = 400 + 160 * (0.5 - 1.0 / 11);
        assertEquals(expected, rating.points(), 1e-10);
        assertEquals(expected + 80, rating.after(expected, WIN).points(), 1e-10);
        ConcurrentHashMap<String, Double> eligible = new ConcurrentHashMap<>();
        assertFalse(rating.nearest(eligible).isPresent());
        eligible.put("unknown", Double.NaN);
        eligible.put("invalid", Double.POSITIVE_INFINITY);
        assertFalse(rating.nearest(eligible).isPresent());
        eligible.put("rounded", 465.0);
        eligible.put("unlabeled", 465.46);
        assertEquals("unlabeled", rating.nearest(eligible).get());
        assertThrows(IllegalArgumentException.class, () -> rating.after(Double.NaN, WIN));
    }
}
