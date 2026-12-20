package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ShipTerrainTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void rotatedBoundsIncludeOverhangingShapesAndFollowHullChanges() {
        Ship ship = new Ship();
        ship.tier = DockTier.SCOUT;
        ship.blocks.put(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        ship.initializePivot();
        assertEquals(1, ship.surfaceBounds().maxY);
        ship.blocks.put(new BlockPos(2, 1, 0), Blocks.OAK_FENCE.defaultBlockState());
        ship.revision++;
        assertEquals(2.5, ship.surfaceBounds().maxY);
        for (int yaw = 0; yaw < 360; yaw += 15) {
            var transform = new ShipPose(-21.25, 70, 37, yaw).transform();
            assertFalse(ShipPhysics.mayTouchTerrain(ship, transform, bounds -> {
                for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
                    AABB box = transform.toWorld(surface.box()).deflate(1e-5);
                    assertTrue(bounds.contains(box.minX, box.minY, box.minZ));
                    assertTrue(bounds.contains(box.maxX, box.maxY, box.maxZ));
                }
                return false;
            }));
            assertTrue(ShipPhysics.mayTouchTerrain(ship, transform, bounds -> bounds.maxY > 72.4));
        }
        ship.blocks.clear();
        ship.revision++;
        assertFalse(ShipPhysics.mayTouchTerrain(ship, new ShipPose(0, 0, 0, 0).transform(), box -> fail("Empty hull queried terrain")));
    }

    @Test void sparseHullGoesStraightToIndividualSurfaceTests() {
        Ship ship = new Ship();
        ship.tier = DockTier.SCOUT;
        ship.blocks.put(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        ship.blocks.put(new BlockPos(9, 5, 9), Blocks.STONE.defaultBlockState());
        ship.initializePivot();
        var transform = new ShipPose(0, 50, 0, 45).transform();
        assertTrue(ShipPhysics.mayTouchTerrain(ship, transform, box -> fail("Scanned entire sparse hull")));
    }

    @Test void sectionEdgesKeepLargeShapesAndShallowContacts() {
        var scan = new ShipPhysics.TerrainScan(new AABB(-16, -16, 15, -15, -15, 16));
        assertEquals(new ShipPhysics.TerrainScan(-17, -17, 14, -15, -15, 16), scan);
        assertFalse(scan.candidate(-16, -16, 15, Blocks.AIR.defaultBlockState()));
        assertTrue(scan.candidate(-16, -16, 15, Blocks.STONE.defaultBlockState()));
        assertFalse(scan.candidate(-16, -17, 15, Blocks.STONE.defaultBlockState()));
        assertTrue(scan.candidate(-16, -17, 15, Blocks.OAK_FENCE.defaultBlockState()));
        assertTrue(scan.candidate(-17, -17, 15, Blocks.MOVING_PISTON.defaultBlockState()));
        var contact = new ShipPhysics.TerrainScan(new AABB(-16, -16.00002, 15, -15, -15, 16.00002));
        assertTrue(contact.candidate(-16, -17, 15, Blocks.STONE.defaultBlockState()));
        assertTrue(contact.candidate(-16, -16, 16, Blocks.STONE.defaultBlockState()));
    }

    @Test void scanCoversVanillaCellQueriesAtRotatedAndDistantPoses() {
        Random random = new Random(4725);
        AABB hull = new AABB(-5.5, 0, -9.5, 5.5, 9, 9.5);
        for (int i = 0; i < 5000; i++) {
            var transform = new ShipPose(random.nextInt(-29_000_000, 29_000_000) + .5,
                    random.nextInt(-64, 310), random.nextInt(-29_000_000, 29_000_000) + .5,
                    i % 2 == 0 ? (i / 2) % 4 * 90 : random.nextDouble(360)).transform();
            var scan = new ShipPhysics.TerrainScan(transform.toWorld(hull));
            AABB cell = new AABB(0, 0, 0, 1, 1, 1).move(random.nextInt(11) - 5.5, random.nextInt(9), random.nextInt(19) - 9.5);
            AABB query = transform.toWorld(cell).deflate(1e-5);
            // Vanilla BlockCollisions pads both ends by 1e-7 and visits one extra cell per face.
            assertTrue(scan.x0() <= Mth.floor(query.minX - 1e-7) - 1 && scan.x1() >= Mth.floor(query.maxX + 1e-7) + 1);
            assertTrue(scan.y0() <= Mth.floor(query.minY - 1e-7) - 1 && scan.y1() >= Mth.floor(query.maxY + 1e-7) + 1);
            assertTrue(scan.z0() <= Mth.floor(query.minZ - 1e-7) - 1 && scan.z1() >= Mth.floor(query.maxZ + 1e-7) + 1);
        }
    }
}
