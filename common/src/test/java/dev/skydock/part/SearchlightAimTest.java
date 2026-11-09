package dev.skydock.part;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

/** The searchlight's aim: the pilot's look clamped to the lamp's cone, the idle beam, and where a beam leaves the lamp's cell. */
class SearchlightAimTest {
    private static void near(Vec3 expected, Vec3 actual) { assertEquals(0, expected.distanceTo(actual), 1e-9, expected + " vs " + actual); }
    private static Vec3 pitched(double degreesDown, Vec3 horizontal) {
        double r = Math.toRadians(degreesDown); return horizontal.scale(Math.cos(r)).add(0, -Math.sin(r), 0);
    }
    private static final Vec3 NORTH = new Vec3(0, 0, -1), EAST = new Vec3(1, 0, 0);

    @Test void constantsAreTheSpecs() {
        assertEquals(70, SearchlightAim.CONE); assertEquals(-20, SearchlightAim.IDLE_PITCH); assertEquals(12, SearchlightAim.BEAM);
        assertEquals(64, SearchlightAim.RANGE); assertEquals(8, SearchlightAim.MAX_DRAWN); assertEquals(10, SearchlightAim.HZ);
    }
    @Test void theIdleBeamPointsAlongFacingTwentyDegreesDown() {
        near(pitched(20, NORTH), SearchlightAim.idle(Direction.NORTH));
        near(pitched(20, EAST), SearchlightAim.idle(Direction.EAST));
    }
    @Test void aLookInsideTheConeIsFollowedExactly() { near(pitched(30, NORTH), SearchlightAim.aim(Direction.NORTH, pitched(30, NORTH))); }
    @Test void aLookOutsideTheConeStopsAtItsEdge() {
        near(pitched(35, NORTH), SearchlightAim.aim(Direction.NORTH, new Vec3(0, -1, 0)));
        double r = Math.toRadians(35);
        near(new Vec3(Math.cos(r), 0, Math.sin(r)), SearchlightAim.aim(Direction.EAST, new Vec3(0, 0, 3)));   // looking south from an east light
    }
    @Test void aLookStraightBehindFallsBackToTheIdleBeam() { near(SearchlightAim.idle(Direction.NORTH), SearchlightAim.aim(Direction.NORTH, new Vec3(0, 0, 1))); }
    @Test void aLookNearlyBehindIsNearlyTheIdleBeam() {
        for (Vec3 v : List.of(new Vec3(1e-6, 0, 1), new Vec3(-1e-6, 0, 1), new Vec3(0, 1e-6, 1), new Vec3(0, -1e-6, 1)))
            assertEquals(0, SearchlightAim.idle(Direction.NORTH).distanceTo(SearchlightAim.aim(Direction.NORTH, v)), 1e-4, "just off straight behind: " + v);
    }
    /** Rodrigues' rotation of v about a unit axis. */
    private static Vec3 rotated(Vec3 v, Vec3 axis, double radians) {
        return v.scale(Math.cos(radians)).add(axis.cross(v).scale(Math.sin(radians))).add(axis.scale(axis.dot(v) * (1 - Math.cos(radians))));
    }
    @Test void nearbyLooksGiveNearbyAims() {
        Random random = new Random(13);
        for (int i = 0; i < 1000; i++) {
            Direction facing = Direction.from2DDataValue(random.nextInt(4));
            Vec3 look = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            Vec3 axis = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            Vec3 a = SearchlightAim.aim(facing, look), b = SearchlightAim.aim(facing, rotated(look, axis, Math.toRadians(.5)));
            double apart = Math.toDegrees(Math.acos(Math.min(1, a.dot(b))));
            assertTrue(apart <= 2, look + " turned 0.5° about " + axis + " moved the aim " + apart + "°");
        }
    }
    @Test void aZeroOrBrokenLookIsTheIdleBeam() {
        near(SearchlightAim.idle(Direction.WEST), SearchlightAim.aim(Direction.WEST, Vec3.ZERO));
        near(SearchlightAim.idle(Direction.WEST), SearchlightAim.aim(Direction.WEST, new Vec3(Double.NaN, 0, 1)));
    }
    @Test void everyAimIsAUnitVectorInsideTheCone() {
        Random random = new Random(7);
        for (int i = 0; i < 1000; i++) {
            Direction facing = Direction.from2DDataValue(random.nextInt(4));
            Vec3 a = SearchlightAim.aim(facing, new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()));
            assertEquals(1, a.length(), 1e-9);
            assertTrue(Math.toDegrees(Math.acos(Math.min(1, a.dot(Vec3.atLowerCornerOf(facing.getNormal()))))) <= SearchlightAim.CONE / 2.0 + 1e-6);
        }
    }
    @Test void theRayStartLeavesTheLampCell() {
        assertEquals(.501, SearchlightAim.exit(NORTH), 1e-9);
        Random random = new Random(11);
        for (int i = 0; i < 1000; i++) {
            Vec3 d = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize(), p = d.scale(SearchlightAim.exit(d));
            assertTrue(Math.max(Math.abs(p.x), Math.max(Math.abs(p.y), Math.abs(p.z))) > .5);
            assertTrue(SearchlightAim.exit(d) <= Math.sqrt(3) / 2 + .002);
        }
    }
}
