package io.github.raiven4ever.minnow.training;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

public class PreviewTest {
    @Test public void previewUsesPiecesWithoutRevalidatingAdvancedCounters() {
        String game = "[White \"A\"]\n[Black \"B\"]\n[FEN \"8/8/4k3/3p4/3P4/4K3/8/5R2 w - - 149 42\"]\n\n42. Ra1 Kf5 *";
        List<String> frames = Preview.frames(game);
        assertEquals(3, frames.size());
        assertEquals(64, frames.get(2).length());
        assertEquals('R', frames.get(2).charAt(56));
    }
}
