package dev.skydock.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Set;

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

    @Test void aFaceShowsUnlessAnotherGhostCellOrAnOccludingBlockCoversIt() {
        BlockPos cell = new BlockPos(4, 70, -2);
        Set<BlockPos> ghosts = Set.of(cell, cell.east(), cell.above());
        int faces = EngineGhost.faces(cell, ghosts, d -> d != Direction.NORTH);
        assertEquals(0, faces & EngineGhost.bit(Direction.EAST), "a neighbouring ghost cell hides the shared face");
        assertEquals(0, faces & EngineGhost.bit(Direction.UP));
        assertEquals(0, faces & EngineGhost.bit(Direction.NORTH), "an occluding block hides it");
        for (Direction d : new Direction[]{Direction.WEST, Direction.SOUTH, Direction.DOWN}) assertTrue((faces & EngineGhost.bit(d)) != 0, d.getName());
        assertEquals(0x3F, EngineGhost.faces(cell, Set.of(cell), d -> true), "a lone cell shows all six faces");
    }
}
