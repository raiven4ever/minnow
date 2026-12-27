package io.github.raiven4ever.minnow.chess;

import org.junit.Test;

import static org.junit.Assert.*;

public class LibraryEntryTest {
    private static final String TAGS = "[White \"Dana\"]\n[Black \"Lee\"]\n\n";
    private static final String BOARD = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR";

    @Test public void countsMainLineMovesFromSavedKeys() {
        assertEquals(0, LibraryEntry.moveCount(fen(" w KQkq - 0 1").key()));
        assertEquals(1, LibraryEntry.moveCount(LibraryEntry.parse(true, TAGS + "1. e4 c5 *").key()));
        assertEquals(2, LibraryEntry.moveCount(LibraryEntry.parse(true, TAGS + "1. e4 e5 2. Nf3 *").key()));
    }

    private static LibraryEntry fen(String fields) {
        return LibraryEntry.parse(false, BOARD + fields);
    }

    @Test public void positionIdentityPreservesRawAndIgnoresOnlyFullmove() {
        LibraryEntry start = fen(" b KQkq e3 0 1");
        LibraryEntry later = fen(" b KQkq e3 0 37");
        assertEquals(start.key(), later.key());
        assertEquals(BOARD + " b KQkq e3 0 37", later.fen());
        assertEquals(later.fen(), later.raw());
        assertNotEquals(start.key(), fen(" b KQkq e3 1 1").key());
        assertNotEquals(start.key(), fen(" b KQkq - 0 1").key());
        assertNotEquals(start.key(), fen(" b KQ e3 0 1").key());
        assertNotEquals(fen(" b KQkq - 0 1").key(), fen(" w KQkq - 0 1").key());
    }

    @Test public void canonicalMainlineUsesStartVariantAndMoves() {
        String pgn = TAGS + "1. e4 e5 *";
        LibraryEntry game = LibraryEntry.parse(true, pgn);
        assertEquals(new Chess().fen(), game.fen());
        assertEquals(pgn, game.raw());
        assertEquals(game.key(), LibraryEntry.parse(true,
                TAGS.replace("Dana", "W") + "1. e2e4 (1. d4) e5 {ok} 1-0").key());
        assertNotEquals(game.key(), LibraryEntry.parse(true, TAGS + "1. e4 c5 *").key());
        assertNotEquals(game.key(), LibraryEntry.parse(true, "[Variant \"Chess960\"]\n" + pgn).key());
        assertNotEquals(game.key(), LibraryEntry.parse(false, game.fen()).key());
    }

    @Test public void combiningConflictingNotesPreservesBothVersionsAndMovePaths() {
        String original = TAGS + "1. e4! {good} e5 (1... c5) *";
        String incoming = TAGS + "1. e4? {bad} e5 $1 (1... e6 2. d4 (2. c4)) ; test\n*";
        String merged = PgnNotes.merge(original, incoming);
        assertEquals(LibraryEntry.parse(true, original).key(), LibraryEntry.parse(true, merged).key());
        assertTrue(merged.contains("{good}"));
        assertTrue(merged.contains("{bad}"));
        assertTrue(merged.contains("(1... c5)"));
        assertTrue(merged.contains("(1... e6 2. d4 (2. c4))"));
        assertTrue(merged.contains("$1"));
        assertTrue(merged.contains("; test"));
        assertEquals(merged, PgnNotes.merge(merged, incoming));
        assertThrows(IllegalArgumentException.class, () -> PgnNotes.merge(original, TAGS + "1. d4 *"));
    }
}
