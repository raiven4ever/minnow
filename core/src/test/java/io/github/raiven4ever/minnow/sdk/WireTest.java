package io.github.raiven4ever.minnow.sdk;

import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;

public class WireTest {
    @Test public void nestedFieldsKeepUnicodeOrderAndLongIdentifiers() {
        var frame = Map.of("title", "Leçon ♞", "children", List.of(
                Map.of("id", Long.toString(Long.MAX_VALUE), "event", 32.0),
                Map.of("selected", true, "value", "a\0b")));
        assertEquals(frame, Wire.decode(Wire.encode(frame)));
        assertNull(Wire.decode(Wire.encode(null)));
    }

    @Test public void rejectsUnknownRepeatedTruncatedAndCrossFrameData() {
        for (String data : List.of("?", "{T}", "{S\0\0\0\1xTS\0\0\0\1xF}", "{S\0\0\0\1x0}",
                "N", "S\177\177\177\177", "TF", "A\0\0\0\1".repeat(66) + "F")) {
            assertThrows(IllegalArgumentException.class, () -> Wire.decode(data.getBytes(StandardCharsets.UTF_8)));
        }
    }
}
