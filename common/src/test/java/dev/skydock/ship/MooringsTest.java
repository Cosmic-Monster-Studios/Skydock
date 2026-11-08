package dev.skydock.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class MooringsTest {
    @Test void withinFiveBlocksOfTheBerth() {
        assertEquals(5, Moorings.BERTH_RANGE);
        assertTrue(Moorings.canMoor(25, false, Double.POSITIVE_INFINITY, 9));
        assertFalse(Moorings.canMoor(25.01, false, Double.POSITIVE_INFINITY, 0));
    }
    @Test void aLandedShipMoorsWhereItRests() { assertTrue(Moorings.canMoor(1e6, true, Double.POSITIVE_INFINITY, 1.9)); }
    @Test void aPostHoldsWithinFourBlocksBelowOnePointSix() {
        assertTrue(Moorings.canMoor(1e6, false, 4, 1.59));
        assertFalse(Moorings.canMoor(1e6, false, 4.01, 0));
        assertFalse(Moorings.canMoor(1e6, false, 3, 1.6), "slower than 1.6 b/s, not at it");
    }
    @Test void nothingNearbyRefuses() {
        assertFalse(Moorings.canMoor(1e6, false, Double.POSITIVE_INFINITY, 0));
        assertFalse(Moorings.canMoor(Double.NaN, false, Double.NaN, Double.NaN));
    }
    @Test void postDistanceIsToTheNearestHullCellCentre() {
        assertEquals(4, Moorings.postDistance(List.of(new Vec3(.5, 64.5, .5), new Vec3(3.5, 64.5, .5)), new Vec3(7.5, 64.5, .5)), 1e-9);
        assertEquals(Double.POSITIVE_INFINITY, Moorings.postDistance(List.of(), Vec3.ZERO));
    }
    @Test void theNearestPostIsMeasuredFromTheHullBox() {
        AABB hull = new AABB(0, 64, 0, 10, 68, 4);
        BlockPos east = new BlockPos(12, 65, 1), west = new BlockPos(-4, 65, 1), far = new BlockPos(30, 65, 1);   // 2.5, 3.5 and 20.5 out
        assertEquals(Optional.of(east), Moorings.nearest(List.of(west, far, east), hull, 4));
        assertEquals(Optional.of(east), Moorings.nearest(List.of(east), hull, 2.5), "the range is inclusive");
        assertEquals(Optional.empty(), Moorings.nearest(List.of(far), hull, 4));
        assertEquals(Optional.of(new BlockPos(-3, 65, 1)), Moorings.nearest(List.of(east, new BlockPos(-3, 65, 1)), hull, 4),
                "a tie goes to the lowest, then western, then northern post");
    }
}
