package dev.skydock.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import dev.skydock.engine.EngineShape.Role;

import java.util.Map;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The build ghost's rules: a sneak-use steps through the era's sizes, the ghost hides on its own, and it draws only its outer faces. */
class EngineGhostTest {
    @Test void sneakUseCyclesTheEraSizes() {
        assertEquals(1, EngineGhost.nextDesign(0, 2));
        assertEquals(0, EngineGhost.nextDesign(1, 2));
        assertEquals(0, EngineGhost.nextDesign(0, 1), "an era with one design stays on it");
    }

    @Test void theGhostHidesAfterAMinuteBeyondThirtyTwoBlocksOrOnceFormed() {
        assertTrue(EngineGhost.keeps(0, 0, 0));
        assertTrue(EngineGhost.keeps(1199, 32 * 32, 0));
        assertFalse(EngineGhost.keeps(1200, 0, 0), "60 s");
        assertFalse(EngineGhost.keeps(10, 32 * 32 + .01, 0), "beyond 32 blocks");
        assertFalse(EngineGhost.keeps(10, 0, 1), "formed");
        assertFalse(EngineGhost.keeps(10, 0, 2));
    }

    @Test void theMissingCellsAreReadEveryTenTicks() {
        assertTrue(EngineGhost.recomputes(0));
        assertFalse(EngineGhost.recomputes(9));
        assertTrue(EngineGhost.recomputes(10));
        assertTrue(EngineGhost.recomputes(20));
    }

    @Test void aFaceShowsUnlessANeighbouringFullGhostFaceOrAnOccludingBlockCoversIt() {
        BlockPos cell = new BlockPos(4, 70, -2);
        Map<BlockPos, Role> ghosts = Map.of(cell, Role.CASING, cell.east(), Role.CASING, cell.above(), Role.WORKING, cell.south(), Role.OUTLET);
        // The working part fills only its top face, the outlet none, the casing all six.
        BiPredicate<Role, Direction> full = (role, d) -> role == Role.CASING || role == Role.WORKING && d == Direction.UP;
        int faces = EngineGhost.faces(cell, ghosts, full, d -> d != Direction.NORTH);
        assertEquals(0, faces & EngineGhost.bit(Direction.EAST), "a neighbouring ghost's full face hides the shared face");
        assertTrue((faces & EngineGhost.bit(Direction.UP)) != 0, "the part above does not fill its bottom face, so this face shows through its gaps");
        assertTrue((faces & EngineGhost.bit(Direction.SOUTH)) != 0, "the outlet fills no face");
        assertEquals(0, faces & EngineGhost.bit(Direction.NORTH), "an occluding block hides it");
        for (Direction d : new Direction[]{Direction.WEST, Direction.DOWN}) assertTrue((faces & EngineGhost.bit(d)) != 0, d.getName());
        assertEquals(0x3F, EngineGhost.faces(cell, Map.of(cell, Role.CASING), full, d -> true), "a lone cell shows all six faces");
    }

    /** One quad of four vertices in the BLOCK format (8 ints each), position first. */
    private static int[] quad(float[]... corners) {
        int[] v = new int[32];
        for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) v[i * 8 + k] = Float.floatToRawIntBits(corners[i][k]);
        return v;
    }

    @Test void aQuadCoversAFaceOnlyWhenItSpansTheWholeSquare() {
        int[] wholeTop = quad(new float[]{0, 1, 0}, new float[]{0, 1, 1}, new float[]{1, 1, 1}, new float[]{1, 1, 0});
        assertTrue(EngineGhost.coversFace(wholeTop, Direction.UP));
        assertFalse(EngineGhost.coversFace(wholeTop, Direction.DOWN), "it lies on the other plane");
        int[] insetNorth = quad(new float[]{.125f, .125f, 0}, new float[]{.125f, .875f, 0}, new float[]{.875f, .875f, 0}, new float[]{.875f, .125f, 0});
        assertFalse(EngineGhost.coversFace(insetNorth, Direction.NORTH));
        int[] wholeNorth = quad(new float[]{0, 0, 0}, new float[]{0, 1, 0}, new float[]{1, 1, 0}, new float[]{1, 0, 0});
        assertTrue(EngineGhost.coversFace(wholeNorth, Direction.NORTH));
    }
}
