package dev.skydock.harbour;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HarbourFeesTest {
    @Test void fuelCostsOneReputationPer4800TicksRoundedUp() {
        assertEquals(0, HarbourFees.pump(0)); assertEquals(1, HarbourFees.pump(1)); assertEquals(1, HarbourFees.pump(4800));
        assertEquals(2, HarbourFees.pump(4801)); assertEquals(5, HarbourFees.pump(24000)); assertEquals(8, HarbourFees.pump(36000));
    }
    @Test void labourIsOneReputationPerBlockAndAtLeastTwo() {
        assertEquals(2, HarbourFees.labour(1)); assertEquals(2, HarbourFees.labour(2)); assertEquals(3, HarbourFees.labour(3)); assertEquals(120, HarbourFees.labour(120));
    }
    @Test void serviceNumbers() { assertEquals(24000, HarbourFees.FILL_TO); assertEquals(32, HarbourFees.SERVICE_RANGE); assertEquals(64, HarbourFees.DELIVERY_RANGE); }
}
