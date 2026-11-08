package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class GlideTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A block getter holding {@code cells} at their world positions and air everywhere else. */
    private static BlockGetter terrain(Map<BlockPos, BlockState> cells) {
        Ship ground = new Ship(); ground.tier = DockTier.SCOUT;
        ground.blocks.putAll(cells);
        return new ShipBlockView(ground);
    }

    @Test void theBerthAdmitsOnlyItsEntryRegion() {
        ShipPose berth = new ShipPose(0, 64, 0, 0);
        assertTrue(Glide.berth(new ShipPose(0, 64, 8, 0), Vec3.ZERO, berth, false).admitted());
        assertTrue(Glide.berth(new ShipPose(0, 68, 8, 0), Vec3.ZERO, berth, false).admitted(), "8.9 blocks in 3D");
        assertEquals("message.skydock.glide_berth_far", Glide.berth(new ShipPose(0, 64, 12.5, 0), Vec3.ZERO, berth, false).refusal());
        assertEquals("13", Glide.berth(new ShipPose(0, 64, 12.5, 0), Vec3.ZERO, berth, false).detail());
        assertEquals("message.skydock.glide_berth_yaw", Glide.berth(new ShipPose(0, 64, 8, 46), Vec3.ZERO, berth, false).refusal());
        Glide.Choice fast = Glide.berth(new ShipPose(0, 64, 8, 0), new Vec3(0, 0, -.2), berth, false);
        assertEquals("message.skydock.glide_too_fast", fast.refusal()); assertNull(fast.detail(), "a refusal with no number has no detail");
        assertTrue(Glide.berth(new ShipPose(0, 64, 8, 0), new Vec3(0, 0, -.19), berth, false).admitted());
        assertEquals("message.skydock.glide_berth_offset", Glide.berth(new ShipPose(2.1, 64, 8, 0), Vec3.ZERO, berth, false).refusal());
        assertTrue(Glide.berth(new ShipPose(6, 64, 8, 0), Vec3.ZERO, berth, true).admitted(), "side nozzles slide in from any offset");
    }
    @Test void aPostNeedsItsLineItsHeightAndRoomToStop() {
        ShipPose target = new ShipPose(0, 64, -10, 0);
        assertTrue(Glide.post(new ShipPose(0, 64, 0, 0), Vec3.ZERO, target, 0, false).admitted());
        assertEquals("message.skydock.glide_post_line", Glide.post(new ShipPose(2, 64, 0, 0), Vec3.ZERO, target, 0, false).refusal(), "11.3 degrees off the bow");
        assertTrue(Glide.post(new ShipPose(2, 64, 0, 0), Vec3.ZERO, target, 0, true).admitted());
        assertTrue(Glide.post(new ShipPose(0, 64, 0, 0), new Vec3(0, 0, -.195), target, 0, false).admitted(), "10 blocks covers a 6.5-block coast");
        assertEquals("message.skydock.glide_post_stop", Glide.post(new ShipPose(0, 64, -5, 0), new Vec3(0, 0, -.195), target, 0, false).refusal());
        assertTrue(Glide.post(new ShipPose(0, 64, 0, 0), Vec3.ZERO, target, -3, false).admitted(), "3 blocks under the post still moors");
        Glide.Choice high = Glide.post(new ShipPose(0, 64, 0, 0), Vec3.ZERO, target, 3.1, false);
        assertEquals("message.skydock.glide_post_height", high.refusal()); assertEquals("3.1", high.detail());
    }
    @Test void landingNeedsSkidsDryGroundAndLowSpeed() {
        ShipPose at = new ShipPose(0, 70, 0, 20);
        assertEquals("message.skydock.glide_landing_ground", Glide.landing(at, Vec3.ZERO, false, false, OptionalDouble.of(7)).refusal(), "no skids");
        assertEquals("message.skydock.glide_landing_ground", Glide.landing(at, Vec3.ZERO, true, true, OptionalDouble.of(7)).refusal(), "already landed");
        assertEquals("message.skydock.glide_landing_ground", Glide.landing(at, Vec3.ZERO, true, false, OptionalDouble.empty()).refusal(), "no dry ground in range");
        assertEquals("message.skydock.glide_too_fast", Glide.landing(at, new Vec3(.2, 0, 0), true, false, OptionalDouble.of(7)).refusal());
        Glide.Choice land = Glide.landing(at, new Vec3(0, 0, -.19), true, false, OptionalDouble.of(7));
        assertEquals(Glide.Kind.LANDING, land.target().kind()); assertEquals(new ShipPose(0, 63, 0, 20), land.target().pose());
    }
    @Test void theFirstTargetThatAppliesWins() {
        ShipPose at = new ShipPose(0, 64, 8, 0), far = new ShipPose(0, 64, 60, 0);
        Optional<ShipPose> berth = Optional.of(new ShipPose(0, 64, 0, 0)), askew = Optional.of(new ShipPose(0, 64, 0, 60)), post = Optional.of(new ShipPose(0, 64, -2, 0));
        assertEquals(Glide.Kind.BERTH, Glide.choose(at, Vec3.ZERO, berth, post, 0, true, false, OptionalDouble.of(6), false).target().kind());
        assertEquals(Glide.Kind.POST, Glide.choose(at, Vec3.ZERO, askew, post, 0, true, false, OptionalDouble.of(6), false).target().kind(), "60 degrees off: the berth refuses");
        assertEquals(Glide.Kind.LANDING, Glide.choose(at, Vec3.ZERO, askew, Optional.empty(), 0, true, false, OptionalDouble.of(6), false).target().kind());
        assertEquals("message.skydock.glide_berth_far", Glide.choose(new ShipPose(0, 64, 30, 0), Vec3.ZERO, berth, Optional.empty(), 0, false, false, OptionalDouble.empty(), false).refusal(), "within 48 the berth says why");
        assertEquals("message.skydock.glide_post_line", Glide.choose(far, Vec3.ZERO, berth, Optional.of(new ShipPose(5, 64, 50, 0)), 0, false, false, OptionalDouble.empty(), false).refusal(), "beyond 48 the post says why");
        assertEquals("message.skydock.glide_no_target", Glide.choose(far, Vec3.ZERO, berth, Optional.empty(), 0, false, false, OptionalDouble.empty(), false).refusal());
    }
    @Test void aPostTargetSnapsTheYawKeepsTheHeightAndStopsTheCellOneAndAHalfOut() {
        ShipPose pose = new ShipPose(0, 70, 0, 37); Vec3 cell = new Vec3(2, 0, -5), post = new Vec3(10.5, 64.5, -20.5);
        ShipPose target = Glide.postTarget(pose, cell, post);
        assertEquals(30, target.yaw(), 1e-9); assertEquals(70, target.y(), 1e-9);
        Vec3 snapped = new ShipPose(0, 70, 0, 30).toWorld(cell), placed = target.toWorld(cell);
        assertEquals(1.5, Math.hypot(post.x - placed.x, post.z - placed.z), 1e-9);
        assertEquals(0, (placed.x - snapped.x) * (post.z - snapped.z) - (placed.z - snapped.z) * (post.x - snapped.x), 1e-9, "moved along the line to the post");
        ShipPose close = Glide.postTarget(new ShipPose(9.5, 70, -20.5, 0), Vec3.ZERO, post);
        assertEquals(1.5, Math.hypot(post.x - close.x(), post.z - close.z()), 1e-9, "a cell nearer than 1.5 backs off");
    }
    @Test void aCellRightOverThePostBacksOffAlongTheBow() {
        ShipPose above = Glide.postTarget(new ShipPose(10.5, 70, -20.5, 0), Vec3.ZERO, new Vec3(10.5, 64.5, -20.5));
        assertEquals(10.5, above.x(), 1e-9, "no NaN: with no horizontal line to the post, the bow line is used");
        assertEquals(-19, above.z(), 1e-9); assertEquals(70, above.y(), 1e-9); assertEquals(0, above.yaw(), 1e-9);
    }
    @Test void aSecondPressRedocksOnlyTenTicksIntoTheHold() {
        assertEquals(Glide.Press.CANCEL, Glide.press(Glide.Kind.BERTH, -1, 50), "before the hold a press cancels");
        assertEquals(Glide.Press.IGNORE, Glide.press(Glide.Kind.BERTH, 100, 100));
        assertEquals(Glide.Press.IGNORE, Glide.press(Glide.Kind.BERTH, 100, 109));
        assertEquals(Glide.Press.REDOCK, Glide.press(Glide.Kind.BERTH, 100, 110));
        assertEquals(Glide.Press.CANCEL, Glide.press(Glide.Kind.POST, 100, 500), "only the berth hold redocks");
        assertEquals(Glide.Press.CANCEL, Glide.press(Glide.Kind.LANDING, -1, 5));
    }
    @Test void clearanceIsToTheFirstSolidTopAndWaterIsNoGround() {
        BlockState stone = Blocks.STONE.defaultBlockState(); Vec3 bottom = new Vec3(.5, 65.5, .5);
        assertEquals(4.5, Glide.clearanceBelow(terrain(Map.of(new BlockPos(0, 60, 0), stone)), bottom, 24).orElseThrow(), 1e-9);
        assertEquals(3, Glide.clearanceBelow(terrain(Map.of(new BlockPos(0, 60, 0), stone, new BlockPos(0, 62, 0), Blocks.STONE_SLAB.defaultBlockState())), bottom, 24).orElseThrow(), 1e-9);
        assertTrue(Glide.clearanceBelow(terrain(Map.of(new BlockPos(0, 60, 0), stone, new BlockPos(0, 62, 0), Blocks.STONE_SLAB.defaultBlockState(), new BlockPos(0, 63, 0), Blocks.WATER.defaultBlockState())), bottom, 24).isEmpty(), "water is no ground");
        assertTrue(Glide.clearanceBelow(terrain(Map.of(new BlockPos(0, 60, 0), stone)), bottom, 3).isEmpty(), "beyond the range");
    }
    @Test void theDropIsTheShortestSkidClearance() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT;
        ship.blocks.put(new BlockPos(15, 0, 15), Blocks.IRON_BLOCK.defaultBlockState()); ship.blocks.put(new BlockPos(17, 0, 15), Blocks.IRON_BLOCK.defaultBlockState());
        for (int x = 15; x <= 17; x++) ship.blocks.put(new BlockPos(x, 1, 15), Blocks.OAK_PLANKS.defaultBlockState());
        ship.initializePivot(); ship.pose = new ShipPose(.5, 70, .5, 0);   // pivot (16.5, 0, 15.5): the skids centre at world x -.5 and 1.5, z .5
        List<Vec3> points = Glide.skidPoints(ship, s -> s.is(Blocks.IRON_BLOCK));
        assertEquals(2, points.size(), "only skid cells are sampled");
        BlockGetter ground = terrain(Map.of(new BlockPos(-1, 66, 0), Blocks.STONE.defaultBlockState(), new BlockPos(1, 60, 0), Blocks.STONE.defaultBlockState()));
        assertEquals(3, Glide.skidDrop(points, ship.pose, ground, 24).orElseThrow(), 1e-9, "70 - 67");
    }
    @Test void aSkidThatReachesWaterBeforeGroundUnderAnotherSkidRefusesTheLanding() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT;
        ship.blocks.put(new BlockPos(15, 0, 15), Blocks.IRON_BLOCK.defaultBlockState()); ship.blocks.put(new BlockPos(17, 0, 15), Blocks.IRON_BLOCK.defaultBlockState());
        for (int x = 15; x <= 17; x++) ship.blocks.put(new BlockPos(x, 1, 15), Blocks.OAK_PLANKS.defaultBlockState());
        ship.initializePivot(); ship.pose = new ShipPose(.5, 70, .5, 0);   // shore skid over world column x -1, lake skid over x 1
        List<Vec3> points = Glide.skidPoints(ship, s -> s.is(Blocks.IRON_BLOCK));
        BlockState stone = Blocks.STONE.defaultBlockState(), water = Blocks.WATER.defaultBlockState();
        BlockGetter nearWater = terrain(Map.of(new BlockPos(-1, 66, 0), stone, new BlockPos(1, 67, 0), water, new BlockPos(1, 66, 0), stone));
        assertTrue(Glide.skidDrop(points, ship.pose, nearWater, 24).isEmpty(), "ground 3 below, the water's surface about 2 below: the lake skid would sink");
        BlockGetter nearShore = terrain(Map.of(new BlockPos(-1, 67, 0), stone, new BlockPos(1, 66, 0), water, new BlockPos(1, 65, 0), stone));
        assertEquals(2, Glide.skidDrop(points, ship.pose, nearShore, 24).orElseThrow(), 1e-9, "ground 2 below, the water about 3 below: the shore skid lands first");
        assertTrue(Glide.skidDrop(points, ship.pose, terrain(Map.of(new BlockPos(-1, 67, 0), stone)), 24).isPresent(), "a skid with nothing in range is ignored");
    }
    @Test void theNearestCellIsNearestInThreeDimensionsAndPivotRelative() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT;
        ship.blocks.put(new BlockPos(0, 0, 0), Blocks.OAK_PLANKS.defaultBlockState()); ship.blocks.put(new BlockPos(4, 2, 0), Blocks.OAK_PLANKS.defaultBlockState());
        ship.initializePivot(); ship.pose = new ShipPose(0, 70, 0, 0);   // pivot (2.5, 0, .5): cell centres at world (-2, 70.5, 0) and (2, 72.5, 0)
        assertEquals(new Vec3(2, 2.5, 0), Glide.nearestCell(ship, new Vec3(-1.5, 76, 0)), "horizontally the low cell is nearer, but in 3D the high one is");
        assertEquals(new Vec3(-2, .5, 0), Glide.nearestCell(ship, new Vec3(-2, 70, 0)));
    }
}
