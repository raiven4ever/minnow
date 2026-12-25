package io.github.raiven4ever.minnow.session;

import static org.junit.Assert.*;
import org.junit.Test;

public class StudyOptionsTest {
    @Test public void linkingAndUnlinkingPreservesSettings() {
        StudyOptions options = StudyOptions.initial().change(false, StudyOptions.MANUAL, true)
                .changeAnalyst(StudyOptions.MINNOW);
        assertEquals(options.analyst(), options.black());
        assertTrue(options.white().manual());
        options = options.change(false, options.black(), false).changeAnalyst(StudyOptions.Role.stockfish(8));
        assertEquals(StudyOptions.MINNOW, options.black());
        assertTrue(options.stop().black().manual());
    }
}
