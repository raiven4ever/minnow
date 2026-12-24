package io.github.raiven4ever.minnow.android;

import static org.junit.Assert.*;
import io.github.raiven4ever.minnow.training.RecallOptions;
import io.github.raiven4ever.minnow.training.RecallOptions.Key;
import io.github.raiven4ever.minnow.training.Schedule;
import java.util.*;
import org.junit.Test;

public class RecallQueueTest {
    private static final RecallOptions DEFAULTS = RecallOptions.defaults();
    private static final long START = DEFAULTS.day(1700000000000L).start();
    private static final long NOW = START + 3600000;

    private static Recall.Card card(int id, Schedule schedule) {
        return new Recall.Card(id, "", true, "", false, schedule, schedule.last());
    }

    private static List<Recall.Card> cards(int fresh, int reviews) {
        List<Recall.Card> result = new ArrayList<>();
        for (int i = 1; i <= fresh; i++) result.add(card(i, Schedule.fresh()));
        for (int i = 1; i <= reviews; i++)
            result.add(card(fresh + i, new Schedule(4, 5, START - 1, START, -1, false)));
        return result;
    }

    private static Recall.Deck deck(List<Recall.Card> cards, Map<Key,String> settings, Recall.Event... history) {
        return new Recall.Deck(cards, Arrays.asList(history), Collections.emptyMap(), new RecallOptions(settings, START));
    }

    @Test public void sharedBudgetReservesReviewsBeforeNewPuzzles() {
        RecallQueue queue = deck(cards(50, 195), Collections.emptyMap()).queue(NOW);
        assertEquals(195, queue.due());
        assertEquals(5, queue.fresh());
        assertEquals(45, queue.hidden());
        assertEquals(200, queue.ready());
        assertEquals(20, deck(cards(50, 250), Collections.singletonMap(Key.IGNORE, "On")).queue(NOW).fresh());
        assertEquals(200, deck(cards(0, 250), Collections.emptyMap()).queue(NOW).due());
    }

    @Test public void undoAndRolloverReleaseIntroductionsButRepeatsDoNotConsumeThem() {
        Recall.Event first = new Recall.Event(1, 1, 1, "GOOD", 1, false, NOW, NOW, true, false, false);
        Recall.Event repeat = new Recall.Event(2, 1, 1, "GOOD", 1, false, NOW, NOW, false, false, false);
        Map<Key,String> settings = Collections.singletonMap(Key.NEW_TODAY, "1");
        List<Recall.Card> cards = cards(30, 0);
        Recall.Deck limited = deck(cards, settings, repeat, first);
        assertEquals(0, limited.queue(NOW).fresh());
        assertEquals(DEFAULTS.day(NOW).end(), limited.nextDue(NOW));
        assertEquals(20, limited.queue(limited.nextDue(NOW)).fresh());
        assertEquals(1, deck(cards, settings).queue(NOW).fresh());
        assertEquals(19, deck(cards, Collections.emptyMap(), repeat, first).queue(NOW).fresh());
    }

    @Test public void aheadOnlyAfterMainQueueAndNeverAcrossRollover() {
        List<Recall.Card> cards = cards(1, 0);
        cards.add(card(2, Schedule.fresh().grade(Schedule.Grade.GOOD, NOW, DEFAULTS, 2)));
        assertEquals(1, deck(cards, Collections.emptyMap()).queue(NOW).first().get().id());
        assertEquals(2, deck(cards, Collections.singletonMap(Key.NEW, "0")).queue(NOW).first().get().id());
        long late = DEFAULTS.day(NOW).end() - 12000;
        Schedule tomorrow = Schedule.fresh().grade(Schedule.Grade.GOOD, late, DEFAULTS, 2);
        assertFalse(deck(Collections.singletonList(card(2, tomorrow)), Collections.emptyMap()).queue(late).first().isPresent());
    }

    @Test public void orderAndCustomSteps() {
        Map<Key,String> settings = new java.util.concurrent.ConcurrentHashMap<>();
        settings.put(Key.FRESH, "Newest first");
        settings.put(Key.MIX, "New first");
        settings.put(Key.LEARN, "20s 2m 1h");
        Recall.Deck deck = deck(cards(10, 5), settings);
        assertEquals(10, deck.queue(NOW).first().get().id());
        Schedule hard = Schedule.fresh().grade(Schedule.Grade.HARD, NOW, deck.options(), 1);
        assertEquals(NOW + 70000, hard.due());
        Schedule good = hard.grade(Schedule.Grade.GOOD, hard.due(), deck.options(), 1);
        assertEquals(hard.due() + 120000, good.due());
        assertEquals(good.due() + 3600000, good.grade(Schedule.Grade.GOOD, good.due(), deck.options(), 1).due());
    }

    @Test public void labUsesLaterReviewsAndLeavesDeckUntouched() {
        List<Recall.Event> history = new ArrayList<>();
        for (int i = 100; i >= 0; i--) {
            long time = NOW - (100 - i) * 86400000L;
            history.add(new Recall.Event(i, 1, 1, "GOOD", 123, i > 0, time, time, i == 0, false, false));
        }
        Recall.Deck deck = new Recall.Deck(cards(1, 1), history, Collections.emptyMap(), DEFAULTS);
        assertTrue(RecallLab.run(RecallLab.Task.EVALUATE, deck, DEFAULTS, NOW).report().contains("100 reviews"));
        String fitted = RecallLab.run(RecallLab.Task.OPTIMIZE, deck, DEFAULTS, NOW).parameters();
        assertFalse(fitted.isEmpty());
        assertTrue(Key.PARAMS.error(fitted).isEmpty());
        assertTrue(RecallLab.run(RecallLab.Task.SIMULATE, deck, DEFAULTS, NOW).report().contains("30 days"));
        assertEquals(101, deck.events().size());
    }
}
