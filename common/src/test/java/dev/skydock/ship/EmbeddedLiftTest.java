package dev.skydock.ship;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Setting an entity that sank into a late-arriving hull back on its top, and the bounds on doing so. */
class EmbeddedLiftTest {
    private static final double MAX = ShipCollision.EMBED_LIFT;

    /** A player's box with its feet at {@code feetY}, over the middle of cell (0, 0). */
    private static AABB player(double feetY) { return new AABB(.2, feetY, .2, .8, feetY + 1.8, .8); }
    private static VoxelShape cell(int x, int y, int z) { return Shapes.create(new AABB(x, y, z, x + 1, y + 1, z + 1)); }
    /** A deck one cell thick whose top is at y 1: cells (-1..1, 0, -1..1). */
    private static List<VoxelShape> deck(int thickness) {
        List<VoxelShape> cells = new ArrayList<>();
        for (int y = 1 - thickness; y < 1; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) cells.add(cell(x, y, z));
        return cells;
    }
    private static double lift(AABB box, List<VoxelShape> hull) { return ShipCollision.embeddedLift(box, hull, hull, MAX); }

    @Test void feetSunkIntoTheDeckAreSetBackOnItsTop() {
        assertEquals(.3, lift(player(.7), deck(1)), 1e-9);
        assertEquals(1, player(.7).minY + lift(player(.7), deck(1)), 1e-9);
    }
    @Test void aThickHullLiftsOnlyOutOfItsTopCell() {
        assertEquals(.3, lift(player(.7), deck(3)), 1e-9);
    }
    @Test void anEntityDeeperThanTheBoundStaysWhereItIs() {
        assertEquals(0, lift(player(1 - MAX - .05), deck(1)));
        assertEquals(0, lift(player(-.2), deck(3)), "feet in the second cell of a thick hull");
        assertEquals(MAX, lift(player(1 - MAX), deck(1)), 1e-9);
    }
    @Test void anEntityStandingOnTheDeckOrBesideAWallIsNotMoved() {
        assertEquals(0, lift(player(1), deck(1)));
        List<VoxelShape> wall = List.of(cell(1, 1, 0), cell(1, 2, 0));
        assertEquals(0, lift(player(1), wall), "touching a wall is not overlapping it");
        AABB intoWall = player(1).move(.3, 0, 0);
        assertEquals(0, lift(intoWall, wall), "pushed sideways into a two-high wall");
    }
    @Test void aCeilingAboveTheRaisedBoxStopsTheLift() {
        List<VoxelShape> hull = new ArrayList<>(deck(1));
        hull.add(cell(0, 2, 0));
        assertEquals(0, lift(player(.7), hull), "a hull block over the head");
        List<VoxelShape> terrain = List.of(cell(0, 2, 0));
        List<VoxelShape> all = new ArrayList<>(deck(1)); all.addAll(terrain);
        assertEquals(0, ShipCollision.embeddedLift(player(.7), deck(1), all, MAX), "terrain over the head");
        hull = new ArrayList<>(deck(1));
        hull.add(cell(0, 3, 0));
        assertEquals(.3, lift(player(.7), hull), 1e-9, "a ceiling the raised head still clears");
    }
    @Test void terrainAloneNeverLifts() {
        List<VoxelShape> ground = deck(1);
        assertEquals(0, ShipCollision.embeddedLift(player(.7), List.of(), ground, MAX));
    }
    @Test void aSlabTopIsAStepToo() {
        List<VoxelShape> slab = List.of(Shapes.create(new AABB(0, 0, 0, 1, .5, 1)));
        assertEquals(.2, lift(player(.3), slab), 1e-9);
    }

    // The motion collide allows, with the lift folded in.

    private static final double STEP = .6;

    private static void near(Vec3 expected, Vec3 actual, String... why) {
        String m = why.length == 0 ? "" : why[0];
        assertEquals(expected.x, actual.x, 1e-9, m); assertEquals(expected.y, actual.y, 1e-9, m); assertEquals(expected.z, actual.z, 1e-9, m);
    }

    @Test void theClientLandsASunkPlayerOnTheDeckTop() {
        Vec3 moved = ShipCollision.resolveMotion(player(.7), new Vec3(0, -.155, 0), deck(1), deck(1), STEP, false);
        near(new Vec3(0, .3, 0), moved);
    }
    @Test void theServerReplayingTheLiftedMoveEndsWhereTheClientDid() {
        // The server took the client's sunk position, then gets the client's +0.3. It has no landing hull (it always had
        // the hull), and even with one the lift counts toward the move, so the player is never raised twice.
        Vec3 replay = new Vec3(0, .3, 0);
        near(replay, ShipCollision.resolveMotion(player(.7), replay, deck(1), List.of(), STEP, false));
        near(replay, ShipCollision.resolveMotion(player(.7), replay, deck(1), deck(1), STEP, false));
    }
    @Test void jumpingOutOfTheDeckGainsNothing() {
        Vec3 jump = new Vec3(0, .42, 0);
        near(jump, ShipCollision.resolveMotion(player(.7), jump, deck(1), deck(1), STEP, false));
    }
    @Test void aSunkPlayerWalkingStillMovesSideways() {
        Vec3 moved = ShipCollision.resolveMotion(player(.7), new Vec3(.1, -.155, 0), deck(1), deck(1), STEP, false);
        assertEquals(.1, moved.x, 1e-9);
        assertEquals(.3, moved.y, 1e-9);
    }
    @Test void aTurningShipOutsideItsLandingTicksPopsNobodyOntoASlab() {
        // Hull cells collide as the world box round each turned cell, which is wider than the cell. On a deck at 30
        // degrees, a player standing on the top beside a slab overlaps the slab's box though not the slab.
        ShipPose.Transform turned = new ShipPose(0, 0, 0, 30).transform();
        List<VoxelShape> deck = new ArrayList<>();
        for (int x = -3; x <= 2; x++) for (int z = -3; z <= 2; z++) deck.add(Shapes.create(turned.toWorld(new AABB(x, 0, z, x + 1, 1, z + 1))));
        AABB slabBox = turned.toWorld(new AABB(1, 1, 0, 2, 1.5, 1));
        AABB standing = new AABB(slabBox.minX - .5, 1, slabBox.minZ + .2, slabBox.minX + .1, 2.8, slabBox.minZ + .8);
        List<VoxelShape> slab = List.of(Shapes.create(slabBox));
        List<VoxelShape> all = new ArrayList<>(deck); all.addAll(slab);
        assertTrue(ShipCollision.embeddedLift(standing, all, all, MAX) > 0, "the slab's widened box would lift the player");
        Vec3 gravity = new Vec3(0, -.08, 0);
        near(Vec3.ZERO, ShipCollision.resolveMotion(standing, gravity, all, List.of(), STEP, true),
                "a hull past its landing ticks keeps the player standing on the deck");
    }
}
