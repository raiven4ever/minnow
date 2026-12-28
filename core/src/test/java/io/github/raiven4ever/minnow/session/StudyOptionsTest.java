package io.github.raiven4ever.minnow.session;

import static org.junit.Assert.*;
import org.junit.Test;

public class StudyOptionsTest {
    @Test public void linkingAndUnlinkingPreservesSettings() {
        var maia = StudyOptions.Role.profile(io.github.raiven4ever.minnow.training.Bot.custom("Maia", true, 2000, 1));
        var other = io.github.raiven4ever.minnow.training.Bot.custom("Other", false, 20, 3000);
        StudyOptions options = StudyOptions.initial(other).change(false, StudyOptions.MANUAL, true)
                .changeAnalyst(maia);
        assertEquals(options.analyst(), options.black());
        assertTrue(options.white().manual());
        options = options.change(false, options.black(), false).changeAnalyst(StudyOptions.Role.profile(other));
        assertEquals(maia, options.black());
        assertTrue(options.stop().black().manual());
    }
}
