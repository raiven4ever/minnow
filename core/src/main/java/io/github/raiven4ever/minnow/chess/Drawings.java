package io.github.raiven4ever.minnow.chess;

import java.util.*;
import java.util.regex.Pattern;

/** A node's PGN colored arrows and squares. Unknown directives stay in the original comment. */
public final class Drawings {
    public record Shape(int from, int to, String color) {
        public Shape {
            BoardGeometry.display(from, true);
            BoardGeometry.display(to, true);
            if (!color.matches("[RGBY]")) throw new IllegalArgumentException("Unknown arrow color");
        }
        String notation() { return color + Chess.square(from) + (from == to ? "" : Chess.square(to)); }
    }

    private static final Pattern MARKS = Pattern.compile(
            "\\[%(?:cal ([RGBY][a-h][1-8][a-h][1-8](?:,[RGBY][a-h][1-8][a-h][1-8])*)"
            + "|csl ([RGBY][a-h][1-8](?:,[RGBY][a-h][1-8])*))\\]");
    private final List<Shape> shapes = new ArrayList<>();

    public List<Shape> getShapes() { return List.copyOf(shapes); }

    public void toggle(Shape mark) {
        boolean existed = shapes.contains(mark);
        shapes.removeIf(s -> s.from == mark.from && s.to == mark.to);
        if (!existed) shapes.add(mark);
    }

    String read(String text) {
        return MARKS.matcher(text).replaceAll(match -> {
            String group = match.group(1) == null ? match.group(2) : match.group(1);
            for (String token : group.split(",")) add(token);
            return "";
        }).trim();
    }

    private void add(String token) {
        int start = BoardGeometry.index(token.substring(1, 3));
        int end = token.length() == 3 ? start : BoardGeometry.index(token.substring(3));
        Shape shape = new Shape(start, end, token.substring(0, 1));
        if (!shapes.contains(shape)) shapes.add(shape);
    }

    String write(String comment) {
        StringJoiner arrows = new StringJoiner(",", "[%cal ", "]").setEmptyValue("");
        StringJoiner circles = new StringJoiner(",", "[%csl ", "]").setEmptyValue("");
        for (Shape shape : shapes) {
            StringJoiner group = shape.from == shape.to ? circles : arrows;
            group.add(shape.notation());
        }
        return (comment + " " + arrows + " " + circles).trim();
    }
}
