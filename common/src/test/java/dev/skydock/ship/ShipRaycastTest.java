package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ShipRaycastTest {
    // The block constants below need the registries, so the bootstrap runs before they are initialised.
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    private static final AABB BOX = new AABB(0, 0, 0, 8, 8, 8);
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState[] STATES = { STONE, Blocks.OAK_SLAB.defaultBlockState(),
            Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
            Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST), Blocks.GLASS_PANE.defaultBlockState(),
            Blocks.OAK_FENCE.defaultBlockState(), Blocks.LANTERN.defaultBlockState(), Blocks.CHAIN.defaultBlockState(),
            Blocks.END_ROD.defaultBlockState(), Blocks.OAK_TRAPDOOR.defaultBlockState() };

    private static List<BlockPos> walked(Vec3 from, Vec3 to, AABB bounds) {
        List<BlockPos> cells = new ArrayList<>();
        ShipRaycast.walk(from, to, bounds, p -> { cells.add(p.immutable()); return false; });
        return cells;
    }
    /** A hull with the pivot set; yaw 0 at the pivot makes the cell frame and world space the same. */
    private static Ship ship(Map<BlockPos, BlockState> cells, boolean aligned, Random random) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.blocks.putAll(cells); ship.initializePivot();
        ship.pose = aligned ? new ShipPose(ship.center().x, 0, ship.center().z, 0)
                : new ShipPose(random.nextDouble() * 200 - 100, 60 + random.nextDouble() * 40, random.nextDouble() * 200 - 100, random.nextDouble() * 720 - 360);
        ship.previousPose = ship.pose;
        return ship;
    }
    /** The reference: the hull pick's every-cell scan; {distance, world x, y, z} or null. */
    private static double[] reference(Ship ship, Vec3 from, Vec3 to) {
        ShipInteractions.Hit hit = ShipInteractions.pickHull(ship, from, to, Double.MAX_VALUE);
        if (hit == null) return null;
        Vec3 at = ship.blockToWorld(hit.localHit().getLocation());
        return new double[] { Math.sqrt(hit.distance()), at.x, at.y, at.z };
    }

    @Test void walkVisitsTheCellsAlongAnAxisInOrder() {
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0), new BlockPos(2, 0, 0), new BlockPos(3, 0, 0)),
                walked(new Vec3(.5, .5, .5), new Vec3(3.5, .5, .5), BOX));
        assertEquals(List.of(new BlockPos(3, 0, 0), new BlockPos(2, 0, 0), new BlockPos(1, 0, 0), new BlockPos(0, 0, 0)),
                walked(new Vec3(3.5, .5, .5), new Vec3(.5, .5, .5), BOX));
    }
    @Test void walkClipsTheSegmentToTheBounds() {
        List<BlockPos> cells = walked(new Vec3(-10, .5, .5), new Vec3(10, .5, .5), new AABB(0, 0, 0, 4, 4, 4));
        assertEquals(4, cells.size()); assertEquals(new BlockPos(0, 0, 0), cells.getFirst()); assertEquals(new BlockPos(3, 0, 0), cells.getLast());
        assertTrue(walked(new Vec3(-5, 10, .5), new Vec3(5, 10, .5), new AABB(0, 0, 0, 4, 4, 4)).isEmpty());
    }
    @Test void walkStepsOneFaceAtATimeAndStopsWhenAsked() {
        List<BlockPos> cells = walked(new Vec3(.2, .3, .4), new Vec3(5.7, 4.1, 2.9), BOX);
        for (int i = 1; i < cells.size(); i++) assertEquals(1, cells.get(i).distManhattan(cells.get(i - 1)));
        assertEquals(new BlockPos(0, 0, 0), cells.getFirst()); assertEquals(new BlockPos(5, 4, 2), cells.getLast());
        List<BlockPos> stopped = new ArrayList<>();
        ShipRaycast.walk(new Vec3(.5, .5, .5), new Vec3(7.5, .5, .5), BOX, p -> { stopped.add(p.immutable()); return p.getX() == 1; });
        assertEquals(2, stopped.size());
    }
    @Test void walkCostIsLinearInTheRayLength() {
        assertTrue(walked(new Vec3(.1, .2, .3), new Vec3(64.1, 64.2, 64.3), new AABB(0, 0, 0, 96, 96, 96)).size() <= 3 * 64 + 1);
    }
    @Test void aRayLeavingACellDoesNotHitIt() {
        Ship ship = ship(Map.of(new BlockPos(2, 2, 2), STONE, new BlockPos(6, 2, 2), STONE), true, new Random(1));
        ShipRaycast.Hit hit = ShipRaycast.clipShip(ship, new Vec3(3.001, 2.5, 2.5), new Vec3(12, 2.5, 2.5)).orElseThrow();
        assertEquals(new BlockPos(6, 2, 2), hit.cell()); assertEquals(Direction.WEST, hit.face()); assertEquals(2.999, hit.distance(), 1e-9);
    }
    @Test void aRayStartingInsideAShapeHitsAtOnce() {
        Ship ship = ship(Map.of(new BlockPos(2, 2, 2), STONE), true, new Random(1));
        assertTrue(ShipRaycast.clipShip(ship, new Vec3(2.5, 2.5, 2.5), new Vec3(2.5, 2.5, 9)).orElseThrow().distance() < .01);
    }
    @Test void aLoweredRampInFrontOfTheHullIsHitFirst() {
        Ship ship = ship(Map.of(new BlockPos(2, 0, 2), STONE), true, new Random(1));
        Vec3 center = ship.center();
        // One tread in cell (5, 0, 2), pivot-relative as Ship.rampBoxes() gives it.
        List<AABB> treads = List.of(new AABB(5, 0, 2, 6, .5, 3).move(-center.x, 0, -center.z));
        ShipRaycast.Hit hit = ShipRaycast.clipShip(ship, new Vec3(9, .25, 2.5), new Vec3(-3, .25, 2.5), treads).orElseThrow();
        assertEquals(new BlockPos(5, 0, 2), hit.cell()); assertEquals(Direction.EAST, hit.face()); assertEquals(3, hit.distance(), 1e-9);
        assertEquals(0, new Vec3(6, .25, 2.5).distanceTo(hit.location()), 1e-9);
        hit = ShipRaycast.clipShip(ship, new Vec3(9, .75, 2.5), new Vec3(-3, .75, 2.5), treads).orElseThrow();
        assertEquals(new BlockPos(2, 0, 2), hit.cell(), "a ray over the tread reaches the hull"); assertEquals(6, hit.distance(), 1e-9);
        assertEquals(new BlockPos(2, 0, 2), ShipRaycast.clipShip(ship, new Vec3(9, .25, 2.5), new Vec3(-3, .25, 2.5), List.of()).orElseThrow().cell());
    }
    @Test void clipAgreesWithTheHullPick() {
        Random random = new Random(20261104);
        for (int h = 0; h < 20; h++) {
            boolean aligned = h % 4 == 0;   // exact cell-frame coordinates, for rays along faces, edges and corners
            Map<BlockPos, BlockState> cells = new HashMap<>();
            for (int i = 0; i < 150; i++) cells.put(new BlockPos(4 + random.nextInt(12), random.nextInt(10), 4 + random.nextInt(12)), STATES[random.nextInt(STATES.length)]);
            Ship ship = ship(cells, aligned, random);
            for (int r = 0; r < 50; r++) {
                Vec3 local = aligned && r % 2 == 0 ? new Vec3(random.nextInt(24) - 2, random.nextInt(14) - 2, random.nextInt(24) - 2)
                        : new Vec3(random.nextDouble() * 36 - 8, random.nextDouble() * 26 - 8, random.nextDouble() * 36 - 8);
                Vec3 dir = r % 5 == 0 ? List.of(new Vec3(1, 0, 0), new Vec3(0, -1, 0), new Vec3(0, 0, -1), new Vec3(1, 1, 0).normalize(), new Vec3(1, -1, 1).normalize()).get(r % 25 / 5)
                        : new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
                double length = r % 25 == 0 ? 64 : 1 + random.nextDouble() * 19;
                Vec3 from = ship.blockToWorld(local), to = ship.blockToWorld(local.add(dir.scale(length)));
                double[] slow = reference(ship, from, to); Optional<ShipRaycast.Hit> fast = ShipRaycast.clipShip(ship, from, to);
                String ray = "hull " + h + " ray " + r + ": " + local + " along " + dir + " for " + length;
                assertEquals(slow != null, fast.isPresent(), ray);
                if (slow == null) continue;
                assertEquals(slow[0], fast.get().distance(), 1e-6, ray);
                assertEquals(0, new Vec3(slow[1], slow[2], slow[3]).distanceTo(fast.get().location()), 1e-6, ray);
            }
        }
    }
    @Test void clipPicksTheNearestShipThatPassesTheFilter() {
        Map<BlockPos, BlockState> wall = new HashMap<>();
        for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) wall.put(new BlockPos(2, y, z), STONE);
        Ship near = ship(wall, true, new Random(1)), far = ship(wall, true, new Random(1));
        far.pose = new ShipPose(far.pose.x() + 10, 0, far.pose.z(), 37); far.previousPose = far.pose;   // 10 blocks east, turned 37°
        Vec3 from = new Vec3(-4, 1.5, 2), to = new Vec3(24, 1.5, 2);
        double[] a = reference(near, from, to), b = reference(far, from, to);
        assertTrue(a != null && b != null && a[0] < b[0], "the ray crosses both walls, the aligned one first");
        ShipRaycast.Hit hit = ShipRaycast.clip(List.of(far, near), from, to, s -> true).orElseThrow();
        assertSame(near, hit.ship()); assertEquals(a[0], hit.distance(), 1e-6);
        assertEquals(0, new Vec3(a[1], a[2], a[3]).distanceTo(hit.location()), 1e-6);
        hit = ShipRaycast.clip(List.of(far, near), from, to, s -> s != near).orElseThrow();
        assertSame(far, hit.ship()); assertEquals(b[0], hit.distance(), 1e-6);
        assertEquals(0, new Vec3(b[1], b[2], b[3]).distanceTo(hit.location()), 1e-6);
        assertTrue(ShipRaycast.clip(List.of(far, near), new Vec3(-4, 30, 2), new Vec3(24, 30, 2), s -> true).isEmpty(), "a segment clear of both hull boxes");
    }
}
