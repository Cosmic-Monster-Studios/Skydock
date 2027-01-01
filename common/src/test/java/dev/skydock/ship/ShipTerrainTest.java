package dev.skydock.ship;

import dev.skydock.data.DockTier;
import dev.skydock.data.FleetHulls;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ShipTerrainTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static Ship shipped(String id) {
        Ship ship = new Ship();
        ship.tier = FleetHulls.tier(id);
        ship.blocks.putAll(FleetHulls.blocks(id));
        ship.initializePivot();
        return ship;
    }
    private static Ship of(Block block, BlockPos... cells) {
        Ship ship = new Ship();
        ship.tier = DockTier.SCOUT;
        for (BlockPos cell : cells) ship.blocks.put(cell, block.defaultBlockState());
        ship.initializePivot();
        return ship;
    }

    @Test void aShipsReachIncludesOverhangingShapesAndFollowsHullChanges() {
        Ship ship = of(Blocks.STONE, BlockPos.ZERO);
        assertEquals(1, ship.reach().maxY);
        ship.blocks.put(new BlockPos(2, 1, 0), Blocks.OAK_FENCE.defaultBlockState());
        ship.revision++;
        assertEquals(2.5, ship.reach().maxY);
        for (int yaw = 0; yaw < 360; yaw += 15) {
            var transform = new ShipPose(-21.25, 70, 37, yaw).transform();
            AABB reach = transform.toWorld(ship.reach());
            for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
                AABB box = transform.toWorld(surface.box()).deflate(1e-5);
                assertTrue(reach.contains(box.minX, box.minY, box.minZ) && reach.contains(box.maxX, box.maxY, box.maxZ));
            }
        }
        ship.blocks.clear();
        ship.revision++;
        assertNull(ship.surfaceBounds());
        assertNotNull(ship.reach(), "a hull with nothing to touch still has bounds");
    }

    @Test void sparseHullGoesStraightToIndividualSurfaceTests() {
        Ship ship = of(Blocks.STONE, BlockPos.ZERO, new BlockPos(9, 5, 9));
        assertSame(TerrainScan.UNREAD, ShipPhysics.ground(null, ship, new ShipPose(0, 50, 0, 45)));
        assertTrue(ShipPhysics.collides(BlockLevel.ofAir().fill(-20, 40, -20, 20, 49, 20, Blocks.STONE.defaultBlockState()), ship, new ShipPose(0, 49.5, 0, 45), TerrainScan.UNREAD, List.of(), true));
    }
    /** Turned to any heading and at full speed, a tick's look at the blocks round her is worth its while on every ship we ship. */
    @Test void theBlocksRoundEveryShippedHullAreReadOnce() {
        BlockLevel air = BlockLevel.ofAir();
        for (String id : FleetHulls.ids()) {
            Ship ship = shipped(id);
            for (int yaw = 0; yaw < 90; yaw += 5) {
                AABB swept = new ShipPose(0, 100, 0, yaw).transform().toWorld(ship.reach()).inflate(1);
                assertTrue(ShipPhysics.ground(air, ship, swept).isEmpty(), id + " at " + yaw);
            }
        }
    }

    /** A giant has some seventeen thousand surfaces: the server cannot ask the world about each because one block stands somewhere near her. */
    @Test void onlyTheSurfacesBesideABlockAreTestedAgainstIt() {
        Ship ship = shipped("nomad_ark");
        ShipPose pose = new ShipPose(8, 100, 8, 45);
        AABB round = pose.toWorld(ship.hullBounds());   // turned halfway, she leaves its corners empty
        BlockPos corner = BlockPos.containing(round.minX + 3, 0, round.minZ + 3);
        BlockLevel post = BlockLevel.ofAir().fill(corner.getX(), 90, corner.getZ(), corner.getX(), 140, corner.getZ(), Blocks.STONE.defaultBlockState());
        assertFalse(ShipPhysics.collides(post, ship, pose, ShipPhysics.ground(post, ship, pose), List.of(), true));
        assertTrue(post.asked < 200, post.asked + " boxes of " + ship.surfaceCollisionBoxes().size());
    }

    /** What the scan rules out, the game rules out too: ground, a fence that stands out of its cell, slabs and flowers, at every heading and on both sides of zero. */
    @Test void theScanPassesOverNothingTheGameFinds() {
        Random random = new Random(4725);
        BlockLevel level = BlockLevel.ofAir().fill(-40, 60, -40, 40, 63, 40, Blocks.STONE.defaultBlockState());
        List<Block> kinds = List.of(Blocks.STONE, Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.STONE_SLAB, Blocks.POPPY, Blocks.WATER, Blocks.SHULKER_BOX, Blocks.CHAIN);
        for (int i = 0; i < 4000; i++) {
            int x = random.nextInt(-40, 41), y = random.nextInt(64, 110), z = random.nextInt(-40, 41);
            level.fill(x, y, z, x, y, z, kinds.get(random.nextInt(kinds.size())).defaultBlockState());
        }
        int met = 0, passed = 0;
        for (int i = 0; i < 400; i++) {
            var transform = new ShipPose(random.nextDouble(-20, 20), i % 3 == 0 ? random.nextInt(64, 100) : random.nextDouble(64, 100), random.nextDouble(-20, 20), i % 2 == 0 ? i / 2 % 4 * 90 : random.nextDouble(360)).transform();
            TerrainScan scan = TerrainScan.of(level, transform.toWorld(new AABB(-5.5, 0, -9.5, 5.5, 9.5, 9.5)), false, true);
            for (int j = 0; j < 100; j++) {
                AABB cell = new AABB(0, 0, 0, 1, random.nextBoolean() ? 1 : 1.5, 1).move(random.nextInt(11) - 5.5, random.nextInt(9), random.nextInt(19) - 9.5);
                AABB box = transform.toWorld(cell).deflate(1e-5);
                boolean touches = level.getBlockCollisions(null, box).iterator().hasNext();
                if (touches) { met++; assertTrue(scan.meets(box), "a block touches " + box); }
                else if (!scan.meets(box)) passed++;
            }
        }
        assertTrue(met > 1000 && passed > 10000, met + " boxes touched and " + passed + " passed over");
    }
    @Test void aBoxOutsideWhatWasReadMayMeetAnything() {
        BlockLevel level = BlockLevel.ofAir().fill(3, 70, 3, 3, 70, 3, Blocks.STONE.defaultBlockState());
        TerrainScan scan = TerrainScan.of(level, new AABB(0, 64, 0, 8, 72, 8), false, true);
        assertFalse(scan.meets(new AABB(6.1, 65.1, 6.1, 6.9, 65.9, 6.9)));
        assertTrue(scan.meets(new AABB(12.1, 65.1, 6.1, 12.9, 65.9, 6.9)));
    }
    @Test void aMovingPistonReachesRoundACornerAndAFenceOnlyOneCell() {
        for (Block block : List.of(Blocks.MOVING_PISTON, Blocks.OAK_FENCE, Blocks.STONE)) {
            TerrainScan scan = TerrainScan.of(BlockLevel.ofAir().fill(-17, 79, -17, -17, 79, -17, block.defaultBlockState()), new AABB(-20, 70, -20, -10, 90, -10), false, true);
            assertEquals(block != Blocks.STONE, scan.meets(new AABB(-15.9, 80.1, -16.9, -15.1, 80.9, -16.1)), block + " beside and below");
            assertFalse(scan.meets(new AABB(-16.9, 81.1, -16.9, -16.1, 81.9, -16.1)), block + " two below");
        }
    }

    @Test void waterStopsAnNpcShipAndIsNothingToAnother() {
        BlockLevel sea = BlockLevel.ofAir().fill(-40, 50, -40, 40, 101, 40, Blocks.WATER.defaultBlockState());
        for (ShipKind kind : ShipKind.values()) {
            Ship ship = shipped("scout_cutter");
            ship.kind = kind;
            ShipPose pose = new ShipPose(0, 100, 0, 30);
            assertEquals(ShipPhysics.fluidIsTerrain(ship), ShipPhysics.collides(sea, ship, pose, ShipPhysics.ground(sea, ship, pose), List.of(), true), kind.name());
            if (!ShipPhysics.fluidIsTerrain(ship)) assertEquals(0, sea.asked);
        }
    }

    @Test void aChunkThatIsNotLoadedIsFullOfBlocksOrOfAirAsAsked() {
        BlockLevel level = BlockLevel.ofAir().unload(1, 0);
        AABB area = new AABB(0, 64, 0, 30, 72, 15), there = new AABB(20.1, 65.1, 5.1, 20.9, 65.9, 5.9), beside = there.move(-5, 0, 0), here = there.move(-15, 0, 0);
        TerrainScan full = TerrainScan.of(level, area, false, true);
        assertTrue(full.meets(there) && full.meets(beside) && !full.meets(here));
        assertTrue(TerrainScan.of(level, area, false, false).isEmpty());
    }

    /** She comes down onto a field of fences, whose tops stand half a block out of their cells: into the chunk section above, which holds only air, or not. */
    @Test void aFenceUnderneathStopsHerWhereItEnds() {
        for (int field : new int[] {111, 108}) {
            Ship ship = posted(field + 6, -1);
            BlockLevel level = BlockLevel.ofAir().fill(-20, field - 3, -20, 20, field - 1, 20, Blocks.STONE.defaultBlockState()).fill(-20, field, -20, 20, field, 20, Blocks.OAK_FENCE.defaultBlockState());
            for (int tick = 0; tick < 200 && !ship.blocked; tick++) ShipPhysics.step(null, level, ship);
            assertTrue(ship.blocked, "over fences at " + field);
            assertEquals(field + 1.5, ship.pose.y(), .25, "the keel over fences at " + field);
            assertTrue(ship.pose.y() >= field + 1.5 - 1e-5, "the keel stands in the fences at " + field);
        }
    }
    /** A flat deck with posts on it, light enough to climb. */
    private static Ship posted(double y, float climb) {
        Ship ship = new Ship();
        ship.tier = DockTier.SCOUT;
        for (int x = 0; x < 5; x++) for (int z = 0; z < 9; z++) ship.blocks.put(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
        for (int z = 0; z < 9; z += 2) ship.blocks.put(new BlockPos(2, 1, z), Blocks.OAK_FENCE.defaultBlockState());
        ship.initializePivot();
        ship.mass = 10000; ship.lift = 12000; ship.climb = climb; ship.moored = false;
        ship.pose = ship.previousPose = new ShipPose(0, y, 0, 0);
        return ship;
    }
    /** Older versions let a hull come to rest almost half a block inside fences or, with her own, inside a roof: she flies away from there instead of being held for good. */
    @Test void aShipLeftHalfABlockInsideAFenceOrARoofSlipsOffIt() {
        BlockLevel fences = BlockLevel.ofAir().fill(-20, 111, -20, 20, 111, 20, Blocks.OAK_FENCE.defaultBlockState());
        BlockLevel roof = BlockLevel.ofAir().fill(-20, 112, -20, 20, 118, 20, Blocks.STONE.defaultBlockState());
        for (boolean above : new boolean[] {true, false}) for (float climb : new float[] {0, above ? -1 : 1}) {
            Ship ship = posted(above ? 112 - 2.5 + .43 : 112.5 - .43, climb);
            for (int tick = 0; tick < 20; tick++) { ship.velocity = new Vec3(.1, ship.velocity.y, 0); ShipPhysics.step(null, above ? roof : fences, ship); }
            assertTrue(ship.pose.x() > 1.5, "held " + (above ? "in the roof" : "in the fences") + ", climb " + climb + ": went " + ship.pose.x());
            if (above) assertTrue(ship.pose.y() + 2.5 <= 112 + 1e-5, "her posts are still in the roof"); else assertTrue(ship.pose.y() >= 112.5 - 1e-5, "her keel is still in the fences");
            if (climb == 0) assertEquals(above ? 109.5 : 112.5, ship.pose.y(), .1, "she slipped further than she had to");
        }
    }
    @Test void aShipShutInAboveAndBelowStaysWhereSheIs() {
        BlockLevel shut = BlockLevel.ofAir().fill(-20, 105, -20, 20, 118, 20, Blocks.STONE.defaultBlockState());
        Ship ship = posted(110, 1);
        for (int tick = 0; tick < 20; tick++) ShipPhysics.step(null, shut, ship);
        assertTrue(ship.blocked);
        assertEquals(110, ship.pose.y());
    }
    /** She climbs until the posts on her deck touch a roof, on the edge of a chunk section and off it. */
    @Test void aFenceOnTopStopsUnderARoof() {
        for (int roof : new int[] {112, 115}) {
            Ship ship = posted(roof - 6, 1);
            BlockLevel island = BlockLevel.ofAir().fill(-20, roof, -20, 20, roof + 6, 20, Blocks.STONE.defaultBlockState());
            for (int tick = 0; tick < 200 && !ship.blocked; tick++) ShipPhysics.step(null, island, ship);
            assertTrue(ship.blocked, "under " + roof);
            assertEquals(roof, ship.pose.y() + 2.5, .25, "the top of the posts under " + roof);
            assertTrue(ship.pose.y() + 2.5 <= roof + 1e-5, "the posts stand in the roof at " + roof);
        }
    }
}
