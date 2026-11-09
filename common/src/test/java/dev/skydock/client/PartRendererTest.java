package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.block.EngineKind;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.Telegraph;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The part renderer's context, its facing helper and the hull pass's caps. */
class PartRendererTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void anIdleContextIsAParkedShip() {
        PartContext c = PartContext.idle(BlockPos.ZERO, Blocks.STONE.defaultBlockState(), 100, .25f, 0, 0, 3);
        assertNull(c.ship()); assertEquals(Telegraph.STOP, c.telegraph()); assertEquals(0, c.output()); assertFalse(c.powered()); assertFalse(c.fuelled());
        assertNull(c.bestKind()); assertEquals(Vec3.ZERO, c.airflow()); assertEquals(100.25, c.time(), 1e-6);
    }
    @Test void aWorldEngineIdlesAndBurnsOnlyWhenLit() {
        PartContext c = PartContext.world(BlockPos.ZERO, Blocks.STONE.defaultBlockState(), 100, .5f, .2f, 7, 4, 0, true, EngineKind.STEAM_SMALL);
        assertNull(c.ship()); assertEquals(Telegraph.STOP, c.telegraph()); assertEquals(0, c.output()); assertFalse(c.powered());
        assertTrue(c.fuelled(), "a lit world engine is fuelled, so it turns over"); assertEquals(EngineKind.STEAM_SMALL, c.bestKind());
        assertEquals(7, c.light()); assertEquals(4, c.distance()); assertEquals(100.5, c.time(), 1e-6);
        assertFalse(PartContext.world(BlockPos.ZERO, Blocks.STONE.defaultBlockState(), 0, 0, 0, 0, 0, 0, false, EngineKind.STEAM_SMALL).fuelled());
    }
    @Test void aboardTheContextReadsTheDriveAndTurnsAirflowIntoTheNorthFrame() {
        Ship s = new Ship(); s.pose = new ShipPose(0, 80, 0, 90); s.velocity = new Vec3(.5, 0, 0);
        s.telegraph = Telegraph.HALF; s.output = .5; s.powered = true; s.bestKind = EngineKind.AETHER_DRIVE; s.endurance = 300;
        PartContext c = PartContext.aboard(s, BlockPos.ZERO, Blocks.STONE.defaultBlockState(), 0, 10, 0, 1, 0, 5);
        assertEquals(Telegraph.HALF, c.telegraph()); assertTrue(c.fuelled()); assertEquals(EngineKind.AETHER_DRIVE, c.bestKind()); assertEquals(10, c.speed(), 1e-9);
        assertEquals(0, c.airflow().x, 1e-9); assertEquals(-.5, c.airflow().z, 1e-9, "an east-facing ship flying east moves bow-first: -Z in the north frame");
    }
    @Test void skyLightIsThePackedLightsInTheWorldAndTheWorldsAtTheCellAboard() {
        var stone = Blocks.STONE.defaultBlockState();
        PartContext world = PartContext.idle(new BlockPos(1, 64, -4), stone, 0, 0, 0, net.minecraft.client.renderer.LightTexture.pack(4, 9), 0);
        assertEquals(9, ShipPartRenderers.skyLight(world, p -> fail("a world part reads its packed light")));
        Ship s = new Ship(); s.tier = dev.skydock.data.DockTier.SCOUT; BlockPos cell = new BlockPos(10, 4, 3);
        s.previousPose = new ShipPose(90, 70, 90, 0); s.pose = new ShipPose(100, 70, 100, 90);
        BlockPos at = BlockPos.containing(s.blockToWorld(Vec3.atCenterOf(cell)));
        // The mesh light aboard always carries sky 15; the world's sky light at the cell's world position is what counts.
        PartContext aboard = PartContext.aboard(s, cell, stone, 0, 0, 0, 0, net.minecraft.client.renderer.LightTexture.pack(2, 15), 0);
        assertEquals(3, ShipPartRenderers.skyLight(aboard, p -> p.equals(at) ? 3 : fail("asked at " + p + ", not " + at)));
    }
    @Test void piecesAuthoredNorthTurnWithTheirFacing() {
        for (var c : new Object[][] {{Direction.NORTH, .5f, 0f}, {Direction.EAST, 1f, .5f}, {Direction.SOUTH, .5f, 1f}, {Direction.WEST, 0f, .5f}}) {
            PoseStack poses = new PoseStack(); ShipPartRenderers.faceNorthFrame(poses, (Direction) c[0]);
            Vector3f p = poses.last().pose().transformPosition(new Vector3f(.5f, 0, 0));
            assertEquals((float) c[1], p.x, 1e-5, c[0] + " x"); assertEquals((float) c[2], p.z, 1e-5, c[0] + " z");
        }
    }
    @Test void thePartPassDrawsABoundedSet() {
        assertEquals(200, ShipRenderer.MAX_PART_DRAWS); assertEquals(512, ShipRenderer.MAX_PART_CELLS);
        assertEquals(50, ShipRenderer.partBudget(150, 80)); assertEquals(0, ShipRenderer.partBudget(200, 5));
        assertEquals(10, ShipRenderer.partBudget(0, 10)); assertEquals(0, ShipRenderer.partBudget(250, 3));
    }
    @Test void underBudgetEveryDrawableCellDrawsInMeshOrder() {
        double[] distance = {9, -1, 3, 7}; int[] chosen = new int[4];
        assertEquals(3, ShipRenderer.choosePartCells(distance, 4, 5, new long[4], chosen), "a cell out of range (negative) never draws");
        assertArrayEquals(new int[] {0, 2, 3}, java.util.Arrays.copyOf(chosen, 3));
    }
    @Test void overBudgetTheNearestCellsDraw() {
        double[] distance = {30, 2, -1, 12, 5, 2.5, 40}; int[] chosen = new int[7];
        int n = ShipRenderer.choosePartCells(distance, 7, 3, new long[7], chosen);
        assertEquals(3, n); assertArrayEquals(new int[] {1, 5, 4}, java.util.Arrays.copyOf(chosen, 3), "nearest first, whatever their mesh order");
        assertEquals(0, ShipRenderer.choosePartCells(distance, 7, 0, new long[7], chosen), "a spent budget draws nothing");
    }
    @Test void aFullMeshPicksItsNearestCellsForTheFrameBudget() {
        int cells = ShipRenderer.MAX_PART_CELLS; double[] distance = new double[cells];
        for (int i = 0; i < cells; i++) distance[i] = cells - i; // the last cells in mesh order are the nearest
        int[] chosen = new int[cells];
        int n = ShipRenderer.choosePartCells(distance, cells, ShipRenderer.MAX_PART_DRAWS, new long[cells], chosen);
        assertEquals(ShipRenderer.MAX_PART_DRAWS, n);
        for (int k = 0; k < n; k++) assertEquals(cells - 1 - k, chosen[k]);
    }
    @Test void aLongUnpoweredConduitRunSpendsNoDrawSlot() {
        // 300 conduit cells right by the camera and 50 other parts further off: the conduits draw nothing unpowered, so all 50 parts draw.
        Ship ship = new Ship(); ship.powered = false;
        ShipPartRenderer conduit = dev.skydock.client.part.NozzleRenderer.conduit();
        ShipPartRenderer rudder = (context, poses, buffers) -> {};
        int conduits = 300, parts = 50, cells = conduits + parts;
        double[] distance = new double[cells];
        for (int i = 0; i < conduits; i++) distance[i] = ShipRenderer.partDistance(conduit, ship, new BlockPos(i, 0, 0), 1 + i * .01);
        for (int i = conduits; i < cells; i++) distance[i] = ShipRenderer.partDistance(rudder, ship, new BlockPos(i, 0, 0), 20);
        int[] chosen = new int[cells];
        int n = ShipRenderer.choosePartCells(distance, cells, ShipRenderer.partBudget(0, cells), new long[cells], chosen);
        assertEquals(parts, n, "every other part draws");
        for (int k = 0; k < n; k++) assertTrue(chosen[k] >= conduits, "no conduit takes a slot");
        assertEquals(-1, ShipRenderer.partDistance(rudder, ship, BlockPos.ZERO, ShipPartRenderer.RANGE_MOVING + 1), "beyond its range a part never draws");
    }
}
