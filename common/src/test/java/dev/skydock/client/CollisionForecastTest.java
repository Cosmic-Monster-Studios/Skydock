package dev.skydock.client;

import dev.skydock.client.CollisionForecast.Contact;
import dev.skydock.client.CollisionForecast.Forecast;
import dev.skydock.data.DockTier;
import dev.skydock.data.FleetHulls;
import dev.skydock.data.MassTable;
import dev.skydock.ship.BlockLevel;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.function.Predicate;

import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.*;

class CollisionForecastTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A 2-wide, 1-high hull at cells (15..16, 0, minZ..maxZ) of a SCOUT ship, around the legacy pivot (16, 0, 16). */
    private static Ship hull(Block block, int minZ, int maxZ) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.dock = BlockPos.ZERO; ship.yard = new BlockPos(256, 64, 0);
        ship.pose = ship.previousPose = new ShipPose(0, 64, 0, 0);
        for (int x = 15; x <= 16; x++) for (int z = minZ; z <= maxZ; z++) ship.blocks.put(new BlockPos(x, 0, z), block.defaultBlockState());
        return ship;
    }
    /** Spans world x and z from -1 to 1. */
    private static Ship deck(Block block) { return hull(block, 15, 16); }

    private static final class Counting implements CollisionForecast.Probe {
        private final boolean solid; private final Predicate<AABB> hits; private int calls;
        Counting(boolean solid, Predicate<AABB> hits) { this.solid = solid; this.hits = hits; }
        @Override public boolean solidNear(AABB area) { return solid; }
        @Override public int top(int x, int z) { return solid ? 1000 : -1000; }
        @Override public Predicate<AABB> blocks(AABB area) { return box -> solid; }
        @Override public boolean collides(AABB box) { calls++; return hits.test(box); }
        int calls() { return calls; }
    }
    private static Counting probe(boolean solid, Predicate<AABB> hits) { return new Counting(solid, hits); }
    private static Counting wall(Predicate<AABB> hits) { return probe(true, hits); }
    private static Forecast terrainAt(double seconds, double speed) { return new Forecast(List.of(new Contact(BlockPos.ZERO, speed, false)), seconds, false); }

    @Test void posesStepAQuarterSecondForASecondAndAHalf() {
        List<ShipPose> poses = CollisionForecast.poses(new ShipPose(0, 64, 0, 0), new Vec3(0, 0, -.5), 2, 6, 5);
        assertEquals(6, poses.size());
        assertEquals(-2.5, poses.get(0).z(), 1e-9); assertEquals(10, poses.get(0).yaw(), 1e-9);
        assertEquals(-15, poses.get(5).z(), 1e-9); assertEquals(60, poses.get(5).yaw(), 1e-9);
    }
    /** Within the refinement's step (5 ticks / 2^REFINE) after {@code seconds}, never before it. */
    private static void touchesAt(double seconds, Forecast f) {
        assertTrue(f.seconds() >= seconds && f.seconds() <= seconds + STEP / 20, "first touch at " + seconds + " s, forecast " + f.seconds());
    }
    private static final double STEP = (double) CollisionForecast.STEP_TICKS / (1 << CollisionForecast.REFINE);

    @Test void aWallAheadIsReportedWhenTheHullFirstTouchesIt() {   // the bow at z -1 reaches -4 after 7.5 ticks, inside the second sample
        Forecast f = CollisionForecast.forecast(deck(Blocks.STONE), new Vec3(0, 0, -.4), 0, wall(box -> box.minZ < -4), List.of(), s -> false, 2000).orElseThrow();
        touchesAt(.375, f); assertFalse(f.againstShip());
        assertEquals(Set.of(new BlockPos(15, 0, 15), new BlockPos(16, 0, 15)), f.contacts().stream().map(Contact::cell).collect(toSet()), "the bow row");
        assertEquals(8, f.contacts().getFirst().impactSpeed(), 1e-9);
    }
    @Test void everyContactSharesTheHullRadiusSpeedAsCrashDamageDoes() {
        Forecast f = CollisionForecast.forecast(hull(Blocks.STONE, 4, 27), new Vec3(0, 0, -.1), 2, wall(b -> b.minZ < -12.5), List.of(), s -> false, 2000).orElseThrow();
        double whole = CollisionForecast.impactSpeed(new Vec3(0, 0, -.1), 2, Math.hypot(1, 12));
        for (Contact c : f.contacts()) assertEquals(whole, c.impactSpeed(), 1e-9, "ShipDamage.impact judges every contact by the hull radius: " + c.cell());
    }
    @Test void aThinWallBetweenSamplesIsStillSeen() {   // 12 b/s: samples 3 blocks apart, the wall only z in (-4.5, -4)
        touchesAt(.25, CollisionForecast.forecast(deck(Blocks.STONE), new Vec3(0, 0, -.6), 0, wall(b -> b.minZ < -4 && b.maxZ > -4.5), List.of(), s -> false, 2000).orElseThrow());
    }
    @Test void movingAwayIsQuiet() {
        assertTrue(CollisionForecast.forecast(deck(Blocks.STONE), new Vec3(0, 0, .4), 0, wall(b -> b.minZ < -4), List.of(), s -> false, 2000).isEmpty());
    }
    @Test void allAirSamplesAreSkipped() {
        Counting air = probe(false, b -> true);
        assertTrue(CollisionForecast.forecast(deck(Blocks.STONE), new Vec3(0, 0, -.4), 0, air, List.of(), s -> false, 2000).isEmpty());
        assertEquals(0, air.calls());
    }
    @Test void aSampleTestsNoMoreBoxesThanItsBudget() {
        Counting wall = wall(b -> b.minZ < -4);
        touchesAt(.375, CollisionForecast.forecast(deck(Blocks.STONE), new Vec3(0, 0, -.4), 0, wall, List.of(), s -> false, 1).orElseThrow());
        assertEquals(2 + CollisionForecast.REFINE + 2, wall.calls(), "one box test in each of the two samples run, then for the one struck box one per halving, one at its first touch and one where the server stops it");
    }
    /** A bow of posts, each with its own face forward, and a wing far behind it that reaches out to starboard. */
    private static Ship winged() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.dock = BlockPos.ZERO; ship.yard = new BlockPos(256, 64, 0);
        ship.pose = ship.previousPose = new ShipPose(0, 64, 0, 0);
        for (int x = 14; x <= 17; x++) for (int z = 4; z <= 24; z += 2) ship.blocks.put(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
        for (int x = 18; x <= 24; x++) ship.blocks.put(new BlockPos(x, 0, 24), Blocks.STONE.defaultBlockState());
        return ship;
    }
    @Test void aWingTipBehindACrowdedBowIsStillTested() {
        Ship ship = winged(); Vec3 ahead = new Vec3(0, 0, -.4);
        double tip = CollisionForecast.faces(ship).stream().filter(f -> f.cell().equals(new BlockPos(24, 0, 24))).findFirst().orElseThrow().box().minX;
        Counting cliff = wall(b -> b.minX >= tip - .01 && b.minZ < 6);
        long faces = CollisionForecast.faces(ship).stream().filter(f -> CollisionForecast.leading(f.exposedFaces(), ahead)).count();
        assertTrue(faces > 20, "more faces than the budget lead: " + faces);
        Forecast f = CollisionForecast.forecast(ship, ahead, 0, cliff, List.of(), s -> false, 20).orElseThrow();
        assertEquals(Set.of(new BlockPos(24, 0, 24)), f.contacts().stream().map(Contact::cell).collect(toSet()));
    }
    @Test void theBudgetReachesTheForemostFaceOfEveryRowOnTheShippedShips() {
        for (String id : FleetHulls.ids()) {
            Ship ship = shipped(id);
            for (Vec3 motion : List.of(new Vec3(0, 0, -1), new Vec3(0, -1, 0))) {
                Set<BlockPos> rows = CollisionForecast.faces(ship).stream().filter(f -> CollisionForecast.leading(f.exposedFaces(), motion)).map(CollisionForecast.Face::cell)
                        .map(p -> motion.y == 0 ? new BlockPos(p.getX(), p.getY(), 0) : p.atY(0)).collect(toSet());
                assertTrue(rows.size() <= CollisionForecast.BUDGET, id + " has " + rows.size() + " rows along " + motion);
            }
        }
    }
    /** Flat ground whose top is at {@code floor}, a tower on it and a roof {@code roof} high over it all, seen as the game shows them: any block in a box's own columns, then any in the cells of the box, then the exact boxes. */
    private static final class Yard implements CollisionForecast.Probe {
        private final int floor; private final double roof; private final AABB tower; private int calls;
        Yard(int floor, AABB tower) { this(floor, tower, Double.POSITIVE_INFINITY); }
        Yard(int floor, AABB tower, double roof) { this.floor = floor; this.tower = tower; this.roof = roof; }
        @Override public boolean solidNear(AABB area) { return true; }
        @Override public int top(int x, int z) {
            return roof < 1000 ? 1000 : x >= tower.minX && x < tower.maxX && z >= tower.minZ && z < tower.maxZ ? (int) tower.maxY : floor;
        }
        @Override public Predicate<AABB> blocks(AABB area) {
            return box -> meets(new AABB(Math.floor(box.minX), Math.floor(box.minY), Math.floor(box.minZ), Math.floor(box.maxX) + 1, Math.floor(box.maxY) + 1, Math.floor(box.maxZ) + 1));
        }
        @Override public boolean collides(AABB box) { calls++; return meets(box); }
        private boolean meets(AABB box) { return box.minY < floor || box.maxY > roof || box.intersects(tower); }
        int calls() { return calls; }
    }
    private static final AABB NOWHERE = new AABB(500, 0, 500, 505, 0, 505);
    /** The ship with its blocks in the order a launch reads the berth: row by row from the bow. */
    private static Ship shipped(String id) {
        Ship ship = new Ship(); ship.tier = FleetHulls.tier(id); ship.dock = BlockPos.ZERO; ship.yard = BlockPos.ZERO;
        ship.pose = ship.previousPose = new ShipPose(0, 100, 0, 0);
        var blocks = FleetHulls.blocks(id);
        blocks.keySet().stream().sorted(Comparator.comparingInt((BlockPos p) -> p.getZ()).thenComparing(Comparator.naturalOrder())).forEach(p -> ship.blocks.put(p, blocks.get(p)));
        return ship;
    }
    /** Hulls of every size, some with fewer faces than the budget and more than half as many: enough to run it out once each is tested twice. */
    private static final List<String> HULLS = List.of("scout_hauler", "brig_cutter", "brig_freighter", "corsair", "zephyr_yacht", "cruiser_cutter_steam", "cruiser_freighter", "celestial_liner");
    private static boolean warned(Ship ship, Vec3 velocity, double turn, Yard yard, List<Ship> others, int budget) {
        return CollisionForecast.forecast(ship, velocity, turn, yard, others, s -> false, budget).isPresent();
    }
    @Test void backingIntoAMooredShipIsForecast() {
        int struck = 0;
        for (String id : HULLS) for (double height : new double[] {-2, 0, 3}) {
            Ship ship = shipped(id), moored = shipped("dragonfly"); Vec3 astern = new Vec3(0, 0, .3);
            moored.pose = moored.previousPose = new ShipPose(0, 100 + height, ship.hullBounds().maxZ - moored.hullBounds().minZ + 5, 0);
            Yard yard = new Yard(96, NOWHERE);
            if (!warned(ship, astern, 0, yard, List.of(moored), Integer.MAX_VALUE)) continue;
            struck++;
            assertTrue(warned(ship, astern, 0, yard, List.of(moored), CollisionForecast.BUDGET), id + " backs into a ship " + height + " higher");
        }
        assertTrue(struck > 12, struck + " ships struck");
    }
    @Test void swingingTheBowOrSternIntoATowerIsForecast() {
        int struck = 0;
        for (String id : HULLS) {
            Ship ship = shipped(id); AABB hull = ship.hullBounds(); double reach = Math.hypot(hull.getXsize(), hull.getZsize()) / 2;
            for (double turn : new double[] {-.9, .9}) for (int side = 0; side < 360; side += 45) {
                Vec3 at = ShipPose.rotate(new Vec3(0, 0, .8 * reach), side); int x = (int) at.x, z = (int) at.z;
                Yard yard = new Yard(96, new AABB(x, 90, z, x + 5, 100 + hull.maxY, z + 5));
                if (!warned(ship, Vec3.ZERO, turn, yard, List.of(), Integer.MAX_VALUE)) continue;
                struck++;
                assertTrue(warned(ship, Vec3.ZERO, turn, yard, List.of(), CollisionForecast.BUDGET), id + " turns " + turn + " into a tower at " + side);
            }
        }
        assertTrue(struck > 60, struck + " towers struck");
    }
    /** The pilot's client looks ahead five times a second: over open ground, however low, that must cost next to nothing. */
    @Test void aHullAboveEverythingUnderItTestsNoBlocks() {
        Ship ship = shipped("celestial_liner");
        Yard field = new Yard(97, NOWHERE);
        assertTrue(CollisionForecast.forecast(ship, new Vec3(0, 0, -.4), .3, field, List.of(), s -> false, CollisionForecast.BUDGET).isEmpty());
        assertEquals(0, field.calls());
    }
    /** In a cave, a hangar or under a floating island the highest block of a column says nothing of the air round the hull. */
    @Test void aHullUnderARoofWithClearAirRoundItTestsNoBlocks() {
        Ship ship = shipped("celestial_liner"); AABB hull = ship.hullBounds();
        Yard hangar = new Yard(97, NOWHERE, 100 + hull.maxY + 5);
        assertTrue(CollisionForecast.forecast(ship, new Vec3(0, 0, -.4), .3, hangar, List.of(), s -> false, CollisionForecast.BUDGET).isEmpty());
        assertEquals(0, hangar.calls());
        assertTrue(CollisionForecast.forecast(ship, new Vec3(0, .3, 0), 0, hangar, List.of(), s -> false, CollisionForecast.BUDGET).isPresent(), "she rises into the roof");
    }
    /** Rock in the box round a turned giant, but nowhere near her: the look ahead happens five times a second and may not test her thousands of faces for it. */
    /** Coming down onto fences that end half a block up in a chunk section of air, or not. */
    @Test void aFenceUnderneathIsForecastWhereItEnds() {
        for (int field : new int[] {63, 60}) {
            Ship ship = deck(Blocks.STONE);
            ship.pose = ship.previousPose = new ShipPose(0, field + 2.1, 0, 0);
            var probe = CollisionForecast.probe(BlockLevel.ofAir().fill(-8, field, -8, 8, field, 8, Blocks.OAK_FENCE.defaultBlockState()));
            touchesAt(.6, CollisionForecast.forecast(ship, new Vec3(0, -.05, 0), 0, probe, List.of(), s -> false, 2000).orElseThrow(() -> new AssertionError("nothing under her, over fences at " + field)));
        }
    }
    @Test void onlyTheFacesBesideABlockAreTestedAgainstIt() {
        Ship ship = shipped("celestial_liner");
        ship.pose = ship.previousPose = new ShipPose(0, 100, 0, 45);
        AABB round = ship.pose.toWorld(ship.hullBounds());   // turned halfway, she leaves its corners empty
        int x = (int) round.minX + 4, z = (int) round.maxZ - 4;
        Yard cavern = new Yard(90, new AABB(x, 90, z, x + 1, 150, z + 1), 180);
        assertTrue(CollisionForecast.forecast(ship, new Vec3(0, .02, 0), 0, cavern, List.of(), s -> false, CollisionForecast.BUDGET).isEmpty());
        assertTrue(cavern.calls() < 200, cavern.calls() + " boxes");
    }
    @Test void aFenceOnTopMeetsTheRoofBeforeItsCellDoes() {   // it stands to 66.5, half a block out of the hull's own bounds
        Ship ship = deck(Blocks.IRON_BLOCK);
        ship.blocks.put(new BlockPos(15, 1, 15), Blocks.OAK_FENCE.defaultBlockState());
        touchesAt(.1, CollisionForecast.forecast(ship, new Vec3(0, .1, 0), 0, new Yard(0, NOWHERE, 66.7), List.of(), s -> false, 200).orElseThrow());
    }
    @Test void facesClearOfTheGroundAndOfOtherShipsLeaveTheBudgetToTheRest() {
        Ship tall = new Ship(); tall.tier = DockTier.SCOUT; tall.dock = BlockPos.ZERO; tall.yard = new BlockPos(256, 64, 0);
        tall.pose = tall.previousPose = new ShipPose(0, 64, 0, 0);
        for (int y = 0; y < 10; y++) tall.blocks.put(new BlockPos(16, y, 16), Blocks.STONE.defaultBlockState());
        Yard step = new Yard(60, new AABB(-5, 60, -9, 5, 65, -4));
        assertTrue(CollisionForecast.forecast(tall, new Vec3(0, 0, -.4), 0, step, List.of(), s -> false, 1).isPresent(), "only the lowest block of the mast can reach a step one block up");
        Ship low = deck(Blocks.STONE); low.pose = low.previousPose = new ShipPose(0, 64, -6, 0);
        Yard field = new Yard(60, NOWHERE);
        assertTrue(CollisionForecast.forecast(tall, new Vec3(0, 0, -.4), 0, field, List.of(low), s -> false, 1).orElseThrow().againstShip(), "nor can any other reach a hull one block high");
        assertEquals(0, field.calls());
    }
    @Test void ownHullIsNeverAnObstacle() {
        Ship ship = deck(Blocks.STONE);
        assertTrue(CollisionForecast.forecast(ship, new Vec3(0, 0, -.4), 0, wall(b -> false), List.of(ship), s -> false, 2000).isEmpty());
    }
    @Test void aShipAheadIsReportedAsAShip() {
        Ship other = deck(Blocks.STONE); other.pose = other.previousPose = new ShipPose(0, 64, -6, 0);
        Forecast f = CollisionForecast.forecast(deck(Blocks.STONE), new Vec3(0, 0, -.4), 0, wall(b -> false), List.of(other), s -> false, 2000).orElseThrow();
        touchesAt(.5, f); assertTrue(f.againstShip());
    }
    @Test void theForecastStartsFromTheGivenPoseNotTheDrawnOne() {
        Ship ship = deck(Blocks.STONE); ship.pose = ship.previousPose = new ShipPose(0, 64, 2, 0);   // drawn 5 ticks behind the newest pose
        Forecast f = CollisionForecast.forecast(ship, new ShipPose(0, 64, 0, 0), new Vec3(0, 0, -.4), 0, wall(b -> b.minZ < -4), List.of(), s -> s.pose, s -> false, s -> false, 2000).orElseThrow();
        touchesAt(.375, f);
        touchesAt(.625, CollisionForecast.forecast(ship, new Vec3(0, 0, -.4), 0, wall(b -> b.minZ < -4), List.of(), s -> false, 2000).orElseThrow());
        Ship other = deck(Blocks.STONE); other.pose = other.previousPose = new ShipPose(0, 64, -4, 0);
        Forecast ahead = CollisionForecast.forecast(ship, new ShipPose(0, 64, 0, 0), new Vec3(0, 0, -.4), 0, wall(b -> false), List.of(other),
                s -> s == other ? new ShipPose(0, 64, -6, 0) : s.pose, s -> false, s -> false, 2000).orElseThrow();
        touchesAt(.5, ahead); assertTrue(ahead.againstShip(), "another ship also starts from its given pose");
    }
    @Test void aForecastsSecondsCountDownUntilTheNext() {
        Forecast f = terrainAt(1, 3);
        assertEquals(.8, CollisionForecast.aged(f, 4).seconds(), 1e-9);
        assertEquals(1, CollisionForecast.aged(f, -2).seconds(), 1e-9, "a clock that ran back takes nothing off");
        assertEquals(0, CollisionForecast.aged(terrainAt(.1, 3), 4).seconds(), 1e-9);
        assertEquals(f.contacts(), CollisionForecast.aged(f, 4).contacts());
    }
    @Test void aSkidTouchdownIsQuietAndAHardLandingIsNot() {
        Predicate<BlockState> iron = s -> s.is(Blocks.IRON_BLOCK);
        Forecast soft = CollisionForecast.forecast(deck(Blocks.IRON_BLOCK), new Vec3(0, -.05, 0), 0, wall(b -> b.minY < 63.5), List.of(), iron, 2000).orElseThrow();
        assertTrue(soft.contacts().stream().allMatch(Contact::skidTouchdown)); assertFalse(CollisionForecast.warns(soft, 1), "1 b/s onto skids is quiet");
        Forecast hard = CollisionForecast.forecast(deck(Blocks.IRON_BLOCK), new Vec3(0, -.3, 0), 0, wall(b -> b.minY < 62.5), List.of(), iron, 2000).orElseThrow();
        assertTrue(hard.contacts().stream().noneMatch(Contact::skidTouchdown), "6 b/s is over the 5 b/s limit"); assertTrue(CollisionForecast.warns(hard, 6));
        Forecast stone = CollisionForecast.forecast(deck(Blocks.STONE), new Vec3(0, -.05, 0), 0, wall(b -> b.minY < 63.5), List.of(), iron, 2000).orElseThrow();
        assertTrue(CollisionForecast.warns(stone, 1), "a hull that is not skids warns");
    }
    @Test void ropeMayTouchDownWithTheSkidsButNotBeforeThem() {   // as the server has it: a landing needs ground under a skid
        Predicate<BlockState> skid = s -> s.is(Blocks.IRON_BLOCK), gear = s -> skid.test(s) || s.is(Blocks.LADDER);
        for (int skids : new int[] {0, 1}) {
            Ship ship = deck(Blocks.AIR);
            ship.blocks.put(new BlockPos(15, skids, 15), Blocks.IRON_BLOCK.defaultBlockState()); ship.blocks.put(new BlockPos(16, 0, 15), Blocks.LADDER.defaultBlockState());
            Forecast down = CollisionForecast.forecast(ship, ship.pose, new Vec3(0, -.05, 0), 0, wall(b -> b.minY < 63.5), List.of(), s -> s.pose, gear, skid, 2000).orElseThrow();
            assertEquals(skids == 1, CollisionForecast.warns(down, 1), "skids " + skids + " above the foot of the rope");
        }
    }
    /** On rough ground a hull often stands a little above a stone when her skids touch: the server lands her there, whatever she would reach a moment later. */
    @Test void onlyWhatTouchesWithTheSkidsMakesALandingACrash() {   // the skid is 1.5 blocks up, the deck 1.5 and the rest above the stone under it; 4 b/s, the skid touches after 7.5 ticks
        Predicate<BlockState> iron = s -> s.is(Blocks.IRON_BLOCK);
        Ship ship = deck(Blocks.AIR);
        ship.blocks.put(new BlockPos(15, 0, 15), Blocks.IRON_BLOCK.defaultBlockState());
        for (int x = 15; x <= 16; x++) ship.blocks.put(new BlockPos(x, 1, 15), Blocks.STONE.defaultBlockState());
        for (double rest : new double[] {.1, .4}) {
            Forecast down = CollisionForecast.forecast(ship, new Vec3(0, -.2, 0), 0, wall(b -> b.minY < 62.5 || b.minX > -.5 && b.minY < 63.5 - rest), List.of(), iron, 2000).orElseThrow();
            touchesAt(.375, down);
            assertEquals(rest < .2, CollisionForecast.warns(down, 4), "the deck comes to the stone " + rest + " blocks after the skid touches");
        }
    }
    @Test void aTurningSkidLandingCountsTheArcAsShipPhysicsDoes() {   // hull radius sqrt 2: 3 deg/tick sweeps 1.5 b/s, 5 deg/tick 2.5 b/s
        Predicate<BlockState> iron = s -> s.is(Blocks.IRON_BLOCK);
        Forecast gentle = CollisionForecast.forecast(deck(Blocks.IRON_BLOCK), new Vec3(0, -.05, 0), 3, wall(b -> b.minY < 63.5), List.of(), iron, 2000).orElseThrow();
        assertTrue(gentle.contacts().stream().allMatch(Contact::skidTouchdown), "within the 2 b/s horizontal limit");
        Forecast swinging = CollisionForecast.forecast(deck(Blocks.IRON_BLOCK), new Vec3(0, -.05, 0), 5, wall(b -> b.minY < 63.5), List.of(), iron, 2000).orElseThrow();
        assertTrue(swinging.contacts().stream().noneMatch(Contact::skidTouchdown), "the arc puts it over the limit");
        assertTrue(CollisionForecast.warns(swinging, CollisionForecast.impactSpeed(new Vec3(0, -.05, 0), 5, Math.sqrt(2))));
    }
    @Test void slowShipsNeverWarnAndDamagingHitsAreRed() {
        assertTrue(CollisionForecast.warns(terrainAt(.5, 3), 1)); assertFalse(CollisionForecast.warns(terrainAt(.5, 3), .99), "below 1 b/s nothing warns");
        assertFalse(CollisionForecast.red(terrainAt(.5, 3), 3), "at the collision speed a hit is harmless"); assertTrue(CollisionForecast.red(terrainAt(.5, 3.01), 3));
    }
    @Test void onlyFacesTowardTheMotionLead() {
        Ship ship = deck(Blocks.STONE);
        int bow = CollisionForecast.exposedFaces(ship, new BlockPos(15, 0, 15)), stern = CollisionForecast.exposedFaces(ship, new BlockPos(15, 0, 16));
        assertTrue(CollisionForecast.leading(bow, new Vec3(0, 0, -1))); assertFalse(CollisionForecast.leading(stern, new Vec3(0, 0, -1)));
        assertFalse(CollisionForecast.leading(bow, Vec3.ZERO));
    }
    @Test void theAlertNamesTerrainOrAShipAndItsTime() {
        assertEquals(new CollisionForecast.Warning("hud.skydock.alert_terrain", "0.8", true), CollisionForecast.warning(Optional.of(terrainAt(.75, 8)), 8, 3).orElseThrow());
        Forecast ship = new Forecast(List.of(new Contact(BlockPos.ZERO, 8, false)), .5, true);
        assertEquals(new CollisionForecast.Warning("hud.skydock.alert_ship", "0.5", true), CollisionForecast.warning(Optional.of(ship), 8, 3).orElseThrow());
        assertFalse(CollisionForecast.warning(Optional.of(terrainAt(.75, 2)), 8, 3).orElseThrow().red(), "a harmless hit is amber");
        assertTrue(CollisionForecast.warning(Optional.of(terrainAt(.75, 8)), .5, 3).isEmpty(), "below 1 b/s");
        assertTrue(CollisionForecast.warning(Optional.empty(), 8, 3).isEmpty());
    }
    @Test void theServersCollisionSpeedWinsOnceSynced() {
        CollisionForecast.syncMinSpeed(5); assertEquals(5, CollisionForecast.minSpeed(), 1e-12);
        CollisionForecast.syncMinSpeed(Double.NaN); assertEquals(MassTable.collision().minSpeed(), CollisionForecast.minSpeed(), 1e-12);
    }
    @Test void aFlickeringRedWarningChimesOnce() {
        CollisionForecast.ChimeGate gate = new CollisionForecast.ChimeGate();
        assertTrue(gate.update(true)); assertFalse(gate.update(true)); assertFalse(gate.update(true));
        for (int i = 0; i < 4; i++) assertFalse(gate.update(false));
        assertFalse(gate.update(true), "4 quiet updates do not re-arm");
        for (int i = 0; i < 5; i++) gate.update(false);
        assertTrue(gate.update(true), "a full second of quiet re-arms");
    }
}
