package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.training.RecallOptions.Key.*;
import io.github.raiven4ever.minnow.session.Recall.Card;
import io.github.raiven4ever.minnow.session.Recall.Event;
import io.github.raiven4ever.minnow.training.RecallOptions;
import io.github.raiven4ever.minnow.training.StudyDay;
import java.util.*;

/** One snapshot for both dashboard counts and selecting the next puzzle. */
public record RecallQueue(int fresh, int learning, int due, int ready, int hidden, long nextDue,
                          Optional<Card> first) {
    private record Counts(int introductions, int reviews, int overnight) {
        static Counts today(List<Event> history, StudyDay day) {
            int fresh = 0, reviews = 0, overnight = 0;
            for (Event e : history) {
                if (e.time() < day.start() || e.time() >= day.end()) continue;
                if (e.first()) fresh++;
                else if (e.review()) reviews++;
                else if (e.interday()) overnight++;
            }
            return new Counts(fresh, reviews, overnight);
        }
    }

    static RecallQueue build(Recall.Deck deck, long now) {
        Builder builder = new Builder(deck.options(), now);
        for (Card card : deck.cards()) if (!card.suspended()) builder.collect(card);
        return builder.finish(Counts.today(deck.events(), builder.day));
    }

    private static final class Builder {
        private static final int AFTER = 2;
        private final RecallOptions options;
        private final long now, ahead;
        private final StudyDay day;
        private final List<Card> fresh = new ArrayList<>(), reviews = new ArrayList<>(), overnight = new ArrayList<>();
        private Card earliest;
        private long next;
        private int learning, ready;

        Builder(RecallOptions options, long now) {
            this.options = options;
            this.now = now;
            day = options.day(now);
            ahead = options.number(AHEAD) * 60000L;
        }

        void collect(Card card) {
            long due = card.schedule().due();
            if (card.version() == 0) fresh.add(card);
            else if (!card.schedule().learning()) {
                if (due <= now) reviews.add(card);
                else wake(due);
            } else if (due <= now && card.schedule().last() < day.start()) {
                overnight.add(card);
            } else collectLearning(card, due);
        }

        private void collectLearning(Card card, long due) {
            learning++;
            if (due <= now) ready++;
            else {
                wake(due);
                if (due < day.end()) wake(due - ahead);
            }
            if (earliest == null || due < earliest.schedule().due()) earliest = card;
        }

        private void wake(long time) {
            if (time > now && (next == 0 || time < next)) next = time;
        }

        RecallQueue finish(Counts used) {
            boolean shared = !options.enabled(IGNORE);
            int remaining = options.limit(REVIEWS, REVIEWS_TODAY, day) - used.reviews - used.overnight;
            int capacity = Math.max(0, remaining - (shared ? used.introductions : 0));
            int interday = Math.min(capacity, overnight.size());
            int review = Math.min(capacity - interday, reviews.size());
            int limit = options.limit(NEW, NEW_TODAY, day) - used.introductions;
            if (shared) limit = Math.min(limit, capacity - interday - review);
            int count = Math.max(0, Math.min(fresh.size(), limit));
            int hidden = reviews.size() + overnight.size() + fresh.size() - review - interday - count;
            if (hidden > 0 || next >= day.end() || options.overrideDay == day.start()) wake(day.end());
            Card first = choose(used, count, review, interday);
            if (ready == 0 && first != null && first.equals(earliest)) ready++;
            return new RecallQueue(count, learning + interday, review, count + ready + review + interday,
                    hidden, next, Optional.ofNullable(first));
        }

        private Card choose(Counts used, int count, int review, int interday) {
            if (ready > 0) return earliest;
            Ordering order = new Ordering(options, day);
            if (prefer(count, review + interday, used.introductions, used.reviews + used.overnight, options.index(MIX))) {
                return Collections.min(fresh, order.newOrder());
            }
            if (prefer(interday, review, used.overnight, used.reviews, options.index(INTERDAY))) {
                return Collections.min(overnight, Comparator.comparingLong(card -> card.schedule().due()));
            }
            if (review > 0) return Collections.min(reviews, order.reviewOrder());
            return earliest != null && earliest.schedule().due() < day.end()
                    && earliest.schedule().due() <= now + ahead ? earliest : null;
        }

        private static boolean prefer(int left, int right, int doneLeft, int doneRight, int mode) {
            if (left == 0) return false;
            if (right == 0 || mode == 1) return true;
            if (mode == AFTER) return false;
            return (doneLeft + .5) * (doneRight + right) < (doneRight + .5) * (doneLeft + left);
        }

    }

    private record Ordering(RecallOptions options, StudyDay day) {
        private Comparator<Card> random() {
            return Comparator.comparingLong(card -> shuffleKey(card.id() ^ day.start()));
        }

        private static long shuffleKey(long value) {
            long mixed = (value ^ (value >>> 33)) * 0xff51afd7ed558ccdL;
            return mixed ^ (mixed >>> 33);
        }

        private Comparator<Card> newOrder() {
            return switch (options.index(FRESH)) {
                case 0 -> Comparator.comparingLong(Card::id);
                case 1 -> Comparator.comparingLong(Card::id).reversed();
                default -> random();
            };
        }

        private Comparator<Card> reviewOrder() {
            int mode = options.index(SORT);
            Comparator<Card> order = byField(mode);
            return (mode >= 3 && (mode & 1) != 0 ? order.reversed() : order).thenComparing(random());
        }

        private Comparator<Card> byField(int mode) {
            return switch (mode) {
                case 0 -> Comparator.comparingLong(card -> card.schedule().due());
                case 2, 3 -> Comparator.comparingDouble(card -> card.schedule().difficulty());
                case 4, 5 -> Comparator.comparingLong(card -> card.schedule().due() - card.schedule().last());
                case 6, 7 -> Comparator.comparingDouble(card -> options.model.recall(
                        day.daysSince(options.day(card.schedule().last()).start()), card.schedule().stability()));
                default -> random();
            };
        }
    }
}
