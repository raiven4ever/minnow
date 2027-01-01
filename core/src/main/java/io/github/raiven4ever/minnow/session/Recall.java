package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.training.Schedule;
import io.github.raiven4ever.minnow.training.RecallOptions;
import java.util.*;
import java.util.stream.Collectors;

public final class Recall {
    public record Selection(String title, String fen) {}

    public record Card(long id, String fen, boolean bottom, String origin, boolean suspended,
                       Schedule schedule, long version) {}
    public record Event(long id, long card, long session, String grade, long elapsed, boolean review,
                        long time, long due, boolean first, boolean interday, boolean leech) {}
    public record Stats(long session, int attempts, long reviews, long correct, long millis) {}
    public record Source(long item, String title, String opening) {
        static Source context(Cursor row, Source linked) {
            return linked == null ? new Source(0, row.getString(1), row.getString(2))
                    : new Source(linked.item, linked.title, row.getString(2));
        }
        static Source read(Cursor row) {
            return new Source(row.getLong(2), row.getString(1), "");
        }

        public String caption(Card card, List<Library.Item> library) {
            for (Library.Item entry : library) {
                if (entry.id() == item && entry.game()) return caption(card, entry.raw());
            }
            return title;
        }

        private String caption(Card card, String raw) {
            Pgn game = new Pgn(raw);
            for (Chess position : game.getPositions()) {
                Chess before = position.getPrevious();
                if (before != null && position.fen().equals(card.fen())) {
                    return title + " · After " + before.getFullmoveNumber() + (before.isWhiteToMove() ? ". " : "… ")
                            + before.san(position.getLastMove());
                }
            }
            return title;
        }
    }

    public record Deck(List<Card> cards, List<Event> events, Map<Long,Source> sources, RecallOptions options) {
        public Deck {
            sources = Collections.unmodifiableMap(new java.util.concurrent.ConcurrentHashMap<>(sources));
            cards = Collections.unmodifiableList(new ArrayList<>(cards));
            events = Collections.unmodifiableList(new ArrayList<>(events));
        }

        public List<Stats> sessions() {
            Map<Long,List<Event>> groups = events.stream().collect(
                    Collectors.groupingBy(Event::session, LinkedHashMap::new, Collectors.toList()));
            List<Stats> result = new ArrayList<>();
            groups.forEach((id, rows) -> result.add(new Stats(id, rows.size(),
                    rows.stream().filter(Event::review).count(),
                    rows.stream().filter(e -> e.review && !e.grade.equals("AGAIN")).count(),
                    rows.stream().mapToLong(Event::elapsed).sum() / rows.size())));
            return result;
        }

        public RecallQueue queue(long now) { return RecallQueue.build(this, now); }
        public long nextDue(long now) { return queue(now).nextDue(); }
        public boolean available() { return queue(System.currentTimeMillis()).first().isPresent(); }
        public long fresh() { return cards.stream().filter(c -> !c.suspended && c.version == 0).count(); }
        public boolean leech(long id) { return events.stream().anyMatch(e -> e.card == id && e.leech); }
    }

