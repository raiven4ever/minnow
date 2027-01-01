package io.github.raiven4ever.minnow.session;

import static org.junit.Assert.*;
import io.github.raiven4ever.minnow.chess.Chess;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class BoardApiTest {
    @Test public void snapshotPreservesHighBitsAndIndependentOverlays() {
        var p = new TrainingController.Position(new Chess().getBoard(), false, 63,
                Long.MIN_VALUE | 1L, new Chess.Move(52, 36, '.'), new Chess.Move(12, 28, '.'));
        var data = (Map<?, ?>) BoardApi.snapshot(p, new Chess());
        assertEquals(List.of(0, 63), data.get("targets"));
        assertEquals(false, data.get("bottom"));
        assertEquals(63, data.get("selected"));
        assertEquals("e2e4", ((Map<?, ?>) data.get("last")).get("uci"));
        assertEquals("e7e5", ((Map<?, ?>) data.get("arrow")).get("uci"));
    }
}
