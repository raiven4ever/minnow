package io.github.raiven4ever.minnow.android;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.training.Survival;
import java.util.Optional;
import org.junit.Test;

import static org.junit.Assert.*;

public class GameBoardTest {
    private TrainingController.Playing state;

    private GameBoard board(Chess start) {
        Survival session = Survival.begin(1, start, 100, 7);
        return new GameBoard(session, screen -> state = (TrainingController.Playing) screen) {
            @Override boolean busy() { return false; }

            @Override void submit(Chess.Move move) {
                pending = Optional.of(move);
                selected = -1;
                showBoard();
            }
        };
    }

    @Test public void previewDoesNotCommitOrAcceptAnotherMove() {
        Chess start = new Chess();
        GameBoard board = board(start);
        Chess.Move move = start.resolve("e4");
        board.tap(move.from());
        assertEquals(move.from(), state.position().selected());
        assertNotEquals(0L, state.position().targets() & (1L << move.to()));
        board.tap(move.to());
        assertTrue(state.grading());
        assertEquals(start.play(move).getBoard(), state.position().pieces());
        assertSame(start, state.session().board());
        TrainingController.Playing preview = state;
        board.tap(move.from());
        assertSame(preview, state);
    }

    @Test public void studyArrowUsesBoardCoordinatesAndDoesNotLeakToTheNextPuzzle() {
        Chess start = new Chess();
        Chess.Move answer = start.resolve("Nf3");
        StudyBoard input = new StudyBoard();
        input.orient(false);
        assertNull(input.snapshot(start).arrow());
        TrainingController.Position feedback = input.snapshot(start, answer);
        assertFalse(feedback.white());
        assertEquals(start.getBoard(), feedback.pieces());
        assertEquals(answer, feedback.arrow());
        assertNull(feedback.last());
        assertNull(input.snapshot(start.play(answer)).arrow());
    }

    @Test public void blackPromotionCanBeDismissedAndRetried() {
        Chess start = Chess.parse("4k3/8/8/8/8/8/p7/4K3 b - - 0 19");
        Chess.Move move = start.resolve("a1=N");
        GameBoard board = board(start);
        board.tap(move.from());
        board.tap(move.to());
        assertTrue(state.promoting());
        board.promote(-1);
        assertFalse(state.promoting());
        assertFalse(state.position().white());
        board.tap(move.to());
        board.promote(3);
        assertEquals(move, state.position().last());
    }
}
