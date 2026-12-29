package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.training.RecallAnswers;
import io.github.raiven4ever.minnow.training.Schedule;
import io.github.raiven4ever.minnow.training.RecallOptions;
import java.util.*;
import java.util.stream.Collectors;

public final class Recall {
    public record Progress(String title, String fen, int done, int total) {}

    public record Card(long id, String fen, boolean bottom, String answer, boolean suspended,
                       Schedule schedule, long version) {}
    public record Event(long id, long card, long session, String grade, long elapsed, boolean review,
                        long time, long due, boolean first, boolean interday, boolean leech) {}
    public record Stats(long session, int attempts, long reviews, long correct, long millis) {}
    public record Source(long item, String title) {
        static Source context(Cursor row) { return new Source(0, row.getString(1)); }
        static Source read(Cursor row) {
            return new Source(row.getLong(2), row.getString(1));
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
    private Optional<RecallAnswers> answers = Optional.empty();
    private String response = "";
    private boolean correct, graded;

    Recall(Practice host) { this.host = host; store = new DeckStore(host.store); }

    public Deck getDeck() { return deck; }

    void open() {
        session = System.currentTimeMillis();
        refresh();
    }

    public void refresh() {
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

    public long timerSeconds() {
        long now = Platform.millis();
        long total = elapsed + (started == 0 ? 0 : now - started);
        if (!deck.options.enabled(RecallOptions.Key.STOP))
            total += feedback + (feedbackStart == 0 ? 0 : now - feedbackStart);
        return Math.min(total / 1000, deck.options.number(RecallOptions.Key.CAP));
    }

    public record View(Card card, TrainingController.Position position, boolean white, boolean promoting,
                       String response, boolean correct, boolean graded, String best) {}

    public View view() {
        Chess.Move arrow = response.isEmpty() || correct ? null : answers.map(RecallAnswers::getTop).orElse(null);
        return new View(current, input.snapshot(displayed, arrow), board.isWhiteToMove(), input.promoting(),
                response, correct, graded, answers.map(a -> board.san(a.getTop())).orElse(""));
    }

    public void next() {
        if (host.jobs.busy()) return;
        Optional<Card> card = deck.queue(System.currentTimeMillis()).first();
        if (!card.isPresent()) { refresh(); return; }
        current = card.get();
        board = Chess.parse(current.fen);
        displayed = board;
        answers = RecallAnswers.restore(board, current.answer);
        input.orient(current.bottom);
        correct = false;
        graded = false;
        elapsed = 0;
        feedback = 0;
        feedbackStart = 0;
        started = 0;
        response = answers.isPresent() ? "" : "Saved answer unavailable · ungraded";
        clock(host.visible);
        host.signal(Practice.Change.CARD_DRAWN);
    }

    private void answer(Chess.Move move) {
        if (!response.isEmpty() || !answers.isPresent()) return;
        clock(false);
        input.clear();
        correct = move != null && answers.get().accepts(move);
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
        private Progress status;
        public Progress getStatus() { return status; }
        private String progress = "";

        public String getProgress() { return progress; }

        public void prepare(List<Library.Item> items, boolean white) {
            history = "";
            batch = new ArrayList<>(items);
            bottom = white;
            host.parent.sessions.pause();
            progress = "";
            Library.Item first = items.get(0);
            status = new Progress(first.title(), first.fen(), 0, 0);
            host.signal(Practice.Change.BATCH_SELECTED);
        }

        public void position(Chess source, boolean white) {
            Library.Item item = new Library.Item(0, "Current position", false, source.fen(),
                    source.fen(), 0, Collections.emptyList(), 0);
            prepare(Collections.singletonList(item), white);
            history = new io.github.raiven4ever.minnow.training.AnalysisSession(source).notation();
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
            host.jobs.work(ticket -> new Enrollment(host, store).add(work, selected, context, ticket, next -> {
                status = next;
                host.emit();
            }),
                    count -> {
                        progress = count + " new · existing cards kept their schedules";
                        batch = Collections.emptyList();
                        host.emit();
                    });
            host.emit();
        }

        public void tap(int square) {
            if (!response.isEmpty()) return;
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
            if (graded || response.isEmpty() || !answers.isPresent() || correct == (grade == Schedule.Grade.AGAIN)) return;
            host.work(() -> {
                store.grade(current, grade, session, elapsed);
                return store.load();
            }, data -> {
                deck = data;
                graded = true;
                host.emit();
            });
        }

        public void undo() {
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
            host.work(() -> {
                store.change(id, delete);
                return store.load();
            }, data -> { deck = data; host.signal(Practice.Change.CARD_CHANGED); });
        }
    }
}