    private final Practice host;
    private final DeckStore store;
    private final StudyBoard input = new StudyBoard();
    public final Actions actions = new Actions();
    private Deck deck = new Deck(Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), RecallOptions.defaults());
    private long session, elapsed, started, feedback, feedbackStart;
    private Card current;
    private Chess board, displayed;
    final Evaluation evaluation;
    private Attempt attempt = new Attempt();

    private static final class Attempt {
        Chess.Move best, waiting, answer;
        boolean submitted, unavailable;
    }

    final class Evaluation {
        final ReviewSearch search;
        private Set<Long> scope;

        Evaluation(Practice practice) { search = ReviewSearch.create(practice); }

        Chess getAnswerPosition() {
            if (response.isEmpty() || attempt.best == null) throw new IllegalStateException("No answer");
            return board.play(attempt.answer == null ? attempt.best : attempt.answer);
        }

        String getQuality() {
            if (!correct || attempt.best == null) return "";
            return TrainingCoach.quality(board, attempt.best, host.bots.selected(Bots.Use.RECALL).evaluator());
        }

        String getExplanation() {
            if (response.isEmpty() || attempt.best == null) return "";
            return TrainingCoach.recall(board, attempt.best, attempt.answer);
        }

        void restrict(Set<Long> ids) {
            search.stop();
            scope = ids;
        }

        void predict() {
            var bot = host.bots.selected(Bots.Use.RECALL);
            var keys = new ArrayList<ReviewSearch.Key>();
            if (!graded) keys.add(new ReviewSearch.Key(current.id, current.version, current.fen, bot));
            for (Card card : RecallQueue.forecast(deck, System.currentTimeMillis(), scope)) {
                if (graded || card.id != current.id) keys.add(new ReviewSearch.Key(card.id, card.version, card.fen, bot));
            }
            search.plan(keys, graded || attempt.best != null ? null : this::ready);
        }

        private void ready(Chess.Move move) {
            attempt.unavailable = move == null;
            attempt.best = move;
            if (attempt.submitted && !attempt.unavailable) answer(attempt.waiting);
            else host.emit();
        }

        void retry() {
            attempt.unavailable = false;
            predict();
            host.emit();
        }
    }
    private String response = "";
    private boolean correct, graded;

    Recall(Practice host) { this.host = host; evaluation = new Evaluation(host); store = new DeckStore(host.store); }

    public Deck getDeck() { return deck; }

    void open() {
        evaluation.restrict(null);
        session = System.currentTimeMillis();
        refresh();
    }

    public void refresh() {
        evaluation.search.stop();
        host.work(store::load, data -> {
            deck = data;
            host.signal(Practice.Change.DECK_LOADED);
        });
    }

    void clock(boolean start) {
        long now = Platform.millis();
        if (started != 0) elapsed += now - started;
        started = start && response.isEmpty() ? now : 0;
        if (feedbackStart != 0) feedback += now - feedbackStart;
        feedbackStart = start && !response.isEmpty() ? now : 0;
    }

    public long getTimerSeconds() {
        long now = Platform.millis();
        long total = elapsed + (started == 0 ? 0 : now - started);
        if (!deck.options.enabled(RecallOptions.Key.STOP))
            total += feedback + (feedbackStart == 0 ? 0 : now - feedbackStart);
        return Math.min(total / 1000, deck.options.number(RecallOptions.Key.CAP));
    }

    public record View(Card card, TrainingController.Position position, boolean white, boolean promoting,
                       String response, boolean correct, boolean graded, String best, Chess shown, boolean unavailable, boolean submitted, boolean pending) {}


    public View view() {
        Chess.Move arrow = response.isEmpty() || correct ? null : attempt.best;
        return new View(current, input.snapshot(displayed, arrow), board.isWhiteToMove(), input.promoting(),
                response, correct, graded, attempt.best == null || response.isEmpty() ? "" : board.san(attempt.best),
                displayed, attempt.unavailable, attempt.submitted, attempt.best == null && !attempt.unavailable);
    }

    public void next() {
        if (host.jobs.busy()) return;
        Optional<Card> card = RecallQueue.build(deck, System.currentTimeMillis(), evaluation.scope).first();
        if (!card.isPresent()) { refresh(); return; }
        current = card.get();
        board = Chess.parse(current.fen);
        displayed = board;
        attempt = new Attempt();
        input.orient(current.bottom);
        correct = false;
        graded = false;
        elapsed = 0;
        feedback = 0;
        feedbackStart = 0;
        started = 0;
        response = "";
        clock(host.visible);
        host.signal(Practice.Change.CARD_DRAWN);
        evaluation.predict();
    }

    private void answer(Chess.Move move) {
        if (!response.isEmpty()) return;
        if (attempt.best == null) {
            if (attempt.submitted) return;
            attempt.submitted = true;
            attempt.waiting = move;
            clock(false);
            host.emit();
            return;
        }
        attempt.submitted = false;
        clock(false);
        input.clear();
        attempt.answer = move;
        correct = attempt.best.equals(move);
        response = move == null ? "Gave up" : board.san(move);
        clock(host.visible);
        if (correct) displayed = board.play(move);
        if (correct) host.emit();
        else actions.grade(Schedule.Grade.AGAIN);
    }

    public void analyze(RecallLab.Task task, Map<RecallOptions.Key,String> values,
                        java.util.function.Consumer<RecallLab.Result> done) {
        Deck snapshot = deck;
        host.work(() -> RecallLab.run(task, snapshot, new RecallOptions(values, 0),
                System.currentTimeMillis()), result -> {
            done.accept(result);
            host.emit();
        });
    }

    public void save(Map<RecallOptions.Key,String> values) {
        RecallOptions draft = new RecallOptions(values, 0);
        RecallOptions settings = new RecallOptions(values, draft.day(System.currentTimeMillis()).start());
        host.work(() -> {
            store.save(settings);
            return store.load();
        }, updated -> {
            deck = updated;
            host.signal(Practice.Change.DECK_LOADED);
        });
    }

    public final class Actions {
        private Actions() {}
        private List<Library.Item> batch = Collections.emptyList();
        public boolean bottom;
        Enrollment.Sides sides = Enrollment.Sides.BOTH;
        private String history = "";
        public List<Library.Item> getSelection() { return Collections.unmodifiableList(batch); }
        List<String> destinations = List.of();
        private Selection status;
        public Selection getStatus() { return status; }
        private String progress = "";

        public String getProgress() { return progress; }

        public void prepare(List<Library.Item> items, boolean white) {
            history = "";
            batch = new ArrayList<>(items);
            bottom = white;
            host.parent.sessions.pause();
            progress = "";
            Library.Item first = items.get(0);
            status = new Selection(first.title(), first.fen());
            host.signal(Practice.Change.BATCH_SELECTED);
        }

        public void position(Chess source, boolean white) {
            Library.Item item = new Library.Item(0, "Current position", false, source.fen(),
                    source.fen(), 0, Collections.emptyList(), 0);
            prepare(Collections.singletonList(item), white);
            history = io.github.raiven4ever.minnow.chess.GameLine.pack(source);
        }

        void cancel() {
            batch = Collections.emptyList();
            host.parent.sessions.finishBatch();
        }

        public void retry() {
            if (host.jobs.busy()) return;
            host.signal(Practice.Change.ENROLLMENT_STARTED);
            List<Library.Item> work = batch;
            var selected = sides;
            String context = history;
            var origins = destinations;
            host.jobs.work(ticket -> new Enrollment(host, store).add(work, selected, context, ticket, origins),
                    count -> {
                        progress = count + " new · existing cards kept their schedules";
                        batch = Collections.emptyList();
                        host.emit();
                    });
            host.emit();
        }

        public void tap(int square) {
            if (!response.isEmpty() || attempt.submitted) return;
            Chess.Move move = input.tap(board, square);
            if (move == null) host.emit();
            else answer(move);
        }

        public void promote(int index) {
            Chess.Move move = input.promote(board, index);
            if (move != null) answer(move);
            else host.emit();
        }

        public void giveUp() { answer(null); }

        public void grade(Schedule.Grade grade) {
            if (graded || response.isEmpty() || attempt.best == null || correct == (grade == Schedule.Grade.AGAIN)) return;
            evaluation.search.hold();
            host.work(() -> {
                store.grade(current, grade, session, elapsed);
                return store.load();
            }, data -> {
                deck = data;
                graded = true;
                evaluation.predict();
                host.emit();
            });
        }

        public void undo() {
            evaluation.search.stop();
            Event last = deck.events.get(0);
            host.work(() -> {
                store.undo(last);
                return store.load();
            }, data -> {
                deck = data;
                host.signal(Practice.Change.DECK_LOADED);
            });
        }

        public void change(long id, boolean delete) {
            evaluation.search.stop();
            host.work(() -> {
                store.change(id, delete);
                return store.load();
            }, data -> { deck = data; host.signal(Practice.Change.CARD_CHANGED); });
        }
    }
}
