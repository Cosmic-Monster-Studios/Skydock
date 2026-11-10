package dev.skydock.gun;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each cannon reloads on its own clock, and a player's fire input is heard at most every other tick. */
class FireRateTest {
    @Test void eachCannonReloadsInFortyTicks() {
        assertTrue(CannonAim.ready(100, 60, CannonAim.RELOAD)); assertFalse(CannonAim.ready(99, 60, CannonAim.RELOAD));
        assertTrue(CannonAim.ready(0, Long.MIN_VALUE / 2, CannonAim.RELOAD), "a cannon that never fired is ready");
    }
    @Test void aPlayerIsHeardAtMostOnceEveryTwoTicks() {
        assertFalse(CannonAim.ready(61, 60, CannonAim.INPUT_GAP)); assertTrue(CannonAim.ready(62, 60, CannonAim.INPUT_GAP));
    }
}
