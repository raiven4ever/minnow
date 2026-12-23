package io.github.raiven4ever.minnow.android;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.junit.Test;

import static org.junit.Assert.*;

public class PgnInputTest {
    @Test public void streamLimitIsInclusive() throws IOException {
        int limit = 512 * 1024;
        assertEquals(limit, PgnInput.readText(new ByteArrayInputStream(new byte[limit])).length());
        assertThrows(IOException.class, () -> PgnInput.readText(new ByteArrayInputStream(new byte[limit + 1])));
    }
}
