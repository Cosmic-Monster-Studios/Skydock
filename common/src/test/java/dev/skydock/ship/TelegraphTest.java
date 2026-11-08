package dev.skydock.ship;

import org.junit.jupiter.api.Test;
import static dev.skydock.ship.Telegraph.*;
import static org.junit.jupiter.api.Assertions.*;

class TelegraphTest {
    @Test void stepsCarryTheirEnginePower() {
        assertEquals(-.5, power(ASTERN)); assertEquals(0, power(STOP)); assertEquals(.25, power(SLOW));
        assertEquals(.5, power(HALF)); assertEquals(1, power(FULL)); assertEquals(1, power(FLANK));
        assertEquals(1.1, FLANK_SPEED); assertEquals(1.25, FLANK_THRUST); assertEquals(2.0, FLANK_FUEL);
    }
    @Test void stepsClampToAsternAndFlank() {
        assertEquals(FLANK, step(FLANK, 1)); assertEquals(ASTERN, step(ASTERN, -1)); assertEquals(HALF, step(SLOW, 1));
        assertEquals(FLANK, clamp(99)); assertEquals(ASTERN, clamp(-7));
    }
    @Test void heldKeysOverrideTheTelegraphOnlyWhileHeld() {
        assertEquals(.5, demand(false, 0, 0f, HALF));
        assertEquals(1, demand(false, 0, 1f, SLOW), "held W drives at FULL");
        assertEquals(1, demand(false, 0, 1f, FLANK), "held W never slows a ship set to FLANK");
        assertEquals(-1, demand(false, 0, -1f, FULL), "held S is full astern");
        assertEquals(.7, demand(true, .7, 1f, HALF), "cruise ignores the telegraph");
    }
    @Test void atStopTheDemandIsTheHeldThrottleAsToday() {
        for (float t : new float[] {-1, -.5f, -.0005f, 0, .0005f, .3f, 1}) assertEquals(t, demand(false, 0, t, STOP), 1e-9);
    }
    @Test void flankOverdrivesUnlessCruisingOrHeldAstern() {
        assertTrue(flank(false, 0, FLANK)); assertTrue(flank(false, 1, FLANK)); assertFalse(flank(false, -1, FLANK));
        assertFalse(flank(true, 0, FLANK)); assertFalse(flank(false, 0, FULL));
    }
    @Test void dryEnginesRingBackToStop() {
        assertTrue(runsDry(true, 2, SLOW, false)); assertTrue(runsDry(true, 2, ASTERN, false));
        assertFalse(runsDry(true, 2, SLOW, true)); assertFalse(runsDry(true, 0, SLOW, false));
        assertFalse(runsDry(false, 2, SLOW, false)); assertFalse(runsDry(true, 2, STOP, false));
    }
    @Test void upperHalfRingsAheadLowerHalfAstern() {
        assertEquals(1, blockDelta(.5)); assertEquals(1, blockDelta(.99)); assertEquals(-1, blockDelta(.49)); assertEquals(-1, blockDelta(0));
    }
    @Test void namesParseBothWays() {
        String[] names = {"astern", "stop", "slow", "half", "full", "flank"};
        for (int s = ASTERN; s <= FLANK; s++) { assertEquals(s, parse(names[s + 1])); assertEquals("hud.skydock.telegraph_" + names[s + 1], key(s)); }
        assertEquals(HALF, parse("HALF")); assertEquals(-2, parse("warp"));
    }
    @Test void nearestStepToACruisePower() {
        assertEquals(FULL, nearest(.96)); assertEquals(HALF, nearest(.4)); assertEquals(SLOW, nearest(.3));
        assertEquals(ASTERN, nearest(-.3)); assertEquals(STOP, nearest(0)); assertEquals(FULL, nearest(3), "FULL before FLANK at equal power");
    }
    @Test void aNotchWhileCruisingStartsFromTheNearestStep() {
        double fast = .6 / .624; // 12 b/s on an Aether Drive
        assertEquals(HALF, next(true, fast, STOP, -1), "not SLOW");
        assertEquals(FLANK, next(true, fast, STOP, 1));
        assertEquals(SLOW, next(false, 0, STOP, 1)); assertEquals(FLANK, next(false, 0, FLANK, 1));
    }
    @Test void aShipThatCannotDriveRefusesTheTelegraph() {
        assertEquals("message.skydock.telegraph_moored", refusal(true, 2, STOP));
        assertEquals("message.skydock.telegraph_no_engine", refusal(false, 0, STOP));
        assertNull(refusal(false, 1, STOP));
        assertNull(refusal(false, 0, SLOW), "ringing back toward STOP is never refused");
        assertNull(refusal(true, 2, ASTERN));
    }
    @Test void aPlayerHearsARefusalOnceASecond() {
        assertEquals(20, REFUSAL_GAP);
        assertFalse(ready(119, 100, REFUSAL_GAP)); assertTrue(ready(120, 100, REFUSAL_GAP));
    }
    @Test void rateLimitsCountWholeTicks() {
        assertTrue(ready(10, 8, 2)); assertFalse(ready(10, 9, 2)); assertFalse(ready(10, 7, 4)); assertTrue(ready(10, 6, 4));
        assertTrue(ready(0, Long.MIN_VALUE / 2, 4), "a ship that never rang is ready");
    }
    @Test void theWhistleBlowsOnlyOnARiseToFullOrFlank() {
        assertTrue(whistles(HALF, FULL)); assertTrue(whistles(FULL, FLANK)); assertTrue(whistles(STOP, FULL));
        assertFalse(whistles(FLANK, FULL), "slowing to FULL is no rise"); assertFalse(whistles(SLOW, HALF)); assertFalse(whistles(FLANK, FLANK));
    }
}
