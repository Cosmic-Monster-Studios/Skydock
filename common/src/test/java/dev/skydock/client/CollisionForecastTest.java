package dev.skydock.client;

import dev.skydock.client.CollisionForecast.Contact;
import dev.skydock.client.CollisionForecast.Forecast;
import dev.skydock.data.DockTier;
import dev.skydock.data.MassTable;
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
        assertEquals(2 + CollisionForecast.REFINE, wall.calls(), "one box test in each of the two samples run, then one per halving for the one struck box");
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
        Forecast f = CollisionForecast.forecast(ship, new ShipPose(0, 64, 0, 0), new Vec3(0, 0, -.4), 0, wall(b -> b.minZ < -4), List.of(), s -> s.pose, s -> false, 2000).orElseThrow();
        touchesAt(.375, f);
        touchesAt(.625, CollisionForecast.forecast(ship, new Vec3(0, 0, -.4), 0, wall(b -> b.minZ < -4), List.of(), s -> false, 2000).orElseThrow());
        Ship other = deck(Blocks.STONE); other.pose = other.previousPose = new ShipPose(0, 64, -4, 0);
        Forecast ahead = CollisionForecast.forecast(ship, new ShipPose(0, 64, 0, 0), new Vec3(0, 0, -.4), 0, wall(b -> false), List.of(other),
                s -> s == other ? new ShipPose(0, 64, -6, 0) : s.pose, s -> false, 2000).orElseThrow();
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
