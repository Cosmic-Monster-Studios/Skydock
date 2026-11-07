package dev.skydock.ship;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
