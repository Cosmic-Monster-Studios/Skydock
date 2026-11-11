package dev.skydock.pirate;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** How long a wreck stays, when it warns, and when and where its stolen pods leave it. */
class WrecksTest {
    @Test void aWreckBreaksUpAfterTenMinutesOrAMinuteAlone() { assertFalse(Wrecks.breaksUp(11_999, 1_180)); assertTrue(Wrecks.breaksUp(12_000, 0)); assertTrue(Wrecks.breaksUp(10, 1_200)); }
    @Test void theWarningComesAMinuteBeforeOnce() { assertFalse(Wrecks.warns(10_799, false)); assertTrue(Wrecks.warns(10_800, false)); assertFalse(Wrecks.warns(10_800, true)); }
    @Test void stolenPodsLeaveWhenTheWreckComesToRestOrBreaksUp() {
        assertFalse(Wrecks.releases(false, false, false)); assertTrue(Wrecks.releases(false, true, false));
        assertTrue(Wrecks.releases(false, false, true)); assertFalse(Wrecks.releases(true, true, true), "only once");
    }
    @Test void releasedPodsLeaveBesideTheWreckTowardTheNearestPlayer() {
        AABB hull = new AABB(0, 60, 0, 10, 70, 20);
        assertEquals(new Vec3(12, 72, 10), Wrecks.releasePoint(hull, null), "nobody near: off the +x side, 2 above the top");
        assertEquals(new Vec3(5, 72, -2), Wrecks.releasePoint(hull, new Vec3(5, 0, -100)), "toward a player to the north");
        Vec3 p = Wrecks.releasePoint(hull, new Vec3(5, 65, 10));
        assertEquals(new Vec3(12, 72, 10), p, "a player standing at the centre gives no direction");
        Vec3 q = Wrecks.releasePoint(hull, new Vec3(-50, 65, 30));
        assertEquals(-2, q.x, 1e-9, "it leaves through the side facing the player, outside the hull"); assertTrue(q.z > 10 && q.z <= 22);
    }
    @Test void aWrecksEnginesReportNoFuelSoTheyGoDark() {
        assertEquals(0, dev.skydock.ship.DriveTelemetry.reported(600, true), "a wreck with 12,000 full-load ticks aboard reports none");
        assertFalse(dev.skydock.ship.DriveTelemetry.fuelled(dev.skydock.ship.DriveTelemetry.reported(600, true)), "so its engines neither glow nor smoke");
        assertEquals(600, dev.skydock.ship.DriveTelemetry.reported(600, false), "a live ship reports its fuel");
        assertEquals(dev.skydock.ship.DriveTelemetry.NO_ENGINES, dev.skydock.ship.DriveTelemetry.reported(dev.skydock.ship.DriveTelemetry.NO_ENGINES, false));
    }
}
