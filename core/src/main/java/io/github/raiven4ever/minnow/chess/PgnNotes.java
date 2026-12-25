package io.github.raiven4ever.minnow.chess;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;

/** Align comments and intact variation subtrees by mainline ply. The original files stay separate. */
public final class PgnNotes {
    private final StringBuilder text;
    private final List<Integer> offsets = new ArrayList<>();
    private final List<List<String>> notes = new ArrayList<>();
    private int depth;
    private int variationStart;

    private PgnNotes(Pgn game) {
        String data = game.raw.replace("\ufeff", "").trim();
        text = new StringBuilder(data);
        beginPly(game.movesOffset);
        Matcher tokens = Pgn.TOKEN.matcher(data).region(game.movesOffset, data.length());
        while (tokens.find()) read(tokens);
        if (offsets.size() != game.getPositions().size())
            throw new IllegalArgumentException("Could not align the game annotations.");
    }

    private void beginPly(int offset) {
        offsets.add(offset);
        notes.add(new ArrayList<>());
    }

    private void add(String token) {
        notes.get(notes.size() - 1).add(token);
    }

    private void read(Matcher tokens) {
        String token = tokens.group();
        switch (token) {
            case "(" -> {
                if (depth == 0) variationStart = tokens.start();
                depth++;
            }
            case ")" -> {
                depth--;
                if (depth == 0) add(text.substring(variationStart, tokens.end()));
            }
            default -> {
                if (depth == 0 && !Character.isWhitespace(token.charAt(0))) readMain(token, tokens.end());
            }
        }
    }

    private void readMain(String token, int end) {
        if (token.matches("1-0|0-1|1/2-1/2|\\*|\\d+\\.+|\\.{3}|e\\.p\\.")) return;
        if (token.startsWith(";")) {
            add(token + "\n");
        } else if (token.startsWith("{") || token.startsWith("$") || token.matches("[?!]+")) {
            add(token);
        } else {
            beginPly(end);
            String suffix = token.replaceFirst("^[^?!]*", "");
            if (!suffix.isEmpty()) add(suffix);
        }
    }

    public static String merge(String original, String incoming) {
        if (original.equals(incoming)) return original;
        Pgn source = new Pgn(original);
        Pgn extra = new Pgn(incoming);
        if (!LibraryEntry.from(source).key().equals(LibraryEntry.from(extra).key()))
            throw new IllegalArgumentException("These games have different moves.");
        PgnNotes result = new PgnNotes(source);
        return result.merge(new PgnNotes(extra));
    }

    private String merge(PgnNotes extra) {
        StringBuilder annotation = new StringBuilder();
        for (int i = offsets.size() - 1; i >= 0; i--) {
            List<String> additions = extra.notes.get(i);
            additions.removeAll(notes.get(i));
            if (!additions.isEmpty()) {
                annotation.setLength(0);
                for (String note : additions) annotation.append(' ').append(note);
                text.insert(offsets.get(i).intValue(), annotation.append('\n'));
            }
        }
        return text.toString();
    }
}
