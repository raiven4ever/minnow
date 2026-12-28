package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.sdk.Ranking;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashSet;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.Test;

import static io.github.raiven4ever.minnow.training.ReducedMaterial.*;
import static org.junit.Assert.*;

public class ReducedMaterialTest {
    @Test public void allProperSubsetsOnOrdinarySquares() {
        Set<String> boards = new HashSet<>();
        for (ReducedMaterial material : values()) {
            Chess start = material.start();
            String board = start.getBoard();
            String rank = board.substring(56);
            assertTrue(boards.add(rank));
            assertNotEquals("RNBQKBNR", rank);
            assertEquals('K', rank.charAt(4));
            assertEquals(rank.toLowerCase(Locale.ROOT), board.substring(0, 8));
            assertEquals("pppppppp................................PPPPPPPP", board.substring(8, 56));
            assertEquals(rank.contains("R") ? "KQkq" : "-", start.fen().split(" ")[2]);
            for (int i = 0; i < 8; i++) {
                char piece = "RNBQKBNR".charAt(i);
                assertEquals(rank.indexOf(piece) < 0 ? '.' : piece, rank.charAt(i));
            }
        }
        assertEquals(15, boards.size());
    }

    @Test public void promotionCanIntroduceNewMaterial() {
        Chess position = PAWNS.start();
        for (String move : "a4 h5 a5 h4 a6 h3 axb7 hxg2 b8=Q".split(" "))
            position = position.play(position.resolve(move));
        assertEquals('Q', position.getBoard().charAt(1));
    }

    private static ReducedMaterial weakest(Map<ReducedMaterial, Rating> ratings, Random random) {
        var scores = new ArrayList<Ranking.Score<ReducedMaterial>>();
        ratings.forEach((group, rating) -> scores.add(new Ranking.Score<>(group, rating.points(), group.getPiecesPerSide())));
        return Ranking.sampleMinimum(scores, random).key();
    }

    @Test public void weakestUsesActualPiecesAndIndependentRatings() {
        ConcurrentHashMap<ReducedMaterial, Rating> ratings = new ConcurrentHashMap<>();
        Random random = new Random(1);
        Rating equal = new Rating(850.2, 3);
        ratings.put(QUEENS, equal);
        ratings.put(KNIGHTS, equal);
        ratings.put(ROOKS, equal);
        assertEquals(QUEENS, weakest(ratings, random));
        ratings.put(RN, new Rating(850.1, 9));
        ReducedMaterial selected = weakest(ratings, random);
        assertEquals(RN, selected);
        ConcurrentHashMap<String, Double> bots = new ConcurrentHashMap<>();
        bots.put("solo", 850.2);
        bots.put("pair", 850.1);
        assertEquals("pair", ratings.get(selected).nearest(bots).get());
        ratings.put(selected, ratings.get(selected).after(850.1, Rating.Result.WIN));
        assertEquals(equal, ratings.get(KNIGHTS));
        assertEquals(equal, ratings.get(ROOKS));
        assertEquals(QUEENS, weakest(ratings, random));
    }

    @Test public void tiesCanGoEitherWay() {
        ConcurrentHashMap<ReducedMaterial, Rating> ratings = new ConcurrentHashMap<>();
        ratings.put(KNIGHTS, Rating.seed(null));
        ratings.put(BISHOPS, Rating.seed(null));
        Random random = new Random(1);
        assertNotEquals(weakest(ratings, random), weakest(ratings, random));
    }
}
