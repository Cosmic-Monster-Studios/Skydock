package dev.skydock.part;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Touching canopy pieces hide a face only where the neighbour's face covers all of it; vanilla glass, slabs and stairs stand in for their shapes. */
class CanopyGlassTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    private static final BlockState FULL = Blocks.GLASS.defaultBlockState();
    private static BlockState slab(SlabType type) { return Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, type); }
    private static BlockState stairs(Direction facing) { return Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing); }

    @Test void touchingFullFacesHideEachOther() { assertTrue(CanopyGlass.hides(FULL, FULL, Direction.EAST, true)); }
    @Test void slabsSideBySideHideTheirSharedHalfFaces() {
        assertTrue(CanopyGlass.hides(slab(SlabType.BOTTOM), slab(SlabType.BOTTOM), Direction.EAST, true));
        assertTrue(CanopyGlass.hides(slab(SlabType.BOTTOM), FULL, Direction.EAST, true), "a half face against a full one is covered");
    }
    @Test void aFaceOnlyHalfCoveredStaysDrawn() {
        assertFalse(CanopyGlass.hides(slab(SlabType.BOTTOM), slab(SlabType.TOP), Direction.EAST, true));
        assertFalse(CanopyGlass.hides(FULL, slab(SlabType.BOTTOM), Direction.EAST, true));
        assertFalse(CanopyGlass.hides(FULL, slab(SlabType.BOTTOM), Direction.DOWN, true), "a bottom slab's top is half a block below");
        assertFalse(CanopyGlass.hides(FULL, stairs(Direction.EAST), Direction.EAST, true), "the full face shows above the stair's low side");
    }
    @Test void coveredStairAndSlabFacesHide() {
        assertTrue(CanopyGlass.hides(stairs(Direction.EAST), FULL, Direction.WEST, true));
        assertTrue(CanopyGlass.hides(slab(SlabType.DOUBLE), FULL, Direction.UP, true));
    }
    @Test void otherBlocksNeverHideCanopyFaces() { assertFalse(CanopyGlass.hides(FULL, Blocks.STONE.defaultBlockState(), Direction.EAST, false)); }
}
