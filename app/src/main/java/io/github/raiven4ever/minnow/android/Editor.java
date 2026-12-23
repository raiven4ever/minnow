package io.github.raiven4ever.minnow.android;

import io.github.raiven4ever.minnow.chess.BoardDraft;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.chess.OpeningLines;
import io.github.raiven4ever.minnow.chess.OpeningLines.Line;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public final class Editor {
    private final Practice host;
    public final BoardDraft draft = new BoardDraft();
    private List<Chess> line = Collections.emptyList();
    private Optional<Library.Item> source = Optional.empty();
    private int ply;
    private boolean preview;
    private boolean opening;
    private List<Line> alternatives = Collections.emptyList();
    private String branch = "";
    private String openingName = "";

    Editor(Practice host) { this.host = host; }

    public record View(String name, int ply, int last, String move, String moves, boolean opening, Bookmarks.Link link, List<Line> choices) {
        public View { choices = Collections.unmodifiableList(new ArrayList<>(choices)); }
    }

    private record Loaded(String name, List<Line> lines) {}

    void begin(Bookmarks.SetupSource start) {
        preview = true;
        source = Optional.of(start.item());
        opening = start.opening();
        host.work(() -> {
            if (!start.item().game()) return new Loaded(start.item().title(), Collections.singletonList(
                    new Line("", "", Collections.singletonList(Chess.parse(start.item().fen())))));
            Pgn game = new Pgn(start.item().raw());
            List<Line> lines = start.opening() ? new OpeningLines(game).getLines()
                    : Collections.singletonList(new Line("", "", game.getPositions()));
            if (lines.stream().noneMatch(row -> row.key().equals(start.line())))
                throw new IllegalArgumentException("This variation is unavailable.");
            return new Loaded(game.opening.isEmpty() ? start.item().title() : game.opening, lines);
        }, loaded -> {
            openingName = loaded.name();
            alternatives = loaded.lines();
            Line chosen = alternatives.stream().filter(row -> row.key().equals(start.line())).findFirst().orElseThrow(IllegalStateException::new);
            branch = chosen.key();
            line = chosen.boards();
            jump(start.ply() < 0 ? line.size() - 1 : start.ply());
        });
    }

    public void select(Line chosen) {
        branch = chosen.key();
        line = chosen.boards();
        jump(line.size() - 1);
    }

    public void fresh(Chess position) {
        preview = false;
        line = Collections.singletonList(position);
        source = Optional.empty();
        branch = "";
        alternatives = Collections.emptyList();
        opening = false;
        jump(0);
    }

    public void jump(int index) {
        ply = Math.max(0, Math.min(index, line.size() - 1));
        draft.load(line.get(ply));
        host.show(preview ? Practice.Page.LINE : Practice.Page.EDITOR);
    }

    public void load(String text) {
        host.work(() -> text.trim().startsWith("[") ? new Pgn(PgnInput.checked(text)).getPositions()
                : Collections.singletonList(Chess.parse(text)), positions -> {
            preview = false;
            source = Optional.empty();
            branch = "";
            alternatives = Collections.emptyList();
            opening = false;
            line = positions;
            jump(0);
        });
    }

    public View view() {
        String name = opening ? openingName : source.map(Library.Item::title).orElse("Set up position");
        long id = source.map(Library.Item::id).orElse(0L);
        Chess board = line.get(ply);
        String move = ply == 0 ? "Start" : "After " + line.get(ply - 1).getFullmoveNumber()
                + (board.isWhiteToMove() ? "… " : ". ") + line.get(ply - 1).san(board.getLastMove());
        int anchor = opening ? ply : 0;
        Bookmarks.Link link = host.links.stream().filter(x -> x.item() == id && x.opening() == opening && x.ply() == anchor && branch.equals(x.line()))
                .findFirst().orElse(new Bookmarks.Link(id, anchor, opening, false, false, name, branch,
                        board.fen(), line.size() > 1));
        String moves = opening ? new io.github.raiven4ever.minnow.training.AnalysisSession(board).notation() : "";
        return new View(name, ply, line.size() - 1, move, moves, opening, link, alternatives);
    }

    public void use(String action, String title, boolean white) {
        try {
            Chess board = draft.validate();
            switch (action) {
                case "Edit" -> { preview = false; opening = false; host.show(Practice.Page.EDITOR); }
                case "Analyze" -> host.study(board, draft.view().bottom());
                case "Survive" -> host.survive(board);
                case "Save" -> save(board, title, false);
                case "Replace" -> save(board, title, true);
                case "Play" -> play(board, white);
                default -> throw new IllegalArgumentException("Unavailable action");
            }
        } catch (IllegalArgumentException failure) {
            host.error(failure.getMessage());
        }
    }

    public void opponent(boolean white) {
        try {
            play(draft.validate(), white);
            host.show(Practice.Page.BOTS);
        } catch (IllegalArgumentException failure) {
            host.error(failure.getMessage());
        }
    }

    private void play(Chess board, boolean white) {
        if (board.outcome() != null) throw new IllegalArgumentException("This position has already ended.");
        String key = opening ? source.orElseThrow(IllegalStateException::new).id() + "/" + ply + (branch.isEmpty() ? "" : "/" + branch) : "";
        host.setup.custom(board, view().name(), key);
        if (!white) host.setup.configure(null, false, true);
    }

    private void save(Chess board, String title, boolean replace) {
        host.work(() -> {
            if (!replace) return host.library.add(false, board.fen(), title, "", 0);
            long[] result = new long[1];
            host.store.transaction(db -> {
                long id = host.library.add(false, board.fen(), title, "", 0);
                result[0] = id;
                Library.Item original = source.orElseThrow(IllegalStateException::new);
                for (String folder : original.collections()) host.library.move(Collections.singletonList(id), null, folder);
                host.library.trash(Collections.singletonList(original.id()));
            });
            return result[0];
        }, host::item);
    }
}
