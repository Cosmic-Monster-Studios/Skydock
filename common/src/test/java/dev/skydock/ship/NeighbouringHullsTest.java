package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** The first look at two ships close together: whether they come near enough to compare block by block. */
class NeighbouringHullsTest {
    private static final double[] HEADINGS = {0, 20, 45, 70, 90, 200, 315};
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A ship of whole blocks and slabs, some of its cells left out. */
    private static Ship ship(Random random, int width, int height, int length) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.yard = BlockPos.ZERO;
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) for (int z = 0; z < length; z++)
            if (random.nextInt(3) > 0) ship.blocks.put(new BlockPos(x, y, z), (random.nextInt(4) == 0 ? Blocks.STONE_SLAB : Blocks.STONE).defaultBlockState());
        ship.blocks.put(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        ship.initializePivot();
        return ship;
    }
    private static Ship at(Ship ship, double x, double y, double z, double yaw) { ship.pose = ship.previousPose = new ShipPose(x, y, z, yaw); return ship; }
    private static boolean collides(Ship ship, Ship other) { return ShipPhysics.collides(null, ship, ship.pose, TerrainScan.NONE, List.of(other), true); }

    /** What the block by block comparison finds without the first look. */
    private static boolean touching(Ship ship, Ship other) {
        AABB overlap = ship.hullWorldBounds().intersect(other.hullWorldBounds());
        if (!ship.hullWorldBounds().intersects(other.hullWorldBounds())) return false;
        return ShipCollision.hullShapes(other, other.pose, overlap).stream()
                .anyMatch(box -> !ShipCollision.hullShapes(ship, ship.pose, box.bounds().deflate(1e-5)).isEmpty());
    }

    @Test void longShipsSideBySideAtAnAngleAreNotNear() {
        Ship a = ship(new Random(1), 5, 4, 28), b = ship(new Random(2), 5, 4, 28);
        for (double yaw : HEADINGS) {
            Vec3 beside = ShipPose.rotate(new Vec3(7, 0, 0), yaw);      // two blocks between their sides
            at(a, 10, 70, -20, yaw); at(b, 10 + beside.x, 70, -20 + beside.z, yaw);
            assertFalse(ShipPhysics.near(a.hullBounds(), a.pose, b.hullBounds(), b.pose), "at " + yaw);
            assertFalse(ShipPhysics.near(b.hullBounds(), b.pose, a.hullBounds(), a.pose), "at " + yaw);
        }
        assertTrue(at(a, 0, 70, 0, 45).hullWorldBounds().intersects(at(b, 5, 70, 5, 45).hullWorldBounds()), "their boxes along the world's axes do overlap at 45 degrees");
    }

    @Test void shipsThatTouchOrOverlapAreNear() {
        Ship a = ship(new Random(3), 5, 4, 20), b = ship(new Random(4), 5, 4, 20);
        for (double yaw : HEADINGS) {
            Vec3 beside = ShipPose.rotate(new Vec3(5, 0, 0), yaw);
            at(a, 0, 70, 0, yaw); at(b, beside.x, 70, beside.z, yaw);
            assertTrue(ShipPhysics.near(a.hullBounds(), a.pose, b.hullBounds(), b.pose), "side against side at " + yaw);
            assertTrue(ShipPhysics.near(a.hullBounds(), a.pose, b.hullBounds(), new ShipPose(1, 70, 2, yaw + 33)), "one across the other at " + yaw);
        }
    }

    @Test void theFirstLookNeverHidesAContact() {
        Random random = new Random(20261223);
        int touched = 0, apart = 0;
        for (int i = 0; i < 4000; i++) {
            Ship a = ship(random, 2 + random.nextInt(4), 1 + random.nextInt(3), 2 + random.nextInt(7)), b = ship(random, 2 + random.nextInt(4), 1 + random.nextInt(3), 2 + random.nextInt(7));
            at(a, random.nextDouble(4), 70, random.nextDouble(4), random.nextInt(2) == 0 ? 45 * random.nextInt(8) : random.nextDouble(360));
            at(b, random.nextDouble(-6, 10), 70 + random.nextDouble(-2, 2), random.nextDouble(-6, 10), random.nextInt(2) == 0 ? 45 * random.nextInt(8) : random.nextDouble(360));
            boolean expected = touching(a, b);
            assertEquals(expected, collides(a, b), "pair " + i);
            if (expected) touched++; else if (a.hullWorldBounds().intersects(b.hullWorldBounds())) apart++;
        }
        assertTrue(touched > 500 && apart > 100, touched + " touched, " + apart + " only overlapped along the world's axes");
    }
}
