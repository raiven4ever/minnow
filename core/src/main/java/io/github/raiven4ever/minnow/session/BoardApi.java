package io.github.raiven4ever.minnow.session;

import static io.github.raiven4ever.minnow.session.Args.*;
import io.github.raiven4ever.minnow.chess.BoardGeometry;
import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Openings;
import java.util.ArrayList;
import java.util.List;

final class BoardApi {
    BoardApi(Bindings sdk) {
        sdk.query("board.phase", a -> io.github.raiven4ever.minnow.chess.GamePhase.classify(Chess.parse(a.text(1))).name());
        sdk.query("board.index", a -> BoardGeometry.index(a.text(1)));
        sdk.query("board.name", a -> Chess.square(BoardGeometry.display(a.n(1), true)));
        sdk.query("board.pieces", a -> BoardGeometry.placement(a.text(1)));
        sdk.query("board.replace", a -> BoardGeometry.replace(a.text(1), a.n(2), a.text(3)));
        sdk.query("board.inspect", a -> inspect(Chess.parse(a.text(1))));
        sdk.query("board.play", a -> {
            Chess chess = Chess.parse(a.text(1));
            for (Chess.Move move : chess.legal())
                if (move.uci().equals(a.text(2))) return inspect(chess.play(move));
            return null;
        });
    }

    private static Object inspect(Chess chess) {
        boolean white = chess.isWhiteToMove();
        String board = chess.getBoard();
        return dict("fen", chess.fen(), "pieces", board, "white", white,
                "check", chess.check(white) ? board.indexOf(white ? 'K' : 'k') : null,
                "last", path(chess.getLastMove()), "moves", map(chess.legal(), BoardApi::path));
    }

    static Object snapshot(TrainingController.Position p, Chess board) {
        return snapshot(p, board, "");
    }

    static Object snapshot(TrainingController.Position p, Chess board, String fallback) {
        String opening = Openings.identify(board);
        List<Integer> targets = new ArrayList<>();
        for (long bits = p.targets(); bits != 0; bits &= bits - 1)
            targets.add(Long.numberOfTrailingZeros(bits));
        return dict("opening", opening.isEmpty() ? fallback : opening, "pieces", p.pieces(), "bottom", p.white(), "selected", p.selected(),
                "targets", targets, "last", path(p.last()), "arrow", path(p.arrow()));
    }

    private static Object path(Chess.Move move) {
        return move == null ? null : dict("from", move.from(), "to", move.to(), "uci", move.uci());
    }
}
