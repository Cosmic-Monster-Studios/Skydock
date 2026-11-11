package dev.skydock.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** How a ring's channel colour shows: full for the next gate, dimmed once passed. */
class GateRendererTest {
    @Test void passedGatesDimAndTheNextGlows() {
        assertEquals(0xFFFF8040, GateRenderer.tint(0xFF8040, true, false));
        assertEquals(0xFF592C16, GateRenderer.tint(0xFF8040, false, true));
        assertEquals(0xFFB2592C, GateRenderer.tint(0xFF8040, false, false));
    }
}
