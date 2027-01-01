package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Pgn;
import org.junit.Test;
import static org.junit.Assert.*;

public class VariationTest {
    private static final String HEADER = "[White \"Kim\"]\n[Black \"Pat\"]\n\n";
    private static final String MOVES = "1.e4! {centre} (1.d4 d5 (1... Nf6 $5) 2.c4) (1.c4) e5 2.Nf3 *";

    @Test public void drawingsBelongToOnePosition() {
        var game = new Pgn(HEADER + "1.e4 {centre [%cal Ge2e4,Rd1h5] [%csl Be4]} e5 *");
        var session = new AnalysisSession(game);
        session.next();
        var node = session.getCurrent();
        assertEquals("centre", node.getComment());
        assertEquals(3, node.drawings.getShapes().size());
        node.drawings.toggle(new io.github.raiven4ever.minnow.chess.Drawings.Shape(52, 36, "G"));
        session.next();
        assertTrue(session.getCurrent().drawings.getShapes().isEmpty());
        var exported = session.getTree().export(session.getCurrent(), true);
        assertTrue(exported.contains("[%cal Rd1h5]"));
        assertFalse(exported.contains("Ge2e4"));
        var copy = new AnalysisSession(new Pgn(exported));
        copy.next();
        assertEquals(node.drawings.getShapes(), copy.getCurrent().drawings.getShapes());
    }

    @Test public void pasteWithoutTagsOrFromFen() {
        var line = StudyInput.paste("1. e4 (1. d4) e5 2. Nf3");
        assertEquals(2, line.getCurrent().getChildren().size());
        assertEquals(3, line.getLastIndex());
        assertEquals(0, StudyInput.paste(line.getPosition().fen()).getLastIndex());
        assertThrows(IllegalArgumentException.class, () -> StudyInput.paste("1. e5"));
    }

    @Test public void nestedRoundTrip() {
        var session = new AnalysisSession(new Pgn(HEADER + MOVES));
        var root = session.getTree().root;
        assertEquals(3, root.getChildren().size());
        assertEquals("centre", root.getChildren().get(0).getComment());
        assertTrue(root.getChildren().get(0).getGlyphs().contains(1));
        var knight = root.getChildren().get(1).getChildren().get(1);
        assertTrue(knight.getGlyphs().contains(5));
        session.variations.jump(knight.id);
        session.variations.promote(true);
        assertSame(knight, session.getTree().line(root).get(2));
        session.getCurrent().setComment("King's Indian idea");
        var copy = new AnalysisSession(new Pgn(session.getTree().export(root, true)));
        copy.last();
        assertEquals("1. d4 Nf6", copy.notation());
        assertEquals("King's Indian idea", copy.getCurrent().getComment());
        assertEquals(3, copy.getTree().root.getChildren().size());
        assertEquals(2, copy.getCurrent().parent.getChildren().size());
        assertEquals(1, new AnalysisSession(new Pgn(session.getTree().export(root, false))).getTree().root.getChildren().size());
    }

    @Test public void navigatingToOriginalKeepsOtherMoves() {
        var session = new AnalysisSession(new Pgn(HEADER + MOVES));
        session.next();
        session.play(session.getPosition().resolve("c5"));
        var side = session.getCurrent();
        session.restore();
        assertEquals("e5", session.getCurrent().san);
        session.variations.branch(false);
        assertEquals("e4", session.getCurrent().san);
        session.variations.jump(side.id);
        session.variations.delete();
        assertNull(session.getTree().find(side.id));
        session.variations.delete();
        session.restore();
        assertEquals("e4", session.getCurrent().san);
        assertEquals(3, session.getLastIndex());
    }

    @Test public void blackStartAndInvalidSideLine() {
        var session = new AnalysisSession(new Pgn(HEADER + "[FEN \"4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 17\"]\n17...dxe3 (17...Qh8) *"));
        assertFalse(session.getTree().getWarning().isEmpty());
        session.last();
        assertEquals("17... dxe3", session.notation());
        assertEquals(session.getPosition().fen(), new Pgn(session.getTree().export(session.getCurrent(), true)).getPositions().get(1).fen());
    }
}
