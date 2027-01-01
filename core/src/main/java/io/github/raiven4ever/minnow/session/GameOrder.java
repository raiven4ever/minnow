package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.GamePractice.Candidate;
import java.util.*;

final class GameOrder {
    private GameOrder() {}

    // An exponential race in log space samples without replacement even in very long histories.
    static double priority(int age, double halfLife, double draw) {
        if (halfLife <= 0 || !Double.isFinite(halfLife)) throw new IllegalArgumentException("Enter a positive half-life.");
        return Math.log(-Math.log1p(-draw)) + age * Math.log(2) / halfLife;
    }

    static List<Candidate> order(List<Candidate> games, int recent, String method, double halfLife, Random random) {
        var history = new ArrayList<>(games);
        history.sort(Comparator.comparingLong(Candidate::recent).reversed());
        int count = 0;
        while (count < Math.min(recent, games.size() - 1) && history.get(count).recent() > 0) count++;
        var held = new ArrayList<>(history.subList(0, count));
        var excluded = new HashSet<>(held);
        history.sort(Comparator.comparing(Candidate::date).thenComparingLong(game -> Math.abs(game.id())).reversed());
        var order = switch (method) {
            case "Latest" -> history;
            case "Random" -> {
                Collections.shuffle(history, random);
                yield history;
            }
            case "Weighted" -> weighted(history, halfLife, random);
            default -> throw new IllegalArgumentException("Unknown game selection.");
        };
        order.removeIf(excluded::contains);
        Collections.reverse(held);
        order.addAll(held);
        return order;
    }

    private static List<Candidate> weighted(List<Candidate> history, double halfLife, Random random) {
        var ranks = new java.util.concurrent.ConcurrentHashMap<Long,Double>();
        int age = 0;
        for (var game : history) {
            ranks.put(game.id(), priority(age, halfLife, random.nextDouble()));
            age++;
        }
        history.sort(Comparator.comparingDouble(game -> ranks.get(game.id())));
        return history;
    }
}
