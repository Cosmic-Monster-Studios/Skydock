package dev.skydock.ship;

import dev.skydock.data.DockTier;
import dev.skydock.part.RampGeometry;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RampCollisionTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @Test void treadsCollideWhereTheyLieAndTurnWithTheShip() {
        List<AABB> treads = List.of(new AABB(0, -.5, -2, 1, 0, -1));
        AABB bounds = new AABB(-3, -.5, -2, 3, 4, 3);
        ShipPose.Transform north = new ShipPose(10, 64, 10, 0).transform();
        List<VoxelShape> hit = ShipCollision.rampShapes(treads, bounds, north, new AABB(10.2, 63.9, 8.2, 10.8, 64.1, 8.8));
        assertEquals(1, hit.size());
        assertEquals(new AABB(10, 63.5, 8, 11, 64, 9), hit.getFirst().bounds());
        assertTrue(ShipCollision.rampShapes(treads, bounds, north, new AABB(14, 63, 14, 15, 64, 15)).isEmpty());
        AABB east = ShipCollision.rampShapes(treads, bounds, new ShipPose(10, 64, 10, 90).transform(),
                new AABB(11.2, 63.9, 10.2, 11.8, 64.1, 10.8)).getFirst().bounds();
        assertEquals(11.5, east.getCenter().x, 1e-9); assertEquals(10.5, east.getCenter().z, 1e-9);
    }
    @Test void aHullWithoutRampsCollidesAsToday() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT;
        for (int x = 0; x < 4; x++) ship.blocks.put(new BlockPos(x, 0, 0), Blocks.SPRUCE_PLANKS.defaultBlockState());
        ship.initializePivot();
        assertTrue(ship.rampBoxes().isEmpty());
        assertSame(ship.hullBounds(), ship.collisionBounds());
    }
    @Test void theFootOfAFullRampIsAboard() {
        AABB hull = new AABB(-4, 0, -6, 4, 5, 6);
        List<AABB> treads = RampGeometry.boxes(List.of(new RampGeometry.Ramp(new BlockPos(0, 1, 0), Direction.NORTH, RampGeometry.MAX)), new Vec3(4, 0, 6));
        AABB foot = treads.getLast();
        double x = foot.getCenter().x, y = foot.maxY + .1, z = foot.getCenter().z;
        assertTrue(ShipManager.aboardBox(RampGeometry.bounds(hull, treads)).contains(x, y, z), "a creature at the foot of the gangway stops a summon");
        assertFalse(ShipManager.aboardBox(hull).contains(x, y, z), "the hull box alone misses it");
        assertEquals(ShipManager.aboardBox(hull), ShipManager.aboardBox(RampGeometry.bounds(hull, List.of())), "with no ramp the search is today's");
    }
}
