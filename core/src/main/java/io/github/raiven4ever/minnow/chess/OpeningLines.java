package io.github.raiven4ever.minnow.chess;

import java.util.*;
import java.util.regex.Matcher;

/** Follow PGN alternatives from the position *before* the annotated move. */
public final class OpeningLines {
    public record Line(String key, String name, List<Chess> boards) {
        public Line { boards = Collections.unmodifiableList(new ArrayList<>(boards)); }
    }

    private static final String OPEN = "(", CLOSE = ")";
    private final List<Line> lines = new ArrayList<>();
    private final Deque<Chess> stack = new ArrayDeque<>();
    private Chess current;
    private int skip;

    public OpeningLines(Pgn game) {
        lines.add(new Line("", game.variation, game.getPositions()));
        if (!game.raw.contains("(")) return;
        current = game.getPositions().get(0);
        String data = game.raw.replace("\ufeff", "").trim();
        Matcher scanner = Pgn.TOKEN.matcher(data).region(game.movesOffset, data.length());
        while (scanner.find()) read(scanner.group());
    }

    public List<Line> getLines() { return Collections.unmodifiableList(lines); }

    private void read(String token) {
        if (skip > 0) {
            if (OPEN.equals(token)) skip++;
            if (CLOSE.equals(token)) skip--;
            return;
        }
        switch (token) {
            case OPEN -> {
                if (current.previous == null) skip++;
                else { stack.push(current); current = current.previous; }
            }
            case CLOSE -> {
                if (current.previous != null) lines.add(variation(current));
                current = stack.pop();
            }
            default -> move(token);
        }
    }

    private void move(String token) {
        if (token.matches("1-0|0-1|1/2-1/2|\\*|\\d+\\.+|\\.{3}|[?!]+|e\\.p\\.")
                || Character.isWhitespace(token.charAt(0)) || "{;$".indexOf(token.charAt(0)) >= 0) return;
        try {
            current = current.play(current.resolve(token));
        } catch (IllegalArgumentException invalid) {
            if (stack.isEmpty()) throw invalid;
            // A broken annotation must not hide its siblings or disable the recorded game.
            current = stack.pop();
            skip++;
        }
    }

    private static Line variation(Chess end) {
        List<Chess> boards = new ArrayList<>();
        for (Chess node = end; node != null; node = node.previous) boards.add(node);
        Collections.reverse(boards);
        StringBuilder moves = new StringBuilder();
        StringBuilder title = new StringBuilder();
        for (int i = 1; i < boards.size(); i++) {
            Chess before = boards.get(i - 1);
            Chess.Move move = boards.get(i).last;
            moves.append(move.uci()).append(' ');
            if (before.white) title.append(before.full).append(". ");
            title.append(before.san(move)).append(' ');
        }
        return new Line(moves.toString().trim(), title.toString().trim(), boards);
    }
}
