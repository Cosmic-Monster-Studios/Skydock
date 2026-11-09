package dev.skydock.ship;

import dev.skydock.data.DockTier;
import dev.skydock.engine.NozzleState;
import dev.skydock.engine.Vectoring;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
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
    @Test void withNothingAdmittedTheNearerCandidateSaysWhy() {
        Optional<ShipPose> berth = Optional.of(new ShipPose(0, 64, 0, 0));
        ShipPose between = new ShipPose(0, 64, 38, 0);
        Glide.Choice high = Glide.choose(between, Vec3.ZERO, berth, Optional.of(new ShipPose(0, 64, 51.5, 0)), 6.4, false, false, OptionalDouble.empty(), false);
        assertEquals("message.skydock.glide_post_height", high.refusal(), "the post 13.5 out is nearer than the berth 38 out");
        assertEquals("6.4", high.detail());
        assertEquals("message.skydock.glide_berth_far", Glide.choose(new ShipPose(0, 64, 20, 0), Vec3.ZERO, berth, Optional.of(new ShipPose(0, 64, 41.5, 0)), 6.4, false, false, OptionalDouble.empty(), false).refusal(), "the berth 20 out is nearer than the post 21.5 out");
        assertEquals("message.skydock.glide_berth_far", Glide.choose(new ShipPose(0, 64, 20, 0), Vec3.ZERO, berth, Optional.of(new ShipPose(0, 64, 40, 0)), 6.4, false, false, OptionalDouble.empty(), false).refusal(), "a tie goes to the berth");
        assertEquals("message.skydock.glide_post_height", Glide.choose(new ShipPose(0, 64, 60, 0), Vec3.ZERO, berth, Optional.of(new ShipPose(0, 64, 70, 0)), 6.4, true, false, OptionalDouble.empty(), false).refusal(), "the post beats the ground");
        assertEquals("message.skydock.glide_berth_far", Glide.choose(new ShipPose(0, 64, 37, 0), Vec3.ZERO, berth, Optional.empty(), 0, true, false, OptionalDouble.empty(), false).refusal(), "within 48 of the berth, over water: the berth says why");
        assertEquals("message.skydock.glide_landing_ground", Glide.choose(new ShipPose(0, 64, 60, 0), Vec3.ZERO, berth, Optional.empty(), 0, true, false, OptionalDouble.empty(), false).refusal(), "beyond 48 with no post, over water: the ground says why");
        assertEquals("message.skydock.glide_landing_ground", Glide.choose(new ShipPose(0, 64, 60, 0), Vec3.ZERO, Optional.empty(), Optional.empty(), 0, true, false, OptionalDouble.empty(), false).refusal(), "no berth at all");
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
    @Test void theGuidesCellSearchIsCappedButKeepsTheHullsEnds() {
        List<Vec3> line = new ArrayList<>();
        for (int i = 0; i < 1001; i++) line.add(new Vec3(i % 2 == 0 ? i : -i, i % 7, (i * 37) % 101));
        List<Vec3> sample = Glide.sampleCells(line, Glide.CELL_SAMPLES);
        assertTrue(sample.size() <= Glide.CELL_SAMPLES + 6, "at most the cap plus six extremes: " + sample.size());
        assertTrue(sample.contains(new Vec3(1000, 1000 % 7, (1000 * 37) % 101)) && sample.contains(new Vec3(-999, 999 % 7, (999 * 37) % 101)), "both ends along x");
        assertEquals(line.subList(0, 10), Glide.sampleCells(line.subList(0, 10), Glide.CELL_SAMPLES), "a small hull is searched whole");
        ShipPose pose = new ShipPose(0, 70, 0, 0);
        assertEquals(new Vec3(1000, 1000 % 7, (1000 * 37) % 101), Glide.nearestOf(sample, pose, new Vec3(1200, 70, 0)));
        assertEquals(Vec3.ZERO, Glide.nearestOf(List.of(), pose, new Vec3(5, 5, 5)), "no cells: the pivot");
    }

    private static final Glide.Craft SCOUT = craft(4000, 1, 16, 0), CUTTER = craft(8000, 2, 24, 0), HEAVY = craft(300000, 12.8, 96, 0),
            WEAK = craft(120000, 2, 64, 0), SLIDER = craft(4000, 1, 16, 2);
    private static final ShipPose TARGET = new ShipPose(100, 64, 100, 30);

    private static Glide.Craft craft(double mass, double thrust, double length, int sideNozzles) {
        return new Glide.Craft(FlightDynamics.inertia(mass), thrust, FlightDynamics.turnRate(mass, length), 0, sideNozzles, sideNozzles, 0, 1, true);
    }

    /** One tick of {@code ShipPhysics.step}'s motion lines, with every engine fuelled and no collision. */
    private static final class Plant {
        ShipPose pose; Vec3 velocity; double yawVelocity, appliedThrottle, appliedClimb;
        final Glide.Craft craft;
        Plant(Glide.Craft craft, ShipPose pose, Vec3 velocity) { this.craft = craft; this.pose = pose; this.velocity = velocity; }

        void step(Glide.Command command) {
            Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), pose.yaw()), right = ShipPose.rotate(new Vec3(1, 0, 0), pose.yaw());
            double turnFactor = Handling.turnFactor(craft.fins(), Handling.airflow(velocity.horizontalDistance()), craft.turnSide());
            // As ShipPhysics' gate: a pure sideways command opens it, and a glide holds the ship, so lift jets that can hover it burn.
            NozzleState reach = new NozzleState(0, 0, craft.turnSide(), craft.sideNozzles(), craft.liftNozzles(), 0);
            boolean hoverWanted = Vectoring.hoverWanted(craft.buoyancy(), craft.liftNozzles(), true);
            boolean powered = ShipPhysics.burnGate(false, command.throttle(), appliedThrottle, command.steering(), command.throttle(), command.slide())
                    || Vectoring.burns(reach, ShipPhysics.nozzleClimb(hoverWanted, command.climb()), command.slide());
            appliedThrottle = FlightDynamics.approach(appliedThrottle, Math.clamp(command.throttle(), -1, 1), .1);
            appliedClimb = FlightDynamics.approach(appliedClimb, command.climb(), .12);
            double thrust = powered ? appliedThrottle * FlightDynamics.ACCELERATION * craft.thrust() / craft.inertia() : 0;
            Vec3 lateral = new Vec3(velocity.x, 0, velocity.z).subtract(forward.scale(velocity.dot(forward)));
            double push = Handling.slidePush(powered, craft.sideNozzles(), command.slide(), craft.inertia());
            Vec3 next = velocity.multiply(.97, .9, .97).subtract(lateral.scale(Handling.slideDamping(0, push != 0))).add(forward.scale(thrust)).add(right.scale(push));
            double vertical = Vectoring.vertical(craft.buoyancy(), appliedClimb, powered ? reach : NozzleState.NONE, powered);
            next = new Vec3(next.x, next.y * .75 + vertical * .25, next.z);
            if (next.horizontalDistance() > FlightDynamics.MAX_SPEED) {
                double scale = FlightDynamics.MAX_SPEED / next.horizontalDistance(); next = new Vec3(next.x * scale, next.y, next.z * scale);
            }
            yawVelocity = ShipPhysics.turnStep(yawVelocity, command.steering(), powered, craft.turnRate(), turnFactor, 0);
            velocity = next;
            pose = new ShipPose(pose.x() + next.x, pose.y() + next.y, pose.z() + next.z, pose.yaw() + yawVelocity);
        }
        Glide.Command command(Glide.Target target, boolean holding) { return Glide.command(target, pose, velocity, yawVelocity, craft, holding); }
    }

    private record Run(int hold, double past, int lastUnready, double maxSpeedBps, double maxYawRate, double maxCross, double endDistance) {}

    private static Run fly(Glide.Kind kind, Glide.Craft craft, double s, double cross, double yaw, double bps, double dy) {
        Vec3 axis = ShipPose.rotate(new Vec3(0, 0, -1), TARGET.yaw()), side = ShipPose.rotate(new Vec3(1, 0, 0), TARGET.yaw());
        ShipPose start = new ShipPose(TARGET.x() - s * axis.x + cross * side.x, TARGET.y() - dy, TARGET.z() - s * axis.z + cross * side.z, TARGET.yaw() - yaw);
        Plant plant = new Plant(craft, start, ShipPose.rotate(new Vec3(0, 0, -1), start.yaw()).scale(bps / 20));
        Glide.Target target = new Glide.Target(kind, TARGET);
        Vec3 berthCenter = new Vec3(TARGET.x(), TARGET.y(), TARGET.z());
        int hold = -1, lastUnready = -1;
        double past = Double.NEGATIVE_INFINITY, maxSpeed = 0, maxYawRate = 0, maxCross = 0;
        for (int tick = 0; tick < 2400; tick++) {
            boolean ready = Navigation.redockReady(Navigation.berth(plant.pose, berthCenter, TARGET.yaw()), plant.velocity.length());
            if (hold < 0 && (kind == Glide.Kind.BERTH ? ready : Glide.arrived(TARGET, plant.pose))) hold = tick;
            if (!ready) lastUnready = tick;
            plant.step(plant.command(target, hold >= 0));
            double along = Glide.along(TARGET, plant.pose);
            past = Math.max(past, s >= 0 ? -along : along);
            if (tick >= 40) maxSpeed = Math.max(maxSpeed, plant.velocity.horizontalDistance() * 20);
            maxYawRate = Math.max(maxYawRate, Math.abs(plant.yawVelocity));
            maxCross = Math.max(maxCross, Math.abs(Glide.cross(TARGET, plant.pose)));
        }
        return new Run(hold, past, lastUnready, maxSpeed, maxYawRate, maxCross, Math.hypot(TARGET.x() - plant.pose.x(), TARGET.z() - plant.pose.z()));
    }

    private record Descent(int groundTick, double minVerticalBps, double groundHorizontalBps, double groundVerticalBps) {}

    private static Descent descend(Glide.Craft craft, double height, double bps) {
        Plant plant = new Plant(craft, TARGET, ShipPose.rotate(new Vec3(0, 0, -1), TARGET.yaw()).scale(bps / 20));
        Glide.Target target = new Glide.Target(Glide.Kind.LANDING, new ShipPose(TARGET.x(), TARGET.y() - height, TARGET.z(), TARGET.yaw()));
        double minVertical = 0;
        for (int tick = 0; tick < 2400; tick++) {
            if (plant.pose.y() <= TARGET.y() - height)
                return new Descent(tick, minVertical, plant.velocity.horizontalDistance() * 20, Math.abs(plant.velocity.y) * 20);
            plant.step(plant.command(target, false));
            minVertical = Math.min(minVertical, plant.velocity.y * 20);
        }
        return new Descent(-1, minVertical, 0, 0);
    }

    @Test void speedEasesFromOneAndAHalfToAThirdInsideTheLastBlock() {
        assertEquals(.075, Glide.speedFor(10), 1e-12); assertEquals(.075, Glide.speedFor(4), 1e-12);
        assertEquals((.3 + .4 * 1.5) / 20, Glide.speedFor(2.5), 1e-12);
        assertEquals(.015, Glide.speedFor(1), 1e-12); assertEquals(.015, Glide.speedFor(.5), 1e-12);
        assertEquals(.0075, Glide.speedFor(.125), 1e-12); assertEquals(0, Glide.speedFor(0), 1e-12);
    }
    @Test void aBerthGlideHoldsFromEveryAdmittedEntryWithoutOvershoot() {
        for (Glide.Craft craft : List.of(SCOUT, CUTTER, HEAVY, WEAK)) for (double s : new double[]{-9, -3, 0, .5, 3, 6, 11.5})
            for (double cross : new double[]{-1.9, 0, 1.9}) for (double yaw : new double[]{-44, 0, 44})
                for (double bps : new double[]{0, 2, 3.9}) for (double dy : new double[]{-4, 0, 4}) {
                    if (Math.sqrt(s * s + cross * cross + dy * dy) > Glide.BERTH_RANGE) continue;
                    Run run = fly(Glide.Kind.BERTH, craft, s, cross, yaw, bps, dy);
                    String at = craft + " s=" + s + " cross=" + cross + " yaw=" + yaw + " bps=" + bps + " dy=" + dy;
                    assertTrue(run.hold() >= 0 && run.hold() <= 600, "holds within 30 s: " + at);
                    assertTrue(run.past() <= 4, "an entry at speed coasts no further past the berth point than the redock radius: " + at);
                    if (bps == 0) assertTrue(run.past() <= .25, "from rest the glide never overshoots: " + at);
                    assertTrue(run.lastUnready() < run.hold() + 100, "inside the redock rules from 5 s into the hold on: " + at);
                    assertTrue(run.maxSpeedBps() <= 1.6, "no faster than 1.5 b/s once the entry speed bleeds off (after tick 40): " + at);
                    assertTrue(run.maxYawRate() <= Glide.TURN + 1e-9, "turns at up to 1 degree a tick: " + at);
                    assertTrue(run.maxCross() <= Math.abs(cross) + 2.5, at);
                }
    }
    @Test void aPostGlideArrivesFromEveryAdmittedEntryWithoutOvershoot() {
        for (Glide.Craft craft : List.of(SCOUT, CUTTER, HEAVY, WEAK)) for (double length : new double[]{0, .5, 2, 6, 12, 22.5})
            for (double angle : new double[]{0, 5, 10}) for (int side : new int[]{-1, 1}) for (int ahead : new int[]{-1, 1})
                for (double yaw : new double[]{-7, 0, 7}) for (double bps : new double[]{0, 1, 2, 3.9}) {
                    if (length < bps / 20 / .03) continue;   // Glide.post refuses these
                    Run run = fly(Glide.Kind.POST, craft, ahead * length * Math.cos(Math.toRadians(angle)), side * length * Math.sin(Math.toRadians(angle)), yaw, bps, 0);
                    String at = craft + " length=" + length + " angle=" + angle + " side=" + side + " ahead=" + ahead + " yaw=" + yaw + " bps=" + bps;
                    assertTrue(run.hold() >= 0 && run.hold() <= 1200, "arrives within 60 s: " + at);
                    assertTrue(run.past() <= .25, "never more than a quarter block past the target: " + at);
                    assertTrue(run.endDistance() <= Glide.ARRIVE, "keeps station within the arrival distance: " + at);
                }
    }
    @Test void sideNozzleShipsSlideInFromAnySidewaysOffset() {
        for (double cross : new double[]{-6, -3, 3, 6}) for (double s : new double[]{-6, 0, 3, 8})
            for (double yaw : new double[]{-44, 0, 44}) for (double bps : new double[]{0, 3.9}) {
                if (Math.hypot(s, cross) > Glide.BERTH_RANGE) continue;
                Run run = fly(Glide.Kind.BERTH, SLIDER, s, cross, yaw, bps, 0);
                String at = "berth s=" + s + " cross=" + cross + " yaw=" + yaw + " bps=" + bps;
                assertTrue(run.hold() >= 0 && run.hold() <= 600, at); assertTrue(run.past() <= 4, at);
            }
        for (double angle : new double[]{0, 30, 60, 90}) for (double length : new double[]{2, 6, 12, 22.5}) {
            Run run = fly(Glide.Kind.POST, SLIDER, length * Math.cos(Math.toRadians(angle)), length * Math.sin(Math.toRadians(angle)), 0, 0, 0);
            assertTrue(run.hold() >= 0 && run.hold() <= 1200, "post angle=" + angle + " length=" + length);
        }
    }
    @Test void landingDescendsAtUpToOneBlockASecondToASoftTouchdown() {
        for (double buoyancy : new double[]{0, .2, 1, 5}) for (double height : new double[]{.5, 6, 24}) for (double bps : new double[]{0, 3.9}) {
            Descent d = descend(new Glide.Craft(SCOUT.inertia(), SCOUT.thrust(), SCOUT.turnRate(), 0, 0, 0, 0, buoyancy, true), height, bps);
            String at = "buoyancy=" + buoyancy + " height=" + height + " bps=" + bps;
            assertTrue(d.groundTick() >= 0 && d.groundTick() <= 1200, "reaches the ground within 60 s: " + at);
            assertTrue(d.minVerticalBps() >= -1.01, "descends at up to 1 b/s: " + at);
            assertTrue(d.groundHorizontalBps() <= Touchdown.MAX_HORIZONTAL_BPS && d.groundVerticalBps() <= Touchdown.MAX_VERTICAL_BPS, "a skid touchdown: " + at);
        }
        for (double height : new double[]{.5, 6, 24}) {
            Descent d = descend(new Glide.Craft(SCOUT.inertia(), SCOUT.thrust(), SCOUT.turnRate(), 0, 0, 0, 0, -.5, true), height, 3.9);
            assertTrue(d.groundTick() >= 0 && d.groundVerticalBps() <= Touchdown.MAX_VERTICAL_BPS, "an overweight hull still sinks softly: " + height);
        }
    }
    @Test void anOverweightShipHoveringOnItsLiftJetsLandsWithinTheTimeout() {
        for (double height : new double[]{.5, 6, 24}) for (double bps : new double[]{0, 3.9}) {
            Descent d = descend(new Glide.Craft(SCOUT.inertia(), SCOUT.thrust(), SCOUT.turnRate(), 0, 0, 0, 4, -.1, true), height, bps);
            String at = "height=" + height + " bps=" + bps;
            assertTrue(d.groundTick() >= 0 && d.groundTick() < Glide.TIMEOUT, "reaches the ground before the glide times out: " + at);
            assertTrue(d.minVerticalBps() >= -1.01, "descends at up to 1 b/s, as a buoyant ship does: " + at);
            assertTrue(d.groundHorizontalBps() <= Touchdown.MAX_HORIZONTAL_BPS && d.groundVerticalBps() <= Touchdown.MAX_VERTICAL_BPS, "a skid touchdown: " + at);
        }
        Glide.Craft hovering = new Glide.Craft(SCOUT.inertia(), SCOUT.thrust(), SCOUT.turnRate(), 0, 0, 0, 4, -.1, true);
        assertEquals(0, Glide.landingClimb(hovering, true), "on the ground the glide sends no climb");
        assertTrue(Glide.landingClimb(hovering, false) < 0, "in the air it asks to sink");
    }
}
