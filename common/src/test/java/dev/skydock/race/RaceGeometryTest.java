package dev.skydock.race;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaceGeometryTest {
    static final Vec3 C = new Vec3(.5, 10.5, .5), N = RaceGeometry.normal(Direction.NORTH);
    static Vec3 z(double x, double z) { return new Vec3(x, 10.5, z); }

    @Test void ringCentreSitsRadiusPlusOneAboveTheBlock() {
        assertEquals(new Vec3(.5, 7.5, .5), RaceGeometry.centre(BlockPos.ZERO, 6));
        assertEquals(new Vec3(0, 0, -1), RaceGeometry.normal(Direction.NORTH));
        assertEquals(new Vec3(1, 0, 0), RaceGeometry.normal(Direction.EAST));
    }
    @Test void aForwardPassIsInterpolatedInsideTheTick() {
        assertEquals(.5, RaceGeometry.crossing(z(.5, 1.5), z(.5, -.5), C, N, 6).getAsDouble(), 1e-9);
        assertEquals(.25, RaceGeometry.crossing(z(.5, .75), z(.5, -.25), C, N, 6).getAsDouble(), 1e-9);
    }
    @Test void aBackwardPassNeverCounts() { assertTrue(RaceGeometry.crossing(z(.5, -.5), z(.5, 1.5), C, N, 6).isEmpty()); }
    @Test void onlyPassesWithinTheRadiusCount() {
        assertTrue(RaceGeometry.crossing(z(6.5, 1), z(6.5, -1), C, N, 6).isPresent(), "exactly on the hoop counts");
        assertTrue(RaceGeometry.crossing(z(6.6, 1), z(6.6, -1), C, N, 6).isEmpty());
    }
    @Test void touchingThePlaneAndBackingOffCountsOnce() {
        Vec3 behind = z(.5, 1.5), on = z(.5, .5), ahead = z(.5, -.5);
        assertEquals(1, RaceGeometry.crossing(behind, on, C, N, 6).getAsDouble(), 1e-9);
        assertTrue(RaceGeometry.crossing(on, behind, C, N, 6).isEmpty());
        assertTrue(RaceGeometry.crossing(on, ahead, C, N, 6).isEmpty(), "leaving the plane forwards is not a second pass");
    }
    @Test void slidingAlongThePlaneNeverCounts() { assertTrue(RaceGeometry.crossing(z(-2, .5), z(2, .5), C, N, 6).isEmpty()); }
    @Test void theRenderBoxHoldsTheWholeRing() {
        AABB box = RaceGeometry.ringBox(BlockPos.ZERO, 16, Direction.NORTH);
        assertTrue(box.contains(new Vec3(.5, 33.5, .5)) && box.contains(new Vec3(16.5, 17.5, .5)) && box.contains(new Vec3(-15.5, 17.5, .5)));
        assertTrue(RaceGeometry.ringBox(BlockPos.ZERO, 16, Direction.EAST).contains(new Vec3(.5, 17.5, 16.5)));
    }
    @Test void largerRingsHaveMoreSegments() { assertEquals(13, RaceGeometry.segments(3)); assertEquals(64, RaceGeometry.segments(16)); }
}
