package dev.skydock.client.part;

import org.junit.jupiter.api.Test;
import static dev.skydock.ship.Telegraph.*;
import static org.junit.jupiter.api.Assertions.*;

class PartDialsTest {
    @Test void theTelegraphPointerSitsOnEachSectorCentre() {
        float[] expected = {-75, -45, -15, 15, 45, 75};
        for (int s = ASTERN; s <= FLANK; s++) assertEquals(expected[s + 1], EngineTelegraphRenderer.dialAngle(s), 1e-4, "step " + s);
    }
    @Test void theLeverStandsUprightAtStop() {
        assertEquals(0, EngineTelegraphRenderer.leverAngle(STOP)); assertEquals(-30, EngineTelegraphRenderer.leverAngle(ASTERN));
        assertEquals(45, EngineTelegraphRenderer.leverAngle(FULL)); assertEquals(60, EngineTelegraphRenderer.leverAngle(FLANK));
    }
}
