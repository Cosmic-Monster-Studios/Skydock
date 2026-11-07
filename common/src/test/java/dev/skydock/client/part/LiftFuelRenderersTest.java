package dev.skydock.client.part;

import dev.skydock.ship.DriveTelemetry;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The lift and fuel parts' renderers read their gauges right. */
class LiftFuelRenderersTest {
    @Test void theNeedleReadsEnduranceAgainstTwentyMinutes() {
        assertEquals(-135, FuelBunkerRenderer.needleDegrees(0), 1e-6); assertEquals(0, FuelBunkerRenderer.needleDegrees(600), 1e-6);
        assertEquals(135, FuelBunkerRenderer.needleDegrees(1200), 1e-6); assertEquals(135, FuelBunkerRenderer.needleDegrees(40000), 1e-6);
    }
    @Test void aShipWithNoEnginesReadsEmptyNotFull() { assertEquals(-135, FuelBunkerRenderer.needleDegrees(DriveTelemetry.NO_ENGINES), 1e-6); }
}
