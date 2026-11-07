package dev.skydock.ship;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SlideTest {
    @Test void withNoSideNozzlesASlideDoesNothing() {
        assertEquals(0, Handling.slidePush(true, 0, 1, .55), 0);
        assertEquals(Handling.lateralDamping(.4), Handling.slideDamping(.4, Handling.slidePush(true, 0, -1, .55) != 0), 0, "damping is not halved");
    }
    @Test void twoSideNozzlesSlideAScoutAtAboutThreeBlocksPerSecond() {
        double inertia = FlightDynamics.inertia(4600), v = 0;
        for (int t = 0; t < 400; t++) v = v * .97 - v * Handling.slideDamping(0, true) + Handling.slidePush(true, 2, 1, inertia);
        assertEquals(3.23, v * 20, .05);
    }
    @Test void slidingNeedsPowerNozzlesAndInput() {
        assertEquals(0, Handling.slidePush(false, 2, 1, .55), 0, "a dry ship does not slide");
        assertEquals(0, Handling.slidePush(true, 2, .005, .55), 0);
        assertEquals(-Handling.slideAcceleration(2, .55), Handling.slidePush(true, 2, -1, .55), 1e-12, "negative slides to port");
        assertEquals(.06, Handling.slideDamping(0, true), 1e-12); assertEquals(Handling.lateralDamping(1), Handling.slideDamping(1, false), 0);
        assertTrue(new Vec3(0, 0, 1).distanceTo(ShipPose.rotate(new Vec3(1, 0, 0), 90)) < 1e-9, "starboard of an east heading is south");
    }
    @Test void aSlideLapsesWhenItsPacketsStop() {
        assertFalse(ShipManager.slideExpired(true, 100, 95)); assertFalse(ShipManager.slideExpired(true, 100, 90));
        assertTrue(ShipManager.slideExpired(true, 100, 89)); assertTrue(ShipManager.slideExpired(false, 100, 100));
    }
}
