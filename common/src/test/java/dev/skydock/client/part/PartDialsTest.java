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
    @Test void panelDialsSweepFromRestToFullScale() {
        assertEquals(-135, InstrumentPanelRenderer.sweep(0)); assertEquals(0, InstrumentPanelRenderer.sweep(.5)); assertEquals(135, InstrumentPanelRenderer.sweep(2));
        assertEquals(.5, InstrumentPanelRenderer.speedFraction(7), 1e-9); assertEquals(1, InstrumentPanelRenderer.speedFraction(20));
    }
    @Test void theAltitudeCounterShowsThreeDigits() {
        assertEquals("072", InstrumentPanelRenderer.counter(72.4)); assertEquals("-12", InstrumentPanelRenderer.counter(-12.2));
        assertEquals("999", InstrumentPanelRenderer.counter(1200)); assertEquals("-99", InstrumentPanelRenderer.counter(-200));
    }
}
