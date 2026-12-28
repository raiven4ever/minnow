package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.PlayerEngine;
import io.github.raiven4ever.minnow.training.Bot;
import io.github.raiven4ever.minnow.training.Match;
import java.io.IOException;
import java.util.Optional;

public final class PlayGame {
    public record View(Match match, TrainingController.Position position, boolean promoting, String result, String move,
                       Library.Item archive) {}
    private final Practice host;
    private final StudyBoard input = new StudyBoard();
    final Session session = new Session();
    private Match current;
    private String result = "";
    private Optional<Library.Item> archive = Optional.empty();

    PlayGame(Practice host) { this.host = host; }

    public View getView() {
        Chess board = current.board();
        Chess before = board.getPrevious();
        String move = before == null ? "" : before.getFullmoveNumber()
                + (before.isWhiteToMove() ? ". " : "… ") + before.san(board.getLastMove());
        return new View(current, input.snapshot(board), input.promoting(), result, move, archive.orElse(null));
    }

    public void start() {
        Match match = host.setup.newMatch();
        host.work(() -> {
            host.games.begin(match);
            return match;
        }, this::resume);
    }

    void resume(Match match) {
        current = match.refresh(host.bots.find(match.bot().id()));
        result = "";
        archive = Optional.empty();
        input.orient(match.white());
        host.signal(Practice.Change.MATCH_STARTED);
        reply();
    }

    void reply() {
        if (!host.visible || host.jobs.busy() || current.myTurn() || !result.isEmpty()) return;
        Match prior = current;
        host.work(() -> {
            Bot bot = prior.bot();
            Chess.Move move = bot.maia() ? host.engines.reply(prior.board(), bot.level(), bot.budget())
                    : session.engine(bot).play(prior.board(), bot);
            return host.games.commit(prior, prior.advance(move), false);
        }, this::accept);
    }

    final class Session {
        private Optional<PlayerEngine> process = Optional.empty();

        private PlayerEngine engine(Bot bot) throws IOException {
            if (!process.isPresent()) process = Optional.of(new PlayerEngine(host.executable(bot.engine().executable)));
            return process.get();
        }

        void release() {
            if (!process.isPresent()) return;
            try (PlayerEngine ignored = process.get()) {
                process = Optional.empty();
            } catch (IOException error) {
                Platform.error("Minnow", "Closing player", error);
            }
        }
    }

    public void tap(int square) {
        if (!host.jobs.busy() && result.isEmpty() && current.myTurn()) play(input.tap(current.board(), square));
    }

    public void promote(int index) { play(input.promote(current.board(), index)); }

    private void play(Chess.Move move) {
        if (move == null) { host.emit(); return; }
        Match prior = current;
        host.work(() -> host.games.commit(prior, prior.advance(move), false), this::accept);
    }

    public void save() {
        if (host.jobs.busy() || !archive.isPresent()) return;
        Library.Item item = archive.get();
        if (item.id() != 0) return;
        host.work(() -> host.library.add(true, item.raw(), item.title(), "", 0), id -> {
            archive = Optional.of(new Library.Item(id, item.title(), true, item.raw(), item.fen(), 0,
                    item.collections(), item.moves()));
            host.emit();
        });
    }

    public void resign() {
        Match prior = current;
        host.work(() -> host.games.commit(prior, prior, true), this::accept);
    }

    private void accept(PlayStore.Update update) {
        current = update.match();
        input.clear();
        result = update.result();
        archive = update.archive();
        host.emit();
        if (result.isEmpty()) host.jobs.later(this::reply, TrainingController.SLIDE_MS);
    }
}
