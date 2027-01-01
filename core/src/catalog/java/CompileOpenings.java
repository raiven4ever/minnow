import io.github.raiven4ever.minnow.chess.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class CompileOpenings {
    public static void main(String[] args) throws IOException {
        var lines = new ArrayList<String[]>();
        for (String letter : List.of("a", "b", "c", "d", "e")) {
            var file = Files.readAllLines(Path.of(args[0], letter + ".tsv"));
            if (!file.remove(0).equals("eco\tname\tpgn")) throw new IOException("Unexpected TSV header");
            for (String line : file) lines.add(line.split("\t"));
        }
        lines.sort(Comparator.comparing(row -> row[1], String.CASE_INSENSITIVE_ORDER));
        Path output = Path.of(args[1]);
        Files.createDirectories(output.getParent());
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(output)))) {
            out.writeInt(lines.size());
            for (var fields : lines) emit(out, fields);
        }
    }

    private static void emit(DataOutputStream out, String[] fields) throws IOException {
        var game = new Pgn("[White \"White\"]\n[Black \"Black\"]\n\n" + fields[2]);
        var boards = game.getPositions();
        Chess end = boards.get(boards.size() - 1);
        var phase = GamePhase.timeline(boards).get(boards.size() - 1);
        for (String field : fields) out.writeUTF(field);
        out.writeUTF(end.fen());
        out.writeUTF(Openings.key(end));
        out.writeUTF(phase.name());
        out.writeInt(boards.size() - 1);
        String moves = fields[2].replaceAll("\\d+\\.+\\s*", "");
        StringJoiner uci = new StringJoiner(" ");
        for (Chess board : boards) if (board.getLastMove() != null) uci.add(board.getLastMove().uci());
        out.writeUTF(String.join(" ", fields[0], fields[1], moves, uci.toString()).toLowerCase(Locale.ROOT));
    }
}
