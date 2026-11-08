package dev.skydock.client.part;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The streamer's per-frame flutter clock. */
class SpeedPennantRendererTest {
    @Test void theFlutterAdvancesOncePerFrameFromItsSecondFrame() {
        SpeedPennantRenderer.Flutter flutter = new SpeedPennantRenderer.Flutter();
        assertEquals(0, flutter.advance(100, 6), "the first frame only stores the time");
        assertEquals(.6, flutter.advance(102, 6), 1e-9, "two ticks at 6 Hz");
        assertEquals(.6, flutter.advance(102, 6), 1e-9, "a second part in the same frame adds nothing");
        assertEquals(1.6, flutter.advance(10_000, 1), 1e-9, "a hitch or a pause adds at most one second");
        assertEquals(1.6, flutter.advance(50, 6), 1e-9, "a clock that steps back adds nothing");
        assertEquals(1.65, flutter.advance(51, 1), 1e-9, "and it carries on from there");
    }
}
