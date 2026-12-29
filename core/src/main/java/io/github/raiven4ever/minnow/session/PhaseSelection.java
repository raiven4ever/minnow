package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.session.PhasePool.Entry;
import java.util.List;
import java.util.Random;

final class PhaseSelection {
    private PhaseSelection() {}

    static Entry select(PhasePool pool, boolean white, Random random) {
        var eligible = pool.entries();
        eligible.removeIf(entry -> !pool.rules.accepts(entry.score(), white));
        if (eligible.isEmpty()) return null;
        int excluded = 0;
        int limit = Math.min(Math.max(1, pool.rules.recent()), eligible.size() - 1);
        while (excluded < limit && eligible.get(excluded).played() != 0) excluded++;
        var chosen = weighted(eligible, excluded, random);
        pool.markPlayed(chosen);
        return chosen;
    }

    static Entry weighted(List<Entry> eligible, int first, Random random) {
        int total = 0;
        Entry choice = eligible.get(first);
        for (int i = first; i < eligible.size(); i++) {
            Entry row = eligible.get(i);
            int weight = row.weight(i);
            total += weight;
            if (random.nextInt(total) < weight) choice = row;
        }
        return choice;
    }
}
