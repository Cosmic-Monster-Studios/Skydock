package dev.skydock.part;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;
import static org.junit.jupiter.api.Assertions.*;

class RampGeometryTest {
    @Test void treadsStepDownHalfABlockPerBlockOut() {
        assertEquals(List.of(new AABB(0, 0, -1, 1, .5, 0), new AABB(0, -.5, -2, 1, 0, -1), new AABB(0, -1, -3, 1, -.5, -2)),
                RampGeometry.treads(Direction.NORTH, 3));
        assertEquals(new AABB(1, 0, 0, 2, .5, 1), RampGeometry.treads(Direction.EAST, 1).getFirst());
        assertEquals(List.of(), RampGeometry.treads(Direction.SOUTH, 0));
    }
    @Test void aFullRampReachesTwelveOutAndSixDown() {
        assertEquals(12, RampGeometry.MAX);
        AABB last = RampGeometry.treads(Direction.WEST, RampGeometry.MAX).getLast();
        assertEquals(new AABB(-12, -5.5, 0, -11, -5, 1), last);
        assertEquals(6, 1 - last.maxY, "its top is six blocks under the ramp block's top");
    }
    @Test void supportIsLookedForUnderAndJustPastTheEnd() {
        assertEquals(new AABB(0, -1.5, -3, 1, -1, -2), RampGeometry.below(Direction.NORTH, 3));
        assertEquals(new AABB(0, -1.5, -4, 1, 0, -3), RampGeometry.beyond(Direction.NORTH, 3));
    }
    /** A north ramp over ground whose top is {@code ground(i)} under tread i, with one obstructed tread and a quay wall from {@code wallAt} out. */
    private static int extension(IntToDoubleFunction ground, int obstructed, int wallAt) {
        IntPredicate clear = i -> i != obstructed && i < wallAt && RampGeometry.tread(Direction.NORTH, i).minY >= ground.applyAsDouble(i);
        IntPredicate supported = i -> RampGeometry.tread(Direction.NORTH, i).minY - ground.applyAsDouble(i) <= RampGeometry.RISE || i + 1 >= wallAt;
        return RampGeometry.extension(clear, supported, RampGeometry.MAX);
    }
    @Test void theGangwayStopsOnTheGroundAndRestsThere() { assertEquals(5, extension(i -> -2, -1, 99)); }
    @Test void itStaysUpOverADrop() { assertEquals(0, extension(i -> -10, -1, 99), "twelve clear treads that end in the air"); }
    @Test void itStopsBeforeACreatureAndStaysUpWhenThatLeavesItShort() { assertEquals(0, extension(i -> -2, 3, 99)); }
    @Test void itRestsBesideAQuayWall() { assertEquals(3, extension(i -> -2, -1, 4)); }
    @Test void aBlockedFirstTreadMeansNoGangway() { assertEquals(0, extension(i -> 1, -1, 99)); }
    @Test void onGroundOffTheHalfBlockGridTheFootStaysAboveIt() {
        assertEquals(4, extension(i -> -1.85, -1, 99), "treads never enter terrain, so the foot may sit up to a block above uneven ground");
    }
    @Test void boxesArePivotRelativeAndTheBoundsHoldThem() {
        List<AABB> boxes = RampGeometry.boxes(List.of(new RampGeometry.Ramp(new BlockPos(3, 2, 0), Direction.NORTH, 2)), new Vec3(5, 0, 5));
        assertEquals(List.of(new AABB(-2, 2, -6, -1, 2.5, -5), new AABB(-2, 1.5, -7, -1, 2, -6)), boxes);
        AABB hull = new AABB(-5, 0, -5, 5, 4, 5);
        assertEquals(new AABB(-5, 0, -7, 5, 4, 5), RampGeometry.bounds(hull, boxes));
        assertSame(hull, RampGeometry.bounds(hull, List.of()), "no deployed ramp leaves the hull bounds as they are");
    }
    @Test void standingOnATreadIsOnTheRamp() {
        List<AABB> treads = RampGeometry.treads(Direction.NORTH, 4);   // tread 3's top is y = -0.5, over z -3..-2
        assertTrue(RampGeometry.standsOn(new AABB(.2, -.5, -2.8, .8, 1.3, -2.2), treads));
        assertFalse(RampGeometry.standsOn(new AABB(2.2, -2, -2.8, 2.8, -.2, -2.2), treads), "beside the ramp on the ground");
        assertTrue(RampGeometry.standsOn(new AABB(.2, .6, -2.8, .8, 2.4, -2.2), treads), "mid-jump a block above it is still on the ramp");
        assertFalse(RampGeometry.standsOn(new AABB(.2, 2.6, -2.8, .8, 4.4, -2.2), treads), "three blocks above");
    }
}
